package dev.appforge.patches.youtube.ad

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/**
 * Guards the granular ad-blocking wiring: each enabled option contributes its own
 * fingerprint, and the registry exposes the options to the Manager.
 */
class HideAdsOptionsTest {

    @Test
    fun `only video option contributes video fingerprints`() {
        // In-stream ads use two checks: the ad-break scheduler and the
        // player-bytes ad layout builder.
        assertEquals(2, HideAdsPatch(setOf(AD_OPTION_VIDEO)).fingerprints.size)
        // The Elements/Litho filter is located by bytecode shape at runtime;
        // other surfaces use their own hooks instead of declared fingerprints.
        assertEquals(0, HideAdsPatch(setOf(AD_OPTION_FEED)).fingerprints.size)
        assertEquals(0, HideAdsPatch(setOf(AD_OPTION_SHORTS)).fingerprints.size)
    }

    @Test
    fun `default options cover every ad surface`() {
        assertEquals(2, HideAdsPatch().fingerprints.size)
        assertEquals(
            setOf(
                AD_OPTION_VIDEO,
                AD_OPTION_FEED,
                AD_OPTION_SHORTS,
                AD_OPTION_OVERLAY,
                AD_OPTION_PROMOTION
            ),
            HideAdsPatch.DEFAULT_OPTIONS
        )
    }

    @Test
    fun `manager sees the ad options`() {
        val hideAds = YouTubePatches.patchDescriptions.first { it.name == "Hide Ads" }

        assertEquals(
            listOf("video", "feed", "shorts", "overlay", "promotion"),
            hideAds.options.map { it.id }
        )
    }
}
