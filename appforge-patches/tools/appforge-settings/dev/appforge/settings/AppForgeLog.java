package dev.appforge.settings;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * Central logger for AppForge runtime helpers.
 *
 * Honors the Miscellaneous debugging toggles: Debug logging gates info output,
 * Log stack traces adds throwable stacks, Log protocol buffer captures compact
 * byte-buffer summaries, and Show toast on AppForge error surfaces caught
 * runtime errors to the user. Recent entries are kept in memory so Export
 * debug logs can include them alongside the settings snapshot.
 */
public final class AppForgeLog {
    private static final int MAX_ENTRIES = 160;
    private static final int PREVIEW_BYTES = 64;
    private static final long ERROR_TOAST_INTERVAL_MS = 2000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ArrayDeque<String> RECENT = new ArrayDeque<String>();
    private static volatile long lastErrorToastAt;

    private AppForgeLog() {
    }

    public static boolean debugLoggingEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_MISC_DEBUG_LOGGING);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean protocolBufferEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_MISC_LOG_PROTOCOL_BUFFER);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean stackTracesEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_MISC_LOG_STACK_TRACES);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean errorToastEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_MISC_SHOW_TOAST_ON_ERROR);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void info(String tag, String message) {
        if (!debugLoggingEnabled()) return;
        record(tag, message);
        try {
            Log.i(tag, message);
        } catch (Throwable ignored) {
        }
    }

    /** Logs a warning; the Throwable overload also honors Show toast on error. */
    public static void warn(String tag, String message) {
        warn(tag, message, null);
    }

    public static void warn(String tag, String message, Throwable error) {
        if (debugLoggingEnabled()) {
            String suffix = "";
            if (error != null && stackTracesEnabled()) {
                suffix = "\n" + Log.getStackTraceString(error);
            }
            record(tag, message + suffix);
            try {
                if (error != null && stackTracesEnabled()) {
                    Log.w(tag, message, error);
                } else {
                    Log.w(tag, message);
                }
            } catch (Throwable ignored) {
            }
        }
        if (error != null) maybeToastError(message);
    }

    /** Logs a compact summary of a protocol-buffer/request byte array. */
    public static void proto(String tag, String label, byte[] body) {
        if (!debugLoggingEnabled() || !protocolBufferEnabled()) return;
        int length = body == null ? -1 : body.length;
        String message = label + " len=" + length + " preview=" + preview(body);
        record(tag, message);
        try {
            Log.i(tag, message);
        } catch (Throwable ignored) {
        }
    }

    public static String snapshot() {
        synchronized (RECENT) {
            if (RECENT.isEmpty()) return "(no debug logs captured)";
            StringBuilder out = new StringBuilder();
            for (String line : RECENT) {
                if (out.length() > 0) out.append('\n');
                out.append(line);
            }
            return out.toString();
        }
    }

    public static void clear() {
        synchronized (RECENT) {
            RECENT.clear();
        }
    }

    private static void record(String tag, String message) {
        try {
            String time = String.format(Locale.US, "%tT", new Date());
            String line = time + " " + (tag == null ? "AppForge" : tag)
                    + ": " + (message == null ? "" : message);
            synchronized (RECENT) {
                RECENT.addLast(line);
                while (RECENT.size() > MAX_ENTRIES) RECENT.removeFirst();
            }
        } catch (Throwable ignored) {
        }
    }

    private static String preview(byte[] body) {
        if (body == null) return "null";
        if (body.length == 0) return "empty";
        int length = Math.min(body.length, PREVIEW_BYTES);
        StringBuilder out = new StringBuilder(length);
        for (int index = 0; index < length; index++) {
            int value = body[index] & 0xff;
            if (value >= 32 && value < 127 && value != '\\') {
                out.append((char) value);
            } else {
                out.append('.');
            }
        }
        return out.toString();
    }

    private static void maybeToastError(final String message) {
        try {
            if (!errorToastEnabled()) return;
            long now = android.os.SystemClock.uptimeMillis();
            synchronized (AppForgeLog.class) {
                if (now - lastErrorToastAt < ERROR_TOAST_INTERVAL_MS) return;
                lastErrorToastAt = now;
            }
            final Context context = AppForgeSettings.getAppContext();
            if (context == null) return;
            final String text = message == null || message.isEmpty()
                    ? "AppForge error" : "AppForge error: " + message;
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        Toast.makeText(context, text, Toast.LENGTH_SHORT).show();
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }
}
