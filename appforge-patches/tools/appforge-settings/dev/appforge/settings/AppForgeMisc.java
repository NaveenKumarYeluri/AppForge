package dev.appforge.settings;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Runtime helpers for the ported Miscellaneous settings page.
 *
 * Independent AppForge implementation inspired by ReVanced Extended's
 * Miscellaneous options (GmsCore settings, debug log actions, Sign in to TV
 * popup suppression, image host/URL sanitisation helpers). No ReVanced code is
 * copied.
 */
public final class AppForgeMisc {
    private static final String TAG = "AppForgeMisc";
    private static volatile long lastSignInCheck;
    private static volatile int signInWatcherState;
    private static volatile int actionLogs;

    private AppForgeMisc() {
    }

    public static void applyRuntimeUi(Activity activity, View decor) {
        if (activity == null || decor == null) return;
        try {
            if (activity.getClass().getName().startsWith("dev.appforge.")) return;
            watchSignInToTvDialog(decor);
        } catch (Throwable ignored) {
        }
    }

    private static void watchSignInToTvDialog(View activityDecor) {
        try {
            if (!AppForgeSettings.isEnabled(AppForgeSettings.KEY_MISC_DISABLE_SIGN_IN_TO_TV)) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (now - lastSignInCheck < 500L) return;
            lastSignInCheck = now;
            Class<?> globalClass = Class.forName("android.view.WindowManagerGlobal");
            Method getInstance = globalClass.getMethod("getInstance");
            Object instance = getInstance.invoke(null);
            Field viewsField = globalClass.getDeclaredField("mViews");
            viewsField.setAccessible(true);
            Object value = viewsField.get(instance);
            if (!(value instanceof List)) return;
            if (signInWatcherState == 0) {
                signInWatcherState = 1;
                logAction("Sign in to TV watcher active");
            }
            List<?> roots = new ArrayList<Object>((List<?>) value);
            for (Object item : roots) {
                if (!(item instanceof View)) continue;
                View root = (View) item;
                if (root == activityDecor) continue;
                if (dismissSignInToTvRoot(root)) return;
            }
        } catch (Throwable error) {
            if (signInWatcherState == 0) {
                signInWatcherState = -1;
                logAction("Sign in to TV watcher unavailable: " + error);
            }
        }
    }

