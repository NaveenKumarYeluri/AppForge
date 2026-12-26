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
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runtime helper for the ported SponsorBlock settings page.
 *
 * Independent AppForge implementation inspired by ReVanced Extended's
 * SponsorBlock options (SponsorBlock API segment skipping). No ReVanced code is
 * copied. Segments are fetched from the public SponsorBlock API and skipped or
 * offered through an overlay Skip/Undo button using AppForge's own preference
 * keys and player controller hooks.
 */
public final class AppForgeSponsorBlock {
    private static final String TAG = "AppForgeSponsorBlock";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final AtomicInteger ACTION_LOGS = new AtomicInteger();

    public static final String[] CATEGORY_IDS = new String[] {
            "sponsor", "selfpromo", "interaction", "poi_highlight", "intro",
            "outro", "preview", "hook", "filler", "music_offtopic"
    };
    private static final String[] CATEGORY_LABELS = new String[] {
            "Sponsor",
            "Unpaid / Self Promotion",
            "Interaction Reminder (Subscribe)",
            "Highlight",
            "Intermission / Intro Animation",
            "Endcards / Credits",
            "Preview / Recap",
            "Hook / Greetings",
            "Tangent / Jokes",
            "Music: Non-Music Section"
    };
    private static final String[] CATEGORY_DESCRIPTIONS = new String[] {
            "Paid promotion, paid referrals and direct advertisements. Not for self-promotion or free shout-outs to causes/creators/websites/products they like.",
            "Similar to Sponsor except for unpaid or self promotion. Includes sections about merchandise, donations, or information about who they collaborated with.",
            "A short reminder to like, subscribe or follow them in the middle of content. If it is long or about something specific, it should instead be under self promotion.",
            "The part of the video that most people are looking for.",
            "An interval without actual content. Could be a pause, static frame, or repeating animation. Does not include transitions containing information.",
            "Credits or when the YouTube endcards appear. Not for conclusions with information.",
            "Collection of clips that show what is coming up or what happened in the video or in other videos of a series, where all information is repeated elsewhere.",
            "Narrated trailers for the upcoming video, greetings and goodbyes. Does not include sections that add additional content.",
            "Tangential scenes or jokes that are not required to understand the main content of the video. Does not include sections providing context or background details.",
            "Only for use in music videos. Sections of music videos without music, that are not already covered by another category."
    };
    private static final String[] BEHAVIOR_VALUES = new String[] {
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP_ONCE,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_BUTTON,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SEEKBAR,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_DISABLE
    };
    private static final String[] BEHAVIOR_LABELS = new String[] {
            "Skip automatically",
            "Skip automatically once",
            "Show a Skip button",
            "Show in seekbar",
            "Disable"
    };
    private static final String[] DEFAULT_BEHAVIORS = new String[] {
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_BUTTON,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SEEKBAR,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP,
            AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP
    };
    private static final String[] DEFAULT_COLORS = new String[] {
            "#00D400", "#FFFF00", "#CC00FF", "#FF1684", "#00FFFF",
            "#0202ED", "#008FD6", "#FF6666", "#7300FF", "#FF9900"
    };

    private static final class Segment {
        final String uuid;
        final String category;
        final String actionType;
        long startMs;
        long endMs;

        Segment(String uuid, String category, String actionType, long startMs, long endMs) {
            this.uuid = uuid == null ? "" : uuid;
            this.category = category == null ? "" : category;
            this.actionType = actionType == null ? "skip" : actionType;
            this.startMs = startMs;
            this.endMs = endMs;
        }

        long durationMs() {
            return Math.max(0L, endMs - startMs);
        }
    }

    private static final Object LOCK = new Object();
    private static volatile String currentVideoId = "";
    private static volatile String segmentsVideoId = "";
    private static volatile List<Segment> segments = Collections.emptyList();
    private static volatile boolean fetchInFlight;
    private static volatile long lastFetchAttempt;
    private static final Set<String> SKIPPED_ONCE =
            Collections.synchronizedSet(new HashSet<String>());
    private static final Set<String> UNDONE =
            Collections.synchronizedSet(new HashSet<String>());
    private static volatile boolean polling;
    private static volatile Segment lastSkipSegment;
    private static volatile long lastSkipUptime;

