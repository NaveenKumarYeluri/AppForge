# AppForge

AppForge is an independent, **on-device Android app patcher**. Pick an APK on
your phone, choose the patches that belong to that app, and install the result —
no PC required after setup.

AppForge is not affiliated with Google, YouTube, or any other patched app.
Patches are implemented specifically for this project against each app's code.

---

## Features

- **On-device patching** — DEX parsing/mutation, method fingerprints, APK
  rebuilding, alignment and signing all run on the phone.
- **App-specific patch bundles** — the Manager reads the selected APK's package
  name and shows only patches written for that app. Unknown apps are rejected
  instead of being offered patches that cannot work.
- **Always side-by-side** — patched Google apps are installed as clones
  (`.appforge` suffix in `AndroidManifest.xml` and `resources.arsc`), so the
  original app is never replaced or removed. Clones need microG; see the
  limitations below.
- **Diagnostic logs (opt-in)** — a dashboard toggle, off by default. When
  enabled it records patch results, device/app versions and (after granting
  notification access) every posted notification with its package and title,
  so issues can be reported from the device without ADB or developer options.
- **Custom app name and icon** — pick a preset name/icon or type a custom name;
  the clone appears under that identity in the launcher. Stock YouTube keeps its
  own name and icon.
- **Stable signatures** — patched APKs are signed with a persistent on-device
  key using v1 + v2 + v3 schemes, so later AppForge builds update in place.
- **Multiple APK sources** — a local file, an in-app APKMirror browser for
  YouTube (split `.apkm` bundles are merged automatically), or a direct URL.
- **Signed patch bundles** — patch code is also published as a DEX bundle. The
  Manager checks the release feed, verifies the bundle's RSA signature against its
  own APK signing certificate, then loads it with `DexClassLoader`. Built-in
  patches remain the offline fallback, so patch updates no longer require a new
  Manager release.
- **Source retention** — downloaded APKs stay available for retries until a run
  succeeds (or longer, if "Keep source APK" is enabled).
- **Install or save** — after a successful run, install the result directly or
  save the APK anywhere through the system file picker.
