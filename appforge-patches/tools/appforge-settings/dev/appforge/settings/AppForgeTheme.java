package dev.appforge.settings;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.SystemClock;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Runtime theme engine for AppForge-themed YouTube clones.
 *
 * Themes are selected by updating the MCC field of the app's Resources
 * configuration. `ThemeResourcesPatch` adds matching `color` resource chunks to
 * `resources.arsc` for every theme, so switching preferences re-colors the
 * entire app, including XML layouts and drawables, on the next screen creation.
 */
public final class AppForgeTheme {

    public static final String PREFS_NAME = AppForgeSettings.PREFS_NAME;
    public static final String KEY_THEME_ID = "appforge_theme_id";
    public static final String KEY_THEME_KEY = "appforge_theme_key";
    private static final int SELECTOR_BASE = 0xF000;
    private static final int DEFAULT_NORMAL_THEME_ID = 1; // Chandan White (white + saffron)
    private static final int DEFAULT_MATERIAL_YOU_THEME_ID = 1; // White + saffron is the default everywhere

    private static final int ANDROID_SYSTEM_ACCENT1_200 = 0x0106003b;
    private static final int ANDROID_SYSTEM_ACCENT1_600 = 0x0106003f;
    private static final int ANDROID_SYSTEM_NEUTRAL1_50 = 0x0106001f;
    private static final int ANDROID_SYSTEM_NEUTRAL1_100 = 0x01060020;
    private static final int ANDROID_SYSTEM_NEUTRAL1_800 = 0x01060027;
    private static final int ANDROID_SYSTEM_NEUTRAL1_900 = 0x01060028;

