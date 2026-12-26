package dev.appforge.settings;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runtime helper for the ported Seekbar settings page.
 *
 * Provides seekbar/timestamp hiding, best-effort fullscreen seekbar scaling and
 * tap/slide-to-seek gesture handling. Independent AppForge implementation
 * inspired by ReVanced Extended's Seekbar options; no ReVanced code is copied.
 */
public final class AppForgeSeekbar {
    private static final String TAG = "AppForgeSeekbar";
    private static final AtomicInteger ACTION_LOGS = new AtomicInteger();

    private static final WeakHashMap<View, Boolean> HIDDEN_BY_US =
            new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Float> ORIGINAL_SCALE_Y =
            new WeakHashMap<View, Float>();
    private static final WeakHashMap<View, Drawable> TINTED_BACKGROUNDS =
            new WeakHashMap<View, Drawable>();
    private static final WeakHashMap<Object, Integer> ORIGINAL_PAINT_COLORS =
            new WeakHashMap<Object, Integer>();
    private static final WeakHashMap<View, String> TINT_SIGNATURES =
            new WeakHashMap<View, String>();

    private static volatile boolean gestureActive;
    private static volatile long gestureDurationMs;
    private static volatile float gestureLeft;
    private static volatile float gestureWidth;
    private static volatile long lastSeekTime;
    private static volatile WeakReference<Activity> activeActivityRef;
    private static volatile boolean preciseGuardActive;
    private static volatile float preciseDownX;
    private static volatile float preciseDownY;

    private AppForgeSeekbar() {
    }

    // ------------------------------------------------------------------
    // Touch handling: Enable tap to seek / Enable slide to seek
    // ------------------------------------------------------------------

    /** Hooked before YouTube's player touch dispatcher. */
    public static boolean onTouchEvent(MotionEvent event) {
        if (event == null) return false;
        try {
            Activity activity = AppForgeSettings.getCurrentActivity();
            if (activity != null && preciseSeekingDisabled()) {
                int guardAction = event.getActionMasked();
                if (guardAction == MotionEvent.ACTION_DOWN) {
                    preciseGuardActive = false;
                    if (isPlayerUiActive(activity) && isFullscreenActive(activity)) {
                        Rect rect = findTimeBarRect(activity);
                        if (rect != null) {
                            float pad = 28f * activity.getResources().getDisplayMetrics().density;
                            float gx = event.getRawX();
                            float gy = event.getRawY();
                            if (gx >= rect.left - pad && gx <= rect.right + pad
                                    && gy >= rect.top - pad && gy <= rect.bottom + pad) {
                                preciseGuardActive = true;
                                preciseDownX = gx;
                                preciseDownY = gy;
                            }
                        }
                    }
                } else if (guardAction == MotionEvent.ACTION_MOVE && preciseGuardActive) {
                    float dx = event.getRawX() - preciseDownX;
                    float dy = event.getRawY() - preciseDownY;
                    float threshold = 28f
                            * activity.getResources().getDisplayMetrics().density;
                    if (dy < -threshold && Math.abs(dy) > Math.abs(dx) * 1.1f) {
                        logAction("Blocked pull-up precise seeking gesture");
                        return true;
                    }
                } else if (guardAction == MotionEvent.ACTION_UP
                        || guardAction == MotionEvent.ACTION_CANCEL) {
                    if (preciseGuardActive) {
                        preciseGuardActive = false;
                        return false;
                    }
                }
            }
            if (!tapToSeekEnabled() && !slideToSeekEnabled()) {
                gestureActive = false;
                return false;
            }
            if (activity == null) return false;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                if (!isPlayerUiActive(activity)) return false;
                if (!isFullscreenActive(activity)) return false;
                Rect rect = findTimeBarRect(activity);
                if (rect == null) return false;
                float x = event.getRawX();
                float y = event.getRawY();
                float pad = 24f * activity.getResources().getDisplayMetrics().density;
                if (x < rect.left - pad || x > rect.right + pad
                        || y < rect.top - pad || y > rect.bottom + pad) {
                    return false;
                }
                long duration = findDurationMs(activity);
                if (duration <= 0L) return false;
                gestureDurationMs = duration;
                gestureLeft = rect.left;
                gestureWidth = Math.max(1f, rect.width());
                gestureActive = true;
                activeActivityRef = new WeakReference<Activity>(activity);
                lastSeekTime = 0L;
                if (slideToSeekEnabled()) {
                    seekToFraction(activity, event.getRawX());
                }
                return true;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                if (!gestureActive) return false;
                if (slideToSeekEnabled()) {
                    seekToFraction(activity, event.getRawX());
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (!gestureActive) return false;
                boolean wasTap = action == MotionEvent.ACTION_UP;
                if (wasTap && tapToSeekEnabled() && !slideToSeekEnabled()) {
                    seekToFraction(activity, event.getRawX());
                } else if (wasTap && slideToSeekEnabled()) {
                    seekToFraction(activity, event.getRawX());
                }
                gestureActive = false;
                return true;
            }
        } catch (Throwable error) {
            logAction("touch error: " + error);
        }
        return false;
    }

