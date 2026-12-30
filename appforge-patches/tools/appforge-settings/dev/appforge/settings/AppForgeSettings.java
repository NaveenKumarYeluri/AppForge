package dev.appforge.settings;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import org.json.JSONObject;

/**
 * Runtime patch settings shared by every patched YouTube class.
 *
 * The helper is injected into the clone by the AppForge Settings patch. Patch
 * hooks call {@link #isEnabled(String)} so users can enable or disable applied
 * patches from inside YouTube without re-patching.
 */
public final class AppForgeSettings {

    public static final String PREFS_NAME = "appforge_settings";
    public static final String KEY_HIDE_ADS_VIDEO = "hide_ads_video";
    public static final String KEY_HIDE_ADS_FEED = "hide_ads_feed";
    public static final String KEY_HIDE_ADS_SHORTS = "hide_ads_shorts";
    public static final String KEY_HIDE_ADS_OVERLAY = "hide_ads_overlay";
    public static final String KEY_HIDE_ADS_PROMOTION = "hide_ads_promotion";
    public static final String KEY_HIDE_ADS_CREATOR_STORE_SHELF = "hide_ads_creator_store_shelf";
    public static final String KEY_HIDE_ADS_END_SCREEN_STORE_BANNER = "hide_ads_end_screen_store_banner";
    public static final String KEY_HIDE_ADS_MERCHANDISE_BANNERS = "hide_ads_merchandise_banners";
    public static final String KEY_HIDE_ADS_PLAYER_POPUP_ADS = "hide_ads_player_popup_ads";
    public static final String KEY_HIDE_ADS_SELF_SPONSOR_CARDS = "hide_ads_self_sponsor_cards";
    public static final String KEY_HIDE_ADS_SHOPPING_LINKS = "hide_ads_shopping_links";
    public static final String KEY_HIDE_ADS_VIEW_PRODUCTS_BANNER = "hide_ads_view_products_banner";
    public static final String KEY_HIDE_ADS_YOUTUBE_PREMIUM_PROMOTIONS = "hide_ads_youtube_premium_promotions";
    public static final String KEY_BACKGROUND_PLAYBACK = "background_playback";
    public static final String KEY_FIX_VIDEO_PLAYBACK = "fix_video_playback";
    public static final String KEY_SPOOF_APP_VERSION = "spoof_app_version";
    public static final String KEY_SPOOF_APP_VERSION_TARGET = "spoof_app_version_target";
    public static final String KEY_CLONE_CRASH_LOG = "clone_crash_log";
    public static final String KEY_CUSTOM_THEME = "custom_theme";
    public static final String KEY_THEMES = "themes";
    public static final String KEY_DISABLE_HAPTIC_FEEDBACK = "disable_haptic_feedback";
    public static final String KEY_DISABLE_FORCED_AUTO_CAPTIONS = "disable_forced_auto_captions";
    public static final String KEY_DISABLE_QUIC_PROTOCOL = "disable_quic_protocol";
    public static final String KEY_OPEN_LINKS_EXTERNALLY = "open_links_externally";
    public static final String KEY_CHANGE_SHARE_SHEET = "change_share_sheet";
    public static final String KEY_DISABLE_RESUMING_SHORTS_ON_STARTUP = "disable_resuming_shorts_on_startup";
    public static final String KEY_SHORTS_AUTOPLAY = "shorts_autoplay";
    public static final String KEY_SHORTS_AUTOPLAY_BACKGROUND = "shorts_autoplay_background";
    public static final String KEY_DISABLE_SHORTS_BACKGROUND_PLAYBACK = "disable_shorts_background_playback";
    public static final String KEY_SHORTS_PLAYER_TYPE = "shorts_player_type";
    public static final String KEY_HIDE_SHORTS_CHANNEL = "hide_shorts_channel";
    public static final String KEY_HIDE_SHORTS_HOME = "hide_shorts_home";
    public static final String KEY_HIDE_SHORTS_SEARCH = "hide_shorts_search";
    public static final String KEY_HIDE_SHORTS_SUBSCRIPTIONS = "hide_shorts_subscriptions";
    public static final String KEY_HIDE_SHORTS_VIDEO_DESCRIPTION = "hide_shorts_video_description";
    public static final String KEY_HIDE_SHORTS_HISTORY = "hide_shorts_history";
    public static final String KEY_HIDE_SHORTS_LIKE_BUTTON = "hide_shorts_like_button";
    public static final String KEY_HIDE_SHORTS_DISLIKE_BUTTON = "hide_shorts_dislike_button";
    public static final String KEY_HIDE_SHORTS_COMMENTS_BUTTON = "hide_shorts_comments_button";
    public static final String KEY_HIDE_SHORTS_SHARE_BUTTON = "hide_shorts_share_button";
    public static final String KEY_HIDE_SHORTS_REMIX_BUTTON = "hide_shorts_remix_button";
    public static final String KEY_HIDE_SHORTS_SOUND_BUTTON = "hide_shorts_sound_button";
    public static final String KEY_HIDE_SHORTS_JOIN_BUTTON = "hide_shorts_join_button";
    public static final String KEY_HIDE_SHORTS_SUBSCRIBE_BUTTON = "hide_shorts_subscribe_button";
    public static final String KEY_HIDE_SHORTS_PAUSED_OVERLAY_BUTTONS = "hide_shorts_paused_overlay_buttons";
    public static final String KEY_HIDE_SHORTS_SAVE_SOUND_BUTTON = "hide_shorts_save_sound_button";
    public static final String KEY_HIDE_SHORTS_USE_SOUND_BUTTON = "hide_shorts_use_sound_button";
    public static final String KEY_HIDE_SHORTS_USE_TEMPLATE_BUTTON = "hide_shorts_use_template_button";
    public static final String KEY_HIDE_SHORTS_UPCOMING_BUTTON = "hide_shorts_upcoming_button";
    public static final String KEY_HIDE_SHORTS_EFFECT_BUTTON = "hide_shorts_effect_button";
    public static final String KEY_HIDE_SHORTS_GREEN_SCREEN_BUTTON = "hide_shorts_green_screen_button";
    public static final String KEY_HIDE_SHORTS_HASHTAG_BUTTON = "hide_shorts_hashtag_button";
    public static final String KEY_HIDE_SHORTS_LIVE_PREVIEW = "hide_shorts_live_preview";
    public static final String KEY_HIDE_SHORTS_NEW_POSTS_BUTTON = "hide_shorts_new_posts_button";
    public static final String KEY_HIDE_SHORTS_SHOP_BUTTON = "hide_shorts_shop_button";
    public static final String KEY_HIDE_SHORTS_TAGGED_PRODUCTS = "hide_shorts_tagged_products";
    public static final String KEY_HIDE_SHORTS_SEARCH_SUGGESTIONS = "hide_shorts_search_suggestions";
    public static final String KEY_HIDE_SHORTS_SUPER_THANKS_BUTTON = "hide_shorts_super_thanks_button";
    public static final String KEY_HIDE_SHORTS_STICKERS = "hide_shorts_stickers";
    public static final String KEY_HIDE_SHORTS_AI_BUTTON = "hide_shorts_ai_button";
    public static final String KEY_HIDE_SHORTS_AUTO_DUBBED_LABEL = "hide_shorts_auto_dubbed_label";
    public static final String KEY_HIDE_SHORTS_LOCATION_LABEL = "hide_shorts_location_label";
    public static final String KEY_HIDE_SHORTS_CHANNEL_BAR = "hide_shorts_channel_bar";
    public static final String KEY_HIDE_SHORTS_INFO_PANEL = "hide_shorts_info_panel";
    public static final String KEY_HIDE_SHORTS_VIDEO_LINK_LABEL = "hide_shorts_video_link_label";
    public static final String KEY_HIDE_SHORTS_VIDEO_TITLE = "hide_shorts_video_title";
    public static final String KEY_HIDE_SHORTS_SOUND_METADATA_LABEL = "hide_shorts_sound_metadata_label";
    public static final String KEY_HIDE_SHORTS_NAVIGATION_BAR = "hide_shorts_navigation_bar";
    public static final String SHORTS_PLAYER_TYPE_SHORTS = "SHORTS_PLAYER";
    public static final String SHORTS_PLAYER_TYPE_REGULAR = "REGULAR_PLAYER";
    public static final String SHORTS_PLAYER_TYPE_REGULAR_FULLSCREEN = "REGULAR_PLAYER_FULLSCREEN";
    public static final String KEY_DISABLE_LAYOUT_UPDATES = "disable_layout_updates";

