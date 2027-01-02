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

### Android 9/16 watch/comments UI follow-up 4 (`patches41`)
- Build/theme/device: `1.9.20-patches41` (`4cbae2f`), Sindoor Black,
  Android 9 OPPO CPH1859 (`test-2123-final20`).
- Issues fixed:
  1. **Unresponsive app / missing player controls**: root cause was a
     self-sustaining UI pass loop at 80 ms intervals. Removed follow-up pass
     flags from idempotent text/icon/filter/avatar/surface/glyph updates,
     capped consecutive follow-up passes (12), raised the stable-pass interval
     to 1200 ms and capped carousel-dot reapplication. Verified paused watch
     CPU 3.8% and comments CPU 2.2% (`/proc/<pid>/stat` delta), and
     play/pause/previous/next/minimize/more/seek controls render and respond.
  2. **Random/inconsistent icons (e.g. Report changing icons)**: removed
     time-based generic/link glyph fallbacks; row labels are now scoped to the
     nearest row and glyph types are signature-cached per ImageView; unknown
     icons are left stock instead of receiving random icons. Fallback glyphs
     are scaled to 0.90 (stock-matched size). Like/Dislike use matching
     outline thumbs-up/down glyphs (symmetric 61x57 on 72 px views, no
     selected-looking fill or clipping); Report consistently uses the flag
     glyph; comment expand uses the chevron; Share sheet copy/quick-share/more
     and player menu captions/ambient/stable-volume/VR fallback glyphs remain.
  3. **Comment/community profile pic white square** (`Visit the Community`
     row): community/channel/profile ancestor avatars are now detected as
     avatars; uniform white-square foreground/background/drawable/parent
     placeholders are neutralized even when not filterable vector classes.
     Verified the row renders its colored avatar with no white block.
  4. **Carousel/comment-header dots, channel avatar, share icon circular
     clipping** retained from the verified fixes and rechecked on `final20`.
- Notes: `1.9.20-patches41` supersedes `patches40`; Manager APK remains
  `1.9.20`. Theme support stays enabled after final Android 9 verification.
  Android 16 still needs Manager -> Check patch updates -> re-patch/reinstall
  before verification.
- Status: **Fixed in `4cbae2f` / `1.9.20-patches41` (Android 9 verified
  `test-2123-final20`; Gradle `test jar` passes; release bundle verified via
  downloaded `appforge-patch-bundle.jar` -> `patch-bundle.json`
  `bundleVersion: 1.9.20-patches41`)**.

### Android 9/16 watch UI follow-up 3 (remaining `patches39` issues)
- Build/theme/device: `1.9.20-patches40` (`bf0d212`), Sindoor Black,
  Android 9 OPPO CPH1859 (`test-2123-final6`).
- Remaining issues reported on `patches39` fixed:
  1. **Live/channel profile avatar still white**: avatar placeholder handling
     no longer depends on a single `VectorDrawable` branch; light
     placeholder circles/drawables and parent host backgrounds/mounted
     drawables are detected on avatar-only images and neutralized, while
     real channel images load normally and nav/player icons are excluded
     from placeholder/avatar neutralization.
  2. **Only Like and Download icons visible**: expanded row-label lookup to
     include the icon's own content description, ancestor descriptions,
     host TextDrawable text and multiple label candidates; labels now map
     Like/Dislike/Share/More/Save/Report/Captions/Videos/About/social
     links/etc.; failed, opaque white/black plate and null-drawable icon
     placeholders install a visible fallback glyph immediately instead of
     staying blank/dim/dark.
  3. **Comment borders appearing with scroll delay**: scroll-aware UI pass
     throttle reduced to 80 ms with a pending pass for the last scroll frame,
     plus idle backoff (600 ms after two unchanged passes) and scroll/layout
     wakeups; idle CPU stays 0% while comments style promptly during scroll.
  4. **White heart symbol**: heart labels are tinted with the theme accent
     (ImageView label/description and standalone heart TextDrawable/TextView).
  5. **Description border/bg narrower than stats boxes**: expanded Description
     text card outline is drawn on its parent item with dynamic screen-margin
     insets (and saved/restored padding so layout width is unchanged), so its
     left/right edges align with the Likes/Views/Date stat boxes. Relative
     dates (`9h ago`, `1d ago`, `Streamed ...`) now also get stat boxes.
  6. **Captions black square**: white/black opaque plate and blank Elements
     drawables on icon rows (Captions/Ambient/etc.) are replaced with the
     labelled fallback glyph instead of remaining a square; label lookup
     checks all text candidates on the row.
  7. **Dotted-circle `990` chip icon**: numeric description-chip labels map to
     a visible stats glyph; hashes/social/topic chips map to hashtag/link
     glyphs; unknown description-panel labels get a link glyph rather than
     the old dotted-circle generic.
  8. **Date/Like white vs Views grey**: stats box text colors are normalized
     per box (values theme text white, labels theme subtle) and relative date
     boxes use the same styling.
  9. **Buttons below Subscribe (`Videos`, `About`, social/channel chips)**:
     channel tab chips (`videos`/`about`), hashtag chips and social/link
     chips resolve labels/add fallback glyphs; no squares/dotted circles.
- Notes: `1.9.20-patches40` supersedes `patches39` for the remaining issues
  above. Android 16 still needs Manager -> Check patch updates -> re-patch/
  reinstall before verification.
- Status: **Fixed in `bf0d212` / `1.9.20-patches40` (Android 9 verified
  `test-2123-final6`: live avatar loads/neutralizes instead of white,
  action row Like/Dislike/Share/Download/More visible, description border
  aligned x48..1031 with stats boxes, stat values white/labels subtle,
  Videos/About/Facebook chips visible; Home and paused watch idle CPU 0% in
  `dumpsys cpuinfo`; Gradle tests pass)**.

### Android 9/16 watch UI follow-up 2 (supersedes `patches38`)
- Build/theme/device: `1.9.20-patches39`, Sindoor Black, Android 9 OPPO
  CPH1859 (`test-2123-final4`). Supersedes `patches38`, which was still being
  tested by the user after `patches38` published.
- Issues in `patches38` fixed:
  1. **Lag**: removed the duplicate throttled UI pass (preDraw pass plus
     queued pass, ~5-6 full traversals/sec) and continuous carousel-dot
     follow-up; cached drawable stats/card decisions; moved theme config
     check after throttle. Idle CPU on paused watch page dropped from ~70% to
     0.0% on Android 9.
  2. **Missing/dim Like/Dislike/Share/More action icons**: fallback glyphs
     were inheriting ImageView `imageAlpha` (40% -> `#666666` on black); reset
     imageAlpha/alpha to 255 for fallback and target icons. Action row icons
     verified white/visible.
  3. **Download button loading**: removed the scoped overlay approach; the
     stock watch Download icon ImageView is now replaced in place with the
     custom download glyph (and the stock click listener overridden). Clicking
     opens the AppForge download picker (`Download video` 1080p/720p list);
     no spinner/loading state and no overlay appearing on Home/comments/
     description.
  4. **Save/Report icons**: Elements menu placeholder drawables are detected
     by render stats (empty/opaque plate) and replaced with clean fallback
     glyphs; Save bookmark/Report flag verified white and normal-sized.
  5. **Captions/Ambient mode/Stable volume etc. black squares**: added glyph
     types for captions, ambient, volume/audio, quality, speed, night/theme,
     timer, stats, zoom, settings, pin, block, plus generic fallback, and
     reset alpha. Verified player More submenu icons (Loop, Ambient mode,
     Stable volume, Sleep timer, Watch in VR, Help & feedback) visible white.
  6. **White live/profile avatar**: avatar placeholder drawables matching a
     light placeholder (`fill>=0.45`, `white>=0.30`, `luma>=175`) are tinted
     to the neutral placeholder color while loading and the filter is cleared
     when the real image loads; avatar foreground/background/parent mount
     white blocks are neutralized. Verified live channel avatar no longer
     white.
  7. **RYD label / comments chip borders / carousel dots / Show transcript /
     description+stats+hashtag+location+input surfaces / disabled Captions
     row**: retained from previous batch; verified Show transcript border,
     description/stats/hashtag surfaces and comment input pill border on
     Android 9.
- Notes: `1.9.20-patches38` should be replaced by `patches39`; carousel-dot
  live visual still pending a video with the community carousel card; Android
  16 verification still requires updating Manager -> Check patch updates ->
  re-patch/reinstall.
- Status: **Fixed in `26da89f` / `1.9.20-patches39` (Android 9 verified
  `test-2123-final4`; Android 16 re-test pending bundle update)**.

### Android 9/16 watch UI and dark-theme follow-up batch (issues 1-18)
- Build/theme/device: `1.9.20-patches38`, Sindoor Black,
  Android 9 OPPO CPH1859 (`test-2123-final3`).
- Fixed/implemented:
  1. **Date/Views/Likes Video details icons**: stopped caching an empty
     offscreen drawable result (`0`) before the icon drawable is laid out;
     transparent/very dark icon tints are normalized to theme text and the
     icon color filter is re-applied when YouTube's Elements drawable clears
     it. All three icons verified visible (`#B8A0A0`) on Android 9.
  2. **Show transcript border**: Description panel `Show transcript` is a
     `ViewGroup` (`contentDescription="Show transcript"`), now styled as an
     outlined pill (elevated surface + border).
  3. **Likes/Views/Date display delay**: runtime UI pass throttle reduced
     400ms -> 120ms (dialog 200ms -> 80ms), follow-up pass 350ms -> 120ms.
  4. **Comments RYD label misplaced**: `bottom_ui_container` has top padding
     (status bar inset); inline RYD label now subtracts container padding so
     it sits under the watch Like pill instead of over the Comments header.
     Like-button lookup is restricted to the watch action row (upper screen,
     small action bounds).
  5. **Watch Download button**: stock Download action is visually hidden
     (alpha 0) and replaced by a custom drawn `DownloadActionView` overlay
     wired to the in-app downloader dialog/external downloader priority.
     Overlay is only shown when the watch action row Like button is in the
     same band and no engagement panel (Description/Comments) is open; it is
     removed on Home/other screens.
  6. **Menu icon squares (Report/Captions/Location/Like/Dislike/Save, expand
     buttons)**: neutral `uhe` plates no longer become white/black squares;
     small neutral ImageView plates are replaced with a non-null transparent
     background (keeps SwipeRefreshLayout internals safe);
     opaque/blank `ElementsDrawable` loading placeholders are no longer
     white-tinted and known menu rows (Report/Save/Like/Dislike/Share/
     Download/link/loop/play/more) get clean fallback glyphs. Verified
     More-sheet fallback glyphs on `test-2123-final3` (Save/Share/Report).
  7. **Comment sort chips**: Top/Newest/Topics/Timed chips get accent stroke
     borders (selected accent fill, unselected elevated surface) including
     chips whose label is only in a child TextView.
  8. **Describe the vibe / comment prompt**: outlined pill treatment plus
     arrow/content, and opaque white avatar/placeholder drawables are
     neutralized (fixes white channel/profile square).
  9. **Comments borders and carousel dots**: comments preview card, prompt
     input pill (`Share your thoughts` / dynamic `Reminds me of...`),
     full-sheet comment input, carousel/community cards and stats/date/
     hashtag/location chips get elevated surface + border; carousel dot rows
     in wide header rows are detected and drawn as active white pill +
     visible grey inactive dots.
  10. **Description surfaces**: description text card, stats cards, hashtag
      and location chips get bordered elevated surfaces; stock dark `#111`
      large surfaces are lifted to the elevated card surface in custom dark
      themes.
  11. **Disabled Captions row**: distinct elevated surface card background.
