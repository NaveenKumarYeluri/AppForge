# Known Issues

Use this template when adding an issue:

```md
### Issue: Short title
- Build/theme/device:
- Steps:
- Expected:
- Actual:
- Evidence:
- Status: Open | In progress | Fixed in <commit/bundle>
```

## Open

### You tab / top-bar inset after returning from YouTube Settings
- Status: **Fixed** in `ea178aa` (verified Android 9, re-dispatch window insets on resume).
- Note: stock YouTube 21.23.483 on the same Android 9 device also reproduced the
  shifted toolbar, so this is a YouTube-side bug worked around at runtime.

### Playback stops around 1 minute
- Status: **Fixed** in `ea178aa` / `1.9.20-patches5`.
- Fix: IOS_PRODUCER is now primary spoof client (visionOS fallback); send
  visitorData/userAgent; skip app `X-GOOG-API-FORMAT-VERSION` header; validate
  media URLs before accepting response. Verified Android 9 >2 minutes, zero
  `rc.403` errors.

### Downloads row in original YouTube Settings shows only icon, no text
- Build/theme/device: patches5, Chandan White and Default White, Android 9.
- Steps: You → Settings → scroll below "Data saving".
- Expected: icon + "Downloads" row like stock YouTube.
- Actual: clickable row has only ImageView; no TextView/text pixels (row height
  863–1025 at y; icon x66–113/y914–973); gap is blank white.
- Evidence: `dumpsys activity top` / UI XML row `[0,863][1080,1025]` contains
  only ImageView `[54,908][126,980]`; stock 21.23.483 shows "Downloads".
- Note: repro also with Default White stock theme, so not caused by custom
  colour chunk. Determine if logged-out/clone state removes the title; otherwise
  add runtime fallback TextView (or resource fix) in YouTube Settings.
- Status: Open

### AppForge Settings toolbar gear icon is grey instead of black/dark
- Build/theme/device: patches5, custom light theme, Android 9.
- Actual: injected toolbar icon in YouTube Settings top-right is `#757575`;
  other icons/back arrow are theme text colour (`#2A1414` in Kumkum White).
- Evidence: `AppForgeSettings.loadYouTubeSettingsIcon()` loads
  `yt_outline_gear_vd_theme_24` whose stock tint is static grey.
- Fix direction: mutate/tint drawable in `addSettingsMenu()` to theme text colour
  (or accent if desired, but match YouTube icons = dark text).
- Status: Open

### Watch-page Download button spins forever
- Build/theme/device: patches5, Android 9.
- Steps: play any video → tap "Download" after Share in action bar.
- Expected: either working download or no broken button.
- Actual: spinner/loading indefinitely; stock action appears even after removing
  the incomplete AppForge Download Button patch.
- Evidence: watch action bar accessibility node `Download [834,904][957,1048]
  click=false`; settings row also present.
- Fix direction: hide/disable the stock Download action at runtime (e.g., in
  `AppForgeTheme` UI pass) or patch its visibility gate off.
- Status: Open

### Shorts shelf icon missing on Home feed
- Build/theme/device: patches5, custom light theme, Android 9.
- Steps: Home → scroll until "Shorts" shelf header.
- Expected: Shorts logo icon left of "Shorts".
- Actual: only "Shorts" text; icon pixels all white/invisible.
- Evidence: `dumpsys activity top` shows header `gne` item with ImageView
  `[48,24][156,132]` (108×108 px) at x48..156, y header+24..132; screenshot
  region is pure white. Text host `[192,45][353,111]`.
- Fix direction: identify drawable/tint; probably runtime-tint or resource
  override to accent so the logo is visible (or use stock red).
- Status: Open

### Shorts shelf header 3-dot menu spins forever
- Build/theme/device: patches5, Android 9.
- Steps: Home → Shorts shelf header → tap 3-dot at right (x≈996, header y+42..114).
- Expected: bottom-sheet menu items.
- Actual: dimmed screen with bottom sheet (`MenuSheetDialogFragment`,
  `FrameLayout 0,0-1080,276`) showing only accent loading spinner; never lists
  items. OCR sees nothing in sheet.
- Evidence: fragment dump shows `MenuSheetDialogFragment` with argument bundle
  `MENU_BOTTOM_SHEET_FRAGMENT_KEY=...protoparsers`; no AppForgeSpoof request
  logged during tap; bottom-sheet pixel colors: surface `(255,243,241)`, spinner
  accent `(179,38,30)`.
- Note: Shorts player's own top-right 3-dot menu (Description/Clear Screen/
  Captions/Quality/Report/Send feedback) works fine on the same device.
- Fix direction: determine why MenuSheetDialogFragment stays loading (menu
  endpoint/request or theme/resource?); inspect endpoint logs/request paths.
- Status: Open

### Community post Subscribe button is black text on white (not accent)
- Build/theme/device: patches5, Kumkum White (accent crimson), Android 9.
- Steps: Home feed → community post card (e.g. T-Series Telugu) → header
  "Subscribe".
- Expected: accent-styled Subscribe button/text per requirement.
- Actual: plain black `#0F0F0F` text at `[639,1333][798,1360]` on white #FFFFFF
  background; no accent pixels.
- Fix direction: runtime UI pass tint dark TextViews labelled "Subscribe" with
  accent text (skip white-text buttons such as watch page), or find resource
  used by community post button.
- Status: Open

### Home filter chips and Explore/sidebar button do not use accent
- Build/theme/device: patches5, custom theme, Android 9.
- Steps: Home feed top filter bar (`RecyclerView` content-desc "filters").
- Expected: selected filter chip accent-filled; unselected chips/Explore pill
  follow theme; Explore sidebar icon accent.
- Actual: selected "All" chip background = theme text color
  `#2A1414` (not accent `#B3261E`); unselected chip/Explore background = stock
  `#F2F2F2` (5% black); Explore ImageView icon = stock black `#0F0F0F`.
- Evidence: selected chip drawable `res/SYI.xml` -> `?attr/ytInvertedBackground`
  -> `yt_sys_color_baseline_*_inverted_background` (currently mapped to text);
  unselected/Explore drawable -> `?attr/ytAdditiveBackground` -> stock
  `baseline_transparent_blackpure_alpha5`; Explore vector `res/uys.xml` tint
  `colorControlNormal`.
- Fix direction: map `*_inverted_background` and explicit buildOverrides
  inverted entries to **accent**; map `*_additive_background` (and
  `yt_chip_background_light/dark`) to subtle accent tint; tint Explore Menu
  ImageView accent at runtime (or override relevant color role carefully).
- Status: Open

### Location resets to US
- Status: External/stock YouTube + microG `SetClientSettingCommand: Failed to
  update client setting: I18N_REGION` occurs even with Default White stock theme
  and all AppForge toggles disabled. Not caused by theme engine; no robust
  workaround found.

## Fixed / Regression history

- `249b6d0` dark video title transient accent (yt_black3 -> text) and baseline
  light/dark styles + PivotBar hook.
- `ea178aa` You-tab inset shift after returning from YouTube Settings; playback
  PO-token cap via IOS_PRODUCER; status bar icon polarity during playback.
- `8690310` flat AppForge Settings layout, accent Subscribe/PivotBar, share
  sheet default off, removed incomplete Download Button patch.