    private static volatile String overlayLabel = "";
    private static volatile String overlayAction = "";
    private static volatile Segment overlaySegment;
    private static volatile long overlayExpiresAt;
    private static volatile long overlayUndoStartMs;
    private static volatile long overlayUndoDurationMs;

    private AppForgeSponsorBlock() {
    }

    // ------------------------------------------------------------------
    // Category metadata / keys used by AppForge Settings UI
    // ------------------------------------------------------------------

    public static boolean isKnownCategory(String category) {
        if (category == null) return false;
        for (String id : CATEGORY_IDS) {
            if (id.equals(category)) return true;
        }
        return false;
    }

    public static String categoryLabel(String category) {
        int index = categoryIndex(category);
        return index < 0 ? (category == null ? "" : category) : CATEGORY_LABELS[index];
    }

    public static String categoryDescription(String category) {
        int index = categoryIndex(category);
        return index < 0 ? "" : CATEGORY_DESCRIPTIONS[index];
    }

    public static String categoryBehaviorKey(String category) {
        return "sponsorblock_category_" + category;
    }

    public static String categoryColorKey(String category) {
        return "sponsorblock_category_" + category + "_color";
    }

    public static String defaultBehavior(String category) {
        int index = categoryIndex(category);
        return index < 0 ? AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP : DEFAULT_BEHAVIORS[index];
    }

    public static String defaultColor(String category) {
        int index = categoryIndex(category);
        return index < 0 ? "#00D400" : DEFAULT_COLORS[index];
    }

    public static String[] behaviorValues() {
        return BEHAVIOR_VALUES.clone();
    }

    public static String[] behaviorLabels() {
        return BEHAVIOR_LABELS.clone();
    }

    public static String behaviorLabel(String value) {
        for (int i = 0; i < BEHAVIOR_VALUES.length; i++) {
            if (BEHAVIOR_VALUES[i].equals(value)) return BEHAVIOR_LABELS[i];
        }
        return BEHAVIOR_LABELS[0];
    }

    private static int categoryIndex(String category) {
        if (category == null) return -1;
        for (int i = 0; i < CATEGORY_IDS.length; i++) {
            if (CATEGORY_IDS[i].equals(category)) return i;
        }
        return -1;
    }

    public static String behaviorFor(String category) {
        try {
            String key = categoryBehaviorKey(category);
            String value = AppForgeSettings.getString(key, defaultBehavior(category));
            for (String known : BEHAVIOR_VALUES) {
                if (known.equals(value)) return value;
            }
        } catch (Throwable ignored) {
        }
        return defaultBehavior(category);
    }

    public static String colorFor(String category) {
        try {
            return AppForgeSettings.getString(
                    categoryColorKey(category), defaultColor(category));
        } catch (Throwable ignored) {
            return defaultColor(category);
        }
    }

