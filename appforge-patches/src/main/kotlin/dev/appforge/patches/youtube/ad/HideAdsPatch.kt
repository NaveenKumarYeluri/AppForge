package dev.appforge.patches.youtube.ad

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Field
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.patch.PatchOption
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsGuards
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Hide Ads (full ad blocker)
 *
 * Blocks YouTube's ad surfaces independently so the user can choose what to
 * hide:
 *
 * - **video** — in-stream video ad scheduling and player-bytes ad layout
 * - **feed** — general feed/search ads, shopping/merchandise shelves, promos
 *   (Elements/Litho component filter)
 * - **shorts** — Shorts ads (client OS-name spoof, with `/guide` restored)
 * - **overlay** — fullscreen/interstitial dialogs and legacy ad containers
 * - **promotion** — paid-promotion labels/disclosures
 *
 * The general ad filter hooks YouTube's Elements component converter and
 * returns an empty component for matched ad components. The approach is
 * inspired by ReVanced's Hide ads patch; the implementation below locates the
 * converter, request builder and dialog paths by their own bytecode shapes so
 * it does not depend on copied patch code.
 */
@PatchMetadata(
    name = "Hide Ads",
    description = "Full ad blocker: in-stream video ads, feed/search ads, Shorts ads, fullscreen/overlay ads and paid promotion labels.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class],
    options = [
        PatchOption(
            id = AD_OPTION_VIDEO,
            label = "In-stream video ads",
            description = "Ads played before or during a video, including ad media prefetch."
        ),
        PatchOption(
            id = AD_OPTION_FEED,
            label = "General feed & sponsored ads",
            description = "Promoted cards, shopping shelves, premium promos and other ads in feeds and search."
        ),
        PatchOption(
            id = AD_OPTION_SHORTS,
            label = "Shorts ads",
            description = "Ads served between Shorts."
        ),
        PatchOption(
            id = AD_OPTION_OVERLAY,
            label = "Fullscreen & overlay ads",
            description = "Interstitial/fullscreen ad dialogs and legacy ad containers."
        ),
        PatchOption(
            id = AD_OPTION_PROMOTION,
            label = "Paid promotion labels",
            description = "Paid promotion and sponsored disclosure labels."
        )
    ]
)
class HideAdsPatch(
    private val enabledOptions: Set<String> = DEFAULT_OPTIONS
) : BytecodePatch(
    fingerprints = buildSet {
        if (AD_OPTION_VIDEO in enabledOptions) {
            add(HideAdsFingerprints.videoAdTriggerFingerprint)
            add(HideAdsFingerprints.playerBytesAdLayoutFingerprint)
        }
    },
    // Optional surfaces may be missing on some versions; apply what exists.
    requireAllFingerprints = false
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val appliedKeys = linkedSetOf<String>()
        val failures = mutableListOf<String>()

        if (AD_OPTION_VIDEO in enabledOptions) {
            try {
                var guarded = 0
                listOf(
                    HideAdsFingerprints.videoAdTriggerFingerprint,
                    HideAdsFingerprints.playerBytesAdLayoutFingerprint
                ).forEach { fingerprint ->
                    val result = fingerprint.result ?: return@forEach
                    try {
                        SettingsGuards.guardVoid(
                            context,
                            result.classDef,
                            result.method,
                            SETTING_VIDEO
                        )
                        guarded++
                    } catch (error: Throwable) {
                        failures += "video(${fingerprint.describe}): ${error.message}"
                    }
                }
                if (guarded > 0) {
                    appliedKeys += SETTING_VIDEO
                } else {
                    failures += "video: no verified ad methods found"
                }
            } catch (error: Throwable) {
                failures += "video: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (AD_OPTION_FEED in enabledOptions || AD_OPTION_PROMOTION in enabledOptions) {
            try {
                installElementFilter(context)
                if (AD_OPTION_FEED in enabledOptions) appliedKeys += SETTING_FEED
                if (AD_OPTION_PROMOTION in enabledOptions) appliedKeys += SETTING_PROMOTION
            } catch (error: Throwable) {
                failures += "general ads filter: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (AD_OPTION_SHORTS in enabledOptions) {
            try {
                if (hookShortsAds(context)) {
                    appliedKeys += SETTING_SHORTS
                } else {
                    failures += "shorts: ad-free client OS hook not found"
                }
            } catch (error: Throwable) {
                failures += "shorts: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (AD_OPTION_OVERLAY in enabledOptions) {
            try {
                var overlayHooks = 0
                if (hookFullscreenDialog(context)) overlayHooks++
                if (hookInterstitialContainer(context)) overlayHooks++
                if (overlayHooks > 0) {
                    appliedKeys += SETTING_OVERLAY
                } else {
                    failures += "overlay: no fullscreen/interstitial hook found"
                }
            } catch (error: Throwable) {
                failures += "overlay: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (AD_OPTION_PROMOTION in enabledOptions) {
            try {
                if (hookShortsPaidPromotionLabel(context)) {
                    appliedKeys += SETTING_PROMOTION
                } else {
                    failures += "promotion: Shorts paid-promotion label hook not found"
                }
            } catch (error: Throwable) {
                failures += "promotion: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (appliedKeys.isEmpty()) {
            throw PatchException(
                "None of the selected ad surfaces could be patched in this YouTube version" +
                    if (failures.isEmpty()) "" else ": " + failures.joinToString("; ")
            )
        }

        for (key in appliedKeys) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    // ---------------------------------------------------------------------
    // General ads: Elements/Litho component filter
    // ---------------------------------------------------------------------

    private fun installElementFilter(context: BytecodeContext) {
        val createMethod = findElementCreateMethod(context)
            ?: throw PatchException("Could not locate the Elements component converter")
        val createClass = context.findClassByType(createMethod.definingClass)
            ?: throw PatchException("Could not resolve component converter class")
        val contextClass = findConversionContextClass(context, createMethod)
            ?: throw PatchException("Could not locate the Elements conversion context")
        val pathBuilderField = contextClass.fields.singleOrNull {
            it.type == "Ljava/lang/StringBuilder;"
        } ?: throw PatchException("Conversion context has no path builder field")
        val identifierField = findIdentifierField(contextClass)
            ?: throw PatchException("Could not locate conversion context identifier field")
        val emptyComponent = findEmptyComponentTarget(context, createMethod)
            ?: throw PatchException("Could not locate the empty Elements component builder")

        val parameterTypes = createMethod.parameterTypes.map { it.toString() }
        val parameterRegisters = parameterRegisters(createMethod)
        val engineIndex = parameterTypes.indexOf(emptyComponent.builderMethod.parameterTypes[0].toString())
        val contextIndex = parameterTypes.indexOf(contextClass.type)
        if (engineIndex < 0 || contextIndex < 0) {
            throw PatchException("Unexpected component converter parameter layout")
        }
        val engineRegister = parameterRegisters[engineIndex]
        val contextRegister = parameterRegisters[contextIndex]

        val originalImpl = createMethod.implementation
            ?: throw PatchException("Component converter has no body")
        val totalParameterWords = 1 + parameterTypes.sumOf { type ->
            if (type == "J" || type == "D") 2 else 1
        }
        val localRegisters = originalImpl.registerCount - totalParameterWords
        if (localRegisters < 4) {
            throw PatchException("Component converter has too few local registers")
        }

        val originalInstructions = originalImpl.instructions.toList()
        val returnIndices = originalInstructions.withIndex()
            .filter { it.value.opcode == Opcode.RETURN_OBJECT }
            .map { it.index }
        if (returnIndices.isEmpty()) {
            throw PatchException("Component converter has no object return")
        }

        val isFilteredRef = ImmutableMethodReference(
            AD_HELPER_CLASS,
            "isFiltered",
            listOf(
                "Ljava/lang/StringBuilder;",
                "Ljava/lang/String;",
                "Ljava/lang/Object;"
            ),
            "Z"
        )
        val emptyBuilderRef = ImmutableMethodReference(
            emptyComponent.emptyClass.type,
            emptyComponent.builderMethod.name,
            emptyComponent.builderMethod.parameterTypes.map { it.toString() },
            emptyComponent.builderMethod.returnType
        )

        val mutable = SettingsRuntime.mutableMethod(context, createClass, createMethod)
        for (returnIndex in returnIndices.sortedDescending()) {
            val returnRegister =
                (originalInstructions[returnIndex] as? OneRegisterInstruction)?.registerA
                    ?: throw PatchException("Unsupported component return instruction")
            val base = findFreeRegisterGroup(localRegisters, 4, returnRegister)
                ?: throw PatchException("No free register group for ad filter hook")
            val impl = mutable.implementation
                ?: throw PatchException("Component converter has no mutable body")
            val keepLabel = impl.newLabelForIndex(returnIndex)

            val injected = listOf(
                // vBase+2 = conversion context; vBase = path builder, vBase+1 = identifier
                BuilderInstruction22x(Opcode.MOVE_OBJECT_FROM16, base + 2, contextRegister),
                BuilderInstruction22c(
                    Opcode.IGET_OBJECT,
                    base,
                    base + 2,
                    pathBuilderField as FieldReference
                ),
                BuilderInstruction22c(
                    Opcode.IGET_OBJECT,
                    base + 1,
                    base + 2,
                    identifierField
                ),
                BuilderInstruction3rc(
                    Opcode.INVOKE_STATIC_RANGE,
                    base,
                    3,
                    isFilteredRef
                ),
                BuilderInstruction11x(Opcode.MOVE_RESULT, base + 3),
                BuilderInstruction21t(Opcode.IF_EQZ, base + 3, keepLabel),
                // Filtered: build an EmptyComponent wrapping component and return it.
                BuilderInstruction22x(Opcode.MOVE_OBJECT_FROM16, base, engineRegister),
                BuilderInstruction3rc(
                    Opcode.INVOKE_STATIC_RANGE,
                    base,
                    1,
                    emptyBuilderRef
                ),
                BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, base),
                BuilderInstruction22c(
                    Opcode.IGET_OBJECT,
                    base,
                    base,
                    emptyComponent.holderField
                ),
                BuilderInstruction11x(Opcode.RETURN_OBJECT, base)
            )
            injected.forEachIndexed { offset, instruction ->
                mutable.insertInstruction(returnIndex + offset, instruction)
            }
        }

        // Feed the component protobuf bytes into the helper for buffer checks
        // (creator store shelves etc.). Identifier/path filtering still works
        // if a future YouTube version changes this parser method.
        val bufferMethod = findProtoBufferMethod(context)
        if (bufferMethod != null) {
            val bufferClass = context.findClassByType(bufferMethod.definingClass)
            val bufferRegisters = parameterRegisters(bufferMethod)
            val bufferArg = bufferRegisters.getOrNull(1)
            if (bufferClass != null && bufferArg != null) {
                val bufferMutable = SettingsRuntime.mutableMethod(
                    context,
                    bufferClass,
                    bufferMethod
                )
                bufferMutable.insertInstruction(
                    0,
                    invokeStaticSingle(
                        bufferArg,
                        ImmutableMethodReference(
                            AD_HELPER_CLASS,
                            "setProtoBuffer",
                            listOf("Ljava/nio/ByteBuffer;"),
                            "V"
                        )
                    )
                )
            }
        }
    }

    private fun findElementCreateMethod(context: BytecodeContext): Method? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.implementation == null) continue
                val strings = methodStrings(method)
                if ("Element missing type" in strings &&
                    "Element missing correct type extension" in strings
                ) {
                    return method
                }
            }
        }
        return null
    }

    private fun findConversionContextClass(
        context: BytecodeContext,
        createMethod: Method
    ): ClassDef? {
        for (parameter in createMethod.parameterTypes) {
            val classDef = context.findClassByType(parameter.toString()) ?: continue
            val fields = classDef.fields.toList()
            if (fields.any { it.type == "Ljava/lang/StringBuilder;" } &&
                fields.any { it.type == "Ljava/lang/String;" }
            ) {
                return classDef
            }
        }
        return null
    }

    /**
     * The conversion context's toString() prints `${'$'}{... identifierProperty=...}`.
     * Trace the value appended after that label back to its String field.
     */
    private fun findIdentifierField(contextClass: ClassDef): FieldReference? {
        val toStringMethod = contextClass.methods.firstOrNull { method ->
            method.name == "toString" &&
                method.parameterTypes.isEmpty() &&
                method.returnType == "Ljava/lang/String;" &&
                method.implementation != null
        } ?: return null
        val instructions = toStringMethod.implementation!!.instructions.toList()
        val markerIndex = instructions.indexOfFirst { instruction ->
            instructionString(instruction)?.contains("identifierProperty") == true
        }
        if (markerIndex < 0) return null

        for (index in markerIndex + 1 until instructions.size) {
            val instruction = instructions[index]
            if (instruction.opcode != Opcode.INVOKE_VIRTUAL) continue
            val reference = instructionMethod(instruction) ?: continue
            if (reference.definingClass != "Ljava/lang/StringBuilder;" ||
                reference.name != "append" ||
                reference.parameterTypes != listOf("Ljava/lang/String;")
            ) {
                continue
            }
            val registers = invokeRegisters(instruction)
            if (registers.size < 2) continue
            val field = traceStringRegisterSource(
                instructions,
                index,
                registers[1],
                contextClass.type
            )
            if (field != null) return field
        }
        return null
    }

    private fun traceStringRegisterSource(
        instructions: List<Instruction>,
        beforeIndex: Int,
        startRegister: Int,
        contextType: String
    ): FieldReference? {
        var register = startRegister
        for (index in beforeIndex - 1 downTo 0) {
            val instruction = instructions[index]
            val written = instructionWriteRegister(instruction)
            if (written != register) continue
            val field = instructionField(instruction)
            if (field != null) {
                return field.takeIf {
                    it.definingClass == contextType && it.type == "Ljava/lang/String;"
                }
            }
            if (instruction.opcode.name.startsWith("MOVE")) {
                val source = (instruction as? TwoRegisterInstruction)?.registerB
                if (source != null) {
                    register = source
                    continue
                }
            }
            return null
        }
        return null
    }

    private data class EmptyComponentTarget(
        val emptyClass: ClassDef,
        val builderMethod: Method,
        val holderField: FieldReference
    )

    private fun findEmptyComponentTarget(
        context: BytecodeContext,
        createMethod: Method
    ): EmptyComponentTarget? {
        val createParameterTypes = createMethod.parameterTypes.map { it.toString() }.toSet()
        for (classDef in context.classes) {
            val hasEmptyName = classDef.methods.any { method ->
                method.name == "<init>" &&
                    method.parameterTypes.isEmpty() &&
                    method.implementation?.instructions?.any {
                        instructionString(it) == "EmptyComponent"
                    } == true
            }
            if (!hasEmptyName) continue
            val staticMethods = classDef.methods.filter { method ->
                (method.accessFlags and AccessFlags.STATIC.value) != 0 &&
                    method.name != "<clinit>" &&
                    method.name != "<init>" &&
                    method.implementation != null
            }
            for (builderMethod in staticMethods) {
                if (builderMethod.parameterTypes.size != 1) continue
                val engineType = builderMethod.parameterTypes[0].toString()
                if (engineType !in createParameterTypes) continue
                val holderClass =
                    context.findClassByType(builderMethod.returnType) ?: continue
                val matchingFields = holderClass.fields.filter { it.type == classDef.type }
                if (matchingFields.size != 1) continue
                return EmptyComponentTarget(
                    classDef,
                    builderMethod,
                    matchingFields[0]
                )
            }
        }
        return null
    }

    private fun findProtoBufferMethod(context: BytecodeContext): Method? {
        val pattern = listOf(
            Opcode.IF_EQZ,
            Opcode.IPUT,
            Opcode.INVOKE_VIRTUAL,
            Opcode.MOVE_RESULT,
            Opcode.SUB_INT_2ADDR,
            Opcode.IPUT,
            Opcode.IGET_OBJECT,
            Opcode.INVOKE_VIRTUAL,
            Opcode.MOVE_RESULT,
            Opcode.IPUT,
            Opcode.RETURN_VOID,
            Opcode.CONST_4,
            Opcode.IPUT,
            Opcode.IPUT,
            Opcode.GOTO
        )
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "V" ||
                    method.parameterTypes.size != 2 ||
                    method.parameterTypes[0] != "I" ||
                    method.parameterTypes[1] != "Ljava/nio/ByteBuffer;" ||
                    method.implementation == null
                ) {
                    continue
                }
                val instructions = method.implementation!!.instructions.toList()
                val opcodes = instructions.map { it.opcode }.filter { it != Opcode.NOP }
                if (!containsContiguous(opcodes, pattern)) continue
                val usesByteBuffer = instructions.any { instruction ->
                    val reference = instructionMethod(instruction)
                    reference?.definingClass == "Ljava/nio/ByteBuffer;"
                }
                if (!usesByteBuffer) continue
                return method
            }
        }
        return null
    }

    // ---------------------------------------------------------------------
    // Shorts ads: client OS-name spoof + guide endpoint restore
    // ---------------------------------------------------------------------

    private fun hookShortsAds(context: BytecodeContext): Boolean {
        val osNameMethod = findOsNameSelectionMethod(context) ?: return false
        val osNameClass = context.findClassByType(osNameMethod.definingClass) ?: return false
        val osInstructions = osNameMethod.implementation?.instructions?.toList() ?: return false
        val automotiveIndex = osInstructions.indexOfFirst {
            instructionString(it) == "Android Automotive"
        }
        if (automotiveIndex <= 0) return false
        var conditionIndex = -1
        for (index in automotiveIndex - 1 downTo maxOf(0, automotiveIndex - 6)) {
            if (osInstructions[index].opcode == Opcode.IF_EQZ) {
                conditionIndex = index
                break
            }
        }
        if (conditionIndex < 0) return false
        val conditionRegister =
            (osInstructions[conditionIndex] as? OneRegisterInstruction)?.registerA
                ?: return false

        // Locate everything for the guide override before modifying bytecode.
        val clientInfoMethod = findClientInfoBuilderMethod(context) ?: return false
        val builderType = clientInfoMethod.returnType
        val guideClass = findGuideEndpointClass(context, builderType) ?: return false
        val builderGetter = findClientInfoBuilderGetter(context, guideClass, builderType)
            ?: return false
        val requestBodyMethod = findGuideRequestBodyMethod(guideClass) ?: return false

        val osMutable = SettingsRuntime.mutableMethod(context, osNameClass, osNameMethod)
        osMutable.insertInstruction(
            conditionIndex,
            invokeStaticSingle(
                conditionRegister,
                ImmutableMethodReference(
                    AD_HELPER_CLASS,
                    "shortsAdsEnabled",
                    listOf("Z"),
                    "Z"
                )
            )
        )
        osMutable.insertInstruction(
            conditionIndex + 1,
            BuilderInstruction11x(Opcode.MOVE_RESULT, conditionRegister)
        )

        val guideMutable = SettingsRuntime.mutableMethod(
            context,
            guideClass,
            requestBodyMethod
        )
        val thisRegister = thisRegister(requestBodyMethod)
        if (thisRegister < 0) return false
        val getterRef = ImmutableMethodReference(
            builderGetter.first.type,
            builderGetter.second.name,
            emptyList(),
            builderGetter.second.returnType
        )
        val fixRef = ImmutableMethodReference(
            AD_HELPER_CLASS,
            "fixGuideClientInfo",
            listOf("Ljava/lang/Object;"),
            "V"
        )
        val bodyInstructions = requestBodyMethod.implementation?.instructions?.toList()
            ?: return false
        val insertIndex = if (bodyInstructions.size == 1 &&
            bodyInstructions[0].opcode == Opcode.RETURN_VOID
        ) {
            0
        } else {
            bodyInstructions.indices.lastOrNull {
                bodyInstructions[it].opcode == Opcode.RETURN_VOID
            } ?: return false
        }
        val hook = listOf(
            invokeVirtualSingle(thisRegister, getterRef),
            BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, thisRegister),
            invokeStaticSingle(thisRegister, fixRef)
        )
        hook.forEachIndexed { offset, instruction ->
            guideMutable.insertInstruction(insertIndex + offset, instruction)
        }
        return true
    }

    private fun findOsNameSelectionMethod(context: BytecodeContext): Method? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.implementation == null) continue
                val strings = methodStrings(method)
                if ("Android Automotive" in strings &&
                    ("Android Wear" in strings || "ChromeOS" in strings)
                ) {
                    return method
                }
            }
        }
        return null
    }

    private fun findClientInfoBuilderMethod(context: BytecodeContext): Method? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.implementation == null) continue
                if (!method.returnType.startsWith("L")) continue
                var hasBrand = false
                var hasManufacturer = false
                var hasModel = false
                var hasRelease = false
                var hasSdk = false
                for (instruction in method.implementation!!.instructions) {
                    val field = instructionField(instruction) ?: continue
                    when {
                        field.definingClass == "Landroid/os/Build;" && field.name == "BRAND" ->
                            hasBrand = true
                        field.definingClass == "Landroid/os/Build;" &&
                            field.name == "MANUFACTURER" -> hasManufacturer = true
                        field.definingClass == "Landroid/os/Build;" && field.name == "MODEL" ->
                            hasModel = true
                        field.definingClass == "Landroid/os/Build\$VERSION;" &&
                            field.name == "RELEASE" -> hasRelease = true
                        field.definingClass == "Landroid/os/Build\$VERSION;" &&
                            field.name == "SDK_INT" -> hasSdk = true
                    }
                }
                if (hasBrand && hasManufacturer && hasModel && hasRelease && hasSdk) {
                    return method
                }
            }
        }
        return null
    }

    private fun findGuideEndpointClass(
        context: BytecodeContext,
        builderType: String
    ): ClassDef? {
        for (classDef in context.classes) {
            val hasGuideConstructor = classDef.methods.any { method ->
                method.name == "<init>" &&
                    method.implementation?.instructions?.any {
                        instructionString(it) == "guide"
                    } == true
            }
            if (!hasGuideConstructor) continue
            if (findClientInfoBuilderGetter(context, classDef, builderType) != null) {
                return classDef
            }
        }
        return null
    }

    private fun findClientInfoBuilderGetter(
        context: BytecodeContext,
        startClass: ClassDef,
        builderType: String
    ): Pair<ClassDef, Method>? {
        var current: ClassDef? = startClass
        var depth = 0
        while (current != null && depth < 12) {
            val method = current.methods.firstOrNull { candidate ->
                candidate.name != "<init>" &&
                    candidate.name != "<clinit>" &&
                    (candidate.accessFlags and AccessFlags.STATIC.value) == 0 &&
                    candidate.returnType == builderType &&
                    candidate.parameterTypes.isEmpty() &&
                    candidate.implementation != null
            }
            if (method != null) return current to method
            current = current.superclass?.let { context.findClassByType(it) }
            depth++
        }
        return null
    }

    private fun findGuideRequestBodyMethod(classDef: ClassDef): Method? {
        return classDef.methods.firstOrNull { method ->
            method.returnType == "V" &&
                method.parameterTypes.isEmpty() &&
                (method.accessFlags and AccessFlags.PROTECTED.value) != 0 &&
                (method.accessFlags and AccessFlags.FINAL.value) != 0 &&
                method.implementation != null &&
                method.implementation!!.instructions.any {
                    it.opcode == Opcode.RETURN_VOID
                }
        }
    }

    // ---------------------------------------------------------------------
    // Fullscreen / overlay ads
    // ---------------------------------------------------------------------

    private fun hookFullscreenDialog(context: BytecodeContext): Boolean {
        val method = findFullscreenDialogMethod(context) ?: return false
        val classDef = context.findClassByType(method.definingClass) ?: return false
        val instructions = method.implementation?.instructions?.toList() ?: return false
        val showReference = instructions.firstNotNullOfOrNull { instruction ->
            val reference = instructionMethod(instruction) ?: return@firstNotNullOfOrNull null
            reference.takeIf {
                it.name == "show" &&
                    it.returnType == "V" &&
                    it.parameterTypes.isEmpty()
            }
        } ?: return false
        val dialogClass = showReference.definingClass
        val dialogStoreIndex = instructions.indices.reversed().firstOrNull { index ->
            val instruction = instructions[index]
            if (instruction.opcode != Opcode.IPUT_OBJECT) return@firstOrNull false
            val field = instructionField(instruction) ?: return@firstOrNull false
            field.type == dialogClass && field.definingClass == method.definingClass
        } ?: return false
        val dialogRegister = (instructions[dialogStoreIndex] as? TwoRegisterInstruction)
            ?.registerA ?: return false
        val parameterRegister = parameterRegisters(method).firstOrNull() ?: return false

        val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
        mutable.insertInstruction(
            dialogStoreIndex,
            invokeStaticSingle(
                dialogRegister,
                ImmutableMethodReference(
                    AD_HELPER_CLASS,
                    "dismissFullscreenDialog",
                    listOf("Ljava/lang/Object;"),
                    "V"
                )
            )
        )
        mutable.insertInstruction(
            0,
            invokeStaticSingle(
                parameterRegister,
                ImmutableMethodReference(
                    AD_HELPER_CLASS,
                    "checkFullscreenDialog",
                    listOf("[B"),
                    "V"
                )
            )
        )
        return true
    }

    private fun findFullscreenDialogMethod(context: BytecodeContext): Method? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "V" || method.implementation == null) continue
                val parameterTypes = method.parameterTypes.map { it.toString() }
                if (parameterTypes.size != 2 ||
                    parameterTypes[0] != "[B" ||
                    !parameterTypes[1].startsWith("L")
                ) {
                    continue
                }
                val instructions = method.implementation!!.instructions.toList()
                val hasShow = instructions.any { instruction ->
                    val reference = instructionMethod(instruction) ?: return@any false
                    reference.name == "show" &&
                        reference.returnType == "V" &&
                        reference.parameterTypes.isEmpty()
                }
                val hasWindowAnimations = instructions.any { instruction ->
                    val reference = instructionMethod(instruction) ?: return@any false
                    reference.definingClass == "Landroid/view/Window;" &&
                        reference.name == "setWindowAnimations"
                }
                if (hasShow && hasWindowAnimations) return method
            }
        }
        return null
    }

    private fun hookInterstitialContainer(context: BytecodeContext): Boolean {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.implementation == null) continue
                val instructions = method.implementation!!.instructions.toList()
                val hasOverlayString = instructions.any {
                    instructionString(it) == "overlay_controller_param"
                }
                if (!hasOverlayString) continue
                val findViewIndex = instructions.indexOfFirst { instruction ->
                    val reference = instructionMethod(instruction) ?: return@indexOfFirst false
                    reference.name == "findViewById" &&
                        reference.returnType == "Landroid/view/View;"
                }
                if (findViewIndex < 0) continue
                val moveIndex = (findViewIndex + 1 until instructions.size)
                    .firstOrNull { instructions[it].opcode == Opcode.MOVE_RESULT_OBJECT }
                    ?: continue
                val viewRegister =
                    (instructions[moveIndex] as? OneRegisterInstruction)?.registerA
                        ?: continue
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                mutable.insertInstruction(
                    moveIndex + 1,
                    invokeStaticSingle(
                        viewRegister,
                        ImmutableMethodReference(
                            AD_HELPER_CLASS,
                            "hideFullscreenAdView",
                            listOf("Landroid/view/View;"),
                            "V"
                        )
                    )
                )
                return true
            }
        }
        return false
    }

    // ---------------------------------------------------------------------
    // Paid promotion labels
    // ---------------------------------------------------------------------

    private fun hookShortsPaidPromotionLabel(context: BytecodeContext): Boolean {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "Landroid/widget/TextView;") continue
                if (method.parameterTypes.map { it.toString() } !=
                    listOf("Landroid/view/View;", "Z")
                ) {
                    continue
                }
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val looksLikeBadgeLabelBinder = instructions.any { instruction ->
                    val reference = instructionMethod(instruction) ?: return@any false
                    reference.name == "findViewById" &&
                        reference.returnType == "Landroid/view/View;"
                } && instructions.any { instruction ->
                    val reference = instructionMethod(instruction) ?: return@any false
                    reference.definingClass == "Landroid/widget/TextView;" &&
                        reference.name == "setVisibility"
                }
                if (!looksLikeBadgeLabelBinder) continue
                val returnIndices = instructions.indices.filter {
                    instructions[it].opcode == Opcode.RETURN_OBJECT
                }
                if (returnIndices.isEmpty()) continue
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                val hideRef = ImmutableMethodReference(
                    AD_HELPER_CLASS,
                    "hidePaidPromotionLabel",
                    listOf("Landroid/widget/TextView;"),
                    "V"
                )
                for (returnIndex in returnIndices.sortedDescending()) {
                    val register =
                        (instructions[returnIndex] as? OneRegisterInstruction)?.registerA
                            ?: continue
                    mutable.insertInstruction(
                        returnIndex,
                        invokeStaticSingle(register, hideRef)
                    )
                }
                return true
            }
        }
        return false
    }

    // ---------------------------------------------------------------------
    // Bytecode helpers
    // ---------------------------------------------------------------------

    private fun parameterRegisters(method: Method): List<Int> {
        val implementation = method.implementation ?: return emptyList()
        val widths = method.parameterTypes.map {
            if (it == "J" || it == "D") 2 else 1
        }
        val isStatic = (method.accessFlags and AccessFlags.STATIC.value) != 0
        var register = implementation.registerCount -
            (widths.sum() + if (isStatic) 0 else 1)
        if (!isStatic) register++
        val result = mutableListOf<Int>()
        for (width in widths) {
            result += register
            register += width
        }
        return result
    }

    private fun thisRegister(method: Method): Int {
        if ((method.accessFlags and AccessFlags.STATIC.value) != 0) return -1
        val implementation = method.implementation ?: return -1
        val widths = method.parameterTypes.sumOf {
            if (it == "J" || it == "D") 2 else 1
        }
        return implementation.registerCount - (widths + 1)
    }

    private fun findFreeRegisterGroup(
        localCount: Int,
        size: Int,
        avoid: Int
    ): Int? {
        if (localCount < size) return null
        for (base in 0..(localCount - size)) {
            if (avoid in base until base + size) continue
            return base
        }
        return null
    }

    private fun invokeStaticSingle(
        register: Int,
        reference: MethodReference
    ): BuilderInstruction {
        return BuilderInstruction3rc(
            Opcode.INVOKE_STATIC_RANGE,
            register,
            1,
            reference
        )
    }

    private fun invokeVirtualSingle(
        register: Int,
        reference: MethodReference
    ): BuilderInstruction {
        return if (register <= 15) {
            BuilderInstruction35c(
                Opcode.INVOKE_VIRTUAL,
                1,
                register,
                0, 0, 0, 0,
                reference
            )
        } else {
            BuilderInstruction3rc(
                Opcode.INVOKE_VIRTUAL_RANGE,
                register,
                1,
                reference
            )
        }
    }

    private fun invokeRegisters(instruction: Instruction): List<Int> {
        val five = instruction as? FiveRegisterInstruction ?: return emptyList()
        val count = five.registerCount
        val registers = listOf(
            five.registerC,
            five.registerD,
            five.registerE,
            five.registerF,
            five.registerG
        )
        return if (count in 0..5) registers.take(count) else emptyList()
    }

    private fun instructionWriteRegister(instruction: Instruction): Int? {
        val one = instruction as? OneRegisterInstruction
        if (one != null) return one.registerA
        val two = instruction as? TwoRegisterInstruction
        if (two != null) return two.registerA
        return null
    }

    private fun instructionString(instruction: Instruction): String? {
        val reference = (instruction as? ReferenceInstruction)?.reference
        return (reference as? StringReference)?.string
    }

    private fun instructionMethod(instruction: Instruction): MethodReference? {
        val reference = (instruction as? ReferenceInstruction)?.reference
        return reference as? MethodReference
    }

    private fun instructionField(instruction: Instruction): FieldReference? {
        val reference = (instruction as? ReferenceInstruction)?.reference
        return reference as? FieldReference
    }

    private fun methodStrings(method: Method): Set<String> {
        val result = mutableSetOf<String>()
        val implementation = method.implementation ?: return result
        for (instruction in implementation.instructions) {
            instructionString(instruction)?.let { result += it }
        }
        return result
    }

    private fun containsContiguous(haystack: List<Opcode>, needle: List<Opcode>): Boolean {
        if (needle.isEmpty() || haystack.size < needle.size) return false
        outer@ for (start in 0..(haystack.size - needle.size)) {
            for (offset in needle.indices) {
                if (haystack[start + offset] != needle[offset]) continue@outer
            }
            return true
        }
        return false
    }

    companion object {
        val DEFAULT_OPTIONS = setOf(
            AD_OPTION_VIDEO,
            AD_OPTION_FEED,
            AD_OPTION_SHORTS,
            AD_OPTION_OVERLAY,
            AD_OPTION_PROMOTION
        )
        const val SETTING_VIDEO = "hide_ads_video"
        const val SETTING_FEED = "hide_ads_feed"
        const val SETTING_SHORTS = "hide_ads_shorts"
        const val SETTING_OVERLAY = "hide_ads_overlay"
        const val SETTING_PROMOTION = "hide_ads_promotion"
        private const val AD_HELPER_CLASS = "Ldev/appforge/settings/AppForgeAds;"
    }
}

/** Option ids shared with [PatchMetadata] and the Manager UI. */
const val AD_OPTION_VIDEO = "video"
const val AD_OPTION_FEED = "feed"
const val AD_OPTION_SHORTS = "shorts"
const val AD_OPTION_OVERLAY = "overlay"
const val AD_OPTION_PROMOTION = "promotion"