- Status: **Superseded by `1.9.20-patches39` — `patches38` had regressions
  (lag, dim action icons, Download overlay/loading, menu placeholder squares,
  white avatar placeholder) fixed in the follow-up batch above**.

### In-app video/audio downloader
- Build/theme/device: `1.9.20-patches37`, Android 9 `test-2123-dl12` /
  `test-2123-dl15` / `test-2123-dl17`.
- Implemented: AppForge replaces YouTube's Download action with its own picker
  (own click listener on the watch activity surface so the stock loading
  spinner never starts, plus the shared `OfflineVideoCommand` hook for dialog
  menu surfaces); bounded 2 MiB `Range` chunk downloads over a raw TLS socket
  bound to the same local address as the metadata request, redirect handling,
  URL refresh on 403, unbound retry and unique per-download temp folders;
  InnerTube metadata fallback `IOS_PRODUCER -> IOS -> visionOS` with valid iOS
  client fields; grouped **Video:** and **Audio Only:** radio list with
  format/quality/size; 1080p H.264+AAC MP4 on-device muxing with
  MediaExtractor/MediaMuxer (cancellation checked inside the mux loop);
  audio-only M4A AAC and WebM Opus downloads; Pause/Resume/Cancel via
  notification actions and AppForge Settings -> Downloads active rows;
  persistent download history (completed/failed/cancelled) with Open/Delete
  file/Remove/Clear history; progress/completion notifications; saves to
  `Download/AppForge`; Settings -> Downloads toggle/default quality; Manager
  Player patch option **In-app downloader**.
- Verified Android 9 (`test-2123-dl12/dl15/dl17`): 1080p H.264+AAC MP4
  from `l4hmy11Yot8` downloaded at full speed with 2 MiB Range chunks and
  saved (262,641,003 bytes); 240p MP4 muxed (25,827,813 bytes, `vide` + `soun`,
  avc1/mp4a, 709.7 s); 144p MP4 completed (17,197,352 bytes); Pause stopped
  new chunk requests, Resume continued, Cancel removed the active task and
  recorded it as Cancelled; Settings -> Downloads showed active Pause/Resume/
  Cancel rows and persisted history (OPEN/DELETE FILE/REMOVE; history IDs made
  unique across sessions in dl17); AppForge Settings category icons enlarged
  to 24sp/40dp.
- Known follow-up: video+audio is capped at 1080p H.264/AAC MP4 because
  Android 9 MediaMuxer rejects WebM VP9/Opus tracks; live/HLS-only videos are
  not supported. Playlist/Mix/related Download items in dialog windows rely on
  the shared `OfflineVideoCommand` interception. Pause is ignored while the
  on-device mux/save step is running (Cancel remains available).
- Status: **Fixed in `1.9.20-patches37` (verified Android 9; remaining
  limitations noted above)**.

### Android 9 black/grey theme follow-ups
- Build/theme/device: `1.9.20-patches37`, Sindoor Black / Chakra Grey, Android 9
  OPPO CPH1859.
- User feedback: white square placeholder boxes still appearing, some icons not
  visible, and some pics/images replaced by the accent colour.
- Fixes in this batch: dark custom themes now neutralize light-neutral `uhe`
  placeholders/image backgrounds and avatar shapes at any size (and nested
  Inset/Layer placeholders); dark action-label icon remapping covers more
  YouTube action descriptions; Shorts shelf icon replacement is restricted to
  parent rows that actually contain a "Shorts" label so unrelated images are
  not rewritten with the accent icon.
- Status: **Partially addressed in `1.9.20-patches37`; needs remaining-surface
  screenshots from the user to pin down any specific screen still showing
  white boxes/invisible icons/accent images**.

### Android 16 (YouTube 21.47.483-SECONDARY) feedback
- User feedback: download not working (device was running `patches36` with the
  old unbounded/403-prone downloader), and Home Shorts/community posts still
  visible when disabled; themes also reported.
- Fixes in this batch: publish `patches37` so the downloader fixes reach the
  Android 16 clone; added `shorts_lockup` to the Shorts feed identifiers used by
  the 21.47 component names (`shorts_lockup_cell.e`).
- Status: **Download fix and Android 9/16 watch UI batch published in
  `1.9.20-patches38`; Shorts pattern added; Android 16 bundle update and
  community-post/theme verification still open**.

### Dark/grey theme video-page sweep (watch menus, chips, Mix, live chat)
- Build/theme/device: `1.9.20-patches35` (`e8759a6`), Kumkum Grey and Chandan
  White restore, Android 9 `test-2123-final81`.
- Fixed:
  1. Watch More menu Save/Report icons: dialog foreground/background hook
     (`ThemePatch.injectDialogWindowHook` + `attachDialog`) and state-aware
     monochrome icon remap; Save/Report icons render `#F2F2F2` on Kumkum Grey.
  2. Player settings/More menu icons + Captions unavailable styling: dialog
     runtime pass and generic dark icon remap; menu glyphs readable.
  3. Expanded video details/stats icons, channel Videos/About icons and
     description/stats card surfaces: `InsetDrawable`/`LayerDrawable` surface
     normalization, `gne`/ComponentHost mount normalization, dark monochrome
     icon rendering; cards `#2B2C2F`/`#28292B` instead of `#232A38`/`#342527`.
  4. Comments sort chips selected/unselected colors and commenter profile
     default avatar: chip selection tracked from view state (selected accent
     `#EF5350` + white, unselected `#2A2B2D` + white); profile default avatar
     shows normal green/default avatar, no theme accent.
  5. Download button: intentionally hidden on watch pages because stock
     Download spins forever on microG clones (unchanged patches6 behavior).
  6. Mix playlist current-row and Mix bar after selecting another video:
     `stylePlaylistPanelItem` / `applyFlatBackground` reapply after stock
     rebinding; `stylePlaylistEntryBar` replaces the video-sampled drawable by
     own-background identity and draw-time guard; posted-video bar `#1E1F22`,
     rows `#2A2B2D`.
  7. Home Audio Dubbed icon contrast: generic dark monochrome drawable remap
     applies to the icon path; an Audio Dubbed card was not present in the test
     feed for a direct pixel capture.
  8. Live chat `SIGN IN TO CHAT` popup/VEM card: `live_chat_content`,
     `live_chat_action_panel`, VEM `InsetDrawable` and subscriber-only card are
     dark neutral `#2A2B2D` with readable `#F2F2F2` text and accent `#EF5350`
     sign-in button (`gCNeDWCI0vo` live test).
- Status: **Fixed in `e8759a6` / `1.9.20-patches35` (verified Android 9;
  Audio Dubbed direct capture still unobserved)**.

### You tab / top-bar inset after returning from YouTube Settings
- Status: **Fixed** in `ea178aa` (verified Android 9, re-dispatch window insets on resume).
- Note: stock YouTube 21.23.483 on the same Android 9 device also reproduced the
  shifted toolbar, so this is a YouTube-side bug worked around at runtime.

### Some live/VOD videos fail with "There was a problem while playing" (HLS-only spoof response)
- Reported after `patches32`: a TeluguBhaktiSongsLive "LIVE:"-titled video
  showed the player error and `YT.qoe ... fmt.noneavailable invalidStreamingData`;
  more/description and comments controls were re-tested working after the fix.
- Cause: for live streams and some VODs, IOS_PRODUCER returns a small
  HLS-only PlayerResponse (`manifest.googlevideo.com/api/manifest/hls_vari...`,
  828/869 bytes). `hasMediaUrls` accepted any `googlevideo.com` string, so the
  spoof override replaced streamingData with an HLS-only manifest that YouTube's
  model conversion exposed as audio-only/no video formats.
- Fix (`99eeb65` / `1.9.20-patches33`): `hasMediaUrls` now requires a
  playable `videoplayback` / direct media URL and rejects
  `manifest.googlevideo.com` HLS-only responses; every fallback client check
  (VisionOS, iOS, TV, Reel, VR) uses the same validation so fallback proceeds.
- Verified Android 9 (`test-2123-final32`): `C8tl0JmF6rA` rejected the 828-byte
  ios_producer HLS response, fetched VisionOS 10,698 bytes and played; live
  stream `0jJNfovfFqs` fetched VisionOS 11,129 bytes and played; `dQw6...`
  still plays via IOS_PRODUCER; more/description sheet and comments sheet open
  normally.
- Status: **Fixed in `99eeb65` / `1.9.20-patches33` (verified Android 9)**

### Playback stops around 1 minute
- Status: **Fixed** in `ea178aa` / `1.9.20-patches5`.
- Fix: IOS_PRODUCER is now primary spoof client (visionOS fallback); send
  visitorData/userAgent; skip app `X-GOOG-API-FORMAT-VERSION` header; validate
  media URLs before accepting response. Verified Android 9 >2 minutes, zero
  `rc.403` errors.

### Downloads row in original YouTube Settings shows only text/title missing
- Status: **Fixed** in `7f0eaef` / `1.9.20-patches6`.
- Cause: the cloned Settings preference row contains an existing title view
  with stale/invisible content, so simply checking for a missing TextView was
  insufficient.
- Fix: runtime YouTube Settings row pass detects the row after "Data saving",
  sets its title to "Downloads", and normalizes its text colour/visibility to
  the sibling row style. Verified Android 9 (ui13).

### AppForge Settings toolbar gear icon is grey instead of black/dark
- Status: **Fixed** in `7f0eaef` / `1.9.20-patches6`.
- Fix: `AppForgeSettings.addSettingsMenu()` tints the loaded gear drawable with
  the active theme text colour (`SRC_IN`). Verified Android 9.

### Watch-page Download button spins forever
- Status: **Fixed** in `7f0eaef` / `1.9.20-patches6` (hidden on watch pages).
- Fix: runtime UI pass hides the stock watch action whose content-description is
  "Download" (skipped on YouTube Settings so the Downloads row remains).
  Verified Android 9: watch action bar Download slot is blank/uniform background.

### Shorts shelf icon missing on Home feed
- Status: **Fixed** in `7f0eaef` / `1.9.20-patches6`.
- Cause/fix: the Litho header ImageView drew a white/invisible drawable under
  custom themes. Runtime pass detects the 108px header ImageView next to the
  trailing 3-dot slot and replaces it with a YouTube Shorts drawable tinted
  with the theme accent. Verified Android 9: 4347 accent pixels in icon box.

### Shorts shelf header 3-dot menu spins forever
- Build/theme/device: patches5/6, Android 9.
- Steps: Home → Shorts shelf header → tap 3-dot at right (x≈996, header y+42..114).
- Expected: bottom-sheet menu items (e.g. hide shelf/not interested).
- Actual: dimmed screen with small empty bottom sheet (`MenuSheetDialogFragment`,
  `FrameLayout 0,0-1080,276`) and accent loading indicator; no menu text appears.
- Evidence: fragment dump shows `MenuSheetDialogFragment` with argument bundle
  `MENU_BOTTOM_SHEET_FRAGMENT_KEY=...protoparsers`. Tapping while clear logcat
  produced no `AppForgeSpoof` request path (only `log_event` later); one run
  showed microG Cast/framework errors (`com.google.android.gms.cast.framework`
  / service 161) delayed after opening. Shorts player's own top-right 3-dot menu
  works fine.
