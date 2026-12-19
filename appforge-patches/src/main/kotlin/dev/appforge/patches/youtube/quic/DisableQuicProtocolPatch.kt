package dev.appforge.patches.youtube.quic

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.fingerprint.MethodFingerprint
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * Disables Cronet's QUIC protocol by forcing `enableQuic(false)` while the
 * in-app setting is enabled. Ported from ReVanced's "Disable QUIC protocol".
 */
@PatchMetadata(
    name = "Disable QUIC protocol",
    description = "Forces HTTP/2 over TCP instead of QUIC for YouTube network requests.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    dependencies = [AppForgeSettingsPatch::class],
    enabled = true
)
class DisableQuicProtocolPatch : BytecodePatch(
    fingerprints = setOf(
        QuicProtocolFingerprints.cronetEngineBuilderFingerprint,
        QuicProtocolFingerprints.experimentalCronetEngineBuilderFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val fingerprints: List<MethodFingerprint> = listOf(
            QuicProtocolFingerprints.cronetEngineBuilderFingerprint,
            QuicProtocolFingerprints.experimentalCronetEngineBuilderFingerprint
        )
        val helper = ImmutableMethodReference(
            SettingsRuntime.HELPER_CLASS,
            "suppressQuic",
            listOf("Z"),
            "Z"
        )
        for (fingerprint in fingerprints) {
            val result = fingerprint.resultOrThrow
            val mutable = SettingsRuntime.mutableMethod(
                context,
                result.classDef,
                result.method
            )
            val impl = mutable.implementation ?: continue
            // instance method with a single boolean parameter: p1 is the last register
            val parameterRegister = impl.registerCount - 1
            mutable.insertInstruction(
                0,
                SettingsRuntime.singleRegisterInvoke(parameterRegister, helper)
            )
            mutable.insertInstruction(
                1,
                BuilderInstruction11x(Opcode.MOVE_RESULT, parameterRegister)
            )
        }
        SettingsRuntime.markApplied(context, SETTING_KEY)
    }

    companion object {
        const val SETTING_KEY = "disable_quic_protocol"
    }
}
