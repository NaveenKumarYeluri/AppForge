# Architecture

## Components

- **Manager (`appforge-manager/`)**: downloads/verifies signed patch bundles,
  picks an input APK, patches it in-process or via the patcher, and installs the
  `.appforge` clone. The Manager APK is versioned separately from patch bundles.
- **Patcher (`appforge-patcher/`)**: DEX/ARSC/XML/ZIP manipulation, fingerprint
  matching, APK signing, and clone package renaming.
- **Patches (`appforge-patches/`)**: YouTube patch catalog, theme ARSC writer,
  runtime Java helpers embedded as Base64 DEX, and bytecode hooks.
- **Resources (`appforge-resources/`)**: desktop-only full resource decoder.
- **Scripts (`scripts/`)**: repeatable helper builds, local test clone builds,
  and Android screenshot/OCR/UI/log capture.

## Patch bundle pipeline

1. `YouTubePatches` lists patch classes and default enablement.
2. `gradle buildPatchBundle` compiles the Kotlin catalog, dexes it with `d8`,
   and packages `classes.dex` + `patch-bundle.json`.
3. `signPatchBundle` (CI only) signs the jar bytes with the release key.
4. Manager verifies the signature and loads the DEX bundle.
5. Patching applies patches to a stock APK without modifying the original.

Release workflow: `.github/workflows/patch-bundle.yml` builds and uploads
`appforge-patch-bundle.jar` + `.sig` to the release. Manager APK is rebuilt only
for Manager changes via the normal release workflow.

## Runtime helper DEX files

Three Java helpers under `appforge-patches/tools/` are compiled with `javac` +
`d8` and embedded into Kotlin as Base64 generated files:

| Java source | Generated Kotlin | Purpose |
|---|---|---|
| `tools/appforge-settings/dev/appforge/settings/*.java` | `youtube/settings/AppForgeSettingsDex.kt` | Preferences, theme runtime, AppForge Settings UI, menu entry, ad filter, Shorts/Player/Feed runtime, in-app downloader and runtime hooks |
| `tools/spoof-streams/dev/appforge/streams/SpoofStreams.java` | `youtube/spoof/SpoofStreamsDex.kt` | Stream fetch/rewrite/injection |
| `tools/clone-diag/dev/appforge/diag/CloneDiag.java` | `youtube/diag/CloneDiagDex.kt` | Diagnostics log file |

