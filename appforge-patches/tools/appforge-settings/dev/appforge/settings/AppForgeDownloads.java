package dev.appforge.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * AppForge's independent in-app video downloader.
 *
 * The backend follows the InnerTube client/fallback workflow used by yt-dlp:
 * resolve available streams through AppForge's own player-info helper, retry
 * and resume direct media downloads, offer a quality picker, download
 * video-only and audio-only tracks, mux AVC video + AAC audio into MP4
 * on-device with MediaExtractor/MediaMuxer, and save the result under
 * Download/AppForge. Audio-only downloads are saved as M4A AAC or WebM Opus.
 * This implementation is written independently for AppForge after studying
 * yt-dlp's approach; no yt-dlp or NewPipe code is used.
 */
public final class AppForgeDownloads {

    private static final String TAG = "AppForgeDownloads";
    private static final String CHANNEL_ID = "appforge_downloads";
    private static final String FOLDER_NAME = "AppForge";
    private static final int REQUEST_STORAGE = 4831;
    private static final int TYPE_PROGRESSIVE = 0;
    private static final int TYPE_MUXED = 1;
    private static final int TYPE_AUDIO = 2;
    private static final String DEFAULT_USER_AGENT =
            "com.google.android.youtube/21.23.485 (Linux; U; Android)";

    private static final ExecutorService EXECUTOR =
            Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicInteger NEXT_NOTIFICATION_ID =
            new AtomicInteger(4210);

    private AppForgeDownloads() {
    }

    private static final class DownloadOption {
        int type;
        String label;
        String url;
        String audioUrl;
        String extension;
        String audioExtension;
        String mime;
        String formatName;
        String qualityText;
        String sizeText;
        int height;
        int bitrate;
        long videoBytes;
        long audioBytes;
        long totalBytes;
    }

    private static final class VideoInfo {
        String videoId = "";
        String title = "";
        String author = "";
        String userAgent = "";
        String visitorData = "";
        String error = "";
        final List<DownloadOption> options = new ArrayList<DownloadOption>();
    }

