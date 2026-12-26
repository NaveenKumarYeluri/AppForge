package dev.appforge.settings;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runtime helper for the ported Swipe controls settings page.
 *
 * Independent AppForge implementation inspired by ReVanced Extended's Swipe
 * controls options (fullscreen brightness/volume vertical swipes, press to
 * swipe, haptics, brightness save/restore, auto-brightness gesture and overlay
 * styling). No ReVanced code is copied.
 */
public final class AppForgeSwipeControls {
    private static final String TAG = "AppForgeSwipe";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicInteger ACTION_LOGS = new AtomicInteger();
    private static final String OVERLAY_TAG = "appforge_swipe_overlay";

    private static final int KIND_NONE = 0;
    private static final int KIND_BRIGHTNESS = 1;
    private static final int KIND_VOLUME = 2;

    private static volatile WeakReference<Activity> activeActivityRef;
    private static volatile float downX;
    private static volatile float downY;
    private static volatile long downTime;
    private static volatile float gestureStartY;
    private static volatile boolean gestureActive;
    private static volatile int gestureKind = KIND_NONE;
    private static volatile float brightnessBase;
    private static volatile int volumeBase;
    private static volatile int volumeMax;
    private static volatile boolean brightnessAuto;
    private static volatile float lastBrightnessProgress = -1f;
    private static volatile int lastBrightnessPercent = -1;
    private static volatile int lastVolumeValue = -1;
    private static volatile long lastHapticTime;

    private static volatile WeakReference<Activity> savedBrightnessActivity;
    private static volatile float savedBrightnessValue = Float.NaN;

    private static volatile LinearLayout overlayRoot;
    private static volatile TextView overlayText;
    private static volatile SwipeBarView overlayBar;
    private static volatile boolean overlayVertical;
    private static volatile Runnable overlayHideTask;

    private AppForgeSwipeControls() {
    }

    private static final class SwipeBarView extends View {
        private float progress;
        private int barColor = Color.WHITE;
        private boolean vertical;

        SwipeBarView(Context context) {
            super(context);
            setWillNotDraw(false);
            setClickable(false);
            setFocusable(false);
        }

        void setProgress(float value) {
            if (value < 0f) value = 0f;
            if (value > 1f) value = 1f;
            if (Math.abs(progress - value) < 0.001f) return;
            progress = value;
            invalidate();
        }

        void setBarColor(int color) {
            if (barColor == color) return;
            barColor = color;
            invalidate();
        }

