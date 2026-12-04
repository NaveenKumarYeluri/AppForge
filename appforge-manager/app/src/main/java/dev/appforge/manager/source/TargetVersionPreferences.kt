package dev.appforge.manager.source

import android.content.Context

/**
 * Remembers which YouTube release the user wants to patch.
 *
 * The default is **device-aware** ([DeviceTarget]): modern phones get the latest
 * stable build, while older Android versions are pointed at the last release that
 * still supports them. Users can override the version, and the choice is used for
 * the APKMirror search.
 */
object TargetVersionPreferences {

    private const val PREFS = "appforge_target"
    private const val KEY_VERSION = "version"

    /**
     * The user's chosen version, or the device-appropriate default.
     */
    fun target(context: Context): String =
        prefs(context).getString(KEY_VERSION, null) ?: DeviceTarget.recommendedVersion()

    /** Whether the user explicitly picked a version. */
    fun hasOverride(context: Context): Boolean =
        prefs(context).contains(KEY_VERSION)

    fun setTarget(context: Context, version: String) {
        prefs(context).edit().putString(KEY_VERSION, version.trim()).apply()
    }

    /** Clears the override so the device-aware default is used again. */
    fun reset(context: Context) {
        prefs(context).edit().remove(KEY_VERSION).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
