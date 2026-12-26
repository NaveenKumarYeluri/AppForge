package dev.appforge.settings;

import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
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
                rewritten = buildDeArrowThumbnailUrl(videoId, -1.0);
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

    /**
     * Fetches DeArrow branding metadata for a video. Intended for a future
     * thumbnail/title hook; returns null when unavailable.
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
            if (connection.getResponseCode() != 200) return null;
            InputStream stream = connection.getInputStream();
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            reader.close();
            JSONObject root = new JSONObject(body.toString());
            double bestTime = 0.0;
            JSONArray thumbs = root.optJSONArray("thumbnails");
            if (thumbs != null && thumbs.length() > 0) {
                JSONObject best = thumbs.optJSONObject(0);
                if (best != null) bestTime = best.optDouble("timestamp", 0.0);
            }
            String title = "";
            JSONArray titles = root.optJSONArray("titles");
            if (titles != null && titles.length() > 0) {
                JSONObject best = titles.optJSONObject(0);
                if (best != null) title = best.optString("title", "");
            }
            logAction("Branding loaded for " + videoId + " time=" + bestTime);
            return new Branding(videoId, title, bestTime);
        } catch (Throwable error) {
            logAction("Branding failed for " + videoId + ": " + error);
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

        Branding(String videoId, String title, double thumbnailTimestamp) {
            this.videoId = videoId;
            this.title = title == null ? "" : title;
            this.thumbnailTimestamp = Math.max(0.0, thumbnailTimestamp);
        }
    }

    private static void logAction(String message) {
        int index = ACTION_LOGS.incrementAndGet();
        if (index > 80) return;
        try {
            Log.i(TAG, message);
        } catch (Throwable ignored) {
        }
    }
}
