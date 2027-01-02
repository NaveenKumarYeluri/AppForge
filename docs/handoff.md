# Session Handoff

Last updated: 2027-01-02 (after `1.9.20-patches41`)

## Current release state

- Latest source code commit on `main`: `4cbae2f` ? `fix(theme): stabilize
  icons, avatars and runtime UI passes`
- Latest published signed patch bundle: **`1.9.20-patches41`** on release
  `v1.9.20` (verified via downloaded `appforge-patch-bundle.jar` ->
  `patch-bundle.json` with `bundleVersion: 1.9.20-patches41`; supersedes
  `1.9.20-patches40` from `bf0d212`).
- Manager APK: **`1.9.20`** (unchanged; patch-only update)
- Workflow used: `.github/workflows/patch-bundle.yml`
  (`bundleVersion=1.9.20-patches41`, `releaseTag=v1.9.20`).

## Verified batch (`4cbae2f` / `1.9.20-patches41`)

Android 9 `test-2123-final20` (Sindoor Black):
- Performance/responsiveness: fixed the self-sustaining UI pass loop by
  removing follow-up pass flags from idempotent text/icon/filter/avatar/
  surface/glyph updates, capping follow-up streaks at 12, raising the stable
  interval to 1200 ms and capping carousel-dot reapply. Paused watch CPU 3.8%
  and comments CPU 2.2% (`/proc/<pid>/stat` delta); player controls
  (minimize/more/play/prev/next/fullscreen/seek) render and respond.
- Icons: deterministic scoped row labels + signature-cached glyph types,
  no time-based generic/link fallback, unknown icons left stock; custom
  fallback glyphs scaled to 0.90 to match stock icon size; Like and Dislike
  are symmetric outline thumbs-up/down (61x57 bbox on 72 px), Report uses a
  consistent flag glyph, comment expand uses a chevron; share sheet
  Copy link/Quick Share/More and player-menu Captions/Ambient/Stable volume/
  Watch in VR glyphs retained. Carousel/comment-header dots visible
  (active white, inactive muted) and channel avatar real image retained.
- Avatars: comment/community `Visit the Community` profile pic white square
  fixed via community/channel/profile ancestor detection and white-square
  drawable/background/foreground/parent filtering; verified no white block
  and visible colored avatar on that row.
- Gradle `test jar` passes; release bundle verified via downloaded jar
  `patch-bundle.json` = `1.9.20-patches41`. Android 16 still needs Manager
  update + re-patch/reinstall verification.

## Previous verified batch (`bf0d212` / `1.9.20-patches40`)

Android 9 `test-2123-final6` (Sindoor Black):
- Remaining `patches39` issues fixed: live/channel avatar white placeholder
  neutralized/excluded from nav/player icons; action row icon labels
  resolved and null/white/black plate placeholders replaced with visible
  glyphs (Like/Dislike/Share/Download/More); description card border now
  drawn on the parent with dynamic screen margins so it aligns x48..1031
  with stats boxes; relative dates get stat boxes and stat values/labels use
  consistent white/subtle colors; Videos/About/social/hashtag/numeric chip
  icons render visible glyphs (no squares/dotted circles); hearts tint
  accent; comment/scroll passes use 80ms scroll-aware throttle with pending
  final-frame styling plus idle backoff (600ms after two unchanged passes).
- Verified: live avatar renders real channel image without white placeholder,
  action row icons visible, description border aligned with stats boxes,
  stat values white/labels subtle, Videos/About/Facebook chips visible;
  Home and paused watch idle CPU **0%** (`dumpsys cpuinfo`); Gradle
  `test jar` passes.
- Notes: `patches39` had a diagnostic build regression where recursive
  avatar-mount reflection kept the main thread at 100%; removed before final
  build and verified 0% idle CPU afterward.

Android 9 `test-2123-final4` (Sindoor Black, `patches39`, superseded):
- Fixed `patches38` regressions: idle CPU on paused watch page 0.0% (was
  ~70% due to duplicate UI passes/continuous follow-up/reflection); action row
  Like/Dislike/Share/More icons white/visible (reset ImageView imageAlpha);
  stock watch Download icon replaced in place with custom glyph (click opened
  AppForge "Download video" picker; no loading spinner/overlay); Save bookmark
  and Report flag fallback glyphs white and normal-sized; player More submenu
  icons (Loop/Ambient mode/Stable volume/Sleep timer/Watch in VR/Help) visible
  white glyphs; live/channel avatar white placeholder darkened until real
  image loads; existing border/RYD/description fixes retained.
- Verified: CPU idle 0%, action row visibility, Download picker, More sheet
  Save/Report icons, player More submenu icons, live avatar no white square.

Android 9 `test-2123-final3` (Sindoor Black, `patches38` base fixes):
- Watch UI issues 1-18: Date/Views/Likes detail icons visible (drawable-cache
  fix + tint normalization/reapply); Show transcript outlined pill; RYD inline
  label placed under Like pill (container padding fix); custom drawn watch
  Download overlay scoped only to the watch action row (hidden in
  comments/description/Home); `ElementsDrawable` placeholder plates skipped
  and fallback glyphs for Report/Save/Share/Like/Dislike/Download/link/loop/
  play/more (verified More-sheet Save/Share/Report glyphs); comment sort chip
  accent borders; comment preview/community cards, prompt inputs and chat
  input pills bordered; carousel dots detected on wide header rows; stats/
  date/hashtag/location chips and description block on elevated borders;
  disabled Captions row distinct surface; live avatar white-square drawables
  neutralized.
- Verified: More sheet icons no longer squares; Description Show transcript
  border, stats/hashtag/description surfaces, input pill border, Date/Views/
  Likes icons; RYD label position; Download overlay hidden on Description.
- Remaining: carousel-dot live visual on a community-card video, Android 16
  re-test after bundle update.

## Verified batch (`c50de92` / `1.9.20-patches37`)

Downloader fixes + controls/history (Android 9 `test-2123-dl12` / `dl15` /
`dl17`):
- 403/throttling root cause: googlevideo throttled plain/open-ended GETs
  (~30-40 KB/s, sometimes HTTP 403). Switched metadata priority to
  `IOS_PRODUCER -> IOS -> visionOS` with valid iOS device fields, media fetches
  use a raw TLS socket bound to the metadata request's local address and
  bounded 2 MiB `Range` chunks, follow 302 redirects, stop at Content-Length,
  refresh URLs once on 403, retry unbound, and use unique per-task temp dirs.
