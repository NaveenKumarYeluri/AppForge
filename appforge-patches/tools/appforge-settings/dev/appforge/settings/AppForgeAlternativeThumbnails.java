package dev.appforge.settings;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Helper for the ported Alternative thumbnails settings page.
 *
 * Provides surface selection, DeArrow thumbnail/branding endpoint URL builders
 * and YouTube built-in still-capture URL builders. Independent AppForge
 * implementation inspired by ReVanced Extended's Alternative thumbnails
 * options; no ReVanced code is copied.
 */
public final class AppForgeAlternativeThumbnails {
    private static final String TAG = "AppForgeAltThumb";
    private static final AtomicInteger ACTION_LOGS = new AtomicInteger();
    private static final Pattern VIDEO_ID_PATTERN =
            Pattern.compile("(?:/vi/|/vi_webp/|v=|/shorts/|youtu\\.be/)([A-Za-z0-9_-]{11})");
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final int CACHE_LIMIT = 256;
    private static final long BRANDING_FRESH_MS = 24L * 60L * 60L * 1000L;
    private static final long BRANDING_FAILURE_RETRY_MS = 60L * 1000L;
    private static final long TOAST_MIN_INTERVAL_MS = 60L * 1000L;

    private static final class CachedBranding {
        final String endpoint;
        final Branding branding; // null when the API was unavailable/failed
        final long fetchedAtMs;

        CachedBranding(String endpoint, Branding branding, long fetchedAtMs) {
            this.endpoint = endpoint;
            this.branding = branding;
            this.fetchedAtMs = fetchedAtMs;
        }
    }

    private static final Map<String, CachedBranding> BRANDING_CACHE =
            Collections.synchronizedMap(
                    new LinkedHashMap<String, CachedBranding>(CACHE_LIMIT + 1, 0.75f, true) {
                        @Override
                        protected boolean removeEldestEntry(
                                Map.Entry<String, CachedBranding> eldest) {
                            return size() > CACHE_LIMIT;
                        }
                    });
    private static final Set<String> BRANDING_PENDING =
            Collections.synchronizedSet(new HashSet<String>());
    private static volatile long lastApiToastAt;

    private AppForgeAlternativeThumbnails() {
    }

    public static String settingKeyForCurrentSurface() {
        try {
            if (AppForgeShorts.isSearchActive()) {
                return AppForgeSettings.KEY_ALT_THUMB_SEARCH;
            }
            if (AppForgePlayer.isWatchPageActive()) {
                return AppForgeSettings.KEY_ALT_THUMB_PLAYER;
            }
            String tab = AppForgeShorts.currentNavigationTab();
            if ("SUBSCRIPTIONS".equals(tab)) {
                return AppForgeSettings.KEY_ALT_THUMB_SUBSCRIPTIONS;
            }
            if ("YOU".equals(tab) || "LIBRARY".equals(tab)) {
                return AppForgeSettings.KEY_ALT_THUMB_YOU;
            }
        } catch (Throwable ignored) {
        }
        return AppForgeSettings.KEY_ALT_THUMB_HOME;
    }

    public static String surfaceSettingKey(String surface) {
        if ("subscriptions".equals(surface)) return AppForgeSettings.KEY_ALT_THUMB_SUBSCRIPTIONS;
        if ("you".equals(surface)) return AppForgeSettings.KEY_ALT_THUMB_YOU;
        if ("player".equals(surface)) return AppForgeSettings.KEY_ALT_THUMB_PLAYER;
        if ("search".equals(surface)) return AppForgeSettings.KEY_ALT_THUMB_SEARCH;
        return AppForgeSettings.KEY_ALT_THUMB_HOME;
    }

    public static String modeForSurface(String surface) {
        try {
            String key = surfaceSettingKey(surface);
            String value = AppForgeSettings.getString(
                    key, AppForgeSettings.ALT_THUMB_ORIGINAL);
            if (AppForgeSettings.ALT_THUMB_DEARROW_ORIGINAL.equals(value)
                    || AppForgeSettings.ALT_THUMB_DEARROW_STILLS.equals(value)
                    || AppForgeSettings.ALT_THUMB_STILLS.equals(value)) {
                return value;
            }
        } catch (Throwable ignored) {
        }
        return AppForgeSettings.ALT_THUMB_ORIGINAL;
    }

