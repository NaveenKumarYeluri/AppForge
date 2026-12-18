package dev.appforge.patches.youtube.spoof

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21s
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.bytecode.MutableClassDef
import dev.appforge.patcher.bytecode.MutableMethod
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsGuards
import dev.appforge.patches.youtube.settings.SettingsRuntime
import java.io.File
import java.util.Base64

/**
 * Fixes playback that stalls roughly 60 seconds after starting on microG builds.
 *
 * YouTube's stock player asks for SABR/get_watch/initplayback media streams,
 * which fail to continue on a microG-backed client and cause the player to
 * eventually report a stream error. Like ReVanced's "Spoof video streams"
 * workaround, this patch fetches streams from the VisionOS client in parallel
 * with the app's player request, replaces the parsed PlayerResponse's
 * streamingData with the spoofed result, and disables SABR and related
 * feature flags.
 */
@PatchMetadata(
    name = "Fix video playback",
    description = "Fetches spoofed video streams and disables SABR so videos play past 60 seconds.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    dependencies = [AppForgeSettingsPatch::class],
    enabled = true
)
class SpoofVideoStreamsPatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        injectHelper(context)
        SettingsRuntime.markApplied(context, SETTING_KEY)
        hookRequestBuilder(context)
        hookPlaybackRequestBuilder(context)
        val streamingDataTarget = findStreamingDataConstructor(context)
            ?: throw PatchException("Could not locate the streaming-data constructor")
        hookStreamingDataConstructor(context, streamingDataTarget)
        hookPlayerResponseConversion(context, streamingDataTarget)
        hookSabrDecision(context)
        patchFeatureFlags(context)
    }

    private fun injectHelper(context: BytecodeContext) {
        val helperDex = File.createTempFile("spoof-streams", ".dex")
        try {
            helperDex.writeBytes(Base64.getDecoder().decode(SpoofStreamsDex.BASE64))
            val dex = DexFileFactory.loadDexFile(helperDex, Opcodes.getDefault())
            for (classDef in dex.classes) {
                if (context.findClassByType(classDef.type) == null) {
                    context.addClass(classDef)
                }
            }
        } finally {
            helperDex.delete()
        }
    }

    /** Hooks the generic Innertube request builder (newUrlRequestBuilder call). */
    private fun hookRequestBuilder(context: BytecodeContext) {
        val target = findRequestBuilderTarget(context)
            ?: throw PatchException("Could not locate the Innertube request builder method")
        val instructions = target.method.implementation?.instructions?.toList()
            ?: throw PatchException("Innertube request builder has no body")
        val callIndex = findCronetBuilderInvoke(instructions)
        if (callIndex < 0) {
            throw PatchException("Could not locate newUrlRequestBuilder in request builder")
        }
        val call = instructions[callIndex] as? FiveRegisterInstruction
            ?: throw PatchException("Unexpected request builder instruction shape")
        val urlRegister = call.registerD
        val parameterCount = target.method.parameterTypes.size
        val registerCount = target.method.implementation!!.registerCount
        val firstParameterRegister = registerCount - parameterCount
        val headersRegister = firstParameterRegister + 1
        val bodyRegister = firstParameterRegister + 2

        val mutableMethod = mutableMethod(context, target.classDef, target.method)
        mutableMethod.insertInstruction(
            callIndex,
            invokeStatic(
                listOf(urlRegister, headersRegister, bodyRegister),
                ImmutableMethodReference(
                    HELPER_CLASS,
                    "prepareRequest",
                    listOf(
                        "Ljava/lang/String;",
                        "Ljava/util/Map;",
                        "[B"
                    ),
                    "Ljava/lang/String;"
                )
            )
        )
        mutableMethod.insertInstruction(
            callIndex + 1,
            BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, urlRegister)
        )
    }

    /** Hooks playback request creation for initplayback and videoplayback body stripping. */
    private fun hookPlaybackRequestBuilder(context: BytecodeContext) {
        val target = findPlaybackRequestBuilderTarget(context)
            ?: throw PatchException("Could not locate the playback request builder method")
        val instructions = target.method.implementation?.instructions?.toList()
            ?: throw PatchException("Playback request builder has no body")
        var urlIndex = -1
        var urlRegister = -1
        for (index in 1 until instructions.size) {
            val instruction = instructions[index]
            if (instruction.opcode != Opcode.MOVE_RESULT_OBJECT) continue
            val previous = instructions[index - 1]
            if (previous.opcode != Opcode.INVOKE_VIRTUAL) continue
            val reference = (previous as? ReferenceInstruction)?.reference as? MethodReference
                ?: continue
            if (reference.definingClass == "Landroid/net/Uri;" &&
                reference.name == "toString" &&
                reference.parameterTypes.isEmpty()
            ) {
                urlIndex = index + 1
                urlRegister = (instruction as OneRegisterInstruction).registerA
                break
            }
        }
        if (urlIndex < 0 || urlRegister < 0) {
            throw PatchException("Could not locate the playback request URL register")
        }
        val registerCount = target.method.implementation!!.registerCount
        val requestRegister = registerCount - 1

        val mutableMethod = mutableMethod(context, target.classDef, target.method)
        mutableMethod.insertInstruction(
            urlIndex,
            invokeStatic(
                listOf(urlRegister, requestRegister),
                ImmutableMethodReference(
                    HELPER_CLASS,
                    "preparePlaybackRequest",
                    listOf("Ljava/lang/String;", "Ljava/lang/Object;"),
                    "Ljava/lang/String;"
                )
            )
        )
        mutableMethod.insertInstruction(
            urlIndex + 1,
            BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, urlRegister)
        )
    }

    /** Hooks the constructor that wraps a parsed PlayerResponse's streamingData. */
    private fun hookStreamingDataConstructor(context: BytecodeContext, target: Target) {
        val instructions = target.method.implementation?.instructions?.toList()
            ?: throw PatchException("Streaming-data constructor has no body")
        val matchEnd = findOpcodeSequenceEnd(instructions, STREAMING_CONSTRUCTOR_PATTERN)
        if (matchEnd < 0) {
            throw PatchException("Streaming-data constructor pattern disappeared")
        }
        // Insert right after this.streamingData = playerResponse.videoDetails
        // (pattern end) while the constructor parameter still holds the
        // PlayerResponse. Later constructor code reuses that register for other
        // player-response fields.
        val insertIndex = matchEnd + 1
        val mutableMethod = mutableMethod(context, target.classDef, target.method)
        val registerCount = mutableMethod.implementation!!.registerCount
        mutableMethod.insertInstruction(
            insertIndex,
            BuilderInstruction3rc(
                Opcode.INVOKE_STATIC_RANGE,
                registerCount - 2,
                2,
                ImmutableMethodReference(
                    HELPER_CLASS,
                    "overrideStreamingData",
                    listOf("Ljava/lang/Object;", "Ljava/lang/Object;"),
                    "V"
                )
            )
        )
    }

    /**
     * Hooks the PlayerResponse conversion entry points that build (or skip
     * building) the streaming model. Injecting streamingData into the
     * PlayerResponse before those methods run also covers responses whose
     * streamingData is missing/empty, which otherwise never reach the
     * streaming-data constructor.
     */
    private fun hookPlayerResponseConversion(context: BytecodeContext, constructorTarget: Target) {
        val playerResponseType = constructorTarget.method.parameterTypes.singleOrNull()
            ?.toString()
            ?: throw PatchException("Unexpected streaming-data constructor signature")
        var hooked = 0
        for (classDef in context.classes.toList()) {
            for (method in classDef.methods.toList()) {
                if (classDef.type == constructorTarget.classDef.type &&
                    method.name == "<init>" &&
                    method.parameterTypes == listOf(playerResponseType)
                ) {
                    continue
                }
                val instructions = method.implementation?.instructions?.toList() ?: continue
                val callsStreamingConstructor = instructions.any { instruction ->
                    if (instruction.opcode != Opcode.INVOKE_DIRECT &&
                        instruction.opcode != Opcode.INVOKE_DIRECT_RANGE
                    ) {
                        return@any false
                    }
                    val reference = (instruction as? ReferenceInstruction)?.reference
                        as? MethodReference ?: return@any false
                    reference.definingClass == constructorTarget.classDef.type &&
                        reference.name == "<init>" &&
                        reference.parameterTypes == listOf(playerResponseType) &&
                        reference.returnType == "V"
                }
                if (!callsStreamingConstructor) continue
                val paramIndex = selectPlayerResponseParameter(
                    method,
                    instructions,
                    playerResponseType
                )
                val mutableMethod = mutableMethod(context, classDef, method)
                if (paramIndex >= 0) {
                    val register = parameterRegister(method, paramIndex)
                    if (register < 0 || register > 255) continue
                    injectPlayerResponseHook(
                        mutableMethod,
                        0,
                        register,
                        playerResponseType
                    )
                    hooked++
                    continue
                }
                val checkCastIndex = instructions.indexOfFirst { instruction ->
                    val reference = (instruction as? ReferenceInstruction)?.reference
                    instruction.opcode == Opcode.CHECK_CAST &&
                        reference is TypeReference &&
                        reference.type == playerResponseType
                }
                if (checkCastIndex >= 0) {
                    val cast = instructions[checkCastIndex] as? OneRegisterInstruction ?: continue
                    val register = cast.registerA
                    if (register < 0 || register > 255) continue
                    injectPlayerResponseHook(
                        mutableMethod,
                        checkCastIndex + 1,
                        register,
                        playerResponseType
                    )
                    hooked++
                }
            }
        }
        if (hooked == 0) {
            throw PatchException("Could not locate PlayerResponse conversion methods")
        }
    }

    private fun injectPlayerResponseHook(
        mutableMethod: MutableMethod,
        index: Int,
        register: Int,
        playerResponseType: String
    ) {
        mutableMethod.insertInstruction(
            index,
            BuilderInstruction3rc(
                Opcode.INVOKE_STATIC_RANGE,
                register,
                1,
                ImmutableMethodReference(
                    HELPER_CLASS,
                    "preparePlayerResponse",
                    listOf("Ljava/lang/Object;"),
                    "Ljava/lang/Object;"
                )
            )
        )
        mutableMethod.insertInstruction(
            index + 1,
            BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, register)
        )
        mutableMethod.insertInstruction(
            index + 2,
            BuilderInstruction21c(
                Opcode.CHECK_CAST,
                register,
                ImmutableTypeReference(playerResponseType)
            )
        )
    }

    private fun selectPlayerResponseParameter(
        method: Method,
        instructions: List<Instruction>,
        playerResponseType: String
    ): Int {
        val params = method.parameterTypes
        val direct = params.indexOf(playerResponseType)
        if (direct >= 0) return direct
        if (params.size == 1 &&
            (params[0] == "Ljava/lang/Object;" ||
                params[0] == "Lcom/google/protobuf/MessageLite;")
        ) {
            val castsToResponse = instructions.any { instruction ->
                val reference = (instruction as? ReferenceInstruction)?.reference
                instruction.opcode == Opcode.CHECK_CAST &&
                    reference is TypeReference &&
                    reference.type == playerResponseType
            }
            if (castsToResponse) return 0
        }
        return -1
    }

    private fun parameterRegister(method: Method, paramIndex: Int): Int {
        val implementation = method.implementation ?: return -1
        var totalWords = 0
        for (parameter in method.parameterTypes) {
            totalWords += if (parameter == "J" || parameter == "D") 2 else 1
        }
        val firstParam = implementation.registerCount - totalWords
        var wordOffset = 0
        for (index in 0 until paramIndex) {
            val parameter = method.parameterTypes[index]
            wordOffset += if (parameter == "J" || parameter == "D") 2 else 1
        }
        return firstParam + wordOffset
    }

    /** Forces YouTube's media-fetch decision method to return the SABR-disabled reason. */
    private fun hookSabrDecision(context: BytecodeContext) {
        val (enumClass, sabrField) = findSabrEnum(context)
            ?: throw PatchException("Could not locate the media-fetch decision enum")
        var targetClass: ClassDef? = null
        var targetMethod: Method? = null
        for (classDef in context.classes.toList()) {
            for (method in classDef.methods) {
                if (method.name == "<clinit>" || method.returnType != enumClass ||
                    method.parameterTypes.isEmpty()
                ) {
                    continue
                }
                val instructions = method.implementation?.instructions?.toList() ?: continue
                if (containsOpcodeSequence(
                        instructions,
                        listOf(Opcode.SGET_OBJECT, Opcode.RETURN_OBJECT)
                    )
                ) {
                    targetClass = classDef
                    targetMethod = method
                    break
                }
            }
            if (targetMethod != null) break
        }
        val classDef = targetClass
            ?: throw PatchException("Could not locate the media-fetch decision method")
        val method = targetMethod
            ?: throw PatchException("Could not locate the media-fetch decision method")
        val mutableMethod = SettingsRuntime.mutableMethod(context, classDef, method)
        SettingsGuards.guardStaticObject(
            context,
            classDef,
            method,
            SETTING_KEY,
            sabrField
        )
    }

    /**
     * Forces the SABR, media-fetch hot config and playback-start feature flags to
     * false by replacing the boolean move-result after each flag lookup.
     */
    private fun patchFeatureFlags(context: BytecodeContext) {
        for (classDef in context.classes.toList()) {
            for (method in classDef.methods.toList()) {
                val instructions = method.implementation?.instructions?.toList() ?: continue
                val matches = mutableListOf<Pair<Int, Int>>()
                for ((index, instruction) in instructions.withIndex()) {
                    if (instruction !is WideLiteralInstruction) continue
                    if (instruction.wideLiteral !in SPOOF_FLAGS) continue
                    var moveIndex = -1
                    var resultRegister = -1
                    val limit = minOf(instructions.size, index + 14)
                    for (next in index + 1 until limit) {
                        if (instructions[next].opcode == Opcode.MOVE_RESULT) {
                            moveIndex = next
                            resultRegister =
                                (instructions[next] as OneRegisterInstruction).registerA
                            break
                        }
                    }
                    if (moveIndex < 0 || resultRegister < 0) continue
                    matches += moveIndex to resultRegister
                }
                for ((moveIndex, resultRegister) in matches.sortedByDescending { it.first }) {
                    SettingsGuards.filterFeatureFlagResult(
                        context,
                        classDef,
                        method,
                        moveIndex,
                        resultRegister
                    )
                }
            }
        }
    }

    private fun findRequestBuilderTarget(context: BytecodeContext): Target? {
        for (classDef in context.classes.toList()) {
            for (method in classDef.methods) {
                val flags = method.accessFlags
                if ((flags and AccessFlags.PUBLIC.value) == 0 ||
                    (flags and AccessFlags.STATIC.value) == 0
                ) {
                    continue
                }
                if (method.returnType != "Lorg/chromium/net/UrlRequest\$Builder;" &&
                    method.returnType != "Lorg/chromium/net/UrlRequest;"
                ) {
                    continue
                }
                val parameters = method.parameterTypes
                if (parameters.size !in 6..8 || parameters[1] != "Ljava/util/Map;") continue
                val instructions = method.implementation?.instructions?.toList() ?: continue
                if (findCronetBuilderInvoke(instructions) >= 0) {
                    return Target(classDef, method)
                }
            }
        }
        return null
    }

    private fun findCronetBuilderInvoke(instructions: List<Instruction>): Int {
        return instructions.indexOfFirst { instruction ->
            if (instruction.opcode != Opcode.INVOKE_VIRTUAL) return@indexOfFirst false
            val reference = (instruction as? ReferenceInstruction)?.reference
                as? MethodReference ?: return@indexOfFirst false
            reference.definingClass == "Lorg/chromium/net/CronetEngine;" &&
                reference.name == "newUrlRequestBuilder" &&
                reference.parameterTypes.size == 3 &&
                reference.parameterTypes[0] == "Ljava/lang/String;"
        }
    }

    private fun findPlaybackRequestBuilderTarget(context: BytecodeContext): Target? {
        for (classDef in context.classes.toList()) {
            for (method in classDef.methods) {
                if (method.returnType != "Lorg/chromium/net/UrlRequest\$Builder;") continue
                val instructions = method.implementation?.instructions?.toList() ?: continue
                if (instructions.none { instruction ->
                        val reference = (instruction as? ReferenceInstruction)?.reference
                        reference is StringReference && reference.string == "Content-Type"
                    }
                ) {
                    continue
                }
                if (instructions.none { instruction ->
                        val reference = (instruction as? ReferenceInstruction)?.reference
                        reference is StringReference && reference.string == "Range"
                    }
                ) {
                    continue
                }
                return Target(classDef, method)
            }
        }
        return null
    }

    private fun findStreamingDataConstructor(context: BytecodeContext): Target? {
        for (classDef in context.classes.toList()) {
            val hasStreamingField = classDef.fields.any { field ->
                field.name == "a" && field.type.endsWith(STREAMING_DATA_SUFFIX)
            }
            if (!hasStreamingField) continue
            for (method in classDef.methods) {
                if (method.name != "<init>" || method.returnType != "V") continue
                val parameters = method.parameterTypes
                if (parameters.size != 1 || !parameters[0].startsWith("L")) continue
                val instructions = method.implementation?.instructions?.toList() ?: continue
                if (containsOpcodeSequence(instructions, STREAMING_CONSTRUCTOR_PATTERN)) {
                    return Target(classDef, method)
                }
            }
        }
        return null
    }

    private fun findSabrEnum(context: BytecodeContext): Pair<String, FieldReference>? {
        for (classDef in context.classes.toList()) {
            for (method in classDef.methods) {
                val instructions = method.implementation?.instructions?.toList() ?: continue
                if (!containsString(instructions, "ENABLED") ||
                    !containsString(instructions, "DISABLED_FOR_PLAYBACK") ||
                    !containsString(instructions, "DISABLED_BY_SABR_STREAMING_URI")
                ) {
                    continue
                }
                val enumClass = classDef.type
                for ((index, instruction) in instructions.withIndex()) {
                    val stringReference = (instruction as? ReferenceInstruction)?.reference
                        as? StringReference
                    if (stringReference?.string != "DISABLED_BY_SABR_STREAMING_URI") continue
                    val limit = minOf(instructions.size, index + 12)
                    for (nextIndex in index + 1 until limit) {
                        val next = instructions[nextIndex]
                        if (next.opcode != Opcode.SPUT_OBJECT) continue
                        val field = (next as? ReferenceInstruction)?.reference as? FieldReference
                            ?: continue
                        if (field.definingClass == enumClass) {
                            return enumClass to field
                        }
                    }
                }
            }
        }
        return null
    }

    private fun containsString(instructions: List<Instruction>, value: String): Boolean =
        instructions.any { instruction ->
            val reference = (instruction as? ReferenceInstruction)?.reference
            reference is StringReference && reference.string == value
        }

    private fun containsOpcodeSequence(
        instructions: List<Instruction>,
        sequence: List<Opcode>
    ): Boolean = findOpcodeSequenceEnd(instructions, sequence) >= 0

    private fun findOpcodeSequenceEnd(
        instructions: List<Instruction>,
        sequence: List<Opcode>
    ): Int {
        if (sequence.isEmpty() || instructions.size < sequence.size) return -1
        for (start in 0..(instructions.size - sequence.size)) {
            var matches = true
            for (offset in sequence.indices) {
                if (instructions[start + offset].opcode != sequence[offset]) {
                    matches = false
                    break
                }
            }
            if (matches) return start + sequence.size - 1
        }
        return -1
    }

    private fun invokeStatic(
        registers: List<Int>,
        reference: MethodReference,
        opcode: Opcode = Opcode.INVOKE_STATIC
    ): BuilderInstruction35c {
        if (registers.size > 5) {
            throw PatchException("Too many registers for invoke-static")
        }
        val padded = registers + List(5 - registers.size) { 0 }
        if (padded.any { it !in 0..15 }) {
            throw PatchException("Register out of range for invoke-static: $registers")
        }
        return BuilderInstruction35c(
            opcode,
            registers.size,
            padded[0],
            padded[1],
            padded[2],
            padded[3],
            padded[4],
            reference
        )
    }

    private fun mutableMethod(
        context: BytecodeContext,
        classDef: ClassDef,
        method: Method
    ): MutableMethod {
        val mutableClass: MutableClassDef =
            context.findClassByType(classDef.type) as? MutableClassDef
                ?: context.proxy(classDef)
        val candidates = mutableClass.mutableDirectMethods +
            mutableClass.mutableVirtualMethods
        return candidates.firstOrNull { candidate ->
            candidate.name == method.name &&
                candidate.returnType == method.returnType &&
                candidate.original.parameterTypes == method.parameterTypes &&
                candidate.original.definingClass == method.definingClass
        } ?: throw PatchException(
            "Could not find mutable method ${method.name} in ${classDef.type}"
        )
    }

    private data class Target(val classDef: ClassDef, val method: Method)

    companion object {
        const val SETTING_KEY = "fix_video_playback"
        private const val HELPER_CLASS = "Ldev/appforge/streams/SpoofStreams;"
        private const val STREAMING_DATA_SUFFIX =
            "StreamingDataOuterClass\$StreamingData;"
        private val STREAMING_CONSTRUCTOR_PATTERN = listOf(
            Opcode.IPUT_OBJECT,
            Opcode.IGET_OBJECT,
            Opcode.IF_NEZ,
            Opcode.SGET_OBJECT,
            Opcode.IPUT_OBJECT
        )
        private val SPOOF_FLAGS = setOf(
            45645570L, // MediaFetchHotConfig
            45683169L, // MediaFetchHotConfig alternative
            45665455L, // Playback start descriptor
            45355374L  // HLS current time
        )
    }
}
