package dev.appforge.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runtime Player helpers injected into the clone.
 *
 * Hides ReVanced-style Player components through the shared Elements/Litho
 * component converter, and implements the non-filter Player options (ambient
 * mode, double-tap chapter skip, rolling numbers, loop/exit-fullscreen,
 * player controls views, overlay buttons, haptic controls, miniplayer options
 * and external downloader hooks) independently for AppForge.
 *
 * The approach is inspired by ReVanced's Player settings patches (see README
 * Credits); all matching, hook targets and runtime handling are AppForge code.
 */
public final class AppForgePlayer {
    private static final String TAG = "AppForgePlayer";
    private static final AtomicInteger FILTER_LOGS = new AtomicInteger();
    private static final AtomicInteger ACTION_LOGS = new AtomicInteger();

    private static final String[] COMMENT_ICONS = {
            "yt_outline_message_bubble",
            "yt_outline_experimental_message_bubble"
    };
    private static final String[] SHARE_ICONS = {
            "yt_outline_share",
            "yt_outline_experimental_share"
    };
    private static final String[] REMIX_ICONS = {
            "yt_outline_youtube_shorts_plus",
            "yt_outline_experimental_youtube_shorts_plus"
    };

    private static final String[] FLYOUT_AMBIENT = {
            "yt_outline_screen_light_", "yt_outline_experimental_ambient_mode_"
    };
    private static final String[] FLYOUT_AUDIO = {
            "yt_outline_person_radar_", "yt_outline_experimental_person_radar_"
    };
    private static final String[] FLYOUT_CAPTIONS = {
            "closed_caption_", "yt_outline_experimental_closed_captions_"
    };
    private static final String[] FLYOUT_HELP = {
            "yt_outline_question_circle_", "yt_outline_experimental_help_circle_",
            "yt_outline_help_"
    };
    private static final String[] FLYOUT_MUSIC = {
            "yt_outline_youtube_music_", "yt_outline_experimental_youtube_music_",
            "yt_outline_open_new_"
    };
    private static final String[] FLYOUT_LOCK = {
            "yt_outline_lock_", "yt_outline_experimental_lock_"
    };
    private static final String[] FLYOUT_LOOP = {
            "yt_outline_arrow_repeat_1_", "yt_outline_experimental_repeat1_"
    };
    private static final String[] FLYOUT_SPEED = {
            "yt_outline_play_arrow_half_circle_",
            "yt_outline_experimental_play_circle_half_dashed_"
    };
    private static final String[] FLYOUT_SLEEP = {
            "yt_outline_moon_z_", "yt_outline_experimental_sleep_timer_"
    };
    private static final String[] FLYOUT_STABLE_VOLUME = {
            "volume_stable_", "yt_outline_experimental_stable_volume_"
    };
    private static final String[] FLYOUT_QUALITY = {
            "yt_outline_adjust_", "yt_outline_experimental_adjust_"
    };
    private static final String[] FLYOUT_VR = {
            "yt_outline_vr_", "yt_outline_experimental_vr_"
    };

    private static final String[] ICON_FEATURED_STAR = {
            "yt_fill_star", "yt_fill_experimental_star"
    };
    private static final String[] ICON_GAMING = {
            "yt_outline_gaming", "yt_outline_experimental_gaming"
    };
    private static final String[] ICON_MUSIC = {
            "yt_outline_audio", "yt_outline_experimental_audio"
    };
    private static final String[] CHAPTER_MARKERS = {
            "chapters_horizontal_shelf", "auto-chapters", "description-chapters"
    };
    private static final String[] KEY_CONCEPT_MARKERS = {
            "learning_concept_macro_markers_carousel_shelf", "learning-concept"
    };
    private static final String[] PODCAST_MARKERS = { "FEpodcasts_destination" };
    private static final String[] COURSE_MARKERS = {
            "yt_outline_creator_academy", "yt_outline_experimental_graduation_cap"
    };

    private static volatile WeakReference<Object> playerControllerRef;
    private static volatile WeakReference<View> fullscreenButtonRef;
    private static volatile WeakReference<View> overlayContainerRef;
    private static final List<WeakReference<View>> OBSERVED_ROOTS = new ArrayList<WeakReference<View>>();
    private static final WeakHashMap<View, Boolean> OBSERVING = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Boolean> WATCH_ROOTS_ATTACHED = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Boolean> LAYOUT_OBSERVED = new WeakHashMap<View, Boolean>();
    private static final WeakHashMap<View, Drawable> REMOVED_BACKGROUNDS = new WeakHashMap<View, Drawable>();
    private static volatile String currentVideoId = "";
    private static volatile boolean applyingViews;
    private static volatile String overlayBarSignature = "";
    private static volatile WeakReference<View> overlayBarRef;
    private static volatile WeakReference<TextView> rydInlineViewRef;
    private static volatile WeakReference<View> rydInlineParentRef;
    private static volatile String rydInlineSignature = "";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private AppForgePlayer() {
    }

    // ------------------------------------------------------------------
    // Element/Litho component filter
    // ------------------------------------------------------------------

