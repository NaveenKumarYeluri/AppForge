package dev.appforge.patches.youtube.misc

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the Miscellaneous settings catalog and option keys. */
class MiscOptionsTest {

    @Test
    fun `manager sees the Miscellaneous patch`() {
        val misc = YouTubePatches.patchDescriptions.first { it.name == "Miscellaneous" }

        assertTrue(misc.description.isNotBlank())
        assertTrue(misc.defaultEnabled)
        assertTrue(misc.factoryClass.endsWith("MiscPatch"))
        assertEquals("noarg", misc.factoryKind)
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            misc.supportedVersions
        )
    }

    @Test
    fun `all Miscellaneous option keys are registered once`() {
        assertEquals(
            MiscPatch.ALL_SETTING_KEYS.size,
            MiscPatch.ALL_SETTING_KEYS.toSet().size
        )
        assertEquals(14, MiscPatch.ALL_SETTING_KEYS.size)
        val expected = setOf(
            "misc_debug_logging",
            "misc_log_protocol_buffer",
            "misc_log_stack_traces",
            "misc_show_toast_on_error",
            "misc_gms_check_for_updates",
            "misc_spoof_video_streams_client_type",
            "misc_allow_android_vr_av1",
            "misc_show_client_in_stats_for_nerds",
            "misc_bypass_image_region_restrictions",
            "misc_bypass_url_redirects",
            "misc_disable_sign_in_to_tv_popup",
            "misc_revanced_language",
            "misc_sanitize_sharing_links",
            "misc_spoof_device_dimensions"
        )
        assertTrue(MiscPatch.ALL_SETTING_KEYS.toSet().containsAll(expected))
    }
}
