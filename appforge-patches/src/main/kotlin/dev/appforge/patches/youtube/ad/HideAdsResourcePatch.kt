package dev.appforge.patches.youtube.ad

import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.patch.ResourcePatch
import dev.appforge.patcher.resource.ResourceContext
import dev.appforge.patcher.resource.arsc.ArscReader
import dev.appforge.patches.youtube.YouTubePatches
import java.io.File

/** Resource IDs resolved from `resources.arsc` for bytecode ad hooks. */
internal object AdResourceIds {
    @Volatile
    var adAttributionId: Int? = null
}

/**
 * Resolves the `id/ad_attribution` resource id at patch time so the general
 * ads hook does not hardcode a version-specific resource number. Runs before
 * [HideAdsPatch] automatically through the patch dependency graph.
 */
@PatchMetadata(
    name = "Hide Ads Resources",
    description = "Resolves resource IDs used by the ad-blocking bytecode hooks.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true
)
class HideAdsResourcePatch : ResourcePatch() {
    override fun execute(context: ResourceContext) {
        val arsc = File(context.resourceDir, "resources.arsc")
        AdResourceIds.adAttributionId = if (arsc.isFile) {
            ArscReader.findId(arsc, "id", "ad_attribution")
        } else {
            null
        }
    }
}
