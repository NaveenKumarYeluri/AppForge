package dev.appforge.patches.youtube.player

import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.patch.ResourcePatch
import dev.appforge.patcher.resource.ResourceContext
import dev.appforge.patcher.resource.arsc.ArscReader
import dev.appforge.patches.youtube.YouTubePatches
import java.io.File

/** Resource IDs resolved from `resources.arsc` for Player bytecode hooks. */
internal object PlayerResourceIds {
    @Volatile var scrimOverlay: Int? = null
    @Volatile var insetOverlayViewLayout: Int? = null
    @Volatile var controlsLayoutStub: Int? = null
    @Volatile var buttonGroupStub: Int? = null
    @Volatile var bottomUiContainerStub: Int? = null
    @Volatile var endScreenCircle: Int? = null
    @Volatile var endScreenIcon: Int? = null
    @Volatile var endScreenVideo: Int? = null
    @Volatile var miniExpand: Int? = null
    @Volatile var miniClose: Int? = null
    @Volatile var miniAction: Int? = null
    @Volatile var miniRewind: Int? = null
    @Volatile var miniForward: Int? = null
}

/**
 * Resolves resource IDs used by Player fingerprints so the patch does not
 * hardcode version-specific resource numbers.
 */
@PatchMetadata(
    name = "Player Resources",
    description = "Resolves resource IDs used by the Player bytecode hooks.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true
)
class PlayerResourcesPatch : ResourcePatch() {
    override fun execute(context: ResourceContext) {
        val arsc = File(context.resourceDir, "resources.arsc")
        fun id(type: String, name: String): Int? =
            if (arsc.isFile) ArscReader.findId(arsc, type, name) else null

        PlayerResourceIds.scrimOverlay = id("id", "scrim_overlay")
        PlayerResourceIds.insetOverlayViewLayout = id("id", "inset_overlay_view_layout")
        PlayerResourceIds.controlsLayoutStub = id("id", "controls_layout_stub")
        PlayerResourceIds.buttonGroupStub =
            id("id", "youtube_controls_button_group_layout_stub")
        PlayerResourceIds.bottomUiContainerStub = id("id", "bottom_ui_container_stub")
        PlayerResourceIds.endScreenCircle = id("layout", "endscreen_element_layout_circle")
        PlayerResourceIds.endScreenIcon = id("layout", "endscreen_element_layout_icon")
        PlayerResourceIds.endScreenVideo = id("layout", "endscreen_element_layout_video")
        PlayerResourceIds.miniExpand = id("id", "modern_miniplayer_expand")
        PlayerResourceIds.miniClose = id("id", "modern_miniplayer_close")
        PlayerResourceIds.miniAction = id("id", "modern_miniplayer_overlay_action_button")
        PlayerResourceIds.miniRewind = id("id", "modern_miniplayer_rewind_button")
        PlayerResourceIds.miniForward = id("id", "modern_miniplayer_forward_button")
    }
}
