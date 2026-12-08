package dev.appforge.patches.youtube.clone

import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.ManifestPatch
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.resource.ManifestContext
import dev.appforge.patches.youtube.YouTubePatches

/**
 * Declares the original identity to microG/GmsCore for a cloned YouTube build.
 *
 * Cloning changes the package name and re-signs the APK. microG refuses to serve
 * a client whose package/signature it cannot recognise, so the host app must
 * declare the original YouTube package and its signing-certificate digest. The
 * values are the original Google certificate used by YouTube APKs for Android
 * 9–12; microG presents them to Google's APIs while the installed clone keeps
 * its own package and signature.
 *
 * This patch is added only when installing alongside the original app.
 */
@PatchMetadata(
    name = "Clone Manifest Support",
    description = "Declares the original package and signature to microG.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true
)
class CloneManifestPatch : ManifestPatch() {

    override fun execute(context: ManifestContext) {
        val added = context.addMetaData(
            listOf(
                SPOOFED_PACKAGE_NAME to YouTubePatches.PACKAGE_NAME,
                SPOOFED_PACKAGE_SIGNATURE to YOUTUBE_SIGNATURE_SHA1,
                MICROG_PACKAGE_NAME to GMS_CORE_PACKAGE
            )
        )
        if (!added) {
            throw PatchException("Could not add microG metadata to AndroidManifest.xml")
        }
    }

    companion object {
        const val SPOOFED_PACKAGE_NAME =
            "app.revanced.android.gms.SPOOFED_PACKAGE_NAME"
        const val SPOOFED_PACKAGE_SIGNATURE =
            "app.revanced.android.gms.SPOOFED_PACKAGE_SIGNATURE"
        const val MICROG_PACKAGE_NAME = "app.revanced.MICROG_PACKAGE_NAME"

        /** Original YouTube certificate (Android 9–12 signer). */
        const val YOUTUBE_SIGNATURE_SHA1 =
            "24bb24c05e47e0aefa68a58a766179d9b613a600"

        const val GMS_CORE_PACKAGE = "app.revanced.android.gms"
    }
}
