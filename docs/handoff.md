# Session Handoff

Last updated: 2026-12-24

## Current release state

- Latest source commit on `main`: `5bfc50d` — `feat(feed): port ReVanced Feed settings options`
- Latest published signed patch bundle: **`1.9.20-patches11`** on release `v1.9.20`
  (verified via downloaded `appforge-patch-bundle.jar` -> `patch-bundle.json`,
  contains `FeedPatch` and `PlayerPatch`)
- Manager APK: **`1.9.20`** (unchanged; patch-only update)
- Workflow used: `.github/workflows/patch-bundle.yml`
  (`bundleVersion=1.9.20-patches11`, `releaseTag=v1.9.20`).

## Verified on Android 9 (OPPO CPH1859, SDK 28)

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

1. Test the full ad blocker on real ad surfaces and verify on 21.47.483 when
   available:
   - Feed/search promoted cards, shopping/merchandise shelves, Shorts ads,
     video preroll/midroll, fullscreen interstitials and Shorts paid-promotion
     labels.
   - Watch `adb logcat -d | Select-String 'AppForgeAds'`; add any leaked
     component identifier/path to `AppForgeAds.java`, rebuild helper DEX
     (`-Target settings`) and rebuild local APK.
   - Verify Shorts stays ad-free and the bottom nav remains 4 tabs (no
     Notifications tab).
2. Continue the two remaining open theme/UI issues in `docs/known-issues.md`:
   - Community post header "Subscribe" is Litho-rendered text (no TextView);
     stale-theme-cache was ruled out. Find its RichText/component paint color or
     drawable hook and map to accent.
   - Shorts shelf header 3-dot menu opens `MenuBottomSheetDialogFragment` with a
     spinner forever (also with Default White and layout-updates off). Trace
     menu command/Cast loading or find a safe way to hide the dead control
     without mutating a ComponentHost child.
   - Do not leave runtime experiments uncommitted; keep Chandan White default
     and Disable layout updates ON on the local test device between sessions.
3. After Java helper edits run:
   `powershell -ExecutionPolicy Bypass -File scripts/build-helper-dex.ps1`.
4. Run `gradle test jar` in `appforge-patches`, build local APK with
   `scripts/build-local-apk.ps1`, install and verify on Android 9.
5. Commit, push, publish next bundle with
   `gh workflow run patch-bundle.yml -f bundleVersion=1.9.20-patches7 -f releaseTag=v1.9.20`
   (increment suffix for later releases).
6. Update this file and `docs/known-issues.md`.
7. Keep `%TEMP%` clean of obsolete screenshots/test build dirs.

## Pending decisions / context

- Material You / Android 16 behaviour is unverified because no API 36 device is
  connected.
- Location reset (`I18N_REGION`) is external to theme engine; explain to user or
  leave documented.
- Download Button patch was removed in `8690310`; the stock watch Download
  action is now hidden at runtime by the AppForge UI pass.
- Theme resource overrides are active at runtime, but some YouTube views use
  theme attrs cached before config update; the runtime UI pass handles key Home
  controls directly. Use `dumpsys activity top` to distinguish Litho
  `ComponentHost` from real TextViews/ImageViews when adding fixes.