    private static boolean dismissSignInToTvRoot(View root) {
        try {
            StringBuilder text = new StringBuilder();
            List<View> clickable = new ArrayList<View>();
            collectTextAndClickable(root, text, clickable);
            String value = text.toString().toLowerCase(Locale.ROOT);
            boolean matches = value.contains("sign in to tv")
                    || value.contains("sign in on tv")
                    || value.contains("sign in to your tv")
                    || value.contains("sign in with a tv code");
            if (!matches) return false;
            for (View candidate : clickable) {
                CharSequence label = candidate instanceof TextView
                        ? ((TextView) candidate).getText() : null;
                if (label == null) label = candidate.getContentDescription();
                if (label == null) continue;
                String button = label.toString().trim().toLowerCase(Locale.ROOT);
                if (button.equals("cancel")
                        || button.equals("not now")
                        || button.equals("no thanks")
                        || button.equals("close")
                        || button.equals("dismiss")) {
                    candidate.performClick();
                    logAction("Dismissed Sign in to TV popup");
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void collectTextAndClickable(View view, StringBuilder text,
                                                List<View> clickable) {
        if (view == null) return;
        if (view instanceof TextView) {
            CharSequence value = ((TextView) view).getText();
            if (value != null) text.append(' ').append(value);
        }
        if (view.isClickable()) clickable.add(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectTextAndClickable(group.getChildAt(i), text, clickable);
            }
        }
    }

    // ------------------------------------------------------------------
    // GmsCore settings / debug actions
    // ------------------------------------------------------------------

    public static void openGmsCoreSettings(Context context) {
        if (context == null) return;
        try {
            String[] activities = new String[] {
                    "org.microg.gms.ui.SettingsActivity",
                    "org.microg.gms.ui.MainSettingsActivity"
            };
            for (String activity : activities) {
                try {
                    Intent intent = new Intent();
                    intent.setComponent(new ComponentName("app.revanced.android.gms", activity));
                    if (!(context instanceof Activity)) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    }
                    context.startActivity(intent);
                    return;
                } catch (Throwable ignored) {
                }
            }
            Intent launch = context.getPackageManager()
                    .getLaunchIntentForPackage("app.revanced.android.gms");
            if (launch != null) {
                if (!(context instanceof Activity)) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                }
                context.startActivity(launch);
                return;
            }
        } catch (Throwable ignored) {
        }
        toast(context, "GmsCore app is not installed");
    }

    public static void exportDebugLogs(Context context) {
        if (context == null) return;
        try {
            String snapshot = "AppForge Settings snapshot\n"
                    + AppForgeSettings.exportSettingsJson()
                    + "\n\nRecent AppForge logs\n"
                    + AppForgeLog.snapshot();
            ClipboardManager clipboard = (ClipboardManager)
                    context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText(
                        "AppForge debug logs", snapshot));
            }
            logAction("Exported debug snapshot to clipboard");
            toast(context, "AppForge debug snapshot copied");
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "Could not copy debug logs", error);
            toast(context, "Could not copy debug logs");
        }
    }

    public static void clearDebugLogs(Context context) {
        try {
            AppForgeLog.clear();
            logAction("Debug logs cleared");
            toast(context, "AppForge debug logs cleared");
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "Could not clear debug logs", error);
        }
    }

    public static void featureFlagsManager(Context context) {
        if (context == null) return;
        try {
            logAction("Feature flags manager opened");
            toast(context, "Feature flags are controlled by AppForge patches");
        } catch (Throwable ignored) {
        }
    }

    public static String preferredSpoofClient() {
        try {
            String value = AppForgeSettings.getString(
                    AppForgeSettings.KEY_MISC_SPOOF_CLIENT_TYPE,
                    AppForgeSettings.MISC_CLIENT_DEFAULT);
            return value == null ? AppForgeSettings.MISC_CLIENT_DEFAULT : value;
        } catch (Throwable ignored) {
            return AppForgeSettings.MISC_CLIENT_DEFAULT;
        }
    }

    public static boolean allowAndroidVrAv1() {
        try {
            return AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_MISC_ALLOW_ANDROID_VR_AV1);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Client indicator shown in AppForge's player overlay when enabled. */
    public static String getStatsClientLabel() {
        try {
            if (!AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_MISC_SHOW_CLIENT_IN_STATS)) {
                return "";
            }
            String client = AppForgeSettings.getString(
                    AppForgeSettings.KEY_MISC_SPOOF_CLIENT_TYPE,
                    AppForgeSettings.MISC_CLIENT_DEFAULT);
            String name;
            if (client == null || AppForgeSettings.MISC_CLIENT_DEFAULT.equals(client)) {
                name = "IOS_PRODUCER";
            } else if (AppForgeSettings.MISC_CLIENT_ANDROID_REEL.equals(client)) {
                name = "ANDROID_REEL";
            } else if (AppForgeSettings.MISC_CLIENT_ANDROID_REEL_NO_AUTH.equals(client)) {
                name = "ANDROID_REEL_NO_AUTH";
            } else if (AppForgeSettings.MISC_CLIENT_ANDROID_STUDIO.equals(client)) {
                name = "ANDROID_STUDIO";
            } else if (AppForgeSettings.MISC_CLIENT_ANDROID_VR.equals(client)) {
                name = "ANDROID_VR";
            } else if (AppForgeSettings.MISC_CLIENT_VISIONOS.equals(client)) {
                name = "VISIONOS";
            } else {
                name = client;
            }
            return "Client: " + name;
        } catch (Throwable ignored) {
            return "";
        }
    }

    // ------------------------------------------------------------------
    // Network / sharing helpers used by SpoofStreams and player helpers
    // ------------------------------------------------------------------

    public static String rewriteImageHost(String url) {
        if (url == null || url.isEmpty()) return url;
        try {
            if (!AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_MISC_BYPASS_IMAGE_REGION)) {
                return url;
            }
            if (url.contains("://yt3.ggpht.com/")) {
                return url.replace("://yt3.ggpht.com/", "://yt4.ggpht.com/");
            }
            if (url.contains("://lh3.googleusercontent.com/")) {
                return url.replace("://lh3.googleusercontent.com/",
                        "://yt4.ggpht.com/");
            }
        } catch (Throwable ignored) {
        }
        return url;
    }

    public static String sanitizeSharedUrl(String url) {
        if (url == null || url.isEmpty()) return url;
        try {
            if (!AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_MISC_SANITIZE_SHARING_LINKS)) {
                return url;
            }
            Uri uri = Uri.parse(url);
            Uri.Builder builder = uri.buildUpon().clearQuery();
            for (String name : uri.getQueryParameterNames()) {
                if ("si".equals(name) || "feature".equals(name)) continue;
                for (String value : uri.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, value);
                }
            }
            return builder.build().toString();
        } catch (Throwable ignored) {
            return url;
        }
    }

    public static boolean spoofDeviceDimensionsEnabled() {
        try {
            return AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_MISC_SPOOF_DEVICE_DIMENSIONS);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void toast(Context context, String message) {
        try {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    private static void logAction(String message) {
        int index = ++actionLogs;
        if (index > 60) return;
        try {
            AppForgeLog.info(TAG, message);
        } catch (Throwable ignored) {
        }
    }
}
