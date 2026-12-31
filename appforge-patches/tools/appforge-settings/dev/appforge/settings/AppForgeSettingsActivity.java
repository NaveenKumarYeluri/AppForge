package dev.appforge.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * In-app AppForge settings page. Built entirely with framework widgets so the
 * patch needs no compiled resources or aapt2 on the phone.
 *
 * The UI is hierarchical: the home page lists parent categories, and each
 * category opens a dedicated child page. Themes have an extra level so normal
 * and Material You themes are not mixed into one long list.
 */
public class AppForgeSettingsActivity extends Activity {

    private static final int CARD_RADIUS_DP = 12;
    private static final int PAGE_HOME = 0;
    private static final int PAGE_THEMES = 1;
    private static final int PAGE_THEMES_NORMAL = 2;
    private static final int PAGE_THEMES_MATERIAL_YOU = 3;
    private static final int PAGE_ADS = 4;
    private static final int PAGE_PLAYBACK = 5;
    private static final int PAGE_INTERFACE = 6;
    private static final int PAGE_NETWORK = 7;
    private static final int PAGE_SHARING = 8;
    private static final int PAGE_SHORTS = 9;
    private static final int PAGE_DIAGNOSTICS = 10;
    private static final int PAGE_SHORTS_PLAYER = 11;
    private static final int PAGE_SHORTS_OPEN_WITH = 12;
    private static final int PAGE_PLAYER = 13;
    private static final int PAGE_PLAYER_ACTION_BUTTONS = 14;
    private static final int PAGE_PLAYER_COMMENTS = 15;
    private static final int PAGE_PLAYER_EXTERNAL_DOWNLOADS = 16;
    private static final int PAGE_PLAYER_FLYOUT = 17;
    private static final int PAGE_PLAYER_HAPTIC = 18;
    private static final int PAGE_PLAYER_MINIPLAYER = 19;
    private static final int PAGE_PLAYER_VIDEO_DESCRIPTION = 20;
    private static final int PAGE_PLAYER_MINIPLAYER_TYPE = 21;
    private static final int PAGE_FEED = 22;
    private static final int PAGE_FEED_CHANNEL = 23;
    private static final int PAGE_FEED_FILTER_BAR = 24;
    private static final int PAGE_FEED_KEYWORDS = 25;
    private static final int PAGE_GENERAL = 26;
    private static final int PAGE_GENERAL_CUSTOM_FILTER = 27;
    private static final int PAGE_GENERAL_NAV_BUTTONS = 28;
    private static final int PAGE_GENERAL_TOOLBAR = 29;
    private static final int PAGE_GENERAL_START_PAGE = 30;
    private static final int PAGE_GENERAL_HEADER_LOGO = 31;
    private static final int PAGE_GENERAL_LAYOUT_FORM_FACTOR = 32;
    private static final int PAGE_GENERAL_SPLASH_STYLE = 33;
    private static final int PAGE_GENERAL_SPOOF_TARGET = 34;
    private static final int PAGE_VIDEO = 35;
    private static final int PAGE_VIDEO_QUALITY_MOBILE = 36;
    private static final int PAGE_VIDEO_QUALITY_WIFI = 37;
    private static final int PAGE_VIDEO_SHORTS_QUALITY_MOBILE = 38;
    private static final int PAGE_VIDEO_SHORTS_QUALITY_WIFI = 39;
    private static final int PAGE_VIDEO_DEFAULT_SPEED = 40;
    private static final int PAGE_MISC = 41;
    private static final int PAGE_MISC_DEBUGGING = 42;
    private static final int PAGE_MISC_GMSCORE = 43;
    private static final int PAGE_MISC_SPOOF_STREAMS = 44;
    private static final int PAGE_MISC_SPOOF_CLIENT = 45;
    private static final int PAGE_MISC_LANGUAGE = 46;
    private static final int PAGE_SPONSORBLOCK = 47;
    private static final int PAGE_SPONSORBLOCK_SKIP_BUTTON_DURATION = 48;
    private static final int PAGE_SPONSORBLOCK_SKIP_TOAST_DURATION = 49;
    private static final int PAGE_RYD = 50;
    private static final int PAGE_SWIPE = 51;
    private static final int PAGE_SWIPE_OVERLAY_STYLE = 52;
    private static final int PAGE_SEEKBAR = 53;
    private static final int PAGE_ALT_THUMB = 54;
    private static final int PAGE_ALT_THUMB_STILL_TIME = 55;
    private static final int PAGE_DOWNLOADS = 56;
    private static final int PAGE_DOWNLOAD_QUALITY = 57;

    private int colorBg;
    private int colorSurface;
    private int colorText;
    private int colorAccent;
    private int colorSubtle;

    private LinearLayout content;
    private TextView topBarTitle;
    private int currentPage = PAGE_HOME;
    private View rootView;
    private Object predictiveBackCallback;

