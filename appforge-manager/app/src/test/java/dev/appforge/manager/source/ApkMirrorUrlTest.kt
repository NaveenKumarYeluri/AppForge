package dev.appforge.manager.source

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Verifies the APKMirror URL selection that drives the in-app browser.
 *
 * These are pure JVM tests: [ApkMirror] and [DeviceTarget.browseUrl] avoid Android
 * APIs so the URL logic can be checked without a device.
 */
class ApkMirrorUrlTest {

    @Test
    fun `variant url collapses to known API tiers`() {
        assertTrue(ApkMirror.variantUrl(26).contains("minapi-26"))
        assertTrue(ApkMirror.variantUrl(27).contains("minapi-26"))
        assertTrue(ApkMirror.variantUrl(28).contains("minapi-28"))
        assertTrue(ApkMirror.variantUrl(29).contains("minapi-29"))
        assertTrue(ApkMirror.variantUrl(34).contains("minapi-29"))
    }

    @Test
    fun `variant url points at the youtube variant listing`() {
        assertEquals(
            "https://www.apkmirror.com/apk/google-inc/youtube/" +
                "variant-%7B%22minapi_slug%22%3A%22minapi-28%22%7D/",
            ApkMirror.variantUrl(28)
        )
    }

    @Test
    fun `search url encodes the version query`() {
        val url = ApkMirror.searchUrl(version = "21.23.485")

        assertTrue(url.startsWith("https://www.apkmirror.com/?"))
        assertTrue(url.contains("post_type=app_release"))
        assertTrue(url.contains("searchtype=apk"))
        assertTrue(url.contains("s=com.google.android.youtube+21.23.485"))
        assertTrue(url.contains("bundles%5B%5D=apk_files"))
    }

    @Test
    fun `override uses a version search, default uses the variant listing`() {
        val override = DeviceTarget.browseUrl("21.23.485", hasOverride = true)
        assertTrue(override.contains("s=com.google.android.youtube+21.23.485"))

        // In a JVM test Build.VERSION.SDK_INT defaults to 0, which maps to the
        // Android 8 tier; the important part is that no version search is used.
        val automatic = DeviceTarget.browseUrl("21.23.485", hasOverride = false)
        assertTrue(automatic.contains("/variant-"))
        assertTrue(!automatic.contains("searchtype=apk"))
    }

    @Test
    fun `android 10 and newer get the latest stable build`() {
        assertEquals("21.47.483", DeviceTarget.recommendedVersionFor(29))
        assertEquals("21.47.483", DeviceTarget.recommendedVersionFor(34))
    }

    @Test
    fun `android 9 gets the last compatible build`() {
        assertEquals("21.23.485", DeviceTarget.recommendedVersionFor(28))
    }

    @Test
    fun `android 8 gets the last compatible build`() {
        assertEquals("20.26.46", DeviceTarget.recommendedVersionFor(26))
        assertEquals("20.26.46", DeviceTarget.recommendedVersionFor(27))
    }
}
