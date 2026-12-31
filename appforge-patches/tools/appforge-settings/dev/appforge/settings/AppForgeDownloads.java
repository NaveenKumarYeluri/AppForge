package dev.appforge.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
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
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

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
    private static final String ACTION_CONTROL =
            "dev.appforge.settings.DOWNLOAD_CONTROL";
    private static final String EXTRA_TASK_ID = "task_id";
    private static final String EXTRA_COMMAND = "command";
    private static final String CMD_PAUSE = "pause";
    private static final String CMD_RESUME = "resume";
    private static final String CMD_CANCEL = "cancel";
    private static final String HISTORY_PREFS = "appforge_download_history";
    private static final String HISTORY_KEY = "history";
    private static final int MAX_HISTORY = 100;
    private static final int REQUEST_STORAGE = 4831;
    static final int STATUS_QUEUED = 0;
    static final int STATUS_DOWNLOADING = 1;
    static final int STATUS_PAUSED = 2;
    static final int STATUS_MUXING = 3;
    static final int STATUS_COMPLETED = 4;
    static final int STATUS_FAILED = 5;
    static final int STATUS_CANCELLED = 6;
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
    private static final Map<Integer, DownloadTask> ACTIVE =
            Collections.synchronizedMap(
                    new LinkedHashMap<Integer, DownloadTask>());
    private static final List<HistoryRecord> HISTORY =
            new ArrayList<HistoryRecord>();
    private static boolean historyLoaded;
    private static boolean controlReceiverRegistered;
    private static BroadcastReceiver controlReceiver;

    private AppForgeDownloads() {
    }

    static final class DownloadTask {
        final int id;
        final String videoId;
        final String title;
        final String formatName;
        final String qualityText;
        final String sizeText;
        final String extension;
        final String mime;
        final long createdAt;
        final VideoInfo info;
        final DownloadOption option;
        final File workDir;
        final File finalTemp;
        final File videoTemp;
        final File audioTemp;
        volatile int status = STATUS_QUEUED;
        volatile int progress = -1;
        volatile boolean paused;
        volatile boolean cancelled;
        volatile boolean started;
        volatile Socket activeSocket;
        boolean terminal;

        DownloadTask(int id, VideoInfo info, DownloadOption option,
                     String title, File workDir) {
            this.id = id;
            this.videoId = info.videoId == null ? "" : info.videoId;
            this.title = title;
            this.formatName = option.formatName == null ? "" : option.formatName;
            this.qualityText = option.qualityText == null ? "" : option.qualityText;
            this.sizeText = option.sizeText == null ? "" : option.sizeText;
            this.extension = option.extension == null ? "" : option.extension;
            this.mime = option.mime == null ? "" : option.mime;
            this.createdAt = System.currentTimeMillis();
            this.info = info;
            this.option = option;
            this.workDir = workDir;
            this.finalTemp = new File(workDir, "download." + option.extension);
            if (option.type == TYPE_MUXED) {
                String audioExt = option.audioExtension == null
                        || option.audioExtension.isEmpty()
                        ? ("webm".equals(option.extension) ? "webm" : "m4a")
                        : option.audioExtension;
                this.videoTemp = new File(workDir, "video." + option.extension);
                this.audioTemp = new File(workDir, "audio." + audioExt);
            } else {
                this.videoTemp = null;
                this.audioTemp = null;
            }
        }
    }

    static final class HistoryRecord {
        long id;
        long timestamp;
        String videoId = "";
        String title = "";
        String formatName = "";
        String qualityText = "";
        String sizeText = "";
        String extension = "";
        String mime = "";
        String fileName = "";
        String path = "";
        String uri = "";
        String status = "";
        String error = "";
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
        int itag;
        int audioItag;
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
        String localAddress = "";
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
        return fetchVideoInfo(videoId, false);
    }

    private static VideoInfo fetchVideoInfo(String videoId, boolean forceRefresh) {
        VideoInfo info = new VideoInfo();
        info.videoId = videoId;
        String raw = fetchDownloadInfoJson(videoId, forceRefresh);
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
            info.localAddress = wrapper.optString("localAddress", "");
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

    private static String fetchDownloadInfoJson(String videoId, boolean forceRefresh) {
        try {
            Class<?> helper = Class.forName("dev.appforge.streams.SpoofStreams");
            Method method = helper.getMethod("fetchDownloadInfoJson",
                    String.class, boolean.class);
            Object result = method.invoke(null, videoId,
                    Boolean.valueOf(forceRefresh));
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
                        audioOption.itag = format.optInt("itag", 0);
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
                        audioOption.itag = format.optInt("itag", 0);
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
                    option.itag = format.optInt("itag", 0);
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
                    option.itag = format.optInt("itag", 0);
                    option.audioItag = bestMuxAudio.itag;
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
        final Context app = appContext(context);
        ensureControlReceiver(app);
        ensureNotificationChannel(app);
        final int notificationId = NEXT_NOTIFICATION_ID.incrementAndGet();
        final String title = info.title == null || info.title.trim().isEmpty()
                ? "AppForge video" : info.title;
        File workRoot = new File(app.getCacheDir(), "appforge-downloads");
        File workDir = new File(workRoot, "d-" + notificationId + "-"
                + System.currentTimeMillis());
        if (!workDir.exists() && !workDir.mkdirs()) {
            toast(app, "Could not create temporary download folder");
            return;
        }
        final DownloadTask task = new DownloadTask(notificationId, info,
                option, title, workDir);
        ACTIVE.put(notificationId, task);
        updateProgressNotification(app, task);
        toast(app, "Download started");
        enqueueTask(app, task);
    }

    private static Context appContext(Context context) {
        if (context != null) {
            Context app = context.getApplicationContext();
            return app != null ? app : context;
        }
        Context app = AppForgeSettings.getAppContext();
        if (app != null) {
            Context outer = app.getApplicationContext();
            return outer != null ? outer : app;
        }
        return null;
    }

    private static void enqueueTask(final Context app, final DownloadTask task) {
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                executeDownload(app, resolveActivity(app), task);
            }
        });
    }

    private static void executeDownload(Context app, Activity activity,
                                        DownloadTask task) {
        if (task.terminal) return;
        synchronized (task) {
            if (task.terminal) return;
            if (task.cancelled) {
                // Handled below outside the lock.
            } else if (task.paused) {
                return;
            } else {
                task.started = true;
                task.status = STATUS_DOWNLOADING;
            }
        }
        if (task.cancelled) {
            finishTask(app, task, STATUS_CANCELLED, "Cancelled", null);
            return;
        }
        updateProgressNotification(app, task);
        File finalTemp = task.finalTemp;
        File videoTemp = task.videoTemp;
        File audioTemp = task.audioTemp;
        boolean keepFiles = false;
        try {
            ensureLegacyStoragePermission(app, activity);
            checkTaskControl(task);
            if (task.option.type == TYPE_MUXED) {
                downloadWithRefresh(task, true, videoTemp, app, 2, 62);
                checkTaskControl(task);
                downloadWithRefresh(task, false, audioTemp, app, 62, 88);
                checkTaskControl(task);
                task.status = STATUS_MUXING;
                task.progress = 90;
                updateProgressNotification(app, task);
                muxVideoAudio(videoTemp, audioTemp, finalTemp,
                        task.option.extension, task);
                checkTaskControl(task);
                task.progress = 98;
                updateProgressNotification(app, task);
            } else {
                downloadWithRefresh(task, true, finalTemp, app, 2, 98);
                checkTaskControl(task);
            }
            String baseName = sanitizeFileName(
                    task.info.title == null || task.info.title.trim().isEmpty()
                            ? "AppForge-" + task.info.videoId : task.info.title);
            SavedFile saved = saveToDownloads(app, finalTemp, baseName,
                    task.option.extension, task.option.mime);
            finishTask(app, task, STATUS_COMPLETED, "", saved);
        } catch (DownloadStopException stop) {
            if (task.cancelled) {
                finishTask(app, task, STATUS_CANCELLED, "Cancelled", null);
            } else if (task.paused) {
                keepFiles = true;
                if (task.progress < 0) task.progress = 0;
                updateProgressNotification(app, task);
            } else {
                String message = shortError(stop);
                AppForgeLog.warn(TAG, "Download failed: " + message, stop);
                finishTask(app, task, STATUS_FAILED, message, null);
            }
        } catch (Throwable error) {
            String message = shortError(error);
            AppForgeLog.warn(TAG, "Download failed: " + message, error);
            finishTask(app, task, STATUS_FAILED, message, null);
        } finally {
            if (!keepFiles) {
                deleteQuietly(finalTemp);
                deleteQuietly(videoTemp);
                deleteQuietly(audioTemp);
            }
        }
    }

    private static void checkTaskControl(DownloadTask task)
            throws DownloadStopException {
        if (task.cancelled) throw new DownloadStopException("Cancelled");
        if (task.paused && task.status != STATUS_MUXING) {
            throw new DownloadStopException("Paused");
        }
    }

    private static void finishTask(Context app, DownloadTask task, int status,
                                   String error, SavedFile saved) {
        synchronized (task) {
            if (task.terminal) return;
            task.terminal = true;
            task.status = status;
            if (status == STATUS_COMPLETED) task.progress = 100;
            task.activeSocket = null;
        }
        Context ctx = app != null ? app : AppForgeSettings.getAppContext();
        ACTIVE.remove(task.id);
        cleanupTaskFiles(task);
        HistoryRecord record = new HistoryRecord();
        // Notification ids restart with each process; combine with creation time
        // so history rows stay uniquely addressable across sessions.
        record.id = task.createdAt * 100L + Math.abs(task.id % 100);
        record.timestamp = System.currentTimeMillis();
        record.videoId = task.videoId;
        record.title = task.title;
        record.formatName = task.formatName;
        record.qualityText = task.qualityText;
        record.sizeText = task.sizeText;
        record.extension = task.extension;
        record.mime = task.mime;
        record.status = statusKey(status);
        record.error = error == null ? "" : error;
        if (saved != null) {
            record.fileName = saved.displayName == null ? "" : saved.displayName;
            record.path = saved.path == null ? "" : saved.path;
            record.uri = saved.uri == null ? "" : saved.uri.toString();
        }
        addHistoryRecord(ctx, record);
        if (status == STATUS_COMPLETED && saved != null) {
            updateCompleteNotification(ctx, task.id, task.title,
                    saved.displayName, saved.uri, task.mime, saved.path);
            final String savedMessage = "Saved to Download/" + FOLDER_NAME + "/"
                    + saved.displayName;
            toast(ctx, savedMessage);
            AppForgeLog.info(TAG, "Download complete " + savedMessage);
        } else if (status == STATUS_CANCELLED) {
            cancelNotification(ctx, task.id);
            toast(ctx, "Download cancelled");
        } else {
            String message = error == null || error.isEmpty()
                    ? "Download failed" : error;
            notifyFailure(ctx, task.id, task.title, message);
            toast(ctx, "Download failed: " + message);
        }
    }

    private static String statusKey(int status) {
        if (status == STATUS_COMPLETED) return "completed";
        if (status == STATUS_CANCELLED) return "cancelled";
        if (status == STATUS_PAUSED) return "paused";
        return "failed";
    }

    private static void cleanupTaskFiles(DownloadTask task) {
        if (task == null) return;
        deleteQuietly(task.finalTemp);
        deleteQuietly(task.videoTemp);
        deleteQuietly(task.audioTemp);
        deleteQuietly(task.workDir);
    }

    private static void closeTaskSocket(DownloadTask task) {
        if (task == null) return;
        Socket socket = task.activeSocket;
        if (socket != null) {
            try {
                socket.close();
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------------------
    // Download controls / history (notifications and Settings UI)
    // ------------------------------------------------------------------

    static List<DownloadTask> snapshotActive() {
        synchronized (ACTIVE) {
            return new ArrayList<DownloadTask>(ACTIVE.values());
        }
    }

    static List<HistoryRecord> snapshotHistory() {
        Context app = AppForgeSettings.getAppContext();
        if (app != null) ensureHistoryLoaded(app);
        synchronized (HISTORY) {
            return new ArrayList<HistoryRecord>(HISTORY);
        }
    }

    static void pauseDownload(Context context, int id) {
        DownloadTask task = ACTIVE.get(id);
        if (task == null) return;
        synchronized (task) {
            if (task.terminal || task.status == STATUS_PAUSED
                    || task.status == STATUS_MUXING) return;
            task.paused = true;
            task.status = STATUS_PAUSED;
            closeTaskSocket(task);
        }
        updateProgressNotification(appContext(context), task);
    }

    static void resumeDownload(Context context, int id) {
        DownloadTask task = ACTIVE.get(id);
        if (task == null) return;
        synchronized (task) {
            if (task.terminal || !task.paused) return;
            task.paused = false;
            task.status = STATUS_QUEUED;
        }
        Context app = appContext(context);
        ensureControlReceiver(app);
        updateProgressNotification(app, task);
        enqueueTask(app, task);
    }

    static void cancelDownload(Context context, int id) {
        DownloadTask task = ACTIVE.get(id);
        if (task == null) return;
        boolean finishNow = false;
        synchronized (task) {
            if (task.terminal) return;
            task.cancelled = true;
            task.paused = false;
            if (!task.started || task.status == STATUS_PAUSED) {
                finishNow = true;
            } else {
                closeTaskSocket(task);
            }
        }
        if (finishNow) {
            finishTask(appContext(context), task, STATUS_CANCELLED,
                    "Cancelled", null);
        }
    }

    private static void ensureControlReceiver(Context app) {
        if (controlReceiverRegistered || app == null) return;
        synchronized (AppForgeDownloads.class) {
            if (controlReceiverRegistered) return;
            try {
                BroadcastReceiver receiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        if (intent == null) return;
                        int id = intent.getIntExtra(EXTRA_TASK_ID, 0);
                        String command = intent.getStringExtra(EXTRA_COMMAND);
                        Context target = appContext(context);
                        if (CMD_PAUSE.equals(command)) {
                            pauseDownload(target, id);
                        } else if (CMD_RESUME.equals(command)) {
                            resumeDownload(target, id);
                        } else if (CMD_CANCEL.equals(command)) {
                            cancelDownload(target, id);
                        }
                    }
                };
                IntentFilter filter = new IntentFilter(ACTION_CONTROL);
                if (Build.VERSION.SDK_INT >= 33) {
                    app.registerReceiver(receiver, filter,
                            Context.RECEIVER_NOT_EXPORTED);
                } else {
                    app.registerReceiver(receiver, filter);
                }
                controlReceiver = receiver;
                controlReceiverRegistered = true;
            } catch (Throwable error) {
                AppForgeLog.warn(TAG, "Could not register download controls",
                        error);
            }
        }
    }

    private static PendingIntent controlIntent(Context app, int taskId,
                                               int slot, String command) {
        Intent intent = new Intent(ACTION_CONTROL);
        intent.setPackage(app.getPackageName());
        intent.putExtra(EXTRA_TASK_ID, taskId);
        intent.putExtra(EXTRA_COMMAND, command);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(app, taskId * 10 + slot, intent, flags);
    }

    private static void ensureHistoryLoaded(Context context) {
        if (historyLoaded || context == null) return;
        synchronized (HISTORY) {
            if (historyLoaded) return;
            historyLoaded = true;
            try {
                SharedPreferences prefs = context.getSharedPreferences(
                        HISTORY_PREFS, Context.MODE_PRIVATE);
                String encoded = prefs.getString(HISTORY_KEY, "[]");
                JSONArray array = new JSONArray(encoded);
                for (int i = 0; i < array.length() && i < MAX_HISTORY; i++) {
                    JSONObject object = array.optJSONObject(i);
                    if (object == null) continue;
                    HistoryRecord record = new HistoryRecord();
                    record.id = object.optLong("id", 0L);
                    record.timestamp = object.optLong("timestamp", 0L);
                    record.videoId = object.optString("videoId", "");
                    record.title = object.optString("title", "");
                    record.formatName = object.optString("formatName", "");
                    record.qualityText = object.optString("qualityText", "");
                    record.sizeText = object.optString("sizeText", "");
                    record.extension = object.optString("extension", "");
                    record.mime = object.optString("mime", "");
                    record.fileName = object.optString("fileName", "");
                    record.path = object.optString("path", "");
                    record.uri = object.optString("uri", "");
                    record.status = object.optString("status", "");
                    record.error = object.optString("error", "");
                    HISTORY.add(record);
                }
            } catch (Throwable error) {
                AppForgeLog.warn(TAG, "Could not load download history", error);
            }
        }
    }

    private static void saveHistory(Context context) {
        if (context == null) return;
        try {
            JSONArray array = new JSONArray();
            synchronized (HISTORY) {
                for (HistoryRecord record : HISTORY) {
                    JSONObject object = new JSONObject();
                    object.put("id", record.id);
                    object.put("timestamp", record.timestamp);
                    object.put("videoId", record.videoId);
                    object.put("title", record.title);
                    object.put("formatName", record.formatName);
                    object.put("qualityText", record.qualityText);
                    object.put("sizeText", record.sizeText);
                    object.put("extension", record.extension);
                    object.put("mime", record.mime);
                    object.put("fileName", record.fileName);
                    object.put("path", record.path);
                    object.put("uri", record.uri);
                    object.put("status", record.status);
                    object.put("error", record.error);
                    array.put(object);
                }
            }
            context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
                    .edit().putString(HISTORY_KEY, array.toString()).apply();
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "Could not save download history", error);
        }
    }

    private static void addHistoryRecord(Context context, HistoryRecord record) {
        if (context != null) ensureHistoryLoaded(context);
        synchronized (HISTORY) {
            HISTORY.add(0, record);
            while (HISTORY.size() > MAX_HISTORY) {
                HISTORY.remove(HISTORY.size() - 1);
            }
        }
        saveHistory(context);
    }

    static void removeHistoryEntry(Context context, long id) {
        ensureHistoryLoaded(context);
        synchronized (HISTORY) {
            for (int i = 0; i < HISTORY.size(); i++) {
                if (HISTORY.get(i).id == id) {
                    HISTORY.remove(i);
                    break;
                }
            }
        }
        saveHistory(context);
    }

    static void clearHistory(Context context) {
        ensureHistoryLoaded(context);
        synchronized (HISTORY) {
            HISTORY.clear();
        }
        saveHistory(context);
    }

    static boolean deleteHistoryFile(Context context, long id) {
        if (context == null) return false;
        ensureHistoryLoaded(context);
        HistoryRecord target = null;
        synchronized (HISTORY) {
            for (HistoryRecord record : HISTORY) {
                if (record.id == id) {
                    target = record;
                    break;
                }
            }
        }
        if (target == null) return false;
        boolean deleted = false;
        try {
            if (target.uri != null && target.uri.startsWith("content://")) {
                int rows = context.getContentResolver().delete(
                        Uri.parse(target.uri), null, null);
                deleted = rows > 0;
            } else if (target.path != null && !target.path.isEmpty()) {
                File file = new File(target.path);
                deleted = !file.exists() || file.delete();
            }
        } catch (Throwable ignored) {
        }
        if (deleted) removeHistoryEntry(context, id);
        return deleted;
    }

    static boolean openHistoryFile(Context context, HistoryRecord record) {
        if (context == null || record == null) return false;
        try {
            Uri uri = null;
            if (record.uri != null && record.uri.startsWith("content://")) {
                uri = Uri.parse(record.uri);
            } else if (record.path != null && !record.path.isEmpty()) {
                uri = findMediaStoreUri(context, record.path);
            }
            if (uri == null) return false;
            Intent intent = new Intent(Intent.ACTION_VIEW);
            String mime = record.mime == null || record.mime.isEmpty()
                    ? "*/*" : record.mime;
            intent.setDataAndType(uri, mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Uri findMediaStoreUri(Context context, String path) {
        try {
            android.database.Cursor cursor = context.getContentResolver().query(
                    MediaStore.Files.getContentUri("external"),
                    new String[] { MediaStore.MediaColumns._ID },
                    MediaStore.MediaColumns.DATA + "=?",
                    new String[] { path }, null);
            if (cursor == null) return null;
            try {
                if (cursor.moveToFirst()) {
                    long id = cursor.getLong(0);
                    return ContentUris.withAppendedId(
                            MediaStore.Files.getContentUri("external"), id);
                }
            } finally {
                cursor.close();
            }
        } catch (Throwable ignored) {
        }
        return null;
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

    private static final class HttpStatusException extends IOException {
        final int code;

        HttpStatusException(int code, String message) {
            super(message);
            this.code = code;
        }
    }

    private static final class DownloadStopException extends IOException {
        DownloadStopException(String message) {
            super(message);
        }
    }

    private static final class MediaStream {
        Socket socket;
        InputStream input;
        int status;
        long contentLength = -1L;
        long rangeStart = -1L;
        long rangeTotal = -1L;
        boolean chunked;
        String errorPreview = "";
        String localUsed = "";
        String remoteUsed = "";
        String ipParam = "";
        String headerPreview = "";

        void close() {
            if (socket != null) {
                try {
                    socket.close();
                } catch (Throwable ignored) {
                }
                socket = null;
            }
        }
    }

    private static boolean refreshOptionUrls(VideoInfo info, DownloadOption option) {
        AppForgeLog.warn(TAG, "Refreshing rejected media URLs for " + info.videoId);
        VideoInfo fresh = fetchVideoInfo(info.videoId, true);
        if (fresh.options.isEmpty()) {
            AppForgeLog.warn(TAG, "URL refresh failed: " + fresh.error);
            return false;
        }
        DownloadOption match = null;
        for (DownloadOption candidate : fresh.options) {
            if (candidate.type != option.type) continue;
            if (candidate.extension == null || option.extension == null
                    || !candidate.extension.equals(option.extension)) continue;
            if (option.type == TYPE_AUDIO) {
                if (option.itag != 0 && candidate.itag != 0) {
                    if (candidate.itag != option.itag) continue;
                } else if (candidate.bitrate != option.bitrate) {
                    continue;
                }
            } else {
                if (candidate.height != option.height) continue;
                if (option.itag != 0 && candidate.itag != 0
                        && candidate.itag != option.itag) continue;
            }
            match = candidate;
            break;
        }
        if (match == null) {
            AppForgeLog.warn(TAG, "URL refresh found no matching format for "
                    + option.label);
            return false;
        }
        option.url = match.url;
        option.audioUrl = match.audioUrl;
        option.videoBytes = match.videoBytes;
        option.audioBytes = match.audioBytes;
        option.totalBytes = match.totalBytes;
        option.itag = match.itag;
        option.audioItag = match.audioItag;
        info.userAgent = fresh.userAgent;
        info.visitorData = fresh.visitorData;
        info.localAddress = fresh.localAddress;
        return true;
    }

    private static void downloadWithRefresh(DownloadTask task,
                                            boolean primaryTrack, File dest,
                                            Context app, int startPercent,
                                            int endPercent) throws IOException {
        VideoInfo info = task.info;
        DownloadOption option = task.option;
        for (int attempt = 0; attempt < 3; attempt++) {
            checkTaskControl(task);
            String url = primaryTrack ? option.url : option.audioUrl;
            long expected = primaryTrack
                    ? (option.type == TYPE_MUXED
                    ? option.videoBytes
                    : (option.totalBytes > 0 ? option.totalBytes
                    : option.videoBytes))
                    : option.audioBytes;
            String bindAddress = attempt == 2 ? null : info.localAddress;
            try {
                downloadToFile(task, url, dest, expected, app,
                        startPercent, endPercent, info.userAgent,
                        info.visitorData, bindAddress);
                return;
            } catch (DownloadStopException stop) {
                throw stop;
            } catch (HttpStatusException statusError) {
                checkTaskControl(task);
                if (statusError.code == 403 && attempt == 0
                        && refreshOptionUrls(info, option)) {
                    continue;
                }
                if (statusError.code == 403 && attempt == 1) {
                    AppForgeLog.warn(TAG,
                            "Retrying media request without local bind");
                    continue;
                }
                throw statusError;
            }
        }
    }

    private static void downloadToFile(DownloadTask task, String urlString,
                                       File dest, long expectedBytes,
                                       Context app, int startPercent,
                                       int endPercent, String userAgent,
                                       String visitorData, String localAddress)
            throws IOException {
        if (urlString == null || urlString.trim().isEmpty()
                || "null".equals(urlString.trim())) {
            throw new IOException("Missing media URL");
        }
        final String title = task.title;
        final String effectiveUserAgent =
                userAgent == null || userAgent.isEmpty()
                        ? DEFAULT_USER_AGENT : userAgent;
        long downloaded = 0L;
        long totalKnown = expectedBytes > 0 ? expectedBytes : -1L;
        int attempt = 0;
        IOException lastError = null;
        final int maxAttempts = 5;
        // googlevideo throttles open-ended GETs (about 30-40 KB/s on the test
        // device) and can answer 403 for them; bounded 2 MiB ranges transfer
        // at full speed and resume cleanly after a stall.
        final long chunkBytes = 2L * 1024L * 1024L;
        while (true) {
            checkTaskControl(task);
            if (totalKnown > 0 && dest.exists()
                    && dest.length() >= totalKnown) {
                downloaded = totalKnown;
                task.progress = endPercent;
                updateProgressNotification(app, task);
                return;
            }
            if (attempt >= maxAttempts) {
                throw lastError != null ? lastError
                        : new IOException("Download failed after retries");
            }
            attempt++;
            MediaStream stream = null;
            InputStream input = null;
            FileOutputStream output = null;
            boolean restarted = false;
            try {
                long existing = dest.exists() ? dest.length() : 0L;
                downloaded = existing;
                if (totalKnown > 0 && downloaded > totalKnown) {
                    downloaded = 0L;
                    deleteQuietly(dest);
                }
                boolean resuming = downloaded > 0;
                long chunkEnd = downloaded + chunkBytes - 1L;
                if (totalKnown > 0) {
                    chunkEnd = Math.min(chunkEnd, totalKnown - 1L);
                }
                stream = openMediaStream(task, urlString, effectiveUserAgent,
                        visitorData, localAddress, downloaded, chunkEnd);
                checkTaskControl(task);
                int code = stream.status;
                if (code == 200) {
                    if (resuming) {
                        // Server ignored the range request; start over.
                        downloaded = 0L;
                        restarted = true;
                    }
                    if (stream.contentLength > 0) {
                        totalKnown = stream.contentLength;
                    }
                } else if (code == 206) {
                    if (stream.rangeStart >= 0
                            && stream.rangeStart != downloaded) {
                        throw new IOException("Unexpected range start");
                    }
                    if (stream.rangeTotal > 0) {
                        totalKnown = stream.rangeTotal;
                    } else if (totalKnown <= 0 && stream.contentLength >= 0) {
                        totalKnown = downloaded + stream.contentLength;
                    }
                } else if (code == 416 && downloaded > 0
                        && (totalKnown <= 0 || downloaded >= totalKnown)) {
                    stream.close();
                    task.activeSocket = null;
                    task.progress = endPercent;
                    updateProgressNotification(app, task);
                    return;
                } else if (code == 416) {
                    throw new HttpStatusException(416, "HTTP 416");
                } else {
                    String detail = stream.errorPreview;
                    AppForgeLog.warn(TAG, "Media HTTP " + code + " for " + title
                            + " host=" + safeHost(urlString)
                            + " localUsed=" + stream.localUsed
                            + " ipParam=" + stream.ipParam
                            + " headers=" + stream.headerPreview
                            + (detail.isEmpty() ? "" : " body=" + detail));
                    if (code == 403 || code == 404 || code == 410) {
                        throw new HttpStatusException(code, "HTTP " + code);
                    }
                    throw new IOException("HTTP " + code);
                }
                AppForgeLog.info(TAG, "Media HTTP " + stream.status + " host="
                        + safeHost(urlString) + " resume=" + resuming
                        + " len=" + stream.contentLength
                        + " total=" + totalKnown
                        + " range=" + stream.rangeStart + "-" + chunkEnd
                        + " local=" + stream.localUsed
                        + " ipParam=" + stream.ipParam);
                long totalSize = totalKnown > 0 ? totalKnown : expectedBytes;
                final long bodyLength = stream.contentLength;
                final boolean chunked = stream.chunked;
                boolean append = downloaded > 0 && !restarted;
                input = chunked ? new ChunkedInputStream(stream.input)
                        : stream.input;
                output = new FileOutputStream(dest, append);
                byte[] buffer = new byte[65536];
                long lastUpdate = 0L;
                long bodyRead = 0L;
                int read;
                while (bodyLength < 0 || bodyRead < bodyLength) {
                    int want = bodyLength >= 0
                            ? (int) Math.min((long) buffer.length,
                            bodyLength - bodyRead)
                            : buffer.length;
                    if (want <= 0) break;
                    read = input.read(buffer, 0, want);
                    if (read == -1) break;
                    output.write(buffer, 0, read);
                    downloaded += read;
                    bodyRead += read;
                    long now = SystemClock.uptimeMillis();
                    if (now - lastUpdate >= 500L) {
                        lastUpdate = now;
                        if (totalSize > 0) {
                            int phase = (int) Math.min(100L,
                                    downloaded * 100L / totalSize);
                            int overall = startPercent
                                    + (endPercent - startPercent) * phase / 100;
                            task.progress = overall;
                            updateProgressNotification(app, task);
                        } else {
                            task.progress = -1;
                            updateProgressNotification(app, task);
                        }
                    }
                }
                output.flush();
                if (bodyLength >= 0 && bodyRead < bodyLength) {
                    throw new IOException("Connection closed early");
                }
                if (totalKnown > 0 && downloaded < totalKnown) {
                    if (bodyLength > 0 && bodyRead == bodyLength) {
                        // Finished this ranged chunk; fetch the next one.
                        attempt = 0;
                        lastError = null;
                        continue;
                    }
                    throw new IOException("Connection closed early");
                }
                if (downloaded <= 0) {
                    throw new IOException("Empty download response");
                }
                task.progress = endPercent;
                updateProgressNotification(app, task);
                return;
            } catch (DownloadStopException stop) {
                throw stop;
            } catch (HttpStatusException statusError) {
                lastError = statusError;
                AppForgeLog.warn(TAG, "Download attempt " + attempt
                        + " failed for " + title + ": " + shortError(statusError));
                throw statusError;
            } catch (IOException error) {
                if (task.cancelled || task.paused) {
                    throw new DownloadStopException(task.cancelled
                            ? "Cancelled" : "Paused");
                }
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
                if (stream != null) {
                    Socket owned = stream.socket;
                    stream.close();
                    if (task.activeSocket == owned) {
                        task.activeSocket = null;
                    }
                }
            }
        }
    }

    /**
     * Opens a media response with a raw TLS socket bound to the same local
     * address that requested the stream metadata. googlevideo URLs contain an
     * "ip" parameter tied to that address, so letting HttpURLConnection choose
     * a different interface (for example IPv4 instead of IPv6) makes the CDN
     * reject the request with HTTP 403.
     */
    private static MediaStream openMediaStream(DownloadTask task,
                                               String urlString,
                                               String userAgent,
                                               String visitorData,
                                               String localAddress,
                                               long rangeStart, long rangeEnd)
            throws IOException {
        String current = urlString;
        InetAddress bind = parseLocalAddress(localAddress);
        for (int hop = 0; hop < 6; hop++) {
            if (task != null) checkTaskControl(task);
            URL url = new URL(current);
            String protocol = url.getProtocol() == null
                    ? "" : url.getProtocol().toLowerCase(Locale.ROOT);
            boolean https = "https".equals(protocol);
            if (!https && !"http".equals(protocol)) {
                throw new IOException("Unsupported URL scheme");
            }
            String host = url.getHost();
            if (host == null || host.isEmpty()) {
                throw new IOException("Missing media host");
            }
            int port = url.getPort() > 0 ? url.getPort() : (https ? 443 : 80);
            String file = url.getFile();
            if (file == null || file.isEmpty()) file = "/";
            InetAddress[] resolved = InetAddress.getAllByName(host);
            List<InetAddress> ordered = orderAddresses(resolved, bind, url);
            Socket socket = null;
            IOException connectError = null;
            for (InetAddress remote : ordered) {
                InetAddress attemptBind = sameFamily(bind, remote) ? bind : null;
                try {
                    socket = openMediaSocket(https, host, port, attemptBind,
                            remote);
                    break;
                } catch (IOException error) {
                    connectError = error;
                    if (socket != null) {
                        try {
                            socket.close();
                        } catch (Throwable ignored) {
                        }
                        socket = null;
                    }
                }
            }
            if (socket == null) {
                throw connectError != null ? connectError
                        : new IOException("Could not connect to " + host);
            }
            if (task != null) task.activeSocket = socket;
            try {
                if (task != null) checkTaskControl(task);
                AppForgeLog.info(TAG, "Media GET host=" + safeHost(urlString)
                        + " itag=" + queryParam(
                        safeQuery(urlString), "itag")
                        + " range=" + rangeStart + "-" + rangeEnd
                        + " localBind=" + (bind == null ? "null"
                        : bind.getHostAddress())
                        + " ordered=" + ordered);
                StringBuilder header = new StringBuilder();
                header.append("GET ").append(file).append(" HTTP/1.1\r\n");
                header.append("Host: ").append(host);
                if ((https && port != 443) || (!https && port != 80)) {
                    header.append(':').append(port);
                }
                header.append("\r\n");
                header.append("User-Agent: ").append(userAgent).append("\r\n");
                header.append("Accept: */*\r\n");
                header.append("Accept-Encoding: identity\r\n");
                header.append("Connection: close\r\n");
                if (rangeStart >= 0) {
                    header.append("Range: bytes=").append(rangeStart)
                            .append('-');
                    if (rangeEnd >= rangeStart) {
                        header.append(rangeEnd);
                    }
                    header.append("\r\n");
                }
                header.append("\r\n");
                OutputStream out = socket.getOutputStream();
                out.write(header.toString().getBytes("ISO-8859-1"));
                out.flush();

                InputStream rawIn = new BufferedInputStream(
                        socket.getInputStream(), 65536);
                String statusLine = readLine(rawIn);
                int status = parseStatus(statusLine);
                if (status <= 0) {
                    throw new IOException("Invalid HTTP response");
                }
                Map<String, String> headers = new HashMap<String, String>();
                String line;
                while ((line = readLine(rawIn)) != null && !line.isEmpty()) {
                    int colon = line.indexOf(':');
                    if (colon > 0) {
                        headers.put(line.substring(0, colon).trim()
                                        .toLowerCase(Locale.ROOT),
                                line.substring(colon + 1).trim());
                    }
                }
                if ((status == 301 || status == 302 || status == 303
                        || status == 307 || status == 308)
                        && headers.containsKey("location")) {
                    String location = headers.get("location");
                    try {
                        socket.close();
                    } catch (Throwable ignored) {
                    }
                    if (task != null && task.activeSocket == socket) {
                        task.activeSocket = null;
                    }
                    current = new URL(url, location).toString();
                    continue;
                }
                MediaStream media = new MediaStream();
                media.socket = socket;
                media.input = rawIn;
                media.status = status;
                try {
                    media.localUsed = socket.getLocalAddress()
                            .getHostAddress();
                    media.remoteUsed = socket.getInetAddress()
                            .getHostAddress();
                } catch (Throwable ignored) {
                }
                media.ipParam = String.valueOf(
                        queryParam(url.getQuery(), "ip"));
                StringBuilder headerDump = new StringBuilder();
                for (Map.Entry<String, String> entry : headers.entrySet()) {
                    if (headerDump.length() > 0) headerDump.append("; ");
                    headerDump.append(entry.getKey()).append('=')
                            .append(entry.getValue());
                    if (headerDump.length() > 500) break;
                }
                media.headerPreview = headerDump.toString();
                String transferEncoding = headers.get("transfer-encoding");
                if (transferEncoding != null && transferEncoding
                        .toLowerCase(Locale.ROOT).contains("chunked")) {
                    media.chunked = true;
                }
                String contentLength = headers.get("content-length");
                if (contentLength != null) {
                    try {
                        media.contentLength = Long.parseLong(
                                contentLength.trim());
                    } catch (Throwable ignored) {
                    }
                }
                String contentRange = headers.get("content-range");
                if (contentRange != null) {
                    int slash = contentRange.indexOf('/');
                    if (slash > 0) {
                        try {
                            long total = Long.parseLong(
                                    contentRange.substring(slash + 1).trim());
                            if (total > 0) media.rangeTotal = total;
                        } catch (Throwable ignored) {
                        }
                    }
                    int space = contentRange.indexOf(' ');
                    int dash = contentRange.indexOf('-', space + 1);
                    if (space >= 0 && dash > space) {
                        try {
                            media.rangeStart = Long.parseLong(
                                    contentRange.substring(space + 1, dash)
                                            .trim());
                        } catch (Throwable ignored) {
                        }
                    }
                }
                if (status >= 400) {
                    media.errorPreview = readErrorPreview(rawIn, 400);
                    try {
                        socket.close();
                    } catch (Throwable ignored) {
                    }
                    media.socket = null;
                    if (task != null && task.activeSocket == socket) {
                        task.activeSocket = null;
                    }
                }
                return media;
            } catch (IOException error) {
                try {
                    socket.close();
                } catch (Throwable ignored) {
                }
                if (task != null && task.activeSocket == socket) {
                    task.activeSocket = null;
                }
                throw error;
            }
        }
        throw new IOException("Too many redirects");
    }

    private static Socket openMediaSocket(boolean https, String host, int port,
                                          InetAddress bind, InetAddress remote)
            throws IOException {
        Socket socket = createMediaSocket(https);
        if (bind != null) {
            try {
                socket.bind(new InetSocketAddress(bind, 0));
            } catch (Throwable bindError) {
                AppForgeLog.info(TAG, "Media bind failed for "
                        + bind.getHostAddress() + ": " + bindError);
                try {
                    socket.close();
                } catch (Throwable ignored) {
                }
                socket = createMediaSocket(https);
            }
        }
        try {
            socket.connect(new InetSocketAddress(remote, port), 15000);
            socket.setSoTimeout(30000);
            if (!https) return socket;
            SSLSocket ssl = (SSLSocket) socket;
            SSLParameters parameters = ssl.getSSLParameters();
            try {
                parameters.setServerNames(Collections.singletonList(
                        new SNIHostName(host)));
            } catch (Throwable ignored) {
            }
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            ssl.setSSLParameters(parameters);
            ssl.startHandshake();
            return ssl;
        } catch (IOException error) {
            try {
                socket.close();
            } catch (Throwable ignored) {
            }
            throw error;
        }
    }

    private static Socket createMediaSocket(boolean https) throws IOException {
        if (https) {
            return (SSLSocket) SSLSocketFactory.getDefault().createSocket();
        }
        return new Socket();
    }

    private static List<InetAddress> orderAddresses(InetAddress[] resolved,
                                                    InetAddress bind, URL url) {
        List<InetAddress> same = new ArrayList<InetAddress>();
        List<InetAddress> other = new ArrayList<InetAddress>();
        boolean wantIpv6 = bind instanceof Inet6Address;
        boolean wantIpv4 = bind instanceof Inet4Address;
        if (!wantIpv6 && !wantIpv4) {
            String ipParam = queryParam(url.getQuery(), "ip");
            if (ipParam != null) {
                if (ipParam.indexOf(':') >= 0) wantIpv6 = true;
                else if (ipParam.indexOf('.') >= 0) wantIpv4 = true;
            }
        }
        for (InetAddress address : resolved) {
            boolean matches = (wantIpv6 && address instanceof Inet6Address)
                    || (wantIpv4 && address instanceof Inet4Address);
            if (matches) same.add(address);
            else other.add(address);
        }
        same.addAll(other);
        return same;
    }

    private static boolean sameFamily(InetAddress left, InetAddress right) {
        if (left == null || right == null) return false;
        return (left instanceof Inet6Address && right instanceof Inet6Address)
                || (left instanceof Inet4Address && right instanceof Inet4Address);
    }

    private static InetAddress parseLocalAddress(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        if (trimmed.isEmpty() || "null".equalsIgnoreCase(trimmed)) return null;
        if (trimmed.indexOf(':') < 0 && trimmed.indexOf('.') < 0) return null;
        try {
            return InetAddress.getByName(trimmed);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String queryParam(String query, String name) {
        if (query == null || query.isEmpty()) return null;
        String[] parts = query.split("&");
        for (String part : parts) {
            int equals = part.indexOf('=');
            String key = equals >= 0 ? part.substring(0, equals) : part;
            if (!name.equals(key)) continue;
            if (equals < 0) return "";
            return Uri.decode(part.substring(equals + 1));
        }
        return null;
    }

    private static String safeHost(String urlString) {
        try {
            return new URL(urlString).getHost();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String safeQuery(String urlString) {
        try {
            return new URL(urlString).getQuery();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int parseStatus(String statusLine) {
        if (statusLine == null) return -1;
        String[] parts = statusLine.trim().split("\\s+");
        if (parts.length < 2) return -1;
        try {
            return Integer.parseInt(parts[1]);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int value;
        boolean sawAny = false;
        while ((value = in.read()) != -1) {
            sawAny = true;
            if (value == '\n') break;
            if (value != '\r') buffer.write(value);
            if (buffer.size() > 65536) throw new IOException("Response line too long");
        }
        if (!sawAny && buffer.size() == 0) return null;
        return new String(buffer.toByteArray(), "ISO-8859-1");
    }

    private static String readErrorPreview(InputStream in, int limit) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[512];
            int remaining = limit;
            while (remaining > 0) {
                int read = in.read(buffer, 0, Math.min(buffer.length, remaining));
                if (read < 0) break;
                out.write(buffer, 0, read);
                remaining -= read;
            }
            String text = new String(out.toByteArray(), "UTF-8");
            text = text.replace('\r', ' ').replace('\n', ' ').trim();
            return text.length() > 240 ? text.substring(0, 240) : text;
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static final class ChunkedInputStream extends InputStream {
        private final InputStream in;
        private int remaining;
        private boolean eof;

        ChunkedInputStream(InputStream in) {
            this.in = in;
        }

        private boolean fillChunk() throws IOException {
            if (eof) return false;
            if (remaining > 0) return true;
            String line = null;
            do {
                line = readLine(in);
                if (line == null) {
                    eof = true;
                    return false;
                }
            } while (line.isEmpty());
            int extension = line.indexOf(';');
            if (extension >= 0) line = line.substring(0, extension);
            int size;
            try {
                size = Integer.parseInt(line.trim(), 16);
            } catch (Throwable invalid) {
                throw new IOException("Invalid chunk size");
            }
            if (size <= 0) {
                String trailer;
                while ((trailer = readLine(in)) != null && !trailer.isEmpty()) {
                }
                eof = true;
                return false;
            }
            remaining = size;
            return true;
        }

        @Override
        public int read() throws IOException {
            byte[] single = new byte[1];
            int count = read(single, 0, 1);
            return count < 0 ? -1 : (single[0] & 0xff);
        }

        @Override
        public int read(byte[] buffer, int offset, int length)
                throws IOException {
            if (length == 0) return 0;
            if (!fillChunk()) return -1;
            int want = Math.min(length, remaining);
            int read = in.read(buffer, offset, want);
            if (read < 0) throw new IOException("Connection closed early");
            remaining -= read;
            if (remaining == 0) {
                readLine(in);
            }
            return read;
        }
    }

    private static void muxVideoAudio(File videoFile, File audioFile, File outFile,
                                      String containerExtension, DownloadTask task)
            throws IOException {
        MediaExtractor videoExtractor = new MediaExtractor();
        MediaExtractor audioExtractor = new MediaExtractor();
        MediaMuxer muxer = null;
        boolean muxerStarted = false;
        try {
            if (task != null) checkTaskControl(task);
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
            int sampleCounter = 0;
            while (!videoDone || !audioDone) {
                if (task != null && (++sampleCounter & 0x3F) == 0) {
                    checkTaskControl(task);
                }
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
            if (task != null) checkTaskControl(task);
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

    private static void updateProgressNotification(Context app,
                                                   DownloadTask task) {
        if (app == null || task == null) return;
        try {
            NotificationManager manager = (NotificationManager)
                    app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager == null) return;
            ensureNotificationChannel(app);
            int percent = task.progress;
            String statusText;
            if (task.status == STATUS_PAUSED) {
                statusText = percent >= 0
                        ? "Paused \u2022 " + percent + "%" : "Paused";
            } else if (task.status == STATUS_QUEUED) {
                statusText = "Queued\u2026";
            } else if (task.status == STATUS_MUXING) {
                statusText = percent >= 0
                        ? "Processing\u2026 " + percent + "%" : "Processing\u2026";
            } else {
                statusText = percent >= 0
                        ? "Downloading\u2026 " + percent + "%" : "Downloading\u2026";
            }
            Notification.Builder builder = new Notification.Builder(app, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download)
                    .setContentTitle(task.title)
                    .setContentText(statusText)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true);
            if (percent >= 0) {
                builder.setProgress(100,
                        Math.max(0, Math.min(100, percent)), false);
            } else {
                builder.setProgress(0, 0, true);
            }
            if (task.status == STATUS_PAUSED) {
                builder.addAction(android.R.drawable.ic_media_play, "Resume",
                        controlIntent(app, task.id, 1, CMD_RESUME));
            } else if (task.status == STATUS_DOWNLOADING
                    || task.status == STATUS_QUEUED) {
                builder.addAction(android.R.drawable.ic_media_pause, "Pause",
                        controlIntent(app, task.id, 0, CMD_PAUSE));
            }
            builder.addAction(android.R.drawable.ic_delete, "Cancel",
                    controlIntent(app, task.id, 2, CMD_CANCEL));
            manager.notify(task.id, builder.build());
        } catch (Throwable ignored) {
        }
    }

    private static void cancelNotification(Context app, int id) {
        if (app == null) return;
        try {
            NotificationManager manager = (NotificationManager)
                    app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) manager.cancel(id);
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