- Verified 1080p H.264+AAC MP4 from `l4hmy11Yot8` (262,641,003 bytes) and
  240p MP4 (25,827,813 bytes; `vide`/`soun`, 709.7 s), plus 144p MP4
  (17,197,352 bytes).
- Added Pause/Resume/Cancel broadcast actions on notifications and live active
  rows in AppForge Settings -> Downloads; Cancel also aborts inside the mux
  loop. Verified Pause stops chunk requests, Resume continues, Cancel removes
  the task and records it Cancelled.
- Added persistent SharedPreferences download history (completed/failed/
  cancelled, max 100, unique IDs across sessions) with Settings Open / Delete
  file / Remove / Clear history. Verified history list and OPEN button render;
  MediaStore lookup added for Android 9 file paths.
- Watch Download click listener now calls `AppForgePlayer.
  inAppDownloadButtonOnClick` so external-downloader priority is preserved.
- AppForge Settings category icons enlarged from 20sp/36dp to 24sp/40dp.
- Dark/grey theme follow-ups: neutralize light-neutral `uhe`/ColorDrawable/
  GradientDrawable placeholders and nested avatar shapes at small sizes;
  expanded dark icon action-label remap; restricted Shorts shelf icon
  replacement to parents containing a "Shorts" label.
- Android 16 target 21.47.483: added `shorts_lockup` to Shorts feed
  identifiers. Bundle update required on device (Manager update flow); Android
  16 theme/community-post verification and remaining user theme screenshots
  remain open.

Older in-app downloader batch (`8435450` / `1.9.20-patches36`):
- Dialog, grouping, video+audio muxing, audio-only formats, Settings page and
  Manager Player option remain as verified on `test-2123-dl7`.
- Known limitation: VP9/Opus WebM video+audio muxing is omitted (Android 9
  MediaMuxer rejects WebM tracks); live/HLS-only unsupported. Pause ignored
  during mux/save (Cancel available).

Earlier verified batches:

In-app downloader (`8435450` / `1.9.20-patches36`, verified `test-2123-dl7`):
- Replaced YouTube's watch Download action with AppForge's own picker; the
  action was non-clickable under logged-out microG and `AppForgeTheme` makes it
  clickable for the current video while preserving YouTube's
  `OfflineVideoCommand` hook for playlist/Mix/related Download actions (same
  shared command; those menus did not show Download in the current logged-out
  feed).
- Picker layout: scrollable radio list grouped under **Video:** and
  **Audio Only:**; each row shows small format caption, larger quality, and
  right-aligned size (e.g. `MPEG-4 · H.264 + AAC` / `1080p` / `80.5 MB`;
  `M4A · AAC` / `131 kbps` / `3.3 MB`; `WebM · Opus` / `137 kbps` / `3.3 MB`).
- Verified 1080p H.264+AAC MP4 download: 84,394,453 bytes, retry after a
  connection reset resumed and completed; file parser confirmed one `vide`
  and one `soun` handler track, 213 s duration. Verified audio-only M4A AAC
  (3,449,447 bytes) and WebM Opus (3,433,755 bytes) saved to
  `Download/AppForge` with completion notifications.
- Verified AppForge Settings → Downloads page (Use AppForge downloader toggle,
  default quality, location/format notes). Manager Player patch now exposes the
  **In-app downloader** option (default on); `PlayerOptionsTest` updated.
- Known limitation: VP9/Opus WebM video+audio muxing is omitted because Android
  9 MediaMuxer rejects WebM tracks (`Failed to add the track to the muxer`);
  video+audio downloads are MP4 H.264/AAC up to 1080p. Audio-only WebM Opus is
  available as a direct download. Live/HLS-only streams are not yet supported.

Dark UI sweep (`e8759a6` / `1.9.20-patches35`, verified `test-2123-final81`):
- Dialog/bottom-sheet windows: `ThemePatch.injectDialogWindowHook` hooks
  Dialog subclasses and `AppForgeTheme.attachDialog` attaches attach/preDraw/
  globalLayout listeners plus a 500 ms visible-dialog pass. Verified watch
  More menu Save/Report icons light (`#F2F2F2`), player settings/More menu
  icons readable and Captions unavailable styling present.
- Dark icon remap: `remapDarkImageView` detects dark monochrome action icons
  through state-aware offscreen rendering (including StateListDrawable `twa`
  icons); channel Videos/About and expanded description stats icons stay
  readable. Temporary icon diagnostics were removed before release.
- Surfaces: video-tinted `uhe`/Cairo card surfaces, litho description/stats
  cards (`#232A38`/`#342527`) and `InsetDrawable`/`LayerDrawable` panels
  normalize to neutral surfaces (`#2B2C2F`/`#28292B` on Kumkum Grey). The
  description card and stats boxes are neutral, not palette-tinted.
- Comments: sort chips selected = accent pill (`#EF5350`) + white text,
  unselected = neutral surface (`#2A2B2D`) + white text; selection is tracked
  from chip view state for Litho TextDrawables. Default profile avatar on
  `@KShivanna-n6t` renders its normal green default avatar with white letter,
  no theme accent (`EF5350` pixels = 0 in header).
- Mix: playlist panel current/other rows use neutral surface (`#2A2B2D`);
  after selecting another video from the Mix panel the current row stays
  neutral and the posted-video Mix bar uses the theme background (`#1E1F22`)
  with light text (`#F2F2F2`) and accent actions (`#EF5350`), replacing the
  video-sampled pastel gradient. `stylePlaylistEntryBar` replaces the stock
  drawable by identity and guards draw-time updates.
- Live chat: on active live stream `gCNeDWCI0vo`, `live_chat_content`,
  `live_chat_action_panel`, VEM card (`InsetDrawable`) and subscriber-only card
  are dark neutral (`#2A2B2D`) with light text (`#F2F2F2`); `SIGN IN TO CHAT`
  button uses accent (`#EF5350`) with white text.
- Home Audio Dubbed icon: generic dark monochrome icon remap covers the
  drawable-based badge/icon path, but an Audio Dubbed badge was not surfaced in
  the test feed for a direct pixel capture.
- Restored **Chandan White** (Normal Themes -> Chandan White) after testing and
  verified white Home background (`#FFFFFF`) with dark text (`#0F0F0F`); no
  runtime diagnostics remain in source.
- Download: stock watch Download remains intentionally hidden because it spins
  forever on microG clones (patches6 behavior).

