package dev.appforge.patches.youtube.video

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the Video settings catalog and option keys. */
class VideoOptionsTest {

    @Test
    fun `manager sees the Video patch`() {
        val video = YouTubePatches.patchDescriptions.first { it.name == "Video" }

        assertTrue(video.description.isNotBlank())
        assertTrue(video.defaultEnabled)
        assertTrue(video.factoryClass.endsWith("VideoPatch"))
        assertEquals("noarg", video.factoryKind)
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            video.supportedVersions
        )
    }

    @Test
    fun `all Video option keys are registered once`() {
        assertEquals(
            VideoPatch.ALL_SETTING_KEYS.size,
            VideoPatch.ALL_SETTING_KEYS.toSet().size
        )
        assertEquals(19, VideoPatch.ALL_SETTING_KEYS.size)
        val expected = setOf(
            "video_default_quality_mobile",
            "video_default_quality_wifi",
            "video_remember_quality_changes",
            "video_default_shorts_quality_mobile",
            "video_default_shorts_quality_wifi",
            "video_remember_shorts_quality_changes",
            "video_show_toast_on_video_quality_changes",
            "video_show_advanced_video_quality_menu",
            "video_hide_premium_quality_options",
            "video_disable_hdr_video",
            "video_force_avc",
            "video_force_original_audio_language",
            "video_custom_playback_speed_menu",
            "video_restore_old_playback_speed_menu",
            "video_custom_playback_speeds",
            "video_custom_tap_and_hold_speed",
            "video_default_playback_speed",
            "video_remember_playback_speed_changes",
            "video_show_toast_on_playback_speed_changes"
        )
        assertTrue(VideoPatch.ALL_SETTING_KEYS.toSet().containsAll(expected))
    }
}
