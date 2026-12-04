package dev.appforge.manager.source

import android.net.Uri

/**
 * Builds APKMirror URLs the same way ReVanced Manager's APKMirror downloader
 * does: a release search scoped to the package (and optionally a version).
 *
 * Using a search URL means the user lands on the exact listing instead of
 * hunting through the site, and the `bundles[]=apk_files` filter keeps split
 * "APK" variants visible alongside bundles.
 */
object ApkMirror {

    const val YOUTUBE_PACKAGE = "com.google.android.youtube"

    private const val HOST = "www.apkmirror.com"

    /**
     * APKMirror's "variant" listing for a minimum API level, e.g. Android 9 (28).
     *
     * This page shows only builds that can run on that API level, newest first —
     * which is exactly what an older device should see, without us having to know
     * the last compatible version number in advance.
     */
    fun variantUrl(apiLevel: Int): String {
        // Collapse to the tiers APKMirror actually has listings for.
        val tier = when {
            apiLevel >= 29 -> 29 // Android 10+
            apiLevel >= 28 -> 28 // Android 9
            else -> 26           // Android 8
        }
        return "https://$HOST/apk/google-inc/youtube/" +
            "variant-%7B%22minapi_slug%22%3A%22minapi-$tier%22%7D/"
    }

    /**
     * @param packageName Android package to search for.
     * @param version Suggested version to append, or `null` for all releases.
     */
    fun searchUrl(
        packageName: String = YOUTUBE_PACKAGE,
        version: String? = null
    ): String {
        val query = if (version.isNullOrBlank()) packageName else "$packageName $version"

        return Uri.Builder()
            .scheme("https")
            .authority(HOST)
            .appendQueryParameter("post_type", "app_release")
            .appendQueryParameter("searchtype", "apk")
            .appendQueryParameter("s", query)
            .appendQueryParameter("bundles[]", "apk_files")
            .build()
            .toString()
    }
}
