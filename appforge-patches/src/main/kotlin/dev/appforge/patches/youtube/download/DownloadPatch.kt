package dev.appforge.patches.youtube.download

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata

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
            packageName = "com.google.android.youtube"
        )
    ],
    enabled = true
)
class DownloadPatch : BytecodePatch(
    fingerprints = setOf(
        DownloadFingerprints.downloadButtonVisibilityFingerprint,
        DownloadFingerprints.downloadButtonActionFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        // Force the download button visibility check to always return true.
        DownloadFingerprints.downloadButtonVisibilityFingerprint.result?.let { result ->
            context.proxy(result.classDef)
                .findMutableMethod(result.method.name)
                ?.replaceBodyWithBoolean(true)
        }
    }
}