- **In-app settings** — patched YouTube builds include an **AppForge Settings** toolbar entry styled like YouTube's own settings icon. The settings home lists parent categories (Themes, Ads, Playback, General, Video, Downloads, Miscellaneous, SponsorBlock, Return YouTube Dislike, Swipe controls, Seekbar, Alternative thumbnails, Player, Feed, Interface, Network, Sharing, Shorts, Diagnostics) and opens categorised child pages with runtime toggles, so every applied patch can be enabled or disabled without re-patching. The Shorts page mirrors ReVanced's Shorts settings with autoplay/background controls, per-surface Shorts feed hiding, a 32-toggle Shorts player component page, and an Open Shorts with chooser. The Player page mirrors ReVanced's Player menu with Action buttons, Comments, External downloads, Flyout menu, Haptic feedback, Miniplayer and Video description subpages plus all main Player switches, overlay opacity, custom overlay buttons and loop/fullscreen controls. The Feed page mirrors ReVanced's Feed menu with Channel page, Filter bar and Hide keyword content subpages plus feed component hiding, upload time/view count, doodles and feed flyout menu filter. The General page mirrors ReVanced Extended's General menu with Custom filter, Navigation buttons, Toolbar, Change start page, Always change start page, Disable translucent status bar, Enable gradient loading screen, Header logo, Layout form factor, Remove viewer discretion dialog, Restore old settings menus, Show AppForge setting icons, Disable bold icons, Show settings search history, Splash screen style, and Spoof app version / target (when the optional Spoof app version patch is applied). The Video page mirrors ReVanced Extended's Video menu with default video/Shorts quality on mobile and Wi-Fi, remembered quality changes, quality toasts and advanced menu, Premium quality hiding, HDR/AVC/original-audio options, playback speed menu options, custom speeds, default/remembered playback speed and speed toasts. The Miscellaneous page mirrors ReVanced Extended's Miscellaneous menu with Debugging, GmsCore, Spoof video streams/Default client, Import / Export, App language, image-region and URL-redirect bypasses, Disable 'Sign in to TV' popup, Open links in browser, Sanitize sharing links and Spoof device dimensions. The SponsorBlock page mirrors ReVanced Extended's SponsorBlock menu with Enable SponsorBlock, skip button/undo toast appearance and durations, ten segment categories with behavior and color, segment creation options, API/user id settings, SponsorBlock JSON import/export, skip stats and About. The Return YouTube Dislike page mirrors ReVanced Extended's Return YouTube Dislike menu with enable, Shorts dislikes, dislikes percentage, compact Like button, estimated likes, API-unavailable toast and ReturnYouTubeDislike.com about link. The Swipe controls page mirrors ReVanced Extended's Swipe controls menu with brightness/volume gestures, press-to-swipe, haptics, brightness save/restore, auto-brightness, overlay style/opacity/colors/text size/timeout, swipe threshold and volume sensitivity. The Seekbar page mirrors ReVanced Extended's Seekbar menu with precise seeking toggle, custom seekbar/accent colors, fullscreen large seekbar, slide-to-seek, tap-to-seek, and hiding player seekbar/thumbnails seekbar/timestamp. The Alternative thumbnails page mirrors ReVanced Extended's page with per-surface Home/Subscriptions/You/Player playlists/Search result modes (Original, DeArrow & Original, DeArrow & Still captures, Still captures), DeArrow switch/about, API endpoint/toast, still captures, fast still captures and still capture timestamp.
- **Themes** — selectable themes in AppForge Settings with Indian names and a palette preview (background, foreground, accent and surface) on every item:
  - **Stock YouTube themes** — **Default White** and **Default Dark** keep YouTube's original colours with no AppForge colour overrides, while still following the selected light/dark mode.
  - **Normal themes** — white, black and grey backgrounds with multiple accents: Chandan White, Lotus White, Neelkanth White, Mehndi White, Haldi White, Kumkum White, Jamun White; Kajal Black, Sindoor Black, Neel Black, Panna Black, Gulabi Black, Sona Black, Morpankh Black; Badal Grey, Kesar Grey, Panna Grey, Rani Grey, Chakra Grey, Kumkum Grey. Works on every supported Android version.
  - **Material You themes** — wallpaper-based, white, grey and black variants (Indraprastha, Chandan, Badal, Kajal, Lotus, Morpankh and Jamun Material You) using Android 12+ dynamic wallpaper colours. These entries are only usable on Android 12 / API 31 or newer; pre-Android 12 builds show a warning styled with the active theme and list normal themes only.
  - **Default** — white + saffron (Chandan White). Theme changes apply to YouTube's own settings, menus, icons and accent controls as well as the AppForge Settings page, and can be changed at any time from AppForge Settings.

---

## Repository layout

```
appforge/
├── appforge-patcher/     Core Kotlin engine: DEX, AXML, ARSC, APK, signing
├── appforge-patches/     App-specific patch bundles (currently YouTube)
├── appforge-resources/   Optional desktop Apktool decoder for full resource edits
└── appforge-manager/     Native Android app (Kotlin + Jetpack Compose)
```

### Engine (`appforge-patcher`)

Pure Kotlin/JVM library:

- `MethodFingerprint` locates methods through obfuscation and code changes.
- `BytecodeContext` loads every DEX, exposes mutable classes/methods, and writes
  each DEX back independently (multidex-safe, `const-string/jumbo` safe).
- `ManifestPatch` edits the compiled manifest in place. String attributes can be
  replaced (the AXML string pool is rebuilt when lengths differ).
- `ResourceTable` rewrites the package name inside `resources.arsc`.
- `ApkBundle`, `ApkAligner` and `ApkSigner` rebuild, align and sign the output.

Full `resources.arsc`/XML decoding is desktop-only (`appforge-resources`);
`aapt2` cannot run on Android.

### Patches (`appforge-patches`)

A bundle implements `AppPatchBundle` and is registered in `PatchCatalog`:

