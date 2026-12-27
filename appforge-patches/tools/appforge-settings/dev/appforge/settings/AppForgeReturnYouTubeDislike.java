package dev.appforge.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runtime helper for the ported Return YouTube Dislike settings page.
 *
 * Independent AppForge implementation inspired by ReVanced Extended's Return
 * YouTube Dislike options. Data is fetched from the public Return YouTube
 * Dislike API (returnyoutubedislikeapi.com) and shown through AppForge's
 * player overlay bar; no ReVanced code is copied.
 */
public final class AppForgeReturnYouTubeDislike {
    private static final String TAG = "AppForgeRYD";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final AtomicInteger ACTION_LOGS = new AtomicInteger();
    private static final int CACHE_LIMIT = 64;
    private static final long FRESH_MS = 12L * 60L * 60L * 1000L;
    private static final int MAX_ATTEMPTS = 3;
    private static final String CACHE_PREFS = "appforge_ryd_cache";

    private static final Map<String, Data> CACHE =
            Collections.synchronizedMap(new LinkedHashMap<String, Data>(CACHE_LIMIT + 1, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Data> eldest) {
                    return size() > CACHE_LIMIT;
                }
            });

    private static final class Data {
        final String videoId;
        final long likes;
        final long dislikes;
        final double rating;
        final long viewCount;
        final long fetchedAtMs;

        Data(String videoId, long likes, long dislikes, double rating, long viewCount,
             long fetchedAtMs) {
            this.videoId = videoId;
            this.likes = Math.max(0L, likes);
            this.dislikes = Math.max(0L, dislikes);
            this.rating = rating;
            this.viewCount = Math.max(0L, viewCount);
            this.fetchedAtMs = fetchedAtMs > 0L ? fetchedAtMs : System.currentTimeMillis();
        }

        boolean stale() {
            return System.currentTimeMillis() - fetchedAtMs > FRESH_MS;
        }

        String serialize() {
            return likes + "|" + dislikes + "|" + rating + "|" + viewCount
                    + "|" + fetchedAtMs;
        }
    }

    private static final Object LOCK = new Object();
    private static volatile String currentVideoId = "";
    private static volatile Data currentData;
    private static volatile boolean fetchInFlight;
    private static volatile String fetchVideoId = "";
    private static volatile long lastFetchAttempt;
    private static volatile String lastAttemptVideoId = "";

    private AppForgeReturnYouTubeDislike() {
    }

    public static boolean enabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_RYD_ENABLED);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Called from AppForgePlayer when a new video id is resolved. */
    public static void onVideoChanged(String videoId) {
        if (videoId == null || videoId.isEmpty() || "null".equals(videoId)) return;
        boolean changed;
        synchronized (LOCK) {
            changed = !videoId.equals(currentVideoId);
            currentVideoId = videoId;
            if (changed) {
                currentData = CACHE.get(videoId);
                if (currentData == null) {
                    currentData = loadPersisted(videoId);
                    if (currentData != null) CACHE.put(videoId, currentData);
                }
            }
        }
        if (changed && currentData != null) {
            logAction("Loaded cached likes=" + currentData.likes
                    + " dislikes=" + currentData.dislikes
                    + " stale=" + currentData.stale()
                    + " for " + videoId);
        }
        if (changed) {
            AppForgePlayer.refreshReturnYouTubeDislikeOverlay();
        }
        if (enabled()) {
            ensureFetch(videoId);
            if (currentData != null) {
                AppForgePlayer.refreshReturnYouTubeDislikeOverlay();
            }
        }
    }

    /** Called on playback state transitions to refresh after settings changes. */
    public static void onPlaybackState(String stateName) {
        if (!enabled()) {
            if (currentData != null) {
                currentData = null;
                AppForgePlayer.refreshReturnYouTubeDislikeOverlay();
            }
            return;
        }
        String id = currentVideoId;
        if (id != null && !id.isEmpty()) {
            ensureFetch(id);
        }
        AppForgePlayer.refreshReturnYouTubeDislikeOverlay();
    }

    private static void ensureFetch(final String videoId) {
        if (!enabled() || videoId == null || videoId.isEmpty()) return;
        Data cached = CACHE.get(videoId);
        if (cached != null) {
            if (currentData != cached && videoId.equals(currentVideoId)) {
                currentData = cached;
                AppForgePlayer.refreshReturnYouTubeDislikeOverlay();
            }
            if (!cached.stale()) return;
        }
        long now = SystemClock.uptimeMillis();
        synchronized (LOCK) {
            if (fetchInFlight) return;
            if (videoId.equals(lastAttemptVideoId) && now - lastFetchAttempt < 15000L) return;
            fetchInFlight = true;
            fetchVideoId = videoId;
            lastAttemptVideoId = videoId;
            lastFetchAttempt = now;
        }
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                Data data = null;
                boolean apiUnavailable = false;
                try {
                    data = fetchData(videoId);
                    if (data == null) apiUnavailable = true;
                } catch (Throwable error) {
                    apiUnavailable = true;
                    logAction("fetch error for " + videoId + ": " + error);
                }
                synchronized (LOCK) {
                    fetchInFlight = false;
                }
                final Data result = data;
                final boolean unavailable = apiUnavailable;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        if (result != null) {
                            CACHE.put(videoId, result);
                            persist(result);
                            if (videoId.equals(currentVideoId)) {
                                currentData = result;
                                logAction("Loaded likes=" + result.likes
                                        + " dislikes=" + result.dislikes
                                        + " rating=" + result.rating
                                        + " views=" + result.viewCount
                                        + " for " + videoId);
                                AppForgePlayer.refreshReturnYouTubeDislikeOverlay();
                            }
                        } else if (unavailable) {
                            Data stale = CACHE.get(videoId);
                            if (stale != null) {
                                logAction("API not available for " + videoId
                                        + "; keeping cached data stale=" + stale.stale());
                            } else {
                                logAction("API not available for " + videoId);
                            }
                            if (apiToastEnabled()) {
                                toast(stale != null
                                        ? "Return YouTube Dislike API unavailable; using cached data"
                                        : "Return YouTube Dislike API is not available");
                            }
                        }
                    }
                });
            }
        });
    }

    private static Data fetchData(String videoId) {
        HttpURLConnection connection = null;
        try {
            String url = AppForgeSettings.RYD_API_BASE
                    + "/votes?videoId=" + URLEncoder.encode(videoId, "UTF-8");
            for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
                try {
                    URL target = new URL(url);
                    connection = (HttpURLConnection) target.openConnection();
                    connection.setConnectTimeout(8000);
                    connection.setReadTimeout(8000);
                    connection.setRequestMethod("GET");
                    connection.setRequestProperty("Accept", "application/json");
                    connection.setRequestProperty("User-Agent", "AppForge Return YouTube Dislike");
                    int status = connection.getResponseCode();
                    if (status == 200) {
                        InputStream stream = connection.getInputStream();
                        BufferedReader reader = new BufferedReader(
                                new InputStreamReader(stream, StandardCharsets.UTF_8));
                        StringBuilder body = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) body.append(line);
                        reader.close();
                        JSONObject root = new JSONObject(body.toString());
                        return new Data(
                                videoId,
                                root.optLong("likes", 0L),
                                root.optLong("dislikes", 0L),
                                root.optDouble("rating", 0.0),
                                root.optLong("viewCount", 0L),
                                System.currentTimeMillis());
                    }
                    logAction("HTTP " + status + " for " + videoId
                            + " attempt=" + (attempt + 1));
                    if ((status == 429 || status >= 500) && attempt + 1 < MAX_ATTEMPTS) {
                        long delayMs = (long) (1000L * (attempt + 1));
                        if (status == 429) {
                            String retryAfter = connection.getHeaderField("Retry-After");
                            if (retryAfter != null) {
                                try {
                                    delayMs = Math.min(5000L,
                                            Long.parseLong(retryAfter.trim()) * 1000L);
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                        try {
                            Thread.sleep(Math.max(500L, delayMs));
                        } catch (InterruptedException ignored) {
                        }
                        continue;
                    }
                    return null;
                } finally {
                    if (connection != null) {
                        try {
                            connection.disconnect();
                        } catch (Throwable ignored) {
                        }
                        connection = null;
                    }
                }
            }
            return null;
        } catch (Throwable error) {
            logAction("request error for " + videoId + ": " + error);
            return null;
        } finally {
            if (connection != null) {
                try {
                    connection.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static boolean apiToastEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_RYD_SHOW_API_TOAST);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Text shown in AppForge's player overlay bar (empty when unavailable). */
    public static String getOverlayLabel() {
        if (!enabled()) return "";
        Data data = currentData;
        if (data == null) {
            String id = currentVideoId;
            if (id != null && !id.isEmpty()) ensureFetch(id);
            return "";
        }
        if (isShortsActive()) {
            if (!showOnShorts()) return "";
        } else {
            try {
                if (!AppForgePlayer.isWatchPlayerVisible()) return "";
            } catch (Throwable ignored) {
            }
        }
        return buildLabel(data);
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

    private static boolean showOnShorts() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_RYD_SHOW_ON_SHORTS);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean usePercentage() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_RYD_AS_PERCENTAGE);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean showEstimatedLikes() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_RYD_SHOW_ESTIMATED_LIKES);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String buildLabel(Data data) {
        long total = data.likes + data.dislikes;
        String dislikeText;
        if (usePercentage()) {
            if (total <= 0L) {
                dislikeText = "--";
            } else {
                double pct = (data.dislikes * 100.0) / (double) total;
                dislikeText = String.format(Locale.US, "%.1f%%", pct);
            }
        } else {
            dislikeText = compactNumber(data.dislikes);
        }
        StringBuilder label = new StringBuilder();
        if (showEstimatedLikes()) {
            label.append("Likes: ").append(compactNumber(data.likes)).append("  ");
        }
        label.append("Dislikes: ").append(dislikeText);
        return label.toString();
    }

    private static String compactNumber(long value) {
        if (value < 0L) value = 0L;
        if (value >= 1_000_000_000L) {
            return formatUnit(value / 1_000_000_000.0, "B");
        }
        if (value >= 1_000_000L) {
            return formatUnit(value / 1_000_000.0, "M");
        }
        if (value >= 1_000L) {
            return formatUnit(value / 1_000.0, "K");
        }
        return String.valueOf(value);
    }

    private static String formatUnit(double value, String suffix) {
        if (value >= 10.0) {
            return String.format(Locale.US, "%.0f%s", value, suffix);
        }
        String text = String.format(Locale.US, "%.1f", value);
        if (text.endsWith(".0")) text = text.substring(0, text.length() - 2);
        return text + suffix;
    }

    private static SharedPreferences cachePrefs() {
        try {
            Context context = AppForgeSettings.getAppContext();
            if (context == null) return null;
            return context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Data loadPersisted(String videoId) {
        try {
            SharedPreferences prefs = cachePrefs();
            if (prefs == null) return null;
            String value = prefs.getString("v_" + videoId, null);
            if (value == null || value.isEmpty()) return null;
            String[] parts = value.split("\\|");
            if (parts.length < 5) return null;
            return new Data(videoId,
                    Long.parseLong(parts[0]),
                    Long.parseLong(parts[1]),
                    Double.parseDouble(parts[2]),
                    Long.parseLong(parts[3]),
                    Long.parseLong(parts[4]));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void persist(Data data) {
        try {
            if (data == null) return;
            SharedPreferences prefs = cachePrefs();
            if (prefs == null) return;
            SharedPreferences.Editor editor = prefs.edit();
            editor.putString("v_" + data.videoId, data.serialize());
            Map<String, ?> all = prefs.getAll();
            if (all != null && all.size() > CACHE_LIMIT) {
                String oldestKey = null;
                long oldestTime = Long.MAX_VALUE;
                for (Map.Entry<String, ?> entry : all.entrySet()) {
                    String key = entry.getKey();
                    if (key == null || !key.startsWith("v_")) continue;
                    Object raw = entry.getValue();
                    if (!(raw instanceof String)) continue;
                    String[] parts = ((String) raw).split("\\|");
                    if (parts.length < 5) continue;
                    try {
                        long saved = Long.parseLong(parts[4]);
                        if (saved < oldestTime) {
                            oldestTime = saved;
                            oldestKey = key;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (oldestKey != null && !oldestKey.equals("v_" + data.videoId)) {
                    editor.remove(oldestKey);
                }
            }
            editor.apply();
        } catch (Throwable ignored) {
        }
    }

    private static void toast(final String message) {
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
        int index = ACTION_LOGS.incrementAndGet();
        if (index > 120) return;
        try {
            AppForgeLog.info(TAG, message);
        } catch (Throwable ignored) {
        }
    }
}
