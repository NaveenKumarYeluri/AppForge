package dev.appforge.settings;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Runtime patch settings shared by every patched YouTube class.
 *
 * The helper is injected into the clone by the AppForge Settings patch. Patch
 * hooks call {@link #isEnabled(String)} so users can enable or disable applied
 * patches from inside YouTube without re-patching.
 */
public final class AppForgeSettings {

    public static final String PREFS_NAME = "appforge_settings";
    public static final String KEY_HIDE_ADS_VIDEO = "hide_ads_video";
    public static final String KEY_HIDE_ADS_FEED = "hide_ads_feed";
    public static final String KEY_HIDE_ADS_SHORTS = "hide_ads_shorts";
    public static final String KEY_HIDE_ADS_OVERLAY = "hide_ads_overlay";
    public static final String KEY_HIDE_ADS_PROMOTION = "hide_ads_promotion";
    public static final String KEY_HIDE_ADS_CREATOR_STORE_SHELF = "hide_ads_creator_store_shelf";
    public static final String KEY_HIDE_ADS_END_SCREEN_STORE_BANNER = "hide_ads_end_screen_store_banner";
    public static final String KEY_HIDE_ADS_MERCHANDISE_BANNERS = "hide_ads_merchandise_banners";
    public static final String KEY_HIDE_ADS_PLAYER_POPUP_ADS = "hide_ads_player_popup_ads";
    public static final String KEY_HIDE_ADS_SELF_SPONSOR_CARDS = "hide_ads_self_sponsor_cards";
    public static final String KEY_HIDE_ADS_SHOPPING_LINKS = "hide_ads_shopping_links";
    public static final String KEY_HIDE_ADS_VIEW_PRODUCTS_BANNER = "hide_ads_view_products_banner";
    public static final String KEY_HIDE_ADS_YOUTUBE_PREMIUM_PROMOTIONS = "hide_ads_youtube_premium_promotions";
    public static final String KEY_BACKGROUND_PLAYBACK = "background_playback";
    public static final String KEY_FIX_VIDEO_PLAYBACK = "fix_video_playback";
    public static final String KEY_SPOOF_APP_VERSION = "spoof_app_version";
    public static final String KEY_SPOOF_APP_VERSION_TARGET = "spoof_app_version_target";
    public static final String KEY_CLONE_CRASH_LOG = "clone_crash_log";
    public static final String KEY_CUSTOM_THEME = "custom_theme";
    public static final String KEY_THEMES = "themes";
    public static final String KEY_DISABLE_HAPTIC_FEEDBACK = "disable_haptic_feedback";
    public static final String KEY_DISABLE_FORCED_AUTO_CAPTIONS = "disable_forced_auto_captions";
    public static final String KEY_DISABLE_QUIC_PROTOCOL = "disable_quic_protocol";
    public static final String KEY_OPEN_LINKS_EXTERNALLY = "open_links_externally";
    public static final String KEY_CHANGE_SHARE_SHEET = "change_share_sheet";
    public static final String KEY_DISABLE_RESUMING_SHORTS_ON_STARTUP = "disable_resuming_shorts_on_startup";
    public static final String KEY_DISABLE_LAYOUT_UPDATES = "disable_layout_updates";

    private static final Object LOCK = new Object();
    private static final Set<String> APPLIED = Collections.synchronizedSet(new LinkedHashSet<String>());
    private static final Map<String, String> DEFAULTS = Collections.synchronizedMap(new LinkedHashMap<String, String>());
    private static volatile Context appContext;
    private static volatile SharedPreferences prefs;
    private static volatile boolean lifecycleRegistered;
    private static volatile boolean componentCallbacksRegistered;

    private AppForgeSettings() {
    }

    /** Captures the application context and loads SharedPreferences. */
    public static void install(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        appContext = app;
        if (prefs == null) {
            try {
                prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            } catch (Throwable ignored) {
            }
        }
        try {
            AppForgeTheme.applyToContext(app);
        } catch (Throwable ignored) {
        }
        if (!componentCallbacksRegistered && app instanceof Application) {
            componentCallbacksRegistered = true;
            final Context installedApp = app;
            try {
                ((Application) app).registerComponentCallbacks(
                        new android.content.ComponentCallbacks() {
                            @Override
                            public void onConfigurationChanged(Configuration newConfig) {
                                try {
                                    AppForgeTheme.onConfigurationChanged(installedApp);
                                } catch (Throwable ignored) {
                                }
                            }

                            @Override
                            public void onLowMemory() {
                            }
                        });
            } catch (Throwable ignored) {
            }
        }
        if (!lifecycleRegistered && app instanceof Application) {
            lifecycleRegistered = true;
            try {
                ((Application) app).registerActivityLifecycleCallbacks(
                        new Application.ActivityLifecycleCallbacks() {
                            @Override
                            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                            }

                            @Override
                            public void onActivityStarted(Activity activity) {
                            }

                            @Override
                            public void onActivityResumed(Activity activity) {
                                try {
                                    if (AppForgeTheme.handleActivityResumed(activity)
                                            && !activity.isFinishing()) {
                                        activity.recreate();
                                    }
                                } catch (Throwable ignored) {
                                }
                            }

                            @Override
                            public void onActivityPaused(Activity activity) {
                            }

                            @Override
                            public void onActivityStopped(Activity activity) {
                            }

                            @Override
                            public void onActivitySaveInstanceState(
                                    Activity activity, Bundle outState) {
                            }

                            @Override
                            public void onActivityDestroyed(Activity activity) {
                            }
                        });
            } catch (Throwable ignored) {
                lifecycleRegistered = false;
            }
        }
    }

    public static Context getAppContext() {
        Context current = appContext;
        if (current != null) return current;
        return context();
    }

    private static Context context() {
        Context current = appContext;
        if (current != null) return current;
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Method currentApplication = activityThread.getMethod("currentApplication");
            Object value = currentApplication.invoke(null);
            if (value instanceof Context) {
                install((Context) value);
                return appContext;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static SharedPreferences preferences() {
        SharedPreferences current = prefs;
        if (current != null) return current;
        Context context = context();
        if (context == null) return null;
        install(context);
        return prefs;
    }

    /** Marks a runtime setting as belonging to a patch applied in this build. */
    public static void markApplied(String key) {
        if (key != null && key.length() > 0) APPLIED.add(key);
    }

    /** Marks a patch key as applied. */
    public static boolean isApplied(String key) {
        return key != null && APPLIED.contains(key);
    }

    public static boolean isEnabled(String key) {
        return isEnabled(key, true);
    }

    public static boolean isEnabled(String key, boolean defaultValue) {
        SharedPreferences p = preferences();
        boolean fallback = defaultValue;
        if (KEY_CHANGE_SHARE_SHEET.equals(key)) {
            fallback = false;
        } else if (DEFAULTS.containsKey(key)) {
            fallback = "true".equalsIgnoreCase(DEFAULTS.get(key));
        }
        if (p == null) return fallback;
        try {
            return p.getBoolean(key, fallback);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static boolean isEnabled(Context context, String key, boolean defaultValue) {
        install(context);
        return isEnabled(key, defaultValue);
    }

    public static void setEnabled(String key, boolean enabled) {
        setEnabled(null, key, enabled);
    }

    public static void setEnabled(Context context, String key, boolean enabled) {
        if (context != null) install(context);
        SharedPreferences p = preferences();
        if (p == null) return;
        try {
            p.edit().putBoolean(key, enabled).apply();
        } catch (Throwable ignored) {
        }
    }

    public static String getString(String key, String defaultValue) {
        String fallback = DEFAULTS.containsKey(key) ? DEFAULTS.get(key) : defaultValue;
        SharedPreferences p = preferences();
        if (p == null) return fallback;
        try {
            String value = p.getString(key, fallback);
            return value == null ? fallback : value;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static void setString(String key, String value) {
        setString(null, key, value);
    }

    public static void setString(Context context, String key, String value) {
        if (context != null) install(context);
        SharedPreferences p = preferences();
        if (p == null) return;
        try {
            p.edit().putString(key, value).apply();
        } catch (Throwable ignored) {
        }
    }

    public static void setDefaultSpoofVersion(String targetVersion) {
        if (targetVersion != null && targetVersion.length() > 0) {
            DEFAULTS.put(KEY_SPOOF_APP_VERSION_TARGET, targetVersion);
        }
    }

    /**
     * Resolves the player client version at runtime. Returns [current] when the
     * patch is disabled so the stock player request stays untouched.
     */
    public static String resolveSpoofVersion(String current) {
        if (!isEnabled(KEY_SPOOF_APP_VERSION, true)) return current;
        String target = getString(KEY_SPOOF_APP_VERSION_TARGET, "20.40.45");
        if (target == null || target.trim().length() == 0) return current;
        return target.trim();
    }

    /**
     * Forces SABR / media-fetch hot feature flags to false while the playback
     * fix is enabled, otherwise leaves YouTube's original lookup result intact.
     */
    public static boolean suppressPlaybackFlag(boolean original) {
        return isEnabled(KEY_FIX_VIDEO_PLAYBACK, true) ? false : original;
    }

    /** Returns false for Cronet's enableQuic while the QUIC toggle is enabled. */
    public static boolean suppressQuic(boolean original) {
        return isEnabled(KEY_DISABLE_QUIC_PROTOCOL, true) ? false : original;
    }

    /** Prevents Custom Tabs binding while the open-links-externally toggle is on. */
    public static String openLinksExternally(String original) {
        return isEnabled(KEY_OPEN_LINKS_EXTERNALLY, true) ? "" : original;
    }

    /** Empties YouTube's remote layout/config headers while the toggle is on. */
    public static String disableLayoutUpdates(String key, String value) {
        if (!isEnabled(KEY_DISABLE_LAYOUT_UPDATES, true) || key == null) return value;
        if ("X-Youtube-Cold-Config-Data".equals(key)
                || "X-Youtube-Cold-Hash-Data".equals(key)
                || "X-Youtube-Hot-Config-Data".equals(key)
                || "X-Youtube-Hot-Hash-Data".equals(key)) {
            return "";
        }
        return value;
    }

    /**
     * Adds the AppForge Settings entry to YouTube's settings toolbar menu.
     * Called from the injected SettingsActivity.onCreatePanelMenu hook.
     */
    public static void addSettingsMenu(final Activity activity, Menu menu) {
        if (activity == null || menu == null) return;
        install(activity);
        try {
            MenuItem existing = menu.findItem(0x00AF0001);
            if (existing != null) return;
            MenuItem item = menu.add(0, 0x00AF0001, 0, "AppForge Settings");
            item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            if (Build.VERSION.SDK_INT >= 26) {
                item.setContentDescription("AppForge Settings");
                item.setTooltipText("AppForge Settings");
            }
            android.graphics.drawable.Drawable icon = loadYouTubeSettingsIcon(activity);
            if (icon != null) {
                try {
                    AppForgeTheme.ThemeInfo theme = AppForgeTheme.findTheme(
                            activity, AppForgeTheme.selectedThemeId(activity));
                    int textColor = AppForgeTheme.paletteFor(activity, theme)[2];
                    icon.mutate();
                    icon.setColorFilter(textColor, android.graphics.PorterDuff.Mode.SRC_IN);
                } catch (Throwable ignored) {
                }
                item.setIcon(icon);
            } else {
                item.setIcon(android.R.drawable.ic_menu_manage);
            }
            item.setOnMenuItemClickListener(new MenuItem.OnMenuItemClickListener() {
                @Override
                public boolean onMenuItemClick(MenuItem clicked) {
                    try {
                        Intent intent = new Intent(activity, AppForgeSettingsActivity.class);
                        activity.startActivity(intent);
                        return true;
                    } catch (Throwable ignored) {
                        return false;
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static android.graphics.drawable.Drawable loadYouTubeSettingsIcon(Activity activity) {
        try {
            int flags = activity.getResources().getConfiguration().uiMode;
            boolean night = (flags & 0x30) == 0x20;
            String[] names = new String[] {
                    "yt_outline_gear_vd_theme_24",
                    night ? "yt_outline_gear_white_24" : "yt_outline_gear_black_24",
                    "yt_outline_gear_black_24",
                    "ic_settings_grey"
            };
            for (String name : names) {
                int id = activity.getResources().getIdentifier(
                        name, "drawable", activity.getPackageName());
                if (id == 0) continue;
                android.graphics.drawable.Drawable drawable =
                        activity.getResources().getDrawable(id, activity.getTheme());
                if (drawable != null) return drawable;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Opens the settings page from anywhere (used for diagnostics/testing). */
    public static void openSettings(Context context) {
        if (context == null) return;
        try {
            Intent intent = new Intent(context, AppForgeSettingsActivity.class);
            if (!(context instanceof Activity)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(intent);
        } catch (Throwable ignored) {
        }
    }
}