```kotlin
object MyAppPatches : AppPatchBundle {
    override val packageName = "com.example.app"
    override val displayName = "Example App"
    override val patchDescriptions = listOf(
        patchDescription(factory = { options -> MyPatch(options) })
    )
}
```

Add it to `PatchCatalog.bundles` and the Manager will show it automatically when
an APK with that package is selected — no UI changes required.

**Runtime bundles.** The same catalog is also compiled into
`appforge-patch-bundle.jar`:

```
classes.dex          patch implementations (DEX, loaded on device)
patch-bundle.json    app/patch metadata, class names and option defaults
```

The bundle is signed with the Manager release key (`SHA256withRSA` over the jar
bytes, published as `.sig`). The Manager verifies the signature against its own
APK signing certificate before creating a `DexClassLoader`; unsigned or
tampered bundles are ignored and the built-in patches are used instead.

A patch declares its metadata (`@PatchMetadata`), compatible package/versions and
optional fine-grained toggles (`@PatchOption`). Options are rendered as nested
switches, so patches such as Hide Ads can expose independent surfaces.

**Currently supported app: YouTube**

| Patch | Notes |
|---|---|
| AppForge Settings | Adds the in-app AppForge Settings page to YouTube Settings with runtime toggles for every applied patch below. |
| Hide Ads | Full ad blocker with independent toggles mirroring ReVanced's Ads page plus AppForge extras: In-stream video ads, Hide creator store shelf, Hide end screen store banner, Hide fullscreen ads, Hide general ads, Hide merchandise banners, Hide paid promotion label, Hide player popup ads, Hide self sponsored cards, Hide shopping links, Hide view products banner, Hide YouTube Premium promotions, and Shorts ads. Uses an Elements/Litho component filter, runtime hooks and `AppForgeAds` logcat diagnostics. |
| Background Playback | Continues audio when minimized / screen off. |
| Fix video playback | Default-on. Fetches spoofed IOS_PRODUCER video/audio streams (with visionOS fallback), rewrites SABR/get_watch/initplayback media requests, and disables SABR so playback does not stall around 60 seconds. |
| Spoof app version (opt-in) | Legacy workaround that reports an older client version in the player request. Defaults to 20.40.45 for 21.x; choose exactly one target version. |
| Clone crash log (opt-in) | Writes clone startup, playback-patch diagnostics, activity lifecycle, crash traces and previous process exit reasons (native crash/ANR/kill) to `Download/AppForge/AppForge-clone-start.txt`, overwriting it each run so it can be shared without ADB. |
| Themes | Injects colour configurations for the normal and Material You theme catalog into `resources.arsc` plus `assets/appforge_themes.json`, applies the selected theme's light/dark style to YouTube screens, runs runtime UI passes (filter chips, Shorts shelf logo, selected controls, filled accent+white Subscribe buttons for TextView and Litho ComponentHost/TextDrawable including the full background pill, neutral default profile avatars and image placeholders, dark/grey theme neutral text remap), and exposes the theme picker with palette previews in AppForge Settings. Default: white + saffron. |
| Disable haptic feedback | Turns off seek, scrub, marker and zoom vibration feedback. |
| Disable forced auto captions | Prevents captions from turning on automatically when a video starts. |
| Disable QUIC protocol | Forces Cronet HTTP/2 over TCP instead of QUIC. |
| Open links externally | Opens links in the default browser instead of YouTube's Custom Tab. |
| Change share sheet | Uses the system share sheet instead of YouTube's custom app list. |
| Disable resuming Shorts on startup | Opens the home feed instead of resuming the Shorts player on launch. |
| Shorts | Mirrors ReVanced's Shorts settings page: Autoplay Shorts, Autoplay Shorts background play, Disable resuming Shorts player, Disable Shorts background play, Hide Shorts in channel page/Home/search/Subscriptions/video description/watch history, 32 independent Shorts player component toggles, Hide navigation bar, and Open Shorts with (Shorts player, Regular player, Regular player fullscreen). Runtime toggles live in AppForge Settings -> Shorts. |
| Player | Mirrors ReVanced's Player settings page: Action buttons (glow, Comments, Download, Like/Dislike, Remix, Save, Share), Comments components, External downloads (external download button, override Download action, package name), Flyout menu items, Haptic feedback sub-toggles, Miniplayer type/drag/corners/subtexts/overlay buttons/size/opacity, Video description sections, and main Player switches (ambient mode, double-tap chapter skip, rolling numbers, loop video, exit fullscreen at end, player button/panel hiding, overlay opacity, custom copy URL/timestamp/loop/speed/quality overlay buttons, Open videos in fullscreen portrait). Runtime toggles live in AppForge Settings -> Player. The Manager also exposes an **In-app downloader** option for the Player patch. |
| Downloads | AppForge's own in-app downloader replaces the stock Download button (watch page, playlist, Mix and other Download actions) using an independent yt-dlp-style InnerTube client/fallback backend. The dialog groups choices under **Video:** and **Audio Only:** with format, quality and file size; Video downloads mux H.264 video + AAC audio into MP4 up to 1080p on-device, Audio Only offers M4A AAC and WebM Opus qualities. Downloads use bounded Range chunks with retry/resume, local-address-bound media sockets, URL refresh on 403 and unique temp folders; progress notifications and AppForge Settings -> Downloads provide Pause/Resume, Cancel and persistent download history (Open/Delete file/Remove/Clear) beside the runtime toggle and default quality. Completed files save to `Download/AppForge`. The Manager Player patch option **In-app downloader** controls whether the feature is built in. |
| Feed | Mirrors ReVanced's Feed settings page: Channel page (Community/For You/Join/links preview/members/Store/Subscribe buttons, channel tab name filter), Filter bar (feeds, related videos, search results, watch history), Hide keyword content (Home/Subscriptions/search keyword filters, quoted whole-word phrases, Match whole words), Enable feed flyout menu filter + item list, Hide album/artist cards, chips shelf, community posts, floating microphone button, horizontal shelves, image shelf, latest posts, Latest videos button, mix playlists, movies section, Notify me button, show more button, surveys, ticket shelf, upload time, video recommendation labels, view count, visual spacer, You may like section and YouTube Doodles. Runtime toggles live in AppForge Settings -> Feed. |
| General | Mirrors ReVanced Extended's General settings page: Custom filter (Elements path filters), Navigation buttons (hide Home/Shorts/Create/Subscriptions/Notifications, switch Create with Notifications, hide labels, narrow buttons), Toolbar (hide Create/Notifications/Search), Change start page + Always change start page, Disable translucent status bar, Enable gradient loading screen, Header logo (Default/Regular/Premium/AppForge/AppForge minimal), Layout form factor (Default/Phone/Tablet/Automotive), Remove viewer discretion dialog, Restore old settings menus, Show AppForge setting icons, Disable bold icons, Show settings search history, Splash screen style (Disabled/Color/Black and white), and Spoof app version / target (optional patch). Runtime toggles live in AppForge Settings -> General. |
| Video | Mirrors ReVanced Extended's Video settings page: default video quality on mobile/Wi-Fi, remember video quality changes, default Shorts quality on mobile/Wi-Fi, remember Shorts quality changes, show toast on video quality changes, show advanced video quality menu, hide Premium quality options, disable HDR video, force AVC (H.264), force original audio language, custom playback speed menu, restore old playback speed menu, custom playback speeds, custom tap and hold speed, default playback speed, remember playback speed changes and show toast on playback speed changes. Runtime toggles live in AppForge Settings -> Video; default/Shorts quality surface selection, custom tap-and-hold speed and playback speed hooks are wired. |
| Miscellaneous | Mirrors ReVanced Extended's Miscellaneous settings page: Debugging (Debug logging gates AppForge runtime logs, Log protocol buffer summaries, Log stack traces, Show toast on AppForge error, Export/Clear debug logs with recent-log snapshot, feature flags manager), GmsCore (open GmsCore settings, check for updates), Spoof video streams (toggle, Default client choice, side-effects info, Allow Android VR AV1, Show in Stats for nerds as AppForge overlay Client label), Bypass image region restrictions (yt3/lh3 image host rewrite via SpoofStreams), Bypass URL redirects, Disable 'Sign in to TV' popup, Import / Export settings JSON, Open links in browser, App language, Sanitize sharing links and Spoof device dimensions. Runtime toggles live in AppForge Settings -> Miscellaneous. |
| SponsorBlock | Mirrors ReVanced Extended's SponsorBlock settings page: Enable SponsorBlock; Appearance (Show voting button, Use compact Skip button, Automatically hide Skip button, Skip button duration 1-10 s, Show undo skip toast, Skip toast duration 1-10 s, Show video length without segments, Use square layout); 10 segment categories (Sponsor, Unpaid / Self Promotion, Interaction Reminder, Highlight, Intro, Endcards / Credits, Preview / Recap, Hook / Greetings, Tangent / Jokes, Music: Non-Music Section) with Skip automatically / Skip automatically once / Show a Skip button / Show in seekbar / Disable and color hex; Creating new segments (Show Create new segment button, Adjust new segment step, View guidelines); General (Show API toast, Enable skip count tracking, Minimum segment duration, private user id, API URL, Import / Export settings); Stats and About. Fetches segments from SponsorBlock API and skips/offers overlay Skip/Undo actions via AppForgePlayer. Runtime toggles live in AppForge Settings -> SponsorBlock. |
| Return YouTube Dislike | Mirrors ReVanced Extended's Return YouTube Dislike settings page: Enable Return YouTube Dislike, Show dislikes on Shorts, incognito limitation note, Dislikes as percentage, Compact Like button, Show estimated likes, Show a toast if API is not available and ReturnYouTubeDislike.com about link. Fetches likes/dislikes from the public Return YouTube Dislike API with in-memory + persistent SharedPreferences caching, stale fallback, background fetch, timeout/retry backoff, Shorts surface gating and an inline watch-page Likes/Dislikes label below the Like/Dislike row (hidden on Home/other screens). Runtime toggles live in AppForge Settings -> Return YouTube Dislike. |
| Swipe controls | Mirrors ReVanced Extended's Swipe controls settings page: fullscreen brightness and volume vertical gestures, press to swipe, haptic feedback, save/restore brightness, auto-brightness gesture, swipe overlay style (Horizontal/Vertical), background opacity, brightness/volume colors, text size, timeout, magnitude threshold and volume sensitivity. Runtime toggles live in AppForge Settings -> Swipe controls. |
| Seekbar | Mirrors ReVanced Extended's Seekbar settings page: Disable precise seeking gesture, Enable custom seekbar color, Custom seekbar color, Custom seekbar accent color, Enable fullscreen large seekbar, Enable slide to seek, Enable tap to seek, Hide video player seekbar, Hide video thumbnails seekbar, Hide video timestamp. Runtime toggles live in AppForge Settings -> Seekbar; tap/slide-to-seek, best-effort precise-seeking guard and custom-drawn InlineTimeBar paint tinting are wired. |
| Alternative thumbnails | Mirrors ReVanced Extended's Alternative thumbnails settings page: Home tab, Subscriptions tab, You tab, Player playlists & recommendations, Search results (Original thumbnails / DeArrow & Original thumbnails / DeArrow & Still captures / Still captures), DeArrow toggle/about, Show API-unavailable toast, DeArrow API endpoint, Still video captures info, Use fast still captures, Video time to take still captures from (Beginning/Middle/End). Runtime toggles live in AppForge Settings -> Alternative thumbnails; thumbnail URL rewriting is wired through SpoofStreams.prepareRequest with async DeArrow branding timestamp cache, miss fallback and throttled API-unavailable toast. |
| Disable layout updates | Blocks remote layout/config headers that change the UI. |