    public static boolean enabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_SPONSORBLOCK_ENABLED);
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Player callbacks
    // ------------------------------------------------------------------

    /** Called when YouTube resolves a new video id. */
    public static void onVideoChanged(String videoId) {
        if (videoId == null || videoId.isEmpty() || "null".equals(videoId)) return;
        boolean changed;
        synchronized (LOCK) {
            changed = !videoId.equals(currentVideoId);
            currentVideoId = videoId;
            if (changed) {
                segments = Collections.emptyList();
                segmentsVideoId = "";
                lastFetchAttempt = 0L;
                lastSkipSegment = null;
                lastSkipUptime = 0L;
                SKIPPED_ONCE.clear();
                UNDONE.clear();
                clearOverlayLocked();
            }
        }
        if (changed && overlayLabel != null) {
            // Nothing to refresh when no overlay was shown; keeps call cheap.
        }
        if (!enabled()) {
            stopPolling();
            return;
        }
        ensureSegments(videoId, false);
    }

    /** Called on every player playback state transition. */
    public static void onPlaybackState(Object controller, String stateName) {
        if (!enabled()) {
            stopPolling();
            clearOverlay();
            return;
        }
        if (stateName == null || stateName.isEmpty()) return;
        boolean playing = stateName.contains("PLAYING")
                || stateName.contains("BUFFERING")
                || stateName.contains("PLAYBACK_LOADED");
        if (playing) {
            if (!currentVideoId.isEmpty()) {
                ensureSegments(currentVideoId, false);
            }
            startPolling();
        } else if (stateName.contains("PAUSED")
                || stateName.contains("ENDED")
                || stateName.contains("IDLE")
                || stateName.contains("STOPPED")) {
            stopPolling();
        }
    }

    private static void ensureSegments(String videoId, boolean force) {
        if (videoId == null || videoId.isEmpty() || "null".equals(videoId)) return;
        if (!enabled()) return;
        long now = SystemClock.uptimeMillis();
        synchronized (LOCK) {
            if (fetchInFlight) return;
            if (!force && videoId.equals(segmentsVideoId)) return;
            if (!force && now - lastFetchAttempt < 15000L) return;
            fetchInFlight = true;
            lastFetchAttempt = now;
        }
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                List<Segment> fetched = null;
                boolean apiUnavailable = false;
                try {
                    fetched = fetchSegments(videoId);
                } catch (Throwable error) {
                    apiUnavailable = true;
                    logAction("SponsorBlock fetch failed for " + videoId + ": " + error);
                }
                final List<Segment> result = fetched;
                final boolean unavailable = apiUnavailable;
                synchronized (LOCK) {
                    fetchInFlight = false;
                    lastFetchAttempt = SystemClock.uptimeMillis();
                }
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        if (!videoId.equals(currentVideoId)) return;
                        if (result == null) {
                            if (unavailable && apiToastEnabled()) {
                                toast("SponsorBlock API is not available");
                            }
                            if (apiToastEnabled()) {
                                logAction("API not available for " + videoId);
                            }
                            return;
                        }
                        segments = result;
                        segmentsVideoId = videoId;
                        logAction("Loaded " + result.size() + " segments for " + videoId);
                    }
                });
            }
        });
    }

    private static List<Segment> fetchSegments(String videoId) {
        HttpURLConnection connection = null;
        try {
            String base = AppForgeSettings.getString(
                    AppForgeSettings.KEY_SPONSORBLOCK_API_URL,
                    AppForgeSettings.SPONSORBLOCK_DEFAULT_API_URL);
            if (base == null || base.trim().isEmpty()) {
                base = AppForgeSettings.SPONSORBLOCK_DEFAULT_API_URL;
            }
            base = base.trim();
            while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
            String categoriesJson = categoriesJson();
            StringBuilder url = new StringBuilder(base)
                    .append("/api/skipSegments?videoID=")
                    .append(URLEncoder.encode(videoId, "UTF-8"))
                    .append("&categories=")
                    .append(URLEncoder.encode(categoriesJson, "UTF-8"));
            String userId = AppForgeSettings.getString(
                    AppForgeSettings.KEY_SPONSORBLOCK_USER_ID, "");
            if (userId != null && !userId.trim().isEmpty()) {
                url.append("&userID=").append(URLEncoder.encode(userId.trim(), "UTF-8"));
            }
            logAction("GET " + url);
            URL target = new URL(url.toString());
            connection = (HttpURLConnection) target.openConnection();
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "AppForge SponsorBlock");
            int status = connection.getResponseCode();
            if (status == 404) {
                logAction("No segments for " + videoId);
                return new ArrayList<Segment>();
            }
            if (status != 200) {
                throw new IllegalStateException("HTTP " + status);
            }
            InputStream stream = connection.getInputStream();
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8));
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            reader.close();
            return parseSegments(body.toString(), videoId);
        } catch (Throwable error) {
            logAction("fetch error: " + error);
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

    private static String categoriesJson() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < CATEGORY_IDS.length; i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(CATEGORY_IDS[i]).append('"');
        }
        sb.append(']');
        return sb.toString();
    }

    private static List<Segment> parseSegments(String json, String videoId) {
        List<Segment> result = new ArrayList<Segment>();
        double minSeconds = minSegmentDurationSeconds();
        long minMs = Math.round(minSeconds * 1000.0);
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) continue;
                String category = item.optString("category", "");
                if (!isKnownCategory(category)) continue;
                String behavior = behaviorFor(category);
                if (AppForgeSettings.SPONSORBLOCK_BEHAVIOR_DISABLE.equals(behavior)) continue;
                String actionType = item.optString("actionType", "skip");
                if ("mute".equals(actionType) || "full".equals(actionType)) {
                    // Mute/full-segment action types are not wired yet; skip
                    // instead of muting incorrectly.
                    continue;
                }
                long startMs = -1L;
                long endMs = -1L;
                JSONArray segmentArray = item.optJSONArray("segment");
                if (segmentArray != null && segmentArray.length() >= 2) {
                    startMs = Math.round(segmentArray.optDouble(0, 0.0) * 1000.0);
                    endMs = Math.round(segmentArray.optDouble(1, 0.0) * 1000.0);
                } else if (item.has("startTime") && item.has("endTime")) {
                    startMs = Math.round(item.optDouble("startTime", 0.0) * 1000.0);
                    endMs = Math.round(item.optDouble("endTime", 0.0) * 1000.0);
                }
                if (startMs < 0L || endMs <= startMs) continue;
                if (minMs > 0L && endMs - startMs < minMs) continue;
                String uuid = item.optString("UUID", "");
                result.add(new Segment(uuid, category, actionType, startMs, endMs));
            }
            Collections.sort(result, new java.util.Comparator<Segment>() {
                @Override
                public int compare(Segment a, Segment b) {
                    if (a.startMs < b.startMs) return -1;
                    if (a.startMs > b.startMs) return 1;
                    return 0;
                }
            });
            return result;
        } catch (Throwable error) {
            logAction("parse error for " + videoId + ": " + error);
            return null;
        }
    }

    private static double minSegmentDurationSeconds() {
        try {
            String value = AppForgeSettings.getString(
                    AppForgeSettings.KEY_SPONSORBLOCK_MIN_SEGMENT_DURATION, "0.0");
            return Double.parseDouble(value.trim());
        } catch (Throwable ignored) {
            return 0.0;
        }
    }

    private static int durationSeconds(String key, int fallback) {
        try {
            int value = AppForgeSettings.getInt(key, fallback);
            if (value < 1) value = 1;
            if (value > 10) value = 10;
            return value;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static boolean apiToastEnabled() {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_SPONSORBLOCK_SHOW_API_TOAST);
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Polling and skip logic
    // ------------------------------------------------------------------

    private static final Runnable POLL = new Runnable() {
        @Override
        public void run() {
            polling = false;
            if (!enabled()) {
                clearOverlay();
                return;
            }
            long now = SystemClock.uptimeMillis();
            expireOverlay(now);
            long positionMs = AppForgePlayer.playbackTimeMsQuiet();
            if (positionMs > 0L || !segments.isEmpty()) {
                processPosition(positionMs, now);
            }
            if (!refreshOverlayIfChanged()) {
                scheduleNextPoll();
            } else {
                scheduleNextPoll();
            }
        }
    };

    private static void startPolling() {
        if (polling) return;
        polling = true;
        MAIN.postDelayed(POLL, 250L);
    }

    private static void stopPolling() {
        polling = false;
        MAIN.removeCallbacks(POLL);
    }

    private static void scheduleNextPoll() {
        if (!enabled()) return;
        polling = true;
        MAIN.postDelayed(POLL, 350L);
    }

    private static boolean refreshOverlayIfChanged() {
        // Placeholder hook kept for clarity; overlay actions refresh themselves.
        return false;
    }

    private static void processPosition(long positionMs, long now) {
        List<Segment> current = segments;
        if (current == null || current.isEmpty()) return;
        for (Segment segment : current) {
            String behavior = behaviorFor(segment.category);
            if (AppForgeSettings.SPONSORBLOCK_BEHAVIOR_DISABLE.equals(behavior)) continue;
            if (AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SEEKBAR.equals(behavior)) continue;
            boolean inSegment = positionMs >= Math.max(0L, segment.startMs - 300L)
                    && positionMs < segment.endMs;
            if (!inSegment) {
                if ("skip".equals(overlayAction) && overlaySegment == segment
                        && positionMs >= segment.endMs) {
                    clearOverlay();
                }
                continue;
            }
            if (UNDONE.contains(segment.uuid)) continue;
            if (AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP_ONCE.equals(behavior)
                    && SKIPPED_ONCE.contains(segment.uuid)) {
                continue;
            }
            if (lastSkipSegment == segment && now - lastSkipUptime < 2500L) {
                continue;
            }
            if (AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP.equals(behavior)
                    || AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP_ONCE.equals(behavior)) {
                skipSegment(segment, positionMs, behavior, now);
                return;
            }
            if (AppForgeSettings.SPONSORBLOCK_BEHAVIOR_BUTTON.equals(behavior)) {
                if (!"skip".equals(overlayAction) || overlaySegment != segment) {
                    long duration = autoHideSkipButton()
                            ? durationSeconds(AppForgeSettings.KEY_SPONSORBLOCK_SKIP_BUTTON_DURATION, 5) * 1000L
                            : 0L;
                    showSkipButton(segment, now, duration);
                }
                return;
            }
        }
    }

    private static void skipSegment(Segment segment, long positionMs,
                                    String behavior, long now) {
        if (!AppForgePlayer.seekPlayerToMs(segment.endMs)) {
            logAction("seek failed for " + segment.category
                    + " at " + segment.startMs + "-" + segment.endMs);
            return;
        }
        lastSkipSegment = segment;
        lastSkipUptime = now;
        if (AppForgeSettings.SPONSORBLOCK_BEHAVIOR_SKIP_ONCE.equals(behavior)) {
            SKIPPED_ONCE.add(segment.uuid);
        }
        recordSkip(segment, 1);
        logAction("Skipped " + segment.category + " "
                + formatTime(segment.startMs) + "-" + formatTime(segment.endMs)
                + " behavior=" + behavior);
        if (showUndoSkipToast()) {
            showUndoAction(segment, now);
        } else {
            clearOverlay();
        }
    }

    private static void showSkipButton(Segment segment, long now, long durationMs) {
        boolean compact = false;
        try {
            compact = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_COMPACT_SKIP_BUTTON);
        } catch (Throwable ignored) {
        }
        String label = compact ? "Skip" : "Skip " + shortCategoryLabel(segment.category);
        setOverlay("skip", segment, label, durationMs > 0L ? now + durationMs : 0L);
        logAction("Showing skip button for " + segment.category);
    }

    private static void showUndoAction(Segment segment, long now) {
        long durationMs = durationSeconds(
                AppForgeSettings.KEY_SPONSORBLOCK_SKIP_TOAST_DURATION, 5) * 1000L;
        overlayUndoStartMs = segment.startMs;
        overlayUndoDurationMs = segment.durationMs();
        setOverlay("undo", segment, "Undo skip", now + durationMs);
        toast("Skipped " + categoryLabel(segment.category));
    }

    private static void setOverlay(String action, Segment segment,
                                   String label, long expiresAt) {
        overlayAction = action == null ? "" : action;
        overlaySegment = segment;
        overlayLabel = label == null ? "" : label;
        overlayExpiresAt = expiresAt;
        AppForgePlayer.refreshSponsorOverlay();
    }

    private static void clearOverlay() {
        boolean had;
        synchronized (LOCK) {
            had = !overlayLabel.isEmpty() || !overlayAction.isEmpty();
            clearOverlayLocked();
        }
        if (had) AppForgePlayer.refreshSponsorOverlay();
    }

    private static void clearOverlayLocked() {
        overlayAction = "";
        overlaySegment = null;
        overlayLabel = "";
        overlayExpiresAt = 0L;
    }

    private static void expireOverlay(long now) {
        String action = overlayAction;
        if (action.isEmpty()) return;
        if ("undo".equals(action)) {
            if (now >= overlayExpiresAt) clearOverlay();
            return;
        }
        if ("skip".equals(action) && overlayExpiresAt > 0L && now >= overlayExpiresAt) {
            clearOverlay();
        }
    }

    private static boolean autoHideSkipButton() {
        try {
            return AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_AUTO_HIDE_SKIP_BUTTON);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean showUndoSkipToast() {
        try {
            return AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_SHOW_UNDO_SKIP_TOAST);
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Overlay button callbacks used by AppForgePlayer
    // ------------------------------------------------------------------

    public static String getOverlayButtonLabel() {
        if (!enabled()) return "";
        return overlayLabel == null ? "" : overlayLabel;
    }

    public static void onOverlayButtonClicked() {
        String action = overlayAction;
        Segment segment = overlaySegment;
        if (action.isEmpty() || segment == null) return;
        long now = SystemClock.uptimeMillis();
        if ("undo".equals(action)) {
            long target = Math.max(0L, overlayUndoStartMs);
            boolean ok = AppForgePlayer.seekPlayerToMs(target);
            if (ok) {
                UNDONE.add(segment.uuid);
                recordSkip(segment, -1);
                logAction("Undid skip for " + segment.category + " to " + formatTime(target));
                toast("Skip undone");
            } else {
                logAction("undo seek failed");
            }
            clearOverlay();
            return;
        }
        if ("skip".equals(action)) {
            if (AppForgePlayer.seekPlayerToMs(segment.endMs)) {
                lastSkipSegment = segment;
                lastSkipUptime = now;
                recordSkip(segment, 1);
                logAction("Skipped via button " + segment.category
                        + " " + formatTime(segment.startMs) + "-" + formatTime(segment.endMs));
                if (showUndoSkipToast()) {
                    showUndoAction(segment, now);
                } else {
                    clearOverlay();
                }
            } else {
                logAction("button seek failed for " + segment.category);
                clearOverlay();
            }
        }
    }

    // ------------------------------------------------------------------
    // Stats
    // ------------------------------------------------------------------

    private static void recordSkip(Segment segment, int direction) {
        try {
            int count = AppForgeSettings.getInt(
                    AppForgeSettings.KEY_SPONSORBLOCK_SKIPPED_SEGMENTS, 0)
                    + (direction >= 0 ? 1 : -1);
            if (count < 0) count = 0;
            long saved = AppForgeSettings.getInt(
                    AppForgeSettings.KEY_SPONSORBLOCK_SKIPPED_MS, 0);
            saved += (direction >= 0 ? 1 : -1) * segment.durationMs();
            if (saved < 0L) saved = 0L;
            if (saved > Integer.MAX_VALUE) saved = Integer.MAX_VALUE;
            AppForgeSettings.setInt(null, AppForgeSettings.KEY_SPONSORBLOCK_SKIPPED_SEGMENTS, count);
            AppForgeSettings.setInt(null, AppForgeSettings.KEY_SPONSORBLOCK_SKIPPED_MS, (int) saved);
        } catch (Throwable ignored) {
        }
    }

    public static String formatStats() {
        int count;
        int savedMs;
        try {
            count = AppForgeSettings.getInt(
                    AppForgeSettings.KEY_SPONSORBLOCK_SKIPPED_SEGMENTS, 0);
            savedMs = AppForgeSettings.getInt(
                    AppForgeSettings.KEY_SPONSORBLOCK_SKIPPED_MS, 0);
        } catch (Throwable ignored) {
            count = 0;
            savedMs = 0;
        }
        long totalSeconds = Math.max(0L, savedMs / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        String savedText = minutes > 0L
                ? minutes + " minute" + (minutes == 1L ? "" : "s") + " "
                    + seconds + " second" + (seconds == 1L ? "" : "s")
                : seconds + " second" + (seconds == 1L ? "" : "s");
        return "You've skipped " + count + " segment" + (count == 1 ? "" : "s")
                + "\nThat's " + savedText;
    }

    // ------------------------------------------------------------------
    // Import / Export SponsorBlock JSON
    // ------------------------------------------------------------------

    public static String exportJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("enabled", AppForgeSettings.isEnabled(AppForgeSettings.KEY_SPONSORBLOCK_ENABLED));
            JSONObject categories = new JSONObject();
            for (String id : CATEGORY_IDS) {
                JSONObject category = new JSONObject();
                category.put("behavior", behaviorFor(id));
                category.put("color", colorFor(id));
                categories.put(id, category);
            }
            root.put("categories", categories);
            root.put("skipButtonDuration", AppForgeSettings.getInt(
                    AppForgeSettings.KEY_SPONSORBLOCK_SKIP_BUTTON_DURATION, 5));
            root.put("skipToastDuration", AppForgeSettings.getInt(
                    AppForgeSettings.KEY_SPONSORBLOCK_SKIP_TOAST_DURATION, 5));
            root.put("adjustNewSegmentStep", AppForgeSettings.getInt(
                    AppForgeSettings.KEY_SPONSORBLOCK_ADJUST_STEP_MS, 150));
            root.put("minimumSegmentDuration", AppForgeSettings.getString(
                    AppForgeSettings.KEY_SPONSORBLOCK_MIN_SEGMENT_DURATION, "0.0"));
            root.put("apiUrl", AppForgeSettings.getString(
                    AppForgeSettings.KEY_SPONSORBLOCK_API_URL,
                    AppForgeSettings.SPONSORBLOCK_DEFAULT_API_URL));
            root.put("privateUserId", AppForgeSettings.getString(
                    AppForgeSettings.KEY_SPONSORBLOCK_USER_ID, ""));
            root.put("showVotingButton", AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_SHOW_VOTING_BUTTON));
            root.put("useCompactSkipButton", AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_COMPACT_SKIP_BUTTON));
            root.put("autoHideSkipButton", AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_AUTO_HIDE_SKIP_BUTTON));
            root.put("showUndoSkipToast", AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_SHOW_UNDO_SKIP_TOAST));
            root.put("showVideoLengthWithoutSegments", AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_SHOW_VIDEO_LENGTH_WITHOUT_SEGMENTS));
            root.put("useSquareLayout", AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_USE_SQUARE_LAYOUT));
            root.put("showCreateNewSegmentButton", AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_SHOW_CREATE_SEGMENT_BUTTON));
            root.put("showToastIfApiNotAvailable", AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_SHOW_API_TOAST));
            root.put("enableSkipCountTracking", AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_SPONSORBLOCK_ENABLE_SKIP_TRACKING));
            return root.toString(2);
        } catch (Throwable ignored) {
            return "{}";
        }
    }

    public static int importJson(String json) {
        if (json == null || json.trim().isEmpty()) return -1;
        try {
            JSONObject root = new JSONObject(json);
            int count = 0;
            if (root.has("enabled")) {
                AppForgeSettings.setEnabled(AppForgeSettings.KEY_SPONSORBLOCK_ENABLED,
                        root.optBoolean("enabled"));
                count++;
            }
            JSONObject categories = root.optJSONObject("categories");
            if (categories != null) {
                for (String id : CATEGORY_IDS) {
                    JSONObject category = categories.optJSONObject(id);
                    if (category != null) {
                        String behavior = category.optString("behavior", "");
                        if (isBehavior(behavior)) {
                            AppForgeSettings.setString(categoryBehaviorKey(id), behavior);
                            count++;
                        }
                        String color = category.optString("color", "");
                        if (!color.isEmpty()) {
                            AppForgeSettings.setString(categoryColorKey(id), color);
                            count++;
                        }
                    } else if (categories.has(id)) {
                        String behavior = categories.optString(id, "");
                        if (isBehavior(behavior)) {
                            AppForgeSettings.setString(categoryBehaviorKey(id), behavior);
                            count++;
                        }
                    }
                }
            }
            count += importBool(root, "showVotingButton",
                    AppForgeSettings.KEY_SPONSORBLOCK_SHOW_VOTING_BUTTON);
            count += importBool(root, "useCompactSkipButton",
                    AppForgeSettings.KEY_SPONSORBLOCK_COMPACT_SKIP_BUTTON);
            count += importBool(root, "autoHideSkipButton",
                    AppForgeSettings.KEY_SPONSORBLOCK_AUTO_HIDE_SKIP_BUTTON);
            count += importBool(root, "showUndoSkipToast",
                    AppForgeSettings.KEY_SPONSORBLOCK_SHOW_UNDO_SKIP_TOAST);
            count += importBool(root, "showVideoLengthWithoutSegments",
                    AppForgeSettings.KEY_SPONSORBLOCK_SHOW_VIDEO_LENGTH_WITHOUT_SEGMENTS);
            count += importBool(root, "useSquareLayout",
                    AppForgeSettings.KEY_SPONSORBLOCK_USE_SQUARE_LAYOUT);
            count += importBool(root, "showCreateNewSegmentButton",
                    AppForgeSettings.KEY_SPONSORBLOCK_SHOW_CREATE_SEGMENT_BUTTON);
            count += importBool(root, "showToastIfApiNotAvailable",
                    AppForgeSettings.KEY_SPONSORBLOCK_SHOW_API_TOAST);
            count += importBool(root, "enableSkipCountTracking",
                    AppForgeSettings.KEY_SPONSORBLOCK_ENABLE_SKIP_TRACKING);
            count += importInt(root, "skipButtonDuration",
                    AppForgeSettings.KEY_SPONSORBLOCK_SKIP_BUTTON_DURATION);
            count += importInt(root, "skipToastDuration",
                    AppForgeSettings.KEY_SPONSORBLOCK_SKIP_TOAST_DURATION);
            count += importInt(root, "adjustNewSegmentStep",
                    AppForgeSettings.KEY_SPONSORBLOCK_ADJUST_STEP_MS);
            count += importString(root, "minimumSegmentDuration",
                    AppForgeSettings.KEY_SPONSORBLOCK_MIN_SEGMENT_DURATION);
            count += importString(root, "apiUrl",
                    AppForgeSettings.KEY_SPONSORBLOCK_API_URL);
            count += importString(root, "privateUserId",
                    AppForgeSettings.KEY_SPONSORBLOCK_USER_ID);
            if (count == 0 && root.length() > 0) {
                // Unknown JSON with no recognised keys still counts as parse fail
                return -1;
            }
            return count;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static boolean isBehavior(String value) {
        for (String known : BEHAVIOR_VALUES) {
            if (known.equals(value)) return true;
        }
        return false;
    }

    private static int importBool(JSONObject root, String jsonKey, String settingKey) {
        if (!root.has(jsonKey)) return 0;
        AppForgeSettings.setEnabled(settingKey, root.optBoolean(jsonKey));
        return 1;
    }

    private static int importInt(JSONObject root, String jsonKey, String settingKey) {
        if (!root.has(jsonKey)) return 0;
        int value = root.optInt(jsonKey, -1);
        if (value < 0) return 0;
        AppForgeSettings.setString(settingKey, String.valueOf(value));
        return 1;
    }

    private static int importString(JSONObject root, String jsonKey, String settingKey) {
        if (!root.has(jsonKey)) return 0;
        String value = root.optString(jsonKey, "");
        AppForgeSettings.setString(settingKey, value);
        return 1;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static String shortCategoryLabel(String category) {
        if ("sponsor".equals(category)) return "Sponsor";
        if ("selfpromo".equals(category)) return "Self Promo";
        if ("interaction".equals(category)) return "Interaction";
        if ("poi_highlight".equals(category)) return "Highlight";
        if ("intro".equals(category)) return "Intro";
        if ("outro".equals(category)) return "Outro";
        if ("preview".equals(category)) return "Preview";
        if ("hook".equals(category)) return "Hook";
        if ("filler".equals(category)) return "Tangent";
        if ("music_offtopic".equals(category)) return "Non-Music";
        return category == null ? "Segment" : category;
    }

    private static String formatTime(long ms) {
        long seconds = Math.max(0L, ms / 1000L);
        return String.format(Locale.US, "%d:%02d", seconds / 60L, seconds % 60L);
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
