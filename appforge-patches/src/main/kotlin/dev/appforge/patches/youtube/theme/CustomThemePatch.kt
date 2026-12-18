package dev.appforge.patches.youtube.theme

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsGuards
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Custom Theme Patch
 *
 * Replaces YouTube's standard dark gray theme with an AMOLED pitch black theme
 * (#000000) to save battery on OLED screens and improve contrast.
 */
@PatchMetadata(
    name = "Custom Theme (AMOLED Black)",
    description = "Replaces the dark gray YouTube background with pure AMOLED pitch black for battery efficiency and high contrast.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME, versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class CustomThemePatch : BytecodePatch(
    fingerprints = setOf(
        ThemeFingerprints.themeResolverFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        // Force dark-mode / AMOLED style resolution to succeed while enabled.
        val resolver = ThemeFingerprints.themeResolverFingerprint.resultOrThrow
        SettingsGuards.guardBoolean(
            context,
            resolver.classDef,
            resolver.method,
            SETTING_KEY
        )
        SettingsRuntime.markApplied(context, SETTING_KEY)
    }

    companion object {
        const val SETTING_KEY = "custom_theme"
    }
}