Theme ordering + dark UI batch (`718f34b` / `1.9.20-patches34`, verified
`test-2123-final54`):
- Theme picker ordering: `ThemeCatalog` now groups stock (`Default White`,
  `Default Dark`) -> white (`Chandan White`, `Lotus White`, `Neelkanth White`,
  `Mehndi White`, `Haldi White`, `Kumkum White`, `Jamun White`) -> black ->
  grey -> Material You without changing theme IDs/selectors. Verified AppForge
  Settings normal-theme list starts Default White/Dark then Chandan/Lotus/
  Neelkanth/Mehndi white themes in order with the Android 9 Material You
  warning; restored Chandan White afterward.
- Dark interface styles: `ThemePatch.injectInterfaceThemeHook` now hooks
  `(Context, enum)` methods containing `Theme.applyStyle` across DEX files and
  calls `AppForgeTheme.chooseInterfaceTheme`; `AppForgeTheme.applyToActivity`
  resolves the manifest/application style at startup, so YouTube Cairo/Litho
  dark styles apply (previous hook missed enum/target cross-dex split).
- Dark icons/buttons: `remapDarkImageView` color-filters action ImageViews to
  theme text/accent and remaps tint/color filters; verified on Kumkum Grey
  (`#1E1F22` bg, `#EF5350` accent): watch Like/Dislike/Share/More actions have
  `#F2F2F2` icon/text pixels, comments Like/Dislike/Reply actions have
  `#F2F2F2` pixels, Home row 3-dot Action menu has `#F2F2F2` pixels, and
  selected/active actions stay accent.
- Mix playlist bar: `stylePlaylistEntryBar` (id `playlist_entry_point_bar` /
  `thumbnail_notification_bar`) tints the bar background drawable to the
  active AppForge background with `SRC_IN`, replacing the video-derived light
  `#D4D9E1`/`#E1DBD4` beige bar; verified on Kumkum Grey bar background
  `#1E1F22` with `#F2F2F2` text and accent actions.
- Expanded video details: `remapDarkTextView` now updates TextView spans,
  existing `Layout` `TextPaint` color/filter, and tints monochrome dark
  `ImageSpan` bitmaps (YouTube stats values/counts are bitmap spans); dark
  saturated body text maps to theme text, palette links (`#065FD4`, blue
  luminance >=55) map to accent, and body dark navy (`#071739`) maps to theme
  text via the luminance threshold. `beforeTextDrawableDraw` falls back to
  `Layout.getText()` when a TextDrawable has no `f` text field. Verified on
  `dQw4w9WgXcQ`: description body text `#F2F2F2`, hashtags/links `#EF5350`,
  stats numbers/date `#F2F2F2`, labels subtle `#C2A8A8`, no `#0F0F0F`
  unreadable text; follow-up UI pass (`UI_PASS_CHANGED`) settles remaps after
  event-driven updates.
- Remaining dark follow-up: the watch description/stats card surface itself is
  still video-tinted (observed `#232A38` slate blue on Kumkum Grey) rather than
  pure neutral grey; normalize Cairo card surfaces in a future pass. Broader
  dark/grey sweep (dialogs, Shorts, YouTube Settings) still pending.
- Restored Chandan White after testing and verified white Home background
  `#FFFFFF` with dark text `#0F0F0F`; no `VerifyError`/fatal exceptions.

Playback HLS-only fallback fix (`99eeb65` / `1.9.20-patches33`, verified
`test-2123-final32`):
- `C8tl0JmF6rA` (TeluguBhaktiSongsLive "LIVE:"-titled VOD) and live stream
  `0jJNfovfFqs` failed with `There was a problem while playing` /
  `PlaybackServiceException` / `fmt.noneavailable invalidStreamingData`:
  IOS_PRODUCER returned an HLS-only PlayerResponse (`manifest.googlevideo.com`,
  828/869 bytes) which was accepted as spoofed streamingData with no playable
  formats.
- Fix: `SpoofStreams.hasMediaUrls` now requires a playable `videoplayback` /
  direct media URL and rejects `manifest.googlevideo.com` HLS-only responses;
  the check is applied to every fallback client. Verified Android 9:
  ios_producer HLS response rejected, VisionOS returned 10,698-byte VOD /
  11,129-byte live streams and both videos played; `dQw6...` still plays via
  IOS_PRODUCER; more/description sheet and comments sheet open normally on the
  error-page video after the fix.

Theme/Dark/Ads + channel-row follow-up (`97e425d` / `1.9.20-patches32`,
verified `test-2123-final31`):
- Channel row false-positive fix: `styleSubscribeContainer` /
  `styleSubscribeButton` now match whole-word `subscribe` descriptions
  (`isSubscribeActionDescription`), so clickable rows like
  `New Bhakti Tv 45.3K subscribers` are no longer painted with the accent
  background. Recycled subscribe containers restore their original background
  when they stop matching. Watch/channel Subscribe actions (`Subscribe to ...`)
  still get the full accent pill + white text (verified 18,372 accent / 0 dark
  pixels on Chandan White; accent-colored full pill on Chakra Grey/Kajal
  Black).