- Deeper checks (2026-12-21): reproduced identically under stock **Default
  White** theme (white sheet + stock blue spinner), so not custom-theme related;
  reproduced with **Disable layout updates OFF**, so not that patch. Base APK
  21.23.485 classes are obfuscated (`Larjh;` = MenuBottomSheetDialogFragment,
  `Larjp;` = BaseBottomSheetDialogFragment); sheet uses `Larkk` content view.
- Attempted runtime workaround hiding the dead trailing ImageView in the Shorts
  header failed: mutating a ComponentHost child caused remount to reset/hide the
  left Shorts logo too; reverted (Shelf logo fix from patches6 remains).
- Fix (`693168c` / `1.9.20-patches12`): `FeedPatch.hookMenuEmptySheet` hooks
  `BaseBottomSheetDialogFragment`'s content-view creator; `AppForgeFeed.
  handleMenuSheetRoot` checks the returned view tree after 300 ms and dismisses
  the dialog when no `ListView`/`RecyclerView` menu content exists (the
  spinner-only empty-menu path). Populated action menus are left untouched.
- Verified Android 9 (`test-2123-known6`): normal `MenuBottomSheetDialogFragment`
  video action menu still displays its items with no `Dismissed empty menu
  sheet` log; verified no `VerifyError`/crash. The current logged-out feed no
  longer shows the Shorts shelf header, so the empty-header path itself was not
  re-triggered on device.
- Status: **Fixed** in `693168c` / `1.9.20-patches12`

### Community post Subscribe link/button is black text on white (not accent)
- Build/theme/device: patches6, Kumkum White (accent crimson), Android 9; reproduced
  on `test-2123-final15` with Chandan White (accent saffron) on Home feed
  community post card `MADHU BABU` Subscribe (OCR box `509,348-678,381`).
- Steps: Home feed → community post card → header "Subscribe" next to channel
  name.
- Expected: accent-styled Subscribe action.
- Actual before fix: plain dark `#0F0F0F` text `(15,15,15)` on white; no accent
  pixels. Home feed is rendered by Litho `ComponentHost` nodes; no TextView for
  this Subscribe link (runtime TextView pass cannot reach it). View dump showed
  the community post header `com.facebook.litho.ComponentHost` bounds
  `36,156-1032,221` without TextView children.
- Deeper checks (2026-12-21): forcing a fresh mapped theme rebuild after config
  update did NOT change the black Subscribe text, so not just stale theme-attr
  caching. The card is drawn by Litho `TextDrawable` (`Lgyb` on 21.23.485) whose
  `Layout` TextPaint/ColorStateList uses the neutral text color `#0F0F0F`.
- Fix (`f8f3be9` / `1.9.20-patches29`): the earlier `30f257f` pass recolored
  community-post Subscribe text to accent on white; replaced with filled button
  styling matching other Subscribe buttons: `ThemePatch.injectTextDrawableDrawHook`
  hooks the Litho TextDrawable draw(Canvas) entry and
  `AppForgeTheme.beforeTextDrawableDraw` draws an accent rounded-pill background
  with padding behind the Subscribe text and switches the Layout TextPaint /
  ForegroundColorSpans to white, preserving the original drawable and clickable
  touch spans. Normal TextView Subscribe buttons are runtime-styled with an
  accent rounded background and white text. Neutral `yt_black1` /
  `material_grey_850/900` / raw baseline `black1` and opaque dark custom
  drawable remaps were changed from accent to neutral so profile/image
  placeholders no longer turn accent.
- Verified Android 9 (`test-2123-final22` / `final23`, `f8f3be9` /
  `1.9.20-patches29`): community-post Litho Subscribe pill contained 9,954
  accent + 9,067 white pixels and 0 dark pixels; watch Subscribe box contained
  18,309 accent pixels + 10,592 white pixels, but a stock dark border remained
  around the inner accent pill.
- Follow-up fix (`276fe3b` / `1.9.20-patches30`): watch Subscribe is a Litho
  `ComponentHost` whose background mount drawable (`gng`, bounds 233x96) draws
  the stock dark pill; `styleSubscribeContainer` now styles clickable Subscribe
  containers and `recolorSubscribeHostBackground` tints that mounted background
  drawable to the accent with `SRC_IN` color filter. Default channel avatar
  `VectorDrawable`s (`Go to channel`) and accent-filled `uhe` image placeholder
  backgrounds are color-filtered to neutral. Verified Android 9
  (`test-2123-final28`): watch Subscribe box `156,930-388,1025` has 18,372
  accent pixels, 0 dark pixels and 3,081 white pixels (white Subscribe text);
  Home channel avatars 0 accent pixels and no large accent image/profile
  placeholder blobs. No `VerifyError`/crash. Remain: 21.47.483 field-shape
  check.
- Status: **Fixed in `276fe3b` / `1.9.20-patches30` (verified Android 9)**

### Profile pics replaced by Shorts icon / images stuck until scrolling
- Reported after patches30: Home thumbnails and profile pics loaded with a
  delay and required scrolling up/down; profile pics showed the Shorts icon.
- Root causes:
  - `AppForgeTheme.maybeTintShortsShelfIcon`'s heuristic (108px left ImageView
    + >=800px parent + trailing 3-dot icon + parent height 120..220px) matched
    Home `Go to channel` avatar rows (204px tall) and replaced their drawables
    with the accent Shorts logo, disturbing profile-pic loading.
  - With Alternative thumbnails in `DeArrow & Original` / `DeArrow & Still
    captures` mode, the first thumbnail request used the DeArrow thumbnail URL
    before branding metadata was known; when DeArrow returned 404 the image
    stayed as a grey placeholder until a later scroll/rebind retried the
    fallback.
- Fix (`116aacf` / `1.9.20-patches31`): restrict `maybeTintShortsShelfIcon` to
  unlabeled Shorts shelf header rows (content-description empty, parent height
  <=190px); apply default-avatar neutral filter to the `VectorDrawable` itself
  rather than the ImageView so loaded avatar bitmaps are untouched;
  `AppForgeAlternativeThumbnails.resolveThumbnailUrl` returns the immediate
  fallback (original/still) on first request while branding resolves
  asynchronously, and uses DeArrow only once cached branding confirms
  `hasThumbnail`.
- Verified Android 9 (`test-2123-final29`): DeArrow mode logs rewrite directly
  to original `i.ytimg.com` URLs (`hq720.jpg`/`hqdefault.jpg`), branding misses
  continue asynchronously; a Home swipe captured 300ms later already showed rich
  thumbnail content with no stuck grey placeholder; Home profile avatars show
  actual channel photos, no Shorts replacement or accent pixels. Watch
  Subscribe pill still 18,372 accent / 0 dark pixels; inline RYD still shown.
- Status: **Fixed in `116aacf` / `1.9.20-patches31` (verified Android 9)**

### Channel row/description pill painted accent (`subscribers` false match)
- Reported on the watch-page description sheet: the channel icon/name row
  (`New Bhakti Tv 45.3K subscribers`) was wrapped in an accent pill; tapping
  through to the channel page showed accent placeholder/recycled backgrounds
  behind profile/video images until reload.
- Root cause: `styleSubscribeContainer` matched descriptions containing the
  substring `subscribe`, which also matched `subscribers`. `applyRoundedBackground`
  then stored an accent background on that clickable ComponentHost; when Litho
  reused the host for channel-page images it showed accent behind loading
  images.
- Fix (`97e425d` / `1.9.20-patches32`): whole-word
  `isSubscribeActionDescription` matching (word-boundary check, so `subscribers`
  no longer matches); subscribe containers record their original background and
  `restoreSubscribeContainer` restores it when a recycled view no longer matches.
  Verified Android 9 (`test-2123-final31`): real `Subscribe to ...` actions
  still get the full accent pill; white theme restored afterward.

### Dark/grey themes: primary and secondary text nearly invisible
- Reported/observed on Chakra Grey (`#1E1F22` bg) and Kajal Black (`#000000`
  bg): Home titles, watch title, comments, descriptions and metadata rendered in
  stock light-theme dark text (`#0F0F0F` primary, `#606060` secondary) on dark
  backgrounds.
- Fix (`97e425d` / `1.9.20-patches32`): cache active theme palette
  (`updateActivePalette`) and remap neutral dark text in dark custom themes via
  the existing Litho TextDrawable draw hook (`remapDarkTextDrawable`) and a
  TextView runtime pass (`remapDarkTextView`): luminance < 70 -> theme text;
  70..174 -> theme subtle; colored/accent/white text is preserved. Verified
  Android 9 (`test-2123-final31`): Chakra Grey Home title `#F2F2F2`, metadata
  `#ADB8C8`, watch title/comments `#F2F2F2`; Kajal Black Home/watch title
  `#FFFFFF`, secondary `#B0B0B0`; Subscribe pills accent `#64B5F6` / `#FF8A3D`;
  AppForge Settings dark surfaces `#232323` on black. Theme restored to Chandan
  White after testing. Follow-up `718f34b` / `1.9.20-patches34` fixed the
  remaining watch/comments/action-menu buttons, Mix bar and expanded
  description details; normalizing video-tinted Cairo card surfaces and the
  broader dialogs/Shorts/YouTube Settings sweep remain follow-ups.

### Dark/grey themes: action buttons/icons/menus invisible, Mix bar light and description details unreadable
- Reported/observed on dark/grey custom themes: watch Share/Like/Dislike/More
  buttons, comments Like/Dislike/Reply actions and Home/watch/action-menu
  buttons had dark `#0F0F0F` icons/text; Mix playlist "Next" bar stayed a
  video-derived light colour (`#D4D9E1`/`#E1DBD4`) on dark pages; expanded
  video details had dark palette text (`#390907`/`#071739`) or dark
  `#0F0F0F` stats numbers on a dark card.
- Fix (`718f34b` / `1.9.20-patches34`):
  - `ThemePatch.injectInterfaceThemeHook` now hooks `applyStyle` theme methods
    across DEX files through `chooseInterfaceTheme`; `applyToActivity` resolves
    the base style at startup. `remapDarkImageView` remaps tints/color filters
    and forces action ImageViews (share/like/dislike/more/comment actions,
    action menus) to theme text/accent.
  - `stylePlaylistEntryBar` tints `playlist_entry_point_bar` /
    `thumbnail_notification_bar` backgrounds to the active theme background
    (`#1E1F22` on Kumkum Grey instead of video-tinted light beige).
  - `remapDarkTextView` updates ForegroundColorSpans, existing Layout
    `TextPaint` color/filter and tints monochrome dark `ImageSpan` bitmaps;
    `remapDarkNeutralColor` maps dark saturated text to theme text and palette
    links (`#065FD4`) to accent while keeping dark navy body (`#071739`) as
    theme text; `beforeTextDrawableDraw` uses `Layout.getText()` fallback.
- Verified Android 9 (`test-2123-final54`, Kumkum Grey): watch actions
  `#F2F2F2` icon/text pixels, comment actions `#F2F2F2`, Home Action menu
  `#F2F2F2`, Mix bar background `#1E1F22`; `dQw4w9WgXcQ` expanded description
  body `#F2F2F2`, hashtags/links `#EF5350`, stats counts/date `#F2F2F2`, labels
  subtle `#C2A8A8`; no fatal/VerifyError. Restored Chandan White and verified
  white Home `#FFFFFF`/`#0F0F0F`.
