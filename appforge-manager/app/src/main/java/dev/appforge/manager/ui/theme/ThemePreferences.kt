package dev.appforge.manager.ui.theme

import android.content.Context
import android.os.Build

/**
 * Persists the user's theme choices in a small SharedPreferences file.
 *
 * Material You (dynamic colour) is only advertised and applied on Android 12
 * (API 31) and newer: calling `dynamicDarkColorScheme()` on older releases
 * crashes, so every read is guarded by [supportsDynamic].
 */
object ThemePreferences {

    private const val PREFS = "appforge_theme"
    private const val KEY_ACCENT = "accent"
    private const val KEY_DARK = "dark"
    private const val KEY_DYNAMIC = "dynamic"

    /** Material You is only safe on Android 12+. */
    fun supportsDynamic(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun accent(context: Context): AccentPalette {
        val name = prefs(context).getString(KEY_ACCENT, null) ?: return AccentPalette.EMBER
        return AccentPalette.entries.firstOrNull { it.name == name } ?: AccentPalette.EMBER
    }

    fun isDark(context: Context): Boolean = prefs(context).getBoolean(KEY_DARK, true)

    /**
     * Whether Material You colours are enabled.
     *
     * Always `false` on unsupported devices, even if an old preference says
     * otherwise (e.g. after a backup restore).
     */
    fun isDynamic(context: Context): Boolean =
        supportsDynamic() && prefs(context).getBoolean(KEY_DYNAMIC, false)

    fun setAccent(context: Context, accent: AccentPalette) {
        prefs(context).edit().putString(KEY_ACCENT, accent.name).apply()
    }

    fun setDark(context: Context, dark: Boolean) {
        prefs(context).edit().putBoolean(KEY_DARK, dark).apply()
    }

    fun setDynamic(context: Context, enabled: Boolean) {
        // Never persist a value that cannot be honoured on this device.
        prefs(context).edit()
            .putBoolean(KEY_DYNAMIC, enabled && supportsDynamic())
            .apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
