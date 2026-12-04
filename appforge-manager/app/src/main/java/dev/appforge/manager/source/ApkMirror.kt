package dev.appforge.manager.source

import java.net.URLEncoder

/**
 * Builds APKMirror URLs the same way ReVanced Manager's APKMirror downloader
 * does.
 *
 * Two entry points:
 * - [variantUrl] — the listing filtered by minimum Android API level. This is
 *   what older devices use so they only see builds that can actually install.
 * - [searchUrl] — a release search for the package (and optionally a version),
 *   used when the user explicitly overrides the target version.
 *
 * The implementation is deliberately free of Android APIs so it can be unit
 * tested on the JVM.
 */
object ApkMirror {

    const val YOUTUBE_PACKAGE = "com.google.android.youtube"

    private const val HOST = "www.apkmirror.com"

    /**
     * APKMirror's "variant" listing for a minimum API level.
     *
     * The page shows only builds whose minimum Android version is at most the
     * device's, newest first. Tiers are collapsed to the ones APKMirror publishes.
     */
    fun variantUrl(apiLevel: Int): String {
        val tier = when {
            apiLevel >= 29 -> 29 // Android 10+
            apiLevel >= 28 -> 28 // Android 9
            else -> 26           // Android 8
        }
        return "https://$HOST/apk/google-inc/youtube/" +
            "variant-%7B%22minapi_slug%22%3A%22minapi-$tier%22%7D/"
    }

    /**
     * Release search for [packageName], optionally narrowed to [version].
     */
    fun searchUrl(
        packageName: String = YOUTUBE_PACKAGE,
        version: String? = null
    ): String {
        val query = if (version.isNullOrBlank()) packageName else "$packageName $version"
        val encoded = URLEncoder.encode(query, "UTF-8")

        return "https://$HOST/?post_type=app_release&searchtype=apk&s=$encoded" +
            "&bundles%5B%5D=apk_files"
    }
}
