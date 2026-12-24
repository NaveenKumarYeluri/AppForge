package dev.appforge.patches.youtube.general

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Guards the General settings catalog and ported option keys. */
class GeneralOptionsTest {

    @Test
    fun `manager sees the General patch`() {
        val general = YouTubePatches.patchDescriptions.first { it.name == "General" }

        assertTrue(general.description.isNotBlank())
        assertTrue(general.defaultEnabled)
        assertTrue(general.factoryClass.endsWith("GeneralPatch"))
        assertEquals("noarg", general.factoryKind)
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            general.supportedVersions
        )
    }

    @Test
    fun `all General option keys are registered once`() {
        assertEquals(
            GeneralPatch.ALL_SETTING_KEYS.size,
            GeneralPatch.ALL_SETTING_KEYS.toSet().size
        )
        assertEquals(25, GeneralPatch.ALL_SETTING_KEYS.size)
        val expected = setOf(
            "general_enable_custom_filter",
            "general_custom_filter",
            "general_nav_hide_home",
            "general_nav_hide_shorts",
            "general_nav_hide_create",
            "general_nav_hide_subscriptions",
            "general_nav_hide_notifications",
            "general_nav_switch_create_notifications",
            "general_nav_hide_labels",
            "general_nav_narrow_buttons",
            "general_toolbar_hide_create",
            "general_toolbar_hide_notifications",
            "general_toolbar_hide_search",
            "general_start_page",
            "general_always_change_start_page",
            "general_disable_translucent_status_bar",
            "general_enable_gradient_loading_screen",
            "general_header_logo",
            "general_layout_form_factor",
            "general_remove_viewer_discretion_dialog",
            "general_restore_old_settings_menus",
            "general_show_setting_icons",
            "general_disable_bold_icons",
            "general_show_settings_search_history",
            "general_splash_screen_style"
        )
        assertTrue(GeneralPatch.ALL_SETTING_KEYS.toSet().containsAll(expected))
    }
}