- Remaining follow-up: video-tinted Cairo card surfaces (observed `#232A38`
  slate blue on grey description/stats card) are still not normalized to pure
  grey; broader dark/grey sweep (dialogs, Shorts, YouTube Settings) pending.

### Theme picker white themes spread out
- Reported: white normal themes were split (Chandan/Lotus/Neelkanth/Mehndi/
  Haldi first, Kumkum White/Jamun White after Material You).
- Fix (`718f34b` / `1.9.20-patches34`): `ThemeCatalog` groups stock -> white ->
  black -> grey -> Material You while keeping all theme IDs/selectors intact.
  Verified Android 9 `test-2123-final54`: AppForge Settings normal theme list
  shows Default White/Dark then Chandan/Lotus/Neelkanth/Mehndi white themes in
  order, Material You warning on Android 9.

### Home filter chips and Explore/sidebar button do not use accent
- Status: **Fixed** in `7f0eaef` / `1.9.20-patches6`.
- Fix: themed base resource overrides (`inverted_background`/`additive_background`)
  plus runtime Home filter-bar styling: selected chip accent fill + white text,
  unselected chip/Explore soft accent fill + accent text/icon. Verified Android 9
  (selected All pill accent, unselected chips soft accent, Explore icon accent).

### Full ad blocker (ReVanced-inspired)

- Status: **Implemented** in `e02c78a` / `1.9.20-patches7`, expanded in
  `fefc86c` / `1.9.20-patches8` with all ReVanced Ads page toggles; local test
  clone `test-2123-ads4`, Android 9.
- Surfaces/options: In-stream video ads, Hide creator store shelf, Hide end
  screen store banner, Hide fullscreen ads, Hide general ads, Hide merchandise
  banners, Hide paid promotion label, Hide player popup ads, Hide self
  sponsored cards, Hide shopping links, Hide view products banner, Hide YouTube
  Premium promotions, Shorts ads.
- Implementation notes:
  - General/premium/etc filters share the Elements/Litho hook; each ReVanced
    option uses its own runtime setting key and pattern group. General ads also
    hooks `id/ad_attribution` resolved from `resources.arsc` at patch time.
  - End screen store banner hook replaces the end-screen presenter's last
    `List.add` with `hideEndScreenStoreBanner`.
  - Player popup ads hook intercepts `Lahob` panel construction in the
    EngagementPanel controller and returns null for `PAproduct`/`jumpahead`;
    dead-register selection uses a backward liveness pass over the method.
  - YouTube Premium promotion hook measures `CompactYpcOfferModuleView.onMeasure`
    at zero size and filters `statement_banner` promo buffers.
- Verified Android 9 (local build `test-2123-ads4`):
  - All 13 Ads toggles show in AppForge Settings → Ads.
  - Elements filter hook active on real feed components; ad attribution hook
    and other hooks applied by patcher (`Hide Ads Resources` + `Hide Ads`).
  - Shorts OS spoof + `/guide` restore keeps bottom nav at 4 tabs (no extra
    Notifications tab); Watch page and comments/engagement panel open without
    crash/`VerifyError`.
- Note: no live third-party ad sample appeared in the test feed window; if a
  specific ad surface leaks through on 21.23/21.47, add its identifier/path to
  `AppForgeAds.java` (and rebuild helper DEX / bundle).
- Products-in-video Home overlay follow-up (`97e425d` / `1.9.20-patches32`):
  the server-driven "3 products in this video" label leaked on Home. Expanded
  `VIEW_PRODUCTS_PATTERNS` with `product_sticker`, `shopping_overlay`,
  `product_overlay`, `product_tag`, `product_shelf`, `product_banner`,
  `shopping_product`, `shopping_tag`, `shopping_shelf`, `shopping_banner`;
  added buffer ASCII match for `products in this video` / `product in this
  video`; and added runtime TextView overlay hiding
  (`AppForgeAds.applyRuntimeUi` -> `hideProductsInVideoViews`). The product
  label did not re-appear during `final31` Home scrolling, so live visual
  confirmation is still pending; debug logcat will show
  `AppForgeAds: Filtered view-products ...` or
  `AppForgeAds: Hid products-in-video overlay view` when triggered.

### Shorts (ReVanced-style options)

- Status: **Implemented** in `a435e78` / `1.9.20-patches9`; local test clone
  `test-2123-shorts10`, Android 9.
- Settings: AppForge Settings → Shorts now mirrors ReVanced's Shorts page:
  - Shorts player submenu with 32 component toggles (Like, Dislike, Comments,
    Share, Remix, Sound, Join, Subscribe, paused overlay buttons, Save music,
    Use this sound, Use this template, Upcoming, Effect, Green screen, Hashtag,
    live preview, New posts, Shop, tagged products, search suggestions, Buy
    Super Thanks, stickers, AI button, Auto-dubbed label, location label,
    channel bar, info panel, video link label, video title, sound metadata
    label, navigation bar).
  - Autoplay Shorts, Autoplay Shorts background play, Disable resuming Shorts
    player, Disable Shorts background play, Hide Shorts in channel page / Home
    feed / search results / Subscriptions feed / video description / watch
    history, and Open Shorts with (Shorts player / Regular player / Regular
    player fullscreen).
- Implementation:
  - `ShortsPatch.kt` hooks loop behaviour (`Lapzt.bq`), Shorts background-play
    gate (`Laoaq.q`), Shorts launcher (`Ljzr.f`), fullscreen decision
    (`Lqbt.f`), PivotBar selection (`PivotBar.n`) and search results fragment
    (`Lntt.O`); DEX probe verified all hook targets on 21.23.485.
  - `AppForgeShorts.java` handles runtime state and 32 component patterns;
    per-element raw proto bytes are passed from the converter hook to
    `AppForgeAds.isFiltered(..., [B)` (no stale thread-local buffer).
  - New Shorts toggles default OFF so stock Shorts UI stays intact until
    enabled; Autoplay Shorts defaults OFF, Autoplay Shorts background play ON,
    player type defaults to Shorts player.
- Verified Android 9:
  - All Shorts settings pages render; 32 player toggles and Open Shorts with
    page present.
  - Enabling Like/Subscribe/Share hides those controls; logs show
    `AppForgeShorts: Filtered shorts-subscribe-button` / `shorts-like-button` /
    `shorts-share-button` with component paths.
  - Hide navigation bar hides the bottom navigation in Shorts and restores it
    outside Shorts; log shows `AppForgeShorts: Nav tab=SHORTS`.
  - No startup/Shorts `VerifyError`/crash; 4-tab nav remains intact outside
    Shorts.
- Note: full `Open Shorts with` launch/fullscreen and every feed-hiding surface
  should still be checked on 21.47.483 when available; if a component leaks,
  add its path/buffer marker to `AppForgeShorts.java`.

### Player (ReVanced-style options)

- Status: **Implemented** in `0280d83` / `1.9.20-patches10`; local test clone
  `test-2123-player5`, Android 9.
- Settings: AppForge Settings -> Player mirrors the visible ReVanced Player
  menu: Action buttons, Comments, External downloads, Flyout menu, Haptic
  feedback, Miniplayer, Video description and all main Player switches/sliders
  listed in `docs/testing-android9.md`. New boolean toggles default OFF;
  overlay opacity/miniplayer opacity default 100, miniplayer initial size 192,
  miniplayer type Default, downloader package `com.deniscerri.ytdl`.
- Implementation: `PlayerPatch.kt` + `PlayerResourcesPatch.kt` +
  `AppForgePlayer.java`. DEX probe confirmed all hooks injected:
  element filter chain, overlay/controls view hooks, ambient mode, rolling
  numbers, double-tap chapters, popup panels, playback state, video-id getter,
  external downloader override, end screen card views, miniplayer flags/view
  hooks and granular haptic guards.
- Verified Android 9:
  - Player category and all seven submenus render; Miniplayer type chooser
    lists Disabled/Default/Minimal/Modern 1-4; External downloads shows package
    field; all main Player switches render.
  - Enabling Hide Share + Hide Like and Dislike hides the action buttons
    (`AppForgePlayer: Filtered action-share`); Hide comments section removes
    the comments panel (`Filtered comments-section` on
    `video_metadata_carousel`); Hide video title removes the overlay heading
    (`Filtered player-video-title`).
  - Hide Fullscreen button keeps the watch page in portrait and leaves
    `fullscreen_button` with 0 width in the view hierarchy.
  - Custom overlay buttons appear (`URL+T URL Loop ON Speed`); URL and
    timestamp copy log `AppForgePlayer: Copied URL ...` (timestamp includes
    `&t=NNs`); speed dialog selection logs `Playback speed set to 1.5`.
  - No `VerifyError`/crash on launch or video playback.
- Known limitations / follow-up (updated in `693168c` / `1.9.20-patches12`):
  - Video quality overlay button opens an informational quality dialog; it
    does not yet apply a quality selection through YouTube internals.
  - Hide related videos now filters both fullscreen related components and the
    watch-page related list (`video_lockup_with_attachment` scoped to attached
    player roots); verified Android 9 (`test-2123-known6`) that the related list
    is hidden (`Filtered player-related-videos`) while Home feed cards remain
    visible after returning.
  - Loop-video end-of-playback seek + play is now scheduled after `ENDED` with a
    pending guard; verified Android 9 (`test-2123-known6`, "Me at the zoo" 19s):
    each `Playback reached ENDED` is followed by one `Looped video` and playback
    repeats about every 20s without repeated seek/log spam.
  - Exit fullscreen at end still needs a separate fullscreen playback test on
    21.23.485/21.47.483.
  - Miniplayer style switching and its view sub-options need visual verification
    on a real miniplayer transition; External downloads needs a real installed
    downloader package (e.g. Seal/YTDL) for end-to-end launch verification.
  - Flyout/description buffer-icon filters follow ReVanced's icon markers; if a
    surface leaks on a newer YouTube build add its path/icon marker to
    `AppForgePlayer.java`.

### Feed (ReVanced-style options)

- Status: **Implemented** in `5bfc50d` / `1.9.20-patches11`; local test clone
  `test-2123-feed3`, Android 9.
- Settings: AppForge Settings -> Feed mirrors the visible ReVanced Feed menu:
  Channel page (8 toggles + channel tab filter text box), Filter bar (4 hide
  in-surface toggles), Hide keyword content (3 surface toggles, keywords text
  box, Match whole words), Enable feed flyout menu filter + feed flyout filter
  text box, and 21 main Feed hide toggles listed in
  `docs/testing-android9.md`. All 41 boolean toggles default OFF; text fields
  default empty.
- Implementation: `FeedPatch.kt` + `FeedResourcesPatch.kt` +
  `AppForgeFeed.java`. Patcher log showed all 13 Feed hook steps succeeded on
  21.23.485 (element filter, album cards, latest videos button, floating
  microphone, feed/search/related filter bars, show more button, subtitle,
  doodles, channel tabs, feed flyout menu, you may like section).
