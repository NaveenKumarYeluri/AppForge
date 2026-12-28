# Theme and Colour Notes

## Theme model

- Default theme: **Chandan White** (`#FFFFFF` background, `#E07B00` accent).
- **Default White / Default Dark**: stock YouTube themes, `mnc = 0`, no injected
  colour chunk, and stock themes skip the drawable remapper.
- Custom normal themes: white, black or grey background with an Indian accent.
- Material You themes: API 31+ only; dynamic colours resolved at runtime.

## Colour-role overrides in `ThemeCatalog.kt`

Light themes (`buildOverrides`):

- `yt_white1..4` -> background (`bg`).
- `yt_black1`, `material_grey_850/900`, raw baseline `black0..4` -> **text/bg
  neutrally** (no longer accent: these roles are also used by default profile
  placeholders, image placeholders and neutral icons). Subscribe buttons get
  filled accent backgrounds at runtime instead.
- `yt_black0/2/3/4`, baseline black0/2/3/4 -> **text**.
- `yt_black1_opacity95/98` -> text with alpha (keeps body text neutral).
- `yt_light_blue`, `yt_dark_blue`, `yt_material_blue_500`, `call_to_action`,
  `suggested_action` and their baseline aliases -> accent.
- `yt_sys_color_baseline_*_inverted_background` -> **accent** (selected Home
  filter chips and filled inverted controls).
- `yt_sys_color_baseline_*_additive_background` and `yt_chip_background_*` ->
  subtle accent tint (`blend(accent, bg, 0.12f)`), used by unselected chips and
  the Explore/sidebar pill.

Pattern matching (`colorForResource`):

- `*_call_to_action*` -> accent / accentInverse.
- `*_suggested_action*` -> accent / accentInverse.
- `*_menu_background` / `*_raised_background` -> surface.
- `*_inverted_background` -> accent.
- `*_text_secondary` -> subtle.
- `*_default_base_background` -> bg.

Dark themes mirror polarity: `yt_black*` backgrounds -> `bg`, `yt_white*` text ->
`text`, accent stays accent.

## Drawable paint remap

`ThemePatch.injectHardcodedColorHook` hooks custom `Drawable.onBoundsChange`
`Paint.setColor()` calls into `AppForgeTheme.remapPaintedColor()`:

- Stock themes: return colour unchanged.
- Light custom themes:
  - near-white (luminance >= 232) -> `yt_white1` (background family);
  - opaque/translucent near-black/neutral (luminance < 56) -> `yt_black4`
    (neutral text colour, alpha preserved) — do NOT map opaque dark drawables to
    accent globally; that tinted profile/image placeholders and other neutral
    drawables accent. Fill buttons from themed resources / runtime Subscribe
    pass instead.
- Only near-neutral colours are remapped (max-min <= 10) so coloured artwork is
  untouched. Dark custom themes map light neutral (>=232) to `yt_black2`
  background and dark neutral (<56) to `yt_white1` text so action/menu icons
  stay visible.

## Runtime dark-theme remap details

- Active palette cache: `updateActivePalette` stores bg/text/accent/subtle and
  `ACTIVE_DARK_CUSTOM` from `applyToActivity`/`applyToContext`.
- `beforeTextDrawableDraw` remaps Litho TextDrawable layout paint, mutable
  ForegroundColorSpans and ColorStateList; if the `f` CharSequence field is
  absent it falls back to `Layout.getText()`. Dark saturated text maps to theme
  text; palette links (`#065FD4` / blue luminance >=55) map to accent while dark
  navy body text (`#071739`, luminance <55) maps to theme text.
- `remapDarkTextView` updates mutable/rebuilt ForegroundColorSpans, the existing
  `tv.getLayout().getPaint()` color/filter as well as `tv.getPaint()`, and tints
  monochrome dark `ImageSpan` bitmaps (YouTube stats/count values are bitmap
  spans) with `SRC_IN` theme text. A follow-up UI pass is scheduled
  (`UI_PASS_CHANGED` / `scheduleUiFollowup`) when a remap changes a view so
  late event-driven updates settle.