    public static final String KEY_PLAYER_DISABLE_AMBIENT_MODE = "player_disable_ambient_mode_in_fullscreen";
    public static final String KEY_PLAYER_DISABLE_DOUBLE_TAP_CHAPTER_SKIP = "player_disable_double_tap_chapter_skip";
    public static final String KEY_PLAYER_DISABLE_ROLLING_NUMBER_ANIMATIONS = "player_disable_rolling_number_animations";
    public static final String KEY_PLAYER_ENABLE_LOOP_VIDEO = "player_enable_loop_video";
    public static final String KEY_PLAYER_EXIT_FULLSCREEN_AT_END = "player_exit_fullscreen_at_end_of_video";
    public static final String KEY_PLAYER_HIDE_AUTOPLAY_BUTTON = "player_hide_autoplay_button";
    public static final String KEY_PLAYER_HIDE_CAPTIONS_BUTTON = "player_hide_captions_button";
    public static final String KEY_PLAYER_HIDE_CAST_BUTTON = "player_hide_cast_button";
    public static final String KEY_PLAYER_HIDE_CHANNEL_BAR = "player_hide_channel_bar";
    public static final String KEY_PLAYER_HIDE_CHANNEL_WATERMARK = "player_hide_channel_watermark";
    public static final String KEY_PLAYER_HIDE_COLLAPSE_BUTTON = "player_hide_collapse_button";
    public static final String KEY_PLAYER_HIDE_CROWDFUNDING_BOX = "player_hide_crowdfunding_box";
    public static final String KEY_PLAYER_HIDE_EMERGENCY_BOXES = "player_hide_emergency_boxes";
    public static final String KEY_PLAYER_HIDE_END_SCREEN_CARDS = "player_hide_end_screen_cards";
    public static final String KEY_PLAYER_HIDE_END_SCREEN_SUGGESTED_VIDEO = "player_hide_end_screen_suggested_video";
    public static final String KEY_PLAYER_HIDE_FULLSCREEN_BUTTON = "player_hide_fullscreen_button";
    public static final String KEY_PLAYER_HIDE_INFO_CARDS = "player_hide_info_cards";
    public static final String KEY_PLAYER_HIDE_INFO_PANELS = "player_hide_info_panels";
    public static final String KEY_PLAYER_HIDE_JOIN_BUTTON = "player_hide_join_button";
    public static final String KEY_PLAYER_HIDE_LIVE_CHAT_REPLAY_BUTTON = "player_hide_live_chat_replay_button";
    public static final String KEY_PLAYER_HIDE_MEDICAL_PANELS = "player_hide_medical_panels";
    public static final String KEY_PLAYER_HIDE_PLAYER_CONTROLS_BACKGROUND = "player_hide_player_controls_background";
    public static final String KEY_PLAYER_HIDE_PLAYER_POPUP_PANELS = "player_hide_player_popup_panels";
    public static final String KEY_PLAYER_HIDE_PREVIOUS_NEXT_BUTTONS = "player_hide_previous_next_buttons";
    public static final String KEY_PLAYER_HIDE_QUICK_ACTIONS = "player_hide_quick_actions";
    public static final String KEY_PLAYER_HIDE_RELATED_VIDEOS = "player_hide_related_videos";
    public static final String KEY_PLAYER_HIDE_RELATED_VIDEOS_OVERLAY = "player_hide_related_videos_overlay";
    public static final String KEY_PLAYER_HIDE_SUBSCRIBERS_GUIDELINES = "player_hide_subscribers_guidelines";
    public static final String KEY_PLAYER_HIDE_TIMED_REACTIONS = "player_hide_timed_reactions";
    public static final String KEY_PLAYER_HIDE_VIDEO_TITLE = "player_hide_video_title";
    public static final String KEY_PLAYER_OPEN_VIDEOS_FULLSCREEN_PORTRAIT = "player_open_videos_in_fullscreen_portrait";
    public static final String KEY_PLAYER_OVERLAY_OPACITY = "player_overlay_opacity";
    public static final String KEY_PLAYER_SHOW_COPY_TIMESTAMP_URL_BUTTON = "player_show_copy_timestamp_url_button";
    public static final String KEY_PLAYER_SHOW_COPY_VIDEO_URL_BUTTON = "player_show_copy_video_url_button";
    public static final String KEY_PLAYER_SHOW_LOOP_VIDEO_BUTTON = "player_show_loop_video_button";
    public static final String KEY_PLAYER_SHOW_SPEED_DIALOG_BUTTON = "player_show_speed_dialog_button";
    public static final String KEY_PLAYER_SHOW_VIDEO_QUALITY_BUTTON = "player_show_video_quality_button";
    public static final String KEY_PLAYER_DISABLE_LIKE_SUBSCRIBE_GLOW = "player_disable_like_subscribe_glow";
    public static final String KEY_PLAYER_HIDE_COMMENTS_BUTTON = "player_hide_comments_button";
    public static final String KEY_PLAYER_HIDE_DOWNLOAD_BUTTON = "player_hide_download_button";
    public static final String KEY_PLAYER_HIDE_LIKE_DISLIKE_BUTTON = "player_hide_like_dislike_button";
    public static final String KEY_PLAYER_HIDE_REMIX_BUTTON = "player_hide_remix_button";
    public static final String KEY_PLAYER_HIDE_SAVE_BUTTON = "player_hide_save_button";
    public static final String KEY_PLAYER_HIDE_SHARE_BUTTON = "player_hide_share_button";
    public static final String KEY_PLAYER_HIDE_AI_CHAT_SUMMARY = "player_hide_ai_chat_summary";
    public static final String KEY_PLAYER_HIDE_AI_COMMENTS_SUMMARY = "player_hide_ai_comments_summary";
    public static final String KEY_PLAYER_HIDE_CHANNEL_GUIDELINES = "player_hide_channel_guidelines";
    public static final String KEY_PLAYER_HIDE_COMMENTS_BY_MEMBERS_HEADER = "player_hide_comments_by_members_header";
    public static final String KEY_PLAYER_HIDE_COMMENTS_SECTION = "player_hide_comments_section";
    public static final String KEY_PLAYER_HIDE_COMMENTS_SECTION_HOME_FEED = "player_hide_comments_section_in_home_feed";
    public static final String KEY_PLAYER_HIDE_COMMUNITY_GUIDELINES = "player_hide_community_guidelines";
    public static final String KEY_PLAYER_HIDE_COMMENTS_CREATE_A_SHORT_BUTTON = "player_hide_comments_create_a_short_button";
    public static final String KEY_PLAYER_HIDE_COMMENTS_EMOJI_TIMESTAMP_BUTTONS = "player_hide_comments_emoji_and_timestamp_buttons";
    public static final String KEY_PLAYER_HIDE_COMMENTS_PREVIEW_COMMENT = "player_hide_comments_preview_comment";
    public static final String KEY_PLAYER_HIDE_COMMENTS_THANKS_BUTTON = "player_hide_comments_thanks_button";
    public static final String KEY_PLAYER_EXTERNAL_DOWNLOADER = "player_external_downloader";
    public static final String KEY_PLAYER_EXTERNAL_DOWNLOADER_ACTION_BUTTON = "player_external_downloader_action_button";
    public static final String KEY_PLAYER_EXTERNAL_DOWNLOADER_PACKAGE_NAME = "player_external_downloader_package_name";
    public static final String KEY_DOWNLOAD_IN_APP_ENABLED = "download_in_app_enabled";
    public static final String KEY_DOWNLOAD_DEFAULT_QUALITY = "download_default_quality";
    public static final String DOWNLOAD_QUALITY_AUDIO = "AUDIO";
    public static final String KEY_PLAYER_HIDE_FLYOUT_ADDITIONAL_SETTINGS = "player_hide_flyout_additional_settings";
    public static final String KEY_PLAYER_HIDE_FLYOUT_AMBIENT_MODE = "player_hide_flyout_ambient_mode";
    public static final String KEY_PLAYER_HIDE_FLYOUT_AUDIO_TRACK = "player_hide_flyout_audio_track";
    public static final String KEY_PLAYER_HIDE_FLYOUT_CAPTIONS = "player_hide_flyout_captions";
    public static final String KEY_PLAYER_HIDE_FLYOUT_HELP = "player_hide_flyout_help";
    public static final String KEY_PLAYER_HIDE_FLYOUT_LISTEN_WITH_YOUTUBE_MUSIC = "player_hide_flyout_listen_with_youtube_music";
    public static final String KEY_PLAYER_HIDE_FLYOUT_LOCK_SCREEN = "player_hide_flyout_lock_screen";
    public static final String KEY_PLAYER_HIDE_FLYOUT_LOOP_VIDEO = "player_hide_flyout_loop_video";
    public static final String KEY_PLAYER_HIDE_FLYOUT_PLAYBACK_SPEED = "player_hide_flyout_playback_speed";
    public static final String KEY_PLAYER_HIDE_FLYOUT_SLEEP_TIMER = "player_hide_flyout_sleep_timer";
    public static final String KEY_PLAYER_HIDE_FLYOUT_STABLE_VOLUME = "player_hide_flyout_stable_volume";
    public static final String KEY_PLAYER_HIDE_FLYOUT_VIDEO_QUALITY = "player_hide_flyout_video_quality";
    public static final String KEY_PLAYER_HIDE_FLYOUT_VIDEO_QUALITY_FOOTER = "player_hide_flyout_video_quality_footer";
    public static final String KEY_PLAYER_HIDE_FLYOUT_WATCH_IN_VR = "player_hide_flyout_watch_in_vr";
    public static final String KEY_PLAYER_DISABLE_HAPTICS_CHAPTERS = "player_disable_haptics_chapters";
    public static final String KEY_PLAYER_DISABLE_HAPTICS_PRECISE_SEEKING = "player_disable_haptics_precise_seeking";
    public static final String KEY_PLAYER_DISABLE_HAPTICS_SEEK_UNDO = "player_disable_haptics_seek_undo";
    public static final String KEY_PLAYER_DISABLE_HAPTICS_TAP_AND_HOLD = "player_disable_haptics_tap_and_hold";
    public static final String KEY_PLAYER_DISABLE_HAPTICS_ZOOM = "player_disable_haptics_zoom";
    public static final String KEY_PLAYER_MINIPLAYER_TYPE = "player_miniplayer_type";
    public static final String KEY_PLAYER_DISABLE_MINIPLAYER_DRAG_AND_DROP = "player_disable_miniplayer_drag_and_drop";
    public static final String KEY_PLAYER_DISABLE_MINIPLAYER_HORIZONTAL_DRAG = "player_disable_miniplayer_horizontal_drag";
    public static final String KEY_PLAYER_DISABLE_MINIPLAYER_ROUNDED_CORNERS = "player_disable_miniplayer_rounded_corners";
    public static final String KEY_PLAYER_HIDE_MINIPLAYER_SUBTEXTS = "player_hide_miniplayer_subtexts";
    public static final String KEY_PLAYER_HIDE_MINIPLAYER_OVERLAY_BUTTONS = "player_hide_miniplayer_overlay_buttons";
    public static final String KEY_PLAYER_MINIPLAYER_INITIAL_SIZE = "player_miniplayer_initial_size";
    public static final String KEY_PLAYER_MINIPLAYER_OPACITY = "player_miniplayer_opacity";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_AI_SUMMARY = "player_hide_description_ai_summary";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_ASK = "player_hide_description_ask";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_ATTRIBUTES = "player_hide_description_attributes";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_CHAPTERS = "player_hide_description_chapters";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_COURSE_PROGRESS = "player_hide_description_course_progress";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_EXPLORE = "player_hide_description_explore";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_EXPLORE_PODCAST = "player_hide_description_explore_podcast";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_EXPLORE_COURSE = "player_hide_description_explore_course";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_FEATURED_LINKS = "player_hide_description_featured_links";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_FEATURED_PLACES = "player_hide_description_featured_places";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_FEATURED_VIDEOS = "player_hide_description_featured_videos";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_GAMING = "player_hide_description_gaming";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_HOW_THIS_WAS_MADE = "player_hide_description_how_this_was_made";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_HYPE_POINTS = "player_hide_description_hype_points";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_INFO_CARDS = "player_hide_description_info_cards";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_KEY_CONCEPTS = "player_hide_description_key_concepts";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_MUSIC = "player_hide_description_music";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_QUIZZES = "player_hide_description_quizzes";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_SUBSCRIBE_BUTTON = "player_hide_description_subscribe_button";
    public static final String KEY_PLAYER_HIDE_DESCRIPTION_TRANSCRIPT = "player_hide_description_transcript";
    public static final String KEY_FEED_HIDE_ALBUM_CARDS = "feed_hide_album_cards";
    public static final String KEY_FEED_HIDE_ARTIST_CARDS = "feed_hide_artist_cards";
    public static final String KEY_FEED_HIDE_CHIPS_SHELF = "feed_hide_chips_shelf";
    public static final String KEY_FEED_HIDE_COMMUNITY_POSTS = "feed_hide_community_posts";
    public static final String KEY_FEED_HIDE_FLOATING_MICROPHONE_BUTTON = "feed_hide_floating_microphone_button";
    public static final String KEY_FEED_HIDE_HORIZONTAL_SHELVES = "feed_hide_horizontal_shelves";
    public static final String KEY_FEED_HIDE_IMAGE_SHELF = "feed_hide_image_shelf";
    public static final String KEY_FEED_HIDE_LATEST_POSTS = "feed_hide_latest_posts";
    public static final String KEY_FEED_HIDE_LATEST_VIDEOS_BUTTON = "feed_hide_latest_videos_button";
    public static final String KEY_FEED_HIDE_MIX_PLAYLISTS = "feed_hide_mix_playlists";
    public static final String KEY_FEED_HIDE_MOVIES_SECTION = "feed_hide_movies_section";
    public static final String KEY_FEED_HIDE_NOTIFY_ME_BUTTON = "feed_hide_notify_me_button";
    public static final String KEY_FEED_HIDE_SHOW_MORE_BUTTON = "feed_hide_show_more_button";
    public static final String KEY_FEED_HIDE_SURVEYS = "feed_hide_surveys";
    public static final String KEY_FEED_HIDE_TICKET_SHELF = "feed_hide_ticket_shelf";
    public static final String KEY_FEED_HIDE_UPLOAD_TIME = "feed_hide_upload_time";
    public static final String KEY_FEED_HIDE_VIDEO_RECOMMENDATION_LABELS = "feed_hide_video_recommendation_labels";
    public static final String KEY_FEED_HIDE_VIEW_COUNT = "feed_hide_view_count";
    public static final String KEY_FEED_HIDE_VISUAL_SPACER = "feed_hide_visual_spacer";
    public static final String KEY_FEED_HIDE_YOU_MAY_LIKE_SECTION = "feed_hide_you_may_like_section";
    public static final String KEY_FEED_HIDE_YOUTUBE_DOODLES = "feed_hide_youtube_doodles";
    public static final String KEY_FEED_ENABLE_FEED_FLYOUT_MENU_FILTER = "feed_enable_feed_flyout_menu_filter";
    public static final String KEY_FEED_FLYOUT_MENU_FILTER = "feed_flyout_menu_filter";
    public static final String KEY_FEED_ENABLE_CHANNEL_TAB_FILTER = "feed_enable_channel_tab_filter";
    public static final String KEY_FEED_CHANNEL_TAB_FILTER = "feed_channel_tab_filter";
    public static final String KEY_FEED_HIDE_CHANNEL_COMMUNITY_BUTTON = "feed_hide_channel_community_button";
    public static final String KEY_FEED_HIDE_CHANNEL_FOR_YOU_SHELF = "feed_hide_channel_for_you_shelf";
    public static final String KEY_FEED_HIDE_CHANNEL_JOIN_BUTTON = "feed_hide_channel_join_button";
    public static final String KEY_FEED_HIDE_CHANNEL_LINKS_PREVIEW = "feed_hide_channel_links_preview";
    public static final String KEY_FEED_HIDE_CHANNEL_MEMBERS_SHELF = "feed_hide_channel_members_shelf";
    public static final String KEY_FEED_HIDE_CHANNEL_STORE_BUTTON = "feed_hide_channel_store_button";
    public static final String KEY_FEED_HIDE_CHANNEL_SUBSCRIBE_BUTTON = "feed_hide_channel_subscribe_button";
    public static final String KEY_FEED_FILTER_BAR_HIDE_IN_FEEDS = "feed_filter_bar_hide_in_feeds";
    public static final String KEY_FEED_FILTER_BAR_HIDE_IN_RELATED_VIDEOS = "feed_filter_bar_hide_in_related_videos";
    public static final String KEY_FEED_FILTER_BAR_HIDE_IN_SEARCH_RESULTS = "feed_filter_bar_hide_in_search_results";
    public static final String KEY_FEED_FILTER_BAR_HIDE_IN_WATCH_HISTORY = "feed_filter_bar_hide_in_watch_history";
    public static final String KEY_FEED_KEYWORD_HIDE_HOME = "feed_keyword_hide_home";
    public static final String KEY_FEED_KEYWORD_HIDE_SUBSCRIPTIONS = "feed_keyword_hide_subscriptions";
    public static final String KEY_FEED_KEYWORD_HIDE_SEARCH = "feed_keyword_hide_search";
    public static final String KEY_FEED_KEYWORD_LIST = "feed_keyword_list";
    public static final String KEY_FEED_KEYWORD_MATCH_WHOLE_WORDS = "feed_keyword_match_whole_words";
    public static final String PLAYER_MINIPLAYER_TYPE_DEFAULT = "DEFAULT";
    public static final String PLAYER_MINIPLAYER_TYPE_DISABLED = "DISABLED";
    public static final String PLAYER_MINIPLAYER_TYPE_MINIMAL = "MINIMAL";
    public static final String PLAYER_MINIPLAYER_TYPE_MODERN_1 = "MODERN_1";
    public static final String PLAYER_MINIPLAYER_TYPE_MODERN_2 = "MODERN_2";
    public static final String PLAYER_MINIPLAYER_TYPE_MODERN_3 = "MODERN_3";
    public static final String PLAYER_MINIPLAYER_TYPE_MODERN_4 = "MODERN_4";

