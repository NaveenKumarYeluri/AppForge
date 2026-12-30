# AppForge Agent Guide

Read this file first. It is the short entry point for any AI or human working
on AppForge. Deeper notes live in `docs/`.

## Project in one paragraph

AppForge patches YouTube APKs into a side-by-side clone. Patches are shipped as
signed DEX bundles on GitHub releases; the Manager APK is rebuilt only when
Manager behavior changes. The project targets Android 9 through current Android,
with a selectable theme engine and an in-app AppForge Settings screen.

## Hard rules

- Never modify or replace stock YouTube. The clone suffix is always `.appforge`.
- Keep custom microG support (`app.revanced.android.gms`) and ReVanced YouTube
  20.40.45 / AppForge clones compatible.
- Default theme is **Chandan White**: white background, saffron accent `#E07B00`.
- Keep stock **Default White** and **Default Dark** themes free of AppForge
  colour overrides. Keep Indian names for custom themes.
- Material You themes are usable only on Android 12+ (API 31+). On older Android
  show a theme-styled warning and offer only normal themes.
- Normal-theme backgrounds must stay pure white/black/grey. Accent belongs on
  buttons, selected controls/icons, switches/radios, selected bottom-nav
  icon+text, selected filter chips, and accent actions — never on settings
  backgrounds or the back arrow.
- AppForge Settings must look like YouTube Settings: flat rows, icon + text, no
  bordered cards per category, dark back arrow in light themes.
- Do not copy ReVanced code. Implement independently and give attribution in
  commits, `README.md`, and code comments where an approach was inspired.
- Never commit secrets, `signing/`, `temp-store/`, APKs, logs, or local test
  artifacts.

## Repository map

- `appforge-manager/` — Android Manager app (Kotlin/Compose).
- `appforge-patcher/` — patching engine (DEX, resources, ZIP, signing).
- `appforge-resources/` — desktop resource decoder.
- `appforge-patches/` — patch bundle.
  - `src/main/kotlin/dev/appforge/patches/youtube/YouTubePatches.kt` — patch
    catalog and default patch enablement.
  - `.../theme/ThemeCatalog.kt` — theme catalog and colour-resource overrides.
  - `.../theme/ThemeArscWriter.kt` — injects per-theme colour chunks into
    `resources.arsc` keyed by custom MNC selector.
  - `.../theme/ThemePatch.kt` — bytecode hooks (Activity theme, night mode,
    baseline styles, PivotBar, drawable colour hook).
  - `.../feed/FeedPatch.kt` — Feed menu hooks (filter bars, channel tabs,
    keyword/flyout menus, doodles, empty menu handling).
  - `.../general/GeneralPatch.kt` — General menu keys/custom filter wiring.
  - `.../video/VideoPatch.kt` — Video menu keys and playback speed setter hook.
  - `.../misc/MiscPatch.kt` — Miscellaneous menu keys and runtime registration.
  - `.../sponsorblock/SponsorBlockPatch.kt` — SponsorBlock menu keys and runtime registration.
  - `.../returnyoutubedislike/ReturnYouTubeDislikePatch.kt` — Return YouTube
    Dislike menu keys and runtime registration.
  - `.../swipecontrols/SwipeControlsPatch.kt` — Swipe controls menu keys and
    player touch-dispatcher hook.
  - `.../seekbar/SeekbarPatch.kt` — Seekbar menu keys and player touch hook.
  - `.../alternativethumbnails/AlternativeThumbnailsPatch.kt` — Alternative
    thumbnails menu keys and runtime registration.
  - `.../spoof/SpoofVideoStreamsPatch.kt` — playback hook wiring.
  - `.../settings/AppForgeSettingsDex.kt` — generated Base64 helper DEX.
  - `.../spoof/SpoofStreamsDex.kt` — generated Base64 helper DEX.
  - `.../diag/CloneDiagDex.kt` — generated Base64 helper DEX.
  - `tools/appforge-settings/dev/appforge/settings/` — Java runtime helper:
    `AppForgeSettings.java`, `AppForgeTheme.java`,
    `AppForgeSettingsActivity.java`, `AppForgeAds.java` (ad component filter
    and dialog/Shorts runtime hooks), `AppForgeGeneral.java` (General menu
    runtime: custom filters, toolbar/navigation tweaks, header logo, start page,
    window/splash styling, form factor), `AppForgeVideo.java` (Video menu
    runtime: playback speed, quality/speed filters), `AppForgeSponsorBlock.java`
    (SponsorBlock menu runtime: public API fetching, playback polling,
    auto-skip/once-skip, overlay Skip/Undo, stats and JSON import/export),
    `AppForgeReturnYouTubeDislike.java` (Return YouTube Dislike runtime: public
    RYD API fetch/cache, overlay count/percentage/estimated likes),
    `AppForgeSwipeControls.java` (Swipe controls runtime: fullscreen
    brightness/volume swipe gestures, overlay, haptics, brightness restore),
    `AppForgeSeekbar.java` (Seekbar runtime: hide/tint/large seekbar,
    tap/slide-to-seek touch hook), `AppForgeAlternativeThumbnails.java`
    (Alternative thumbnails runtime helpers: per-surface modes, DeArrow and
    still-capture URL builders/branding fetch),
    `AppForgeMisc.java`
    (Miscellaneous menu runtime: GmsCore launch, debug actions, Sign in to TV
    watcher, sharing URL sanitisation).
  - `tools/spoof-streams/dev/appforge/streams/SpoofStreams.java` — playback
    stream fetch/rewrite helper.
  - `tools/clone-diag/dev/appforge/diag/CloneDiag.java` — diagnostics helper.
