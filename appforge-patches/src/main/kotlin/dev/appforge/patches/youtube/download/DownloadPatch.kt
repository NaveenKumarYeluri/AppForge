package dev.appforge.patches.youtube.download

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsGuards
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Download Button Patch
 *
 * Forces the download / offline button to remain visible and accessible in the
 * video action bar.
 */
@PatchMetadata(
    name = "Download Button",
    description = "Enables the download button in the video controls and action bar for offline saving.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME, versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class DownloadPatch : BytecodePatch(
    fingerprints = setOf(
        // Only the visibility gate is required; the click handler
        // (DownloadFingerprints.downloadButtonActionFingerprint) is kept as a
        // reference for future patches but must not fail this one.
        DownloadFingerprints.downloadButtonVisibilityFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        // Force the download button visibility check to be true while enabled.
        val visibility = DownloadFingerprints.downloadButtonVisibilityFingerprint.resultOrThrow
        SettingsGuards.guardBoolean(
            context,
            visibility.classDef,
            visibility.method,
            SETTING_KEY
        )
        SettingsRuntime.markApplied(context, SETTING_KEY)
    }

    companion object {
        const val SETTING_KEY = "download_button"
    }
}