    public static String modeLabel(String mode) {
        if (AppForgeSettings.ALT_THUMB_DEARROW_ORIGINAL.equals(mode)) {
            return "DeArrow & Original thumbnails";
        }
        if (AppForgeSettings.ALT_THUMB_DEARROW_STILLS.equals(mode)) {
            return "DeArrow & Still captures";
        }
        if (AppForgeSettings.ALT_THUMB_STILLS.equals(mode)) {
            return "Still captures";
        }
        return "Original thumbnails";
    }

    public static String stillTimeLabel(String value) {
        if (AppForgeSettings.ALT_THUMB_TIME_BEGINNING.equals(value)) {
            return "Beginning of video";
        }
        if (AppForgeSettings.ALT_THUMB_TIME_END.equals(value)) {
            return "End of video";
        }
        return "Middle of video";
    }

    /** Extracts a YouTube video id from a thumbnail/video URL when possible. */
    public static String extractVideoId(String url) {
        if (url == null || url.isEmpty()) return null;
        try {
            Matcher matcher = VIDEO_ID_PATTERN.matcher(url);
            if (matcher.find()) return matcher.group(1);
            int vi = url.indexOf("/vi/");
            if (vi >= 0 && vi + 4 + 11 <= url.length()) {
                return url.substring(vi + 4, vi + 4 + 11);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static String buildDeArrowThumbnailUrl(String videoId, double timestampSeconds) {
        if (videoId == null || videoId.isEmpty()) return "";
        String base = AppForgeSettings.getString(
                AppForgeSettings.KEY_ALT_THUMB_API_ENDPOINT,
                AppForgeSettings.DEARROW_DEFAULT_ENDPOINT);
        if (base == null || base.trim().isEmpty()) {
            base = AppForgeSettings.DEARROW_DEFAULT_ENDPOINT;
        }
        base = base.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        if (base.contains("/api/v1/getThumbnail")) {
            if (timestampSeconds < 0.0) {
                return base + "?videoID=" + videoId;
            }
            return base + "?videoID=" + videoId + "&time=" + formatTime(timestampSeconds);
        }
        if (timestampSeconds < 0.0) {
            return base + "/api/v1/getThumbnail?videoID=" + videoId;
        }
        return base + "/api/v1/getThumbnail?videoID=" + videoId
                + "&time=" + formatTime(timestampSeconds);
    }

    public static String buildDeArrowBrandingUrl(String videoId) {
        if (videoId == null || videoId.isEmpty()) return "";
        return "https://sponsor.ajay.app/api/branding?videoID=" + videoId;
    }

    public static String buildStillCaptureUrl(String videoId) {
        if (videoId == null || videoId.isEmpty()) return "";
        String time = AppForgeSettings.getString(
                AppForgeSettings.KEY_ALT_THUMB_STILL_TIME,
                AppForgeSettings.ALT_THUMB_TIME_MIDDLE);
        int index = 2;
        if (AppForgeSettings.ALT_THUMB_TIME_BEGINNING.equals(time)) index = 1;
        else if (AppForgeSettings.ALT_THUMB_TIME_END.equals(time)) index = 3;
        boolean fast = AppForgeSettings.isEnabled(AppForgeSettings.KEY_ALT_THUMB_FAST_STILLS);
        String quality = fast ? "hq" : "maxres";
        return "https://i.ytimg.com/vi/" + videoId + "/" + quality + index + ".jpg";
    }

    /**
     * Resolves an alternative thumbnail URL for an original YouTube thumbnail
     * URL. Returns [originalUrl] when the selected surface mode keeps original
     * thumbnails or the video id cannot be parsed.
     */
    public static String resolveThumbnailUrl(String originalUrl) {
        if (originalUrl == null || originalUrl.isEmpty()) return originalUrl;
        try {
            String videoId = extractVideoId(originalUrl);
            if (videoId == null) return originalUrl;
            String mode = modeForSurface(surfaceNameFromCurrentUi());
            if (AppForgeSettings.ALT_THUMB_ORIGINAL.equals(mode)) return originalUrl;
            boolean deArrowEnabled = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_ALT_THUMB_DEARROW_ENABLED);
            boolean wantsDeArrow = !AppForgeSettings.ALT_THUMB_STILLS.equals(mode);
            String rewritten;
            if (wantsDeArrow && deArrowEnabled) {
                String endpoint = currentDeArrowEndpoint();
                CachedBranding cached = getBrandingCache(videoId, endpoint);
                if (cached != null) {
                    if (cached.branding != null && cached.branding.hasThumbnail) {
                        double timestamp = cached.branding.thumbnailTimestamp;
                        rewritten = buildDeArrowThumbnailUrl(
                                videoId, timestamp > 0.0 ? timestamp : -1.0);
                    } else {
                        // DeArrow miss or API unavailable: fall back per surface mode.
                        rewritten = fallbackUrlForMode(originalUrl, videoId, mode);
                    }
                } else {
                    // First request for this video: load the immediate fallback
                    // (original thumbnail / still capture) while resolving DeArrow
                    // branding asynchronously. Requesting DeArrow before knowing
                    // it exists returned 404s and left placeholders stuck until a
                    // later scroll/rebind retried the fallback.
                    scheduleBrandingFetch(videoId, endpoint);
                    rewritten = fallbackUrlForMode(originalUrl, videoId, mode);
                }
            } else if (AppForgeSettings.ALT_THUMB_DEARROW_ORIGINAL.equals(mode)) {
                return originalUrl;
            } else {
                rewritten = buildStillCaptureUrl(videoId);
            }
            logAction("Rewrote thumbnail " + videoId + " mode=" + mode
                    + " -> " + rewritten);
            return rewritten;
        } catch (Throwable ignored) {
            return originalUrl;
        }
    }

    private static String surfaceNameFromCurrentUi() {
        String key = settingKeyForCurrentSurface();
        if (AppForgeSettings.KEY_ALT_THUMB_SEARCH.equals(key)) return "search";
        if (AppForgeSettings.KEY_ALT_THUMB_PLAYER.equals(key)) return "player";
        if (AppForgeSettings.KEY_ALT_THUMB_SUBSCRIPTIONS.equals(key)) return "subscriptions";
        if (AppForgeSettings.KEY_ALT_THUMB_YOU.equals(key)) return "you";
        return "home";
    }

    private static String currentDeArrowEndpoint() {
        String base = AppForgeSettings.getString(
                AppForgeSettings.KEY_ALT_THUMB_API_ENDPOINT,
                AppForgeSettings.DEARROW_DEFAULT_ENDPOINT);
        if (base == null || base.trim().isEmpty()) {
            base = AppForgeSettings.DEARROW_DEFAULT_ENDPOINT;
        }
        base = base.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base;
    }

    private static String fallbackUrlForMode(String originalUrl, String videoId, String mode) {
        if (AppForgeSettings.ALT_THUMB_DEARROW_STILLS.equals(mode)) {
            return buildStillCaptureUrl(videoId);
        }
        return originalUrl;
    }

    private static CachedBranding getBrandingCache(String videoId, String endpoint) {
        CachedBranding cached;
        synchronized (BRANDING_CACHE) {
            cached = BRANDING_CACHE.get(videoId);
        }
        if (cached == null) return null;
        if (!endpoint.equals(cached.endpoint)) return null;
        long age = SystemClock.uptimeMillis() - cached.fetchedAtMs;
        if (cached.branding == null && age > BRANDING_FAILURE_RETRY_MS) return null;
        if (cached.branding != null && age > BRANDING_FRESH_MS) return null;
        return cached;
    }

    private static void scheduleBrandingFetch(final String videoId, final String endpoint) {
        if (videoId == null || videoId.isEmpty()) return;
        if (!BRANDING_PENDING.add(videoId)) return;
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                final Branding branding = fetchBranding(videoId);
                final long now = SystemClock.uptimeMillis();
                try {
                    MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            BRANDING_PENDING.remove(videoId);
                            BRANDING_CACHE.put(videoId,
                                    new CachedBranding(endpoint, branding, now));
                            if (branding == null) {
                                logAction("DeArrow API unavailable for " + videoId
                                        + "; using fallback");
                                maybeToastApiUnavailable();
                            } else if (!branding.hasThumbnail) {
                                logAction("DeArrow miss for " + videoId
                                        + "; using fallback");
                            } else {
                                logAction("DeArrow cached " + videoId + " time="
                                        + branding.thumbnailTimestamp);
                            }
                        }
                    });
                } catch (Throwable error) {
                    BRANDING_PENDING.remove(videoId);
                }
            }
        });
    }

    private static void maybeToastApiUnavailable() {
        try {
            if (!AppForgeSettings.isEnabled(AppForgeSettings.KEY_ALT_THUMB_SHOW_API_TOAST)) {
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (now - lastApiToastAt < TOAST_MIN_INTERVAL_MS) return;
            lastApiToastAt = now;
            Context context = AppForgeSettings.getAppContext();
            if (context != null) {
                Toast.makeText(context, "DeArrow API is not available",
                        Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Fetches DeArrow branding metadata for a video. Returns a Branding with
     * hasThumbnail=false on a successful response without a DeArrow thumbnail,
     * or null when the API is unavailable/fails.
     */
    public static Branding fetchBranding(String videoId) {
        if (videoId == null || videoId.isEmpty()) return null;
        HttpURLConnection connection = null;
        try {
            URL target = new URL(buildDeArrowBrandingUrl(videoId));
            connection = (HttpURLConnection) target.openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "AppForge Alternative Thumbnails");
            int status = connection.getResponseCode();
            if (status == 404) {
                // SponsorBlock/DeArrow returns 404 when the video has no
                // submitted branding/thumbnail; treat it as a DeArrow miss.
                logAction("Branding miss (404) for " + videoId);
                return new Branding(videoId, "", 0.0, false);
            }
            if (status != 200) {
                logAction("Branding HTTP " + status + " for " + videoId);
                return null;
            }
            InputStream stream = connection.getInputStream();
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            reader.close();
            JSONObject root = new JSONObject(body.toString());
            double bestTime = 0.0;
            boolean hasThumbnail = false;
            JSONArray thumbs = root.optJSONArray("thumbnails");
            if (thumbs != null && thumbs.length() > 0) {
                JSONObject best = thumbs.optJSONObject(0);
                if (best != null) {
                    bestTime = best.optDouble("timestamp", 0.0);
                    hasThumbnail = true;
                }
            }
            String title = "";
            JSONArray titles = root.optJSONArray("titles");
            if (titles != null && titles.length() > 0) {
                JSONObject best = titles.optJSONObject(0);
                if (best != null) title = best.optString("title", "");
            }
            logAction("Branding loaded for " + videoId + " time=" + bestTime
                    + " hasThumbnail=" + hasThumbnail);
            return new Branding(videoId, title, bestTime, hasThumbnail);
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "Branding failed for " + videoId, error);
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

    private static String formatTime(double seconds) {
        if (seconds < 0.0) seconds = 0.0;
        return String.format(Locale.US, "%.2f", seconds);
    }

    public static final class Branding {
        public final String videoId;
        public final String title;
        public final double thumbnailTimestamp;
        public final boolean hasThumbnail;

        Branding(String videoId, String title, double thumbnailTimestamp, boolean hasThumbnail) {
            this.videoId = videoId;
            this.title = title == null ? "" : title;
            this.thumbnailTimestamp = Math.max(0.0, thumbnailTimestamp);
            this.hasThumbnail = hasThumbnail;
        }
    }

    private static void logAction(String message) {
        int index = ACTION_LOGS.incrementAndGet();
        if (index > 80) return;
        try {
            AppForgeLog.info(TAG, message);
        } catch (Throwable ignored) {
        }
    }
}
