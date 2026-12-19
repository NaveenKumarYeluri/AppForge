package dev.appforge.patches.youtube.captions

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches
import dev.appforge.patches.youtube.settings.AppForgeSettingsPatch
import dev.appforge.patches.youtube.settings.SettingsGuards
import dev.appforge.patches.youtube.settings.SettingsRuntime

/**
 * Stops YouTube from force-enabling automatic captions when a video starts.
 * Ported from ReVanced's "Disable forced auto captions" patch and exposed as an
 * in-app runtime toggle.
 */
@PatchMetadata(
    name = "Disable forced auto captions",
    description = "Prevents YouTube from automatically turning on captions when a video starts.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    dependencies = [AppForgeSettingsPatch::class],
    enabled = true
)
class DisableForcedAutoCaptionsPatch : BytecodePatch(
    fingerprints = setOf(AutoCaptionsFingerprints.subtitleTrackFingerprint)
) {
    override fun execute(context: BytecodeContext) {
        SettingsRuntime.ensureHelper(context)
        val target = AutoCaptionsFingerprints.subtitleTrackFingerprint.resultOrThrow
        SettingsGuards.guardBoolean(
            context,
            target.classDef,
            target.method,
            SETTING_KEY
        )
        SettingsRuntime.markApplied(context, SETTING_KEY)
    }

    companion object {
        const val SETTING_KEY = "disable_forced_auto_captions"
    }
}
