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