- Verified Android 9:
  - Feed page and all three subpages render with expected labels; back
    navigation from Player/Feed pages returns correctly to the previous page
    (fixed `parentPage(PAGE_PLAYER)` infinite loop).
  - Hide community posts, visual spacer, view count and upload time work on
    Home and search (subtitle cleanup removes `2d ago`, `1mo ago`, view counts).
  - Keyword filtering hides matching Home and search result cards; quoted and
    whole-word matching are implemented.
  - Channel tab filter hides the `Shorts` channel tab; links preview and
    Subscribe hide on channel page.
  - Feed flyout menu filter removes matching items (verified with
    `Not interested`); Hide YouTube Doodles keeps the regular wordmark.
  - Search filter bar hides in search results; floating microphone hook runs;
    no `VerifyError`/crash.
- Known limitations / follow-up:
  - "You may like" suggestion clearing requires a signed-in/regional search
    suggestion section with an empty header to exercise the hook.
  - Related-videos and watch-history filter bars need signed-in/real-surface
    verification; channel page surfaces such as Community/Store/Join depend on
    channel having them.
  - Show more button, album cards and Latest videos button hooks are in place
    but need content with long search result lists / music cards / channel
    latest-videos surfaces for visual confirmation.
  - Search suggestions before submitting a query can still be processed by the
    Home keyword toggle because stock search-bar suggestions reuse the same
    card components; search results correctly use the search toggle.
  - Stock 21.23 horizontal shelf-like search carousels that use non-ReVanced
    component paths may remain; extend `HORIZONTAL_SHELF_PATTERNS` in
    `AppForgeFeed.java` if a specific shelf leaks.

### General (ReVanced-style options)
- Status: **Implemented** (local test build `test-2123-general3`, Android 9).
- Settings: AppForge Settings -> General mirrors ReVanced Extended's General
  page: Custom filter (Enable custom filter + multiline path list), Navigation
  buttons (Hide Home/Shorts/Create/Subscriptions/Notifications, Switch Create
  with Notifications, Hide navigation button labels, Enable narrow navigation
  buttons), Toolbar (Hide Create/Notifications/Search buttons), Change start
  page (Default + All subscriptions/Browse channels/Courses/Explore/Fashion &
  Beauty/Gaming/History/Library/Liked videos/Live/Movies/News/Notifications/
  Playlists/Search/Shopping/Shorts/Sports/Subscriptions/Trending/Virtual
  Reality/Watch later/Your clips), Always change start page, Disable
  translucent status bar, Enable gradient loading screen, Header logo
  (Default/Regular/Premium/AppForge/AppForge minimal), Layout form factor
  (Default/Phone/Tablet/Automotive), Remove viewer discretion dialog, Restore
  old settings menus, Show AppForge setting icons, Disable bold icons, Show
  settings search history, Splash screen style (Disabled/Color/Black and
  white), and Spoof app version / Spoof app version target (shown when the
  optional Spoof app version patch is applied; moved here from Playback).
- Implementation: `GeneralPatch.kt` marks all 25 General keys applied and
  installs the shared Elements converter filter; `AppForgeGeneral.java`
  implements custom path filtering, header logo selection, toolbar/navigation
  view tweaks, window/splash styling, configuration form-factor overrides and
  start-page deep links. `AppForgeSettingsActivity` renders the General page
  and subpages.
- Verified Android 9 (`test-2123-general3`):
  - General page and all submenus/pickers render in the same order as ReVanced
    Extended General.
  - Custom filter path `video_lockup_with_attachment` hides matching watch-page
    related cards (`AppForgeGeneral: Filtered general-custom-filter`).
  - Hide Notifications + Hide Search removes both toolbar icons on Home;
    Hide Shorts + Hide navigation labels + narrow buttons removes/relayouts the
    bottom navigation (`Hidden navigation tab SHORTS`,
    `Hid navigation button labels`, `Applied narrow navigation buttons`).
  - Header logo `AppForge` renders a custom text logo in the Home toolbar.
  - Change start page `Subscriptions` opens the Subscriptions feed on launch
    (`Opening start page SUBSCRIPTIONS`).
  - Layout form factor `Tablet` changes the layout configuration without crash.
  - Settings icon visibility/boldness options affect the AppForge Settings
    category rows.
- Known limitations / follow-up:
  - `Remove viewer discretion dialog` now uses a best-effort
    `WindowManagerGlobal` dialog watcher that auto-clicks I understand /
    Continue / Accept / OK when the dialog text mentions viewer discretion,
    inappropriate video, age restriction or mature content. Verified
    `AppForgeGeneral: Viewer discretion watcher active` on Android 9; actual
    age-restricted dialog auto-accept still needs a test video.
  - `Restore old settings menus` is in the menu but runtime hook is not yet
    implemented/verified; no stable target was found on 21.23.485 (ReVanced
    has also been removing this for newer YouTube versions).
  - `Show settings search history` is stored for menu parity; AppForge Settings
    has no search bar yet.
  - `Disable translucent status bar` is applied to the window; gradient and
    Black-and-white loading-screen backgrounds are applied recursively to the
    loading screen containers, but the visual startup pass still showed the
    stock white loading skeleton, so gradient/splash styling needs more work.
    `Phone` and `Automotive` form factors also need visual verification.
  - Category start-page routes that have no exact public YouTube URL (Courses,
    Fashion & Beauty, Live, Movies, News, Shopping, Sports, Virtual Reality,
    Notifications, Your clips) rely on YouTube deep links and may fall back or
    differ on other accounts/versions.
  - Spoof app version target keeps AppForge's four supported versions
    (19.01.34, 19.26.42, 19.33.37, 20.40.45) rather than ReVanced Extended's
    two 20.x targets; the optional Spoof app version patch was not part of the
    local test build.

### Video (ReVanced-style options)
- Status: **Implemented** (local test build `test-2123-video1`, Android 9).
- Settings: AppForge Settings -> Video mirrors ReVanced Extended's Video page:
  Default video quality on mobile/Wi-Fi network, Remember video quality changes,
  Default Shorts quality on mobile/Wi-Fi network, Remember Shorts quality
  changes, Show toast on video quality changes, Show advanced video quality
  menu, Hide Premium quality options, Disable HDR video, Force AVC (H.264),
  Force original audio language, Custom playback speed menu, Restore old
  playback speed menu, Custom playback speeds, Custom tap and hold speed,
  Default playback speed, Remember playback speed changes and Show toast on
  playback speed changes.
- Implementation: `VideoPatch.kt` marks all 19 keys applied and hooks the
  player speed setter; `AppForgeVideo.java` applies default/remembered startup
  speed, records speed changes, shows speed toasts, exposes custom speeds to the
  overlay Speed dialog and supplies quality/codec filter settings;
  `SpoofStreams.java` filters spoofed stream format lists for Force AVC,
  Disable HDR and configured max quality height; `AppForgePlayer.java` calls the
  video hooks on video-id/playback-state changes.
- Verified Android 9 (`test-2123-video1`):
  - Video category and page render 19 options with matching order; all choice
    pickers and text rows work.
  - Default playback speed `1.5x` applies on video start:
    `AppForgePlayer: Playback speed set to 1.5` and
    `AppForgeVideo: Applied startup playback speed 1.5x`.
  - No `VerifyError`/crash; all 25 patches apply on 21.23.485.
