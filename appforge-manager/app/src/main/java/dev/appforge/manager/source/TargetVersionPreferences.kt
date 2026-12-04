package dev.appforge.manager.source

import android.content.Context
import dev.appforge.patches.youtube.YouTubePatches

/**
 * Remembers which YouTube release the user wants to patch.
 *
 * A single hardcoded version is not enough: Google blocks very old clients, patch
 * compatibility moves, and the device's Android version limits what can even be
 * installed. The dashboard therefore shows the recommended default but lets the
 * user override it, and the choice is used for the APKMirror search.
 */
object TargetVersionPreferences {

    private const val PREFS = "appforge_target"
    private const val KEY_VERSION = "version"

    /**
     * The user's chosen version, falling back to the patches' recommended version
     * and finally to [YouTubePatches.TARGET_VERSION].
     */
    fun target(context: Context): String =
        prefs(context).getString(KEY_VERSION, null)
            ?: YouTubePatches.recommendedVersion()
            ?: YouTubePatches.TARGET_VERSION

    fun setTarget(context: Context, version: String) {
        prefs(context).edit().putString(KEY_VERSION, version.trim()).apply()
    }

    /** Clears the override so the recommended version is used again. */
    fun reset(context: Context) {
        prefs(context).edit().remove(KEY_VERSION).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