Verified on YouTube 21.23.485: Hide Ads, Shorts, Player, Feed, Background Playback and
default-on Fix video playback (including playback and seeking past 60 seconds).

Patch compatibility is version-specific. YouTube's code changes every release;
the dashboard shows the recommended target version and lets you override it.

## Working with AI agents

This repository is set up for portable AI/human sessions. Start with
[`AGENTS.md`](AGENTS.md), then [`docs/handoff.md`](docs/handoff.md) and
[`docs/known-issues.md`](docs/known-issues.md). Architecture, theme colour
mapping, Android testing and bundle release notes live under [`docs/`](docs/);
repeatable helper-build, local-APK and device-capture scripts live under
[`scripts/`](scripts/).

## Credits

- Theme colour-resource semantics and the idea of remapping hardcoded neutral
  drawable colours were inspired by the [ReVanced](https://github.com/ReVanced/revanced-patches)
  project's YouTube theme patches. AppForge's implementation is independent: it
  injects per-theme ARSC colour configurations, performs runtime style remapping,
  and adds its own Indian-named theme catalog, palette preview and settings UI.
- The full ad-blocker design was inspired by the [ReVanced](https://github.com/ReVanced/revanced-patches)
  project's Hide ads patch: filtering Elements/Litho components by identifier,
  path and proto buffer, spoofing the client OS name for Shorts ads while
  restoring it for the `/guide` endpoint, dismissing fullscreen interstitial
  dialogs and disabling in-stream ad scheduling. AppForge's implementation is
  independent: `HideAdsPatch.kt` locates each target by its own bytecode shape
  and probes, and `AppForgeAds.java` performs its own matching and runtime
  handling without copied patch code.
- The Shorts settings, feed filters and player hooks were inspired by the
  [ReVanced](https://github.com/ReVanced/revanced-patches) project's Shorts
  patches (hide Shorts components, hide Shorts in feeds, Shorts autoplay and
  background playback, disable resuming Shorts, open Shorts with, hide
  navigation bar). AppForge's implementation is independent: `ShortsPatch.kt`
  locates targets by bytecode shape/protocol strings, `AppForgeShorts.java`
  performs its own component matching and state handling, and no ReVanced code
  was copied.
- The Player settings, component/feed filters, player view hooks, overlay
  buttons, miniplayer controls, haptics and external downloader hooks were
  inspired by the [ReVanced](https://github.com/ReVanced/revanced-patches)
  project's Player patches. AppForge's implementation is independent:
  `PlayerPatch.kt` locates targets by bytecode shape and resolved resource IDs,
  `AppForgePlayer.java` performs its own component matching and runtime
  handling, and no ReVanced code was copied.
- The Feed settings, component/feed filters, filter bar hooks, subtitle
  cleanup, doodle replacement, channel tab filter, feed flyout menu filter and
  You may like suggestion handling were inspired by the
  [ReVanced](https://github.com/ReVanced/revanced-patches) project's Feed and
  layout component patches. AppForge's implementation is independent:
  `FeedPatch.kt` locates targets by resolved resource IDs and bytecode shape,
  `AppForgeFeed.java` performs its own component matching and runtime handling,
  and no ReVanced code was copied.
- The General menu structure (Custom filter, Navigation buttons, Toolbar,
  start page, status bar/loading screen, header logo, form factor, splash
  style, settings icon options and Spoof app version target) was inspired by
  the ReVanced Extended General settings. AppForge's implementation is
  independent: `GeneralPatch.kt`, `AppForgeGeneral.java`, and the existing
  theme/feed/shorts/filter hooks use AppForge preference keys and stock
  YouTube view/resources; no ReVanced code was copied.
- The Video menu structure (default/remembered quality, quality toasts/menu,
  HDR/AVC/audio filters, custom/default/remembered playback speed and speed
  menu options) was inspired by the ReVanced Extended Video settings.
  AppForge's implementation is independent: `VideoPatch.kt`,
  `AppForgeVideo.java`, `AppForgePlayer` hooks and `SpoofStreams` format
  filtering use AppForge preference keys and stock YouTube player/stream
  services; no ReVanced code was copied.
- The Miscellaneous menu structure (Debugging, GmsCore, Spoof video streams
  clients, image/URL bypasses, Sign in to TV popup, Import / Export, external
  browser links, language, sharing links and device dimensions) was inspired
  by the ReVanced Extended Miscellaneous settings. AppForge's implementation is
  independent: `MiscPatch.kt`, `AppForgeMisc.java`, settings import/export,
  `SpoofStreams` client ordering and existing links/share/player hooks use
  AppForge preference keys; no ReVanced code was copied.
- The SponsorBlock menu structure (enable, appearance/durations, ten segment
  categories with behaviors/colors, segment creation, API/user settings,
  import/export, stats and about) was inspired by the ReVanced Extended
  SponsorBlock settings. AppForge's implementation is independent:
  `SponsorBlockPatch.kt`, `AppForgeSponsorBlock.java`, SponsorBlock public API
  fetching and AppForgePlayer skip/overlay hooks use AppForge preference keys;
  no ReVanced code was copied. SponsorBlock data is provided by the public
  SponsorBlock API (sponsor.ajay.app).
- The Return YouTube Dislike menu structure (enable, Shorts dislikes,
  percentage, compact Like button, estimated likes, API toast and about link)
  was inspired by the ReVanced Extended Return YouTube Dislike settings.
  AppForge's implementation is independent: `ReturnYouTubeDislikePatch.kt`,
  `AppForgeReturnYouTubeDislike.java`, the public Return YouTube Dislike API and
  AppForgePlayer overlay hooks use AppForge preference keys; no ReVanced code
  was copied. Data is provided by the public Return YouTube Dislike API
  (returnyoutubedislikeapi.com).
- The Swipe controls menu structure (brightness/volume gestures, press-to-swipe,
  haptics, brightness restore, auto-brightness, overlay style/opacity/colors/
  text size/timeout, swipe threshold and volume sensitivity) was inspired by
  the ReVanced Extended Swipe controls settings. AppForge's implementation is
  independent: `SwipeControlsPatch.kt`, `AppForgeSwipeControls.java`, the
  `MA.dispatchTouchEvent` player touch hook, window brightness/audio managers
  and AppForge-drawn overlay use AppForge preference keys; no ReVanced code was
  copied.
- The Seekbar menu structure (precise seeking toggle, custom colors, fullscreen
  large seekbar, slide/tap to seek and hiding seekbar/thumbnails/timestamp) was
  inspired by the ReVanced Extended Seekbar settings. AppForge's implementation
  is independent: `SeekbarPatch.kt`, `AppForgeSeekbar.java`, the
  `MA.dispatchTouchEvent` player touch hook and `AppForgePlayer.seekPlayerToMs`
  use AppForge preference keys; no ReVanced code was copied.
- The Alternative thumbnails menu structure (per-surface modes, DeArrow switch,
  DeArrow endpoint/toast, still captures, fast still captures and still capture
  time) was inspired by the ReVanced Extended Alternative thumbnails settings.
  AppForge's implementation is independent:
  `AlternativeThumbnailsPatch.kt`, `AppForgeAlternativeThumbnails.java`,
  DeArrow public API URL builders and YouTube built-in still capture URLs; no
  ReVanced code was copied. DeArrow data is provided by the public DeArrow API
  (dearrow.ajay.app / ajay.app).
- Custom microG and YouTube patch compatibility follow the ReVanced ecosystem;
  AppForge never modifies or replaces the stock YouTube app.
- The `IOS_PRODUCER` fallback client parameters and the observation that its
  media URLs avoid the ~1 MiB PO-token cap were informed by the public
  [yt-dlp](https://github.com/yt-dlp/yt-dlp) and
  [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) client
  definitions and issue reports. AppForge's request/rewrite implementation is
  independent.
- The in-app downloader's InnerTube client/fallback, quality selection and
  retry/resume workflow was inspired by studying
  [yt-dlp](https://github.com/yt-dlp/yt-dlp); the grouped Video / Audio Only
  picker layout was informed by the public
  [NewPipe](https://github.com/TeamNewPipe/NewPipe) download dialog. AppForge's
  implementation in `AppForgeDownloads.java`, `SpoofStreams.java` and the theme/
  player download hooks is written independently with no copied yt-dlp or
  NewPipe code.

### Manager (`appforge-manager`)

- Detects the selected APK's package, version and label with `PackageManager`.
- Imports the APK once into per-package storage (`sources/<package>.apk`) on a
  background thread.
- Shows the matching bundle's patches together with the clone name and icon
  presets; stock apps are never replaced.
- Displays the installed patch-bundle version and provides a **Check for patch
  updates** button, so a new signed bundle can be installed without waiting for
  an AppForge Manager release.
- Compares the patched APK's signing certificate with the installed build. If an
  older build was signed with a different key, it explains why Android refuses
  the update and offers to uninstall that build.
- Runs the patcher with progress, keeps the screen awake during the run, then
  installs through a `PackageInstaller` session. On Android 12+ updates are
  silent when the Manager is the installer of record (or updating itself);
  otherwise the system confirmation dialog is shown.
- Output is named `<package>-patched.apk` so multiple patched apps can coexist.

---

## Building

Requirements: **JDK 17**, **Gradle 9.9.3**, Android SDK 36, and the Android
build-tools/platform packages (Gradle can install missing SDK packages when the
licenses are accepted).

CI is the primary build path: GitHub Actions runs the engine tests, builds the
engine/patches JARs, then builds and signs the Manager APK.

Local build:

```bash
# 1. Engine
cd appforge-patcher
gradle test jar publishToMavenLocal

# 2. Patch bundles
cd ../appforge-patches
gradle test jar publishToMavenLocal

# 3. Manager APK
cd ../appforge-manager
gradle :app:assembleDebug    # or :app:assembleRelease with signing configured

# 4. Signed patch bundle (local signing needs the release keystore env vars)
cd ../appforge-patches
gradle buildPatchBundle signPatchBundle -PbundleVersion=1.9.4
```

Release builds are triggered by a version tag:

```bash
git tag v1.9.0
git push origin v1.9.0
```

The release publishes the signed Manager APK and the engine JARs.

Patch-only updates do not need a Manager release:

1. Run **Actions → Patch Bundle** with a new `bundleVersion`.
2. The workflow builds the DEX bundle, signs it with the release key, and uploads
   `appforge-patch-bundle.jar` + `.sig` to the latest release.
3. Installed Managers download and verify it on the next launch.

### Signing

Two independent keys are involved:

- **Manager releases** are signed with the maintainer's release key, supplied to
  CI through encrypted repository secrets. Local release builds read a
  gitignored signing-properties file. The keystore is never committed; losing it
  means installed builds can no longer be updated in place.
- **Patch bundles** are signed with the same release key. The Manager verifies a
  bundle against its own APK signing certificate, so a stolen/foreign bundle
  cannot be loaded and no second signing secret is needed.
- **Patched apps** are signed by the Manager with a key generated on first use
  and stored in app-private storage. It stays stable across runs, which is what
  makes clone updates seamless.

Production signing material, test APKs and downloaded app bundles are excluded
from version control.

---

## Limitations

- Fingerprints are tied to app versions. An unsupported version fails loudly
  with the missing anchors instead of silently producing an unpatched APK.
- On-device resource editing is limited to compiled-manifest text changes,
  package renames and file-level asset replacement.
- A re-signed Google app usually needs a microG/GmsCore build installed for
  Google account sign-in; the patched app itself contains no credentials.
- **Standalone clones are experimental for Google apps.** They require the
  AppForge custom microG build (`app.revanced.android.gms`) for account sign-in;
  stock GMS cannot serve the cloned package. The clone support patches redirect
  only GMS provider authorities and leave service actions/AIDL descriptors
  untouched. On YouTube 21.23.485 and 21.47.483 the default-on **Fix video
  playback** patch supplies spoofed streams; **Spoof app version** remains an
  optional legacy workaround. In-place patching remains the more conservative
  path.
- The in-app APKMirror browser and target-version guidance currently target
  YouTube only. Other apps can be selected from storage or a direct URL.
- Patching large apps is memory-hungry. Close other apps if the Manager reports
  an out-of-memory error.

Only patch apps you own or are licensed to modify.
