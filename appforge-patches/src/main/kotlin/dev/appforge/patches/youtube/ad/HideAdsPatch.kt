package dev.appforge.patches.youtube.ad

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata

/**
 * # Hide Ads Patch
 *
 * Removes in-stream video ads, banner ads, and sponsored feed elements from YouTube.
 *
 * ## How it works:
 * 1. Fingerprint locates the ad playback trigger methods.
 * 2. Rewrites their bodies so ads can never run:
 *    - `void` trigger methods get an early `return-void`.
 *    - `boolean` checks such as `isAdPlayback()` are forced to return `false`.
 */
@PatchMetadata(
    name = "Hide Ads",
    description = "Removes in-stream video ads and sponsored banner elements from YouTube feeds and video player.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = "com.google.android.youtube"
        )
    ],
    enabled = true
)
class HideAdsPatch : BytecodePatch(
    fingerprints = setOf(
        HideAdsFingerprints.videoAdFingerprint,
        HideAdsFingerprints.bannerAdFingerprint,
        HideAdsFingerprints.isAdPlaybackFingerprint
    )
) {
    override fun execute(context: BytecodeContext) {
        // 1. Short-circuit video ad initialisation.
        HideAdsFingerprints.videoAdFingerprint.result?.let { result ->
            context.proxy(result.classDef)
                .findMutableMethod(result.method.name)
                ?.insertReturnVoidAtStart()
        }

        // 2. Short-circuit banner ad initialisation.
        HideAdsFingerprints.bannerAdFingerprint.result?.let { result ->
            context.proxy(result.classDef)
                .findMutableMethod(result.method.name)
                ?.insertReturnVoidAtStart()
        }

        // 3. Force the "is this an ad?" check to return false.
        HideAdsFingerprints.isAdPlaybackFingerprint.result?.let { result ->
            context.proxy(result.classDef)
                .findMutableMethod(result.method.name)
                ?.replaceBodyWithBoolean(false)
        }
    }
}
