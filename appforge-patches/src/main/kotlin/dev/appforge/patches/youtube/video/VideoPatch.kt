package dev.appforge.patches.youtube.video

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Video
 *
 * Ports the ReVanced Extended Video settings page to AppForge Settings:
 * default/remembered video and Shorts qualities, quality toasts/menu/HDR/AVC/
 * original audio filters, custom playback speed menu, custom speeds, tap-and-
 * hold speed, default playback speed, remembered speed changes and speed
 * change toasts.
 *
 * Runtime behavior lives in `AppForgeVideo.java`, the player speed setter hook
 * below, and stream filters in `SpoofStreams.java`. Independent AppForge code
 * inspired by ReVanced Extended's Video patches (see README Credits).
 */
@PatchMetadata(
    name = "Video",
    description = "Video menu options: default and remembered video/Shorts quality, quality toasts and advanced menu, HDR/AVC/audio filters, playback speed menu and custom/default/remembered playback speed.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class VideoPatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        hookSpeedSetter(context)
        hookPlayerTouch(context)
        for (key in ALL_SETTING_KEYS) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    private fun hookPlayerTouch(context: BytecodeContext) {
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
        if (classDef == null || method == null) return
        val mutableClass = context.proxy(classDef)
        val mutable = (mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods)
            .firstOrNull { candidate ->
                candidate.name == method.name &&
                    candidate.returnType == method.returnType &&
                    candidate.original.parameterTypes.map { it.toString() } ==
                        method.parameterTypes.map { it.toString() }
            } ?: return
        val impl = mutable.implementation ?: return
        val paramRegs = parameterRegisters(method)
        val eventReg = paramRegs.getOrNull(0) ?: return
        val localRegisters = impl.registerCount - paramRegs.size - 1
        if (localRegisters < 1) return
        val reg = 0
        val original = impl.newLabelForIndex(0)
        val helper = ImmutableMethodReference(
            "Ldev/appforge/settings/AppForgeVideo;",
            "onPlayerTouch",
            listOf("Landroid/view/MotionEvent;"),
            "Z"
        )
        val injected = listOf(
            invokeStaticSingle(eventReg, helper),
            com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x(
                Opcode.MOVE_RESULT, reg),
            com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t(
                Opcode.IF_EQZ, reg, original),
            com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n(
                Opcode.CONST_4, reg, 1),
            com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x(
                Opcode.RETURN, reg)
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
            com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c(
                Opcode.INVOKE_STATIC, 1, register, 0, 0, 0, 0, reference)
        } else {
            com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc(
                Opcode.INVOKE_STATIC_RANGE, register, 1, reference)
        }
    }

    private fun hookSpeedSetter(context: BytecodeContext): Boolean {
        val targetClass = context.classes.firstOrNull { classDef ->
            classDef.methods.any { method ->
                method.implementation?.instructions?.any {
                    instructionString(it) == "play() called when the player wasn't loaded."
                } == true
            }
        } ?: return false
        val method = targetClass.methods.firstOrNull { candidate ->
            candidate.returnType == "V" &&
                candidate.parameterTypes.map { it.toString() } == listOf("F") &&
                candidate.implementation != null
        } ?: return false
        val impl = method.implementation ?: return false
        val registers = parameterRegisters(method)
        val speedReg = registers.firstOrNull() ?: return false
        val helper = ImmutableMethodReference(
            HELPER_CLASS,
            "onPlaybackSpeedChanged",
            listOf("F"),
            "V"
        )
        val mutable = SettingsRuntime.mutableMethod(context, targetClass, method)
        mutable.insertInstruction(0, invokeStaticRegisters(listOf(speedReg), helper))
        return true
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
        val sorted = registers.sorted()
        val start = sorted.first()
        for (index in sorted.indices) {
            if (sorted[index] != start + index) {
                throw dev.appforge.patcher.patch.PatchException(
                    "Non-contiguous registers for helper invoke"
                )
            }
        }
        return BuilderInstruction3rc(
            Opcode.INVOKE_STATIC_RANGE,
            start,
            registers.size,
            reference
        )
    }

    private fun parameterRegisters(method: Method): List<Int> {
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

    private fun instructionString(instruction: com.android.tools.smali.dexlib2.iface.instruction.Instruction): String? {
        val reference = (instruction as? ReferenceInstruction)?.reference
        return (reference as? StringReference)?.string
    }

    companion object {
        private const val HELPER_CLASS = "Ldev/appforge/settings/AppForgeVideo;"
        val ALL_SETTING_KEYS = listOf(
            "video_default_quality_mobile",
            "video_default_quality_wifi",
            "video_remember_quality_changes",
            "video_default_shorts_quality_mobile",
            "video_default_shorts_quality_wifi",
            "video_remember_shorts_quality_changes",
            "video_show_toast_on_video_quality_changes",
            "video_show_advanced_video_quality_menu",
            "video_hide_premium_quality_options",
            "video_disable_hdr_video",
            "video_force_avc",
            "video_force_original_audio_language",
            "video_custom_playback_speed_menu",
            "video_restore_old_playback_speed_menu",
            "video_custom_playback_speeds",
            "video_custom_tap_and_hold_speed",
            "video_default_playback_speed",
            "video_remember_playback_speed_changes",
            "video_show_toast_on_playback_speed_changes"
        )
    }
}
