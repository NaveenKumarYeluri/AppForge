package dev.appforge.patches.youtube.share

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * Replaces YouTube's custom share-sheet app list with the system share sheet.
 * Ported from ReVanced's "Change share sheet" patch and exposed as a runtime
 * toggle.
 */
@PatchMetadata(
    name = "Change share sheet",
    description = "Use the system share sheet instead of YouTube's custom app list.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    dependencies = [AppForgeSettingsPatch::class],
    enabled = true
)
class ChangeShareSheetPatch : BytecodePatch(
    fingerprints = setOf(ShareSheetFingerprints.queryIntentListFingerprint)
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val target = ShareSheetFingerprints.queryIntentListFingerprint.resultOrThrow
        val mutable = SettingsRuntime.mutableMethod(context, target.classDef, target.method)
        val impl = mutable.implementation
            ?: return
        val reg = SettingsRuntime.scratchRegister(target.method)
        val original = impl.newLabelForIndex(0)
        val isEnabled = ImmutableMethodReference(
            SettingsRuntime.HELPER_CLASS,
            "isEnabled",
            listOf("Ljava/lang/String;"),
            "Z"
        )

        mutable.insertInstruction(
            0,
            BuilderInstruction31c(
                Opcode.CONST_STRING_JUMBO,
                reg,
                ImmutableStringReference(SETTING_KEY)
            )
        )
        mutable.insertInstruction(
            1,
            SettingsRuntime.singleRegisterInvoke(reg, isEnabled)
        )
        mutable.insertInstruction(2, BuilderInstruction11x(Opcode.MOVE_RESULT, reg))
        mutable.insertInstruction(3, BuilderInstruction21t(Opcode.IF_EQZ, reg, original))
        mutable.insertInstruction(
            4,
            BuilderInstruction21c(
                Opcode.NEW_INSTANCE,
                reg,
                ImmutableTypeReference("Ljava/util/ArrayList;")
            )
        )
        mutable.insertInstruction(
            5,
            BuilderInstruction35c(
                Opcode.INVOKE_DIRECT,
                1,
                reg,
                0, 0, 0, 0,
                ImmutableMethodReference(
                    "Ljava/util/ArrayList;",
                    "<init>",
                    emptyList(),
                    "V"
                )
            )
        )
        mutable.insertInstruction(6, BuilderInstruction11x(Opcode.RETURN_OBJECT, reg))
        SettingsRuntime.markApplied(context, SETTING_KEY)
    }

    companion object {
        const val SETTING_KEY = "change_share_sheet"
    }
}
