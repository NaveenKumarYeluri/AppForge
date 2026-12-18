package dev.appforge.patches.youtube.settings

import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.ManifestPatch
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.resource.ManifestContext
import dev.appforge.patches.youtube.YouTubePatches

/**
 * Registers the injected AppForge Settings activity in AndroidManifest.xml.
 *
 * The class itself is injected as DEX by [AppForgeSettingsPatch]; this manifest
 * entry lets the settings menu open it with a normal Intent.
 */
@PatchMetadata(
    name = "AppForge Settings Activity",
    description = "Registers the AppForge settings activity in the clone manifest.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true
)
class AppForgeSettingsManifestPatch : ManifestPatch() {
    override fun execute(context: ManifestContext) {
        if (!context.addActivity(ACTIVITY_CLASS, "AppForge Settings")) {
            throw PatchException("Could not register AppForge settings activity in AndroidManifest.xml")
        }
    }

    companion object {
        const val ACTIVITY_CLASS = "dev.appforge.settings.AppForgeSettingsActivity"
    }
}
