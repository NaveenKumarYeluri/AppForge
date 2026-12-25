package dev.appforge.patches.youtube.misc

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Miscellaneous
 *
 * Ports ReVanced Extended's Miscellaneous settings page to AppForge Settings:
 * debugging toggles/actions, GmsCore settings/update options, spoof video
 * stream client/AV1/stats options, image-region and URL-redirect helpers,
 * Sign in to TV popup suppression, settings import/export, external browser
 * links, language, sharing-link sanitisation and device-dimension spoofing.
 *
 * Runtime behavior lives in `AppForgeMisc.java`, `AppForgeSettings.java`,
 * `SpoofStreams.java`, `AppForgePlayer.java`, `AppForgeTheme.java` and the
 * existing links/share patches. This patch marks the Miscellaneous keys as
 * applied so the category appears in AppForge Settings.
 *
 * Independent AppForge implementation inspired by ReVanced Extended's
 * Miscellaneous patches (see README Credits); no ReVanced code was copied.
 */
@PatchMetadata(
    name = "Miscellaneous",
    description = "Miscellaneous menu options: debugging, GmsCore, spoof video stream clients, image/URL bypasses, Sign in to TV popup, import/export, browser links, language, sharing links and device dimensions.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class MiscPatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        for (key in ALL_SETTING_KEYS) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    companion object {
        val ALL_SETTING_KEYS = listOf(
            "misc_debug_logging",
            "misc_log_protocol_buffer",
            "misc_log_stack_traces",
            "misc_show_toast_on_error",
            "misc_gms_check_for_updates",
            "misc_spoof_video_streams_client_type",
            "misc_allow_android_vr_av1",
            "misc_show_client_in_stats_for_nerds",
            "misc_bypass_image_region_restrictions",
            "misc_bypass_url_redirects",
            "misc_disable_sign_in_to_tv_popup",
            "misc_revanced_language",
            "misc_sanitize_sharing_links",
            "misc_spoof_device_dimensions"
        )
    }
}