        void setVertical(boolean value) {
            if (vertical == value) return;
            vertical = value;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) return;
            float radius = Math.min(w, h) / 2f;
            Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
            track.setColor(0x55FFFFFF);
            canvas.drawRoundRect(new RectF(0f, 0f, w, h), radius, radius, track);
            if (progress <= 0.001f) return;
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            fill.setColor(barColor);
            RectF rect = vertical
                    ? new RectF(0f, h - h * progress, w, h)
                    : new RectF(0f, 0f, w * progress, h);
            canvas.drawRoundRect(rect, radius, radius, fill);
        }
    }

    // ------------------------------------------------------------------
    // Activity dispatchTouchEvent hook
    // ------------------------------------------------------------------

    /**
     * Hooked before YouTube's own player touch dispatch. Returns true when the
     * current event belongs to an active brightness/volume swipe gesture.
     */
    public static boolean onTouchEvent(MotionEvent event) {
        if (event == null) return false;
        try {
            Activity activity = activeActivity();
            if (activity == null) return false;
            if (!brightnessGestureEnabled() && !volumeGestureEnabled()) {
                if (savedBrightnessActivity != null) {
                    restoreBrightnessIfNeeded();
                }
                return false;
            }
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                boolean fullscreen = isFullscreenActive(activity);
                logAction("Touch down fs=" + fullscreen
                        + " b=" + brightnessGestureEnabled()
                        + " v=" + volumeGestureEnabled());
                if (!fullscreen) {
                    restoreBrightnessIfNeeded();
                    return false;
                }
                activeActivityRef = new WeakReference<Activity>(activity);
                downX = event.getRawX();
                downY = event.getRawY();
                downTime = SystemClock.uptimeMillis();
                gestureActive = false;
                gestureKind = KIND_NONE;
                return false;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                if (!isFullscreenActive(activity)) {
                    restoreBrightnessIfNeeded();
                    gestureActive = false;
                    gestureKind = KIND_NONE;
                    return false;
                }
                if (!gestureActive) {
                    long elapsed = SystemClock.uptimeMillis() - downTime;
                    if (pressToSwipeEnabled() && elapsed < 180L) return false;
                    float dx = Math.abs(event.getRawX() - downX);
                    float dy = Math.abs(event.getRawY() - downY);
                    float thresholdPx = magnitudeThresholdDp()
                            * activity.getResources().getDisplayMetrics().density;
                    if (dy < thresholdPx || dy < dx * 1.2f) return false;
                    boolean leftSide = downX < activity.getResources()
                            .getDisplayMetrics().widthPixels / 2f;
                    int kind = leftSide ? KIND_BRIGHTNESS : KIND_VOLUME;
                    if (kind == KIND_BRIGHTNESS && !brightnessGestureEnabled()) return false;
                    if (kind == KIND_VOLUME && !volumeGestureEnabled()) return false;
                    gestureKind = kind;
                    gestureStartY = event.getRawY();
                    gestureActive = true;
                    logAction("Swipe start kind=" + kind + " downX=" + downX);
                    if (kind == KIND_BRIGHTNESS) {
                        beginBrightnessGesture(activity);
                    } else {
                        beginVolumeGesture(activity);
                    }
                    return true;
                }
                float height = Math.max(1f, activity.getResources()
                        .getDisplayMetrics().heightPixels);
                float fraction = (gestureStartY - event.getRawY()) / (height * 0.55f);
                if (gestureKind == KIND_BRIGHTNESS) {
                    updateBrightnessGesture(activity, fraction);
                } else if (gestureKind == KIND_VOLUME) {
                    updateVolumeGesture(activity, fraction);
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (gestureActive) {
                    gestureActive = false;
                    gestureKind = KIND_NONE;
                    scheduleOverlayHide();
                    logAction("Swipe gesture ended");
                    return true;
                }
                return false;
            }
        } catch (Throwable error) {
            logAction("touch error: " + error);
        }
        return false;
    }

    /** Backwards-compatible hook signature for dispatchTouchEvent result wrapping. */
    public static boolean onDispatchTouchEvent(MotionEvent event, boolean originalResult) {
        return onTouchEvent(event) || originalResult;
    }

    /** Called from AppForgePlayer when a player overlay root detaches. */
    public static void onPlayerRootDetached() {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                restoreBrightnessIfNeeded();
                removeOverlay();
            }
        });
    }

    private static Activity activeActivity() {
        Activity current = AppForgeSettings.getCurrentActivity();
        if (current != null) return current;
        WeakReference<Activity> ref = activeActivityRef;
        return ref == null ? null : ref.get();
    }

    private static boolean brightnessGestureEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_SWIPE_ENABLE_BRIGHTNESS);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean volumeGestureEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_SWIPE_ENABLE_VOLUME);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean pressToSwipeEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_SWIPE_PRESS_TO_SWIPE);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean hapticEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_SWIPE_HAPTIC_FEEDBACK);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean saveRestoreBrightnessEnabled() {
        try {
            return AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SWIPE_SAVE_RESTORE_BRIGHTNESS);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean autoBrightnessEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_SWIPE_AUTO_BRIGHTNESS);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static float magnitudeThresholdDp() {
        try {
            float value = Float.parseFloat(AppForgeSettings.getString(
                    AppForgeSettings.KEY_SWIPE_MAGNITUDE_THRESHOLD, "45").trim());
            if (Float.isNaN(value) || value < 1f) value = 1f;
            if (value > 500f) value = 500f;
            return value;
        } catch (Throwable ignored) {
            return 45f;
        }
    }

    private static float volumeSensitivity() {
        try {
            float value = Float.parseFloat(AppForgeSettings.getString(
                    AppForgeSettings.KEY_SWIPE_VOLUME_SENSITIVITY, "1.0").trim());
            if (Float.isNaN(value) || value < 0.1f) value = 0.1f;
            if (value > 10f) value = 10f;
            return value;
        } catch (Throwable ignored) {
            return 1.0f;
        }
    }

    private static int intSetting(String key, int fallback, int min, int max) {
        try {
            int value = AppForgeSettings.getInt(key, fallback);
            if (value < min) value = min;
            if (value > max) value = max;
            return value;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    // ------------------------------------------------------------------
    // Fullscreen detection
    // ------------------------------------------------------------------

    private static boolean isFullscreenActive(Activity activity) {
        try {
            if (activity == null || activity.getWindow() == null) return false;
            View decor = activity.getWindow().getDecorView();
            if (decor == null) return false;
            int decorWidth = decor.getWidth();
            int decorHeight = decor.getHeight();
            if (decorWidth <= 0 || decorHeight <= 0) return false;
            String pkg = activity.getPackageName();
            int fullscreenId = activity.getResources().getIdentifier(
                    "fullscreen_mode_container", "id", pkg);
            if (fullscreenId != 0) {
                View fullscreen = activity.findViewById(fullscreenId);
                if (fullscreen != null && fullscreen.getVisibility() == View.VISIBLE
                        && fullscreen.getHeight() >= decorHeight * 0.55f) {
                    return true;
                }
            }
            int watchId = activity.getResources().getIdentifier(
                    "watch_player", "id", pkg);
            if (watchId != 0) {
                View watch = activity.findViewById(watchId);
                if (watch != null && watch.getVisibility() == View.VISIBLE
                        && watch.getWidth() >= decorWidth * 0.90f
                        && watch.getHeight() >= decorHeight * 0.55f) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Brightness gesture
    // ------------------------------------------------------------------

    private static void beginBrightnessGesture(Activity activity) {
        try {
            Window window = activity.getWindow();
            if (window == null) return;
            WindowManager.LayoutParams lp = window.getAttributes();
            if (saveRestoreBrightnessEnabled()
                    && Float.isNaN(savedBrightnessValue)) {
                savedBrightnessValue = lp.screenBrightness;
                savedBrightnessActivity = new WeakReference<Activity>(activity);
            }
            if (lp.screenBrightness >= 0f) {
                brightnessAuto = false;
                brightnessBase = clamp(lp.screenBrightness, 0f, 1f);
            } else {
                brightnessAuto = true;
                brightnessBase = systemBrightness(activity);
            }
            lastBrightnessProgress = -1f;
            lastBrightnessPercent = -1;
            updateBrightnessGesture(activity, 0f);
        } catch (Throwable error) {
            logAction("brightness start error: " + error);
        }
    }

    private static void updateBrightnessGesture(Activity activity, float fraction) {
        try {
            Window window = activity.getWindow();
            if (window == null) return;
            WindowManager.LayoutParams lp = window.getAttributes();
            float value = brightnessBase + fraction * 1.2f;
            if (value <= 0.015f && autoBrightnessEnabled()) {
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
                window.setAttributes(lp);
                brightnessAuto = true;
                float progress = 0f;
                showOverlay(activity, "Brightness: Auto", progress, true);
                maybeHaptic(activity, progress, true);
                logAction("Brightness auto");
                return;
            }
            value = clamp(value, 0.02f, 1.0f);
            brightnessAuto = false;
            lp.screenBrightness = value;
            window.setAttributes(lp);
            int percent = Math.round(value * 100f);
            if (percent != lastBrightnessPercent) {
                lastBrightnessPercent = percent;
                logAction("Brightness set " + percent + "%");
            }
            showOverlay(activity, "Brightness: " + percent + "%", value, true);
            maybeHaptic(activity, value, true);
        } catch (Throwable error) {
            logAction("brightness update error: " + error);
        }
    }

    private static float systemBrightness(Activity activity) {
        try {
            int value = Settings.System.getInt(
                    activity.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
            return clamp(value / 255f, 0.02f, 1.0f);
        } catch (Throwable ignored) {
            return 0.5f;
        }
    }

    private static void restoreBrightnessIfNeeded() {
        try {
            WeakReference<Activity> ref = savedBrightnessActivity;
            float value = savedBrightnessValue;
            savedBrightnessActivity = null;
            savedBrightnessValue = Float.NaN;
            if (ref == null || Float.isNaN(value)) return;
            Activity activity = ref.get();
            if (activity == null || activity.getWindow() == null) return;
            WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
            lp.screenBrightness = value;
            activity.getWindow().setAttributes(lp);
            logAction("Restored brightness " + value);
        } catch (Throwable error) {
            logAction("brightness restore error: " + error);
        }
    }

    // ------------------------------------------------------------------
    // Volume gesture
    // ------------------------------------------------------------------

    private static void beginVolumeGesture(Activity activity) {
        try {
            AudioManager audio = (AudioManager) activity.getSystemService(
                    Context.AUDIO_SERVICE);
            if (audio == null) return;
            volumeMax = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            volumeBase = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
            lastVolumeValue = -1;
            updateVolumeGesture(activity, 0f);
        } catch (Throwable error) {
            logAction("volume start error: " + error);
        }
    }

    private static void updateVolumeGesture(Activity activity, float fraction) {
        try {
            AudioManager audio = (AudioManager) activity.getSystemService(
                    Context.AUDIO_SERVICE);
            if (audio == null || volumeMax <= 0) return;
            int value = Math.round(volumeBase + fraction * volumeMax * volumeSensitivity());
            if (value < 0) value = 0;
            if (value > volumeMax) value = volumeMax;
            if (value != lastVolumeValue) {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0);
                lastVolumeValue = value;
                logAction("Volume set " + value + "/" + volumeMax);
            }
            float progress = value / (float) volumeMax;
            int percent = Math.round(progress * 100f);
            showOverlay(activity, "Volume: " + percent + "%", progress, false);
            maybeHaptic(activity, progress, false);
        } catch (Throwable error) {
            logAction("volume update error: " + error);
        }
    }

    private static void maybeHaptic(Activity activity, float value, boolean brightness) {
        if (!hapticEnabled()) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastHapticTime < 70L) return;
        boolean changed;
        if (brightness) {
            changed = lastBrightnessProgress < 0f
                    || Math.abs(value - lastBrightnessProgress) > 0.015f;
            lastBrightnessProgress = value;
        } else {
            changed = lastVolumeValue >= 0;
        }
        if (!changed) return;
        lastHapticTime = now;
        try {
            View decor = activity.getWindow() == null
                    ? null : activity.getWindow().getDecorView();
            if (decor != null) decor.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Swipe overlay
    // ------------------------------------------------------------------

    private static void showOverlay(Activity activity, String label,
                                    float progress, boolean brightness) {
        try {
            if (activity == null || activity.getWindow() == null) return;
            View decor = activity.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            boolean styleVertical = AppForgeSettings.SWIPE_OVERLAY_VERTICAL.equals(
                    AppForgeSettings.getString(AppForgeSettings.KEY_SWIPE_OVERLAY_STYLE,
                            AppForgeSettings.SWIPE_OVERLAY_HORIZONTAL));
            if (overlayRoot != null && overlayRoot.getParent() != null
                    && overlayVertical != styleVertical) {
                removeOverlay();
            }
            Context context = activity;
            if (overlayRoot == null) {
                overlayVertical = styleVertical;
                LinearLayout root = new LinearLayout(context);
                root.setTag(OVERLAY_TAG);
                root.setOrientation(styleVertical
                        ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                root.setGravity(Gravity.CENTER);
                root.setClickable(false);
                root.setFocusable(false);
                root.setPadding(dp(context, 14), dp(context, 10),
                        dp(context, 14), dp(context, 10));
                TextView text = new TextView(context);
                text.setTextColor(Color.WHITE);
                text.setGravity(Gravity.CENTER);
                text.setIncludeFontPadding(false);
                text.setClickable(false);
                text.setFocusable(false);
                SwipeBarView bar = new SwipeBarView(context);
                if (styleVertical) {
                    LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                            dp(context, 12), dp(context, 150));
                    root.addView(bar, barParams);
                    LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
                    textParams.leftMargin = dp(context, 12);
                    root.addView(text, textParams);
                } else {
                    root.addView(text, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));
                    LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                            dp(context, 280), dp(context, 12));
                    barParams.topMargin = dp(context, 8);
                    root.addView(bar, barParams);
                }
                FrameLayout.LayoutParams rootParams = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.CENTER);
                ((ViewGroup) decor).addView(root, rootParams);
                overlayRoot = root;
                overlayText = text;
                overlayBar = bar;
            }
            int opacity = intSetting(AppForgeSettings.KEY_SWIPE_OVERLAY_OPACITY,
                    60, 0, 100);
            GradientDrawable background = new GradientDrawable();
            background.setColor(Color.argb(Math.round(opacity * 2.55f), 0, 0, 0));
            background.setCornerRadius(dp(context, 10));
            overlayRoot.setBackground(background);
            int textSize = intSetting(AppForgeSettings.KEY_SWIPE_TEXT_SIZE,
                    14, 1, 30);
            overlayText.setTextSize(textSize);
            overlayText.setText(label);
            String colorKey = brightness
                    ? AppForgeSettings.KEY_SWIPE_BRIGHTNESS_COLOR
                    : AppForgeSettings.KEY_SWIPE_VOLUME_COLOR;
            String colorDefault = brightness ? "#FFFFC107" : "#FF2196F3";
            int color = parseColor(AppForgeSettings.getString(colorKey, colorDefault),
                    brightness ? 0xFFFFC107 : 0xFF2196F3);
            if (overlayBar != null) {
                overlayBar.setVertical(styleVertical);
                overlayBar.setBarColor(color);
                overlayBar.setProgress(progress);
            }
            if (overlayRoot.getVisibility() != View.VISIBLE) {
                overlayRoot.setVisibility(View.VISIBLE);
            }
            scheduleOverlayHide();
        } catch (Throwable error) {
            logAction("overlay error: " + error);
        }
    }

    private static void scheduleOverlayHide() {
        if (overlayRoot == null) return;
        if (overlayHideTask != null) {
            MAIN.removeCallbacks(overlayHideTask);
        }
        int timeout = intSetting(AppForgeSettings.KEY_SWIPE_TIMEOUT,
                1000, 200, 10000);
        overlayHideTask = new Runnable() {
            @Override
            public void run() {
                removeOverlay();
            }
        };
        MAIN.postDelayed(overlayHideTask, timeout);
    }

    private static void removeOverlay() {
        try {
            if (overlayHideTask != null) {
                MAIN.removeCallbacks(overlayHideTask);
                overlayHideTask = null;
            }
            LinearLayout root = overlayRoot;
            overlayRoot = null;
            overlayText = null;
            overlayBar = null;
            if (root != null) {
                ViewParent parent = root.getParent();
                if (parent instanceof ViewGroup) {
                    ((ViewGroup) parent).removeView(root);
                }
            }
        } catch (Throwable ignored) {
        }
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

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static float clamp(float value, float min, float max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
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
