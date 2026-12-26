package dev.appforge.patches.youtube.swipecontrols

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Swipe controls
 *
 * Ports ReVanced Extended's Swipe controls settings page to AppForge Settings:
 * brightness/volume vertical swipes in fullscreen, press to swipe, haptic
 * feedback, brightness save/restore, auto-brightness swipe gesture, overlay
 * style/opacity/colors/text size/timeout, magnitude threshold and volume
 * sensitivity.
 *
 * Runtime behavior lives in `AppForgeSwipeControls.java`, hooked at the start
 * of `MainActivity.dispatchTouchEvent(MotionEvent)` so fullscreen gestures are
 * observed before YouTube's own player touch handling. Independent AppForge
 * implementation inspired by ReVanced Extended's Swipe controls options (see
 * README Credits); no ReVanced code was copied.
 */
@PatchMetadata(
    name = "Swipe controls",
    description = "Swipe controls menu options: fullscreen brightness and volume gestures, press-to-swipe, haptics, brightness save/restore, auto-brightness gesture and swipe overlay styling.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class SwipeControlsPatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        hookDispatchTouchEvent(context)
        for (key in ALL_SETTING_KEYS) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    private fun hookDispatchTouchEvent(context: BytecodeContext) {
        // Locate the main player touch dispatcher anchored on its diagnostic
        // string; it is qhd.s(MotionEvent)Z in 21.23.485. Prefer this over
        // MainActivity.dispatchTouchEvent (which has no local registers and
        // would run our gesture handler after YouTube processed the event).
        var targetClass: com.android.tools.smali.dexlib2.iface.ClassDef? = null
        var targetMethod: com.android.tools.smali.dexlib2.iface.Method? = null
        for (classDef in context.classes) {
            for (method in classDef.methods) {
                if (method.returnType != "Z" ||
                    method.parameterTypes.map { it.toString() } !=
                        listOf("Landroid/view/MotionEvent;") ||
                    method.implementation == null
                ) continue
                val hasAnchor = method.implementation!!.instructions.any { instruction ->
                    (instruction as? com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction)
                        ?.reference
                        ?.let { ref ->
                            ref is com.android.tools.smali.dexlib2.iface.reference.StringReference &&
                                ref.string == "MA.dispatchTouchEvent"
                        } == true
                }
                if (hasAnchor) {
                    targetClass = classDef
                    targetMethod = method
                    break
                }
            }
            if (targetClass != null) break
        }
        val classDef = targetClass
        val method = targetMethod
        if (classDef == null || method == null) {
            throw PatchException("Could not locate YouTube player touch dispatcher")
        }
        val mutableClass = context.proxy(classDef)
        val mutable = (mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods)
            .firstOrNull { candidate ->
                candidate.name == method.name &&
                    candidate.returnType == method.returnType &&
                    candidate.original.parameterTypes.map { it.toString() } ==
                        method.parameterTypes.map { it.toString() }
            } ?: throw PatchException("Could not find mutable YouTube player touch dispatcher")
        val impl = mutable.implementation
            ?: throw PatchException("Player touch dispatcher has no body")
        val paramRegs = parameterRegisters(method)
        val eventReg = paramRegs.getOrNull(0)
            ?: throw PatchException("Player touch dispatcher has no event parameter")
        val localRegisters = impl.registerCount - paramRegs.size - 1
        if (localRegisters < 1) {
            throw PatchException("Player touch dispatcher has too few local registers")
        }
        val reg = 0
        val original = impl.newLabelForIndex(0)
        val helper = ImmutableMethodReference(
            "Ldev/appforge/settings/AppForgeSwipeControls;",
            "onTouchEvent",
            listOf("Landroid/view/MotionEvent;"),
            "Z"
        )
        val injected = listOf(
            invokeStaticSingle(eventReg, helper),
            BuilderInstruction11x(Opcode.MOVE_RESULT, reg),
            BuilderInstruction21t(Opcode.IF_EQZ, reg, original),
            BuilderInstruction11n(Opcode.CONST_4, reg, 1),
            BuilderInstruction11x(Opcode.RETURN, reg)
        )
        injected.forEachIndexed { offset, instruction ->
            mutable.insertInstruction(offset, instruction)
        }
    }

    private fun invokeStaticSingle(
        register: Int,
        reference: ImmutableMethodReference
    ): com.android.tools.smali.dexlib2.builder.BuilderInstruction {
        return if (register <= 15) {
            BuilderInstruction35c(
                Opcode.INVOKE_STATIC,
                1,
                register,
                0, 0, 0, 0,
                reference
            )
        } else {
            BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, register, 1, reference)
        }
    }

    private fun parameterRegisters(method: com.android.tools.smali.dexlib2.iface.Method): List<Int> {
        val implementation = method.implementation ?: return emptyList()
        val widths = method.parameterTypes.map {
            if (it.toString() == "J" || it.toString() == "D") 2 else 1
        }
        val isStatic = (method.accessFlags and 0x8) != 0
        var register = implementation.registerCount - (widths.sum() + if (isStatic) 0 else 1)
        if (!isStatic) register++
        val result = mutableListOf<Int>()
        for (width in widths) {
            result += register
            register += width
        }
        return result
    }

    companion object {
        val ALL_SETTING_KEYS = listOf(
            "swipe_controls_enable_brightness",
            "swipe_controls_enable_volume",
            "swipe_controls_press_to_swipe",
            "swipe_controls_haptic_feedback",
            "swipe_controls_save_restore_brightness",
            "swipe_controls_auto_brightness",
            "swipe_controls_overlay_style",
            "swipe_controls_overlay_background_opacity",
            "swipe_controls_overlay_brightness_color",
            "swipe_controls_overlay_volume_color",
            "swipe_controls_overlay_text_size",
            "swipe_controls_overlay_timeout",
            "swipe_controls_magnitude_threshold",
            "swipe_controls_volume_sensitivity"
        )
    }
}
