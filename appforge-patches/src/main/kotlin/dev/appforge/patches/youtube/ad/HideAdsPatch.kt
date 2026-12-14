package dev.appforge.patches.youtube.ad

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.fingerprint.MethodFingerprint
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.patch.PatchOption
import dev.appforge.patches.youtube.YouTubePatches

/**
 * # Hide Ads Patch
 *
 * Blocks the ad surfaces the user selects. Each option maps to its own
 * fingerprint and is applied independently:
 *
 * - **video** — in-stream video ads (ad break handlers)
 * - **feed** — sponsored cards in the home/search feed
 * - **shorts** — ads between Shorts
 * - **overlay** — banner/overlay ads above the player
 *
 * Options that cannot be located on the installed version are skipped, so one
 * unavailable surface does not fail the whole patch. The patch only fails when
 * **none** of the selected surfaces could be found.
 */
@PatchMetadata(
    name = "Hide Ads",
    description = "Blocks the selected ad types: in-stream video ads, feed cards, Shorts ads and overlays.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true,
    options = [
        PatchOption(
            id = AD_OPTION_VIDEO,
            label = "In-stream video ads",
            description = "Ads played before or during a video."
        ),
        PatchOption(
            id = AD_OPTION_FEED,
            label = "Feed & sponsored cards",
            description = "Promoted posts in the home and search feeds."
        ),
        PatchOption(
            id = AD_OPTION_SHORTS,
            label = "Shorts ads",
            description = "Ads inserted between Shorts."
        ),
        PatchOption(
            id = AD_OPTION_OVERLAY,
            label = "Banner & overlay ads",
            description = "Banners shown over the player."
        )
    ]
)
class HideAdsPatch(
    private val enabledOptions: Set<String> = DEFAULT_OPTIONS
) : BytecodePatch(
    fingerprints = buildSet {
        if (enabledOptions.isNotEmpty()) {
            // The shared ad-slot handler covers video, feed and Shorts ads on
            // builds where surface-specific anchors are unavailable.
            add(HideAdsFingerprints.videoAdFingerprint)
        }
        if (AD_OPTION_FEED in enabledOptions) add(HideAdsFingerprints.feedAdFingerprint)
        if (AD_OPTION_SHORTS in enabledOptions) add(HideAdsFingerprints.shortsAdFingerprint)
        if (AD_OPTION_OVERLAY in enabledOptions) add(HideAdsFingerprints.overlayAdFingerprint)
    },
    // Individual surfaces may be missing on some versions; don't fail the patch
    // for the ones that are present.
    requireAllFingerprints = false
) {
    override fun execute(context: BytecodeContext) {
        var applied = 0

        fun neutralize(fingerprint: MethodFingerprint) {
            fingerprint.result?.let { result ->
                context.proxy(result.classDef)
                    .findMutableMethod(result.method.name)
                    ?.insertReturnVoidAtStart()
                applied++
            }
        }

        if (enabledOptions.isNotEmpty()) {
            neutralize(HideAdsFingerprints.videoAdFingerprint)
        }
        if (AD_OPTION_FEED in enabledOptions) neutralize(HideAdsFingerprints.feedAdFingerprint)
        if (AD_OPTION_SHORTS in enabledOptions) neutralize(HideAdsFingerprints.shortsAdFingerprint)
        if (AD_OPTION_OVERLAY in enabledOptions) neutralize(HideAdsFingerprints.overlayAdFingerprint)

        if (applied == 0) {
            throw PatchException(
                "None of the selected ad types could be located in this YouTube version. " +
                    "Try one of the supported versions shown in the dashboard."
            )
        }
    }

    companion object {
        val DEFAULT_OPTIONS = setOf(
            AD_OPTION_VIDEO, AD_OPTION_FEED, AD_OPTION_SHORTS, AD_OPTION_OVERLAY
        )
    }
}

/** Option ids shared with [PatchMetadata] and the Manager UI. */
const val AD_OPTION_VIDEO = "video"
const val AD_OPTION_FEED = "feed"
const val AD_OPTION_SHORTS = "shorts"
const val AD_OPTION_OVERLAY = "overlay"
