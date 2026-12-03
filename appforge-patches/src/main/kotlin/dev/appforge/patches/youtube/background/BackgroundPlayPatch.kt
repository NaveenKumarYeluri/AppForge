package dev.appforge.patches.youtube.background

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata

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
            packageName = "com.google.android.youtube"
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
        BackgroundPlayFingerprints.backgroundPlaybackPolicyFingerprint.result?.let { result ->
            context.proxy(result.classDef)
                .findMutableMethod(result.method.name)
                ?.replaceBodyWithBoolean(true)
        }

        // 2. Disable the screen-off playback termination handler.
        BackgroundPlayFingerprints.screenOffHandlerFingerprint.result?.let { result ->
            context.proxy(result.classDef)
                .findMutableMethod(result.method.name)
                ?.insertReturnVoidAtStart()
        }
    }
}
