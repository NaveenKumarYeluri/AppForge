package dev.appforge.patches.youtube.haptic

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.fingerprint.MethodFingerprint
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsGuards
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * Disables YouTube's player haptic/vibration feedback (seek, scrub, markers,
 * zoom, seek-undo). Ported from ReVanced's "Disable haptic feedback" patch and
 * exposed as an in-app runtime toggle.
 */
@PatchMetadata(
    name = "Disable haptic feedback",
    description = "Turns off vibration feedback for seeking, scrubbing, markers and zoom in the player.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    dependencies = [AppForgeSettingsPatch::class],
    enabled = true
)
class DisableHapticFeedbackPatch : BytecodePatch(
    fingerprints = setOf(
        HapticFeedbackFingerprints.markerHapticsFingerprint,
        HapticFeedbackFingerprints.scrubbingHapticsFingerprint,
        HapticFeedbackFingerprints.seekHapticsFingerprint,
        HapticFeedbackFingerprints.seekUndoHapticsFingerprint,
        HapticFeedbackFingerprints.zoomHapticsFingerprint
    ),
    requireAllFingerprints = false
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        var applied = 0
        val fingerprints = listOf(
            HapticFeedbackFingerprints.markerHapticsFingerprint,
            HapticFeedbackFingerprints.scrubbingHapticsFingerprint,
            HapticFeedbackFingerprints.seekHapticsFingerprint,
            HapticFeedbackFingerprints.seekUndoHapticsFingerprint,
            HapticFeedbackFingerprints.zoomHapticsFingerprint
        )
        for (fingerprint in fingerprints) {
            val result = fingerprint.result ?: continue
            SettingsGuards.guardVoid(
                context,
                result.classDef,
                result.method,
                SETTING_KEY
            )
            applied++
        }
        if (applied == 0) {
            throw PatchException("None of the haptic feedback controllers were found")
        }
        SettingsRuntime.markApplied(context, SETTING_KEY)
    }

    companion object {
        const val SETTING_KEY = "disable_haptic_feedback"
    }
}