    private static final class Entry {
        final String key;
        final String title;
        final String description;
        Entry(String key, String title, String description) {
            this.key = key;
            this.title = title;
            this.description = description;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(android.R.style.Theme_Material_NoActionBar);
        AppForgeTheme.applyToActivity(this);
        super.onCreate(savedInstanceState);
        AppForgeSettings.install(this);
        if (savedInstanceState != null) {
            currentPage = savedInstanceState.getInt("appforge_page", PAGE_HOME);
        }
        int[] palette = AppForgeTheme.paletteForSelected(this);
        colorBg = palette[0];
        // Flat YouTube-style settings use the plain theme background, never a
        // tinted card surface.
        colorSurface = colorBg;
        colorText = palette[2];
        colorAccent = palette[3];
        colorSubtle = palette[4];

        Window window = getWindow();
        boolean edgeToEdge = Build.VERSION.SDK_INT >= 30;
        if (window != null) {
            if (edgeToEdge) {
                Api30.applyEdgeToEdge(this, window, isLight(colorBg));
            } else {
                window.setStatusBarColor(colorBg);
                window.setNavigationBarColor(colorBg);
                int flags = window.getDecorView().getSystemUiVisibility();
                if (isLight(colorBg)) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                } else {
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                }
                if (Build.VERSION.SDK_INT >= 26) {
                    if (isLight(colorBg)) {
                        flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    } else {
                        flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                }
                window.getDecorView().setSystemUiVisibility(flags);
            }
        }

        LinearLayout root = new LinearLayout(this);
        rootView = root;
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(colorBg);
        if (edgeToEdge) {
            Api30.applyInsets(root);
        }

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(colorBg);
        topBar.setPadding(dp(10), dp(10), dp(12), dp(10));

        TextView back = new TextView(this);
        back.setText("\u2190");
        back.setTextColor(colorText);
        back.setTextSize(24f);
        back.setPadding(dp(6), dp(2), dp(12), dp(2));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                handleBack();
            }
        });
        topBar.addView(back);

        topBarTitle = new TextView(this);
        topBarTitle.setTextColor(colorText);
        topBarTitle.setTextSize(20f);
        topBarTitle.setGravity(Gravity.CENTER_VERTICAL);
        topBar.addView(topBarTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        View topDivider = new View(this);
        topDivider.setBackgroundColor(AppForgeTheme.withAlpha(colorSubtle, 0x33));
        root.addView(topDivider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(colorBg);
        scroll.setFillViewport(true);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setBackgroundColor(colorBg);
        content.setPadding(0, 0, 0, dp(24));

        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll);
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 33) {
            predictiveBackCallback = Api33.registerBack(this, new Runnable() {
                @Override
                public void run() {
                    handleBack();
                }
            });
        }
        renderPage();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("appforge_page", currentPage);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (content != null && currentPage == PAGE_DOWNLOADS) {
            renderPage();
        }
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= 33 && predictiveBackCallback != null) {
            try {
                Api33.unregisterBack(this, predictiveBackCallback);
            } catch (Throwable ignored) {
            }
        }
        predictiveBackCallback = null;
        super.onDestroy();
    }

    private static final class Api30 {
        static void applyEdgeToEdge(Activity activity, Window window, boolean light) {
            window.setDecorFitsSystemWindows(false);
            window.setStatusBarColor(0);
            window.setNavigationBarColor(0);
            window.setNavigationBarContrastEnforced(false);
            android.view.WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(light ? mask : 0, mask);
            }
        }

        static void applyInsets(final View view) {
            view.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public android.view.WindowInsets onApplyWindowInsets(
                        View v, android.view.WindowInsets insets) {
                    android.graphics.Insets bars = insets.getInsets(
                            android.view.WindowInsets.Type.systemBars()
                                    | android.view.WindowInsets.Type.displayCutout());
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                    return android.view.WindowInsets.CONSUMED;
                }
            });
            view.requestApplyInsets();
        }
    }

    private static final class Api33 {
        static Object registerBack(final Activity activity, final Runnable onBack) {
            android.window.OnBackInvokedCallback callback =
                    new android.window.OnBackInvokedCallback() {
                        @Override
                        public void onBackInvoked() {
                            onBack.run();
                        }
                    };
            activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
            return callback;
        }

        static void unregisterBack(Activity activity, Object callback) {
            if (callback instanceof android.window.OnBackInvokedCallback) {
                activity.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                        (android.window.OnBackInvokedCallback) callback);
            }
        }
    }

    private void handleBack() {
        if (currentPage == PAGE_HOME) {
            finish();
        } else {
            currentPage = parentPage(currentPage);
            renderPage();
        }
    }

    private static int parentPage(int page) {
        if (page == PAGE_THEMES_NORMAL || page == PAGE_THEMES_MATERIAL_YOU) return PAGE_THEMES;
        if (page == PAGE_SHORTS_PLAYER || page == PAGE_SHORTS_OPEN_WITH) return PAGE_SHORTS;
        if (page == PAGE_PLAYER_MINIPLAYER_TYPE) return PAGE_PLAYER_MINIPLAYER;
        if (page > PAGE_PLAYER && page <= PAGE_PLAYER_VIDEO_DESCRIPTION) return PAGE_PLAYER;
        if (page == PAGE_FEED_CHANNEL || page == PAGE_FEED_FILTER_BAR
                || page == PAGE_FEED_KEYWORDS) return PAGE_FEED;
        if (page > PAGE_GENERAL && page <= PAGE_GENERAL_SPOOF_TARGET) return PAGE_GENERAL;
        if (page > PAGE_VIDEO && page <= PAGE_VIDEO_DEFAULT_SPEED) return PAGE_VIDEO;
        if (page == PAGE_MISC_SPOOF_CLIENT) return PAGE_MISC_SPOOF_STREAMS;
        if (page > PAGE_MISC && page <= PAGE_MISC_LANGUAGE) return PAGE_MISC;
        if (page == PAGE_SPONSORBLOCK_SKIP_BUTTON_DURATION
                || page == PAGE_SPONSORBLOCK_SKIP_TOAST_DURATION) return PAGE_SPONSORBLOCK;
        if (page == PAGE_SWIPE_OVERLAY_STYLE) return PAGE_SWIPE;
        if (page == PAGE_ALT_THUMB_STILL_TIME) return PAGE_ALT_THUMB;
        if (page == PAGE_DOWNLOAD_QUALITY) return PAGE_DOWNLOADS;
        return PAGE_HOME;
    }

    private void renderPage() {
        content.removeAllViews();
        topBarTitle.setText(pageTitle(currentPage));
        if (currentPage == PAGE_HOME) {
            buildHome();
        } else if (currentPage == PAGE_THEMES) {
            buildThemesHome();
        } else if (currentPage == PAGE_THEMES_NORMAL) {
            buildThemeList(false);
        } else if (currentPage == PAGE_THEMES_MATERIAL_YOU) {
            buildThemeList(true);
        } else if (currentPage == PAGE_ADS) {
            buildEntryPage(adsEntries(), false);
        } else if (currentPage == PAGE_PLAYBACK) {
            buildEntryPage(playbackEntries(), false);
        } else if (currentPage == PAGE_GENERAL) {
            buildGeneralPage();
        } else if (currentPage == PAGE_GENERAL_CUSTOM_FILTER) {
            buildGeneralCustomFilterPage();
        } else if (currentPage == PAGE_GENERAL_NAV_BUTTONS) {
            buildEntryPage(generalNavEntries(), false);
        } else if (currentPage == PAGE_GENERAL_TOOLBAR) {
            buildEntryPage(generalToolbarEntries(), false);
        } else if (currentPage == PAGE_GENERAL_START_PAGE) {
            buildGeneralStartPage();
        } else if (currentPage == PAGE_GENERAL_HEADER_LOGO) {
            buildGeneralHeaderLogoPage();
        } else if (currentPage == PAGE_GENERAL_LAYOUT_FORM_FACTOR) {
            buildGeneralLayoutFormFactorPage();
        } else if (currentPage == PAGE_GENERAL_SPLASH_STYLE) {
            buildGeneralSplashStylePage();
        } else if (currentPage == PAGE_GENERAL_SPOOF_TARGET) {
            buildGeneralSpoofTargetPage();
        } else if (currentPage == PAGE_VIDEO) {
            buildVideoPage();
        } else if (currentPage == PAGE_VIDEO_QUALITY_MOBILE) {
            buildVideoQualityPage(AppForgeSettings.KEY_VIDEO_DEFAULT_QUALITY_MOBILE);
        } else if (currentPage == PAGE_VIDEO_QUALITY_WIFI) {
            buildVideoQualityPage(AppForgeSettings.KEY_VIDEO_DEFAULT_QUALITY_WIFI);
        } else if (currentPage == PAGE_VIDEO_SHORTS_QUALITY_MOBILE) {
            buildVideoQualityPage(AppForgeSettings.KEY_VIDEO_DEFAULT_SHORTS_QUALITY_MOBILE);
        } else if (currentPage == PAGE_VIDEO_SHORTS_QUALITY_WIFI) {
            buildVideoQualityPage(AppForgeSettings.KEY_VIDEO_DEFAULT_SHORTS_QUALITY_WIFI);
        } else if (currentPage == PAGE_VIDEO_DEFAULT_SPEED) {
            buildVideoDefaultSpeedPage();
        } else if (currentPage == PAGE_MISC) {
            buildMiscPage();
        } else if (currentPage == PAGE_MISC_DEBUGGING) {
            buildMiscDebuggingPage();
        } else if (currentPage == PAGE_MISC_GMSCORE) {
            buildMiscGmsCorePage();
        } else if (currentPage == PAGE_MISC_SPOOF_STREAMS) {
            buildMiscSpoofStreamsPage();
        } else if (currentPage == PAGE_MISC_SPOOF_CLIENT) {
            buildMiscSpoofClientPage();
        } else if (currentPage == PAGE_MISC_LANGUAGE) {
            buildMiscLanguagePage();
        } else if (currentPage == PAGE_SPONSORBLOCK) {
            buildSponsorBlockPage();
        } else if (currentPage == PAGE_SPONSORBLOCK_SKIP_BUTTON_DURATION) {
            buildSponsorBlockDurationPage(
                    AppForgeSettings.KEY_SPONSORBLOCK_SKIP_BUTTON_DURATION,
                    "How long to show the skip and skip to highlight buttons before automatically hiding.");
        } else if (currentPage == PAGE_SPONSORBLOCK_SKIP_TOAST_DURATION) {
            buildSponsorBlockDurationPage(
                    AppForgeSettings.KEY_SPONSORBLOCK_SKIP_TOAST_DURATION,
                    "How long to show the undo skip action.");
        } else if (currentPage == PAGE_RYD) {
            buildReturnYouTubeDislikePage();
        } else if (currentPage == PAGE_SWIPE) {
            buildSwipeControlsPage();
        } else if (currentPage == PAGE_SWIPE_OVERLAY_STYLE) {
            buildSwipeOverlayStylePage();
        } else if (currentPage == PAGE_SEEKBAR) {
            buildSeekbarPage();
        } else if (currentPage == PAGE_ALT_THUMB) {
            buildAlternativeThumbnailsPage();
        } else if (currentPage == PAGE_ALT_THUMB_STILL_TIME) {
            buildAltThumbStillTimePage();
        } else if (currentPage == PAGE_DOWNLOADS) {
            buildDownloadsPage();
        } else if (currentPage == PAGE_DOWNLOAD_QUALITY) {
            buildDownloadQualityPage();
        } else if (currentPage == PAGE_PLAYER) {
            buildPlayerPage();
        } else if (currentPage == PAGE_PLAYER_ACTION_BUTTONS) {
            buildEntryPage(playerActionButtonsEntries(), false);
        } else if (currentPage == PAGE_PLAYER_COMMENTS) {
            buildEntryPage(playerCommentsEntries(), false);
        } else if (currentPage == PAGE_PLAYER_EXTERNAL_DOWNLOADS) {
            buildPlayerExternalDownloadsPage();
        } else if (currentPage == PAGE_PLAYER_FLYOUT) {
            buildEntryPage(playerFlyoutEntries(), false);
        } else if (currentPage == PAGE_PLAYER_HAPTIC) {
            buildEntryPage(playerHapticEntries(), false);
        } else if (currentPage == PAGE_PLAYER_MINIPLAYER) {
            buildPlayerMiniplayerPage();
        } else if (currentPage == PAGE_PLAYER_VIDEO_DESCRIPTION) {
            buildEntryPage(playerVideoDescriptionEntries(), false);
        } else if (currentPage == PAGE_PLAYER_MINIPLAYER_TYPE) {
            buildPlayerMiniplayerTypePage();
        } else if (currentPage == PAGE_FEED) {
            buildFeedPage();
        } else if (currentPage == PAGE_FEED_CHANNEL) {
            buildFeedChannelPage();
        } else if (currentPage == PAGE_FEED_FILTER_BAR) {
            buildEntryPage(feedFilterBarEntries(), false);
        } else if (currentPage == PAGE_FEED_KEYWORDS) {
            buildFeedKeywordsPage();
        } else if (currentPage == PAGE_INTERFACE) {
            buildEntryPage(interfaceEntries(), false);
        } else if (currentPage == PAGE_NETWORK) {
            buildEntryPage(networkEntries(), false);
        } else if (currentPage == PAGE_SHARING) {
            buildEntryPage(sharingEntries(), false);
        } else if (currentPage == PAGE_SHORTS) {
            buildShortsPage();
        } else if (currentPage == PAGE_SHORTS_PLAYER) {
            buildEntryPage(shortsPlayerEntries(), false);
        } else if (currentPage == PAGE_SHORTS_OPEN_WITH) {
            buildOpenShortsWithPage();
        } else if (currentPage == PAGE_DIAGNOSTICS) {
            buildEntryPage(diagnosticsEntries(), false);
        }
    }

    private String pageTitle(int page) {
        switch (page) {
            case PAGE_THEMES: return "Themes";
            case PAGE_THEMES_NORMAL: return "Normal Themes";
            case PAGE_THEMES_MATERIAL_YOU: return "Material You Themes";
            case PAGE_ADS: return "Ads";
            case PAGE_PLAYBACK: return "Playback";
            case PAGE_INTERFACE: return "Interface";
            case PAGE_NETWORK: return "Network";
            case PAGE_SHARING: return "Sharing";
            case PAGE_SHORTS: return "Shorts";
            case PAGE_SHORTS_PLAYER: return "Shorts player";
            case PAGE_SHORTS_OPEN_WITH: return "Open Shorts with";
            case PAGE_PLAYER: return "Player";
            case PAGE_PLAYER_ACTION_BUTTONS: return "Action buttons";
            case PAGE_PLAYER_COMMENTS: return "Comments";
            case PAGE_PLAYER_EXTERNAL_DOWNLOADS: return "External downloads";
            case PAGE_PLAYER_FLYOUT: return "Flyout menu";
            case PAGE_PLAYER_HAPTIC: return "Haptic feedback";
            case PAGE_PLAYER_MINIPLAYER: return "Miniplayer";
            case PAGE_PLAYER_VIDEO_DESCRIPTION: return "Video description";
            case PAGE_PLAYER_MINIPLAYER_TYPE: return "Miniplayer type";
            case PAGE_FEED: return "Feed";
            case PAGE_FEED_CHANNEL: return "Channel page";
            case PAGE_FEED_FILTER_BAR: return "Filter bar";
            case PAGE_FEED_KEYWORDS: return "Hide keyword content";
            case PAGE_GENERAL: return "General";
            case PAGE_GENERAL_CUSTOM_FILTER: return "Custom filter";
            case PAGE_GENERAL_NAV_BUTTONS: return "Navigation buttons";
            case PAGE_GENERAL_TOOLBAR: return "Toolbar";
            case PAGE_GENERAL_START_PAGE: return "Change start page";
            case PAGE_GENERAL_HEADER_LOGO: return "Header logo";
            case PAGE_GENERAL_LAYOUT_FORM_FACTOR: return "Layout form factor";
            case PAGE_GENERAL_SPLASH_STYLE: return "Splash screen style";
            case PAGE_GENERAL_SPOOF_TARGET: return "Spoof app version target";
            case PAGE_VIDEO: return "Video";
            case PAGE_VIDEO_QUALITY_MOBILE: return "Default video quality on mobile network";
            case PAGE_VIDEO_QUALITY_WIFI: return "Default video quality on Wi-Fi network";
            case PAGE_VIDEO_SHORTS_QUALITY_MOBILE: return "Default Shorts quality on mobile network";
            case PAGE_VIDEO_SHORTS_QUALITY_WIFI: return "Default Shorts quality on Wi-Fi network";
            case PAGE_VIDEO_DEFAULT_SPEED: return "Default playback speed";
            case PAGE_MISC: return "Miscellaneous";
            case PAGE_MISC_DEBUGGING: return "Debugging";
            case PAGE_MISC_GMSCORE: return "GmsCore";
            case PAGE_MISC_SPOOF_STREAMS: return "Spoof video streams";
            case PAGE_MISC_SPOOF_CLIENT: return "Default client";
            case PAGE_MISC_LANGUAGE: return "App language";
            case PAGE_SPONSORBLOCK: return "SponsorBlock";
            case PAGE_SPONSORBLOCK_SKIP_BUTTON_DURATION: return "Skip button duration";
            case PAGE_SPONSORBLOCK_SKIP_TOAST_DURATION: return "Skip toast duration";
            case PAGE_RYD: return "Return YouTube Dislike";
            case PAGE_SWIPE: return "Swipe controls";
            case PAGE_SWIPE_OVERLAY_STYLE: return "Swipe overlay style";
            case PAGE_SEEKBAR: return "Seekbar";
            case PAGE_ALT_THUMB: return "Alternative thumbnails";
            case PAGE_ALT_THUMB_STILL_TIME: return "Video time to take still captures from";
            case PAGE_DOWNLOADS: return "Downloads";
            case PAGE_DOWNLOAD_QUALITY: return "Default download quality";
            case PAGE_DIAGNOSTICS: return "Diagnostics";
            default: return "AppForge Settings";
        }
    }

    private void buildHome() {
        int categories = 0;
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_THEMES)
                && !AppForgeTheme.themes(this).isEmpty()) {
            AppForgeTheme.ThemeInfo current = AppForgeTheme.findTheme(
                    this, AppForgeTheme.selectedThemeId(this));
            addMenuCard("\u25D0", "Themes",
                    current != null ? "Current: " + current.name : "Normal and Material You themes",
                    PAGE_THEMES, true);
            categories++;
        }
        List<Entry> ads = visibleEntries(adsEntries());
        if (!ads.isEmpty()) {
            addMenuCard("\u2298", "Ads", summary(ads.size(), "ad-blocking option"), PAGE_ADS, true);
            categories++;
        }
        List<Entry> playback = visibleEntries(playbackEntries());
        if (!playback.isEmpty()) {
            addMenuCard("\u25B6", "Playback", summary(playback.size(), "playback option"), PAGE_PLAYBACK, true);
            categories++;
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_GENERAL_ENABLE_CUSTOM_FILTER)) {
            List<Entry> general = visibleEntries(generalEntries());
            addMenuCard("\u2699", "General",
                    general.isEmpty() ? "General layout and navigation options"
                            : summary(general.size(), "general option"),
                    PAGE_GENERAL, true);
            categories++;
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_VIDEO_DEFAULT_QUALITY_MOBILE)) {
            List<Entry> video = visibleEntries(videoEntries());
            addMenuCard("\u25B6", "Video",
                    summary(video.size(), "video option"),
                    PAGE_VIDEO, true);
            categories++;
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_DOWNLOAD_IN_APP_ENABLED)) {
            addMenuCard("\u21E9", "Downloads",
                    "In-app video downloading and default quality",
                    PAGE_DOWNLOADS, true);
            categories++;
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_MISC_DEBUG_LOGGING)) {
            addMenuCard("\u2699", "Miscellaneous",
                    "Debugging, GmsCore, spoof video streams, import/export and sharing",
                    PAGE_MISC, true);
            categories++;
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_SPONSORBLOCK_ENABLED)) {
            addMenuCard("\u24E7", "SponsorBlock",
                    AppForgeSettings.isEnabled(this,
                            AppForgeSettings.KEY_SPONSORBLOCK_ENABLED, false)
                            ? "SponsorBlock is enabled"
                            : "Skip sponsored segments and more",
                    PAGE_SPONSORBLOCK, true);
            categories++;
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_RYD_ENABLED)) {
            addMenuCard("\u25BD", "Return YouTube Dislike",
                    AppForgeSettings.isEnabled(this,
                            AppForgeSettings.KEY_RYD_ENABLED, false)
                            ? "Dislikes are shown"
                            : "Show estimated dislikes from the RYD API",
                    PAGE_RYD, true);
            categories++;
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_SWIPE_ENABLE_BRIGHTNESS)) {
            addMenuCard("\u21C5", "Swipe controls",
                    "Brightness and volume gestures",
                    PAGE_SWIPE, true);
            categories++;
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_SEEKBAR_DISABLE_PRECISE_SEEKING)) {
            addMenuCard("\u25AC", "Seekbar",
                    "Seekbar gestures, colors, size and visibility",
                    PAGE_SEEKBAR, true);
            categories++;
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_ALT_THUMB_HOME)) {
            addMenuCard("\u25A3", "Alternative thumbnails",
                    "DeArrow and still-capture thumbnails by surface",
                    PAGE_ALT_THUMB, true);
            categories++;
        }
        List<Entry> player = visibleEntries(playerEntries());
        if (!player.isEmpty()) {
            addMenuCard("\u25B9", "Player",
                    "Player buttons, components, flyout, haptics and miniplayer",
                    PAGE_PLAYER, true);
            categories++;
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_FEED_HIDE_ALBUM_CARDS)) {
            addMenuCard("\u2261", "Feed",
                    "Feed components, channel page, filter bar, keywords and flyout filters",
                    PAGE_FEED, true);
            categories++;
        }
        List<Entry> iface = visibleEntries(interfaceEntries());
        if (!iface.isEmpty()) {
            addMenuCard("\u25A3", "Interface", summary(iface.size(), "interface option"), PAGE_INTERFACE, true);
            categories++;
        }
        List<Entry> network = visibleEntries(networkEntries());
        if (!network.isEmpty()) {
            addMenuCard("\u25CE", "Network", summary(network.size(), "network option"), PAGE_NETWORK, true);
            categories++;
        }
        List<Entry> sharing = visibleEntries(sharingEntries());
        if (!sharing.isEmpty()) {
            addMenuCard("\u2197", "Sharing", "Share sheet behaviour", PAGE_SHARING, true);
            categories++;
        }
        List<Entry> shorts = visibleEntries(shortsEntries());
        if (!shorts.isEmpty()
                || AppForgeSettings.isApplied(AppForgeSettings.KEY_SHORTS_PLAYER_TYPE)) {
            addMenuCard("\u25B7", "Shorts",
                    "Autoplay, background, feeds and Shorts player components",
                    PAGE_SHORTS, true);
            categories++;
        }
        List<Entry> diagnostics = visibleEntries(diagnosticsEntries());
        if (!diagnostics.isEmpty()) {
            addMenuCard("\u24D8", "Diagnostics", summary(diagnostics.size(), "diagnostic option"), PAGE_DIAGNOSTICS, true);
            categories++;
        }

        if (categories == 0) {
            TextView empty = new TextView(this);
            empty.setText("No patches in this build expose runtime settings.");
            empty.setTextColor(colorSubtle);
            empty.setTextSize(14f);
            empty.setPadding(dp(16), dp(16), dp(16), dp(16));
            content.addView(empty);
        }
    }

    private void buildThemesHome() {
        AppForgeTheme.ThemeInfo current = AppForgeTheme.findTheme(
                this, AppForgeTheme.selectedThemeId(this));
        if (current != null) {
            content.addView(makeCurrentThemeCard(current));
            content.addView(divider());
        }
        if (!AppForgeTheme.isMaterialYouSupported()) {
            TextView warning = new TextView(this);
            warning.setText(
                    "Material You themes are not supported on this Android version " +
                    "(requires Android 12 / API 31 or newer). Normal themes are available below.");
            warning.setTextColor(colorSubtle);
            warning.setTextSize(13f);
            warning.setPadding(dp(16), dp(12), dp(16), dp(12));
            content.addView(warning);
            content.addView(divider());
        }
        addMenuCard("\u25D1", "Normal Themes",
                "White, black and grey backgrounds with Indian accent palettes",
                PAGE_THEMES_NORMAL, true);
        addMenuCard("\u25D2", "Material You Themes",
                AppForgeTheme.isMaterialYouSupported()
                        ? "Wallpaper based, white, grey and black variants using Android 12+ dynamic colors"
                        : "Unavailable: requires Android 12 / API 31 or newer",
                PAGE_THEMES_MATERIAL_YOU,
                AppForgeTheme.isMaterialYouSupported());
    }

    private View makeCurrentThemeCard(AppForgeTheme.ThemeInfo theme) {
        int[] palette = AppForgeTheme.paletteFor(this, theme);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(colorBg);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        TextView title = new TextView(this);
        title.setText("Current theme: " + theme.name);
        title.setTextColor(colorText);
        title.setTextSize(15f);
        card.addView(title);
        TextView desc = new TextView(this);
        desc.setText(theme.description);
        desc.setTextColor(colorSubtle);
        desc.setTextSize(12f);
        desc.setPadding(0, dp(2), 0, dp(6));
        card.addView(desc);
        card.addView(buildPaletteRow(palette));
        return card;
    }

    private void buildThemeList(boolean materialYou) {
        if (materialYou && !AppForgeTheme.isMaterialYouSupported()) {
            TextView warning = new TextView(this);
            warning.setText("Material You themes require Android 12 / API 31 or newer.");
            warning.setTextColor(colorSubtle);
            warning.setTextSize(13f);
            warning.setPadding(dp(16), dp(16), dp(16), dp(16));
            content.addView(warning);
            return;
        }
        int selectedId = AppForgeTheme.selectedThemeId(this);
        List<AppForgeTheme.ThemeInfo> themes = AppForgeTheme.themes(this);
        boolean any = false;
        for (AppForgeTheme.ThemeInfo theme : themes) {
            if (theme.isMaterialYou() != materialYou) continue;
            content.addView(buildThemeRow(theme, theme.id == selectedId));
            content.addView(divider());
            any = true;
        }
        if (!any) {
            TextView empty = new TextView(this);
            empty.setText("No themes available.");
            empty.setTextColor(colorSubtle);
            empty.setPadding(dp(16), dp(16), dp(16), dp(16));
            content.addView(empty);
        }
    }

    private View buildThemeRow(final AppForgeTheme.ThemeInfo theme, boolean selected) {
        int[] palette = AppForgeTheme.paletteFor(this, theme);
        int accent = palette[3];

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(colorBg);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int current = AppForgeTheme.selectedThemeId(AppForgeSettingsActivity.this);
                if (current == theme.id) return;
                if (theme.isMaterialYou() && !AppForgeTheme.isMaterialYouSupported()) {
                    Toast.makeText(
                            AppForgeSettingsActivity.this,
                            "Material You requires Android 12 or newer",
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                AppForgeTheme.selectTheme(AppForgeSettingsActivity.this, theme);
                Toast.makeText(
                        AppForgeSettingsActivity.this,
                        "Theme applied: " + theme.name,
                        Toast.LENGTH_SHORT).show();
                recreate();
            }
        });

        RadioButton radio = new RadioButton(this);
        radio.setChecked(selected);
        radio.setClickable(false);
        radio.setFocusable(false);
        ColorStateList radioColors = new ColorStateList(
                new int[][] {
                        new int[] { android.R.attr.state_checked },
                        new int[0]
                },
                new int[] {
                        accent,
                        AppForgeTheme.blend(colorSubtle, colorSurface, 0.45f)
                });
        radio.setButtonTintList(radioColors);
        LinearLayout.LayoutParams radioParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        radioParams.rightMargin = dp(2);
        row.addView(radio, radioParams);

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView nameView = new TextView(this);
        nameView.setText(theme.name);
        nameView.setTextColor(colorText);
        nameView.setTextSize(15.5f);
        nameRow.addView(nameView);

        if (selected) {
            TextView badge = new TextView(this);
            badge.setText("  CURRENT");
            badge.setTextColor(accent);
            badge.setTextSize(10.5f);
            nameRow.addView(badge);
        }
        labels.addView(nameRow);

        TextView descView = new TextView(this);
        descView.setText(theme.description);
        descView.setTextColor(colorSubtle);
        descView.setTextSize(12f);
        descView.setPadding(0, dp(1), 0, dp(5));
        labels.addView(descView);
        labels.addView(buildPaletteRow(palette));

        row.addView(labels);
        return row;
    }

    /**
     * Compact preview chip showing the theme background with foreground "Aa"
     * text and accent bar, followed by explicit BG / FG / accent hex values.
     */
    private View buildPaletteRow(int[] palette) {
        int bg = palette[0];
        int surface = palette[1];
        int text = palette[2];
        int accent = palette[3];
        LinearLayout paletteRow = new LinearLayout(this);
        paletteRow.setOrientation(LinearLayout.HORIZONTAL);
        paletteRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setColor(bg);
        chipBg.setCornerRadius(dp(6));
        chipBg.setStroke(dp(1), AppForgeTheme.withAlpha(text, 0x66));
        chip.setBackground(chipBg);
        chip.setPadding(dp(7), dp(3), dp(7), dp(3));

        TextView aa = new TextView(this);
        aa.setText("Aa");
        aa.setTextColor(text);
        aa.setTextSize(12.5f);
        chip.addView(aa);

        View accentBar = new View(this);
        accentBar.setBackgroundColor(accent);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(dp(14), dp(4));
        barParams.leftMargin = dp(6);
        chip.addView(accentBar, barParams);
        paletteRow.addView(chip);

        TextView hex = new TextView(this);
        hex.setText(String.format(Locale.US,
                " BG #%06X  FG #%06X", bg & 0xFFFFFF, text & 0xFFFFFF));
        hex.setTextColor(colorSubtle);
        hex.setTextSize(10.5f);
        paletteRow.addView(hex);

        TextView accentHex = new TextView(this);
        accentHex.setText(String.format(Locale.US,
                "\nAccent #%06X  Surface #%06X", accent & 0xFFFFFF, surface & 0xFFFFFF));
        accentHex.setTextColor(colorSubtle);
        accentHex.setTextSize(10.5f);
        paletteRow.addView(accentHex);
        return paletteRow;
    }

    private View divider() {
        View line = new View(this);
        line.setBackgroundColor(AppForgeTheme.withAlpha(colorSubtle, 0x33));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        params.leftMargin = dp(16);
        line.setLayoutParams(params);
        return line;
    }

    private void addMenuCard(String iconText, String titleText, String subtitleText,
                             final int page, boolean enabled) {
        addMenuCard(iconText, titleText, subtitleText, page, enabled,
                "Material You requires Android 12 or newer");
    }

    private void addMenuCard(String iconText, String titleText, String subtitleText,
                             final int page, boolean enabled, final String disabledMessage) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(colorBg);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setClickable(true);
        row.setAlpha(enabled ? 1f : 0.55f);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!enabled) {
                    Toast.makeText(
                            AppForgeSettingsActivity.this,
                            disabledMessage,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                currentPage = page;
                renderPage();
            }
        });

        if (AppForgeSettings.isEnabled(this,
                AppForgeSettings.KEY_GENERAL_SHOW_SETTING_ICONS, true)) {
            TextView icon = new TextView(this);
            icon.setText(iconText);
            icon.setTextColor(colorText);
            icon.setTextSize(24f);
            icon.setGravity(Gravity.CENTER);
            icon.setPadding(0, 0, dp(16), 0);
            if (AppForgeSettings.isEnabled(this,
                    AppForgeSettings.KEY_GENERAL_DISABLE_BOLD_ICONS, false)) {
                icon.setTypeface(Typeface.DEFAULT);
            } else {
                icon.setTypeface(Typeface.DEFAULT_BOLD);
            }
            row.addView(icon, new LinearLayout.LayoutParams(
                    dp(40), ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(colorText);
        title.setTextSize(16f);
        labels.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(subtitleText);
        subtitle.setTextColor(colorSubtle);
        subtitle.setTextSize(12.5f);
        subtitle.setPadding(0, dp(2), 0, 0);
        labels.addView(subtitle);
        row.addView(labels);

        TextView arrow = new TextView(this);
        arrow.setText("\u203A");
        arrow.setTextColor(colorText);
        arrow.setTextSize(24f);
        arrow.setPadding(dp(10), 0, dp(2), 0);
        row.addView(arrow);
        content.addView(row);
        content.addView(divider());
    }

    private void buildEntryPage(Entry[] entries, boolean showVersionChooser) {
        List<Entry> visible = visibleEntries(entries);
        for (final Entry entry : visible) {
            addToggleRow(entry);
        }
        if (showVersionChooser
                && AppForgeSettings.isApplied(AppForgeSettings.KEY_SPOOF_APP_VERSION)) {
            addVersionChooser(content);
        }
    }

    private void addToggleRow(final Entry entry) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(colorBg);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleView = new TextView(this);
        titleView.setText(entry.title);
        titleView.setTextColor(colorText);
        titleView.setTextSize(16f);
        labels.addView(titleView);

        TextView descView = new TextView(this);
        descView.setText(entry.description);
        descView.setTextColor(colorSubtle);
        descView.setTextSize(12f);
        descView.setPadding(0, dp(2), dp(8), 0);
        labels.addView(descView);
        row.addView(labels);

        final Switch toggle = new Switch(this);
        toggle.setChecked(AppForgeSettings.isEnabled(this, entry.key, true));
        if (Build.VERSION.SDK_INT >= 23) {
            int[][] states = new int[][] {
                    new int[] { android.R.attr.state_checked },
                    new int[0]
            };
            ColorStateList thumbColors = new ColorStateList(
                    states,
                    new int[] {
                            colorAccent,
                            AppForgeTheme.blend(colorSubtle, colorSurface, 0.55f)
                    });
            ColorStateList trackColors = new ColorStateList(
                    states,
                    new int[] {
                            AppForgeTheme.blend(colorAccent, colorSurface, 0.55f),
                            AppForgeTheme.blend(colorSubtle, colorSurface, 0.22f)
                    });
            toggle.setThumbTintList(thumbColors);
            toggle.setTrackTintList(trackColors);
        }
        toggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                AppForgeSettings.setEnabled(AppForgeSettingsActivity.this, entry.key, isChecked);
            }
        });
        row.addView(toggle);
        content.addView(row);
        content.addView(divider());
    }

    private void addSectionHeader(String titleText) {
        TextView header = new TextView(this);
        header.setText(titleText);
        header.setTextColor(colorSubtle);
        header.setTextSize(13f);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setPadding(dp(16), dp(18), dp(16), dp(8));
        header.setBackgroundColor(colorBg);
        content.addView(header);
    }

    private void addDialogRow(String iconText, String titleText, String subtitleText,
                              final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(colorBg);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (action != null) action.run();
            }
        });
        if (AppForgeSettings.isEnabled(this,
                AppForgeSettings.KEY_GENERAL_SHOW_SETTING_ICONS, true)) {
            TextView icon = new TextView(this);
            icon.setText(iconText);
            icon.setTextColor(colorText);
            icon.setTextSize(24f);
            icon.setGravity(Gravity.CENTER);
            icon.setPadding(0, 0, dp(16), 0);
            if (AppForgeSettings.isEnabled(this,
                    AppForgeSettings.KEY_GENERAL_DISABLE_BOLD_ICONS, false)) {
                icon.setTypeface(Typeface.DEFAULT);
            } else {
                icon.setTypeface(Typeface.DEFAULT_BOLD);
            }
            row.addView(icon, new LinearLayout.LayoutParams(
                    dp(40), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(colorText);
        title.setTextSize(16f);
        labels.addView(title);
        TextView subtitle = new TextView(this);
        subtitle.setText(subtitleText);
        subtitle.setTextColor(colorSubtle);
        subtitle.setTextSize(12.5f);
        subtitle.setPadding(0, dp(2), 0, 0);
        labels.addView(subtitle);
        row.addView(labels);
        TextView arrow = new TextView(this);
        arrow.setText("\u203A");
        arrow.setTextColor(colorText);
        arrow.setTextSize(24f);
        arrow.setPadding(dp(10), 0, dp(2), 0);
        row.addView(arrow);
        content.addView(row);
        content.addView(divider());
    }

    private void addActionRow(String titleText, String descriptionText,
                              final Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(colorBg);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setClickable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (action != null) action.run();
            }
        });
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(colorText);
        title.setTextSize(16f);
        labels.addView(title);
        if (descriptionText != null && !descriptionText.isEmpty()) {
            TextView desc = new TextView(this);
            desc.setText(descriptionText);
            desc.setTextColor(colorSubtle);
            desc.setTextSize(12f);
            desc.setPadding(0, dp(2), 0, 0);
            labels.addView(desc);
        }
        row.addView(labels);
        TextView arrow = new TextView(this);
        arrow.setText("\u203A");
        arrow.setTextColor(colorText);
        arrow.setTextSize(24f);
        arrow.setPadding(dp(10), 0, dp(2), 0);
        row.addView(arrow);
        content.addView(row);
        content.addView(divider());
    }

    private void addInfoRow(String titleText, String descriptionText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundColor(colorBg);
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(colorText);
        title.setTextSize(15f);
        row.addView(title);
        TextView desc = new TextView(this);
        desc.setText(descriptionText);
        desc.setTextColor(colorSubtle);
        desc.setTextSize(12.5f);
        desc.setPadding(0, dp(3), 0, 0);
        row.addView(desc);
        content.addView(row);
        content.addView(divider());
    }

    private void buildShortsPage() {
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_SHORTS_PLAYER_TYPE)) {
            addMenuCard("\u25B7", "Shorts player",
                    "Hide or show Shorts player components",
                    PAGE_SHORTS_PLAYER, true);
        }
        for (final Entry entry : visibleEntries(shortsEntries())) {
            addToggleRow(entry);
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_SHORTS_PLAYER_TYPE)) {
            addMenuCard("\u25B6", "Open Shorts with",
                    shortsPlayerTypeLabel(AppForgeSettings.getString(
                            AppForgeSettings.KEY_SHORTS_PLAYER_TYPE,
                            AppForgeSettings.SHORTS_PLAYER_TYPE_SHORTS)),
                    PAGE_SHORTS_OPEN_WITH, true);
        }
    }

    private void buildOpenShortsWithPage() {
        final String[] values = new String[] {
                AppForgeSettings.SHORTS_PLAYER_TYPE_SHORTS,
                AppForgeSettings.SHORTS_PLAYER_TYPE_REGULAR,
                AppForgeSettings.SHORTS_PLAYER_TYPE_REGULAR_FULLSCREEN
        };
        final String[] labels = new String[] {
                "Shorts player",
                "Regular player",
                "Regular player fullscreen"
        };
        final String[] descriptions = new String[] {
                "Open Shorts in YouTube's Shorts player.",
                "Open Shorts in the normal watch player.",
                "Open Shorts in the normal player and start fullscreen."
        };
        String selected = AppForgeSettings.getString(
                AppForgeSettings.KEY_SHORTS_PLAYER_TYPE,
                AppForgeSettings.SHORTS_PLAYER_TYPE_SHORTS);
        for (int index = 0; index < values.length; index++) {
            final String value = values[index];
            final boolean isSelected = value.equals(selected);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(colorBg);
            row.setPadding(dp(16), dp(12), dp(16), dp(12));
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    AppForgeSettings.setString(
                            AppForgeSettingsActivity.this,
                            AppForgeSettings.KEY_SHORTS_PLAYER_TYPE,
                            value);
                    renderPage();
                }
            });

            RadioButton radio = new RadioButton(this);
            radio.setChecked(isSelected);
            radio.setClickable(false);
            radio.setFocusable(false);
            if (Build.VERSION.SDK_INT >= 23) {
                radio.setButtonTintList(new ColorStateList(
                        new int[][] {
                                new int[] { android.R.attr.state_checked },
                                new int[0]
                        },
                        new int[] {
                                colorAccent,
                                AppForgeTheme.blend(colorSubtle, colorSurface, 0.45f)
                        }));
            }
            LinearLayout.LayoutParams radioParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            radioParams.rightMargin = dp(2);
            row.addView(radio, radioParams);

            LinearLayout labelsBox = new LinearLayout(this);
            labelsBox.setOrientation(LinearLayout.VERTICAL);
            labelsBox.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView titleView = new TextView(this);
            titleView.setText(labels[index]);
            titleView.setTextColor(colorText);
            titleView.setTextSize(16f);
            labelsBox.addView(titleView);
            TextView descView = new TextView(this);
            descView.setText(descriptions[index]);
            descView.setTextColor(colorSubtle);
            descView.setTextSize(12f);
            descView.setPadding(0, dp(2), 0, 0);
            labelsBox.addView(descView);
            row.addView(labelsBox);
            content.addView(row);
            content.addView(divider());
        }
    }

    private static String shortsPlayerTypeLabel(String value) {
        if (AppForgeSettings.SHORTS_PLAYER_TYPE_REGULAR.equals(value)) {
            return "Regular player";
        }
        if (AppForgeSettings.SHORTS_PLAYER_TYPE_REGULAR_FULLSCREEN.equals(value)) {
            return "Regular player fullscreen";
        }
        return "Shorts player";
    }

    private void addVersionChooser(LinearLayout parent) {
        TextView label = new TextView(this);
        label.setText("Spoofed version");
        label.setTextColor(colorSubtle);
        label.setTextSize(13f);
        label.setPadding(dp(16), dp(14), dp(16), dp(6));
        parent.addView(label);

        final String[] versions = {"19.01.34", "19.26.42", "19.33.37", "20.40.45"};
        String current = AppForgeSettings.getString(
                AppForgeSettings.KEY_SPOOF_APP_VERSION_TARGET, "20.40.45");

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(colorBg);
        box.setPadding(dp(8), 0, dp(8), dp(4));

        final RadioGroup group = new RadioGroup(this);
        for (String version : versions) {
            RadioButton radio = new RadioButton(this);
            radio.setId(View.generateViewId());
            radio.setText(version);
            radio.setTextColor(colorText);
            radio.setTextSize(15f);
            radio.setTag(version);
            if (Build.VERSION.SDK_INT >= 23) {
                radio.setButtonTintList(new ColorStateList(
                        new int[][] {
                                new int[] { android.R.attr.state_checked },
                                new int[0]
                        },
                        new int[] {
                                colorAccent,
                                AppForgeTheme.blend(colorSubtle, colorSurface, 0.45f)
                        }));
            }
            if (version.equals(current)) radio.setChecked(true);
            group.addView(radio);
        }
        final String initial = current;
        group.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup radioGroup, int checkedId) {
                View checked = radioGroup.findViewById(checkedId);
                if (checked != null && checked.getTag() instanceof String) {
                    String selected = (String) checked.getTag();
                    if (!selected.equals(initial)) {
                        AppForgeSettings.setString(
                                AppForgeSettingsActivity.this,
                                AppForgeSettings.KEY_SPOOF_APP_VERSION_TARGET,
                                selected);
                    }
                }
            }
        });
        box.addView(group);
        parent.addView(box, marginParams(6));
    }

    private List<Entry> visibleEntries(Entry[] entries) {
        List<Entry> visible = new ArrayList<Entry>();
        for (Entry entry : entries) {
            if (AppForgeSettings.isApplied(entry.key)) visible.add(entry);
        }
        return visible;
    }

    private Entry[] adsEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_HIDE_ADS_VIDEO,
                        "In-stream video ads",
                        "Block ads played before or during a video."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_CREATOR_STORE_SHELF,
                        "Hide creator store shelf",
                        "Hide the creator store shelf shown below the video player."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_END_SCREEN_STORE_BANNER,
                        "Hide end screen store banner",
                        "Hide shopping/store banners shown in video end screens."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_OVERLAY,
                        "Hide fullscreen ads",
                        "Close interstitial/fullscreen ad dialogs and hide legacy ad containers."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_FEED,
                        "Hide general ads",
                        "Hide promoted cards, carousels and ad components in feeds and search."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_MERCHANDISE_BANNERS,
                        "Hide merchandise banners",
                        "Hide merchandise and shopping carousel banners."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_PROMOTION,
                        "Hide paid promotion label",
                        "Hide paid promotion and sponsored disclosure labels."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_PLAYER_POPUP_ADS,
                        "Hide player popup ads",
                        "Block popup ad panels opened over the video player."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_SELF_SPONSOR_CARDS,
                        "Hide self sponsored cards",
                        "Hide self-promotion call-to-action shelf cards."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_SHOPPING_LINKS,
                        "Hide shopping links",
                        "Hide shopping links from the video description."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_VIEW_PRODUCTS_BANNER,
                        "Hide view products banner",
                        "Hide the View Products banner and product overlay in the player."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_YOUTUBE_PREMIUM_PROMOTIONS,
                        "Hide YouTube Premium promotions",
                        "Hide YouTube Premium promo statements, banners and offer cards."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_SHORTS,
                        "Shorts ads",
                        "Disable ads served between Shorts.")
        };
    }

    private void addGeneralToggle(String key, String title, String description) {
        if (AppForgeSettings.isApplied(key)) {
            addToggleRow(new Entry(key, title, description));
        }
    }

    private void buildGeneralPage() {
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_GENERAL_ENABLE_CUSTOM_FILTER)) {
            addMenuCard("\u2261", "Custom filter",
                    "Hide components using custom filters",
                    PAGE_GENERAL_CUSTOM_FILTER, true);
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_GENERAL_NAV_HIDE_HOME)) {
            addMenuCard("\u25A3", "Navigation buttons",
                    "Hide or change navigation bar buttons",
                    PAGE_GENERAL_NAV_BUTTONS, true);
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_GENERAL_TOOLBAR_HIDE_CREATE)) {
            addMenuCard("\u2630", "Toolbar",
                    "Hide or change toolbar components",
                    PAGE_GENERAL_TOOLBAR, true);
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_GENERAL_START_PAGE)) {
            addMenuCard("\u25B6", "Change start page",
                    startPageLabel(AppForgeSettings.getString(
                            AppForgeSettings.KEY_GENERAL_START_PAGE,
                            AppForgeSettings.START_PAGE_DEFAULT)),
                    PAGE_GENERAL_START_PAGE, true);
        }
        addGeneralToggle(AppForgeSettings.KEY_GENERAL_ALWAYS_CHANGE_START_PAGE,
                "Always change start page",
                "Start page is changed only on app startup.");
        addGeneralToggle(AppForgeSettings.KEY_GENERAL_DISABLE_TRANSLUCENT_STATUS_BAR,
                "Disable translucent status bar",
                "Status bar is opaque instead of translucent.");
        addGeneralToggle(AppForgeSettings.KEY_GENERAL_ENABLE_GRADIENT_LOADING_SCREEN,
                "Enable gradient loading screen",
                "Loading screen has a gradient background.");
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_GENERAL_HEADER_LOGO)) {
            addMenuCard("\u25D0", "Header logo",
                    headerLogoLabel(AppForgeSettings.getString(
                            AppForgeSettings.KEY_GENERAL_HEADER_LOGO,
                            AppForgeSettings.HEADER_LOGO_DEFAULT)),
                    PAGE_GENERAL_HEADER_LOGO, true);
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_GENERAL_LAYOUT_FORM_FACTOR)) {
            addMenuCard("\u25A3", "Layout form factor",
                    layoutFormFactorLabel(AppForgeSettings.getString(
                            AppForgeSettings.KEY_GENERAL_LAYOUT_FORM_FACTOR,
                            AppForgeSettings.FORM_FACTOR_DEFAULT)),
                    PAGE_GENERAL_LAYOUT_FORM_FACTOR, true);
        }
        addGeneralToggle(AppForgeSettings.KEY_GENERAL_REMOVE_VIEWER_DISCRETION_DIALOG,
                "Remove viewer discretion dialog",
                "Accept the age-restriction viewer discretion dialog automatically.");
        addGeneralToggle(AppForgeSettings.KEY_GENERAL_RESTORE_OLD_SETTINGS_MENUS,
                "Restore old settings menus",
                "Restore classic YouTube settings menus where supported.");
        addGeneralToggle(AppForgeSettings.KEY_GENERAL_SHOW_SETTING_ICONS,
                "Show AppForge setting icons",
                "Setting icons are shown next to menu rows.");
        addGeneralToggle(AppForgeSettings.KEY_GENERAL_DISABLE_BOLD_ICONS,
                "Disable bold icons",
                "Setting icons use regular weight.");
        addGeneralToggle(AppForgeSettings.KEY_GENERAL_SHOW_SETTINGS_SEARCH_HISTORY,
                "Show settings search history",
                "Settings search history is shown.");
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_GENERAL_SPLASH_SCREEN_STYLE)) {
            addMenuCard("\u25D1", "Splash screen style",
                    splashStyleLabel(AppForgeSettings.getString(
                            AppForgeSettings.KEY_GENERAL_SPLASH_SCREEN_STYLE,
                            AppForgeSettings.SPLASH_STYLE_COLOR)),
                    PAGE_GENERAL_SPLASH_STYLE, true);
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_SPOOF_APP_VERSION)) {
            addToggleRow(new Entry(AppForgeSettings.KEY_SPOOF_APP_VERSION,
                    "Spoof app version",
                    "Report an older client version in the player request."));
            boolean spoofEnabled = AppForgeSettings.isEnabled(
                    this, AppForgeSettings.KEY_SPOOF_APP_VERSION, true);
            addMenuCard("\u25B6", "Spoof app version target",
                    spoofTargetLabel(AppForgeSettings.getString(
                            AppForgeSettings.KEY_SPOOF_APP_VERSION_TARGET, "20.40.45")),
                    PAGE_GENERAL_SPOOF_TARGET, spoofEnabled,
                    "Enable Spoof app version first");
        }
    }

    private void buildGeneralCustomFilterPage() {
        addGeneralToggle(AppForgeSettings.KEY_GENERAL_ENABLE_CUSTOM_FILTER,
                "Enable custom filter",
                "Custom filter is disabled.");
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_GENERAL_CUSTOM_FILTER)) {
            addMultilineTextInputRow(AppForgeSettings.KEY_GENERAL_CUSTOM_FILTER,
                    "Custom filter",
                    "List of component path builder strings to filter, separated by new lines");
        }
    }

    private void buildGeneralStartPage() {
        buildChoicePage(
                AppForgeSettings.KEY_GENERAL_START_PAGE,
                AppForgeSettings.START_PAGE_DEFAULT,
                new String[] {
                        AppForgeSettings.START_PAGE_DEFAULT,
                        AppForgeSettings.START_PAGE_ALL_SUBSCRIPTIONS,
                        AppForgeSettings.START_PAGE_BROWSE_CHANNELS,
                        AppForgeSettings.START_PAGE_COURSES_LEARNING,
                        AppForgeSettings.START_PAGE_EXPLORE,
                        AppForgeSettings.START_PAGE_FASHION_BEAUTY,
                        AppForgeSettings.START_PAGE_GAMING,
                        AppForgeSettings.START_PAGE_HISTORY,
                        AppForgeSettings.START_PAGE_LIBRARY,
                        AppForgeSettings.START_PAGE_LIKED_VIDEOS,
                        AppForgeSettings.START_PAGE_LIVE,
                        AppForgeSettings.START_PAGE_MOVIES,
                        AppForgeSettings.START_PAGE_NEWS,
                        AppForgeSettings.START_PAGE_NOTIFICATIONS,
                        AppForgeSettings.START_PAGE_PLAYLISTS,
                        AppForgeSettings.START_PAGE_SEARCH,
                        AppForgeSettings.START_PAGE_SHOPPING,
                        AppForgeSettings.START_PAGE_SHORTS,
                        AppForgeSettings.START_PAGE_SPORTS,
                        AppForgeSettings.START_PAGE_SUBSCRIPTIONS,
                        AppForgeSettings.START_PAGE_TRENDING,
                        AppForgeSettings.START_PAGE_VIRTUAL_REALITY,
                        AppForgeSettings.START_PAGE_WATCH_LATER,
                        AppForgeSettings.START_PAGE_YOUR_CLIPS
                },
                new String[] {
                        "Default", "All subscriptions", "Browse channels", "Courses / Learning",
                        "Explore", "Fashion & Beauty", "Gaming", "History", "Library",
                        "Liked videos", "Live", "Movies", "News", "Notifications", "Playlists",
                        "Search", "Shopping", "Shorts", "Sports", "Subscriptions", "Trending",
                        "Virtual Reality", "Watch later", "Your clips"
                },
                new String[] {
                        "Use YouTube's stock start page.",
                        "Open the all subscriptions feed on startup.",
                        "Open the channels list on startup.",
                        "Open Courses / Learning on startup.",
                        "Open Explore on startup.",
                        "Open Fashion & Beauty on startup.",
                        "Open Gaming on startup.",
                        "Open watch history on startup.",
                        "Open Library on startup.",
                        "Open Liked videos on startup.",
                        "Open Live on startup.",
                        "Open Movies on startup.",
                        "Open News on startup.",
                        "Open Notifications on startup.",
                        "Open Playlists on startup.",
                        "Open Search on startup.",
                        "Open Shopping on startup.",
                        "Open Shorts on startup.",
                        "Open Sports on startup.",
                        "Open Subscriptions on startup.",
                        "Open Trending on startup.",
                        "Open Virtual Reality on startup.",
                        "Open Watch later on startup.",
                        "Open Your clips on startup."
                });
    }

    private void buildGeneralHeaderLogoPage() {
        buildChoicePage(
                AppForgeSettings.KEY_GENERAL_HEADER_LOGO,
                AppForgeSettings.HEADER_LOGO_DEFAULT,
                new String[] {
                        AppForgeSettings.HEADER_LOGO_DEFAULT,
                        AppForgeSettings.HEADER_LOGO_REGULAR,
                        AppForgeSettings.HEADER_LOGO_PREMIUM,
                        AppForgeSettings.HEADER_LOGO_APPFORGE,
                        AppForgeSettings.HEADER_LOGO_APPFORGE_MINIMAL
                },
                new String[] {
                        "Default", "Regular", "Premium", "AppForge", "AppForge minimal"
                },
                new String[] {
                        "Use YouTube's stock header logo.",
                        "Use the regular YouTube wordmark.",
                        "Use the YouTube Premium wordmark.",
                        "Show an AppForge text logo in the header.",
                        "Show a compact AppForge logo in the header."
                });
    }

    private void buildGeneralLayoutFormFactorPage() {
        buildChoicePage(
                AppForgeSettings.KEY_GENERAL_LAYOUT_FORM_FACTOR,
                AppForgeSettings.FORM_FACTOR_DEFAULT,
                new String[] {
                        AppForgeSettings.FORM_FACTOR_DEFAULT,
                        AppForgeSettings.FORM_FACTOR_PHONE,
                        AppForgeSettings.FORM_FACTOR_TABLET,
                        AppForgeSettings.FORM_FACTOR_AUTOMOTIVE
                },
                new String[] { "Default", "Phone", "Tablet", "Automotive" },
                new String[] {
                        "Use the device's stock layout form factor.",
                        "Use the phone layout.",
                        "Use the tablet layout.",
                        "Use the automotive layout."
                });
    }

    private void buildGeneralSplashStylePage() {
        buildChoicePage(
                AppForgeSettings.KEY_GENERAL_SPLASH_SCREEN_STYLE,
                AppForgeSettings.SPLASH_STYLE_COLOR,
                new String[] {
                        AppForgeSettings.SPLASH_STYLE_DISABLED,
                        AppForgeSettings.SPLASH_STYLE_COLOR,
                        AppForgeSettings.SPLASH_STYLE_BLACK_AND_WHITE
                },
                new String[] { "Disabled", "Color", "Black and white" },
                new String[] {
                        "Disable the loading animation.",
                        "Use a theme colour loading background.",
                        "Use a black and white loading background."
                });
    }

    private void buildGeneralSpoofTargetPage() {
        addVersionChooser(content);
    }

    private void buildChoicePage(final String key, final String defaultValue,
                                 final String[] values, final String[] labels,
                                 final String[] descriptions) {
        String selected = AppForgeSettings.getString(key, defaultValue);
        for (int index = 0; index < values.length; index++) {
            final String value = values[index];
            final boolean isSelected = value.equals(selected);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(colorBg);
            row.setPadding(dp(16), dp(12), dp(16), dp(12));
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    AppForgeSettings.setString(
                            AppForgeSettingsActivity.this, key, value);
                    renderPage();
                }
            });
            RadioButton radio = new RadioButton(this);
            radio.setChecked(isSelected);
            radio.setClickable(false);
            radio.setFocusable(false);
            if (Build.VERSION.SDK_INT >= 23) {
                radio.setButtonTintList(new ColorStateList(
                        new int[][] {
                                new int[] { android.R.attr.state_checked },
                                new int[0]
                        },
                        new int[] {
                                colorAccent,
                                AppForgeTheme.blend(colorSubtle, colorSurface, 0.45f)
                        }));
            }
            LinearLayout.LayoutParams radioParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            radioParams.rightMargin = dp(2);
            row.addView(radio, radioParams);
            LinearLayout labelsBox = new LinearLayout(this);
            labelsBox.setOrientation(LinearLayout.VERTICAL);
            labelsBox.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView titleView = new TextView(this);
            titleView.setText(labels[index]);
            titleView.setTextColor(colorText);
            titleView.setTextSize(16f);
            labelsBox.addView(titleView);
            TextView descView = new TextView(this);
            descView.setText(descriptions[index]);
            descView.setTextColor(colorSubtle);
            descView.setTextSize(12f);
            descView.setPadding(0, dp(2), 0, 0);
            labelsBox.addView(descView);
            row.addView(labelsBox);
            content.addView(row);
            content.addView(divider());
        }
    }

    private static String startPageLabel(String value) {
        if (AppForgeSettings.START_PAGE_ALL_SUBSCRIPTIONS.equals(value)) return "All subscriptions";
        if (AppForgeSettings.START_PAGE_BROWSE_CHANNELS.equals(value)) return "Browse channels";
        if (AppForgeSettings.START_PAGE_COURSES_LEARNING.equals(value)) return "Courses / Learning";
        if (AppForgeSettings.START_PAGE_EXPLORE.equals(value)) return "Explore";
        if (AppForgeSettings.START_PAGE_FASHION_BEAUTY.equals(value)) return "Fashion & Beauty";
        if (AppForgeSettings.START_PAGE_GAMING.equals(value)) return "Gaming";
        if (AppForgeSettings.START_PAGE_HISTORY.equals(value)) return "History";
        if (AppForgeSettings.START_PAGE_LIBRARY.equals(value)) return "Library";
        if (AppForgeSettings.START_PAGE_LIKED_VIDEOS.equals(value)) return "Liked videos";
        if (AppForgeSettings.START_PAGE_LIVE.equals(value)) return "Live";
        if (AppForgeSettings.START_PAGE_MOVIES.equals(value)) return "Movies";
        if (AppForgeSettings.START_PAGE_NEWS.equals(value)) return "News";
        if (AppForgeSettings.START_PAGE_NOTIFICATIONS.equals(value)) return "Notifications";
        if (AppForgeSettings.START_PAGE_PLAYLISTS.equals(value)) return "Playlists";
        if (AppForgeSettings.START_PAGE_SEARCH.equals(value)) return "Search";
        if (AppForgeSettings.START_PAGE_SHOPPING.equals(value)) return "Shopping";
        if (AppForgeSettings.START_PAGE_SHORTS.equals(value)) return "Shorts";
        if (AppForgeSettings.START_PAGE_SPORTS.equals(value)) return "Sports";
        if (AppForgeSettings.START_PAGE_SUBSCRIPTIONS.equals(value)) return "Subscriptions";
        if (AppForgeSettings.START_PAGE_TRENDING.equals(value)) return "Trending";
        if (AppForgeSettings.START_PAGE_VIRTUAL_REALITY.equals(value)) return "Virtual Reality";
        if (AppForgeSettings.START_PAGE_WATCH_LATER.equals(value)) return "Watch later";
        if (AppForgeSettings.START_PAGE_YOUR_CLIPS.equals(value)) return "Your clips";
        return "Default";
    }

    private static String headerLogoLabel(String value) {
        if (AppForgeSettings.HEADER_LOGO_REGULAR.equals(value)) return "Regular";
        if (AppForgeSettings.HEADER_LOGO_PREMIUM.equals(value)) return "Premium";
        if (AppForgeSettings.HEADER_LOGO_APPFORGE.equals(value)) return "AppForge";
        if (AppForgeSettings.HEADER_LOGO_APPFORGE_MINIMAL.equals(value)) return "AppForge minimal";
        return "Default";
    }

    private static String layoutFormFactorLabel(String value) {
        if (AppForgeSettings.FORM_FACTOR_PHONE.equals(value)) return "Phone";
        if (AppForgeSettings.FORM_FACTOR_TABLET.equals(value)) return "Tablet";
        if (AppForgeSettings.FORM_FACTOR_AUTOMOTIVE.equals(value)) return "Automotive";
        return "Default";
    }

    private static String splashStyleLabel(String value) {
        if (AppForgeSettings.SPLASH_STYLE_DISABLED.equals(value)) return "Disabled";
        if (AppForgeSettings.SPLASH_STYLE_BLACK_AND_WHITE.equals(value)) return "Black and white";
        return "Color";
    }

    private static String spoofTargetLabel(String value) {
        if (value == null || value.trim().isEmpty()) return "20.40.45";
        if ("20.40.45".equals(value.trim())) return "20.40.45 - Recommended";
        return value.trim();
    }

    private Entry[] generalEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_GENERAL_ALWAYS_CHANGE_START_PAGE,
                        "Always change start page",
                        "Start page is changed only on app startup."),
                new Entry(AppForgeSettings.KEY_GENERAL_DISABLE_TRANSLUCENT_STATUS_BAR,
                        "Disable translucent status bar",
                        "Status bar is opaque instead of translucent."),
                new Entry(AppForgeSettings.KEY_GENERAL_ENABLE_GRADIENT_LOADING_SCREEN,
                        "Enable gradient loading screen",
                        "Loading screen has a gradient background."),
                new Entry(AppForgeSettings.KEY_GENERAL_REMOVE_VIEWER_DISCRETION_DIALOG,
                        "Remove viewer discretion dialog",
                        "Accept the age-restriction viewer discretion dialog automatically."),
                new Entry(AppForgeSettings.KEY_GENERAL_RESTORE_OLD_SETTINGS_MENUS,
                        "Restore old settings menus",
                        "Restore classic YouTube settings menus where supported."),
                new Entry(AppForgeSettings.KEY_GENERAL_SHOW_SETTING_ICONS,
                        "Show AppForge setting icons",
                        "Setting icons are shown next to menu rows."),
                new Entry(AppForgeSettings.KEY_GENERAL_DISABLE_BOLD_ICONS,
                        "Disable bold icons",
                        "Setting icons use regular weight."),
                new Entry(AppForgeSettings.KEY_GENERAL_SHOW_SETTINGS_SEARCH_HISTORY,
                        "Show settings search history",
                        "Settings search history is shown.")
        };
    }

    private Entry[] generalNavEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_GENERAL_NAV_HIDE_HOME,
                        "Hide Home",
                        "Home button is shown or hidden."),
                new Entry(AppForgeSettings.KEY_GENERAL_NAV_HIDE_SHORTS,
                        "Hide Shorts",
                        "Shorts button is shown or hidden."),
                new Entry(AppForgeSettings.KEY_GENERAL_NAV_HIDE_CREATE,
                        "Hide Create",
                        "Create button is shown or hidden."),
                new Entry(AppForgeSettings.KEY_GENERAL_NAV_HIDE_SUBSCRIPTIONS,
                        "Hide Subscriptions",
                        "Subscriptions button is shown or hidden."),
                new Entry(AppForgeSettings.KEY_GENERAL_NAV_HIDE_NOTIFICATIONS,
                        "Hide Notifications",
                        "Notifications button is shown or hidden."),
                new Entry(AppForgeSettings.KEY_GENERAL_NAV_SWITCH_CREATE_NOTIFICATIONS,
                        "Switch Create with Notifications",
                        "Switch the Create button with the Notifications button."),
                new Entry(AppForgeSettings.KEY_GENERAL_NAV_HIDE_LABELS,
                        "Hide navigation button labels",
                        "Navigation button labels are shown or hidden."),
                new Entry(AppForgeSettings.KEY_GENERAL_NAV_NARROW_BUTTONS,
                        "Enable narrow navigation buttons",
                        "Use narrower spacing for navigation buttons.")
        };
    }

    private Entry[] generalToolbarEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_GENERAL_TOOLBAR_HIDE_CREATE,
                        "Hide Create button",
                        "Create button is shown or hidden."),
                new Entry(AppForgeSettings.KEY_GENERAL_TOOLBAR_HIDE_NOTIFICATIONS,
                        "Hide Notifications button",
                        "Notifications button is shown or hidden."),
                new Entry(AppForgeSettings.KEY_GENERAL_TOOLBAR_HIDE_SEARCH,
                        "Hide Search button",
                        "Search button is shown or hidden.")
        };
    }

    private void addVideoToggle(String key, String title, String description) {
        if (AppForgeSettings.isApplied(key)) {
            addToggleRow(new Entry(key, title, description));
        }
    }

    private void buildVideoPage() {
        addVideoQualityCard(AppForgeSettings.KEY_VIDEO_DEFAULT_QUALITY_MOBILE,
                "Default video quality on mobile network",
                PAGE_VIDEO_QUALITY_MOBILE);
        addVideoQualityCard(AppForgeSettings.KEY_VIDEO_DEFAULT_QUALITY_WIFI,
                "Default video quality on Wi-Fi network",
                PAGE_VIDEO_QUALITY_WIFI);
        addVideoToggle(AppForgeSettings.KEY_VIDEO_REMEMBER_QUALITY_CHANGES,
                "Remember video quality changes",
                "Quality changes only apply to the current video.");
        addVideoQualityCard(AppForgeSettings.KEY_VIDEO_DEFAULT_SHORTS_QUALITY_MOBILE,
                "Default Shorts quality on mobile network",
                PAGE_VIDEO_SHORTS_QUALITY_MOBILE);
        addVideoQualityCard(AppForgeSettings.KEY_VIDEO_DEFAULT_SHORTS_QUALITY_WIFI,
                "Default Shorts quality on Wi-Fi network",
                PAGE_VIDEO_SHORTS_QUALITY_WIFI);
        addVideoToggle(AppForgeSettings.KEY_VIDEO_REMEMBER_SHORTS_QUALITY_CHANGES,
                "Remember Shorts quality changes",
                "Quality changes only apply to the current Short.");
        addVideoToggle(AppForgeSettings.KEY_VIDEO_SHOW_TOAST_QUALITY_CHANGES,
                "Show toast on video quality changes",
                "A toast is shown when the default video quality is changed.");
        addVideoToggle(AppForgeSettings.KEY_VIDEO_SHOW_ADVANCED_QUALITY_MENU,
                "Show advanced video quality menu",
                "Advanced video quality menu is shown.");
        addVideoToggle(AppForgeSettings.KEY_VIDEO_HIDE_PREMIUM_QUALITY_OPTIONS,
                "Hide Premium quality options",
                "Premium quality options are hidden.");
        addVideoToggle(AppForgeSettings.KEY_VIDEO_DISABLE_HDR,
                "Disable HDR video",
                "HDR video is disabled.");
        addVideoToggle(AppForgeSettings.KEY_VIDEO_FORCE_AVC,
                "Force AVC (H.264)",
                "Force the AVC (H.264) video codec when available.");
        addVideoToggle(AppForgeSettings.KEY_VIDEO_FORCE_ORIGINAL_AUDIO_LANGUAGE,
                "Force original audio language",
                "Prefer the original audio track language.");
        addVideoToggle(AppForgeSettings.KEY_VIDEO_CUSTOM_PLAYBACK_SPEED_MENU,
                "Custom playback speed menu",
                "Use custom playback speeds in the speed dialog.");
        addVideoToggle(AppForgeSettings.KEY_VIDEO_RESTORE_OLD_SPEED_MENU,
                "Restore old playback speed menu",
                "Use the classic playback speed menu.");
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_VIDEO_CUSTOM_PLAYBACK_SPEEDS)) {
            addTextInputRow(AppForgeSettings.KEY_VIDEO_CUSTOM_PLAYBACK_SPEEDS,
                    "Custom playback speeds",
                    "Add or change the custom playback speeds (comma separated)",
                    "0.25,0.5,0.75,1.0,1.25,1.5,1.75,2.0,2.5,3.0,4.0,5.0,6.0,7.0,8.0");
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_VIDEO_CUSTOM_TAP_AND_HOLD_SPEED)) {
            addTextInputRow(AppForgeSettings.KEY_VIDEO_CUSTOM_TAP_AND_HOLD_SPEED,
                    "Custom tap and hold speed",
                    "Playback speed between 0-8 used while tapping and holding",
                    "2.0");
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_VIDEO_DEFAULT_PLAYBACK_SPEED)) {
            addMenuCard("\u25B6", "Default playback speed",
                    videoSpeedLabel(AppForgeSettings.getString(
                            AppForgeSettings.KEY_VIDEO_DEFAULT_PLAYBACK_SPEED,
                            AppForgeSettings.PLAYBACK_SPEED_AUTO)),
                    PAGE_VIDEO_DEFAULT_SPEED, true);
        }
        addVideoToggle(AppForgeSettings.KEY_VIDEO_REMEMBER_PLAYBACK_SPEED_CHANGES,
                "Remember playback speed changes",
                "Playback speed changes apply to future videos.");
        addVideoToggle(AppForgeSettings.KEY_VIDEO_SHOW_TOAST_PLAYBACK_SPEED_CHANGES,
                "Show toast on playback speed changes",
                "A toast is shown when the default playback speed is changed.");
    }

    private void addVideoQualityCard(String key, String title, int page) {
        if (!AppForgeSettings.isApplied(key)) return;
        addMenuCard("\u25A3", title,
                videoQualityLabel(AppForgeSettings.getString(
                        key, AppForgeSettings.QUALITY_AUTO)),
                page, true);
    }

    private void buildVideoQualityPage(String key) {
        buildChoicePage(
                key,
                AppForgeSettings.QUALITY_AUTO,
                new String[] {
                        AppForgeSettings.QUALITY_AUTO,
                        "2160p", "1440p", "1080p", "720p", "480p", "360p", "240p", "144p"
                },
                new String[] {
                        "Auto", "2160p", "1440p", "1080p", "720p", "480p", "360p", "240p", "144p"
                },
                new String[] {
                        "Let YouTube choose the quality automatically.",
                        "Prefer 2160p when available.",
                        "Prefer 1440p when available.",
                        "Prefer 1080p when available.",
                        "Prefer 720p when available.",
                        "Prefer 480p when available.",
                        "Prefer 360p when available.",
                        "Prefer 240p when available.",
                        "Prefer 144p when available."
                });
    }

    private void buildVideoDefaultSpeedPage() {
        java.util.List<Float> speeds = AppForgeVideo.parseSpeedList(
                AppForgeSettings.getString(AppForgeSettings.KEY_VIDEO_CUSTOM_PLAYBACK_SPEEDS, ""));
        if (speeds.isEmpty()) {
            speeds = java.util.Arrays.asList(
                    0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f);
        }
        String[] values = new String[speeds.size() + 1];
        String[] labels = new String[speeds.size() + 1];
        String[] descriptions = new String[speeds.size() + 1];
        values[0] = AppForgeSettings.PLAYBACK_SPEED_AUTO;
        labels[0] = "Auto";
        descriptions[0] = "Use YouTube's default playback speed.";
        for (int i = 0; i < speeds.size(); i++) {
            float speed = speeds.get(i).floatValue();
            values[i + 1] = AppForgeVideo.formatSpeedLabel(speed);
            labels[i + 1] = AppForgeVideo.formatSpeedLabel(speed);
            descriptions[i + 1] = "Use " + AppForgeVideo.formatSpeedLabel(speed)
                    + " by default for new videos.";
        }
        buildChoicePage(
                AppForgeSettings.KEY_VIDEO_DEFAULT_PLAYBACK_SPEED,
                AppForgeSettings.PLAYBACK_SPEED_AUTO,
                values, labels, descriptions);
    }

    private static String videoQualityLabel(String value) {
        if (value == null || value.isEmpty()
                || AppForgeSettings.QUALITY_AUTO.equalsIgnoreCase(value)) {
            return "Auto";
        }
        return value;
    }

    private static String videoSpeedLabel(String value) {
        if (value == null || value.isEmpty()
                || AppForgeSettings.PLAYBACK_SPEED_AUTO.equalsIgnoreCase(value)) {
            return "Auto";
        }
        return value.endsWith("x") ? value : value + "x";
    }

    // ------------------------------------------------------------------
    // Miscellaneous (ported from ReVanced Extended's Miscellaneous page)
    // ------------------------------------------------------------------

    private void buildMiscPage() {
        addMenuCard("\u2699", "Debugging",
                "Enable or disable debugging options",
                PAGE_MISC_DEBUGGING, true);
        addMenuCard("\u2699", "GmsCore",
                "Settings related to GmsCore",
                PAGE_MISC_GMSCORE, true);
        addMenuCard("\u25B6", "Spoof video streams",
                "Spoof the client video streams to prevent playback issues",
                PAGE_MISC_SPOOF_STREAMS, true);
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_BYPASS_IMAGE_REGION,
                "Bypass image region restrictions",
                "Use yt4.ggpht.com image host where supported."));
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_BYPASS_URL_REDIRECTS,
                "Bypass URL redirects",
                "URL redirects are bypassed."));
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_DISABLE_SIGN_IN_TO_TV,
                "Disable 'Sign in to TV' popup",
                "Sign in to TV popup is dismissed automatically."));
        addActionRow("Import / Export",
                "Import / Export AppForge settings",
                new Runnable() {
                    @Override
                    public void run() {
                        showImportExportDialog();
                    }
                });
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_OPEN_LINKS_EXTERNALLY)) {
            addToggleRow(new Entry(AppForgeSettings.KEY_OPEN_LINKS_EXTERNALLY,
                    "Open links in browser",
                    "Opening links in external browser."));
        }
        addMenuCard("\u25D1", "App language",
                miscLanguageLabel(AppForgeSettings.getString(
                        AppForgeSettings.KEY_MISC_REVANCED_LANGUAGE,
                        AppForgeSettings.MISC_LANGUAGE_DEFAULT)),
                PAGE_MISC_LANGUAGE, true);
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_SANITIZE_SHARING_LINKS,
                "Sanitize sharing links",
                "Tracking query parameters are removed from shared links."));
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_SPOOF_DEVICE_DIMENSIONS,
                "Spoof device dimensions",
                "Spoof device dimensions to unlock higher video qualities."));
    }

    private void buildMiscDebuggingPage() {
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_DEBUG_LOGGING,
                "Debug logging",
                "Debug logs are enabled."));
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_LOG_PROTOCOL_BUFFER,
                "Log protocol buffer",
                "Debug logs include protocol buffer data."));
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_LOG_STACK_TRACES,
                "Log stack traces",
                "Debug logs include stack traces."));
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_SHOW_TOAST_ON_ERROR,
                "Show toast on AppForge error",
                "A toast is shown if an error occurs."));
        addActionRow("Export debug logs",
                "Copies AppForge debug logs to the clipboard",
                new Runnable() {
                    @Override
                    public void run() {
                        AppForgeMisc.exportDebugLogs(AppForgeSettingsActivity.this);
                    }
                });
        addActionRow("Clear debug logs",
                "Clears stored AppForge debug logs",
                new Runnable() {
                    @Override
                    public void run() {
                        AppForgeMisc.clearDebugLogs(AppForgeSettingsActivity.this);
                    }
                });
        addActionRow("Feature flags manager",
                "Manage boolean feature flags",
                new Runnable() {
                    @Override
                    public void run() {
                        AppForgeMisc.featureFlagsManager(AppForgeSettingsActivity.this);
                    }
                });
    }

    private void buildMiscGmsCorePage() {
        addActionRow("Open GmsCore Settings",
                "Settings of GmsCore",
                new Runnable() {
                    @Override
                    public void run() {
                        AppForgeMisc.openGmsCoreSettings(AppForgeSettingsActivity.this);
                    }
                });
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_GMS_CHECK_UPDATES,
                "Check for GmsCore updates",
                "Checking for updates is enabled."));
    }

    private void buildMiscSpoofStreamsPage() {
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_FIX_VIDEO_PLAYBACK)) {
            addToggleRow(new Entry(AppForgeSettings.KEY_FIX_VIDEO_PLAYBACK,
                    "Spoof video streams",
                    "Video streams are spoofed."));
        }
        addMenuCard("\u25B6", "Default client",
                miscClientLabel(AppForgeSettings.getString(
                        AppForgeSettings.KEY_MISC_SPOOF_CLIENT_TYPE,
                        AppForgeSettings.MISC_CLIENT_DEFAULT)),
                PAGE_MISC_SPOOF_CLIENT, true);
        addInfoRow("Spoofing side effects",
                "\u2022 Video may stop at 1:00, or may not be available in some regions\n"
                        + "\u2022 Audio track menu is missing\n"
                        + "\u2022 Stable volume is not available");
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_ALLOW_ANDROID_VR_AV1,
                "Allow Android VR AV1",
                "Video codec is AVC (H.264) or VP9 when disabled; AV1 is allowed when enabled."));
        addToggleRow(new Entry(AppForgeSettings.KEY_MISC_SHOW_CLIENT_IN_STATS,
                "Show in Stats for nerds",
                "Client type is shown in Stats for nerds."));
    }

    private void buildMiscSpoofClientPage() {
        buildChoicePage(
                AppForgeSettings.KEY_MISC_SPOOF_CLIENT_TYPE,
                AppForgeSettings.MISC_CLIENT_DEFAULT,
                new String[] {
                        AppForgeSettings.MISC_CLIENT_DEFAULT,
                        AppForgeSettings.MISC_CLIENT_ANDROID_REEL,
                        AppForgeSettings.MISC_CLIENT_ANDROID_REEL_NO_AUTH,
                        AppForgeSettings.MISC_CLIENT_ANDROID_STUDIO,
                        AppForgeSettings.MISC_CLIENT_ANDROID_VR,
                        AppForgeSettings.MISC_CLIENT_VISIONOS
                },
                new String[] {
                        "Default (AppForge)", "Android Reel", "Android Reel (no auth)",
                        "Android Studio", "Android VR", "visionOS"
                },
                new String[] {
                        "Use AppForge's recommended spoof client for reliable playback.",
                        "Use the Android Reel client.",
                        "Use the Android Reel client without authentication.",
                        "Use the Android Studio client.",
                        "Use the Android VR client.",
                        "Use the visionOS client."
                });
    }

    private void buildMiscLanguagePage() {
        buildChoicePage(
                AppForgeSettings.KEY_MISC_REVANCED_LANGUAGE,
                AppForgeSettings.MISC_LANGUAGE_DEFAULT,
                new String[] {
                        AppForgeSettings.MISC_LANGUAGE_DEFAULT,
                        AppForgeSettings.MISC_LANGUAGE_ENGLISH
                },
                new String[] { "Default", "English" },
                new String[] {
                        "Use the system language.",
                        "Use English in AppForge Settings."
                });
    }

    private static String miscClientLabel(String value) {
        if (value == null || value.isEmpty()
                || AppForgeSettings.MISC_CLIENT_DEFAULT.equals(value)) {
            return "Default (AppForge)";
        }
        if (AppForgeSettings.MISC_CLIENT_ANDROID_REEL.equals(value)) return "Android Reel";
        if (AppForgeSettings.MISC_CLIENT_ANDROID_REEL_NO_AUTH.equals(value)) {
            return "Android Reel (no auth)";
        }
        if (AppForgeSettings.MISC_CLIENT_ANDROID_STUDIO.equals(value)) return "Android Studio";
        if (AppForgeSettings.MISC_CLIENT_ANDROID_VR.equals(value)) return "Android VR";
        if (AppForgeSettings.MISC_CLIENT_VISIONOS.equals(value)) return "visionOS";
        return value;
    }

    private static String miscLanguageLabel(String value) {
        if (AppForgeSettings.MISC_LANGUAGE_ENGLISH.equals(value)) return "English";
        return "Default";
    }

    private void showImportExportDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setTextColor(colorText);
        input.setTextSize(13f);
        input.setSingleLine(false);
        input.setMinLines(10);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setText(AppForgeSettings.exportSettingsJson());
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Import / Export")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Copy", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        try {
                            ClipboardManager clipboard = (ClipboardManager)
                                    getSystemService(Context.CLIPBOARD_SERVICE);
                            if (clipboard != null) {
                                clipboard.setPrimaryClip(ClipData.newPlainText(
                                        "AppForge settings", input.getText().toString()));
                            }
                            Toast.makeText(AppForgeSettingsActivity.this,
                                    "AppForge settings copied", Toast.LENGTH_SHORT).show();
                        } catch (Throwable ignored) {
                        }
                    }
                })
                .setPositiveButton("Import", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        int count = AppForgeSettings.importSettingsJson(
                                input.getText().toString());
                        if (count < 0) {
                            Toast.makeText(AppForgeSettingsActivity.this,
                                    "Import failed: invalid JSON", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(AppForgeSettingsActivity.this,
                                    "Imported " + count + " settings", Toast.LENGTH_SHORT).show();
                            renderPage();
                        }
                    }
                })
                .create();
        dialog.show();
    }

    // ------------------------------------------------------------------
    // SponsorBlock (ported from ReVanced Extended's SponsorBlock page)
    // ------------------------------------------------------------------

    private void buildSponsorBlockPage() {
        addToggleRow(new Entry(AppForgeSettings.KEY_SPONSORBLOCK_ENABLED,
                "Enable SponsorBlock",
                "SponsorBlock is a crowdsourced system for skipping annoying parts of YouTube videos."));
        addSectionHeader("Appearance");
        addToggleRow(new Entry(AppForgeSettings.KEY_SPONSORBLOCK_SHOW_VOTING_BUTTON,
                "Show voting button",
                "Segment voting button is not shown."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SPONSORBLOCK_COMPACT_SKIP_BUTTON,
                "Use compact Skip button",
                "Skip button styled for best appearance."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SPONSORBLOCK_AUTO_HIDE_SKIP_BUTTON,
                "Automatically hide Skip button",
                "Skip button hides after a few seconds."));
        addMenuCard("\u25B6", "Skip button duration",
                AppForgeSettings.getInt(
                        AppForgeSettings.KEY_SPONSORBLOCK_SKIP_BUTTON_DURATION, 5) + " seconds",
                PAGE_SPONSORBLOCK_SKIP_BUTTON_DURATION, true);
        addToggleRow(new Entry(AppForgeSettings.KEY_SPONSORBLOCK_SHOW_UNDO_SKIP_TOAST,
                "Show undo skip toast",
                "Undo action is shown when a segment is automatically skipped."));
        addMenuCard("\u25B6", "Skip toast duration",
                AppForgeSettings.getInt(
                        AppForgeSettings.KEY_SPONSORBLOCK_SKIP_TOAST_DURATION, 5) + " seconds",
                PAGE_SPONSORBLOCK_SKIP_TOAST_DURATION, true);
        addToggleRow(new Entry(AppForgeSettings.KEY_SPONSORBLOCK_SHOW_VIDEO_LENGTH_WITHOUT_SEGMENTS,
                "Show video length without segments",
                "Full video length shown."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SPONSORBLOCK_USE_SQUARE_LAYOUT,
                "Use square layout",
                "Buttons and controls use square corners."));

        addSectionHeader("Change segment behavior");
        for (final String category : AppForgeSponsorBlock.CATEGORY_IDS) {
            final String categoryId = category;
            String behavior = AppForgeSponsorBlock.behaviorLabel(
                    AppForgeSponsorBlock.behaviorFor(categoryId));
            String color = AppForgeSponsorBlock.colorFor(categoryId);
            addDialogRow("\u25A3", AppForgeSponsorBlock.categoryLabel(categoryId),
                    AppForgeSponsorBlock.categoryDescription(categoryId)
                            + "\nBehavior: " + behavior + "  \u2022  " + color,
                    new Runnable() {
                        @Override
                        public void run() {
                            showSponsorCategoryDialog(categoryId);
                        }
                    });
        }

        addSectionHeader("Creating new segments");
        addToggleRow(new Entry(AppForgeSettings.KEY_SPONSORBLOCK_SHOW_CREATE_SEGMENT_BUTTON,
                "Show Create new segment button",
                "Create new segment button is not shown."));
        addTextInputRow(AppForgeSettings.KEY_SPONSORBLOCK_ADJUST_STEP_MS,
                "Adjust new segment step",
                "Number of milliseconds the time adjustment buttons move when creating new segments",
                "150");
        addActionRow("View guidelines",
                "Guidelines contain rules and tips for creating new segments",
                new Runnable() {
                    @Override
                    public void run() {
                        openExternalUrl("https://wiki.sponsor.ajay.app/w/Guidelines");
                    }
                });

        addSectionHeader("General");
        addToggleRow(new Entry(AppForgeSettings.KEY_SPONSORBLOCK_SHOW_API_TOAST,
                "Show a toast if API is not available",
                "Toast is shown if SponsorBlock is not available."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SPONSORBLOCK_ENABLE_SKIP_TRACKING,
                "Enable skip count tracking",
                "Lets the SponsorBlock leaderboard know how much time is saved."));
        addTextInputRow(AppForgeSettings.KEY_SPONSORBLOCK_MIN_SEGMENT_DURATION,
                "Minimum segment duration",
                "Segments shorter than this value (in seconds) will not be shown or skipped",
                "0.0");
        addTextInputRow(AppForgeSettings.KEY_SPONSORBLOCK_USER_ID,
                "Your private user id",
                "This should be kept private. This is like a password and should not be shared with anyone.",
                "");
        addTextInputRow(AppForgeSettings.KEY_SPONSORBLOCK_API_URL,
                "Change API URL",
                "The address SponsorBlock uses to make calls to the server",
                AppForgeSettings.SPONSORBLOCK_DEFAULT_API_URL);
        addActionRow("Import / Export settings",
                "Your SponsorBlock JSON configuration that can be imported / exported",
                new Runnable() {
                    @Override
                    public void run() {
                        showSponsorBlockImportExportDialog();
                    }
                });

        addSectionHeader("Stats");
        addInfoRow("Stats", AppForgeSponsorBlock.formatStats());

        addSectionHeader("About");
        addActionRow("About",
                "sponsor.ajay.app\nData is provided by the SponsorBlock API. Tap here to learn more and see downloads for other platforms.",
                new Runnable() {
                    @Override
                    public void run() {
                        openExternalUrl("https://sponsor.ajay.app");
                    }
                });
    }

    private void buildSponsorBlockDurationPage(String key, String description) {
        String[] values = new String[10];
        String[] labels = new String[10];
        String[] descriptions = new String[10];
        for (int i = 0; i < 10; i++) {
            int seconds = i + 1;
            values[i] = String.valueOf(seconds);
            labels[i] = seconds + (seconds == 1 ? " second" : " seconds");
            descriptions[i] = description;
        }
        buildChoicePage(key, "5", values, labels, descriptions);
    }

    private void showSponsorCategoryDialog(final String categoryId) {
        final String[] values = AppForgeSponsorBlock.behaviorValues();
        final String[] labels = AppForgeSponsorBlock.behaviorLabels();
        String selected = AppForgeSponsorBlock.behaviorFor(categoryId);
        String currentColor = AppForgeSponsorBlock.colorFor(categoryId);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        final RadioGroup group = new RadioGroup(this);
        final RadioButton[] buttons = new RadioButton[values.length];
        for (int i = 0; i < values.length; i++) {
            RadioButton radio = new RadioButton(this);
            radio.setId(View.generateViewId());
            radio.setText(labels[i]);
            radio.setTextColor(colorText);
            radio.setTextSize(15f);
            radio.setTag(values[i]);
            radio.setChecked(values[i].equals(selected));
            if (Build.VERSION.SDK_INT >= 23) {
                radio.setButtonTintList(new ColorStateList(
                        new int[][] {
                                new int[] { android.R.attr.state_checked },
                                new int[0]
                        },
                        new int[] {
                                colorAccent,
                                AppForgeTheme.blend(colorSubtle, colorSurface, 0.45f)
                        }));
            }
            group.addView(radio);
            buttons[i] = radio;
        }
        box.addView(group);
        TextView colorLabel = new TextView(this);
        colorLabel.setText("Segment color (hex)");
        colorLabel.setTextColor(colorSubtle);
        colorLabel.setTextSize(12f);
        colorLabel.setPadding(0, dp(10), 0, dp(2));
        box.addView(colorLabel);
        final EditText colorInput = new EditText(this);
        colorInput.setInputType(InputType.TYPE_CLASS_TEXT);
        colorInput.setSingleLine(true);
        colorInput.setTextColor(colorText);
        colorInput.setTextSize(15f);
        colorInput.setText(currentColor);
        box.addView(colorInput);

        new AlertDialog.Builder(this)
                .setTitle(AppForgeSponsorBlock.categoryLabel(categoryId))
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Reset color",
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int which) {
                                AppForgeSettings.setString(
                                        AppForgeSponsorBlock.categoryColorKey(categoryId),
                                        AppForgeSponsorBlock.defaultColor(categoryId));
                                Toast.makeText(AppForgeSettingsActivity.this,
                                        "Color reset", Toast.LENGTH_SHORT).show();
                                renderPage();
                            }
                        })
                .setPositiveButton("OK",
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface d, int which) {
                                String chosen = null;
                                for (RadioButton button : buttons) {
                                    if (button.isChecked()) {
                                        chosen = (String) button.getTag();
                                        break;
                                    }
                                }
                                if (chosen != null) {
                                    AppForgeSettings.setString(
                                            AppForgeSponsorBlock.categoryBehaviorKey(categoryId),
                                            chosen);
                                }
                                String color = colorInput.getText().toString().trim();
                                if (color.isEmpty()) {
                                    color = AppForgeSponsorBlock.defaultColor(categoryId);
                                }
                                AppForgeSettings.setString(
                                        AppForgeSponsorBlock.categoryColorKey(categoryId),
                                        color);
                                renderPage();
                            }
                        })
                .show();
    }

    private void showSponsorBlockImportExportDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setTextColor(colorText);
        input.setTextSize(13f);
        input.setSingleLine(false);
        input.setMinLines(10);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setText(AppForgeSponsorBlock.exportJson());
        new AlertDialog.Builder(this)
                .setTitle("Import / Export settings")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Copy", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        try {
                            ClipboardManager clipboard = (ClipboardManager)
                                    getSystemService(Context.CLIPBOARD_SERVICE);
                            if (clipboard != null) {
                                clipboard.setPrimaryClip(ClipData.newPlainText(
                                        "SponsorBlock settings", input.getText().toString()));
                            }
                            Toast.makeText(AppForgeSettingsActivity.this,
                                    "SponsorBlock settings copied", Toast.LENGTH_SHORT).show();
                        } catch (Throwable ignored) {
                        }
                    }
                })
                .setPositiveButton("Import", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        int count = AppForgeSponsorBlock.importJson(input.getText().toString());
                        if (count < 0) {
                            Toast.makeText(AppForgeSettingsActivity.this,
                                    "Import failed: invalid JSON", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(AppForgeSettingsActivity.this,
                                    "Imported " + count + " SponsorBlock settings",
                                    Toast.LENGTH_SHORT).show();
                            renderPage();
                        }
                    }
                })
                .show();
    }

    private void openExternalUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable error) {
            Toast.makeText(this, "Could not open link", Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------
    // Return YouTube Dislike (ported from ReVanced Extended's RYD page)
    // ------------------------------------------------------------------

    private void buildReturnYouTubeDislikePage() {
        addToggleRow(new Entry(AppForgeSettings.KEY_RYD_ENABLED,
                "Return YouTube Dislike",
                "Dislikes are shown."));
        addToggleRow(new Entry(AppForgeSettings.KEY_RYD_SHOW_ON_SHORTS,
                "Show dislikes on Shorts",
                "Dislikes on Shorts are shown."));
        addInfoRow("Limitation",
                "Dislikes may not appear in incognito mode.");
        addToggleRow(new Entry(AppForgeSettings.KEY_RYD_AS_PERCENTAGE,
                "Dislikes as percentage",
                "Dislikes are shown as a percentage instead of a number."));
        addToggleRow(new Entry(AppForgeSettings.KEY_RYD_COMPACT_LIKE_BUTTON,
                "Compact Like button",
                "Like button styled for best appearance."));
        addToggleRow(new Entry(AppForgeSettings.KEY_RYD_SHOW_ESTIMATED_LIKES,
                "Show estimated likes",
                "Videos with disabled likes show an estimated likes count."));
        addToggleRow(new Entry(AppForgeSettings.KEY_RYD_SHOW_API_TOAST,
                "Show a toast if API is not available",
                "Toast is shown if Return YouTube Dislike is not available."));
        addActionRow("ReturnYouTubeDislike.com",
                "Data is provided by the Return YouTube Dislike API. Tap here to learn more.",
                new Runnable() {
                    @Override
                    public void run() {
                        openExternalUrl("https://returnyoutubedislike.com");
                    }
                });
    }

    // ------------------------------------------------------------------
    // Swipe controls (ported from ReVanced Extended's Swipe controls page)
    // ------------------------------------------------------------------

    private void buildSwipeControlsPage() {
        addToggleRow(new Entry(AppForgeSettings.KEY_SWIPE_ENABLE_BRIGHTNESS,
                "Enable brightness gesture",
                "Fullscreen brightness swipe is disabled."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SWIPE_ENABLE_VOLUME,
                "Enable volume gesture",
                "Fullscreen volume swipe is disabled."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SWIPE_PRESS_TO_SWIPE,
                "Enable press to swipe gesture",
                "Press to swipe is disabled."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SWIPE_HAPTIC_FEEDBACK,
                "Enable haptic feedback",
                "Haptic feedback is enabled."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SWIPE_SAVE_RESTORE_BRIGHTNESS,
                "Save and restore brightness",
                "Save and restore brightness when exiting or entering fullscreen."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SWIPE_AUTO_BRIGHTNESS,
                "Enable auto-brightness gesture",
                "Swiping down to the lowest value does not enable auto-brightness."));
        addMenuCard("\u25D1", "Swipe overlay style",
                swipeOverlayStyleLabel(AppForgeSettings.getString(
                        AppForgeSettings.KEY_SWIPE_OVERLAY_STYLE,
                        AppForgeSettings.SWIPE_OVERLAY_HORIZONTAL)),
                PAGE_SWIPE_OVERLAY_STYLE, true);
        addTextInputRow(AppForgeSettings.KEY_SWIPE_OVERLAY_OPACITY,
                "Swipe overlay background opacity",
                "Opacity value between 0-100",
                "60");
        addTextInputRow(AppForgeSettings.KEY_SWIPE_BRIGHTNESS_COLOR,
                "Swipe overlay brightness color",
                "The color of the progress bar for brightness controls",
                "#FFFFC107");
        addTextInputRow(AppForgeSettings.KEY_SWIPE_VOLUME_COLOR,
                "Swipe overlay volume color",
                "The color of the progress bar for volume controls",
                "#FF2196F3");
        addTextInputRow(AppForgeSettings.KEY_SWIPE_TEXT_SIZE,
                "Swipe overlay text size",
                "The text size for swipe overlay between 1-30",
                "14");
        addTextInputRow(AppForgeSettings.KEY_SWIPE_TIMEOUT,
                "Swipe overlay timeout",
                "The amount of milliseconds the overlay is visible",
                "1000");
        addTextInputRow(AppForgeSettings.KEY_SWIPE_MAGNITUDE_THRESHOLD,
                "Swipe magnitude threshold",
                "The amount of threshold for swipe to occur",
                "45");
        addTextInputRow(AppForgeSettings.KEY_SWIPE_VOLUME_SENSITIVITY,
                "Volume swipe sensitivity",
                "How much the volume changes per swipe",
                "1.0");
    }

    private void buildSwipeOverlayStylePage() {
        buildChoicePage(
                AppForgeSettings.KEY_SWIPE_OVERLAY_STYLE,
                AppForgeSettings.SWIPE_OVERLAY_HORIZONTAL,
                new String[] {
                        AppForgeSettings.SWIPE_OVERLAY_HORIZONTAL,
                        AppForgeSettings.SWIPE_OVERLAY_VERTICAL
                },
                new String[] {
                        "Horizontal overlay",
                        "Vertical overlay"
                },
                new String[] {
                        "Show a horizontal progress overlay during swipe gestures.",
                        "Show a vertical progress overlay during swipe gestures."
                });
    }

    private static String swipeOverlayStyleLabel(String value) {
        if (AppForgeSettings.SWIPE_OVERLAY_VERTICAL.equals(value)) {
            return "Vertical overlay";
        }
        return "Horizontal overlay";
    }

    // ------------------------------------------------------------------
    // Seekbar (ported from ReVanced Extended's Seekbar page)
    // ------------------------------------------------------------------

    private void buildSeekbarPage() {
        addToggleRow(new Entry(AppForgeSettings.KEY_SEEKBAR_DISABLE_PRECISE_SEEKING,
                "Disable precise seeking gesture",
                "Precise seeking gesture is enabled."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SEEKBAR_ENABLE_CUSTOM_COLOR,
                "Enable custom seekbar color",
                "Original seekbar color is shown."));
        addTextInputRow(AppForgeSettings.KEY_SEEKBAR_CUSTOM_COLOR,
                "Custom seekbar color",
                "The color of the seekbar",
                "#FFFF0000");
        addTextInputRow(AppForgeSettings.KEY_SEEKBAR_CUSTOM_ACCENT_COLOR,
                "Custom seekbar accent color",
                "The accent color of the seekbar",
                "#FFFF0000");
        addToggleRow(new Entry(AppForgeSettings.KEY_SEEKBAR_ENABLE_LARGE_FULLSCREEN,
                "Enable fullscreen large seekbar",
                "Fullscreen seekbar is normal size."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SEEKBAR_ENABLE_SLIDE_TO_SEEK,
                "Enable slide to seek",
                "Slide to seek is not enabled."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SEEKBAR_ENABLE_TAP_TO_SEEK,
                "Enable tap to seek",
                "Tap to seek is disabled."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SEEKBAR_HIDE_PLAYER_SEEKBAR,
                "Hide video player seekbar",
                "Video player seekbar is shown."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SEEKBAR_HIDE_THUMBNAILS_SEEKBAR,
                "Hide video thumbnails seekbar",
                "Video thumbnails seekbar is shown."));
        addToggleRow(new Entry(AppForgeSettings.KEY_SEEKBAR_HIDE_TIMESTAMP,
                "Hide video timestamp",
                "Timestamp is shown."));
    }

    // ------------------------------------------------------------------
    // Alternative thumbnails (ported from ReVanced Extended's page)
    // ------------------------------------------------------------------

    private void buildAlternativeThumbnailsPage() {
        addAltThumbSurfaceRow("Home tab", AppForgeSettings.KEY_ALT_THUMB_HOME);
        addAltThumbSurfaceRow("Subscriptions tab", AppForgeSettings.KEY_ALT_THUMB_SUBSCRIPTIONS);
        addAltThumbSurfaceRow("You tab", AppForgeSettings.KEY_ALT_THUMB_YOU);
        addAltThumbSurfaceRow("Player playlists & recommendations",
                AppForgeSettings.KEY_ALT_THUMB_PLAYER);
        addAltThumbSurfaceRow("Search results", AppForgeSettings.KEY_ALT_THUMB_SEARCH);
        addToggleRow(new Entry(AppForgeSettings.KEY_ALT_THUMB_DEARROW_ENABLED,
                "DeArrow",
                "DeArrow provides crowdsourced thumbnails for YouTube videos. These thumbnails are often more relevant than those provided by YouTube."));
        addActionRow("Tap here to learn more about DeArrow",
                "If enabled, video URLs will be sent to the API server and no other data is sent. If a video does not have DeArrow thumbnails, then the original or still captures are shown.",
                new Runnable() {
                    @Override
                    public void run() {
                        openExternalUrl("https://dearrow.ajay.app");
                    }
                });
        addToggleRow(new Entry(AppForgeSettings.KEY_ALT_THUMB_SHOW_API_TOAST,
                "Show a toast if API is not available",
                "Toast is shown if DeArrow is not available."));
        addTextInputRow(AppForgeSettings.KEY_ALT_THUMB_API_ENDPOINT,
                "DeArrow API endpoint",
                "The URL of the DeArrow thumbnail cache endpoint",
                AppForgeSettings.DEARROW_DEFAULT_ENDPOINT);
        addInfoRow("Still video captures",
                "Still captures are taken from the beginning/middle/end of each video. These images are built into YouTube and no external API is used.");
        addToggleRow(new Entry(AppForgeSettings.KEY_ALT_THUMB_FAST_STILLS,
                "Use fast still captures",
                "Using high quality still captures."));
        addMenuCard("\u25B6", "Video time to take still captures from",
                AppForgeAlternativeThumbnails.stillTimeLabel(AppForgeSettings.getString(
                        AppForgeSettings.KEY_ALT_THUMB_STILL_TIME,
                        AppForgeSettings.ALT_THUMB_TIME_MIDDLE)),
                PAGE_ALT_THUMB_STILL_TIME, true);
    }

    private void addAltThumbSurfaceRow(String title, final String key) {
        String current = AppForgeAlternativeThumbnails.modeLabel(
                AppForgeSettings.getString(key, AppForgeSettings.ALT_THUMB_ORIGINAL));
        addDialogRow("\u25A3", title, current, new Runnable() {
            @Override
            public void run() {
                showAltThumbSurfaceDialog(key);
            }
        });
    }

    private void showAltThumbSurfaceDialog(final String key) {
        final String[] values = new String[] {
                AppForgeSettings.ALT_THUMB_ORIGINAL,
                AppForgeSettings.ALT_THUMB_DEARROW_ORIGINAL,
                AppForgeSettings.ALT_THUMB_DEARROW_STILLS,
                AppForgeSettings.ALT_THUMB_STILLS
        };
        final String[] labels = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            labels[i] = AppForgeAlternativeThumbnails.modeLabel(values[i]);
        }
        String current = AppForgeSettings.getString(key, AppForgeSettings.ALT_THUMB_ORIGINAL);
        int checked = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("Alternative thumbnails")
                .setSingleChoiceItems(labels, checked,
                        new android.content.DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                AppForgeSettings.setString(key, values[which]);
                                dialog.dismiss();
                                renderPage();
                            }
                        })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void buildAltThumbStillTimePage() {
        buildChoicePage(
                AppForgeSettings.KEY_ALT_THUMB_STILL_TIME,
                AppForgeSettings.ALT_THUMB_TIME_MIDDLE,
                new String[] {
                        AppForgeSettings.ALT_THUMB_TIME_BEGINNING,
                        AppForgeSettings.ALT_THUMB_TIME_MIDDLE,
                        AppForgeSettings.ALT_THUMB_TIME_END
                },
                new String[] {
                        "Beginning of video",
                        "Middle of video",
                        "End of video"
                },
                new String[] {
                        "Take still captures from the beginning of each video.",
                        "Take still captures from the middle of each video.",
                        "Take still captures from the end of each video."
                });
    }

    private void buildDownloadsPage() {
        addToggleRow(new Entry(AppForgeSettings.KEY_DOWNLOAD_IN_APP_ENABLED,
                "Use AppForge downloader",
                "Open AppForge's built-in downloader when the Download button is tapped."));
        addMenuCard("\u25A3", "Default download quality",
                downloadQualityLabel(AppForgeSettings.getString(
                        AppForgeSettings.KEY_DOWNLOAD_DEFAULT_QUALITY,
                        AppForgeSettings.QUALITY_AUTO)),
                PAGE_DOWNLOAD_QUALITY, true);
        List<AppForgeDownloads.DownloadTask> active =
                AppForgeDownloads.snapshotActive();
        if (!active.isEmpty()) {
            addSectionHeader("Active downloads");
            for (final AppForgeDownloads.DownloadTask task : active) {
                addActiveDownloadRow(task);
            }
        }
        List<AppForgeDownloads.HistoryRecord> history =
                AppForgeDownloads.snapshotHistory();
        addSectionHeader("Download history");
        if (history.isEmpty()) {
            addInfoRow("No downloads yet",
                    "Completed, failed and cancelled downloads are listed here.");
        } else {
            for (final AppForgeDownloads.HistoryRecord record : history) {
                addHistoryDownloadRow(record);
            }
            addActionRow("Clear history",
                    "Remove all entries from this list. Downloaded files are kept.",
                    new Runnable() {
                        @Override
                        public void run() {
                            AppForgeDownloads.clearHistory(
                                    AppForgeSettingsActivity.this);
                            renderPage();
                        }
                    });
        }
        addInfoRow("Download location",
                "Videos are saved in Download/AppForge. On Android 9 and older, "
                        + "storage permission is required the first time.");
        addInfoRow("Formats",
                "Video downloads mux H.264 video and AAC audio into MP4 up to 1080p; "
                        + "audio-only downloads are saved as M4A AAC or WebM Opus. "
                        + "Live streams and HLS-only videos are not supported yet.");
        addInfoRow("External downloader priority",
                "If Override Download action button is enabled in "
                        + "Player > External downloads, the external downloader is used instead.");
    }

    private void addActiveDownloadRow(final AppForgeDownloads.DownloadTask task) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundColor(colorBg);
        row.setPadding(dp(16), dp(12), dp(16), dp(10));
        TextView title = new TextView(this);
        title.setText(task.title);
        title.setTextColor(colorText);
        title.setTextSize(15f);
        title.setMaxLines(2);
        row.addView(title);
        String details = joinNonEmpty(" \u2022 ", task.formatName,
                task.qualityText, task.sizeText);
        if (!details.isEmpty()) {
            TextView desc = new TextView(this);
            desc.setText(details);
            desc.setTextColor(colorSubtle);
            desc.setTextSize(12.5f);
            desc.setPadding(0, dp(2), 0, 0);
            row.addView(desc);
        }
        final TextView status = new TextView(this);
        status.setText(downloadTaskStatus(task));
        status.setTextColor(colorAccent);
        status.setTextSize(12.5f);
        status.setPadding(0, dp(4), 0, dp(6));
        row.addView(status);
        final int taskId = task.id;
        status.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!status.isAttachedToWindow()
                        || currentPage != PAGE_DOWNLOADS) return;
                AppForgeDownloads.DownloadTask current = null;
                for (AppForgeDownloads.DownloadTask candidate
                        : AppForgeDownloads.snapshotActive()) {
                    if (candidate.id == taskId) {
                        current = candidate;
                        break;
                    }
                }
                if (current == null) {
                    renderPage();
                    return;
                }
                status.setText(downloadTaskStatus(current));
                status.postDelayed(this, 800L);
            }
        }, 800L);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        if (task.paused) {
            actions.addView(makeSmallAction("RESUME", colorAccent,
                    new Runnable() {
                        @Override
                        public void run() {
                            AppForgeDownloads.resumeDownload(
                                    AppForgeSettingsActivity.this, taskId);
                            renderPage();
                        }
                    }));
        } else if (task.status != AppForgeDownloads.STATUS_MUXING) {
            actions.addView(makeSmallAction("PAUSE", colorAccent,
                    new Runnable() {
                        @Override
                        public void run() {
                            AppForgeDownloads.pauseDownload(
                                    AppForgeSettingsActivity.this, taskId);
                            renderPage();
                        }
                    }));
        }
        actions.addView(makeSmallAction("CANCEL", colorAccent,
                new Runnable() {
                    @Override
                    public void run() {
                        AppForgeDownloads.cancelDownload(
                                AppForgeSettingsActivity.this, taskId);
                        renderPage();
                    }
                }));
        row.addView(actions);
        content.addView(row);
        content.addView(divider());
    }

    private void addHistoryDownloadRow(
            final AppForgeDownloads.HistoryRecord record) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundColor(colorBg);
        row.setPadding(dp(16), dp(12), dp(16), dp(10));
        TextView title = new TextView(this);
        title.setText(record.title == null || record.title.isEmpty()
                ? "AppForge video" : record.title);
        title.setTextColor(colorText);
        title.setTextSize(15f);
        title.setMaxLines(2);
        row.addView(title);
        String details = joinNonEmpty(" \u2022 ", record.formatName,
                record.qualityText, record.sizeText);
        String statusLabel = historyStatusLabel(record);
        String descText = joinNonEmpty(" \u2022 ", details, statusLabel);
        if (!descText.isEmpty()) {
            TextView desc = new TextView(this);
            desc.setText(descText);
            desc.setTextColor(colorSubtle);
            desc.setTextSize(12.5f);
            desc.setPadding(0, dp(2), 0, 0);
            row.addView(desc);
        }
        String fileLine = "";
        if ("completed".equals(record.status) && record.fileName != null
                && !record.fileName.isEmpty()) {
            fileLine = record.fileName + " \u2022 Download/AppForge";
        }
        if (record.timestamp > 0) {
            String date = new java.text.SimpleDateFormat("dd MMM HH:mm",
                    Locale.getDefault()).format(
                    new java.util.Date(record.timestamp));
            fileLine = joinNonEmpty(" \u2022 ", fileLine, date);
        }
        if (!fileLine.isEmpty()) {
            TextView fileView = new TextView(this);
            fileView.setText(fileLine);
            fileView.setTextColor(colorSubtle);
            fileView.setTextSize(11.5f);
            fileView.setPadding(0, dp(2), 0, 0);
            row.addView(fileView);
        }
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(0, dp(6), 0, 0);
        boolean canOpen = "completed".equals(record.status)
                && ((record.uri != null && record.uri.startsWith("content://"))
                || (record.path != null && !record.path.isEmpty()));
        if (canOpen) {
            actions.addView(makeSmallAction("OPEN", colorAccent,
                    new Runnable() {
                        @Override
                        public void run() {
                            if (!AppForgeDownloads.openHistoryFile(
                                    AppForgeSettingsActivity.this, record)) {
                                Toast.makeText(AppForgeSettingsActivity.this,
                                        "Could not open file",
                                        Toast.LENGTH_SHORT).show();
                            }
                        }
                    }));
        }
        if ("completed".equals(record.status)) {
            actions.addView(makeSmallAction("DELETE FILE", colorAccent,
                    new Runnable() {
                        @Override
                        public void run() {
                            if (AppForgeDownloads.deleteHistoryFile(
                                    AppForgeSettingsActivity.this, record.id)) {
                                renderPage();
                            } else {
                                Toast.makeText(AppForgeSettingsActivity.this,
                                        "Could not delete file",
                                        Toast.LENGTH_SHORT).show();
                            }
                        }
                    }));
        }
        actions.addView(makeSmallAction("REMOVE", colorAccent,
                new Runnable() {
                    @Override
                    public void run() {
                        AppForgeDownloads.removeHistoryEntry(
                                AppForgeSettingsActivity.this, record.id);
                        renderPage();
                    }
                }));
        row.addView(actions);
        content.addView(row);
        content.addView(divider());
    }

    private TextView makeSmallAction(String label, int color,
                                     final Runnable action) {
        TextView button = new TextView(this);
        button.setText(label);
        button.setTextColor(color);
        button.setTextSize(12f);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setPadding(dp(10), dp(6), dp(10), dp(6));
        button.setClickable(true);
        GradientDrawable background = new GradientDrawable();
        background.setColor(colorSurface);
        background.setCornerRadius(dp(16));
        button.setBackground(background);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.rightMargin = dp(8);
        button.setLayoutParams(params);
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (action != null) action.run();
            }
        });
        return button;
    }

    private static String downloadTaskStatus(
            AppForgeDownloads.DownloadTask task) {
        if (task == null) return "";
        String percent = task.progress >= 0 ? " " + task.progress + "%" : "";
        if (task.status == AppForgeDownloads.STATUS_PAUSED) {
            return "Paused" + percent;
        }
        if (task.status == AppForgeDownloads.STATUS_QUEUED) {
            return "Queued";
        }
        if (task.status == AppForgeDownloads.STATUS_MUXING) {
            return "Processing" + percent;
        }
        return "Downloading" + percent;
    }

    private static String historyStatusLabel(
            AppForgeDownloads.HistoryRecord record) {
        if (record == null) return "";
        if ("completed".equals(record.status)) return "Completed";
        if ("cancelled".equals(record.status)) return "Cancelled";
        String error = record.error == null || record.error.isEmpty()
                ? "" : ": " + record.error;
        return "Failed" + error;
    }

    private static String joinNonEmpty(String separator, String... parts) {
        StringBuilder out = new StringBuilder();
        if (parts == null) return "";
        for (String part : parts) {
            if (part == null || part.isEmpty()) continue;
            if (out.length() > 0) out.append(separator);
            out.append(part);
        }
        return out.toString();
    }

    private void buildDownloadQualityPage() {
        buildChoicePage(
                AppForgeSettings.KEY_DOWNLOAD_DEFAULT_QUALITY,
                AppForgeSettings.QUALITY_AUTO,
                new String[] {
                        AppForgeSettings.QUALITY_AUTO,
                        "1080p", "720p", "480p", "360p", "240p", "144p",
                        AppForgeSettings.DOWNLOAD_QUALITY_AUDIO
                },
                new String[] {
                        "Auto (best)", "1080p", "720p", "480p", "360p", "240p",
                        "144p", "Audio only (M4A)"
                },
                new String[] {
                        "Use the best available video quality.",
                        "Prefer 1080p H.264 video when available.",
                        "Prefer 720p H.264 video when available.",
                        "Prefer 480p H.264 video when available.",
                        "Prefer 360p H.264 video when available.",
                        "Prefer 240p H.264 video when available.",
                        "Prefer 144p H.264 video when available.",
                        "Download audio only as an M4A file."
                });
    }

    private static String downloadQualityLabel(String value) {
        if (value == null || value.isEmpty()
                || AppForgeSettings.QUALITY_AUTO.equals(value)) {
            return "Auto (best)";
        }
        if (AppForgeSettings.DOWNLOAD_QUALITY_AUDIO.equals(value)) {
            return "Audio only (M4A)";
        }
        return value;
    }

    private Entry[] videoEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_VIDEO_DEFAULT_QUALITY_MOBILE,
                        "Default video quality on mobile network",
                        "Prefer the selected video quality on mobile networks."),
                new Entry(AppForgeSettings.KEY_VIDEO_DEFAULT_QUALITY_WIFI,
                        "Default video quality on Wi-Fi network",
                        "Prefer the selected video quality on Wi-Fi networks."),
                new Entry(AppForgeSettings.KEY_VIDEO_REMEMBER_QUALITY_CHANGES,
                        "Remember video quality changes",
                        "Quality changes apply to future videos."),
                new Entry(AppForgeSettings.KEY_VIDEO_DEFAULT_SHORTS_QUALITY_MOBILE,
                        "Default Shorts quality on mobile network",
                        "Prefer the selected Shorts quality on mobile networks."),
                new Entry(AppForgeSettings.KEY_VIDEO_DEFAULT_SHORTS_QUALITY_WIFI,
                        "Default Shorts quality on Wi-Fi network",
                        "Prefer the selected Shorts quality on Wi-Fi networks."),
                new Entry(AppForgeSettings.KEY_VIDEO_REMEMBER_SHORTS_QUALITY_CHANGES,
                        "Remember Shorts quality changes",
                        "Shorts quality changes apply to future Shorts."),
                new Entry(AppForgeSettings.KEY_VIDEO_SHOW_TOAST_QUALITY_CHANGES,
                        "Show toast on video quality changes",
                        "Show a toast when the default video quality changes."),
                new Entry(AppForgeSettings.KEY_VIDEO_SHOW_ADVANCED_QUALITY_MENU,
                        "Show advanced video quality menu",
                        "Show the advanced video quality menu."),
                new Entry(AppForgeSettings.KEY_VIDEO_HIDE_PREMIUM_QUALITY_OPTIONS,
                        "Hide Premium quality options",
                        "Hide Premium quality options."),
                new Entry(AppForgeSettings.KEY_VIDEO_DISABLE_HDR,
                        "Disable HDR video",
                        "Disable HDR video streams."),
                new Entry(AppForgeSettings.KEY_VIDEO_FORCE_AVC,
                        "Force AVC (H.264)",
                        "Prefer AVC (H.264) video formats."),
                new Entry(AppForgeSettings.KEY_VIDEO_FORCE_ORIGINAL_AUDIO_LANGUAGE,
                        "Force original audio language",
                        "Prefer original audio language tracks."),
                new Entry(AppForgeSettings.KEY_VIDEO_CUSTOM_PLAYBACK_SPEED_MENU,
                        "Custom playback speed menu",
                        "Use custom speeds in the speed menu."),
                new Entry(AppForgeSettings.KEY_VIDEO_RESTORE_OLD_SPEED_MENU,
                        "Restore old playback speed menu",
                        "Use the old playback speed menu."),
                new Entry(AppForgeSettings.KEY_VIDEO_CUSTOM_PLAYBACK_SPEEDS,
                        "Custom playback speeds",
                        "Custom playback speed list."),
                new Entry(AppForgeSettings.KEY_VIDEO_CUSTOM_TAP_AND_HOLD_SPEED,
                        "Custom tap and hold speed",
                        "Speed used while tapping and holding."),
                new Entry(AppForgeSettings.KEY_VIDEO_DEFAULT_PLAYBACK_SPEED,
                        "Default playback speed",
                        "Default playback speed for new videos."),
                new Entry(AppForgeSettings.KEY_VIDEO_REMEMBER_PLAYBACK_SPEED_CHANGES,
                        "Remember playback speed changes",
                        "Apply speed changes to future videos."),
                new Entry(AppForgeSettings.KEY_VIDEO_SHOW_TOAST_PLAYBACK_SPEED_CHANGES,
                        "Show toast on playback speed changes",
                        "Show a toast when playback speed changes.")
        };
    }

    private Entry[] playbackEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_FIX_VIDEO_PLAYBACK,
                        "Fix video playback",
                        "Fetch spoofed video streams and disable SABR so videos play past 60 seconds."),
                new Entry(AppForgeSettings.KEY_BACKGROUND_PLAYBACK,
                        "Background playback",
                        "Keep audio playing when YouTube is minimized or the screen is off."),
                new Entry(AppForgeSettings.KEY_DISABLE_HAPTIC_FEEDBACK,
                        "Disable haptic feedback",
                        "Turn off vibration feedback for seek, scrub, markers and zoom."),
                new Entry(AppForgeSettings.KEY_DISABLE_FORCED_AUTO_CAPTIONS,
                        "Disable forced auto captions",
                        "Prevent YouTube from automatically enabling captions when a video starts.")
        };
    }

    private Entry[] interfaceEntries() {
        return new Entry[0];
    }

    private Entry[] networkEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_DISABLE_QUIC_PROTOCOL,
                        "Disable QUIC protocol",
                        "Use HTTP/2 over TCP instead of QUIC for network requests."),
                new Entry(AppForgeSettings.KEY_OPEN_LINKS_EXTERNALLY,
                        "Open links externally",
                        "Open links in the default browser instead of YouTube's in-app Custom Tab."),
                new Entry(AppForgeSettings.KEY_DISABLE_LAYOUT_UPDATES,
                        "Disable layout updates",
                        "Block remote layout and config headers from changing the YouTube UI.")
        };
    }

    private Entry[] sharingEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_CHANGE_SHARE_SHEET,
                        "Change share sheet",
                        "Use the system share sheet instead of YouTube's custom app list.")
        };
    }

    private Entry[] shortsEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_SHORTS_AUTOPLAY,
                        "Autoplay Shorts",
                        "Autoplay the next Short instead of repeating the current Short."),
                new Entry(AppForgeSettings.KEY_SHORTS_AUTOPLAY_BACKGROUND,
                        "Autoplay Shorts background play",
                        "Autoplay Shorts while playing in Picture-in-Picture."),
                new Entry(AppForgeSettings.KEY_DISABLE_RESUMING_SHORTS_ON_STARTUP,
                        "Disable resuming Shorts player",
                        "Shorts player will not resume on app startup."),
                new Entry(AppForgeSettings.KEY_DISABLE_SHORTS_BACKGROUND_PLAYBACK,
                        "Disable Shorts background play",
                        "Stop Shorts playback when the app is in the background."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_CHANNEL,
                        "Hide Shorts in channel page",
                        "Hide the Shorts tab and shelves on channel pages."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_HOME,
                        "Hide Shorts in Home feed",
                        "Hide Shorts shelves and Shorts videos in Home and related videos."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_SEARCH,
                        "Hide Shorts in search results",
                        "Hide Shorts shelves in search results."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_SUBSCRIPTIONS,
                        "Hide Shorts in Subscriptions feed",
                        "Hide Shorts in the Subscriptions feed."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_VIDEO_DESCRIPTION,
                        "Hide Shorts in video description",
                        "Hide Shorts shelves in video descriptions."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_HISTORY,
                        "Hide Shorts in watch history",
                        "Hide Shorts entries in watch history.")
        };
    }

    private Entry[] shortsPlayerEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_LIKE_BUTTON,
                        "Hide Like button",
                        "Hide the Like button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_DISLIKE_BUTTON,
                        "Hide Dislike button",
                        "Hide the Dislike button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_COMMENTS_BUTTON,
                        "Hide Comments button",
                        "Hide the Comments button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_SHARE_BUTTON,
                        "Hide Share button",
                        "Hide the Share button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_REMIX_BUTTON,
                        "Hide Remix button",
                        "Hide the Remix button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_SOUND_BUTTON,
                        "Hide Sound button",
                        "Hide the Sound button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_JOIN_BUTTON,
                        "Hide Join button",
                        "Hide the channel Join button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_SUBSCRIBE_BUTTON,
                        "Hide Subscribe button",
                        "Hide the channel Subscribe button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_PAUSED_OVERLAY_BUTTONS,
                        "Hide paused overlay buttons",
                        "Hide the overlay buttons shown while a Short is paused."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_SAVE_SOUND_BUTTON,
                        "Hide 'Save music' button",
                        "Hide the Save music button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_USE_SOUND_BUTTON,
                        "Hide 'Use this sound' button",
                        "Hide the Use this sound button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_USE_TEMPLATE_BUTTON,
                        "Hide 'Use this template' button",
                        "Hide the Use this template button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_UPCOMING_BUTTON,
                        "Hide Upcoming button",
                        "Hide the Upcoming button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_EFFECT_BUTTON,
                        "Hide Effect button",
                        "Hide the Effect button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_GREEN_SCREEN_BUTTON,
                        "Hide 'Green screen' button",
                        "Hide the Green screen button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_HASHTAG_BUTTON,
                        "Hide Hashtag button",
                        "Hide the Hashtag button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_LIVE_PREVIEW,
                        "Hide live preview",
                        "Hide the live preview in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_NEW_POSTS_BUTTON,
                        "Hide 'New posts' button",
                        "Hide the New posts button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_SHOP_BUTTON,
                        "Hide Shop button",
                        "Hide the Shop button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_TAGGED_PRODUCTS,
                        "Hide tagged products",
                        "Hide tagged products in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_SEARCH_SUGGESTIONS,
                        "Hide search suggestions",
                        "Hide search suggestions in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_SUPER_THANKS_BUTTON,
                        "Hide 'Buy Super Thanks' button",
                        "Hide the Buy Super Thanks button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_STICKERS,
                        "Hide stickers",
                        "Hide stickers shown in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_AI_BUTTON,
                        "Hide AI button",
                        "Hide the AI button in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_AUTO_DUBBED_LABEL,
                        "Hide 'Auto-dubbed' label",
                        "Hide the Auto-dubbed label in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_LOCATION_LABEL,
                        "Hide location label",
                        "Hide the location label in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_CHANNEL_BAR,
                        "Hide channel bar",
                        "Hide the channel bar in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_INFO_PANEL,
                        "Hide info panel",
                        "Hide the info panel in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_VIDEO_LINK_LABEL,
                        "Hide video link label",
                        "Hide the full video link label in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_VIDEO_TITLE,
                        "Hide video title",
                        "Hide the video title in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_SOUND_METADATA_LABEL,
                        "Hide sound metadata label",
                        "Hide the sound metadata label in the Shorts player."),
                new Entry(AppForgeSettings.KEY_HIDE_SHORTS_NAVIGATION_BAR,
                        "Hide navigation bar",
                        "Hide the bottom navigation bar while watching Shorts.")
        };
    }

    private void buildPlayerPage() {
        addMenuCard("\u2699", "Action buttons",
                "Hide or show buttons under videos",
                PAGE_PLAYER_ACTION_BUTTONS, true);
        addMenuCard("\u2630", "Comments",
                "Hide or show comments section components",
                PAGE_PLAYER_COMMENTS, true);
        addMenuCard("\u21E9", "External downloads",
                "Settings for using an external downloader",
                PAGE_PLAYER_EXTERNAL_DOWNLOADS, true);
        addMenuCard("\u2261", "Flyout menu",
                "Hide or show player flyout menu items",
                PAGE_PLAYER_FLYOUT, true);
        addMenuCard("\u223C", "Haptic feedback",
                "Change haptic feedback",
                PAGE_PLAYER_HAPTIC, true);
        addMenuCard("\u25A1", "Miniplayer",
                "Change the style of the in-app minimized player",
                PAGE_PLAYER_MINIPLAYER, true);
        addMenuCard("\u2263", "Video description",
                "Hide or show video description components",
                PAGE_PLAYER_VIDEO_DESCRIPTION, true);
        for (final Entry entry : visibleEntries(playerEntries())) {
            addToggleRow(entry);
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_PLAYER_OVERLAY_OPACITY)) {
            addNumberInputRow(AppForgeSettings.KEY_PLAYER_OVERLAY_OPACITY,
                    "Player overlay opacity",
                    "Opacity value between 0-100, where 0 is transparent.",
                    100, 0, 100);
        }
    }

    private void buildPlayerExternalDownloadsPage() {
        for (final Entry entry : visibleEntries(playerExternalDownloadEntries())) {
            addToggleRow(entry);
        }
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_PLAYER_EXTERNAL_DOWNLOADER_PACKAGE_NAME)) {
            addTextInputRow(AppForgeSettings.KEY_PLAYER_EXTERNAL_DOWNLOADER_PACKAGE_NAME,
                    "Downloader package name",
                    "Package name of your installed external downloader app",
                    "com.deniscerri.ytdl");
        }
    }

    private void buildPlayerMiniplayerPage() {
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_PLAYER_MINIPLAYER_TYPE)) {
            addMenuCard("\u25A1", "Miniplayer type",
                    playerMiniplayerTypeLabel(AppForgeSettings.getString(
                            AppForgeSettings.KEY_PLAYER_MINIPLAYER_TYPE,
                            AppForgeSettings.PLAYER_MINIPLAYER_TYPE_DEFAULT)),
                    PAGE_PLAYER_MINIPLAYER_TYPE, true);
        }
        for (final Entry entry : visibleEntries(playerMiniplayerEntries())) {
            if (AppForgeSettings.KEY_PLAYER_MINIPLAYER_INITIAL_SIZE.equals(entry.key)) {
                addNumberInputRow(entry.key, entry.title, entry.description, 192, 170, 420);
            } else if (AppForgeSettings.KEY_PLAYER_MINIPLAYER_OPACITY.equals(entry.key)) {
                addNumberInputRow(entry.key, entry.title, entry.description, 100, 0, 100);
            } else {
                addToggleRow(entry);
            }
        }
    }

    private static String playerMiniplayerTypeLabel(String value) {
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_DISABLED.equals(value)) return "Disabled";
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MINIMAL.equals(value)) return "Minimal";
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_1.equals(value)) return "Modern 1";
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_2.equals(value)) return "Modern 2";
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_3.equals(value)) return "Modern 3";
        if (AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_4.equals(value)) return "Modern 4";
        return "Default";
    }

    private void buildPlayerMiniplayerTypePage() {
        final String[] values = new String[] {
                AppForgeSettings.PLAYER_MINIPLAYER_TYPE_DISABLED,
                AppForgeSettings.PLAYER_MINIPLAYER_TYPE_DEFAULT,
                AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MINIMAL,
                AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_1,
                AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_2,
                AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_3,
                AppForgeSettings.PLAYER_MINIPLAYER_TYPE_MODERN_4
        };
        final String[] labels = new String[] {
                "Disabled", "Default", "Minimal", "Modern 1", "Modern 2", "Modern 3", "Modern 4"
        };
        final String[] descriptions = new String[] {
                "When minimized, the miniplayer is closed immediately.",
                "Use YouTube's stock miniplayer.",
                "Use the minimal legacy miniplayer.",
                "Use modern miniplayer style 1.",
                "Use modern miniplayer style 2.",
                "Use modern miniplayer style 3.",
                "Use modern miniplayer style 4."
        };
        String selected = AppForgeSettings.getString(
                AppForgeSettings.KEY_PLAYER_MINIPLAYER_TYPE,
                AppForgeSettings.PLAYER_MINIPLAYER_TYPE_DEFAULT);
        for (int index = 0; index < values.length; index++) {
            final String value = values[index];
            final boolean isSelected = value.equals(selected);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(colorBg);
            row.setPadding(dp(16), dp(12), dp(16), dp(12));
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    AppForgeSettings.setString(
                            AppForgeSettingsActivity.this,
                            AppForgeSettings.KEY_PLAYER_MINIPLAYER_TYPE,
                            value);
                    renderPage();
                }
            });
            RadioButton radio = new RadioButton(this);
            radio.setChecked(isSelected);
            radio.setClickable(false);
            radio.setFocusable(false);
            if (Build.VERSION.SDK_INT >= 23) {
                radio.setButtonTintList(new ColorStateList(
                        new int[][] {
                                new int[] { android.R.attr.state_checked },
                                new int[0]
                        },
                        new int[] {
                                colorAccent,
                                AppForgeTheme.blend(colorSubtle, colorSurface, 0.45f)
                        }));
            }
            LinearLayout.LayoutParams radioParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            radioParams.rightMargin = dp(2);
            row.addView(radio, radioParams);
            LinearLayout labelsBox = new LinearLayout(this);
            labelsBox.setOrientation(LinearLayout.VERTICAL);
            labelsBox.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView titleView = new TextView(this);
            titleView.setText(labels[index]);
            titleView.setTextColor(colorText);
            titleView.setTextSize(16f);
            labelsBox.addView(titleView);
            TextView descView = new TextView(this);
            descView.setText(descriptions[index]);
            descView.setTextColor(colorSubtle);
            descView.setTextSize(12f);
            descView.setPadding(0, dp(2), 0, 0);
            labelsBox.addView(descView);
            row.addView(labelsBox);
            content.addView(row);
            content.addView(divider());
        }
    }

    private void addNumberInputRow(final String key, String title, String description,
                                   final int defaultValue, final int min, final int max) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(colorBg);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextColor(colorText);
        titleView.setTextSize(16f);
        labels.addView(titleView);
        TextView descView = new TextView(this);
        descView.setText(description);
        descView.setTextColor(colorSubtle);
        descView.setTextSize(12f);
        descView.setPadding(0, dp(2), dp(8), 0);
        labels.addView(descView);
        row.addView(labels);
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setTextColor(colorText);
        input.setTextSize(15f);
        input.setSingleLine(true);
        input.setGravity(Gravity.END);
        input.setText(String.valueOf(AppForgeSettings.getInt(key, defaultValue)));
        input.setSelectAllOnFocus(true);
        input.setLayoutParams(new LinearLayout.LayoutParams(dp(74), ViewGroup.LayoutParams.WRAP_CONTENT));
        input.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) return;
                commitNumberInput((EditText) v, key, defaultValue, min, max);
            }
        });
        row.addView(input);
        content.addView(row);
        content.addView(divider());
    }

    private void commitNumberInput(EditText input, String key, int defaultValue, int min, int max) {
        int value = defaultValue;
        try {
            value = Integer.parseInt(input.getText().toString().trim());
        } catch (Throwable ignored) {
        }
        if (value < min) value = min;
        if (value > max) value = max;
        input.setText(String.valueOf(value));
        AppForgeSettings.setInt(this, key, value);
    }

    private void addTextInputRow(final String key, String title, String description, String defaultValue) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundColor(colorBg);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextColor(colorText);
        titleView.setTextSize(16f);
        row.addView(titleView);
        TextView descView = new TextView(this);
        descView.setText(description);
        descView.setTextColor(colorSubtle);
        descView.setTextSize(12f);
        descView.setPadding(0, dp(2), 0, dp(4));
        row.addView(descView);
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setTextColor(colorText);
        input.setTextSize(15f);
        input.setSingleLine(true);
        input.setText(AppForgeSettings.getString(key, defaultValue));
        input.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) {
                    String text = ((EditText) v).getText().toString().trim();
                    AppForgeSettings.setString(AppForgeSettingsActivity.this, key, text);
                }
            }
        });
        row.addView(input);
        content.addView(row);
        content.addView(divider());
    }

    private Entry[] playerEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_AMBIENT_MODE,
                        "Disable Ambient mode in fullscreen",
                        "Ambient mode disabled in fullscreen."),
                new Entry(AppForgeSettings.KEY_DISABLE_FORCED_AUTO_CAPTIONS,
                        "Disable auto captions",
                        "Prevent YouTube from automatically enabling captions when a video starts."),
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_DOUBLE_TAP_CHAPTER_SKIP,
                        "Disable double tap chapter skip",
                        "Double tap can occasionally trigger a skip to the next/previous chapter."),
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_ROLLING_NUMBER_ANIMATIONS,
                        "Disable rolling number animations",
                        "Rolling numbers are not animated."),
                new Entry(AppForgeSettings.KEY_PLAYER_ENABLE_LOOP_VIDEO,
                        "Enable loop video",
                        "Repeat the current video when it ends."),
                new Entry(AppForgeSettings.KEY_PLAYER_EXIT_FULLSCREEN_AT_END,
                        "Exit fullscreen mode at end of video",
                        "Leave fullscreen when the video reaches the end."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_AUTOPLAY_BUTTON,
                        "Hide Autoplay button",
                        "Hide the Autoplay toggle in the player controls."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_CAPTIONS_BUTTON,
                        "Hide Captions button",
                        "Hide the captions button in the player controls."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_CAST_BUTTON,
                        "Hide Cast button",
                        "Hide the Cast button."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_CHANNEL_BAR,
                        "Hide channel bar",
                        "Hide the channel bar in the player."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_CHANNEL_WATERMARK,
                        "Hide channel watermark",
                        "Hide the channel watermark in the player."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_COLLAPSE_BUTTON,
                        "Hide Collapse button",
                        "Hide the collapse button in the player."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_CROWDFUNDING_BOX,
                        "Hide crowdfunding box",
                        "Hide the crowdfunding box in the player."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_EMERGENCY_BOXES,
                        "Hide emergency boxes",
                        "Hide emergency information boxes."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_END_SCREEN_CARDS,
                        "Hide end screen cards",
                        "Hide end screen cards and suggested video elements."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_END_SCREEN_SUGGESTED_VIDEO,
                        "Hide end screen suggested video",
                        "Hide the end screen suggested video when autoplay is turned off."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FULLSCREEN_BUTTON,
                        "Hide Fullscreen button",
                        "Hide the fullscreen button in the player."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_INFO_CARDS,
                        "Hide info cards",
                        "Hide info cards shown over the player."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_INFO_PANELS,
                        "Hide info panels",
                        "Hide info and transparency panels in the player."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_JOIN_BUTTON,
                        "Hide Join button",
                        "Hide the channel Join button in the player."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_LIVE_CHAT_REPLAY_BUTTON,
                        "Hide 'Live chat replay' button",
                        "Hide the live chat replay button in the player overlay."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_MEDICAL_PANELS,
                        "Hide medical panels",
                        "Hide medical information panels."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_PLAYER_CONTROLS_BACKGROUND,
                        "Hide player controls background",
                        "Remove the backgrounds behind player control buttons."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_PLAYER_POPUP_PANELS,
                        "Hide player popup panels",
                        "Prevent engagement panels from opening automatically over the player."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_PREVIOUS_NEXT_BUTTONS,
                        "Hide Previous & Next buttons",
                        "Hide the previous and next video buttons."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_QUICK_ACTIONS,
                        "Hide quick actions",
                        "Hide quick actions in the player overlay."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_RELATED_VIDEOS,
                        "Hide related videos",
                        "Hide related videos in the player."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_RELATED_VIDEOS_OVERLAY,
                        "Hide related videos overlay",
                        "Hide the related videos overlay in fullscreen."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_SUBSCRIBERS_GUIDELINES,
                        "Hide subscribers guidelines",
                        "Hide subscribers community guidelines in the player."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_TIMED_REACTIONS,
                        "Hide timed reactions",
                        "Hide timed reactions and emoji control panels."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_VIDEO_TITLE,
                        "Hide video title",
                        "Hide the video title in the player overlay."),
                new Entry(AppForgeSettings.KEY_PLAYER_OPEN_VIDEOS_FULLSCREEN_PORTRAIT,
                        "Open videos in fullscreen portrait",
                        "Open videos in fullscreen portrait mode."),
                new Entry(AppForgeSettings.KEY_PLAYER_SHOW_COPY_TIMESTAMP_URL_BUTTON,
                        "Show copy timestamp URL button",
                        "Show a player button that copies the video URL with the current timestamp."),
                new Entry(AppForgeSettings.KEY_PLAYER_SHOW_COPY_VIDEO_URL_BUTTON,
                        "Show copy video URL button",
                        "Show a player button that copies the video URL."),
                new Entry(AppForgeSettings.KEY_PLAYER_SHOW_LOOP_VIDEO_BUTTON,
                        "Show loop video button",
                        "Show a player button that toggles looping."),
                new Entry(AppForgeSettings.KEY_PLAYER_SHOW_SPEED_DIALOG_BUTTON,
                        "Show speed dialog button",
                        "Show a player button that opens a playback speed dialog."),
                new Entry(AppForgeSettings.KEY_PLAYER_SHOW_VIDEO_QUALITY_BUTTON,
                        "Show video quality button",
                        "Show a player button that opens a video quality dialog.")
        };
    }

    private Entry[] playerActionButtonsEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_LIKE_SUBSCRIBE_GLOW,
                        "Disable Like and Subscribe glow",
                        "Like and Subscribe buttons will not glow when mentioned."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_BUTTON,
                        "Hide Comments",
                        "Hide the Comments button under videos."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DOWNLOAD_BUTTON,
                        "Hide Download",
                        "Hide the Download button under videos."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_LIKE_DISLIKE_BUTTON,
                        "Hide Like and Dislike",
                        "Hide the Like and Dislike buttons under videos."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_REMIX_BUTTON,
                        "Hide Remix",
                        "Hide the Remix button under videos."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_SAVE_BUTTON,
                        "Hide Save",
                        "Hide the Save button under videos."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_SHARE_BUTTON,
                        "Hide Share",
                        "Hide the Share button under videos.")
        };
    }

    private Entry[] playerCommentsEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_AI_CHAT_SUMMARY,
                        "Hide AI chat summary",
                        "Hide AI live chat summary banners."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_AI_COMMENTS_SUMMARY,
                        "Hide AI comments summary",
                        "Hide AI generated comments summary chips."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_CHANNEL_GUIDELINES,
                        "Hide channel guidelines",
                        "Hide channel guidelines banners in comments."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_BY_MEMBERS_HEADER,
                        "Hide 'Comments by members' header",
                        "Hide the Comments by members header and footer."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_SECTION,
                        "Hide comments section",
                        "Hide the comments section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_SECTION_HOME_FEED,
                        "Hide comments section under videos in Home feed",
                        "Hide comments section under videos in the Home feed."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_COMMUNITY_GUIDELINES,
                        "Hide community guidelines",
                        "Hide community guidelines in comments."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_CREATE_A_SHORT_BUTTON,
                        "Hide 'Create a Short' button",
                        "Hide the Create a Short button in the comment composer."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_EMOJI_TIMESTAMP_BUTTONS,
                        "Hide Emoji and Timestamp buttons",
                        "Hide Emoji and Timestamp buttons in the comment composer."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_PREVIEW_COMMENT,
                        "Hide preview comment",
                        "Hide preview comments in the video description."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_COMMENTS_THANKS_BUTTON,
                        "Hide Thanks button",
                        "Hide the Thanks button in the comment composer.")
        };
    }

    private Entry[] playerExternalDownloadEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_PLAYER_EXTERNAL_DOWNLOADER,
                        "Show external download button",
                        "Show a player button that launches your external downloader."),
                new Entry(AppForgeSettings.KEY_PLAYER_EXTERNAL_DOWNLOADER_ACTION_BUTTON,
                        "Override Download action button",
                        "Make the Download button open your external downloader.")
        };
    }

    private Entry[] playerFlyoutEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_ADDITIONAL_SETTINGS,
                        "Hide Additional settings",
                        "Hide Additional settings in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_AMBIENT_MODE,
                        "Hide Ambient mode",
                        "Hide Ambient mode in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_AUDIO_TRACK,
                        "Hide Audio track",
                        "Hide Audio track in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_CAPTIONS,
                        "Hide Captions",
                        "Hide Captions in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_HELP,
                        "Hide Help & feedback",
                        "Hide Help & feedback in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_LISTEN_WITH_YOUTUBE_MUSIC,
                        "Hide Listen with YouTube Music",
                        "Hide Listen with YouTube Music in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_LOCK_SCREEN,
                        "Hide Lock screen",
                        "Hide Lock screen in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_LOOP_VIDEO,
                        "Hide Loop video",
                        "Hide Loop video in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_PLAYBACK_SPEED,
                        "Hide Playback speed",
                        "Hide Playback speed in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_SLEEP_TIMER,
                        "Hide Sleep timer",
                        "Hide Sleep timer in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_STABLE_VOLUME,
                        "Hide Stable volume",
                        "Hide Stable volume in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_VIDEO_QUALITY,
                        "Hide video quality menu",
                        "Hide the video quality menu entry in the player flyout menu."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_VIDEO_QUALITY_FOOTER,
                        "Hide video quality menu footer",
                        "Hide the video quality menu footer."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_FLYOUT_WATCH_IN_VR,
                        "Hide Watch in VR",
                        "Hide Watch in VR in the player flyout menu.")
        };
    }

    private Entry[] playerHapticEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_HAPTICS_CHAPTERS,
                        "Disable chapters haptics",
                        "Disable vibration when navigating chapters."),
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_HAPTICS_PRECISE_SEEKING,
                        "Disable precise seeking haptics",
                        "Disable vibration during precise seeking."),
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_HAPTICS_SEEK_UNDO,
                        "Disable seek undo haptics",
                        "Disable vibration when seek is undone."),
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_HAPTICS_TAP_AND_HOLD,
                        "Disable tap and hold haptics",
                        "Disable vibration for tap and hold seeking."),
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_HAPTICS_ZOOM,
                        "Disable zoom haptics",
                        "Disable vibration during video zoom.")
        };
    }

    private Entry[] playerMiniplayerEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_MINIPLAYER_DRAG_AND_DROP,
                        "Disable drag and drop",
                        "Miniplayer cannot be dragged to any corner of the screen."),
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_MINIPLAYER_HORIZONTAL_DRAG,
                        "Disable horizontal drag gesture",
                        "Miniplayer cannot be dragged off-screen to the left or right."),
                new Entry(AppForgeSettings.KEY_PLAYER_DISABLE_MINIPLAYER_ROUNDED_CORNERS,
                        "Disable rounded corners",
                        "Miniplayer corners are not rounded."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_MINIPLAYER_SUBTEXTS,
                        "Hide subtexts",
                        "Hide subtexts in the miniplayer."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_MINIPLAYER_OVERLAY_BUTTONS,
                        "Hide overlay buttons",
                        "Hide overlay buttons in the miniplayer."),
                new Entry(AppForgeSettings.KEY_PLAYER_MINIPLAYER_INITIAL_SIZE,
                        "Initial size",
                        "Initial on screen size, in pixels."),
                new Entry(AppForgeSettings.KEY_PLAYER_MINIPLAYER_OPACITY,
                        "Overlay opacity",
                        "Opacity value between 0-100, where 0 is transparent.")
        };
    }

    private Entry[] playerVideoDescriptionEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_AI_SUMMARY,
                        "Hide 'AI-generated video summary'",
                        "Hide the AI-generated video summary section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_ASK,
                        "Hide Ask",
                        "Hide the Ask section in the video description."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_ATTRIBUTES,
                        "Hide Attributes",
                        "Hide Featured places, Games, Music and People mentioned sections."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_CHAPTERS,
                        "Hide Chapters",
                        "Hide the Chapters section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_COURSE_PROGRESS,
                        "Hide 'Course progress'",
                        "Hide the Course progress section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_EXPLORE,
                        "Hide Explore",
                        "Hide the Explore section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_EXPLORE_PODCAST,
                        "Hide 'Explore the podcast'",
                        "Hide the Explore the podcast section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_EXPLORE_COURSE,
                        "Hide 'Explore this course'",
                        "Hide the Explore this course section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_FEATURED_LINKS,
                        "Hide Featured links",
                        "Hide the Featured links section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_FEATURED_PLACES,
                        "Hide 'Featured places'",
                        "Hide the Featured places section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_FEATURED_VIDEOS,
                        "Hide Featured videos",
                        "Hide the Featured videos section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_GAMING,
                        "Hide Gaming",
                        "Hide the Gaming section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_HOW_THIS_WAS_MADE,
                        "Hide 'How this content was made'",
                        "Hide the How this content was made section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_HYPE_POINTS,
                        "Hide Hype points",
                        "Hide the Hype points section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_INFO_CARDS,
                        "Hide Info cards",
                        "Hide the Info cards section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_KEY_CONCEPTS,
                        "Hide 'Key concepts'",
                        "Hide the Key concepts section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_MUSIC,
                        "Hide Music",
                        "Hide the Music section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_QUIZZES,
                        "Hide Quizzes",
                        "Hide the Quizzes section."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_SUBSCRIBE_BUTTON,
                        "Hide Subscribe button",
                        "Hide the Subscribe button in the video description."),
                new Entry(AppForgeSettings.KEY_PLAYER_HIDE_DESCRIPTION_TRANSCRIPT,
                        "Hide Transcript",
                        "Hide the Transcript section.")
        };
    }

    private void buildFeedPage() {
        if (AppForgeSettings.isApplied(AppForgeSettings.KEY_FEED_HIDE_ALBUM_CARDS)) {
            addMenuCard("\u25A4", "Channel page",
                    "Hide or show channel page components",
                    PAGE_FEED_CHANNEL, true);
            addMenuCard("\u2630", "Filter bar",
                    "Hide or show the filter bar in feeds, related videos, search results and watch history",
                    PAGE_FEED_FILTER_BAR, true);
            addMenuCard("\u2315", "Hide keyword content",
                    "Hide feed and search videos using keyword filters",
                    PAGE_FEED_KEYWORDS, true);
            addToggleRow(new Entry(AppForgeSettings.KEY_FEED_ENABLE_FEED_FLYOUT_MENU_FILTER,
                    "Enable feed flyout menu filter",
                    "Enable filtering items from feed video overflow menus."));
            addMultilineTextInputRow(AppForgeSettings.KEY_FEED_FLYOUT_MENU_FILTER,
                    "Feed flyout menu filter",
                    "Enter the flyout menu names to filter by, one per line");
        }
        for (final Entry entry : visibleEntries(feedMainEntries())) {
            addToggleRow(entry);
        }
    }

    private void buildFeedChannelPage() {
        for (final Entry entry : visibleEntries(feedChannelEntries())) {
            if (AppForgeSettings.KEY_FEED_ENABLE_CHANNEL_TAB_FILTER.equals(entry.key)) {
                addToggleRow(entry);
                if (AppForgeSettings.isApplied(AppForgeSettings.KEY_FEED_CHANNEL_TAB_FILTER)) {
                    addMultilineTextInputRow(AppForgeSettings.KEY_FEED_CHANNEL_TAB_FILTER,
                            "Channel tab filter",
                            "Enter the channel tab names to filter by, one per line");
                }
            } else {
                addToggleRow(entry);
            }
        }
    }

    private void buildFeedKeywordsPage() {
        for (final Entry entry : visibleEntries(feedKeywordEntries())) {
            if (AppForgeSettings.KEY_FEED_KEYWORD_LIST.equals(entry.key)) {
                addMultilineTextInputRow(AppForgeSettings.KEY_FEED_KEYWORD_LIST,
                        "Keywords to hide",
                        "Keywords and phrases to hide, separated by new lines");
            } else {
                addToggleRow(entry);
            }
        }
    }

    private void addMultilineTextInputRow(final String key, String title, String description) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundColor(colorBg);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextColor(colorText);
        titleView.setTextSize(16f);
        row.addView(titleView);
        TextView descView = new TextView(this);
        descView.setText(description);
        descView.setTextColor(colorSubtle);
        descView.setTextSize(12f);
        descView.setPadding(0, dp(2), 0, dp(4));
        row.addView(descView);
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setTextColor(colorText);
        input.setTextSize(15f);
        input.setSingleLine(false);
        input.setMinLines(3);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setText(AppForgeSettings.getString(key, ""));
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                AppForgeSettings.setString(AppForgeSettingsActivity.this, key,
                        s == null ? "" : s.toString());
            }
        });
        row.addView(input);
        content.addView(row);
        content.addView(divider());
    }

    private Entry[] feedMainEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_FEED_HIDE_ALBUM_CARDS,
                        "Hide album cards",
                        "Album cards are hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_ARTIST_CARDS,
                        "Hide artist cards",
                        "Artist cards are hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_CHIPS_SHELF,
                        "Hide chips shelf",
                        "Chips shelf is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_COMMUNITY_POSTS,
                        "Hide community posts",
                        "Community posts are hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_FLOATING_MICROPHONE_BUTTON,
                        "Hide floating microphone button",
                        "Floating microphone button in search is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_HORIZONTAL_SHELVES,
                        "Hide horizontal shelves",
                        "Horizontal shelves are hidden, such as Breaking news, Continue watching, Explore more channels, Most relevant, Shopping and Watch it again."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_IMAGE_SHELF,
                        "Hide image shelf",
                        "Image shelf in search results is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_LATEST_POSTS,
                        "Hide latest posts",
                        "Latest posts are hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_LATEST_VIDEOS_BUTTON,
                        "Hide 'Latest videos' button",
                        "Latest videos button is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_MIX_PLAYLISTS,
                        "Hide mix playlists",
                        "Mix playlists are hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_MOVIES_SECTION,
                        "Hide movies section",
                        "Movies section is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_NOTIFY_ME_BUTTON,
                        "Hide 'Notify me' button",
                        "Notify me button is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_SHOW_MORE_BUTTON,
                        "Hide show more button",
                        "Show more button in search results is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_SURVEYS,
                        "Hide surveys",
                        "Surveys are hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_TICKET_SHELF,
                        "Hide ticket shelf",
                        "Ticket shelf is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_UPLOAD_TIME,
                        "Hide upload time",
                        "Upload time is hidden in feed and search results."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_VIDEO_RECOMMENDATION_LABELS,
                        "Hide video recommendation labels",
                        "'People also watched' and 'You might also like' labels in search results are hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_VIEW_COUNT,
                        "Hide view count",
                        "View count is hidden in feed and search results."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_VISUAL_SPACER,
                        "Hide visual spacer",
                        "Visual spacer is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_YOU_MAY_LIKE_SECTION,
                        "Hide 'You may like' section",
                        "'You may like' section is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_YOUTUBE_DOODLES,
                        "Hide YouTube Doodles",
                        "YouTube Doodles animation on the logo is hidden.")
        };
    }

    private Entry[] feedChannelEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_FEED_ENABLE_CHANNEL_TAB_FILTER,
                        "Enable channel tab filter",
                        "Enable filtering channel tabs by name."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_COMMUNITY_BUTTON,
                        "Hide Community button",
                        "Community button is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_FOR_YOU_SHELF,
                        "Hide 'For You' shelf",
                        "'For You' shelf is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_JOIN_BUTTON,
                        "Hide Join button",
                        "Join button is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_LINKS_PREVIEW,
                        "Hide links preview",
                        "Links preview is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_MEMBERS_SHELF,
                        "Hide members shelf",
                        "Members shelf is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_STORE_BUTTON,
                        "Hide Store button",
                        "Store button is hidden."),
                new Entry(AppForgeSettings.KEY_FEED_HIDE_CHANNEL_SUBSCRIBE_BUTTON,
                        "Hide Subscribe button",
                        "Subscribe button is hidden.")
        };
    }

    private Entry[] feedFilterBarEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_FEED_FILTER_BAR_HIDE_IN_FEEDS,
                        "Hide in feeds",
                        "Hidden in feeds."),
                new Entry(AppForgeSettings.KEY_FEED_FILTER_BAR_HIDE_IN_RELATED_VIDEOS,
                        "Hide in related videos",
                        "Hidden in related videos."),
                new Entry(AppForgeSettings.KEY_FEED_FILTER_BAR_HIDE_IN_SEARCH_RESULTS,
                        "Hide in search results",
                        "Hidden in search results."),
                new Entry(AppForgeSettings.KEY_FEED_FILTER_BAR_HIDE_IN_WATCH_HISTORY,
                        "Hide in watch history",
                        "Hidden in watch history.")
        };
    }

    private Entry[] feedKeywordEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_FEED_KEYWORD_HIDE_HOME,
                        "Hide Home videos by keywords",
                        "Videos in the Home tab are filtered by keywords."),
                new Entry(AppForgeSettings.KEY_FEED_KEYWORD_HIDE_SUBSCRIPTIONS,
                        "Hide Subscriptions videos by keywords",
                        "Videos in the Subscriptions tab are filtered by keywords."),
                new Entry(AppForgeSettings.KEY_FEED_KEYWORD_HIDE_SEARCH,
                        "Hide search results by keywords",
                        "Search results are filtered by keywords."),
                new Entry(AppForgeSettings.KEY_FEED_KEYWORD_LIST,
                        "Keywords to hide",
                        "Keywords and phrases to hide, separated by new lines"),
                new Entry(AppForgeSettings.KEY_FEED_KEYWORD_MATCH_WHOLE_WORDS,
                        "Match whole words",
                        "Match only whole words in video titles and channel names. Surrounding a keyword/phrase with double-quotes also requires whole-word matching.")
        };
    }

    private Entry[] diagnosticsEntries() {
        return new Entry[] {
                new Entry(AppForgeSettings.KEY_CLONE_CRASH_LOG,
                        "Clone crash log",
                        "Write startup, lifecycle and crash logs to Download/AppForge/AppForge-clone-start.txt.")
        };
    }

    private static String summary(int count, String noun) {
        return count + " " + noun + (count == 1 ? "" : "s");
    }

    private GradientDrawable cardDrawable(int fill, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(CARD_RADIUS_DP));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private LinearLayout.LayoutParams marginParams(int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(topDp);
        return params;
    }

    private static boolean isLight(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        return (r * 299 + g * 587 + b * 114) / 1000 >= 160;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