    // General menu (ported from ReVanced Extended's General settings page)
    public static final String KEY_GENERAL_ENABLE_CUSTOM_FILTER = "general_enable_custom_filter";
    public static final String KEY_GENERAL_CUSTOM_FILTER = "general_custom_filter";
    public static final String KEY_GENERAL_NAV_HIDE_HOME = "general_nav_hide_home";
    public static final String KEY_GENERAL_NAV_HIDE_SHORTS = "general_nav_hide_shorts";
    public static final String KEY_GENERAL_NAV_HIDE_CREATE = "general_nav_hide_create";
    public static final String KEY_GENERAL_NAV_HIDE_SUBSCRIPTIONS = "general_nav_hide_subscriptions";
    public static final String KEY_GENERAL_NAV_HIDE_NOTIFICATIONS = "general_nav_hide_notifications";
    public static final String KEY_GENERAL_NAV_SWITCH_CREATE_NOTIFICATIONS = "general_nav_switch_create_notifications";
    public static final String KEY_GENERAL_NAV_HIDE_LABELS = "general_nav_hide_labels";
    public static final String KEY_GENERAL_NAV_NARROW_BUTTONS = "general_nav_narrow_buttons";
    public static final String KEY_GENERAL_TOOLBAR_HIDE_CREATE = "general_toolbar_hide_create";
    public static final String KEY_GENERAL_TOOLBAR_HIDE_NOTIFICATIONS = "general_toolbar_hide_notifications";
    public static final String KEY_GENERAL_TOOLBAR_HIDE_SEARCH = "general_toolbar_hide_search";
    public static final String KEY_GENERAL_START_PAGE = "general_start_page";
    public static final String KEY_GENERAL_ALWAYS_CHANGE_START_PAGE = "general_always_change_start_page";
    public static final String KEY_GENERAL_DISABLE_TRANSLUCENT_STATUS_BAR = "general_disable_translucent_status_bar";
    public static final String KEY_GENERAL_ENABLE_GRADIENT_LOADING_SCREEN = "general_enable_gradient_loading_screen";
    public static final String KEY_GENERAL_HEADER_LOGO = "general_header_logo";
    public static final String KEY_GENERAL_LAYOUT_FORM_FACTOR = "general_layout_form_factor";
    public static final String KEY_GENERAL_REMOVE_VIEWER_DISCRETION_DIALOG = "general_remove_viewer_discretion_dialog";
    public static final String KEY_GENERAL_RESTORE_OLD_SETTINGS_MENUS = "general_restore_old_settings_menus";
    public static final String KEY_GENERAL_SHOW_SETTING_ICONS = "general_show_setting_icons";
    public static final String KEY_GENERAL_DISABLE_BOLD_ICONS = "general_disable_bold_icons";
    public static final String KEY_GENERAL_SHOW_SETTINGS_SEARCH_HISTORY = "general_show_settings_search_history";
    public static final String KEY_GENERAL_SPLASH_SCREEN_STYLE = "general_splash_screen_style";

    public static final String START_PAGE_DEFAULT = "DEFAULT";
    public static final String START_PAGE_ALL_SUBSCRIPTIONS = "ALL_SUBSCRIPTIONS";
    public static final String START_PAGE_BROWSE_CHANNELS = "BROWSE_CHANNELS";
    public static final String START_PAGE_COURSES_LEARNING = "COURSES_LEARNING";
    public static final String START_PAGE_EXPLORE = "EXPLORE";
    public static final String START_PAGE_FASHION_BEAUTY = "FASHION_BEAUTY";
    public static final String START_PAGE_GAMING = "GAMING";
    public static final String START_PAGE_HISTORY = "HISTORY";
    public static final String START_PAGE_LIBRARY = "LIBRARY";
    public static final String START_PAGE_LIKED_VIDEOS = "LIKED_VIDEOS";
    public static final String START_PAGE_LIVE = "LIVE";
    public static final String START_PAGE_MOVIES = "MOVIES";
    public static final String START_PAGE_NEWS = "NEWS";
    public static final String START_PAGE_NOTIFICATIONS = "NOTIFICATIONS";
    public static final String START_PAGE_PLAYLISTS = "PLAYLISTS";
    public static final String START_PAGE_SEARCH = "SEARCH";
    public static final String START_PAGE_SHOPPING = "SHOPPING";
    public static final String START_PAGE_SHORTS = "SHORTS";
    public static final String START_PAGE_SPORTS = "SPORTS";
    public static final String START_PAGE_SUBSCRIPTIONS = "SUBSCRIPTIONS";
    public static final String START_PAGE_TRENDING = "TRENDING";
    public static final String START_PAGE_VIRTUAL_REALITY = "VIRTUAL_REALITY";
    public static final String START_PAGE_WATCH_LATER = "WATCH_LATER";
    public static final String START_PAGE_YOUR_CLIPS = "YOUR_CLIPS";

