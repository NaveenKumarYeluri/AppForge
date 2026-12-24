package dev.appforge.settings;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.text.SpannableString;
import android.util.Log;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * Runtime Feed helpers injected into the clone.
 *
 * Implements the ReVanced-style Feed settings page:
 * - Elements/Litho component filters for feed surfaces, channel page
 *   components, shelves, surveys, movies, upload time/view count subtitle
 *   cleanup, mix playlists, keyword filtering, filter bars and feed overflow
 *   menu filtering.
 * - Small view hooks for filter bar heights, related chip cloud, album cards,
 *   latest videos buttons, the floating microphone button and header doodles.
 * - Channel tab filtering and the "You may like" search suggestion section.
 *
 * Implementation is independent AppForge code inspired by ReVanced's Feed and
 * layout component patches (see README Credits). Targets are located by
 * resolved resource IDs and bytecode shape in FeedPatch.kt.
 */
public final class AppForgeFeed {
    private static final String TAG = "AppForgeFeed";
    private static final AtomicInteger FILTER_LOGS = new AtomicInteger();
    private static final AtomicInteger ACTION_LOGS = new AtomicInteger();

    private static final String[] COMMUNITY_POST_PATTERNS = {
            "poll_post_responsive_root.e",
            "shared_post_root.e",
            "post_base_wrapper",
            "text_post_root.e",
            "images_post_root.e",
            "images_post_slim.e",
            "images_post_root_slim.e",
            "text_post_root_slim.e",
            "post_base_wrapper_slim.e",
            "poll_post_root.e",
            "videos_post_root.e",
            "post_shelf_slim.e",
            "videos_post_responsive_root.e",
            "text_post_responsive_root.e"
    };

    private static final String[] HORIZONTAL_SHELF_PATTERNS = {
            "horizontal_shelf_inline.e",
            "horizontal_tile_shelf.e",
            "horizontal_video_shelf.e",
            "horizontal_shelf.e"
    };

    private static final String[] MOVIE_PATTERNS = {
            "movie_and_show_upsell_card",
            "offer_module_root",
            "browsy_bar",
            "compact_movie",
            "compact_tvfilm_item",
            "horizontal_movie_shelf"
    };

    private static final String[] SURVEY_PATTERNS = {
            "slimline_survey",
            "feed_nudge",
            "in_feed_survey"
    };

    private static final String[] KEYWORD_START_PATHS = {
            "shorts_video_cell",
            "shorts_pivot_item.e",
            "home_video_with_context.e",
            "search_video_with_context.e",
            "video_with_context.e",
            "related_video_with_context.e",
            "video_lockup_with_attachment.e",
            "compact_video.e",
            "inline_shorts"
    };

    private static final String[] KEYWORD_CONTAINS_PATHS = {
            "shorts_lockup_cell.e",
            "video_card.e",
            "modern_type_shelf_header_content.e"
    };

    private static final String[] KEYWORD_PATH_EXCEPTIONS = {
            "metadata.e",
            "thumbnail.e",
            "avatar.e",
            "overflow_button.e"
    };

    private static final Pattern MULTI_SEPARATOR = Pattern.compile("\\s*[\\u2022\\u00b7]\\s*");
    private static final Pattern VIEW_COUNT_PATTERN = Pattern.compile(
            "^(?:no\\s+views|[\\d.,]+\\s*[kmb]?\\s+(?:views?|watching|waiting))$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern UPLOAD_TIME_PATTERN = Pattern.compile(
            "^(?:(?:streamed|premiered|live)\\s+)?\\d+\\s*(?:seconds?|secs?|sec|minutes?|mins?|min|hours?|hrs?|hr|days?|d|weeks?|w|months?|mo|years?|y|s|m|h)\\s+ago$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern STREAMED_AGO_PATTERN = Pattern.compile(
            "^(?:streamed|premiered)\\b.*\\bago$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LIVE_NOW_PATTERN = Pattern.compile(
            "^(?:live\\s+now|today|yesterday)$",
            Pattern.CASE_INSENSITIVE);

    private static volatile String cachedKeywordSource;
    private static volatile boolean cachedKeywordWhole;
    private static volatile List<KeywordRule> cachedKeywordRules = new ArrayList<KeywordRule>();

