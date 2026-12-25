package dev.appforge.patches.youtube.returnyoutubedislike

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the Return YouTube Dislike settings catalog and option keys. */
class ReturnYouTubeDislikeOptionsTest {

    @Test
    fun `manager sees the Return YouTube Dislike patch`() {
        val ryd = YouTubePatches.patchDescriptions
            .first { it.name == "Return YouTube Dislike" }

        assertTrue(ryd.description.isNotBlank())
        assertTrue(ryd.defaultEnabled)
        assertTrue(ryd.factoryClass.endsWith("ReturnYouTubeDislikePatch"))
        assertEquals("noarg", ryd.factoryKind)
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            ryd.supportedVersions
        )
    }

    @Test
    fun `all Return YouTube Dislike option keys are registered once`() {
        assertEquals(
            ReturnYouTubeDislikePatch.ALL_SETTING_KEYS.size,
            ReturnYouTubeDislikePatch.ALL_SETTING_KEYS.toSet().size
        )
        assertEquals(6, ReturnYouTubeDislikePatch.ALL_SETTING_KEYS.size)
        val expected = setOf(
            "ryd_enabled",
            "ryd_show_on_shorts",
            "ryd_dislikes_as_percentage",
            "ryd_compact_like_button",
            "ryd_show_estimated_likes",
            "ryd_show_toast_if_api_not_available"
        )
        assertTrue(ReturnYouTubeDislikePatch.ALL_SETTING_KEYS.toSet().containsAll(expected))
    }
}