- Known limitations / follow-up:
  - Default quality max-height filtering and HDR/AVC filters are implemented in
    `SpoofStreams`, but the IOS_PRODUCER stream source returned no filtered
    formats in the test window (already AVC / no HDR or non-Wi-Fi max height);
    verify with a VP9/AV1/HDR source or mobile/Wi-Fi switch.
  - Default Shorts quality now selects the Shorts mobile/Wi-Fi quality keys
    when the Shorts surface (`reel_watch_player`/`reel_recycler`) is active
    (`8cc398a` / `1.9.20-patches22`); stream filtering verification on a real
    Shorts feed is still pending.
  - Remember quality changes, quality change toasts, advanced quality menu,
    Hide Premium quality options, Force original audio language and Restore old
    playback speed menu are present in the menu but runtime hooks are not fully
    wired/verified yet.
  - Custom tap-and-hold speed is wired (`8cc398a` / `1.9.20-patches22`) through
    the shared player touch dispatcher hook (`AppForgeVideo.onPlayerTouch`):
    after a 350 ms hold it applies the configured speed (default 2.0x) and
    restores the previous speed on release/cancel/move. Verified Android 9
    (`test-2123-final9`): `AppForgeVideo: Touch hold speed 2.0x` and
    `Touch hold speed restored 1.0x`. The touch hook coexists in `qhd.s` in
    order Seekbar -> SwipeControls -> Video -> original.
  - Custom playback speed menu currently affects the AppForge overlay Speed
    dialog (not YouTube's native speed menu); the speed change hook is injected
    but user-menu speed change/remember verification is still pending.
- Follow-up tasks (for a later session):
  1. Verify Shorts quality height filtering on a live Shorts playback stream
     and remembered Shorts quality across Shorts.
  2. Wire `Remember video quality changes`, `Show toast on video quality
     changes`, `Show advanced video quality menu` and `Hide Premium quality
     options` to the native YouTube quality menu/selection callbacks (find
     stable quality-picker/format selection methods on 21.23.485 and
     21.47.483; log quality changes and persist chosen height per network).
  3. Force original audio language: pick the original/default audio track in
     the parsed streamingData/audio format list (inspect format fields and
     audioTrack metadata reflectively, then verify multi-language videos).
  4. Restore old playback speed menu and native speed menu hooks: find the
     old/native speed menu entry points and route them through
     `AppForgeVideo`; custom tap-and-hold speed is already verified.
  5. Native playback speed menu customisation: expose custom speeds/old menu in
     YouTube's own speed menu/sheet, not only the AppForge overlay dialog, and
     verify `Remember playback speed changes` after a native menu choice.
  6. Stream filter verification: test Force AVC / Disable HDR / max quality on
     streams that actually contain VP9/AV1/HDR and on both Wi-Fi/mobile network
     paths; confirm no playback regression and correct fallback.
  7. Real quality toast visual verification and default quality behavior for
     Audio/1080p Premium tracks after Hide Premium is implemented.

### Miscellaneous (ReVanced-style options)
- Status: **Implemented** (local test build `test-2123-misc2`, Android 9,
  commit `cf0aef3`, bundle `1.9.20-patches16`); debug logging toggles wired in
  `efc9449` / `1.9.20-patches24` (verified `test-2123-final12`).
- Settings: AppForge Settings -> Miscellaneous mirrors ReVanced Extended's
  Miscellaneous page: Debugging (Debug logging, Log protocol buffer, Log stack
  traces, Show toast on AppForge error, Export debug logs, Clear debug logs,
  Feature flags manager), GmsCore (Open GmsCore Settings, Check for GmsCore
  updates), Spoof video streams (Spoof video streams, Default client with
  Default (AppForge)/Android Reel/Android Reel (no auth)/Android Studio/Android
  VR/visionOS, side-effects info, Allow Android VR AV1, Show in Stats for
  nerds), Bypass image region restrictions, Bypass URL redirects, Disable
  'Sign in to TV' popup, Import / Export, Open links in browser, App language
  (Default/English), Sanitize sharing links and Spoof device dimensions.
- Implementation: `MiscPatch.kt` marks all 14 Miscellaneous keys applied;
  `AppForgeMisc.java` implements GmsCore settings launch, debug snapshot
  export/clear actions, feature-flags info action, Sign in to TV dialog
  watcher, shared URL sanitisation and image-host/preferred-client helpers;
  `AppForgeSettings` provides settings JSON export/import; `SpoofStreams`
  honours the preferred spoof client (default AppForge keeps IOS_PRODUCER,
  selectable clients tried first with fallback to IOS_PRODUCER/visionOS/IOS/TV/
  Reel/VR) and filters Android VR AV1 when disabled; `AppForgeTheme` runs the
  Sign in to TV watcher on activity UI; `AppForgePlayer` sanitises copied watch
  URLs; existing Open links externally toggle is surfaced here too.
- Verified Android 9 (`test-2123-misc2` / `test-2123-misc1`):
  - Home shows Miscellaneous; page and subpages render all matching entries,
    toggles, info rows, client picker, language picker.
  - Back from Default client returns to Spoof video streams (parent page fix).
  - GmsCore -> Open GmsCore Settings launches microG settings activity
    (`app.revanced.android.gms/org.microg.gms.ui.SettingsActivity`).
  - Export debug logs copies snapshot (`AppForgeMisc: Exported debug snapshot
    to clipboard`), Clear debug logs logs/toasts, Feature flags manager shows
    info toast; Import / Export dialog Copy writes clipboard and Import parses
    JSON via `AppForgeSettings.importSettingsJson`.
  - Enabling Disable 'Sign in to TV' popup logs `AppForgeMisc: Sign in to TV
    watcher active` on launch/watch; default Spoof video streams still fetches
    IOS_PRODUCER; selecting Android Reel as Default client logs
    `Fetched preferred ANDROID_REEL streams` and stays playable.
  - All 26 patches apply on 21.23.485; no `VerifyError`/crash.
- Known limitations / follow-up:
  - Bypass image region restrictions: `AppForgeMisc.rewriteImageHost`
    (yt3/lh3 -> yt4.ggpht.com) is now wired into
    `SpoofStreams.prepareRequest` image URL handling (`8cc398a` /
    `1.9.20-patches22`); a live yt3/lh3 request log still needs verification.
  - Bypass URL redirects is stored; hooking YouTube's redirect URLs/intents is
    not wired yet.
  - Debug logging toggles are wired through `AppForgeLog`
    (`efc9449` / `1.9.20-patches24`): Debug logging gates all AppForge runtime
    `Log.i`/`Log.w` output (helpers + SpoofStreams), Log protocol buffer adds
    compact request/response byte summaries, Log stack traces appends throwable
    stacks to warnings, and Show toast on AppForge error surfaces caught helper
    errors via a throttled toast. Export debug logs appends `Recent AppForge
    logs` from the in-memory ring; Clear debug logs clears it. Verified Android
    9 (`test-2123-final12`): default OFF produced no AppForge runtime logs;
    enabling Debug logging + Log protocol buffer restored helper logs and
    proto summaries on playback; Export still logs its snapshot toast. Error
    toast path is wired but not yet triggered on device, and stack-trace
    formatting was not visually checked in logcat.
  - Feature flags manager is an informational action; boolean feature-flag
    editing UI is not implemented.
  - Check for GmsCore updates is a stored toggle only (no update check intent).
  - Show in Stats for nerds is wired as a `Client: <name>` label in the AppForge
    player overlay bar (`3904ee9` / `1.9.20-patches21`), not injected into
    YouTube's native Stats for nerds panel yet.
  - Android Studio preferred client uses a best-effort `ANDROID_STUDIO` client
    request and falls back to AppForge's default clients if it fails; verify.
  - App language is stored only (Default/English); AppForge Settings UI is not
    translated yet.
  - Sanitize sharing links currently covers AppForge's copied watch URL; it is
    not yet wired into YouTube's share-sheet intent text.
  - Spoof device dimensions is stored only; display metrics/configuration
    spoofing is not implemented yet.
  - Sign in to TV watcher auto-dismisses matching popup roots best-effort; needs
    a real Sign in to TV prompt to verify (Android 9 run only confirmed watcher
    active).
  - Default client list adds `Default (AppForge)` at the top so default
    playback keeps IOS_PRODUCER instead of switching to Android VR; exact
    ReVanced client option behavior differs.
- Follow-up tasks (for a later session):
  1. Bypass image region restrictions: verify a live yt3/lh3 image request is
     rewritten to yt4.ggpht.com now that the SpoofStreams request hook is wired.
  2. Bypass URL redirects: locate YouTube's redirect URL/intent path and unwrap
     `youtube.com/redirect?q=` when the toggle is enabled.
  3. Debug toggles: trigger a caught AppForge error with Show toast on error
     enabled to verify the toast, and inspect stack-trace logcat output with
     Log stack traces enabled.
  4. Feature flags manager: build a boolean feature-flag list/editor page backed
     by AppForge settings or YouTube's flag overrides.
  5. GmsCore updates: implement Check for GmsCore updates (launch microG updater
     page or check release API) and verify.
  6. Stats for nerds: inject selected spoof client name into YouTube's Stats for
     nerds panel when enabled.
  7. Android Studio client: verify whether the `ANDROID_STUDIO` request is
     accepted on 21.23.485/21.47.483 and tune client id/version or map it to an
     existing working client with a clear label.
  8. App language: translate AppForge Settings labels/descriptions for English
     and Default (system) language.
  9. Sanitize sharing links: hook YouTube's share-sheet intent text URL (not just
     AppForge copy URL) to remove `si`/tracking query parameters.
  10. Spoof device dimensions: apply display metrics/configuration overrides and
      verify higher quality options unlock.
  11. Sign in to TV popup: test on a real Sign in to TV prompt to confirm
      auto-dismiss root/button matching.

### SponsorBlock (ReVanced-style options)
- Status: **Implemented** (local test build `test-2123-sb1`, Android 9,
  commit `a49f099`, bundle `1.9.20-patches17`).
- Settings: AppForge Settings -> SponsorBlock mirrors ReVanced Extended's
  SponsorBlock page: Enable SponsorBlock; Appearance (Show voting button, Use
  compact Skip button, Automatically hide Skip button, Skip button duration
  1-10 seconds, Show undo skip toast, Skip toast duration 1-10 seconds, Show
  video length without segments, Use square layout); Change segment behavior
  with the 10 SponsorBlock categories (Sponsor, Unpaid / Self Promotion,
  Interaction Reminder (Subscribe), Highlight, Intermission / Intro Animation,
  Endcards / Credits, Preview / Recap, Hook / Greetings, Tangent / Jokes,
  Music: Non-Music Section) each with behavior dialog (Skip automatically, Skip
  automatically once, Show a Skip button, Show in seekbar, Disable) and segment
  color hex editor/reset; Creating new segments (Show Create new segment
  button, Adjust new segment step ms, View guidelines); General (Show a toast
  if API is not available, Enable skip count tracking, Minimum segment
  duration, Your private user id, Change API URL, Import / Export settings);
  Stats (persisted skipped segment count and saved time); About
  (sponsor.ajay.app).
- Implementation: `SponsorBlockPatch.kt` marks all 36 SponsorBlock keys
  applied; `AppForgeSponsorBlock.java` fetches from the SponsorBlock
  `skipSegments` API with categories/user id, parses either `segment`
  start/end arrays or legacy `startTime`/`endTime`, filters by category
  behavior/min duration, polls playback position through `AppForgePlayer`,
  auto-skips/once-skips via reflective `seekTo`, shows overlay Skip/Undo
  buttons in the player overlay bar, persists stats, and provides SponsorBlock
  JSON export/import. `AppForgePlayer` adds video-id/playback-state hooks,
  `seekPlayerToMs`, quiet playback-time lookup and SponsorBlock overlay button
  refresh. `AppForgeSettingsActivity` adds the SponsorBlock category, pages,
  category dialog, duration pickers, text inputs, stats and external links.
  `scripts/build-helper-dex.ps1` now consolidates class files into a temporary
  jar for d8 to avoid Windows command-line length limits.
- Verified Android 9 (`test-2123-sb1`):
  - Home shows SponsorBlock; page renders Enable SponsorBlock, Appearance rows,
    duration cards ("5 seconds"), all 10 category rows with descriptions,
    behavior and color, Creating new segments, General, Stats and About.
  - Category dialog renders all 5 behaviors, color editor (`#00D400`), Reset
    color/Cancel/OK; changing Music: Non-Music Section to "Show a Skip button"
    persisted and page updated (`Behavior: Show a Skip button · #FF9900`).
  - Skip button duration and skip toast duration pickers are wired to 1-10
    second choice pages; Adjust new segment step (150), Minimum segment
    duration (0.0), private user id, API URL (`https://sponsor.ajay.app`) and
    Import / Export dialog render; SponsorBlock export JSON opens with
    `"enabled": true`, categories behaviors/colors and Copy/Cancel/Import.
  - Enabling SponsorBlock and opening Despacito (`kJQP7kiw5Fk`) fetched
    segments (`AppForgeSponsorBlock: Loaded 3 segments for kJQP7kiw5Fk`) and
    auto-skipped `music_offtopic 0:00-0:21 behavior=skip`; Stats updated to
    `You've skipped 1 segment` / `That's 21 seconds`.
  - With Music: Non-Music Section set to Show a Skip button, the same video
    logged `AppForgeSponsorBlock: Showing skip button for music_offtopic`.
  - All 27 patches apply on 21.23.485; no `VerifyError`/crash.
- Known limitations / follow-up:
  - Seekbar segment colors (`#RRGGBB` per category) are stored/editable in the
    category dialog but not yet rendered as colored markers on YouTube's
    seekbar; `Show in seekbar` behavior currently does not skip or draw.
  - Show voting button, Use square layout, Show video length without segments
    and Show Create new segment button are stored UI toggles; runtime voting
    buttons, square layout styling, length display and segment-creation UI are
    not implemented yet.
  - Enable skip count tracking is stored only; SponsorBlock leaderboard skip
    submission is not sent yet.
  - Auto-skip/once-skip and overlay Skip button paths are implemented; overlay
    Skip/Undo button visual placement and Undo tap were not visually verified
    (log verified showing skip button; undo path pending a focused test).
  - `actionType` mute/full segments from the API are ignored instead of muted;
    mute/full playback action hooks need implementation.
  - SponsorBlock import/export uses AppForge's own JSON field names/partial
    ReVanced-style layout; full bidirectional compatibility with ReVanced and
    other SponsorBlock platform JSON configs still needs mapping/verification.
  - `Adjust new segment step` and `Your private user id`/API URL are text inputs
    rather than ReVanced-style numeric/URL dialogs; user id is sent to the API
    as `userID` when fetching, but leaderboard/voting APIs are not wired.
  - API fetch logs a noisy GMS `DynamiteContext` ClassValue stack trace on
    Android 9 (microG/okhttp loader); request still succeeds. Consider using a
    quieter HTTP client or suppressing that tag if it becomes problematic.
  - Minimum segment duration and API URL are applied when segments are fetched;
    changing them requires opening a new video (or cache refresh) to refetch.
  - Stats and category settings persist across app restarts; reset stats action
    is not present (matches ReVanced menu).
  - Overlay bar fallback container resolution added in `be66c76` (RYD port)
    because the hooked bottom UI container was not always available; SponsorBlock
    Skip/Undo buttons should now render through the same overlay bar, but a
    focused visual check is still pending.

