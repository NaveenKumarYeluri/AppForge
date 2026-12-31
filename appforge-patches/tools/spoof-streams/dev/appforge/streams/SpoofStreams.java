package dev.appforge.streams;

import android.net.Uri;
import android.os.Build;
import android.util.Log;

import dev.appforge.settings.AppForgeLog;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Injected helper that fetches Android VR video streams and patches them into
 * YouTube's parsed PlayerResponse. This bypasses the failing SABR playback
 * continuation on microG-backed builds.
 */
public final class SpoofStreams {
    private static final String TAG = "AppForgeSpoof";
    private static final String HOST = "youtubei.googleapis.com";
    private static final String PLAYER_PATH =
            "/youtubei/v1/player?fields=streamingData&alt=proto";
    private static final String PLAYER_JSON_PATH =
            "/youtubei/v1/player?fields=videoDetails,streamingData,playabilityStatus&prettyPrint=false";
    private static final String REEL_PATH =
            "/youtubei/v1/reel/reel_item_watch" +
                    "?fields=playerResponse.playabilityStatus,playerResponse.streamingData" +
                    "&alt=proto";
    private static final String REEL_CLIENT_VERSION = "20.44.38";
    private static final String IOS_CLIENT_VERSION = "20.10.4";
    private static final String VISIONOS_CLIENT_VERSION = "1.02";
    private static final String TV_CLIENT_VERSION = "7.20241124.19.00";
    private static final String VISIONOS_USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) " +
                    "AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15";
    private static final String IOS_USER_AGENT =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)";
    private static final String IOS_PRODUCER_CLIENT_VERSION = "0.147.945";
    private static final String IOS_PRODUCER_USER_AGENT =
            "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
    private static final String TV_USER_AGENT =
            "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version";
    private static final String GEN_204 = "https://www.google.com/gen_204";
    private static final String[] VR_VERSIONS = {"1.43.32", "1.61.48"};
    private static final int CONNECT_TIMEOUT_MS = 5_000;
    private static final int HTTP_TIMEOUT_MS = 8_000;
    private static final long MAX_WAIT_MS = 20_000L;
    private static final String STREAMING_DATA_SUFFIX =
            "StreamingDataOuterClass$StreamingData";
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final Map<String, Future<byte[]>> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, String> DOWNLOAD_INFO_CACHE =
            new ConcurrentHashMap<>();
    private static final ThreadLocal<String> LAST_PLAYER_LOCAL_ADDRESS =
            new ThreadLocal<String>();
    private static final Map<String, Map<String, String>> HEADER_CACHE =
            new ConcurrentHashMap<>();
    private static final Set<Object> SPOOFED_PLAYER_RESPONSES =
            Collections.synchronizedSet(
                    Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>()));
    private static final Set<Object> SPOOFED_STREAMING =
            Collections.synchronizedSet(
                    Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>()));
    private static final AtomicInteger REQUEST_LOG_COUNT = new AtomicInteger();
    private static final AtomicInteger VIDEO_REQUEST_LOG_COUNT = new AtomicInteger();
    private static final Pattern VIDEO_ID_PATTERN =
            Pattern.compile("^[A-Za-z0-9_-]{11}$");
    private static volatile Map<String, String> lastHeaders = Collections.emptyMap();
    private static volatile String latestVideoId;
    private static volatile boolean loggedPlaybackRewrite;

    private SpoofStreams() {}

    /** Identifies the helper build in clone diagnostics. */
    public static String version() {
        return "1.9.19-patches1";
    }

    /**
     * Fetches JSON player metadata and downloadable format URLs for AppForge's
     * in-app downloader. This is independent of the playback injection path:
     * it requests the JSON player response through the same TLS/client
     * fallbacks and returns a small wrapper containing the player info,
     * selected client User-Agent and visitor data.
     */
    public static String fetchDownloadInfoJson(String videoId) {
        return fetchDownloadInfoJson(videoId, false);
    }

    /**
     * Force-refreshes downloadable format URLs. Media URLs are tied to the
     * client IP used for the player request, so the downloader refreshes them
     * once when googlevideo rejects a stale or mismatched URL.
     */
    public static String fetchDownloadInfoJson(String videoId, boolean forceRefresh) {
        if (videoId == null || !VIDEO_ID_PATTERN.matcher(videoId).matches()) {
            return null;
        }
        if (forceRefresh) {
            DOWNLOAD_INFO_CACHE.remove(videoId);
        } else {
            String cached = DOWNLOAD_INFO_CACHE.get(videoId);
            if (cached != null) return cached;
        }
        Map<String, String> headers = HEADER_CACHE.get(videoId);
        if (headers == null || headers.isEmpty()) headers = lastHeaders;
        if (headers == null) headers = Collections.emptyMap();
        String visitor = headerValue(headers, "X-Goog-Visitor-Id");
        if (visitor == null) visitor = "";
        try {
            Object[][] clients = new Object[][] {
                    // IOS_PRODUCER gives direct H.264/AAC URLs that are not
                    // tied to a PO token; IOS is kept as the first fallback
                    // because some low-resolution IOS streams return 403.
                    {"ios_producer", 92, IOS_PRODUCER_CLIENT_VERSION,
                            "Apple", "iPhone16,2", "iOS", "18.3.2.22D82",
                            null, IOS_PRODUCER_USER_AGENT, false},
                    {"ios", 5, IOS_CLIENT_VERSION,
                            "Apple", "iPhone16,2", "iOS", "18.1.0",
                            null, IOS_USER_AGENT, false},
                    {"visionos", 101, VISIONOS_CLIENT_VERSION,
                            "Apple", "RealityDevice17,1", "visionOS",
                            "26.5.23O471", null, VISIONOS_USER_AGENT, false}
            };
            for (Object[] client : clients) {
                LAST_PLAYER_LOCAL_ADDRESS.remove();
                byte[] raw = fetchPlayerClientPath(
                        videoId, headers,
                        (String) client[0], ((Integer) client[1]).intValue(),
                        (String) client[2], (String) client[3],
                        (String) client[4], (String) client[5],
                        (String) client[6], (String) client[7],
                        (String) client[8], ((Boolean) client[9]).booleanValue(),
                        PLAYER_JSON_PATH);
                if (raw == null || raw.length == 0) continue;
                try {
                    JSONObject info = new JSONObject(
                            new String(raw, StandardCharsets.UTF_8));
                    if (!hasDownloadableFormats(info)) continue;
                    String localAddress = LAST_PLAYER_LOCAL_ADDRESS.get();
                    if (localAddress == null) localAddress = "";
                    JSONObject wrapper = new JSONObject();
                    wrapper.put("info", info);
                    wrapper.put("userAgent", client[8] == null ? "" : (String) client[8]);
                    wrapper.put("visitorData", visitor);
                    wrapper.put("localAddress", localAddress);
                    String result = wrapper.toString();
                    DOWNLOAD_INFO_CACHE.put(videoId, result);
                    AppForgeLog.info(TAG, "Download info for " + videoId
                            + " client=" + client[0] + " bytes=" + raw.length);
                    diag("download info id=" + videoId
                            + " client=" + client[0] + " bytes=" + raw.length);
                    return result;
                } catch (Throwable error) {
                    AppForgeLog.warn(TAG, "Download info parse failed for "
                            + videoId + " client=" + client[0], error);
                }
            }
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "Download info fetch failed for " + videoId, error);
        }
        return null;
    }

    private static boolean hasDownloadableFormats(JSONObject info) {
        try {
            JSONObject status = info.optJSONObject("playabilityStatus");
            if (status != null) {
                String state = status.optString("status", "");
                if (!state.isEmpty() && !"OK".equalsIgnoreCase(state)) return false;
            }
            JSONObject streaming = info.optJSONObject("streamingData");
            if (streaming == null) return false;
            org.json.JSONArray formats = streaming.optJSONArray("formats");
            if (hasUrlFormat(formats)) return true;
            return hasUrlFormat(streaming.optJSONArray("adaptiveFormats"));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean hasUrlFormat(org.json.JSONArray formats) {
        if (formats == null) return false;
        for (int i = 0; i < formats.length(); i++) {
            JSONObject format = formats.optJSONObject(i);
            if (format == null) continue;
            String url = format.optString("url", "");
            if (!url.isEmpty() && !format.has("signatureCipher")) return true;
        }
        return false;
    }

    /**
     * Called before an Innertube request is sent. Blocks requests that force
     * SABR/get_watch playback and starts an Android VR stream fetch for player
     * requests. Returns the (possibly rewritten) URL.
     */
    private static boolean playbackFixEnabled() {
        try {
            return dev.appforge.settings.AppForgeSettings.isEnabled(
                    dev.appforge.settings.AppForgeSettings.KEY_FIX_VIDEO_PLAYBACK, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static String prepareRequest(String url, Map headers, byte[] body) {
        if (url == null) {
            diag("prepareRequest null");
            return null;
        }
        AppForgeLog.proto(TAG, "request body", body);
        if (url.contains("yt3.ggpht.com/") || url.contains("lh3.googleusercontent.com/")) {
            try {
                url = dev.appforge.settings.AppForgeMisc.rewriteImageHost(url);
            } catch (Throwable ignored) {
            }
        }
        if (url.contains("ytimg.com/") || url.contains("img.youtube.com/")) {
            try {
                url = dev.appforge.settings.AppForgeAlternativeThumbnails
                        .resolveThumbnailUrl(url);
            } catch (Throwable ignored) {
            }
        }
        if (!playbackFixEnabled()) return url;
        try {
            Uri uri = Uri.parse(url);
            String path = uri.getPath();
            Map<String, String> requestHeaders = extractHeaders(headers);
            if (!requestHeaders.isEmpty()) {
                Map<String, String> merged = new HashMap<String, String>(lastHeaders);
                merged.putAll(requestHeaders);
                boolean wasEmpty = lastHeaders.isEmpty();
                lastHeaders = merged;
                if (wasEmpty) {
                    diag("captured request headers=" + merged.keySet());
                }
            }
            int logIndex = REQUEST_LOG_COUNT.incrementAndGet();
            if (logIndex <= 60) {
                diag("prepareRequest path=" + path + " urlLen=" + url.length());
            }
            if (logIndex <= 120 && path != null) {
                AppForgeLog.info(TAG, "Request path " + path);
            }
            if (isBlockedPath(path)) {
                AppForgeLog.info(TAG, "Blocking request path " + path);
                diag("blocked request path=" + path);
                return GEN_204;
            }
            if (path == null || !path.contains("player")) return url;
            if (path.contains("get_drm_license") || path.contains("heartbeat")
                    || path.contains("refresh") || path.contains("ad_break")) {
                return url;
            }

            String videoId = uri.getQueryParameter("id");
            if (isEmpty(videoId)) videoId = uri.getQueryParameter("videoId");
            if (isEmpty(videoId)) videoId = extractVideoIdFromBody(body);
            Map<String, String> fetchHeaders = extractHeaders(headers);
            if (fetchHeaders.isEmpty()) fetchHeaders = lastHeaders;
            if (!fetchHeaders.isEmpty()) {
                lastHeaders = fetchHeaders;
            }
            if (isEmpty(videoId)) {
                AppForgeLog.warn(TAG, "No video id for player request url=" + url
                        + " bodyLength=" + (body == null ? -1 : body.length));
                diag("player request without video id path=" + path
                        + " headers=" + fetchHeaders.keySet()
                        + " body=" + (body == null ? -1 : body.length)
                        + " bodyPrefix=" + previewBody(body));
                return url;
            }
            HEADER_CACHE.put(videoId, fetchHeaders);
            diag("player request id=" + videoId + " headers=" + fetchHeaders.keySet()
                    + " body=" + (body == null ? -1 : body.length));
            fetchRequest(videoId, fetchHeaders);
            return url;
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "prepareRequest failed", error);
            diag("prepareRequest failed: " + error);
            return url;
        }
    }

    private static String previewBody(byte[] body) {
        if (body == null || body.length == 0) return "";
        try {
            int length = Math.min(body.length, 60);
            StringBuilder out = new StringBuilder();
            for (int index = 0; index < length; index++) {
                int value = body[index] & 0xff;
                if (value >= 32 && value < 127) {
                    out.append((char) value);
                } else {
                    out.append('.');
                }
            }
            return out.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    /**
     * Called before a playback URL request is built. Blocks get_watch/att/get
     * and removes POST bodies for videoplayback requests. googlevideo
     * /initplayback is allowed because on newer YouTube builds it is part of
     * the direct media fetch handshake.
     */
    public static String preparePlaybackRequest(String url, Object request) {
        if (!playbackFixEnabled()) return url;
        if (url == null) {
            diag("preparePlaybackRequest null");
            return null;
        }
        String resultUrl = url;
        try {
            Uri uri = Uri.parse(url);
            String path = uri.getPath();
            if (path != null && (path.contains("get_watch") || path.contains("att/get"))) {
                AppForgeLog.info(TAG, "Blocking playback request path " + path);
                diag("blocked playback path=" + path + " host=" + uri.getHost());
                return GEN_204;
            }
            if (path != null && path.contains("initplayback")) {
                int logIndex = REQUEST_LOG_COUNT.incrementAndGet();
                if (logIndex <= 60) {
                    diag("allowing playback initplayback host=" + uri.getHost());
                }
            }
            if (path != null && path.contains("videoplayback") && request != null) {
                int methodBefore = intFieldValue(request, "d");
                if (!loggedPlaybackRewrite) {
                    loggedPlaybackRewrite = true;
                    AppForgeLog.info(TAG, "Rewriting videoplayback requests to GET without POST body");
                    diag("rewriting videoplayback request class="
                            + request.getClass().getName()
                            + " methodBefore=" + methodBefore);
                }
                clearByteArrayFields(request);
                switchPostToGet(request);
                String withoutUmp = removeQueryParameter(url, "ump");
                if (!withoutUmp.equals(url)) {
                    resultUrl = withoutUmp;
                    if (VIDEO_REQUEST_LOG_COUNT.get() == 0) {
                        diag("removed ump parameter from videoplayback url");
                    }
                }
                if (VIDEO_REQUEST_LOG_COUNT.incrementAndGet() <= 30) {
                    diag("videoplayback class=" + request.getClass().getSimpleName()
                            + " method=" + methodBefore + "->" + intFieldValue(request, "d")
                            + " range=" + uri.getQueryParameter("range")
                            + " rn=" + uri.getQueryParameter("rn")
                            + " rbuf=" + uri.getQueryParameter("rbuf")
                            + " ump=" + uri.getQueryParameter("ump")
                            + " host=" + uri.getHost());
                }
            } else {
                int logIndex = REQUEST_LOG_COUNT.incrementAndGet();
                if (logIndex <= 60) {
                    diag("preparePlaybackRequest path=" + path);
                }
            }
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "preparePlaybackRequest failed", error);
            diag("preparePlaybackRequest error: " + error);
        }
        return resultUrl;
    }

    private static String removeQueryParameter(String url, String name) {
        try {
            int queryStart = url.indexOf('?');
            if (queryStart < 0) return url;
            int fragmentStart = url.indexOf('#', queryStart);
            String prefix = url.substring(0, queryStart + 1);
            String query = fragmentStart >= 0
                    ? url.substring(queryStart + 1, fragmentStart)
                    : url.substring(queryStart + 1);
            String suffix = fragmentStart >= 0 ? url.substring(fragmentStart) : "";
            if (query.isEmpty()) return url;
            String[] parts = query.split("&", -1);
            StringBuilder kept = new StringBuilder();
            boolean removed = false;
            for (String part : parts) {
                int equals = part.indexOf('=');
                String key = equals >= 0 ? part.substring(0, equals) : part;
                if (key.equals(name)) {
                    removed = true;
                    continue;
                }
                if (kept.length() > 0) kept.append('&');
                kept.append(part);
            }
            if (!removed) return url;
            return prefix + kept + suffix;
        } catch (Throwable ignored) {
            return url;
        }
    }

    /**
     * Called at the end of the constructor that converts a parsed PlayerResponse
     * into the app's StreamingData wrapper. Replaces the wrapper's streamingData
     * with the Android VR response fetched for the same video.
     */
    public static void overrideStreamingData(Object holder, Object playerResponse) {
        if (!playbackFixEnabled()) return;
        if (holder == null || playerResponse == null) return;
        try {
            Field holderStreaming = findStreamingDataField(holder.getClass());
            if (holderStreaming != null) {
                holderStreaming.setAccessible(true);
                Object existing = holderStreaming.get(holder);
                if (existing != null && SPOOFED_STREAMING.contains(existing)) {
                    diag("override skipped: already injected id="
                            + findVideoId(playerResponse));
                    return;
                }
            }
            String videoId = findVideoId(playerResponse);
            if (videoId == null) videoId = latestVideoId;
            if (videoId == null) {
                AppForgeLog.warn(TAG, "No video id found for stream override");
                diag("override: no video id in response or cache");
                return;
            }
            Future<byte[]> future = ensureFetch(videoId);
            diag("override wait id=" + videoId + " queued=" + (future != null));
            if (future == null) {
                AppForgeLog.warn(TAG, "No spoofed stream fetch queued for " + videoId);
                diag("override: no fetch queued for " + videoId);
                return;
            }
            byte[] bytes = future.get(MAX_WAIT_MS, TimeUnit.MILLISECONDS);
            if (bytes == null || bytes.length == 0) {
                AppForgeLog.warn(TAG, "Spoofed stream fetch returned no streams for " + videoId);
                diag("override: no streams for " + videoId);
                return;
            }

            Class<?> responseClass = playerResponse.getClass();
            Object replacement = parseResponse(responseClass, bytes);
            if (replacement == null) {
                AppForgeLog.warn(TAG, "Could not parse spoofed PlayerResponse for " + videoId);
                diag("override: parse failed responseClass=" + responseClass.getName());
                return;
            }
            Field replacementStreaming = findStreamingDataField(replacement.getClass());
            if (holderStreaming == null) holderStreaming = findStreamingDataField(holder.getClass());
            if (replacementStreaming == null || holderStreaming == null) {
                AppForgeLog.warn(TAG, "StreamingData field not found on "
                        + replacement.getClass().getName() + " / " + holder.getClass().getName());
                diag("override: streaming field missing replacement="
                        + replacement.getClass().getName() + " holder="
                        + holder.getClass().getName());
                return;
            }
            replacementStreaming.setAccessible(true);
            holderStreaming.setAccessible(true);
            Object streamingData = replacementStreaming.get(replacement);
            if (streamingData == null) {
                AppForgeLog.warn(TAG, "Spoofed response had no streamingData for " + videoId);
                diag("override: response had no streamingData id=" + videoId);
                return;
            }
            applyVideoFormatFilters(streamingData);
            SPOOFED_STREAMING.add(streamingData);
            holderStreaming.set(holder, streamingData);
            AppForgeLog.info(TAG, "Applied spoofed streams for " + videoId
                    + " (" + bytes.length + " bytes)");
            diag("override applied id=" + videoId + " bytes=" + bytes.length);
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "overrideStreamingData failed", error);
            diag("override error: " + error);
        }
    }

    /**
     * Called at the entry of YouTube's PlayerResponse-to-streaming model
     * conversion. Injects the spoofed streamingData into the PlayerResponse
     * even when the stock response has no streamingData, so the conversion
     * still creates a playable model.
     */
    public static Object preparePlayerResponse(Object response) {
        if (response == null) return null;
        if (!playbackFixEnabled()) return response;
        try {
            Field streamingField = findStreamingDataField(response.getClass());
            if (streamingField == null) return response;
            if (SPOOFED_PLAYER_RESPONSES.contains(response)) return response;
            streamingField.setAccessible(true);
            Object currentStreaming = streamingField.get(response);
            if (currentStreaming != null && SPOOFED_STREAMING.contains(currentStreaming)) {
                SPOOFED_PLAYER_RESPONSES.add(response);
                return response;
            }
            byte[] originalBytes = toByteArray(response);
            if (originalBytes == null || originalBytes.length == 0) {
                diag("preparePlayerResponse: empty bytes class="
                        + response.getClass().getName());
                return response;
            }
            String videoId = findVideoId(response);
            if (videoId == null) videoId = latestVideoId;
            if (isEmpty(videoId)) {
                diag("preparePlayerResponse: no video id class="
                        + response.getClass().getName() + " bytes=" + originalBytes.length);
                return response;
            }
            Future<byte[]> future = ensureFetch(videoId);
            if (future == null) return response;
            byte[] spoofBytes = future.get(MAX_WAIT_MS, TimeUnit.MILLISECONDS);
            if (spoofBytes == null || spoofBytes.length == 0) {
                diag("preparePlayerResponse: no streams id=" + videoId);
                return response;
            }
            Object spoofResponse = parseResponse(response.getClass(), spoofBytes);
            if (spoofResponse == null) {
                diag("preparePlayerResponse: parse failed class="
                        + response.getClass().getName());
                return response;
            }
            Field spoofStreamingField = findStreamingDataField(spoofResponse.getClass());
            if (spoofStreamingField == null) return response;
            spoofStreamingField.setAccessible(true);
            Object spoofStreaming = spoofStreamingField.get(spoofResponse);
            if (spoofStreaming == null) {
                diag("preparePlayerResponse: spoof response had no streamingData");
                return response;
            }
            applyVideoFormatFilters(spoofStreaming);
            byte[] streamingBytes = toByteArray(spoofStreaming);
            if (streamingBytes == null || streamingBytes.length == 0) return response;
            int fieldNumber = findWireFieldNumber(spoofBytes, streamingBytes);
            if (fieldNumber <= 0) {
                diag("preparePlayerResponse: streaming field number not found");
                return response;
            }
            byte[] sanitizedStreaming = stripServerAbrUrl(spoofStreaming, streamingBytes);
            if (sanitizedStreaming != null) {
                streamingBytes = sanitizedStreaming;
            }
            byte[] merged = replaceWireField(originalBytes, fieldNumber, streamingBytes);
            if (merged == null) return response;
            Object transformed = parseResponse(response.getClass(), merged);
            if (transformed == null) {
                diag("preparePlayerResponse: merged parse failed bytes=" + merged.length);
                return response;
            }
            SPOOFED_PLAYER_RESPONSES.add(transformed);
            Field transformedStreamingField = findStreamingDataField(transformed.getClass());
            if (transformedStreamingField != null) {
                transformedStreamingField.setAccessible(true);
                Object transformedStreaming = transformedStreamingField.get(transformed);
                if (transformedStreaming != null) SPOOFED_STREAMING.add(transformedStreaming);
            }
            diag("preparePlayerResponse injected id=" + videoId
                    + " field=" + fieldNumber
                    + " streamingBytes=" + streamingBytes.length
                    + " originalBytes=" + originalBytes.length
                    + " mergedBytes=" + merged.length
                    + " hadStreaming=" + (currentStreaming != null));
            return transformed;
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "preparePlayerResponse failed", error);
            diag("preparePlayerResponse error: " + error);
            return response;
        }
    }

    private static Future<byte[]> ensureFetch(String videoId) {
        Future<byte[]> future = CACHE.get(videoId);
        if (future != null) return future;
        Map<String, String> headers = HEADER_CACHE.get(videoId);
        if (headers == null) headers = lastHeaders;
        diag("fetch not prefetched id=" + videoId
                + " headers=" + headers.keySet() + "; fetching now");
        fetchRequest(videoId, headers);
        return CACHE.get(videoId);
    }

    private static byte[] toByteArray(Object object) throws Exception {
        if (object == null) return null;
        for (Class<?> current = object.getClass();
             current != null && current != Object.class;
             current = current.getSuperclass()) {
            try {
                Method method = current.getDeclaredMethod("toByteArray");
                method.setAccessible(true);
                Object result = method.invoke(object);
                return result instanceof byte[] ? (byte[]) result : null;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    private static byte[] stripServerAbrUrl(Object streamingData, byte[] streamingBytes) {
        try {
            LinkedHashSet<Integer> fieldNumbers = new LinkedHashSet<>();
            StringBuilder names = new StringBuilder();
            Class<?> current = streamingData.getClass();
            while (current != null && current != Object.class) {
                for (Field field : current.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) continue;
                    if (field.getType() != String.class) continue;
                    field.setAccessible(true);
                    Object value = field.get(streamingData);
                    if (!(value instanceof String)) continue;
                    String text = (String) value;
                    if (text.isEmpty()) continue;
                    boolean isAbr = text.contains("initplayback")
                            || (field.getName().equals("l") && text.startsWith("http"));
                    if (!isAbr) continue;
                    byte[] payload = text.getBytes(StandardCharsets.UTF_8);
                    int fieldNumber = findWireFieldNumber(streamingBytes, payload);
                    if (fieldNumber <= 0) continue;
                    fieldNumbers.add(fieldNumber);
                    if (names.length() > 0) names.append(',');
                    names.append(field.getName()).append(':').append(text.length());
                }
                current = current.getSuperclass();
            }
            if (fieldNumbers.isEmpty()) return null;
            byte[] stripped = streamingBytes;
            for (int fieldNumber : fieldNumbers) {
                byte[] next = removeWireField(stripped, fieldNumber);
                if (next != null) stripped = next;
            }
            if (stripped.length == streamingBytes.length) return null;
            diag("preparePlayerResponse stripped serverAbr fields=" + fieldNumbers
                    + " fields=" + names);
            return stripped;
        } catch (Throwable error) {
            diag("stripServerAbrUrl error: " + error);
        }
        return null;
    }

    private static byte[] removeWireField(byte[] data, int targetField) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            int position = 0;
            int[] cursor = new int[1];
            while (position < data.length) {
                int fieldStart = position;
                cursor[0] = position;
                long tag = readVarint(data, cursor);
                int tagEnd = cursor[0];
                int fieldNumber = (int) (tag >>> 3);
                int wireType = (int) (tag & 7);
                int valueEnd;
                if (wireType == 0) {
                    cursor[0] = tagEnd;
                    readVarint(data, cursor);
                    valueEnd = cursor[0];
                } else if (wireType == 1) {
                    valueEnd = tagEnd + 8;
                } else if (wireType == 2) {
                    cursor[0] = tagEnd;
                    int length = (int) readVarint(data, cursor);
                    valueEnd = cursor[0] + length;
                } else if (wireType == 5) {
                    valueEnd = tagEnd + 4;
                } else {
                    return null;
                }
                if (valueEnd < fieldStart || valueEnd > data.length) return null;
                if (fieldNumber != targetField) {
                    out.write(data, fieldStart, valueEnd - fieldStart);
                }
                position = valueEnd;
            }
            return out.toByteArray();
        } catch (Throwable error) {
            diag("removeWireField error: " + error);
            return null;
        }
    }

    private static int findWireFieldNumber(byte[] data, byte[] payload) {
        int fallback = -1;
        int position = 0;
        int[] cursor = new int[1];
        try {
            while (position < data.length) {
                cursor[0] = position;
                long tag = readVarint(data, cursor);
                position = cursor[0];
                int fieldNumber = (int) (tag >>> 3);
                int wireType = (int) (tag & 7);
                if (wireType == 0) {
                    cursor[0] = position;
                    readVarint(data, cursor);
                    position = cursor[0];
                } else if (wireType == 1) {
                    position += 8;
                } else if (wireType == 2) {
                    cursor[0] = position;
                    int length = (int) readVarint(data, cursor);
                    position = cursor[0];
                    if (length < 0 || position + length > data.length) return fallback;
                    if (fallback < 0) fallback = fieldNumber;
                    if (payload != null && length == payload.length) {
                        boolean same = true;
                        for (int index = 0; index < length; index++) {
                            if (data[position + index] != payload[index]) {
                                same = false;
                                break;
                            }
                        }
                        if (same) return fieldNumber;
                    }
                    position += length;
                } else if (wireType == 5) {
                    position += 4;
                } else {
                    return fallback;
                }
                if (position > data.length) return fallback;
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static byte[] replaceWireField(byte[] data, int targetField, byte[] payload) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            int position = 0;
            int[] cursor = new int[1];
            while (position < data.length) {
                int fieldStart = position;
                cursor[0] = position;
                long tag = readVarint(data, cursor);
                int tagEnd = cursor[0];
                int fieldNumber = (int) (tag >>> 3);
                int wireType = (int) (tag & 7);
                int valueEnd;
                if (wireType == 0) {
                    cursor[0] = tagEnd;
                    readVarint(data, cursor);
                    valueEnd = cursor[0];
                } else if (wireType == 1) {
                    valueEnd = tagEnd + 8;
                } else if (wireType == 2) {
                    cursor[0] = tagEnd;
                    int length = (int) readVarint(data, cursor);
                    valueEnd = cursor[0] + length;
                } else if (wireType == 5) {
                    valueEnd = tagEnd + 4;
                } else {
                    return null;
                }
                if (valueEnd < fieldStart || valueEnd > data.length) return null;
                if (fieldNumber != targetField) {
                    out.write(data, fieldStart, valueEnd - fieldStart);
                }
                position = valueEnd;
            }
            writeVarint(out, ((long) targetField << 3) | 2L);
            writeVarint(out, payload.length);
            out.write(payload);
            return out.toByteArray();
        } catch (Throwable error) {
            diag("replaceWireField error: " + error);
            return null;
        }
    }

    private static void writeVarint(ByteArrayOutputStream out, long value) {
        while ((value & ~0x7FL) != 0) {
            out.write((int) ((value & 0x7F) | 0x80));
            value >>>= 7;
        }
        out.write((int) value);
    }

    private static void diag(String message) {
        try {
            Class<?> cls = Class.forName("dev.appforge.diag.CloneDiag");
            cls.getMethod("logEvent", String.class, String.class)
                    .invoke(null, "playback", message);
        } catch (Throwable ignored) {
        }
    }

    private static boolean isBlockedPath(String path) {
        return path != null && (path.contains("get_watch")
                || path.contains("att/get")
                || path.contains("initplayback"));
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }

    private static String extractVideoIdFromBody(byte[] body) {
        if (body == null || body.length == 0) return null;
        try {
            byte[] raw = body;
            if (body.length >= 2 && (body[0] & 0xff) == 0x1f && (body[1] & 0xff) == 0x8b) {
                GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(body));
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[1024];
                int read;
                while ((read = gzip.read(buffer)) != -1) out.write(buffer, 0, read);
                gzip.close();
                raw = out.toByteArray();
            }
            String text = new String(raw, StandardCharsets.UTF_8);
            if (text.startsWith("{")) {
                try {
                    String fromJson = new JSONObject(text).optString("videoId", null);
                    if (!isEmpty(fromJson)) return fromJson;
                } catch (Throwable ignored) {
                }
            }
            int key = text.indexOf("\"videoId\"");
            if (key < 0) return null;
            int colon = text.indexOf(':', key + 9);
            if (colon < 0) return null;
            int quote = text.indexOf('"', colon + 1);
            if (quote < 0) return null;
            int end = text.indexOf('"', quote + 1);
            if (end <= quote + 1) return null;
            return text.substring(quote + 1, end);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void fetchRequest(String videoId, Map<String, String> headers) {
        latestVideoId = videoId;
        Map<String, String> safeHeaders = headers == null
                ? Collections.<String, String>emptyMap() : headers;
        if (!safeHeaders.isEmpty()) {
            HEADER_CACHE.put(videoId, safeHeaders);
            lastHeaders = safeHeaders;
        }
        AppForgeLog.info(TAG, "Queued spoofed stream fetch for " + videoId
                + " headers=" + safeHeaders.keySet());
        diag("fetch queued id=" + videoId);
        CACHE.put(videoId, EXECUTOR.submit(new java.util.concurrent.Callable<byte[]>() {
            @Override
            public byte[] call() {
                return fetch(videoId, safeHeaders);
            }
        }));
    }

    private static Map<String, String> extractHeaders(Map headers) {
        Map<String, String> out = new ConcurrentHashMap<>();
        if (headers == null) return out;
        try {
            for (Object entryObj : headers.entrySet()) {
                if (!(entryObj instanceof Map.Entry)) continue;
                Map.Entry entry = (Map.Entry) entryObj;
                Object key = entry.getKey();
                Object value = entry.getValue();
                if (!(key instanceof String) || !(value instanceof String)) continue;
                String name = (String) key;
                if (name.equalsIgnoreCase("X-Goog-Visitor-Id")
                        || name.equalsIgnoreCase("X-GOOG-API-FORMAT-VERSION")
                        || name.equalsIgnoreCase("Authorization")) {
                    out.put(name, (String) value);
                }
            }
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "extractHeaders failed", error);
        }
        return out;
    }

    private static byte[] fetch(String videoId, Map<String, String> headers) {
        AppForgeLog.info(TAG, "Starting spoofed stream fetch for " + videoId);
        diag("fetch start id=" + videoId);
        String preferred = preferredClientType();
        if (preferred != null && !preferred.isEmpty()
                && !dev.appforge.settings.AppForgeSettings.MISC_CLIENT_DEFAULT
                        .equals(preferred)) {
            byte[] viaPreferred = fetchPreferredClient(videoId, headers, preferred);
            if (viaPreferred != null && hasMediaUrls(viaPreferred)) {
                AppForgeLog.info(TAG, "Fetched preferred " + preferred + " streams for " + videoId
                        + " (" + viaPreferred.length + " bytes)");
                return viaPreferred;
            }
            AppForgeLog.info(TAG, "Preferred client " + preferred + " unavailable for " + videoId
                    + "; using AppForge fallback");
        }
        // IOS_PRODUCER returns direct H.264/AAC URLs without a PO token and
        // currently serves full-length media. visionOS is kept as the primary
        // fallback, followed by the remaining clients.
        byte[] viaProducer = fetchPlayerClient(
                videoId, headers, "ios_producer", 92, IOS_PRODUCER_CLIENT_VERSION,
                "Apple", "iPhone16,2", "iPhone", "18.3.2.22D82", null,
                IOS_PRODUCER_USER_AGENT, false);
        AppForgeLog.info(TAG, "IOS_PRODUCER result for " + videoId + ": "
                + (viaProducer == null ? "null" : viaProducer.length + " bytes"));
        diag("client ios_producer bytes=" + (viaProducer == null ? -1 : viaProducer.length));
        if (viaProducer != null && hasMediaUrls(viaProducer)) {
            AppForgeLog.info(TAG, "Fetched IOS_PRODUCER streams for " + videoId
                    + " (" + viaProducer.length + " bytes)");
            return viaProducer;
        }
        byte[] viaVision = fetchPlayerClient(
                videoId, headers, "visionos", 101, VISIONOS_CLIENT_VERSION,
                "Apple", "RealityDevice17,1", "visionOS", "26.5.23O471", null,
                VISIONOS_USER_AGENT, false);
        AppForgeLog.info(TAG, "VisionOS result for " + videoId + ": "
                + (viaVision == null ? "null" : viaVision.length + " bytes"));
        diag("client visionos bytes=" + (viaVision == null ? -1 : viaVision.length));
        if (viaVision != null && hasMediaUrls(viaVision)) {
            AppForgeLog.info(TAG, "Fetched VisionOS streams for " + videoId
                    + " (" + viaVision.length + " bytes)");
            return viaVision;
        }
        byte[] viaIos = fetchPlayerClient(
                videoId, headers, "ios", 5, IOS_CLIENT_VERSION,
                "Apple", "iPhone16,2", "iOS", "18.1.0", null,
                IOS_USER_AGENT, false);
        AppForgeLog.info(TAG, "IOS result for " + videoId + ": "
                + (viaIos == null ? "null" : viaIos.length + " bytes"));
        diag("client ios bytes=" + (viaIos == null ? -1 : viaIos.length));
        if (viaIos != null && hasMediaUrls(viaIos)) {
            AppForgeLog.info(TAG, "Fetched IOS streams for " + videoId
                    + " (" + viaIos.length + " bytes)");
            return viaIos;
        }
        byte[] viaTv = fetchPlayerClient(
                videoId, headers, "tv", 7, TV_CLIENT_VERSION,
                "", "", "", "", null, TV_USER_AGENT, false);
        AppForgeLog.info(TAG, "TV result for " + videoId + ": "
                + (viaTv == null ? "null" : viaTv.length + " bytes"));
        diag("client tv bytes=" + (viaTv == null ? -1 : viaTv.length));
        if (viaTv != null && hasMediaUrls(viaTv)) {
            AppForgeLog.info(TAG, "Fetched TV streams for " + videoId
                    + " (" + viaTv.length + " bytes)");
            return viaTv;
        }
        byte[] viaReel = fetchReel(videoId, headers);
        AppForgeLog.info(TAG, "Android Reel result for " + videoId + ": "
                + (viaReel == null ? "null" : viaReel.length + " bytes"));
        diag("client reel bytes=" + (viaReel == null ? -1 : viaReel.length));
        if (viaReel != null && hasMediaUrls(viaReel)) {
            AppForgeLog.info(TAG, "Fetched Android Reel streams for " + videoId
                    + " (" + viaReel.length + " bytes)");
            return viaReel;
        }
        for (String version : VR_VERSIONS) {
            byte[] result = fetchPlayerClient(
                    videoId, headers, "vr", 28, version,
                    "Oculus", "Quest 3", "Android", "12", "32",
                    "com.google.android.apps.youtube.vr.oculus/" + version
                            + " (Linux; U; Android 12; " + Locale.getDefault()
                            + "; Quest 3; Build/SQ3A.220605.009.A1)",
                    false);
            AppForgeLog.info(TAG, "VR " + version + " result for " + videoId + ": "
                    + (result == null ? "null" : result.length + " bytes"));
            if (result != null && hasMediaUrls(result)) {
                AppForgeLog.info(TAG, "Fetched Android VR " + version + " streams for " + videoId
                        + " (" + result.length + " bytes)");
                return result;
            }
        }
        AppForgeLog.warn(TAG, "All spoofed clients failed for " + videoId);
        diag("fetch failed: all clients empty/error id=" + videoId);
        return null;
    }

    private static String preferredClientType() {
        try {
            return dev.appforge.settings.AppForgeSettings.getString(
                    dev.appforge.settings.AppForgeSettings.KEY_MISC_SPOOF_CLIENT_TYPE,
                    dev.appforge.settings.AppForgeSettings.MISC_CLIENT_DEFAULT);
        } catch (Throwable ignored) {
            return dev.appforge.settings.AppForgeSettings.MISC_CLIENT_DEFAULT;
        }
    }

    private static byte[] fetchPreferredClient(String videoId,
                                                Map<String, String> headers,
                                                String preferred) {
        try {
            if (dev.appforge.settings.AppForgeSettings.MISC_CLIENT_ANDROID_REEL
                    .equals(preferred)) {
                return fetchReel(videoId, headers);
            }
            if (dev.appforge.settings.AppForgeSettings.MISC_CLIENT_ANDROID_REEL_NO_AUTH
                    .equals(preferred)) {
                return fetchReel(videoId, Collections.<String, String>emptyMap());
            }
            if (dev.appforge.settings.AppForgeSettings.MISC_CLIENT_VISIONOS
                    .equals(preferred)) {
                return fetchPlayerClient(
                        videoId, headers, "visionos", 101, VISIONOS_CLIENT_VERSION,
                        "Apple", "RealityDevice17,1", "visionOS", "26.5.23O471", null,
                        VISIONOS_USER_AGENT, false);
            }
            if (dev.appforge.settings.AppForgeSettings.MISC_CLIENT_ANDROID_STUDIO
                    .equals(preferred)) {
                return fetchPlayerClient(
                        videoId, headers, "android_studio", 30, "1.0",
                        "Google", "Android Studio", "Android", "14", "34", null, false);
            }
            if (dev.appforge.settings.AppForgeSettings.MISC_CLIENT_ANDROID_VR
                    .equals(preferred)) {
                for (String version : VR_VERSIONS) {
                    byte[] result = fetchPlayerClient(
                            videoId, headers, "vr", 28, version,
                            "Oculus", "Quest 3", "Android", "12", "32",
                            "com.google.android.apps.youtube.vr.oculus/" + version
                                    + " (Linux; U; Android 12; "
                                    + Locale.getDefault()
                                    + "; Quest 3; Build/SQ3A.220605.009.A1)",
                            false);
                    if (result != null && hasMediaUrls(result)) return result;
                }
            }
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "Preferred client " + preferred + " failed", error);
        }
        return null;
    }

    private static boolean hasMediaUrls(byte[] response) {
        if (response == null || response.length < 32) return false;
        if (indexOfAscii(response, "videoplayback") >= 0) return true;
        // HLS-only live/replay responses (manifest.googlevideo.com) cannot be
        // consumed by YouTube's model conversion as streamingData formats and
        // lead to "There was a problem while playing" / fmt.noneavailable.
        // Reject them so fallback clients or the original response are used.
        if (indexOfAscii(response, "manifest.googlevideo.com") >= 0) return false;
        return indexOfAscii(response, "googlevideo.com") >= 0;
    }

    private static int indexOfAscii(byte[] data, String text) {
        int limit = data.length - text.length();
        for (int i = 0; i <= limit; i++) {
            int j = 0;
            while (j < text.length() && data[i + j] == (byte) text.charAt(j)) j++;
            if (j == text.length()) return i;
        }
        return -1;
    }

    private static String headerValue(Map<String, String> headers, String name) {
        if (headers == null || name == null) return null;
        for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static byte[] fetchReel(String videoId, Map<String, String> headers) {
        try {
            Locale locale = Locale.getDefault();
            String language = locale.getLanguage();
            if (language == null || language.isEmpty()) language = "en";
            String country = locale.getCountry();
            if (country == null || country.isEmpty()) country = "US";

            JSONObject client = new JSONObject();
            client.put("deviceMake", Build.MANUFACTURER);
            client.put("deviceModel", Build.MODEL);
            client.put("clientName", "ANDROID");
            client.put("clientVersion", REEL_CLIENT_VERSION);
            client.put("osName", "Android");
            client.put("osVersion", Build.VERSION.RELEASE);
            client.put("androidSdkVersion", String.valueOf(Build.VERSION.SDK_INT));
            client.put("hl", language);
            client.put("gl", country);
            JSONObject context = new JSONObject();
            context.put("client", client);
            JSONObject playerRequest = new JSONObject();
            playerRequest.put("contentCheckOk", true);
            playerRequest.put("racyCheckOk", true);
            playerRequest.put("videoId", videoId);
            JSONObject body = new JSONObject();
            body.put("context", context);
            body.put("playerRequest", playerRequest);
            body.put("disablePlayerResponse", false);
            byte[] requestBody = body.toString().getBytes(StandardCharsets.UTF_8);
            String userAgent = "com.google.android.youtube/" + REEL_CLIENT_VERSION
                    + " (Linux; U; Android " + Build.VERSION.RELEASE + "; " + locale
                    + "; " + Build.MODEL + "; Build/" + Build.ID + ")";

            List<InetAddress> addresses = orderedAddresses();
            int attempts = Math.min(addresses.size(), 4);
            for (int attempt = 0; attempt < attempts; attempt++) {
                InetAddress address = addresses.get(attempt);
                try {
                    byte[] raw = fetchOverIpv4(
                            address, "reel", REEL_CLIENT_VERSION, 3, REEL_PATH,
                            userAgent, headers, videoId, requestBody, true);
                    if (raw == null) continue;
                    byte[] playerResponse = extractReelPlayerResponse(raw);
                    if (playerResponse == null || playerResponse.length == 0) {
                        AppForgeLog.warn(TAG, "Reel response had no playerResponse (raw=" + raw.length + ")");
                        continue;
                    }
                    if (!hasStreamingData(playerResponse)) {
                        AppForgeLog.warn(TAG, "Reel playerResponse had no streamingData ("
                                + playerResponse.length + " bytes)");
                        continue;
                    }
                    AppForgeLog.info(TAG, "Reel raw=" + raw.length + " playerResponse="
                            + playerResponse.length);
                    return playerResponse;
                } catch (Throwable error) {
                    AppForgeLog.warn(TAG, "Reel address " + address.getHostAddress()
                            + " failed: " + error, error);
                }
            }
            return null;
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "Reel fetch failed for " + videoId, error);
            return null;
        }
    }

    private static byte[] extractReelPlayerResponse(byte[] data) {
        try {
            int position = 0;
            int[] cursor = new int[1];
            while (position < data.length) {
                cursor[0] = position;
                long tag = readVarint(data, cursor);
                position = cursor[0];
                int fieldNumber = (int) (tag >>> 3);
                int wireType = (int) (tag & 7);
                if (wireType == 0) {
                    cursor[0] = position;
                    readVarint(data, cursor);
                    position = cursor[0];
                } else if (wireType == 1) {
                    position += 8;
                } else if (wireType == 2) {
                    cursor[0] = position;
                    int length = (int) readVarint(data, cursor);
                    position = cursor[0];
                    if (length < 0 || position + length > data.length) return null;
                    if (fieldNumber == 4) {
                        return Arrays.copyOfRange(data, position, position + length);
                    }
                    position += length;
                } else if (wireType == 5) {
                    position += 4;
                } else {
                    return null;
                }
                if (position > data.length) return null;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean hasStreamingData(byte[] playerResponse) {
        try {
            int position = 0;
            int[] cursor = new int[1];
            while (position < playerResponse.length) {
                cursor[0] = position;
                long tag = readVarint(playerResponse, cursor);
                position = cursor[0];
                int fieldNumber = (int) (tag >>> 3);
                int wireType = (int) (tag & 7);
                if (wireType == 0) {
                    cursor[0] = position;
                    readVarint(playerResponse, cursor);
                    position = cursor[0];
                } else if (wireType == 1) {
                    position += 8;
                } else if (wireType == 2) {
                    cursor[0] = position;
                    int length = (int) readVarint(playerResponse, cursor);
                    position = cursor[0];
                    if (length < 0 || position + length > playerResponse.length) return false;
                    if (fieldNumber == 4 && length > 0) return true;
                    position += length;
                } else if (wireType == 5) {
                    position += 4;
                } else {
                    return false;
                }
                if (position > playerResponse.length) return false;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static long readVarint(byte[] data, int[] cursor) {
        long result = 0;
        int shift = 0;
        int position = cursor[0];
        while (position < data.length) {
            int value = data[position++] & 0xff;
            result |= (long) (value & 0x7f) << shift;
            if ((value & 0x80) == 0) {
                cursor[0] = position;
                return result;
            }
            shift += 7;
            if (shift > 63) break;
        }
        throw new IllegalArgumentException("Invalid varint");
    }

    private static byte[] fetchPlayerClient(String videoId,
                                            Map<String, String> headers,
                                            String clientKind,
                                            int clientId,
                                            String clientVersion,
                                            String deviceMake,
                                            String deviceModel,
                                            String osName,
                                            String osVersion,
                                            String androidSdkVersion,
                                            String userAgent,
                                            boolean includeAuth) {
        return fetchPlayerClientPath(videoId, headers, clientKind, clientId,
                clientVersion, deviceMake, deviceModel, osName, osVersion,
                androidSdkVersion, userAgent, includeAuth, PLAYER_PATH);
    }

    private static byte[] fetchPlayerClientPath(String videoId,
                                            Map<String, String> headers,
                                            String clientKind,
                                            int clientId,
                                            String clientVersion,
                                            String deviceMake,
                                            String deviceModel,
                                            String osName,
                                            String osVersion,
                                            String androidSdkVersion,
                                            String userAgent,
                                            boolean includeAuth,
                                            String path) {
        try {
            Locale locale = Locale.getDefault();
            String language = locale.getLanguage();
            if (language == null || language.isEmpty()) language = "en";
            String country = locale.getCountry();
            if (country == null || country.isEmpty()) country = "US";

            JSONObject client = new JSONObject();
            client.put("deviceMake", deviceMake);
            client.put("deviceModel", deviceModel);
            client.put("clientName", clientKind.equals("vr") ? "ANDROID_VR"
                    : clientKind.equals("ios") ? "IOS"
                    : clientKind.equals("ios_producer") ? "IOS_PRODUCER"
                    : clientKind.equals("android_studio") ? "ANDROID_STUDIO"
                    : clientKind.equals("visionos") ? "VISIONOS" : "TVHTML5");
            client.put("clientVersion", clientVersion);
            client.put("osName", osName);
            client.put("osVersion", osVersion);
            if (userAgent != null && !userAgent.isEmpty()) {
                client.put("userAgent", userAgent);
            }
            if (androidSdkVersion != null) {
                client.put("androidSdkVersion", androidSdkVersion);
            }
            String visitorData = headerValue(headers, "X-Goog-Visitor-Id");
            if (visitorData != null && !visitorData.isEmpty()) {
                client.put("visitorData", visitorData);
            }
            client.put("hl", language);
            client.put("gl", country);
            JSONObject context = new JSONObject();
            context.put("client", client);
            JSONObject body = new JSONObject();
            body.put("context", context);
            body.put("contentCheckOk", true);
            body.put("racyCheckOk", true);
            body.put("videoId", videoId);
            byte[] requestBody = body.toString().getBytes(StandardCharsets.UTF_8);

            List<InetAddress> addresses = orderedAddresses();
            int attempts = Math.min(addresses.size(), 4);
            for (int attempt = 0; attempt < attempts; attempt++) {
                InetAddress address = addresses.get(attempt);
                try {
                    byte[] result = fetchOverIpv4(
                            address, clientKind, clientVersion, clientId, path,
                            userAgent, headers, videoId, requestBody, includeAuth);
                    if (result != null) return result;
                } catch (Throwable error) {
                    AppForgeLog.warn(TAG, "Client " + clientKind + " address "
                            + address.getHostAddress() + " " + clientVersion
                            + " failed: " + error, error);
                    diag("client " + clientKind + " " + clientVersion + " addr="
                            + address.getHostAddress() + " error=" + error);
                }
            }
            return null;
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "Client " + clientKind + " " + clientVersion
                    + " fetch failed for " + videoId, error);
            diag("client " + clientKind + " " + clientVersion + " failed: " + error);
            return null;
        }
    }

    private static List<InetAddress> orderedAddresses() throws Exception {
        // The YouTube app's Cronet prefers IPv6 on networks that have it. Ask the
        // player endpoint over IPv6 first so the returned googlevideo URLs carry
        // an "ip=" value matching the media requests, otherwise googlevideo
        // answers 403. Keep IPv4 candidates inside the attempt budget so an
        // IPv6-only failure on another network still falls back quickly.
        List<InetAddress> ipv6 = new ArrayList<>();
        List<InetAddress> ipv4 = new ArrayList<>();
        for (InetAddress address : InetAddress.getAllByName(HOST)) {
            if (address instanceof Inet6Address) ipv6.add(address);
            else if (address instanceof Inet4Address) ipv4.add(address);
        }
        List<InetAddress> ordered = new ArrayList<>();
        int max = Math.max(ipv6.size(), ipv4.size());
        for (int index = 0; index < max; index++) {
            if (index < ipv6.size() && index < 2) ordered.add(ipv6.get(index));
            if (index < ipv4.size() && index < 2) ordered.add(ipv4.get(index));
        }
        for (int index = 2; index < ipv6.size(); index++) ordered.add(ipv6.get(index));
        for (int index = 2; index < ipv4.size(); index++) ordered.add(ipv4.get(index));
        return ordered;
    }

    private static byte[] fetchOverIpv4(InetAddress address,
                                        String clientKind,
                                        String clientVersion,
                                        int clientId,
                                        String path,
                                        String userAgent,
                                        Map<String, String> headers,
                                        String videoId,
                                        byte[] requestBody,
                                        boolean includeAuth) throws Exception {
        SSLSocket socket = null;
        try {
            socket = (SSLSocket) SSLSocketFactory.getDefault().createSocket();
            socket.connect(new InetSocketAddress(address, 443), CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(HTTP_TIMEOUT_MS);
            SSLParameters sslParameters = socket.getSSLParameters();
            sslParameters.setServerNames(
                    Collections.singletonList(new SNIHostName(HOST)));
            sslParameters.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(sslParameters);
            socket.startHandshake();

            StringBuilder header = new StringBuilder();
            header.append("POST ").append(path).append(" HTTP/1.1\r\n");
            header.append("Host: ").append(HOST).append("\r\n");
            header.append("Content-Type: application/json\r\n");
            header.append("User-Agent: ").append(userAgent).append("\r\n");
            header.append("X-YouTube-Client-Name: ").append(clientId).append("\r\n");
            header.append("X-YouTube-Client-Version: ").append(clientVersion).append("\r\n");
            header.append("Accept-Encoding: gzip\r\n");
            header.append("Connection: close\r\n");
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if (!includeAuth && entry.getKey().equalsIgnoreCase("Authorization")) continue;
                // The app sends an API-format header for its own protobuf
                // requests. Forwarding it to the spoofed player request can
                // make YouTube return stream URLs that get capped at ~1 MiB
                // with HTTP 403 unless a PO token is attached.
                if (entry.getKey().equalsIgnoreCase("X-GOOG-API-FORMAT-VERSION")) continue;
                header.append(entry.getKey()).append(": ")
                        .append(entry.getValue()).append("\r\n");
            }
            header.append("Content-Length: ").append(requestBody.length).append("\r\n\r\n");

            AppForgeLog.info(TAG, "POST " + clientKind + " " + clientVersion + " for " + videoId
                    + " to " + address.getHostAddress() + " body=" + requestBody.length);
            diag("request " + clientKind + " " + clientVersion + " addr="
                    + address.getHostAddress());
            OutputStream out = socket.getOutputStream();
            out.write(header.toString().getBytes(StandardCharsets.US_ASCII));
            out.write(requestBody);
            out.flush();

            BufferedInputStream in = new BufferedInputStream(socket.getInputStream());
            String statusLine = readLine(in);
            int status = parseStatus(statusLine);
            Map<String, String> responseHeaders = new HashMap<>();
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    responseHeaders.put(
                            line.substring(0, colon).trim().toLowerCase(Locale.US),
                            line.substring(colon + 1).trim());
                }
            }
            byte[] responseBody;
            String transferEncoding = responseHeaders.get("transfer-encoding");
            if (transferEncoding != null
                    && transferEncoding.toLowerCase(Locale.US).contains("chunked")) {
                responseBody = readChunked(in);
            } else {
                String contentLength = responseHeaders.get("content-length");
                if (contentLength != null) {
                    try {
                        responseBody = readFixed(in, Integer.parseInt(contentLength.trim()));
                    } catch (NumberFormatException ignored) {
                        responseBody = readAll(in);
                    }
                } else {
                    responseBody = readAll(in);
                }
            }
            String encoding = responseHeaders.get("content-encoding");
            if (encoding != null && encoding.toLowerCase(Locale.US).contains("gzip")
                    && responseBody.length > 0) {
                responseBody = gunzip(responseBody);
            }
            AppForgeLog.proto(TAG, clientKind + " response", responseBody);
            AppForgeLog.info(TAG, clientKind + " " + clientVersion + " HTTP " + status + " for "
                    + videoId + " bytes=" + responseBody.length
                    + " contentLength=" + responseHeaders.get("content-length")
                    + " encoding=" + encoding);
            diag("http " + clientKind + " " + clientVersion + " status=" + status
                    + " bytes=" + responseBody.length);
            if (status != 200) {
                AppForgeLog.warn(TAG, clientKind + " " + clientVersion + " HTTP " + status
                        + " for " + videoId + " (" + statusLine + ")");
                return null;
            }
            try {
                LAST_PLAYER_LOCAL_ADDRESS.set(
                        socket.getLocalAddress().getHostAddress());
            } catch (Throwable ignored) {
            }
            return responseBody;
        } finally {
            if (socket != null) {
                try {
                    socket.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static int parseStatus(String statusLine) {
        if (statusLine == null) return -1;
        String[] parts = statusLine.trim().split("\\s+");
        if (parts.length < 2) return -1;
        try {
            return Integer.parseInt(parts[1]);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static String readLine(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int value;
        boolean sawAny = false;
        while ((value = in.read()) != -1) {
            sawAny = true;
            if (value == '\n') break;
            if (value != '\r') buffer.write(value);
        }
        if (!sawAny && buffer.size() == 0) return null;
        return new String(buffer.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static byte[] readFixed(InputStream in, int length) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int remaining = length;
        while (remaining > 0) {
            byte[] chunk = new byte[Math.min(8192, remaining)];
            int read = in.read(chunk);
            if (read < 0) break;
            out.write(chunk, 0, read);
            remaining -= read;
        }
        return out.toByteArray();
    }

    private static byte[] readAll(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int read;
        while ((read = in.read(chunk)) != -1) out.write(chunk, 0, read);
        return out.toByteArray();
    }

    private static byte[] readChunked(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (true) {
            String sizeLine = readLine(in);
            if (sizeLine == null) break;
            int extension = sizeLine.indexOf(';');
            if (extension >= 0) sizeLine = sizeLine.substring(0, extension);
            sizeLine = sizeLine.trim();
            if (sizeLine.isEmpty()) continue;
            int size;
            try {
                size = Integer.parseInt(sizeLine, 16);
            } catch (NumberFormatException error) {
                break;
            }
            if (size == 0) {
                String trailer;
                while ((trailer = readLine(in)) != null && !trailer.isEmpty()) {
                }
                break;
            }
            out.write(readFixed(in, size));
            readLine(in);
        }
        return out.toByteArray();
    }

    private static byte[] gunzip(byte[] compressed) throws java.io.IOException {
        GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(compressed));
        try {
            return readAll(gzip);
        } finally {
            gzip.close();
        }
    }

    private static int intFieldValue(Object object, String fieldName) {
        try {
            Class<?> current = object.getClass();
            while (current != null && current != Object.class) {
                try {
                    Field field = current.getDeclaredField(fieldName);
                    if (!Modifier.isStatic(field.getModifiers()) && field.getType() == int.class) {
                        field.setAccessible(true);
                        return field.getInt(object);
                    }
                } catch (NoSuchFieldException ignored) {
                }
                current = current.getSuperclass();
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private static void switchPostToGet(Object object) {
        try {
            Class<?> current = object.getClass();
            while (current != null && current != Object.class) {
                try {
                    Field methodField = current.getDeclaredField("d");
                    if (!Modifier.isStatic(methodField.getModifiers())
                            && methodField.getType() == int.class) {
                        methodField.setAccessible(true);
                        if (methodField.getInt(object) == 2) {
                            methodField.setInt(object, 1);
                            return;
                        }
                    }
                } catch (NoSuchFieldException ignored) {
                }
                current = current.getSuperclass();
            }
            // Fallback for obfuscated request classes where the method code
            // field is not named "d".
            current = object.getClass();
            while (current != null && current != Object.class) {
                for (Field field : current.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) continue;
                    if (field.getType() != int.class) continue;
                    field.setAccessible(true);
                    if (field.getInt(object) == 2) {
                        field.setInt(object, 1);
                    }
                }
                current = current.getSuperclass();
            }
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "switchPostToGet failed", error);
        }
    }

    private static void clearByteArrayFields(Object object) {
        try {
            Class<?> current = object.getClass();
            while (current != null && current != Object.class) {
                for (Field field : current.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) continue;
                    if (field.getType() != byte[].class) continue;
                    try {
                        field.setAccessible(true);
                        if (field.get(object) != null) {
                            field.set(object, null);
                        }
                    } catch (Throwable ignored) {
                    }
                }
                current = current.getSuperclass();
            }
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "clearByteArrayFields failed", error);
        }
    }

    private static Object parseResponse(Class<?> responseClass, byte[] bytes) throws Exception {
        for (Class<?> current = responseClass;
             current != null && current != Object.class;
             current = current.getSuperclass()) {
            for (Method method : current.getDeclaredMethods()) {
                if (!Modifier.isStatic(method.getModifiers())
                        || !method.getName().equals("parseFrom")) {
                    continue;
                }
                Class<?>[] params = method.getParameterTypes();
                Object result = null;
                if (params.length == 1 && params[0] == byte[].class) {
                    method.setAccessible(true);
                    result = method.invoke(null, (Object) bytes);
                } else if (params.length == 2
                        && params[1] == byte[].class
                        && params[0].isAssignableFrom(responseClass)) {
                    Object proto = findDefaultInstance(responseClass);
                    if (proto == null || !params[0].isInstance(proto)) continue;
                    method.setAccessible(true);
                    result = method.invoke(null, proto, bytes);
                }
                if (result != null && responseClass.isInstance(result)) {
                    diag("parsed response via " + method.getDeclaringClass().getName()
                            + "." + method.getName() + " params=" + params.length);
                    return result;
                }
            }
        }
        return null;
    }

    private static Object findDefaultInstance(Class<?> responseClass) {
        try {
            Field named = null;
            try {
                named = responseClass.getDeclaredField("a");
            } catch (Throwable ignored) {
            }
            if (named != null && Modifier.isStatic(named.getModifiers())
                    && responseClass.isAssignableFrom(named.getType())) {
                named.setAccessible(true);
                Object value = named.get(null);
                if (value != null) return value;
            }
            for (Field field : responseClass.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())
                        && responseClass.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    Object value = field.get(null);
                    if (value != null) return value;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void applyVideoFormatFilters(Object streamingData) {
        try {
            boolean forceAvc = dev.appforge.settings.AppForgeVideo.forceAvcEnabled();
            boolean disableHdr = dev.appforge.settings.AppForgeVideo.disableHdrEnabled();
            boolean blockAv1 = dev.appforge.settings.AppForgeSettings
                    .MISC_CLIENT_ANDROID_VR.equals(preferredClientType())
                    && !dev.appforge.settings.AppForgeMisc.allowAndroidVrAv1();
            boolean wifi = isWifiNetwork();
            int maxHeight = dev.appforge.settings.AppForgeVideo.targetQualityHeight(wifi);
            if (!forceAvc && !disableHdr && !blockAv1 && maxHeight <= 0) return;
            int removed = 0;
            int kept = 0;
            Class<?> current = streamingData.getClass();
            while (current != null && current != Object.class) {
                for (Field field : current.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) continue;
                    if (!List.class.isAssignableFrom(field.getType())) continue;
                    field.setAccessible(true);
                    Object value = field.get(streamingData);
                    if (!(value instanceof List)) continue;
                    List<?> list = (List<?>) value;
                    if (list.isEmpty()) continue;
                    java.util.ArrayList<Object> filtered = new java.util.ArrayList<Object>();
                    boolean formatList = false;
                    for (Object item : list) {
                        String mime = formatMime(item);
                        if (mime != null) formatList = true;
                        if (mime == null || shouldKeepVideoFormat(
                                item, mime, forceAvc, disableHdr, blockAv1, maxHeight)) {
                            filtered.add(item);
                            if (mime != null) kept++;
                        } else {
                            removed++;
                        }
                    }
                    if (formatList && filtered.size() < list.size()) {
                        if (!replaceFormatList(field, streamingData, list, filtered)) {
                            filtered = new java.util.ArrayList<Object>(list);
                        }
                    }
                }
                current = current.getSuperclass();
            }
            if (removed > 0) {
                AppForgeLog.info(TAG, "Filtered video formats removed=" + removed
                        + " kept=" + kept
                        + " forceAvc=" + forceAvc
                        + " disableHdr=" + disableHdr
                        + " blockAv1=" + blockAv1
                        + " maxHeight=" + maxHeight
                        + " wifi=" + wifi);
            }
        } catch (Throwable error) {
            AppForgeLog.warn(TAG, "applyVideoFormatFilters failed", error);
        }
    }

    private static boolean replaceFormatList(
            Field field, Object holder, List<?> oldList, List<Object> newList) {
        try {
            field.set(holder, newList);
            return true;
        } catch (Throwable ignored) {
        }
        try {
            Iterator<?> iterator = oldList.iterator();
            while (iterator.hasNext()) {
                iterator.next();
                iterator.remove();
            }
            @SuppressWarnings("unchecked")
            List<Object> writable = (List<Object>) oldList;
            writable.addAll(newList);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String formatMime(Object format) {
        if (format == null) return null;
        try {
            Class<?> current = format.getClass();
            while (current != null && current != Object.class) {
                for (Field field : current.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) continue;
                    if (field.getType() != String.class) continue;
                    field.setAccessible(true);
                    Object value = field.get(format);
                    if (!(value instanceof String)) continue;
                    String text = ((String) value).trim().toLowerCase(Locale.ROOT);
                    if (text.startsWith("video/") || text.startsWith("audio/")) {
                        return text;
                    }
                }
                current = current.getSuperclass();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean shouldKeepVideoFormat(Object format, String mime,
                                                 boolean forceAvc, boolean disableHdr,
                                                 boolean blockAv1, int maxHeight) {
        try {
            if (!mime.startsWith("video/")) return true;
            String all = formatStrings(format);
            if (blockAv1 && all.contains("av01")) return false;
            if (forceAvc && !all.contains("avc1") && !all.contains("avc3")) {
                return false;
            }
            if (disableHdr && (all.contains("vp9.2") || all.contains("hdr")
                    || all.contains("bt2020"))) {
                return false;
            }
            if (maxHeight > 0) {
                int height = parseQualityHeight(all);
                if (height > maxHeight) return false;
            }
            return true;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static String formatStrings(Object format) {
        StringBuilder builder = new StringBuilder();
        try {
            Class<?> current = format.getClass();
            while (current != null && current != Object.class) {
                for (Field field : current.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) continue;
                    if (field.getType() != String.class) continue;
                    field.setAccessible(true);
                    Object value = field.get(format);
                    if (value instanceof String) {
                        builder.append(' ').append(((String) value).toLowerCase(Locale.ROOT));
                    }
                }
                current = current.getSuperclass();
            }
        } catch (Throwable ignored) {
        }
        return builder.toString();
    }

    private static int parseQualityHeight(String values) {
        if (values == null) return 0;
        int best = 0;
        for (int i = 0; i + 2 < values.length(); i++) {
            char first = values.charAt(i);
            if (first < '1' || first > '9') continue;
            if (i > 0 && Character.isDigit(values.charAt(i - 1))) continue;
            int j = i;
            int number = 0;
            while (j < values.length() && Character.isDigit(values.charAt(j))) {
                number = number * 10 + (values.charAt(j) - '0');
                j++;
            }
            if (j < values.length() && values.charAt(j) == 'p'
                    && number >= 144 && number <= 4320 && number > best) {
                best = number;
            }
        }
        return best;
    }

    private static boolean isWifiNetwork() {
        try {
            android.content.Context context =
                    dev.appforge.settings.AppForgeSettings.getAppContext();
            if (context == null) return false;
            android.net.ConnectivityManager manager =
                    (android.net.ConnectivityManager) context.getSystemService(
                            android.content.Context.CONNECTIVITY_SERVICE);
            if (manager == null) return false;
            android.net.NetworkInfo info = manager.getActiveNetworkInfo();
            return info != null && info.getType() == android.net.ConnectivityManager.TYPE_WIFI;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Field findStreamingDataField(Class<?> cls) {
        Class<?> current = cls;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                if (field.getType().getName().endsWith(STREAMING_DATA_SUFFIX)) {
                    return field;
                }
            }
            current = current.getSuperclass();
        }
        return null;
    }

    private static String findVideoId(Object object) {
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        LinkedHashSet<String> candidates = new LinkedHashSet<>();
        collectVideoIds(object, 0, seen, candidates);
        String fallback = null;
        for (String candidate : candidates) {
            if (CACHE.containsKey(candidate)) return candidate;
            if (latestVideoId != null && latestVideoId.equals(candidate)) {
                fallback = candidate;
            }
        }
        if (fallback != null) return fallback;
        return candidates.size() == 1 ? candidates.iterator().next() : null;
    }

    private static void collectVideoIds(Object object, int depth, Set<Object> seen,
                                        Set<String> candidates) {
        if (object == null || depth > 2 || !seen.add(object)) return;
        Class<?> cls = object.getClass();
        if (cls.isPrimitive() || cls.isArray()) return;
        String className = cls.getName();
        if (className.startsWith("java.") || className.startsWith("android.")
                || className.startsWith("androidx.")) {
            return;
        }
        Class<?> current = cls;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                try {
                    field.setAccessible(true);
                    Object value = field.get(object);
                    if (value instanceof String) {
                        String text = (String) value;
                        if (CACHE.containsKey(text) || VIDEO_ID_PATTERN.matcher(text).matches()) {
                            candidates.add(text);
                        }
                    } else if (value != null && depth < 2 && shouldDescend(value)) {
                        collectVideoIds(value, depth + 1, seen, candidates);
                    }
                } catch (Throwable ignored) {
                }
            }
            current = current.getSuperclass();
        }
    }

    private static boolean shouldDescend(Object value) {
        if (value instanceof Number || value instanceof Boolean || value instanceof Character
                || value instanceof CharSequence || value instanceof Enum
                || value instanceof Map || value instanceof java.util.Collection
                || value.getClass().isArray()) {
            return false;
        }
        String name = value.getClass().getName();
        return !name.startsWith("java.") && !name.startsWith("android.")
                && !name.startsWith("androidx.");
    }
}

