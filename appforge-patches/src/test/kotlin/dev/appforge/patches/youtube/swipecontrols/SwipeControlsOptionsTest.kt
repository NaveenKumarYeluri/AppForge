package dev.appforge.patches.youtube.swipecontrols

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the Swipe controls settings catalog and option keys. */
class SwipeControlsOptionsTest {

    @Test
    fun `manager sees the Swipe controls patch`() {
        val swipe = YouTubePatches.patchDescriptions.first { it.name == "Swipe controls" }

        assertTrue(swipe.description.isNotBlank())
        assertTrue(swipe.defaultEnabled)
        assertTrue(swipe.factoryClass.endsWith("SwipeControlsPatch"))
        assertEquals("noarg", swipe.factoryKind)
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            swipe.supportedVersions
        )
    }

    @Test
    fun `all Swipe controls option keys are registered once`() {
        assertEquals(
            SwipeControlsPatch.ALL_SETTING_KEYS.size,
            SwipeControlsPatch.ALL_SETTING_KEYS.toSet().size
        )
        assertEquals(14, SwipeControlsPatch.ALL_SETTING_KEYS.size)
        val expected = setOf(
            "swipe_controls_enable_brightness",
            "swipe_controls_enable_volume",
            "swipe_controls_press_to_swipe",
            "swipe_controls_haptic_feedback",
            "swipe_controls_save_restore_brightness",
            "swipe_controls_auto_brightness",
            "swipe_controls_overlay_style",
            "swipe_controls_overlay_background_opacity",
            "swipe_controls_overlay_brightness_color",
            "swipe_controls_overlay_volume_color",
            "swipe_controls_overlay_text_size",
            "swipe_controls_overlay_timeout",
            "swipe_controls_magnitude_threshold",
            "swipe_controls_volume_sensitivity"
        )
        assertTrue(SwipeControlsPatch.ALL_SETTING_KEYS.toSet().containsAll(expected))
    }
}
