package dev.appforge.patches.youtube.shorts

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.ad.HideAdsPatch
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Shorts
 *
 * Ports the ReVanced Shorts settings page to AppForge Settings:
 * - Autoplay Shorts and Autoplay Shorts background play (loop behaviour hook)
 * - Disable Shorts background play
 * - Hide Shorts in channel / Home / search / Subscriptions / description / history
 *   through the shared Elements/Litho filter used by Hide Ads
 * - Shorts player component hiding (32 independent toggles)
 * - Open Shorts with: Shorts player, Regular player or Regular player fullscreen
 * - Hide the Shorts player navigation bar
 *
 * Targets are located by bytecode shape and stable protocol/enum strings rather
 * than hardcoded obfuscated class names where possible. The approach is
 * inspired by ReVanced's Shorts patches; implementation is independent AppForge
 * code (see README Credits).
 */
@PatchMetadata(
    name = "Shorts",
    description = "Shorts autoplay and background playback controls, hide Shorts in feeds, hide Shorts player components and choose how Shorts open.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class ShortsPatch : BytecodePatch() {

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

        try {
            if (hookAutoplay(context)) {
                hooked++
            } else {
                failures += "autoplay: loop behaviour target not found"
            }
        } catch (error: Throwable) {
            failures += "autoplay: ${error.message ?: error.javaClass.simpleName}"
        }

        try {
            if (hookShortsBackgroundPlayback(context)) {
                hooked++
            } else {
                failures += "background play: target not found"
            }
        } catch (error: Throwable) {
            failures += "background play: ${error.message ?: error.javaClass.simpleName}"
        }

        try {
            if (hookOpenShortsInRegularPlayer(context)) {
                hooked++
            } else {
                failures += "open Shorts with: launcher target not found"
            }
        } catch (error: Throwable) {
            failures += "open Shorts with: ${error.message ?: error.javaClass.simpleName}"
        }

        try {
            if (hookOpenNextVideoFullscreen(context)) {
                hooked++
            } else {
                failures += "open Shorts with: fullscreen target not found"
            }
        } catch (error: Throwable) {
            failures += "fullscreen: ${error.message ?: error.javaClass.simpleName}"
        }

        try {
            if (hookPivotBarSelection(context)) {
                hooked++
            } else {
                failures += "navigation bar: PivotBar selection target not found"
            }
        } catch (error: Throwable) {
            failures += "navigation bar: ${error.message ?: error.javaClass.simpleName}"
        }

        try {
            if (hookSearchResults(context)) {
                hooked++
            } else {
                failures += "search state: SearchResultsFragment target not found"
            }
        } catch (error: Throwable) {
            failures += "search state: ${error.message ?: error.javaClass.simpleName}"
        }

        if (hooked == 0) {
            throw PatchException(
                "Could not patch any Shorts target in this YouTube version" +
                    if (failures.isEmpty()) "" else ": " + failures.joinToString("; ")
            )
        }

        for (key in ALL_SETTING_KEYS) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    // ---------------------------------------------------------------------
    // Autoplay Shorts: REEL_LOOP_BEHAVIOR override
    // ---------------------------------------------------------------------

    private fun hookAutoplay(context: BytecodeContext): Boolean {
        val loopEnum = findLoopBehaviorEnum(context) ?: return false
        val target = findLoopBehaviorMethod(context, loopEnum.type) ?: return false
        val classDef = context.findClassByType(target.definingClass) ?: return false
        val instructions = target.implementation?.instructions?.toList() ?: return false
        val returns = instructions.withIndex().filter {
            it.value.opcode == Opcode.RETURN_OBJECT
        }
        if (returns.isEmpty()) return false
        val mutable = SettingsRuntime.mutableMethod(context, classDef, target)
        val helper = ImmutableMethodReference(
            HELPER_CLASS,
            "overrideLoopBehavior",
            listOf("Ljava/lang/Object;"),
            "Ljava/lang/Object;"
        )
        val castType = ImmutableTypeReference(loopEnum.type)
        for ((index, instruction) in returns.sortedByDescending { it.index }) {
            val register = (instruction as? OneRegisterInstruction)?.registerA ?: continue
            mutable.insertInstruction(index, invokeStaticSingle(register, helper))
            mutable.insertInstruction(
                index + 1,
                BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, register)
            )
            mutable.insertInstruction(
                index + 2,
                BuilderInstruction21c(Opcode.CHECK_CAST, register, castType)
            )
        }
        return true
    }

    private fun findLoopBehaviorEnum(context: BytecodeContext): ClassDef? {
        for (classDef in context.classes) {
            if (!classDef.type.startsWith("L")) continue
            val strings = mutableSetOf<String>()
            for (method in classDef.methods) {
                val implementation = method.implementation ?: continue
                for (instruction in implementation.instructions) {
                    instructionString(instruction)?.let { strings += it }
                }
            }
            if ("REEL_LOOP_BEHAVIOR_UNKNOWN" in strings &&
                "REEL_LOOP_BEHAVIOR_SINGLE_PLAY" in strings &&
                "REEL_LOOP_BEHAVIOR_REPEAT" in strings
            ) {
                return classDef
            }
        }
        return null
    }

    private fun findLoopBehaviorMethod(
        context: BytecodeContext,
        enumType: String
    ): Method? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != enumType) continue
                if ((method.accessFlags and AccessFlags.STATIC.value) != 0) continue
                if (method.parameterTypes.size != 1) continue
                if (!method.parameterTypes[0].toString().startsWith("L")) continue
                val implementation = method.implementation ?: continue
                val references = implementation.instructions.mapNotNull {
                    instructionMethod(it)
                }
                if (references.any {
                        it.definingClass == enumType && it.returnType == enumType
                    }
                ) {
                    return method
                }
            }
        }
        return null
    }

    // ---------------------------------------------------------------------
    // Disable Shorts background play
    // ---------------------------------------------------------------------

    private fun hookShortsBackgroundPlayback(context: BytecodeContext): Boolean {
        val target = findShortsBackgroundMethod(context) ?: return false
        val classDef = context.findClassByType(target.definingClass) ?: return false
        val instructions = target.implementation?.instructions?.toList() ?: return false
        val returns = instructions.withIndex().filter {
            it.value.opcode == Opcode.RETURN
        }
        if (returns.isEmpty()) return false
        val mutable = SettingsRuntime.mutableMethod(context, classDef, target)
        val helper = ImmutableMethodReference(
            HELPER_CLASS,
            "allowShortsBackgroundPlayback",
            listOf("Z"),
            "Z"
        )
        for ((index, instruction) in returns.sortedByDescending { it.index }) {
            val register = (instruction as? OneRegisterInstruction)?.registerA ?: continue
            mutable.insertInstruction(index, invokeStaticSingle(register, helper))
            mutable.insertInstruction(
                index + 1,
                BuilderInstruction11x(Opcode.MOVE_RESULT, register)
            )
        }
        return true
    }

    private fun findShortsBackgroundMethod(context: BytecodeContext): Method? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "Z") continue
                if ((method.accessFlags and AccessFlags.STATIC.value) == 0) continue
                if (method.parameterTypes.size != 1) continue
                if (!method.parameterTypes[0].toString().startsWith("L")) continue
                val implementation = method.implementation ?: continue
                var hasLiteral = false
                var hasBooleanField = false
                var hasInvoke = false
                for (instruction in implementation.instructions) {
                    if (instruction is WideLiteralInstruction &&
                        instruction.wideLiteral == 151635310L
                    ) {
                        hasLiteral = true
                    }
                    val reference = (instruction as? ReferenceInstruction)?.reference
                    if (reference is MethodReference) hasInvoke = true
                    if (reference is com.android.tools.smali.dexlib2.iface.reference.FieldReference &&
                        reference.type == "Z"
                    ) {
                        hasBooleanField = true
                    }
                }
                if (hasLiteral && hasBooleanField && !hasInvoke) return method
            }
        }
        return null
    }

    // ---------------------------------------------------------------------
    // Open Shorts with: Shorts player / Regular player / Fullscreen
    // ---------------------------------------------------------------------

    private fun hookOpenShortsInRegularPlayer(context: BytecodeContext): Boolean {
        val target = findShortsLauncherMethod(context) ?: return false
        val classDef = context.findClassByType(target.definingClass) ?: return false
        val descriptorType = target.parameterTypes[0].toString()
        val videoIdGetter = findVideoIdGetter(context, descriptorType) ?: return false
        val implementation = target.implementation ?: return false
        val parameterRegisters = parameterRegisters(target)
        val descriptorRegister = parameterRegisters.getOrNull(0) ?: return false
        val localCount = localRegisterCount(target)
        if (localCount < 2) return false
        val mutable = SettingsRuntime.mutableMethod(context, classDef, target)
        val mutableImpl = mutable.implementation ?: return false
        val continueLabel = mutableImpl.newLabelForIndex(0)
        val hook = listOf(
            invokeVirtualSingle(
                descriptorRegister,
                ImmutableMethodReference(
                    descriptorType,
                    videoIdGetter.name,
                    emptyList(),
                    "Ljava/lang/String;"
                )
            ),
            BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0),
            invokeStaticSingle(
                0,
                ImmutableMethodReference(
                    HELPER_CLASS,
                    "openShortInRegularPlayer",
                    listOf("Ljava/lang/String;"),
                    "Z"
                )
            ),
            BuilderInstruction11x(Opcode.MOVE_RESULT, 1),
            BuilderInstruction21t(Opcode.IF_EQZ, 1, continueLabel),
            BuilderInstruction10x(Opcode.RETURN_VOID)
        )
        hook.forEachIndexed { offset, instruction ->
            mutable.insertInstruction(offset, instruction)
        }
        return true
    }

    private fun findShortsLauncherMethod(context: BytecodeContext): Method? {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "V") continue
                if ((method.accessFlags and AccessFlags.STATIC.value) != 0) continue
                val parameters = method.parameterTypes.map { it.toString() }
                if (parameters.size != 4) continue
                if (!parameters[0].startsWith("L")) continue
                if (parameters[1] != "Ljava/util/Map;") continue
                if (parameters[2] != "J") continue
                if (parameters[3] != "Ljava/lang/String;") continue
                val implementation = method.implementation ?: continue
                val hasMutator = implementation.instructions.any {
                    instructionString(it) == "PLAYBACK_START_DESCRIPTOR_MUTATOR"
                }
                if (!hasMutator) continue
                if (!hasVideoIdGetter(context, parameters[0])) continue
                return method
            }
        }
        return null
    }

    private fun hasVideoIdGetter(context: BytecodeContext, type: String): Boolean =
        findVideoIdGetter(context, type) != null

    private fun findVideoIdGetter(context: BytecodeContext, type: String): Method? {
        var current = context.findClassByType(type)
        var depth = 0
        while (current != null && depth < 8) {
            val method = current.methods.firstOrNull {
                it.name == "v" &&
                    it.returnType == "Ljava/lang/String;" &&
                    it.parameterTypes.isEmpty()
            }
            if (method != null) return method
            current = current.superclass?.let { context.findClassByType(it) }
            depth++
        }
        return null
    }

    private fun hookOpenNextVideoFullscreen(context: BytecodeContext): Boolean {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "V") continue
                val parameters = method.parameterTypes.map { it.toString() }
                if (parameters.size != 2) continue
                if (!parameters[0].startsWith("L")) continue
                if (parameters[1] != "Lj$/util/Optional;" &&
                    parameters[1] != "Ljava/util/Optional;"
                ) {
                    continue
                }
                val implementation = method.implementation ?: continue
                val instructions = implementation.instructions.toList()
                val literals = instructions.mapNotNull {
                    (it as? WideLiteralInstruction)?.wideLiteral
                }
                if (45696390L !in literals) continue
                if (45666112L !in literals && 45677999L !in literals) continue
                val literalIndex = instructions.indexOfFirst {
                    (it as? WideLiteralInstruction)?.wideLiteral == 45696390L
                }
                for (index in literalIndex + 1 until instructions.size - 2) {
                    val invoke = instructions[index]
                    if (invoke.opcode != Opcode.INVOKE_VIRTUAL &&
                        invoke.opcode != Opcode.INVOKE_VIRTUAL_RANGE
                    ) {
                        continue
                    }
                    val reference = instructionMethod(invoke) ?: continue
                    if (reference.returnType != "Z") continue
                    val move = instructions[index + 1]
                    if (move.opcode != Opcode.MOVE_RESULT) continue
                    val branch = instructions[index + 2]
                    if (branch.opcode != Opcode.IF_EQZ &&
                        branch.opcode != Opcode.IF_NEZ
                    ) {
                        continue
                    }
                    if (index + 3 >= instructions.size) continue
                    val afterBranch = instructions[index + 3].opcode
                    if (afterBranch != Opcode.GOTO &&
                        afterBranch != Opcode.GOTO_16 &&
                        afterBranch != Opcode.GOTO_32
                    ) {
                        continue
                    }
                    val register =
                        (move as? OneRegisterInstruction)?.registerA ?: continue
                    val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                    val helper = ImmutableMethodReference(
                        HELPER_CLASS,
                        "shouldNotOpenFullscreen",
                        listOf("Z"),
                        "Z"
                    )
                    mutable.insertInstruction(
                        index + 2,
                        invokeStaticSingle(register, helper)
                    )
                    mutable.insertInstruction(
                        index + 3,
                        BuilderInstruction11x(Opcode.MOVE_RESULT, register)
                    )
                    return true
                }
            }
        }
        return false
    }

    private fun hookSearchResults(context: BytecodeContext): Boolean {
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                val implementation = method.implementation ?: continue
                val strings = implementation.instructions.mapNotNull {
                    instructionString(it)
                }.toSet()
                if ("search_cache_key" !in strings) continue
                if ("navigation_endpoint_interaction_logging_extension" !in strings) continue
                val mutable = SettingsRuntime.mutableMethod(context, classDef, method)
                mutable.insertInstruction(
                    0,
                    BuilderInstruction35c(
                        Opcode.INVOKE_STATIC,
                        0,
                        0, 0, 0, 0, 0,
                        ImmutableMethodReference(
                            HELPER_CLASS,
                            "markSearchActive",
                            emptyList(),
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
    // Bottom navigation tracking / Hide navigation bar in Shorts
    // ---------------------------------------------------------------------

    private fun hookPivotBarSelection(context: BytecodeContext): Boolean {
        val pivotBar = context.findClassByType(PIVOT_BAR_CLASS) ?: return false
        for (method in pivotBar.methods) {
            if (method.returnType != "V") continue
            if (method.parameterTypes.map { it.toString() } != listOf("I", "Z")) continue
            val instructions = method.implementation?.instructions?.toList() ?: continue
            val setSelectedIndex = instructions.indexOfFirst { instruction ->
                val reference = instructionMethod(instruction) ?: return@indexOfFirst false
                reference.definingClass == "Landroid/view/View;" &&
                    reference.name == "setSelected" &&
                    reference.parameterTypes.map { it.toString() } == listOf("Z")
            }
            if (setSelectedIndex < 0) continue
            val registers = invokeRegisters(instructions[setSelectedIndex])
            if (registers.size < 2) continue
            val mutable = SettingsRuntime.mutableMethod(context, pivotBar, method)
            val helper = ImmutableMethodReference(
                HELPER_CLASS,
                "onNavigationViewSelected",
                listOf("Landroid/view/View;", "Z"),
                "V"
            )
            mutable.insertInstruction(
                setSelectedIndex,
                invokeStaticRegisters(listOf(registers[0], registers[1]), helper)
            )
            return true
        }
        return false
    }

    // ---------------------------------------------------------------------
    // Bytecode helpers
    // ---------------------------------------------------------------------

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
        val start = registers.minOrNull()
            ?: throw PatchException("No registers for helper invoke")
        val sorted = registers.sorted()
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

    private fun instructionString(instruction: Instruction): String? {
        val reference = (instruction as? ReferenceInstruction)?.reference
        return (reference as? StringReference)?.string
    }

    private fun instructionMethod(instruction: Instruction): MethodReference? {
        val reference = (instruction as? ReferenceInstruction)?.reference
        return reference as? MethodReference
    }

    companion object {
        private const val HELPER_CLASS = "Ldev/appforge/settings/AppForgeShorts;"
        private const val PIVOT_BAR_CLASS =
            "Lcom/google/android/libraries/youtube/rendering/ui/pivotbar/PivotBar;"

        const val KEY_SHORTS_AUTOPLAY = "shorts_autoplay"
        const val KEY_SHORTS_AUTOPLAY_BACKGROUND = "shorts_autoplay_background"
        const val KEY_DISABLE_SHORTS_BACKGROUND_PLAYBACK =
            "disable_shorts_background_playback"
        const val KEY_SHORTS_PLAYER_TYPE = "shorts_player_type"
        const val KEY_HIDE_SHORTS_CHANNEL = "hide_shorts_channel"
        const val KEY_HIDE_SHORTS_HOME = "hide_shorts_home"
        const val KEY_HIDE_SHORTS_SEARCH = "hide_shorts_search"
        const val KEY_HIDE_SHORTS_SUBSCRIPTIONS = "hide_shorts_subscriptions"
        const val KEY_HIDE_SHORTS_VIDEO_DESCRIPTION = "hide_shorts_video_description"
        const val KEY_HIDE_SHORTS_HISTORY = "hide_shorts_history"
        const val KEY_HIDE_SHORTS_LIKE_BUTTON = "hide_shorts_like_button"
        const val KEY_HIDE_SHORTS_DISLIKE_BUTTON = "hide_shorts_dislike_button"
        const val KEY_HIDE_SHORTS_COMMENTS_BUTTON = "hide_shorts_comments_button"
        const val KEY_HIDE_SHORTS_SHARE_BUTTON = "hide_shorts_share_button"
        const val KEY_HIDE_SHORTS_REMIX_BUTTON = "hide_shorts_remix_button"
        const val KEY_HIDE_SHORTS_SOUND_BUTTON = "hide_shorts_sound_button"
        const val KEY_HIDE_SHORTS_JOIN_BUTTON = "hide_shorts_join_button"
        const val KEY_HIDE_SHORTS_SUBSCRIBE_BUTTON = "hide_shorts_subscribe_button"
        const val KEY_HIDE_SHORTS_PAUSED_OVERLAY_BUTTONS =
            "hide_shorts_paused_overlay_buttons"
        const val KEY_HIDE_SHORTS_SAVE_SOUND_BUTTON = "hide_shorts_save_sound_button"
        const val KEY_HIDE_SHORTS_USE_SOUND_BUTTON = "hide_shorts_use_sound_button"
        const val KEY_HIDE_SHORTS_USE_TEMPLATE_BUTTON =
            "hide_shorts_use_template_button"
        const val KEY_HIDE_SHORTS_UPCOMING_BUTTON = "hide_shorts_upcoming_button"
        const val KEY_HIDE_SHORTS_EFFECT_BUTTON = "hide_shorts_effect_button"
        const val KEY_HIDE_SHORTS_GREEN_SCREEN_BUTTON =
            "hide_shorts_green_screen_button"
        const val KEY_HIDE_SHORTS_HASHTAG_BUTTON = "hide_shorts_hashtag_button"
        const val KEY_HIDE_SHORTS_LIVE_PREVIEW = "hide_shorts_live_preview"
        const val KEY_HIDE_SHORTS_NEW_POSTS_BUTTON = "hide_shorts_new_posts_button"
        const val KEY_HIDE_SHORTS_SHOP_BUTTON = "hide_shorts_shop_button"
        const val KEY_HIDE_SHORTS_TAGGED_PRODUCTS = "hide_shorts_tagged_products"
        const val KEY_HIDE_SHORTS_SEARCH_SUGGESTIONS =
            "hide_shorts_search_suggestions"
        const val KEY_HIDE_SHORTS_SUPER_THANKS_BUTTON =
            "hide_shorts_super_thanks_button"
        const val KEY_HIDE_SHORTS_STICKERS = "hide_shorts_stickers"
        const val KEY_HIDE_SHORTS_AI_BUTTON = "hide_shorts_ai_button"
        const val KEY_HIDE_SHORTS_AUTO_DUBBED_LABEL =
            "hide_shorts_auto_dubbed_label"
        const val KEY_HIDE_SHORTS_LOCATION_LABEL = "hide_shorts_location_label"
        const val KEY_HIDE_SHORTS_CHANNEL_BAR = "hide_shorts_channel_bar"
        const val KEY_HIDE_SHORTS_INFO_PANEL = "hide_shorts_info_panel"
        const val KEY_HIDE_SHORTS_VIDEO_LINK_LABEL =
            "hide_shorts_video_link_label"
        const val KEY_HIDE_SHORTS_VIDEO_TITLE = "hide_shorts_video_title"
        const val KEY_HIDE_SHORTS_SOUND_METADATA_LABEL =
            "hide_shorts_sound_metadata_label"
        const val KEY_HIDE_SHORTS_NAVIGATION_BAR = "hide_shorts_navigation_bar"

        val MAIN_TOGGLE_KEYS = listOf(
            KEY_SHORTS_AUTOPLAY,
            KEY_SHORTS_AUTOPLAY_BACKGROUND,
            KEY_DISABLE_SHORTS_BACKGROUND_PLAYBACK,
            KEY_HIDE_SHORTS_CHANNEL,
            KEY_HIDE_SHORTS_HOME,
            KEY_HIDE_SHORTS_SEARCH,
            KEY_HIDE_SHORTS_SUBSCRIPTIONS,
            KEY_HIDE_SHORTS_VIDEO_DESCRIPTION,
            KEY_HIDE_SHORTS_HISTORY
        )

        val PLAYER_COMPONENT_KEYS = listOf(
            KEY_HIDE_SHORTS_LIKE_BUTTON,
            KEY_HIDE_SHORTS_DISLIKE_BUTTON,
            KEY_HIDE_SHORTS_COMMENTS_BUTTON,
            KEY_HIDE_SHORTS_SHARE_BUTTON,
            KEY_HIDE_SHORTS_REMIX_BUTTON,
            KEY_HIDE_SHORTS_SOUND_BUTTON,
            KEY_HIDE_SHORTS_JOIN_BUTTON,
            KEY_HIDE_SHORTS_SUBSCRIBE_BUTTON,
            KEY_HIDE_SHORTS_PAUSED_OVERLAY_BUTTONS,
            KEY_HIDE_SHORTS_SAVE_SOUND_BUTTON,
            KEY_HIDE_SHORTS_USE_SOUND_BUTTON,
            KEY_HIDE_SHORTS_USE_TEMPLATE_BUTTON,
            KEY_HIDE_SHORTS_UPCOMING_BUTTON,
            KEY_HIDE_SHORTS_EFFECT_BUTTON,
            KEY_HIDE_SHORTS_GREEN_SCREEN_BUTTON,
            KEY_HIDE_SHORTS_HASHTAG_BUTTON,
            KEY_HIDE_SHORTS_LIVE_PREVIEW,
            KEY_HIDE_SHORTS_NEW_POSTS_BUTTON,
            KEY_HIDE_SHORTS_SHOP_BUTTON,
            KEY_HIDE_SHORTS_TAGGED_PRODUCTS,
            KEY_HIDE_SHORTS_SEARCH_SUGGESTIONS,
            KEY_HIDE_SHORTS_SUPER_THANKS_BUTTON,
            KEY_HIDE_SHORTS_STICKERS,
            KEY_HIDE_SHORTS_AI_BUTTON,
            KEY_HIDE_SHORTS_AUTO_DUBBED_LABEL,
            KEY_HIDE_SHORTS_LOCATION_LABEL,
            KEY_HIDE_SHORTS_CHANNEL_BAR,
            KEY_HIDE_SHORTS_INFO_PANEL,
            KEY_HIDE_SHORTS_VIDEO_LINK_LABEL,
            KEY_HIDE_SHORTS_VIDEO_TITLE,
            KEY_HIDE_SHORTS_SOUND_METADATA_LABEL,
            KEY_HIDE_SHORTS_NAVIGATION_BAR
        )

        val ALL_SETTING_KEYS =
            MAIN_TOGGLE_KEYS + KEY_SHORTS_PLAYER_TYPE + PLAYER_COMPONENT_KEYS
    }
}
