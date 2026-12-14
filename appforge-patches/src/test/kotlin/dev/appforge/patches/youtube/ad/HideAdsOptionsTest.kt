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
    fun `only enabled options contribute fingerprints`() {
        // The shared ad-slot handler is always included once Hide Ads is active.
        assertEquals(1, HideAdsPatch(setOf(AD_OPTION_VIDEO)).fingerprints.size)
        assertEquals(
            2,
            HideAdsPatch(setOf(AD_OPTION_VIDEO, AD_OPTION_SHORTS)).fingerprints.size
        )
    }

    @Test
    fun `default options cover every ad surface`() {
        assertEquals(4, HideAdsPatch().fingerprints.size)
    }

    @Test
    fun `manager sees the ad options`() {
        val hideAds = YouTubePatches.patchDescriptions.first { it.name == "Hide Ads" }

        assertEquals(
            listOf("video", "feed", "shorts", "overlay"),
            hideAds.options.map { it.id }
        )
    }
}