### Return YouTube Dislike (ReVanced-style options)
- Status: **Implemented** (local test build `test-2123-ryd3`, Android 9,
  commit `be66c76`, bundle `1.9.20-patches18`); persistent cache/retry backoff
  added in `9a261b8` / `1.9.20-patches26` (verified `test-2123-final14`);
  inline below-like label + hide-on-non-watch behavior in `f8f3be9` /
  `1.9.20-patches29` (verified `test-2123-final22`/`final23`).
- API assessment before porting: `https://returnyoutubedislikeapi.com/votes?videoId=...`
  was tested from the workstation for multiple videos and returned HTTP 200
  with valid likes/dislikes/rating/viewCount JSON in ~100-2200 ms; a missing-video
  probe returned HTTP 200 with zero counts. The Android 9 clone later fetched
  `dQw4w9WgXcQ` successfully (`likes=19599733 dislikes=524443`). API calls are
  cached in memory and persisted per video to SharedPreferences, run on a
  background executor with 8 s connect/read timeouts, retry up to 3 times with
  exponential backoff on HTTP 429/5xx (honoring Retry-After for 429), refresh
  after a 12 h TTL while keeping cached data visible, and surface an optional
  toast if the API is unavailable. Limitation remains: RYD data may be
  unavailable in incognito mode and depends on the external public API.
- Settings: AppForge Settings -> Return YouTube Dislike mirrors ReVanced
  Extended's page: Return YouTube Dislike (enable), Show dislikes on Shorts,
  Limitation: Dislikes may not appear in incognito mode, Dislikes as percentage,
  Compact Like button, Show estimated likes, Show a toast if API is not
  available, and ReturnYouTubeDislike.com about link.
- Implementation: `ReturnYouTubeDislikePatch.kt` marks all 6 RYD keys applied;
  `AppForgeReturnYouTubeDislike.java` fetches/caches RYD data, handles
  video-id/playback-state hooks, formats count/percentage and optional estimated
  likes, and provides overlay bar text. `AppForgePlayer` adds RYD overlay label
  signature/status TextView updates, plus fallback overlay container resolution
  from the current Activity's `bottom_ui_container` when the hooked container is
  unavailable (also used by SponsorBlock overlay actions).
- Verified Android 9 (`test-2123-ryd3`):
  - Home shows Return YouTube Dislike; page renders all 7 rows plus
    ReturnYouTubeDislike.com about link with matching descriptions.
  - Enabling RYD and opening `dQw4w9WgXcQ` loaded RYD data from the device and
    logged `AppForgeRYD: Loaded likes=19599733 dislikes=524443 ... for
    dQw4w9WgXcQ`; the overlay bar rendered `Dislikes: 524K` (OCR at top-right).
  - All 28 patches apply on 21.23.485; no `VerifyError`/crash.
  - API fetch/load for a sidebar video (`wP7SJogt1Ic`) also succeeded
    (`likes=732117 dislikes=11727`), showing cache/video-change handling.
  - Persistent cache verified (`test-2123-final14`, `9a261b8` /
    `1.9.20-patches26`): first launch fetched and displayed `dQw4w9WgXcQ`; after
    force-stop/relaunch logcat showed `Loaded cached likes=19602347
    dislikes=524513 stale=false for dQw4w9WgXcQ` and the overlay label refreshed
    from cache immediately (`Overlay bar ryd:Likes: 20M  Dislikes: 2.6%`).
  - Inline label verified (`test-2123-final22`/`final23`, `f8f3be9` /
    `1.9.20-patches29`, still passing `test-2123-final28`, `276fe3b` /
    `1.9.20-patches30` and `test-2123-final29`, `116aacf` /
    `1.9.20-patches31`): removed RYD from the top-right overlay bar; on the
    watch page it now renders a neutral grey `Likes: 20M  Dislikes: 2.6%` label
    below the Like/Dislike row (OCR `470,1140-848,1169`), only while
    `watch_player` is visibly attached in the current Activity. Navigating to
    Home removes the label completely (0 `Likes:/Dislikes:` OCR); stale overlay
    bars are also removed outside the watch player.
- Known limitations / follow-up:
  - Dislikes are shown as an AppForge inline label below the watch-page
    Like/Dislike row rather than injected into YouTube's native Like/Dislike
    button text; native Like/Dislike button injection (and styling for
    `Compact Like button`) is not implemented yet. Shorts with Show dislikes on
    Shorts enabled currently have no inline like-row surface, so the label is
    hidden on Shorts until a Shorts placement is added.
  - Show dislikes on Shorts is wired with `reel_watch_player`/`reel_recycler`
    surface detection (`3904ee9` / `1.9.20-patches21`) and hides/disables the
    overlay on Shorts unless the toggle is enabled; verify on a live Shorts
    player still pending.
  - Compact Like button is stored only (no native like-button compact layout
    change); Dislikes as percentage and Show estimated likes are now verified
    visually on Android 9 (`test-2123-final10`): enabling both produced
    `Overlay bar ryd:Likes: 20M  Dislikes: 2.6%` and OCR confirmed the label at
    the top-right of the watch page. Hidden/disabled-likes edge case still
    needs a focused video check.
  - API results are persisted per video in `appforge_ryd_cache`
    SharedPreferences (memory + disk LRU around 64 entries, 12 h freshness,
    oldest-entry pruning). Stale cache stays displayed while refreshing and is
    retained if the API is unavailable; offline/stale fallback toast path still
    needs a focused device trigger check.
  - RYD public API uptime/latency is external; if it becomes unavailable,
    dislikes disappear and the optional toast fires when enabled. Native
    Like/Dislike counts/metadata are unaffected.
  - Incognito-mode limitation matches ReVanced note; no workaround attempted.
- Follow-up tasks (for a later session):
  1. Inject dislikes into YouTube's native Like/Dislike button text/Litho
     converter (and implement Compact Like button styling) after inspecting
     `segmented_like_dislike_button` elements/Android 9 view tree.
  2. Test the Shorts surface gating on a live Shorts player and honor Show
     dislikes on Shorts.
  3. Verify Dislikes as percentage / Show estimated likes with videos whose
     likes are hidden or disabled (formatting itself is verified on Android 9).
  4. Trigger stale-cache fallback / offline API-unavailable toast with network
     disabled or an old cached entry, and verify 404/zero-data behavior.

### Swipe controls (ReVanced-style options)
- Status: **Implemented** (local test build `test-2123-swipe5`, Android 9,
  commit `55375e9`, bundle `1.9.20-patches19`).
- Settings: AppForge Settings -> Swipe controls mirrors ReVanced Extended's
  Swipe controls page: Enable brightness gesture, Enable volume gesture, Enable
  press to swipe gesture, Enable haptic feedback, Save and restore brightness,
  Enable auto-brightness gesture, Swipe overlay style (Horizontal overlay /
  Vertical overlay), Swipe overlay background opacity (0-100), Swipe overlay
  brightness color, Swipe overlay volume color, Swipe overlay text size (1-30),
  Swipe overlay timeout (ms), Swipe magnitude threshold, Volume swipe
  sensitivity.
- Implementation: `SwipeControlsPatch.kt` marks all 14 keys applied and hooks
  the player touch dispatcher (`qhd.s(MotionEvent)Z`, anchored on the
  `"MA.dispatchTouchEvent"` string) before YouTube's touch handling;
  `AppForgeSwipeControls.java` detects fullscreen via the decor/watch-player
  bounds, handles left-half brightness and right-half volume vertical swipes,
  press-to-swipe hold threshold, haptic ticks, brightness save/restore on
  fullscreen exit/root detach, auto-brightness at minimum, and a custom
  horizontal/vertical progress overlay with configurable colors/opacity/text
  size/timeout. `AppForgePlayer` also calls brightness restore on player root
  detach.
- Verified Android 9 (`test-2123-swipe5`):
  - Swipe controls category/page renders all toggles, style card, and text
    inputs; toggling brightness/volume persisted.
  - In fullscreen `dQw4w9WgXcQ`, left-side upward swipe logged
    `AppForgeSwipe: Swipe start kind=1`, `Brightness set 45% ... 100%`, and
    rendered `Brightness: 100%` overlay (OCR).
  - Right-side upward swipe logged `Volume set 2/16 ... 10/16` and rendered
    `Volume: 63%` overlay (OCR).
  - Exiting fullscreen restored brightness (`AppForgeSwipe: Restored brightness
    -1.0`).
  - All 29 patches apply on 21.23.485; no `VerifyError`/crash.
- Known limitations / follow-up:
  - Gestures currently work only in fullscreen (matching the Reference option
    descriptions); portrait player gestures are not supported.
  - Brightness save/restore stores the window brightness override and restores
    it when the player root detaches or a non-fullscreen touch occurs; full
    enter/exit fullscreen edge cases (rotation changes while playing) need
    focused verification.
  - Press-to-swipe uses a 180 ms hold threshold; exact ReVanced semantics may
    differ and need testing.
  - Haptic feedback uses `HapticFeedbackConstants.VIRTUAL_KEY` ticks; overlays
    are AppForge-drawn text/progress bars, not ReVanced pixel-identical styles.
  - Volume sensitivity scales full-range vertical swipes (default 1.0); custom
    tuning and stream selection (media volume only) need user verification.
  - Invalid colors/numbers in text inputs fall back to defaults silently; no
    validation toast.
- Follow-up tasks (for a later session):
  1. Test brightness save/restore entering/exiting fullscreen via rotation and
     miniplayer transitions; restore on Activity stop as fallback.
  2. Verify press-to-swipe semantics and tune hold threshold if needed.
  3. Verify overlay style/opacity/color/text size/timeout/magnitude threshold
     and volume sensitivity inputs on device (including Vertical overlay).
  4. Add gesture support for portrait player if ReVanced parity requires it;
     decide whether fullscreen-only matches target behavior.
  5. Consider validation/error feedback for malformed hex colors/numbers.

### Seekbar (ReVanced-style options)
- Status: **Menu + runtime implemented** (local test build `test-2123-final2`,
  Android 9, commit `bff7063`, bundle `1.9.20-patches20`); runtime fixes for
  duration parsing, tap/slide-to-seek and precise-seeking guard in `3904ee9` /
  `1.9.20-patches21` (verified `test-2123-final7`); custom-drawn timebar paint
  tinting in `f18ef72` / `1.9.20-patches25` (verified `test-2123-final13`).
- Settings: AppForge Settings -> Seekbar mirrors ReVanced Extended's Seekbar
  page: Disable precise seeking gesture, Enable custom seekbar color, Custom
  seekbar color, Custom seekbar accent color, Enable fullscreen large seekbar,
  Enable slide to seek, Enable tap to seek, Hide video player seekbar, Hide
  video thumbnails seekbar and Hide video timestamp.
- Implementation: `SeekbarPatch.kt` marks all 10 Seekbar keys applied and hooks
  the player touch dispatcher (`qhd.s(MotionEvent)Z`, anchored on
  `"MA.dispatchTouchEvent"`) before YouTube handles touches;
  `AppForgeSeekbar.java` adds runtime view hiding for player seekbar/overlay/
  timestamp ids, best-effort seekbar tinting via ProgressBar/background color
  filter, best-effort fullscreen large seekbar scale, and tap/slide-to-seek by
  resolving the timebar child rect and `time_bar_total_time` duration then
  calling `AppForgePlayer.seekPlayerToMs`. `AppForgeTheme` runs the Seekbar
  runtime pass on activity UI layouts.
