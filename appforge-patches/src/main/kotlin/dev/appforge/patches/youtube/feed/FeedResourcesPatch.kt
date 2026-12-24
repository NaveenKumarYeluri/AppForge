package dev.appforge.patches.youtube.feed

import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.patch.ResourcePatch
import dev.appforge.patcher.resource.ResourceContext
import dev.appforge.patcher.resource.arsc.ArscReader
import dev.appforge.patches.youtube.YouTubePatches
import java.io.File

/** Resource IDs resolved from `resources.arsc` for Feed bytecode hooks. */
internal object FeedResourceIds {
    @Volatile var albumCardLayout: Int? = null
    @Volatile var contentPillLayout: Int? = null
    @Volatile var barLayout: Int? = null
    @Volatile var floatingMicStub: Int? = null
    @Volatile var filterBarHeight: Int? = null
    @Volatile var barContainerHeight: Int? = null
    @Volatile var barSeparatorHeight: Int? = null
    @Volatile var relatedChipCloudLayout: Int? = null
    @Volatile var relatedChipCloudReducedLayout: Int? = null
    @Volatile var actionBarRingoLayout: Int? = null
    @Volatile var actionBarRingoStubLayout: Int? = null
    @Volatile var youtubeLogoId: Int? = null
    @Volatile var expandButtonDownLayout: Int? = null
    @Volatile var expandButtonDownWideLayout: Int? = null
}

/**
 * Resolves resource IDs used by Feed fingerprints so the patch does not
 * hardcode version-specific resource numbers.
 */
@PatchMetadata(
    name = "Feed Resources",
    description = "Resolves resource IDs used by the Feed bytecode hooks.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true
)
class FeedResourcesPatch : ResourcePatch() {
    override fun execute(context: ResourceContext) {
        val arsc = File(context.resourceDir, "resources.arsc")
        fun id(type: String, name: String): Int? =
            if (arsc.isFile) ArscReader.findId(arsc, type, name) else null

        FeedResourceIds.albumCardLayout = id("layout", "album_card")
        FeedResourceIds.contentPillLayout = id("layout", "content_pill")
        FeedResourceIds.barLayout = id("layout", "bar")
        FeedResourceIds.floatingMicStub = id("id", "extended_fab_view_stub")
        FeedResourceIds.filterBarHeight = id("dimen", "filter_bar_height")
        FeedResourceIds.barContainerHeight = id("dimen", "bar_container_height")
        FeedResourceIds.barSeparatorHeight = id("dimen", "bar_separator_height")
        FeedResourceIds.relatedChipCloudLayout = id("layout", "related_chip_cloud")
        FeedResourceIds.relatedChipCloudReducedLayout =
            id("layout", "related_chip_cloud_reduced_margins")
        FeedResourceIds.actionBarRingoLayout = id("layout", "action_bar_ringo")
        FeedResourceIds.actionBarRingoStubLayout = id("layout", "action_bar_ringo_stub")
        FeedResourceIds.youtubeLogoId = id("id", "youtube_logo")
        FeedResourceIds.expandButtonDownLayout = id("layout", "expand_button_down")
        FeedResourceIds.expandButtonDownWideLayout = id("layout", "expand_button_down_wide")
    }
}
