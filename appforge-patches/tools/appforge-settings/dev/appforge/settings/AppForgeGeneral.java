package dev.appforge.settings;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runtime helpers for the ported General settings page.
 *
 * This is independent AppForge code inspired by the General layout, navigation
 * and start-page options offered by ReVanced Extended (see README Credits).
 * All behavior is driven by AppForge's own preference keys and stock YouTube
 * view/resource IDs; ReVanced code is not copied.
 */
public final class AppForgeGeneral {
    private static final String TAG = "AppForgeGeneral";
    private static final AtomicInteger FILTER_LOGS = new AtomicInteger();
    private static final AtomicInteger ACTION_LOGS = new AtomicInteger();

    private static final WeakHashMap<View, Boolean> TOOLBAR_MANAGED = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Boolean> PIVOT_BUTTON_MANAGED = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Boolean> PIVOT_LABEL_MANAGED = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Boolean> PIVOT_CONTAINER_MANAGED = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Boolean> PIVOT_SWAPPED = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Boolean> SPLASH_MANAGED = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Drawable> LOADING_ORIGINAL_BACKGROUNDS =
            new WeakHashMap<View, Drawable>();
    private static volatile long lastViewerDialogCheck;
    private static volatile int viewerWatcherState;
    private static final WeakHashMap<ImageView, ImageView.ScaleType> HEADER_SCALE_TYPES =
            new WeakHashMap<ImageView, ImageView.ScaleType>();

    private static final Object START_PAGE_LOCK = new Object();
    private static boolean startPageApplied;
    private static long lastStartPageUptime;

    private AppForgeGeneral() {
    }

    // ------------------------------------------------------------------
    // Custom filter (shared Elements/Litho component filter)
    // ------------------------------------------------------------------