- Verified Android 9 (`test-2123-final2`):
  - Home shows Seekbar; Seekbar page renders all 10 rows and color inputs
    (`#FFFF0000`); all 31 patches apply on 21.23.485 with no
    `VerifyError`/crash.
  - DEX inspection confirmed both `AppForgeSeekbar.onTouchEvent` and
    `AppForgeSwipeControls.onTouchEvent` hooks are injected before the
    original player touch dispatcher (`qhd.s`).
- Known limitations / follow-up:
  - Disable precise seeking gesture now consumes a pull-up vertical MOVE over a
    visible timebar in `AppForgeSeekbar.onTouchEvent` as a best-effort guard;
    it is not a native fine-scrub hook and needs a focused gesture retest.
  - Custom seekbar colors now recolor YouTube's custom-drawn InlineTimeBar
    (`iuu` view on 21.23.485): `AppForgeSeekbar` reflectively sets the `Liuv`
    palette Paint fields and `Lkdc` rounded-bar paint, and restores originals
    when disabled. Verified Android 9 (`test-2123-final13`): log
    `Tinted custom timebar main=ffff0000 accent=ffff0000` and red pixels across
    timebar bounds `36,845-1505,949`. Normal ProgressBar/background tint
    fallback uses custom seekbar color for the bar and accent for background.
    Distinct custom color vs accent color visuals still need a focused check
    (both default to red; mapping uses separate palette fields).
  - Fullscreen large seekbar uses a scaleY transform on the timebar child;
    visual alignment/size needs focused device verification.
  - Enable tap to seek / Enable slide to seek are now runtime verified on
    Android 9 (`test-2123-final7`): duration parsing handles combined
    `time_bar_total_time` text with controller duration fallback, and taps/slides
    log `Seekbar seek to ...` calls to `AppForgePlayer.seekPlayerToMs` in
    fullscreen `dQw4w9WgXcQ`.
  - Hide video player seekbar hides `watch_while_time_bar_view`; Hide video
    thumbnails seekbar currently hides `watch_while_time_bar_view_overlay`
    (approximate; may not hide only thumbnail previews); Hide video timestamp
    hides `time_bar_current_time`/`time_bar_total_time`. Visual verification in
    portrait/fullscreen remains pending.
- Follow-up tasks (for a later session):
  1. Verify custom seekbar color vs custom accent color with two distinct colors
     on the custom-drawn timebar and tune palette field mapping if needed.
  2. Retest the precise-seeking pull-up guard on device and tune direction/
     threshold if stock pull-up seeking still appears.
  3. Verify large fullscreen seekbar alignment and refine thumbnail-seekbar
     hiding to target only preview thumbnails.
  4. Verify hide seekbar/timestamp/thumbnail visuals in portrait and fullscreen.

### Alternative thumbnails (ReVanced-style options)
- Status: **Menu + runtime URL rewrite + DeArrow branding cache implemented**
  (local test build `test-2123-final2`, Android 9, commit `bff7063`, bundle
  `1.9.20-patches20`); runtime rewrite wired in `8cc398a` /
  `1.9.20-patches22` (verified rewrite + request path on `test-2123-final7`);
  DeArrow branding cache, miss fallback and API toast wired in `269178f` /
  `1.9.20-patches23` (verified `test-2123-final10`/`final11`).
- Settings: AppForge Settings -> Alternative thumbnails mirrors ReVanced
  Extended's page: Home tab, Subscriptions tab, You tab, Player playlists &
  recommendations, Search results (each opens a choice dialog: Original
  thumbnails / DeArrow & Original thumbnails / DeArrow & Still captures /
  Still captures), DeArrow toggle, Tap here to learn more about DeArrow, Show a
  toast if API is not available, DeArrow API endpoint
  (`https://dearrow-thumb.ajay.app`), Still video captures info, Use fast still
  captures, Video time to take still captures from
  (Beginning/Middle/End of video).
- API verification: `https://sponsor.ajay.app/api/branding?videoID=dQw4w9WgXcQ`
  returned HTTP 200 JSON with titles/thumbnails arrays;
  `https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=dQw4w9WgXcQ&time=10`
  (and `time=0`, no time) returned HTTP 200 image/webp; YouTube built-in still
  capture URLs `https://i.ytimg.com/vi/<id>/{hq,maxres}{1,2,3}.jpg` returned
  HTTP 200 for test videos.
- Implementation: `AlternativeThumbnailsPatch.kt` marks all 10 keys applied;
  `AppForgeAlternativeThumbnails.java` implements surface mode resolution,
  per-surface mode labels, video-id extraction from thumbnail URLs, DeArrow
  thumbnail/branding URL builders, still-capture URL builder (fast `hq1-3` vs
  `maxres1-3`, beginning/middle/end), branding metadata fetch and a
  `resolveThumbnailUrl(originalUrl)` helper. `AppForgeSettingsActivity` adds
  the page, per-surface choice dialogs and still-time picker.
- Verified Android 9 (`test-2123-final2`):
  - Home shows Alternative thumbnails; page renders surface rows, DeArrow
    toggle/about, API toast, endpoint input, still video captures info, fast
    still captures and still-time card.
  - Home tab dialog lists Original thumbnails, DeArrow & Original thumbnails,
    DeArrow & Still captures and Still captures; selecting stores the mode.
  - All 31 patches apply on 21.23.485; no `VerifyError`/crash.
- Known limitations / follow-up:
  - Thumbnail replacement is wired into `SpoofStreams.prepareRequest` (which
    image requests already pass through) via
    `AppForgeAlternativeThumbnails.resolveThumbnailUrl`, including `/vi_webp/`
    ids and original fallback when DeArrow is off. Verified `test-2123-final7`:
    rewrite log to `https://i.ytimg.com/vi/_euGKc9xGJA/maxres2.jpg` and spoof
    request path `/vi/_euGKc9xGJA/maxres2.jpg`.
  - DeArrow URL uses the no-timestamp endpoint (`?videoID=<id>`) when cached
    branding confirms a thumbnail (`time=0` can return HTTP 204 while no-time
    returns 200 for valid videos). `269178f` / `1.9.20-patches23` fetches
    `sponsor.ajay.app/api/branding` asynchronously on a single-thread executor,
    deduplicates pending fetches, caches successes/misses in an in-memory LRU
    (24h success freshness, 60s retry after failure), uses the best branding
    timestamp on later requests (`&time=3.92` for `dQw4w9WgXcQ`), and treats
    HTTP 404 as a DeArrow miss. `116aacf` / `1.9.20-patches31` changed the first
    request to use the immediate fallback (original for `DeArrow & Original`,
    still capture for `DeArrow & Still captures`) while branding resolves
    asynchronously; cached `hasThumbnail=true` hits still switch to DeArrow on
    subsequent binds. This avoids 404 DeArrow thumbnail requests leaving grey
    placeholders stuck until a scroll/rebind. DeArrow miss/failure falls back to
    original thumbnails for `DeArrow & Original` and still captures for
    `DeArrow & Still captures`; the API-unavailable toast is throttled and
    gated by Show a toast if API is not available.
  - Verified Android 9 (`test-2123-final11`): Home videos without DeArrow
    submissions logged `Branding miss (404) for ...`, `DeArrow miss for ...;
    using fallback`, and subsequent Home reload rewrote to original i.ytimg
    URLs; Search for `dQw4w9WgXcQ` logged `Branding loaded ... time=3.92349
    hasThumbnail=true`, `DeArrow cached ...`, and a repeated search rewrite
    used `getThumbnail?videoID=dQw4w9WgXcQ&time=3.92`.
  - Verified Android 9 (`test-2123-final29`, `116aacf` / `1.9.20-patches31`):
    with Home mode `DeArrow & Original` and DeArrow ON, first requests now log
    `Rewrote thumbnail <id> mode=DEARROW_ORIGINAL -> https://i.ytimg.com/...`
    directly (no DeArrow thumbnail 404 request); async branding misses still log
    `Branding miss (404)` / `DeArrow miss ...; using fallback`; thumbnails
    loaded within 300ms of a Home swipe with no stuck placeholder.
  - Per-surface mode resolution is best-effort based on search active/watch
    page/navigation tab; Home and Search request paths are verified, while
    Subscriptions/You/Player playlist surfaces still need focused checks.
  - Still capture URL quality mapping uses maxres1-3 (high quality) and hq1-3
    (fast/medium); Still / DeArrow & Still captures fallback and the
    API-unavailable toast path still need focused device verification.
- Follow-up tasks (for a later session):
  1. Verify Still captures / DeArrow & Still captures fallback and the
     API-unavailable toast (non-200/network failure with Show toast ON) on
     device.
  2. Verify fresh DeArrow/Still request logs on Subscriptions, You and Player
     playlist surfaces; tune surface detection if misclassified on 21.23/21.47.
  3. Verify fast vs high-quality still captures and Beginning/Middle/End still
     timing on device; ensure no network requests when all surfaces are
     Original/disabled.
  4. Consider persisting DeArrow branding cache across app restarts if needed.

### Location resets to US (external, not theme-related)
- Status: Open / external. `SetClientSettingCommand: Failed to update client
  setting: I18N_REGION` occurs even with Default White stock theme and all
  AppForge toggles disabled. Not caused by theme engine; no robust workaround
  found in AppForge. Tracked here so it is not mistaken for a theme regression;
  requires a YouTube/microG client-setting fix.

## Fixed / Regression history

- `a435e78` / `1.9.20-patches9`: ReVanced-style Shorts options (autoplay,
  background playback, feed hiding, 32 Shorts player components, Open Shorts
  with and hide navigation bar). Includes `ShortsPatch.kt`, `AppForgeShorts.java`,
  per-element proto buffer passing in the shared Elements converter hook, and
  AppForge Settings Shorts subpages. Verified on Android 9 local build
  `test-2123-shorts10`.
- `e02c78a` / `1.9.20-patches7` and `fefc86c` / `1.9.20-patches8`: full
  ReVanced-inspired ad blocker with 13 granular ad options (video, creator
  store shelf, end screen store banner, fullscreen, general, merchandise,
  paid promotion label, player popup ads, self sponsored cards, shopping links,
  view products banner, YouTube Premium promotions, Shorts). Includes
  Elements/Litho filter hook + `AppForgeAds` runtime helper, resource-ID lookup
  for ad attribution, end-screen/engagement-panel/premium-offer hooks, Shorts
  OS spoof with guide restore, and fullscreen dialog dismissal. Verified hook
  invocation and nav restoration on Android 9 local build `test-2123-ads4`.
- `7f0eaef` / `1.9.20-patches6`: runtime UI pass for Home filter chips and
  Explore/sidebar accent, Shorts shelf logo accent, YouTube Settings Downloads
  title restore, hide broken watch Download action, tint AppForge Settings
  toolbar gear. Known remaining: community-post Subscribe accent and Shorts
  shelf 3-dot menu spinner.
- `249b6d0` dark video title transient accent (yt_black3 -> text) and baseline
  light/dark styles + PivotBar hook.
- `ea178aa` You-tab inset shift after returning from YouTube Settings; playback
  PO-token cap via IOS_PRODUCER; status bar icon polarity during playback.
- `8690310` flat AppForge Settings layout, accent Subscribe/PivotBar, share
  sheet default off, removed incomplete Download Button patch.
