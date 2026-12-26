package dev.appforge.settings;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Runtime helpers for the ported Video settings page.
 *
 * Independent AppForge implementation inspired by ReVanced Extended's Video
 * options (default/remembered playback speed, custom speed menu, quality
 * defaults and stream filters). No ReVanced code is copied.
 */
public final class AppForgeVideo {
    private static final String TAG = "AppForgeVideo";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile boolean speedAppliedForVideo;
    private static volatile boolean applyingInternalSpeed;
    private static volatile long videoGeneration;
    private static volatile int actionLogs;
    private static volatile float lastKnownSpeed = 1.0f;
    private static volatile long touchDownTime;
    private static volatile float touchDownX;
    private static volatile float touchDownY;
    private static volatile boolean touchHolding;
    private static volatile boolean touchHoldPending;
    private static volatile float touchPreHoldSpeed = 1.0f;
    private static volatile Runnable touchHoldTask;

    private AppForgeVideo() {
    }

    // ------------------------------------------------------------------
    // Playback speed
    // ------------------------------------------------------------------

    public static void onVideoStarted(String videoId) {
        speedAppliedForVideo = false;
        videoGeneration++;
    }

    public static void onPlaybackState(Object controller, String stateName) {
        if (stateName == null || stateName.isEmpty()) return;
        if (speedAppliedForVideo) return;
        boolean playing = stateName.contains("PLAYING")
                || stateName.contains("PLAYBACK_LOADED")
                || stateName.equals("PLAYING")
                || stateName.contains("BUFFERING");
        if (!playing) return;
        final float speed = resolveStartupSpeed();
        if (speed <= 0f) return;
        speedAppliedForVideo = true;
        final long generation = videoGeneration;
        MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (generation != videoGeneration) return;
                applySpeedInternal(speed);
            }
        }, 350L);
    }

    private static float resolveStartupSpeed() {
        try {
            if (AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_VIDEO_REMEMBER_PLAYBACK_SPEED_CHANGES)) {
                String remembered = AppForgeSettings.getString(
                        AppForgeSettings.KEY_VIDEO_REMEMBERED_PLAYBACK_SPEED, "");
                float value = parseSpeed(remembered);
                if (value > 0f) return value;
            }
            String selected = AppForgeSettings.getString(
                    AppForgeSettings.KEY_VIDEO_DEFAULT_PLAYBACK_SPEED,
                    AppForgeSettings.PLAYBACK_SPEED_AUTO);
            if (selected == null || selected.isEmpty()
                    || AppForgeSettings.PLAYBACK_SPEED_AUTO.equals(selected)) {
                return -1f;
            }
            return parseSpeed(selected);
        } catch (Throwable ignored) {
            return -1f;
        }
    }

    private static void applySpeedInternal(final float speed) {
        if (speed <= 0f) return;
        applyingInternalSpeed = true;
        try {
            AppForgePlayer.applyPlaybackSpeed(speed);
            lastKnownSpeed = speed;
            logAction("Applied startup playback speed " + formatSpeedLabel(speed));
            if (AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_VIDEO_SHOW_TOAST_PLAYBACK_SPEED_CHANGES)) {
                showToast("Playback speed: " + formatSpeedLabel(speed));
            }
        } catch (Throwable ignored) {
        } finally {
            applyingInternalSpeed = false;
        }
    }

    /** Called from the hooked player speed setter for user/menu speed changes. */
    public static void onPlaybackSpeedChanged(float speed) {
        if (applyingInternalSpeed) {
            if (speed > 0f) lastKnownSpeed = speed;
            return;
        }
        if (speed <= 0f) return;
        lastKnownSpeed = speed;
        try {
            logAction("Playback speed changed to " + formatSpeedLabel(speed));
            if (AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_VIDEO_REMEMBER_PLAYBACK_SPEED_CHANGES)) {
                AppForgeSettings.setString(
                        AppForgeSettings.KEY_VIDEO_REMEMBERED_PLAYBACK_SPEED,
                        formatSpeedValue(speed));
            }
            if (AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_VIDEO_SHOW_TOAST_PLAYBACK_SPEED_CHANGES)) {
                showToast("Playback speed: " + formatSpeedLabel(speed));
            }
        } catch (Throwable ignored) {
        }
    }

    public static float[] getSpeedValues() {
        try {
            if (AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_VIDEO_CUSTOM_PLAYBACK_SPEED_MENU)) {
                List<Float> custom = parseSpeedList(AppForgeSettings.getString(
                        AppForgeSettings.KEY_VIDEO_CUSTOM_PLAYBACK_SPEEDS, ""));
                if (!custom.isEmpty()) {
                    float[] values = new float[custom.size()];
                    for (int i = 0; i < custom.size(); i++) {
                        values[i] = custom.get(i).floatValue();
                    }
                    return values;
                }
            }
        } catch (Throwable ignored) {
        }
        return new float[] { 0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f };
    }

    public static String[] getSpeedLabels() {
        float[] values = getSpeedValues();
        String[] labels = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            labels[i] = formatSpeedLabel(values[i]);
        }
        return labels;
    }

    public static List<Float> parseSpeedList(String source) {
        List<Float> result = new ArrayList<Float>();
        if (source == null || source.trim().isEmpty()) return result;
        Set<Float> unique = new TreeSet<Float>();
        String[] parts = source.split("[,\\s]+");
        for (String part : parts) {
            float value = parseSpeed(part);
            if (value > 0f) unique.add(Float.valueOf(value));
        }
        result.addAll(unique);
        return result;
    }

    private static float parseSpeed(String value) {
        if (value == null) return -1f;
        String text = value.trim().toLowerCase(Locale.ROOT);
        if (text.endsWith("x")) text = text.substring(0, text.length() - 1).trim();
        if (text.isEmpty() || "auto".equals(text)) return -1f;
        try {
            float speed = Float.parseFloat(text);
            if (speed < 0.1f || speed > 8.0f) return -1f;
            return speed;
        } catch (Throwable ignored) {
            return -1f;
        }
    }

    private static String formatSpeedValue(float speed) {
        if (Math.abs(speed - Math.round(speed)) < 0.001f) {
            return String.format(Locale.US, "%.1f", speed);
        }
        String text = String.format(Locale.US, "%.2f", speed);
        while (text.endsWith("0") && text.indexOf('.') >= 0
                && text.length() - text.indexOf('.') > 2) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }

    public static String formatSpeedLabel(float speed) {
        return formatSpeedValue(speed) + "x";
    }

    // ------------------------------------------------------------------
    // Quality / stream filters (used by SpoofStreams)
    // ------------------------------------------------------------------

    public static int targetQualityHeight(boolean wifi) {
        try {
            boolean shorts = isShortsActive();
            String key;
            if (shorts) {
                key = wifi ? AppForgeSettings.KEY_VIDEO_DEFAULT_SHORTS_QUALITY_WIFI
                        : AppForgeSettings.KEY_VIDEO_DEFAULT_SHORTS_QUALITY_MOBILE;
            } else {
                key = wifi ? AppForgeSettings.KEY_VIDEO_DEFAULT_QUALITY_WIFI
                        : AppForgeSettings.KEY_VIDEO_DEFAULT_QUALITY_MOBILE;
            }
            String value = AppForgeSettings.getString(
                    key, AppForgeSettings.QUALITY_AUTO);
            if (value == null || value.isEmpty()
                    || AppForgeSettings.QUALITY_AUTO.equalsIgnoreCase(value)) {
                return 0;
            }
            StringBuilder digits = new StringBuilder();
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                if (c >= '0' && c <= '9') digits.append(c);
                else if (digits.length() > 0) break;
            }
            if (digits.length() == 0) return 0;
            return Integer.parseInt(digits.toString());
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static boolean forceAvcEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_VIDEO_FORCE_AVC);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean disableHdrEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_VIDEO_DISABLE_HDR);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean forceOriginalAudioEnabled() {
        try {
            return AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_VIDEO_FORCE_ORIGINAL_AUDIO_LANGUAGE);
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Custom tap-and-hold playback speed
    // ------------------------------------------------------------------

    /** Hooked before YouTube's player touch dispatcher. */
    public static boolean onPlayerTouch(android.view.MotionEvent event) {
        if (event == null) return false;
        try {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                float holdSpeed = parseSpeed(AppForgeSettings.getString(
                        AppForgeSettings.KEY_VIDEO_CUSTOM_TAP_AND_HOLD_SPEED, "2.0"));
                if (holdSpeed <= 0f) return false;
                touchDownX = event.getRawX();
                touchDownY = event.getRawY();
                touchDownTime = SystemClock.uptimeMillis();
                touchHolding = false;
                touchHoldPending = true;
                touchPreHoldSpeed = lastKnownSpeed > 0f ? lastKnownSpeed : 1.0f;
                if (touchHoldTask != null) MAIN.removeCallbacks(touchHoldTask);
                touchHoldTask = new Runnable() {
                    @Override
                    public void run() {
                        if (!touchHoldPending) return;
                        touchHoldPending = false;
                        touchHolding = true;
                        applyTemporarySpeed(holdSpeed);
                        logAction("Touch hold speed " + formatSpeedLabel(holdSpeed));
                    }
                };
                MAIN.postDelayed(touchHoldTask, 350L);
                return false;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                if (touchHoldPending || touchHolding) {
                    float dx = event.getRawX() - touchDownX;
                    float dy = event.getRawY() - touchDownY;
                    if (dx * dx + dy * dy > 40f * 40f) {
                        cancelTouchHold();
                    }
                }
                return false;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                cancelTouchHold();
                return false;
            }
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "touch hold error", error);
        }
        return false;
    }

    private static void cancelTouchHold() {
        touchHoldPending = false;
        if (touchHoldTask != null) {
            MAIN.removeCallbacks(touchHoldTask);
            touchHoldTask = null;
        }
        if (touchHolding) {
            touchHolding = false;
            applyTemporarySpeed(touchPreHoldSpeed);
            logAction("Touch hold speed restored " + formatSpeedLabel(touchPreHoldSpeed));
        }
    }

    private static void applyTemporarySpeed(float speed) {
        if (speed <= 0f) return;
        applyingInternalSpeed = true;
        try {
            AppForgePlayer.applyPlaybackSpeed(speed);
        } catch (Throwable ignored) {
        } finally {
            applyingInternalSpeed = false;
        }
    }

    private static boolean isShortsActive() {
        try {
            android.app.Activity activity = AppForgeSettings.getCurrentActivity();
            if (activity == null) return false;
            String pkg = activity.getPackageName();
            String[] ids = new String[] { "reel_watch_player", "reel_recycler" };
            for (String name : ids) {
                int id = activity.getResources().getIdentifier(name, "id", pkg);
                if (id == 0) continue;
                android.view.View view = activity.findViewById(id);
                if (view != null && view.getVisibility() == android.view.View.VISIBLE
                        && view.getWidth() > 0 && view.getHeight() > 0) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static void showToast(final String message) {
        try {
            final Context context = AppForgeSettings.getAppContext();
            if (context == null) return;
            if (Looper.myLooper() == Looper.getMainLooper()) {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
            } else {
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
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