- Dark/grey theme text: stock light-theme neutral text colors remained in
  Litho TextDrawables/TextViews in dark/grey themes (#0F0F0F primary /
  #606060 secondary on #1E1F22/black backgrounds). Added active theme palette
  cache + runtime remap in `AppForgeTheme.beforeTextDrawableDraw` and
  `remapDarkTextView`, mapping dark neutral text to theme text/subtle while
  preserving colored/accent/white text. Verified Android 9 on Chakra Grey:
  Home title `#F2F2F2`, metadata `#ADB8C8`, watch title `#F2F2F2`, comments
  `#F2F2F2`, Subscribe accent `#64B5F6`; on Kajal Black: Home/watch title
  `#FFFFFF`, secondary `#B0B0B0`, Subscribe accent `#FF8A3D`, AppForge
  Settings surface `#232323` on black. Theme restored to Chandan White after
  testing.
- Products-in-video ad hiding: expanded `VIEW_PRODUCTS_PATTERNS`
  (`product_sticker`, `shopping_overlay`, `product_overlay`, `product_tag`,
  `product_shelf`, `product_banner`, etc.), added proto-buffer text match for
  `products in this video` / `product in this video`, and a runtime TextView
  overlay fallback (`AppForgeAds.applyRuntimeUi`). The Home feed did not
  re-show the product label during `final31` scrolling, so live visual
  confirmation remains in the next session (logcat debug lines:
  `AppForgeAds: Filtered view-products ...` or `Hid products-in-video overlay
  view`).

Profile pics / image loading follow-up (`116aacf` / `1.9.20-patches31`,
verified `test-2123-final29`):
- Root cause of "profile pic is Shorts icon": `maybeTintShortsShelfIcon`'s
  heuristic (108px left ImageView + >=800px parent + trailing 3-dot icon +
  parent <=220px) matched Home channel avatar rows (204px tall) and replaced
  their drawables with the accent Shorts logo, disturbing pending avatar loads.
  Restricted to unlabeled Shorts shelf header rows (description must be empty,
  parent height <=190px). Avatar neutral placeholder filter now applies to the
  `VectorDrawable` itself instead of the ImageView, so loaded avatar bitmaps
  are never tinted or held back.
- Root cause of thumbnails needing scroll: with Alternative thumbnails
  `DeArrow & Original`/`DeArrow & Still captures` enabled, first requests used
  the DeArrow thumbnail URL before branding was known; 404s left placeholders
  stuck until a later scroll/rebind retried the fallback. `resolveThumbnailUrl`
  now returns the immediate fallback (original/still) on first request while
  branding resolves asynchronously; cached `hasThumbnail=true` hits still use
  DeArrow.
- Verified `final29`: DeArrow mode logs rewrite directly to original
  `i.ytimg.com/.../hq720.jpg`/`hqdefault.jpg`, async branding misses logged
  without blocking; a Home swipe captured 300ms later already had rich thumbnail
  content in all bands (no grey placeholder stuck). Home avatars show actual
  channel photos (thousands of unique colours), no Shorts replacement and no
  accent pixels.
- Regression re-check: full accent watch Subscribe pill still 18,372 accent /
  0 dark pixels; inline RYD label still at `470,1140-848,1169`.

Theme/Subscribe + RYD follow-up (`276fe3b` / `1.9.20-patches30`, verified
`test-2123-final28`):
- Profile/image accent bleed: default channel avatars (`Go to channel`
  108x108 `VectorDrawable`) are color-filtered to neutral text blend, and
  accent-filled `uhe` image placeholder backgrounds are color-filtered to a
  neutral placeholder. Home channel avatars measured 0 accent pixels; no large
  accent thumbnail/profile placeholder blobs on Home after fresh launch and
  scrolling. (Follow-up `116aacf` / `patches31` found the Shorts-icon profile
  pic root cause was `maybeTintShortsShelfIcon` matching labeled avatar rows;
  fixed there and avatar filter now targets the drawable itself.)
- Watch Subscribe full pill: the watch Subscribe is a Litho `ComponentHost`;
  its background mount drawable (`gng`, bounds 233x96) was still drawing the
  stock dark pill around the inner accent TextDrawable pill. `styleSubscribeContainer`
  now matches clickable Subscribe containers, and
  `recolorSubscribeHostBackground` tints the mounted background drawable accent
  via `SRC_IN` color filter. Verified Subscribe box `156,930-388,1025`: 18,372
  accent pixels, 0 dark pixels, 3,081 white pixels (white Subscribe text).
- RYD inline label still rendered at OCR `470,1140-848,1169` on
  `dQw4w9WgXcQ` (`Likes: 20M  Dislikes: 2.6%`) and stays hidden on Home.
- Community-post Litho Subscribe TextDrawable pill path remains as verified in
  `f8f3be9` / `patches29` (`test-2123-final22`/`final23`).

Theme/Subscribe + RYD inline batch (`f8f3be9` / `1.9.20-patches29`, verified
`test-2123-final22` / `final23`):
- Theme accent bleed: `yt_black1`, `material_grey_850/900`, raw baseline
  `black1` and opaque dark custom Drawable remap no longer map to accent (now
  neutral text/bg), removing accent-filled profile/image placeholders and other
  unintended accent surfaces. Home accent components no longer contain the
  large avatar/placeholder accent blob; themed buttons/selected controls still
  use accent.
- Subscribe buttons now match other filled buttons: accent background + white
  text. Watch-page Subscribe box `150,920-400,1040` measured 18,309 accent
  pixels and 10,592 white pixels; community-post Litho Subscribe pill measured
  9,954 accent + 9,067 white pixels with 0 dark pixels (previously accent text
  only). Implemented via TextView runtime background styling and a TextDrawable
  draw hook (`beforeTextDrawableDraw`) that draws the pill without replacing the
  drawable/touch spans.
- RYD overlay: removed from the top-right AppForge overlay bar. It now renders
  a neutral `Likes: 20M  Dislikes: 2.6%` label below the watch-page Like/Dislike
  row (OCR `470,1140-848,1169` on `dQw4w9WgXcQ`) only while the watch player is
  visible; navigating to Home hides it completely (no `Likes:/Dislikes:` OCR).
  Stale overlay bars are also removed outside the watch player.

Theme final item (`30f257f` / `1.9.20-patches28`, verified `test-2123-final21`):
- Reproduced the community post card Subscribe color before the fix: OCR box
  `509,348-678,381` / `654,1208-821,1241`, pixels `(15,15,15)` dark text on
  white with 0 accent pixels; view dump showed Litho
  `ComponentHost` rows without TextView children.
- Fix enumerates ComponentHost mount items via `a()`/`b(int)` (mount items are
  in `ComponentHost.a` sparse map, not the auxiliary `g` list), finds
  TextDrawable entries containing the word `Subscribe`, and recolors dark
  Layout TextPaint/ColorStateList and dark/absent ForegroundColorSpans to the
  active custom theme accent; white labels and stock themes remain untouched.
- Verified on `test-2123-final21`: the Home community post card Subscribe OCR
  box `654,1208-821,1241` now contains **1112 exact saffron pixels
  `(224,123,0)` and 0 dark pixels** (previously 1112 dark pixels `(15,15,15)`),
  matching the Chandan White accent. Debug log overflow path was not triggered;
  no `VerifyError`/crash.

Using local test build `test-2123-final14` for `9a261b8`:
- RYD persistent cache: first launch fetched and displayed `dQw4w9WgXcQ`
  (`Loaded likes=19602347 dislikes=524513 ...`); after force-stop/relaunch the
  app logged `AppForgeRYD: Loaded cached likes=19602347 dislikes=524513
  stale=false for dQw4w9WgXcQ` and immediately refreshed the overlay label
  (`Overlay bar ryd:Likes: 20M  Dislikes: 2.6%`) from SharedPreferences without
  waiting for a network fetch. Stale-cache fallback + API unavailable toast were
  not triggered on device yet.

Using local test build `test-2123-final13` for `f18ef72`:
- Seekbar custom color on the custom-drawn `iuu` InlineTimeBar: enabling
  Enable custom seekbar color logged
  `AppForgeSeekbar: Tinted custom timebar main=ffff0000 accent=ffff0000`
  in fullscreen `dQw4w9WgXcQ`; screenshot pixel analysis confirmed red pixels
  across the timebar bounds `36,845-1505,949` (progress bar area). The helper
  reflects into the `iuu` palette (`Liuv`/`Lkdc` Paint fields), preserving
  originals for restore when disabled. Custom accent uses the same palette
  mapping; a distinct main/accent color visual check is still pending.

Using local test build `test-2123-final12` for `efc9449`:
- Debug logging OFF (default): launching/playing `dQw4w9WgXcQ` produced no
  `AppForge*` runtime logs in logcat.
- Enabled Debug logging + Log protocol buffer + Log stack traces + Show toast
  on AppForge error in Miscellaneous -> Debugging: playback restored helper
  logs (`AppForgeSpoof`, `AppForgeRYD`, `AppForgePlayer` overlay label) and
  added compact proto summaries (`request body len=... preview=...`,
  `ios_producer response len=12380 preview=...`).
- Export debug logs logged `AppForgeMisc: Exported debug snapshot to clipboard`;
  the snapshot now appends `Recent AppForge logs` from the in-memory ring.
  Clear debug logs clears the ring. Show toast on error path is wired through
  `AppForgeLog.warn(..., Throwable)` but was not triggered on device yet.

Using local test builds `test-2123-final10` / `test-2123-final11` for `269178f`:
- RYD overlay formatting verified visually with all three formatting toggles
  enabled (`Dislikes as percentage`, `Show estimated likes`): logcat
  `AppForgePlayer: Overlay bar ryd:Likes: 20M  Dislikes: 2.6%` and OCR of the
  watch page top-right label `Likes: 20M  Dislikes: 2.6%`.
- Alternative thumbnails DeArrow branding/cache/fallback verified:
  - Home (DeArrow & Original): first pass requests
    `https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=<id>` and
    fetches branding asynchronously; videos with no DeArrow submission return
    HTTP 404 and log `Branding miss (404) for <id>` / `DeArrow miss for <id>;
    using fallback`, then subsequent Home reloads rewrite to the original
    `i.ytimg.com` URLs.
  - Search (DeArrow & Original): `dQw4w9WgXcQ` logged
    `Branding loaded for dQw4w9WgXcQ time=3.92349 hasThumbnail=true`,
    `DeArrow cached dQw4w9WgXcQ time=3.92349`; after returning to Home and
    repeating the search, the rewrite used
    `https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=dQw4w9WgXcQ&time=3.92`.
  - Existing rewrite/fallback log from `test-2123-final7` also remains valid.
  - Still captures / DeArrow & Still captures fallback path is coded and uses
    the existing still URL builder but still needs a focused visual check;
    API-unavailable toast path (non-200/network failure with Show toast ON) has
    not been triggered on device yet.

Using local test builds `test-2123-final7`, `test-2123-final8` and
`test-2123-final9` for `3904ee9` + `8cc398a` runtime batch:
- Seekbar tap-to-seek and slide-to-seek verified in fullscreen `dQw4w9WgXcQ`
  (`Seekbar seek to 77937ms (37%)`, `106500ms (50%)`, etc.) using the fixed
  `time_bar_total_time` duration parsing and `AppForgePlayer.seekPlayerToMs`;
  pull-up precise-seeking guard is wired best-effort in the shared touch hook.
- RYD percentage/estimated labels were earlier unverified; verified on
  `test-2123-final10` (`Likes: 20M  Dislikes: 2.6%`).
- Alternative thumbnails rewrite now works through
  `SpoofStreams.prepareRequest`: on `test-2123-final7` switching DeArrow off
  logged `AppForgeAlternativeThumbnails` rewrite to the original thumbnail and
  the spoof request path `/vi/_euGKc9xGJA/maxres2.jpg`. DeArrow/Still fresh
  request logs from the Home feed still need a focused check after toggling the
  surfaces (uninstall/cache limits prevented observing the fresh DeArrow fetch).
- Video custom tap-and-hold speed verified on `test-2123-final9`: holding the
  player logged `AppForgeVideo: Touch hold speed 2.0x` and releasing logged
  `AppForgeVideo: Touch hold speed restored 1.0x`. Three touch hooks coexist in
  `qhd.s` in order Seekbar -> SwipeControls -> Video -> original.
- Misc Bypass image region restrictions is wired into the same
  `SpoofStreams.prepareRequest` image URL path (`AppForgeMisc.rewriteImageHost`
  for yt3/lh3 URLs) but no live yt3/lh3 request log was captured yet.
- SponsorBlock skip/undo overlay visual retest and Seekbar hide/large/color
  visuals remain pending on device.

Using local test build `test-2123-final2` (Seekbar + Alternative thumbnails
final menus, `bff7063`):
- AppForge Settings home shows Seekbar and Alternative thumbnails cards after
  Swipe controls.
- Seekbar page renders all 10 options and color inputs (`#FFFF0000`).
- Alternative thumbnails page renders per-surface rows, DeArrow toggle/about,
  API toast/endpoint, still video captures info, fast still captures and
  still-time card; Home tab dialog lists Original thumbnails, DeArrow &
  Original thumbnails, DeArrow & Still captures and Still captures.
- DeArrow API checks: `sponsor.ajay.app/api/branding?videoID=dQw4w9WgXcQ`
  returned JSON; `dearrow-thumb.ajay.app/api/v1/getThumbnail?...` returned
  image/webp; YouTube still URLs `maxres2.jpg`/`hq2.jpg` returned 200.
- All 31 patches apply on 21.23.485; DEX inspection confirmed both Seekbar and
  SwipeControls touch hooks are injected before `qhd.s` original touch
  dispatch; no `VerifyError`/crash. Runtime thumbnail replacement hook and
  focused tap/slide-to-seek device test remain documented follow-ups.

Using local test build `test-2123-swipe5` (Swipe controls menu port, `55375e9`):
- Swipe controls page renders Enable brightness gesture, Enable volume gesture,
  Enable press to swipe gesture, Enable haptic feedback, Save and restore
  brightness, Enable auto-brightness gesture, Swipe overlay style, opacity,
  brightness/volume colors, text size, timeout, magnitude threshold and volume
  sensitivity.
- In fullscreen `dQw4w9WgXcQ`, left-side upward swipe logged
  `AppForgeSwipe: Swipe start kind=1`, `Brightness set 45% ... 100%` and OCR
  confirmed `Brightness: 100%` overlay.
- Right-side upward swipe logged `Volume set 2/16 ... 10/16` and OCR confirmed
  `Volume: 63%` overlay.
- Exiting fullscreen restored brightness (`Restored brightness -1.0`).
- All 29 patches apply on 21.23.485; no `VerifyError`/crash. Remaining Swipe
  controls follow-ups are tracked in `docs/known-issues.md`.

Using local test build `test-2123-ryd3` (Return YouTube Dislike menu port,
`be66c76`):
- AppForge Settings home shows Return YouTube Dislike; page renders enable,
  Show dislikes on Shorts, incognito limitation, Dislikes as percentage,
  Compact Like button, Show estimated likes, Show API toast and
  ReturnYouTubeDislike.com about link.
- RYD API was probed before porting from Windows and later on-device: HTTP 200
  JSON for multiple videos; `dQw4w9WgXcQ` loaded
  `likes=19599733 dislikes=524443 rating=4.8957... views=1849346995`.
- Enabling RYD and opening `dQw4w9WgXcQ` logged
  `AppForgeRYD: Loaded likes=19599733 dislikes=524443 ...` and
  `AppForgePlayer: Overlay bar ryd:Dislikes: 524K`; OCR confirmed the
  `Dislikes: 524K` overlay label rendered at the top-right of the watch page.
- All 28 patches apply on 21.23.485; no `VerifyError`/crash. Remaining RYD
  follow-ups are tracked in `docs/known-issues.md` (native Like/Dislike button
  injection/compact styling, Shorts surface detection, percentage/estimated
  likes visual checks, persistent cache/API error UX).

Using local test build `test-2123-sb1` (SponsorBlock menu port, `a49f099`):
- AppForge Settings home shows SponsorBlock; SponsorBlock page renders Enable
  SponsorBlock, Appearance rows, duration cards (`5 seconds`), all 10 category
  rows with descriptions/behavior/color, Creating new segments, General, Stats
  and About.
- Category dialog renders five behaviors, color editor `#00D400`, Reset color/
  Cancel/OK; changing Music: Non-Music Section to `Show a Skip button`
  persisted and updated row summary to
  `Behavior: Show a Skip button · #FF9900`.
- SponsorBlock Import / Export dialog opens JSON (`"enabled": true`, category
  behaviors/colors) with Copy/Cancel/Import.
- Enabling SponsorBlock and opening Despacito (`kJQP7kiw5Fk`) loaded 3 segments
  (`AppForgeSponsorBlock: Loaded 3 segments for kJQP7kiw5Fk`) and auto-skipped
  `music_offtopic 0:00-0:21 behavior=skip`; Stats updated to
  `You've skipped 1 segment` / `That's 21 seconds`.
- With Music: Non-Music Section set to Show a Skip button, Despacito logged
  `AppForgeSponsorBlock: Showing skip button for music_offtopic`.
- All 27 patches apply on 21.23.485; no `VerifyError`/crash. Remaining
  SponsorBlock follow-ups are tracked in `docs/known-issues.md` (seekbar color
  markers, voting/square/length/create-segment UI, leaderboard tracking, undo
  visual test, mute/full actions, external JSON compatibility, numeric/URL
  dialogs, GMS ClassValue stack trace noise, refetch after settings change).

Using local test build `test-2123-misc2` (Miscellaneous menu port, `cf0aef3`):
- AppForge Settings home shows Miscellaneous; page renders Debugging, GmsCore,
  Spoof video streams, Bypass image region restrictions, Bypass URL redirects,
  Disable 'Sign in to TV' popup, Import / Export, Open links in browser,
  App language, Sanitize sharing links and Spoof device dimensions.
- Debugging page renders all 7 entries; Export debug logs copies snapshot
  (`AppForgeMisc: Exported debug snapshot to clipboard`), Clear debug logs
  logs/toasts, Feature flags manager shows info toast.
- GmsCore page: Open GmsCore Settings launches microG settings activity;
  Check for GmsCore updates toggle renders.
- Spoof video streams page renders toggle, Default client (Default (AppForge)/
  Android Reel/Android Reel (no auth)/Android Studio/Android VR/visionOS),
  side-effects info, Allow Android VR AV1 and Show in Stats for nerds. Back from
  Default client returns to Spoof video streams.
- Import / Export dialog opens with JSON, Copy copies to clipboard; App
  language page shows Default/English.
- Enabling Disable 'Sign in to TV' popup logs `AppForgeMisc: Sign in to TV
  watcher active` on launch; default spoof stream fetch still uses IOS_PRODUCER
  (`Fetched IOS_PRODUCER streams`); selecting Android Reel logs
  `Fetched preferred ANDROID_REEL streams` and remains playable.
- All 26 patches apply on 21.23.485; no `VerifyError`/crash. Remaining
  Miscellaneous follow-ups are tracked in `docs/known-issues.md` (image-host/
  URL-redirect hooks, debug log gating/proto logging, feature flag editor,
  GmsCore update check, Stats client label, Android Studio client verification,
  App language translation, share-sheet sanitisation, device-dimension spoofing,
  real Sign in to TV popup).

Using local test build `test-2123-video1` (Video menu port, `b85e8de`):
- AppForge Settings home shows Video; Video page renders all 19 options with
  matching order and choice pickers (mobile/Wi-Fi quality, Shorts quality,
  default playback speed).
- Setting Default playback speed to `1.5x` and opening a video logged
  `AppForgePlayer: Playback speed set to 1.5` and
  `AppForgeVideo: Applied startup playback speed 1.5x`.
- Force AVC, Disable HDR and default quality filters are wired into
  `SpoofStreams`; the test IOS_PRODUCER stream returned no filtered formats, so
  codec/HDR/quality-limited verification is still pending.
- All 25 patches apply on 21.23.485; no `VerifyError`/crash.
- Remaining Video follow-ups are tracked in `docs/known-issues.md` (Shorts
  quality runtime, quality hint/menu/audio-language hooks, custom tap-hold and
  old speed menu hooks, native YouTube speed-menu customisation).

Using local test build `test-2123-general3` (General menu port):
- AppForge Settings home shows General; General page mirrors ReVanced Extended
  General order: Custom filter, Navigation buttons, Toolbar, Change start page,
  Always change start page, Disable translucent status bar, Enable gradient
  loading screen, Header logo, Layout form factor, Remove viewer discretion
  dialog, Restore old settings menus, Show AppForge setting icons, Disable bold
  icons, Show settings search history, Splash screen style (+ Spoof app version
  rows when the optional Spoof app version patch is applied).
- Custom filter (`video_lockup_with_attachment`) filters watch-page related
  cards (`Filtered general-custom-filter`).
- Toolbar Hide Notifications + Hide Search removes both toolbar buttons.
- Navigation buttons Hide Shorts + Hide labels + narrow relayout the bottom
  navigation (`Hidden navigation tab SHORTS`, `Hid navigation button labels`,
  `Applied narrow navigation buttons`).
- Header logo `AppForge` shows a custom AppForge text logo in the toolbar.
- Change start page `Subscriptions` opens the Subscriptions feed on launch
  (`Opening start page SUBSCRIPTIONS`).
- Layout form factor `Tablet` applies a tablet configuration without crash.
- Viewer discretion watcher is active on Android 9 (`Viewer discretion watcher
  active` log) after enabling Remove viewer discretion dialog; gradient and
  black-and-white loading-screen background hooks were added in `155fb39`
  (`test-2123-general6`), but visual startup verification still showed the
  stock white loading skeleton.
- No `VerifyError`/crash; all 24 patches apply on 21.23.485.
- General follow-ups are tracked in `docs/known-issues.md` (viewer discretion
  dialog auto-accept test video, old settings menu hook, settings search
  history, visual status bar/gradient/splash checks, start-page category deep
  links, Spoof target list).

Using local test build `test-2123-known6` (includes the known-issues fixes from
`693168c` / `1.9.20-patches12`):
- Player -> Hide related videos: watch-page related list is hidden
  (`AppForgePlayer: Filtered player-related-videos` on
  `video_lockup_with_attachment`); returning to Home still shows feed cards
  (no Home filtering), and no crash/`VerifyError`.
- Player -> Enable loop video: on "Me at the zoo" (19 s), each
  `Playback reached ENDED` is followed by `Looped video` and playback repeats
  every ~19-20 s without repeated seek/log spam.
- All 23 patches apply on 21.23.485; no `VerifyError`/crash on launch, settings,
  action menu, watch page or Home.

Using local test build `test-2123-feed3` (includes the Feed options from
`5bfc50d`):
- AppForge Settings -> Feed renders Channel page, Filter bar and Hide keyword
  content subpages plus all main Feed switches; Settings back navigation now
  works from Player/Feed pages and all subpages.
- Patcher applied `Feed Resources` and `Feed`, with all 13 Feed hook steps
  succeeding: element filter, album cards, latest videos button, floating
  microphone, feed/search/related filter bars, show more button, subtitle
  cleanup, doodles, channel tabs, feed flyout menu, you may like section.
- Verified on device: community post hiding, visual spacer hiding, view-count
  and upload-time removal (`2d ago`, `1mo ago`), keyword filtering on Home and
  search results, channel tab filter removes `Shorts`, links preview and
  Subscribe hide on a channel page, feed overflow filter removes
  `Not interested`, doodles replaced with regular wordmark, search filter bar
  hidden in search results, floating microphone hook runs, no
  `VerifyError`/crash.
- Remaining Feed follow-ups are tracked in `docs/known-issues.md`: You may like
  suggestion test, related/history filter bar on signed-in surfaces, show more
  / album cards / Latest videos visual checks, and search-bar suggestion keyword
  edge case.

Using local test build `test-2123-player5` (includes the Player options from
`0280d83`):
- AppForge Settings → Player renders all seven submenus (Action buttons,
  Comments, External downloads, Flyout menu, Haptic feedback, Miniplayer, Video
  description) and the main Player switches/sliders. Miniplayer type chooser
  lists Disabled/Default/Minimal/Modern 1-4; External downloads shows the
  downloader package field.
- Patcher applied `Player Resources` and `Player`; DEX probe verified all hooks
  injected: shared element filter chain, `Lngg.G/F` overlay/controls view hooks,
  `Lngd.mA` overlay buttons container, `YouTubePlayerViewNotForReflection.onLayout`
  ambient color, `Lahmb.a` rolling numbers, `Laovu` double-tap chapters,
  `Lahny.U` popup panels, `Lapqz.aF` playback state, `Laozw.v` video id,
  `Life.e` external downloader, end screen card view methods, miniplayer
  `Lppw`/`Lbpak`/`Lndu` hooks and granular `skipHaptic` guards.
- Hide Share + Hide Like and Dislike hides action buttons; Hide comments section
  removes comments; Hide video title removes overlay heading. Logs:
  `AppForgePlayer: Filtered action-share/comments-section/player-video-title`.
- Hide Fullscreen button keeps portrait and leaves `fullscreen_button` at 0
  width; controls view-tree pass works after attach.
- Overlay buttons row `URL+T URL Loop ON Speed` renders; URL and timestamp copy
  log `Copied URL ...&t=NNs`; speed dialog selection logs `Playback speed set to 1.5`.
- No `VerifyError`/crash on launch or playback.
- Remaining device verification notes are tracked in `docs/known-issues.md`
  (Player entry): quality selection application, watch-page related videos list,
  end-of-video loop/exit fullscreen test, miniplayer visual polish and real
  external downloader launch.

Using local test build `test-2123-shorts10` (includes the Shorts options from
`a435e78`):
- AppForge Settings → Shorts lists the Shorts player submenu (32 toggles),
  Autoplay Shorts, Autoplay Shorts background play, Disable resuming Shorts
  player, Disable Shorts background play, Hide Shorts in channel page / Home
  feed / search results / Subscriptions feed / video description / watch
  history, and Open Shorts with (Shorts player / Regular player / Regular
  player fullscreen).
- Patcher applied the `Shorts` patch; DEX probe verified all hook targets:
  loop behaviour (`Lapzt.bq`), Shorts background play (`Laoaq.q`), Shorts
  launcher (`Ljzr.f`), fullscreen decision (`Lqbt.f`), PivotBar selection
  (`PivotBar.n`), search results fragment (`Lntt.O`), and converter 4-arg
  `isFiltered`.
- Enabling Like/Subscribe/Share hide those Shorts controls (logs:
  `AppForgeShorts: Filtered shorts-like-button` / `shorts-subscribe-button` /
  `shorts-share-button` with component paths).
- Hide navigation bar hides the bottom nav in Shorts and restores it on other
  tabs (`AppForgeShorts: Nav tab=SHORTS`).
- No `VerifyError`/crash on launch or Shorts playback; other tabs stay at 4
  bottom-nav tabs.
- Full feed-context hiding and Open Shorts with regular/fullscreen modes remain
  to be exercised on 21.47.483 when available.

Using local test build `test-2123-ads4` (includes all ReVanced-style Ads
options from `fefc86c`):
- AppForge Settings -> Ads lists all 13 toggles: In-stream video ads, Hide
  creator store shelf, Hide end screen store banner, Hide fullscreen ads, Hide
  general ads, Hide merchandise banners, Hide paid promotion label, Hide player
  popup ads, Hide self sponsored cards, Hide shopping links, Hide view products
  banner, Hide YouTube Premium promotions, Shorts ads.
- Patcher applied both `Hide Ads Resources` and `Hide Ads`; local DEX probe
  verified all new hooks (ad attribution, end screen store banner, player popup
  ads, YouTube Premium offer) return true against 21.23.485.
- Elements/Litho filter hook active on real feed components; Shorts client OS
  spoof + `/guide` ClientInfo restore verified by bottom navigation showing 4
  tabs (Home, Shorts, Subscriptions, You) with no Notifications tab.
- Watch page, comments/engagement panel and Shorts open without crash or
  `VerifyError`; playback spoof still rewrites videoplayback.
- No live ad sample was shown in the test feed window; check
  `AppForgeAds: Filtered ...` logs when an ad appears and add any new pattern to
  `AppForgeAds.java` if a surface leaks through.
- Prior UI test build `test-2123-ui13` (same source as `7f0eaef`) verified:
  - Home filter chips: selected chip accent fill + white text; unselected chips
    soft accent fill + accent text; Explore/sidebar pill soft accent + accent icon.
  - Shorts shelf header logo visible and accent-tinted (4347 accent pixels in icon).
  - Original YouTube Settings: Downloads row shows "Downloads" and normal row
    titles remain unchanged; AppForge Settings toolbar gear is theme text colour.
  - Watch page Download action is hidden (action-bar slot blank; no spinner path).
  - Earlier verified (ui8/ui10): playback with IOS_PRODUCER past 2 minutes with 0
    `rc.403`/`net.badstatus` errors, dark status icons during playback, You-tab
    inset fix, dark video title, accent watch Subscribe, flat AppForge Settings.

## Current local environment notes

- Android test clone installed on device was built with local test keystore
  (`signing/appforge-release.keystore`), not Manager's key. Signature differs
  from Manager builds; uninstall if switching.
- Helper build output now lives under `appforge-patches/build/helper-dex/`
  (gitignored). Old `%TEMP%` helpers are being migrated into `scripts/`.
- `scripts/` now has `build-helper-dex.ps1`, `build-local-apk.ps1`,
  `device-capture.ps1`, `gen_dex_kt.py`, `ocr.py`, `ui_dump.py`.
- `tools/PatchRunner.java` is the local full-patch harness.

## Next steps

1. Theme final verification on 21.47.483 when available: confirm the
   ComponentHost mount-item field shape (`a()`/`b(int)` methods plus TextDrawable
   field names) and Subscribe accent pixel on the target version; 21.23.485 is
   verified on `test-2123-final21`.
2. Remaining runtime follow-ups (details in `docs/known-issues.md`):
   - RYD: native Like/Dislike button injection and compact styling still open
     (percentage/estimated-likes overlay formatting and persistent cache are
     verified); trigger stale-cache/API-offline fallback once on device.
   - Alternative thumbnails: verify Still captures / DeArrow & Still captures
     fallback and API-unavailable toast on device; verify Subscriptions/You/
     Player playlist surface requests.
   - Misc: verify a live yt3/lh3 image-host rewrite; Bypass URL redirects,
     feature-flags editor, GmsCore update check, Android Studio client
     verification, App language translation, share-sheet sanitise hook,
     device-dimension spoof and real Sign in to TV popup test. Debug logging
     gates, proto summaries, stack traces and recent-log snapshots are wired;
     trigger the error-toast path once on device.
   - Video: native quality selection/toasts/advanced/Premium/audio-language
     hooks, native speed menu customisation, old speed menu, stream filter
     verification on VP9/AV1/HDR and mobile/Wi-Fi, Shorts quality runtime
     verification.
   - Seekbar: fullscreen large seekbar visual check, thumbnail-only seekbar
     hiding, precise seeking guard visual test, distinct custom vs accent color
     visual check.
   - SponsorBlock: seekbar segment colors/markers, voting/square/length/create
     segment UI, leaderboard skip submission, undo/skip overlay visual test,
     mute/full actions, external JSON compatibility, numeric dialogs, refetch
     after settings change.
   - Player: quality selection application, exit-fullscreen-at-end test,
     miniplayer visuals, external downloader real launch.
   - Feed: signed-in You may like / related/history filter bars / show more /
     album cards / Latest videos visual checks and search suggestion edge case.
   - General: viewer-discretion test video, old settings menu hook, settings
     search history, status bar/gradient/splash visual checks, start-page
     category links, Spoof target list.
   - Swipe controls: fullscreen rotation/miniplayer restore edge cases,
     press-to-swipe semantics, overlay visual checks, portrait decision,
     color/number validation.
2. Remaining theme/UI item (after runtime work):
   - Community post header "Subscribe" is Litho-rendered text (no TextView);
     stale-theme-cache was ruled out. Find its RichText/component paint color or
     drawable hook and map to accent.
   - Keep Chandan White default and Disable layout updates ON on the local test
     device between sessions.
3. Device verification / build loop:
   - After Java helper edits run
     `powershell -ExecutionPolicy Bypass -File scripts/build-helper-dex.ps1`.
   - Run `gradle test jar` in `appforge-patches`, build a local APK with
     `scripts/build-local-apk.ps1`, install and verify on Android 9.
   - Commit, push and publish the next signed bundle with
     `gh workflow run patch-bundle.yml -f bundleVersion=1.9.20-patches23 -f releaseTag=v1.9.20`
     (increment suffix for later releases); verify `patch-bundle.json` after the
     workflow finishes.
   - Update `docs/handoff.md` and `docs/known-issues.md`.
   - Keep `%TEMP%` clean of obsolete screenshots/test build dirs.

## Pending decisions / context

- Material You / Android 16 behaviour is unverified because no API 36 device is
  connected.
- Location reset (`I18N_REGION`) is external YouTube/microG behavior; documented
  as external, not theme-related.
- Download Button patch was removed in `8690310`; the stock watch Download
  action is now hidden at runtime by the AppForge UI pass.
- Theme resource overrides are active at runtime, but some YouTube views use
  theme attrs cached before config update; the runtime UI pass handles key Home
  controls directly. Use `dumpsys activity top` to distinguish Litho
  `ComponentHost` from real TextViews/ImageViews when adding fixes.
