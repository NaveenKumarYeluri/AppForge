package dev.appforge.patches.youtube.shorts

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsGuards
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * Stops YouTube from opening the Shorts player automatically on startup when it
 * was the last screen used. Runtime-toggleable via AppForge Settings.
 */
@PatchMetadata(
    name = "Disable resuming Shorts on startup",
    description = "Open the normal home feed instead of resuming the Shorts player when YouTube starts.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    dependencies = [AppForgeSettingsPatch::class],
    enabled = true
)
class DisableResumingShortsOnStartupPatch : BytecodePatch(
    fingerprints = setOf(ShortsStartupFingerprints.userWasInShortsConfigFingerprint)
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val target = ShortsStartupFingerprints.userWasInShortsConfigFingerprint.resultOrThrow
        SettingsGuards.guardBoolean(
            context,
            target.classDef,
            target.method,
            SETTING_KEY,
            forcedValue = false
        )
        SettingsRuntime.markApplied(context, SETTING_KEY)
    }

    companion object {
        const val SETTING_KEY = "disable_resuming_shorts_on_startup"
    }
}
