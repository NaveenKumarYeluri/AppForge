package dev.appforge.patches.youtube.background

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches

/**
 * # Background Playback Patch
 *
 * Enables audio playback to continue when YouTube is minimized or the device screen is locked.
 *
 * ## How it works:
 * 1. Locates the background playback authorization method.
 * 2. Forces it to return `true`, bypassing premium-only checks.
 * 3. Short-circuits the screen-off playback cessation trigger with `return-void`.
 */
@PatchMetadata(
    name = "Background Playback",
    description = "Enables uninterrupted video audio playback in the background and with the screen turned off.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME, versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true
)
class BackgroundPlayPatch : BytecodePatch(
    fingerprints = setOf(
        BackgroundPlayFingerprints.backgroundPlaybackPolicyFingerprint,
        BackgroundPlayFingerprints.screenOffHandlerFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        // 1. Force the background policy check to return true.
        val policy = BackgroundPlayFingerprints.backgroundPlaybackPolicyFingerprint.resultOrThrow
        context.proxy(policy.classDef)
            .findMutableMethod(policy.method.name)
            ?.replaceBodyWithBoolean(true)

        // 2. Disable the screen-off playback termination handler.
        val screenOff = BackgroundPlayFingerprints.screenOffHandlerFingerprint.resultOrThrow
        context.proxy(screenOff.classDef)
            .findMutableMethod(screenOff.method.name)
            ?.insertReturnVoidAtStart()
    }
}