**Whenever any Java helper changes**, run:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/build-helper-dex.ps1
```

The generated `*Dex.kt` files are build artifacts committed for reproducibility;
do not hand-edit them.

## In-app downloader

`AppForgeDownloads.java` implements AppForge's own video/audio downloader
independently (no yt-dlp/NewPipe code copied; approach inspired by yt-dlp's
InnerTube client fallback and retry/resume workflow, with a grouped picker
informed by NewPipe's layout):

- Replaces YouTube's Download action surfaces: on the watch activity,
  `AppForgeTheme` attaches AppForge's own click listener (taking priority over
  YouTube's stock listener so its offline command never enters the endless
  loading spinner) and falls back to the external downloader when configured;
  playlist/Mix/related-item Download commands in dialog windows keep YouTube's
  listener and share the `OfflineVideoCommand` hook intercepted in
  `PlayerPatch.hookExternalDownloader`. The action is hidden only when both
  in-app and external downloaders are disabled.
- Runtime toggle/default quality: AppForge Settings → Downloads
  (`download_in_app_enabled`, `download_default_quality`). Manager patch option
  **In-app downloader** on the Player patch gates whether the feature is
  compiled into YT and whether its settings rows are marked applied.
- `SpoofStreams.fetchDownloadInfoJson` requests JSON player metadata using
  yt-dlp-style InnerTube clients (IOS_PRODUCER → IOS → visionOS fallback),
  with valid iOS client device fields, and returns the client User-Agent and the
  local address used for the player request so media fetches can bind to the
  same source address (googlevideo URLs carry an `ip` parameter tied to it).
- Media downloads use bounded 2 MiB `Range` chunks via a raw TLS socket bound to
  that local address, follow 302 redirects, and stop at `Content-Length`.
  googlevideo throttles open-ended/plain GETs (~30-40 KB/s on the test device)
  and can reject them with HTTP 403; bounded ranges run at full speed and resume
  cleanly. On HTTP 403 the downloader refreshes the stream URLs once and retries
  unbound if needed. Each download uses a unique temp directory under the app
  cache so a killed process cannot reuse stale partial files.
- Download controls and history: progress and paused notifications expose
  Pause/Resume and Cancel actions backed by a dynamic broadcast receiver;
  `AppForgeDownloads` tracks active tasks with pause/cancel flags that close the
  active media socket and checks cancellation inside the mux loop. Completed,
  failed and cancelled tasks are stored in a SharedPreferences JSON history
  (max 100 entries); AppForge Settings -> Downloads renders active rows (live
  status, Pause/Resume, Cancel) and history rows (Open, Delete file, Remove,
  Clear history).
- Picker: scrollable RadioButton list with **Video:** (MPEG-4 H.264 + AAC MP4
  qualities, each showing resolution/format/file size) and **Audio Only:**
  (M4A AAC and WebM Opus qualities with bitrate/size). Video+audio downloads
  stream video and AAC audio to cache, then mux on-device with
  MediaExtractor + MediaMuxer into MP4; audio-only downloads save M4A/WebM.
- Downloads retry/resume across ranged chunks, update a notification channel and
  save to public `Download/AppForge` (MediaStore on API 29+, direct file +
  runtime storage permission on Android 9). Verified Android 9 `test-2123-dl12`:
  Telugu 240p H.264+AAC MP4 completed in ~40 s (25,827,813 bytes; `vide` +
  `soun` tracks, avc1/mp4a, 709.7 s duration) with 2 MiB Range chunks;
  earlier `test-2123-dl7` verified 1080p MP4 muxing, M4A AAC and WebM Opus
  audio-only files. VP9/Opus WebM **video** muxing was tested and omitted
  because Android 9 `MediaMuxer.MUXER_OUTPUT_WEBM` rejects the tracks ("Failed
  to add the track to the muxer"), so video+audio is 1080p H.264/AAC MP4.

## Theme system

### Theme catalog and ARSC chunks

`ThemeCatalog.kt` defines the themes and the colour-resource overrides. For each
custom theme, `ThemeArscWriter.kt` injects a colour configuration chunk into
`resources.arsc` selected by a custom `Configuration.mnc` value
(`0xF000 + theme.id`); MCC is left untouched so YouTube's region detection is
not affected. Stock Default White/Dark themes use `mnc = 0` and no custom
chunk.

### Runtime theme engine

`AppForgeTheme.java` is hooked by `ThemePatch.kt` into Activity creation,
resume, configuration changes and theme-style methods:

- Updates the Activity/application `Resources` configuration to select the
  active theme chunk and force light/dark baseline `uiMode`.
- Remaps YouTube light/dark Activity styles and baseline style enums so the
  content follows the selected theme.
- Applies status/navigation bar colours and icon polarity, re-asserting them on
  pre-draw (important during video playback) and re-dispatching window insets
  on resume (fixes You-tab toolbar shifting after returning from Settings).
- Tints the PivotBar selected tab icon + label with the theme accent.
- Runs a throttled runtime UI pass on YouTube Activities (also triggered by
  layout): styles Home filter chips/Explore pill, replaces the Shorts shelf
  logo with an accent-tinted Shorts drawable, hides the broken watch Download
  action, restores the missing Downloads title in YouTube Settings, and tints
  AppForge Settings toolbar icon.
- `remapPaintedColor()` hooks custom drawable `Paint.setColor()` calls; stock
  themes skip remapping.
- Provides `AppForgeSettings.addSettingsMenu()` for the YouTube Settings toolbar
  entry and the flat AppForge Settings Activity.

### Theme resource rules

See `docs/theme-colors.md` for exact colour-role mappings and known pending
resource gaps.

## Playback system

`SpoofStreams.java` (and its hooks in `SpoofVideoStreamsPatch.kt`) works around
YouTube/microG playback failures:

1. Blocks SABR/get_watch/initplayback player requests that break direct playback
   and rewrites `videoplayback` POST requests to GET without a body.
2. Fetches a spoofed player response: **IOS_PRODUCER** first (direct H.264/AAC
   URLs without a PO token), then visionOS, iOS, TV, Android Reel and Android VR
   fallbacks. Validates that the response actually contains media URLs.
3. Injects the fetched `streamingData` into YouTube's parsed PlayerResponse and
   strips server ABR URLs.
4. Sends the app's `X-Goog-Visitor-Id` as both header and client `visitorData`,
   and does **not** forward `X-GOOG-API-FORMAT-VERSION` to the spoofed request
   (that header can trigger ~1 MiB capped URLs / HTTP 403).

If `SpoofStreams.java` changes, rebuild `SpoofStreamsDex.kt` with
`scripts/build-helper-dex.ps1 -Target streams`.

## Ad blocking system

`HideAdsPatch.kt` exposes ReVanced-style independent ad toggles (also listed
as patch options and AppForge Settings → Ads entries), plus AppForge's
in-stream video and Shorts toggles. `AppForgeAds.java` is injected into the
settings helper DEX and contains the runtime side. `HideAdsResourcePatch.kt`
resolves `id/ad_attribution` from `resources.arsc` at patch time so the
ad-attribution hook does not hardcode a resource id.

- **In-stream video ads** (`hide_ads_video`): `SettingsGuards.guardVoid` on the
  player ad-break scheduler (method containing `markFillRequested` and
  `requestEnterSlot`) and the player-bytes ad layout builder (method containing
  `Bootstrapped layout construction resulted in non PlayerBytesLayout. PlayerAds
  count:`).
- **Hide creator store shelf** (`hide_ads_creator_store_shelf`): horizontal
  shelf Elements components whose proto buffer contains
  `shopping_item_card_list`.
- **Hide end screen store banner** (`hide_ads_end_screen_store_banner`): the
  end-screen presenter method that clears `fullscreen_engagement_ad_container`
  and adds items has its last `List.add(Object)` call replaced with
  `AppForgeAds.hideEndScreenStoreBanner(list, item)`, dropping items whose
  `toString()` contains `gstatic.com/shopping`.
- **Hide fullscreen ads** (`hide_ads_overlay`): hooks the Elements show-dialog
  command (method taking `[B` + dialog config and calling
  `Window.setWindowAnimations`) to detect `_interstitial` payloads and dismiss
  the `Dialog`, plus hides the legacy `overlay_controller_param` interstitials
  container.
- **Hide general ads** (`hide_ads_feed`): Elements/Litho filter patterns from
  ReVanced's AdsFilter (carousel/ad/byline layouts with normal comment/related
  exceptions), plus an `id/ad_attribution` layout hook that hides attribution
  views before `findViewById` callers bind them.
- **Hide merchandise banners** (`hide_ads_merchandise_banners`): Litho
  `product_carousel` / `shopping_carousel.e` components.
- **Hide paid promotion label** (`hide_ads_promotion`): Litho
  `paid_content_overlay` / `reel_player_disclosure` / `shorts_disclosure`
  components and the Shorts paid-promotion `TextView` binder.
- **Hide player popup ads** (`hide_ads_player_popup_ads`): hooks the
  EngagementPanel show entry point at `Lahob` panel construction; returns null
  when the panel id contains `PAproduct` or `jumpahead`. A small liveness pass
  picks a dead local register for the check in that large method.
- **Hide self sponsored cards** (`hide_ads_self_sponsor_cards`): Litho
  `cta_shelf_card`.
- **Hide shopping links** (`hide_ads_shopping_links`): Litho
  `shopping_description_shelf.e`.
- **Hide view products banner** (`hide_ads_view_products_banner`): Litho
  `products_in_video` / `shopping_overlay.e` / `product_item`.
- **Hide YouTube Premium promotions** (`hide_ads_youtube_premium_promotions`):
  filters `statement_banner` components only when the proto buffer contains
  `img/promos/growth/` or `SPunlimited`, and hooks
  `CompactYpcOfferModuleView.onMeasure` to measure the offer card at zero size.
- **Shorts ads** (`hide_ads_shorts`): hooks the client OS-name selection so the
  `Android Automotive` branch is taken when enabled, which stops Shorts ad
  serving. Because that OS name would add a Notifications button to the bottom
  navigation bar, a second hook in the `/guide` request body helper calls
  `AppForgeAds.fixGuideClientInfo(builder)` to restore the nested
  `InnertubeContext$ClientInfo` OS name to `Android`.

The Elements filter hooks YouTube's component converter (located by the
diagnostic strings `Element missing type` and `Element missing correct type
extension`) and the proto-buffer setter. Conversion-context fields are
discovered from its `toString()` labels; the empty component builder is
discovered from the `EmptyComponent` marker class. Before each object return
`AppForgeAds.isFiltered(pathBuilder, identifier, context)` decides whether to
replace the component with an empty one.

All targets are located by bytecode shape/strings rather than hardcoded
obfuscated class/method names, except component identifier strings which are
part of YouTube's Elements protocol. The approach is inspired by ReVanced's
Hide ads patch (credit in `README.md`); implementation is independent AppForge
code.

If `AppForgeAds.java` changes, rebuild `AppForgeSettingsDex.kt` with
`scripts/build-helper-dex.ps1 -Target settings`.

## Shorts system

`ShortsPatch.kt` adds the ReVanced-style Shorts settings page behavior using
the `AppForgeShorts.java` runtime helper:

- **Autoplay Shorts / background play** (`shorts_autoplay`,
  `shorts_autoplay_background`): wraps every `RETURN_OBJECT` of the loop
  behaviour mapper (`REEL_LOOP_BEHAVIOR_*` enum) with
  `AppForgeShorts.overrideLoopBehavior` and a `check-cast` to the enum type.
  Enabled selects `SINGLE_PLAY`, disabled selects `REPEAT`; the background
  setting is used while the resumed Activity is in Picture-in-Picture.
- **Disable Shorts background play** (`disable_shorts_background_playback`):
  wraps the static boolean Shorts background-play eligibility method whose body
  checks the `151635310` proto extension flag.
- **Open Shorts with** (`shorts_player_type`): the protected/final Shorts
  launcher method (`PLAYBACK_START_DESCRIPTOR_MUTATOR` + video-id getter `v()`)
  calls `AppForgeShorts.openShortInRegularPlayer(videoId)` before doing stock
  Shorts playback. Regular/fullscreen modes launch a `watch?v=` Intent in the
  clone package and return early; fullscreen consumes a pending flag in the
  portrait fullscreen decision hook (located by feature-flag literals
  `45696390`, `45666112`, `45677999`) via
  `AppForgeShorts.shouldNotOpenFullscreen`.
- **Hide navigation bar / feed context**: `PivotBar.n(I,Z)V` is hooked before
  `View.setSelected` with `onNavigationViewSelected(view, selected)`, which
  tracks the active tab (Home/Explore/Shorts/Subscriptions/You) and hides or
  restores the PivotBar when Hide navigation bar is enabled. The search results
  fragment view-construction hook (strings `search_cache_key` and
  `navigation_endpoint_interaction_logging_extension`) sets search-active
  state so the search toggle can hide Shorts shelves; tab selection clears it.
- **Short components and feeds** (`AppForgeShorts.isFiltered`): reuses the
  shared Elements/Litho component hook installed by
  `HideAdsPatch.ensureElementFilter` (idempotent per patch context). The
  converter return hook passes the current element's raw proto bytes
  (`Lurh`/superinterface `f()[B`) directly as the fourth argument to
  `AppForgeAds.isFiltered(pathBuilder, identifier, context, byte[])`, avoiding
  stale thread-local buffers. `AppForgeShorts` matches 32 Shorts player
  components by identifier/path and icon buffer markers scoped to button /
  suggested-action paths, plus feed Shorts shelves/grid cells/inline Shorts and
  compact frame0 videos by current tab, search state and description toggle.
- Settings defaults live in `AppForgeSettings.java`: autoplay off, autoplay in
  background on, all new `hide_shorts_*` toggles off (so normal Shorts UI stays
  intact until enabled), and `shorts_player_type = SHORTS_PLAYER`.

Targets are located by bytecode shape/strings rather than hardcoded obfuscated
class names. The approach is inspired by ReVanced's Shorts patches; the
implementation is independent AppForge code.

## Player system

`PlayerPatch.kt` and `PlayerResourcesPatch.kt` implement the ReVanced-style
Player settings page using `AppForgePlayer.java` and the shared Elements/Litho
filter:

- **Components and surfaces** (`AppForgePlayer.isFiltered`): action buttons
  (glow/like-dislike/download/remix/save/share/comments), Comments sections,
  Video description sections, Flyout menu items, player overlays/info
  panels/timed reactions/quick actions, live-chat replay, subscribers
  guidelines, channel bar/watermark and related video overlays are matched by
  component identifier/path and raw element proto bytes passed from the shared
  converter hook (`AppForgeAds.isFiltered(..., byte[])`).
- **Player controls views**: `AppForgePlayer` registers the controls layout and
  overlay roots located through resolved resource IDs (`controls_layout_stub`,
  `scrim_overlay`, `inset_overlay_view_layout`, `bottom_ui_container_stub`).
  Once attached, a view-tree observer and global-layout pass hides Autoplay,
  Captions, Cast, Collapse, Fullscreen and Previous/Next controls, removes
  ImageView backgrounds for Hide player controls background, applies Player
  overlay opacity to `scrim_overlay`, remembers the fullscreen button for
  Exit fullscreen at end, and syncs setting changes.
- **Overlay buttons**: `bottom_ui_container` gets a programmatic button row for
  Copy URL, Copy timestamp URL, Loop toggle, Speed dialog and Quality dialog
  (when enabled). `Laozw.v()` (the playback descriptor's video-id getter) is
  wrapped to populate `AppForgePlayer.onVideoId`, and `Lapqz` is captured by the
  playback-state hook for current-time and speed reflection.
- **Playback hooks**: the playback-state change method (`Lapqz.aF(Lapan;)V`) is
  hooked at entry with `AppForgePlayer.onPlayerPlaybackState`; on `ENDED` it
  seeks to 0 through the controller's seek method when Enable loop video is on,
  otherwise clicks the remembered fullscreen button when Exit fullscreen at end
  is on. `YouTubePlayerViewNotForReflection.onLayout` wraps the fullscreen
  background colour for Disable Ambient mode in fullscreen. `Laovu` constructor
  / seek-source method wrap the boolean for Disable double tap chapter skip.
  The rolling-number view (`Lahmb.a(Bitmap)`) switches to plain text when
  Disable rolling number animations is on. `Lahny.U` suppresses auto popup
  panels. End screen card `f()` view methods are wrapped to hide cards/video.
- **Haptics**: `DisableHapticFeedbackPatch` now calls
  `AppForgePlayer.skipHaptic(granularKey)`, gating each of the five haptic
  controllers on the master Disable haptic feedback key OR its granular Player
  key.
- **Miniplayer**: feature-flag literals in `Lppw.<init>` and `Lbpak.de()` map to
  `AppForgePlayer` miniplayer helpers for type (Default/Disabled/Minimal/Modern
  1-4), drag/horizontal drag/corners/subtexts/overlay buttons/initial size and
  opacity. `Lndu` view methods are wrapped for miniplayer button/subtitle/opacity
  handling.
- **External downloads**: `Life.e(Map, ..., String, ...)` is wrapped with
  `AppForgePlayer.inAppDownloadButtonOnClick(videoId)` to launch the configured
  downloader package.
- Settings defaults live in `AppForgeSettings.java`: all new boolean Player
  hide/behaviour keys default off to preserve stock Player UI until enabled;
  overlay opacity and miniplayer opacity default to 100, initial miniplayer size
  to 192, miniplayer type to Default, and the external downloader package to
  `com.deniscerri.ytdl`.

Targets are located by bytecode shape, resource IDs resolved from
`resources.arsc`, and stable protocol strings. The approach is inspired by
ReVanced's Player patches; implementation is independent AppForge code.

## Feed system

`FeedPatch.kt` and `FeedResourcesPatch.kt` implement the ReVanced-style Feed
settings page using `AppForgeFeed.java` and the shared Elements/Litho filter:

- **Feed component filters** (`AppForgeFeed.isFiltered`): channel page buttons
  (Community, Join, Store, Subscribe, links preview, members shelf, For You
  shelf) scoped to `channel_profile.e`/`page_header.e`; chips/image/post
  shelves; community posts; movies section; surveys; visual spacers; notify-me
  button; recommendation labels; show more button; feed overflow/mix playlists;
  filter bars; and keyword filtering across video cards. Keyword rules are
  cached from the multi-line setting, support quoted newly trimmed phrases and
  global whole-word matching, skip media/URL runs, and apply per surface
  (Home, Subscriptions, search) using `AppForgeShorts` tab/search state.
- **Subtitle cleanup**: the stock TextComponentSpec class is located by its
  `TextComponentSpec: extension with unsupported format.` marker and its
  `CharSequence`-returning methods wrap results through
  `AppForgeFeed.transformFeedSubtitle`, which removes view-count and
  upload-time segments (supports compact formats such as `2d ago`, `1mo ago`).
- **View hooks**: `FeedResourcesPatch` resolves `layout/album_card`,
  `layout/content_pill`, `layout/bar`, `id/extended_fab_view_stub`,
  `dimen/filter_bar_height`, `dimen/bar_container_height`,
  `dimen/bar_separator_height`, `layout/related_chip_cloud`,
  `layout/related_chip_cloud_reduced_margins`, `layout/action_bar_ringo`,
  `layout/action_bar_ringo_stub`, `id/youtube_logo` and expand-button layouts.
  `FeedPatch` hooks inflated views to hide album cards, latest videos buttons,
  related filter bars and show-more views; clips feed/search filter bar heights
  to 0; replaces the header `ImageView.setImageDrawable` call with
  `AppForgeFeed.applyHeaderDrawable` to substitute the regular YouTube wordmark
  when Hide YouTube Doodles is enabled; and hides the floating microphone FAB.
- **Channel tabs**: the stock TabListController equivalent is located by the
  `TabRenderer.content contains SectionListRenderer` marker; its bind method
  is injected with a `shouldHideChannelTab(title)` check, skipping tab views
  whose title matches the configured list.
- **Feed flyout menu filter**: bottom sheet item builders (methods containing
  the `Text missing for BottomSheetMenuItem` marker) wrap their CharSequence
  title lookup through `filterFeedFlyoutMenuItem`, returning null for matching
  menu item names so the overflow item is omitted.
- **You may like suggestion section**: the search suggestions setter is
  located by its class's `search_with_your_voice` marker and a single model
  parameter containing two Strings and a Collection; `filterYouMayLikeSuggestions`
  clears non-history items when the section header is empty.
- **Settings defaults**: all 41 Feed boolean toggles default OFF; the three
  text inputs (feed flyout filter, channel tab filter, keywords to hide) default
  empty. Settings live under AppForge Settings -> Feed with Channel page,
  Filter bar and Hide keyword content subpages.

Targets are located by resource IDs, bytecode shape and marker strings. The
approach is inspired by ReVanced's Feed and layout component patches;
implementation is independent AppForge code.

## Diagnostics

`CloneDiag.java` writes lifecycle/crash diagnostics to
`Download/AppForge/AppForge-clone-start.txt` when enabled. Use it for device
reports that cannot be captured with adb.

## Local test clone

`scripts/build-local-apk.ps1` compiles the patch JAR, compiles
`tools/PatchRunner.java` against the runtime classpath, and runs the full patch
against an APK under `temp-store/`. Output goes to
`%TEMP%\<OutName>\patched.apk`, signed with the local test keystore (signature
differs from Manager-installed builds; uninstall the old clone before switching).
