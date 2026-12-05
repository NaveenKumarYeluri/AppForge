package dev.appforge.manager.source

import android.content.Context

/**
 * Preferences for how long the source APK is retained.
 *
 * Saved builds are always kept when a patch run fails, so the user can retry
 * without re-downloading. On success the APK is deleted unless the user opts in
 * to keeping it here.
 */
object SourcePreferences {

    private const val PREFS = "appforge_sources"
    private const val KEY_KEEP = "keep_after_patch"

    /** Whether to keep the source APK after a successful patch. */
    fun keepAfterPatch(context: Context): Boolean =
        prefs(context).getBoolean(KEY_KEEP, false)

    fun setKeepAfterPatch(context: Context, keep: Boolean) {
        prefs(context).edit().putBoolean(KEY_KEEP, keep).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