    public static final String HEADER_LOGO_DEFAULT = "DEFAULT";
    public static final String HEADER_LOGO_REGULAR = "REGULAR";
    public static final String HEADER_LOGO_PREMIUM = "PREMIUM";
    public static final String HEADER_LOGO_APPFORGE = "APPFORGE";
    public static final String HEADER_LOGO_APPFORGE_MINIMAL = "APPFORGE_MINIMAL";

    public static final String FORM_FACTOR_DEFAULT = "DEFAULT";
    public static final String FORM_FACTOR_PHONE = "PHONE";
    public static final String FORM_FACTOR_TABLET = "TABLET";
    public static final String FORM_FACTOR_AUTOMOTIVE = "AUTOMOTIVE";

    public static final String SPLASH_STYLE_DISABLED = "DISABLED";
    public static final String SPLASH_STYLE_COLOR = "COLOR";
    public static final String SPLASH_STYLE_BLACK_AND_WHITE = "BLACK_AND_WHITE";

    // Video menu (ported from ReVanced Extended's Video settings page)
    public static final String KEY_VIDEO_DEFAULT_QUALITY_MOBILE = "video_default_quality_mobile";
    public static final String KEY_VIDEO_DEFAULT_QUALITY_WIFI = "video_default_quality_wifi";
    public static final String KEY_VIDEO_REMEMBER_QUALITY_CHANGES = "video_remember_quality_changes";
    public static final String KEY_VIDEO_DEFAULT_SHORTS_QUALITY_MOBILE = "video_default_shorts_quality_mobile";
    public static final String KEY_VIDEO_DEFAULT_SHORTS_QUALITY_WIFI = "video_default_shorts_quality_wifi";
    public static final String KEY_VIDEO_REMEMBER_SHORTS_QUALITY_CHANGES = "video_remember_shorts_quality_changes";
    public static final String KEY_VIDEO_SHOW_TOAST_QUALITY_CHANGES = "video_show_toast_on_video_quality_changes";
    public static final String KEY_VIDEO_SHOW_ADVANCED_QUALITY_MENU = "video_show_advanced_video_quality_menu";
    public static final String KEY_VIDEO_HIDE_PREMIUM_QUALITY_OPTIONS = "video_hide_premium_quality_options";
    public static final String KEY_VIDEO_DISABLE_HDR = "video_disable_hdr_video";
    public static final String KEY_VIDEO_FORCE_AVC = "video_force_avc";
    public static final String KEY_VIDEO_FORCE_ORIGINAL_AUDIO_LANGUAGE = "video_force_original_audio_language";
    public static final String KEY_VIDEO_CUSTOM_PLAYBACK_SPEED_MENU = "video_custom_playback_speed_menu";
    public static final String KEY_VIDEO_RESTORE_OLD_SPEED_MENU = "video_restore_old_playback_speed_menu";
    public static final String KEY_VIDEO_CUSTOM_PLAYBACK_SPEEDS = "video_custom_playback_speeds";
    public static final String KEY_VIDEO_CUSTOM_TAP_AND_HOLD_SPEED = "video_custom_tap_and_hold_speed";
    public static final String KEY_VIDEO_DEFAULT_PLAYBACK_SPEED = "video_default_playback_speed";
    public static final String KEY_VIDEO_REMEMBER_PLAYBACK_SPEED_CHANGES = "video_remember_playback_speed_changes";
    public static final String KEY_VIDEO_SHOW_TOAST_PLAYBACK_SPEED_CHANGES = "video_show_toast_on_playback_speed_changes";
    public static final String KEY_VIDEO_REMEMBERED_PLAYBACK_SPEED = "video_remembered_playback_speed";
    public static final String QUALITY_AUTO = "AUTO";
    public static final String PLAYBACK_SPEED_AUTO = "AUTO";

    // Miscellaneous menu (ported from ReVanced Extended's Miscellaneous page)
    public static final String KEY_MISC_DEBUG_LOGGING = "misc_debug_logging";
    public static final String KEY_MISC_LOG_PROTOCOL_BUFFER = "misc_log_protocol_buffer";
    public static final String KEY_MISC_LOG_STACK_TRACES = "misc_log_stack_traces";
    public static final String KEY_MISC_SHOW_TOAST_ON_ERROR = "misc_show_toast_on_error";
    public static final String KEY_MISC_GMS_CHECK_UPDATES = "misc_gms_check_for_updates";
    public static final String KEY_MISC_SPOOF_CLIENT_TYPE = "misc_spoof_video_streams_client_type";
    public static final String KEY_MISC_ALLOW_ANDROID_VR_AV1 = "misc_allow_android_vr_av1";
    public static final String KEY_MISC_SHOW_CLIENT_IN_STATS = "misc_show_client_in_stats_for_nerds";
    public static final String KEY_MISC_BYPASS_IMAGE_REGION = "misc_bypass_image_region_restrictions";
    public static final String KEY_MISC_BYPASS_URL_REDIRECTS = "misc_bypass_url_redirects";
    public static final String KEY_MISC_DISABLE_SIGN_IN_TO_TV = "misc_disable_sign_in_to_tv_popup";
    public static final String KEY_MISC_REVANCED_LANGUAGE = "misc_revanced_language";
    public static final String KEY_MISC_SANITIZE_SHARING_LINKS = "misc_sanitize_sharing_links";
    public static final String KEY_MISC_SPOOF_DEVICE_DIMENSIONS = "misc_spoof_device_dimensions";
    public static final String MISC_CLIENT_DEFAULT = "DEFAULT";
    public static final String MISC_CLIENT_ANDROID_REEL = "ANDROID_REEL";
    public static final String MISC_CLIENT_ANDROID_REEL_NO_AUTH = "ANDROID_REEL_NO_AUTH";
    public static final String MISC_CLIENT_ANDROID_STUDIO = "ANDROID_STUDIO";
    public static final String MISC_CLIENT_ANDROID_VR = "ANDROID_VR";
    public static final String MISC_CLIENT_VISIONOS = "VISIONOS";
    public static final String MISC_LANGUAGE_DEFAULT = "DEFAULT";
    public static final String MISC_LANGUAGE_ENGLISH = "ENGLISH";

    // SponsorBlock menu (ported from ReVanced Extended's SponsorBlock page)
    public static final String KEY_SPONSORBLOCK_ENABLED = "sponsorblock_enabled";
    public static final String KEY_SPONSORBLOCK_SHOW_VOTING_BUTTON = "sponsorblock_show_voting_button";
    public static final String KEY_SPONSORBLOCK_COMPACT_SKIP_BUTTON = "sponsorblock_use_compact_skip_button";
    public static final String KEY_SPONSORBLOCK_AUTO_HIDE_SKIP_BUTTON = "sponsorblock_auto_hide_skip_button";
    public static final String KEY_SPONSORBLOCK_SKIP_BUTTON_DURATION = "sponsorblock_skip_button_duration";
    public static final String KEY_SPONSORBLOCK_SHOW_UNDO_SKIP_TOAST = "sponsorblock_show_undo_skip_toast";
    public static final String KEY_SPONSORBLOCK_SKIP_TOAST_DURATION = "sponsorblock_skip_toast_duration";
    public static final String KEY_SPONSORBLOCK_SHOW_VIDEO_LENGTH_WITHOUT_SEGMENTS = "sponsorblock_show_video_length_without_segments";
    public static final String KEY_SPONSORBLOCK_USE_SQUARE_LAYOUT = "sponsorblock_use_square_layout";
    public static final String KEY_SPONSORBLOCK_SHOW_CREATE_SEGMENT_BUTTON = "sponsorblock_show_create_new_segment_button";
    public static final String KEY_SPONSORBLOCK_ADJUST_STEP_MS = "sponsorblock_adjust_new_segment_step";
    public static final String KEY_SPONSORBLOCK_MIN_SEGMENT_DURATION = "sponsorblock_min_segment_duration";
    public static final String KEY_SPONSORBLOCK_SHOW_API_TOAST = "sponsorblock_show_toast_if_api_not_available";
    public static final String KEY_SPONSORBLOCK_ENABLE_SKIP_TRACKING = "sponsorblock_enable_skip_count_tracking";
    public static final String KEY_SPONSORBLOCK_USER_ID = "sponsorblock_user_id";
    public static final String KEY_SPONSORBLOCK_API_URL = "sponsorblock_api_url";
    public static final String KEY_SPONSORBLOCK_SKIPPED_SEGMENTS = "sponsorblock_skipped_segments";
    public static final String KEY_SPONSORBLOCK_SKIPPED_MS = "sponsorblock_skipped_ms";

    // Return YouTube Dislike menu (ported from ReVanced Extended's RYD page)
    public static final String KEY_RYD_ENABLED = "ryd_enabled";
    public static final String KEY_RYD_SHOW_ON_SHORTS = "ryd_show_on_shorts";
    public static final String KEY_RYD_AS_PERCENTAGE = "ryd_dislikes_as_percentage";
    public static final String KEY_RYD_COMPACT_LIKE_BUTTON = "ryd_compact_like_button";
    public static final String KEY_RYD_SHOW_ESTIMATED_LIKES = "ryd_show_estimated_likes";
    public static final String KEY_RYD_SHOW_API_TOAST = "ryd_show_toast_if_api_not_available";
    public static final String RYD_API_BASE = "https://returnyoutubedislikeapi.com";

