package dev.appforge.patches.youtube.alternativethumbnails

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Alternative thumbnails
 *
 * Ports ReVanced Extended's Alternative thumbnails settings page to AppForge
 * Settings: per-surface thumbnail modes for Home tab, Subscriptions tab, You
 * tab, Player playlists & recommendations and Search results; DeArrow switch,
 * API unavailable toast, DeArrow API endpoint, still video captures, use fast
 * still captures and video time to take still captures from.
 *
 * Runtime helpers live in `AppForgeAlternativeThumbnails.java` (surface mode
 * resolution, DeArrow thumbnail/branding URL builders, YouTube built-in still
 * capture URL builder, branding fetch). Thumbnail replacement wiring into
 * YouTube's image loader is a documented follow-up.
 *
 * Independent AppForge implementation inspired by ReVanced Extended's
 * Alternative thumbnails options (see README Credits); no ReVanced code was
 * copied. DeArrow data is provided by the public DeArrow API.
 */
@PatchMetadata(
    name = "Alternative thumbnails",
    description = "Alternative thumbnails menu options: per-surface DeArrow/original/still-capture modes, DeArrow switch, API endpoint/toast, fast still captures and still capture timestamp.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class AlternativeThumbnailsPatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        for (key in ALL_SETTING_KEYS) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    companion object {
        val ALL_SETTING_KEYS = listOf(
            "alt_thumbnails_home_tab",
            "alt_thumbnails_subscriptions_tab",
            "alt_thumbnails_you_tab",
            "alt_thumbnails_player_playlists",
            "alt_thumbnails_search_results",
            "alt_thumbnails_dearrow_enabled",
            "alt_thumbnails_show_toast_if_api_not_available",
            "alt_thumbnails_dearrow_api_endpoint",
            "alt_thumbnails_use_fast_still_captures",
            "alt_thumbnails_video_time_to_take_still_captures"
        )
    }
}