    public static boolean isFiltered(String identifier, String path, byte[] buffer) {
        try {
            String id = identifier == null ? "" : identifier;
            String p = path == null ? "" : path;
            if (p.isEmpty() && id.isEmpty()) return false;
            byte[] buf = buffer == null ? new byte[0] : buffer;

            // Player action buttons under the video
            if (isActionButtonContext(p)) {
                if (on(AppForgeSettings.KEY_PLAYER_DISABLE_LIKE_SUBSCRIBE_GLOW)
                        && p.contains("animated_button_border.e")) {
                    return filtered("action-glow", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_LIKE_DISLIKE_BUTTON)
                        && (p.contains("segmented_like_dislike_button")
                        || id.contains("like_dislike_button")
                        || id.contains("segmented_like_dislike"))) {
                    return filtered("action-like-dislike", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DOWNLOAD_BUTTON)
                        && (p.contains("download_button") || id.contains("download_button"))) {
                    return filtered("action-download", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_SAVE_BUTTON)
                        && (p.contains("save_to_playlist_button")
                        || id.contains("save_to_playlist_button")
                        || id.contains("playlist_button"))) {
                    return filtered("action-save", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_REMIX_BUTTON)
                        && (id.contains("id.video.remix.button")
                        || p.contains("remix_button")
                        || containsAnyAscii(buf, REMIX_ICONS))) {
                    return filtered("action-remix", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_SHARE_BUTTON)
                        && (id.contains("id.video.share.button")
                        || p.contains("share_button")
                        || containsAnyAscii(buf, SHARE_ICONS))) {
                    return filtered("action-share", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_BUTTON)
                        && (p.contains("comments_button")
                        || id.contains("comments.button")
                        || ((p.contains("button.e") || p.contains("ContainerType|button."))
                        && containsAnyAscii(buf, COMMENT_ICONS)))) {
                    return filtered("action-comments", id, p);
                }
            }

            // Comments page components
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_AI_CHAT_SUMMARY)
                    && (p.contains("live_chat_summary_banner") || id.contains("live_chat_summary_banner"))) {
                return filtered("comments-ai-chat", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_AI_COMMENTS_SUMMARY)
                    && (p.contains("chip_bar.e") || p.contains("chip_bar."))
                    && (containsAscii(buf, "yt_fill_spark") || containsAscii(buf, "yt_fill_experimental_spark"))) {
                return filtered("comments-ai-summary", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_CHANNEL_GUIDELINES)
                    && (p.contains("channel_guidelines_entry_banner") || p.contains("channel_guidelines"))) {
                return filtered("comments-channel-guidelines", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_COMMUNITY_GUIDELINES)
                    && (p.contains("community_guidelines"))) {
                return filtered("comments-community-guidelines", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_BY_MEMBERS_HEADER)
                    && (p.contains("sponsorships_comments_header")
                    || p.contains("sponsorships_comments_footer"))) {
                return filtered("comments-members-header", id, p);
            }
            if (isCommentsSectionPath(p)) {
                if (p.startsWith("video_lockup_with_attachment.e")) {
                    if (on(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_SECTION_HOME_FEED)) {
                        return filtered("comments-section-home", id, p);
                    }
                } else if (on(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_SECTION)) {
                    return filtered("comments-section", id, p);
                }
            }
            if (p.contains("comment_composer.e") || p.contains("comment_composer.")) {
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_CREATE_A_SHORT_BUTTON)
                        && p.contains("composer_short_creation_button")) {
                    return filtered("comments-create-short", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_EMOJI_TIMESTAMP_BUTTONS)
                        && p.contains("|CellType|ContainerType|ContainerType|ContainerType|ContainerType|ContainerType|")) {
                    return filtered("comments-emoji-timestamp", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_THANKS_BUTTON)
                        && p.contains("super_thanks_button")) {
                    return filtered("comments-thanks", id, p);
                }
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_PREVIEW_COMMENT)
                    && (p.contains("comments_entry_point_teaser")
                    || p.contains("comments_entry_point_simplebox"))) {
                return filtered("comments-preview", id, p);
            }

            // Video description components
            if (isDescriptionContext(p)) {
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_AI_SUMMARY)
                        && p.contains("cell_expandable_metadata.e")) {
                    return filtered("description-ai-summary", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_ASK)
                        && p.contains("youchat_entrypoint.e")) {
                    return filtered("description-ask", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_ATTRIBUTES)
                        && (p.contains("video_attributes_section") || containsAscii(buf, "cell_video_attribute"))) {
                    return filtered("description-attributes", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_COURSE_PROGRESS)
                        && p.contains("course_progress")) {
                    return filtered("description-course-progress", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_HOW_THIS_WAS_MADE)
                        && p.contains("how_this_was_made_section")) {
                    return filtered("description-how-made", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_HYPE_POINTS)
                        && p.contains("hype_points_factoid")) {
                    return filtered("description-hype-points", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_TRANSCRIPT)
                        && p.contains("transcript_section")) {
                    return filtered("description-transcript", id, p);
                }
                if (p.contains("playlist_section.e")) {
                    if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_EXPLORE_PODCAST)
                            && (containsAnyAscii(buf, PODCAST_MARKERS) || p.contains("podcast"))) {
                        return filtered("description-explore-podcast", id, p);
                    }
                    if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_EXPLORE_COURSE)
                            && (containsAnyAscii(buf, COURSE_MARKERS) || p.contains("course"))) {
                        return filtered("description-explore-course", id, p);
                    }
                    if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_EXPLORE)
                            && !containsAnyAscii(buf, PODCAST_MARKERS)
                            && !containsAnyAscii(buf, COURSE_MARKERS)) {
                        return filtered("description-explore", id, p);
                    }
                }
                if (p.contains("macro_markers_carousel.e")) {
                    if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_CHAPTERS)
                            && containsAnyAscii(buf, CHAPTER_MARKERS)) {
                        return filtered("description-chapters", id, p);
                    }
                    if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_KEY_CONCEPTS)
                            && containsAnyAscii(buf, KEY_CONCEPT_MARKERS)) {
                        return filtered("description-key-concepts", id, p);
                    }
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_INFO_CARDS)
                        && p.contains("infocards_section.e")) {
                    return filtered("description-info-cards", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_FEATURED_LINKS)
                        && p.contains("media_lockup")) {
                    return filtered("description-featured-links", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_FEATURED_VIDEOS)
                        && p.contains("structured_description_video_lockup")) {
                    return filtered("description-featured-videos", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_SUBSCRIBE_BUTTON)
                        && p.contains("subscribe_button")) {
                    return filtered("description-subscribe", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_FEATURED_PLACES)
                        && containsAnyAscii(buf, ICON_FEATURED_STAR)) {
                    return filtered("description-featured-places", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_GAMING)
                        && containsAnyAscii(buf, ICON_GAMING)) {
                    return filtered("description-gaming", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_MUSIC)
                        && containsAnyAscii(buf, ICON_MUSIC)) {
                    return filtered("description-music", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_QUIZZES)
                        && (containsAscii(buf, "post_base_wrapper_slim") || p.contains("quiz"))) {
                    return filtered("description-quizzes", id, p);
                }
            }

            // Player flyout menu components
            if (p.contains("quality_sheet_footer") && on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_VIDEO_QUALITY_FOOTER)) {
                return filtered("flyout-quality-footer", id, p);
            }
            if (p.contains("quality_sheet_header") && on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_VIDEO_QUALITY)) {
                return filtered("flyout-quality", id, p);
            }
            if (p.contains("overflow_menu_item.e")) {
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_ADDITIONAL_SETTINGS)
                        && (containsAscii(buf, "yt_outline_gear_")
                        || containsAscii(buf, "yt_outline_experimental_gear_"))) {
                    return filtered("flyout-additional", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_AMBIENT_MODE)
                        && containsAnyAscii(buf, FLYOUT_AMBIENT)) {
                    return filtered("flyout-ambient", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_AUDIO_TRACK)
                        && containsAnyAscii(buf, FLYOUT_AUDIO)) {
                    return filtered("flyout-audio", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_CAPTIONS)
                        && containsAnyAscii(buf, FLYOUT_CAPTIONS)) {
                    return filtered("flyout-captions", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_HELP)
                        && containsAnyAscii(buf, FLYOUT_HELP)) {
                    return filtered("flyout-help", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_LISTEN_WITH_YOUTUBE_MUSIC)
                        && containsAnyAscii(buf, FLYOUT_MUSIC)) {
                    return filtered("flyout-music", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_LOCK_SCREEN)
                        && containsAnyAscii(buf, FLYOUT_LOCK)) {
                    return filtered("flyout-lock", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_LOOP_VIDEO)
                        && containsAnyAscii(buf, FLYOUT_LOOP)) {
                    return filtered("flyout-loop", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_PLAYBACK_SPEED)
                        && containsAnyAscii(buf, FLYOUT_SPEED)) {
                    return filtered("flyout-speed", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_SLEEP_TIMER)
                        && containsAnyAscii(buf, FLYOUT_SLEEP)) {
                    return filtered("flyout-sleep", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_STABLE_VOLUME)
                        && containsAnyAscii(buf, FLYOUT_STABLE_VOLUME)) {
                    return filtered("flyout-stable-volume", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_VIDEO_QUALITY)
                        && containsAnyAscii(buf, FLYOUT_QUALITY)) {
                    return filtered("flyout-quality-icon", id, p);
                }
                if (on(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_WATCH_IN_VR)
                        && containsAnyAscii(buf, FLYOUT_VR)) {
                    return filtered("flyout-vr", id, p);
                }
            }

            // Player overlay / component hiding
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_CHANNEL_BAR)
                    && (p.contains("compact_channel_bar") || p.contains("channel_bar_inner"))) {
                return filtered("player-channel-bar", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_CHANNEL_WATERMARK)
                    && p.contains("featured_channel_watermark_overlay")) {
                return filtered("player-channel-watermark", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_CROWDFUNDING_BOX)
                    && p.contains("donation_shelf")) {
                return filtered("player-crowdfunding", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_EMERGENCY_BOXES)
                    && p.contains("emergency_onebox")) {
                return filtered("player-emergency-box", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_INFO_CARDS)
                    && p.contains("info_card_teaser_overlay")) {
                return filtered("player-info-cards", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_INFO_PANELS)
                    && (p.contains("compact_banner")
                    || p.contains("publisher_transparency_panel")
                    || p.contains("single_item_information_panel"))) {
                return filtered("player-info-panels", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_JOIN_BUTTON)
                    && (p.contains("compact_sponsor_button")
                    || (p.contains("compact_channel_bar_inner")
                    && containsAscii(buf, "sponsorships")))) {
                return filtered("player-join-button", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_LIVE_CHAT_REPLAY_BUTTON)
                    && (p.contains("live_chat_ep_entrypoint") || id.contains("live_chat_ep_entrypoint"))) {
                return filtered("player-live-chat-replay", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_MEDICAL_PANELS)
                    && p.contains("medical_panel")) {
                return filtered("player-medical-panel", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_QUICK_ACTIONS)
                    && (p.contains("quick_actions") || id.contains("quick_actions"))) {
                return filtered("player-quick-actions", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_RELATED_VIDEOS_OVERLAY)
                    && p.contains("fullscreen_related_videos")) {
                return filtered("player-related-overlay", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_RELATED_VIDEOS)
                    && (p.contains("fullscreen_related_videos")
                    || p.contains("related_video_with_context")
                    || p.contains("related_video_lockup")
                    || (p.contains("video_lockup_with_attachment") && isWatchPageActive()))) {
                return filtered("player-related-videos", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_SUBSCRIBERS_GUIDELINES)
                    && (p.contains("sponsorships_comments_upsell")
                    || id.contains("sponsorships_comments_upsell"))) {
                return filtered("player-subscribers-guidelines", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_TIMED_REACTIONS)
                    && (p.contains("emoji_control_panel") || p.contains("timed_reaction"))) {
                return filtered("player-timed-reactions", id, p);
            }
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_VIDEO_TITLE)
                    && p.contains("player_overlay_video_heading")) {
                return filtered("player-video-title", id, p);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isActionButtonContext(String p) {
        return p.startsWith("video_action_bar.e")
                || p.contains("|video_action_bar.e|")
                || p.startsWith("compactify_video_action_bar.e")
                || p.contains("compactify_video_action_bar.e");
    }

    private static boolean isCommentsSectionPath(String p) {
        if (p.contains("video_metadata_carousel")) return true;
        if (p.startsWith("video_lockup_with_attachment")) {
            return p.contains("comments_") || p.contains("_comments");
        }
        return p.startsWith("comments_") || p.startsWith("|comments_");
    }

    private static boolean isDescriptionContext(String p) {
        return p.contains("structured_description")
                || p.contains("infocards_section.e")
                || p.contains("video_metadata_carousel")
                || p.contains("cell_expandable_metadata.e")
                || p.contains("youchat_entrypoint.e")
                || p.contains("playlist_section.e")
                || p.contains("macro_markers_carousel.e")
                || p.contains("how_this_was_made_section")
                || p.contains("hype_points_factoid")
                || p.contains("transcript_section")
                || p.contains("course_progress")
                || p.contains("video_attributes_section")
                || p.contains("engagement_panel")
                || p.contains("description");
    }

    private static boolean on(String key) {
        return AppForgeSettings.isEnabled(key);
    }

    private static boolean filtered(String kind, String id, String path) {
        int index = FILTER_LOGS.incrementAndGet();
        if (index <= 120) {
            try {
                AppForgeLog.info(TAG, "Filtered " + kind + " id=" + preview(id) + " path=" + preview(path));
            } catch (Throwable ignored) {
            }
        }
        return true;
    }

    private static boolean containsAnyAscii(byte[] bytes, String[] needles) {
        for (String needle : needles) {
            if (containsAscii(bytes, needle)) return true;
        }
        return false;
    }

    private static boolean containsAscii(byte[] bytes, String needle) {
        if (bytes == null || bytes.length == 0 || needle == null || needle.isEmpty()) return false;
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

    // ------------------------------------------------------------------
    // Haptic feedback
    // ------------------------------------------------------------------

    /** Returns true when a haptic controller method should be skipped. */
    public static boolean skipHaptic(String granularKey) {
        try {
            return AppForgeSettings.isEnabled(AppForgeSettings.KEY_DISABLE_HAPTIC_FEEDBACK)
                    || AppForgeSettings.isEnabled(granularKey);
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Ambient mode / rolling numbers / double-tap chapters / popup panels
    // ------------------------------------------------------------------

    public static int overrideFullscreenBackgroundColor(int original) {
        try {
            return on(AppForgeSettings.KEY_PLAYER_DISABLE_AMBIENT_MODE)
                    ? 0xFF000000 : original;
        } catch (Throwable ignored) {
            return original;
        }
    }

    public static boolean shouldDisableRollingNumberAnimations() {
        return on(AppForgeSettings.KEY_PLAYER_DISABLE_ROLLING_NUMBER_ANIMATIONS);
    }

    public static boolean disableDoubleTapChapters(boolean original) {
        return !on(AppForgeSettings.KEY_PLAYER_DISABLE_DOUBLE_TAP_CHAPTER_SKIP) && original;
    }

    public static boolean shouldHidePlayerPopupPanels() {
        return on(AppForgeSettings.KEY_PLAYER_HIDE_PLAYER_POPUP_PANELS);
    }

    public static boolean shouldBlockPlayerPopupPanel(boolean autoPanel) {
        return on(AppForgeSettings.KEY_PLAYER_HIDE_PLAYER_POPUP_PANELS) && autoPanel;
    }

    public static boolean hideEndScreenSuggestedVideo() {
        return on(AppForgeSettings.KEY_PLAYER_HIDE_END_SCREEN_SUGGESTED_VIDEO);
    }

    public static boolean hideEndScreenCards() {
        return on(AppForgeSettings.KEY_PLAYER_HIDE_END_SCREEN_CARDS);
    }

    public static void hideEndScreenCardView(View view) {
        if (view == null) return;
        if (on(AppForgeSettings.KEY_PLAYER_HIDE_END_SCREEN_CARDS)) hideView(view);
    }

    public static void hideEndScreenSuggestedVideoView(View view) {
        if (view == null) return;
        if (on(AppForgeSettings.KEY_PLAYER_HIDE_END_SCREEN_SUGGESTED_VIDEO)) hideView(view);
    }

    public static void changePlayerOverlayOpacity(ImageView view) {
        if (view == null) return;
        try {
            int opacity = clamp(AppForgeSettings.getInt(
                    AppForgeSettings.KEY_PLAYER_OVERLAY_OPACITY, 100), 0, 100);
            view.setImageAlpha((opacity * 255) / 100);
        } catch (Throwable ignored) {
        }
    }

    public static boolean hideRelatedVideoOverlay() {
        return on(AppForgeSettings.KEY_PLAYER_HIDE_RELATED_VIDEOS_OVERLAY)
                || on(AppForgeSettings.KEY_PLAYER_HIDE_RELATED_VIDEOS);
    }

    public static boolean hideInfoCardsIncognito(boolean original) {
        return !on(AppForgeSettings.KEY_PLAYER_HIDE_INFO_CARDS) && original;
    }

    // ------------------------------------------------------------------
    // Video id / playback state / loop / exit fullscreen
    // ------------------------------------------------------------------

    /** Called after the short/regular playback descriptor returns its video id. */
    public static String getCurrentVideoId() {
        return currentVideoId == null ? "" : currentVideoId;
    }

    public static String onVideoId(String videoId) {
        if (videoId != null && !videoId.isEmpty() && !"null".equals(videoId)) {
            currentVideoId = videoId;
        }
        try {
            AppForgeVideo.onVideoStarted(videoId);
        } catch (Throwable ignored) {
        }
        try {
            AppForgeSponsorBlock.onVideoChanged(videoId);
        } catch (Throwable ignored) {
        }
        try {
            AppForgeReturnYouTubeDislike.onVideoChanged(videoId);
        } catch (Throwable ignored) {
        }
        return videoId;
    }

    private static volatile Object lastPlaybackController;
    private static volatile String playerPlayMethodName = "";
    private static volatile boolean loopPending;

    /**
     * Called at the start of the playback-state change method with the player
     * controller instance and the new state enum.
     */
    public static void onPlayerPlaybackState(String playMethodName, Object controller, Object state) {
        if (controller != null) {
            playerControllerRef = new WeakReference<Object>(controller);
            lastPlaybackController = controller;
        }
        if (playMethodName != null && !playMethodName.isEmpty()) {
            playerPlayMethodName = playMethodName;
        }
        if (!(state instanceof Enum)) return;
        try {
            String name = ((Enum<?>) state).name();
            try {
                AppForgeVideo.onPlaybackState(controller, name);
            } catch (Throwable ignored) {
            }
            try {
                AppForgeSponsorBlock.onPlaybackState(controller, name);
            } catch (Throwable ignored) {
            }
            try {
                AppForgeReturnYouTubeDislike.onPlaybackState(name);
            } catch (Throwable ignored) {
            }
            if (!"ENDED".equals(name)) {
                loopPending = false;
                return;
            }
            if (loopPending) return;
            logAction("Playback reached ENDED");
            if (on(AppForgeSettings.KEY_PLAYER_ENABLE_LOOP_VIDEO)) {
                loopPending = true;
                final Object player = controller;
                final String playName = playMethodName != null && !playMethodName.isEmpty()
                        ? playMethodName : playerPlayMethodName;
                MAIN.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (!on(AppForgeSettings.KEY_PLAYER_ENABLE_LOOP_VIDEO)) {
                            loopPending = false;
                            return;
                        }
                        boolean sought = seekPlayerToStart(player);
                        boolean played = resumePlayer(player, playName);
                        if (sought || played) {
                            logAction("Looped video" + (played ? "" : " (no play)"));
                        } else {
                            logAction("loop seek failed");
                            loopPending = false;
                        }
                    }
                }, 120L);
                return;
            }
            if (on(AppForgeSettings.KEY_PLAYER_EXIT_FULLSCREEN_AT_END)) {
                exitFullscreen();
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean seekPlayerToStart(Object controller) {
        return seekPlayerTo(controller, 0L, "loop seek failed");
    }

    /** Seeks the current player to [targetMs] for SponsorBlock segment skips. */
    static boolean seekPlayerToMs(long targetMs) {
        if (targetMs < 0L) targetMs = 0L;
        return seekPlayerTo(getPlayerController(), targetMs, "sponsor seek failed");
    }

    private static boolean seekPlayerTo(Object controller, long targetMs, String errorLabel) {
        if (controller == null) controller = getPlayerController();
        if (controller == null) return false;
        try {
            Class<?> type = controller.getClass();
            Method chosen = null;
            Object chosenSource = null;
            // Prefer the boolean-returning seekTo method on the controller.
            for (int pass = 0; pass < 2 && chosen == null; pass++) {
                for (Method method : type.getMethods()) {
                    Class<?>[] params = method.getParameterTypes();
                    if (params.length != 2) continue;
                    if (params[0] != long.class || !params[1].isEnum()) continue;
                    Class<?> ret = method.getReturnType();
                    if (pass == 0 && ret != boolean.class) continue;
                    if (pass == 1 && ret != void.class) continue;
                    Object source = findSeekSource(params[1]);
                    if (source == null) continue;
                    chosen = method;
                    chosenSource = source;
                    break;
                }
            }
            if (chosen == null) return false;
            chosen.setAccessible(true);
            chosen.invoke(controller, Long.valueOf(targetMs), chosenSource);
            return true;
        } catch (Throwable error) {
            logAction(errorLabel + ": " + error);
        }
        return false;
    }

    private static boolean resumePlayer(Object controller, String playMethodName) {
        if (controller == null || playMethodName == null || playMethodName.isEmpty()) {
            return false;
        }
        try {
            for (Method method : controller.getClass().getMethods()) {
                if (!method.getName().equals(playMethodName)) continue;
                if (method.getParameterTypes().length != 0) continue;
                if (method.getReturnType() != void.class) continue;
                method.setAccessible(true);
                method.invoke(controller);
                return true;
            }
        } catch (Throwable error) {
            logAction("loop play failed: " + error);
        }
        return false;
    }

    private static Object findSeekSource(Class<?> enumType) {
        try {
            Object[] constants = enumType.getEnumConstants();
            if (constants == null || constants.length == 0) return null;
            String[] preferred = {
                    "SEEK_SOURCE_TAP_ON_REPLAY_ACTION",
                    "SEEK_SOURCE_AUTOMATIC_REPLAY_ACTION",
                    "SEEK_SOURCE_START_PLAYBACK",
                    "SEEK_SOURCE_UNKNOWN"
            };
            for (String name : preferred) {
                for (Object constant : constants) {
                    if (name.equals(((Enum<?>) constant).name())) return constant;
                }
            }
            return constants[0];
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void exitFullscreen() {
        final View button = fullscreenButtonRef == null ? null : fullscreenButtonRef.get();
        if (button == null) return;
        button.post(new Runnable() {
            @Override
            public void run() {
                try {
                    button.performClick();
                    logAction("Exited fullscreen at end of video");
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static Object getPlayerController() {
        WeakReference<Object> ref = playerControllerRef;
        return ref == null ? null : ref.get();
    }

    // ------------------------------------------------------------------
    // Player overlay / controls view handling
    // ------------------------------------------------------------------

    public static void onPlayerOverlayRoot(View root) {
        observeRoot(root);
    }

    public static void onPlayerControlsLayout(View root) {
        observeRoot(root);
    }

    public static void onBottomUiContainer(View container) {
        if (container == null) return;
        overlayContainerRef = new WeakReference<View>(container);
        observeRoot(container);
        container.post(new Runnable() {
            @Override
            public void run() {
                installOverlayButtons();
            }
        });
    }

    private static void observeRoot(final View root) {
        if (root == null) return;
        synchronized (OBSERVED_ROOTS) {
            if (OBSERVING.containsKey(root)) return;
            OBSERVING.put(root, Boolean.TRUE);
            OBSERVED_ROOTS.add(new WeakReference<View>(root));
        }
        try {
            root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    synchronized (WATCH_ROOTS_ATTACHED) {
                        WATCH_ROOTS_ATTACHED.put(v, Boolean.TRUE);
                    }
                    attachRootObserver(v);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    synchronized (WATCH_ROOTS_ATTACHED) {
                        WATCH_ROOTS_ATTACHED.put(v, Boolean.FALSE);
                    }
                    try {
                        AppForgeSwipeControls.onPlayerRootDetached();
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        if (root.isAttachedToWindow()) {
            synchronized (WATCH_ROOTS_ATTACHED) {
                WATCH_ROOTS_ATTACHED.put(root, Boolean.TRUE);
            }
            attachRootObserver(root);
        }
        root.post(new Runnable() {
            @Override
            public void run() {
                attachRootObserver(root);
                applyPlayerViews();
                installOverlayButtons();
            }
        });
    }

    /**
     * True while a player overlay/controls root is attached to the window.
     * Used to scope generic video-lockup paths (shared with Home/suggestions)
     * to the watch-page related list only.
     */
    public static boolean isWatchPageActive() {
        try {
            synchronized (WATCH_ROOTS_ATTACHED) {
                for (java.util.Map.Entry<View, Boolean> entry
                        : WATCH_ROOTS_ATTACHED.entrySet()) {
                    View view = entry.getKey();
                    if (view != null && Boolean.TRUE.equals(entry.getValue())
                            && view.isAttachedToWindow()) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void attachRootObserver(final View root) {
        if (root == null) return;
        synchronized (LAYOUT_OBSERVED) {
            if (LAYOUT_OBSERVED.containsKey(root)) return;
            LAYOUT_OBSERVED.put(root, Boolean.TRUE);
        }
        try {
            root.getViewTreeObserver().addOnGlobalLayoutListener(
                    new ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            applyPlayerViews();
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    private static void applyPlayerViews() {
        if (applyingViews) return;
        applyingViews = true;
        try {
            List<View> roots = new ArrayList<View>();
            synchronized (OBSERVED_ROOTS) {
                for (int i = OBSERVED_ROOTS.size() - 1; i >= 0; i--) {
                    WeakReference<View> ref = OBSERVED_ROOTS.get(i);
                    View v = ref.get();
                    if (v == null) {
                        OBSERVED_ROOTS.remove(i);
                    } else {
                        roots.add(v);
                    }
                }
            }
            for (View root : roots) {
                applyToRoot(root);
            }
        } catch (Throwable ignored) {
        } finally {
            applyingViews = false;
        }
    }

    private static void applyToRoot(View root) {
        if (root == null) return;
        // Scrim overlay opacity
        View scrim = findViewByIdName(root, "scrim_overlay");
        if (scrim instanceof ImageView) {
            try {
                int opacity = clamp(AppForgeSettings.getInt(
                        AppForgeSettings.KEY_PLAYER_OVERLAY_OPACITY, 100), 0, 100);
                ((ImageView) scrim).setImageAlpha((opacity * 255) / 100);
            } catch (Throwable ignored) {
            }
        }
        // Fullscreen button: remember for exit-at-end and optionally hide
        View fullscreen = findViewByIdName(root, "fullscreen_button");
        if (fullscreen != null) {
            fullscreenButtonRef = new WeakReference<View>(fullscreen);
            if (on(AppForgeSettings.KEY_PLAYER_HIDE_FULLSCREEN_BUTTON)) {
                hideView(fullscreen);
            }
        }
        if (on(AppForgeSettings.KEY_PLAYER_HIDE_AUTOPLAY_BUTTON)) {
            hideByName(root, "autonav_toggle");
            hideByName(root, "autonav_toggle_button");
        }
        if (on(AppForgeSettings.KEY_PLAYER_HIDE_CAPTIONS_BUTTON)) {
            hideByName(root, "player_subtitle_button");
        }
        if (on(AppForgeSettings.KEY_PLAYER_HIDE_COLLAPSE_BUTTON)) {
            hideByName(root, "player_collapse_button");
        }
        if (on(AppForgeSettings.KEY_PLAYER_HIDE_PREVIOUS_NEXT_BUTTONS)) {
            hideByName(root, "player_control_previous_button_touch_area");
            hideByName(root, "player_control_next_button_touch_area");
        }
        if (on(AppForgeSettings.KEY_PLAYER_HIDE_CAST_BUTTON)) {
            hideViewsByClass(root, "MediaRouteButton");
        }
        if (on(AppForgeSettings.KEY_PLAYER_HIDE_PLAYER_CONTROLS_BACKGROUND)) {
            removeImageBackgrounds(root);
        } else {
            restoreImageBackgrounds(root);
        }
    }

    private static void hideByName(View root, String name) {
        try {
            View v = findViewByIdName(root, name);
            if (v != null && v.getVisibility() != View.GONE) {
                hideView(v);
            }
        } catch (Throwable ignored) {
        }
    }

    private static View findViewByIdName(View root, String name) {
        try {
            Context context = root.getContext();
            if (context == null) return null;
            int id = context.getResources().getIdentifier(name, "id", context.getPackageName());
            if (id == 0) return null;
            return root.findViewById(id);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void hideViewsByClass(View view, String classPart) {
        if (view == null) return;
        try {
            if (view.getClass().getName().contains(classPart)) {
                hideView(view);
                return;
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    hideViewsByClass(group.getChildAt(i), classPart);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void removeImageBackgrounds(View view) {
        if (view == null) return;
        try {
            if (view instanceof ImageView) {
                Drawable bg = view.getBackground();
                if (bg != null) {
                    synchronized (REMOVED_BACKGROUNDS) {
                        REMOVED_BACKGROUNDS.put(view, bg);
                    }
                    view.setBackground(null);
                }
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    removeImageBackgrounds(group.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restoreImageBackgrounds(View view) {
        if (view == null) return;
        try {
            if (view instanceof ImageView) {
                Drawable bg = null;
                synchronized (REMOVED_BACKGROUNDS) {
                    bg = REMOVED_BACKGROUNDS.remove(view);
                }
                if (bg != null) view.setBackground(bg);
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    restoreImageBackgrounds(group.getChildAt(i));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void hideView(View view) {
        if (view == null) return;
        try {
            view.setVisibility(View.GONE);
            ViewGroup.LayoutParams params = view.getLayoutParams();
            if (params != null && (params.width != 0 || params.height != 0)) {
                params.width = 0;
                params.height = 0;
                view.setLayoutParams(params);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Custom overlay buttons (Copy URL, Copy timestamp, Loop, Speed,
    // Quality, External download)
    // ------------------------------------------------------------------

    private static void installOverlayButtons() {
        if (!isWatchPlayerVisible()) {
            removeOverlayBar();
            return;
        }
        WeakReference<View> ref = overlayContainerRef;
        View container = ref == null ? null : ref.get();
        if (container == null || !(container instanceof ViewGroup)
                || !container.isAttachedToWindow()) {
            container = resolveFallbackOverlayContainer();
        }
        if (container == null || !(container instanceof ViewGroup)) return;
        final ViewGroup group = (ViewGroup) container;
        try {
            String signature = buildOverlayBarSignature();
            View existing = group.findViewWithTag("appforge_overlay_bar");
            if (existing == null) {
                WeakReference<View> existingRef = overlayBarRef;
                existing = existingRef == null ? null : existingRef.get();
            }
            if (existing != null && signature.equals(overlayBarSignature)) return;
            if (existing != null && existing.getParent() instanceof ViewGroup) {
                ((ViewGroup) existing.getParent()).removeView(existing);
            }
            overlayBarSignature = signature;
            if (signature.isEmpty()) {
                overlayBarRef = null;
                return;
            }
            LinearLayout bar = new LinearLayout(container.getContext());
            bar.setTag("appforge_overlay_bar");
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackgroundColor(0x66000000);
            bar.setPadding(dp(container, 6), dp(container, 4), dp(container, 6), dp(container, 4));
            if (on(AppForgeSettings.KEY_PLAYER_SHOW_COPY_TIMESTAMP_URL_BUTTON)) {
                bar.addView(makeButton(bar, "URL+T", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        copyVideoUrl(true);
                    }
                }));
            }
            if (on(AppForgeSettings.KEY_PLAYER_SHOW_COPY_VIDEO_URL_BUTTON)) {
                bar.addView(makeButton(bar, "URL", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        copyVideoUrl(false);
                    }
                }));
            }
            if (on(AppForgeSettings.KEY_PLAYER_SHOW_LOOP_VIDEO_BUTTON)) {
                final boolean looping = on(AppForgeSettings.KEY_PLAYER_ENABLE_LOOP_VIDEO);
                bar.addView(makeButton(bar, looping ? "Loop ON" : "Loop", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        boolean next = !on(AppForgeSettings.KEY_PLAYER_ENABLE_LOOP_VIDEO);
                        AppForgeSettings.setEnabled(AppForgeSettings.KEY_PLAYER_ENABLE_LOOP_VIDEO, next);
                        overlayBarSignature = "";
                        installOverlayButtons();
                        Toast.makeText(v.getContext(), next ? "Loop video on" : "Loop video off",
                                Toast.LENGTH_SHORT).show();
                    }
                }));
            }
            if (on(AppForgeSettings.KEY_PLAYER_SHOW_SPEED_DIALOG_BUTTON)) {
                bar.addView(makeButton(bar, "Speed", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showSpeedDialog(v);
                    }
                }));
            }
            if (on(AppForgeSettings.KEY_PLAYER_SHOW_VIDEO_QUALITY_BUTTON)) {
                bar.addView(makeButton(bar, "Quality", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        showQualityDialog(v);
                    }
                }));
            }
            if (on(AppForgeSettings.KEY_PLAYER_EXTERNAL_DOWNLOADER)) {
                bar.addView(makeButton(bar, "Download", new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        launchExternalDownloader(v.getContext(), currentVideoId);
                    }
                }));
            }
            final String sponsorLabel = AppForgeSponsorBlock.getOverlayButtonLabel();
            if (sponsorLabel != null && !sponsorLabel.isEmpty()) {
                bar.addView(makeButton(bar, sponsorLabel, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        AppForgeSponsorBlock.onOverlayButtonClicked();
                    }
                }));
            }
            final String clientLabel = AppForgeMisc.getStatsClientLabel();
            if (clientLabel != null && !clientLabel.isEmpty()) {
                bar.addView(makeStatusLabel(bar, clientLabel));
            }
            ViewGroup.LayoutParams params;
            if (group instanceof FrameLayout) {
                FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.END);
                flp.topMargin = dp(container, 20);
                flp.rightMargin = dp(container, 8);
                params = flp;
            } else {
                params = new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            group.addView(bar, params);
            overlayBarRef = new WeakReference<View>(bar);
            logAction("Overlay bar " + signature);
        } catch (Throwable error) {
            logAction("overlay buttons failed: " + error);
        }
    }

    private static void removeOverlayBar() {
        try {
            WeakReference<View> ref = overlayBarRef;
            View bar = ref == null ? null : ref.get();
            if (bar != null && bar.getParent() instanceof ViewGroup) {
                ((ViewGroup) bar.getParent()).removeView(bar);
            }
            if (bar == null) {
                Activity activity = AppForgeSettings.getCurrentActivity();
                View decor = activity != null && activity.getWindow() != null
                        ? activity.getWindow().getDecorView() : null;
                if (decor instanceof ViewGroup) {
                    View tagged = decor.findViewWithTag("appforge_overlay_bar");
                    if (tagged != null && tagged.getParent() instanceof ViewGroup) {
                        ((ViewGroup) tagged.getParent()).removeView(tagged);
                    }
                }
            }
            overlayBarRef = null;
            overlayBarSignature = "";
        } catch (Throwable ignored) {
        }
    }

    private static View resolveFallbackOverlayContainer() {
        try {
            if (!isWatchPlayerVisible()) return null;
            Activity activity = AppForgeSettings.getCurrentActivity();
            if (activity == null) return null;
            String className = activity.getClass().getName();
            if (className.startsWith("dev.appforge.")) return null;
            if (activity.getWindow() == null) return null;
            View decor = activity.getWindow().getDecorView();
            if (decor == null) return null;
            String pkg = decor.getContext().getPackageName();
            int id = decor.getResources().getIdentifier(
                    "bottom_ui_container", "id", pkg);
            if (id != 0) {
                View found = decor.findViewById(id);
                if (found instanceof ViewGroup) {
                    overlayContainerRef = new WeakReference<View>(found);
                    return found;
                }
            }
            int overlayId = decor.getResources().getIdentifier(
                    "player_overlays_custom_views_container", "id", pkg);
            if (overlayId != 0) {
                View found = decor.findViewById(overlayId);
                if (found instanceof ViewGroup) {
                    overlayContainerRef = new WeakReference<View>(found);
                    return found;
                }
            }
            View content = decor.findViewById(android.R.id.content);
            if (content instanceof ViewGroup) {
                overlayContainerRef = new WeakReference<View>(content);
                return content;
            }
            if (decor instanceof ViewGroup) {
                overlayContainerRef = new WeakReference<View>(decor);
                return decor;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String buildOverlayBarSignature() {
        StringBuilder sb = new StringBuilder();
        if (on(AppForgeSettings.KEY_PLAYER_SHOW_COPY_TIMESTAMP_URL_BUTTON)) sb.append("t");
        if (on(AppForgeSettings.KEY_PLAYER_SHOW_COPY_VIDEO_URL_BUTTON)) sb.append("c");
        if (on(AppForgeSettings.KEY_PLAYER_SHOW_LOOP_VIDEO_BUTTON)) sb.append("l").append(on(
                AppForgeSettings.KEY_PLAYER_ENABLE_LOOP_VIDEO) ? "1" : "0");
        if (on(AppForgeSettings.KEY_PLAYER_SHOW_SPEED_DIALOG_BUTTON)) sb.append("s");
        if (on(AppForgeSettings.KEY_PLAYER_SHOW_VIDEO_QUALITY_BUTTON)) sb.append("q");
        if (on(AppForgeSettings.KEY_PLAYER_EXTERNAL_DOWNLOADER)) sb.append("d");
        String sponsorLabel = AppForgeSponsorBlock.getOverlayButtonLabel();
        if (sponsorLabel != null && !sponsorLabel.isEmpty()) {
            sb.append("sb:").append(sponsorLabel);
        }
        String clientLabel = AppForgeMisc.getStatsClientLabel();
        if (clientLabel != null && !clientLabel.isEmpty()) {
            sb.append("cs:").append(clientLabel);
        }
        return sb.toString();
    }

    private static TextView makeStatusLabel(LinearLayout bar, String label) {
        TextView view = new TextView(bar.getContext());
        view.setText(label);
        view.setTextColor(0xFFFFFFFF);
        view.setTextSize(11f);
        view.setPadding(dp(bar, 8), dp(bar, 4), dp(bar, 8), dp(bar, 4));
        view.setSingleLine(true);
        view.setBackgroundColor(0x55000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(bar, 4);
        view.setLayoutParams(lp);
        return view;
    }

    private static TextView makeButton(LinearLayout bar, String label, View.OnClickListener listener) {
        TextView button = new TextView(bar.getContext());
        button.setText(label);
        button.setTextColor(0xFFFFFFFF);
        button.setTextSize(11f);
        button.setPadding(dp(bar, 8), dp(bar, 4), dp(bar, 8), dp(bar, 4));
        button.setSingleLine(true);
        button.setClickable(true);
        button.setFocusable(true);
        button.setBackgroundColor(0x55000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(bar, 4);
        button.setLayoutParams(lp);
        button.setOnClickListener(listener);
        return button;
    }

    private static int dp(View view, int value) {
        float density = 1f;
        try {
            density = view.getResources().getDisplayMetrics().density;
        } catch (Throwable ignored) {
        }
        return Math.round(value * density);
    }

    private static void copyVideoUrl(boolean withTime) {
        final Context context = AppForgeSettings.getAppContext();
        if (context == null) return;
        String id = currentVideoId;
        if (id == null || id.isEmpty()) {
            Toast.makeText(context, "No video is playing", Toast.LENGTH_SHORT).show();
            return;
        }
        String url = "https://www.youtube.com/watch?v=" + id;
        if (withTime) {
            long ms = currentPlaybackTimeMs();
            if (ms > 0L) url += "&t=" + (ms / 1000L) + "s";
        }
        url = AppForgeMisc.sanitizeSharedUrl(url);
        try {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(
                    Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("YouTube URL", url));
                Toast.makeText(context, "Copied: " + url, Toast.LENGTH_SHORT).show();
                logAction("Copied URL " + url);
            }
        } catch (Throwable error) {
            logAction("copy failed: " + error);
        }
    }

    private static long currentPlaybackTimeMs() {
        return currentPlaybackTimeMsInternal(true);
    }

    /** Quiet playback-time lookup used by the SponsorBlock polling loop. */
    static long playbackTimeMsQuiet() {
        return currentPlaybackTimeMsInternal(false);
    }

    /** Best-effort playback duration lookup via the player controller. */
    static long playbackDurationMsQuiet() {
        Object controller = getPlayerController();
        if (controller == null) return 0L;
        String[] methods = new String[] { "bf", "i", "g" };
        for (String name : methods) {
            try {
                Class<?> type = controller.getClass();
                while (type != null && type != Object.class) {
                    try {
                        Method method = type.getDeclaredMethod(name);
                        if (method.getParameterTypes().length != 0) break;
                        method.setAccessible(true);
                        Object value = method.invoke(controller);
                        if (value instanceof Long) {
                            long duration = ((Long) value).longValue();
                            if (duration > 1000L) return duration;
                        }
                        break;
                    } catch (NoSuchMethodException missing) {
                        type = type.getSuperclass();
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return 0L;
    }

    private static long currentPlaybackTimeMsInternal(boolean logErrors) {
        Object controller = getPlayerController();
        if (controller == null) {
            if (logErrors) logAction("No playback controller for timestamp");
            return 0L;
        }
        Class<?> type = controller.getClass();
        while (type != null && type != Object.class) {
            try {
                Method method = type.getDeclaredMethod("be");
                method.setAccessible(true);
                Object value = method.invoke(controller);
                if (value instanceof Long) {
                    long time = ((Long) value).longValue();
                    return time < 0 ? 0L : time;
                }
            } catch (NoSuchMethodException missing) {
            } catch (Throwable error) {
                if (logErrors) logAction("Playback time lookup failed: " + error);
                return 0L;
            }
            type = type.getSuperclass();
        }
        if (logErrors) logAction("Playback time method not found");
        return 0L;
    }

    /** Rebuilds/updates the inline Return YouTube Dislike label below Like/Dislike. */
    static void refreshReturnYouTubeDislikeOverlay() {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    Activity activity = AppForgeSettings.getCurrentActivity();
                    View decor = activity != null && activity.getWindow() != null
                            ? activity.getWindow().getDecorView() : null;
                    updateInlineRyd(activity, decor);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** Called from AppForgeTheme's throttled UI pass for the current screen. */
    public static void applyRuntimeUi(Activity activity, View decor) {
        try {
            updateInlineRyd(activity, decor);
        } catch (Throwable ignored) {
        }
        try {
            if (!isWatchPlayerVisible(activity)) {
                removeOverlayBar();
            }
        } catch (Throwable ignored) {
        }
    }

    /** True when the current Activity has a visible attached watch player. */
    public static boolean isWatchPlayerVisible() {
        try {
            return isWatchPlayerVisible(AppForgeSettings.getCurrentActivity());
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean isWatchPlayerVisible(Activity activity) {
        try {
            if (activity == null) return false;
            String className = activity.getClass().getName();
            if (className.startsWith("dev.appforge.")) return false;
            if (activity.getWindow() == null) return false;
            View decor = activity.getWindow().getDecorView();
            if (decor == null) return false;
            String pkg = decor.getContext().getPackageName();
            int playerId = decor.getResources().getIdentifier(
                    "watch_player", "id", pkg);
            if (playerId == 0) return false;
            View player = decor.findViewById(playerId);
            if (player == null || !player.isAttachedToWindow()
                    || player.getVisibility() != View.VISIBLE
                    || player.getWidth() <= 0 || player.getHeight() <= 0) {
                return false;
            }
            Rect visible = new Rect();
            if (!player.getGlobalVisibleRect(visible)) return false;
            return visible.width() > 0 && visible.height() > 0;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void updateInlineRyd(Activity activity, View decor) {
        try {
            if (activity == null || decor == null || !isWatchPlayerVisible(activity)) {
                removeInlineRyd();
                return;
            }
            String label = AppForgeReturnYouTubeDislike.getOverlayLabel();
            if (label == null || label.isEmpty()) {
                removeInlineRyd();
                return;
            }
            View likeButton = findWatchLikeActionView(decor);
            if (likeButton == null) {
                removeInlineRyd();
                return;
            }
            Rect likeRect = new Rect();
            if (!likeButton.getGlobalVisibleRect(likeRect)
                    || likeRect.width() <= 0 || likeRect.height() <= 0) {
                removeInlineRyd();
                return;
            }
            FrameLayout container = findInlineRydContainer(decor);
            if (container == null) {
                removeInlineRyd();
                return;
            }
            Rect containerRect = new Rect();
            if (!container.getGlobalVisibleRect(containerRect)) {
                removeInlineRyd();
                return;
            }
            int density = (int) Math.max(1f,
                    activity.getResources().getDisplayMetrics().density);
            int left = likeRect.left - containerRect.left
                    - container.getPaddingLeft() + density;
            int top = likeRect.bottom - containerRect.top
                    - container.getPaddingTop() + density;
            int maxTop = container.getHeight() - 20 * density;
            if (maxTop > 0 && top > maxTop) {
                removeInlineRyd();
                return;
            }
            String signature = label + "@" + left + "," + top;
            WeakReference<TextView> viewRef = rydInlineViewRef;
            TextView view = viewRef == null ? null : viewRef.get();
            if (view == null) {
                view = new TextView(container.getContext());
                view.setTag("appforge_ryd_inline");
                view.setTextSize(11f);
                view.setTextColor(AppForgeTheme.getActiveSubtleColor());
                view.setSingleLine(true);
                view.setIncludeFontPadding(false);
                view.setBackgroundColor(0x00000000);
                view.setPadding(0, 0, 0, 0);
                rydInlineViewRef = new WeakReference<TextView>(view);
                rydInlineParentRef = new WeakReference<View>(container);
            } else {
                WeakReference<View> parentRef = rydInlineParentRef;
                View oldParent = parentRef == null ? null : parentRef.get();
                if (oldParent != container && view.getParent() instanceof ViewGroup) {
                    ((ViewGroup) view.getParent()).removeView(view);
                }
                rydInlineParentRef = new WeakReference<View>(container);
            }
            if (view.getParent() == null) {
                container.addView(view);
            }
            if (!signature.equals(rydInlineSignature)) {
                view.setText(label);
                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.START);
                params.leftMargin = left;
                params.topMargin = Math.max(0, top);
                view.setLayoutParams(params);
                rydInlineSignature = signature;
            }
            if (view.getVisibility() != View.VISIBLE) view.setVisibility(View.VISIBLE);
        } catch (Throwable ignored) {
            removeInlineRyd();
        }
    }

    private static void removeInlineRyd() {
        try {
            WeakReference<TextView> ref = rydInlineViewRef;
            TextView view = ref == null ? null : ref.get();
            if (view != null && view.getParent() instanceof ViewGroup) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
            rydInlineViewRef = null;
            rydInlineParentRef = null;
            rydInlineSignature = "";
        } catch (Throwable ignored) {
        }
    }

    private static View findWatchLikeActionView(View decor) {
        try {
            if (decor == null) return null;
            int screenH = decor.getResources().getDisplayMetrics().heightPixels;
            if (screenH <= 0) screenH = 2160;
            float density = decor.getResources().getDisplayMetrics().density;
            if (density <= 0f) density = 3f;
            return findWatchLikeActionView(decor, screenH, density, 0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static View findWatchLikeActionView(View root, int screenH,
                                                float density, int depth) {
        try {
            if (root == null || pathTooDeep(depth)
                    || root.getVisibility() != View.VISIBLE) {
                return null;
            }
            CharSequence desc = root.getContentDescription();
            if (desc != null && desc.toString().toLowerCase(
                    java.util.Locale.ROOT).contains("like this video")) {
                Rect rect = new Rect();
                if (root.getGlobalVisibleRect(rect)
                        && rect.width() > 0 && rect.height() > 0
                        && rect.top >= 0 && rect.top < screenH * 0.6f
                        && rect.height() <= (int) (100f * density)
                        && rect.width() <= (int) (140f * density)) {
                    return root;
                }
            }
            if (root instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) root;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View found = findWatchLikeActionView(group.getChildAt(i),
                            screenH, density, depth + 1);
                    if (found != null) return found;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean pathTooDeep(int depth) {
        return depth > 80;
    }

    private static View findTextContentDescView(View root, String needle) {
        try {
            if (root == null || root.getVisibility() != View.VISIBLE) return null;
            CharSequence desc = root.getContentDescription();
            if (desc != null && desc.toString().toLowerCase(java.util.Locale.ROOT)
                    .contains(needle)) {
                return root;
            }
            if (root instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) root;
                for (int i = 0; i < group.getChildCount(); i++) {
                    View found = findTextContentDescView(group.getChildAt(i), needle);
                    if (found != null) return found;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static FrameLayout findInlineRydContainer(View decor) {
        try {
            String pkg = decor.getContext().getPackageName();
            int id = decor.getResources().getIdentifier(
                    "bottom_ui_container", "id", pkg);
            if (id != 0) {
                View found = decor.findViewById(id);
                if (found instanceof FrameLayout) return (FrameLayout) found;
            }
            View content = decor.findViewById(android.R.id.content);
            if (content instanceof FrameLayout) return (FrameLayout) content;
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Rebuilds the overlay button bar so SponsorBlock Skip/Undo actions appear promptly. */
    static void refreshSponsorOverlay() {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    overlayBarSignature = "";
                    installOverlayButtons();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static void showSpeedDialog(View anchor) {
        final Context context = anchor.getContext();
        final String[] labels = AppForgeVideo.getSpeedLabels();
        final float[] values = AppForgeVideo.getSpeedValues();
        try {
            new AlertDialog.Builder(context)
                    .setTitle("Playback speed")
                    .setItems(labels, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            setPlaybackSpeed(values[which]);
                            Toast.makeText(context, "Speed: " + labels[which], Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        } catch (Throwable ignored) {
        }
    }

    public static void applyPlaybackSpeed(float speed) {
        setPlaybackSpeed(speed);
    }

    private static void setPlaybackSpeed(float speed) {
        Object controller = getPlayerController();
        if (controller == null) return;
        try {
            Method method = controller.getClass().getMethod("V", float.class);
            method.setAccessible(true);
            method.invoke(controller, Float.valueOf(speed));
            logAction("Playback speed set to " + speed);
        } catch (Throwable error) {
            logAction("speed change failed: " + error);
        }
    }

    private static void showQualityDialog(View anchor) {
        final Context context = anchor.getContext();
        final String[] qualities = {"Auto", "1080p", "720p", "480p", "360p", "240p", "144p"};
        try {
            new AlertDialog.Builder(context)
                    .setTitle("Video quality")
                    .setItems(qualities, new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            Toast.makeText(context,
                                    "Use YouTube's quality menu for " + qualities[which],
                                    Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Close", null)
                    .show();
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // External downloader
    // ------------------------------------------------------------------

    public static boolean inAppDownloadButtonOnClick(String videoId) {
        if (videoId == null || videoId.isEmpty()) return false;
        Context context = AppForgeSettings.getCurrentActivity();
        if (context == null) context = AppForgeSettings.getAppContext();
        if (context == null) return false;
        if (on(AppForgeSettings.KEY_PLAYER_EXTERNAL_DOWNLOADER_ACTION_BUTTON)) {
            launchExternalDownloader(context, videoId);
            logAction("External downloader override for " + videoId);
            // Consume the click even if the external app is missing so
            // YouTube's own offline flow never enters its loading spinner.
            return true;
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_DOWNLOAD_IN_APP_ENABLED)
                && on(AppForgeSettings.KEY_DOWNLOAD_IN_APP_ENABLED)) {
            boolean opened = AppForgeDownloads.openDownloadDialog(context, videoId);
            if (opened) {
                logAction("In-app downloader for " + videoId);
            }
            return opened;
        }
        return false;
    }

    private static boolean launchExternalDownloader(Context context, String videoId) {
        if (context == null) return false;
        String id = videoId == null ? "" : videoId.trim();
        if (id.isEmpty() || "null".equals(id)) {
            Toast.makeText(context, "No video is playing", Toast.LENGTH_SHORT).show();
            return false;
        }
        String packageName = AppForgeSettings.getString(
                AppForgeSettings.KEY_PLAYER_EXTERNAL_DOWNLOADER_PACKAGE_NAME,
                "com.deniscerri.ytdl");
        if (packageName == null) packageName = "";
        packageName = packageName.trim();
        String url = "https://www.youtube.com/watch?v=" + id;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (!packageName.isEmpty()) {
                PackageManager pm = context.getPackageManager();
                try {
                    pm.getPackageInfo(packageName, 0);
                } catch (Throwable missing) {
                    Toast.makeText(context,
                            "Downloader app not installed: " + packageName,
                            Toast.LENGTH_LONG).show();
                    return false;
                }
                intent.setPackage(packageName);
            }
            context.startActivity(intent);
            return true;
        } catch (Throwable error) {
            Toast.makeText(context, "Could not open external downloader", Toast.LENGTH_SHORT).show();
            logAction("external downloader failed: " + error);
            return false;
        }
    }

    // ------------------------------------------------------------------
    // Miniplayer
    // ------------------------------------------------------------------

    public static String getMiniplayerType() {
        return AppForgeSettings.getString(
                AppForgeSettings.KEY_PLAYER_MINIPLAYER_TYPE,
                AppForgeSettings.PLAYER_MINIPLAYER_TYPE_DEFAULT);
    }

    private static boolean isModernMiniplayerType(String type) {
        return AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_1.equals(type)
                || AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_2.equals(type)
                || AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_3.equals(type)
                || AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_4.equals(type);
    }

    private static int modernMiniplayerNumber(String type) {
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_1.equals(type)) return 1;
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_2.equals(type)) return 2;
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_3.equals(type)) return 3;
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_4.equals(type)) return 4;
        return 0;
    }

    private static boolean isDefaultMiniplayerType() {
        String type = getMiniplayerType();
        return type == null || type.isEmpty()
                || AppForgeSettings.PLAYER_MINIPLAYER_TYPE_DEFAULT.equals(type);
    }

    public static boolean getMiniplayerOnCloseHandler(boolean original) {
        String type = getMiniplayerType();
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_DISABLED.equals(type)) return true;
        if (isDefaultMiniplayerType()) return original;
        return false;
    }

    public static boolean getLegacyTabletMiniplayerOverride(boolean original) {
        String type = getMiniplayerType();
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_DISABLED.equals(type)
                || AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MINIMAL.equals(type)) {
            return false;
        }
        return original;
    }

    public static boolean getModernMiniplayerOverride(boolean original) {
        if (isDefaultMiniplayerType()) return original;
        return isModernMiniplayerType(getMiniplayerType());
    }

    public static int getModernMiniplayerOverrideType(int original) {
        int number = modernMiniplayerNumber(getMiniplayerType());
        return number == 0 ? original : number;
    }

    public static boolean getModernFeatureFlagsActiveOverride(boolean original) {
        if (isDefaultMiniplayerType()) return original;
        return isModernMiniplayerType(getMiniplayerType());
    }

    public static boolean getMiniplayerDoubleTapAction(boolean original) {
        if (isDefaultMiniplayerType()) return original;
        return true;
    }

    private static boolean miniplayerDragEnabled() {
        String type = getMiniplayerType();
        return isModernMiniplayerType(type)
                && !on(AppForgeSettings.KEY_PLAYER_DISABLE_MINIPLAYER_DRAG_AND_DROP);
    }

    private static boolean miniplayerHorizontalDragEnabled() {
        return miniplayerDragEnabled()
                && !on(AppForgeSettings.KEY_PLAYER_DISABLE_MINIPLAYER_HORIZONTAL_DRAG);
    }

    public static boolean getMiniplayerDragAndDrop(boolean original) {
        if (isDefaultMiniplayerType()) return original;
        return miniplayerDragEnabled();
    }

    public static boolean getRoundedCorners(boolean original) {
        if (isDefaultMiniplayerType()) return original;
        return isModernMiniplayerType(getMiniplayerType())
                && !on(AppForgeSettings.KEY_PLAYER_DISABLE_MINIPLAYER_ROUNDED_CORNERS);
    }

    public static boolean getHorizontalDrag(boolean original) {
        if (isDefaultMiniplayerType()) return original;
        return miniplayerHorizontalDragEnabled();
    }

    public static boolean getMaximizeAnimation(boolean original) {
        if (miniplayerHorizontalDragEnabled()) return true;
        return original;
    }

    public static int getMiniplayerDefaultSize(int original) {
        if (!isModernMiniplayerType(getMiniplayerType())) return original;
        int size = AppForgeSettings.getInt(AppForgeSettings.KEY_PLAYER_MINIPLAYER_INITIAL_SIZE, 192);
        return clamp(size, 170, 420);
    }

    private static boolean hideMiniplayerOverlayButtons() {
        return on(AppForgeSettings.KEY_PLAYER_HIDE_MINIPLAYER_OVERLAY_BUTTONS);
    }

    private static boolean hideMiniplayerSubtexts() {
        String type = getMiniplayerType();
        boolean eligible = AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_1.equals(type)
                || AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_3.equals(type)
                || AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_4.equals(type);
        return eligible && on(AppForgeSettings.KEY_PLAYER_HIDE_MINIPLAYER_SUBTEXTS);
    }

    public static void adjustMiniplayerOpacity(View view) {
        if (!(view instanceof ImageView)) return;
        if (!AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_1.equals(getMiniplayerType())) return;
        int opacity = clamp(AppForgeSettings.getInt(
                AppForgeSettings.KEY_PLAYER_MINIPLAYER_OPACITY, 100), 0, 100);
        ((ImageView) view).setImageAlpha((opacity * 255) / 100);
    }

    public static void hideMiniplayerExpandClose(View view) {
        if (view != null && hideMiniplayerOverlayButtons()) removeFromParent(view);
    }

    public static void hideMiniplayerActionButton(View view) {
        if (view != null && hideMiniplayerOverlayButtons()
                && AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_4.equals(getMiniplayerType())) {
            removeFromParent(view);
        }
    }

    public static void hideMiniplayerRewindForward(View view) {
        if (view != null && hideMiniplayerOverlayButtons()) removeFromParent(view);
    }

    public static void hideMiniplayerSubTexts(View view) {
        if (view instanceof TextView && hideMiniplayerSubtexts()) {
            removeFromParent(view);
        }
    }

    private static void removeFromParent(View view) {
        try {
            view.setVisibility(View.GONE);
            ViewParent parent = view.getParent();
            if (parent instanceof ViewGroup) {
                ((ViewGroup) parent).removeView(view);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Utilities
    // ------------------------------------------------------------------

    private static int clamp(int value, int min, int max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    private static void logAction(String message) {
        int index = ACTION_LOGS.incrementAndGet();
        if (index > 100) return;
        try {
            AppForgeLog.info(TAG, message);
        } catch (Throwable ignored) {
        }
    }
}
