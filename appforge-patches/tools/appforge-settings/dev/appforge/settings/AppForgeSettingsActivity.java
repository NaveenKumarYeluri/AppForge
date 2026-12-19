package dev.appforge.settings;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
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

import java.util.ArrayList;
import java.util.List;

/**
 * In-app AppForge settings page. Built entirely with framework widgets so the
 * patch needs no compiled resources or aapt2 on the phone.
 */
public class AppForgeSettingsActivity extends Activity {

    private static final int BG = 0xFF121212;
    private static final int CARD = 0xFF1E1E1E;
    private static final int TEXT = 0xFFF1F1F1;
    private static final int SUBTEXT = 0xFFAAAAAA;
    private static final int ACCENT = 0xFF3EA6FF;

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
        setTheme(android.R.style.Theme_Material);
        super.onCreate(savedInstanceState);
        AppForgeSettings.install(this);
        setTitle("AppForge Settings");
        if (getActionBar() != null) {
            getActionBar().setDisplayHomeAsUpEnabled(true);
            getActionBar().setBackgroundDrawable(new ColorDrawable(0xFF0F0F0F));
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(16), dp(16), dp(28));

        TextView header = new TextView(this);
        header.setText("AppForge Settings");
        header.setTextColor(TEXT);
        header.setTextSize(22f);
        header.setPadding(dp(4), 0, dp(4), dp(4));
        content.addView(header);

        TextView intro = new TextView(this);
        intro.setText("Runtime controls for patches applied to this build. Changes apply immediately.");
        intro.setTextColor(SUBTEXT);
        intro.setTextSize(13f);
        intro.setPadding(dp(4), 0, dp(4), dp(14));
        content.addView(intro);

        boolean anySection = false;

        anySection |= addSection(content, "Ads", new Entry[] {
                new Entry(AppForgeSettings.KEY_HIDE_ADS_VIDEO,
                        "In-stream video ads",
                        "Block ads played before or during a video."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_FEED,
                        "Feed & sponsored cards",
                        "Hide promoted posts in the home and search feeds."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_SHORTS,
                        "Shorts ads",
                        "Block ads inserted between Shorts."),
                new Entry(AppForgeSettings.KEY_HIDE_ADS_OVERLAY,
                        "Banner & overlay ads",
                        "Hide banners shown over the player.")
        });

        boolean playback = addSection(content, "Playback", new Entry[] {
                new Entry(AppForgeSettings.KEY_FIX_VIDEO_PLAYBACK,
                        "Fix video playback",
                        "Fetch spoofed video streams and disable SABR so videos play past 60 seconds."),
                new Entry(AppForgeSettings.KEY_BACKGROUND_PLAYBACK,
                        "Background playback",
                        "Keep audio playing when YouTube is minimized or the screen is off."),
                new Entry(AppForgeSettings.KEY_SPOOF_APP_VERSION,
                        "Spoof app version",
                        "Report an older client version in the player request."),
                new Entry(AppForgeSettings.KEY_DISABLE_HAPTIC_FEEDBACK,
                        "Disable haptic feedback",
                        "Turn off vibration feedback for seek, scrub, markers and zoom."),
                new Entry(AppForgeSettings.KEY_DISABLE_FORCED_AUTO_CAPTIONS,
                        "Disable forced auto captions",
                        "Prevent YouTube from automatically enabling captions when a video starts.")
        });
        if (playback) {
            anySection = true;
            if (AppForgeSettings.isApplied(AppForgeSettings.KEY_SPOOF_APP_VERSION)) {
                addVersionChooser(content);
            }
        }

        anySection |= addSection(content, "Interface", new Entry[] {
                new Entry(AppForgeSettings.KEY_DOWNLOAD_BUTTON,
                        "Download button",
                        "Show the download / offline action in the video controls."),
                new Entry(AppForgeSettings.KEY_CUSTOM_THEME,
                        "Custom Theme (AMOLED Black)",
                        "Use pure black backgrounds in dark mode.")
        });

        anySection |= addSection(content, "Network", new Entry[] {
                new Entry(AppForgeSettings.KEY_DISABLE_QUIC_PROTOCOL,
                        "Disable QUIC protocol",
                        "Use HTTP/2 over TCP instead of QUIC for network requests."),
                new Entry(AppForgeSettings.KEY_OPEN_LINKS_EXTERNALLY,
                        "Open links externally",
                        "Open links in the default browser instead of YouTube's in-app Custom Tab."),
                new Entry(AppForgeSettings.KEY_DISABLE_LAYOUT_UPDATES,
                        "Disable layout updates",
                        "Block remote layout and config headers from changing the YouTube UI.")
        });

