package dev.appforge.patches.youtube.feed

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the Feed settings catalog and option keys. */
class FeedOptionsTest {

    @Test
    fun `manager sees the Feed patch`() {
        val feed = YouTubePatches.patchDescriptions.first { it.name == "Feed" }

        assertTrue(feed.description.isNotBlank())
        assertTrue(feed.defaultEnabled)
        assertTrue(feed.factoryClass.endsWith("FeedPatch"))
        assertEquals("noarg", feed.factoryKind)
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            feed.supportedVersions
        )
    }

    @Test
    fun `all Feed option keys are registered once`() {
        assertEquals(
            FeedPatch.ALL_SETTING_KEYS.size,
            FeedPatch.ALL_SETTING_KEYS.toSet().size
        )
        assertEquals(41, FeedPatch.ALL_SETTING_KEYS.size)
        val expected = setOf(
            "feed_hide_album_cards",
            "feed_hide_artist_cards",
            "feed_hide_chips_shelf",
            "feed_hide_community_posts",
            "feed_hide_floating_microphone_button",
            "feed_hide_horizontal_shelves",
            "feed_hide_image_shelf",
            "feed_hide_latest_posts",
            "feed_hide_latest_videos_button",
            "feed_hide_mix_playlists",
            "feed_hide_movies_section",
            "feed_hide_notify_me_button",
            "feed_hide_show_more_button",
            "feed_hide_surveys",
            "feed_hide_ticket_shelf",
            "feed_hide_upload_time",
            "feed_hide_video_recommendation_labels",
            "feed_hide_view_count",
            "feed_hide_visual_spacer",
            "feed_hide_you_may_like_section",
            "feed_hide_youtube_doodles",
            "feed_enable_feed_flyout_menu_filter",
            "feed_flyout_menu_filter",
            "feed_enable_channel_tab_filter",
            "feed_channel_tab_filter",
            "feed_hide_channel_community_button",
            "feed_hide_channel_for_you_shelf",
            "feed_hide_channel_join_button",
            "feed_hide_channel_links_preview",
            "feed_hide_channel_members_shelf",
            "feed_hide_channel_store_button",
            "feed_hide_channel_subscribe_button",
            "feed_filter_bar_hide_in_feeds",
            "feed_filter_bar_hide_in_related_videos",
            "feed_filter_bar_hide_in_search_results",
            "feed_filter_bar_hide_in_watch_history",
            "feed_keyword_hide_home",
            "feed_keyword_hide_subscriptions",
            "feed_keyword_hide_search",
            "feed_keyword_list",
            "feed_keyword_match_whole_words"
        )
        assertTrue(FeedPatch.ALL_SETTING_KEYS.toSet().containsAll(expected))
    }
}
