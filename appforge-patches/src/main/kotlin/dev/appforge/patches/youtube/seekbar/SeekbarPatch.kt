package dev.appforge.patches.youtube.seekbar

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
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
 * # Seekbar
 *
 * Ports ReVanced Extended's Seekbar settings page to AppForge Settings:
 * Disable precise seeking gesture, Enable custom seekbar color + custom and
 * accent colors, Enable fullscreen large seekbar, Enable slide to seek, Enable
 * tap to seek, Hide video player seekbar, Hide video thumbnails seekbar and
 * Hide video timestamp.
 *
 * Runtime behavior lives in `AppForgeSeekbar.java` (view runtime pass plus a
 * player touch hook anchored on `MA.dispatchTouchEvent`) and the existing
 * `AppForgePlayer.seekPlayerToMs` seek helper. Independent AppForge
 * implementation inspired by ReVanced Extended's Seekbar options (see README
 * Credits); no ReVanced code was copied.
 */
@PatchMetadata(
    name = "Seekbar",
    description = "Seekbar menu options: precise seeking toggle, custom seekbar/accent colors, fullscreen large seekbar, slide/tap to seek, hide seekbar/thumbnails/timestamp.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class SeekbarPatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        hookPlayerTouch(context)
        for (key in ALL_SETTING_KEYS) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    private fun hookPlayerTouch(context: BytecodeContext) {
        var classDef: com.android.tools.smali.dexlib2.iface.ClassDef? = null
        var method: Method? = null
        for (candidateClass in context.classes) {
            for (candidateMethod in candidateClass.methods) {
                if (candidateMethod.returnType != "Z" ||
                    candidateMethod.parameterTypes.map { it.toString() } !=
                        listOf("Landroid/view/MotionEvent;") ||
                    candidateMethod.implementation == null
                ) continue
                val hasAnchor = candidateMethod.implementation!!.instructions.any { instruction ->
                    val reference = (instruction as? ReferenceInstruction)?.reference
                    reference is StringReference && reference.string == "MA.dispatchTouchEvent"
                }
                if (hasAnchor) {
                    classDef = candidateClass
                    method = candidateMethod
                    break
                }
            }
            if (classDef != null) break
        }
        val targetClass = classDef
        val targetMethod = method
        if (targetClass == null || targetMethod == null) {
            throw PatchException("Could not locate YouTube player touch dispatcher")
        }
        val mutableClass = context.proxy(targetClass)
        val mutable = (mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods)
            .firstOrNull { candidate ->
                candidate.name == targetMethod.name &&
                    candidate.returnType == targetMethod.returnType &&
                    candidate.original.parameterTypes.map { it.toString() } ==
                        targetMethod.parameterTypes.map { it.toString() }
            } ?: throw PatchException("Could not find mutable player touch dispatcher")
        val impl = mutable.implementation
            ?: throw PatchException("Player touch dispatcher has no body")
        val paramRegs = parameterRegisters(targetMethod)
        val eventReg = paramRegs.getOrNull(0)
            ?: throw PatchException("Player touch dispatcher has no event parameter")
        val localRegisters = impl.registerCount - paramRegs.size - 1
        if (localRegisters < 1) {
            throw PatchException("Player touch dispatcher has too few local registers")
        }
        val reg = 0
        val original = impl.newLabelForIndex(0)
        val helper = ImmutableMethodReference(
            "Ldev/appforge/settings/AppForgeSeekbar;",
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
            BuilderInstruction35c(Opcode.INVOKE_STATIC, 1, register, 0, 0, 0, 0, reference)
        } else {
            BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, register, 1, reference)
        }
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

    companion object {
        val ALL_SETTING_KEYS = listOf(
            "seekbar_disable_precise_seeking",
            "seekbar_enable_custom_color",
            "seekbar_custom_color",
            "seekbar_custom_accent_color",
            "seekbar_enable_large_fullscreen",
            "seekbar_enable_slide_to_seek",
            "seekbar_enable_tap_to_seek",
            "seekbar_hide_player_seekbar",
            "seekbar_hide_thumbnails_seekbar",
            "seekbar_hide_timestamp"
        )
    }
}
