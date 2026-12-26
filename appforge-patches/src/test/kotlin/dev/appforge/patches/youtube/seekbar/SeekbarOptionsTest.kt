package dev.appforge.patches.youtube.seekbar

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the Seekbar settings catalog and option keys. */
class SeekbarOptionsTest {

    @Test
    fun `manager sees the Seekbar patch`() {
        val seekbar = YouTubePatches.patchDescriptions.first { it.name == "Seekbar" }

        assertTrue(seekbar.description.isNotBlank())
        assertTrue(seekbar.defaultEnabled)
        assertTrue(seekbar.factoryClass.endsWith("SeekbarPatch"))
        assertEquals("noarg", seekbar.factoryKind)
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            seekbar.supportedVersions
        )
    }

    @Test
    fun `all Seekbar option keys are registered once`() {
        assertEquals(SeekbarPatch.ALL_SETTING_KEYS.size, SeekbarPatch.ALL_SETTING_KEYS.toSet().size)
        assertEquals(10, SeekbarPatch.ALL_SETTING_KEYS.size)
        val expected = setOf(
            "seekbar_disable_precise_seeking",
            "seekbar_enable_custom_color",
            "seekbar_custom_color",
            "seekbar_custom_accent_color",
            "seekbar_enable_large_fullscreen",
            "seekbar_enable_slide_to_seek",
            "seekbar_enable_tap_to_seek",
            "seekbar_hide_player_seekbar",
            "seekbar_hide_thumbnails_seekbar",
            "seekbar_hide_timestamp"
        )
        assertTrue(SeekbarPatch.ALL_SETTING_KEYS.toSet().containsAll(expected))
    }
}
