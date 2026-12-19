package dev.appforge.settings;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;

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
    private static final int MCC_BASE = 900;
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
     * Rebuilds the Activity's theme from scratch with the selected style so
     * stale attributes (for example the light windowBackground) cannot leak in.
     */
    private static void applyMappedTheme(Activity activity, int styleResId) {
        try {
            Resources.Theme theme = activity.getTheme();
            Resources.Theme fresh = activity.getResources().newTheme();
            theme.setTo(fresh);
            theme.applyStyle(styleResId, true);
        } catch (Throwable ignored) {
        }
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
        if (mappedStyle != null) {
            int updatedStyle = adjustThemeResId(mappedStyle);
            if (updatedStyle != 0) MAPPED_STYLE.put(activity, updatedStyle);
            applyMappedTheme(activity, updatedStyle != 0 ? updatedStyle : mappedStyle);
        }
        APPLIED.put(activity, id);
    }

    public static void applyToContext(Context context) {
        if (context == null) return;
        ThemeInfo theme = findTheme(context, selectedThemeId(context));
        applyConfig(context.getResources(), theme);
    }

    private static void applyConfig(Resources resources, ThemeInfo theme) {
        if (resources == null) return;
        try {
            Configuration current = resources.getConfiguration();
            Configuration config = new Configuration(current);
            if (theme == null) {
                config.mcc = 0;
                config.mnc = 0;
            } else {
                config.mcc = MCC_BASE + theme.id;
                config.mnc = 0;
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
            resources.updateConfiguration(config, resources.getDisplayMetrics());
        } catch (Throwable ignored) {
        }
    }

    /** Called by Application lifecycle callbacks when an Activity resumes. */
    public static boolean handleActivityResumed(Activity activity) {
        if (activity == null) return false;
        int selected = selectedThemeId(activity);
        Integer applied = APPLIED.get(activity);
        if (applied != null && applied == selected) return false;
        applyToActivity(activity);
        return true;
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
