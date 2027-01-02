package dev.appforge.settings;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.SystemClock;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.regex.Pattern;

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
    private static final Map<View, Integer> UI_PASS_IDLE =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, Integer> UI_PASS_STREAK =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, Boolean> UI_PASS_CHANGED_LAST =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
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
    private static final Map<View, android.graphics.ColorFilter> UI_DARK_ICON_FILTER_OBJ =
            Collections.synchronizedMap(new WeakHashMap<View,
                    android.graphics.ColorFilter>());
    private static final Map<View, Drawable> UI_DARK_ICON_DRAWABLE =
            Collections.synchronizedMap(new WeakHashMap<View, Drawable>());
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
    private static volatile int ACTIVE_SURFACE = 0xFFF5F5F5;
    private static volatile int ACTIVE_ELEVATED_SURFACE = 0xFFF5F5F5;
    private static volatile int ACTIVE_BORDER = 0xFFD0D0D0;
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
    private static final Map<View, Integer> UI_OUTLINE_LAST =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, Float> UI_DOWNLOAD_STOCK_ALPHA =
            Collections.synchronizedMap(new WeakHashMap<View, Float>());
    private static final Map<View, Drawable> UI_NEUTRALIZED_IMAGE_DRAWABLE =
            Collections.synchronizedMap(new WeakHashMap<View, Drawable>());
    private static final Map<View, Integer> UI_NEUTRALIZED_IMAGE_FILTER =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<Drawable, Integer> UI_WHITE_PLACEHOLDER_FILTER =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Integer>());
    private static final Map<Drawable, Boolean> UI_WHITE_SQUARE_CACHE =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Boolean>());
    private static final Map<Drawable, Boolean> UI_OPAQUE_PLATE_CACHE =
            Collections.synchronizedMap(new WeakHashMap<Drawable, Boolean>());
    private static final Map<Object, double[]> UI_DRAWABLE_STATS_CACHE =
            Collections.synchronizedMap(new WeakHashMap<Object, double[]>());
    private static final Map<View, String> UI_DOTS_SIGNATURE =
            Collections.synchronizedMap(new WeakHashMap<View, String>());
    private static final Map<View, String> UI_DOTS_DONE =
            Collections.synchronizedMap(new WeakHashMap<View, String>());
    private static final Map<View, Integer> UI_CARD_STYLE_CACHE =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, Drawable> UI_AVATAR_PLACEHOLDER_DRAWABLE =
            Collections.synchronizedMap(new WeakHashMap<View, Drawable>());
    private static final Map<View, Integer> UI_AVATAR_PLACEHOLDER_COLOR =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, Boolean> UI_AVATAR_PARENT_SCANNED =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<View, Integer> UI_NULL_IMAGE_RETRY =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static final Map<View, String> UI_PLACEHOLDER_GLYPH =
            Collections.synchronizedMap(new WeakHashMap<View, String>());
    private static final Map<View, String> UI_ROW_GLYPH_TYPE =
            Collections.synchronizedMap(new WeakHashMap<View, String>());
    private static final Map<View, String> UI_ROW_GLYPH_SIG =
            Collections.synchronizedMap(new WeakHashMap<View, String>());
    private static final Map<View, Long> UI_ROW_GLYPH_ATTEMPT =
            Collections.synchronizedMap(new WeakHashMap<View, Long>());
    private static final Map<View, Long> UI_ROW_GLYPH_FIRST =
            Collections.synchronizedMap(new WeakHashMap<View, Long>());
    private static volatile WeakReference<View> DOWNLOAD_OVERLAY_REF;
    private static volatile WeakReference<View> DOWNLOAD_OVERLAY_PARENT_REF;
    private static volatile String DOWNLOAD_OVERLAY_SIGNATURE = "";
    private static volatile boolean DOWNLOAD_STOCK_SEEN = false;
    private static volatile boolean CURRENT_DESCRIPTION_UI = false;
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
                    // Dark themes: neutral Luhe/uhe fills are surface plates,
                    // placeholders or chip backgrounds rather than foreground
                    // glyphs. Keep them dark so icon plates never turn into
                    // solid white squares over light icons.
                    mappedName = "yt_black2";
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
                            UI_PASS_IDLE.put(decor, Integer.valueOf(0));
                            maybeApplyUiTweaks(activity, decor, colors);
                        }
                    });
            decor.getViewTreeObserver().addOnScrollChangedListener(
                    new ViewTreeObserver.OnScrollChangedListener() {
                        @Override
                        public void onScrollChanged() {
                            UI_PASS_IDLE.put(decor, Integer.valueOf(0));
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
    private static boolean isStandaloneHeartText(String plain) {
        if (plain == null) return false;
        String s = plain.trim();
        if (s.length() == 0 || s.length() > 4) return false;
        boolean hasHeart = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\u2764' || c == '\u2665' || c == '\u2661'
                    || c == '\uFE0F' || c == '\u200D' || c == ' ') {
                if (c != '\uFE0F' && c != '\u200D' && c != ' ') {
                    hasHeart = true;
                }
                continue;
            }
            return false;
        }
        return hasHeart;
    }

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
            if (ACTIVE_DARK_CUSTOM && isStandaloneHeartText(plain)) {
                forceTextDrawableColor(drawable, textObj, ACTIVE_ACCENT);
                return;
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
            Drawable neutralized = UI_NEUTRALIZED_IMAGE_DRAWABLE.get(image);
            if (neutralized != null) {
                int nw = image.getWidth();
                int nh = image.getHeight();
                boolean iconPlate = !isAvatarLikeImage(image)
                        && nw >= 32 && nh >= 32 && nw <= 160 && nh <= 160
                        && neutralized == image.getDrawable()
                        && (isFailedIconDrawable(neutralized)
                        || isOpaquePlateDrawable(neutralized));
                if (iconPlate) {
                    UI_NEUTRALIZED_IMAGE_DRAWABLE.remove(image);
                    UI_NEUTRALIZED_IMAGE_FILTER.remove(image);
                    image.clearColorFilter();
                } else if (neutralized == image.getDrawable()) {
                    Integer color = UI_NEUTRALIZED_IMAGE_FILTER.get(image);
                    if (color != null) {
                        try {
                            image.setColorFilter(color.intValue(),
                                    PorterDuff.Mode.SRC_IN);
                        } catch (Throwable ignored) {
                        }
                    }
                    return;
                } else {
                    UI_NEUTRALIZED_IMAGE_DRAWABLE.remove(image);
                    UI_NEUTRALIZED_IMAGE_FILTER.remove(image);
                }
            }
            boolean hasImageTint = image.getImageTintList() != null;
            android.content.res.ColorStateList tint = image.getImageTintList();
            if (tint != null) {
                android.content.res.ColorStateList mapped = remapDarkColorStateList(tint);
                if (mapped != null && mapped != tint) {
                    image.setImageTintList(mapped);
                }
            }
            Drawable drawable = image.getDrawable();
            if (drawable instanceof SimpleGlyphDrawable) {
                if (image.getImageAlpha() != 255) image.setImageAlpha(255);
                if (image.getAlpha() != 1f) image.setAlpha(1f);
                return;
            }
            int iw = image.getWidth();
            int ih = image.getHeight();
            boolean avatarImage = isAvatarLikeImage(image);
            if (!avatarImage && iw >= 32 && ih >= 32
                    && iw <= 160 && ih <= 160) {
                boolean failedDrawable = drawable != null
                        && (isFailedIconDrawable(drawable)
                        || isOpaquePlateDrawable(drawable));
                boolean nullDrawable = drawable == null;
                boolean hasBg = nullDrawable && image.getBackground() != null;
                String nullType = null;
                if (nullDrawable && !hasBg) {
                    nullType = getImageGlyphType(image);
                }
                if (failedDrawable || hasBg || nullType != null) {
                    if (shouldSkipGlyphLabels(getRowLabels(image))) {
                        if (failedDrawable) return;
                    } else {
                        String glyphType = nullType != null ? nullType
                                : getImageGlyphType(image);
                        if (glyphType == null) {
                            if (failedDrawable) return;
                        } else {
                            if (UI_DARK_ICON_FILTER.remove(image) != null) {
                                UI_DARK_ICON_FILTER_OBJ.remove(image);
                                image.clearColorFilter();
                            }
                            try {
                                if (image.getBackground() != null) {
                                    image.setBackgroundColor(0x00000000);
                                }
                            } catch (Throwable ignored) {
                            }
                            if (installPlaceholderGlyph(image, glyphType)) {
                                return;
                            }
                            if (failedDrawable) return;
                        }
                    }
                }
            }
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
                    int w = image.getWidth();
                    int h = image.getHeight();
                    if (!isAvatarLikeImage(image) && w > 0 && h > 0
                            && w <= 144 && h <= 144) {
                        android.content.res.ColorStateList currentTint =
                                image.getImageTintList();
                        int effective = currentTint != null
                                ? currentTint.getDefaultColor() : tintColor;
                        int alpha = (effective >>> 24) & 0xFF;
                        int r = (effective >>> 16) & 0xFF;
                        int g = (effective >>> 8) & 0xFF;
                        int b = effective & 0xFF;
                        int chroma = Math.max(r, Math.max(g, b))
                                - Math.min(r, Math.min(g, b));
                        int luma = (r * 299 + g * 587 + b * 114) / 1000;
                        if (alpha < 160 || (chroma <= 24 && luma < 90)) {
                            image.setImageTintList(
                                    android.content.res.ColorStateList
                                            .valueOf(ACTIVE_TEXT));
                            tintAlreadyReadable = true;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            if (isDarkIconTarget(image)
                    || (!isAvatarLikeImage(image) && isMenuRowIcon(image))) {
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
            if (!avatarImage && containsHeartLabel(image)) {
                desired = ACTIVE_ACCENT;
            }
            if (desired != 0) {
                Integer previous = UI_DARK_ICON_FILTER.get(image);
                Drawable filteredDrawable =
                        UI_DARK_ICON_DRAWABLE.get(image);
                boolean missing = drawable != null
                        ? filteredDrawable != drawable
                        : image.getColorFilter() == null;
                if (previous == null || previous.intValue() != desired
                        || missing) {
                    if (image.getImageAlpha() != 255) image.setImageAlpha(255);
                    if (image.getAlpha() != 1f) image.setAlpha(1f);
                    if (drawable != null) {
                        drawable.setColorFilter(desired,
                                PorterDuff.Mode.SRC_IN);
                        drawable.invalidateSelf();
                        UI_DARK_ICON_DRAWABLE.put(image, drawable);
                    }
                    image.setColorFilter(desired, PorterDuff.Mode.SRC_IN);
                    UI_DARK_ICON_FILTER.put(image, Integer.valueOf(desired));
                    UI_DARK_ICON_FILTER_OBJ.put(image, image.getColorFilter());
                }
            } else if (UI_DARK_ICON_FILTER.remove(image) != null) {
                UI_DARK_ICON_FILTER_OBJ.remove(image);
                Drawable filtered = UI_DARK_ICON_DRAWABLE.remove(image);
                if (filtered != null) {
                    filtered.clearColorFilter();
                    filtered.invalidateSelf();
                }
                image.clearColorFilter();
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isMenuRowIcon(ImageView image) {
        try {
            if (image == null || isAvatarLikeImage(image)) return false;
            int w = image.getWidth();
            int h = image.getHeight();
            if (w < 24 || h < 24 || w > 160 || h > 160) return false;
            Drawable drawable = image.getDrawable();
            if (drawable == null
                    || drawable instanceof android.graphics.drawable.BitmapDrawable) {
                return false;
            }
            float density = 3f;
            if (image.getResources() != null) {
                density = image.getResources().getDisplayMetrics().density;
            }
            View current = image;
            for (int depth = 0; depth < 4; depth++) {
                if (!(current.getParent() instanceof View)) break;
                View parent = (View) current.getParent();
                CharSequence pd = parent.getContentDescription();
                if (pd != null) {
                    String lower = pd.toString().trim()
                            .toLowerCase(java.util.Locale.ROOT);
                    if (lower.length() > 0 && lower.length() <= 40
                            && lower.indexOf('\n') < 0) {
                        if (lower.startsWith("@")
                                || lower.startsWith("go to channel")) {
                            return false;
                        }
                        int pw = parent.getWidth();
                        int ph = parent.getHeight();
                        if (pw >= w && ph > 0
                                && ph <= (int) (96f * density)) {
                            return true;
                        }
                    }
                }
                current = parent;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void addRowLabel(List<String> out,
                                    java.util.Set<String> seen,
                                    CharSequence value) {
        if (value == null || out == null || seen == null) return;
        String text = value.toString().trim();
        if (text.length() == 0 || text.length() > 90) return;
        if (text.indexOf('\n') >= 0) return;
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        if (seen.add(lower)) out.add(lower);
    }

    private static void collectHostTexts(View host, List<String> out,
                                         java.util.Set<String> seen) {
        try {
            if (!(host instanceof ViewGroup)) return;
            List<Object> mounts = componentHostMountItems((ViewGroup) host);
            for (int i = 0; i < mounts.size() && i < 24; i++) {
                Object mount = mounts.get(i);
                if (mount == null) continue;
                Object direct = findMountedDrawable(mount);
                Object[] candidates = new Object[] { direct, mount };
                for (int c = 0; c < candidates.length; c++) {
                    Object obj = candidates[c];
                    if (obj == null) continue;
                    Object f = getFieldObject(obj, "f");
                    if (f instanceof CharSequence) {
                        addRowLabel(out, seen, (CharSequence) f);
                    }
                    Object text = getFieldObject(obj, "text");
                    if (text instanceof CharSequence) {
                        addRowLabel(out, seen, (CharSequence) text);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isRowScrollContainer(View view) {
        if (view == null) return false;
        String name = view.getClass().getName();
        return name.contains("RecyclerView") || name.contains("ScrollView")
                || name.contains("ListView");
    }

    private static void collectScopedRowTexts(View root, View icon,
                                              List<String> out,
                                              java.util.Set<String> seen,
                                              int depth) {
        if (root == null || depth > 3) return;
        if (root != icon && root instanceof TextView) {
            addRowLabel(out, seen, getTextOrHint((TextView) root));
            return;
        }
        if (!(root instanceof ViewGroup)) return;
        collectHostTexts(root, out, seen);
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null || child == icon) continue;
            if (depth > 0 && child.isClickable()) continue;
            if (isRowScrollContainer(child)) continue;
            collectScopedRowTexts(child, icon, out, seen, depth + 1);
        }
    }

    private static List<String> getRowLabels(ImageView image) {
        List<String> labels = new ArrayList<String>();
        java.util.Set<String> seen = new java.util.LinkedHashSet<String>();
        try {
            if (image == null) return labels;
            addRowLabel(labels, seen, image.getContentDescription());
            View current = image;
            View row = null;
            for (int depth = 0; depth < 6; depth++) {
                if (!(current.getParent() instanceof View)) break;
                current = (View) current.getParent();
                if (isRowScrollContainer(current)) break;
                CharSequence cd = current.getContentDescription();
                boolean hasDesc = cd != null
                        && cd.toString().trim().length() > 0;
                if (hasDesc || current.isClickable()) {
                    row = current;
                    if (hasDesc) addRowLabel(labels, seen, cd);
                    collectScopedRowTexts(row, image, labels, seen, 0);
                    break;
                }
            }
            if (row == null) {
                View cur = image;
                for (int depth = 0; depth < 3; depth++) {
                    if (!(cur.getParent() instanceof View)) break;
                    cur = (View) cur.getParent();
                    if (isRowScrollContainer(cur)) break;
                    collectScopedRowTexts(cur, image, labels, seen, 1);
                    if (!labels.isEmpty()) break;
                }
            }
        } catch (Throwable ignored) {
        }
        return labels;
    }

    private static String getRowTextFromHost(View host) {
        List<String> out = new ArrayList<String>();
        collectHostTexts(host, out, new java.util.LinkedHashSet<String>());
        return out.isEmpty() ? "" : out.get(0);
    }

    private static String getRowLabel(ImageView image) {
        List<String> labels = getRowLabels(image);
        return labels.isEmpty() ? "" : labels.get(0);
    }

    private static boolean containsHeartLabel(ImageView image) {
        try {
            View current = image;
            for (int depth = 0; depth < 5 && current != null; depth++) {
                CharSequence cd = current.getContentDescription();
                if (cd != null && cd.toString()
                        .toLowerCase(java.util.Locale.ROOT).contains("heart")) {
                    return true;
                }
                if (!(current.getParent() instanceof View)) break;
                current = (View) current.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean shouldSkipGlyphLabels(List<String> labels) {
        if (labels == null) return false;
        for (int i = 0; i < labels.size(); i++) {
            String l = labels.get(i);
            if (l == null) continue;
            if (l.startsWith("drag handle") || l.equals("drag handle")) {
                return true;
            }
            if (l.contains("explore menu") || l.equals("filters")
                    || l.equals("filter")) {
                return true;
            }
            if (l.matches("^\\d{1,2}:\\d{2}(:\\d{2})?$")) return true;
        }
        return false;
    }

    private static String glyphTypeForLabel(String label) {
        String l = label == null ? ""
                : label.toLowerCase(java.util.Locale.ROOT).trim();
        if (l.length() == 0) return null;
        if (l.contains("report") || l.contains("flag")) return "report";
        if (l.contains("save") || l.contains("watch later")) return "save";
        if (l.contains("not interested") || l.contains("block")) return "block";
        if (l.contains("dislike")) return "dislike";
        if (l.contains("heart")) return "heart";
        if (l.contains("like") && !l.contains("unlike")) return "like";
        if (l.contains("expand") || l.contains("collapse")
                || l.contains("replies")) {
            return "expand";
        }
        if (l.contains("reply")) return "reply";
        if (l.contains("comment")) return "comment";
        if (l.startsWith("#") || l.contains("hashtag")) return "hashtag";
        if (l.contains("video")) return "videos";
        if (l.contains("about") || l.contains("info")) return "about";
        if (l.contains("channel") || l.contains("account")
                || l.contains("person")) {
            return "channel";
        }
        if (l.contains("date")) return "date";
        if (l.contains("view")) return "views";
        if (l.contains("caption") || l.contains("subtitle")
                || l.equals("cc")) {
            return "captions";
        }
        if (l.contains("stable volume")) return "volume";
        if (l.contains("watch in vr") || l.equals("vr")
                || l.contains("virtual reality")) {
            return "vr";
        }
        if (l.contains("ambient")) return "ambient";
        if (l.contains("volume")) return "volume";
        if (l.contains("audio") || l.contains("track")) return "audio";
        if (l.contains("quality")) return "quality";
        if (l.contains("speed") || l.contains("playback")) return "speed";
        if (l.contains("night") || l.contains("dark") || l.contains("theme")) {
            return "night";
        }
        if (l.contains("timer") || l.contains("sleep")) return "timer";
        if (l.contains("stat") || l.contains("nerd")) return "stats";
        if (l.contains("zoom") || l.contains("fill")) return "zoom";
        if (l.contains("setting") || l.contains("gear")) return "settings";
        if (l.contains("pin")) return "pin";
        if (l.contains("share")) return "share";
        if (l.contains("download")) return "download";
        if (l.contains("copy link") || l.equals("copy")
                || l.contains("link") || l.contains("website")
                || l.contains("http") || l.contains("www")) {
            return "link";
        }
        if (l.contains("loop") || l.contains("repeat")) return "loop";
        if (l.contains("play") || l.contains("autoplay")) return "play";
        if (l.contains("bell") || l.contains("notification")) return "bell";
        if (l.contains("search")) return "search";
        if (l.equals("back") || l.contains("navigate up")
                || l.contains("close") || l.contains("dismiss")
                || l.contains("collapse") || l.contains("minimize")) {
            return "back";
        }
        if (l.contains("more") || l.contains("menu")) return "more";
        if (l.matches("[0-9][0-9.,:kmb+\\- ]*")) return "stats";
        return null;
    }

    private static Object drawableStatsKey(Drawable drawable) {
        return drawable;
    }

    private static double[] getCachedDrawableStats(Drawable drawable) {
        if (drawable == null) return null;
        try {
            Object key = drawableStatsKey(drawable);
            double[] cached = UI_DRAWABLE_STATS_CACHE.get(key);
            if (cached != null) return cached;
            double[] stats = renderDrawableStats(drawable, null);
            if (stats != null) {
                UI_DRAWABLE_STATS_CACHE.put(key, stats);
            }
            return stats;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isFailedIconDrawable(Drawable drawable) {
        if (drawable == null) return false;
        try {
            double[] stats = getCachedDrawableStats(drawable);
            if (stats == null) return false;
            if (stats[3] <= 0) return true;
            return stats[0] >= 0.90 && stats[3] >= 50
                    && (stats[2] <= 80 || stats[1] >= 0.55);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String getImageGlyphType(ImageView image) {
        try {
            if (image == null) return null;
            int w = image.getWidth();
            int h = image.getHeight();
            if (w < 32 || h < 32 || w > 160 || h > 160) return null;
            List<String> labels = getRowLabels(image);
            if (shouldSkipGlyphLabels(labels)) {
                UI_ROW_GLYPH_SIG.put(image, "SKIP");
                UI_ROW_GLYPH_TYPE.put(image, "SKIP");
                return null;
            }
            StringBuilder sigBuilder = new StringBuilder();
            for (int i = 0; i < labels.size(); i++) {
                if (i > 0) sigBuilder.append('\n');
                sigBuilder.append(labels.get(i));
            }
            String sig = sigBuilder.toString();
            String cachedSig = UI_ROW_GLYPH_SIG.get(image);
            String cached = UI_ROW_GLYPH_TYPE.get(image);
            if (cachedSig != null && !cachedSig.equals(sig)) {
                UI_ROW_GLYPH_TYPE.remove(image);
                cached = null;
            }
            UI_ROW_GLYPH_SIG.put(image, sig);
            if ("SKIP".equals(cached)) return null;
            if (cached != null && !cached.isEmpty()) return cached;
            if (labels.isEmpty()) return null;
            String fallback = null;
            for (int i = 0; i < labels.size(); i++) {
                String type = glyphTypeForLabel(labels.get(i));
                if (type == null) continue;
                if (fallback == null) fallback = type;
                if (!"generic".equals(type)) {
                    UI_ROW_GLYPH_TYPE.put(image, type);
                    return type;
                }
            }
            if (fallback == null) return null;
            UI_ROW_GLYPH_TYPE.put(image, fallback);
            return fallback;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean installPlaceholderGlyph(ImageView image,
                                                   String type) {
        try {
            if (type == null) {
                String label = getRowLabel(image);
                type = glyphTypeForLabel(label);
            }
            if (type == null) type = "generic";
            int color = "heart".equals(type) ? ACTIVE_ACCENT : ACTIVE_TEXT;
            String signature = type + "|" + Integer.toHexString(color);
            if (signature.equals(UI_PLACEHOLDER_GLYPH.get(image))
                    && image.getDrawable() instanceof SimpleGlyphDrawable) {
                if (image.getImageAlpha() != 255) image.setImageAlpha(255);
                return true;
            }
            image.setColorFilter(null);
            image.setImageAlpha(255);
            try {
                if (image.getBackground() != null) {
                    image.setBackgroundColor(0x00000000);
                }
            } catch (Throwable ignored) {
            }
            image.setImageDrawable(new SimpleGlyphDrawable(type, color));
            UI_PLACEHOLDER_GLYPH.put(image, signature);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static final class SimpleGlyphDrawable extends Drawable {
        private final String type;
        private final int color;
        private final android.graphics.Paint paint =
                new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();

        SimpleGlyphDrawable(String type, int color) {
            this.type = type;
            this.color = color;
            paint.setColor(color);
        }

        String getType() {
            return type;
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            android.graphics.Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            if (w <= 0 || h <= 0) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float u = Math.min(w, h) * 0.90f;
            float left = cx - u / 2f;
            float top = cy - u / 2f;
            float right = cx + u / 2f;
            float bottom = cy + u / 2f;
            path.reset();
            paint.setColor(color);
            paint.setAlpha(255);
            paint.setStyle(android.graphics.Paint.Style.FILL);
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            float sw = Math.max(2.8f, u * 0.11f);
            if ("report".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw * 1.15f);
                canvas.drawLine(left + u * 0.20f, top + u * 0.05f,
                        left + u * 0.20f, bottom - u * 0.04f, paint);
                path.moveTo(left + u * 0.20f, top + u * 0.10f);
                path.lineTo(right - u * 0.06f, top + u * 0.22f);
                path.lineTo(left + u * 0.20f, top + u * 0.56f);
                path.close();
                paint.setStyle(android.graphics.Paint.Style.FILL);
                canvas.drawPath(path, paint);
            } else if ("save".equals(type) || "pin".equals(type)) {
                if ("pin".equals(type)) {
                    canvas.save();
                    canvas.rotate(45f, cx, cy);
                }
                path.moveTo(left + u * 0.16f, top + u * 0.06f);
                path.lineTo(right - u * 0.16f, top + u * 0.06f);
                path.lineTo(right - u * 0.16f, bottom - u * 0.04f);
                path.lineTo(cx, bottom - u * 0.28f);
                path.lineTo(left + u * 0.16f, bottom - u * 0.04f);
                path.close();
                canvas.drawPath(path, paint);
                if ("pin".equals(type)) canvas.restore();
            } else if ("block".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawCircle(cx, cy, u * 0.38f, paint);
                canvas.drawLine(cx - u * 0.27f, cy + u * 0.27f,
                        cx + u * 0.27f, cy - u * 0.27f, paint);
            } else if ("share".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                float r = u * 0.10f;
                float x1 = left + u * 0.18f;
                float y1 = cy;
                float x2 = right - u * 0.14f;
                float y2 = top + u * 0.20f;
                float y3 = bottom - u * 0.20f;
                canvas.drawLine(x1, y1, x2, y2, paint);
                canvas.drawLine(x1, y1, x2, y3, paint);
                paint.setStyle(android.graphics.Paint.Style.FILL);
                canvas.drawCircle(x1, y1, r, paint);
                canvas.drawCircle(x2, y2, r, paint);
                canvas.drawCircle(x2, y3, r, paint);
            } else if ("download".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawLine(cx, top + u * 0.05f, cx, top + u * 0.62f, paint);
                canvas.drawLine(cx - u * 0.25f, top + u * 0.40f,
                        cx, top + u * 0.66f, paint);
                canvas.drawLine(cx + u * 0.25f, top + u * 0.40f,
                        cx, top + u * 0.66f, paint);
                canvas.drawLine(left + u * 0.08f, bottom - u * 0.10f,
                        right - u * 0.08f, bottom - u * 0.10f, paint);
            } else if ("captions".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawRoundRect(new android.graphics.RectF(
                        left + u * 0.04f, top + u * 0.18f,
                        right - u * 0.04f, bottom - u * 0.18f),
                        u * 0.12f, u * 0.12f, paint);
                paint.setStrokeWidth(sw * 0.85f);
                canvas.drawLine(left + u * 0.22f, cy - u * 0.06f,
                        left + u * 0.38f, cy - u * 0.06f, paint);
                canvas.drawLine(left + u * 0.22f, cy + u * 0.08f,
                        left + u * 0.34f, cy + u * 0.08f, paint);
                canvas.drawLine(right - u * 0.38f, cy - u * 0.06f,
                        right - u * 0.22f, cy - u * 0.06f, paint);
                canvas.drawLine(right - u * 0.34f, cy + u * 0.08f,
                        right - u * 0.22f, cy + u * 0.08f, paint);
            } else if ("ambient".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawCircle(cx, cy, u * 0.20f, paint);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * i / 4.0;
                    float r1 = u * 0.31f;
                    float r2 = u * 0.40f;
                    float c = (float) Math.cos(a);
                    float s = (float) Math.sin(a);
                    canvas.drawLine(cx + c * r1, cy + s * r1,
                            cx + c * r2, cy + s * r2, paint);
                }
            } else if ("volume".equals(type) || "audio".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.FILL);
                path.moveTo(left + u * 0.10f, cy - u * 0.14f);
                path.lineTo(left + u * 0.27f, cy - u * 0.14f);
                path.lineTo(left + u * 0.46f, cy - u * 0.34f);
                path.lineTo(left + u * 0.46f, cy + u * 0.34f);
                path.lineTo(left + u * 0.27f, cy + u * 0.14f);
                path.lineTo(left + u * 0.10f, cy + u * 0.14f);
                path.close();
                canvas.drawPath(path, paint);
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawArc(new android.graphics.RectF(
                        cx - u * 0.14f, cy - u * 0.26f,
                        cx + u * 0.34f, cy + u * 0.26f),
                        -55f, 110f, false, paint);
                canvas.drawArc(new android.graphics.RectF(
                        cx - u * 0.04f, cy - u * 0.38f,
                        cx + u * 0.48f, cy + u * 0.38f),
                        -52f, 104f, false, paint);
            } else if ("quality".equals(type) || "settings".equals(type)) {
                if ("settings".equals(type)) {
                    paint.setStyle(android.graphics.Paint.Style.STROKE);
                    paint.setStrokeWidth(sw);
                    canvas.drawCircle(cx, cy, u * 0.24f, paint);
                    canvas.drawCircle(cx, cy, u * 0.42f, paint);
                    for (int i = 0; i < 8; i++) {
                        double a = Math.PI * i / 4.0;
                        float c = (float) Math.cos(a);
                        float s = (float) Math.sin(a);
                        canvas.drawLine(cx + c * u * 0.35f, cy + s * u * 0.35f,
                                cx + c * u * 0.45f, cy + s * u * 0.45f, paint);
                    }
                } else {
                    paint.setStyle(android.graphics.Paint.Style.STROKE);
                    paint.setStrokeWidth(sw * 0.85f);
                    for (int i = 0; i < 3; i++) {
                        float y = top + u * (0.24f + i * 0.26f);
                        canvas.drawLine(left + u * 0.06f, y,
                                right - u * 0.06f, y, paint);
                        float x = left + u * (i == 1 ? 0.64f : 0.34f);
                        paint.setStyle(android.graphics.Paint.Style.FILL);
                        canvas.drawCircle(x, y, sw * 0.8f, paint);
                        paint.setStyle(android.graphics.Paint.Style.STROKE);
                    }
                }
            } else if ("speed".equals(type) || "timer".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawCircle(cx, cy, u * 0.40f, paint);
                canvas.drawLine(cx, cy, cx + u * 0.18f, cy - u * 0.20f, paint);
                if ("timer".equals(type)) {
                    canvas.drawLine(cx, cy - u * 0.48f, cx, cy - u * 0.36f, paint);
                    canvas.drawLine(cx - u * 0.10f, top + u * 0.02f,
                            cx + u * 0.10f, top + u * 0.02f, paint);
                } else {
                    canvas.drawLine(cx, cy, cx - u * 0.16f, cy + u * 0.10f, paint);
                }
            } else if ("night".equals(type)) {
                path.moveTo(cx + u * 0.22f, top + u * 0.10f);
                path.quadTo(left + u * 0.08f, cy,
                        cx + u * 0.14f, bottom - u * 0.08f);
                path.quadTo(cx - u * 0.28f, bottom - u * 0.18f,
                        cx - u * 0.28f, cy - u * 0.12f);
                path.quadTo(cx - u * 0.28f, top + u * 0.24f,
                        cx + u * 0.22f, top + u * 0.10f);
                path.close();
                canvas.drawPath(path, paint);
            } else if ("stats".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.FILL);
                float bw = u * 0.16f;
                canvas.drawRect(left + u * 0.16f, cy + u * 0.02f,
                        left + u * 0.16f + bw, bottom - u * 0.08f, paint);
                canvas.drawRect(cx - bw / 2f, cy - u * 0.20f,
                        cx + bw / 2f, bottom - u * 0.08f, paint);
                canvas.drawRect(right - u * 0.16f - bw, cy - u * 0.36f,
                        right - u * 0.16f, bottom - u * 0.08f, paint);
            } else if ("zoom".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                float a = u * 0.36f;
                float k = u * 0.12f;
                float l = left + u * 0.12f;
                float t = top + u * 0.12f;
                float r = right - u * 0.12f;
                float bt = bottom - u * 0.12f;
                canvas.drawLine(l, t + k, l, t, paint);
                canvas.drawLine(l, t, l + k, t, paint);
                canvas.drawLine(r - k, t, r, t, paint);
                canvas.drawLine(r, t, r, t + k, paint);
                canvas.drawLine(l, bt - k, l, bt, paint);
                canvas.drawLine(l, bt, l + k, bt, paint);
                canvas.drawLine(r - k, bt, r, bt, paint);
                canvas.drawLine(r, bt, r, bt - k, paint);
                canvas.drawCircle(cx, cy, a * 0.35f, paint);
            } else if ("like".equals(type) || "dislike".equals(type)) {
                boolean down = "dislike".equals(type);
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(2.4f, u * 0.092f));
                canvas.save();
                if (down) canvas.rotate(180f, cx, cy);
                canvas.drawRoundRect(new android.graphics.RectF(
                        left + u * 0.06f, cy - u * 0.16f,
                        left + u * 0.29f, cy + u * 0.34f),
                        u * 0.05f, u * 0.05f, paint);
                path.reset();
                path.moveTo(left + u * 0.35f, cy + u * 0.34f);
                path.lineTo(left + u * 0.80f, cy + u * 0.34f);
                path.lineTo(left + u * 0.90f, cy - u * 0.02f);
                path.lineTo(left + u * 0.55f, cy - u * 0.02f);
                path.lineTo(left + u * 0.67f, cy - u * 0.44f);
                path.lineTo(left + u * 0.49f, cy - u * 0.44f);
                path.lineTo(left + u * 0.35f, cy - u * 0.10f);
                path.close();
                canvas.drawPath(path, paint);
                canvas.restore();
            } else if ("expand".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawLine(cx - u * 0.26f, cy - u * 0.10f,
                        cx, cy + u * 0.16f, paint);
                canvas.drawLine(cx, cy + u * 0.16f,
                        cx + u * 0.26f, cy - u * 0.10f, paint);
            } else if ("vr".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawRoundRect(new android.graphics.RectF(
                        left + u * 0.04f, top + u * 0.22f,
                        right - u * 0.04f, bottom - u * 0.22f),
                        u * 0.18f, u * 0.18f, paint);
                canvas.drawCircle(cx - u * 0.20f, cy, u * 0.10f, paint);
                canvas.drawCircle(cx + u * 0.20f, cy, u * 0.10f, paint);
                canvas.drawLine(cx - u * 0.10f, cy + u * 0.18f,
                        cx + u * 0.10f, cy + u * 0.18f, paint);
            } else if ("link".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawRoundRect(new android.graphics.RectF(
                        left + u * 0.04f, cy - u * 0.24f,
                        cx + u * 0.22f, cy + u * 0.10f),
                        u * 0.14f, u * 0.14f, paint);
                canvas.drawRoundRect(new android.graphics.RectF(
                        cx - u * 0.18f, cy - u * 0.08f,
                        right - u * 0.04f, cy + u * 0.26f),
                        u * 0.14f, u * 0.14f, paint);
            } else if ("loop".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                android.graphics.RectF oval = new android.graphics.RectF(
                        left + u * 0.08f, top + u * 0.08f,
                        right - u * 0.08f, bottom - u * 0.08f);
                canvas.drawArc(oval, 40f, 290f, false, paint);
                canvas.drawLine(left + u * 0.10f, top + u * 0.40f,
                        left + u * 0.34f, top + u * 0.14f, paint);
                canvas.drawLine(left + u * 0.10f, top + u * 0.40f,
                        left + u * 0.42f, top + u * 0.44f, paint);
            } else if ("play".equals(type)) {
                path.moveTo(left + u * 0.20f, top + u * 0.10f);
                path.lineTo(right - u * 0.12f, cy);
                path.lineTo(left + u * 0.20f, bottom - u * 0.10f);
                path.close();
                canvas.drawPath(path, paint);
            } else if ("more".equals(type)) {
                float r = Math.max(2.8f, u * 0.085f);
                canvas.drawCircle(cx - u * 0.30f, cy, r, paint);
                canvas.drawCircle(cx, cy, r, paint);
                canvas.drawCircle(cx + u * 0.30f, cy, r, paint);
            } else if ("videos".equals(type) || "views".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawRoundRect(new android.graphics.RectF(
                        left + u * 0.06f, top + u * 0.16f,
                        right - u * 0.06f, bottom - u * 0.16f),
                        u * 0.10f, u * 0.10f, paint);
                paint.setStyle(android.graphics.Paint.Style.FILL);
                path.reset();
                path.moveTo(cx - u * 0.12f, cy - u * 0.16f);
                path.lineTo(cx + u * 0.18f, cy);
                path.lineTo(cx - u * 0.12f, cy + u * 0.16f);
                path.close();
                canvas.drawPath(path, paint);
            } else if ("about".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawCircle(cx, cy, u * 0.40f, paint);
                paint.setStyle(android.graphics.Paint.Style.FILL);
                canvas.drawCircle(cx, cy - u * 0.20f, sw * 0.7f, paint);
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                canvas.drawLine(cx, cy - u * 0.04f, cx, cy + u * 0.24f, paint);
            } else if ("date".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawRoundRect(new android.graphics.RectF(
                        left + u * 0.08f, top + u * 0.18f,
                        right - u * 0.08f, bottom - u * 0.08f),
                        u * 0.10f, u * 0.10f, paint);
                canvas.drawLine(left + u * 0.08f, top + u * 0.36f,
                        right - u * 0.08f, top + u * 0.36f, paint);
                canvas.drawLine(left + u * 0.28f, top + u * 0.08f,
                        left + u * 0.28f, top + u * 0.24f, paint);
                canvas.drawLine(right - u * 0.28f, top + u * 0.08f,
                        right - u * 0.28f, top + u * 0.24f, paint);
            } else if ("reply".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                path.reset();
                path.moveTo(left + u * 0.16f, cy - u * 0.10f);
                path.lineTo(left + u * 0.44f, cy - u * 0.30f);
                path.lineTo(left + u * 0.44f, cy - u * 0.14f);
                path.quadTo(right - u * 0.10f, cy - u * 0.12f,
                        right - u * 0.12f, cy + u * 0.28f);
                path.quadTo(cx + u * 0.22f, cy + u * 0.04f,
                        left + u * 0.44f, cy + u * 0.02f);
                path.lineTo(left + u * 0.44f, cy + u * 0.12f);
                path.close();
                canvas.drawPath(path, paint);
            } else if ("heart".equals(type)) {
                path.reset();
                path.moveTo(cx, bottom - u * 0.08f);
                path.cubicTo(left - u * 0.04f, cy + u * 0.06f,
                        left + u * 0.12f, top + u * 0.12f,
                        cx, cy - u * 0.14f);
                path.cubicTo(right - u * 0.12f, top + u * 0.12f,
                        right + u * 0.04f, cy + u * 0.06f,
                        cx, bottom - u * 0.08f);
                path.close();
                canvas.drawPath(path, paint);
            } else if ("comment".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawRoundRect(new android.graphics.RectF(
                        left + u * 0.08f, top + u * 0.16f,
                        right - u * 0.08f, bottom - u * 0.20f),
                        u * 0.16f, u * 0.16f, paint);
                paint.setStyle(android.graphics.Paint.Style.FILL);
                path.reset();
                path.moveTo(left + u * 0.24f, bottom - u * 0.24f);
                path.lineTo(left + u * 0.18f, bottom - u * 0.04f);
                path.lineTo(left + u * 0.42f, bottom - u * 0.22f);
                path.close();
                canvas.drawPath(path, paint);
            } else if ("hashtag".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawLine(cx - u * 0.16f, top + u * 0.12f,
                        cx - u * 0.24f, bottom - u * 0.12f, paint);
                canvas.drawLine(cx + u * 0.16f, top + u * 0.12f,
                        cx + u * 0.08f, bottom - u * 0.12f, paint);
                canvas.drawLine(left + u * 0.10f, cy - u * 0.10f,
                        right - u * 0.10f, cy - u * 0.10f, paint);
                canvas.drawLine(left + u * 0.10f, cy + u * 0.10f,
                        right - u * 0.10f, cy + u * 0.10f, paint);
            } else if ("channel".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.FILL);
                canvas.drawCircle(cx, top + u * 0.30f, u * 0.17f, paint);
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawArc(new android.graphics.RectF(
                        left + u * 0.12f, cy + u * 0.02f,
                        right - u * 0.12f, bottom + u * 0.26f),
                        190f, 160f, false, paint);
            } else if ("bell".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                path.reset();
                path.moveTo(left + u * 0.22f, cy + u * 0.20f);
                path.lineTo(left + u * 0.24f, cy - u * 0.06f);
                path.quadTo(cx, top + u * 0.02f,
                        right - u * 0.24f, cy - u * 0.06f);
                path.lineTo(right - u * 0.22f, cy + u * 0.20f);
                path.close();
                canvas.drawPath(path, paint);
                canvas.drawLine(left + u * 0.14f, cy + u * 0.20f,
                        right - u * 0.14f, cy + u * 0.20f, paint);
                paint.setStyle(android.graphics.Paint.Style.FILL);
                canvas.drawCircle(cx, bottom - u * 0.08f, sw * 0.8f, paint);
            } else if ("search".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawCircle(cx - u * 0.06f, cy - u * 0.06f,
                        u * 0.24f, paint);
                canvas.drawLine(cx + u * 0.12f, cy + u * 0.12f,
                        right - u * 0.10f, bottom - u * 0.10f, paint);
            } else if ("back".equals(type)) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(sw);
                canvas.drawLine(cx + u * 0.24f, cy, cx - u * 0.24f, cy, paint);
                canvas.drawLine(cx - u * 0.24f, cy, cx - u * 0.04f, cy - u * 0.22f, paint);
                canvas.drawLine(cx - u * 0.24f, cy, cx - u * 0.04f, cy + u * 0.22f, paint);
            } else {
                paint.setStyle(android.graphics.Paint.Style.FILL);
                path.reset();
                path.moveTo(cx, top + u * 0.14f);
                path.lineTo(cx + u * 0.10f, cy - u * 0.10f);
                path.lineTo(right - u * 0.14f, cy);
                path.lineTo(cx + u * 0.10f, cy + u * 0.10f);
                path.lineTo(cx, bottom - u * 0.14f);
                path.lineTo(cx - u * 0.10f, cy + u * 0.10f);
                path.lineTo(left + u * 0.14f, cy);
                path.lineTo(cx - u * 0.10f, cy - u * 0.10f);
                path.close();
                canvas.drawPath(path, paint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(255);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    /** Returns {opaqueFillRatio, nearWhiteRatio, meanLuma, opaquePixelCount}. */
    private static double[] renderDrawableStats(Drawable drawable, int[] state) {
        try {
            if (drawable == null) return null;
            int iw = drawable.getIntrinsicWidth();
            int ih = drawable.getIntrinsicHeight();
            android.graphics.Rect bounds = drawable.getBounds();
            if (iw <= 0 || ih <= 0) {
                iw = bounds.width();
                ih = bounds.height();
            }
            if (iw <= 0 || ih <= 0) return null;
            int bw = Math.max(8, Math.min(32, iw));
            int bh = Math.max(8, Math.min(32, ih));
            if (iw > ih) bh = Math.max(1, (int) Math.round((double) bw * ih / iw));
            if (ih > iw) bw = Math.max(1, (int) Math.round((double) bh * iw / ih));
            bw = Math.max(1, Math.min(40, bw));
            bh = Math.max(1, Math.min(40, bh));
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
            int opaque = 0;
            int white = 0;
            long lumaSum = 0;
            int total = bw * bh;
            for (int y = 0; y < bh; y++) {
                for (int x = 0; x < bw; x++) {
                    int px = bmp.getPixel(x, y);
                    int a = (px >>> 24) & 0xFF;
                    if (a < 128) continue;
                    int r = (px >>> 16) & 0xFF;
                    int g = (px >>> 8) & 0xFF;
                    int b = px & 0xFF;
                    opaque++;
                    lumaSum += (r * 299 + g * 587 + b * 114) / 1000;
                    if (r >= 230 && g >= 230 && b >= 230) white++;
                }
            }
            bmp.recycle();
            double meanLuma = opaque > 0 ? (double) lumaSum / opaque : 0;
            return new double[] {
                    (double) opaque / total,
                    (double) white / total,
                    meanLuma,
                    opaque
            };
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isWhiteSquareDrawable(Drawable drawable) {
        if (drawable == null) return false;
        try {
            double[] stats = getCachedDrawableStats(drawable);
            return stats != null && stats[0] >= 0.72 && stats[1] >= 0.55;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isWhitePlaceholderBlockDrawable(Drawable drawable) {
        if (drawable == null) return false;
        try {
            int iw = drawable.getIntrinsicWidth();
            int ih = drawable.getIntrinsicHeight();
            android.graphics.Rect b = drawable.getBounds();
            if (iw <= 0 || ih <= 0) {
                iw = b.width();
                ih = b.height();
            }
            if (iw <= 0 || ih <= 0) return false;
            float ratio = (float) iw / (float) ih;
            if (ratio < 0.55f || ratio > 1.8f) return false;
            double[] stats = getCachedDrawableStats(drawable);
            return stats != null && stats[0] >= 0.45 && stats[1] >= 0.40;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isOpaquePlateDrawable(Drawable drawable) {
        if (drawable == null) return false;
        try {
            double[] stats = getCachedDrawableStats(drawable);
            return stats != null && stats[0] >= 0.90
                    && stats[3] >= 50
                    && (stats[2] <= 80 || stats[1] >= 0.55);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void neutralizeWhiteAvatarArtifacts(ImageView image,
                                                       int neutralColor) {
        try {
            if (image == null) return;
            int w = image.getWidth();
            int h = image.getHeight();
            if (w <= 0 || h <= 0 || w > 300 || h > 300) return;
            Drawable fg = null;
            if (Build.VERSION.SDK_INT >= 23) {
                fg = image.getForeground();
                if (fg != null && (isWhitePlaceholderBlockDrawable(fg)
                        || isWhiteSquareDrawable(fg))) {
                    Integer oldFg = UI_PLACEHOLDER_FILTERED.get(fg);
                    if (oldFg == null || oldFg.intValue() != neutralColor) {
                        fg.setColorFilter(neutralColor,
                                PorterDuff.Mode.SRC_IN);
                        fg.invalidateSelf();
                        UI_PLACEHOLDER_FILTERED.put(fg,
                                Integer.valueOf(neutralColor));
                    }
                }
            }
            Drawable bg = image.getBackground();
            boolean bgWhite = bg != null
                    && (isWhitePlaceholderBlockDrawable(bg)
                    || isWhiteSquareDrawable(bg)
                    || containsDarkLightPlaceholder(bg, 0));
            if (bgWhite) {
                try {
                    if (image.getBackgroundTintList() != null) {
                        image.setBackgroundTintList(null);
                    }
                } catch (Throwable ignored) {
                }
                image.setBackgroundColor(0x00000000);
                UI_PLACEHOLDER_FILTERED.remove(bg);
            }
            Drawable fgImage = image.getDrawable();
            if (UI_AVATAR_PLACEHOLDER_DRAWABLE.remove(image) != null) {
                image.clearColorFilter();
                UI_AVATAR_PLACEHOLDER_COLOR.remove(image);
            }
            boolean needParentScan = fgImage == null;
            if (fgImage != null && !(fgImage instanceof SimpleGlyphDrawable)) {
                boolean filterable = isFilterablePlaceholderDrawable(fgImage);
                boolean rawLight = (filterable
                        && isLightPlaceholderDrawableRaw(fgImage))
                        || isWhiteSquareDrawableRaw(fgImage);
                Integer filteredColor = UI_AVATAR_FILTERED.get(fgImage);
                if (filteredColor != null) {
                    if (!rawLight) {
                        fgImage.clearColorFilter();
                        fgImage.invalidateSelf();
                        UI_AVATAR_FILTERED.remove(fgImage);
                    } else if (filteredColor.intValue() != neutralColor) {
                        fgImage.setColorFilter(neutralColor,
                                PorterDuff.Mode.SRC_IN);
                        fgImage.invalidateSelf();
                        UI_AVATAR_FILTERED.put(fgImage,
                                Integer.valueOf(neutralColor));
                    }
                } else if (rawLight) {
                    fgImage.setColorFilter(neutralColor,
                            PorterDuff.Mode.SRC_IN);
                    fgImage.invalidateSelf();
                    UI_AVATAR_FILTERED.put(fgImage,
                            Integer.valueOf(neutralColor));
                }
                if (rawLight || (filterable
                        && isWhitePlaceholderBlockDrawable(fgImage))) {
                    needParentScan = true;
                }
            }
            if (!needParentScan) return;
            if (UI_AVATAR_PARENT_SCANNED.get(image) != null) return;
            boolean sawParentDrawable = false;
            View current = image;
            for (int depth = 0; depth < 4; depth++) {
                if (!(current.getParent() instanceof View)) break;
                current = (View) current.getParent();
                Drawable parentBg = current.getBackground();
                if (parentBg != null
                        && (isFilterablePlaceholderDrawable(parentBg)
                        || isWhiteSquareDrawable(parentBg)
                        || UI_PLACEHOLDER_FILTERED.containsKey(parentBg))) {
                    sawParentDrawable = true;
                    refreshPlaceholderFilter(parentBg, neutralColor);
                }
                if (current instanceof ViewGroup) {
                    ViewGroup vg = (ViewGroup) current;
                    List<Object> mounts = componentHostMountItems(vg);
                    for (int i = 0; i < mounts.size() && i < 24; i++) {
                        Object mount = mounts.get(i);
                        if (mount == null) continue;
                        List<Drawable> ds = collectDirectDrawables(mount);
                        for (int j = 0; j < ds.size(); j++) {
                            Drawable dd = ds.get(j);
                            if (dd == fgImage) continue;
                            if (isFilterablePlaceholderDrawable(dd)
                                    || isWhiteSquareDrawableRaw(dd)
                                    || UI_PLACEHOLDER_FILTERED.containsKey(dd)) {
                                sawParentDrawable = true;
                                refreshPlaceholderFilter(dd, neutralColor);
                            }
                        }
                    }
                }
            }
            if (sawParentDrawable) {
                UI_AVATAR_PARENT_SCANNED.put(image, Boolean.TRUE);
            }
        } catch (Throwable ignored) {
        }
    }

    private static double[] renderDrawableStatsRaw(Drawable drawable) {
        if (drawable == null) return null;
        return getCachedDrawableStats(drawable);
    }

    private static boolean isLightPlaceholderDrawableRaw(Drawable d) {
        if (d == null || d instanceof SimpleGlyphDrawable) return false;
        double[] st = renderDrawableStatsRaw(d);
        return st != null && st[3] > 0 && st[0] >= 0.45
                && st[1] >= 0.30 && st[2] >= 175;
    }

    private static boolean isWhiteSquareDrawableRaw(Drawable d) {
        if (d == null || d instanceof SimpleGlyphDrawable) return false;
        double[] st = renderDrawableStatsRaw(d);
        return st != null && st[0] >= 0.72 && st[1] >= 0.55;
    }

    private static boolean isWhitePlaceholderBlockDrawableRaw(Drawable d) {
        if (d == null || d instanceof SimpleGlyphDrawable) return false;
        try {
            int iw = d.getIntrinsicWidth();
            int ih = d.getIntrinsicHeight();
            android.graphics.Rect b = d.getBounds();
            if (iw <= 0 || ih <= 0) {
                iw = b.width();
                ih = b.height();
            }
            if (iw <= 0 || ih <= 0) return false;
            float ratio = (float) iw / (float) ih;
            if (ratio < 0.55f || ratio > 1.8f) return false;
            double[] st = renderDrawableStatsRaw(d);
            return st != null && st[0] >= 0.45 && st[1] >= 0.40;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isFilterablePlaceholderDrawable(Drawable d) {
        if (d == null || d instanceof SimpleGlyphDrawable) return false;
        if (d instanceof android.graphics.drawable.BitmapDrawable) return false;
        String n = d.getClass().getSimpleName();
        if ("udr".equals(n) || "arqu".equals(n)) return false;
        if (d instanceof android.graphics.drawable.VectorDrawable) return true;
        if (d instanceof android.graphics.drawable.ColorDrawable
                || d instanceof GradientDrawable
                || d instanceof android.graphics.drawable.ShapeDrawable
                || d instanceof android.graphics.drawable.StateListDrawable
                || d instanceof android.graphics.drawable.LayerDrawable
                || d instanceof android.graphics.drawable.InsetDrawable
                || d instanceof android.graphics.drawable.DrawableWrapper) {
            return true;
        }
        String low = n.toLowerCase(java.util.Locale.ROOT);
        return "twa".equals(low) || low.contains("elements")
                || low.contains("placeholder") || low.contains("avatar");
    }

    private static List<Drawable> collectDirectDrawables(Object mount) {
        List<Drawable> out = new ArrayList<Drawable>();
        if (mount == null) return out;
        try {
            if (mount instanceof Drawable && !out.contains(mount)) {
                out.add((Drawable) mount);
            }
            Class<?> cls = mount.getClass();
            while (cls != null && cls != Object.class) {
                Field[] fields = cls.getDeclaredFields();
                for (int i = 0; i < fields.length && i < 32; i++) {
                    Field field = fields[i];
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    if (!Drawable.class.isAssignableFrom(field.getType())) {
                        continue;
                    }
                    try {
                        field.setAccessible(true);
                        Object value = field.get(mount);
                        if (value instanceof Drawable
                                && !out.contains(value)) {
                            out.add((Drawable) value);
                        }
                    } catch (Throwable ignored) {
                    }
                }
                cls = cls.getSuperclass();
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static void refreshPlaceholderFilter(Drawable d, int neutralColor) {
        if (d == null) return;
        try {
            boolean rawWhite = isWhitePlaceholderBlockDrawableRaw(d)
                    || isLightPlaceholderDrawableRaw(d)
                    || isWhiteSquareDrawableRaw(d);
            Integer old = UI_PLACEHOLDER_FILTERED.get(d);
            if (rawWhite && (isFilterablePlaceholderDrawable(d)
                    || isWhiteSquareDrawableRaw(d))) {
                if (old == null || old.intValue() != neutralColor) {
                    d.setColorFilter(neutralColor, PorterDuff.Mode.SRC_IN);
                    d.invalidateSelf();
                    UI_PLACEHOLDER_FILTERED.put(d,
                            Integer.valueOf(neutralColor));
                }
            } else if (old != null) {
                d.clearColorFilter();
                d.invalidateSelf();
                UI_PLACEHOLDER_FILTERED.remove(d);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Drawable findWhitePlaceholderDrawable(Object mount) {
        if (mount == null) return null;
        try {
            if (mount instanceof Drawable) {
                Drawable d = (Drawable) mount;
                if (isWhitePlaceholderBlockDrawable(d)) return d;
            }
            Class<?> cls = mount.getClass();
            while (cls != null && cls != Object.class) {
                Field[] fields = cls.getDeclaredFields();
                for (int i = 0; i < fields.length && i < 32; i++) {
                    Field field = fields[i];
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    if (!Drawable.class.isAssignableFrom(field.getType())) {
                        continue;
                    }
                    try {
                        field.setAccessible(true);
                        Object value = field.get(mount);
                        if (value instanceof Drawable
                                && isWhitePlaceholderBlockDrawable(
                                (Drawable) value)) {
                            return (Drawable) value;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                cls = cls.getSuperclass();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void neutralizeWhiteSquareDrawable(ImageView image,
                                                      int neutralColor) {
        try {
            if (image == null) return;
            Drawable drawable = image.getDrawable();
            if (drawable == null) return;
            int w = image.getWidth();
            int h = image.getHeight();
            if (w < 16 || h < 16 || w > 280 || h > 280) return;
            if (Math.abs(w - h) > Math.max(w, h) * 0.45f) return;
            if (isWhiteSquareDrawable(drawable)) {
                Integer previous = UI_NEUTRALIZED_IMAGE_FILTER.get(image);
                if (previous == null || previous.intValue() != neutralColor
                        || UI_NEUTRALIZED_IMAGE_DRAWABLE.get(image) != drawable) {
                    image.setColorFilter(neutralColor, PorterDuff.Mode.SRC_IN);
                    UI_NEUTRALIZED_IMAGE_DRAWABLE.put(image, drawable);
                    UI_NEUTRALIZED_IMAGE_FILTER.put(image, Integer.valueOf(neutralColor));
                }
            } else if (UI_NEUTRALIZED_IMAGE_DRAWABLE.get(image) == drawable) {
                UI_NEUTRALIZED_IMAGE_DRAWABLE.remove(image);
                UI_NEUTRALIZED_IMAGE_FILTER.remove(image);
                try {
                    image.clearColorFilter();
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isLightPlaceholderDrawable(Drawable drawable) {
        if (drawable == null
                || drawable instanceof SimpleGlyphDrawable) return false;
        try {
            double[] stats = getCachedDrawableStats(drawable);
            return stats != null && stats[3] > 0
                    && stats[0] >= 0.55 && stats[1] >= 0.55
                    && stats[2] >= 175;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean looksLikeLightAvatarPlaceholder(ImageView image) {
        try {
            if (image == null) return false;
            CharSequence own = image.getContentDescription();
            if (own != null && own.toString().trim().length() > 0) {
                String ownLower = own.toString().trim()
                        .toLowerCase(java.util.Locale.ROOT);
                if (!ownLower.startsWith("go to channel")
                        && !ownLower.startsWith("@")) {
                    return false;
                }
            }
            View ancestor = image;
            for (int depth = 0; depth < 5; depth++) {
                if (ancestor == null) break;
                String entry = getViewIdEntry(ancestor);
                if ("pivot_bar".equals(entry)) return false;
                if (ancestor instanceof View && ancestor.getParent() instanceof View) {
                    ancestor = (View) ancestor.getParent();
                } else {
                    ancestor = null;
                }
            }
            int w = image.getWidth();
            int h = image.getHeight();
            if (w < 48 || h < 48 || w > 300 || h > 300) return false;
            if (Math.abs(w - h) > 24) return false;
            Drawable d = image.getDrawable();
            if (d != null && !(d instanceof SimpleGlyphDrawable)
                    && (isFailedIconDrawable(d) || isOpaquePlateDrawable(d))) {
                return false;
            }
            if (isLightPlaceholderDrawable(d)) return true;
            if (isWhitePlaceholderBlockDrawable(image.getBackground())) {
                return true;
            }
            if (Build.VERSION.SDK_INT >= 23
                    && isWhitePlaceholderBlockDrawable(image.getForeground())) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isAvatarLikeImage(ImageView image) {
        try {
            CharSequence own = image.getContentDescription();
            String lower = own == null ? ""
                    : own.toString().trim().toLowerCase(java.util.Locale.ROOT);
            if (lower.startsWith("go to channel") || lower.startsWith("@")) {
                return true;
            }
            if (lower.length() > 0) return false;
            Class<?> cls = image.getClass();
            while (cls != null && cls != Object.class) {
                if (cls.getName().contains("CircularImageView")) return true;
                cls = cls.getSuperclass();
            }
            int w = image.getWidth();
            int h = image.getHeight();
            if (w >= 120 && h >= 120 && w <= 520 && h <= 520
                    && image.getId() == View.NO_ID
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
            if (w >= 48 && h >= 48 && w <= 300 && h <= 300
                    && Math.abs(w - h) <= 16) {
                View current = image;
                for (int depth = 0; depth < 3; depth++) {
                    if (!(current.getParent() instanceof View)) break;
                    current = (View) current.getParent();
                    CharSequence pd = current.getContentDescription();
                    if (pd != null) {
                        String p = pd.toString()
                                .toLowerCase(java.util.Locale.ROOT);
                        if (p.contains("subscriber") || p.contains("channel")
                                || p.contains("community") || p.startsWith("@")
                                || p.contains("profile")) {
                            return true;
                        }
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
                // The drawable may not be laid out yet; do not cache 0 or the
                // icon stays permanently unmapped once it loads.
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
            if (count > 0) {
                UI_DARK_MONO_DRAWABLE.put(drawable, Integer.valueOf(result));
            }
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
            long now = SystemClock.uptimeMillis();
            Long last = UI_PASS_LAST.get(decor);
            Integer idleObj = UI_PASS_IDLE.get(decor);
            int idle = idleObj == null ? 0 : idleObj.intValue();
            long interval = idle >= 3 ? 1200L : (idle >= 2 ? 600L : 80L);
            if (last != null && now - last.longValue() < interval) {
                Boolean lastChanged = UI_PASS_CHANGED_LAST.get(decor);
                boolean allowPending = idle == 0
                        || (lastChanged != null && lastChanged.booleanValue());
                if (allowPending && UI_PENDING.put(decor, Boolean.TRUE) == null) {
                    final Activity pendingActivity = activity;
                    final View pendingDecor = decor;
                    final int[] pendingColors = colors;
                    long delay = Math.max(16L,
                            interval - (now - last.longValue()));
                    decor.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            UI_PENDING.remove(pendingDecor);
                            if (!pendingDecor.isAttachedToWindow()) return;
                            maybeApplyUiTweaks(pendingActivity, pendingDecor,
                                    pendingColors);
                        }
                    }, delay);
                }
                return;
            }
            UI_PASS_LAST.put(decor, Long.valueOf(now));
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
            UI_PASS_CHANGED = false;
            applyUiTweaks(activity, decor, colors[0], colors[1], colors[2],
                    colors[3] != 0);
            if (UI_PASS_CHANGED) {
                Integer streakObj = UI_PASS_STREAK.get(decor);
                int streak = streakObj == null ? 0 : streakObj.intValue() + 1;
                UI_PASS_STREAK.put(decor, Integer.valueOf(streak));
                if (streak <= 12) {
                    UI_PASS_IDLE.put(decor, Integer.valueOf(0));
                    UI_PASS_CHANGED_LAST.put(decor, Boolean.TRUE);
                    scheduleUiFollowup(activity, decor, colors);
                } else {
                    UI_PASS_IDLE.put(decor, Integer.valueOf(3));
                    UI_PASS_CHANGED_LAST.put(decor, Boolean.FALSE);
                }
            } else {
                UI_PASS_STREAK.remove(decor);
                int nextIdle = Math.min(3, idle + 1);
                UI_PASS_IDLE.put(decor, Integer.valueOf(nextIdle));
                UI_PASS_CHANGED_LAST.put(decor, Boolean.FALSE);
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
            if (last != null && now - last.longValue() < 80L) return;
            UI_PASS_LAST.put(decor, Long.valueOf(now));
            applyConfig(context.getResources(), theme);
            int[] palette = paletteFor(context, theme);
            updateActivePalette(theme, palette);
            if (decor.getWidth() <= 0 || decor.getHeight() <= 0) return;
            CURRENT_DESCRIPTION_UI = isDescriptionUi(decor);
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
            }, 90L);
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
        CURRENT_DESCRIPTION_UI = isDescriptionUi(decor);
        traverseUi(activity, decor, accent, text, background, customTheme, youtubeSettings);
        removeDownloadOverlay();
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
        if ("appforge_download_overlay".equals(view.getTag())) return;
        if ("appforge_dot".equals(view.getTag())) return;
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
            if (!youtubeSettings && "Download".equalsIgnoreCase(cd)
                    && !"appforge_download_overlay".equals(view.getTag())) {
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
                    restoreStockDownloadVisual(view);
                    removeDownloadOverlay();
                    if (view.getVisibility() != View.GONE) {
                        view.setVisibility(View.GONE);
                        return;
                    }
                } else if (activity != null && isWatchDownloadAction(view)) {
                    restoreStockDownloadVisual(view);
                    removeDownloadOverlay();
                    ensureDownloadActionClickable(view, true);
                    installDownloadGlyphInStock(view);
                } else {
                    restoreStockDownloadVisual(view);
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
            if (view instanceof ViewGroup) {
                styleCarouselDots((ViewGroup) view, accent, text, background);
            }
            styleOutlinedElements(view, accent, text, background);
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
                if (label != null
                        && isStandaloneHeartText(label.toString())
                        && tv.getCurrentTextColor() != ACTIVE_ACCENT) {
                    tv.setTextColor(ACTIVE_ACCENT);
                }
            }
        }
        if (customTheme && view instanceof ImageView) {
            ImageView image = (ImageView) view;
            if (!isRefreshIndicatorView(image)) {
                if (forceKnownActionGlyph(image)
                        || styleSpecialSheetImageView(image, accent, text,
                        background)) {
                    // handled explicitly (bottom-sheet/share/player menu)
                } else {
                maybeTintShortsShelfIcon(activity, image, accent);
                int neutralText = blendColor(text, background, 0.6f);
                int neutralPlaceholder = blendColor(text, background, 0.14f);
                boolean avatarLike = isAvatarLikeImage(image);
                boolean lightAvatar = !avatarLike
                        && looksLikeLightAvatarPlaceholder(image);
                neutralizeAvatarPlaceholder(image, neutralText);
                neutralizeImagePlaceholder(image, accent, neutralPlaceholder);
                neutralizeAvatarShapes(image, accent, neutralPlaceholder);
                if (avatarLike || lightAvatar) {
                    neutralizeWhiteAvatarArtifacts(image, neutralPlaceholder);
                }
                if (ACTIVE_DARK_CUSTOM) {
                    neutralizeWhiteSquareDrawable(image, neutralPlaceholder);
                    remapDarkImageView(image);
                }
                if (ACTIVE_DARK_CUSTOM && image.getDrawable() == null
                        && image.getWidth() >= 32 && image.getHeight() >= 32
                        && image.getWidth() <= 300 && image.getHeight() <= 300
                        && image.isShown()) {
                    Integer tries = UI_NULL_IMAGE_RETRY.get(image);
                    if (tries == null) tries = Integer.valueOf(0);
                    if (tries.intValue() < 4) {
                        UI_NULL_IMAGE_RETRY.put(image,
                                Integer.valueOf(tries.intValue() + 1));
                        UI_PASS_CHANGED = true;
                    }
                } else if (image.getDrawable() != null) {
                    UI_NULL_IMAGE_RETRY.remove(image);
                }
                }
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
        if (ACTIVE_DARK_CUSTOM) return ACTIVE_ELEVATED_SURFACE;
        return blendColor(0xFF808080, background, 0.08f);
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

    private static boolean isSurfaceFillName(String name) {
        return "uhe".equalsIgnoreCase(name) || "luhe".equalsIgnoreCase(name);
    }

    private static boolean isSurfaceFillDrawable(Drawable d) {
        return d != null && isSurfaceFillName(d.getClass().getSimpleName());
    }

    private static int getSurfaceDrawableColor(Drawable d) {
        try {
            if (d == null) return 0;
            if (isSurfaceFillDrawable(d)) {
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
            if (direct instanceof Drawable) {
                Drawable directDrawable = (Drawable) direct;
                if (ACTIVE_DARK_CUSTOM) {
                    boolean whitePlaceholder = isWhiteSquareDrawable(directDrawable);
                    if (whitePlaceholder) {
                        int neutral = blendColor(ACTIVE_TEXT, ACTIVE_SURFACE, 0.24f);
                        Integer previous = UI_WHITE_PLACEHOLDER_FILTER
                                .get(directDrawable);
                        if (previous == null
                                || previous.intValue() != neutral) {
                            directDrawable.setColorFilter(neutral,
                                    PorterDuff.Mode.SRC_IN);
                            directDrawable.invalidateSelf();
                            UI_WHITE_PLACEHOLDER_FILTER.put(directDrawable,
                                    Integer.valueOf(neutral));
                            UI_SURFACE_FILTER.put(directDrawable,
                                    Integer.valueOf(neutral));
                        }
                        continue;
                    } else if (UI_WHITE_PLACEHOLDER_FILTER
                            .remove(directDrawable) != null) {
                        directDrawable.clearColorFilter();
                        directDrawable.invalidateSelf();
                        UI_SURFACE_FILTER.remove(directDrawable);
                    }
                }
                List<Drawable> surfaces = new ArrayList<Drawable>();
                collectSurfaceDrawables(directDrawable, surfaces, 0);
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
        if (isSurfaceFillName(name)) {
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
            boolean videoTint = isSurfaceFillName(name)
                    && surfaceAlpha == 0x21 && surfaceChroma > 16;
            int surfaceLuma = (sr * 299 + sg * 587 + sb * 114) / 1000;
            boolean smallPlaceholder = ACTIVE_DARK_CUSTOM
                    && surfaceAlpha > 0 && surfaceChroma <= 16
                    && surfaceLuma >= 170
                    && (isSurfaceFillName(name)
                    || d instanceof android.graphics.drawable.ColorDrawable
                    || d instanceof GradientDrawable
                    || d instanceof android.graphics.drawable.ShapeDrawable);
            if (!videoTint && !smallPlaceholder
                    && (w < 250 || h < 80 || (long) w * h < 40000L)) return;
            if (isSurfaceFillName(name)) {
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
                if (chroma > 16) filterColor = ACTIVE_DARK_CUSTOM
                        ? ACTIVE_ELEVATED_SURFACE : 0xFF808080;
            } else if (ACTIVE_DARK_CUSTOM) {
                // Stock dark raised surfaces (#111111/#212121) sit too close
                // to a pure-black custom background; lift them to the
                // elevated card surface so stats/description cards read as
                // distinct surfaces like stock YouTube dark.
                if (luma >= 95 || chroma > 16
                        || (alpha == 255 && luma >= 8 && luma <= 60)) {
                    filterColor = ACTIVE_ELEVATED_SURFACE;
                }
            } else {
                if (luma <= 185 || chroma > 16) filterColor = neutral;
            }
            Integer previous = UI_SURFACE_FILTER.get(d);
            if (filterColor != 0) {
                if (previous == null || previous.intValue() != filterColor) {
                    d.setColorFilter(filterColor, PorterDuff.Mode.SRC_IN);
                    d.invalidateSelf();
                    UI_SURFACE_FILTER.put(d, Integer.valueOf(filterColor));
                }
            } else if (previous != null) {
                d.clearColorFilter();
                d.invalidateSelf();
                UI_SURFACE_FILTER.remove(d);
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
    private static void installDownloadGlyphInStock(View stock) {
        try {
            if (stock == null) return;
            ImageView icon = findFirstIconView(stock, 0);
            if (icon == null) return;
            Drawable current = icon.getDrawable();
            if (current instanceof SimpleGlyphDrawable
                    && "download".equals(((SimpleGlyphDrawable) current).getType())) {
                if (icon.getImageAlpha() != 255) icon.setImageAlpha(255);
                if (icon.getAlpha() != 1f) icon.setAlpha(1f);
                return;
            }
            icon.setColorFilter(null);
            icon.setImageAlpha(255);
            icon.setAlpha(1f);
            icon.setImageDrawable(new SimpleGlyphDrawable("download", ACTIVE_TEXT));
            UI_PASS_CHANGED = true;
        } catch (Throwable ignored) {
        }
    }

    private static boolean isOverlayBlocked(View stock, Activity activity) {
        try {
            if (stock == null || activity == null || activity.getWindow() == null) {
                return true;
            }
            View decor = activity.getWindow().getDecorView();
            if (decor == null) return true;
            String pkg = decor.getContext().getPackageName();
            Resources res = decor.getResources();
            String[] panelIds = new String[] {
                    "engagement_panel_content",
                    "panel_content_touch_wrapper"
            };
            int minPanelHeight = dpPx(decor, 140f);
            for (int i = 0; i < panelIds.length; i++) {
                int id = res.getIdentifier(panelIds[i], "id", pkg);
                if (id == 0) continue;
                View panel = decor.findViewById(id);
                if (panel == null || panel.getVisibility() != View.VISIBLE) {
                    continue;
                }
                if (panel.getAlpha() < 0.05f) continue;
                Rect r = new Rect();
                if (panel.getGlobalVisibleRect(r) && r.height() > minPanelHeight
                        && r.width() > 0) {
                    int idHeight = panel.getHeight();
                    if (idHeight <= 0) idHeight = r.height();
                    if (idHeight > minPanelHeight) return true;
                }
            }
            Rect stockRect = new Rect();
            if (!stock.getGlobalVisibleRect(stockRect)
                    || stockRect.width() <= 0 || stockRect.height() <= 0) {
                return true;
            }
            return !hasWatchLikeActionNear(decor, stockRect, 0);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static boolean hasWatchLikeActionNear(View root, Rect stockRect,
                                                  int depth) {
        try {
            if (root == null || depth > 60 || root.getVisibility() != View.VISIBLE) {
                return false;
            }
            CharSequence desc = root.getContentDescription();
            if (desc != null && desc.toString().toLowerCase(
                    java.util.Locale.ROOT).contains("like this video")) {
                Rect r = new Rect();
                if (root.getGlobalVisibleRect(r) && r.width() > 0
                        && r.height() > 0
                        && Math.abs(r.top - stockRect.top) <= stockRect.height() + 20) {
                    return true;
                }
            }
            if (root instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) root;
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (hasWatchLikeActionNear(group.getChildAt(i), stockRect,
                            depth + 1)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isWatchDownloadAction(View view) {
        try {
            if (view == null || !view.isClickable()) return false;
            Rect rect = new Rect();
            if (!view.getGlobalVisibleRect(rect)) return false;
            if (rect.width() <= 0 || rect.height() <= 0) return false;
            int screenH = view.getResources().getDisplayMetrics().heightPixels;
            if (screenH <= 0) screenH = 2160;
            return rect.top >= 0 && rect.top < (int) (screenH * 0.62f)
                    && rect.height() <= (int) (120f
                    * view.getResources().getDisplayMetrics().density);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void hideStockDownloadVisual(View view) {
        try {
            if (view == null) return;
            if (!UI_DOWNLOAD_STOCK_ALPHA.containsKey(view)) {
                UI_DOWNLOAD_STOCK_ALPHA.put(view, Float.valueOf(view.getAlpha()));
            }
            if (view.getAlpha() != 0f) view.setAlpha(0f);
        } catch (Throwable ignored) {
        }
    }

    private static void restoreStockDownloadVisual(View view) {
        try {
            if (view == null) return;
            Float original = UI_DOWNLOAD_STOCK_ALPHA.remove(view);
            if (original != null && view.getAlpha() != original.floatValue()) {
                view.setAlpha(original.floatValue());
            }
        } catch (Throwable ignored) {
        }
    }

    private static void removeDownloadOverlay() {
        try {
            WeakReference<View> ref = DOWNLOAD_OVERLAY_REF;
            View overlay = ref == null ? null : ref.get();
            if (overlay != null && overlay.getParent() instanceof ViewGroup) {
                ((ViewGroup) overlay.getParent()).removeView(overlay);
            }
            DOWNLOAD_OVERLAY_REF = null;
            DOWNLOAD_OVERLAY_PARENT_REF = null;
            DOWNLOAD_OVERLAY_SIGNATURE = "";
            if (!UI_DOWNLOAD_STOCK_ALPHA.isEmpty()) {
                List<View> tracked = new ArrayList<View>(
                        UI_DOWNLOAD_STOCK_ALPHA.keySet());
                for (int i = 0; i < tracked.size(); i++) {
                    restoreStockDownloadVisual(tracked.get(i));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static android.widget.FrameLayout findOverlayContainer(View decor) {
        try {
            if (decor == null) return null;
            String pkg = decor.getContext().getPackageName();
            int id = decor.getResources().getIdentifier(
                    "bottom_ui_container", "id", pkg);
            if (id != 0) {
                View found = decor.findViewById(id);
                if (found instanceof android.widget.FrameLayout) {
                    return (android.widget.FrameLayout) found;
                }
            }
            View content = decor.findViewById(android.R.id.content);
            if (content instanceof android.widget.FrameLayout) {
                return (android.widget.FrameLayout) content;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static ImageView findFirstIconView(View root, int depth) {
        try {
            if (root == null || depth > 3 || root.getVisibility() != View.VISIBLE) {
                return null;
            }
            if (root instanceof ImageView
                    && root.getWidth() > 0 && root.getHeight() > 0) {
                return (ImageView) root;
            }
            if (root instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) root;
                for (int i = 0; i < group.getChildCount(); i++) {
                    ImageView found = findFirstIconView(group.getChildAt(i),
                            depth + 1);
                    if (found != null) return found;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void handleDownloadOverlayClick(View v) {
        try {
            String videoId = AppForgePlayer.getCurrentVideoId();
            if (videoId == null) videoId = "";
            boolean handled = AppForgePlayer.inAppDownloadButtonOnClick(videoId);
            if (!handled && !AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_PLAYER_EXTERNAL_DOWNLOADER_ACTION_BUTTON,
                    false)) {
                Context context = AppForgeSettings.getCurrentActivity();
                if (context == null) context = v.getContext();
                AppForgeDownloads.openDownloadDialog(context, videoId);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ensureDownloadOverlay(final View stock,
                                             final Activity activity) {
        try {
            if (stock == null || activity == null) return;
            View decor = activity.getWindow() != null
                    ? activity.getWindow().getDecorView() : null;
            if (decor == null) return;
            android.widget.FrameLayout container = findOverlayContainer(decor);
            if (container == null) return;
            Rect stockRect = new Rect();
            if (!stock.getGlobalVisibleRect(stockRect)
                    || stockRect.width() <= 0 || stockRect.height() <= 0) {
                return;
            }
            Rect iconRect = new Rect(stockRect);
            ImageView icon = findFirstIconView(stock, 0);
            if (icon != null) {
                Rect ir = new Rect();
                if (icon.getGlobalVisibleRect(ir)
                        && ir.width() > 0 && ir.height() > 0) {
                    iconRect.set(ir);
                }
            }
            int density = Math.max(1, Math.round(
                    stock.getResources().getDisplayMetrics().density));
            int iconSize = Math.max(iconRect.width(), iconRect.height());
            int size = Math.max(44 * density,
                    Math.min(60 * density, iconSize + 16 * density));
            int centerX = iconRect.left + iconRect.width() / 2;
            int centerY = iconRect.top + iconRect.height() / 2;
            int screenW = decor.getWidth() > 0 ? decor.getWidth()
                    : stock.getResources().getDisplayMetrics().widthPixels;
            int screenH = decor.getHeight() > 0 ? decor.getHeight()
                    : stock.getResources().getDisplayMetrics().heightPixels;
            if (screenW <= 0) screenW = 1080;
            if (screenH <= 0) screenH = 2160;
            int left = Math.max(0, Math.min(screenW - size, centerX - size / 2));
            int top = Math.max(0, Math.min(screenH - size, centerY - size / 2));
            Rect containerRect = new Rect();
            if (!container.getGlobalVisibleRect(containerRect)) {
                containerRect.set(0, 0, container.getWidth(),
                        container.getHeight());
            }
            int leftMargin = left - containerRect.left
                    - container.getPaddingLeft();
            int topMargin = top - containerRect.top
                    - container.getPaddingTop();
            if (leftMargin < 0) leftMargin = 0;
            if (topMargin < 0) topMargin = 0;
            DownloadActionView overlay = null;
            WeakReference<View> ref = DOWNLOAD_OVERLAY_REF;
            View existing = ref == null ? null : ref.get();
            if (existing instanceof DownloadActionView) {
                overlay = (DownloadActionView) existing;
            }
            if (overlay == null) {
                overlay = new DownloadActionView(container.getContext());
                overlay.setTag("appforge_download_overlay");
                overlay.setContentDescription("Download");
                overlay.setClickable(true);
                overlay.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        handleDownloadOverlayClick(v);
                    }
                });
                DOWNLOAD_OVERLAY_REF = new WeakReference<View>(overlay);
                DOWNLOAD_OVERLAY_PARENT_REF =
                        new WeakReference<View>(container);
                DOWNLOAD_OVERLAY_SIGNATURE = "";
            }
            overlay.setGlyphColor(ACTIVE_TEXT);
            View oldParent = overlay.getParent() instanceof View
                    ? (View) overlay.getParent() : null;
            if (oldParent != null && oldParent != container) {
                ((ViewGroup) oldParent).removeView(overlay);
                DOWNLOAD_OVERLAY_SIGNATURE = "";
            }
            if (overlay.getParent() == null) {
                container.addView(overlay);
            }
            String signature = leftMargin + "," + topMargin + "," + size
                    + "," + overlay.getGlyphColor();
            if (!signature.equals(DOWNLOAD_OVERLAY_SIGNATURE)) {
                android.widget.FrameLayout.LayoutParams params =
                        new android.widget.FrameLayout.LayoutParams(size, size,
                                android.view.Gravity.TOP
                                        | android.view.Gravity.START);
                params.leftMargin = leftMargin;
                params.topMargin = topMargin;
                overlay.setLayoutParams(params);
                DOWNLOAD_OVERLAY_SIGNATURE = signature;
            }
            if (overlay.getVisibility() != View.VISIBLE) {
                overlay.setVisibility(View.VISIBLE);
            }
            overlay.invalidate();
        } catch (Throwable ignored) {
        }
    }

    private static boolean containsAnyText(View view, String... needles) {
        try {
            if (view == null || needles == null) return false;
            if (view instanceof TextView) {
                TextView tv = (TextView) view;
                String text = "";
                CharSequence raw = tv.getText();
                if (raw != null) {
                    text = raw.toString()
                            .toLowerCase(java.util.Locale.ROOT);
                }
                CharSequence hint = tv.getHint();
                if (hint != null) {
                    text = text + " " + hint.toString()
                            .toLowerCase(java.util.Locale.ROOT);
                }
                for (int i = 0; i < needles.length; i++) {
                    if (needles[i] != null && text.contains(needles[i])) {
                        return true;
                    }
                }
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (containsAnyText(group.getChildAt(i), needles)) {
                        return true;
                    }
                }
            }
            CharSequence desc = view.getContentDescription();
            if (desc != null) {
                String lower = desc.toString()
                        .toLowerCase(java.util.Locale.ROOT);
                for (int i = 0; i < needles.length; i++) {
                    if (needles[i] != null && lower.contains(needles[i])) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean containsExactText(View view, String exactLower) {
        try {
            if (view == null || exactLower == null) return false;
            if (view instanceof TextView) {
                CharSequence raw = ((TextView) view).getText();
                if (raw != null && exactLower.equalsIgnoreCase(
                        raw.toString().trim())) {
                    return true;
                }
            }
            CharSequence desc = view.getContentDescription();
            if (desc != null && exactLower.equalsIgnoreCase(
                    desc.toString().trim())) {
                return true;
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (containsExactText(group.getChildAt(i), exactLower)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isDescriptionUi(View decor) {
        try {
            if (decor == null) return false;
            String pkg = decor.getContext().getPackageName();
            Resources res = decor.getResources();
            int minH = dpPx(decor, 140f);
            int panelId = res.getIdentifier("engagement_panel", "id", pkg);
            if (panelId != 0) {
                View engagement = decor.findViewById(panelId);
                if (engagement == null || !engagement.isShown()
                        || engagement.getVisibility() != View.VISIBLE) {
                    return false;
                }
                Rect pr = new Rect();
                if (engagement.getHeight() <= minH
                        || !engagement.getGlobalVisibleRect(pr)
                        || pr.height() <= minH) {
                    return false;
                }
            }
            String[] ids = new String[] {
                    "engagement_panel_content",
                    "panel_content_touch_wrapper"
            };
            for (int i = 0; i < ids.length; i++) {
                int id = res.getIdentifier(ids[i], "id", pkg);
                if (id == 0) continue;
                View panel = decor.findViewById(id);
                if (panel == null || !panel.isShown()
                        || panel.getVisibility() != View.VISIBLE) {
                    continue;
                }
                Rect r = new Rect();
                if (panel.getHeight() > minH && panel.getGlobalVisibleRect(r)
                        && r.height() > minH) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static final class DownloadActionView extends View {
        private final android.graphics.Paint paint =
                new android.graphics.Paint(
                        android.graphics.Paint.ANTI_ALIAS_FLAG);
        private int glyphColor = 0xFFFFFFFF;

        DownloadActionView(Context context) {
            super(context);
        }

        void setGlyphColor(int color) {
            if (glyphColor != color) {
                glyphColor = color;
                invalidate();
            }
        }

        int getGlyphColor() {
            return glyphColor;
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float cx = w / 2f;
            float cy = h / 2f;
            float s = Math.min(w, h) * 0.27f;
            if (isPressed()) {
                paint.setStyle(android.graphics.Paint.Style.FILL);
                paint.setColor((glyphColor & 0x00FFFFFF) | 0x22000000);
                canvas.drawCircle(cx, cy, Math.min(w, h) * 0.44f, paint);
            }
            paint.setColor(glyphColor);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            paint.setStrokeWidth(Math.max(3f, s * 0.20f));
            canvas.drawLine(cx, cy - s * 0.95f, cx, cy + s * 0.42f, paint);
            canvas.drawLine(cx - s * 0.55f, cy - s * 0.12f,
                    cx, cy + s * 0.46f, paint);
            canvas.drawLine(cx + s * 0.55f, cy - s * 0.12f,
                    cx, cy + s * 0.46f, paint);
            float trayY = cy + s * 1.02f;
            canvas.drawLine(cx - s * 0.82f, trayY - s * 0.34f,
                    cx - s * 0.82f, trayY, paint);
            canvas.drawLine(cx - s * 0.82f, trayY, cx + s * 0.82f, trayY, paint);
            canvas.drawLine(cx + s * 0.82f, trayY, cx + s * 0.82f,
                    trayY - s * 0.34f, paint);
        }
    }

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
            String label = description == null ? ""
                    : description.toString().trim();
            if (!isCommentSortChipLabel(label)) {
                TextView tv = findFirstTextView(chip, 0);
                if (tv == null) return;
                CharSequence raw = tv.getText();
                if (raw == null) return;
                label = raw.toString().trim();
                if (!isCommentSortChipLabel(label)) return;
            }
            int w = chip.getWidth();
            int h = chip.getHeight();
            if (w <= 0 || h <= 0 || w > 420 || h > 170) return;
            boolean selected = !chip.isClickable() || chip.isSelected()
                    || chip.isActivated();
            COMMENT_SORT_CHIP_SELECTED.put(label.toLowerCase(
                    java.util.Locale.ROOT), Boolean.valueOf(selected));
            int fill = selected ? accent
                    : (ACTIVE_DARK_CUSTOM ? ACTIVE_ELEVATED_SURFACE
                    : getNeutralSurfaceColor(background));
            float radius = Math.max(h, 48) / 2f;
            applyOutlinedBackground(chip, fill, accent,
                    dpPx(chip, 1.2f), radius);
            styleChipContents(chip, selected ? 0xFFFFFFFF : text);
        } catch (Throwable ignored) {
        }
    }

    private static TextView findFirstTextView(View view, int depth) {
        try {
            if (view == null || depth > 3) return null;
            if (view instanceof TextView) return (TextView) view;
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    TextView found = findFirstTextView(group.getChildAt(i),
                            depth + 1);
                    if (found != null) return found;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean containsLongText(View view, int minLength,
                                            int depth) {
        try {
            if (view == null || depth > 5) return false;
            if (view instanceof TextView) {
                CharSequence raw = ((TextView) view).getText();
                if (raw != null && raw.toString().trim().length() >= minLength) {
                    return true;
                }
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (containsLongText(group.getChildAt(i), minLength,
                            depth + 1)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static final Pattern DATE_LABEL_PATTERN = Pattern.compile(
            "(?i)^(jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)"
            + "[a-z]*\\.? +\\d{1,2}(,? +\\d{4})?$");
    private static final Pattern RELATIVE_DATE_PATTERN = Pattern.compile(
            "(?i)^(?:streamed +)?\\d+\\s*"
            + "(?:s|m|h|d|w|y|mo|min|mins|hr|hrs|hour|hours|day|days"
            + "|week|weeks|month|months|year|years)(?: +ago)?$");

    private static boolean isStatsOrDateDesc(String desc, String lower) {
        if (desc == null || desc.isEmpty() || desc.length() > 60) return false;
        boolean hasDigit = false;
        for (int i = 0; i < desc.length(); i++) {
            if (Character.isDigit(desc.charAt(i))) {
                hasDigit = true;
                break;
            }
        }
        if (hasDigit && (lower.endsWith(" likes")
                || lower.endsWith(" like")
                || lower.endsWith(" views")
                || lower.endsWith(" view")
                || lower.startsWith("likes ")
                || lower.startsWith("views "))) {
            return true;
        }
        if (DATE_LABEL_PATTERN.matcher(desc.trim()).matches()) return true;
        String trimmed = lower.trim();
        if (RELATIVE_DATE_PATTERN.matcher(trimmed).matches()) return true;
        if (("yesterday".equals(trimmed) || "today".equals(trimmed)
                || "streamed yesterday".equals(trimmed))
                && trimmed.length() <= 30) {
            return true;
        }
        if (trimmed.startsWith("date ") && hasDigit && trimmed.length() <= 32) {
            return true;
        }
        return false;
    }

    private static void styleCarouselDots(ViewGroup group, int accent,
                                          int text, int background) {
        try {
            if (group == null || !ACTIVE_DARK_CUSTOM) return;
            int gw = group.getWidth();
            int gh = group.getHeight();
            if (gw <= 0 || gh <= 0 || gw > 1200 || gh > 170) return;
            if (group.isClickable()) {
                boolean hasPill = false;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child != null && child.getWidth() > 0
                            && child.getHeight() > 0
                            && child.getWidth() > child.getHeight() * 1.35f) {
                        hasPill = true;
                        break;
                    }
                }
                if (!hasPill) return;
            }
            int count = group.getChildCount();
            if (count < 2 || count > 10) return;
            int firstTop = -1;
            int firstH = -1;
            boolean[] activeFlags = new boolean[count];
            int firstActiveLeft = -1;
            boolean hasActive = false;
            for (int i = 0; i < count; i++) {
                View child = group.getChildAt(i);
                if (child == null || child.getVisibility() == View.GONE) return;
                int w = child.getWidth();
                int h = child.getHeight();
                if (w < 10 || w > 90 || h < 10 || h > 44) return;
                if (w > h * 3.0f || w < h * 0.7f) return;
                CharSequence cd = child.getContentDescription();
                if (cd != null && cd.length() > 0) return;
                if (child instanceof TextView) return;
                if (firstH < 0) {
                    firstH = h;
                    firstTop = child.getTop();
                } else {
                    if (Math.abs(h - firstH) > 6) return;
                    if (Math.abs(child.getTop() - firstTop) > 10) return;
                }
                boolean active = child.isSelected() || child.isActivated()
                        || w > h * 1.35f;
                if (!active && child.getBackground() != null) {
                    int c = getSurfaceDrawableColor(child.getBackground());
                    int alpha = (c >>> 24) & 0xFF;
                    int r = (c >>> 16) & 0xFF;
                    int g = (c >>> 8) & 0xFF;
                    int b = c & 0xFF;
                    int luma = (r * 299 + g * 587 + b * 114) / 1000;
                    if (alpha > 0 && luma >= 140) active = true;
                }
                activeFlags[i] = active;
                if (active) {
                    if (!hasActive) {
                        firstActiveLeft = child.getLeft();
                        hasActive = true;
                    } else if (Math.abs(child.getLeft()
                            - firstActiveLeft) > 4) {
                        return;
                    }
                }
            }
            if (!hasActive) activeFlags[0] = true;
            int activeColor = ACTIVE_TEXT;
            int inactiveColor = blendColor(ACTIVE_SUBTLE,
                    ACTIVE_ELEVATED_SURFACE, 0.5f);
            StringBuilder sigBuilder = new StringBuilder();
            sigBuilder.append(count).append('|').append(firstH).append('|');
            for (int i = 0; i < count; i++) {
                sigBuilder.append(activeFlags[i] ? '1' : '0');
            }
            sigBuilder.append('|').append(Integer.toHexString(activeColor))
                    .append('|').append(Integer.toHexString(inactiveColor));
            String dotSig = sigBuilder.toString();
            if (dotSig.equals(UI_DOTS_SIGNATURE.get(group))) {
                boolean applied = true;
                for (int i = 0; i < count; i++) {
                    View child = group.getChildAt(i);
                    if (UI_APPLIED_BG.get(child) != child.getBackground()) {
                        applied = false;
                        break;
                    }
                }
                if (applied) return;
                if (dotSig.equals(UI_DOTS_DONE.get(group))) return;
            }
            boolean firstForSignature = !dotSig.equals(UI_DOTS_DONE.get(group));
            UI_DOTS_SIGNATURE.put(group, dotSig);
            UI_DOTS_DONE.put(group, dotSig);
            for (int i = 0; i < count; i++) {
                View child = group.getChildAt(i);
                int h = child.getHeight();
                if (child instanceof ImageView
                        && !isRefreshIndicatorView(child)) {
                    ((ImageView) child).setImageDrawable(null);
                }
                try {
                    if (Build.VERSION.SDK_INT >= 23
                            && child.getForeground() != null) {
                        child.setForeground(null);
                    }
                } catch (Throwable ignored) {
                }
                if (child.getAlpha() != 1f) child.setAlpha(1f);
                if (child.getVisibility() != View.VISIBLE) {
                    child.setVisibility(View.VISIBLE);
                }
                int dotColor = activeFlags[i] ? activeColor : inactiveColor;
                applyOutlinedBackground(child, dotColor, 0, 0, h / 2f);
                try {
                    child.setTag("appforge_dot");
                } catch (Throwable ignored) {
                }
                try {
                    if (Build.VERSION.SDK_INT >= 23) {
                        GradientDrawable dotFg = new GradientDrawable();
                        dotFg.setShape(GradientDrawable.RECTANGLE);
                        dotFg.setColor(dotColor);
                        dotFg.setCornerRadius(h / 2f);
                        child.setForeground(dotFg);
                    }
                } catch (Throwable ignored) {
                }
                if (child instanceof ViewGroup) {
                    List<Object> mounts = componentHostMountItems(
                            (ViewGroup) child);
                    for (int m = 0; m < mounts.size() && m < 12; m++) {
                        Object mount = mounts.get(m);
                        if (mount == null) continue;
                        Object dobj = findMountedDrawable(mount);
                        if (dobj instanceof Drawable) {
                            Drawable dd = (Drawable) dobj;
                            dd.setColorFilter(dotColor,
                                    PorterDuff.Mode.SRC_IN);
                            dd.invalidateSelf();
                        }
                    }
                    child.invalidate();
                }
            }
            if (firstForSignature) {
                UI_PASS_CHANGED = true;
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean containsCarouselDots(View view, int depth) {
        try {
            if (view == null || depth > 6) return false;
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                int count = group.getChildCount();
                if (count >= 2 && count <= 10 && group.getHeight() > 0
                        && group.getHeight() <= 170
                        && group.getWidth() >= 120
                        && group.getWidth() <= 1200) {
                    int firstH = -1;
                    boolean allDots = true;
                    for (int i = 0; i < count; i++) {
                        View child = group.getChildAt(i);
                        if (child == null || child.getVisibility() == View.GONE) {
                            allDots = false;
                            break;
                        }
                        int w = child.getWidth();
                        int h = child.getHeight();
                        if (w < 10 || w > 90 || h < 10 || h > 44
                                || w > h * 3.0f || w < h * 0.7f) {
                            allDots = false;
                            break;
                        }
                        CharSequence cd = child.getContentDescription();
                        if ((cd != null && cd.length() > 0)
                                || child instanceof TextView) {
                            allDots = false;
                            break;
                        }
                        if (firstH < 0) firstH = h;
                        else if (Math.abs(h - firstH) > 6) {
                            allDots = false;
                            break;
                        }
                    }
                    if (allDots) return true;
                }
                for (int i = 0; i < count; i++) {
                    if (containsCarouselDots(group.getChildAt(i), depth + 1)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean containsChildClass(View view, String classSuffix,
                                              int depth) {
        try {
            if (view == null || depth > 5) return false;
            if (view.getClass().getName().endsWith(classSuffix)) return true;
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (containsChildClass(group.getChildAt(i), classSuffix,
                            depth + 1)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String getTextOrHint(TextView tv) {
        if (tv == null) return "";
        try {
            CharSequence raw = tv.getText();
            String text = raw == null ? "" : raw.toString().trim();
            if (!text.isEmpty()) return text;
            CharSequence hint = tv.getHint();
            return hint == null ? "" : hint.toString().trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static boolean isInsideHorizontalScroll(View view) {
        try {
            View current = view;
            for (int depth = 0; depth < 4 && current != null; depth++) {
                if (current.getClass().getName().endsWith("HorizontalScrollView")) {
                    return true;
                }
                if (!(current.getParent() instanceof View)) break;
                current = (View) current.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean containsEditText(View view, int depth) {
        try {
            if (view == null || depth > 4) return false;
            if (view instanceof android.widget.EditText) return true;
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (containsEditText(group.getChildAt(i), depth + 1)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static View findPromptContainer(View view) {
        try {
            View best = null;
            View current = view;
            for (int depth = 0; depth < 4 && current != null; depth++) {
                int w = current.getWidth();
                int h = current.getHeight();
                if (w >= 300 && h >= 50 && h <= 190) {
                    if (current.isClickable() && current instanceof ViewGroup) {
                        return current;
                    }
                    if (best == null) best = current;
                }
                if (!(current.getParent() instanceof View)) break;
                current = (View) current.getParent();
            }
            return best;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void styleOutlinedElements(View view, int accent, int text,
                                              int background) {
        try {
            if (view instanceof TextView) {
                TextView tv = (TextView) view;
                String lower = getTextOrHint(tv)
                        .toLowerCase(java.util.Locale.ROOT);
                if ("show transcript".equals(lower)) {
                    if (tv.getPaddingLeft() < dpPx(tv, 10)) {
                        tv.setPadding(dpPx(tv, 16), dpPx(tv, 7),
                                dpPx(tv, 16), dpPx(tv, 7));
                    }
                    tv.setTextColor(ACTIVE_TEXT);
                    applyOutlinedBackground(tv, ACTIVE_ELEVATED_SURFACE,
                            ACTIVE_BORDER, dpPx(tv, 1.2f), dpPx(tv, 18f));
                    return;
                }
                boolean promptLabel = lower.startsWith("share your thoughts")
                        || lower.startsWith("say something")
                        || lower.startsWith("add a comment")
                        || lower.startsWith("comment publicly")
                        || lower.startsWith("describe the vibe")
                        || lower.contains("reminds me")
                        || lower.contains("describe the vibe")
                        || lower.contains("start the conversation")
                        || lower.contains("comment publicly")
                        || lower.contains("thoughts")
                        || lower.contains("vibe");
                if (promptLabel || (tv instanceof android.widget.EditText
                        && (lower.length() <= 4 || lower.contains("…")
                        || lower.contains("...")))) {
                    View pill = findPromptContainer(tv);
                    if (pill != null && pill != tv) {
                        applyOutlinedBackground(pill,
                                ACTIVE_ELEVATED_SURFACE, ACTIVE_BORDER,
                                dpPx(pill, 1.2f),
                                Math.min(pill.getHeight() / 2f,
                                        dpPx(pill, 44f)));
                        try {
                            tv.setBackground(null);
                        } catch (Throwable ignored) {
                        }
                    } else if (promptLabel) {
                        if (tv.getPaddingLeft() < dpPx(tv, 10)) {
                            tv.setPadding(dpPx(tv, 18), dpPx(tv, 9),
                                    dpPx(tv, 18), dpPx(tv, 9));
                        }
                        tv.setTextColor(ACTIVE_TEXT);
                        applyOutlinedBackground(tv,
                                ACTIVE_ELEVATED_SURFACE, ACTIVE_BORDER,
                                dpPx(tv, 1.2f), dpPx(tv, 24f));
                    }
                    return;
                }
                if (lower.contains("community")
                        || lower.startsWith("start discussions")
                        || lower.startsWith("get answers, explore")
                        || lower.startsWith("perfect soundtrack")
                        || lower.startsWith("summarize the video")) {
                    View card = findClickablePillAncestor(tv, 450, 110, 1100);
                    if (card != null) {
                        applyOutlinedBackground(card,
                                ACTIVE_ELEVATED_SURFACE, ACTIVE_BORDER,
                                dpPx(card, 1.2f), dpPx(card, 14f));
                    }
                    return;
                }
            }
            if (view instanceof ViewGroup) {
                int w = view.getWidth();
                int h = view.getHeight();
                CharSequence descObj = view.getContentDescription();
                String desc = descObj == null ? "" : descObj.toString().trim();
                String lower = desc.toLowerCase(java.util.Locale.ROOT);
                String clsName = view.getClass().getName();
                boolean scrollingView = clsName.contains("RecyclerView")
                        || clsName.contains("ScrollView");
                if (!desc.isEmpty()) {
                    if ("show transcript".equals(lower)
                            && w >= 200 && h >= 60 && h <= 220) {
                        applyOutlinedBackground(view,
                                ACTIVE_ELEVATED_SURFACE, ACTIVE_BORDER,
                                dpPx(view, 1.2f), h / 2f);
                        return;
                    }
                    if (lower.startsWith("captions")
                            && (lower.equals("captions")
                            || lower.contains("unavailable"))
                            && w >= 600 && h >= 90 && h <= 300) {
                        applyOutlinedBackground(view,
                                ACTIVE_ELEVATED_SURFACE, ACTIVE_BORDER,
                                dpPx(view, 1f), dpPx(view, 12f));
                        return;
                    }
                    if (isStatsOrDateDesc(desc, lower)
                            && w >= 120 && h >= 80 && h <= 460) {
                        applyOutlinedBackground(view,
                                ACTIVE_ELEVATED_SURFACE, ACTIVE_BORDER,
                                dpPx(view, 1.2f), dpPx(view, 14f));
                        styleStatsBoxTexts(view, ACTIVE_TEXT, ACTIVE_SUBTLE);
                        return;
                    }
                    if (view.isClickable()
                            && h >= 48 && h <= 165 && w >= 80
                            && (desc.startsWith("#")
                            || isInsideHorizontalScroll(view))) {
                        if (view.getPaddingLeft() < dpPx(view, 8)) {
                            view.setPadding(dpPx(view, 14), view.getPaddingTop(),
                                    dpPx(view, 14), view.getPaddingBottom());
                        }
                        applyOutlinedBackground(view,
                                ACTIVE_ELEVATED_SURFACE, ACTIVE_BORDER,
                                dpPx(view, 1f), h / 2f);
                        return;
                    }
                    if (view.isClickable() && w >= 400 && h >= 50 && h <= 190
                            && (lower.contains("reminds me")
                            || lower.contains("share your thoughts")
                            || lower.contains("say something")
                            || lower.contains("add a comment")
                            || lower.contains("describe the vibe")
                            || lower.contains("start the conversation")
                            || lower.contains("…")
                            || lower.contains("..."))) {
                        applyOutlinedBackground(view,
                                ACTIVE_ELEVATED_SURFACE, ACTIVE_BORDER,
                                dpPx(view, 1.2f), h / 2f);
                        return;
                    }
                }
                if (CURRENT_DESCRIPTION_UI && view.isClickable()
                        && desc.isEmpty() && !scrollingView
                        && w >= 700 && w <= 1040
                        && h >= 150 && h <= 3000) {
                    View parent = view.getParent() instanceof View
                            ? (View) view.getParent() : null;
                    if (parent != null) {
                        int pw = parent.getWidth();
                        int ph = parent.getHeight();
                        if (pw >= w && ph > h && ph <= 5000) {
                            int[] loc = new int[2];
                            parent.getLocationOnScreen(loc);
                            int rootW = parent.getRootView().getWidth();
                            if (rootW <= 0) rootW = 1080;
                            int margin = dpPx(view, 16f);
                            int left = Math.max(0, margin - loc[0]);
                            int right = Math.max(0,
                                    (loc[0] + pw) - (rootW - margin));
                            int top = Math.max(0, view.getTop());
                            int bottom = Math.max(0, ph - view.getBottom());
                            applyInsetOutlinedBackground(parent,
                                    ACTIVE_ELEVATED_SURFACE, ACTIVE_BORDER,
                                    dpPx(view, 1.2f), dpPx(view, 14f),
                                    left, top, right, bottom);
                            Drawable own = view.getBackground();
                            if (own != null && UI_APPLIED_BG.get(view) == own) {
                                view.setBackground(null);
                                UI_APPLIED_BG.remove(view);
                                UI_OUTLINE_LAST.remove(view);
                            }
                            return;
                        }
                    }
                }
                if (view.isClickable() && desc.isEmpty() && !scrollingView
                        && w >= 550 && h >= 130 && h <= 1150) {
                    int cacheKey = ((w * 31 + h) * 31
                            + ((ViewGroup) view).getChildCount()) | 1;
                    Integer cached = UI_CARD_STYLE_CACHE.get(view);
                    boolean card;
                    if (cached != null && Math.abs(cached.intValue()) == cacheKey) {
                        card = cached.intValue() > 0;
                    } else {
                        card = containsCarouselDots(view, 0)
                                || containsChildClass(view, "RecyclerView", 0)
                                || containsEditText(view, 0);
                        UI_CARD_STYLE_CACHE.put(view, Integer.valueOf(
                                card ? cacheKey : -cacheKey));
                    }
                    if (card) {
                        applyOutlinedBackground(view,
                                ACTIVE_ELEVATED_SURFACE, ACTIVE_BORDER,
                                dpPx(view, 1.2f), dpPx(view, 14f));
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static View findClickablePillAncestor(View view, int minWidth,
                                                  int minHeight, int maxHeight) {
        try {
            View current = view;
            for (int depth = 0; depth < 5 && current != null; depth++) {
                int w = current.getWidth();
                int h = current.getHeight();
                if (w >= minWidth && h >= minHeight && h <= maxHeight) {
                    if (current.isClickable() || current != view) {
                        return current;
                    }
                }
                if (!(current.getParent() instanceof View)) break;
                current = (View) current.getParent();
            }
        } catch (Throwable ignored) {
        }
        return null;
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

    private static boolean isRefreshIndicatorView(View view) {
        try {
            if (view == null) return false;
            if (view.getClass().getName().contains("CircleImageView")) return true;
            if (view.getParent() instanceof View) {
                String parentName = view.getParent().getClass().getName();
                if (parentName.contains("SwipeRefreshLayout")) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean clearNeutralIconPlate(ImageView image) {
        try {
            if (image == null || isRefreshIndicatorView(image)) return false;
            int w = image.getWidth();
            int h = image.getHeight();
            if (w <= 0 || h <= 0) return false;
            if (Math.max(w, h) > 280) return false;
            Drawable foreground = image.getDrawable();
            if (foreground == null) return false;
            Drawable bg = image.getBackground();
            if (bg == null) return false;
            if (!isSurfaceFillDrawable(bg)
                    && !(bg instanceof android.graphics.drawable.ColorDrawable)
                    && !(bg instanceof GradientDrawable)
                    && !(bg instanceof android.graphics.drawable.ShapeDrawable)) {
                return false;
            }
            int color = getSurfaceDrawableColor(bg);
            int alpha = (color >>> 24) & 0xFF;
            if (alpha == 0 || color == 0) return false;
            if (alpha < 180 && isSurfaceFillDrawable(bg)) return false;
            int r = (color >>> 16) & 0xFF;
            int g = (color >>> 8) & 0xFF;
            int b = color & 0xFF;
            int chroma = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
            if (chroma > 24) return false;
            if (color == ACTIVE_ACCENT) return false;
            try {
                if (image.getBackgroundTintList() != null) {
                    image.setBackgroundTintList(null);
                }
            } catch (Throwable ignored) {
            }
            // Keep a non-null transparent drawable: SwipeRefreshLayout and other
            // YouTube/Litho components call getBackground().setAlpha() and
            // crash if the background was removed entirely.
            image.setBackgroundColor(0x00000000);
            UI_PLACEHOLDER_FILTERED.remove(bg);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isInBottomSheet(View view) {
        try {
            View cur = view;
            for (int depth = 0; depth < 14 && cur != null; depth++) {
                String entry = getViewIdEntry(cur);
                if ("bottom_sheet_list".equals(entry)
                        || "design_bottom_sheet".equals(entry)) {
                    return true;
                }
                if (cur.getClass().getName().contains("BottomSheet")) {
                    return true;
                }
                if (!(cur.getParent() instanceof View)) break;
                cur = (View) cur.getParent();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String ancestorDescriptionLower(View view) {
        try {
            View cur = view;
            for (int depth = 0; depth < 6 && cur != null; depth++) {
                if (!(cur.getParent() instanceof View)) break;
                cur = (View) cur.getParent();
                CharSequence cd = cur.getContentDescription();
                if (cd != null && cd.toString().trim().length() > 0) {
                    return cd.toString().trim()
                            .toLowerCase(java.util.Locale.ROOT);
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static void installForcedGlyph(ImageView image, String type) {
        if (image == null || type == null) return;
        try {
            if (Build.VERSION.SDK_INT >= 21) {
                image.setClipToOutline(false);
            }
            installPlaceholderGlyph(image, type);
        } catch (Throwable ignored) {
        }
    }

    private static final class CircularClipDrawable extends Drawable {
        private final Drawable inner;
        private final android.graphics.Path clip = new android.graphics.Path();

        CircularClipDrawable(Drawable inner) {
            this.inner = inner;
        }

        @Override
        public void draw(android.graphics.Canvas canvas) {
            if (inner == null) return;
            android.graphics.Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            int save = canvas.save();
            clip.reset();
            clip.addOval(b.left, b.top, b.right, b.bottom,
                    android.graphics.Path.Direction.CW);
            canvas.clipPath(clip);
            inner.setBounds(b);
            if (inner.getCallback() != getCallback()) {
                inner.setCallback(getCallback());
            }
            inner.draw(canvas);
            canvas.restoreToCount(save);
        }

        @Override
        public void setBounds(int left, int top, int right, int bottom) {
            super.setBounds(left, top, right, bottom);
            if (inner != null) inner.setBounds(left, top, right, bottom);
        }

        @Override
        public void setBounds(Rect bounds) {
            super.setBounds(bounds);
            if (inner != null && bounds != null) inner.setBounds(bounds);
        }

        @Override
        public int getIntrinsicWidth() {
            return inner != null ? inner.getIntrinsicWidth() : -1;
        }

        @Override
        public int getIntrinsicHeight() {
            return inner != null ? inner.getIntrinsicHeight() : -1;
        }

        @Override
        public void setAlpha(int alpha) {
            if (inner != null) inner.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            if (inner != null) inner.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return android.graphics.PixelFormat.TRANSLUCENT;
        }
    }

    private static void applyShareIconClip(ImageView image) {
        if (image == null) return;
        try {
            Drawable d = image.getDrawable();
            if (d != null && !(d instanceof CircularClipDrawable)) {
                image.setImageDrawable(new CircularClipDrawable(d));
                UI_PASS_CHANGED = true;
            }
            if (image.getBackground() != null) {
                image.setBackgroundColor(0x00000000);
            }
            if (image.getImageAlpha() != 255) image.setImageAlpha(255);
            if (image.getAlpha() != 1f) image.setAlpha(1f);
        } catch (Throwable ignored) {
        }
    }

    private static boolean forceKnownActionGlyph(ImageView image) {
        try {
            if (image == null) return false;
            String desc = ancestorDescriptionLower(image);
            if (desc.contains("report") || desc.contains("flag inappropriate")) {
                installPlaceholderGlyph(image, "report");
                return true;
            }
            if (desc.startsWith("like this ")) {
                installPlaceholderGlyph(image, "like");
                return true;
            }
            if (desc.startsWith("dislike this ")) {
                installPlaceholderGlyph(image, "dislike");
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean styleSpecialSheetImageView(ImageView image,
                                                      int accent, int text,
                                                      int background) {
        try {
            if (image == null) return false;
            if (!isInBottomSheet(image)) return false;
            int w = image.getWidth();
            int h = image.getHeight();
            if (w <= 0 || h <= 0) return false;
            String desc = ancestorDescriptionLower(image);
            if (desc.length() == 0) return false;
            if (desc.contains("copy link")) {
                installForcedGlyph(image, "link");
                return true;
            }
            if (desc.contains("quick share")) {
                installForcedGlyph(image, "share");
                return true;
            }
            if (desc.equals("more") || desc.startsWith("more ")) {
                installForcedGlyph(image, "more");
                return true;
            }
            if (desc.contains("caption")) {
                installForcedGlyph(image, "captions");
                return true;
            }
            if (desc.contains("ambient mode")) {
                installForcedGlyph(image, "ambient");
                return true;
            }
            if (desc.contains("stable volume")) {
                installForcedGlyph(image, "volume");
                return true;
            }
            if (desc.contains("watch in vr") || desc.equals("vr")) {
                installForcedGlyph(image, "vr");
                return true;
            }
            if (w >= 120 && h >= 120 && w <= 220 && h <= 220) {
                applyShareIconClip(image);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void neutralizeImagePlaceholder(ImageView image, int accent,
                                                   int neutralColor) {
        try {
            if (ACTIVE_DARK_CUSTOM && clearNeutralIconPlate(image)) return;
            Drawable background = image.getBackground();
            if (background == null) return;
            String name = background.getClass().getSimpleName().toLowerCase(
                    java.util.Locale.ROOT);
            int color = getSurfaceDrawableColor(background);
            if (color == 0 && isSurfaceFillDrawable(background)) {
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
                if (ACTIVE_DARK_CUSTOM) {
                    try {
                        if (image.getBackgroundTintList() != null) {
                            image.setBackgroundTintList(null);
                        }
                    } catch (Throwable ignored) {
                    }
                }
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

    private static int dpPx(View view, float value) {
        float density = 3f;
        try {
            if (view != null && view.getResources() != null) {
                density = view.getResources().getDisplayMetrics().density;
            }
        } catch (Throwable ignored) {
        }
        return Math.max(1, Math.round(value * density));
    }

    private static boolean isStatsBoxLabel(String plain) {
        if (plain == null) return false;
        String l = plain.trim().toLowerCase(java.util.Locale.ROOT);
        return "like".equals(l) || "likes".equals(l)
                || "view".equals(l) || "views".equals(l)
                || "viewer".equals(l) || "viewers".equals(l)
                || "date".equals(l) || "uploaded".equals(l);
    }

    private static void forceTextDrawableColor(Object drawable, Object textObj,
                                               int color) {
        try {
            Object layoutObj = getFieldObject(drawable, "a");
            if (layoutObj instanceof android.text.Layout) {
                android.text.Layout layout = (android.text.Layout) layoutObj;
                android.text.TextPaint paint = layout.getPaint();
                if (paint != null && paint.getColor() != color) {
                    paint.setColor(color);
                }
            }
            if (textObj instanceof android.text.Spannable) {
                android.text.Spannable spannable =
                        (android.text.Spannable) textObj;
                android.text.style.ForegroundColorSpan[] spans = spannable.getSpans(
                        0, spannable.length(),
                        android.text.style.ForegroundColorSpan.class);
                if (spans != null) {
                    for (android.text.style.ForegroundColorSpan span : spans) {
                        if (span.getForegroundColor() == color) continue;
                        int start = spannable.getSpanStart(span);
                        int end = spannable.getSpanEnd(span);
                        int flags = spannable.getSpanFlags(span);
                        if (start <= end) {
                            spannable.setSpan(
                                    new android.text.style.ForegroundColorSpan(
                                            color), start, end, flags);
                            spannable.removeSpan(span);
                        }
                    }
                }
            }
            Object csl = getFieldObject(drawable, "g");
            if (csl instanceof android.content.res.ColorStateList) {
                if (((android.content.res.ColorStateList) csl)
                        .getDefaultColor() != color) {
                    setFieldObject(drawable, "g",
                            android.content.res.ColorStateList.valueOf(color));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void styleStatsBoxTexts(View view, int valueColor,
                                           int labelColor) {
        try {
            if (view == null) return;
            List<Drawable> found = new ArrayList<Drawable>();
            collectAllDrawables(view, found, 0);
            for (int i = 0; i < found.size(); i++) {
                Object drawable = found.get(i);
                Object textObj = getFieldObject(drawable, "f");
                Object layoutObj = getFieldObject(drawable, "a");
                if (!(textObj instanceof CharSequence)
                        && layoutObj instanceof android.text.Layout) {
                    textObj = ((android.text.Layout) layoutObj).getText();
                }
                if (!(textObj instanceof CharSequence)) continue;
                String plain = textObj.toString().trim();
                if (plain.length() == 0) continue;
                int color = isStatsBoxLabel(plain) ? labelColor : valueColor;
                forceTextDrawableColor(drawable, textObj, color);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void collectAllDrawables(Object obj, List<Drawable> out,
                                            int depth) {
        if (obj == null || depth > 3 || out.size() > 48) return;
        if (obj instanceof Drawable) {
            if (!out.contains(obj)) out.add((Drawable) obj);
        }
        if (!(obj instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) obj;
        if (isLithoHost(g)) {
            List<Object> mounts = componentHostMountItems(g);
            for (int i = 0; i < mounts.size() && i < 24; i++) {
                Object mount = mounts.get(i);
                if (mount == null) continue;
                Object direct = findMountedDrawable(mount);
                if (direct instanceof Drawable) {
                    Drawable d = (Drawable) direct;
                    if (!out.contains(d)) out.add(d);
                }
            }
        }
        for (int i = 0; i < g.getChildCount(); i++) {
            collectAllDrawables(g.getChildAt(i), out, depth + 1);
        }
    }

    private static Drawable applyInsetOutlinedBackground(View view, int fill,
                                                         int stroke,
                                                         int strokeWidthPx,
                                                         float radius,
                                                         int insetLeft,
                                                         int insetTop,
                                                         int insetRight,
                                                         int insetBottom) {
        if (view == null) return null;
        int key = fill ^ Integer.rotateLeft(stroke, 8)
                ^ (strokeWidthPx * 31) ^ Float.floatToIntBits(radius)
                ^ (insetLeft * 131) ^ (insetTop * 137)
                ^ (insetRight * 139) ^ (insetBottom * 149);
        Integer previous = UI_OUTLINE_LAST.get(view);
        Drawable existing = UI_APPLIED_BG.get(view);
        if (previous != null && previous.intValue() == key
                && existing != null && view.getBackground() == existing) {
            return existing;
        }
        try {
            GradientDrawable drawable = new GradientDrawable();
            drawable.setShape(GradientDrawable.RECTANGLE);
            drawable.setColor(fill);
            drawable.setCornerRadius(radius);
            if (strokeWidthPx > 0) {
                drawable.setStroke(strokeWidthPx, stroke);
            }
            android.graphics.drawable.InsetDrawable inset =
                    new android.graphics.drawable.InsetDrawable(drawable,
                            insetLeft, insetTop, insetRight, insetBottom);
            int pl = view.getPaddingLeft();
            int pt = view.getPaddingTop();
            int pr = view.getPaddingRight();
            int pb = view.getPaddingBottom();
            view.setBackground(inset);
            if (view.getPaddingLeft() != pl || view.getPaddingTop() != pt
                    || view.getPaddingRight() != pr
                    || view.getPaddingBottom() != pb) {
                view.setPadding(pl, pt, pr, pb);
            }
            UI_APPLIED_BG.put(view, inset);
            UI_LAST_BG.put(view, Integer.valueOf(fill));
            UI_OUTLINE_LAST.put(view, Integer.valueOf(key));
            return inset;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Drawable applyOutlinedBackground(View view, int fill,
                                                   int stroke,
                                                   int strokeWidthPx,
                                                   float radius) {
        if (view == null) return null;
        int key = fill ^ Integer.rotateLeft(stroke, 8)
                ^ (strokeWidthPx * 31) ^ Float.floatToIntBits(radius);
        Integer previous = UI_OUTLINE_LAST.get(view);
        Drawable existing = UI_APPLIED_BG.get(view);
        if (previous != null && previous.intValue() == key
                && existing != null && view.getBackground() == existing) {
            return existing;
        }
        try {
            GradientDrawable drawable = new GradientDrawable();
            drawable.setShape(GradientDrawable.RECTANGLE);
            drawable.setColor(fill);
            drawable.setCornerRadius(radius);
            if (strokeWidthPx > 0) {
                drawable.setStroke(strokeWidthPx, stroke);
            }
            view.setBackground(drawable);
            UI_APPLIED_BG.put(view, drawable);
            UI_LAST_BG.put(view, Integer.valueOf(fill));
            UI_OUTLINE_LAST.put(view, Integer.valueOf(key));
            return drawable;
        } catch (Throwable ignored) {
            return null;
        }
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

    public static int getActiveTextColor() {
        return ACTIVE_TEXT;
    }

    public static int getActiveSubtleColor() {
        return ACTIVE_SUBTLE;
    }

    public static int getActiveElevatedSurfaceColor() {
        return ACTIVE_ELEVATED_SURFACE;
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
        ACTIVE_SURFACE = palette.length > 1 ? palette[1] : palette[0];
        ACTIVE_TEXT = palette[2];
        ACTIVE_ACCENT = palette[3];
        ACTIVE_SUBTLE = palette.length > 4 ? palette[4] : palette[2];
        if (ACTIVE_DARK_CUSTOM) {
            // Make cards, chips and input pills clearly distinct from pure
            // black custom-theme backgrounds, like stock YouTube dark surfaces.
            ACTIVE_ELEVATED_SURFACE = blendColor(ACTIVE_TEXT, ACTIVE_SURFACE, 0.10f);
            ACTIVE_BORDER = blendColor(ACTIVE_TEXT, ACTIVE_SURFACE, 0.28f);
        } else {
            ACTIVE_ELEVATED_SURFACE = ACTIVE_SURFACE;
            ACTIVE_BORDER = blendColor(ACTIVE_TEXT, ACTIVE_SURFACE, 0.22f);
        }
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
