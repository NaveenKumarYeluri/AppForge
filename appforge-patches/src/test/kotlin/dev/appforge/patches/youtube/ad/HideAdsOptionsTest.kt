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
                AD_OPTION_CREATOR_STORE_SHELF,
                AD_OPTION_END_SCREEN_STORE_BANNER,
                AD_OPTION_OVERLAY,
                AD_OPTION_FEED,
                AD_OPTION_MERCHANDISE,
                AD_OPTION_PROMOTION,
                AD_OPTION_PLAYER_POPUP,
                AD_OPTION_SELF_SPONSOR,
                AD_OPTION_SHOPPING_LINKS,
                AD_OPTION_VIEW_PRODUCTS,
                AD_OPTION_YOUTUBE_PREMIUM,
                AD_OPTION_SHORTS
            ),
            HideAdsPatch.DEFAULT_OPTIONS
        )
    }

    @Test
    fun `manager sees the ad options`() {
        val hideAds = YouTubePatches.patchDescriptions.first { it.name == "Hide Ads" }

        assertEquals(
            listOf(
                "video",
                "creator_store_shelf",
                "end_screen_store_banner",
                "overlay",
                "feed",
                "merchandise",
                "promotion",
                "player_popup",
                "self_sponsor",
                "shopping_links",
                "view_products",
                "youtube_premium",
                "shorts"
            ),
            hideAds.options.map { it.id }
        )
    }
}