    private static void seekToFraction(Activity activity, float rawX) {
        long now = SystemClock.uptimeMillis();
        if (now - lastSeekTime < 100L && now != 0L) return;
        lastSeekTime = now;
        float fraction = (rawX - gestureLeft) / gestureWidth;
        if (fraction < 0f) fraction = 0f;
        if (fraction > 1f) fraction = 1f;
        long targetMs = Math.round(gestureDurationMs * fraction);
        boolean ok = AppForgePlayer.seekPlayerToMs(targetMs);
        if (ok) {
            logAction("Seekbar seek to " + targetMs + "ms ("
                    + Math.round(fraction * 100f) + "%)");
        }
    }

    private static boolean tapToSeekEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_SEEKBAR_ENABLE_TAP_TO_SEEK);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean slideToSeekEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_SEEKBAR_ENABLE_SLIDE_TO_SEEK);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean preciseSeekingDisabled() {
        try {
            return AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SEEKBAR_DISABLE_PRECISE_SEEKING);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isPlayerUiActive(Activity activity) {
        try {
            int id = activity.getResources().getIdentifier(
                    "watch_player", "id", activity.getPackageName());
            if (id == 0) return false;
            View player = activity.findViewById(id);
            return player != null && player.getVisibility() == View.VISIBLE
                    && player.getWidth() > 0 && player.getHeight() > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isFullscreenActive(Activity activity) {
        try {
            if (activity == null || activity.getWindow() == null) return false;
            View decor = activity.getWindow().getDecorView();
            if (decor == null) return false;
            int dw = decor.getWidth();
            int dh = decor.getHeight();
            if (dw <= 0 || dh <= 0) return false;
            int id = activity.getResources().getIdentifier(
                    "watch_player", "id", activity.getPackageName());
            if (id != 0) {
                View player = activity.findViewById(id);
                if (player != null && player.getVisibility() == View.VISIBLE
                        && player.getWidth() >= dw * 0.90f
                        && player.getHeight() >= dh * 0.55f) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static Rect findTimeBarRect(Activity activity) {
        try {
            String[] ids = new String[] {
                    "watch_while_time_bar_view",
                    "watch_while_time_bar_view_overlay",
                    "floaty_bar_time_bar_view"
            };
            for (String name : ids) {
                int id = activity.getResources().getIdentifier(
                        name, "id", activity.getPackageName());
                if (id == 0) continue;
                View wrapper = activity.findViewById(id);
                if (wrapper == null || wrapper.getWidth() <= 0) continue;
                Rect rect = findSeekbarChildRect(wrapper);
                if (rect != null) return rect;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Rect findSeekbarChildRect(View wrapper) {
        try {
            View best = null;
            int bestWidth = 0;
            if (wrapper instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) wrapper;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    if (child == null || child.getVisibility() != View.VISIBLE) continue;
                    if (child.getWidth() >= wrapper.getWidth() * 0.60f
                            && child.getHeight() > 0
                            && child.getHeight() <= wrapper.getHeight() * 0.70f
                            && child.getWidth() > bestWidth) {
                        best = child;
                        bestWidth = child.getWidth();
                    }
                }
            }
            if (best == null) return null;
            int[] location = new int[2];
            best.getLocationOnScreen(location);
            return new Rect(location[0], location[1],
                    location[0] + best.getWidth(), location[1] + best.getHeight());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static long findDurationMs(Activity activity) {
        try {
            int id = activity.getResources().getIdentifier(
                    "time_bar_total_time", "id", activity.getPackageName());
            if (id != 0) {
                View v = activity.findViewById(id);
                if (v instanceof TextView) {
                    CharSequence text = ((TextView) v).getText();
                    if (text != null) {
                        long parsed = parseTimeMs(text.toString());
                        if (parsed > 0L) return parsed;
                    }
                }
            }
            long duration = AppForgePlayer.playbackDurationMsQuiet();
            return duration > 1000L ? duration : 0L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static long parseTimeMs(String value) {
        if (value == null) return 0L;
        String text = value.trim();
        if (text.isEmpty()) return 0L;
        int slash = text.lastIndexOf('/');
        if (slash >= 0 && slash + 1 < text.length()) {
            text = text.substring(slash + 1).trim();
        }
        // Keep only the final time token (e.g. "3:33" from "1:20 / 3:33").
        String[] tokens = text.split("\\s+");
        for (int i = tokens.length - 1; i >= 0; i--) {
            String token = tokens[i].trim();
            if (token.matches("\\d+(?::\\d+){1,2}")) {
                text = token;
                break;
            }
        }
        String[] parts = text.split(":");
        try {
            long seconds = 0L;
            for (String part : parts) {
                if (part.isEmpty()) return 0L;
                seconds = seconds * 60L + Long.parseLong(part);
            }
            return seconds * 1000L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    // ------------------------------------------------------------------
    // View runtime pass (called from AppForgeTheme)
    // ------------------------------------------------------------------

    public static void applyRuntimeUi(Activity activity, View decor) {
        if (activity == null || decor == null) return;
        try {
            boolean hideSeekbar = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SEEKBAR_HIDE_PLAYER_SEEKBAR);
            boolean hideThumbSeekbar = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SEEKBAR_HIDE_THUMBNAILS_SEEKBAR);
            boolean hideTimestamp = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SEEKBAR_HIDE_TIMESTAMP);
            boolean large = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SEEKBAR_ENABLE_LARGE_FULLSCREEN);
            boolean customColor = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SEEKBAR_ENABLE_CUSTOM_COLOR);

            if (hideSeekbar) {
                hideById(activity, decor, "watch_while_time_bar_view");
            } else if (HIDDEN_BY_US.containsKey(findById(activity, decor,
                    "watch_while_time_bar_view"))) {
                restoreById(activity, decor, "watch_while_time_bar_view");
            }
            if (hideThumbSeekbar) {
                hideById(activity, decor, "watch_while_time_bar_view_overlay");
            } else if (HIDDEN_BY_US.containsKey(findById(activity, decor,
                    "watch_while_time_bar_view_overlay"))) {
                restoreById(activity, decor, "watch_while_time_bar_view_overlay");
            }
            if (hideTimestamp) {
                hideById(activity, decor, "time_bar_current_time");
                hideById(activity, decor, "time_bar_total_time");
            } else {
                restoreById(activity, decor, "time_bar_current_time");
                restoreById(activity, decor, "time_bar_total_time");
            }
            View wrapper = findById(activity, decor, "watch_while_time_bar_view");
            if (wrapper != null) {
                View bar = findSeekbarChild(wrapper);
                if (bar != null) {
                    if (large && isFullscreenActive(activity)) {
                        Float original = ORIGINAL_SCALE_Y.get(bar);
                        if (original == null) {
                            original = bar.getScaleY();
                            ORIGINAL_SCALE_Y.put(bar, original);
                        }
                        bar.setPivotY(bar.getHeight());
                        bar.setScaleY(1.6f);
                    } else if (ORIGINAL_SCALE_Y.containsKey(bar)) {
                        Float original = ORIGINAL_SCALE_Y.remove(bar);
                        if (original != null) bar.setScaleY(original);
                    }
                }
                if (customColor) {
                    if (bar != null) tintSeekbar(bar);
                    tintCustomTimeBar(wrapper, bar);
                } else {
                    restoreCustomTimeBar();
                }
            } else {
                restoreCustomTimeBar();
            }
        } catch (Throwable ignored) {
        }
    }

    private static View findSeekbarChild(View wrapper) {
        try {
            if (!(wrapper instanceof ViewGroup)) return wrapper;
            ViewGroup group = (ViewGroup) wrapper;
            View best = null;
            int bestWidth = 0;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child == null || child.getVisibility() != View.VISIBLE) continue;
                if (child.getWidth() >= wrapper.getWidth() * 0.60f
                        && child.getHeight() > 0
                        && child.getHeight() <= wrapper.getHeight() * 0.70f
                        && child.getWidth() > bestWidth) {
                    best = child;
                    bestWidth = child.getWidth();
                }
            }
            return best;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void tintSeekbar(View bar) {
        try {
            int color = parseColor(AppForgeSettings.getString(
                    AppForgeSettings.KEY_SEEKBAR_CUSTOM_COLOR, "#FFFF0000"),
                    0xFFFF0000);
            int accent = parseColor(AppForgeSettings.getString(
                    AppForgeSettings.KEY_SEEKBAR_CUSTOM_ACCENT_COLOR, "#FFFF0000"),
                    0xFFFF0000);
            if (bar instanceof ProgressBar) {
                ((ProgressBar) bar).setProgressTintList(
                        android.content.res.ColorStateList.valueOf(color));
                ((ProgressBar) bar).setProgressBackgroundTintList(
                        android.content.res.ColorStateList.valueOf(accent));
            }
            Drawable background = bar.getBackground();
            if (background != null) {
                Drawable stored = TINTED_BACKGROUNDS.get(bar);
                if (stored != background) {
                    background = background.mutate();
                    TINTED_BACKGROUNDS.put(bar, background);
                }
                background.setColorFilter(color, PorterDuff.Mode.SRC_IN);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Tints YouTube's custom-drawn InlineTimeBar view (obfuscated `iuu` on
     * 21.23.485) by recoloring the Paint objects held in its `Liuv` palette.
     */
    private static void tintCustomTimeBar(View wrapper, View bar) {
        try {
            int mainColor = parseColor(AppForgeSettings.getString(
                    AppForgeSettings.KEY_SEEKBAR_CUSTOM_COLOR, "#FFFF0000"),
                    0xFFFF0000);
            int accentColor = parseColor(AppForgeSettings.getString(
                    AppForgeSettings.KEY_SEEKBAR_CUSTOM_ACCENT_COLOR, "#FFFF0000"),
                    0xFFFF0000);
            View target = findCustomTimeBarView(wrapper, bar);
            if (target == null) return;
            Object palette = findTimeBarPalette(target);
            if (palette == null) return;
            String signature = mainColor + ":" + accentColor;
            if (signature.equals(TINT_SIGNATURES.get(target))) return;
            String[] mainPaints = new String[] { "a", "b", "c", "d" };
            String[] accentPaints = new String[] { "e", "f", "g", "h", "i", "l" };
            for (String name : mainPaints) {
                tintPaintField(palette, name, mainColor);
            }
            for (String name : accentPaints) {
                tintPaintField(palette, name, accentColor);
            }
            // Rounded progress bar renderer (Kdc.a paint).
            Object renderer = getFieldObject(palette, "z");
            if (renderer != null) tintPaintField(renderer, "a", mainColor);
            TINT_SIGNATURES.put(target, signature);
            target.invalidate();
            logAction("Tinted custom timebar main=" + Integer.toHexString(mainColor)
                    + " accent=" + Integer.toHexString(accentColor));
        } catch (Throwable ignored) {
        }
    }

    private static View findCustomTimeBarView(View wrapper, View bar) {
        if (isCustomTimeBar(bar)) return bar;
        if (isCustomTimeBar(wrapper)) return wrapper;
        if (wrapper instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) wrapper;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (isCustomTimeBar(child)) return child;
            }
        }
        return null;
    }

    private static boolean isCustomTimeBar(View view) {
        if (view == null) return false;
        String name = view.getClass().getName();
        if (name.endsWith(".iuu") || "iuu".equals(name)) return true;
        return getFieldObject(view, "c") != null
                && getFieldObject(view, "h") != null;
    }

    private static Object findTimeBarPalette(View view) {
        Object direct = getFieldObject(view, "c");
        if (direct != null && hasField(direct, "a")) return direct;
        Object holder = getFieldObject(view, "h");
        if (holder != null) {
            Object nested = getFieldObject(holder, "a");
            if (nested != null && hasField(nested, "a")) return nested;
        }
        return direct;
    }

    private static void tintPaintField(Object target, String fieldName, int color) {
        try {
            Object value = getFieldObject(target, fieldName);
            if (!(value instanceof android.graphics.Paint)) return;
            android.graphics.Paint paint = (android.graphics.Paint) value;
            Integer original = ORIGINAL_PAINT_COLORS.get(paint);
            if (original == null) {
                original = paint.getColor();
                ORIGINAL_PAINT_COLORS.put(paint, original);
            }
            if (paint.getColor() != color) paint.setColor(color);
        } catch (Throwable ignored) {
        }
    }

    private static void restoreCustomTimeBar() {
        try {
            if (ORIGINAL_PAINT_COLORS.isEmpty() && TINT_SIGNATURES.isEmpty()) return;
            List<Object> paints = new ArrayList<Object>(ORIGINAL_PAINT_COLORS.keySet());
            for (Object key : paints) {
                if (!(key instanceof android.graphics.Paint)) continue;
                Integer original = ORIGINAL_PAINT_COLORS.remove(key);
                if (original != null) ((android.graphics.Paint) key).setColor(original);
            }
            TINT_SIGNATURES.clear();
        } catch (Throwable ignored) {
        }
    }

    private static boolean hasField(Object target, String name) {
        return findField(target, name) != null;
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

    private static int parseColor(String value, int fallback) {
        try {
            if (value == null) return fallback;
            String text = value.trim();
            if (text.isEmpty()) return fallback;
            if (!text.startsWith("#")) text = "#" + text;
            return Color.parseColor(text);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static View findById(Activity activity, View decor, String name) {
        try {
            int id = activity.getResources().getIdentifier(name, "id", activity.getPackageName());
            if (id == 0) return null;
            return decor.findViewById(id);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void hideById(Activity activity, View decor, String name) {
        try {
            View v = findById(activity, decor, name);
            if (v == null) return;
            if (v.getVisibility() != View.GONE) {
                HIDDEN_BY_US.put(v, Boolean.TRUE);
                v.setVisibility(View.GONE);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restoreById(Activity activity, View decor, String name) {
        try {
            View v = findById(activity, decor, name);
            if (v == null) return;
            if (Boolean.TRUE.equals(HIDDEN_BY_US.remove(v))) {
                v.setVisibility(View.VISIBLE);
            }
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
}
