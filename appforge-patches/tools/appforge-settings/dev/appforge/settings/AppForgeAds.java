package dev.appforge.settings;

import android.app.Activity;
import android.app.Dialog;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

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
 * filtering Elements components, spoofing the client OS name for Shorts ads
 * and handling player popup/store-banner/offer hooks is inspired by ReVanced's
 * Hide ads patch (see README Credits).
 */
public final class AppForgeAds {
    private static final String TAG = "AppForgeAds";
    private static final AtomicInteger FILTER_LOGS = new AtomicInteger();
    private static final ThreadLocal<byte[]> PROTO_BUFFER = new ThreadLocal<byte[]>();
    private static final ThreadLocal<Boolean> FULLSCREEN_AD = new ThreadLocal<Boolean>();

    private static final String[] GENERAL_AD_IDENTIFIERS = new String[] {
            "carousel_ad"
    };

    private static final String[] GENERAL_AD_PATHS = new String[] {
            "watch_metadata_app_promo",
            "shopping_timely_shelf.",
            "_ad_with",
            "_buttoned_layout",
            "ads_video_with_context",
            "banner_text_icon",
            "brand_video_shelf",
            "brand_video_singleton",
            "carousel_footered_layout",
            "carousel_headered_layout",
            "compact_landscape_image_layout",
            "composite_concurrent_carousel_layout",
            "full_width_portrait_image_layout",
            "full_width_square_image_carousel_layout",
            "full_width_square_image_layout",
            "hero_promo_image",
            "image_button_group_layout",
            "landscape_image_carousel_layout",
            "landscape_image_wide_button_layout",
            "primetime_promo",
            "product_details",
            "square_image_layout",
            "text_image_button_layout",
            "text_image_no_button_layout",
            "video_display_button_group_layout",
            "video_display_carousel_button_group_layout",
            "video_display_carousel_buttoned_short_dr_layout",
            "video_display_full_buttoned_short_dr_layout",
            "video_display_full_layout"
    };

    // Components that have broad-looking paths but are normal UI and must stay.
    private static final String[] GENERAL_AD_EXCEPTIONS = new String[] {
            "|comment.",
            "library_recent_shelf",
            "home_video_with_context",
            "related_video_with_context",
            "comment_thread"
    };

    private static final String[] CREATOR_SHELF_PATHS = new String[] {
            "horizontal_shelf_inline.e",
            "horizontal_tile_shelf.e",
            "horizontal_video_shelf.e",
            "horizontal_shelf.e"
    };

    private static final String[] MERCHANDISE_PATTERNS = new String[] {
            "product_carousel",
            "shopping_carousel.e"
    };

    private static final String[] SELF_SPONSOR_PATTERNS = new String[] {
            "cta_shelf_card"
    };

    private static final String[] SHOPPING_LINK_PATTERNS = new String[] {
            "shopping_description_shelf.e"
    };

    private static final String[] VIEW_PRODUCTS_PATTERNS = new String[] {
            "products_in_video",
            "product_in_video",
            "shopping_overlay",
            "product_item",
            "product_sticker",
            "shopping_product",
            "product_overlay",
            "product_tag",
            "shopping_tag",
            "product_shelf",
            "shopping_shelf",
            "product_banner",
            "shopping_banner"
    };
    private static final Pattern PRODUCTS_IN_VIDEO_LABEL = Pattern.compile(
            "^\\s*(?:\\d+\\s+)?products?\\s+in\\s+this\\s+video\\b[\\s.!]*$",
            Pattern.CASE_INSENSITIVE);

    private static final String[] PREMIUM_PROMOTION_PATTERNS = new String[] {
            "statement_banner"
    };

    private static final String[] PREMIUM_PROMOTION_BUFFER = new String[] {
            "img/promos/growth/",
            "SPunlimited"
    };

    private static final String[] PAID_PROMOTION_PATTERNS = new String[] {
            "paid_content_overlay",
            "reel_player_disclosure",
            "shorts_disclosure"
    };

    private AppForgeAds() {
    }

    /** Called before the Elements parser reads a component buffer. */
    public static void setProtoBuffer(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return;
        try {
            PROTO_BUFFER.set(bytes);
        } catch (Throwable ignored) {
        }
    }