    // Swipe controls menu (ported from ReVanced Extended's Swipe controls page)
    public static final String KEY_SWIPE_ENABLE_BRIGHTNESS = "swipe_controls_enable_brightness";
    public static final String KEY_SWIPE_ENABLE_VOLUME = "swipe_controls_enable_volume";
    public static final String KEY_SWIPE_PRESS_TO_SWIPE = "swipe_controls_press_to_swipe";
    public static final String KEY_SWIPE_HAPTIC_FEEDBACK = "swipe_controls_haptic_feedback";
    public static final String KEY_SWIPE_SAVE_RESTORE_BRIGHTNESS = "swipe_controls_save_restore_brightness";
    public static final String KEY_SWIPE_AUTO_BRIGHTNESS = "swipe_controls_auto_brightness";
    public static final String KEY_SWIPE_OVERLAY_STYLE = "swipe_controls_overlay_style";
    public static final String KEY_SWIPE_OVERLAY_OPACITY = "swipe_controls_overlay_background_opacity";
    public static final String KEY_SWIPE_BRIGHTNESS_COLOR = "swipe_controls_overlay_brightness_color";
    public static final String KEY_SWIPE_VOLUME_COLOR = "swipe_controls_overlay_volume_color";
    public static final String KEY_SWIPE_TEXT_SIZE = "swipe_controls_overlay_text_size";
    public static final String KEY_SWIPE_TIMEOUT = "swipe_controls_overlay_timeout";
    public static final String KEY_SWIPE_MAGNITUDE_THRESHOLD = "swipe_controls_magnitude_threshold";
    public static final String KEY_SWIPE_VOLUME_SENSITIVITY = "swipe_controls_volume_sensitivity";
    public static final String SWIPE_OVERLAY_HORIZONTAL = "HORIZONTAL";
    public static final String SWIPE_OVERLAY_VERTICAL = "VERTICAL";

    // Seekbar menu (ported from ReVanced Extended's Seekbar page)
    public static final String KEY_SEEKBAR_DISABLE_PRECISE_SEEKING = "seekbar_disable_precise_seeking";
    public static final String KEY_SEEKBAR_ENABLE_CUSTOM_COLOR = "seekbar_enable_custom_color";
    public static final String KEY_SEEKBAR_CUSTOM_COLOR = "seekbar_custom_color";
    public static final String KEY_SEEKBAR_CUSTOM_ACCENT_COLOR = "seekbar_custom_accent_color";
    public static final String KEY_SEEKBAR_ENABLE_LARGE_FULLSCREEN = "seekbar_enable_large_fullscreen";
    public static final String KEY_SEEKBAR_ENABLE_SLIDE_TO_SEEK = "seekbar_enable_slide_to_seek";
    public static final String KEY_SEEKBAR_ENABLE_TAP_TO_SEEK = "seekbar_enable_tap_to_seek";
    public static final String KEY_SEEKBAR_HIDE_PLAYER_SEEKBAR = "seekbar_hide_player_seekbar";
    public static final String KEY_SEEKBAR_HIDE_THUMBNAILS_SEEKBAR = "seekbar_hide_thumbnails_seekbar";
    public static final String KEY_SEEKBAR_HIDE_TIMESTAMP = "seekbar_hide_timestamp";

    // Alternative thumbnails menu (ported from ReVanced Extended's page)
    public static final String KEY_ALT_THUMB_HOME = "alt_thumbnails_home_tab";
    public static final String KEY_ALT_THUMB_SUBSCRIPTIONS = "alt_thumbnails_subscriptions_tab";
    public static final String KEY_ALT_THUMB_YOU = "alt_thumbnails_you_tab";
    public static final String KEY_ALT_THUMB_PLAYER = "alt_thumbnails_player_playlists";
    public static final String KEY_ALT_THUMB_SEARCH = "alt_thumbnails_search_results";
    public static final String KEY_ALT_THUMB_DEARROW_ENABLED = "alt_thumbnails_dearrow_enabled";
    public static final String KEY_ALT_THUMB_SHOW_API_TOAST = "alt_thumbnails_show_toast_if_api_not_available";
    public static final String KEY_ALT_THUMB_API_ENDPOINT = "alt_thumbnails_dearrow_api_endpoint";
    public static final String KEY_ALT_THUMB_FAST_STILLS = "alt_thumbnails_use_fast_still_captures";
    public static final String KEY_ALT_THUMB_STILL_TIME = "alt_thumbnails_video_time_to_take_still_captures";
    public static final String ALT_THUMB_ORIGINAL = "ORIGINAL";
    public static final String ALT_THUMB_DEARROW_ORIGINAL = "DEARROW_ORIGINAL";
    public static final String ALT_THUMB_DEARROW_STILLS = "DEARROW_STILLS";
    public static final String ALT_THUMB_STILLS = "STILLS";
    public static final String ALT_THUMB_TIME_BEGINNING = "BEGINNING";
    public static final String ALT_THUMB_TIME_MIDDLE = "MIDDLE";
    public static final String ALT_THUMB_TIME_END = "END";
    public static final String DEARROW_DEFAULT_ENDPOINT = "https://dearrow-thumb.ajay.app";
    public static final String SPONSORBLOCK_BEHAVIOR_SKIP = "skip";
    public static final String SPONSORBLOCK_BEHAVIOR_SKIP_ONCE = "skip_once";
    public static final String SPONSORBLOCK_BEHAVIOR_BUTTON = "button";
    public static final String SPONSORBLOCK_BEHAVIOR_SEEKBAR = "seekbar";
    public static final String SPONSORBLOCK_BEHAVIOR_DISABLE = "disable";
    public static final String SPONSORBLOCK_DEFAULT_API_URL = "https://sponsor.ajay.app";

    private static final Object LOCK = new Object();
    private static final Set<String> APPLIED = Collections.synchronizedSet(new LinkedHashSet<String>());
    private static final Map<String, String> DEFAULTS = Collections.synchronizedMap(new LinkedHashMap<String, String>());
    private static volatile WeakReference<Activity> currentActivity;

