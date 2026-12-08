package dev.appforge.patches

import dev.appforge.patches.youtube.YouTubePatches
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Guards the app-specific bundle registry used by the Manager. */
class PatchCatalogTest {

    @Test
    fun `finds the YouTube bundle by package`() {
        val bundle = assertNotNull(PatchCatalog.bundleFor("com.google.android.youtube"))

        assertEquals("YouTube", bundle.displayName)
        assertEquals(YouTubePatches, bundle)
        assertTrue(bundle.patchDescriptions.any { it.name == "Hide Ads" })
    }

    @Test
    fun `returns no patches for an unsupported app`() {
        assertNull(PatchCatalog.bundleFor("com.example.unknown"))
        assertTrue(PatchCatalog.descriptionsFor("com.example.unknown").isEmpty())
    }

    @Test
    fun `metadata drives descriptions`() {
        val hideAds = YouTubePatches.patchDescriptions.first { it.name == "Hide Ads" }

        assertTrue(hideAds.description.isNotBlank())
        assertTrue(hideAds.defaultEnabled)
        assertTrue(hideAds.factoryClass.endsWith("HideAdsPatch"))
        assertEquals("options", hideAds.factoryKind)
        assertEquals(
            listOf(YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION),
            hideAds.supportedVersions
        )
    }
}
