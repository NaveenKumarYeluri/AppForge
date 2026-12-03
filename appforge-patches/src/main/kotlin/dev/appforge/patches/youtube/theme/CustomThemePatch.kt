package dev.appforge.patches.youtube.theme

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata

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
            packageName = "com.google.android.youtube"
        )
    ],
    enabled = true
)
class CustomThemePatch : BytecodePatch(
    fingerprints = setOf(
        ThemeFingerprints.themeResolverFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        // Force dark-mode / AMOLED style resolution to succeed.
        ThemeFingerprints.themeResolverFingerprint.result?.let { result ->
            context.proxy(result.classDef)
                .findMutableMethod(result.method.name)
                ?.replaceBodyWithBoolean(true)
        }
    }
}
