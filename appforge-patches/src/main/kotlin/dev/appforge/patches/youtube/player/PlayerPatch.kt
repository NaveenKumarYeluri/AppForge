package dev.appforge.patches.youtube.player

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableFieldReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.patch.PatchOption
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.ad.HideAdsPatch
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Player
 *
 * Ports the ReVanced Player settings page to AppForge Settings:
 * - action buttons, comments, flyout menu, video description and player
 *   component hiding through the shared Elements/Litho filter
 * - ambient mode, rolling numbers, double-tap chapter skip and popup panels
 * - loop video and exit-fullscreen-at-end playback hooks
 * - player control views (buttons, controls background, overlay opacity)
 * - custom overlay buttons and external downloader override
 * - miniplayer type and component hooks
 *
 * Targets are located by bytecode shape and resolved resource IDs rather than
 * hardcoded obfuscated class names where possible. The approach is inspired by
 * ReVanced's Player patches; implementation is independent AppForge code.
 */
@PatchMetadata(
    name = "Player",
    description = "Player menu options: action buttons, comments, flyout menu, video description, haptics, miniplayer, player controls, loop video, overlay opacity and external downloads.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class, PlayerResourcesPatch::class],
    options = [
        PatchOption(
            id = "download_in_app",
            label = "In-app downloader",
            description = "Replace YouTube's Download button with AppForge's own in-app video/audio downloader."
        )
    ]
)
class PlayerPatch(
    private val enabledOptions: Set<String> = DEFAULT_OPTIONS
) : BytecodePatch() {

    private data class Insertion(val index: Int, val instructions: List<BuilderInstruction>)

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val failures = mutableListOf<String>()
        var hooked = 0

        try {
            HideAdsPatch().ensureElementFilter(context)
            hooked++
        } catch (error: Throwable) {
            failures += "element filter: ${error.message ?: error.javaClass.simpleName}"
        }

        val steps: List<Pair<String, () -> Boolean>> = listOf(
            "overlay views" to { hookOverlayViews(context) },
            "controls layouts" to { hookControlsLayouts(context) },
            "ambient mode" to { hookAmbientMode(context) },
            "rolling numbers" to { hookRollingNumbers(context) },
            "double tap chapters" to { hookDoubleTapChapters(context) },
            "popup panels" to { hookPopupPanels(context) },
            "playback state" to { hookPlaybackState(context) },
            "video id" to { hookVideoIdGetter(context) },
            "external downloader" to { hookExternalDownloader(context) },
            "end screen cards" to { hookEndScreenCards(context) },
            "miniplayer" to { hookMiniplayer(context) }
        )
        for ((name, step) in steps) {
            try {
                if (step()) {
                    hooked++
                } else {
                    failures += "$name: target not found"
                }
            } catch (error: Throwable) {
                failures += "$name: ${error.message ?: error.javaClass.simpleName}"
            }
        }

        if (hooked == 0) {
            throw PatchException(
                "Could not patch any Player target in this YouTube version" +
                    if (failures.isEmpty()) "" else ": " + failures.joinToString("; ")
            )
        }

        val inAppDownloader = inAppDownloaderEnabled()
        for (key in ALL_SETTING_KEYS) {
            if (!inAppDownloader && (key == "download_in_app_enabled"
                    || key == "download_default_quality")) {
                continue
            }
            SettingsRuntime.markApplied(context, key)
        }
    }

    private fun inAppDownloaderEnabled(): Boolean {
        return OPTION_IN_APP_DOWNLOADER in enabledOptions
    }

    // ------------------------------------------------------------------
    // Player overlay root, controls layouts, custom overlay buttons
    // ------------------------------------------------------------------

    private fun hookOverlayViews(context: BytecodeContext): Boolean {
        val scrim = PlayerResourceIds.scrimOverlay ?: return false
        val inset = PlayerResourceIds.insetOverlayViewLayout ?: return false
        var patched = false
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val impl = method.implementation ?: continue
                val instructions = impl.instructions.toList()
                val literals = instructions.mapNotNull { instructionLiteral(it) }.toSet()
                if (inset.toLong() !in literals || scrim.toLong() !in literals) continue
                if (instructions.none { instructionMethod(it)?.name == "setFocusableInTouchMode" }) continue

                val insertions = mutableListOf<Insertion>()
                // Register the controls overlay root for view-tree tweaks.
                val overlayCast = instructions.indexOfFirst { instruction ->
                    instruction.opcode == Opcode.CHECK_CAST &&
                        (instruction as? ReferenceInstruction)?.reference
                            ?.toString()?.endsWith("SizeAdjustableOverlayWrapperLayout;") == true
                }
                if (overlayCast >= 0) {
                    val register = (instructions[overlayCast] as OneRegisterInstruction).registerA
                    insertions += Insertion(
                        overlayCast + 1,
                        listOf(
                            invokeStaticSingle(
                                register,
                                helperRef(
                                    "onPlayerOverlayRoot",
                                    listOf("Landroid/view/View;"),
                                    "V"
                                )
                            )
                        )
                    )
                }
                // Directly apply player overlay opacity to the scrim ImageView.
                val scrimIndex = instructions.indexOfFirst {
                    instructionLiteral(it) == scrim.toLong()
                }
                if (scrimIndex >= 0) {
                    var castIndex = -1
                    for (index in scrimIndex + 1 until minOf(instructions.size, scrimIndex + 12)) {
                        val instruction = instructions[index]
                        if (instruction.opcode == Opcode.CHECK_CAST &&
                            (instruction as? ReferenceInstruction)?.reference
                                ?.toString()?.endsWith("Landroid/widget/ImageView;") == true
                        ) {
                            castIndex = index
                            break
                        }
                    }
                    if (castIndex >= 0) {
                        val register = (instructions[castIndex] as OneRegisterInstruction).registerA
                        insertions += Insertion(
                            castIndex + 1,
                            listOf(
                                invokeStaticSingle(
                                    register,
                                    helperRef(
                                        "changePlayerOverlayOpacity",
                                        listOf("Landroid/widget/ImageView;"),
                                        "V"
                                    )
                                )
                            )
                        )
                    }
                }
                if (insertions.isNotEmpty()) {
                    applyInsertions(context, classDef, method, insertions)
                    patched = true
                }
            }
        }
        return patched
    }

    private fun hookControlsLayouts(context: BytecodeContext): Boolean {
        val controlsStub = PlayerResourceIds.controlsLayoutStub ?: return false
        val buttonGroupStub = PlayerResourceIds.buttonGroupStub ?: return false
        val bottomStub = PlayerResourceIds.bottomUiContainerStub ?: return false
        var patched = false

        // Controls layout + button group layout constructor.
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val impl = method.implementation ?: continue
                val instructions = impl.instructions.toList()
                val literals = instructions.mapNotNull { instructionLiteral(it) }.toSet()
                if (controlsStub.toLong() in literals && buttonGroupStub.toLong() in literals) {
                    val insertions = mutableListOf<Insertion>()
                    val firstInflate = instructions.indexOfFirst {
                        it.opcode == Opcode.INVOKE_VIRTUAL &&
                            instructionMethod(it)?.name == "inflate"
                    }
                    if (firstInflate >= 0) {
                        val moveIndex = firstMoveResultObject(instructions, firstInflate + 1)
                        val iputIndex = firstIputObject(instructions, moveIndex + 1)
                        if (moveIndex >= 0 && iputIndex >= 0) {
                            val register = (instructions[moveIndex] as OneRegisterInstruction).registerA
                            insertions += Insertion(
                                iputIndex + 1,
                                listOf(
                                    invokeStaticSingle(
                                        register,
                                        helperRef(
                                            "onPlayerControlsLayout",
                                            listOf("Landroid/view/View;"),
                                            "V"
                                        )
                                    )
                                )
                            )
                        }
                    }
                    if (insertions.isNotEmpty()) {
                        applyInsertions(context, classDef, method, insertions)
                        patched = true
                    }
                }
            }
        }

        // bottom_ui_container stub => overlay buttons container.
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val impl = method.implementation ?: continue
                val instructions = impl.instructions.toList()
                val literalIndex = instructions.indexOfFirst {
                    instructionLiteral(it) == bottomStub.toLong()
                }
                if (literalIndex < 0) continue
                val inflateIndex = instructions.indexOfFirst {
                    it.opcode == Opcode.INVOKE_VIRTUAL &&
                        instructionMethod(it)?.name == "inflate" &&
                        instructionMethod(it)?.returnType == "Landroid/view/View;"
                }
                if (inflateIndex < 0) continue
                val moveIndex = firstMoveResultObject(instructions, inflateIndex + 1)
                val iputIndex = firstIputObject(instructions, moveIndex + 1)
                if (moveIndex < 0 || iputIndex < 0) continue
                val register = (instructions[moveIndex] as OneRegisterInstruction).registerA
                applyInsertions(
                    context,
                    classDef,
                    method,
                    listOf(
                        Insertion(
                            iputIndex + 1,
                            listOf(
                                invokeStaticSingle(
                                    register,
                                    helperRef(
                                        "onBottomUiContainer",
                                        listOf("Landroid/view/View;"),
                                        "V"
                                    )
                                )
                            )
                        )
                    )
                )
                patched = true
            }
        }
        return patched
    }

    // ------------------------------------------------------------------
    // Ambient mode in fullscreen
    // ------------------------------------------------------------------

    private fun hookAmbientMode(context: BytecodeContext): Boolean {
        val classDef = context.findClassByType(
            "Lcom/google/android/apps/youtube/app/player/YouTubePlayerViewNotForReflection;"
        ) ?: return false
        val method = classDef.methods.firstOrNull {
            it.name == "onLayout" && it.parameterTypes.map { p -> p.toString() } ==
                listOf("Z", "I", "I", "I", "I") && it.implementation != null
        } ?: return false
        val instructions = method.implementation!!.instructions.toList()
        val callIndex = instructions.indexOfLast { instruction ->
            val ref = instructionMethod(instruction) ?: return@indexOfLast false
            ref.name == "setBackgroundColor" &&
                ref.parameterTypes.map { it.toString() } == listOf("I")
        }
        if (callIndex < 0) return false
        val registers = invokeRegisters(instructions[callIndex])
        if (registers.size < 2) return false
        val colorRegister = registers[1]
        applyInsertions(
            context,
            classDef,
            method,
            listOf(
                Insertion(
                    callIndex,
                    listOf(
                        invokeStaticSingle(
                            colorRegister,
                            helperRef(
                                "overrideFullscreenBackgroundColor",
                                listOf("I"),
                                "I"
                            )
                        ),
                        BuilderInstruction11x(Opcode.MOVE_RESULT, colorRegister)
                    )
                )
            )
        )
        return true
    }

    // ------------------------------------------------------------------
    // Rolling number animations
    // ------------------------------------------------------------------

    private fun hookRollingNumbers(context: BytecodeContext): Boolean {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "V") continue
                if (method.parameterTypes.map { it.toString() } != listOf("Landroid/graphics/Bitmap;")) continue
                val impl = method.implementation ?: continue
                val instructions = impl.instructions.toList()
                if (instructions.none {
                        val ref = (it as? ReferenceInstruction)?.reference
                        ref.toString().contains("Landroid/text/style/ImageSpan;")
                    }
                ) continue
                if (instructions.none { instructionMethod(it)?.name == "setText" }) continue
                val localCount = localRegisterCount(method)
                if (localCount < 1) return false
                val holderField = classDef.fields.firstOrNull {
                    !it.type.startsWith("Landroid") &&
                        !it.type.startsWith("Ljava") &&
                        it.type.startsWith("L")
                } ?: continue
                val holderClass = context.findClassByType(holderField.type) ?: continue
                val stringField = holderClass.fields.firstOrNull {
                    it.type == "Ljava/lang/String;"
                } ?: continue
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                val mutableImpl = mutable.implementation ?: return false
                val original = mutableImpl.newLabelForIndex(0)
                val reg = 0
                val p0 = mutableImpl.registerCount - 2
                val holderFieldRef = ImmutableFieldReference(
                    classDef.type,
                    holderField.name,
                    holderField.type
                )
                val stringFieldRef = ImmutableFieldReference(
                    holderField.type,
                    stringField.name,
                    stringField.type
                )
                val injected = listOf(
                    BuilderInstruction35c(
                        Opcode.INVOKE_STATIC,
                        0,
                        0, 0, 0, 0, 0,
                        helperRef(
                            "shouldDisableRollingNumberAnimations",
                            emptyList(),
                            "Z"
                        )
                    ),
                    BuilderInstruction11x(Opcode.MOVE_RESULT, reg),
                    BuilderInstruction21t(Opcode.IF_EQZ, reg, original),
                    BuilderInstruction22c(
                        Opcode.IGET_OBJECT,
                        reg,
                        p0,
                        holderFieldRef
                    ),
                    BuilderInstruction22c(
                        Opcode.IGET_OBJECT,
                        reg,
                        reg,
                        stringFieldRef
                    ),
                    invokeVirtualTwo(
                        p0,
                        reg,
                        ImmutableMethodReference(
                            "Landroid/widget/TextView;",
                            "setText",
                            listOf("Ljava/lang/CharSequence;"),
                            "V"
                        )
                    ),
                    BuilderInstruction10x(Opcode.RETURN_VOID)
                )
                injected.forEachIndexed { offset, instruction ->
                    mutable.insertInstruction(offset, instruction)
                }
                return true
            }
        }
        return false
    }

    // ------------------------------------------------------------------
    // Double tap chapter skip
    // ------------------------------------------------------------------

    private fun hookDoubleTapChapters(context: BytecodeContext): Boolean {
        var patched = false
        for (classDef in context.classes) {
            val ctor = classDef.methods.firstOrNull {
                it.name == "<init>" &&
                    it.parameterTypes.map { p -> p.toString() } ==
                    listOf("Landroid/view/MotionEvent;", "I", "Z", "Lj$/time/Duration;") &&
                    it.implementation != null
            } ?: continue
            wrapBooleanParameter(
                context,
                classDef,
                ctor,
                parameterIndex = 2,
                helper = "disableDoubleTapChapters"
            )
            patched = true
            val seekSource = classDef.methods.firstOrNull { method ->
                method.returnType.startsWith("L") &&
                    method.parameterTypes.map { p -> p.toString() } == listOf("Z") &&
                    method.implementation?.instructions?.any { it.opcode == Opcode.SGET_OBJECT } == true &&
                    method.implementation?.instructions?.any { it.opcode == Opcode.RETURN_OBJECT } == true
            }
            if (seekSource != null) {
                wrapBooleanParameter(
                    context,
                    classDef,
                    seekSource,
                    parameterIndex = 0,
                    helper = "disableDoubleTapChapters"
                )
            }
        }
        return patched
    }

    private fun wrapBooleanParameter(
        context: BytecodeContext,
        classDef: ClassDef,
        method: Method,
        parameterIndex: Int,
        helper: String
    ) {
        val impl = method.implementation ?: return
        val reg = parameterRegisters(method).getOrNull(parameterIndex) ?: return
        applyInsertions(
            context,
            classDef,
            method,
            listOf(
                Insertion(
                    0,
                    listOf(
                        invokeStaticSingle(
                            reg,
                            helperRef(helper, listOf("Z"), "Z")
                        ),
                        BuilderInstruction11x(Opcode.MOVE_RESULT, reg)
                    )
                )
            )
        )
    }

    // ------------------------------------------------------------------
    // Player popup panels
    // ------------------------------------------------------------------

    private fun hookPopupPanels(context: BytecodeContext): Boolean {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val impl = method.implementation ?: continue
                val parameters = method.parameterTypes.map { it.toString() }
                if (method.returnType != "L" && !method.returnType.startsWith("L")) continue
                if (parameters.size != 4) continue
                if (parameters[2] != "Z" || parameters[3] != "Z") continue
                val hasString = impl.instructions.any {
                    instructionString(it)?.startsWith(
                        "EngagementPanelController: cannot show EngagementPanel before"
                    ) == true
                }
                if (!hasString) continue
                val localCount = localRegisterCount(method)
                if (localCount < 1) return false
                val autoFlagReg = parameterRegisters(method).getOrNull(3) ?: return false
                val mutable = try {
                    SettingsRuntime.mutableMethod(context, classDef, method)
                } catch (error: Throwable) {
                    val mutableClass = (context.findClassByType(classDef.type)
                        as? dev.appforge.patcher.bytecode.MutableClassDef)
                        ?: context.proxy(classDef)
                    (mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods)
                        .firstOrNull {
                            it.name == method.name &&
                                it.returnType == method.returnType &&
                                it.original.parameterTypes.map { p -> p.toString() } ==
                                method.parameterTypes.map { p -> p.toString() }
                        } ?: throw error
                }
                val mutableImpl = mutable.implementation ?: return false
                val original = mutableImpl.newLabelForIndex(0)
                val reg = 0
                val injected = listOf(
                    invokeStaticSingle(
                        autoFlagReg,
                        helperRef(
                            "shouldBlockPlayerPopupPanel",
                            listOf("Z"),
                            "Z"
                        )
                    ),
                    BuilderInstruction11x(Opcode.MOVE_RESULT, reg),
                    BuilderInstruction21t(Opcode.IF_EQZ, reg, original),
                    BuilderInstruction11n(Opcode.CONST_4, reg, 0),
                    BuilderInstruction11x(Opcode.RETURN_OBJECT, reg)
                )
                injected.forEachIndexed { offset, instruction ->
                    mutable.insertInstruction(offset, instruction)
                }
                return true
            }
        }
        return false
    }

    // ------------------------------------------------------------------
    // Playback state hook: loop video + exit fullscreen at end
    // ------------------------------------------------------------------

    private fun hookPlaybackState(context: BytecodeContext): Boolean {
        val enumType = findPlaybackStateEnum(context) ?: return false
        var targetClass: ClassDef? = null
        var targetMethod: Method? = null
        var bestSize = 0
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "V") continue
                if (method.parameterTypes.map { it.toString() } != listOf(enumType)) continue
                val impl = method.implementation ?: continue
                val size = impl.instructions.count()
                if (size > bestSize) {
                    bestSize = size
                    targetClass = classDef
                    targetMethod = method
                }
            }
        }
        if (bestSize < 30) return false
        val classDef = targetClass ?: return false
        val method = targetMethod ?: return false
        val impl = method.implementation ?: return false
        val paramRegs = parameterRegisters(method)
        val stateReg = paramRegs.getOrNull(0) ?: return false
        var totalParamWords = 1
        for (type in method.parameterTypes) {
            totalParamWords += if (type.toString() == "J" || type.toString() == "D") 2 else 1
        }
        val thisReg = impl.registerCount - totalParamWords
        val playMethodName = classDef.methods.firstOrNull { candidate ->
            candidate.implementation?.instructions?.any {
                instructionString(it) == "play() called when the player wasn't loaded."
            } == true
        }?.name ?: ""
        if (localRegisterCount(method) < 1) return false
        val nameReg = thisReg - 1
        val hookInstructions = mutableListOf<BuilderInstruction>()
        hookInstructions += BuilderInstruction21c(
            Opcode.CONST_STRING,
            nameReg,
            ImmutableStringReference(playMethodName)
        )
        hookInstructions += invokeStaticRegisters(
            listOf(nameReg, thisReg, stateReg),
            helperRef(
                "onPlayerPlaybackState",
                listOf("Ljava/lang/String;", "Ljava/lang/Object;", "Ljava/lang/Object;"),
                "V"
            )
        )
        applyInsertions(
            context,
            classDef,
            method,
            listOf(Insertion(0, hookInstructions))
        )
        return true
    }

    private fun findPlaybackStateEnum(context: BytecodeContext): String? {
        for (classDef in context.classes) {
            if (classDef.superclass != "Ljava/lang/Enum;") continue
            val strings = mutableSetOf<String>()
            for (method in classDef.methods) {
                val impl = method.implementation ?: continue
                for (instruction in impl.instructions) {
                    instructionString(instruction)?.let { strings += it }
                }
            }
            if ("PLAYBACK_PENDING" in strings &&
                "PLAYBACK_LOADED" in strings &&
                "VIDEO_PLAYING" in strings &&
                "ENDED" in strings &&
                "INTERSTITIAL_REQUESTED" in strings &&
                "INTERSTITIAL_PLAYING" in strings
            ) {
                return classDef.type
            }
        }
        return null
    }

    // ------------------------------------------------------------------
    // Video id capture (playback start descriptor)
    // ------------------------------------------------------------------

    private fun hookVideoIdGetter(context: BytecodeContext): Boolean {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val impl = method.implementation ?: continue
                if (impl.instructions.none {
                        instructionString(it) == "PLAYBACK_START_DESCRIPTOR_MUTATOR"
                    }
                ) continue
                val descriptorType = method.parameterTypes.firstOrNull()?.toString() ?: continue
                var current = context.findClassByType(descriptorType)
                var depth = 0
                while (current != null && depth < 8) {
                    val getter = current.methods.firstOrNull {
                        it.name == "v" && it.returnType == "Ljava/lang/String;" &&
                            it.parameterTypes.isEmpty() && it.implementation != null
                    }
                    if (getter != null) {
                        val insertions = mutableListOf<Insertion>()
                        val instructions = getter.implementation!!.instructions.toList()
                        for ((index, instruction) in instructions.withIndex()) {
                            if (instruction.opcode != Opcode.RETURN_OBJECT) continue
                            val reg = (instruction as OneRegisterInstruction).registerA
                            insertions += Insertion(
                                index,
                                listOf(
                                    invokeStaticSingle(
                                        reg,
                                        helperRef(
                                            "onVideoId",
                                            listOf("Ljava/lang/String;"),
                                            "Ljava/lang/String;"
                                        )
                                    ),
                                    BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, reg)
                                )
                            )
                        }
                        if (insertions.isNotEmpty()) {
                            applyInsertions(context, current, getter, insertions)
                            return true
                        }
                    }
                    current = current.superclass?.let { context.findClassByType(it) }
                    depth++
                }
            }
        }
        return false
    }

    // ------------------------------------------------------------------
    // External downloader override
    // ------------------------------------------------------------------

    private fun hookExternalDownloader(context: BytecodeContext): Boolean {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "V") continue
                val impl = method.implementation ?: continue
                if (impl.instructions.none {
                        instructionString(it)?.startsWith("Object is not an offlineable video") == true
                    }
                ) continue
                val params = method.parameterTypes.map { it.toString() }
                val stringIndex = if (params.size > 2 && params[2] == "Ljava/lang/String;") {
                    2
                } else {
                    params.indexOf("Ljava/lang/String;")
                }
                if (stringIndex < 0) continue
                val localCount = localRegisterCount(method)
                if (localCount < 1) return false
                val videoIdReg = parameterRegisters(method).getOrNull(stringIndex) ?: return false
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                val mutableImpl = mutable.implementation ?: return false
                val original = mutableImpl.newLabelForIndex(0)
                val reg = 0
                val injected = listOf(
                    invokeStaticSingle(
                        videoIdReg,
                        helperRef(
                            "inAppDownloadButtonOnClick",
                            listOf("Ljava/lang/String;"),
                            "Z"
                        )
                    ),
                    BuilderInstruction11x(Opcode.MOVE_RESULT, reg),
                    BuilderInstruction21t(Opcode.IF_EQZ, reg, original),
                    BuilderInstruction10x(Opcode.RETURN_VOID)
                )
                injected.forEachIndexed { offset, instruction ->
                    mutable.insertInstruction(offset, instruction)
                }
                return true
            }
        }
        return false
    }

    // ------------------------------------------------------------------
    // End screen cards / suggested video
    // ------------------------------------------------------------------

    private fun hookEndScreenCards(context: BytecodeContext): Boolean {
        val targets = listOf(
            PlayerResourceIds.endScreenCircle to false,
            PlayerResourceIds.endScreenIcon to false,
            PlayerResourceIds.endScreenVideo to true
        )
        var patched = false
        for ((id, isVideo) in targets) {
            if (id == null) continue
            for (classDef in context.classes) {
                for (method in classDef.methods) {
                    if (method.returnType != "Landroid/view/View;") continue
                    val impl = method.implementation ?: continue
                    val instructions = impl.instructions.toList()
                    if (instructions.none { instructionLiteral(it) == id.toLong() }) continue
                    val insertions = mutableListOf<Insertion>()
                    for ((index, instruction) in instructions.withIndex()) {
                        if (instruction.opcode != Opcode.RETURN_OBJECT) continue
                        val reg = (instruction as OneRegisterInstruction).registerA
                        val calls = mutableListOf(
                            invokeStaticSingle(
                                reg,
                                helperRef(
                                    "hideEndScreenCardView",
                                    listOf("Landroid/view/View;"),
                                    "V"
                                )
                            )
                        )
                        if (isVideo) {
                            calls += invokeStaticSingle(
                                reg,
                                helperRef(
                                    "hideEndScreenSuggestedVideoView",
                                    listOf("Landroid/view/View;"),
                                    "V"
                                )
                            )
                        }
                        insertions += Insertion(index, calls)
                    }
                    if (insertions.isNotEmpty()) {
                        applyInsertions(context, classDef, method, insertions)
                        patched = true
                    }
                }
            }
        }
        return patched
    }

    // ------------------------------------------------------------------
    // Miniplayer
    // ------------------------------------------------------------------

    private fun hookMiniplayer(context: BytecodeContext): Boolean {
        var patched = false
        val flagMap = mapOf(
            45628823L to "getMiniplayerDoubleTapAction",
            45628752L to "getMiniplayerDragAndDrop",
            45630429L to "getModernMiniplayerOverride",
            45622882L to "getModernFeatureFlagsActiveOverride",
            45652224L to "getRoundedCorners",
            45658112L to "getHorizontalDrag",
            45644360L to "getMaximizeAnimation"
        )
        val constructor = findMiniplayerConstructor(context)
        if (constructor != null) {
            val (classDef, method) = constructor
            val insertions = mutableListOf<Insertion>()
            val instructions = method.implementation!!.instructions.toList()
            // Modern miniplayer type override on the first IPUT int.
            val firstIntIput = instructions.indexOfFirst { instruction ->
                instruction.opcode == Opcode.IPUT &&
                    (instruction as? ReferenceInstruction)?.reference
                        .let { it is FieldReference && it.type == "I" }
            }
            if (firstIntIput >= 0) {
                val reg = (instructions[firstIntIput] as com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction).registerA
                insertions += Insertion(
                    firstIntIput,
                    listOf(
                        invokeStaticSingle(
                            reg,
                            helperRef(
                                "getModernMiniplayerOverrideType",
                                listOf("I"),
                                "I"
                            )
                        ),
                        BuilderInstruction11x(Opcode.MOVE_RESULT, reg)
                    )
                )
            }
            for ((literal, helper) in flagMap) {
                val literalIndex = instructions.indexOfFirst {
                    instructionLiteral(it) == literal
                }
                if (literalIndex < 0) continue
                val moveIndex = instructions.withIndex()
                    .firstOrNull {
                        it.index > literalIndex &&
                            it.index <= literalIndex + 8 &&
                            it.value.opcode == Opcode.MOVE_RESULT
                    }?.index ?: continue
                val reg = (instructions[moveIndex] as OneRegisterInstruction).registerA
                insertions += Insertion(
                    moveIndex + 1,
                    listOf(
                        invokeStaticSingle(
                            reg,
                            helperRef(helper, listOf("Z"), "Z")
                        ),
                        BuilderInstruction11x(Opcode.MOVE_RESULT, reg)
                    )
                )
            }
            val sizeLiteralIndex = instructions.indexOfFirst {
                instructionLiteral(it) == 45640023L
            }
            if (sizeLiteralIndex >= 0) {
                val longToIntIndex = instructions.withIndex()
                    .firstOrNull {
                        it.index > sizeLiteralIndex &&
                            it.index <= sizeLiteralIndex + 10 &&
                            it.value.opcode == Opcode.LONG_TO_INT
                    }?.index
                if (longToIntIndex != null) {
                    val reg = (instructions[longToIntIndex] as OneRegisterInstruction).registerA
                    insertions += Insertion(
                        longToIntIndex + 1,
                        listOf(
                            invokeStaticSingle(
                                reg,
                                helperRef(
                                    "getMiniplayerDefaultSize",
                                    listOf("I"),
                                    "I"
                                )
                            ),
                            BuilderInstruction11x(Opcode.MOVE_RESULT, reg)
                        )
                    )
                }
            }
            if (insertions.isNotEmpty()) {
                applyInsertions(context, classDef, method, insertions)
                patched = true
            }
            // Wrap boolean returns of miniplayer flag getters a()/b().
            for (flagMethod in classDef.methods) {
                if (flagMethod.returnType != "Z" || flagMethod.implementation == null) continue
                val returns = flagMethod.implementation!!.instructions.withIndex()
                    .filter { it.value.opcode == Opcode.RETURN }
                val returnInsertions = returns.map { (index, instruction) ->
                    val reg = (instruction as OneRegisterInstruction).registerA
                    Insertion(
                        index,
                        listOf(
                            invokeStaticSingle(
                                reg,
                                helperRef(
                                    "getModernMiniplayerOverride",
                                    listOf("Z"),
                                    "Z"
                                )
                            ),
                            BuilderInstruction11x(Opcode.MOVE_RESULT, reg)
                        )
                    )
                }
                if (returnInsertions.isNotEmpty()) {
                    applyInsertions(context, classDef, flagMethod, returnInsertions)
                    patched = true
                }
            }
        }

        // Miniplayer on-close handler flag (45657015).
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "Z") continue
                val impl = method.implementation ?: continue
                val instructions = impl.instructions.toList()
                if (instructions.none { instructionLiteral(it) == 45657015L }) continue
                val insertions = mutableListOf<Insertion>()
                for ((index, instruction) in instructions.withIndex()) {
                    if (instruction.opcode != Opcode.RETURN) continue
                    val reg = (instruction as OneRegisterInstruction).registerA
                    insertions += Insertion(
                        index,
                        listOf(
                            invokeStaticSingle(
                                reg,
                                helperRef(
                                    "getMiniplayerOnCloseHandler",
                                    listOf("Z"),
                                    "Z"
                                )
                            ),
                            BuilderInstruction11x(Opcode.MOVE_RESULT, reg)
                        )
                    )
                }
                if (insertions.isNotEmpty()) {
                    applyInsertions(context, classDef, method, insertions)
                    patched = true
                }
            }
        }

        // Modern miniplayer view class (player_overlay_modern_mini_player_controls).
        val viewClass = findModernMiniplayerViewClass(context)
        if (viewClass != null) {
            val idHelpers = listOf(
                PlayerResourceIds.miniExpand to "hideMiniplayerExpandClose",
                PlayerResourceIds.miniClose to "hideMiniplayerExpandClose",
                PlayerResourceIds.miniAction to "hideMiniplayerActionButton",
                PlayerResourceIds.miniRewind to "hideMiniplayerRewindForward",
                PlayerResourceIds.miniForward to "hideMiniplayerRewindForward",
                PlayerResourceIds.scrimOverlay to "adjustMiniplayerOpacity"
            )
            for ((id, helper) in idHelpers) {
                if (id == null) continue
                for (method in viewClass.methods) {
                    val impl = method.implementation ?: continue
                    val instructions = impl.instructions.toList()
                    val literalIndex = instructions.indexOfFirst {
                        instructionLiteral(it) == id.toLong()
                    }
                    if (literalIndex < 0) continue
                    var viewIndex = -1
                    var needsViewCast = false
                    for (index in literalIndex + 1 until minOf(instructions.size, literalIndex + 12)) {
                        val instruction = instructions[index]
                        if (instruction.opcode == Opcode.CHECK_CAST &&
                            (instruction as? ReferenceInstruction)?.reference
                                ?.toString()?.endsWith("Landroid/widget/ImageView;") == true
                        ) {
                            viewIndex = index
                            break
                        }
                        if (instruction.opcode == Opcode.MOVE_RESULT_OBJECT) {
                            viewIndex = index
                            needsViewCast = true
                            break
                        }
                    }
                    if (viewIndex < 0) continue
                    val reg = (instructions[viewIndex] as OneRegisterInstruction).registerA
                    val call = mutableListOf<BuilderInstruction>()
                    if (needsViewCast) {
                        call += BuilderInstruction21c(
                            Opcode.CHECK_CAST,
                            reg,
                            ImmutableTypeReference("Landroid/view/View;")
                        )
                    }
                    call += invokeStaticSingle(
                        reg,
                        helperRef(helper, listOf("Landroid/view/View;"), "V")
                    )
                    applyInsertions(
                        context,
                        viewClass,
                        method,
                        listOf(Insertion(viewIndex + 1, call))
                    )
                    patched = true
                }
            }
            // Hide miniplayer subtexts when TextView children are added.
            for (method in viewClass.methods) {
                if (method.returnType != "V") continue
                if (method.parameterTypes.map { it.toString() } != listOf("Landroid/view/View;")) continue
                if (method.implementation == null) continue
                val reg = parameterRegisters(method).getOrNull(0) ?: continue
                applyInsertions(
                    context,
                    viewClass,
                    method,
                    listOf(
                        Insertion(
                            0,
                            listOf(
                                invokeStaticSingle(
                                    reg,
                                    helperRef(
                                        "hideMiniplayerSubTexts",
                                        listOf("Landroid/view/View;"),
                                        "V"
                                    )
                                )
                            )
                        )
                    )
                )
                patched = true
            }
        }
        return patched
    }

    private fun findMiniplayerConstructor(context: BytecodeContext): Pair<ClassDef, Method>? {
        val keys = setOf(
            45623000L, 45628752L, 45630429L, 45628823L,
            45652224L, 45658112L, 45644360L, 45640023L
        )
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.name != "<init>" || method.implementation == null) continue
                val literals = method.implementation!!.instructions.mapNotNull {
                    instructionLiteral(it)
                }.toSet()
                if (keys.count { it in literals } >= 4) {
                    return classDef to method
                }
            }
        }
        return null
    }

    private fun findModernMiniplayerViewClass(context: BytecodeContext): ClassDef? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "Ljava/lang/String;") continue
                val impl = method.implementation ?: continue
                if (impl.instructions.any {
                        instructionString(it) == "player_overlay_modern_mini_player_controls"
                    }
                ) {
                    return classDef
                }
            }
        }
        return null
    }

    // ------------------------------------------------------------------
    // Insertion / bytecode helpers
    // ------------------------------------------------------------------

    private fun applyInsertions(
        context: BytecodeContext,
        classDef: ClassDef,
        method: Method,
        insertions: List<Insertion>
    ) {
        val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
        val mutableImpl = mutable.implementation
            ?: throw PatchException("${method.name} has no body")
        // Labels must be created against the original instruction indices before
        // inserting anything, and insertions applied from highest to lowest.
        val grouped = insertions
            .groupBy { it.index }
            .toSortedMap(compareByDescending { it })
        for ((index, list) in grouped) {
            var offset = 0
            for (insertion in list) {
                for (instruction in insertion.instructions) {
                    mutable.insertInstruction(index + offset, instruction)
                    offset++
                }
            }
        }
    }

    private fun helperRef(
        name: String,
        parameters: List<String>,
        returnType: String
    ): ImmutableMethodReference = ImmutableMethodReference(
        HELPER_CLASS,
        name,
        parameters,
        returnType
    )

    private fun invokeStaticSingle(register: Int, reference: MethodReference): BuilderInstruction =
        BuilderInstruction3rc(
            Opcode.INVOKE_STATIC_RANGE,
            register,
            1,
            reference
        )

    private fun invokeStaticRegisters(
        registers: List<Int>,
        reference: MethodReference
    ): BuilderInstruction {
        if (registers.size <= 5 && registers.all { it in 0..15 }) {
            val padded = registers + List(5 - registers.size) { 0 }
            return BuilderInstruction35c(
                Opcode.INVOKE_STATIC,
                registers.size,
                padded[0],
                padded[1],
                padded[2],
                padded[3],
                padded[4],
                reference
            )
        }
        val sorted = registers.sorted()
        val start = sorted.first()
        for (index in sorted.indices) {
            if (sorted[index] != start + index) {
                throw PatchException("Non-contiguous registers for helper invoke")
            }
        }
        return BuilderInstruction3rc(
            Opcode.INVOKE_STATIC_RANGE,
            start,
            registers.size,
            reference
        )
    }

    private fun invokeVirtualTwo(
        first: Int,
        second: Int,
        reference: MethodReference
    ): BuilderInstruction {
        if (first in 0..15 && second in 0..15) {
            return BuilderInstruction35c(
                Opcode.INVOKE_VIRTUAL,
                2,
                first,
                second,
                0, 0, 0,
                reference
            )
        }
        val start = minOf(first, second)
        if (maxOf(first, second) != start + 1) {
            throw PatchException("Non-contiguous registers for virtual invoke")
        }
        return BuilderInstruction3rc(
            Opcode.INVOKE_VIRTUAL_RANGE,
            start,
            2,
            reference
        )
    }

    private fun instructionLiteral(instruction: Instruction): Long? {
        return when (instruction) {
            is WideLiteralInstruction -> instruction.wideLiteral
            is NarrowLiteralInstruction -> instruction.narrowLiteral.toLong()
            else -> null
        }
    }

    private fun instructionString(instruction: Instruction): String? {
        val reference = (instruction as? ReferenceInstruction)?.reference
        return (reference as? StringReference)?.string
    }

    private fun instructionMethod(instruction: Instruction): MethodReference? {
        val reference = (instruction as? ReferenceInstruction)?.reference
        return reference as? MethodReference
    }

    private fun firstMoveResultObject(
        instructions: List<Instruction>,
        start: Int
    ): Int {
        for (index in start until minOf(instructions.size, start + 8)) {
            if (instructions[index].opcode == Opcode.MOVE_RESULT_OBJECT) return index
        }
        return -1
    }

    private fun firstIputObject(instructions: List<Instruction>, start: Int): Int {
        for (index in start until minOf(instructions.size, start + 6)) {
            if (instructions[index].opcode == Opcode.IPUT_OBJECT) return index
        }
        return -1
    }

    private fun invokeRegisters(instruction: Instruction): List<Int> {
        val five = instruction as? FiveRegisterInstruction
        if (five != null) {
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
        val range = instruction as? RegisterRangeInstruction ?: return emptyList()
        val start = range.startRegister
        return (start until start + range.registerCount).toList()
    }

    private fun localRegisterCount(method: Method): Int {
        val implementation = method.implementation ?: return 0
        var parameterWords = if ((method.accessFlags and AccessFlags.STATIC.value) != 0) 0 else 1
        for (parameter in method.parameterTypes) {
            parameterWords += if (parameter == "J" || parameter == "D") 2 else 1
        }
        return implementation.registerCount - parameterWords
    }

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

    companion object {
        private const val HELPER_CLASS = "Ldev/appforge/settings/AppForgePlayer;"
        const val OPTION_IN_APP_DOWNLOADER = "download_in_app"
        val DEFAULT_OPTIONS = setOf(OPTION_IN_APP_DOWNLOADER)

        val ALL_SETTING_KEYS = listOf(
            "player_disable_ambient_mode_in_fullscreen",
            "player_disable_double_tap_chapter_skip",
            "player_disable_rolling_number_animations",
            "player_enable_loop_video",
            "player_exit_fullscreen_at_end_of_video",
            "player_hide_autoplay_button",
            "player_hide_captions_button",
            "player_hide_cast_button",
            "player_hide_channel_bar",
            "player_hide_channel_watermark",
            "player_hide_collapse_button",
            "player_hide_crowdfunding_box",
            "player_hide_emergency_boxes",
            "player_hide_end_screen_cards",
            "player_hide_end_screen_suggested_video",
            "player_hide_fullscreen_button",
            "player_hide_info_cards",
            "player_hide_info_panels",
            "player_hide_join_button",
            "player_hide_live_chat_replay_button",
            "player_hide_medical_panels",
            "player_hide_player_controls_background",
            "player_hide_player_popup_panels",
            "player_hide_previous_next_buttons",
            "player_hide_quick_actions",
            "player_hide_related_videos",
            "player_hide_related_videos_overlay",
            "player_hide_subscribers_guidelines",
            "player_hide_timed_reactions",
            "player_hide_video_title",
            "player_open_videos_in_fullscreen_portrait",
            "player_overlay_opacity",
            "player_show_copy_timestamp_url_button",
            "player_show_copy_video_url_button",
            "player_show_loop_video_button",
            "player_show_speed_dialog_button",
            "player_show_video_quality_button",
            "player_disable_like_subscribe_glow",
            "player_hide_comments_button",
            "player_hide_download_button",
            "player_hide_like_dislike_button",
            "player_hide_remix_button",
            "player_hide_save_button",
            "player_hide_share_button",
            "player_hide_ai_chat_summary",
            "player_hide_ai_comments_summary",
            "player_hide_channel_guidelines",
            "player_hide_comments_by_members_header",
            "player_hide_comments_section",
            "player_hide_comments_section_in_home_feed",
            "player_hide_community_guidelines",
            "player_hide_comments_create_a_short_button",
            "player_hide_comments_emoji_and_timestamp_buttons",
            "player_hide_comments_preview_comment",
            "player_hide_comments_thanks_button",
            "player_external_downloader",
            "player_external_downloader_action_button",
            "player_external_downloader_package_name",
            "download_in_app_enabled",
            "download_default_quality",
            "player_hide_flyout_additional_settings",
            "player_hide_flyout_ambient_mode",
            "player_hide_flyout_audio_track",
            "player_hide_flyout_captions",
            "player_hide_flyout_help",
            "player_hide_flyout_listen_with_youtube_music",
            "player_hide_flyout_lock_screen",
            "player_hide_flyout_loop_video",
            "player_hide_flyout_playback_speed",
            "player_hide_flyout_sleep_timer",
            "player_hide_flyout_stable_volume",
            "player_hide_flyout_video_quality",
            "player_hide_flyout_video_quality_footer",
            "player_hide_flyout_watch_in_vr",
            "player_disable_haptics_chapters",
            "player_disable_haptics_precise_seeking",
            "player_disable_haptics_seek_undo",
            "player_disable_haptics_tap_and_hold",
            "player_disable_haptics_zoom",
            "player_miniplayer_type",
            "player_disable_miniplayer_drag_and_drop",
            "player_disable_miniplayer_horizontal_drag",
            "player_disable_miniplayer_rounded_corners",
            "player_hide_miniplayer_subtexts",
            "player_hide_miniplayer_overlay_buttons",
            "player_miniplayer_initial_size",
            "player_miniplayer_opacity",
            "player_hide_description_ai_summary",
            "player_hide_description_ask",
            "player_hide_description_attributes",
            "player_hide_description_chapters",
            "player_hide_description_course_progress",
            "player_hide_description_explore",
            "player_hide_description_explore_podcast",
            "player_hide_description_explore_course",
            "player_hide_description_featured_links",
            "player_hide_description_featured_places",
            "player_hide_description_featured_videos",
            "player_hide_description_gaming",
            "player_hide_description_how_this_was_made",
            "player_hide_description_hype_points",
            "player_hide_description_info_cards",
            "player_hide_description_key_concepts",
            "player_hide_description_music",
            "player_hide_description_quizzes",
            "player_hide_description_subscribe_button",
            "player_hide_description_transcript"
        )
    }
}