    /** Hook entry point from the watch-page Download action. */
    public static boolean openDownloadDialog(Context context, final String videoId) {
        if (videoId == null || videoId.trim().isEmpty()
                || "null".equalsIgnoreCase(videoId.trim())) {
            toast(context, "No video is playing");
            return false;
        }
        final Context appContext = context != null
                ? (context.getApplicationContext() != null
                ? context.getApplicationContext() : context)
                : AppForgeSettings.getAppContext();
        final Activity activity = resolveActivity(context);
        if (activity == null || activity.isFinishing()) {
            toast(appContext, "Open a video before downloading");
            return false;
        }
        final String id = videoId.trim();
        final AlertDialog loading = buildLoadingDialog(activity);
        try {
            loading.show();
        } catch (Throwable ignored) {
        }
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                final VideoInfo info = fetchVideoInfo(id);
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        dismissQuietly(loading);
                        Activity current = resolveActivity(activity);
                        if (current == null) current = activity;
                        if (current == null || current.isFinishing()) {
                            toast(appContext, info.options.isEmpty()
                                    ? "Download unavailable: " + info.error
                                    : "Download ready");
                            return;
                        }
                        if (info.options.isEmpty()) {
                            showErrorDialog(current, info.error);
                            return;
                        }
                        showOptionsDialog(current, info);
                    }
                });
            }
        });
        return true;
    }

    private static Activity resolveActivity(Context context) {
        if (context instanceof Activity) {
            Activity activity = (Activity) context;
            if (!activity.isFinishing()) return activity;
        }
        Activity current = AppForgeSettings.getCurrentActivity();
        if (current != null && !current.isFinishing()) return current;
        return null;
    }

    private static AlertDialog buildLoadingDialog(Activity activity) {
        int pad = dp(activity, 20);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(pad, pad, pad, pad);
        ProgressBar progress = new ProgressBar(activity);
        progress.setIndeterminate(true);
        LinearLayout.LayoutParams progressParams =
                new LinearLayout.LayoutParams(dp(activity, 32), dp(activity, 32));
        progressParams.rightMargin = dp(activity, 14);
        box.addView(progress, progressParams);
        TextView text = new TextView(activity);
        text.setText("Fetching available streams\u2026");
        text.setTextSize(15f);
        box.addView(text);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Download video")
                .setView(box)
                .setCancelable(true)
                .create();
        return dialog;
    }

    private static void dismissQuietly(AlertDialog dialog) {
        if (dialog == null) return;
        try {
            if (dialog.isShowing()) dialog.dismiss();
        } catch (Throwable ignored) {
        }
    }

    private static void showErrorDialog(Activity activity, String message) {
        String text = message == null || message.isEmpty()
                ? "No downloadable streams were found for this video." : message;
        new AlertDialog.Builder(activity)
                .setTitle("Download unavailable")
                .setMessage(text)
                .setPositiveButton("OK", null)
                .show();
    }

    private static void showOptionsDialog(final Activity activity,
                                          final VideoInfo info) {
        int[] palette = AppForgeTheme.paletteForSelected(activity);
        int colorBg = palette[0];
        int colorText = palette[2];
        int accent = palette[3];
        final int subtle = AppForgeTheme.blend(colorText, colorBg, 0.62f);
        final int defaultIndex = defaultOptionIndex(info.options);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 20), dp(activity, 10),
                dp(activity, 20), dp(activity, 6));

        if (info.title != null && !info.title.trim().isEmpty()) {
            TextView titleView = new TextView(activity);
            titleView.setText(info.title);
            titleView.setTextColor(colorText);
            titleView.setTextSize(14f);
            titleView.setMaxLines(2);
            titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            titleView.setPadding(0, 0, 0, dp(activity, 8));
            root.addView(titleView);
        }

        ScrollView scroll = new ScrollView(activity);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        int maxHeight = Math.min(dp(activity, 430),
                (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.56f));
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxHeight));

        final List<RadioButton> radios = new ArrayList<RadioButton>();
        final List<Integer> optionIndexes = new ArrayList<Integer>();
        ColorStateList radioColors = new ColorStateList(
                new int[][] {
                        new int[] { android.R.attr.state_checked },
                        new int[0]
                },
                new int[] {
                        accent,
                        AppForgeTheme.blend(colorText, colorBg, 0.45f)
                });

        addOptionSection(activity, list, "Video:", false, info.options,
                TYPE_AUDIO, radios, optionIndexes, defaultIndex, colorText,
                subtle, accent, radioColors);
        addOptionSection(activity, list, "Audio Only:", true, info.options,
                TYPE_AUDIO, radios, optionIndexes, defaultIndex, colorText,
                subtle, accent, radioColors);

        root.addView(scroll);

        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle("Download video")
                .setView(root)
                .setPositiveButton("Download",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                int index = -1;
                                for (int i = 0; i < radios.size(); i++) {
                                    if (radios.get(i).isChecked()) {
                                        index = optionIndexes.get(i);
                                        break;
                                    }
                                }
                                if (index < 0 || index >= info.options.size()) {
                                    index = 0;
                                }
                                startDownload(activity, info, info.options.get(index));
                            }
                        })
                .setNegativeButton("Cancel", null);
        try {
            builder.show();
        } catch (Throwable error) {
            toast(activity, "Could not open download dialog");
        }
    }

    private static void addOptionSection(final Activity activity,
                                         LinearLayout list,
                                         String heading, boolean audioSection,
                                         List<DownloadOption> options, int audioType,
                                         final List<RadioButton> radios,
                                         List<Integer> optionIndexes,
                                         int defaultIndex, int colorText,
                                         int subtle, int accent,
                                         ColorStateList radioColors) {
        boolean hasAny = false;
        for (int i = 0; i < options.size(); i++) {
            boolean isAudio = options.get(i).type == audioType;
            if (isAudio == audioSection) {
                hasAny = true;
                break;
            }
        }
        if (!hasAny) return;
        TextView header = new TextView(activity);
        header.setText(heading);
        header.setTextColor(accent);
        header.setTextSize(14f);
        header.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        header.setPadding(0, dp(activity, 10), 0, dp(activity, 4));
        list.addView(header);
        for (int i = 0; i < options.size(); i++) {
            final DownloadOption option = options.get(i);
            boolean isAudio = option.type == audioType;
            if (isAudio != audioSection) continue;
            final int optionIndex = i;
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(activity, 5), 0, dp(activity, 5));
            row.setClickable(true);

            final RadioButton radio = new RadioButton(activity);
            radio.setButtonTintList(radioColors);
            radio.setChecked(i == defaultIndex);
            radio.setClickable(false);
            radio.setFocusable(false);
            LinearLayout.LayoutParams radioParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            radioParams.rightMargin = dp(activity, 4);
            row.addView(radio, radioParams);

            LinearLayout labels = new LinearLayout(activity);
            labels.setOrientation(LinearLayout.VERTICAL);
            labels.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView formatView = new TextView(activity);
            formatView.setText(option.formatName);
            formatView.setTextColor(subtle);
            formatView.setTextSize(11.5f);
            formatView.setMaxLines(1);
            formatView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(formatView);
            TextView qualityView = new TextView(activity);
            qualityView.setText(option.qualityText);
            qualityView.setTextColor(colorText);
            qualityView.setTextSize(15f);
            qualityView.setMaxLines(1);
            labels.addView(qualityView);
            row.addView(labels);

            TextView sizeView = new TextView(activity);
            sizeView.setText(option.sizeText);
            sizeView.setTextColor(subtle);
            sizeView.setTextSize(12f);
            sizeView.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            sizeView.setMaxLines(1);
            sizeView.setPadding(dp(activity, 8), 0, dp(activity, 2), 0);
            row.addView(sizeView);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    for (RadioButton item : radios) {
                        item.setChecked(item == radio);
                    }
                }
            });
            radios.add(radio);
            optionIndexes.add(Integer.valueOf(optionIndex));
            list.addView(row);
        }
    }

    private static int defaultOptionIndex(List<DownloadOption> options) {
        String pref = AppForgeSettings.getString(
                AppForgeSettings.KEY_DOWNLOAD_DEFAULT_QUALITY,
                AppForgeSettings.QUALITY_AUTO);
        if (AppForgeSettings.DOWNLOAD_QUALITY_AUDIO.equals(pref)) {
            int firstAudio = -1;
            for (int i = 0; i < options.size(); i++) {
                DownloadOption option = options.get(i);
                if (option.type != TYPE_AUDIO) continue;
                if (firstAudio < 0) firstAudio = i;
                if ("m4a".equals(option.extension)) return i;
            }
            if (firstAudio >= 0) return firstAudio;
        }
        int wanted = parseHeight(pref);
        if (wanted <= 0) {
            // Auto prefers the best H.264 MP4 option for broad compatibility;
            // every available video and audio quality remains selectable.
            for (int i = 0; i < options.size(); i++) {
                DownloadOption option = options.get(i);
                if (option.type != TYPE_AUDIO
                        && "mp4".equals(option.extension)) {
                    return i;
                }
            }
        }
        if (wanted > 0) {
            int bestBelow = -1;
            int closest = -1;
            int closestDelta = Integer.MAX_VALUE;
            for (int i = 0; i < options.size(); i++) {
                DownloadOption option = options.get(i);
                if (option.type == TYPE_AUDIO || option.height <= 0) continue;
                if (option.height == wanted) return i;
                if (option.height < wanted && option.height > bestBelow) {
                    bestBelow = option.height;
                }
                int delta = Math.abs(option.height - wanted);
                if (delta < closestDelta) {
                    closestDelta = delta;
                    closest = i;
                }
            }
            if (bestBelow > 0) {
                for (int i = 0; i < options.size(); i++) {
                    if (options.get(i).height == bestBelow
                            && options.get(i).type != TYPE_AUDIO) {
                        return i;
                    }
                }
            }
            if (closest >= 0) return closest;
        }
        return 0;
    }

    private static int parseHeight(String value) {
        if (value == null) return 0;
        int end = 0;
        while (end < value.length()
                && Character.isDigit(value.charAt(end))) {
            end++;
        }
        if (end == 0) return 0;
        try {
            return Integer.parseInt(value.substring(0, end));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    // ------------------------------------------------------------------
    // Metadata / format resolution
    // ------------------------------------------------------------------

    private static VideoInfo fetchVideoInfo(String videoId) {
        VideoInfo info = new VideoInfo();
        info.videoId = videoId;
        String raw = fetchDownloadInfoJson(videoId);
        if (raw == null || raw.isEmpty()) {
            info.error = "Could not fetch video streams. Check your network "
                    + "connection and try again.";
            return info;
        }
        try {
            JSONObject wrapper = new JSONObject(raw);
            JSONObject player = wrapper.optJSONObject("info");
            if (player == null) player = wrapper;
            info.userAgent = wrapper.optString("userAgent", "");
            info.visitorData = wrapper.optString("visitorData", "");
            JSONObject status = player.optJSONObject("playabilityStatus");
            if (status != null) {
                String state = status.optString("status", "");
                if (!state.isEmpty() && !"OK".equalsIgnoreCase(state)) {
                    String reason = status.optString("reason", "");
                    info.error = reason.isEmpty()
                            ? "This video is not playable (" + state + ")."
                            : reason;
                    return info;
                }
            }
            JSONObject details = player.optJSONObject("videoDetails");
            long durationSeconds = 0L;
            if (details != null) {
                info.title = details.optString("title", "");
                info.author = details.optString("author", "");
                durationSeconds = parseLong(details.optString("lengthSeconds", "0"));
                boolean live = details.optBoolean("isLiveContent", false)
                        || details.optBoolean("isLive", false);
                if (live) {
                    info.error = "Live streams are not supported by the "
                            + "in-app downloader yet.";
                    return info;
                }
            }
            JSONObject streaming = player.optJSONObject("streamingData");
            if (streaming == null) {
                info.error = "No downloadable streams were returned for this video.";
                return info;
            }
            buildOptions(info, streaming, durationSeconds);
            if (info.options.isEmpty()) {
                info.error = "No MP4/AAC downloadable streams were found. "
                        + "Live streams and HLS-only videos are not supported yet.";
            }
        } catch (Throwable error) {
            info.error = "Could not read video information: " + shortError(error);
            AppForgeLog.warn(TAG, "parse info failed: " + error);
        }
        return info;
    }

    private static String fetchDownloadInfoJson(String videoId) {
        try {
            Class<?> helper = Class.forName("dev.appforge.streams.SpoofStreams");
            Method method = helper.getMethod("fetchDownloadInfoJson", String.class);
            Object result = method.invoke(null, videoId);
            return result instanceof String ? (String) result : null;
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "helper fetch failed: " + error);
            return null;
        }
    }

    private static void buildOptions(VideoInfo info, JSONObject streaming,
                                     long durationSeconds) {
        try {
            JSONArray formats = streaming.optJSONArray("formats");
            JSONArray adaptive = streaming.optJSONArray("adaptiveFormats");

            // Audio-only tracks: offer each AAC M4A and Opus WebM quality.
            DownloadOption bestMuxAudio = null;
            int bestMuxAudioBitrate = -1;
            if (adaptive != null) {
                for (int i = 0; i < adaptive.length(); i++) {
                    JSONObject format = adaptive.optJSONObject(i);
                    if (format == null) continue;
                    String mime = format.optString("mimeType", "");
                    String url = format.optString("url", "");
                    if (url.isEmpty() || format.has("signatureCipher")) continue;
                    String lower = mime.toLowerCase(Locale.ROOT);
                    if (!lower.startsWith("audio/")) continue;
                    int bitrate = parseBitrate(format);
                    long bytes = parseLong(format.optString("contentLength", "0"));
                    if (bytes <= 0) bytes = estimateBytes(bitrate, durationSeconds);
                    DownloadOption audioOption = null;
                    String formatName;
                    String qualityText = formatBitrate(bitrate);
                    if (lower.startsWith("audio/mp4") && lower.contains("mp4a")) {
                        formatName = "M4A \u2022 AAC";
                        audioOption = makeOption(TYPE_AUDIO,
                                formatName + " " + qualityText,
                                url, null, "m4a", "audio/mp4", 0, bytes, 0);
                        audioOption.bitrate = bitrate;
                        if (bitrate > bestMuxAudioBitrate) {
                            bestMuxAudioBitrate = bitrate;
                            bestMuxAudio = audioOption;
                        }
                    } else if (lower.startsWith("audio/webm")
                            && lower.contains("opus")) {
                        formatName = "WebM \u2022 Opus";
                        audioOption = makeOption(TYPE_AUDIO,
                                formatName + " " + qualityText,
                                url, null, "webm", "audio/webm", 0, bytes, 0);
                        audioOption.bitrate = bitrate;
                    } else {
                        continue;
                    }
                    audioOption.formatName = formatName;
                    audioOption.qualityText = qualityText;
                    audioOption.sizeText = bytes > 0
                            ? formatBytes(bytes) : "Size unknown";
                    boolean duplicate = false;
                    for (DownloadOption existing : info.options) {
                        if (existing.type == TYPE_AUDIO
                                && existing.extension.equals(audioOption.extension)
                                && existing.bitrate == audioOption.bitrate) {
                            duplicate = true;
                            break;
                        }
                    }
                    if (!duplicate) info.options.add(audioOption);
                }
            }

            // Progressive formats already contain video + audio.
            if (formats != null) {
                for (int i = 0; i < formats.length(); i++) {
                    JSONObject format = formats.optJSONObject(i);
                    if (format == null) continue;
                    String mime = format.optString("mimeType", "");
                    String url = format.optString("url", "");
                    if (url.isEmpty() || format.has("signatureCipher")) continue;
                    String lower = mime.toLowerCase(Locale.ROOT);
                    if (!lower.startsWith("video/mp4")) continue;
                    int height = format.optInt("height", 0);
                    String quality = format.optString("qualityLabel", "");
                    if (quality.isEmpty()) quality = height > 0
                            ? height + "p" : "Video";
                    long bytes = parseLong(format.optString("contentLength", "0"));
                    if (bytes <= 0) bytes = estimateBytes(parseBitrate(format),
                            durationSeconds);
                    DownloadOption option = makeOption(TYPE_PROGRESSIVE,
                            quality + " MPEG-4 (video + audio)",
                            url, null, "mp4", "video/mp4", height, bytes, 0);
                    option.formatName = "MPEG-4 \u2022 H.264 + AAC";
                    option.qualityText = quality;
                    option.sizeText = bytes > 0
                            ? formatBytes(bytes) : "Size unknown";
                    info.options.add(option);
                }
            }

            // Adaptive video-only MP4 AVC streams, paired with the best AAC track.
            if (adaptive != null && bestMuxAudio != null) {
                java.util.Map<Integer, JSONObject> bestVideoByHeight =
                        new java.util.TreeMap<Integer, JSONObject>(
                                Collections.<Integer>reverseOrder());
                for (int i = 0; i < adaptive.length(); i++) {
                    JSONObject format = adaptive.optJSONObject(i);
                    if (format == null) continue;
                    String mime = format.optString("mimeType", "");
                    String url = format.optString("url", "");
                    if (url.isEmpty() || format.has("signatureCipher")) continue;
                    String lower = mime.toLowerCase(Locale.ROOT);
                    if (!lower.startsWith("video/mp4")) continue;
                    if (!lower.contains("avc1") && !lower.contains("avc3")) continue;
                    int height = format.optInt("height", 0);
                    if (height <= 0) continue;
                    int bitrate = parseBitrate(format);
                    JSONObject existing = bestVideoByHeight.get(height);
                    if (existing == null || bitrate > parseBitrate(existing)) {
                        bestVideoByHeight.put(height, format);
                    }
                }
                for (java.util.Map.Entry<Integer, JSONObject> entry
                        : bestVideoByHeight.entrySet()) {
                    int height = entry.getKey();
                    JSONObject format = entry.getValue();
                    long videoBytes = parseLong(
                            format.optString("contentLength", "0"));
                    if (videoBytes <= 0) {
                        videoBytes = estimateBytes(parseBitrate(format),
                                durationSeconds);
                    }
                    long total = videoBytes + bestMuxAudio.totalBytes;
                    String qualityText = formatQualityLabel(format);
                    DownloadOption option = makeOption(TYPE_MUXED,
                            qualityText + " MPEG-4 H.264 + AAC",
                            format.optString("url", ""), bestMuxAudio.url,
                            "mp4", "video/mp4", height, videoBytes,
                            bestMuxAudio.totalBytes);
                    option.audioExtension = "m4a";
                    option.formatName = "MPEG-4 \u2022 H.264 + AAC";
                    option.qualityText = qualityText;
                    option.sizeText = total > 0
                            ? formatBytes(total) : "Size unknown";
                    info.options.add(option);
                }
            }

            Collections.sort(info.options, new Comparator<DownloadOption>() {
                @Override
                public int compare(DownloadOption a, DownloadOption b) {
                    if (a.type == TYPE_AUDIO && b.type != TYPE_AUDIO) return 1;
                    if (b.type == TYPE_AUDIO && a.type != TYPE_AUDIO) return -1;
                    if (a.type == TYPE_AUDIO && b.type == TYPE_AUDIO) {
                        if (a.bitrate != b.bitrate) {
                            return Integer.compare(b.bitrate, a.bitrate);
                        }
                        return a.extension.compareTo(b.extension);
                    }
                    int heightCompare = Integer.compare(b.height, a.height);
                    if (heightCompare != 0) return heightCompare;
                    return a.label.compareToIgnoreCase(b.label);
                }
            });
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "build options failed: " + error);
        }
    }

    private static long estimateBytes(int bitrate, long durationSeconds) {
        if (bitrate <= 0 || durationSeconds <= 0) return 0L;
        return (long) bitrate * durationSeconds / 8L;
    }

    private static String formatQualityLabel(JSONObject format) {
        int height = format.optInt("height", 0);
        int fps = format.optInt("fps", 0);
        String label = format.optString("qualityLabel", "");
        if (label != null && !label.isEmpty()
                && label.toLowerCase(Locale.ROOT).endsWith("p")) {
            return label + (fps >= 50 ? "60" : "");
        }
        return height + "p" + (fps >= 50 ? "60" : "");
    }

    private static DownloadOption makeOption(int type, String label,
                                             String url, String audioUrl,
                                             String extension, String mime,
                                             int height, long videoBytes,
                                             long audioBytes) {
        DownloadOption option = new DownloadOption();
        option.type = type;
        option.label = label;
        option.url = url;
        option.audioUrl = audioUrl;
        option.extension = extension;
        option.mime = mime;
        option.height = height;
        option.videoBytes = videoBytes;
        option.audioBytes = audioBytes;
        option.totalBytes = videoBytes + audioBytes;
        return option;
    }

    private static int parseBitrate(JSONObject format) {
        try {
            Object value = format.opt("bitrate");
            if (value instanceof Number) return ((Number) value).intValue();
            return Integer.parseInt(String.valueOf(value));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static long parseLong(String value) {
        if (value == null) return 0L;
        try {
            return Long.parseLong(value.trim());
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static String formatBitrate(int bitrate) {
        if (bitrate <= 0) return "AAC";
        return Math.round(bitrate / 1000f) + " kbps";
    }

    private static String formatBytes(long bytes) {
        if (bytes <= 0) return "";
        if (bytes >= 1024L * 1024L * 1024L) {
            return String.format(Locale.US, "%.1f GB",
                    bytes / (1024.0 * 1024.0 * 1024.0));
        }
        if (bytes >= 1024L * 1024L) {
            return String.format(Locale.US, "%.1f MB",
                    bytes / (1024.0 * 1024.0));
        }
        return Math.max(1L, bytes / 1024L) + " KB";
    }

    // ------------------------------------------------------------------
    // Download execution
    // ------------------------------------------------------------------

    private static void startDownload(Context context, final VideoInfo info,
                                      final DownloadOption option) {
        final Context app = context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
        final Activity activity = resolveActivity(context);
        final int notificationId = NEXT_NOTIFICATION_ID.incrementAndGet();
        final String title = info.title == null || info.title.trim().isEmpty()
                ? "AppForge video" : info.title;
        ensureNotificationChannel(app);
        updateProgressNotification(app, notificationId, title, -1);
        toast(app, "Download started");
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                executeDownload(app, activity, notificationId, info, option, title);
            }
        });
    }

    private static void executeDownload(Context app, Activity activity,
                                        int notificationId, VideoInfo info,
                                        DownloadOption option, String title) {
        File workDir = new File(app.getCacheDir(), "appforge-downloads");
        if (!workDir.exists() && !workDir.mkdirs()) {
            notifyFailure(app, notificationId, title,
                    "Could not create temporary download folder");
            return;
        }
        File finalTemp = new File(workDir,
                "download-" + notificationId + "." + option.extension);
        File videoTemp = null;
        File audioTemp = null;
        try {
            ensureLegacyStoragePermission(app, activity);
            String userAgent = info.userAgent == null || info.userAgent.isEmpty()
                    ? DEFAULT_USER_AGENT : info.userAgent;
            if (option.type == TYPE_MUXED) {
                String audioExt = option.audioExtension == null
                        || option.audioExtension.isEmpty()
                        ? ("webm".equals(option.extension) ? "webm" : "m4a")
                        : option.audioExtension;
                videoTemp = new File(workDir,
                        "video-" + notificationId + "." + option.extension);
                audioTemp = new File(workDir,
                        "audio-" + notificationId + "." + audioExt);
                downloadToFile(option.url, videoTemp, option.videoBytes,
                        app, notificationId, title, 2, 62,
                        userAgent, info.visitorData);
                downloadToFile(option.audioUrl, audioTemp, option.audioBytes,
                        app, notificationId, title, 62, 88,
                        userAgent, info.visitorData);
                updateProgressNotification(app, notificationId, title, 90);
                muxVideoAudio(videoTemp, audioTemp, finalTemp,
                        option.extension);
                updateProgressNotification(app, notificationId, title, 98);
            } else {
                downloadToFile(option.url, finalTemp,
                        option.totalBytes > 0 ? option.totalBytes
                                : option.videoBytes,
                        app, notificationId, title, 2, 98,
                        userAgent, info.visitorData);
            }
            String baseName = sanitizeFileName(
                    info.title == null || info.title.trim().isEmpty()
                            ? "AppForge-" + info.videoId : info.title);
            SavedFile saved = saveToDownloads(app, finalTemp, baseName,
                    option.extension, option.mime);
            updateCompleteNotification(app, notificationId, title,
                    saved.displayName, saved.uri, option.mime, saved.path);
            final String savedMessage = "Saved to Download/" + FOLDER_NAME + "/"
                    + saved.displayName;
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    toast(AppForgeSettings.getAppContext(), savedMessage);
                }
            });
            AppForgeLog.info(TAG, "Download complete " + savedMessage);
        } catch (Throwable error) {
            String message = shortError(error);
            AppForgeLog.warn(TAG, "Download failed: " + message, error);
            notifyFailure(app, notificationId, title, message);
            final String failMessage = "Download failed: " + message;
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    toast(AppForgeSettings.getAppContext(), failMessage);
                }
            });
        } finally {
            deleteQuietly(finalTemp);
            deleteQuietly(videoTemp);
            deleteQuietly(audioTemp);
        }
    }

    private static void ensureLegacyStoragePermission(Context app,
                                                       Activity activity)
            throws IOException {
        if (Build.VERSION.SDK_INT >= 29) return;
        if (app.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (activity != null) {
            final Activity target = activity;
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        target.requestPermissions(new String[] {
                                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                        }, REQUEST_STORAGE);
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
        long deadline = SystemClock.uptimeMillis() + 30000L;
        while (SystemClock.uptimeMillis() < deadline) {
            if (app.checkSelfPermission(
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return;
            }
            try {
                Thread.sleep(300L);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new IOException("Storage permission is required to save to Downloads");
    }

    private static void downloadToFile(String urlString, File dest,
                                       long expectedBytes, Context app,
                                       int notificationId, String title,
                                       int startPercent, int endPercent,
                                       String userAgent, String visitorData)
            throws IOException {
        if (urlString == null || urlString.trim().isEmpty()
                || "null".equals(urlString.trim())) {
            throw new IOException("Missing media URL");
        }
        long downloaded = 0L;
        int attempt = 0;
        IOException lastError = null;
        final int maxAttempts = 4;
        while (attempt < maxAttempts) {
            attempt++;
            HttpURLConnection connection = null;
            InputStream input = null;
            FileOutputStream output = null;
            boolean restarted = false;
            try {
                URL url = new URL(urlString);
                connection = (HttpURLConnection) url.openConnection();
                connection.setInstanceFollowRedirects(true);
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                connection.setRequestProperty("User-Agent",
                        userAgent == null || userAgent.isEmpty()
                                ? DEFAULT_USER_AGENT : userAgent);
                connection.setRequestProperty("Accept-Encoding", "identity");
                if (visitorData != null && !visitorData.isEmpty()) {
                    connection.setRequestProperty("X-Goog-Visitor-Id", visitorData);
                }
                boolean resuming = downloaded > 0 && dest.exists()
                        && dest.length() >= downloaded;
                if (resuming) {
                    connection.setRequestProperty("Range",
                            "bytes=" + downloaded + "-");
                }
                int code = connection.getResponseCode();
                if (code == HttpURLConnection.HTTP_OK) {
                    if (resuming) {
                        // Server ignored the range request; start over.
                        downloaded = 0L;
                        restarted = true;
                    }
                } else if (code == HttpURLConnection.HTTP_PARTIAL) {
                    if (!resuming) {
                        // Server returned partial content without a request.
                        downloaded = 0L;
                    }
                } else if (code == 416 && downloaded > 0
                        && (expectedBytes <= 0 || downloaded >= expectedBytes)) {
                    return;
                } else {
                    throw new IOException("HTTP " + code);
                }
                boolean append = downloaded > 0 && !restarted;
                long totalSize = expectedBytes > 0 ? expectedBytes
                        : downloaded + Math.max(0L, connection.getContentLengthLong());
                input = new BufferedInputStream(connection.getInputStream(), 65536);
                output = new FileOutputStream(dest, append);
                byte[] buffer = new byte[65536];
                long lastUpdate = 0L;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    downloaded += read;
                    long now = SystemClock.uptimeMillis();
                    if (now - lastUpdate >= 500L) {
                        lastUpdate = now;
                        if (totalSize > 0) {
                            int phase = (int) Math.min(100L,
                                    downloaded * 100L / totalSize);
                            int overall = startPercent
                                    + (endPercent - startPercent) * phase / 100;
                            updateProgressNotification(app, notificationId,
                                    title, overall);
                        } else {
                            updateProgressNotification(app, notificationId,
                                    title, -1);
                        }
                    }
                }
                output.flush();
                if (downloaded <= 0) {
                    throw new IOException("Empty download response");
                }
                updateProgressNotification(app, notificationId, title, endPercent);
                return;
            } catch (IOException error) {
                lastError = error;
                AppForgeLog.warn(TAG, "Download attempt " + attempt
                        + " failed for " + title + ": " + shortError(error));
                if (attempt < maxAttempts) {
                    try {
                        Thread.sleep(700L * attempt);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            } finally {
                if (output != null) {
                    try {
                        output.close();
                    } catch (Throwable ignored) {
                    }
                }
                if (input != null) {
                    try {
                        input.close();
                    } catch (Throwable ignored) {
                    }
                }
                if (connection != null) connection.disconnect();
            }
        }
        throw lastError != null ? lastError
                : new IOException("Download failed after retries");
    }

    private static void muxVideoAudio(File videoFile, File audioFile, File outFile,
                                      String containerExtension)
            throws IOException {
        MediaExtractor videoExtractor = new MediaExtractor();
        MediaExtractor audioExtractor = new MediaExtractor();
        MediaMuxer muxer = null;
        boolean muxerStarted = false;
        try {
            videoExtractor.setDataSource(videoFile.getAbsolutePath());
            audioExtractor.setDataSource(audioFile.getAbsolutePath());
            int videoTrack = findTrack(videoExtractor, "video/");
            int audioTrack = findTrack(audioExtractor, "audio/");
            if (videoTrack < 0) throw new IOException("No video track in downloaded stream");
            if (audioTrack < 0) throw new IOException("No audio track in downloaded stream");
            videoExtractor.selectTrack(videoTrack);
            audioExtractor.selectTrack(audioTrack);
            MediaFormat videoFormat = videoExtractor.getTrackFormat(videoTrack);
            MediaFormat audioFormat = audioExtractor.getTrackFormat(audioTrack);
            int outputFormat = "webm".equalsIgnoreCase(containerExtension)
                    ? MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
                    : MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4;
            muxer = new MediaMuxer(outFile.getAbsolutePath(), outputFormat);
            int muxVideoTrack = muxer.addTrack(videoFormat);
            int muxAudioTrack = muxer.addTrack(audioFormat);
            muxer.start();
            muxerStarted = true;
            ByteBuffer buffer = ByteBuffer.allocateDirect(8 * 1024 * 1024);
            boolean videoDone = false;
            boolean audioDone = false;
            while (!videoDone || !audioDone) {
                long videoTime = videoDone ? Long.MAX_VALUE
                        : videoExtractor.getSampleTime();
                long audioTime = audioDone ? Long.MAX_VALUE
                        : audioExtractor.getSampleTime();
                if (!videoDone && videoTime < 0) {
                    videoDone = true;
                    continue;
                }
                if (!audioDone && audioTime < 0) {
                    audioDone = true;
                    continue;
                }
                boolean takeVideo = !videoDone && (audioDone || videoTime <= audioTime);
                MediaExtractor extractor = takeVideo ? videoExtractor : audioExtractor;
                int track = takeVideo ? muxVideoTrack : muxAudioTrack;
                buffer.clear();
                int size = extractor.readSampleData(buffer, 0);
                if (size < 0) {
                    if (takeVideo) videoDone = true;
                    else audioDone = true;
                    continue;
                }
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                info.offset = 0;
                info.size = size;
                info.presentationTimeUs = extractor.getSampleTime();
                info.flags = extractor.getSampleFlags();
                muxer.writeSampleData(track, buffer, info);
                extractor.advance();
            }
            muxer.stop();
            muxerStarted = false;
            muxer.release();
            muxer = null;
        } catch (IOException error) {
            throw error;
        } catch (Throwable error) {
            throw new IOException("Muxing failed: " + shortError(error));
        } finally {
            try {
                if (muxer != null) {
                    if (muxerStarted) {
                        try {
                            muxer.stop();
                        } catch (Throwable ignored) {
                        }
                    }
                    muxer.release();
                }
            } catch (Throwable ignored) {
            }
            try {
                videoExtractor.release();
            } catch (Throwable ignored) {
            }
            try {
                audioExtractor.release();
            } catch (Throwable ignored) {
            }
        }
    }

    private static int findTrack(MediaExtractor extractor, String mimePrefix) {
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            MediaFormat format = extractor.getTrackFormat(i);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith(mimePrefix)) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------
    // Storage
    // ------------------------------------------------------------------

    private static final class SavedFile {
        Uri uri;
        String displayName;
        String path;
    }

    private static SavedFile saveToDownloads(Context app, File source,
                                             String baseName, String extension,
                                             String mime) throws IOException {
        SavedFile saved = new SavedFile();
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver resolver = app.getContentResolver();
            String displayName = baseName + "." + extension;
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, displayName);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER_NAME);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = null;
            try {
                uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new IOException("Could not create Downloads entry");
                OutputStream output = resolver.openOutputStream(uri);
                if (output == null) throw new IOException("Could not open Downloads output");
                try {
                    copyFile(source, output);
                } finally {
                    output.close();
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                resolver.update(uri, done, null, null);
                saved.uri = uri;
                saved.displayName = displayName;
                saved.path = Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER_NAME
                        + "/" + displayName;
                return saved;
            } catch (Throwable error) {
                if (uri != null) {
                    try {
                        resolver.delete(uri, null, null);
                    } catch (Throwable ignored) {
                    }
                }
                if (error instanceof IOException) throw (IOException) error;
                throw new IOException(shortError(error));
            }
        }
        File dir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), FOLDER_NAME);
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("Could not create Download/" + FOLDER_NAME);
        }
        File dest = new File(dir, baseName + "." + extension);
        int counter = 1;
        while (dest.exists() && counter < 1000) {
            dest = new File(dir, baseName + " (" + counter + ")." + extension);
            counter++;
        }
        FileOutputStream output = new FileOutputStream(dest);
        try {
            copyFile(source, output);
        } finally {
            output.close();
        }
        try {
            MediaScannerConnection.scanFile(app,
                    new String[] { dest.getAbsolutePath() },
                    new String[] { mime }, null);
        } catch (Throwable ignored) {
        }
        saved.uri = Uri.fromFile(dest);
        saved.displayName = dest.getName();
        saved.path = dest.getAbsolutePath();
        return saved;
    }

    private static void copyFile(File source, OutputStream output)
            throws IOException {
        FileInputStream input = new FileInputStream(source);
        try {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            output.flush();
        } finally {
            try {
                input.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static String sanitizeFileName(String value) {
        if (value == null) return "AppForge video";
        String cleaned = value.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]+", " ")
                .replaceAll("\\s+", " ").trim();
        if (cleaned.isEmpty()) cleaned = "AppForge video";
        if (cleaned.length() > 100) cleaned = cleaned.substring(0, 100).trim();
        if (cleaned.endsWith(".")) cleaned = cleaned.substring(0, cleaned.length() - 1);
        return cleaned.isEmpty() ? "AppForge video" : cleaned;
    }

    // ------------------------------------------------------------------
    // Notifications
    // ------------------------------------------------------------------

    private static void ensureNotificationChannel(Context app) {
        if (Build.VERSION.SDK_INT < 26) return;
        try {
            NotificationManager manager = (NotificationManager)
                    app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return;
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    "AppForge downloads", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("In-app video download progress");
            manager.createNotificationChannel(channel);
        } catch (Throwable ignored) {
        }
    }

    private static void updateProgressNotification(Context app, int id,
                                                   String title, int percent) {
        try {
            NotificationManager manager = (NotificationManager)
                    app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;
            Notification.Builder builder = new Notification.Builder(app, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download)
                    .setContentTitle(title)
                    .setContentText(percent >= 0
                            ? "Downloading\u2026 " + percent + "%"
                            : "Downloading\u2026")
                    .setOngoing(true)
                    .setOnlyAlertOnce(true);
            if (percent >= 0) {
                builder.setProgress(100, Math.max(0, Math.min(100, percent)), false);
            } else {
                builder.setProgress(0, 0, true);
            }
            manager.notify(id, builder.build());
        } catch (Throwable ignored) {
        }
    }

    private static void updateCompleteNotification(Context app, int id,
                                                   String title, String fileName,
                                                   Uri uri, String mime,
                                                   String path) {
        try {
            NotificationManager manager = (NotificationManager)
                    app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;
            Notification.Builder builder = new Notification.Builder(app, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("Download complete")
                    .setContentText(fileName + " \u2022 Download/" + FOLDER_NAME)
                    .setAutoCancel(true)
                    .setProgress(0, 0, false);
            if (uri != null && uri.getScheme() != null
                    && uri.getScheme().startsWith("content")) {
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(uri, mime);
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                            | Intent.FLAG_ACTIVITY_NEW_TASK);
                    int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                    if (Build.VERSION.SDK_INT >= 23) {
                        flags |= PendingIntent.FLAG_IMMUTABLE;
                    }
                    PendingIntent pending = PendingIntent.getActivity(
                            app, id, intent, flags);
                    builder.setContentIntent(pending);
                } catch (Throwable ignored) {
                }
            }
            manager.notify(id, builder.build());
        } catch (Throwable ignored) {
        }
    }

    private static void notifyFailure(Context app, int id, String title,
                                      String message) {
        try {
            NotificationManager manager = (NotificationManager)
                    app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;
            Notification.Builder builder = new Notification.Builder(app, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_warning)
                    .setContentTitle("Download failed")
                    .setContentText(title + " \u2022 " + message)
                    .setAutoCancel(true)
                    .setProgress(0, 0, false);
            manager.notify(id, builder.build());
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static void toast(Context context, final String message) {
        if (message == null || message.isEmpty()) return;
        final Context target = context != null
                ? (context.getApplicationContext() != null
                ? context.getApplicationContext() : context)
                : AppForgeSettings.getAppContext();
        if (target == null) return;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    Toast.makeText(AppForgeSettings.getAppContext() != null
                            ? AppForgeSettings.getAppContext() : target,
                            message, Toast.LENGTH_LONG).show();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static String shortError(Throwable error) {
        if (error == null) return "unknown error";
        String message = error.getMessage();
        if (message == null || message.trim().isEmpty()) {
            message = error.getClass().getSimpleName();
        }
        return message.length() > 180 ? message.substring(0, 180) : message;
    }

    private static void deleteQuietly(File file) {
        if (file == null) return;
        try {
            if (file.exists()) file.delete();
        } catch (Throwable ignored) {
        }
    }

    private static int dp(Context context, int value) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }
}
