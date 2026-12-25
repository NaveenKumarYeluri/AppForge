package dev.appforge.patches.youtube.sponsorblock

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the SponsorBlock settings catalog and option keys. */
class SponsorBlockOptionsTest {

    @Test
    fun `manager sees the SponsorBlock patch`() {
        val sponsorBlock = YouTubePatches.patchDescriptions
            .first { it.name == "SponsorBlock" }

        assertTrue(sponsorBlock.description.isNotBlank())
        assertTrue(sponsorBlock.defaultEnabled)
        assertTrue(sponsorBlock.factoryClass.endsWith("SponsorBlockPatch"))
        assertEquals("noarg", sponsorBlock.factoryKind)
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            sponsorBlock.supportedVersions
        )
    }

    @Test
    fun `all SponsorBlock option keys are registered once`() {
        assertEquals(
            SponsorBlockPatch.ALL_SETTING_KEYS.size,
            SponsorBlockPatch.ALL_SETTING_KEYS.toSet().size
        )
        assertEquals(36, SponsorBlockPatch.ALL_SETTING_KEYS.size)
        val expected = setOf(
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
            "sponsorblock_api_url",
            "sponsorblock_category_sponsor",
            "sponsorblock_category_sponsor_color",
            "sponsorblock_category_selfpromo",
            "sponsorblock_category_selfpromo_color",
            "sponsorblock_category_music_offtopic",
            "sponsorblock_category_music_offtopic_color"
        )
        assertTrue(SponsorBlockPatch.ALL_SETTING_KEYS.toSet().containsAll(expected))
    }
}