    static {
        DEFAULTS.put(KEY_SHORTS_AUTOPLAY, "false");
        DEFAULTS.put(KEY_SHORTS_AUTOPLAY_BACKGROUND, "true");
        DEFAULTS.put(KEY_DISABLE_SHORTS_BACKGROUND_PLAYBACK, "false");
        DEFAULTS.put(KEY_SHORTS_PLAYER_TYPE, SHORTS_PLAYER_TYPE_SHORTS);
        String[] offByDefault = new String[] {
                KEY_HIDE_SHORTS_CHANNEL,
                KEY_HIDE_SHORTS_HOME,
                KEY_HIDE_SHORTS_SEARCH,
                KEY_HIDE_SHORTS_SUBSCRIPTIONS,
                KEY_HIDE_SHORTS_VIDEO_DESCRIPTION,
                KEY_HIDE_SHORTS_HISTORY,
                KEY_HIDE_SHORTS_LIKE_BUTTON,
                KEY_HIDE_SHORTS_DISLIKE_BUTTON,
                KEY_HIDE_SHORTS_COMMENTS_BUTTON,
                KEY_HIDE_SHORTS_SHARE_BUTTON,
                KEY_HIDE_SHORTS_REMIX_BUTTON,
                KEY_HIDE_SHORTS_SOUND_BUTTON,
                KEY_HIDE_SHORTS_JOIN_BUTTON,
                KEY_HIDE_SHORTS_SUBSCRIBE_BUTTON,
                KEY_HIDE_SHORTS_PAUSED_OVERLAY_BUTTONS,
                KEY_HIDE_SHORTS_SAVE_SOUND_BUTTON,
                KEY_HIDE_SHORTS_USE_SOUND_BUTTON,
                KEY_HIDE_SHORTS_USE_TEMPLATE_BUTTON,
                KEY_HIDE_SHORTS_UPCOMING_BUTTON,
                KEY_HIDE_SHORTS_EFFECT_BUTTON,
                KEY_HIDE_SHORTS_GREEN_SCREEN_BUTTON,
                KEY_HIDE_SHORTS_HASHTAG_BUTTON,
                KEY_HIDE_SHORTS_LIVE_PREVIEW,
                KEY_HIDE_SHORTS_NEW_POSTS_BUTTON,
                KEY_HIDE_SHORTS_SHOP_BUTTON,
                KEY_HIDE_SHORTS_TAGGED_PRODUCTS,
                KEY_HIDE_SHORTS_SEARCH_SUGGESTIONS,
                KEY_HIDE_SHORTS_SUPER_THANKS_BUTTON,
                KEY_HIDE_SHORTS_STICKERS,
                KEY_HIDE_SHORTS_AI_BUTTON,
                KEY_HIDE_SHORTS_AUTO_DUBBED_LABEL,
                KEY_HIDE_SHORTS_LOCATION_LABEL,
                KEY_HIDE_SHORTS_CHANNEL_BAR,
                KEY_HIDE_SHORTS_INFO_PANEL,
                KEY_HIDE_SHORTS_VIDEO_LINK_LABEL,
                KEY_HIDE_SHORTS_VIDEO_TITLE,
                KEY_HIDE_SHORTS_SOUND_METADATA_LABEL,
                KEY_HIDE_SHORTS_NAVIGATION_BAR
        };
        for (String key : offByDefault) DEFAULTS.put(key, "false");
        String[] playerOffByDefault = new String[] {
                "player_disable_ambient_mode_in_fullscreen",
                "player_disable_double_tap_chapter_skip",
                "player_disable_rolling_number_animations",
                "player_enable_loop_video",
                "player_exit_fullscreen_at_end_of_video",
                "player_hide_autoplay_button",
                "player_hide_captions_button",
                "player_hide_cast_button",
                "player_hide_channel_bar",
                "player_hide_channel_watermark",
                "player_hide_collapse_button",
                "player_hide_crowdfunding_box",
                "player_hide_emergency_boxes",
                "player_hide_end_screen_cards",
                "player_hide_end_screen_suggested_video",
                "player_hide_fullscreen_button",
                "player_hide_info_cards",
                "player_hide_info_panels",
                "player_hide_join_button",
                "player_hide_live_chat_replay_button",
                "player_hide_medical_panels",
                "player_hide_player_controls_background",
                "player_hide_player_popup_panels",
                "player_hide_previous_next_buttons",
                "player_hide_quick_actions",
                "player_hide_related_videos",
                "player_hide_related_videos_overlay",
                "player_hide_subscribers_guidelines",
                "player_hide_timed_reactions",
                "player_hide_video_title",
                "player_open_videos_in_fullscreen_portrait",
                "player_show_copy_timestamp_url_button",
                "player_show_copy_video_url_button",
                "player_show_loop_video_button",
                "player_show_speed_dialog_button",
                "player_show_video_quality_button",
                "player_disable_like_subscribe_glow",
                "player_hide_comments_button",
                "player_hide_download_button",
                "player_hide_like_dislike_button",
                "player_hide_remix_button",
                "player_hide_save_button",
                "player_hide_share_button",
                "player_hide_ai_chat_summary",
                "player_hide_ai_comments_summary",
                "player_hide_channel_guidelines",
                "player_hide_comments_by_members_header",
                "player_hide_comments_section",
                "player_hide_comments_section_in_home_feed",
                "player_hide_community_guidelines",
                "player_hide_comments_create_a_short_button",
                "player_hide_comments_emoji_and_timestamp_buttons",
                "player_hide_comments_preview_comment",
                "player_hide_comments_thanks_button",
                "player_external_downloader",
                "player_external_downloader_action_button",
                "player_hide_flyout_additional_settings",
                "player_hide_flyout_ambient_mode",
                "player_hide_flyout_audio_track",
                "player_hide_flyout_captions",
                "player_hide_flyout_help",
                "player_hide_flyout_listen_with_youtube_music",
                "player_hide_flyout_lock_screen",
                "player_hide_flyout_loop_video",
                "player_hide_flyout_playback_speed",
                "player_hide_flyout_sleep_timer",
                "player_hide_flyout_stable_volume",
                "player_hide_flyout_video_quality",
                "player_hide_flyout_video_quality_footer",
                "player_hide_flyout_watch_in_vr",
                "player_disable_haptics_chapters",
                "player_disable_haptics_precise_seeking",
                "player_disable_haptics_seek_undo",
                "player_disable_haptics_tap_and_hold",
                "player_disable_haptics_zoom",
                "player_disable_miniplayer_drag_and_drop",
                "player_disable_miniplayer_horizontal_drag",
                "player_disable_miniplayer_rounded_corners",
                "player_hide_miniplayer_subtexts",
                "player_hide_miniplayer_overlay_buttons",
                "player_hide_description_ai_summary",
                "player_hide_description_ask",
                "player_hide_description_attributes",
                "player_hide_description_chapters",
                "player_hide_description_course_progress",
                "player_hide_description_explore",
                "player_hide_description_explore_podcast",
                "player_hide_description_explore_course",
                "player_hide_description_featured_links",
                "player_hide_description_featured_places",
                "player_hide_description_featured_videos",
                "player_hide_description_gaming",
                "player_hide_description_how_this_was_made",
                "player_hide_description_hype_points",
                "player_hide_description_info_cards",
                "player_hide_description_key_concepts",
                "player_hide_description_music",
                "player_hide_description_quizzes",
                "player_hide_description_subscribe_button",
                "player_hide_description_transcript"
        };
        for (String key : playerOffByDefault) DEFAULTS.put(key, "false");
        DEFAULTS.put(KEY_PLAYER_OVERLAY_OPACITY, "100");
        DEFAULTS.put(KEY_PLAYER_EXTERNAL_DOWNLOADER_PACKAGE_NAME, "com.deniscerri.ytdl");
        DEFAULTS.put(KEY_DOWNLOAD_IN_APP_ENABLED, "true");
        DEFAULTS.put(KEY_DOWNLOAD_DEFAULT_QUALITY, QUALITY_AUTO);
        DEFAULTS.put(KEY_PLAYER_MINIPLAYER_TYPE, PLAYER_MINIPLAYER_TYPE_DEFAULT);
        DEFAULTS.put(KEY_PLAYER_MINIPLAYER_INITIAL_SIZE, "192");
        DEFAULTS.put(KEY_PLAYER_MINIPLAYER_OPACITY, "100");
        String[] feedOffByDefault = new String[] {
                KEY_FEED_HIDE_ALBUM_CARDS,
                KEY_FEED_HIDE_ARTIST_CARDS,
                KEY_FEED_HIDE_CHIPS_SHELF,
                KEY_FEED_HIDE_COMMUNITY_POSTS,
                KEY_FEED_HIDE_FLOATING_MICROPHONE_BUTTON,
                KEY_FEED_HIDE_HORIZONTAL_SHELVES,
                KEY_FEED_HIDE_IMAGE_SHELF,
                KEY_FEED_HIDE_LATEST_POSTS,
                KEY_FEED_HIDE_LATEST_VIDEOS_BUTTON,
                KEY_FEED_HIDE_MIX_PLAYLISTS,
                KEY_FEED_HIDE_MOVIES_SECTION,
                KEY_FEED_HIDE_NOTIFY_ME_BUTTON,
                KEY_FEED_HIDE_SHOW_MORE_BUTTON,
                KEY_FEED_HIDE_SURVEYS,
                KEY_FEED_HIDE_TICKET_SHELF,
                KEY_FEED_HIDE_UPLOAD_TIME,
                KEY_FEED_HIDE_VIDEO_RECOMMENDATION_LABELS,
                KEY_FEED_HIDE_VIEW_COUNT,
                KEY_FEED_HIDE_VISUAL_SPACER,
                KEY_FEED_HIDE_YOU_MAY_LIKE_SECTION,
                KEY_FEED_HIDE_YOUTUBE_DOODLES,
                KEY_FEED_ENABLE_FEED_FLYOUT_MENU_FILTER,
                KEY_FEED_ENABLE_CHANNEL_TAB_FILTER,
                KEY_FEED_HIDE_CHANNEL_COMMUNITY_BUTTON,
                KEY_FEED_HIDE_CHANNEL_FOR_YOU_SHELF,
                KEY_FEED_HIDE_CHANNEL_JOIN_BUTTON,
                KEY_FEED_HIDE_CHANNEL_LINKS_PREVIEW,
                KEY_FEED_HIDE_CHANNEL_MEMBERS_SHELF,
                KEY_FEED_HIDE_CHANNEL_STORE_BUTTON,
                KEY_FEED_HIDE_CHANNEL_SUBSCRIBE_BUTTON,
                KEY_FEED_FILTER_BAR_HIDE_IN_FEEDS,
                KEY_FEED_FILTER_BAR_HIDE_IN_RELATED_VIDEOS,
                KEY_FEED_FILTER_BAR_HIDE_IN_SEARCH_RESULTS,
                KEY_FEED_FILTER_BAR_HIDE_IN_WATCH_HISTORY,
                KEY_FEED_KEYWORD_HIDE_HOME,
                KEY_FEED_KEYWORD_HIDE_SUBSCRIPTIONS,
                KEY_FEED_KEYWORD_HIDE_SEARCH,
                KEY_FEED_KEYWORD_MATCH_WHOLE_WORDS
        };
        for (String key : feedOffByDefault) DEFAULTS.put(key, "false");
        DEFAULTS.put(KEY_FEED_FLYOUT_MENU_FILTER, "");
        DEFAULTS.put(KEY_FEED_CHANNEL_TAB_FILTER, "");
        DEFAULTS.put(KEY_FEED_KEYWORD_LIST, "");
        String[] generalOffByDefault = new String[] {
                KEY_GENERAL_ENABLE_CUSTOM_FILTER,
                KEY_GENERAL_NAV_HIDE_HOME,
                KEY_GENERAL_NAV_HIDE_SHORTS,
                KEY_GENERAL_NAV_HIDE_CREATE,
                KEY_GENERAL_NAV_HIDE_SUBSCRIPTIONS,
                KEY_GENERAL_NAV_HIDE_NOTIFICATIONS,
                KEY_GENERAL_NAV_SWITCH_CREATE_NOTIFICATIONS,
                KEY_GENERAL_NAV_HIDE_LABELS,
                KEY_GENERAL_NAV_NARROW_BUTTONS,
                KEY_GENERAL_TOOLBAR_HIDE_CREATE,
                KEY_GENERAL_TOOLBAR_HIDE_NOTIFICATIONS,
                KEY_GENERAL_TOOLBAR_HIDE_SEARCH,
                KEY_GENERAL_ALWAYS_CHANGE_START_PAGE,
                KEY_GENERAL_DISABLE_TRANSLUCENT_STATUS_BAR,
                KEY_GENERAL_ENABLE_GRADIENT_LOADING_SCREEN,
                KEY_GENERAL_REMOVE_VIEWER_DISCRETION_DIALOG,
                KEY_GENERAL_RESTORE_OLD_SETTINGS_MENUS,
                KEY_GENERAL_DISABLE_BOLD_ICONS
        };
        for (String key : generalOffByDefault) DEFAULTS.put(key, "false");
        DEFAULTS.put(KEY_GENERAL_SHOW_SETTING_ICONS, "true");
        DEFAULTS.put(KEY_GENERAL_SHOW_SETTINGS_SEARCH_HISTORY, "true");
        DEFAULTS.put(KEY_GENERAL_CUSTOM_FILTER, "");
        DEFAULTS.put(KEY_GENERAL_START_PAGE, START_PAGE_DEFAULT);
        DEFAULTS.put(KEY_GENERAL_HEADER_LOGO, HEADER_LOGO_DEFAULT);
        DEFAULTS.put(KEY_GENERAL_LAYOUT_FORM_FACTOR, FORM_FACTOR_DEFAULT);
        DEFAULTS.put(KEY_GENERAL_SPLASH_SCREEN_STYLE, SPLASH_STYLE_COLOR);
        String[] videoOffByDefault = new String[] {
                KEY_VIDEO_REMEMBER_QUALITY_CHANGES,
                KEY_VIDEO_REMEMBER_SHORTS_QUALITY_CHANGES,
                KEY_VIDEO_SHOW_TOAST_QUALITY_CHANGES,
                KEY_VIDEO_SHOW_ADVANCED_QUALITY_MENU,
                KEY_VIDEO_HIDE_PREMIUM_QUALITY_OPTIONS,
                KEY_VIDEO_DISABLE_HDR,
                KEY_VIDEO_FORCE_AVC,
                KEY_VIDEO_FORCE_ORIGINAL_AUDIO_LANGUAGE,
                KEY_VIDEO_CUSTOM_PLAYBACK_SPEED_MENU,
                KEY_VIDEO_RESTORE_OLD_SPEED_MENU,
                KEY_VIDEO_REMEMBER_PLAYBACK_SPEED_CHANGES,
                KEY_VIDEO_SHOW_TOAST_PLAYBACK_SPEED_CHANGES
        };
        for (String key : videoOffByDefault) DEFAULTS.put(key, "false");
        DEFAULTS.put(KEY_VIDEO_DEFAULT_QUALITY_MOBILE, QUALITY_AUTO);
        DEFAULTS.put(KEY_VIDEO_DEFAULT_QUALITY_WIFI, QUALITY_AUTO);
        DEFAULTS.put(KEY_VIDEO_DEFAULT_SHORTS_QUALITY_MOBILE, QUALITY_AUTO);
        DEFAULTS.put(KEY_VIDEO_DEFAULT_SHORTS_QUALITY_WIFI, QUALITY_AUTO);
        DEFAULTS.put(KEY_VIDEO_CUSTOM_PLAYBACK_SPEEDS,
                "0.25,0.5,0.75,1.0,1.25,1.5,1.75,2.0,2.5,3.0,4.0,5.0,6.0,7.0,8.0");
        DEFAULTS.put(KEY_VIDEO_CUSTOM_TAP_AND_HOLD_SPEED, "2.0");
        DEFAULTS.put(KEY_VIDEO_DEFAULT_PLAYBACK_SPEED, PLAYBACK_SPEED_AUTO);
        DEFAULTS.put(KEY_VIDEO_REMEMBERED_PLAYBACK_SPEED, "");
        String[] miscOffByDefault = new String[] {
                KEY_MISC_DEBUG_LOGGING,
                KEY_MISC_LOG_PROTOCOL_BUFFER,
                KEY_MISC_LOG_STACK_TRACES,
                KEY_MISC_SHOW_TOAST_ON_ERROR,
                KEY_MISC_GMS_CHECK_UPDATES,
                KEY_MISC_ALLOW_ANDROID_VR_AV1,
                KEY_MISC_SHOW_CLIENT_IN_STATS,
                KEY_MISC_BYPASS_IMAGE_REGION,
                KEY_MISC_BYPASS_URL_REDIRECTS,
                KEY_MISC_DISABLE_SIGN_IN_TO_TV,
                KEY_MISC_SANITIZE_SHARING_LINKS,
                KEY_MISC_SPOOF_DEVICE_DIMENSIONS
        };
        for (String key : miscOffByDefault) DEFAULTS.put(key, "false");
        DEFAULTS.put(KEY_MISC_SPOOF_CLIENT_TYPE, MISC_CLIENT_DEFAULT);
        DEFAULTS.put(KEY_MISC_REVANCED_LANGUAGE, MISC_LANGUAGE_DEFAULT);
        String[] sponsorOffByDefault = new String[] {
                KEY_SPONSORBLOCK_ENABLED,
                KEY_SPONSORBLOCK_SHOW_VOTING_BUTTON,
                KEY_SPONSORBLOCK_COMPACT_SKIP_BUTTON,
                KEY_SPONSORBLOCK_AUTO_HIDE_SKIP_BUTTON,
                KEY_SPONSORBLOCK_SHOW_UNDO_SKIP_TOAST,
                KEY_SPONSORBLOCK_SHOW_VIDEO_LENGTH_WITHOUT_SEGMENTS,
                KEY_SPONSORBLOCK_USE_SQUARE_LAYOUT,
                KEY_SPONSORBLOCK_SHOW_CREATE_SEGMENT_BUTTON,
                KEY_SPONSORBLOCK_SHOW_API_TOAST,
                KEY_SPONSORBLOCK_ENABLE_SKIP_TRACKING
        };
        for (String key : sponsorOffByDefault) DEFAULTS.put(key, "false");
        DEFAULTS.put(KEY_SPONSORBLOCK_SKIP_BUTTON_DURATION, "5");
        DEFAULTS.put(KEY_SPONSORBLOCK_SKIP_TOAST_DURATION, "5");
        DEFAULTS.put(KEY_SPONSORBLOCK_ADJUST_STEP_MS, "150");
        DEFAULTS.put(KEY_SPONSORBLOCK_MIN_SEGMENT_DURATION, "0.0");
        DEFAULTS.put(KEY_SPONSORBLOCK_USER_ID, "");
        DEFAULTS.put(KEY_SPONSORBLOCK_API_URL, SPONSORBLOCK_DEFAULT_API_URL);
        DEFAULTS.put(KEY_SPONSORBLOCK_SKIPPED_SEGMENTS, "0");
        DEFAULTS.put(KEY_SPONSORBLOCK_SKIPPED_MS, "0");
        String[] sponsorCategoryIds = new String[] {
                "sponsor", "selfpromo", "interaction", "poi_highlight", "intro",
                "outro", "preview", "hook", "filler", "music_offtopic"
        };
        String[] sponsorCategoryDefaults = new String[] {
                SPONSORBLOCK_BEHAVIOR_SKIP,
                SPONSORBLOCK_BEHAVIOR_BUTTON,
                SPONSORBLOCK_BEHAVIOR_SKIP,
                SPONSORBLOCK_BEHAVIOR_SEEKBAR,
                SPONSORBLOCK_BEHAVIOR_SKIP,
                SPONSORBLOCK_BEHAVIOR_SKIP,
                SPONSORBLOCK_BEHAVIOR_SKIP,
                SPONSORBLOCK_BEHAVIOR_SKIP,
                SPONSORBLOCK_BEHAVIOR_SKIP,
                SPONSORBLOCK_BEHAVIOR_SKIP
        };
        String[] sponsorCategoryColors = new String[] {
                "#00D400", "#FFFF00", "#CC00FF", "#FF1684", "#00FFFF",
                "#0202ED", "#008FD6", "#FF6666", "#7300FF", "#FF9900"
        };
        for (int i = 0; i < sponsorCategoryIds.length; i++) {
            DEFAULTS.put("sponsorblock_category_" + sponsorCategoryIds[i],
                    sponsorCategoryDefaults[i]);
            DEFAULTS.put("sponsorblock_category_" + sponsorCategoryIds[i] + "_color",
                    sponsorCategoryColors[i]);
        }
        String[] rydOffByDefault = new String[] {
                KEY_RYD_ENABLED,
                KEY_RYD_SHOW_ON_SHORTS,
                KEY_RYD_AS_PERCENTAGE,
                KEY_RYD_COMPACT_LIKE_BUTTON,
                KEY_RYD_SHOW_ESTIMATED_LIKES,
                KEY_RYD_SHOW_API_TOAST
        };
        for (String key : rydOffByDefault) DEFAULTS.put(key, "false");
        DEFAULTS.put(KEY_SWIPE_ENABLE_BRIGHTNESS, "false");
        DEFAULTS.put(KEY_SWIPE_ENABLE_VOLUME, "false");
        DEFAULTS.put(KEY_SWIPE_PRESS_TO_SWIPE, "false");
        DEFAULTS.put(KEY_SWIPE_HAPTIC_FEEDBACK, "true");
        DEFAULTS.put(KEY_SWIPE_SAVE_RESTORE_BRIGHTNESS, "true");
        DEFAULTS.put(KEY_SWIPE_AUTO_BRIGHTNESS, "false");
        DEFAULTS.put(KEY_SWIPE_OVERLAY_STYLE, SWIPE_OVERLAY_HORIZONTAL);
        DEFAULTS.put(KEY_SWIPE_OVERLAY_OPACITY, "60");
        DEFAULTS.put(KEY_SWIPE_BRIGHTNESS_COLOR, "#FFFFC107");
        DEFAULTS.put(KEY_SWIPE_VOLUME_COLOR, "#FF2196F3");
        DEFAULTS.put(KEY_SWIPE_TEXT_SIZE, "14");
        DEFAULTS.put(KEY_SWIPE_TIMEOUT, "1000");
        DEFAULTS.put(KEY_SWIPE_MAGNITUDE_THRESHOLD, "45");
        DEFAULTS.put(KEY_SWIPE_VOLUME_SENSITIVITY, "1.0");
        String[] seekbarOffByDefault = new String[] {
                KEY_SEEKBAR_DISABLE_PRECISE_SEEKING,
                KEY_SEEKBAR_ENABLE_CUSTOM_COLOR,
                KEY_SEEKBAR_ENABLE_LARGE_FULLSCREEN,
                KEY_SEEKBAR_ENABLE_SLIDE_TO_SEEK,
                KEY_SEEKBAR_ENABLE_TAP_TO_SEEK,
                KEY_SEEKBAR_HIDE_PLAYER_SEEKBAR,
                KEY_SEEKBAR_HIDE_THUMBNAILS_SEEKBAR,
                KEY_SEEKBAR_HIDE_TIMESTAMP
        };
        for (String key : seekbarOffByDefault) DEFAULTS.put(key, "false");
        DEFAULTS.put(KEY_SEEKBAR_CUSTOM_COLOR, "#FFFF0000");
        DEFAULTS.put(KEY_SEEKBAR_CUSTOM_ACCENT_COLOR, "#FFFF0000");
        DEFAULTS.put(KEY_ALT_THUMB_HOME, ALT_THUMB_ORIGINAL);
        DEFAULTS.put(KEY_ALT_THUMB_SUBSCRIPTIONS, ALT_THUMB_ORIGINAL);
        DEFAULTS.put(KEY_ALT_THUMB_YOU, ALT_THUMB_ORIGINAL);
        DEFAULTS.put(KEY_ALT_THUMB_PLAYER, ALT_THUMB_ORIGINAL);
        DEFAULTS.put(KEY_ALT_THUMB_SEARCH, ALT_THUMB_ORIGINAL);
        DEFAULTS.put(KEY_ALT_THUMB_DEARROW_ENABLED, "false");
        DEFAULTS.put(KEY_ALT_THUMB_SHOW_API_TOAST, "false");
        DEFAULTS.put(KEY_ALT_THUMB_API_ENDPOINT, DEARROW_DEFAULT_ENDPOINT);
        DEFAULTS.put(KEY_ALT_THUMB_FAST_STILLS, "false");
        DEFAULTS.put(KEY_ALT_THUMB_STILL_TIME, ALT_THUMB_TIME_MIDDLE);
    }
    private static volatile Context appContext;
    private static volatile SharedPreferences prefs;
    private static volatile boolean lifecycleRegistered;
    private static volatile boolean componentCallbacksRegistered;