    private AppForgeFeed() {
    }

    private static final class KeywordRule {
        final String text;
        final boolean wholeWord;

        KeywordRule(String text, boolean wholeWord) {
            this.text = text;
            this.wholeWord = wholeWord;
        }
    }

    // ------------------------------------------------------------------
    // Element/Litho component filter
    // ------------------------------------------------------------------

    public static boolean isFiltered(String identifier, String path, byte[] buffer) {
        try {
            String id = identifier == null ? "" : identifier;
            String p = path == null ? "" : path;
            if (id.isEmpty() && p.isEmpty()) return false;
            byte[] buf = buffer == null ? new byte[0] : buffer;

            // Channel page buttons are limited to the channel header/profile.
            boolean channelHeader = p.contains("channel_profile.e") || p.contains("page_header.e");
            if (channelHeader) {
                if (on(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_COMMUNITY_BUTTON)
                        && containsToken(id, p, "community_button")) {
                    return filtered("channel-community-button", id, p);
                }
                if (on(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_JOIN_BUTTON)
                        && containsToken(id, p, "sponsor_button")) {
                    return filtered("channel-join-button", id, p);
                }
                if (on(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_STORE_BUTTON)
                        && containsToken(id, p, "header_store_button")) {
                    return filtered("channel-store-button", id, p);
                }
                if (on(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_SUBSCRIBE_BUTTON)
                        && containsToken(id, p, "subscribe_button")) {
                    return filtered("channel-subscribe-button", id, p);
                }
            }

            if (on(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_LINKS_PREVIEW)
                    && containsToken(id, p, "attribution.e")) {
                return filtered("links-preview", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_MEMBERS_SHELF)
                    && containsToken(id, p, "member_recognition_shelf")) {
                return filtered("members-shelf", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_FOR_YOU_SHELF)
                    && containsToken(id, p, "mixed_content_shelf")) {
                return filtered("for-you-shelf", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_HIDE_ARTIST_CARDS)
                    && containsToken(id, p, "official_card")) {
                return filtered("artist-cards", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_HIDE_CHIPS_SHELF)
                    && containsToken(id, p, "chips_shelf")) {
                return filtered("chips-shelf", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_HIDE_IMAGE_SHELF)
                    && containsToken(id, p, "image_shelf")) {
                return filtered("image-shelf", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_HIDE_LATEST_POSTS)
                    && containsToken(id, p, "post_shelf")) {
                return filtered("latest-posts", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_HIDE_VISUAL_SPACER)
                    && containsToken(id, p, "cell_divider")) {
                return filtered("visual-spacer", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_HIDE_NOTIFY_ME_BUTTON)
                    && containsToken(id, p, "set_reminder_button")) {
                return filtered("notify-me", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_HIDE_VIDEO_RECOMMENDATION_LABELS)
                    && containsToken(id, p, "endorsement_header_footer.e")) {
                return filtered("recommendation-labels", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_HIDE_SHOW_MORE_BUTTON)
                    && (containsToken(id, p, "expand_button") || containsToken(id, p, "load_more_button"))) {
                return filtered("show-more-button", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_HIDE_YOU_MAY_LIKE_SECTION)
                    && containsToken(id, p, "you_may_like")) {
                return filtered("you-may-like", id, p);
            }

            if (on(AppForgeSettings.KEY_FEED_HIDE_COMMUNITY_POSTS)
                    && !p.contains("|comment.")
                    && !kCommentsPath(p)
                    && matches(id, p, COMMUNITY_POST_PATTERNS)) {
                return filtered("community-posts", id, p);
            }

            if (on(AppForgeSettings.KEY_FEED_HIDE_SURVEYS)
                    && matches(id, p, SURVEY_PATTERNS)) {
                return filtered("surveys", id, p);
            }

            if (on(AppForgeSettings.KEY_FEED_HIDE_MOVIES_SECTION)
                    && (matches(id, p, MOVIE_PATTERNS)
                    || (p.contains("video_lockup_with_attachment.e")
                    && containsAscii(buf, "FEstorefront")))) {
                return filtered("movies-section", id, p);
            }

            if (on(AppForgeSettings.KEY_FEED_HIDE_MIX_PLAYLISTS)
                    && containsAscii(buf, "&list=")
                    && !containsAscii(buf, "cell_description_body")
                    && !containsAscii(buf, "channel_profile")
                    && !p.contains("structured_description")
                    && !p.contains("video_metadata")
                    && !p.contains("|comment.")
                    && !p.contains("library_recent_shelf")
                    && !p.contains("comment_thread")) {
                return filtered("mix-playlists", id, p);
            }

            if (isHorizontalShelf(id, p)) {
                if (on(AppForgeSettings.KEY_FEED_HIDE_TICKET_SHELF)
                        && containsAscii(buf, "ticket_item.e")) {
                    return filtered("ticket-shelf", id, p);
                }
                if (on(AppForgeSettings.KEY_FEED_HIDE_HORIZONTAL_SHELVES)
                        && !p.contains("channel_profile")
                        && !p.contains("structured_description")
                        && !containsAscii(buf, "cell_description_body")
                        && !p.contains("|comment.")) {
                    return filtered("horizontal-shelves", id, p);
                }
            }

            // Feed filter bar surfaces.
            if (on(AppForgeSettings.KEY_FEED_FILTER_BAR_HIDE_IN_FEEDS)
                    && containsToken(id, p, "subscriptions_chip_bar")) {
                return filtered("filter-bar-feed", id, p);
            }
            if (on(AppForgeSettings.KEY_FEED_FILTER_BAR_HIDE_IN_WATCH_HISTORY)
                    && isPlainChipBar(id, p)
                    && "LIBRARY".equals(AppForgeShorts.currentNavigationTab())) {
                return filtered("filter-bar-history", id, p);
            }

            // Keyword filtering on video cards.
            if (isKeywordCardPath(p) && !isKeywordPathException(p)
                    && keywordEnabledForSurface(id, p)
                    && matchesKeywords(buf)) {
                return filtered("keyword-content", id, p);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean kCommentsPath(String p) {
        return p.startsWith("comments_") || p.startsWith("|comments_")
                || p.contains("comment_thread");
    }

    private static boolean isHorizontalShelf(String id, String p) {
        if (!matches(id, p, HORIZONTAL_SHELF_PATTERNS)) return false;
        return true;
    }

    private static boolean containsToken(String id, String p, String token) {
        if (id.contains(token) || p.contains(token)) return true;
        return false;
    }

    private static boolean isPlainChipBar(String id, String p) {
        if (id.equals("chip_bar") || id.startsWith("chip_bar.") || id.startsWith("chip_bar|")) {
            return true;
        }
        if (id.contains("chip_bar") && !id.contains("subscriptions_chip_bar")) {
            return true;
        }
        if (p.contains("subscriptions_chip_bar") || p.contains("chips_shelf")) return false;
        return p.startsWith("chip_bar") || p.contains("|chip_bar");
    }

    private static boolean matches(String id, String p, String[] patterns) {
        for (String pattern : patterns) {
            if (id.contains(pattern) || p.contains(pattern)) return true;
        }
        return false;
    }

    private static boolean isKeywordCardPath(String p) {
        for (String pattern : KEYWORD_START_PATHS) {
            if (p.startsWith(pattern) || p.contains("|" + pattern)) return true;
        }
        for (String pattern : KEYWORD_CONTAINS_PATHS) {
            if (p.contains(pattern)) return true;
        }
        return false;
    }

    private static boolean isKeywordPathException(String p) {
        for (String pattern : KEYWORD_PATH_EXCEPTIONS) {
            if (p.contains(pattern)) return true;
        }
        return false;
    }

    private static boolean keywordEnabledForSurface(String id, String p) {
        boolean home = on(AppForgeSettings.KEY_FEED_KEYWORD_HIDE_HOME);
        boolean subs = on(AppForgeSettings.KEY_FEED_KEYWORD_HIDE_SUBSCRIPTIONS);
        boolean search = on(AppForgeSettings.KEY_FEED_KEYWORD_HIDE_SEARCH);
        if (!home && !subs && !search) return false;

        boolean searchSurface = isSearchSurface(id, p);
        if (searchSurface) return search;

        String tab = AppForgeShorts.currentNavigationTab();
        if ("SUBSCRIPTIONS".equals(tab)) return subs;
        if ("LIBRARY".equals(tab) || "SHORTS".equals(tab)) return false;
        return home;
    }

    private static boolean isSearchSurface(String id, String p) {
        if (p.contains("search_video_with_context")
                || p.contains("modern_type_shelf_header_content")
                || p.contains("search_results")
                || p.contains("video_card.e")) {
            return true;
        }
        return AppForgeShorts.isSearchActive();
    }

    private static boolean matchesKeywords(byte[] buffer) {
        List<KeywordRule> rules = keywordRules();
        if (rules.isEmpty() || buffer == null || buffer.length == 0) return false;
        List<String> textRuns = extractTextRuns(buffer);
        if (textRuns.isEmpty()) return false;
        for (KeywordRule rule : rules) {
            String needle = rule.text.toLowerCase(Locale.ROOT);
            if (needle.isEmpty()) continue;
            for (String raw : textRuns) {
                if (raw.length() < needle.length()) continue;
                String text = raw.toLowerCase(Locale.ROOT);
                int from = 0;
                while (true) {
                    int index = text.indexOf(needle, from);
                    if (index < 0) break;
                    if (!rule.wholeWord || isWholeWordMatch(text, index, index + needle.length())) {
                        return true;
                    }
                    from = index + 1;
                }
            }
        }
        return false;
    }

    private static List<KeywordRule> keywordRules() {
        String source = AppForgeSettings.getString(AppForgeSettings.KEY_FEED_KEYWORD_LIST, "");
        boolean whole = on(AppForgeSettings.KEY_FEED_KEYWORD_MATCH_WHOLE_WORDS);
        if (source == null) source = "";
        if (source.equals(cachedKeywordSource) && whole == cachedKeywordWhole) {
            return cachedKeywordRules;
        }
        List<KeywordRule> rules = new ArrayList<KeywordRule>();
        String[] lines = source.split("\\r?\\n");
        for (String line : lines) {
            String value = line.trim();
            if (value.length() < 2) continue;
            boolean quoted = value.length() >= 4 && value.startsWith("\"") && value.endsWith("\"");
            if (quoted) value = value.substring(1, value.length() - 1).trim();
            if (value.length() < 2) continue;
            rules.add(new KeywordRule(value, whole || quoted));
        }
        cachedKeywordSource = source;
        cachedKeywordWhole = whole;
        cachedKeywordRules = rules;
        return rules;
    }

    private static List<String> extractTextRuns(byte[] buffer) {
        List<String> runs = new ArrayList<String>();
        StringBuilder run = new StringBuilder();
        int index = 0;
        while (index < buffer.length) {
            int b = buffer[index] & 0xFF;
            if (b >= 0x20 && b <= 0x7E) {
                run.append((char) b);
                index++;
                continue;
            }
            if (b >= 0xC2 && b <= 0xF4) {
                int length = b < 0xE0 ? 2 : (b < 0xF0 ? 3 : 4);
                if (index + length <= buffer.length) {
                    boolean valid = true;
                    for (int offset = 1; offset < length; offset++) {
                        int cont = buffer[index + offset] & 0xFF;
                        if ((cont & 0xC0) != 0x80) {
                            valid = false;
                            break;
                        }
                    }
                    if (valid) {
                        try {
                            run.append(new String(buffer, index, length, StandardCharsets.UTF_8));
                            index += length;
                            continue;
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            flushTextRun(run, runs);
            index++;
        }
        flushTextRun(run, runs);
        return runs;
    }

    private static void flushTextRun(StringBuilder run, List<String> runs) {
        if (run.length() == 0) return;
        String value = run.toString().trim();
        run.setLength(0);
        if (value.length() < 2) return;
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")
                || lower.contains("googlevideo.com") || lower.contains("ytimg.com")
                || lower.contains("ggpht.com") || lower.contains("youtube.com/")) {
            return;
        }
        runs.add(value);
    }

    private static boolean isWholeWordMatch(String text, int start, int end) {
        if (start > 0 && isWordChar(text.charAt(start - 1))) return false;
        if (end < text.length() && isWordChar(text.charAt(end))) return false;
        return true;
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private static boolean on(String key) {
        return AppForgeSettings.isEnabled(key);
    }

    private static boolean filtered(String kind, String id, String path) {
        int index = FILTER_LOGS.incrementAndGet();
        if (index <= 120) {
            try {
                Log.i(TAG, "Filtered feed-" + kind + " id=" + preview(id) + " path=" + preview(path));
            } catch (Throwable ignored) {
            }
        }
        return true;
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
    // View hooks: filter bars, cards, buttons, doodles
    // ------------------------------------------------------------------

    public static int hideFeedFilterBarHeight(int original) {
        try {
            return on(AppForgeSettings.KEY_FEED_FILTER_BAR_HIDE_IN_FEEDS) ? 0 : original;
        } catch (Throwable ignored) {
            return original;
        }
    }

    public static int hideSearchFilterBarHeight(int original) {
        try {
            return on(AppForgeSettings.KEY_FEED_FILTER_BAR_HIDE_IN_SEARCH_RESULTS) ? 0 : original;
        } catch (Throwable ignored) {
            return original;
        }
    }

    public static void hideRelatedFilterBarView(View view) {
        if (view == null) return;
        try {
            if (on(AppForgeSettings.KEY_FEED_FILTER_BAR_HIDE_IN_RELATED_VIDEOS)) {
                collapseView(view);
                logAction("Hid related videos filter bar");
            }
        } catch (Throwable ignored) {
        }
    }

    public static void hideAlbumCard(View view) {
        if (view == null) return;
        try {
            if (on(AppForgeSettings.KEY_FEED_HIDE_ALBUM_CARDS)) {
                collapseView(view);
                logAction("Hid album card");
            }
        } catch (Throwable ignored) {
        }
    }

    public static void hideLatestVideosButton(View view) {
        if (view == null) return;
        try {
            if (on(AppForgeSettings.KEY_FEED_HIDE_LATEST_VIDEOS_BUTTON)) {
                collapseView(view);
                logAction("Hid latest videos button");
            }
        } catch (Throwable ignored) {
        }
    }

    public static void hideFloatingMicrophoneButton(View view) {
        if (view == null) return;
        try {
            if (on(AppForgeSettings.KEY_FEED_HIDE_FLOATING_MICROPHONE_BUTTON)) {
                collapseView(view);
                logAction("Hid floating microphone button");
            }
        } catch (Throwable ignored) {
        }
    }

    public static void hideShowMoreButtonView(View view) {
        if (view == null) return;
        try {
            if (on(AppForgeSettings.KEY_FEED_HIDE_SHOW_MORE_BUTTON)) {
                collapseView(view);
                logAction("Hid show more button view");
            }
        } catch (Throwable ignored) {
        }
    }

    private static void collapseView(View view) {
        view.setVisibility(View.GONE);
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params != null) {
            params.width = 0;
            params.height = 0;
            view.setLayoutParams(params);
        }
    }

    /**
     * Replaces the header ImageView drawable. When Hide YouTube Doodles is
     * enabled the normal YouTube wordmark is used instead of the animated
     * doodle drawable supplied by YouTube.
     */
    public static void applyHeaderDrawable(ImageView view, Drawable doodle) {
        if (view == null) return;
        try {
            if (!on(AppForgeSettings.KEY_FEED_HIDE_YOUTUBE_DOODLES)) {
                view.setImageDrawable(doodle);
                return;
            }
            Drawable regular = resolveRegularHeaderLogo(view);
            if (regular != null) {
                view.setImageDrawable(regular);
                return;
            }
            if (view.getDrawable() == null && doodle != null) {
                view.setImageDrawable(doodle);
            }
        } catch (Throwable ignored) {
            try {
                view.setImageDrawable(doodle);
            } catch (Throwable ignoredAgain) {
            }
        }
    }

    private static Drawable resolveRegularHeaderLogo(ImageView view) {
        try {
            Context context = view.getContext();
            Resources resources = view.getResources();
            String pkg = context.getPackageName();
            int attr = resources.getIdentifier("ytWordmarkHeader", "attr", pkg);
            if (attr != 0) {
                TypedValue value = new TypedValue();
                if (context.getTheme().resolveAttribute(attr, value, true) && value.resourceId != 0) {
                    Drawable drawable = resources.getDrawable(value.resourceId);
                    if (drawable != null) return drawable;
                }
            }
            boolean dark = (resources.getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            String[] names = dark
                    ? new String[] { "yt_ringo2_wordmark_header_dark", "yt_wordmark_header_dark" }
                    : new String[] { "yt_ringo2_wordmark_header_light", "yt_wordmark_header_light" };
            for (String name : names) {
                int id = resources.getIdentifier(name, "drawable", pkg);
                if (id != 0) {
                    Drawable drawable = resources.getDrawable(id);
                    if (drawable != null) return drawable;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Feed metadata subtitle: hide upload time / view count
    // ------------------------------------------------------------------

    public static CharSequence transformFeedSubtitle(CharSequence input) {
        try {
            boolean hideViews = on(AppForgeSettings.KEY_FEED_HIDE_VIEW_COUNT);
            boolean hideUpload = on(AppForgeSettings.KEY_FEED_HIDE_UPLOAD_TIME);
            if ((!hideViews && !hideUpload) || input == null) return input;
            String text = input.toString();
            if (!text.contains("\u2022") && !text.contains("\u00b7")) return input;
            String[] parts = MULTI_SEPARATOR.split(text, -1);
            if (parts.length < 2) return input;
            List<String> kept = new ArrayList<String>();
            boolean changed = false;
            for (String part : parts) {
                String value = part.trim();
                if (value.isEmpty()) continue;
                if (hideViews && isViewCountSegment(value)) {
                    changed = true;
                    continue;
                }
                if (hideUpload && isUploadTimeSegment(value)) {
                    changed = true;
                    continue;
                }
                kept.add(value);
            }
            if (!changed) return input;
            StringBuilder builder = new StringBuilder();
            for (int index = 0; index < kept.size(); index++) {
                if (index > 0) builder.append(" \u2022 ");
                builder.append(kept.get(index));
            }
            return new SpannableString(builder.toString());
        } catch (Throwable ignored) {
            return input;
        }
    }

    private static boolean isViewCountSegment(String value) {
        return VIEW_COUNT_PATTERN.matcher(value).matches();
    }

    private static boolean isUploadTimeSegment(String value) {
        return UPLOAD_TIME_PATTERN.matcher(value).matches()
                || STREAMED_AGO_PATTERN.matcher(value).matches()
                || LIVE_NOW_PATTERN.matcher(value).matches();
    }

    // ------------------------------------------------------------------
    // Channel tabs, feed flyout menu filter, You may like section
    // ------------------------------------------------------------------

    public static boolean shouldHideChannelTab(String title) {
        try {
            if (title == null || title.isEmpty()) return false;
            if (!on(AppForgeSettings.KEY_FEED_ENABLE_CHANNEL_TAB_FILTER)) return false;
            for (String filter : settingsLines(AppForgeSettings.KEY_FEED_CHANNEL_TAB_FILTER)) {
                if (title.equalsIgnoreCase(filter)) {
                    logAction("Filtered channel tab " + title);
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static CharSequence filterFeedFlyoutMenuItem(CharSequence title) {
        try {
            if (title == null) return null;
            if (!on(AppForgeSettings.KEY_FEED_ENABLE_FEED_FLYOUT_MENU_FILTER)) return title;
            String value = title.toString();
            for (String filter : settingsLines(AppForgeSettings.KEY_FEED_FLYOUT_MENU_FILTER)) {
                if (value.equalsIgnoreCase(filter)) {
                    logAction("Filtered feed flyout item " + value);
                    return null;
                }
            }
        } catch (Throwable ignored) {
        }
        return title;
    }

    /**
     * Clears the "You may like" search suggestion section (the section with an
     * empty header) while keeping search history entries.
     */
    public static void filterYouMayLikeSuggestions(Object suggestions) {
        if (suggestions == null) return;
        try {
            if (!on(AppForgeSettings.KEY_FEED_HIDE_YOU_MAY_LIKE_SECTION)) return;
            String header = readFirstString(suggestions);
            if (header != null && !header.isEmpty()) return;
            Collection<?> collection = findCollectionField(suggestions);
            if (collection == null) return;
            Iterator<?> iterator = collection.iterator();
            int removed = 0;
            while (iterator.hasNext()) {
                Object item = iterator.next();
                if (!isSearchHistorySuggestion(item)) {
                    iterator.remove();
                    removed++;
                }
            }
            if (removed > 0) {
                logAction("Cleared " + removed + " You may like suggestions");
            }
        } catch (Throwable ignored) {
        }
    }

    private static String readFirstString(Object target) {
        try {
            Field named = findField(target.getClass(), "a");
            if (named != null && named.getType() == String.class) {
                named.setAccessible(true);
                Object value = named.get(target);
                if (value instanceof String) return (String) value;
            }
            for (Field field : allFields(target.getClass())) {
                if (field.getType() != String.class) continue;
                field.setAccessible(true);
                Object value = field.get(target);
                if (value instanceof String) return (String) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Collection<?> findCollectionField(Object target) {
        try {
            Field named = findField(target.getClass(), "c");
            if (named != null && Collection.class.isAssignableFrom(named.getType())) {
                named.setAccessible(true);
                Object value = named.get(target);
                if (value instanceof Collection) return (Collection<?>) value;
            }
            for (Field field : allFields(target.getClass())) {
                if (!Collection.class.isAssignableFrom(field.getType())) continue;
                field.setAccessible(true);
                Object value = field.get(target);
                if (value instanceof Collection) return (Collection<?>) value;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean isSearchHistorySuggestion(Object item) {
        if (item == null) return false;
        try {
            for (Field field : allFields(item.getClass())) {
                if (field.getType() != String.class) continue;
                field.setAccessible(true);
                Object value = field.get(item);
                if (value instanceof String && ((String) value).contains("/delete")) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static List<String> settingsLines(String key) {
        List<String> result = new ArrayList<String>();
        try {
            String value = AppForgeSettings.getString(key, "");
            if (value == null) return result;
            for (String line : value.split("\\r?\\n")) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) result.add(trimmed);
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private static Field findField(Class<?> type, String name) {
        Class<?> current = type;
        while (current != null && current != Object.class) {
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
        List<Field> fields = new ArrayList<Field>();
        Class<?> current = type;
        while (current != null && current != Object.class) {
            for (Field field : current.getDeclaredFields()) fields.add(field);
            current = current.getSuperclass();
        }
        return fields.toArray(new Field[0]);
    }

    private static void logAction(String message) {
        int index = ACTION_LOGS.incrementAndGet();
        if (index > 120) return;
        try {
            Log.i(TAG, message);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Empty bottom-sheet menu handling
    // ------------------------------------------------------------------

    /**
     * Called with the root view of MenuBottomSheetDialogFragment. When the
     * decoded menu contains no supported items YouTube leaves a loading
     * spinner on screen forever; dismiss that empty dialog instead.
     */
    public static void handleMenuSheetRoot(final Object fragment, View rootView) {
        if (fragment == null || rootView == null) return;
        try {
            rootView.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (hasMenuListChildren(rootView)) return;
                        Method dismiss = fragment.getClass().getMethod("dismiss");
                        dismiss.setAccessible(true);
                        dismiss.invoke(fragment);
                        logAction("Dismissed empty menu sheet");
                    } catch (Throwable ignored) {
                    }
                }
            }, 300L);
        } catch (Throwable ignored) {
        }
    }

    private static boolean hasMenuListChildren(View view) {
        if (view == null) return false;
        try {
            // Larjh.be() only returns a ListView/RecyclerView when the decoded
            // menu contains at least one supported item; an empty menu leaves
            // no list view in the content tree (PageFragment adds a spinner).
            if (view instanceof android.widget.ListView) return true;
            if (view.getClass().getName().contains("RecyclerView")) return true;
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int index = 0; index < group.getChildCount(); index++) {
                    if (hasMenuListChildren(group.getChildAt(index))) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
