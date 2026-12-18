package dev.appforge.patches.youtube.background

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsGuards
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * # Background Playback Patch
 *
 * Enables audio playback to continue when YouTube is minimized or the device screen is locked.
 *
 * The restriction is enforced by a public static boolean eligibility method. The
 * fingerprint locates it by instruction structure and the patch forces it to
 * return `true`. On 21.23.485 the pattern resolves to exactly one method.
 */
@PatchMetadata(
    name = "Background Playback",
    description = "Enables uninterrupted video audio playback in the background and with the screen turned off.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    dependencies = [AppForgeSettingsPatch::class]
)
class BackgroundPlayPatch : BytecodePatch(
    fingerprints = setOf(BackgroundPlayFingerprints.backgroundPlaybackPolicyFingerprint)
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val policy = BackgroundPlayFingerprints.backgroundPlaybackPolicyFingerprint.resultOrThrow
        SettingsGuards.guardBoolean(
            context,
            policy.classDef,
            policy.method,
            SETTING_KEY
        )
        SettingsRuntime.markApplied(context, SETTING_KEY)
    }

    companion object {
        const val SETTING_KEY = "background_playback"
    }
}
