package dev.appforge.manager.source

import android.os.Build

/**
 * Chooses a YouTube target based on the device's Android version.
 *
 * YouTube keeps raising its minimum Android version (modern builds require
 * Android 10), and Google blocks very old clients server-side. So the right
 * version depends on the phone:
 *
 * | Device            | Suggested target   |
 * |-------------------|--------------------|
 * | Android 10+ (29+) | current stable     |
 * | Android 9 (28)    | last 9-compatible  |
 * | Android 8 (26/27) | last 8-compatible  |
 *
 * These are defaults for display. The in-app APKMirror browser opens the
 * **API-filtered variant listing**, so it always reflects what APKMirror
 * actually offers for this device even when the table below goes stale.
 */
object DeviceTarget {

    /** Newest stable build at the time of writing (Android 10+). */
    private const val LATEST_STABLE = "21.47.483"

    /** Last release with an Android 9 (API 28) variant. */
    private const val LAST_ANDROID_9 = "21.23.485"

    /** Last release with an Android 8 (API 26) variant. */
    private const val LAST_ANDROID_8 = "20.26.46"

    /** Best-known target for this device. */
    fun recommendedVersion(): String = recommendedVersionFor(Build.VERSION.SDK_INT)

    /**
     * Pure mapping from an API level to the best-known compatible version.
     *
     * Kept free of Android APIs so it can be unit tested.
     */
    fun recommendedVersionFor(apiLevel: Int): String = when {
        apiLevel >= 29 -> LATEST_STABLE      // Android 10+
        apiLevel >= 28 -> LAST_ANDROID_9     // Android 9
        else -> LAST_ANDROID_8               // Android 8
    }

    /** Human-readable device summary for the UI. */
    fun deviceSummary(): String =
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    /**
     * URL to open in the APKMirror browser.
     *
     * With a user override we search for that exact version; otherwise we open
     * the variant listing for this device's API level so only installable builds
     * are shown.
     */
    fun browseUrl(version: String?, hasOverride: Boolean): String =
        if (hasOverride && !version.isNullOrBlank()) {
            ApkMirror.searchUrl(version = version)
        } else {
            ApkMirror.variantUrl(Build.VERSION.SDK_INT)
        }
}
