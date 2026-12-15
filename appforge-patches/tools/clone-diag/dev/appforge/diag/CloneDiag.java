package dev.appforge.diag;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Tiny crash/startup logger injected into the cloned app.
 *
 * Java crashes are written to
 * Download/AppForge/AppForge-clone-crash-<time>.txt on Android 10+, and startup
 * writes a heartbeat file, so issues can be reported without ADB.
 */
public final class CloneDiag {
    private static boolean installed;

    private CloneDiag() {}

    public static synchronized void install(final Context context) {
        if (installed) return;
        installed = true;
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                try {
                    String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
                            .format(new Date());
                    save(app, "AppForge-clone-crash-" + stamp + ".txt",
                            "AppForge clone crash\nThread: " + thread.getName() +
                                    "\n" + Log.getStackTraceString(error));
                } catch (Throwable ignored) {
                    // Never let diagnostics masking the real crash.
                }
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                } else {
                    android.os.Process.killProcess(android.os.Process.myPid());
                }
            }
        });
        try {
            save(app, "AppForge-clone-start.txt",
                    "AppForge clone started " + new Date() + "\n");
        } catch (Throwable ignored) {
        }
    }

    private static void save(Context app, String name, String text) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/AppForge");
                Uri uri = app.getContentResolver().insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri != null) {
                    OutputStream out = app.getContentResolver().openOutputStream(uri);
                    if (out != null) {
                        try {
                            out.write(text.getBytes("UTF-8"));
                        } finally {
                            out.close();
                        }
                    }
                }
                return;
            }
            File dir = new File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "AppForge");
            dir.mkdirs();
            FileOutputStream out = new FileOutputStream(new File(dir, name));
            try {
                out.write(text.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
            // Fallback to app-specific storage if public Downloads is unavailable.
            try {
                File dir = app.getExternalFilesDir(null);
                if (dir != null) {
                    FileOutputStream out = new FileOutputStream(new File(dir, name));
                    try {
                        out.write(text.getBytes("UTF-8"));
                    } finally {
                        out.close();
                    }
                }
            } catch (Throwable ignoredAgain) {
            }
        }
    }
}