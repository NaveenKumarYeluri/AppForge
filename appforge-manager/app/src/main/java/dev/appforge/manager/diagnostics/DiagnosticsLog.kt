package dev.appforge.manager.diagnostics

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Opt-in diagnostic log kept on-device.
 *
 * Disabled by default. When enabled, patch operations and captured
 * notifications are appended to `filesDir/diagnostics.log`, which the user can
 * share from the dashboard without needing ADB or developer options.
 */
object DiagnosticsLog {

    private const val PREFS = "appforge_diagnostics"
    private const val KEY_ENABLED = "enabled"
    private const val FILE_NAME = "diagnostics.log"
    private const val MAX_BYTES = 512 * 1024

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled) log(context, "DIAG", "diagnostic capture enabled")
    }

    fun file(context: Context): File = File(context.filesDir, FILE_NAME)

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }

    @Synchronized
    fun log(context: Context, tag: String, message: String) {
        if (!isEnabled(context)) return
        runCatching {
            val target = file(context)
            if (target.length() > MAX_BYTES) {
                val bytes = target.readBytes()
                target.writeBytes(bytes.copyOfRange(bytes.size - MAX_BYTES / 2, bytes.size))
            }
            val stamp = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
            target.appendText("$stamp [$tag] $message${System.lineSeparator()}")
        }
    }
}