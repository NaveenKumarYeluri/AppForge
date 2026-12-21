package dev.appforge.settings;

import android.app.Dialog;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runtime ad-blocking helpers injected into the clone.
 *
 * The general ad filter and the Shorts paid-promotion hooks operate on
 * YouTube's Elements/Litho component pipeline. The patch finds the component
 * converter and the proto buffer setter by bytecode shape; this helper only
 * inspects the component identifier/path/bytes and asks the converter to
 * return an empty component when a match is found.
 *
 * Implementation is independent AppForge code. The overall approach of
 * filtering Elements components and spoofing the client OS name for Shorts
 * ads is inspired by ReVanced's Hide ads patch (see README Credits).
 */
public final class AppForgeAds {
    private static final String TAG = "AppForgeAds";
    private static final AtomicInteger FILTER_LOGS = new AtomicInteger();
    private static final ThreadLocal<byte[]> PROTO_BUFFER = new ThreadLocal<byte[]>();
    private static final ThreadLocal<Boolean> FULLSCREEN_AD = new ThreadLocal<Boolean>();
    private static final byte[] EMPTY_BYTES = new byte[0];

    // General feed/search ads and promotional components, keyed by component
    // identifier. Patterns are matched as substrings, matching the component
    // path format used by YouTube.
    private static final String[] AD_IDENTIFIERS = new String[] {
            "alert_banner_promo.",
            "brand_video",
            "carousel_",
            "inline_injection_entrypoint_layout",
            "video_display_",
            "_button_group_layout",
            "_button_layout",
            "_buttoned_layout",
            "_image_layout",
            "product_carousel",
            "shopping_carousel",
            "statement_banner",
            "cta_shelf_card",
            "shopping_description_shelf",
            "product_item",
            "products_in_video",
            "shopping_overlay",
            "web_link_panel",
            "web_result_panel"
    };

    private static final String[] AD_PATHS = new String[] {
            "carousel_ad",
            "carousel_headered_layout",
            "hero_promo_image",
            "legal_disclosure",
            "lumiere_promo_carousel",
            "primetime_promo",
            "product_details",
            "text_image_button_layout",
            "video_display_carousel_button",
            "watch_metadata_app_promo"
    };

    private static final String[] PAID_PROMOTION_IDENTIFIERS = new String[] {
            "paid_content_overlay",
            "reel_player_disclosure",
            "shorts_disclosure"
    };

    private AppForgeAds() {
    }

