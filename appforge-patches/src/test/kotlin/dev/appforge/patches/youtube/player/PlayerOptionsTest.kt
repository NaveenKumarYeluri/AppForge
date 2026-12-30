package dev.appforge.patches.youtube.player

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the Player settings catalog and option keys. */
class PlayerOptionsTest {

    @Test
    fun `manager sees the Player patch`() {
        val player = YouTubePatches.patchDescriptions.first { it.name == "Player" }

        assertTrue(player.description.isNotBlank())
        assertTrue(player.defaultEnabled)
        assertTrue(player.factoryClass.endsWith("PlayerPatch"))
        assertEquals("options", player.factoryKind)
        assertTrue(player.options.any {
            it.id == PlayerPatch.OPTION_IN_APP_DOWNLOADER && it.defaultEnabled
        })
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            player.supportedVersions
        )
    }

    @Test
    fun `all Player option keys are registered once`() {
        assertEquals(
            PlayerPatch.ALL_SETTING_KEYS.size,
            PlayerPatch.ALL_SETTING_KEYS.toSet().size
        )
        assertTrue(PlayerPatch.ALL_SETTING_KEYS.size >= 100)
        val expected = setOf(
            "player_disable_ambient_mode_in_fullscreen",
            "player_disable_double_tap_chapter_skip",
            "player_disable_rolling_number_animations",
            "player_enable_loop_video",
            "player_exit_fullscreen_at_end_of_video",
            "player_hide_autoplay_button",
            "player_hide_captions_button",
            "player_hide_cast_button",
            "player_hide_fullscreen_button",
            "player_hide_player_controls_background",
            "player_hide_player_popup_panels",
            "player_hide_previous_next_buttons",
            "player_hide_related_videos_overlay",
            "player_hide_subscribers_guidelines",
            "player_hide_timed_reactions",
            "player_open_videos_in_fullscreen_portrait",
            "player_overlay_opacity",
            "player_show_copy_timestamp_url_button",
            "player_show_copy_video_url_button",
            "player_show_loop_video_button",
            "player_show_speed_dialog_button",
            "player_show_video_quality_button",
            "player_disable_like_subscribe_glow",
            "player_hide_comments_button",
            "player_hide_download_button",
            "player_hide_like_dislike_button",
            "player_hide_remix_button",
            "player_hide_save_button",
            "player_hide_share_button",
            "player_hide_ai_chat_summary",
            "player_hide_ai_comments_summary",
            "player_hide_comments_section",
            "player_hide_comments_section_in_home_feed",
            "player_hide_comments_create_a_short_button",
            "player_hide_comments_emoji_and_timestamp_buttons",
            "player_hide_comments_preview_comment",
            "player_hide_comments_thanks_button",
            "player_external_downloader",
            "player_external_downloader_action_button",
            "player_external_downloader_package_name",
            "player_hide_flyout_additional_settings",
            "player_hide_flyout_video_quality",
            "player_hide_flyout_video_quality_footer",
            "player_hide_flyout_watch_in_vr",
            "player_disable_haptics_chapters",
            "player_disable_haptics_precise_seeking",
            "player_disable_haptics_seek_undo",
            "player_disable_haptics_tap_and_hold",
            "player_disable_haptics_zoom",
            "player_miniplayer_type",
            "player_disable_miniplayer_drag_and_drop",
            "player_disable_miniplayer_horizontal_drag",
            "player_disable_miniplayer_rounded_corners",
            "player_hide_miniplayer_subtexts",
            "player_hide_miniplayer_overlay_buttons",
            "player_miniplayer_initial_size",
            "player_miniplayer_opacity",
            "player_hide_description_ai_summary",
            "player_hide_description_chapters",
            "player_hide_description_explore",
            "player_hide_description_featured_links",
            "player_hide_description_key_concepts",
            "player_hide_description_transcript"
        )
        assertTrue(PlayerPatch.ALL_SETTING_KEYS.toSet().containsAll(expected))
    }
}