        anySection |= addSection(content, "Sharing", new Entry[] {
                new Entry(AppForgeSettings.KEY_CHANGE_SHARE_SHEET,
                        "Change share sheet",
                        "Use the system share sheet instead of YouTube's custom app list.")
        });

        anySection |= addSection(content, "Shorts", new Entry[] {
                new Entry(AppForgeSettings.KEY_DISABLE_RESUMING_SHORTS_ON_STARTUP,
                        "Disable resuming Shorts on startup",
                        "Open the normal home feed instead of resuming the Shorts player on launch.")
        });

        anySection |= addSection(content, "Diagnostics", new Entry[] {
                new Entry(AppForgeSettings.KEY_CLONE_CRASH_LOG,
                        "Clone crash log",
                        "Write startup, lifecycle and crash logs to Download/AppForge/AppForge-clone-start.txt.")
        });

        if (!anySection) {
            TextView empty = new TextView(this);
            empty.setText("No patches in this build expose runtime settings.");
            empty.setTextColor(SUBTEXT);
            empty.setTextSize(14f);
            empty.setPadding(dp(4), dp(8), dp(4), dp(8));
            content.addView(empty);
        }

        TextView footer = new TextView(this);
        footer.setText("AppForge runtime settings");
        footer.setTextColor(0xFF777777);
        footer.setTextSize(11f);
        footer.setPadding(dp(4), dp(20), dp(4), 0);
        content.addView(footer);

        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private boolean addSection(LinearLayout parent, String title, Entry[] entries) {
        List<Entry> visible = new ArrayList<Entry>();
        for (Entry entry : entries) {
            if (AppForgeSettings.isApplied(entry.key)) visible.add(entry);
        }
        if (visible.isEmpty()) return false;

        TextView sectionTitle = new TextView(this);
        sectionTitle.setText(title.toUpperCase());
        sectionTitle.setTextColor(ACCENT);
        sectionTitle.setTextSize(12f);
        sectionTitle.setPadding(dp(4), dp(18), dp(4), dp(6));
        parent.addView(sectionTitle);

        for (final Entry entry : visible) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(CARD);
            row.setPadding(dp(14), dp(12), dp(10), dp(12));

            LinearLayout labels = new LinearLayout(this);
            labels.setOrientation(LinearLayout.VERTICAL);
            labels.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView titleView = new TextView(this);
            titleView.setText(entry.title);
            titleView.setTextColor(TEXT);
            titleView.setTextSize(16f);
            labels.addView(titleView);

            TextView descView = new TextView(this);
            descView.setText(entry.description);
            descView.setTextColor(SUBTEXT);
            descView.setTextSize(12f);
            descView.setPadding(0, dp(2), dp(8), 0);
            labels.addView(descView);
            row.addView(labels);

            final Switch toggle = new Switch(this);
            toggle.setChecked(AppForgeSettings.isEnabled(this, entry.key, true));
            toggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    AppForgeSettings.setEnabled(AppForgeSettingsActivity.this, entry.key, isChecked);
                }
            });
            row.addView(toggle);
            parent.addView(row, cardParams());
        }
        return true;
    }

    private void addVersionChooser(LinearLayout parent) {
        TextView label = new TextView(this);
        label.setText("Spoofed version");
        label.setTextColor(SUBTEXT);
        label.setTextSize(12f);
        label.setPadding(dp(18), dp(10), dp(4), dp(4));
        parent.addView(label);

        final String[] versions = {"19.01.34", "19.26.42", "19.33.37", "20.40.45"};
        String current = AppForgeSettings.getString(
                AppForgeSettings.KEY_SPOOF_APP_VERSION_TARGET, "20.40.45");

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(CARD);
        box.setPadding(dp(10), dp(6), dp(10), dp(6));

        final RadioGroup group = new RadioGroup(this);
        for (String version : versions) {
            RadioButton radio = new RadioButton(this);
            radio.setId(View.generateViewId());
            radio.setText(version);
            radio.setTextColor(TEXT);
            radio.setTextSize(15f);
            radio.setTag(version);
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
        parent.addView(box, cardParams());
    }

    private LinearLayout.LayoutParams cardParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(6);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