- `tools/PatchRunner.java` — local-only full APK patch harness.
- `scripts/` — repeatable helper build, local patching, and Android capture
  scripts.
- `docs/` — architecture, theme notes, testing, releasing, known issues, and
  session handoff.

## Common commands

Run from the repository root unless noted.

```powershell
# Unit tests + patch jar
cd appforge-patches
gradle test jar --console=plain

# Rebuild helper Java -> DEX Kotlin after editing tools/**/*.java
powershell -ExecutionPolicy Bypass -File scripts/build-helper-dex.ps1
# or only one helper: -Target settings | streams | diag

# Full local test clone (uses local signing key; ~5 min)
powershell -ExecutionPolicy Bypass -File scripts/build-local-apk.ps1 `
  -Apk "temp-store\<youtube-21.23.485>.apk" -OutName test-2123-ui9

# Capture Android device evidence into %TEMP%
powershell -ExecutionPolicy Bypass -File scripts/device-capture.ps1 -Name ui

# Publish a signed patch bundle to the existing release
gh workflow run patch-bundle.yml -f bundleVersion=1.9.20-patchesN -f releaseTag=v1.9.20
gh run watch <run-id> --exit-status
```

Helper DEX outputs are generated under
`appforge-patches/build/helper-dex/` and replace the `*Dex.kt` files. Never edit
`*Dex.kt` by hand and never print their full diffs into context.

## Android test checklist

- Device used for Android 9 testing: OPPO CPH1859, SDK 28, package
  `com.google.android.youtube.appforge`.
- Run `adb shell svc power stayon true`; wake screen before tap/screenshot.
- Clear logcat before a run; look for `AppForgeSpoof`, `rc.403`,
  `net.badstatus`, `I18N_REGION`.
- Check the installed APK is the build you just made (compare timestamps).
- Verify on Android 9:
  1. Playback continues past 1–2 minutes with no `403`/bad-status errors.
  2. Status bar remains white with dark clock/icons during playback.
  3. You tab toolbar stays below the status bar after Settings → Back.
  4. Video title stays dark; watch Subscribe button and selected bottom-nav tab
     use the accent.
  5. AppForge Settings is flat/white with dark back arrow; theme picker lists
     Default White/Dark + Indian themes and Material You warning on Android 9.
- `uiautomator dump` often fails with `null root node`. Use
  `adb shell dumpsys activity top` to read the real view hierarchy, and
  `scripts/ocr.py` for screenshot text.

## Workflow for AI sessions

1. Read `AGENTS.md`, `docs/handoff.md`, and `docs/known-issues.md`.
2. Focus on one issue per session; avoid carrying huge chat history or pasting
   long checkpoints.
3. Prefer small probes (Python/adb) over repeated 5-minute APK builds.
4. When changing source, rebuild helper DEX if Java helper files changed, run
   tests, build a local clone when device behavior must be verified, then test.
5. Update `docs/known-issues.md` and `docs/handoff.md` before finishing.
6. Commit logical changes and publish a new signed bundle when ready.

## Current state (update `docs/handoff.md` when this changes)

- Latest code commit: `8435450` (in-app video/audio downloader: yt-dlp-style
  InnerTube metadata backend in `SpoofStreams`, `AppForgeDownloads` grouped
  Video/Audio Only picker with sizes, 1080p H.264+AAC MP4 muxing, M4A/WebM
  audio-only, Range retry/resume, notifications and `Download/AppForge` saving;
  replaced Download action click handling in `AppForgePlayer`/`AppForgeTheme`;
  Manager Player patch **In-app downloader** option; previous `e8759a6` dark
  UI sweep: watch/dialog/player menus, expanded
  details and stats surfaces, comments sort chips and profile/default avatars,
  Mix panel rows and posted-video Mix bar, live chat sign-in/VEM card, generic
  monochrome icon remap, InsetDrawable/LayerDrawable surface normalization;
  previous `718f34b` grouped theme list stock/white/black/grey/Material You and
  fixed dark-theme icons, menus, Mix bar and description details; `99eeb65`
  rejected HLS-only `manifest.googlevideo.com` spoof responses in `hasMediaUrls`
  and applied media URL validation to every fallback client; `97e425d` fixed
  dark/grey text, Subscribe wording and products ad filtering; `116aacf` stopped
  Shorts-heuristic profile-pic replacement and made DeArrow modes load immediate
  fallback; `276fe3b` neutralized `uhe` accent placeholders and recolored Litho
  Subscribe ComponentHost background mounts; `f8f3be9` moved RYD inline and
  added filled Subscribe pills; `30f257f` fixed ComponentHost Subscribe color;
  `7f03e94` added RichText/ComponentHost theme hooks; `9a261b8` added RYD
  persistent SharedPreferences cache, stale fallback and retry backoff;
  `f18ef72` added Seekbar custom-drawn InlineTimeBar paint tinting; `efc9449`
  wired Miscellaneous centralized debug logging toggles; `269178f` added
  Alternative thumbnails DeArrow branding async cache, 404 miss/fallback and
  API-unavailable toast; `8cc398a` wired thumbnail URL rewrite via SpoofStreams,
  Video tap-and-hold speed + Shorts quality selection, Misc image-host rewrite;
  `3904ee9` finished Seekbar tap/slide seek and RYD Shorts gating/Misc client
  overlay label; `bff7063` ported Seekbar and Alternative thumbnails menus).
- Latest published bundle: `1.9.20-patches36` on release `v1.9.20`
  (verified via `appforge-patch-bundle.jar` -> `patch-bundle.json`; previous
  bundles were `patches35` from `e8759a6`, `patches34` from `718f34b`,
  `patches33` from `99eeb65`,
  `patches32` from `97e425d`, `patches31` from `116aacf`,
  `patches30` from `276fe3b`, `patches29` from `f8f3be9`,
  `patches28` from `30f257f`, `patches27` from `7f03e94`, `patches26` from
  `9a261b8`, `patches25` from `f18ef72`, `patches24` from `efc9449`,
  `patches23` from `269178f`, `patches22` from `8cc398a` and `patches21` from
  `3904ee9`).
- Manager APK remains `1.9.20`.
- In-app downloader (`8435450` / `patches36`): `AppForgeDownloads` replaces
  YouTube's Download action, shows a grouped **Video:** / **Audio Only:** picker
  with format/quality/size, downloads video+AAC audio and muxes to MP4 up to
  1080p H.264 on Android 9 (`MediaExtractor`/`MediaMuxer`), offers audio-only
  M4A AAC and WebM Opus, retries/resumes HTTP downloads, saves to
  `Download/AppForge`, and adds AppForge Settings -> Downloads plus Manager
  Player option **In-app downloader**. Verified Android 9 `test-2123-dl7`
  (1080p MP4 with vide+soun tracks, M4A/WebM audio files, grouped dialog and
  settings). Limitation: WebM VP9/Opus video mux rejected by Android 9
  MediaMuxer; live/HLS-only unsupported.
- Dark-UI sweep (`e8759a6` / `patches35`): `ThemePatch.injectDialogWindowHook`
  attaches runtime listeners to Dialog/bottom-sheet windows; dark menu icons
  use state-aware offscreen monochrome rendering; video-tinted Cairo/uhe
  surfaces, InsetDrawable/LayerDrawable panels and litho description/stats cards
  normalize to neutral surfaces; comments sort chips use accent/white for the
  selected chip and neutral/white for others; profile default avatars no longer
  use the theme accent; Mix playlist rows and posted-video Mix bar replace
  video-sampled gradients with the theme surface; live chat VEM/sign-in panels
  are dark with accent buttons. Verified Android 9 `test-2123-final81` on
  Kumkum Grey, then restored Chandan White and verified white Home. Temporary
  diagnostics removed before commit.
- Playback batch (`99eeb65` / `patches33`): `hasMediaUrls` rejects HLS-only
  manifest responses and fallback client checks require playable media URLs;
  verified Android 9 `test-2123-final32` (C8tl0JmF6rA falls back to VisionOS
  10,698 bytes and plays; live 0jJNfovfFqs VisionOS 11,129 bytes plays; dQw6
  still plays; more/description and comments sheets open normally).
- Theme/Dark/Ads batch (`97e425d` / `patches32`): `isSubscribeActionDescription`
  matches whole word `subscribe` (not `subscribers`) and recycled subscribe
  containers restore their original background; dark/grey custom themes
  remap stock light-theme dark neutral text colors (#0F0F0F primary/#606060
  secondary) to theme text/subtle in Litho TextDrawables and TextViews;
  Hide view products banner also matches product sticker/overlay patterns,
  "N products in this video" proto buffers, and runtime TextView overlays.
  Verified Android 9 `test-2123-final31` on Chandan White, Chakra Grey and
  Kajal Black (text theme-colored, Subscribe full accent pill, inline RYD).
- Debug logging defaults OFF; enable Miscellaneous -> Debugging -> Debug
  logging before relying on `AppForge*` logcat lines in device tests.
- Known open UI issues are tracked in `docs/known-issues.md` (Seekbar
  follow-ups: distinct custom vs accent color visual check, large
  seekbar/thumbnail seekbar visuals, precise-seeking guard visual test;
  Alternative thumbnails
  follow-ups: Still/DeArrow & Still captures fallback and API-toast device
  verification, Subscriptions/You/Player surface checks, persistent branding
  cache; Swipe controls follow-ups: fullscreen reach/restore edge cases,
  press-to-swipe semantics, overlay visual checks, portrait gesture decision,
  color/number validation; Return YouTube Dislike follow-ups: native
  Like/Dislike button injection/compact styling, hidden-likes edge case, Shorts
  gating live check, stale/offline cache toast trigger check; SponsorBlock follow-ups:
  seekbar segment colors/markers, voting/square/length/create segment UI,
  leaderboard skip submission, undo/skip overlay visual test, mute/full action
  types, external SponsorBlock JSON compatibility, numeric dialogs;
  Miscellaneous follow-ups: live image-host log check, URL-redirect hook,
  feature-flag editor, GmsCore update check, Android Studio client
  verification, App language translation, share-sheet sanitisation,
  device-dimension spoofing, real Sign in to TV popup test, error-toast/stack
  trace device check; Video
  follow-ups: quality selection/toasts/advanced/Premium/audio-language hooks,
  native speed menu customisation, old speed menu, Shorts quality runtime
  verification; General follow-ups: viewer-discretion test video, old settings
  menu hook, settings search history, visual status bar/gradient/splash checks,
  start-page category links, Spoof targets; theme/dark follow-ups: normalize
  video-tinted Cairo card surfaces (e.g. description card `#232A38` on grey),
  broader dark/grey screen sweep (dialogs, Shorts, YouTube Settings),
  products-in-video Home overlay live visual check; external: Location resets to US; Player follow-ups:
  quality selection application, exit-fullscreen-at-end test, miniplayer visual
  and external downloader launch; Feed follow-ups such as You may like,
  related/history filter bar and show more button visual checks).