    public static boolean isCustomFiltered(String identifier, String path) {
        try {
            if (!AppForgeSettings.isEnabled(AppForgeSettings.KEY_GENERAL_ENABLE_CUSTOM_FILTER)) {
                return false;
            }
            String source = AppForgeSettings.getString(AppForgeSettings.KEY_GENERAL_CUSTOM_FILTER, "");
            if (source == null || source.trim().isEmpty()) return false;
            String id = identifier == null ? "" : identifier;
            String p = path == null ? "" : path;
            if (id.isEmpty() && p.isEmpty()) return false;
            String[] lines = source.split("\\r?\\n");
            for (String line : lines) {
                String filter = line.trim();
                if (filter.isEmpty()) continue;
                if (p.contains(filter) || id.contains(filter)) {
                    logFilter("custom-filter", id, p);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Header logo
    // ------------------------------------------------------------------

    public static void applyHeaderDrawable(ImageView view, Drawable originalDoodle) {
        if (view == null) return;
        try {
            String style = AppForgeSettings.getString(
                    AppForgeSettings.KEY_GENERAL_HEADER_LOGO,
                    AppForgeSettings.HEADER_LOGO_DEFAULT);
            ImageView.ScaleType originalScale = HEADER_SCALE_TYPES.get(view);
            if (originalScale == null) {
                originalScale = view.getScaleType();
                if (originalScale != null) HEADER_SCALE_TYPES.put(view, originalScale);
            }
            if (!AppForgeSettings.HEADER_LOGO_DEFAULT.equals(style)) {
                Drawable selected = resolveHeaderLogo(view, style);
                if (selected != null) {
                    if (AppForgeSettings.HEADER_LOGO_APPFORGE.equals(style)
                            || AppForgeSettings.HEADER_LOGO_APPFORGE_MINIMAL.equals(style)) {
                        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                    } else if (originalScale != null) {
                        view.setScaleType(originalScale);
                    }
                    view.setImageDrawable(selected);
                    return;
                }
            }
            if (originalScale != null) view.setScaleType(originalScale);
            if (AppForgeSettings.isEnabled(AppForgeSettings.KEY_FEED_HIDE_YOUTUBE_DOODLES)) {
                Drawable regular = resolveWordmark(view, false);
                if (regular != null) {
                    view.setImageDrawable(regular);
                    return;
                }
            }
            view.setImageDrawable(originalDoodle);
        } catch (Throwable ignored) {
            try {
                view.setImageDrawable(originalDoodle);
            } catch (Throwable ignoredAgain) {
            }
        }
    }

    private static Drawable resolveHeaderLogo(ImageView view, String style) {
        if (AppForgeSettings.HEADER_LOGO_REGULAR.equals(style)) {
            return resolveWordmark(view, false);
        }
        if (AppForgeSettings.HEADER_LOGO_PREMIUM.equals(style)) {
            return resolveWordmark(view, true);
        }
        if (AppForgeSettings.HEADER_LOGO_APPFORGE.equals(style)) {
            return createTextLogo(view, false);
        }
        if (AppForgeSettings.HEADER_LOGO_APPFORGE_MINIMAL.equals(style)) {
            return createTextLogo(view, true);
        }
        return null;
    }

    private static Drawable resolveWordmark(ImageView view, boolean premium) {
        try {
            Resources resources = view.getResources();
            String pkg = view.getContext().getPackageName();
            boolean dark = (resources.getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            String[] names;
            if (premium) {
                names = dark
                        ? new String[] {
                            "yt_ringo2_premium_wordmark_header_dark",
                            "yt_premium_wordmark_header_dark"
                        }
                        : new String[] {
                            "yt_ringo2_premium_wordmark_header_light",
                            "yt_premium_wordmark_header_light"
                        };
            } else {
                names = dark
                        ? new String[] {
                            "yt_ringo2_wordmark_header_dark",
                            "yt_wordmark_header_dark"
                        }
                        : new String[] {
                            "yt_ringo2_wordmark_header_light",
                            "yt_wordmark_header_light"
                        };
            }
            for (String name : names) {
                int id = resources.getIdentifier(name, "drawable", pkg);
                if (id == 0) continue;
                Drawable drawable = resources.getDrawable(id);
                if (drawable != null) return drawable;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Drawable createTextLogo(ImageView view, boolean minimal) {
        try {
            Resources resources = view.getResources();
            boolean dark = (resources.getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            int color = dark ? 0xFFFFFFFF : 0xFF0F0F0F;
            String text = minimal ? "AF" : "AppForge";
            float density = resources.getDisplayMetrics().density;
            float textSize = (minimal ? 28f : 21f) * density;
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(color);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setTextSize(textSize);
            Paint.FontMetrics metrics = paint.getFontMetrics();
            float pad = 6f * density;
            int width = Math.max(1, (int) Math.ceil(paint.measureText(text) + pad * 2f));
            int height = Math.max(1, (int) Math.ceil(metrics.descent - metrics.ascent + pad));
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            canvas.drawText(text, pad, pad - metrics.ascent, paint);
            return new BitmapDrawable(resources, bitmap);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Window/status bar/loading screen and form factor
    // ------------------------------------------------------------------

    public static void applyWindowStyle(Activity activity, int background, int accent, int text) {
        if (activity == null) return;
        try {
            if (activity.getClass().getName().startsWith("dev.appforge.")) return;
            Window window = activity.getWindow();
            if (window == null) return;
            if (AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_DISABLE_TRANSLUCENT_STATUS_BAR)) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
                window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
                window.setStatusBarColor(background);
                View decor = window.getDecorView();
                if (decor != null) {
                    int flags = decor.getSystemUiVisibility();
                    int updated = flags & ~View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
                    if (updated != flags) decor.setSystemUiVisibility(updated);
                }
            }
            String splashStyle = AppForgeSettings.getString(
                    AppForgeSettings.KEY_GENERAL_SPLASH_SCREEN_STYLE,
                    AppForgeSettings.SPLASH_STYLE_COLOR);
            boolean gradient = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_ENABLE_GRADIENT_LOADING_SCREEN);
            if (!AppForgeSettings.SPLASH_STYLE_DISABLED.equals(splashStyle)
                    && (gradient || AppForgeSettings.SPLASH_STYLE_BLACK_AND_WHITE.equals(splashStyle))) {
                Drawable loading = buildLoadingBackground(background, accent, splashStyle, gradient);
                if (loading != null) window.setBackgroundDrawable(loading);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Drawable buildLoadingBackground(
            int background, int accent, String splashStyle, boolean gradient) {
        try {
            GradientDrawable drawable = new GradientDrawable();
            drawable.setOrientation(GradientDrawable.Orientation.TOP_BOTTOM);
            if (AppForgeSettings.SPLASH_STYLE_BLACK_AND_WHITE.equals(splashStyle)) {
                boolean light = isLight(background);
                if (gradient) {
                    drawable.setColors(light
                            ? new int[] { 0xFFFFFFFF, 0xFFBDBDBD }
                            : new int[] { 0xFF000000, 0xFF3A3A3A });
                } else {
                    drawable.setColor(light ? 0xFFFFFFFF : 0xFF000000);
                }
                return drawable;
            }
            // Splash style "Color": subtle theme background-to-accent gradient.
            int end = blend(accent, background, 0.28f);
            drawable.setColors(new int[] { background, end });
            return drawable;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void adjustConfiguration(Configuration config) {
        if (config == null) return;
        try {
            Configuration system = Resources.getSystem().getConfiguration();
            String factor = AppForgeSettings.getString(
                    AppForgeSettings.KEY_GENERAL_LAYOUT_FORM_FACTOR,
                    AppForgeSettings.FORM_FACTOR_DEFAULT);
            int baseSw = system.smallestScreenWidthDp;
            int baseLayout = system.screenLayout;
            int baseType = system.uiMode & Configuration.UI_MODE_TYPE_MASK;
            if (factor == null || factor.isEmpty()
                    || AppForgeSettings.FORM_FACTOR_DEFAULT.equals(factor)) {
                if (baseSw > 0) config.smallestScreenWidthDp = baseSw;
                config.screenLayout = (config.screenLayout
                        & ~Configuration.SCREENLAYOUT_SIZE_MASK)
                        | (baseLayout & Configuration.SCREENLAYOUT_SIZE_MASK);
                config.uiMode = (config.uiMode & ~Configuration.UI_MODE_TYPE_MASK) | baseType;
                return;
            }
            if (AppForgeSettings.FORM_FACTOR_PHONE.equals(factor)) {
                config.smallestScreenWidthDp = Math.min(baseSw > 0 ? baseSw : 360, 360);
                config.screenLayout = (config.screenLayout
                        & ~Configuration.SCREENLAYOUT_SIZE_MASK)
                        | Configuration.SCREENLAYOUT_SIZE_NORMAL;
                config.uiMode = (config.uiMode & ~Configuration.UI_MODE_TYPE_MASK)
                        | Configuration.UI_MODE_TYPE_NORMAL;
            } else if (AppForgeSettings.FORM_FACTOR_TABLET.equals(factor)) {
                config.smallestScreenWidthDp = Math.max(baseSw, 600);
                config.screenLayout = (config.screenLayout
                        & ~Configuration.SCREENLAYOUT_SIZE_MASK)
                        | Configuration.SCREENLAYOUT_SIZE_LARGE;
                config.uiMode = (config.uiMode & ~Configuration.UI_MODE_TYPE_MASK)
                        | Configuration.UI_MODE_TYPE_NORMAL;
            } else if (AppForgeSettings.FORM_FACTOR_AUTOMOTIVE.equals(factor)) {
                config.smallestScreenWidthDp = Math.max(baseSw, 600);
                config.screenLayout = (config.screenLayout
                        & ~Configuration.SCREENLAYOUT_SIZE_MASK)
                        | Configuration.SCREENLAYOUT_SIZE_LARGE;
                config.uiMode = (config.uiMode & ~Configuration.UI_MODE_TYPE_MASK)
                        | Configuration.UI_MODE_TYPE_CAR;
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Runtime UI pass: toolbar, navigation bar, splash view
    // ------------------------------------------------------------------

    public static void applyRuntimeUi(Activity activity, View decor,
                                      int accent, int text, int background) {
        if (activity == null || decor == null) return;
        try {
            if (activity.getClass().getName().startsWith("dev.appforge.")) return;
            applyToolbarButtons(activity, decor);
            applyPivotBar(findPivotBar(activity, decor));
            applySplashViewVisibility(activity, decor);
            applyLoadingScreenBackground(activity, decor, accent, background);
            watchViewerDiscretionDialog(decor);
        } catch (Throwable ignored) {
        }
    }

    private static void applyLoadingScreenBackground(Activity activity, View decor,
                                                     int accent, int background) {
        try {
            Resources resources = activity.getResources();
            int id = resources.getIdentifier(
                    "loading_layout", "id", activity.getPackageName());
            if (id == 0) return;
            View loading = decor.findViewById(id);
            if (loading == null) return;
            String style = AppForgeSettings.getString(
                    AppForgeSettings.KEY_GENERAL_SPLASH_SCREEN_STYLE,
                    AppForgeSettings.SPLASH_STYLE_COLOR);
            boolean gradient = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_ENABLE_GRADIENT_LOADING_SCREEN);
            if (AppForgeSettings.SPLASH_STYLE_DISABLED.equals(style)) {
                restoreLoadingBackgrounds();
                if (loading.getVisibility() != View.GONE) {
                    loading.setVisibility(View.GONE);
                    SPLASH_MANAGED.put(loading, Boolean.TRUE);
                }
                return;
            }
            if (Boolean.TRUE.equals(SPLASH_MANAGED.get(loading))) {
                if (loading.getVisibility() != View.VISIBLE) loading.setVisibility(View.VISIBLE);
                SPLASH_MANAGED.remove(loading);
            }
            boolean loadingVisible = loading != null
                    && loading.getVisibility() == View.VISIBLE && loading.getWidth() > 0;
            if (gradient || AppForgeSettings.SPLASH_STYLE_BLACK_AND_WHITE.equals(style)) {
                Drawable loadingDrawable = buildLoadingBackground(
                        background, accent, style, gradient);
                if (loadingDrawable != null) {
                    applyLoadingDrawable(loading, loadingDrawable);
                    if (loadingVisible) {
                        applyLoadingDrawable(decor, loadingDrawable, false);
                    } else {
                        restoreLoadingBackgrounds();
                        applyLoadingDrawable(loading, loadingDrawable);
                    }
                }
            } else {
                restoreLoadingBackgrounds();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applyLoadingDrawable(View view, Drawable drawable) {
        applyLoadingDrawable(view, drawable, true);
    }

    private static void applyLoadingDrawable(View view, Drawable drawable, boolean recurse) {
        if (view == null || drawable == null) return;
        try {
            if (view instanceof ViewGroup) {
                if (!LOADING_ORIGINAL_BACKGROUNDS.containsKey(view)) {
                    LOADING_ORIGINAL_BACKGROUNDS.put(view, view.getBackground());
                }
                view.setBackgroundDrawable(drawable);
                if (!recurse) return;
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    applyLoadingDrawable(group.getChildAt(i), drawable, true);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restoreLoadingBackgrounds() {
        try {
            if (LOADING_ORIGINAL_BACKGROUNDS.isEmpty()) return;
            List<View> views = new ArrayList<View>(LOADING_ORIGINAL_BACKGROUNDS.keySet());
            for (View view : views) {
                if (view == null) continue;
                view.setBackgroundDrawable(LOADING_ORIGINAL_BACKGROUNDS.get(view));
            }
            LOADING_ORIGINAL_BACKGROUNDS.clear();
        } catch (Throwable ignored) {
        }
    }

    private static void watchViewerDiscretionDialog(View activityDecor) {
        try {
            if (!AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_REMOVE_VIEWER_DISCRETION_DIALOG)) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (now - lastViewerDialogCheck < 500L) return;
            lastViewerDialogCheck = now;
            Class<?> globalClass = Class.forName("android.view.WindowManagerGlobal");
            Method getInstance = globalClass.getMethod("getInstance");
            Object instance = getInstance.invoke(null);
            Field viewsField = globalClass.getDeclaredField("mViews");
            viewsField.setAccessible(true);
            Object value = viewsField.get(instance);
            if (!(value instanceof List)) return;
            if (viewerWatcherState == 0) {
                viewerWatcherState = 1;
                logAction("Viewer discretion watcher active");
            }
            List<?> roots = new ArrayList<Object>((List<?>) value);
            for (Object item : roots) {
                if (!(item instanceof View)) continue;
                View root = (View) item;
                if (root == activityDecor) continue;
                if (acceptViewerDiscretionRoot(root)) return;
            }
        } catch (Throwable error) {
            if (viewerWatcherState == 0) {
                viewerWatcherState = -1;
                logAction("Viewer discretion watcher unavailable: " + error);
            }
        }
    }

    private static boolean acceptViewerDiscretionRoot(View root) {
        try {
            StringBuilder text = new StringBuilder();
            List<View> clickable = new ArrayList<View>();
            collectDialogText(root, text, clickable);
            String value = text.toString().toLowerCase(Locale.ROOT);
            boolean matches = value.contains("discretion")
                    || (value.contains("inappropriate") && value.contains("video"))
                    || value.contains("age-restricted")
                    || value.contains("age restricted")
                    || value.contains("not suitable for some users")
                    || value.contains("mature content");
            if (!matches) return false;
            for (View candidate : clickable) {
                CharSequence label = candidate instanceof TextView
                        ? ((TextView) candidate).getText() : null;
                if (label == null) label = candidate.getContentDescription();
                if (label == null) continue;
                String button = label.toString().trim().toLowerCase(Locale.ROOT);
                if (button.equals("i understand")
                        || button.equals("continue")
                        || button.equals("accept")
                        || button.equals("i agree")
                        || button.equals("got it")
                        || button.equals("ok")
                        || button.equals("okay")) {
                    candidate.performClick();
                    logAction("Accepted viewer discretion dialog");
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void collectDialogText(View view, StringBuilder text,
                                          List<View> clickable) {
        if (view == null) return;
        if (view instanceof TextView) {
            CharSequence value = ((TextView) view).getText();
            if (value != null) text.append(' ').append(value);
        }
        if (view.isClickable() && !(view instanceof ViewGroup)) clickable.add(view);
        else if (view.isClickable() && view instanceof TextView) clickable.add(view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectDialogText(group.getChildAt(i), text, clickable);
            }
        }
    }

    private static void applySplashViewVisibility(Activity activity, View decor) {
        try {
            Resources resources = activity.getResources();
            String pkg = activity.getPackageName();
            int id = resources.getIdentifier("splash_animation", "id", pkg);
            if (id == 0) return;
            View splash = decor.findViewById(id);
            if (splash == null) return;
            boolean hide = AppForgeSettings.SPLASH_STYLE_DISABLED.equals(
                    AppForgeSettings.getString(
                            AppForgeSettings.KEY_GENERAL_SPLASH_SCREEN_STYLE,
                            AppForgeSettings.SPLASH_STYLE_COLOR));
            if (hide) {
                if (splash.getVisibility() != View.GONE) {
                    splash.setVisibility(View.GONE);
                    SPLASH_MANAGED.put(splash, Boolean.TRUE);
                }
            } else if (Boolean.TRUE.equals(SPLASH_MANAGED.get(splash))) {
                if (splash.getVisibility() != View.VISIBLE) splash.setVisibility(View.VISIBLE);
                SPLASH_MANAGED.remove(splash);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applyToolbarButtons(Activity activity, View decor) {
        boolean hideCreate = AppForgeSettings.isEnabled(
                AppForgeSettings.KEY_GENERAL_TOOLBAR_HIDE_CREATE);
        boolean hideNotifications = AppForgeSettings.isEnabled(
                AppForgeSettings.KEY_GENERAL_TOOLBAR_HIDE_NOTIFICATIONS);
        boolean hideSearch = AppForgeSettings.isEnabled(
                AppForgeSettings.KEY_GENERAL_TOOLBAR_HIDE_SEARCH);
        if (!hideCreate && !hideNotifications && !hideSearch
                && TOOLBAR_MANAGED.isEmpty()) {
            return;
        }
        try {
            Resources resources = activity.getResources();
            int toolbarId = resources.getIdentifier("toolbar", "id", activity.getPackageName());
            if (toolbarId == 0) return;
            View toolbar = decor.findViewById(toolbarId);
            if (toolbar instanceof ViewGroup) {
                walkToolbarActions((ViewGroup) toolbar, hideCreate, hideNotifications, hideSearch);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void walkToolbarActions(ViewGroup group, boolean hideCreate,
                                           boolean hideNotifications, boolean hideSearch) {
        for (int index = 0; index < group.getChildCount(); index++) {
            View child = group.getChildAt(index);
            CharSequence description = child.getContentDescription();
            if (description != null) {
                String value = description.toString().trim().toLowerCase(Locale.ROOT);
                Boolean hide = null;
                if (value.equals("search") || value.equals("search youtube")) {
                    hide = hideSearch;
                } else if (value.equals("notifications") || value.startsWith("notification")) {
                    hide = hideNotifications;
                } else if (value.equals("create") || value.startsWith("create ")
                        || value.equals("upload") || value.contains("create a short")) {
                    hide = hideCreate;
                }
                if (hide != null) {
                    setToolbarActionHidden(child, hide.booleanValue());
                }
            }
            if (child instanceof ViewGroup) {
                walkToolbarActions((ViewGroup) child, hideCreate, hideNotifications, hideSearch);
            }
        }
    }

    private static void setToolbarActionHidden(View actionView, boolean hide) {
        try {
            View container = actionView;
            ViewParent parent = container.getParent();
            int depth = 0;
            while (parent instanceof View && depth < 8) {
                View parentView = (View) parent;
                String name = parentView.getClass().getName();
                if (name.contains("ActionMenuView")) {
                    if (Boolean.TRUE.equals(TOOLBAR_MANAGED.get(container))
                            || hide) {
                        if (hide) {
                            if (container.getVisibility() != View.GONE) {
                                container.setVisibility(View.GONE);
                            }
                            TOOLBAR_MANAGED.put(container, Boolean.TRUE);
                        } else {
                            if (container.getVisibility() != View.VISIBLE) {
                                container.setVisibility(View.VISIBLE);
                            }
                            TOOLBAR_MANAGED.remove(container);
                        }
                    }
                    return;
                }
                container = parentView;
                parent = parentView.getParent();
                depth++;
            }
            if (hide) {
                if (actionView.getVisibility() != View.GONE) actionView.setVisibility(View.GONE);
                TOOLBAR_MANAGED.put(actionView, Boolean.TRUE);
            } else if (Boolean.TRUE.equals(TOOLBAR_MANAGED.get(actionView))) {
                if (actionView.getVisibility() != View.VISIBLE) actionView.setVisibility(View.VISIBLE);
                TOOLBAR_MANAGED.remove(actionView);
            }
        } catch (Throwable ignored) {
        }
    }

    private static View findPivotBar(Activity activity, View decor) {
        try {
            Resources resources = activity.getResources();
            int id = resources.getIdentifier("pivot_bar", "id", activity.getPackageName());
            if (id != 0) {
                View pivot = activity.findViewById(id);
                if (pivot != null) return pivot;
                pivot = decor.findViewById(id);
                if (pivot != null) return pivot;
            }
            return findPivotBarByClass(decor);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static View findPivotBarByClass(View view) {
        if (view == null) return null;
        try {
            if (view.getClass().getName().endsWith("pivotbar.PivotBar")) return view;
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View found = findPivotBarByClass(group.getChildAt(i));
                    if (found != null) return found;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static void applyPivotBar(View pivotBar) {
        if (!(pivotBar instanceof ViewGroup)) return;
        try {
            boolean hideHome = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_NAV_HIDE_HOME);
            boolean hideShorts = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_NAV_HIDE_SHORTS);
            boolean hideCreate = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_NAV_HIDE_CREATE);
            boolean hideSubs = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_NAV_HIDE_SUBSCRIPTIONS);
            boolean hideNotifications = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_NAV_HIDE_NOTIFICATIONS);
            boolean switchCreate = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_NAV_SWITCH_CREATE_NOTIFICATIONS);
            boolean hideLabels = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_NAV_HIDE_LABELS);
            boolean narrow = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_NAV_NARROW_BUTTONS);

            ViewGroup container = findNavContainer((ViewGroup) pivotBar);
            if (container == null) return;
            List<View> buttons = new ArrayList<View>();
            collectTabs(container, buttons);
            if (buttons.isEmpty()) return;

            View createButton = null;
            View notificationsButton = null;
            for (View button : buttons) {
                String tab = identifyNavTab(button);
                boolean hide = false;
                if ("HOME".equals(tab)) hide = hideHome;
                else if ("SHORTS".equals(tab)) hide = hideShorts;
                else if ("CREATE".equals(tab)) hide = hideCreate;
                else if ("SUBSCRIPTIONS".equals(tab)) hide = hideSubs;
                else if ("NOTIFICATIONS".equals(tab)) hide = hideNotifications;
                if ("CREATE".equals(tab)) createButton = button;
                if ("NOTIFICATIONS".equals(tab)) notificationsButton = button;
                if (hide) {
                    if (button.getVisibility() != View.GONE) {
                        button.setVisibility(View.GONE);
                        logAction("Hidden navigation tab " + tab);
                    }
                    PIVOT_BUTTON_MANAGED.put(button, Boolean.TRUE);
                } else if (Boolean.TRUE.equals(PIVOT_BUTTON_MANAGED.get(button))) {
                    if (button.getVisibility() != View.VISIBLE) button.setVisibility(View.VISIBLE);
                    PIVOT_BUTTON_MANAGED.remove(button);
                }
                TextView label = findNavLabel(button);
                if (label != null) {
                    if (hideLabels) {
                        if (label.getVisibility() != View.GONE) {
                            label.setVisibility(View.GONE);
                            logAction("Hid navigation button labels");
                        }
                        PIVOT_LABEL_MANAGED.put(label, Boolean.TRUE);
                    } else if (Boolean.TRUE.equals(PIVOT_LABEL_MANAGED.get(label))) {
                        if (label.getVisibility() != View.VISIBLE) label.setVisibility(View.VISIBLE);
                        PIVOT_LABEL_MANAGED.remove(label);
                    }
                }
            }

            if (switchCreate && createButton != null && notificationsButton != null
                    && createButton != notificationsButton) {
                if (!Boolean.TRUE.equals(PIVOT_SWAPPED.get(createButton))) {
                    swapSiblings(createButton, notificationsButton);
                    PIVOT_SWAPPED.put(createButton, Boolean.TRUE);
                    PIVOT_SWAPPED.put(notificationsButton, Boolean.TRUE);
                }
            } else if (!switchCreate && createButton != null && notificationsButton != null
                    && Boolean.TRUE.equals(PIVOT_SWAPPED.get(createButton))) {
                swapSiblings(createButton, notificationsButton);
                PIVOT_SWAPPED.remove(createButton);
                PIVOT_SWAPPED.remove(notificationsButton);
            }

            applyNarrowButtons(container, buttons, narrow);
        } catch (Throwable ignored) {
        }
    }

    private static void collectTabs(ViewGroup container, List<View> output) {
        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child == null) continue;
            if (child.getContentDescription() != null || findNavLabel(child) != null) {
                output.add(child);
            }
        }
    }

    private static ViewGroup findNavContainer(ViewGroup pivotBar) {
        if (pivotBar.getChildCount() == 0) return pivotBar;
        for (int i = 0; i < pivotBar.getChildCount(); i++) {
            View child = pivotBar.getChildAt(i);
            if (child instanceof ViewGroup) {
                List<View> tabs = new ArrayList<View>();
                collectTabs((ViewGroup) child, tabs);
                if (!tabs.isEmpty()) return (ViewGroup) child;
            }
        }
        return pivotBar;
    }

    private static String identifyNavTab(View button) {
        String text = (contentDescription(button) + " " + childText(button))
                .toLowerCase(Locale.ROOT);
        if (text.contains("subscription")) return "SUBSCRIPTIONS";
        if (text.contains("shorts")) return "SHORTS";
        if (text.contains("home")) return "HOME";
        if (text.contains("create") || text.contains("upload")) return "CREATE";
        if (text.contains("notification")) return "NOTIFICATIONS";
        if (text.contains("explore")) return "EXPLORE";
        return null;
    }

    private static String contentDescription(View view) {
        try {
            CharSequence value = view.getContentDescription();
            return value == null ? "" : value.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String childText(View view) {
        StringBuilder value = new StringBuilder();
        collectText(view, value);
        return value.toString();
    }

    private static void collectText(View view, StringBuilder output) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null) output.append(' ').append(text);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collectText(group.getChildAt(i), output);
            }
        }
    }

    private static TextView findNavLabel(View button) {
        try {
            Resources resources = button.getResources();
            int id = resources.getIdentifier("text", "id", button.getContext().getPackageName());
            if (id != 0) {
                View view = button.findViewById(id);
                if (view instanceof TextView) return (TextView) view;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void swapSiblings(View first, View second) {
        try {
            if (!(first.getParent() instanceof ViewGroup)
                    || first.getParent() != second.getParent()) {
                return;
            }
            ViewGroup parent = (ViewGroup) first.getParent();
            int firstIndex = parent.indexOfChild(first);
            int secondIndex = parent.indexOfChild(second);
            if (firstIndex < 0 || secondIndex < 0 || firstIndex == secondIndex) return;
            List<View> children = new ArrayList<View>();
            for (int i = 0; i < parent.getChildCount(); i++) {
                children.add(parent.getChildAt(i));
            }
            children.set(firstIndex, second);
            children.set(secondIndex, first);
            parent.removeAllViews();
            for (View child : children) {
                parent.addView(child);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applyNarrowButtons(ViewGroup container, List<View> buttons,
                                           boolean narrow) {
        try {
            if (narrow) {
                int width = container.getWidth();
                if (width <= 0) {
                    width = container.getResources().getDisplayMetrics().widthPixels;
                }
                int target = Math.max(Math.round(84f
                        * container.getResources().getDisplayMetrics().density), width / 5);
                if (!(container instanceof LinearLayout)) return;
                ((LinearLayout) container).setGravity(Gravity.CENTER_HORIZONTAL);
                for (View button : buttons) {
                    ViewGroup.LayoutParams raw = button.getLayoutParams();
                    if (raw instanceof LinearLayout.LayoutParams) {
                        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
                        lp.width = target;
                        lp.weight = 0f;
                        button.setLayoutParams(lp);
                    }
                }
                if (!Boolean.TRUE.equals(PIVOT_CONTAINER_MANAGED.get(container))) {
                    logAction("Applied narrow navigation buttons");
                }
                PIVOT_CONTAINER_MANAGED.put(container, Boolean.TRUE);
            } else if (Boolean.TRUE.equals(PIVOT_CONTAINER_MANAGED.get(container))) {
                if (container instanceof LinearLayout) {
                    ((LinearLayout) container).setGravity(Gravity.NO_GRAVITY);
                }
                for (View button : buttons) {
                    ViewGroup.LayoutParams raw = button.getLayoutParams();
                    if (raw instanceof LinearLayout.LayoutParams) {
                        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) raw;
                        lp.width = 0;
                        lp.weight = 1f;
                        button.setLayoutParams(lp);
                    }
                }
                PIVOT_CONTAINER_MANAGED.remove(container);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Change start page
    // ------------------------------------------------------------------

    public static void onActivityResumed(Activity activity) {
        if (activity == null) return;
        try {
            if (!isYouTubeMainActivity(activity)) return;
            String page = AppForgeSettings.getString(
                    AppForgeSettings.KEY_GENERAL_START_PAGE,
                    AppForgeSettings.START_PAGE_DEFAULT);
            if (page == null || page.isEmpty()
                    || AppForgeSettings.START_PAGE_DEFAULT.equals(page)) {
                return;
            }
            boolean always = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_GENERAL_ALWAYS_CHANGE_START_PAGE);
            long now = SystemClock.uptimeMillis();
            synchronized (START_PAGE_LOCK) {
                if (!always && startPageApplied) return;
                if (always && lastStartPageUptime > 0
                        && now - lastStartPageUptime < 2000L) {
                    return;
                }
                startPageApplied = true;
                lastStartPageUptime = now;
            }
            String url = startPageUrl(page);
            if (url == null) return;
            logAction("Opening start page " + page);
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.setPackage(activity.getPackageName());
            activity.startActivity(intent);
        } catch (Throwable error) {
            logAction("Start page failed: " + error);
        }
    }

    private static boolean isYouTubeMainActivity(Activity activity) {
        try {
            if (activity.getClass().getName().startsWith("dev.appforge.")) return false;
            ComponentName component = activity.getComponentName();
            String name = activity.getClass().getName();
            if (component != null && component.getClassName() != null) {
                name = name + " " + component.getClassName();
            }
            return name.contains("watchwhile.MainActivity")
                    || name.contains("app.honeycomb.Shell")
                    || name.contains("application.Shell");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String startPageUrl(String page) {
        if (AppForgeSettings.START_PAGE_ALL_SUBSCRIPTIONS.equals(page)) {
            return "https://www.youtube.com/feed/channels";
        }
        if (AppForgeSettings.START_PAGE_BROWSE_CHANNELS.equals(page)) {
            return "https://www.youtube.com/feed/channels";
        }
        if (AppForgeSettings.START_PAGE_COURSES_LEARNING.equals(page)) {
            return "https://www.youtube.com/feed/courses";
        }
        if (AppForgeSettings.START_PAGE_EXPLORE.equals(page)) {
            return "https://www.youtube.com/feed/explore";
        }
        if (AppForgeSettings.START_PAGE_FASHION_BEAUTY.equals(page)) {
            return "https://www.youtube.com/feed/fashion_beauty";
        }
        if (AppForgeSettings.START_PAGE_GAMING.equals(page)) {
            return "https://www.youtube.com/gaming";
        }
        if (AppForgeSettings.START_PAGE_HISTORY.equals(page)) {
            return "https://www.youtube.com/feed/history";
        }
        if (AppForgeSettings.START_PAGE_LIBRARY.equals(page)) {
            return "https://www.youtube.com/feed/library";
        }
        if (AppForgeSettings.START_PAGE_LIKED_VIDEOS.equals(page)) {
            return "https://www.youtube.com/playlist?list=LL";
        }
        if (AppForgeSettings.START_PAGE_LIVE.equals(page)) {
            return "https://www.youtube.com/feed/live";
        }
        if (AppForgeSettings.START_PAGE_MOVIES.equals(page)) {
            return "https://www.youtube.com/feed/storefront";
        }
        if (AppForgeSettings.START_PAGE_NEWS.equals(page)) {
            return "https://www.youtube.com/feed/news";
        }
        if (AppForgeSettings.START_PAGE_NOTIFICATIONS.equals(page)) {
            return "https://www.youtube.com/feed/notifications";
        }
        if (AppForgeSettings.START_PAGE_PLAYLISTS.equals(page)) {
            return "https://www.youtube.com/feed/playlists";
        }
        if (AppForgeSettings.START_PAGE_SEARCH.equals(page)) {
            return "https://www.youtube.com/results?search_query=";
        }
        if (AppForgeSettings.START_PAGE_SHOPPING.equals(page)) {
            return "https://www.youtube.com/feed/shopping";
        }
        if (AppForgeSettings.START_PAGE_SHORTS.equals(page)) {
            return "https://www.youtube.com/shorts";
        }
        if (AppForgeSettings.START_PAGE_SPORTS.equals(page)) {
            return "https://www.youtube.com/feed/sports";
        }
        if (AppForgeSettings.START_PAGE_SUBSCRIPTIONS.equals(page)) {
            return "https://www.youtube.com/feed/subscriptions";
        }
        if (AppForgeSettings.START_PAGE_TRENDING.equals(page)) {
            return "https://www.youtube.com/feed/trending";
        }
        if (AppForgeSettings.START_PAGE_VIRTUAL_REALITY.equals(page)) {
            return "https://www.youtube.com/feed/vr";
        }
        if (AppForgeSettings.START_PAGE_WATCH_LATER.equals(page)) {
            return "https://www.youtube.com/playlist?list=WL";
        }
        if (AppForgeSettings.START_PAGE_YOUR_CLIPS.equals(page)) {
            return "https://www.youtube.com/feed/clips";
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static int blend(int foreground, int background, float amount) {
        int r = Math.round(((foreground >> 16) & 0xFF) * amount
                + ((background >> 16) & 0xFF) * (1f - amount));
        int g = Math.round(((foreground >> 8) & 0xFF) * amount
                + ((background >> 8) & 0xFF) * (1f - amount));
        int b = Math.round((foreground & 0xFF) * amount
                + (background & 0xFF) * (1f - amount));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static boolean isLight(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        return (r * 299 + g * 587 + b * 114) / 1000 >= 160;
    }

    private static void logFilter(String kind, String id, String path) {
        int index = FILTER_LOGS.incrementAndGet();
        if (index > 120) return;
        try {
            AppForgeLog.info(TAG, "Filtered general-" + kind + " id=" + preview(id)
                    + " path=" + preview(path));
        } catch (Throwable ignored) {
        }
    }

    private static void logAction(String message) {
        int index = ACTION_LOGS.incrementAndGet();
        if (index > 120) return;
        try {
            AppForgeLog.info(TAG, message);
        } catch (Throwable ignored) {
        }
    }

    private static String preview(String value) {
        if (value == null) return "";
        return value.length() > 180 ? value.substring(0, 180) : value;
    }
}
