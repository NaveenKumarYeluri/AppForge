package dev.appforge.patches.youtube.returnyoutubedislike

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Return YouTube Dislike
 *
 * Ports ReVanced Extended's Return YouTube Dislike settings page to AppForge
 * Settings: enable toggle, Show dislikes on Shorts, incognito limitation note,
 * Dislikes as percentage, Compact Like button, Show estimated likes, Show a
 * toast if API is not available and ReturnYouTubeDislike.com about link.
 *
 * Runtime behavior lives in `AppForgeReturnYouTubeDislike.java` and the
 * existing `AppForgePlayer` video-id/playback-state/overlay hooks. Data is
 * fetched from the public Return YouTube Dislike API and rendered through
 * AppForge's player overlay bar.
 *
 * Independent AppForge implementation inspired by ReVanced Extended's Return
 * YouTube Dislike settings (see README Credits); no ReVanced code was copied.
 */
@PatchMetadata(
    name = "Return YouTube Dislike",
    description = "Return YouTube Dislike menu options: enable, Shorts dislikes, dislikes percentage, compact like button, estimated likes and API unavailable toast.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class ReturnYouTubeDislikePatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        for (key in ALL_SETTING_KEYS) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    companion object {
        val ALL_SETTING_KEYS = listOf(
            "ryd_enabled",
            "ryd_show_on_shorts",
            "ryd_dislikes_as_percentage",
            "ryd_compact_like_button",
            "ryd_show_estimated_likes",
            "ryd_show_toast_if_api_not_available"
        )
    }
}
