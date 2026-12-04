package dev.appforge.patches.youtube.ad

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches

/**
 * # Hide Ads Patch
 *
 * Removes in-stream video ads, banner ads, and sponsored feed elements from YouTube.
 *
 * ## How it works:
 * 1. Fingerprints locate the ad playback trigger methods.
 * 2. Their bodies are rewritten so ads can never run:
 *    - `void` trigger methods get an early `return-void`.
 *    - `boolean` checks such as `isAdPlayback()` are forced to return `false`.
 */
@PatchMetadata(
    name = "Hide Ads",
    description = "Removes in-stream video ads and sponsored banner elements from YouTube feeds and video player.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME, versions = [YouTubePatches.TARGET_VERSION]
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
        val videoAd = HideAdsFingerprints.videoAdFingerprint.resultOrThrow
        context.proxy(videoAd.classDef)
            .findMutableMethod(videoAd.method.name)
            ?.insertReturnVoidAtStart()

        // 2. Short-circuit banner ad initialisation.
        val bannerAd = HideAdsFingerprints.bannerAdFingerprint.resultOrThrow
        context.proxy(bannerAd.classDef)
            .findMutableMethod(bannerAd.method.name)
            ?.insertReturnVoidAtStart()

        // 3. Force the "is this an ad?" check to return false.
        val adCheck = HideAdsFingerprints.isAdPlaybackFingerprint.resultOrThrow
        context.proxy(adCheck.classDef)
            .findMutableMethod(adCheck.method.name)
            ?.replaceBodyWithBoolean(false)
    }
}