- `remapDarkImageView` remaps image tint lists / drawable color filters and
  applies a theme text/accent `SRC_IN` filter to action icons (Share, Like,
  Dislike, More actions, comment Like/Dislike/Reply, Action menu, search,
  notifications, etc.) so dark stock icons stay visible.
- `stylePlaylistEntryBar` normalizes YouTube's video-derived Mix/next playlist
  entry bar (`playlist_entry_point_bar`, `thumbnail_notification_bar`) to the
  active theme background with a background drawable `SRC_IN` color filter,
  replacing light `#D4D9E1`/`#E1DBD4` bars on dark themes.
- Theme list order in `ThemeCatalog` is stock -> white -> black -> grey ->
  Material You; theme IDs/selectors and ARSC chunks are unchanged.
- Subscribe action matching uses `isSubscribeActionDescription` (whole word
  `subscribe` with letter/digit boundaries) so channel rows like
  `45.3K subscribers` are not accent-styled. Subscribe containers save their
  original background and `restoreSubscribeContainer` restores it when a
  recycled view no longer matches.

- Default profile/channel avatar `VectorDrawable`s on ImageViews whose
  content-description starts with `Go to channel` are color-filtered to a
  neutral text/background blend via the **drawable itself** (not the ImageView)
  so default person-circle avatars never show accent and loaded bitmap avatars
  are never tinted/held back. The Shorts shelf logo tint heuristic is restricted
  to unlabeled Shorts header rows (empty content-description, parent height
  <=190px) so labeled channel avatar rows (204px tall) are never replaced with
  the Shorts logo.
- Thumbnail/image placeholder backgrounds of class `uhe` whose color field
  equals the active accent are color-filtered to a neutral placeholder tint
  (clear filter when colour is non-accent so translucent scrims stay scrims).
- Watch Subscribe is a Litho `ComponentHost`: `styleSubscribeContainer` matches
  clickable containers whose content-description contains `Subscribe`, and
  `recolorSubscribeHostBackground` tints the mounted background drawable
  (full-button bounds, e.g. `gng` 233x96) with `SRC_IN` accent color filter so
  the whole pill is accent and no stock dark border remains behind the inner
  TextDrawable accent pill. `beforeTextDrawableDraw` still draws the accent pill
  around the white Subscribe text and preserves touch spans.

Watch out: `yt_black3` must stay `text`; mapping it to accent caused the video
title to briefly flash accent before turning dark.

## Resource inspection

Use `aapt2 dump resources <base.apk>` (UTF-16 output on Windows PowerShell) and
`aapt2 dump xmltree <base.apk> --file <res/file.xml>` to find drawable/attr
mappings. `yt_sys_color_baseline_*` and shape drawables often reference theme
attrs like `ytInvertedBackground`, `ytAdditiveBackground`, `ytCallToAction`,
`ytStaticGrey`, `ytStaticBrandWhite`, `colorControlNormal`.

Useful resource facts for UI fixes:

- Filter chip selected background: `res/SYI.xml` -> `?attr/ytInvertedBackground`
  -> `yt_sys_color_baseline_*_inverted_background`.
- Filter chip unselected / Explore pill background: `res/iDA.xml`, `res/t7m.xml`
  -> `?attr/ytAdditiveBackground` -> `yt_sys_color_baseline_*_additive_background`.
- Explore sidebar button icon: `res/uys.xml` with `android:tint = colorControlNormal`.
- Shorts shelf header icon is an `ImageView` (108x108 px on 480dpi) inside the
  Home feed `gne` item; currently draws white/invisible in custom light themes.
- AppForge Settings toolbar icon is loaded in `AppForgeSettings.loadYouTubeSettingsIcon()`
  from `yt_outline_gear_vd_theme_24`, whose stock tint is grey; tint it to theme
  text in `addSettingsMenu()`.

## Rules of thumb

- Backgrounds stay pure white/black/grey for normal themes.
- Accent goes on buttons, filled/selected controls, selected nav, selected filter
  chips, active switches/radios, and accent actions.
- Never put accent on settings page backgrounds or the back arrow.
- Keep text/body colours neutral (text or subtle); preserve alpha for scrims.
- Re-test both a custom theme (Chandan White) and Default White/Dark after
  changing mappings.
