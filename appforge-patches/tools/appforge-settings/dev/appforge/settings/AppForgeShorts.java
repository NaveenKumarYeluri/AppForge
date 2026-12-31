package dev.appforge.settings;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runtime Shorts helpers injected into the clone.
 *
 * The component filters use YouTube's Elements/Litho pipeline through
 * {@link AppForgeAds#isFiltered(StringBuilder, String, Object)}. Autoplay loop
 * behavior, background playback, Pivoting navigation state and opening Shorts
 * in the regular player are hooked independently by ShortsPatch.
 *
 * Implementation is independent AppForge code. The overall approach of
 * filtering Elements components and overriding Shorts player/loop behaviour is
 * inspired by ReVanced's Shorts patches (see README Credits).
 */
public final class AppForgeShorts {
    private static final String TAG = "AppForgeShorts";
    private static final AtomicInteger FILTER_LOGS = new AtomicInteger();

    private static final String[] SHORTS_PLAYER_PATHS = new String[] {
            "reel_channel_bar.e",
            "reel_metapanel.e",
            "reel_player_overlay.e"
    };

    private static final String[] LIKE_PATTERNS = new String[] {
            "reel_like_button.e",
            "reel_like_toggled_button.e",
            "shorts_like_button.e"
    };

    private static final String[] DISLIKE_PATTERNS = new String[] {
            "reel_dislike_button.e",
            "reel_dislike_toggled_button.e",
            "shorts_dislike_button.e"
    };

    private static final String[] COMMENT_PATTERNS = new String[] {
            "reel_comment_button",
            "youtube_shorts_comment_outline"
    };

    private static final String[] SHARE_PATTERNS = new String[] {
            "reel_share_button",
            "youtube_shorts_share_outline"
    };

    private static final String[] REMIX_PATTERNS = new String[] {
            "reel_remix_button",
            "youtube_shorts_remix_outline"
    };

    private static final String[] SAVE_SOUND_PATTERNS = new String[] {
            "yt_outline_list_add_",
            "yt_outline_experimental_list_add_",
            "yt_outline_bookmark_"
    };

    private static final String[] USE_SOUND_PATTERNS = new String[] {
            "yt_outline_camera_"
    };

    private static final String[] USE_TEMPLATE_PATTERNS = new String[] {
            "yt_outline_template_add_",
            "yt_outline_experimental_template_add_"
    };

    private static final String[] UPCOMING_PATTERNS = new String[] {
            "yt_outline_bell_",
            "yt_outline_experimental_bell_"
    };

    private static final String[] EFFECT_PATTERNS = new String[] {
            "/arcade/effects/icons/"
    };

    private static final String[] GREEN_SCREEN_PATTERNS = new String[] {
            "greenscreen_temp"
    };

    private static final String[] HASHTAG_PATTERNS = new String[] {
            "yt_outline_hashtag_",
            "yt_outline_experimental_hashtag_"
    };

    private static final String[] NEW_POSTS_PATTERNS = new String[] {
            "yt_outline_box_pencil",
            "yt_outline_experimental_box_pencil"
    };

    private static final String[] SHOP_PATTERNS = new String[] {
            "yt_outline_bag_",
            "yt_outline_experimental_bag_"
    };

    private static final String[] TAGGED_PRODUCTS_PATTERNS = new String[] {
            "PAproduct_listZ"
    };

    private static final String[] SEARCH_SUGGESTION_PATTERNS = new String[] {
            "yt_outline_search_",
            "yt_outline_experimental_search_"
    };

    private static final String[] SUPER_THANKS_PATTERNS = new String[] {
            "yt_outline_dollar_sign_heart_",
            "yt_outline_experimental_dollar_sign_heart_"
    };

    private static final String[] AI_BUTTON_PATTERNS = new String[] {
            "yt_outline_info_circle",
            "yt_outline_experimental_info_circle"
    };

    private static final String[] LOCATION_PATTERNS = new String[] {
            "yt_outline_location_point_",
            "yt_outline_experimental_location_point_"
    };

    private static final String[] SHORTS_FEED_IDENTIFIERS = new String[] {
            "shorts_grid",
            "shorts_video_cell",
            "shorts_shelf",
            "shorts_lockup",
            "inline_shorts"
    };

    private static final String[] SHORTS_COMPACT_FEED_PATHS = new String[] {
            "video_lockup_with_attachment.e",
            "video_card.e",
            "compact_video.e"
    };

    private static final String[] STICKERS_PATHS = new String[] {
            "stickers_layer.e"
    };

    private static final String[] LIVE_PREVIEW_PATHS = new String[] {
            "live_preview_page_vm.e"
    };

    private static final String[] INFO_PANEL_PATHS = new String[] {
            "shorts_info_panel_overview"
    };

    private static final String[] CHANNEL_BAR_PATHS = new String[] {
            "reel_channel_bar.e"
    };

    private static final String[] VIDEO_LINK_PATHS = new String[] {
            "reel_multi_format_link"
    };

    private static final String[] VIDEO_TITLE_PATHS = new String[] {
            "shorts_video_title_item"
    };

    private static final String[] SOUND_METADATA_PATHS = new String[] {
            "reel_sound_metadata"
    };

    private static final String[] SOUND_BUTTON_PATHS = new String[] {
            "reel_pivot_button"
    };

    private static final String[] PAUSED_OVERLAY_PATHS = new String[] {
            "shorts_paused_state"
    };

    private static final String[] CHANNEL_PATHS = new String[] {
            "shorts_pivot_item"
    };

    private static final String[] JOIN_PATTERNS = new String[] {
            "sponsor_button"
    };

    private static final String[] SUBSCRIBE_PATTERNS = new String[] {
            "subscribe_button"
    };

    private static volatile WeakReference<View> pivotBarRef;
    private static volatile String currentTab = "HOME";
    private static volatile boolean searchActive;
    private static volatile Boolean pendingFullscreen;

    private AppForgeShorts() {
    }

    /** Current bottom-navigation tab key: HOME, SUBSCRIPTIONS, LIBRARY, etc. */
    public static String currentNavigationTab() {
        return currentTab;
    }

    /** Whether the SearchResultsFragment hook marked search as active. */
    public static boolean isSearchActive() {
        return searchActive;
    }

    /**
     * Called from the Elements component converter through AppForgeAds before
     * returning a component. Returns true when the component should be replaced
     * by an empty placeholder.
     */
    public static boolean isFiltered(String identifier, String path, byte[] buffer) {
        try {
            String id = identifier == null ? "" : identifier;
            String p = path == null ? "" : path;
            if (id.isEmpty() && p.isEmpty()) return false;

            if (on(AppForgeSettings.KEY_HIDE_SHORTS_NAVIGATION_BAR)
                    && startsWithAny(p, SHORTS_PLAYER_PATHS)) {
                hidePivotBarForShorts();
            }

            if (on(AppForgeSettings.KEY_HIDE_SHORTS_CHANNEL_BAR)
                    && matches(id, p, CHANNEL_BAR_PATHS)) {
                return filtered("channel-bar", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_LIKE_BUTTON)
                    && matches(id, p, LIKE_PATTERNS)) {
                return filtered("like-button", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_DISLIKE_BUTTON)
                    && matches(id, p, DISLIKE_PATTERNS)) {
                return filtered("dislike-button", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_PAUSED_OVERLAY_BUTTONS)
                    && matches(id, p, PAUSED_OVERLAY_PATHS)) {
                return filtered("paused-overlay", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_STICKERS)
                    && matches(id, p, STICKERS_PATHS)) {
                return filtered("stickers", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_LIVE_PREVIEW)
                    && matches(id, p, LIVE_PREVIEW_PATHS)) {
                return filtered("live-preview", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_INFO_PANEL)
                    && matches(id, p, INFO_PANEL_PATHS)) {
                return filtered("info-panel", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_VIDEO_LINK_LABEL)
                    && matches(id, p, VIDEO_LINK_PATHS)) {
                return filtered("video-link-label", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_VIDEO_TITLE)
                    && matches(id, p, VIDEO_TITLE_PATHS)) {
                return filtered("video-title", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_SOUND_METADATA_LABEL)
                    && matches(id, p, SOUND_METADATA_PATHS)) {
                return filtered("sound-metadata", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_SOUND_BUTTON)
                    && matches(id, p, SOUND_BUTTON_PATHS)) {
                return filtered("sound-button", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_JOIN_BUTTON)
                    && matches(id, p, JOIN_PATTERNS)
                    && inShortsPlayerPath(p)) {
                return filtered("join-button", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_SUBSCRIBE_BUTTON)
                    && matches(id, p, SUBSCRIBE_PATTERNS)
                    && inShortsPlayerPath(p)) {
                return filtered("subscribe-button", id, p);
            }

            boolean actionPath = isActionButtonPath(p) && isShortsContext(id, p);
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_USE_SOUND_BUTTON)
                    && p.contains("floating_action_button.e")
                    && containsAnyAscii(buffer, USE_SOUND_PATTERNS)) {
                return filtered("use-sound-button", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_USE_TEMPLATE_BUTTON)
                    && p.contains("reel_metapanel.e")
                    && isActionButtonPath(p)
                    && containsAnyAscii(buffer, USE_TEMPLATE_PATTERNS)) {
                return filtered("use-template-button", id, p);
            }
            if (on(AppForgeSettings.KEY_HIDE_SHORTS_AUTO_DUBBED_LABEL)
                    && matches(id, p, new String[] { "badge.e" })
                    && inShortsPlayerPath(p)) {
                return filtered("auto-dubbed-label", id, p);
            }

            if (actionPath) {
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_COMMENTS_BUTTON)
                        && containsAnyAscii(buffer, COMMENT_PATTERNS)) {
                    return filtered("comments-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_SHARE_BUTTON)
                        && containsAnyAscii(buffer, SHARE_PATTERNS)) {
                    return filtered("share-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_REMIX_BUTTON)
                        && containsAnyAscii(buffer, REMIX_PATTERNS)) {
                    return filtered("remix-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_SAVE_SOUND_BUTTON)
                        && containsAnyAscii(buffer, SAVE_SOUND_PATTERNS)) {
                    return filtered("save-sound-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_UPCOMING_BUTTON)
                        && containsAnyAscii(buffer, UPCOMING_PATTERNS)) {
                    return filtered("upcoming-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_EFFECT_BUTTON)
                        && containsAnyAscii(buffer, EFFECT_PATTERNS)) {
                    return filtered("effect-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_GREEN_SCREEN_BUTTON)
                        && containsAnyAscii(buffer, GREEN_SCREEN_PATTERNS)) {
                    return filtered("green-screen-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_HASHTAG_BUTTON)
                        && containsAnyAscii(buffer, HASHTAG_PATTERNS)) {
                    return filtered("hashtag-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_NEW_POSTS_BUTTON)
                        && containsAnyAscii(buffer, NEW_POSTS_PATTERNS)) {
                    return filtered("new-posts-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_SHOP_BUTTON)
                        && containsAnyAscii(buffer, SHOP_PATTERNS)) {
                    return filtered("shop-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_TAGGED_PRODUCTS)
                        && containsAnyAscii(buffer, TAGGED_PRODUCTS_PATTERNS)) {
                    return filtered("tagged-products", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_SEARCH_SUGGESTIONS)
                        && containsAnyAscii(buffer, SEARCH_SUGGESTION_PATTERNS)) {
                    return filtered("search-suggestions", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_SUPER_THANKS_BUTTON)
                        && containsAnyAscii(buffer, SUPER_THANKS_PATTERNS)) {
                    return filtered("super-thanks-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_AI_BUTTON)
                        && containsAnyAscii(buffer, AI_BUTTON_PATTERNS)) {
                    return filtered("ai-button", id, p);
                }
                if (on(AppForgeSettings.KEY_HIDE_SHORTS_LOCATION_LABEL)
                        && containsAnyAscii(buffer, LOCATION_PATTERNS)) {
                    return filtered("location-label", id, p);
                }
            }

            if (on(AppForgeSettings.KEY_HIDE_SHORTS_CHANNEL)
                    && matches(id, p, CHANNEL_PATHS)) {
                return filtered("channel-page", id, p);
            }

            if (matches(id, p, SHORTS_FEED_IDENTIFIERS)) {
                if (p.contains("inline_shorts")
                        && on(AppForgeSettings.KEY_HIDE_SHORTS_VIDEO_DESCRIPTION)) {
                    return filtered("shorts-description", id, p);
                }
                if (shouldHideShortsFeedItems()) {
                    return filtered("shorts-feed", id, p);
                }
            }
            if (matches(id, p, SHORTS_COMPACT_FEED_PATHS)
                    && containsAscii(buffer, "/frame0.jpg")
                    && shouldHideShortsFeedItems()) {
                return filtered("shorts-compact-video", id, p);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean shouldHideShortsFeedItems() {
        boolean home = on(AppForgeSettings.KEY_HIDE_SHORTS_HOME);
        boolean subs = on(AppForgeSettings.KEY_HIDE_SHORTS_SUBSCRIPTIONS);
        boolean search = on(AppForgeSettings.KEY_HIDE_SHORTS_SEARCH);
        boolean description = on(AppForgeSettings.KEY_HIDE_SHORTS_VIDEO_DESCRIPTION);
        boolean history = on(AppForgeSettings.KEY_HIDE_SHORTS_HISTORY);
        if (!home && !subs && !search && !description && !history) return false;
        if (home && subs && search && description && history) return true;
        if (searchActive) return search;
        String tab = currentTab;
        if ("SUBSCRIPTIONS".equals(tab)) return subs;
        if ("LIBRARY".equals(tab)) return history;
        if ("SHORTS".equals(tab)) return false;
        if ("EXPLORE".equals(tab) || "HOME".equals(tab)) return home;
        return home;
    }

    private static boolean on(String key) {
        return AppForgeSettings.isApplied(key)
                && AppForgeSettings.isEnabled(key, false);
    }

    private static boolean filtered(String kind, String id, String path) {
        int index = FILTER_LOGS.incrementAndGet();
        if (index <= 60) {
            try {
                AppForgeLog.info(TAG, "Filtered shorts-" + kind
                        + " id=" + preview(id)
                        + " path=" + preview(path));
            } catch (Throwable ignored) {
            }
        }
        return true;
    }

    /**
     * Injection point for the client loop-behaviour decision. Returns the
     * SINGLE_PLAY enum value for "Autoplay Shorts" enabled and REPEAT when
     * disabled, using the background setting while in Picture-in-Picture.
     */
    public static Object overrideLoopBehavior(Object original) {
        if (original == null) return null;
        try {
            if (!AppForgeSettings.isApplied(AppForgeSettings.KEY_SHORTS_AUTOPLAY)
                    && !AppForgeSettings.isApplied(
                    AppForgeSettings.KEY_SHORTS_AUTOPLAY_BACKGROUND)) {
                return original;
            }
            boolean background = isAppInBackgroundPiP();
            String key = background
                    ? AppForgeSettings.KEY_SHORTS_AUTOPLAY_BACKGROUND
                    : AppForgeSettings.KEY_SHORTS_AUTOPLAY;
            boolean autoplay = AppForgeSettings.isEnabled(key, background);
            String targetName = autoplay
                    ? "REEL_LOOP_BEHAVIOR_SINGLE_PLAY"
                    : "REEL_LOOP_BEHAVIOR_REPEAT";
            Object[] constants = original.getClass().getEnumConstants();
            if (constants != null) {
                for (Object constant : constants) {
                    if (constant instanceof Enum<?>
                            && ((Enum<?>) constant).name().equals(targetName)) {
                        if (constant != original) {
                            AppForgeLog.info(TAG, "Shorts loop behavior -> " + targetName);
                        }
                        return constant;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return original;
    }

    private static boolean isAppInBackgroundPiP() {
        try {
            Activity activity = AppForgeSettings.getCurrentActivity();
            if (activity != null && Build.VERSION.SDK_INT >= 24) {
                return activity.isInPictureInPictureMode();
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    /**
     * Injection point for the Shorts background-playback eligibility check.
     * Mirrors ReVanced's Disable Shorts background play option.
     */
    public static boolean allowShortsBackgroundPlayback(boolean original) {
        try {
            if (!AppForgeSettings.isApplied(
                    AppForgeSettings.KEY_DISABLE_SHORTS_BACKGROUND_PLAYBACK)) {
                return original;
            }
            return !AppForgeSettings.isEnabled(
                    AppForgeSettings.KEY_DISABLE_SHORTS_BACKGROUND_PLAYBACK, false);
        } catch (Throwable ignored) {
            return original;
        }
    }

    /**
     * Injection point for the Shorts launcher. Returns true when the Short
     * should instead open in the regular watch player.
     */
    public static boolean openShortInRegularPlayer(String videoId) {
        try {
            if (!AppForgeSettings.isApplied(AppForgeSettings.KEY_SHORTS_PLAYER_TYPE)) {
                return false;
            }
            String type = AppForgeSettings.getString(
                    AppForgeSettings.KEY_SHORTS_PLAYER_TYPE, "SHORTS_PLAYER");
            if (type == null
                    || type.isEmpty()
                    || "SHORTS_PLAYER".equals(type)
                    || videoId == null
                    || videoId.isEmpty()) {
                return false;
            }
            Context context = AppForgeSettings.getAppContext();
            if (context == null) return false;
            pendingFullscreen = "REGULAR_PLAYER_FULLSCREEN".equals(type)
                    ? Boolean.TRUE
                    : Boolean.FALSE;
            Intent intent = new Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/watch?v=" + videoId));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            intent.setPackage(context.getPackageName());
            context.startActivity(intent);
            AppForgeLog.info(TAG, "Opening Short in regular player fullscreen="
                    + pendingFullscreen);
            return true;
        } catch (Throwable error) {
            pendingFullscreen = null;
            return false;
        }
    }

    /**
     * Injection point before the portrait fullscreen decision when opening a
     * regular video. Consumes the pending flag set by openShortInRegularPlayer.
     */
    public static boolean shouldNotOpenFullscreen(boolean original) {
        try {
            Boolean pending = pendingFullscreen;
            if (pending == null) {
                if (AppForgeSettings.isEnabled(
                        AppForgeSettings.KEY_PLAYER_OPEN_VIDEOS_FULLSCREEN_PORTRAIT)) {
                    return false;
                }
                return original;
            }
            pendingFullscreen = null;
            return !pending.booleanValue();
        } catch (Throwable ignored) {
            return original;
        }
    }

    /** Injection point for the search results fragment view construction hook. */
    public static void markSearchActive() {
        searchActive = true;
    }

    /**
     * Injection point for PivotBar tab selection; tracks the current bottom-nav
     * tab and hides the navigation bar while the Shorts tab is selected when
     * the Hide navigation bar toggle is on.
     */
    public static void onNavigationViewSelected(View view, boolean selected) {
        if (view == null || !selected) return;
        searchActive = false;
        try {
            String tab = identifyNavigationTab(view);
            if (tab != null) {
                if (!tab.equals(currentTab)) {
                    AppForgeLog.info(TAG, "Nav tab=" + tab);
                }
                currentTab = tab;
            }
            View pivotBar = findPivotBar(view);
            if (pivotBar != null) {
                pivotBarRef = new WeakReference<View>(pivotBar);
                boolean hide = on(AppForgeSettings.KEY_HIDE_SHORTS_NAVIGATION_BAR)
                        && "SHORTS".equals(currentTab);
                int targetVisibility = hide ? View.GONE : View.VISIBLE;
                if (pivotBar.getVisibility() != targetVisibility) {
                    pivotBar.setVisibility(targetVisibility);
                }
                if (pivotBar instanceof ViewGroup) {
                    AppForgeGeneral.applyPivotBar(pivotBar);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static String identifyNavigationTab(View view) {
        StringBuilder value = new StringBuilder();
        try {
            CharSequence description = view.getContentDescription();
            if (description != null) {
                value.append(description.toString().toLowerCase(Locale.ROOT));
                value.append(' ');
            }
        } catch (Throwable ignored) {
        }
        try {
            if (view.getId() != View.NO_ID) {
                String name = view.getResources().getResourceEntryName(view.getId());
                if (name != null) {
                    value.append(name.toLowerCase(Locale.ROOT));
                    value.append(' ');
                }
            }
        } catch (Throwable ignored) {
        }
        String text = value.toString();
        if (text.contains("subscription")) return "SUBSCRIPTIONS";
        if (text.contains("shorts")) return "SHORTS";
        if (text.contains("explore")) return "EXPLORE";
        if (text.contains("home")) return "HOME";
        if (text.contains("library")
                || text.contains("account")
                || text.contains("pivot_you")
                || text.contains("you_library")
                || text.endsWith("you ")) {
            return "LIBRARY";
        }
        if (text.contains("create") || text.contains("upload")) return "CREATE";
        return null;
    }

    private static View findPivotBar(View view) {
        try {
            ViewParent parent = view.getParent();
            int depth = 0;
            while (parent != null && depth < 16) {
                if (parent instanceof View) {
                    View parentView = (View) parent;
                    String name = parentView.getClass().getName();
                    if (name.endsWith("pivotbar.PivotBar")) {
                        return parentView;
                    }
                }
                parent = parent.getParent();
                depth++;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void hidePivotBarForShorts() {
        try {
            WeakReference<View> ref = pivotBarRef;
            View pivotBar = ref == null ? null : ref.get();
            if (pivotBar != null && pivotBar.getVisibility() != View.GONE) {
                pivotBar.setVisibility(View.GONE);
                AppForgeLog.info(TAG, "Hid navigation bar in Shorts");
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isActionButtonPath(String path) {
        if (path == null || path.isEmpty()) return false;
        return path.contains("button.e")
                || path.contains("suggested_action.e")
                || path.contains("reel_carousel.e")
                || path.contains("floating_action_button.e");
    }

    private static boolean inShortsPlayerPath(String path) {
        return startsWithAny(path, SHORTS_PLAYER_PATHS);
    }

    private static boolean isShortsContext(String id, String path) {
        String value = (id + " " + path).toLowerCase(Locale.ROOT);
        return value.contains("reel_")
                || value.contains("reel.")
                || value.contains("reels_")
                || value.contains("shorts_")
                || value.contains("shorts.")
                || value.contains("short_")
                || value.contains("suggested_action")
                || value.contains("floating_action_button");
    }

    private static boolean startsWithAny(String value, String[] prefixes) {
        if (value == null || value.isEmpty()) return false;
        for (String prefix : prefixes) {
            if (value.startsWith(prefix) || value.contains(prefix)) return true;
        }
        return false;
    }

    private static boolean matches(String id, String path, String[] patterns) {
        return containsAny(id, patterns) || containsAny(path, patterns);
    }

    private static boolean containsAny(String value, String[] patterns) {
        if (value == null || value.isEmpty()) return false;
        for (String pattern : patterns) {
            if (value.contains(pattern)) return true;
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
        byte[] pattern = needle.getBytes(StandardCharsets.US_ASCII);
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

    private static String preview(String value) {
        if (value == null) return "";
        return value.length() > 110 ? value.substring(0, 110) + "..." : value;
    }
}