    /** Called before the Litho/Elements parser reads a component buffer. */
    public static void setProtoBuffer(ByteBuffer buffer) {
        if (buffer == null) return;
        try {
            if (buffer.hasArray()) {
                PROTO_BUFFER.set(buffer.array());
            } else {
                ByteBuffer copyBuffer = buffer.duplicate();
                byte[] copy = new byte[copyBuffer.remaining()];
                copyBuffer.get(copy);
                PROTO_BUFFER.set(copy);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Injection point for the Elements component converter. Returns true when
     * the component should be replaced with an empty component.
     */
    public static boolean isFiltered(StringBuilder pathBuilder, String identifier, Object context) {
        try {
            String path = pathBuilder == null ? "" : pathBuilder.toString();
            String id = identifier == null ? "" : identifier;
            if (path.isEmpty() && id.isEmpty()) return false;

            boolean promoEnabled = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_HIDE_ADS_PROMOTION, true);
            if (promoEnabled
                    && (containsAny(id, PAID_PROMOTION_IDENTIFIERS)
                    || containsAny(path, PAID_PROMOTION_IDENTIFIERS))) {
                logFilter("paid-promotion", id, path);
                return true;
            }

            if (!AppForgeSettings.isEnabled(AppForgeSettings.KEY_HIDE_ADS_FEED, true)) {
                return false;
            }
            if (containsAny(id, AD_IDENTIFIERS) || containsAny(path, AD_PATHS)) {
                logFilter("general-ad", id, path);
                return true;
            }
            if (path.indexOf("horizontal_shelf.") >= 0) {
                byte[] buffer = PROTO_BUFFER.get();
                if (buffer != null && containsAscii(buffer, "shopping_item_card_list.")) {
                    logFilter("creator-store-shelf", id, path);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * Injection point for the client OS-name selection. Spoofing Android
     * Automotive disables ads in Shorts responses. The guide endpoint is
     * restored separately so navigation buttons remain normal.
     */
    public static boolean shortsAdsEnabled(boolean original) {
        return original || AppForgeSettings.isEnabled(
                AppForgeSettings.KEY_HIDE_ADS_SHORTS, true);
    }

    /**
     * Injection point for the /guide request body. Our client info builder
     * carries "Android Automotive" while Shorts ads are spoofed; replace that
     * field with the normal Android OS name only for guide requests.
     */
    public static void fixGuideClientInfo(Object builder) {
        if (builder == null) return;
        try {
            Object instance = builder;
            Field instanceField = findField(builder.getClass(), "instance");
            if (instanceField != null) {
                instanceField.setAccessible(true);
                Object value = instanceField.get(builder);
                if (value != null) instance = value;
            }
            if (replaceSpoofedOsName(instance)) return;

            // The request builder wraps an InnertubeContext/ClientInfo nested
            // message. Locate that ClientInfo field and restore its OS name.
            for (Field field : allFields(instance.getClass())) {
                if ((field.getModifiers() & java.lang.reflect.Modifier.STATIC) != 0) continue;
                if (!field.getType().getName().contains("InnertubeContext$ClientInfo")) continue;
                field.setAccessible(true);
                Object clientInfo = field.get(instance);
                if (replaceSpoofedOsName(clientInfo)) return;
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean replaceSpoofedOsName(Object clientInfo) {
        if (clientInfo == null) return false;
        if (!clientInfo.getClass().getName().contains("InnertubeContext$ClientInfo")) {
            return false;
        }
        try {
            for (Field field : allFields(clientInfo.getClass())) {
                if ((field.getModifiers() & java.lang.reflect.Modifier.STATIC) != 0) continue;
                if (field.getType() != String.class) continue;
                field.setAccessible(true);
                Object value = field.get(clientInfo);
                if ("Android Automotive".equals(value)
                        || "Android Wear".equals(value)
                        || "ChromeOS".equals(value)) {
                    field.set(clientInfo, "Android");
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** Injection point at the start of the Elements show-dialog command. */
    public static void checkFullscreenDialog(byte[] bytes) {
        boolean isAd = false;
        try {
            isAd = AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_HIDE_ADS_OVERLAY, true)
                    && containsAscii(bytes, "_interstitial");
        } catch (Throwable ignored) {
        }
        FULLSCREEN_AD.set(Boolean.valueOf(isAd));
        if (isAd) {
            Log.i(TAG, "Fullscreen ad dialog detected");
        }
    }

    /** Injection point before the custom dialog is stored/shown. */
    public static void dismissFullscreenDialog(Object dialogObject) {
        Boolean flagged = FULLSCREEN_AD.get();
        FULLSCREEN_AD.remove();
        if (flagged == null || !flagged.booleanValue()) return;
        if (!(dialogObject instanceof Dialog)) return;
        Dialog dialog = (Dialog) dialogObject;
        try {
            Window window = dialog.getWindow();
            if (window != null) {
                WindowManager.LayoutParams params = window.getAttributes();
                params.height = 0;
                params.width = 0;
                window.setAttributes(params);
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_UNSPECIFIED);
            }
            dialog.dismiss();
            Log.i(TAG, "Dismissed fullscreen ad dialog");
        } catch (Throwable ignored) {
        }
    }

    /** Injection point for the legacy interstitials container view. */
    public static void hideFullscreenAdView(View view) {
        if (view == null) return;
        try {
            if (!AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_HIDE_ADS_OVERLAY, true)) {
                return;
            }
            hideView(view);
            Log.i(TAG, "Hid fullscreen ad container");
        } catch (Throwable ignored) {
        }
    }

    /** Injection point for the Shorts paid-promotion label. */
    public static void hidePaidPromotionLabel(TextView view) {
        if (view == null) return;
        try {
            if (!AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_HIDE_ADS_PROMOTION, true)) {
                return;
            }
            view.setVisibility(View.GONE);
        } catch (Throwable ignored) {
        }
    }

    private static void hideView(View view) {
        view.setVisibility(View.GONE);
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params != null) {
            params.width = 0;
            params.height = 0;
            view.setLayoutParams(params);
        }
    }

    private static Field findField(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static Field[] allFields(Class<?> type) {
        java.util.List<Field> fields = new java.util.ArrayList<Field>();
        Class<?> current = type;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) fields.add(field);
            current = current.getSuperclass();
        }
        return fields.toArray(new Field[0]);
    }

    private static boolean containsAny(String value, String[] patterns) {
        if (value == null || value.isEmpty()) return false;
        for (String pattern : patterns) {
            if (value.indexOf(pattern) >= 0) return true;
        }
        return false;
    }

    private static boolean containsAscii(byte[] bytes, String needle) {
        if (bytes == null || bytes.length == 0 || needle == null || needle.isEmpty()) {
            return false;
        }
        byte[] pattern = needle.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        int max = bytes.length - pattern.length;
        if (max < 0) return false;
        outer:
        for (int i = 0; i <= max; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (bytes[i + j] != pattern[j]) continue outer;
            }
            return true;
        }
        return false;
    }

    private static void logFilter(String kind, String identifier, String path) {
        int index = FILTER_LOGS.incrementAndGet();
        if (index > 60) return;
        try {
            Log.i(TAG, "Filtered " + kind
                    + " id=" + preview(identifier)
                    + " path=" + preview(path));
        } catch (Throwable ignored) {
        }
    }

    private static String preview(String value) {
        if (value == null) return "";
        return value.length() > 110 ? value.substring(0, 110) + "..." : value;
    }
}