    /** Called before the Litho/Elements parser reads an element buffer. */
    public static void setProtoBuffer(ByteBuffer buffer) {
        if (buffer == null) return;
        try {
            if (buffer.hasArray()) {
                int offset = buffer.arrayOffset() + buffer.position();
                int length = buffer.remaining();
                byte[] array = buffer.array();
                if (length <= 0 || (offset == 0 && length == array.length)) {
                    PROTO_BUFFER.set(array);
                } else {
                    byte[] copy = new byte[length];
                    System.arraycopy(array, offset, copy, 0, length);
                    PROTO_BUFFER.set(copy);
                }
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
        return isFiltered(pathBuilder, identifier, context, null);
    }

    /**
     * Injection point for the Elements component converter with the current
     * element's raw proto bytes, used for buffer-based filters.
     */
    public static boolean isFiltered(
            StringBuilder pathBuilder,
            String identifier,
            Object context,
            byte[] elementBuffer
    ) {
        try {
            String path = pathBuilder == null ? "" : pathBuilder.toString();
            String id = identifier == null ? "" : identifier;
            if (path.isEmpty() && id.isEmpty()) return false;
            byte[] buffer = elementBuffer != null ? elementBuffer : PROTO_BUFFER.get();

            if (AppForgeGeneral.isCustomFiltered(id, path)) {
                return true;
            }

            if (AppForgeSettings.isEnabled(AppForgeSettings.KEY_HIDE_ADS_PROMOTION, true)
                    && matches(id, path, PAID_PROMOTION_PATTERNS)) {
                logFilter("paid-promotion", id, path);
                return true;
            }

            if (AppForgeSettings.isEnabled(AppForgeSettings.KEY_HIDE_ADS_FEED, true)
                    && matches(id, path, GENERAL_AD_IDENTIFIERS, GENERAL_AD_PATHS)
                    && !containsAny(path, GENERAL_AD_EXCEPTIONS)) {
                logFilter("general-ad", id, path);
                return true;
            }

            if (AppForgeSettings.isEnabled(AppForgeSettings.KEY_HIDE_ADS_CREATOR_STORE_SHELF, true)
                    && containsAny(path, CREATOR_SHELF_PATHS)) {
                if (containsAscii(buffer, "shopping_item_card_list")) {
                    logFilter("creator-store-shelf", id, path);
                    return true;
                }
            }

            if (AppForgeSettings.isEnabled(AppForgeSettings.KEY_HIDE_ADS_MERCHANDISE_BANNERS, true)
                    && matches(id, path, MERCHANDISE_PATTERNS)) {
                logFilter("merchandise-banners", id, path);
                return true;
            }

            if (AppForgeSettings.isEnabled(AppForgeSettings.KEY_HIDE_ADS_SELF_SPONSOR_CARDS, true)
                    && matches(id, path, SELF_SPONSOR_PATTERNS)) {
                logFilter("self-sponsored", id, path);
                return true;
            }

            if (AppForgeSettings.isEnabled(AppForgeSettings.KEY_HIDE_ADS_SHOPPING_LINKS, true)
                    && matches(id, path, SHOPPING_LINK_PATTERNS)) {
                logFilter("shopping-links", id, path);
                return true;
            }

            if (AppForgeSettings.isEnabled(AppForgeSettings.KEY_HIDE_ADS_VIEW_PRODUCTS_BANNER, true)
                    && (matches(id, path, VIEW_PRODUCTS_PATTERNS)
                    || containsAscii(buffer, "roducts in this video")
                    || containsAscii(buffer, "roduct in this video"))) {
                logFilter("view-products", id, path);
                return true;
            }

            if (AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_HIDE_ADS_YOUTUBE_PREMIUM_PROMOTIONS, true)
                    && matches(id, path, PREMIUM_PROMOTION_PATTERNS)) {
                if (containsAnyAscii(buffer, PREMIUM_PROMOTION_BUFFER)) {
                    logFilter("premium-promotion", id, path);
                    return true;
                }
            }

            if (AppForgeShorts.isFiltered(id, path, buffer)) {
                return true;
            }

            if (AppForgePlayer.isFiltered(id, path, buffer)) {
                return true;
            }

            if (AppForgeFeed.isFiltered(id, path, buffer)) {
                return true;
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

    /**
     * Runtime fallback for product overlays on feed cards that are not caught
     * by the Elements filter (for example server-driven "N products in this
     * video" labels). Hides the nearest clickable/small overlay container when
     * Hide view products banner is enabled.
     */
    public static void applyRuntimeUi(Activity activity, View root) {
        if (root == null) return;
        try {
            if (!AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_HIDE_ADS_VIEW_PRODUCTS_BANNER, true)) {
                return;
            }
            hideProductsInVideoViews(root);
        } catch (Throwable ignored) {
        }
    }

    private static void hideProductsInVideoViews(View view) {
        if (view == null) return;
        if (view instanceof TextView) {
            CharSequence value = ((TextView) view).getText();
            if (value != null
                    && PRODUCTS_IN_VIDEO_LABEL.matcher(value.toString().trim()).matches()) {
                View target = productOverlayContainer(view);
                if (target != null && target.getVisibility() != View.GONE) {
                    hideView(target);
                    AppForgeLog.info(TAG, "Hid products-in-video overlay view");
                }
                return;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                hideProductsInVideoViews(group.getChildAt(i));
            }
        }
    }

    private static View productOverlayContainer(View label) {
        View current = label;
        View smallParent = null;
        for (int depth = 0; depth < 4; depth++) {
            if (!(current.getParent() instanceof View)) break;
            View parent = (View) current.getParent();
            if (parent.isClickable()) return parent;
            if (smallParent == null && parent.getHeight() > 0
                    && parent.getHeight() <= Math.max(120,
                    (int) (96 * parent.getResources().getDisplayMetrics().density))) {
                smallParent = parent;
            }
            current = parent;
        }
        return smallParent != null ? smallParent : label;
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
            AppForgeLog.info(TAG, "Fullscreen ad dialog detected");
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
            AppForgeLog.info(TAG, "Dismissed fullscreen ad dialog");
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
            AppForgeLog.info(TAG, "Hid fullscreen ad container");
        } catch (Throwable ignored) {
        }
    }

    /** Injection point for the ad attribution view in general ad layouts. */
    public static void hideAdAttributionView(View view) {
        if (view == null) return;
        try {
            if (!AppForgeSettings.isEnabled(AppForgeSettings.KEY_HIDE_ADS_FEED, true)) {
                return;
            }
            hideView(view);
            AppForgeLog.info(TAG, "Hid ad attribution view");
        } catch (Throwable ignored) {
        }
    }

    /**
     * Injection point replacing end-screen List.add(Object). Drops shopping
     * store banner items before the end screen adapter sees them.
     */
    @SuppressWarnings("unchecked")
    public static void hideEndScreenStoreBanner(Object list, Object item) {
        try {
            if (item != null
                    && AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_HIDE_ADS_END_SCREEN_STORE_BANNER, true)
                    && item.toString().contains("gstatic.com/shopping")) {
                AppForgeLog.info(TAG, "Hid end screen store banner");
                return;
            }
            if (list instanceof java.util.List) {
                ((java.util.List) list).add(item);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Injection point for player popup/engagement ad panels. */
    public static boolean isPlayerPopupAd(String panelId) {
        if (panelId == null) return false;
        try {
            if (!AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_HIDE_ADS_PLAYER_POPUP_ADS, true)) {
                return false;
            }
            String lower = panelId.toLowerCase(Locale.ROOT);
            boolean hide = lower.contains("paproduct") || lower.contains("jumpahead");
            if (hide) {
                AppForgeLog.info(TAG, "Blocked player popup ad panel=" + preview(panelId));
            }
            return hide;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Injection point for the CompactYpcOfferModuleView measure hook. */
    public static boolean isYouTubePremiumPromotionHidden() {
        try {
            return AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_HIDE_ADS_YOUTUBE_PREMIUM_PROMOTIONS, true);
        } catch (Throwable ignored) {
            return false;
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

    private static boolean matches(String id, String path, String[] patterns) {
        return containsAny(id, patterns) || containsAny(path, patterns);
    }

    private static boolean matches(
            String id,
            String path,
            String[] identifiers,
            String[] paths
    ) {
        return containsAny(id, identifiers) || containsAny(path, paths);
    }

    private static boolean containsAny(String value, String[] patterns) {
        if (value == null || value.isEmpty()) return false;
        for (String pattern : patterns) {
            if (value.indexOf(pattern) >= 0) return true;
        }
        return false;
    }

    private static boolean containsAnyAscii(byte[] bytes, String[] needles) {
        for (String needle : needles) {
            if (containsAscii(bytes, needle)) return true;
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
            AppForgeLog.info(TAG, "Filtered " + kind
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
