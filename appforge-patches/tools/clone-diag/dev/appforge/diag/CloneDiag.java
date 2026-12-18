package dev.appforge.diag;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.provider.MediaStore;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Diagnostics logger injected into the cloned app.
 *
 * Writes a timestamped event log per process to Download/AppForge:
 * startup details, previous process exit reasons (native crash / ANR / kill),
 * activity lifecycle transitions, shutdown hooks and Java uncaught exceptions.
 */
public final class CloneDiag {
    private static final Object WRITE_LOCK = new Object();
    private static boolean installed;
    private static OutputStream logStream;
    private static Context logContext;
    private static String logName;
    private static String logHeader;

    private CloneDiag() {}

    public static synchronized void install(final Context context) {
        if (installed) return;
        installed = true;

        final Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        final String processName = currentProcessName(app);
        final String packageName = app.getPackageName();
        final boolean mainProcess = packageName.equals(processName);

        final String label = mainProcess ? "main" : sanitize(processName);
        // Keep the same filename as the first logger so users always open the
        // current log instead of a stale file left behind by an older build.
        final String logName = mainProcess
                ? "AppForge-clone-start.txt"
                : "AppForge-clone-" + label + ".txt";
        final StringBuilder header = new StringBuilder();
        header.append("===== AppForge clone diagnostics =====\n");
        header.append("started: ").append(new Date()).append("\n");
        header.append("package: ").append(packageName).append("\n");
        header.append("process: ").append(processName).append("\n");
        header.append("pid: ").append(Process.myPid()).append("\n");
        header.append("version: ").append(versionName(app)).append("\n");
        header.append("Android: ").append(Build.VERSION.RELEASE)
                .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n");
        header.append("device: ").append(Build.MANUFACTURER).append(" ")
                .append(Build.MODEL).append("\n");
        header.append("logger: diag-6\n");
        logContext = app;
        CloneDiag.logName = logName;
        logHeader = header.toString();
        if (logEnabled(app)) {
            openLogFile(app, logName, logHeader);
        }

        // Capture previous process death reasons (API 30+). This records
        // native crashes, ANRs and system kills that Java handlers cannot see.
        logPreviousExitReasons(app);

        logPackage(app, "app.revanced.android.gms");
        logPackage(app, "com.google.android.gms");
        logPackage(app, "com.google.android.gsf");
        logPackage(app, "com.android.vending");
        logPackage(app, "com.google.android.youtube");

        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                try {
                    String trace = Log.getStackTraceString(error);
                    event("CRASH", "uncaught exception on thread " + thread.getName()
                            + "\n" + trace);
                    String crashStamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
                            .format(new Date());
                    save(app, "AppForge-clone-crash-" + crashStamp + ".txt",
                            "AppForge clone crash\nThread: " + thread.getName() +
                                    "\n" + trace);
                } catch (Throwable ignored) {
                    // Never let diagnostics mask the real crash.
                }
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                } else {
                    Process.killProcess(Process.myPid());
                }
            }
        });

        try {
            Runtime.getRuntime().addShutdownHook(new Thread() {
                @Override
                public void run() {
                    event("shutdown", "JVM shutdown hook running");
                }
            });
        } catch (Throwable ignored) {
        }

        if (mainProcess && app instanceof Application) {
            try {
                ((Application) app).registerActivityLifecycleCallbacks(
                        new Application.ActivityLifecycleCallbacks() {
                    @Override
                    public void onActivityPreCreated(Activity activity, Bundle bundle) {
                        event("activity", "pre-created " + activity.getClass().getName());
                    }

                    @Override
                    public void onActivityCreated(Activity activity, Bundle bundle) {
                        event("activity", "created " + activity.getClass().getName());
                    }

                    @Override
                    public void onActivityPreStarted(Activity activity) {
                        event("activity", "pre-started " + activity.getClass().getName());
                    }

                    @Override
                    public void onActivityStarted(Activity activity) {
                        event("activity", "started " + activity.getClass().getName());
                    }

                    @Override
                    public void onActivityPreResumed(Activity activity) {
                        event("activity", "pre-resumed " + activity.getClass().getName());
                    }

                    @Override
                    public void onActivityResumed(Activity activity) {
                        event("activity", "resumed " + activity.getClass().getName());
                    }

                    @Override
                    public void onActivityPrePaused(Activity activity) {
                        event("activity", "pre-paused " + activity.getClass().getName());
                    }

                    @Override
                    public void onActivityPaused(Activity activity) {
                        event("activity", "paused " + activity.getClass().getName());
                    }

                    @Override
                    public void onActivityPreStopped(Activity activity) {
                        event("activity", "pre-stopped " + activity.getClass().getName());
                    }

                    @Override
                    public void onActivityStopped(Activity activity) {
                        event("activity", "stopped " + activity.getClass().getName());
                    }

                    @Override
                    public void onActivitySaveInstanceState(
                            Activity activity, Bundle bundle) {
                    }

                    @Override
                    public void onActivityPreDestroyed(Activity activity) {
                        event("activity", "pre-destroyed " + activity.getClass().getName()
                                + " finishing=" + activity.isFinishing());
                    }

                    @Override
                    public void onActivityDestroyed(Activity activity) {
                        event("activity", "destroyed " + activity.getClass().getName()
                                + " finishing=" + activity.isFinishing()
                                + " changingConfig=" + activity.isChangingConfigurations());
                    }
                });
                event("diag", "lifecycle callbacks registered");
            } catch (Throwable error) {
                event("diag", "lifecycle hook failed: " + error);
            }
        }

        event("startup", "clone process initialized");
        try {
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    event("alive", "process still alive 1.5s after startup");
                }
            }, 1500);
        } catch (Throwable ignored) {
        }
    }

    /** Called from injected Activity.finish() to record who requested closing. */
    public static void logFinish() {
        event("finish", "Activity.finish() called\n"
                + Log.getStackTraceString(new Throwable("finish")));
    }

    private static void logPackage(Context app, String pkg) {
        try {
            PackageInfo info = app.getPackageManager().getPackageInfo(pkg, 0);
            long code = Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode() : info.versionCode;
            int signatureMatch = -1;
            try {
                signatureMatch = app.getPackageManager()
                        .checkSignatures(app.getPackageName(), pkg);
            } catch (Throwable ignored) {
            }
            event("pkg", pkg + " installed version=" + info.versionName
                    + " (" + code + ") signatureMatch=" + signatureMatch);
        } catch (Throwable error) {
            event("pkg", pkg + " missing (" + error.getClass().getSimpleName() + ")");
        }
    }

    private static String versionName(Context app) {
        try {
            PackageInfo info = app.getPackageManager()
                    .getPackageInfo(app.getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode() : info.versionCode;
            return info.versionName + " (" + code + ")";
        } catch (Throwable ignored) {
            return "unknown";
        }
    }

    private static String currentProcessName(Context app) {
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                String name = Application.getProcessName();
                if (name != null) return name;
            } catch (Throwable ignored) {
            }
        }
        try {
            int pid = Process.myPid();
            ActivityManager manager = (ActivityManager) app
                    .getSystemService(Context.ACTIVITY_SERVICE);
            if (manager != null) {
                List<ActivityManager.RunningAppProcessInfo> running =
                        manager.getRunningAppProcesses();
                if (running != null) {
                    for (ActivityManager.RunningAppProcessInfo info : running) {
                        if (info.pid == pid) return info.processName;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return app.getPackageName();
    }

    private static String sanitize(String name) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            out.append((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_'
                    ? c : '_');
        }
        return out.toString();
    }

    private static void logPreviousExitReasons(Context app) {
        if (Build.VERSION.SDK_INT < 30) return;
        try {
            ActivityManager manager = (ActivityManager) app
                    .getSystemService(Context.ACTIVITY_SERVICE);
            if (manager == null) return;
            Method getReasons = ActivityManager.class.getMethod(
                    "getHistoricalProcessExitReasons",
                    String.class, int.class, int.class);
            Object result = getReasons.invoke(
                    manager, app.getPackageName(), 0, 10);
            if (!(result instanceof List)) return;
            List<?> reasons = (List<?>) result;
            int count = 0;
            for (Object info : reasons) {
                if (info == null) continue;
                int pid = intGetter(info, "getPid");
                if (pid == Process.myPid()) continue;
                long timestamp = longGetter(info, "getTimestamp");
                int reason = intGetter(info, "getReason");
                int status = intGetter(info, "getStatus");
                String description = stringGetter(info, "getDescription");
                String process = stringGetter(info, "getProcessName");
                String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                        .format(new Date(timestamp));
                event("exit-history", "time=" + time
                        + " pid=" + pid
                        + " process=" + process
                        + " reason=" + reasonName(reason)
                        + " status=" + status
                        + " description=" + description);
                appendExitTrace(info);
                count++;
            }
            if (count == 0) {
                event("exit-history", "no previous exit records");
            }
        } catch (Throwable error) {
            event("exit-history", "unavailable: " + error);
        }
    }

    private static void appendExitTrace(Object info) {
        try {
            Method getTrace = info.getClass().getMethod("getTraceInputStream");
            Object traceObject = getTrace.invoke(info);
            if (!(traceObject instanceof InputStream)) return;
            InputStream in = (InputStream) traceObject;
            try {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int total = 0;
                int read;
                while (total < 65536 && (read = in.read(chunk)) != -1) {
                    int keep = Math.min(read, 65536 - total);
                    buffer.write(chunk, 0, keep);
                    total += keep;
                    if (total >= 65536) break;
                }
                String trace = buffer.toString("UTF-8");
                if (trace.length() > 0) {
                    event("exit-trace", "\n" + trace);
                }
            } finally {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static int intGetter(Object target, String method) {
        try {
            Object value = target.getClass().getMethod(method).invoke(target);
            return value instanceof Integer ? (Integer) value : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static long longGetter(Object target, String method) {
        try {
            Object value = target.getClass().getMethod(method).invoke(target);
            return value instanceof Long ? (Long) value : 0L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static String stringGetter(Object target, String method) {
        try {
            Object value = target.getClass().getMethod(method).invoke(target);
            return value != null ? value.toString() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String reasonName(int reason) {
        switch (reason) {
            case 0: return "UNKNOWN";
            case 1: return "EXIT_SELF";
            case 2: return "SIGNALED";
            case 3: return "LOW_MEMORY";
            case 4: return "CRASH";
            case 5: return "CRASH_NATIVE";
            case 6: return "ANR";
            case 7: return "INITIALIZATION_FAILURE";
            case 8: return "PERMISSION_CHANGE";
            case 9: return "EXCESSIVE_RESOURCE_USAGE";
            case 10: return "USER_REQUESTED";
            case 11: return "USER_STOPPED";
            case 12: return "DEPENDENCY_DIED";
            case 13: return "OTHER";
            case 14: return "FREEZER";
            case 15: return "PACKAGE_STATE_CHANGE";
            case 16: return "PACKAGE_UPDATED";
            default: return String.valueOf(reason);
        }
    }

    /** Appends a timestamped event from another injected helper (e.g. playback). */
    public static void logEvent(String tag, String message) {
        event(tag, message);
    }

    /** Records whether the playback helper class was actually injected. */
    public static void logPlaybackHelperStatus() {
        try {
            Class<?> helper = Class.forName("dev.appforge.streams.SpoofStreams");
            String version = "";
            try {
                Object value = helper.getMethod("version").invoke(null);
                if (value != null) version = value.toString();
            } catch (Throwable ignored) {
            }
            event("diag", "playback helper present class=" + helper.getName()
                    + (version.isEmpty() ? "" : " version=" + version));
        } catch (Throwable error) {
            event("diag", "playback helper missing: " + error);
        }
    }

    private static boolean logEnabled(Context context) {
        try {
            return dev.appforge.settings.AppForgeSettings.isEnabled(
                    context,
                    dev.appforge.settings.AppForgeSettings.KEY_CLONE_CRASH_LOG,
                    true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static void event(String tag, String message) {
        Context context = logContext;
        if (context != null && !logEnabled(context)) return;
        synchronized (WRITE_LOCK) {
            if (logStream == null && context != null) {
                openLogFile(context, logName, logHeader);
            }
            if (logStream == null) return;
            String time = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
                    .format(new Date());
            String line = time + " [" + tag + "] " + message + "\n";
            try {
                logStream.write(line.getBytes("UTF-8"));
                logStream.flush();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void openLogFile(Context app, String name, String header) {
        try {
            OutputStream out = openNewFile(app, name);
            if (out != null) {
                synchronized (WRITE_LOCK) {
                    logStream = out;
                }
                writeRaw(header);
                return;
            }
        } catch (Throwable ignored) {
        }
        // Fall back to app-specific storage if public Downloads is unavailable.
        try {
            File dir = new File(app.getExternalFilesDir(null), "AppForge");
            dir.mkdirs();
            FileOutputStream out = new FileOutputStream(new File(dir, name));
            synchronized (WRITE_LOCK) {
                logStream = out;
            }
            writeRaw(header);
        } catch (Throwable ignored) {
        }
    }

    private static void writeRaw(String text) {
        synchronized (WRITE_LOCK) {
            if (logStream == null) return;
            try {
                logStream.write(text.getBytes("UTF-8"));
                logStream.flush();
            } catch (Throwable ignored) {
            }
        }
    }

    private static OutputStream openNewFile(Context app, String name) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver resolver = app.getContentResolver();
                Uri existing = findExistingFile(app, name);
                if (existing != null) {
                    try {
                        OutputStream out = resolver.openOutputStream(existing, "wt");
                        if (out != null) return out;
                    } catch (Throwable ignored) {
                    }
                }
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS + "/AppForge");
                Uri uri = resolver.insert(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri != null) {
                    return resolver.openOutputStream(uri);
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Uri findExistingFile(Context app, String name) {
        if (Build.VERSION.SDK_INT < 29) return null;
        Cursor cursor = null;
        try {
            ContentResolver resolver = app.getContentResolver();
            String path = Environment.DIRECTORY_DOWNLOADS + "/AppForge%";
            String selection = MediaStore.MediaColumns.DISPLAY_NAME + "=? AND "
                    + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?";
            cursor = resolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    new String[] { MediaStore.MediaColumns._ID },
                    selection,
                    new String[] { name, path },
                    null);
            if (cursor != null && cursor.moveToFirst()) {
                long id = cursor.getLong(0);
                return Uri.withAppendedPath(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, String.valueOf(id));
            }
        } catch (Throwable ignored) {
        } finally {
            if (cursor != null) {
                try {
                    cursor.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static void save(Context app, String name, String text) {
        try {
            OutputStream out = openNewFile(app, name);
            if (out != null) {
                try {
                    out.write(text.getBytes("UTF-8"));
                    out.flush();
                } finally {
                    out.close();
                }
                return;
            }
            if (Build.VERSION.SDK_INT < 29) {
                File dir = new File(
                        Environment.getExternalStoragePublicDirectory(
                                Environment.DIRECTORY_DOWNLOADS),
                        "AppForge");
                dir.mkdirs();
                FileOutputStream fileOut = new FileOutputStream(new File(dir, name));
                try {
                    fileOut.write(text.getBytes("UTF-8"));
                } finally {
                    fileOut.close();
                }
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            File dir = new File(app.getExternalFilesDir(null), "AppForge");
            dir.mkdirs();
            FileOutputStream out = new FileOutputStream(new File(dir, name));
            try {
                out.write(text.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
        }
    }
}
