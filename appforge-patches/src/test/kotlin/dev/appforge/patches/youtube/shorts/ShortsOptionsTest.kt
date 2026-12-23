package dev.appforge.patches.youtube.shorts

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Guards the Shorts settings catalog and option keys. */
class ShortsOptionsTest {

    @Test
    fun `manager sees the Shorts patch`() {
        val shorts = YouTubePatches.patchDescriptions.first { it.name == "Shorts" }

        assertTrue(shorts.description.isNotBlank())
        assertTrue(shorts.defaultEnabled)
        assertTrue(shorts.factoryClass.endsWith("ShortsPatch"))
        assertEquals("noarg", shorts.factoryKind)
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            shorts.supportedVersions
        )
    }

    @Test
    fun `all Shorts player toggles are registered`() {
        assertEquals(32, ShortsPatch.PLAYER_COMPONENT_KEYS.size)
        assertEquals(9, ShortsPatch.MAIN_TOGGLE_KEYS.size)
        assertEquals(
            42,
            ShortsPatch.ALL_SETTING_KEYS.size
        )
        assertEquals(
            ShortsPatch.ALL_SETTING_KEYS.size,
            ShortsPatch.ALL_SETTING_KEYS.toSet().size
        )
    }

    @Test
    fun `Shorts option keys match runtime helper names`() {
        val expected = setOf(
            "shorts_autoplay",
            "shorts_autoplay_background",
            "disable_shorts_background_playback",
            "shorts_player_type",
            "hide_shorts_channel",
            "hide_shorts_home",
            "hide_shorts_search",
            "hide_shorts_subscriptions",
            "hide_shorts_video_description",
            "hide_shorts_history",
            "hide_shorts_like_button",
            "hide_shorts_dislike_button",
            "hide_shorts_comments_button",
            "hide_shorts_share_button",
            "hide_shorts_remix_button",
            "hide_shorts_sound_button",
            "hide_shorts_join_button",
            "hide_shorts_subscribe_button",
            "hide_shorts_paused_overlay_buttons",
            "hide_shorts_save_sound_button",
            "hide_shorts_use_sound_button",
            "hide_shorts_use_template_button",
            "hide_shorts_upcoming_button",
            "hide_shorts_effect_button",
            "hide_shorts_green_screen_button",
            "hide_shorts_hashtag_button",
            "hide_shorts_live_preview",
            "hide_shorts_new_posts_button",
            "hide_shorts_shop_button",
            "hide_shorts_tagged_products",
            "hide_shorts_search_suggestions",
            "hide_shorts_super_thanks_button",
            "hide_shorts_stickers",
            "hide_shorts_ai_button",
            "hide_shorts_auto_dubbed_label",
            "hide_shorts_location_label",
            "hide_shorts_channel_bar",
            "hide_shorts_info_panel",
            "hide_shorts_video_link_label",
            "hide_shorts_video_title",
            "hide_shorts_sound_metadata_label",
            "hide_shorts_navigation_bar"
        )
        assertEquals(expected, ShortsPatch.ALL_SETTING_KEYS.toSet())
        assertFalse("hide_shorts_preview_comment" in ShortsPatch.ALL_SETTING_KEYS)
    }
}
