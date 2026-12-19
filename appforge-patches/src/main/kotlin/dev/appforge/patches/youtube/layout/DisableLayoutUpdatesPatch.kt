package dev.appforge.patches.youtube.layout

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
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
 * Blocks YouTube's remote layout/config update headers so the UI stays stable
 * and experiments do not silently change the interface. Runtime-toggleable.
 */
@PatchMetadata(
    name = "Disable layout updates",
    description = "Blocks experimental remote layout and config headers from changing the YouTube UI.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    dependencies = [AppForgeSettingsPatch::class],
    enabled = true
)
class DisableLayoutUpdatesPatch : BytecodePatch(
    fingerprints = setOf(LayoutUpdatesFingerprints.cronetHeaderFingerprint)
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val target = LayoutUpdatesFingerprints.cronetHeaderFingerprint.resultOrThrow
        val mutable = SettingsRuntime.mutableMethod(context, target.classDef, target.method)
        val impl = mutable.implementation
            ?: throw PatchException("Cronet header method has no body")
        val instructions = impl.instructions.toList()
        val stringIndex = instructions.indexOfFirst { instruction ->
            if (instruction.opcode != Opcode.CONST_STRING &&
                instruction.opcode != Opcode.CONST_STRING_JUMBO
            ) {
                return@indexOfFirst false
            }
            val reference = (instruction as? ReferenceInstruction)?.reference
            reference is StringReference && reference.string == "Accept-Encoding"
        }
        if (stringIndex < 0) {
            throw PatchException("Could not locate Accept-Encoding header write")
        }
        val keyRegister = impl.registerCount - 2
        val valueRegister = impl.registerCount - 1
        val helper = ImmutableMethodReference(
            SettingsRuntime.HELPER_CLASS,
            "disableLayoutUpdates",
            listOf("Ljava/lang/String;", "Ljava/lang/String;"),
            "Ljava/lang/String;"
        )
        val invoke = if (keyRegister <= 15 && valueRegister <= 15) {
            BuilderInstruction35c(
                Opcode.INVOKE_STATIC,
                2,
                keyRegister,
                valueRegister,
                0, 0, 0,
                helper
            )
        } else {
            BuilderInstruction3rc(
                Opcode.INVOKE_STATIC_RANGE,
                keyRegister,
                2,
                helper
            )
        }
        mutable.insertInstruction(stringIndex, invoke)
        mutable.insertInstruction(
            stringIndex + 1,
            BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, valueRegister)
        )
        SettingsRuntime.markApplied(context, SETTING_KEY)
    }

    companion object {
        const val SETTING_KEY = "disable_layout_updates"
    }
}