    private static final String ASSET_NAME = "appforge_themes.json";
    private static volatile List<ThemeInfo> cachedThemes;
    private static final Map<Activity, Integer> APPLIED =
            Collections.synchronizedMap(new WeakHashMap<Activity, Integer>());
    private static final Map<Activity, Integer> MAPPED_STYLE =
            Collections.synchronizedMap(new WeakHashMap<Activity, Integer>());
    private static final Map<View, int[]> PIVOT_PALETTE =
            Collections.synchronizedMap(new WeakHashMap<View, int[]>());
    private static final Map<View, ViewTreeObserver.OnPreDrawListener> WINDOW_LISTENERS =
            Collections.synchronizedMap(
                    new WeakHashMap<View, ViewTreeObserver.OnPreDrawListener>());
    private static final Map<View, Integer> PIVOT_LAST_COLOR =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, Long> UI_PASS_LAST =
            Collections.synchronizedMap(new WeakHashMap<View, Long>());
    private static final Map<View, Integer> UI_LAST_BG =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, Boolean> UI_PENDING =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<View, Integer> UI_SHORTS_ICON =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, Boolean> UI_SUBSCRIBE_CONTAINER_LOGGED =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<Drawable, Integer> UI_SUBSCRIBE_BG_COLOR =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Integer>());
    private static final Map<Drawable, Boolean> UI_SUBSCRIBE_MOUNT_LOGGED =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Boolean>());
    private static final Map<View, Boolean> UI_FOLLOWUP_SCHEDULED =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static volatile boolean UI_PASS_CHANGED = false;
    private static final Map<View, Integer> UI_DARK_ICON_FILTER =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, Integer> UI_DARK_TEXT_FILTER =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<Drawable, Integer> UI_DARK_IMAGESPAN_FILTER =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Integer>());
    private static final Map<Drawable, Boolean> UI_DARK_IMAGESPAN_MONO =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Boolean>());
    private static final Map<Drawable, Integer> UI_DARK_MONO_DRAWABLE =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Integer>());
    private static final Map<Drawable, Integer> UI_SURFACE_FILTER =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Integer>());
    private static final Map<View, Integer> UI_LIVE_CHAT_BG =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Object NO_BACKGROUND = new Object();
    private static final Map<View, Boolean> UI_SUBSCRIBE_STYLED =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<View, Object> UI_SUBSCRIBE_ORIG_BG =
            Collections.synchronizedMap(new WeakHashMap<View, Object>());
    private static final Map<View, Drawable> UI_SUBSCRIBE_APPLIED_BG =
            Collections.synchronizedMap(new WeakHashMap<View, Drawable>());
    private static final Map<View, Drawable> UI_APPLIED_BG =
            Collections.synchronizedMap(new WeakHashMap<View, Drawable>());
    private static volatile boolean ACTIVE_DARK_CUSTOM = false;
    private static volatile int ACTIVE_BG = 0xFFFFFFFF;
    private static volatile int ACTIVE_TEXT = 0xFF1C1A14;
    private static volatile int ACTIVE_SUBTLE = 0xFF6B6255;
    private static volatile int ACTIVE_ACCENT = 0xFFE07B00;
    private static final Map<Drawable, Integer> UI_AVATAR_FILTERED =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Integer>());
    private static final Map<Drawable, Integer> UI_PLACEHOLDER_FILTERED =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Integer>());
    private static final Map<Object, Integer> UI_COMPONENT_HOST_TEXT =
            Collections.synchronizedMap(new WeakHashMap<Object, Integer>());
    private static final Map<View, Boolean> UI_DIALOG_DECOR_ATTACHED =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<String, Boolean> COMMENT_SORT_CHIP_SELECTED =
            new java.util.concurrent.ConcurrentHashMap<String, Boolean>();
    private static final Map<View, Boolean> UI_BAR_DRAW_GUARD =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<View, Integer> UI_BAR_DRAW_COLOR =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, ViewTreeObserver.OnDrawListener>
            UI_BAR_DRAW_LISTENER =
            Collections.synchronizedMap(new WeakHashMap<View,
                    ViewTreeObserver.OnDrawListener>());
    private static final Map<View, Drawable> UI_BAR_OWN_BG =
            Collections.synchronizedMap(new WeakHashMap<View, Drawable>());
    private static final Map<View, View.OnClickListener>
            UI_DOWNLOAD_ACTION_LISTENERS =
            Collections.synchronizedMap(new WeakHashMap<View,
                    View.OnClickListener>());
    private static final android.graphics.Paint SUBSCRIBE_BG_PAINT =
            new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private static final android.graphics.RectF SUBSCRIBE_RECT =
            new android.graphics.RectF();

    private AppForgeTheme() {
    }

    public static final class ThemeInfo {
        public final int id;
        public final String key;
        public final String name;
        public final String group;
        public final String background;
        public final String mode;
        public final int bg;
        public final int surface;
        public final int text;
        public final int accent;
        public final int subtle;
        public final boolean dynamicAccent;
        public final boolean stock;
        public final String description;

        ThemeInfo(JSONObject json) {
            id = json.optInt("id");
            key = json.optString("key", String.valueOf(id));
            name = json.optString("name", key);
            group = json.optString("group", "normal");
            background = json.optString("background", "black");
            mode = json.optString("mode", "dark");
            bg = (int) json.optLong("bg", 0xFF000000L);
            surface = (int) json.optLong("surface", 0xFF121212L);
            text = (int) json.optLong("text", 0xFFFFFFFFL);
            accent = (int) json.optLong("accent", 0xFFFF8A3D);
            subtle = (int) json.optLong("subtle", 0xFFB0B0B0);
            dynamicAccent = json.optBoolean("dynamicAccent", false);
            stock = json.optBoolean("stock", false);
            description = json.optString("description", "");
        }

        public boolean isMaterialYou() {
            return "material_you".equals(group);
        }
    }

    public static int getForcedNightMode() {
        try {
            Context context = AppForgeSettings.getAppContext();
            if (context == null) return 0;
            ThemeInfo theme = findTheme(context, selectedThemeId(context));
            if (theme == null) return 0;
            if ("light".equals(theme.mode)) return 1; // AppCompatDelegate.MODE_NIGHT_NO
            if ("dark".equals(theme.mode)) return 2;  // AppCompatDelegate.MODE_NIGHT_YES
            return 0; // follow system (wallpaper Material You theme)
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /**
     * Runtime helper for the interface theme hook: maps YouTube's internal
     * USER_INTERFACE_THEME_* enum parameter to the light/dark constant that
     * matches the active AppForge theme.
     */
    public static Object chooseInterfaceTheme(Object current) {
        try {
            if (current == null || !current.getClass().isEnum()) return current;
            boolean dark = isDarkInterface() != 0;
            String wanted = dark
                    ? "USER_INTERFACE_THEME_DARK" : "USER_INTERFACE_THEME_LIGHT";
            Object[] constants = current.getClass().getEnumConstants();
            if (constants != null) {
                for (Object constant : constants) {
                    if (constant != null && wanted.equals(constant.toString())) {
                        if (constant != current) {
                            AppForgeLog.info("AppForgeTheme", "chooseInterfaceTheme "
                                    + current + " -> " + constant + " dark=" + dark);
                        }
                        return constant;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return current;
    }

    /** Returns 1 when the active theme should use dark YouTube styles. */
    public static int isDarkInterface() {
        try {
            Context context = AppForgeSettings.getAppContext();
            if (context == null) return 0;
            ThemeInfo theme = findTheme(context, selectedThemeId(context));
            if (theme == null) return 0;
            if ("dark".equals(theme.mode)) return 1;
            if ("light".equals(theme.mode)) return 0;
            return (Resources.getSystem().getConfiguration().uiMode & 0x30) == 0x20 ? 1 : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /**
     * YouTube picks explicit Light/Dark style resource IDs from its own theme
     * preference instead of relying on AppCompat day/night. Remap the style
     * passed to setTheme() so its screens (Home, Shorts, Subscriptions, Settings,
     * dialogs, menus) use the style matching the AppForge theme.
     */
    public static int adjustThemeResId(Activity activity, int resId) {
        if (activity != null) {
            try {
                int id = selectedThemeId(activity);
                ThemeInfo theme = findTheme(activity, id);
                applyConfig(activity.getResources(), theme);
                Context app = activity.getApplicationContext();
                if (app != null && app != activity) {
                    applyConfig(app.getResources(), theme);
                }
            } catch (Throwable ignored) {
            }
        }
        int mapped = adjustThemeResId(resId);
        if (activity != null) {
            try {
                Resources res = activity.getResources();
                String from = res.getResourceTypeName(resId) + "/"
                        + res.getResourceEntryName(resId);
                String to = mapped != 0
                        ? res.getResourceTypeName(mapped) + "/" + res.getResourceEntryName(mapped)
                        : "0";
                AppForgeLog.info("AppForgeTheme", "adjustThemeResId " + from + " -> " + to);
            } catch (Throwable ignored) {
            }
        }
        if (activity != null && mapped != 0) {
            MAPPED_STYLE.put(activity, mapped);
        }
        // Apply the mapped style after super.setTheme() has run; otherwise
        // attributes inherited from the manifest's light theme survive.
        if (mapped != resId && activity != null) {
            applyMappedTheme(activity, mapped);
        }
        return mapped;
    }

    /**
     * Rebuilds the Activity's / Application's theme from scratch with the
     * selected style so stale attributes (for example the light
     * windowBackground) cannot leak in.
     */
    private static void applyMappedTheme(Context context, int styleResId) {
        if (context == null || styleResId == 0) return;
        try {
            Resources.Theme theme = context.getTheme();
            Resources.Theme fresh = context.getResources().newTheme();
            theme.setTo(fresh);
            theme.applyStyle(styleResId, true);
        } catch (Throwable ignored) {
        }
    }

    private static void applyMappedTheme(Activity activity, int styleResId) {
        applyMappedTheme((Context) activity, styleResId);
    }

    public static int adjustThemeResId(int resId) {
        try {
            Context context = AppForgeSettings.getAppContext();
            if (context == null || resId == 0) return resId;
            ThemeInfo theme = findTheme(context, selectedThemeId(context));
            if (theme == null || resId == 0) return resId;
            Resources resources = context.getResources();
            if (!"style".equals(resources.getResourceTypeName(resId))) return resId;
            String name = resources.getResourceEntryName(resId);
            String pkg = resources.getResourcePackageName(resId);
            if (name == null || pkg == null) return resId;
            boolean wantDark;
            if ("light".equals(theme.mode)) {
                wantDark = false;
            } else if ("dark".equals(theme.mode)) {
                wantDark = true;
            } else {
                int sysNight = Resources.getSystem().getConfiguration().uiMode & 0x30;
                wantDark = sysNight == 0x20;
            }
            String[] candidates = themeStyleCandidates(name, wantDark);
            for (String candidate : candidates) {
                if (candidate == null || candidate.equals(name)) continue;
                int mapped = resources.getIdentifier(candidate, "style", pkg);
                if (mapped != 0) return mapped;
            }
        } catch (Throwable ignored) {
        }
        return resId;
    }

    private static String[] themeStyleCandidates(String name, boolean wantDark) {
        if (wantDark) {
            if (name.contains(".Dark")) return new String[0];
            java.util.ArrayList<String> list = new java.util.ArrayList<String>();
            if (name.contains(".Light")) {
                list.add(name.replace(".Light", ".Dark"));
            }
            if (name.endsWith(".DarkerPalette")) {
                list.add(name.substring(0, name.length() - ".DarkerPalette".length())
                        + ".Dark.DarkerPalette");
            }
            if (name.startsWith("Theme.YouTube.")) {
                list.add("Theme.YouTube.Dark." + name.substring("Theme.YouTube.".length()));
            }
            if ("Theme.YouTube.Light".equals(name)) {
                list.add("Theme.YouTube.Dark");
            }
            if ("Theme.YouTube.Light.NoActionBar".equals(name)) {
                list.add("Theme.YouTube.Dark.NoActionBar");
            }
            list.add(name + ".Dark");
            if (name.contains("Light")) {
                list.add(name.replace("Light", "Dark"));
            }
            return list.toArray(new String[0]);
        }
        java.util.ArrayList<String> list = new java.util.ArrayList<String>();
        if (name.contains(".Dark.")) {
            list.add(name.replace(".Dark.", ".Light."));
            list.add(name.replace(".Dark.", "."));
        }
        if (name.endsWith(".Dark")) {
            String stripped = name.substring(0, name.length() - 5);
            list.add(stripped);
            list.add(stripped + ".Light");
        }
        if (name.startsWith("Theme.YouTube.Dark.")) {
            list.add("Theme.YouTube." + name.substring("Theme.YouTube.Dark.".length()));
        }
        if ("Theme.YouTube.Dark".equals(name)) {
            list.add("Theme.YouTube.Light");
        }
        if ("Theme.YouTube.Dark.NoActionBar".equals(name)) {
            list.add("Theme.YouTube.Light.NoActionBar");
        }
        if (name.contains("Dark")) {
            list.add(name.replace("Dark", "Light"));
        }
        return list.toArray(new String[0]);
    }

    /**
     * Custom drawables in YouTube paint some surface colours from hardcoded
     * greyscale literals instead of theme attributes. Remap neutral near-white
     * and near-black literals to the active theme's surface/background palette
     * while leaving coloured artwork and pure black video overlays untouched.
     *
     * AppForge's own luminance/polarity based remapper; inspired by the
     * problem addressed in ReVanced's YouTube theme patches (see README
     * Credits for attribution).
     */
    public static int remapPaintedColor(int colorValue) {
        try {
            int alpha = (colorValue >>> 24) & 0xFF;
            if (alpha == 0) return colorValue;
            int r = (colorValue >>> 16) & 0xFF;
            int g = (colorValue >>> 8) & 0xFF;
            int b = colorValue & 0xFF;
            int max = Math.max(r, Math.max(g, b));
            int min = Math.min(r, Math.min(g, b));
            if (max - min > 10) return colorValue;
            int luminance = (r * 299 + g * 587 + b * 114) / 1000;
            if (max == 0) return colorValue;
            if (luminance < 56 || luminance >= 232) {
                Context context = AppForgeSettings.getAppContext();
                if (context == null) return colorValue;
                ThemeInfo theme = findTheme(context, selectedThemeId(context));
                if (theme != null && theme.stock) {
                    // Stock YouTube themes keep their untouched colours.
                    return colorValue;
                }
                boolean lightTheme;
                if (theme == null) {
                    lightTheme = true;
                } else if ("light".equals(theme.mode)) {
                    lightTheme = true;
                } else if ("dark".equals(theme.mode)) {
                    lightTheme = false;
                } else {
                    lightTheme =
                            (Resources.getSystem().getConfiguration().uiMode & 0x30) != 0x20;
                }
                String mappedName;
                if (lightTheme) {
                    if (luminance >= 232) {
                        mappedName = "yt_white1";
                    } else if (alpha == 0xFF) {
                        // Opaque dark neutral custom drawables can be image
                        // placeholders, profile avatars or filled shapes as
                        // well as buttons. Keep them neutral; accent buttons
                        // are styled from their themed resources/runtime pass.
                        mappedName = "yt_black4";
                    } else {
                        // Translucent dark scrims stay neutral dark.
                        mappedName = "yt_black4";
                    }
                } else {
                    // Dark themes: light neutral surfaces become dark
                    // backgrounds; dark neutral foregrounds/icons become light
                    // text so action/menu icons stay visible.
                    if (luminance >= 232) {
                        mappedName = "yt_black2";
                    } else {
                        mappedName = "yt_white1";
                    }
                }
                int resolved = resolveThemeColor(mappedName, colorValue);
                if (resolved == colorValue) return colorValue;
                // Keep the original alpha so translucent scrims remain
                // translucent instead of becoming opaque boxes.
                return (resolved & 0x00FFFFFF) | (colorValue & 0xFF000000);
            }
        } catch (Throwable ignored) {
        }
        return colorValue;
    }

    /** Keeps PivotBar (bottom navigation bar) in the active light/dark style. */
    public static int adjustPivotBarStyle(int styleResId) {
        try {
            Context context = AppForgeSettings.getAppContext();
            if (context == null || styleResId == 0) return styleResId;
            Resources resources = context.getResources();
            if (!"style".equals(resources.getResourceTypeName(styleResId))) return styleResId;
            String name = resources.getResourceEntryName(styleResId);
            if (name == null || !name.startsWith("PivotBar")) return styleResId;
            String pkg = resources.getResourcePackageName(styleResId);
            boolean dark = isDarkInterface() != 0;
            if (dark) {
                if (name.contains("Dark")) return styleResId;
                int mapped = resources.getIdentifier("PivotBar.Dark", "style", pkg);
                return mapped != 0 ? mapped : styleResId;
            }
            if (!name.contains("Dark")) return styleResId;
            int mapped = resources.getIdentifier("PivotBar.Default", "style", pkg);
            if (mapped == 0) mapped = resources.getIdentifier("PivotBar", "style", pkg);
            return mapped != 0 ? mapped : styleResId;
        } catch (Throwable ignored) {
            return styleResId;
        }
    }

    private static int resolveThemeColor(String name, int fallback) {
        Context context = AppForgeSettings.getAppContext();
        if (context == null) return fallback;
        Resources resources = context.getResources();
        int id = resources.getIdentifier(name, "color", context.getPackageName());
        if (id == 0) return fallback;
        try {
            return resources.getColor(id);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static boolean isMaterialYouSupported() {
        return Build.VERSION.SDK_INT >= 31;
    }

    public static List<ThemeInfo> themes(Context context) {
        List<ThemeInfo> local = cachedThemes;
        if (local != null) return local;
        synchronized (AppForgeTheme.class) {
            if (cachedThemes != null) return cachedThemes;
            List<ThemeInfo> loaded = new ArrayList<ThemeInfo>();
            InputStream input = null;
            try {
                input = context.getAssets().open(ASSET_NAME);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int read;
                while ((read = input.read(chunk)) != -1) out.write(chunk, 0, read);
                JSONObject root = new JSONObject(out.toString("UTF-8"));
                JSONArray array = root.optJSONArray("themes");
                if (array != null) {
                    for (int i = 0; i < array.length(); i++) {
                        loaded.add(new ThemeInfo(array.getJSONObject(i)));
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (input != null) {
                    try {
                        input.close();
                    } catch (Throwable ignored) {
                    }
                }
            }
            cachedThemes = loaded;
            return loaded;
        }
    }

    public static ThemeInfo findTheme(Context context, int id) {
        for (ThemeInfo theme : themes(context)) {
            if (theme.id == id) return theme;
        }
        return null;
    }

    public static int defaultThemeId() {
        return DEFAULT_MATERIAL_YOU_THEME_ID;
    }

    public static int selectedThemeId(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        int id = prefs.getInt(KEY_THEME_ID, -1);
        if (id <= 0) id = defaultThemeId();
        ThemeInfo theme = findTheme(context, id);
        if (theme == null) theme = findTheme(context, DEFAULT_NORMAL_THEME_ID);
        if (theme == null) return 0;
        if (theme.isMaterialYou() && !isMaterialYouSupported()) {
            ThemeInfo fallback = findTheme(context, DEFAULT_NORMAL_THEME_ID);
            return fallback != null ? fallback.id : 0;
        }
        return theme.id;
    }

    public static String selectedThemeKey(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String key = prefs.getString(KEY_THEME_KEY, null);
        if (key != null && key.length() > 0) return key;
        ThemeInfo theme = findTheme(context, selectedThemeId(context));
        return theme != null ? theme.key : "";
    }

    public static void selectTheme(Activity activity, ThemeInfo theme) {
        if (activity == null || theme == null) return;
        if (theme.isMaterialYou() && !isMaterialYouSupported()) return;
        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit()
                .putInt(KEY_THEME_ID, theme.id)
                .putString(KEY_THEME_KEY, theme.key)
                .commit();
        applyToActivity(activity);
        Context app = activity.getApplicationContext();
        if (app != null && app != activity) {
            applyToContext(app);
        }
    }

    public static void applyToActivity(Activity activity) {
        if (activity == null) return;
        int id = selectedThemeId(activity);
        ThemeInfo theme = findTheme(activity, id);
        applyConfig(activity.getResources(), theme);
        try {
            Context app = activity.getApplicationContext();
            if (app != null && app != activity) {
                applyConfig(app.getResources(), theme);
            }
        } catch (Throwable ignored) {
        }
        Integer mappedStyle = MAPPED_STYLE.get(activity);
        if (mappedStyle == null) {
            try {
                int baseTheme = 0;
                try {
                    android.content.pm.ActivityInfo info = activity.getPackageManager()
                            .getActivityInfo(activity.getComponentName(), 0);
                    if (info != null) baseTheme = info.theme;
                } catch (Throwable ignored) {
                }
                if (baseTheme == 0) {
                    baseTheme = activity.getApplicationInfo().theme;
                }
                if (baseTheme != 0
                        && "style".equals(activity.getResources().getResourceTypeName(baseTheme))) {
                    int mapped = adjustThemeResId(baseTheme);
                    if (mapped != 0 && mapped != baseTheme) {
                        mappedStyle = mapped;
                        MAPPED_STYLE.put(activity, mapped);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (mappedStyle != null) {
            int updatedStyle = adjustThemeResId(mappedStyle);
            if (updatedStyle != 0) MAPPED_STYLE.put(activity, updatedStyle);
            try {
                Resources res = activity.getResources();
                String updatedName = updatedStyle != 0
                        ? res.getResourceEntryName(updatedStyle) : "0";
                AppForgeLog.info("AppForgeTheme", "applyToActivity "
                        + activity.getClass().getName() + " style="
                        + res.getResourceEntryName(mappedStyle) + " updated="
                        + updatedName + " dark=" + isDarkInterface());
            } catch (Throwable ignored) {
            }
            applyMappedTheme(activity, updatedStyle != 0 ? updatedStyle : mappedStyle);
        } else {
            AppForgeLog.info("AppForgeTheme", "applyToActivity "
                    + activity.getClass().getName() + " style=null dark="
                    + isDarkInterface());
        }
        applySystemBars(activity, theme);
        try {
            int[] palette = paletteFor(activity, theme);
            updateActivePalette(theme, palette);
            AppForgeGeneral.applyWindowStyle(activity, palette[0], palette[3], palette[2]);
        } catch (Throwable ignored) {
        }
        installPivotBarTint(activity, theme);
        APPLIED.put(activity, id);
    }

    /**
     * Tints the selected bottom-navigation tab icon and label with the theme
     * accent, leaving other tabs on the neutral text colour.
     */
    private static void installPivotBarTint(final Activity activity, ThemeInfo theme) {
        if (activity == null || theme == null) return;
        try {
            if (activity.getClass().getName().startsWith("dev.appforge.")) return;
            int[] palette = paletteFor(activity, theme);
            final int accent = palette[3];
            final int text = palette[2];
            final int bg = palette[0];
            Window window = activity.getWindow();
            if (window == null) return;
            final View decor = window.getDecorView();
            if (decor == null) return;
            int[] existing = PIVOT_PALETTE.get(decor);
            if (existing != null) {
                existing[0] = accent;
                existing[1] = text;
                existing[2] = bg;
                existing[3] = theme.stock ? 0 : 1;
                ensureSystemBars(activity, bg);
                applyPivotBarTint(activity, accent, text);
                maybeApplyUiTweaks(activity, decor, existing);
                return;
            }
            final int[] colors = new int[] { accent, text, bg, theme.stock ? 0 : 1 };
            PIVOT_PALETTE.put(decor, colors);
            ViewTreeObserver.OnPreDrawListener listener =
                    new ViewTreeObserver.OnPreDrawListener() {
                        @Override
                        public boolean onPreDraw() {
                            ensureSystemBars(activity, colors[2]);
                            applyPivotBarTint(activity, colors[0], colors[1]);
                            maybeApplyUiTweaks(activity, decor, colors);
                            return true;
                        }
                    };
            WINDOW_LISTENERS.put(decor, listener);
            decor.getViewTreeObserver().addOnPreDrawListener(listener);
            decor.getViewTreeObserver().addOnGlobalLayoutListener(
                    new ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            maybeApplyUiTweaks(activity, decor, colors);
                        }
                    });
            decor.post(new Runnable() {
                @Override
                public void run() {
                    ensureSystemBars(activity, colors[2]);
                    applyPivotBarTint(activity, colors[0], colors[1]);
                    maybeApplyUiTweaks(activity, decor, colors);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /**
     * Litho TextDrawable draw hook: paints an accent pill background behind
     * community post "Subscribe" actions and switches their text to white,
     * matching filled YouTube buttons while preserving touch/click spans.
     * Also remaps stock light-theme dark text colors on dark/grey themes.
     */
    public static void beforeTextDrawableDraw(Object drawable, android.graphics.Canvas canvas) {
        try {
            if (drawable == null || canvas == null) return;
            Object textObj = getFieldObject(drawable, "f");
            Object layoutObj = getFieldObject(drawable, "a");
            if (!(textObj instanceof CharSequence)) {
                if (layoutObj instanceof android.text.Layout) {
                    textObj = ((android.text.Layout) layoutObj).getText();
                } else {
                    return;
                }
            }
            if (!(textObj instanceof CharSequence)) return;
            String plain = textObj.toString().trim();
            if (ACTIVE_DARK_CUSTOM && isCommentSortChipLabel(plain)) {
                if (styleCommentSortChipDrawable(drawable, layoutObj, textObj,
                        plain, canvas)) {
                    return;
                }
            }
            if (!"Subscribe".equalsIgnoreCase(plain)) {
                if (ACTIVE_DARK_CUSTOM) remapDarkTextDrawable(drawable, textObj);
                return;
            }
            Context context = AppForgeSettings.getAppContext();
            if (context == null) return;
            ThemeInfo theme = findTheme(context, selectedThemeId(context));
            if (theme == null || theme.stock) return;
            if (!(layoutObj instanceof android.text.Layout)) return;
            android.text.Layout layout = (android.text.Layout) layoutObj;
            int accent = paletteFor(context, theme)[3];
            android.text.TextPaint paint = layout.getPaint();
            if (paint != null && paint.getColor() != 0xFFFFFFFF) {
                paint.setColor(0xFFFFFFFF);
            }
            if (textObj instanceof android.text.Spannable) {
                android.text.Spannable spannable = (android.text.Spannable) textObj;
                android.text.style.ForegroundColorSpan[] spans = spannable.getSpans(
                        0, spannable.length(),
                        android.text.style.ForegroundColorSpan.class);
                if (spans != null) {
                    for (android.text.style.ForegroundColorSpan span : spans) {
                        if (isDarkTextColor(span.getForegroundColor())
                                || span.getForegroundColor() != 0xFFFFFFFF) {
                            spannable.setSpan(
                                    new android.text.style.ForegroundColorSpan(0xFFFFFFFF),
                                    spannable.getSpanStart(span),
                                    spannable.getSpanEnd(span),
                                    spannable.getSpanFlags(span));
                        }
                    }
                }
            }
            setFieldObject(drawable, "g",
                    android.content.res.ColorStateList.valueOf(0xFFFFFFFF));
            if (drawable instanceof Drawable) {
                Drawable d = (Drawable) drawable;
                android.graphics.Rect bounds = d.getBounds();
                if (bounds.width() > 0 && bounds.height() > 0) {
                    float density = context.getResources().getDisplayMetrics().density;
                    float extraW = 10f * density;
                    float extraH = 4f * density;
                    // Watch-page Subscribe is a Litho ComponentHost: the stock
                    // dark pill background is larger than the TextDrawable text
                    // bounds. Expand the accent pill to the host button bounds so
                    // no stock dark border peeks around it.
                    Drawable.Callback callback = d.getCallback();
                    if (callback instanceof View) {
                        View host = (View) callback;
                        int hostW = host.getWidth();
                        int hostH = host.getHeight();
                        float hostWdp = hostW / density;
                        float hostHdp = hostH / density;
                        if (hostWdp >= 40f && hostWdp <= 220f
                                && hostHdp >= 20f && hostHdp <= 70f) {
                            float expandW = Math.max(0f,
                                    (hostW - bounds.width()) / 2f);
                            float expandH = Math.max(0f,
                                    (hostH - bounds.height()) / 2f);
                            if (expandW <= 20f * density && expandH <= 14f * density) {
                                extraW = Math.max(extraW, expandW);
                                extraH = Math.max(extraH, expandH);
                            }
                        }
                    }
                    SUBSCRIBE_RECT.set(bounds.left - extraW, bounds.top - extraH,
                            bounds.right + extraW, bounds.bottom + extraH);
                    float radius = SUBSCRIBE_RECT.height() / 2f;
                    SUBSCRIBE_BG_PAINT.setColor(accent);
                    canvas.drawRoundRect(SUBSCRIBE_RECT, radius, radius,
                            SUBSCRIBE_BG_PAINT);
                }
            }
            if (UI_COMPONENT_HOST_TEXT.put(drawable, Integer.valueOf(accent)) == null) {
                Object cb = ((Drawable) drawable).getCallback();
                AppForgeLog.info("AppForgeTheme", "Styled Litho Subscribe button accent="
                        + Integer.toHexString(accent) + " cb="
                        + (cb == null ? "null" : cb.getClass().getName()));
            }
        } catch (Throwable ignored) {
        }
    }

    private static int remapDarkNeutralColor(int color) {
        int alpha = (color >>> 24) & 0xFF;
        if (alpha == 0) return color;
        int r = (color >>> 16) & 0xFF;
        int g = (color >>> 8) & 0xFF;
        int b = color & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        int luminance = (r * 299 + g * 587 + b * 114) / 1000;
        if (max - min > 24) {
            // Palette-derived dark blue links stay readable via the theme
            // accent; other dark saturated foregrounds (for example dark blue
            // or maroon description text on Cairo surfaces) map to theme text.
            if (b > r + 40 && b > g + 20 && luminance >= 55 && luminance < 170) {
                return (ACTIVE_ACCENT & 0x00FFFFFF) | (alpha << 24);
            }
            if (luminance < 125 && max < 160) {
                return (ACTIVE_TEXT & 0x00FFFFFF) | (alpha << 24);
            }
            return color;
        }
        if (luminance >= 175) return color;
        int mapped = luminance < 70 ? ACTIVE_TEXT : ACTIVE_SUBTLE;
        return (mapped & 0x00FFFFFF) | (alpha << 24);
    }

    private static void remapDarkTextDrawable(Object drawable, Object textObj) {
        try {
            Object layoutObj = getFieldObject(drawable, "a");
            if (!(layoutObj instanceof android.text.Layout)) return;
            android.text.Layout layout = (android.text.Layout) layoutObj;
            android.text.TextPaint paint = layout.getPaint();
            if (paint != null) {
                int color = paint.getColor();
                int mapped = remapDarkNeutralColor(color);
                if (mapped != color) paint.setColor(mapped);
            }
            if (textObj instanceof android.text.Spannable) {
                android.text.Spannable spannable = (android.text.Spannable) textObj;
                android.text.style.ForegroundColorSpan[] spans = spannable.getSpans(
                        0, spannable.length(),
                        android.text.style.ForegroundColorSpan.class);
                if (spans != null) {
                    for (android.text.style.ForegroundColorSpan span : spans) {
                        int color = span.getForegroundColor();
                        int mapped = remapDarkNeutralColor(color);
                        if (mapped != color) {
                            spannable.setSpan(
                                    new android.text.style.ForegroundColorSpan(mapped),
                                    spannable.getSpanStart(span),
                                    spannable.getSpanEnd(span),
                                    spannable.getSpanFlags(span));
                        }
                    }
                }
            }
            Object csl = getFieldObject(drawable, "g");
            if (csl instanceof android.content.res.ColorStateList) {
                int color = ((android.content.res.ColorStateList) csl).getDefaultColor();
                int mapped = remapDarkNeutralColor(color);
                if (mapped != color) {
                    setFieldObject(drawable, "g",
                            android.content.res.ColorStateList.valueOf(mapped));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isMonochromeDarkImageSpanDrawable(Drawable drawable) {
        if (drawable == null) return false;
        try {
            Boolean cached = UI_DARK_IMAGESPAN_MONO.get(drawable);
            if (cached != null) return cached.booleanValue();
            boolean result = false;
            if (drawable instanceof android.graphics.drawable.BitmapDrawable) {
                android.graphics.Bitmap bitmap =
                        ((android.graphics.drawable.BitmapDrawable) drawable).getBitmap();
                if (bitmap != null && bitmap.getWidth() > 0 && bitmap.getHeight() > 0) {
                    int w = bitmap.getWidth();
                    int h = bitmap.getHeight();
                    int stepX = Math.max(1, w / 16);
                    int stepY = Math.max(1, h / 16);
                    int samples = 0;
                    long lumaSum = 0;
                    boolean gray = true;
                    boolean anyOpaque = false;
                    for (int y = 0; y < h && samples < 400; y += stepY) {
                        for (int x = 0; x < w && samples < 400; x += stepX) {
                            int pixel = bitmap.getPixel(x, y);
                            int a = (pixel >>> 24) & 0xFF;
                            if (a < 128) continue;
                            anyOpaque = true;
                            int r = (pixel >>> 16) & 0xFF;
                            int g = (pixel >>> 8) & 0xFF;
                            int b = pixel & 0xFF;
                            int max = Math.max(r, Math.max(g, b));
                            int min = Math.min(r, Math.min(g, b));
                            if (max - min > 24) {
                                gray = false;
                                break;
                            }
                            lumaSum += (r * 299 + g * 587 + b * 114) / 1000;
                            samples++;
                        }
                        if (!gray) break;
                    }
                    if (gray && anyOpaque && samples > 0) {
                        result = lumaSum / samples < 175;
                    }
                }
            }
            UI_DARK_IMAGESPAN_MONO.put(drawable, Boolean.valueOf(result));
            return result;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean remapDarkImageSpans(android.text.Spanned sp, int desired) {
        try {
            android.text.style.ImageSpan[] spans = sp.getSpans(
                    0, sp.length(), android.text.style.ImageSpan.class);
            if (spans == null || spans.length == 0) return false;
            boolean changed = false;
            for (android.text.style.ImageSpan span : spans) {
                Drawable d = span.getDrawable();
                if (d == null) continue;
                if (isMonochromeDarkImageSpanDrawable(d)) {
                    Integer previous = UI_DARK_IMAGESPAN_FILTER.get(d);
                    if (previous == null || previous.intValue() != desired) {
                        d.setColorFilter(desired, PorterDuff.Mode.SRC_IN);
                        d.invalidateSelf();
                        UI_DARK_IMAGESPAN_FILTER.put(d, Integer.valueOf(desired));
                        changed = true;
                    }
                } else if (UI_DARK_IMAGESPAN_FILTER.remove(d) != null) {
                    d.setColorFilter(null);
                    d.invalidateSelf();
                    changed = true;
                }
            }
            return changed;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void remapDarkTextView(TextView tv) {
        try {
            boolean changed = false;
            boolean hasForegroundSpan = false;
            boolean hasImageSpan = false;
            CharSequence text = tv.getText();
            android.text.Spanned textSpan = text instanceof android.text.Spanned
                    ? (android.text.Spanned) text : null;
            if (textSpan != null) {
                android.text.style.ForegroundColorSpan[] spans = textSpan.getSpans(
                        0, textSpan.length(),
                        android.text.style.ForegroundColorSpan.class);
                if (spans != null && spans.length > 0) {
                    hasForegroundSpan = true;
                    boolean spanChanged = false;
                    for (android.text.style.ForegroundColorSpan span : spans) {
                        int spanColor = span.getForegroundColor();
                        if (remapDarkNeutralColor(spanColor) != spanColor) {
                            spanChanged = true;
                            break;
                        }
                    }
                    if (spanChanged) {
                        android.text.SpannableStringBuilder sb =
                                new android.text.SpannableStringBuilder(textSpan);
                        for (android.text.style.ForegroundColorSpan span : spans) {
                            int start = textSpan.getSpanStart(span);
                            int end = textSpan.getSpanEnd(span);
                            if (start < 0 || end < start) continue;
                            int spanColor = span.getForegroundColor();
                            int spanMapped = remapDarkNeutralColor(spanColor);
                            if (spanMapped == spanColor) continue;
                            int flags = textSpan.getSpanFlags(span);
                            android.text.style.ForegroundColorSpan[] existing =
                                    sb.getSpans(start, end,
                                            android.text.style.ForegroundColorSpan.class);
                            if (existing != null) {
                                for (android.text.style.ForegroundColorSpan old : existing) {
                                    if (sb.getSpanStart(old) == start
                                            && sb.getSpanEnd(old) == end
                                            && old.getForegroundColor() == spanColor) {
                                        sb.removeSpan(old);
                                        break;
                                    }
                                }
                            }
                            sb.setSpan(new android.text.style.ForegroundColorSpan(spanMapped),
                                    start, end, flags);
                        }
                        tv.setText(sb);
                        changed = true;
                    }
                }
                android.text.style.ImageSpan[] imageSpans = textSpan.getSpans(0,
                        textSpan.length(), android.text.style.ImageSpan.class);
                hasImageSpan = imageSpans != null && imageSpans.length > 0;
            }
            int color = tv.getCurrentTextColor();
            int mapped = remapDarkNeutralColor(color);
            android.text.Layout textLayout = tv.getLayout();
            android.text.TextPaint layoutPaint = textLayout != null
                    ? textLayout.getPaint() : null;
            if (mapped != color) {
                tv.setTextColor(mapped);
                if (tv.getPaint() != null) tv.getPaint().setColor(mapped);
                if (layoutPaint != null) layoutPaint.setColor(mapped);
                changed = true;
            }
            int desired = mapped != color ? mapped : color;
            if (textSpan != null && hasImageSpan) {
                if (remapDarkImageSpans(textSpan, desired)) {
                    changed = true;
                }
            }
            android.graphics.Paint textPaint = tv.getPaint();
            Integer previous = UI_DARK_TEXT_FILTER.get(tv);
            boolean allowPaintFilter = !hasForegroundSpan && !hasImageSpan;
            if (allowPaintFilter) {
                if (previous == null || previous.intValue() != desired) {
                    android.graphics.PorterDuffColorFilter filter =
                            new android.graphics.PorterDuffColorFilter(
                                    desired, PorterDuff.Mode.SRC_IN);
                    if (textPaint != null) textPaint.setColorFilter(filter);
                    if (layoutPaint != null) layoutPaint.setColorFilter(filter);
                    UI_DARK_TEXT_FILTER.put(tv, Integer.valueOf(desired));
                    changed = true;
                }
            } else if (previous != null) {
                if (textPaint != null) textPaint.setColorFilter(null);
                if (layoutPaint != null) layoutPaint.setColorFilter(null);
                UI_DARK_TEXT_FILTER.remove(tv);
                changed = true;
            }
            if (changed) {
                tv.invalidate();
                UI_PASS_CHANGED = true;
            }
        } catch (Throwable ignored) {
        }
    }

    private static android.content.res.ColorStateList remapDarkColorStateList(
            android.content.res.ColorStateList list) {
        if (list == null) return null;
        try {
            int[] colors;
            int[][] states;
            try {
                colors = (int[]) android.content.res.ColorStateList.class
                        .getMethod("getColors").invoke(list);
                states = (int[][]) android.content.res.ColorStateList.class
                        .getMethod("getStates").invoke(list);
            } catch (Throwable ignored) {
                int def = list.getDefaultColor();
                int mappedDef = remapDarkNeutralColor(def);
                if (mappedDef == def) return list;
                return android.content.res.ColorStateList.valueOf(mappedDef);
            }
            if (colors == null || colors.length == 0) return list;
            int[] mapped = new int[colors.length];
            boolean changed = false;
            for (int i = 0; i < colors.length; i++) {
                int color = colors[i];
                int next = remapDarkNeutralColor(color);
                mapped[i] = next;
                if (next != color) changed = true;
            }
            if (!changed) return list;
            if (states != null && states.length == mapped.length) {
                return new android.content.res.ColorStateList(states, mapped);
            }
            return android.content.res.ColorStateList.valueOf(mapped[0]);
        } catch (Throwable ignored) {
            return list;
        }
    }

    private static android.graphics.ColorFilter remapDarkColorFilter(
            android.graphics.ColorFilter filter) {
        if (filter == null) return null;
        try {
            int color = 0;
            boolean foundColor = false;
            PorterDuff.Mode mode = PorterDuff.Mode.SRC_IN;
            Class<?> cls = filter.getClass();
            while (cls != null && cls != Object.class) {
                for (Field field : cls.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                    try {
                        field.setAccessible(true);
                        if (field.getType() == int.class && !foundColor) {
                            int value = field.getInt(filter);
                            if ((value >>> 24) != 0) {
                                color = value;
                                foundColor = true;
                            }
                        } else if (PorterDuff.Mode.class.isAssignableFrom(field.getType())) {
                            Object value = field.get(filter);
                            if (value instanceof PorterDuff.Mode) {
                                mode = (PorterDuff.Mode) value;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
                cls = cls.getSuperclass();
            }
            if (!foundColor) return filter;
            int mapped = remapDarkNeutralColor(color);
            if (mapped == color) return filter;
            return new android.graphics.PorterDuffColorFilter(mapped, mode);
        } catch (Throwable ignored) {
            return filter;
        }
    }

    private static boolean isDarkIconActionLabel(String lower) {
        if (lower == null) return false;
        return lower.equals("action menu")
                || lower.startsWith("action menu for")
                || lower.equals("more actions")
                || lower.equals("more")
                || lower.equals("share")
                || lower.startsWith("share ")
                || lower.equals("reply")
                || lower.startsWith("like this ")
                || lower.startsWith("dislike this ")
                || lower.equals("like")
                || lower.equals("dislike")
                || lower.equals("about comments")
                || lower.equals("close")
                || lower.equals("search")
                || lower.equals("notifications")
                || lower.equals("comment")
                || lower.equals("comments")
                || lower.equals("send")
                || lower.equals("dismiss info card teaser")
                || lower.equals("navigate up")
                || lower.equals("back")
                || lower.equals("open navigation drawer")
                || lower.equals("menu")
                || lower.equals("cast")
                || lower.equals("download")
                || lower.equals("downloads")
                || lower.equals("settings")
                || lower.equals("filter")
                || lower.equals("sort")
                || lower.equals("create")
                || lower.equals("upload")
                || lower.equals("record")
                || lower.equals("camera")
                || lower.equals("shorts")
                || lower.equals("history")
                || lower.equals("playlists")
                || lower.equals("watch later")
                || lower.equals("liked videos")
                || lower.equals("trending")
                || lower.equals("music")
                || lower.equals("gaming")
                || lower.equals("news")
                || lower.equals("sports")
                || lower.equals("learning")
                || lower.equals("podcasts")
                || lower.equals("live")
                || lower.equals("explore")
                || lower.equals("help")
                || lower.equals("feedback")
                || lower.equals("send feedback")
                || lower.equals("report")
                || lower.equals("save")
                || lower.equals("save to playlist")
                || lower.equals("add to playlist")
                || lower.equals("remove")
                || lower.equals("delete")
                || lower.equals("edit")
                || lower.equals("pin")
                || lower.equals("unpin")
                || lower.equals("copy link")
                || lower.equals("loop")
                || lower.equals("autoplay")
                || lower.equals("captions")
                || lower.equals("quality")
                || lower.equals("speed")
                || lower.equals("playback speed")
                || lower.equals("minimize")
                || lower.equals("collapse")
                || lower.equals("expand")
                || lower.equals("fullscreen")
                || lower.equals("dismiss")
                || lower.equals("pause")
                || lower.equals("play")
                || lower.equals("next")
                || lower.equals("previous")
                || lower.equals("rewind")
                || lower.equals("forward")
                || lower.equals("info")
                || lower.equals("learn more");
    }

    private static boolean isDarkIconTarget(ImageView image) {
        try {
            CharSequence own = image.getContentDescription();
            String ownLower = own == null ? ""
                    : own.toString().trim().toLowerCase(java.util.Locale.ROOT);
            if (ownLower.length() > 0) {
                if (ownLower.startsWith("go to channel")) return false;
                return isDarkIconActionLabel(ownLower);
            }
            View current = image;
            for (int depth = 0; depth < 4; depth++) {
                if (!(current.getParent() instanceof View)) break;
                View parent = (View) current.getParent();
                CharSequence pd = parent.getContentDescription();
                if (pd != null) {
                    String lower = pd.toString().trim()
                            .toLowerCase(java.util.Locale.ROOT);
                    if (lower.startsWith("@")) return false;
                    if (isDarkIconActionLabel(lower)) return true;
                }
                current = parent;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isDarkIconSelected(ImageView image) {
        try {
            View current = image;
            for (int depth = 0; depth < 4; depth++) {
                if (current.isSelected() || current.isActivated()) return true;
                if (!(current.getParent() instanceof View)) break;
                current = (View) current.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void remapDarkImageView(ImageView image) {
        try {
            boolean hasImageTint = image.getImageTintList() != null;
            android.content.res.ColorStateList tint = image.getImageTintList();
            if (tint != null) {
                android.content.res.ColorStateList mapped = remapDarkColorStateList(tint);
                if (mapped != null && mapped != tint) {
                    image.setImageTintList(mapped);
                }
            }
            Drawable drawable = image.getDrawable();
            if (drawable != null) {
                android.graphics.ColorFilter filter = drawable.getColorFilter();
                if (filter != null) {
                    android.graphics.ColorFilter mapped = remapDarkColorFilter(filter);
                    if (mapped != null && mapped != filter) {
                        drawable.setColorFilter(mapped);
                        drawable.invalidateSelf();
                    }
                }
            }
            int desired = 0;
            boolean tintAlreadyReadable = false;
            if (hasImageTint) {
                try {
                    int tintColor = tint.getDefaultColor();
                    tintAlreadyReadable =
                            remapDarkNeutralColor(tintColor) == tintColor;
                } catch (Throwable ignored) {
                }
            }
            if (isDarkIconTarget(image)) {
                desired = isDarkIconSelected(image) ? ACTIVE_ACCENT : ACTIVE_TEXT;
            } else if (!tintAlreadyReadable && !isAvatarLikeImage(image)
                    && drawable != null) {
                int w = image.getWidth();
                int h = image.getHeight();
                if (w > 0 && h > 0 && w <= 144 && h <= 144) {
                    int monoColor = getDarkMonochromeDrawableColor(drawable,
                            image.getDrawableState());
                    if (monoColor != 0) {
                        int mappedMono = remapDarkNeutralColor(monoColor);
                        if (mappedMono != monoColor) {
                            desired = mappedMono;
                        }
                    }
                }
            }
            if (desired != 0) {
                Integer previous = UI_DARK_ICON_FILTER.get(image);
                if (previous == null || previous.intValue() != desired) {
                    image.setColorFilter(desired, PorterDuff.Mode.SRC_IN);
                    UI_DARK_ICON_FILTER.put(image, Integer.valueOf(desired));
                    UI_PASS_CHANGED = true;
                }
            } else if (UI_DARK_ICON_FILTER.remove(image) != null) {
                image.clearColorFilter();
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isAvatarLikeImage(ImageView image) {
        try {
            CharSequence own = image.getContentDescription();
            String lower = own == null ? ""
                    : own.toString().trim().toLowerCase(java.util.Locale.ROOT);
            if (lower.startsWith("go to channel") || lower.startsWith("@")) {
                return true;
            }
            Class<?> cls = image.getClass();
            while (cls != null && cls != Object.class) {
                if (cls.getName().contains("CircularImageView")) return true;
                cls = cls.getSuperclass();
            }
            int w = image.getWidth();
            int h = image.getHeight();
            if (w >= 120 && h >= 120 && w <= 520 && h <= 520
                    && Math.abs(w - h) <= 16) {
                // Channel/profile header avatars are ~216px square ImageViews
                // with no id or content description.
                return true;
            }
            if (image.getId() != View.NO_ID) {
                String entry = image.getResources().getResourceEntryName(image.getId());
                if (entry != null) {
                    String e = entry.toLowerCase(java.util.Locale.ROOT);
                    if (e.contains("avatar") || e.contains("channel_thumbnail")
                            || e.contains("user_thumbnail")) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * Renders a small icon drawable offscreen and returns an opaque neutral
     * colour when it is a dark/grey monochrome glyph. Coloured artwork,
     * thumbnails and avatars return 0 and are left untouched.
     */
    private static int getDarkMonochromeDrawableColor(Drawable drawable, int[] state) {
        if (drawable == null) return 0;
        try {
            Integer cached = UI_DARK_MONO_DRAWABLE.get(drawable);
            if (cached != null) return cached.intValue();
            int result = 0;
            int iw = drawable.getIntrinsicWidth();
            int ih = drawable.getIntrinsicHeight();
            android.graphics.Rect bounds = drawable.getBounds();
            if (iw <= 0 || ih <= 0) {
                iw = bounds.width();
                ih = bounds.height();
            }
            if (iw <= 0 || ih <= 0) {
                UI_DARK_MONO_DRAWABLE.put(drawable, Integer.valueOf(0));
                return 0;
            }
            int bw = Math.min(48, Math.max(8, iw));
            int bh = Math.min(48, Math.max(8, ih));
            if (iw > ih) bh = Math.max(1, (int) Math.round((double) bw * ih / iw));
            if (ih > iw) bw = Math.max(1, (int) Math.round((double) bh * iw / ih));
            bw = Math.max(1, Math.min(64, bw));
            bh = Math.max(1, Math.min(64, bh));
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(
                    bw, bh, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(bmp);
            android.graphics.Rect oldBounds = new android.graphics.Rect(bounds);
            int[] oldState = drawable.getState();
            try {
                if (state != null && state.length > 0) drawable.setState(state);
                drawable.setBounds(0, 0, bw, bh);
                drawable.draw(canvas);
            } finally {
                drawable.setBounds(oldBounds);
                if (oldState != null) drawable.setState(oldState);
            }
            int rSum = 0, gSum = 0, bSum = 0, count = 0;
            boolean gray = true;
            for (int y = 0; y < bh && gray; y++) {
                for (int x = 0; x < bw; x++) {
                    int pixel = bmp.getPixel(x, y);
                    int a = (pixel >>> 24) & 0xFF;
                    if (a < 128) continue;
                    int r = (pixel >>> 16) & 0xFF;
                    int g = (pixel >>> 8) & 0xFF;
                    int b = pixel & 0xFF;
                    int max = Math.max(r, Math.max(g, b));
                    int min = Math.min(r, Math.min(g, b));
                    if (max - min > 24) {
                        gray = false;
                        break;
                    }
                    rSum += r;
                    gSum += g;
                    bSum += b;
                    count++;
                }
            }
            bmp.recycle();
            if (gray && count > 0) {
                int avgR = rSum / count;
                int avgG = gSum / count;
                int avgB = bSum / count;
                int luma = (avgR * 299 + avgG * 587 + avgB * 114) / 1000;
                if (luma <= 175) {
                    result = 0xFF000000 | (avgR << 16) | (avgG << 8) | avgB;
                }
            }
            UI_DARK_MONO_DRAWABLE.put(drawable, Integer.valueOf(result));
            return result;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /**
     * Applies small runtime UI fixes without needing per-view resource rewrites:
     * accent filter/sidebar controls and community Subscribe text, hide the
     * stock Download action that spins on microG clones, tint the Shorts shelf
     * logo, and restore the missing "Downloads" title row in YouTube Settings.
     * Throttled to a couple of passes per second and also triggered by layout.
     */
    private static void maybeApplyUiTweaks(Activity activity, View decor, int[] colors) {
        if (activity == null || decor == null || colors == null) return;
        try {
            if (activity.getClass().getName().startsWith("dev.appforge.")) return;
            try {
                ThemeInfo activeTheme = findTheme(activity, selectedThemeId(activity));
                if (activeTheme != null) {
                    int expectedSelector = activeTheme.stock ? 0 : SELECTOR_BASE + activeTheme.id;
                    Configuration cfg = activity.getResources().getConfiguration();
                    if (cfg.mnc != expectedSelector) {
                        applyConfig(activity.getResources(), activeTheme);
                        Context app = activity.getApplicationContext();
                        if (app != null && app != activity) {
                            applyConfig(app.getResources(), activeTheme);
                        }
                        Integer mapped = MAPPED_STYLE.get(activity);
                        if (mapped != null) applyMappedTheme(activity, mapped.intValue());
                    }
                }
            } catch (Throwable ignored) {
            }
            long now = SystemClock.uptimeMillis();
            Long last = UI_PASS_LAST.get(decor);
            if (last != null && now - last.longValue() < 400L) {
                if (UI_PENDING.put(decor, Boolean.TRUE) == null) {
                    final Activity pendingActivity = activity;
                    final View pendingDecor = decor;
                    final int[] pendingColors = colors;
                    long delay = Math.max(16L, 400L - (now - last.longValue()));
                    decor.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            UI_PENDING.remove(pendingDecor);
                            if (!pendingDecor.isAttachedToWindow()) return;
                            UI_PASS_LAST.put(pendingDecor,
                                    Long.valueOf(SystemClock.uptimeMillis()));
                            UI_PASS_CHANGED = false;
                            try {
                                applyUiTweaks(pendingActivity, pendingDecor,
                                        pendingColors[0], pendingColors[1],
                                        pendingColors[2], pendingColors[3] != 0);
                                if (UI_PASS_CHANGED) {
                                    scheduleUiFollowup(pendingActivity, pendingDecor,
                                            pendingColors);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    }, delay);
                }
                return;
            }
            UI_PASS_LAST.put(decor, Long.valueOf(now));
            UI_PASS_CHANGED = false;
            applyUiTweaks(activity, decor, colors[0], colors[1], colors[2],
                    colors[3] != 0);
            if (UI_PASS_CHANGED) {
                scheduleUiFollowup(activity, decor, colors);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Called from patched Dialog constructors so bottom sheets, menus and
     * dialogs opened in their own windows also receive the dark-theme runtime
     * pass (icons, chips, dialogs surfaces).
     */
    public static void attachDialog(final android.app.Dialog dialog) {
        if (dialog == null) return;
        try {
            Window window = dialog.getWindow();
            if (window == null) return;
            final View decor = window.getDecorView();
            if (decor == null) return;
            if (UI_DIALOG_DECOR_ATTACHED.put(decor, Boolean.TRUE) == null) {
                decor.addOnAttachStateChangeListener(
                        new View.OnAttachStateChangeListener() {
                            @Override
                            public void onViewAttachedToWindow(final View v) {
                                ViewTreeObserver obs = v.getViewTreeObserver();
                                obs.addOnPreDrawListener(
                                        new ViewTreeObserver.OnPreDrawListener() {
                                            @Override
                                            public boolean onPreDraw() {
                                                applyDialogUi(dialog, v);
                                                return true;
                                            }
                                        });
                                obs.addOnGlobalLayoutListener(
                                        new ViewTreeObserver.OnGlobalLayoutListener() {
                                            @Override
                                            public void onGlobalLayout() {
                                                applyDialogUi(dialog, v);
                                            }
                                        });
                                v.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        applyDialogUi(dialog, v);
                                    }
                                });
                                v.postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        applyDialogUi(dialog, v);
                                    }
                                }, 80L);
                                v.postDelayed(new Runnable() {
                                    @Override
                                    public void run() {
                                        if (!v.isAttachedToWindow()) return;
                                        applyDialogUi(dialog, v);
                                        v.postDelayed(new Runnable() {
                                            @Override
                                            public void run() {
                                                if (!v.isAttachedToWindow()) return;
                                                if (dialog != null && !dialog.isShowing()) return;
                                                applyDialogUi(dialog, v);
                                                v.postDelayed(this, 500L);
                                            }
                                        }, 400L);
                                    }
                                }, 250L);
                            }

                            @Override
                            public void onViewDetachedFromWindow(View v) {
                            }
                        });
            }
            if (decor.isAttachedToWindow()) {
                decor.post(new Runnable() {
                    @Override
                    public void run() {
                        applyDialogUi(dialog, decor);
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applyDialogUi(android.app.Dialog dialog, View decor) {
        if (decor == null || !decor.isAttachedToWindow()) return;
        try {
            Context context = dialog != null ? dialog.getContext() : null;
            if (context == null) context = AppForgeSettings.getAppContext();
            if (context == null) return;
            ThemeInfo theme = findTheme(context, selectedThemeId(context));
            if (theme == null || theme.stock) return;
            long now = SystemClock.uptimeMillis();
            Long last = UI_PASS_LAST.get(decor);
            if (last != null && now - last.longValue() < 200L) return;
            UI_PASS_LAST.put(decor, Long.valueOf(now));
            applyConfig(context.getResources(), theme);
            int[] palette = paletteFor(context, theme);
            updateActivePalette(theme, palette);
            if (decor.getWidth() <= 0 || decor.getHeight() <= 0) return;
            traverseUi(null, decor, palette[3], palette[2], palette[0], true, false);
        } catch (Throwable ignored) {
        }
    }

    private static void scheduleUiFollowup(final Activity activity, final View decor,
                                           final int[] colors) {
        try {
            if (activity == null || decor == null || colors == null) return;
            if (UI_FOLLOWUP_SCHEDULED.put(decor, Boolean.TRUE) != null) return;
            decor.postDelayed(new Runnable() {
                @Override
                public void run() {
                    UI_FOLLOWUP_SCHEDULED.remove(decor);
                    if (!decor.isAttachedToWindow()) return;
                    maybeApplyUiTweaks(activity, decor, colors);
                }
            }, 350L);
        } catch (Throwable ignored) {
        }
    }

    private static void applyUiTweaks(Activity activity, View decor,
                                      int accent, int text, int background,
                                      boolean customTheme) {
        String className = activity.getClass().getName();
        boolean youtubeSettings = className.endsWith(".settings.SettingsActivity");
        if (youtubeSettings) {
            fixYoutubeSettingsRows(activity, decor);
        }
        traverseUi(activity, decor, accent, text, background, customTheme, youtubeSettings);
        try {
            AppForgeGeneral.applyRuntimeUi(activity, decor, accent, text, background);
        } catch (Throwable ignored) {
        }
        try {
            AppForgeMisc.applyRuntimeUi(activity, decor);
        } catch (Throwable ignored) {
        }
        try {
            AppForgeSeekbar.applyRuntimeUi(activity, decor);
        } catch (Throwable ignored) {
        }
        try {
            AppForgePlayer.applyRuntimeUi(activity, decor);
        } catch (Throwable ignored) {
        }
        try {
            AppForgeAds.applyRuntimeUi(activity, decor);
        } catch (Throwable ignored) {
        }
    }

    private static void traverseUi(Activity activity, View view, int accent, int text,
                                   int background, boolean customTheme,
                                   boolean youtubeSettings) {
        if (view == null) return;
        try {
            if (view instanceof ViewGroup && view.getId() != View.NO_ID) {
                String entry = view.getResources().getResourceEntryName(view.getId());
                if ("pivot_bar".equals(entry)) {
                    AppForgeGeneral.applyPivotBar(view);
                }
            }
        } catch (Throwable ignored) {
        }
        CharSequence description = view.getContentDescription();
        if (description != null) {
            String cd = description.toString();
            if (!youtubeSettings && "Download".equalsIgnoreCase(cd)) {
                boolean hideDownload = AppForgeSettings.isEnabled(
                        AppForgeSettings.KEY_PLAYER_HIDE_DOWNLOAD_BUTTON, false)
                        || ((!AppForgeSettings.isApplied(
                                AppForgeSettings.KEY_DOWNLOAD_IN_APP_ENABLED)
                        || !AppForgeSettings.isEnabled(
                                AppForgeSettings.KEY_DOWNLOAD_IN_APP_ENABLED, true))
                        && !AppForgeSettings.isEnabled(
                                AppForgeSettings.KEY_PLAYER_EXTERNAL_DOWNLOADER_ACTION_BUTTON,
                                false));
                if (hideDownload) {
                    if (view.getVisibility() != View.GONE) {
                        view.setVisibility(View.GONE);
                        return;
                    }
                } else {
                    ensureDownloadActionClickable(view, activity != null);
                }
            }
            if (customTheme && "Explore Menu".equalsIgnoreCase(cd)) {
                if (view instanceof ViewGroup) {
                    tintExploreIcons((ViewGroup) view, accent);
                }
            }
            if (customTheme && "filters".equalsIgnoreCase(cd)
                    && view instanceof ViewGroup) {
                styleFilterBar((ViewGroup) view, accent, background);
            }
        }
        if (customTheme) {
            styleCommentSortChip(view, accent, text, background);
            normalizeViewSurface(view, accent, text, background);
        }
        if (customTheme && view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            if (description != null && isSubscribeActionDescription(description)
                    && group.isClickable()) {
                styleSubscribeContainer(group, accent);
            } else {
                restoreSubscribeContainer(group);
            }
            stylePlaylistEntryBar(group, background);
            stylePlaylistPanelItem(group, background);
            styleLiveChatPanel(group, accent, text, background);
            if (isLithoHost(group)) {
                normalizeLithoSurfaces(group, accent, text, background);
            }
        }
        if (customTheme && view instanceof TextView) {
            TextView tv = (TextView) view;
            CharSequence label = tv.getText();
            if (label != null && "Subscribe".equalsIgnoreCase(label.toString().trim())
                    && tv.getHeight() > 0) {
                styleSubscribeButton(tv, accent);
            }
            if (customTheme && ACTIVE_DARK_CUSTOM) {
                remapDarkTextView(tv);
            }
        }
        if (customTheme && view instanceof ImageView) {
            ImageView image = (ImageView) view;
            maybeTintShortsShelfIcon(activity, image, accent);
            int neutralText = blendColor(text, background, 0.6f);
            int neutralPlaceholder = blendColor(text, background, 0.14f);
            neutralizeAvatarPlaceholder(image, neutralText);
            neutralizeImagePlaceholder(image, accent, neutralPlaceholder);
            neutralizeAvatarShapes(image, accent, neutralPlaceholder);
            if (ACTIVE_DARK_CUSTOM) {
                remapDarkImageView(image);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                traverseUi(activity, group.getChildAt(i), accent, text, background,
                        customTheme, youtubeSettings);
            }
        }
    }

    private static Object getFieldObject(Object target, String name) {
        try {
            Field field = findField(target, name);
            if (field == null) return null;
            field.setAccessible(true);
            return field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void setFieldObject(Object target, String name, Object value) {
        try {
            Field field = findField(target, name);
            if (field == null) return;
            field.setAccessible(true);
            field.set(target, value);
        } catch (Throwable ignored) {
        }
    }

    private static Field findField(Object target, String name) {
        if (target == null) return null;
        Class<?> cls = target.getClass();
        while (cls != null && cls != Object.class) {
            try {
                return cls.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                cls = cls.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static boolean isSubscribeActionDescription(CharSequence description) {
        if (description == null) return false;
        String lower = description.toString().toLowerCase(java.util.Locale.ROOT);
        int from = 0;
        while (true) {
            int index = lower.indexOf("subscribe", from);
            if (index < 0) return false;
            int before = index - 1;
            int after = index + "subscribe".length();
            boolean startOk = before < 0
                    || !Character.isLetterOrDigit(lower.charAt(before));
            boolean endOk = after >= lower.length()
                    || !Character.isLetterOrDigit(lower.charAt(after));
            if (startOk && endOk) return true;
            from = after;
        }
    }

    /**
     * YouTube's watch-page playlist/Mix "Next" bar derives its base background
     * from video artwork and can stay light even on dark themes. Normalise that
     * bar background to the active AppForge background so it stays a neutral
     * white/black/grey surface.
     */
    private static void stylePlaylistEntryBar(ViewGroup group, int background) {
        try {
            if (group.getId() == View.NO_ID) return;
            String entry = group.getResources().getResourceEntryName(group.getId());
            if (!"playlist_entry_point_bar".equals(entry)
                    && !"thumbnail_notification_bar".equals(entry)) {
                return;
            }
            // YouTube paints the sampled-colour surface on the bar and/or its
            // wrapping FrameLayouts, replacing it for each video, so enforce
            // our own neutral rounded background identity on every pass and
            // right before each draw.
            enforceBarSurface(group, background);
            installBarDrawGuard(group);
        } catch (Throwable ignored) {
        }
    }

    private static void enforceBarSurface(ViewGroup group, int background) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 23
                    && group.getForeground() != null) {
                group.setForeground(null);
                group.invalidate();
            }
            applyFlatBarBackground(group, background);
            clearBarOverlay(group);
            View current = group;
            for (int depth = 1; depth < 3; depth++) {
                android.view.ViewParent parent = current.getParent();
                if (!(parent instanceof View)) break;
                current = (View) parent;
                if (current.getHeight() <= 0 || current.getHeight() > 320) break;
                if (current.getBackground() != null) {
                    current.setBackground(null);
                    current.setBackgroundTintList(null);
                    current.invalidate();
                }
                if (android.os.Build.VERSION.SDK_INT >= 23
                        && current.getForeground() != null) {
                    current.setForeground(null);
                    current.invalidate();
                }
                if (current instanceof ViewGroup) {
                    clearBarOverlay((ViewGroup) current);
                }
                if ("playlist_entry_point_container".equals(
                        getViewIdEntry(current))) {
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void clearBarOverlay(ViewGroup view) {
        try {
            Object overlay = view.getOverlay();
            if (overlay == null) return;
            Object overlayGroup = getFieldObject(overlay, "mOverlayViewGroup");
            if (overlayGroup instanceof ViewGroup) {
                ViewGroup ovg = (ViewGroup) overlayGroup;
                int removed = 0;
                if (ovg.getChildCount() > 0) {
                    removed += ovg.getChildCount();
                    ovg.removeAllViews();
                }
                Object drawables = getFieldObject(ovg, "mDrawables");
                if (drawables instanceof java.util.Collection) {
                    java.util.Collection<?> list =
                            (java.util.Collection<?>) drawables;
                    removed += list.size();
                    list.clear();
                }
                if (removed > 0) ovg.invalidate();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void installBarDrawGuard(final ViewGroup bar) {
        try {
            if (UI_BAR_DRAW_GUARD.put(bar, Boolean.TRUE) != null) return;
            final Runnable attach = new Runnable() {
                @Override
                public void run() {
                    try {
                        if (!bar.isAttachedToWindow()) return;
                        ViewTreeObserver vto = bar.getViewTreeObserver();
                        ViewTreeObserver.OnDrawListener previous =
                                UI_BAR_DRAW_LISTENER.remove(bar);
                        if (previous != null && vto.isAlive()) {
                            try {
                                vto.removeOnDrawListener(previous);
                            } catch (Throwable ignored) {
                            }
                        }
                        ViewTreeObserver.OnDrawListener listener =
                                new ViewTreeObserver.OnDrawListener() {
                                    @Override
                                    public void onDraw() {
                                        try {
                                            Integer color = UI_BAR_DRAW_COLOR.get(bar);
                                            if (color == null) return;
                                            enforceBarSurface(bar, color.intValue());
                                        } catch (Throwable ignored) {
                                        }
                                    }
                                };
                        bar.getViewTreeObserver().addOnDrawListener(listener);
                        UI_BAR_DRAW_LISTENER.put(bar, listener);
                    } catch (Throwable ignored) {
                    }
                }
            };
            attach.run();
            // Re-register periodically so our guard runs after YouTube's own
            // draw listener for the sampled-colour artwork.
            bar.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!bar.isAttachedToWindow()) return;
                    attach.run();
                    bar.postDelayed(this, 1200L);
                }
            }, 1200L);
        } catch (Throwable ignored) {
        }
    }

    private static void applyFlatBarBackground(View view, int background) {
        try {
            UI_BAR_DRAW_COLOR.put(view, Integer.valueOf(background));
            if (view.getBackgroundTintList() != null) {
                view.setBackgroundTintList(null);
                view.invalidate();
            }
            Drawable bg = view.getBackground();
            Drawable own = UI_BAR_OWN_BG.get(view);
            if (bg == own && bg instanceof GradientDrawable) {
                android.content.res.ColorStateList current =
                        ((GradientDrawable) bg).getColor();
                if (current != null && current.getDefaultColor() == background) {
                    return;
                }
            }
            GradientDrawable replacement = new GradientDrawable();
            replacement.setShape(GradientDrawable.RECTANGLE);
            replacement.setColor(background);
            float h = view.getHeight();
            replacement.setCornerRadius(Math.max(24f, h * 0.22f));
            UI_BAR_OWN_BG.put(view, replacement);
            view.setBackground(replacement);
            view.invalidate();
        } catch (Throwable ignored) {
        }
    }

    private static String getViewIdEntry(View view) {
        try {
            if (view == null || view.getId() == View.NO_ID) return null;
            return view.getResources().getResourceEntryName(view.getId());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int getNeutralSurfaceColor(int background) {
        return blendColor(0xFF808080, background, ACTIVE_DARK_CUSTOM ? 0.12f : 0.08f);
    }

    private static void normalizeViewSurface(View view, int accent, int text, int background) {
        if (!(view instanceof ViewGroup) && !(view instanceof TextView)) return;
        if (view instanceof ImageView) return;
        int w = view.getWidth();
        int h = view.getHeight();
        Drawable bg = view.getBackground();
        if (bg == null) return;
        boolean smallPlaceholder = ACTIVE_DARK_CUSTOM
                && containsDarkLightPlaceholder(bg, 0);
        if ((w < 250 || h < 80 || (long) w * h < 40000L)
                && !smallPlaceholder) return;
        if (UI_APPLIED_BG.get(view) == bg) return;
        normalizeSurfaceDrawable(bg, w, h, accent, text, background);
    }

    private static boolean containsDarkLightPlaceholder(Drawable drawable,
                                                        int depth) {
        if (drawable == null || depth > 4) return false;
        try {
            int color = getSurfaceDrawableColor(drawable);
            if (color != 0) {
                int alpha = (color >>> 24) & 0xFF;
                int r = (color >>> 16) & 0xFF;
                int g = (color >>> 8) & 0xFF;
                int b = color & 0xFF;
                int chroma = Math.max(r, Math.max(g, b))
                        - Math.min(r, Math.min(g, b));
                int luma = (r * 299 + g * 587 + b * 114) / 1000;
                if (alpha > 0 && chroma <= 16 && luma >= 165) return true;
            }
            if (drawable instanceof android.graphics.drawable.InsetDrawable) {
                return containsDarkLightPlaceholder(
                        ((android.graphics.drawable.InsetDrawable) drawable)
                                .getDrawable(), depth + 1);
            }
            if (drawable instanceof android.graphics.drawable.LayerDrawable) {
                android.graphics.drawable.LayerDrawable layers =
                        (android.graphics.drawable.LayerDrawable) drawable;
                for (int i = 0; i < layers.getNumberOfLayers(); i++) {
                    if (containsDarkLightPlaceholder(
                            layers.getDrawable(i), depth + 1)) {
                        return true;
                    }
                }
            }
            List<Drawable> inners = new ArrayList<Drawable>();
            collectSurfaceDrawables(drawable, inners, 0);
            for (Drawable inner : inners) {
                if (inner != drawable && containsDarkLightPlaceholder(
                        inner, depth + 1)) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static int getSurfaceDrawableColor(Drawable d) {
        try {
            if (d == null) return 0;
            if ("uhe".equalsIgnoreCase(d.getClass().getSimpleName())) {
                Object v = getFieldObject(d, "a");
                if (v instanceof Integer) return ((Integer) v).intValue();
            }
            if (d instanceof android.graphics.drawable.ColorDrawable) {
                return ((android.graphics.drawable.ColorDrawable) d).getColor();
            }
            if (d instanceof GradientDrawable) {
                android.content.res.ColorStateList c = ((GradientDrawable) d).getColor();
                if (c != null) return c.getDefaultColor();
            }
            if (d instanceof android.graphics.drawable.ShapeDrawable) {
                android.graphics.drawable.ShapeDrawable shape =
                        (android.graphics.drawable.ShapeDrawable) d;
                if (shape.getPaint() != null) return shape.getPaint().getColor();
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static void normalizeLithoSurfaces(ViewGroup host, int accent, int text,
                                               int background) {
        List<Object> mounts = componentHostMountItems(host);
        if (mounts.isEmpty()) return;
        int hw = host.getWidth();
        int hh = host.getHeight();
        for (int i = 0; i < mounts.size() && i < 24; i++) {
            Object mount = mounts.get(i);
            if (mount == null) continue;
            Object direct = findMountedDrawable(mount);
            if (direct != null) {
                List<Drawable> surfaces = new ArrayList<Drawable>();
                collectSurfaceDrawables(direct, surfaces, 0);
                for (Drawable d : surfaces) {
                    android.graphics.Rect b = d.getBounds();
                    int w = b.width() > 0 ? b.width() : hw;
                    int h = b.height() > 0 ? b.height() : hh;
                    normalizeSurfaceDrawable(d, w, h, accent, text, background);
                }
            }
        }
    }

    private static void collectSurfaceDrawables(Object obj, List<Drawable> out, int depth) {
        if (obj == null || depth > 3 || out.size() > 24) return;
        if (!(obj instanceof Drawable)) return;
        Drawable d = (Drawable) obj;
        String name = d.getClass().getSimpleName();
        if ("uhe".equalsIgnoreCase(name)) {
            if (!out.contains(d)) out.add(d);
            return;
        }
        Class<?> cls = d.getClass();
        while (cls != null && cls != Object.class) {
            for (Field f : cls.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    Object v = f.get(d);
                    if (v instanceof Drawable && v != d) {
                        collectSurfaceDrawables(v, out, depth + 1);
                    }
                } catch (Throwable ignored) {
                }
            }
            cls = cls.getSuperclass();
        }
    }

    private static void normalizeSurfaceDrawable(Drawable d, int w, int h,
                                                  int accent, int text, int background) {
        if (d == null) return;
        try {
            String name = d.getClass().getSimpleName();
            int surfaceColor = getSurfaceDrawableColor(d);
            int surfaceAlpha = (surfaceColor >>> 24) & 0xFF;
            int sr = (surfaceColor >>> 16) & 0xFF;
            int sg = (surfaceColor >>> 8) & 0xFF;
            int sb = surfaceColor & 0xFF;
            int surfaceChroma = Math.max(sr, Math.max(sg, sb))
                    - Math.min(sr, Math.min(sg, sb));
            boolean videoTint = "uhe".equalsIgnoreCase(name)
                    && surfaceAlpha == 0x21 && surfaceChroma > 16;
            int surfaceLuma = (sr * 299 + sg * 587 + sb * 114) / 1000;
            boolean smallPlaceholder = ACTIVE_DARK_CUSTOM
                    && surfaceAlpha > 0 && surfaceChroma <= 16
                    && surfaceLuma >= 170
                    && ("uhe".equalsIgnoreCase(name)
                    || d instanceof android.graphics.drawable.ColorDrawable
                    || d instanceof GradientDrawable
                    || d instanceof android.graphics.drawable.ShapeDrawable);
            if (!videoTint && !smallPlaceholder
                    && (w < 250 || h < 80 || (long) w * h < 40000L)) return;
            if ("uhe".equalsIgnoreCase(name)) {
                Object colorValue = getFieldObject(d, "a");
                if (colorValue instanceof Integer) {
                    applySurfaceRule(d, ((Integer) colorValue).intValue(),
                            accent, text, background);
                }
                return;
            }
            if (d instanceof android.graphics.drawable.ColorDrawable) {
                int color = ((android.graphics.drawable.ColorDrawable) d).getColor();
                applySurfaceRule(d, color, accent, text, background);
                return;
            }
            if (d instanceof GradientDrawable) {
                android.content.res.ColorStateList colors =
                        ((GradientDrawable) d).getColor();
                if (colors != null) {
                    applySurfaceRule(d, colors.getDefaultColor(),
                            accent, text, background);
                }
                return;
            }
            if (d instanceof android.graphics.drawable.ShapeDrawable) {
                applySurfaceRule(d, getSurfaceDrawableColor(d),
                        accent, text, background);
                return;
            }
            if (d instanceof android.graphics.drawable.InsetDrawable) {
                Drawable inner = ((android.graphics.drawable.InsetDrawable) d)
                        .getDrawable();
                if (inner != null) {
                    normalizeSurfaceDrawable(inner, w, h, accent, text,
                            background);
                }
                return;
            }
            if (d instanceof android.graphics.drawable.LayerDrawable) {
                android.graphics.drawable.LayerDrawable layers =
                        (android.graphics.drawable.LayerDrawable) d;
                for (int i = 0; i < layers.getNumberOfLayers(); i++) {
                    Drawable layer = layers.getDrawable(i);
                    if (layer != null) {
                        normalizeSurfaceDrawable(layer, w, h, accent, text,
                                background);
                    }
                }
                return;
            }
            List<Drawable> inners = new ArrayList<Drawable>();
            collectSurfaceDrawables(d, inners, 0);
            for (Drawable inner : inners) {
                android.graphics.Rect b = inner.getBounds();
                int iw = b.width() > 0 ? b.width() : w;
                int ih = b.height() > 0 ? b.height() : h;
                normalizeSurfaceDrawable(inner, iw, ih, accent, text, background);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applySurfaceRule(Drawable d, int color, int accent,
                                         int text, int background) {
        if (d == null) return;
        try {
            int alpha = (color >>> 24) & 0xFF;
            if (alpha == 0) return;
            int r = (color >>> 16) & 0xFF;
            int g = (color >>> 8) & 0xFF;
            int b = color & 0xFF;
            int max = Math.max(r, Math.max(g, b));
            int min = Math.min(r, Math.min(g, b));
            int chroma = max - min;
            int luma = (r * 299 + g * 587 + b * 114) / 1000;
            int neutral = getNeutralSurfaceColor(background);
            int filterColor = 0;
            if (alpha < 255) {
                if (chroma > 16) filterColor = 0xFF808080;
            } else if (ACTIVE_DARK_CUSTOM) {
                if (luma >= 95 || chroma > 16) filterColor = neutral;
            } else {
                if (luma <= 185 || chroma > 16) filterColor = neutral;
            }
            Integer previous = UI_SURFACE_FILTER.get(d);
            if (filterColor != 0) {
                if (previous == null || previous.intValue() != filterColor) {
                    d.setColorFilter(filterColor, PorterDuff.Mode.SRC_IN);
                    d.invalidateSelf();
                    UI_SURFACE_FILTER.put(d, Integer.valueOf(filterColor));
                    UI_PASS_CHANGED = true;
                }
            } else if (previous != null) {
                d.clearColorFilter();
                d.invalidateSelf();
                UI_SURFACE_FILTER.remove(d);
                UI_PASS_CHANGED = true;
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean styleCommentSortChipDrawable(Object drawable,
                                                         Object layoutObj,
                                                         Object textObj,
                                                         String plain,
                                                         android.graphics.Canvas canvas) {
        try {
            if (!(layoutObj instanceof android.text.Layout)) return false;
            android.text.Layout layout = (android.text.Layout) layoutObj;
            android.text.TextPaint paint = layout.getPaint();
            Boolean mappedSelected = plain == null ? null
                    : COMMENT_SORT_CHIP_SELECTED.get(
                    plain.trim().toLowerCase(java.util.Locale.ROOT));
            boolean selected = mappedSelected != null
                    ? mappedSelected.booleanValue()
                    : isCommentSortChipSelectedByView(drawable);
            int pillColor = selected ? ACTIVE_ACCENT
                    : getNeutralSurfaceColor(ACTIVE_BG);
            int textColor = selected ? 0xFFFFFFFF : ACTIVE_TEXT;
            if (drawable instanceof Drawable) {
                Drawable d = (Drawable) drawable;
                android.graphics.Rect bounds = d.getBounds();
                if (bounds.width() > 0 && bounds.height() > 0) {
                    Context ctx = AppForgeSettings.getAppContext();
                    float density = ctx != null
                            ? ctx.getResources().getDisplayMetrics().density : 3f;
                    float extraW = 14f * density;
                    float extraH = 10f * density;
                    SUBSCRIBE_RECT.set(bounds.left - extraW, bounds.top - extraH,
                            bounds.right + extraW, bounds.bottom + extraH);
                    float radius = SUBSCRIBE_RECT.height() / 2f;
                    SUBSCRIBE_BG_PAINT.setColor(pillColor);
                    canvas.drawRoundRect(SUBSCRIBE_RECT, radius, radius,
                            SUBSCRIBE_BG_PAINT);
                }
            }
            if (paint != null && paint.getColor() != textColor) {
                paint.setColor(textColor);
            }
            if (textObj instanceof android.text.Spannable) {
                android.text.Spannable spannable = (android.text.Spannable) textObj;
                android.text.style.ForegroundColorSpan[] spans = spannable.getSpans(
                        0, spannable.length(),
                        android.text.style.ForegroundColorSpan.class);
                if (spans != null) {
                    for (android.text.style.ForegroundColorSpan span : spans) {
                        if (span.getForegroundColor() != textColor) {
                            spannable.setSpan(
                                    new android.text.style.ForegroundColorSpan(textColor),
                                    spannable.getSpanStart(span),
                                    spannable.getSpanEnd(span),
                                    spannable.getSpanFlags(span));
                        }
                    }
                }
            }
            setFieldObject(drawable, "g",
                    android.content.res.ColorStateList.valueOf(textColor));
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isCommentSortChipSelectedByView(Object drawable) {
        try {
            if (!(drawable instanceof Drawable)) return false;
            Drawable.Callback callback = ((Drawable) drawable).getCallback();
            if (!(callback instanceof View)) return false;
            android.view.ViewParent current = ((View) callback).getParent();
            View callbackView = (View) callback;
            for (int depth = 0; depth < 8; depth++) {
                View candidate = depth == 0 ? callbackView
                        : (current instanceof View ? (View) current : null);
                if (candidate == null) break;
                if (candidate != callbackView) {
                    current = current.getParent();
                }
                CharSequence desc = candidate.getContentDescription();
                if (desc != null && isCommentSortChipLabel(desc.toString())) {
                    return !candidate.isClickable() || candidate.isSelected()
                            || candidate.isActivated();
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isCommentSortChipLabel(String label) {
        if (label == null) return false;
        String l = label.trim().toLowerCase(java.util.Locale.ROOT);
        return "top".equals(l) || "newest".equals(l)
                || "timed".equals(l) || "topics".equals(l)
                || "oldest".equals(l);
    }

    private static void styleChipContents(View view, int color) {
        if (view == null) return;
        try {
            if (view instanceof TextView) {
                TextView tv = (TextView) view;
                if (tv.getCurrentTextColor() != color) tv.setTextColor(color);
            } else if (view instanceof ImageView) {
                ((ImageView) view).setColorFilter(color, PorterDuff.Mode.SRC_IN);
            }
            if (view instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) view;
                for (int i = 0; i < g.getChildCount(); i++) {
                    styleChipContents(g.getChildAt(i), color);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Makes YouTube's Download action open AppForge's picker. On the watch
     * activity surface the stock click listener is replaced so YouTube's
     * offline command never enters its endless loading spinner; the handler
     * uses the currently playing video id. Inside dialog/menu windows
     * (playlist, Mix and related-item Download rows) actions that already have
     * YouTube's listener keep the shared OfflineVideoCommand hook so the
     * selected item's own video id reaches the picker.
     */
    private static void ensureDownloadActionClickable(final View view,
                                                       boolean overrideStockAction) {
        if (view == null) return;
        try {
            if (!overrideStockAction && view.isClickable()
                    && view.hasOnClickListeners()) {
                return;
            }
            view.setClickable(true);
            view.setEnabled(true);
            View.OnClickListener listener = UI_DOWNLOAD_ACTION_LISTENERS.get(view);
            if (listener == null) {
                listener = new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String videoId = AppForgePlayer.getCurrentVideoId();
                        if (videoId == null) {
                            videoId = "";
                        }
                        boolean handled =
                                AppForgePlayer.inAppDownloadButtonOnClick(videoId);
                        if (!handled && !AppForgeSettings.isEnabled(
                                AppForgeSettings.KEY_PLAYER_EXTERNAL_DOWNLOADER_ACTION_BUTTON,
                                false)) {
                            AppForgeDownloads.openDownloadDialog(
                                    v.getContext(), videoId);
                        }
                    }
                };
                UI_DOWNLOAD_ACTION_LISTENERS.put(view, listener);
            }
            if (overrideStockAction || !view.hasOnClickListeners()) {
                view.setOnClickListener(listener);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void styleCommentSortChip(View view, int accent, int text,
                                             int background) {
        try {
            if (!(view instanceof ViewGroup)) return;
            ViewGroup chip = (ViewGroup) view;
            CharSequence description = chip.getContentDescription();
            if (description == null) return;
            String label = description.toString().trim();
            if (!isCommentSortChipLabel(label)) return;
            int w = chip.getWidth();
            int h = chip.getHeight();
            if (w <= 0 || h <= 0 || w > 380 || h > 160) return;
            boolean selected = !chip.isClickable() || chip.isSelected()
                    || chip.isActivated();
            COMMENT_SORT_CHIP_SELECTED.put(label.toLowerCase(
                    java.util.Locale.ROOT), Boolean.valueOf(selected));
            int targetBg = selected ? accent
                    : getNeutralSurfaceColor(background);
            applyRoundedBackground(chip, targetBg);
            styleChipContents(chip, selected ? 0xFFFFFFFF : text);
        } catch (Throwable ignored) {
        }
    }

    private static void applyFlatBackground(View view, int color) {
        if (view == null) return;
        try {
            Drawable existing = view.getBackground();
            if (existing instanceof android.graphics.drawable.ColorDrawable
                    && ((android.graphics.drawable.ColorDrawable) existing)
                    .getColor() == color) {
                return;
            }
            view.setBackgroundColor(color);
            UI_LIVE_CHAT_BG.put(view, Integer.valueOf(color));
            UI_PASS_CHANGED = true;
        } catch (Throwable ignored) {
        }
    }

    private static void stylePlaylistPanelItem(ViewGroup group, int background) {
        try {
            String entry = getViewIdEntry(group);
            if (!"playlist_panel_video_item".equals(entry)) return;
            applyFlatBackground(group, getNeutralSurfaceColor(background));
        } catch (Throwable ignored) {
        }
    }

    private static void styleLiveChatPanel(ViewGroup group, int accent, int text,
                                           int background) {
        try {
            String entry = getViewIdEntry(group);
            if (entry == null) return;
            if ("live_chat_content".equals(entry)
                    || "live_chat_action_panel".equals(entry)) {
                applyFlatBackground(group, background);
            } else if ("live_chat_button_menu".equals(entry)) {
                applyFlatBackground(group, getNeutralSurfaceColor(background));
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child instanceof android.widget.Button) {
                        applyRoundedBackground(child, accent);
                        styleChipContents(child, 0xFFFFFFFF);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void styleSubscribeContainer(ViewGroup group, int accent) {
        try {
            Resources resources = group.getResources();
            if (resources == null) return;
            float density = resources.getDisplayMetrics().density;
            float wdp = group.getWidth() / density;
            float hdp = group.getHeight() / density;
            if (wdp < 36f || wdp > 220f || hdp < 20f || hdp > 70f) return;
            if (UI_SUBSCRIBE_CONTAINER_LOGGED.put(group, Boolean.TRUE) == null) {
                Drawable bg = group.getBackground();
                Drawable fg = group.getForeground();
                AppForgeLog.info("AppForgeTheme", "Subscribe container "
                        + group.getClass().getSimpleName() + " " + group.getWidth()
                        + "x" + group.getHeight() + " bg="
                        + (bg == null ? "null" : bg.getClass().getSimpleName())
                        + " fg=" + (fg == null ? "null" : fg.getClass().getSimpleName()));
            }
            if (!UI_SUBSCRIBE_STYLED.containsKey(group)) {
                Drawable original = group.getBackground();
                UI_SUBSCRIBE_ORIG_BG.put(group,
                        original == null ? NO_BACKGROUND : original);
                UI_SUBSCRIBE_STYLED.put(group, Boolean.TRUE);
            }
            Drawable applied = applyRoundedBackground(group, accent);
            if (applied != null) {
                UI_SUBSCRIBE_APPLIED_BG.put(group, applied);
            }
            if (isLithoComponentHost(group)) {
                recolorSubscribeHostBackground(group, accent);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restoreSubscribeContainer(ViewGroup group) {
        if (group == null) return;
        try {
            if (UI_SUBSCRIBE_STYLED.remove(group) == null) return;
            Drawable applied = UI_SUBSCRIBE_APPLIED_BG.remove(group);
            Object original = UI_SUBSCRIBE_ORIG_BG.remove(group);
            if (applied != null && group.getBackground() == applied) {
                UI_LAST_BG.remove(group);
                UI_APPLIED_BG.remove(group);
                group.setBackground(original == NO_BACKGROUND
                        ? null : (Drawable) original);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isLithoComponentHost(View view) {
        return view != null
                && "com.facebook.litho.ComponentHost".equals(view.getClass().getName());
    }

    private static boolean isLithoHost(View view) {
        if (view == null) return false;
        Class<?> cls = view.getClass();
        while (cls != null && cls != Object.class) {
            if ("com.facebook.litho.ComponentHost".equals(cls.getName())) return true;
            cls = cls.getSuperclass();
        }
        return false;
    }

    private static void recolorSubscribeHostBackground(View host, int accent) {
        try {
            List<Object> snapshot = componentHostMountItems(host);
            if (snapshot.isEmpty()) return;
            for (Object mount : snapshot) {
                Object drawableObj = findMountedDrawable(mount);
                if (!(drawableObj instanceof Drawable)) continue;
                Drawable drawable = (Drawable) drawableObj;
                if (UI_SUBSCRIBE_MOUNT_LOGGED.put(drawable, Boolean.TRUE) == null) {
                    android.graphics.Rect b = drawable.getBounds();
                    AppForgeLog.info("AppForgeTheme", "Subscribe mount "
                            + mount.getClass().getSimpleName() + " drawable="
                            + drawable.getClass().getName() + " bounds="
                            + b.left + "," + b.top + "," + b.right + "," + b.bottom);
                }
                Object textValue = getFieldObject(drawable, "f");
                if (textValue instanceof CharSequence
                        && "Subscribe".equalsIgnoreCase(
                                textValue.toString().trim())) {
                    continue;
                }
                android.graphics.Rect bounds = drawable.getBounds();
                int hostW = host.getWidth();
                int hostH = host.getHeight();
                boolean backgroundSized = hostW > 0 && hostH > 0
                        && bounds.width() >= hostW * 7 / 10
                        && bounds.height() >= hostH * 7 / 10;
                boolean solidShape = drawable instanceof GradientDrawable
                        || drawable instanceof android.graphics.drawable.ColorDrawable
                        || drawable instanceof android.graphics.drawable.ShapeDrawable;
                if (!backgroundSized && !solidShape) continue;
                Integer applied = UI_SUBSCRIBE_BG_COLOR.get(drawable);
                if (applied != null && applied.intValue() == accent) continue;
                drawable.setColorFilter(accent, PorterDuff.Mode.SRC_IN);
                drawable.invalidateSelf();
                host.invalidate();
                UI_SUBSCRIBE_BG_COLOR.put(drawable, Integer.valueOf(accent));
                AppForgeLog.info("AppForgeTheme", "Recolored Subscribe background "
                        + drawable.getClass().getSimpleName() + " bounds="
                        + bounds.width() + "x" + bounds.height() + " accent="
                        + Integer.toHexString(accent));
            }
        } catch (Throwable ignored) {
        }
    }

    private static List<Object> componentHostMountItems(View host) {
        List<Object> items = new ArrayList<Object>();
        try {
            Method countMethod = host.getClass().getMethod("a");
            Method itemMethod = host.getClass().getMethod("b", int.class);
            Object countValue = countMethod.invoke(host);
            int count = countValue instanceof Integer ? ((Integer) countValue) : 0;
            for (int i = 0; i < count; i++) {
                Object item = itemMethod.invoke(host, i);
                if (item != null) items.add(item);
            }
        } catch (Throwable ignored) {
        }
        if (items.isEmpty()) {
            try {
                Object mounts = getFieldObject(host, "g");
                if (mounts instanceof List) {
                    items.addAll((List<?>) mounts);
                }
            } catch (Throwable ignored) {
            }
        }
        return items;
    }

    private static Object findMountedDrawable(Object mount) {
        try {
            Object direct = getFieldObject(mount, "a");
            if (direct instanceof Drawable) return direct;
            if (mount != null) {
                for (Field field : mount.getClass().getDeclaredFields()) {
                    try {
                        field.setAccessible(true);
                        Object value = field.get(mount);
                        if (value instanceof Drawable) return value;
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void styleSubscribeButton(TextView tv, int accent) {
        try {
            View target = tv;
            View parent = tv.getParent() instanceof View ? (View) tv.getParent() : null;
            for (int depth = 0; parent != null && depth < 3; depth++) {
                if (isSubscribeActionDescription(parent.getContentDescription())) {
                    target = parent;
                    break;
                }
                parent = parent.getParent() instanceof View ? (View) parent.getParent() : null;
            }
            if (target.getHeight() > 0) {
                applyRoundedBackground(target, accent);
            }
            if (target != tv) {
                tv.setBackground(null);
            }
            if (tv.getCurrentTextColor() != 0xFFFFFFFF) {
                tv.setTextColor(0xFFFFFFFF);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void neutralizeAvatarPlaceholder(ImageView image, int neutralColor) {
        try {
            if (!isAvatarLikeImage(image)) return;
            Drawable drawable = image.getDrawable();
            if (drawable instanceof android.graphics.drawable.VectorDrawable) {
                Integer applied = UI_AVATAR_FILTERED.get(drawable);
                if (applied == null || applied.intValue() != neutralColor) {
                    // Filter the placeholder drawable itself, not the ImageView,
                    // so a real avatar bitmap loaded later is never tinted/held
                    // back waiting for a UI pass to clear the filter.
                    drawable.setColorFilter(neutralColor, PorterDuff.Mode.SRC_IN);
                    drawable.invalidateSelf();
                    UI_AVATAR_FILTERED.put(drawable, Integer.valueOf(neutralColor));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void neutralizeAvatarShapes(ImageView image, int accent,
                                                int neutralColor) {
        try {
            if (!isAvatarLikeImage(image)) return;
            neutralizeAvatarDrawable(image.getBackground(), accent, neutralColor);
            neutralizeAvatarDrawable(image.getDrawable(), accent, neutralColor);
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                neutralizeAvatarDrawable(image.getForeground(), accent, neutralColor);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void neutralizeAvatarDrawable(Drawable drawable, int accent,
                                                   int neutralColor) {
        if (drawable == null) return;
        try {
            if (drawable instanceof android.graphics.drawable.VectorDrawable) {
                Integer applied = UI_AVATAR_FILTERED.get(drawable);
                if (applied == null || applied.intValue() != neutralColor) {
                    drawable.setColorFilter(neutralColor, PorterDuff.Mode.SRC_IN);
                    drawable.invalidateSelf();
                    UI_AVATAR_FILTERED.put(drawable, Integer.valueOf(neutralColor));
                }
                return;
            }
            if (drawable instanceof android.graphics.drawable.BitmapDrawable) return;
            int color = getSurfaceDrawableColor(drawable);
            int alpha = (color >>> 24) & 0xFF;
            if (alpha == 0) return;
            int r = (color >>> 16) & 0xFF;
            int g = (color >>> 8) & 0xFF;
            int b = color & 0xFF;
            int chroma = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
            int luma = (r * 299 + g * 587 + b * 114) / 1000;
            boolean darkLightNeutral = ACTIVE_DARK_CUSTOM && alpha > 0
                    && chroma <= 16 && luma >= 150;
            if (color != accent && chroma <= 16 && !darkLightNeutral) return;
            Integer applied = UI_AVATAR_FILTERED.get(drawable);
            if (applied == null || applied.intValue() != neutralColor) {
                drawable.setColorFilter(neutralColor, PorterDuff.Mode.SRC_IN);
                drawable.invalidateSelf();
                UI_AVATAR_FILTERED.put(drawable, Integer.valueOf(neutralColor));
            }
        } catch (Throwable ignored) {
        }
    }

    private static void neutralizeImagePlaceholder(ImageView image, int accent,
                                                   int neutralColor) {
        try {
            Drawable background = image.getBackground();
            if (background == null) return;
            String name = background.getClass().getSimpleName().toLowerCase(
                    java.util.Locale.ROOT);
            int color = getSurfaceDrawableColor(background);
            if (color == 0 && "uhe".equals(name)) {
                Object colorValue = getFieldObject(background, "a");
                if (colorValue instanceof Integer) {
                    color = ((Integer) colorValue).intValue();
                }
            }
            if (color == 0) return;
            int alpha = (color >>> 24) & 0xFF;
            int r = (color >>> 16) & 0xFF;
            int g = (color >>> 8) & 0xFF;
            int b = color & 0xFF;
            int max = Math.max(r, Math.max(g, b));
            int min = Math.min(r, Math.min(g, b));
            int luma = (r * 299 + g * 587 + b * 114) / 1000;
            boolean coloured = alpha > 0 && max - min > 16;
            // Light neutral placeholders (stock white/grey image boxes) turn
            // into stark white squares on black and grey themes.
            boolean darkLightPlaceholder = ACTIVE_DARK_CUSTOM && alpha > 0
                    && max - min <= 16 && luma >= 165;
            if (!darkLightPlaceholder && ACTIVE_DARK_CUSTOM) {
                darkLightPlaceholder = containsDarkLightPlaceholder(background, 0);
            }
            if (color == accent || coloured || darkLightPlaceholder) {
                Integer applied = UI_PLACEHOLDER_FILTERED.get(background);
                if (applied == null || applied.intValue() != neutralColor) {
                    background.setColorFilter(neutralColor, PorterDuff.Mode.SRC_IN);
                    background.invalidateSelf();
                    UI_PLACEHOLDER_FILTERED.put(background, Integer.valueOf(neutralColor));
                }
            } else if (UI_PLACEHOLDER_FILTERED.remove(background) != null) {
                background.clearColorFilter();
                background.invalidateSelf();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void styleFilterBar(ViewGroup bar, int accent, int background) {
        int softAccent = blendColor(accent, background, 0.12f);
        for (int i = 0; i < bar.getChildCount(); i++) {
            View child = bar.getChildAt(i);
            if (!(child instanceof ViewGroup)) continue;
            ViewGroup chip = (ViewGroup) child;
            TextView label = findDirectTextView(chip);
            if (label != null) {
                int current = label.getCurrentTextColor();
                boolean selected = isLightTextColor(current);
                applyRoundedBackground(chip, selected ? accent : softAccent);
                int target = selected ? 0xFFFFFFFF : accent;
                if (current != target) label.setTextColor(target);
            } else {
                applyRoundedBackground(chip, softAccent);
                tintExploreIcons(chip, accent);
            }
        }
    }

    private static int blendColor(int foreground, int background, float amount) {
        int r = Math.round(((foreground >> 16) & 0xFF) * amount
                + ((background >> 16) & 0xFF) * (1f - amount));
        int g = Math.round(((foreground >> 8) & 0xFF) * amount
                + ((background >> 8) & 0xFF) * (1f - amount));
        int b = Math.round((foreground & 0xFF) * amount
                + (background & 0xFF) * (1f - amount));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static Drawable applyRoundedBackground(View view, int color) {
        Integer previous = UI_LAST_BG.get(view);
        Drawable existing = UI_APPLIED_BG.get(view);
        if (previous != null && previous.intValue() == color
                && existing != null && view.getBackground() == existing) {
            return existing;
        }
        try {
            GradientDrawable drawable = new GradientDrawable();
            drawable.setShape(GradientDrawable.RECTANGLE);
            drawable.setColor(color);
            float radius = Math.max(view.getHeight(), 48) / 2f;
            drawable.setCornerRadius(radius);
            view.setBackground(drawable);
            UI_LAST_BG.put(view, Integer.valueOf(color));
            UI_APPLIED_BG.put(view, drawable);
            return drawable;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isLightTextColor(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int luminance = (r * 299 + g * 587 + b * 114) / 1000;
        return luminance >= 200;
    }

    private static boolean isDarkTextColor(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int luminance = (r * 299 + g * 587 + b * 114) / 1000;
        return luminance < 140;
    }

    private static void tintExploreIcons(ViewGroup group, int accent) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ImageView) {
                ((ImageView) child).setColorFilter(accent, PorterDuff.Mode.SRC_IN);
            } else if (child instanceof ViewGroup) {
                tintExploreIcons((ViewGroup) child, accent);
            }
        }
    }

    /**
     * The Shorts shelf header logo is an unlabeled 108px ImageView on the left
     * of a 156px header row with a trailing 3-dot ImageView. Its drawable can
     * render white/invisible under custom themes, so tint it with the accent.
     */
    private static void maybeTintShortsShelfIcon(Activity activity, ImageView image,
                                                 int accent) {
        if (!(image.getParent() instanceof ViewGroup)) return;
        // The Shorts shelf logo is unlabeled. Channel/profile avatars are larger
        // labeled rows ("Go to channel ...", 204px tall) and must never be
        // replaced by the Shorts icon or their pending image load disturbed.
        CharSequence description = image.getContentDescription();
        if (description != null && description.toString().trim().length() > 0) return;
        ViewGroup parent = (ViewGroup) image.getParent();
        int width = image.getWidth();
        int height = image.getHeight();
        if (width < 90 || width > 130 || height < 90 || height > 130) return;
        if (image.getLeft() > parent.getWidth() / 4) return;
        if (parent.getWidth() < 800 || parent.getHeight() < 120
                || parent.getHeight() > 190) return;
        if (!groupContainsText(parent, "shorts", 0)) return;
        boolean hasTrailingIcon = false;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View sibling = parent.getChildAt(i);
            if (sibling != image && sibling instanceof ImageView
                    && sibling.getLeft() > parent.getWidth() * 3 / 4) {
                hasTrailingIcon = true;
                break;
            }
        }
        if (!hasTrailingIcon) return;
        Integer previous = UI_SHORTS_ICON.get(image);
        if (previous != null && previous.intValue() == accent) return;
        try {
            Context context = activity != null ? activity : image.getContext();
            if (context == null) return;
            Resources resources = context.getResources();
            String pkg = context.getPackageName();
            String[] names = new String[] {
                    "yt_fill_experimental_shorts_vd_theme_24",
                    "yt_fill_youtube_shorts_vd_theme_12",
                    "yt_fill_youtube_shorts_black_24",
                    "yt_outline_youtube_shorts_black_24"
            };
            for (String name : names) {
                int id = resources.getIdentifier(name, "drawable", pkg);
                if (id == 0) continue;
                Drawable icon = resources.getDrawable(id, context.getTheme());
                if (icon == null) continue;
                icon.mutate();
                icon.setColorFilter(accent, PorterDuff.Mode.SRC_IN);
                image.setScaleType(ImageView.ScaleType.FIT_XY);
                image.setImageDrawable(icon);
                image.setColorFilter(accent, PorterDuff.Mode.SRC_IN);
                UI_SHORTS_ICON.put(image, Integer.valueOf(accent));
                AppForgeLog.info("AppForgeTheme", "Tinted Shorts shelf icon");
                return;
            }
        } catch (Throwable ignored) {
        }
        image.setColorFilter(accent, PorterDuff.Mode.SRC_IN);
        UI_SHORTS_ICON.put(image, Integer.valueOf(accent));
        AppForgeLog.info("AppForgeTheme", "Tinted Shorts shelf icon (fallback)");
    }

    private static boolean groupContainsText(ViewGroup group, String needle,
                                             int depth) {
        if (group == null || depth > 5) return false;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            CharSequence text = child.getContentDescription();
            if (child instanceof TextView) {
                CharSequence label = ((TextView) child).getText();
                if (label != null && label.toString()
                        .toLowerCase(java.util.Locale.ROOT).contains(needle)) {
                    return true;
                }
            }
            if (text != null && text.toString()
                    .toLowerCase(java.util.Locale.ROOT).contains(needle)) {
                return true;
            }
            if (child instanceof ViewGroup
                    && groupContainsText((ViewGroup) child, needle, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static void fixYoutubeSettingsRows(Activity activity, View root) {
        if (!(root instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) root;
        if (group.getClass().getName().endsWith("RecyclerView")) {
            patchIconOnlySettingsRows(activity, group);
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            fixYoutubeSettingsRows(activity, group.getChildAt(i));
        }
    }

    private static void patchIconOnlySettingsRows(Activity activity, ViewGroup recycler) {
        TextView template = null;
        for (int i = 0; i < recycler.getChildCount(); i++) {
            View row = recycler.getChildAt(i);
            if (!(row instanceof ViewGroup)) continue;
            TextView title = findDirectTextView((ViewGroup) row);
            if (title != null && title.getText() != null
                    && title.getText().length() > 0) {
                template = title;
                break;
            }
        }
        if (template == null) return;
        int templateColor = template.getCurrentTextColor();
        String previousTitle = "";
        for (int i = 0; i < recycler.getChildCount(); i++) {
            View row = recycler.getChildAt(i);
            if (!(row instanceof ViewGroup)) continue;
            ViewGroup rowGroup = (ViewGroup) row;
            TextView existing = findDirectTextView(rowGroup);
            String currentText = existing != null && existing.getText() != null
                    ? existing.getText().toString().trim() : "";
            boolean afterDataSaving = "Data saving".equalsIgnoreCase(previousTitle);
            if (row.isClickable() && hasDescendantImageView(rowGroup)) {
                try {
                    String label = "Downloads";
                    try {
                        int id = activity.getResources().getIdentifier(
                                "fallback_downloads_top_link_title", "string",
                                activity.getPackageName());
                        if (id != 0) label = activity.getString(id);
                    } catch (Throwable ignored) {
                    }
                    if (existing != null) {
                        boolean wrongColor = existing.getCurrentTextColor() != templateColor;
                        if (afterDataSaving || currentText.length() == 0 || wrongColor) {
                            if (!label.contentEquals(currentText)) {
                                existing.setText(label);
                                currentText = label;
                            }
                        }
                        if (existing.getCurrentTextColor() != templateColor) {
                            existing.setTextColor(templateColor);
                        }
                        if (existing.getVisibility() != View.VISIBLE) {
                            existing.setVisibility(View.VISIBLE);
                        }
                    } else if (afterDataSaving) {
                        TextView title = new TextView(activity);
                        title.setText(label);
                        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                                template.getTextSize());
                        if (template.getTypeface() != null) {
                            title.setTypeface(template.getTypeface());
                        }
                        title.setTextColor(templateColor);
                        title.setGravity(template.getGravity());
                        title.setIncludeFontPadding(template.getIncludeFontPadding());
                        try {
                            title.setLetterSpacing(template.getLetterSpacing());
                        } catch (Throwable ignored) {
                        }
                        ViewGroup.LayoutParams lp = template.getLayoutParams();
                        if (lp instanceof android.widget.LinearLayout.LayoutParams) {
                            title.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                                    (android.widget.LinearLayout.LayoutParams) lp));
                        } else if (lp != null) {
                            title.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                                    lp.width, lp.height));
                        }
                        rowGroup.addView(title);
                        currentText = label;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (currentText.length() > 0) previousTitle = currentText;
        }
    }

    private static TextView findDirectTextView(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof TextView) return (TextView) child;
        }
        return null;
    }

    private static boolean hasDescendantImageView(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ImageView) return true;
            if (child instanceof ViewGroup && hasDescendantImageView((ViewGroup) child)) {
                return true;
            }
        }
        return false;
    }

    /** Keeps status/navigation bar colours and icon polarity fixed to the theme. */
    private static void ensureSystemBars(Activity activity, int bg) {
        if (activity == null) return;
        try {
            Window window = activity.getWindow();
            if (window == null) return;
            if (window.getStatusBarColor() != bg) window.setStatusBarColor(bg);
            if (window.getNavigationBarColor() != bg) window.setNavigationBarColor(bg);
            View decor = window.getDecorView();
            if (decor == null) return;
            int flags = decor.getSystemUiVisibility();
            int updated = flags;
            if (isLightColor(bg)) {
                updated |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            } else {
                updated &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                if (isLightColor(bg)) {
                    updated |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                } else {
                    updated &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
            }
            if (updated != flags) decor.setSystemUiVisibility(updated);
        } catch (Throwable ignored) {
        }
    }

    private static void applyPivotBarTint(Activity activity, int accent, int text) {
        try {
            Resources resources = activity.getResources();
            String pkg = activity.getPackageName();
            int pivotId = resources.getIdentifier("pivot_bar", "id", pkg);
            if (pivotId == 0) return;
            View pivot = activity.findViewById(pivotId);
            if (!(pivot instanceof ViewGroup)) return;
            int imageId = resources.getIdentifier("image", "id", pkg);
            int textId = resources.getIdentifier("text", "id", pkg);
            if (imageId == 0 || textId == 0) return;
            tintPivotGroup((ViewGroup) pivot, imageId, textId, accent, text);
        } catch (Throwable ignored) {
        }
    }

    private static void tintPivotGroup(ViewGroup group, int imageId, int textId,
                                       int accent, int text) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (!(child instanceof ViewGroup)) continue;
            ViewGroup childGroup = (ViewGroup) child;
            View textView = findDirectChildById(childGroup, textId);
            if (textView instanceof TextView) {
                View imageView = findDescendantById(childGroup, imageId);
                if (imageView instanceof ImageView) {
                    boolean selected = child.isSelected() || child.isActivated();
                    int color = selected ? accent : text;
                    Integer previous = PIVOT_LAST_COLOR.get(child);
                    if (previous == null || previous.intValue() != color) {
                        try {
                            ((ImageView) imageView).setColorFilter(
                                    color, PorterDuff.Mode.SRC_IN);
                        } catch (Throwable ignored) {
                        }
                        ((TextView) textView).setTextColor(color);
                        PIVOT_LAST_COLOR.put(child, color);
                    }
                    continue;
                }
            }
            tintPivotGroup(childGroup, imageId, textId, accent, text);
        }
    }

    private static View findDirectChildById(ViewGroup group, int id) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getId() == id) return child;
        }
        return null;
    }

    private static View findDescendantById(ViewGroup group, int id) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child.getId() == id) return child;
            if (child instanceof ViewGroup) {
                View found = findDescendantById((ViewGroup) child, id);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void applySystemBars(Activity activity, ThemeInfo theme) {
        if (activity == null || theme == null) return;
        ensureSystemBars(activity, paletteFor(activity, theme)[0]);
    }

    private static boolean isLightColor(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        return (r * 299 + g * 587 + b * 114) / 1000 >= 160;
    }

    public static void applyToContext(Context context) {
        if (context == null) return;
        ThemeInfo theme = findTheme(context, selectedThemeId(context));
        applyConfig(context.getResources(), theme);
        try {
            updateActivePalette(theme, paletteFor(context, theme));
        } catch (Throwable ignored) {
        }
        if (!(context instanceof Activity)) {
            try {
                int baseTheme = context.getApplicationInfo().theme;
                int mapped = adjustThemeResId(baseTheme);
                if (mapped != 0) {
                    applyMappedTheme(context, mapped);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void updateActivePalette(ThemeInfo theme, int[] palette) {
        if (theme == null || palette == null) return;
        boolean dark;
        if ("light".equals(theme.mode)) {
            dark = false;
        } else if ("dark".equals(theme.mode)) {
            dark = true;
        } else {
            dark = (Resources.getSystem().getConfiguration().uiMode & 0x30) == 0x20;
        }
        ACTIVE_DARK_CUSTOM = !theme.stock && dark;
        ACTIVE_BG = palette[0];
        ACTIVE_TEXT = palette[2];
        ACTIVE_ACCENT = palette[3];
        ACTIVE_SUBTLE = palette[4];
    }

    private static void applyConfig(Resources resources, ThemeInfo theme) {
        if (resources == null) return;
        try {
            Configuration current = resources.getConfiguration();
            Configuration config = new Configuration(current);
            if (theme == null || theme.stock) {
                // Stock themes use wildcard selector (no injected colour chunk).
                config.mnc = 0;
            } else {
                // Use MNC as the selector and keep MCC untouched so YouTube's
                // region/location detection is not affected.
                config.mnc = SELECTOR_BASE + theme.id;
                int nightBits;
                if ("light".equals(theme.mode)) {
                    nightBits = 0x10; // UI_MODE_NIGHT_NO
                } else if ("dark".equals(theme.mode)) {
                    nightBits = 0x20; // UI_MODE_NIGHT_YES
                } else {
                    nightBits = Resources.getSystem().getConfiguration().uiMode & 0x30;
                    if (nightBits != 0x10 && nightBits != 0x20) nightBits = 0x10;
                }
                config.uiMode = (config.uiMode & ~0x30) | nightBits;
            }
            if (theme != null && theme.stock) {
                int nightBits;
                if ("light".equals(theme.mode)) {
                    nightBits = 0x10;
                } else if ("dark".equals(theme.mode)) {
                    nightBits = 0x20;
                } else {
                    nightBits = Resources.getSystem().getConfiguration().uiMode & 0x30;
                    if (nightBits != 0x10 && nightBits != 0x20) nightBits = 0x10;
                }
                config.uiMode = (config.uiMode & ~0x30) | nightBits;
            }
            try {
                AppForgeGeneral.adjustConfiguration(config);
            } catch (Throwable ignored) {
            }
            resources.updateConfiguration(config, resources.getDisplayMetrics());
        } catch (Throwable ignored) {
        }
    }

    /** Re-applies the active theme resource configuration after config changes. */
    public static void onConfigurationChanged(Context context) {
        if (context == null) return;
        applyToContext(context);
        try {
            Context app = context.getApplicationContext();
            if (app != null && app != context) applyToContext(app);
        } catch (Throwable ignored) {
        }
    }

    /** Called by Application lifecycle callbacks when an Activity resumes. */
    public static boolean handleActivityResumed(Activity activity) {
        if (activity == null) return false;
        int selected = selectedThemeId(activity);
        ThemeInfo theme = findTheme(activity, selected);
        // Re-assert the selector configuration on every resume; system config
        // updates or screen/theme transitions can drop custom qualifiers.
        try {
            applyConfig(activity.getResources(), theme);
            Context app = activity.getApplicationContext();
            if (app != null && app != activity) {
                applyConfig(app.getResources(), theme);
            }
        } catch (Throwable ignored) {
        }
        Integer applied = APPLIED.get(activity);
        Integer mappedStyle = MAPPED_STYLE.get(activity);
        // Only YouTube Activities whose theme was remapped can be checked for
        // stale window attributes. AppForgeSettingsActivity paints its own
        // surfaces and must never be recreated on resume (that causes blinking).
        boolean mismatch = mappedStyle != null && !matchesAppliedTheme(activity, theme);
        if (applied == null) {
            applyToActivity(activity);
            return false;
        }
        if (applied != selected) {
            applyToActivity(activity);
            return true;
        }
        if (mismatch) {
            // Re-apply resources and window attributes, but never recreate on
            // a mismatch check. Some OEMs/API levels normalize window
            // attributes differently, and recreating here causes resume loops
            // and visible blinking.
            applyToActivity(activity);
            return false;
        }
        applySystemBars(activity, theme);
        // Returning from YouTube's own Settings screen can leave the active
        // tab's toolbar shifted under the status bar. Re-dispatch window
        // insets once the resumed window is attached so the top app bar
        // reapplies its status-bar padding.
        try {
            Window window = activity.getWindow();
            if (window != null) {
                final View decor = window.getDecorView();
                if (decor != null) {
                    decor.post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                decor.requestApplyInsets();
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean matchesAppliedTheme(Activity activity, ThemeInfo theme) {
        if (theme == null) return true;
        try {
            Resources resources = activity.getResources();
            Configuration config = resources.getConfiguration();
            int expectedSelector = (theme.stock ? 0 : SELECTOR_BASE + theme.id);
            int nightBits;
            if ("light".equals(theme.mode)) {
                nightBits = 0x10;
            } else if ("dark".equals(theme.mode)) {
                nightBits = 0x20;
            } else {
                nightBits = Resources.getSystem().getConfiguration().uiMode & 0x30;
                if (nightBits != 0x10 && nightBits != 0x20) nightBits = 0x10;
            }
            if (config.mnc != expectedSelector || (config.uiMode & 0x30) != nightBits) {
                return false;
            }
            if (theme.isMaterialYou() && "wallpaper".equals(theme.background)) {
                return true;
            }
            android.util.TypedValue tv = new android.util.TypedValue();
            if (activity.getTheme().resolveAttribute(
                    android.R.attr.windowBackground, tv, true)) {
                if (tv.type == android.util.TypedValue.TYPE_INT_COLOR_ARGB8) {
                    int expectedBg = paletteFor(activity, theme)[0];
                    if (tv.data != expectedBg) return false;
                }
            }
            return true;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static int[] paletteFor(Context context, ThemeInfo theme) {
        if (theme == null) {
            theme = findTheme(context, selectedThemeId(context));
        }
        if (theme == null) {
            return new int[] {0xFFFFFFFF, 0xFFF6F2E8, 0xFF1C1A14, 0xFFE07B00, 0xFF6B6255};
        }
        boolean light = "light".equals(theme.mode);
        if ("system".equals(theme.mode)) {
            int mode = Resources.getSystem().getConfiguration().uiMode & 0x30;
            light = mode != 0x20;
        }
        int bg = theme.bg;
        int surface = theme.surface;
        int text = theme.text;
        int subtle = theme.subtle;
        int accent = theme.accent;
        if (theme.isMaterialYou() && isMaterialYouSupported()) {
            boolean wallpaper = "wallpaper".equals(theme.background);
            if (wallpaper) {
                bg = resolveSystemColor(context,
                        light ? ANDROID_SYSTEM_NEUTRAL1_50 : ANDROID_SYSTEM_NEUTRAL1_900,
                        bg);
                surface = resolveSystemColor(context,
                        light ? ANDROID_SYSTEM_NEUTRAL1_100 : ANDROID_SYSTEM_NEUTRAL1_800,
                        surface);
                text = resolveSystemColor(context,
                        light ? ANDROID_SYSTEM_NEUTRAL1_900 : ANDROID_SYSTEM_NEUTRAL1_50,
                        text);
            }
            if (theme.dynamicAccent) {
                accent = resolveSystemColor(context,
                        light ? ANDROID_SYSTEM_ACCENT1_600 : ANDROID_SYSTEM_ACCENT1_200,
                        accent);
            }
        }
        return new int[] {bg, surface, text, accent, subtle};
    }

    public static int[] paletteForSelected(Context context) {
        return paletteFor(context, findTheme(context, selectedThemeId(context)));
    }

    public static int resolveSystemColor(Context context, int resId, int fallback) {
        if (Build.VERSION.SDK_INT < 31) return fallback;
        try {
            return context.getResources().getColor(resId);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static int blend(int foreground, int background, float alpha) {
        float clamped = Math.max(0f, Math.min(1f, alpha));
        int inverse = Math.round((1f - clamped) * 255f);
        int fgA = (foreground >>> 24) & 0xFF;
        int r = Math.round(((foreground >> 16) & 0xFF) * clamped + ((background >> 16) & 0xFF) * (1f - clamped));
        int g = Math.round(((foreground >> 8) & 0xFF) * clamped + ((background >> 8) & 0xFF) * (1f - clamped));
        int b = Math.round((foreground & 0xFF) * clamped + (background & 0xFF) * (1f - clamped));
        int a = Math.max(inverse, Math.round(fgA * clamped + ((background >>> 24) & 0xFF) * (1f - clamped)));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }
}
