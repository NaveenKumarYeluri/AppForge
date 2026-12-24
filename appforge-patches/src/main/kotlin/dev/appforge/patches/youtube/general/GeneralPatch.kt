package dev.appforge.patches.youtube.general

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.ad.HideAdsPatch
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # General
 *
 * Ports the ReVanced Extended General settings page to AppForge Settings:
 * - custom Elements/Litho component filters through the shared element filter
 * - navigation bar button hiding/switching/labels/narrow layout
 * - toolbar Search/Notifications/Create hiding
 * - change start page (+ always change start page)
 * - status bar translucency, gradient loading screen and splash screen style
 * - header logo styles (Default, Regular, Premium, AppForge, AppForge minimal)
 * - layout form factor (Default, Phone, Tablet, Automotive)
 * - viewer discretion dialog and old settings menu switches
 * - AppForge settings icon visibility/boldness options
 * - Spoof app version target selection (when the optional patch is applied)
 *
 * Runtime behavior lives in `AppForgeGeneral.java` and is called from the
 * existing theme/feed/shorts/filter hooks. This patch marks the General keys
 * as applied and installs the shared Elements filter when needed.
 *
 * Implementation is independent AppForge code inspired by ReVanced Extended's
 * General patches (see README Credits); ReVanced code is not copied.
 */
@PatchMetadata(
    name = "General",
    description = "General menu options: custom filter, navigation buttons, toolbar, start page, status bar, loading screen, header logo, layout form factor, viewer discretion dialog, settings icons, splash screen style and spoof app version.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class GeneralPatch : BytecodePatch() {

    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        try {
            HideAdsPatch().ensureElementFilter(context)
        } catch (_: Throwable) {
            // Other General hooks still apply even if the shared converter
            // cannot be hooked on an unsupported build.
        }
        for (key in ALL_SETTING_KEYS) {
            SettingsRuntime.markApplied(context, key)
        }
    }

    companion object {
        val ALL_SETTING_KEYS = listOf(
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
    }
}
