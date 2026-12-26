package dev.appforge.patches.youtube.alternativethumbnails

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the Alternative thumbnails settings catalog and option keys. */
class AlternativeThumbnailsOptionsTest {

    @Test
    fun `manager sees the Alternative thumbnails patch`() {
        val alt = YouTubePatches.patchDescriptions
            .first { it.name == "Alternative thumbnails" }

        assertTrue(alt.description.isNotBlank())
        assertTrue(alt.defaultEnabled)
        assertTrue(alt.factoryClass.endsWith("AlternativeThumbnailsPatch"))
        assertEquals("noarg", alt.factoryKind)
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            alt.supportedVersions
        )
    }

    @Test
    fun `all Alternative thumbnails option keys are registered once`() {
        assertEquals(
            AlternativeThumbnailsPatch.ALL_SETTING_KEYS.size,
            AlternativeThumbnailsPatch.ALL_SETTING_KEYS.toSet().size
        )
        assertEquals(10, AlternativeThumbnailsPatch.ALL_SETTING_KEYS.size)
        val expected = setOf(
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
        assertTrue(AlternativeThumbnailsPatch.ALL_SETTING_KEYS.toSet().containsAll(expected))
    }
}
