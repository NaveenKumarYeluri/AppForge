package dev.appforge.patches.youtube.sponsorblock

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # SponsorBlock
 *
 * Ports ReVanced Extended's SponsorBlock settings page to AppForge Settings:
 * enable toggle, voting/compact/auto-hide/undo/toast appearance options, ten
 * segment categories with per-category behavior and color, segment creation
 * options, API/user settings, SponsorBlock JSON import/export, skip stats and
 * about link.
 *
 * Runtime behavior lives in `AppForgeSponsorBlock.java` and the existing
 * `AppForgePlayer` video-id/playback-state/seek/overlay hooks. Segments are
 * fetched from the public SponsorBlock API and skipped or offered through an
 * overlay Skip/Undo button.
 *
 * Independent AppForge implementation inspired by ReVanced Extended's
 * SponsorBlock settings (see README Credits); no ReVanced code was copied.
 */
@PatchMetadata(
    name = "SponsorBlock",
    description = "SponsorBlock menu options: enable, voting/skip-button/toast appearance, segment category behaviors and colors, segment creation, API/user id, import/export and skip stats.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class SponsorBlockPatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        for (key in ALL_SETTING_KEYS) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    companion object {
        private val CATEGORY_IDS = listOf(
            "sponsor", "selfpromo", "interaction", "poi_highlight", "intro",
            "outro", "preview", "hook", "filler", "music_offtopic"
        )
        val ALL_SETTING_KEYS: List<String> = buildList {
            addAll(
                listOf(
                    "sponsorblock_enabled",
                    "sponsorblock_show_voting_button",
                    "sponsorblock_use_compact_skip_button",
                    "sponsorblock_auto_hide_skip_button",
                    "sponsorblock_skip_button_duration",
                    "sponsorblock_show_undo_skip_toast",
                    "sponsorblock_skip_toast_duration",
                    "sponsorblock_show_video_length_without_segments",
                    "sponsorblock_use_square_layout",
                    "sponsorblock_show_create_new_segment_button",
                    "sponsorblock_adjust_new_segment_step",
                    "sponsorblock_min_segment_duration",
                    "sponsorblock_show_toast_if_api_not_available",
                    "sponsorblock_enable_skip_count_tracking",
                    "sponsorblock_user_id",
                    "sponsorblock_api_url"
                )
            )
            for (category in CATEGORY_IDS) {
                add("sponsorblock_category_$category")
                add("sponsorblock_category_${category}_color")
            }
        }
    }
}