    private AppForgeSettings() {
    }

    /** Captures the application context and loads SharedPreferences. */
    public static void install(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        appContext = app;
        if (prefs == null) {
            try {
                prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            } catch (Throwable ignored) {
            }
        }
        try {
            AppForgeTheme.applyToContext(app);
        } catch (Throwable ignored) {
        }
        if (!componentCallbacksRegistered && app instanceof Application) {
            componentCallbacksRegistered = true;
            final Context installedApp = app;
            try {
                ((Application) app).registerComponentCallbacks(
                        new android.content.ComponentCallbacks() {
                            @Override
                            public void onConfigurationChanged(Configuration newConfig) {
                                try {
                                    AppForgeTheme.onConfigurationChanged(installedApp);
                                } catch (Throwable ignored) {
                                }
                            }

                            @Override
                            public void onLowMemory() {
                            }
                        });
            } catch (Throwable ignored) {
            }
        }
        if (!lifecycleRegistered && app instanceof Application) {
            lifecycleRegistered = true;
            try {
                ((Application) app).registerActivityLifecycleCallbacks(
                        new Application.ActivityLifecycleCallbacks() {
                            @Override
                            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                            }

                            @Override
                            public void onActivityStarted(Activity activity) {
                            }

                            @Override
                            public void onActivityResumed(Activity activity) {
                                currentActivity = new WeakReference<Activity>(activity);
                                try {
                                    if (AppForgeTheme.handleActivityResumed(activity)
                                            && !activity.isFinishing()) {
                                        activity.recreate();
                                        return;
                                    }
                                } catch (Throwable ignored) {
                                }
                                try {
                                    AppForgeGeneral.onActivityResumed(activity);
                                } catch (Throwable ignored) {
                                }
                            }

                            @Override
                            public void onActivityPaused(Activity activity) {
                            }

                            @Override
                            public void onActivityStopped(Activity activity) {
                            }

                            @Override
                            public void onActivitySaveInstanceState(
                                    Activity activity, Bundle outState) {
                            }

                            @Override
                            public void onActivityDestroyed(Activity activity) {
                                WeakReference<Activity> ref = currentActivity;
                                if (ref != null && ref.get() == activity) {
                                    currentActivity = null;
                                }
                            }
                        });
            } catch (Throwable ignored) {
                lifecycleRegistered = false;
            }
        }
    }

    public static Context getAppContext() {
        Context current = appContext;
        if (current != null) return current;
        return context();
    }

    /** Most recently resumed Activity, used for Picture-in-Picture checks. */
    public static Activity getCurrentActivity() {
        WeakReference<Activity> ref = currentActivity;
        return ref == null ? null : ref.get();
    }

    private static Context context() {
        Context current = appContext;
        if (current != null) return current;
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Method currentApplication = activityThread.getMethod("currentApplication");
            Object value = currentApplication.invoke(null);
            if (value instanceof Context) {
                install((Context) value);
                return appContext;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static SharedPreferences preferences() {
        SharedPreferences current = prefs;
        if (current != null) return current;
        Context context = context();
        if (context == null) return null;
        install(context);
        return prefs;
    }

    /** Marks a runtime setting as belonging to a patch applied in this build. */
    public static void markApplied(String key) {
        if (key != null && key.length() > 0) APPLIED.add(key);
    }

    /** Marks a patch key as applied. */
    public static boolean isApplied(String key) {
        return key != null && APPLIED.contains(key);
    }

    public static boolean isEnabled(String key) {
        return isEnabled(key, true);
    }

    public static boolean isEnabled(String key, boolean defaultValue) {
        SharedPreferences p = preferences();
        boolean fallback = defaultValue;
        if (KEY_CHANGE_SHARE_SHEET.equals(key)) {
            fallback = false;
        } else if (DEFAULTS.containsKey(key)) {
            fallback = "true".equalsIgnoreCase(DEFAULTS.get(key));
        }
        if (p == null) return fallback;
        try {
            return p.getBoolean(key, fallback);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static boolean isEnabled(Context context, String key, boolean defaultValue) {
        install(context);
        return isEnabled(key, defaultValue);
    }

    public static void setEnabled(String key, boolean enabled) {
        setEnabled(null, key, enabled);
    }

    public static void setEnabled(Context context, String key, boolean enabled) {
        if (context != null) install(context);
        SharedPreferences p = preferences();
        if (p == null) return;
        try {
            p.edit().putBoolean(key, enabled).apply();
        } catch (Throwable ignored) {
        }
    }

    public static String getString(String key, String defaultValue) {
        String fallback = DEFAULTS.containsKey(key) ? DEFAULTS.get(key) : defaultValue;
        SharedPreferences p = preferences();
        if (p == null) return fallback;
        try {
            String value = p.getString(key, fallback);
            return value == null ? fallback : value;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    public static void setString(String key, String value) {
        setString(null, key, value);
    }

    public static void setString(Context context, String key, String value) {
        if (context != null) install(context);
        SharedPreferences p = preferences();
        if (p == null) return;
        try {
            p.edit().putString(key, value).apply();
        } catch (Throwable ignored) {
        }
    }

    public static int getInt(String key, int defaultValue) {
        String value = getString(key, String.valueOf(defaultValue));
        try {
            return Integer.parseInt(value.trim());
        } catch (Throwable ignored) {
            return defaultValue;
        }
    }

    public static void setInt(Context context, String key, int value) {
        setString(context, key, String.valueOf(value));
    }

    public static void setDefaultSpoofVersion(String targetVersion) {
        if (targetVersion != null && targetVersion.length() > 0) {
            DEFAULTS.put(KEY_SPOOF_APP_VERSION_TARGET, targetVersion);
        }
    }

    /**
     * Resolves the player client version at runtime. Returns [current] when the
     * patch is disabled so the stock player request stays untouched.
     */
    public static String resolveSpoofVersion(String current) {
        if (!isEnabled(KEY_SPOOF_APP_VERSION, true)) return current;
        String target = getString(KEY_SPOOF_APP_VERSION_TARGET, "20.40.45");
        if (target == null || target.trim().length() == 0) return current;
        return target.trim();
    }

    /**
     * Forces SABR / media-fetch hot feature flags to false while the playback
     * fix is enabled, otherwise leaves YouTube's original lookup result intact.
     */
    public static boolean suppressPlaybackFlag(boolean original) {
        return isEnabled(KEY_FIX_VIDEO_PLAYBACK, true) ? false : original;
    }

    /** Returns false for Cronet's enableQuic while the QUIC toggle is enabled. */
    public static boolean suppressQuic(boolean original) {
        return isEnabled(KEY_DISABLE_QUIC_PROTOCOL, true) ? false : original;
    }

    /** Prevents Custom Tabs binding while the open-links-externally toggle is on. */
    public static String openLinksExternally(String original) {
        return isEnabled(KEY_OPEN_LINKS_EXTERNALLY, true) ? "" : original;
    }

    /** Empties YouTube's remote layout/config headers while the toggle is on. */
    public static String disableLayoutUpdates(String key, String value) {
        if (!isEnabled(KEY_DISABLE_LAYOUT_UPDATES, true) || key == null) return value;
        if ("X-Youtube-Cold-Config-Data".equals(key)
                || "X-Youtube-Cold-Hash-Data".equals(key)
                || "X-Youtube-Hot-Config-Data".equals(key)
                || "X-Youtube-Hot-Hash-Data".equals(key)) {
            return "";
        }
        return value;
    }

    /**
     * Adds the AppForge Settings entry to YouTube's settings toolbar menu.
     * Called from the injected SettingsActivity.onCreatePanelMenu hook.
     */
    public static void addSettingsMenu(final Activity activity, Menu menu) {
        if (activity == null || menu == null) return;
        install(activity);
        try {
            MenuItem existing = menu.findItem(0x00AF0001);
            if (existing != null) return;
            MenuItem item = menu.add(0, 0x00AF0001, 0, "AppForge Settings");
            item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
            if (Build.VERSION.SDK_INT >= 26) {
                item.setContentDescription("AppForge Settings");
                item.setTooltipText("AppForge Settings");
            }
            android.graphics.drawable.Drawable icon = loadYouTubeSettingsIcon(activity);
            if (icon != null) {
                try {
                    AppForgeTheme.ThemeInfo theme = AppForgeTheme.findTheme(
                            activity, AppForgeTheme.selectedThemeId(activity));
                    int textColor = AppForgeTheme.paletteFor(activity, theme)[2];
                    icon.mutate();
                    icon.setColorFilter(textColor, android.graphics.PorterDuff.Mode.SRC_IN);
                } catch (Throwable ignored) {
                }
                item.setIcon(icon);
            } else {
                item.setIcon(android.R.drawable.ic_menu_manage);
            }
            item.setOnMenuItemClickListener(new MenuItem.OnMenuItemClickListener() {
                @Override
                public boolean onMenuItemClick(MenuItem clicked) {
                    try {
                        Intent intent = new Intent(activity, AppForgeSettingsActivity.class);
                        activity.startActivity(intent);
                        return true;
                    } catch (Throwable ignored) {
                        return false;
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static android.graphics.drawable.Drawable loadYouTubeSettingsIcon(Activity activity) {
        try {
            int flags = activity.getResources().getConfiguration().uiMode;
            boolean night = (flags & 0x30) == 0x20;
            String[] names = new String[] {
                    "yt_outline_gear_vd_theme_24",
                    night ? "yt_outline_gear_white_24" : "yt_outline_gear_black_24",
                    "yt_outline_gear_black_24",
                    "ic_settings_grey"
            };
            for (String name : names) {
                int id = activity.getResources().getIdentifier(
                        name, "drawable", activity.getPackageName());
                if (id == 0) continue;
                android.graphics.drawable.Drawable drawable =
                        activity.getResources().getDrawable(id, activity.getTheme());
                if (drawable != null) return drawable;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Exports user-saved AppForge settings as a readable JSON document. */
    public static String exportSettingsJson() {
        try {
            SharedPreferences p = preferences();
            JSONObject root = new JSONObject();
            if (p != null) {
                Map<String, ?> all = p.getAll();
                for (Map.Entry<String, ?> entry : all.entrySet()) {
                    Object value = entry.getValue();
                    if (value instanceof Boolean || value instanceof String
                            || value instanceof Number) {
                        root.put(entry.getKey(), value);
                    }
                }
            }
            return root.toString(2);
        } catch (Throwable ignored) {
            return "{}";
        }
    }

    /** Imports a JSON document produced by {@link #exportSettingsJson()}. */
    public static int importSettingsJson(String json) {
        if (json == null || json.trim().isEmpty()) return -1;
        try {
            JSONObject root = new JSONObject(json);
            SharedPreferences p = preferences();
            if (p == null) return -1;
            SharedPreferences.Editor editor = p.edit();
            int count = 0;
            Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (key == null || key.isEmpty()) continue;
                Object value = root.opt(key);
                if (value instanceof Boolean) {
                    editor.putBoolean(key, ((Boolean) value).booleanValue());
                    count++;
                } else if (value instanceof String) {
                    editor.putString(key, (String) value);
                    count++;
                } else if (value instanceof Number) {
                    editor.putString(key, String.valueOf(value));
                    count++;
                }
            }
            editor.apply();
            return count;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    /** Opens the settings page from anywhere (used for diagnostics/testing). */
    public static void openSettings(Context context) {
        if (context == null) return;
        try {
            Intent intent = new Intent(context, AppForgeSettingsActivity.class);
            if (!(context instanceof Activity)) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(intent);
        } catch (Throwable ignored) {
        }
    }
}
