# Android Testing (Android 9 device)

## Device

- OPPO CPH1859, Android 9 / SDK 28, screen 1080x2160 (480 dpi).
- Clone package: `com.google.android.youtube.appforge`.
- Stock YouTube on the device is `com.google.android.youtube` (21.23.483);
  custom microG is `app.revanced.android.gms`.
- Keep the screen awake: `adb shell svc power stayon true`.
- The device has both IPv4 and IPv6; spoofed stream fetches prefer IPv6 first.

## Capture evidence

```powershell
powershell -ExecutionPolicy Bypass -File scripts/device-capture.ps1 -Name ui
# writes %TEMP%\ui.png and prints OCR + UI dump + filtered logcat
```

Manual tools:

```powershell
adb shell input keyevent KEYCODE_WAKEUP
adb shell screencap -p /sdcard/s.png
adb pull /sdcard/s.png "$env:TEMP\s.png"
python scripts/ocr.py "$env:TEMP\s.png"
python scripts/ui_dump.py "$env:TEMP\ui.xml"
```

- `scripts/ocr.py` uses RapidOCR (`pip install rapidocr_onnxruntime pillow`).
- `uiautomator dump` frequently fails with `null root node` on this device.
  Fallback: `adb shell dumpsys activity top > $env:TEMP\acttop.txt` gives the
  actual View hierarchy with classes, resource IDs, visibility flags and bounds
  (coordinates are relative to parent). Parse with `Select-String` or a short
  Python script.
- For pixel/colour checks use Pillow in Python (color histogram, bbox, accent
  counts) rather than eyeballing screenshots.

## Installing a local test clone

Local builds use `signing/appforge-release.keystore` (ignored by git), which may
differ from the Manager's installed clone key.

```powershell
adb shell svc power stayon true
adb install -r "$env:TEMP\test-2123-uiN\patched.apk"
adb shell am force-stop com.google.android.youtube.appforge
adb logcat -c
adb shell monkey -p com.google.android.youtube.appforge -c android.intent.category.LAUNCHER 1
```

If install fails with signature mismatch, `adb uninstall
com.google.android.youtube.appforge` once and reinstall. Always verify you are
testing the fresh APK (check `Get-Item patched.apk` timestamp / `appforge` logs),
not a stale build.

## Key test flows

### Home / You / Settings

- Launch → You tab (930,2120) → top-right gear (1008,156) → Back.
  Verify Accounts/Settings/Search/Notifications icons stay below status bar
  (OCR top text around y 140, not y 0-18).
- Settings list: scroll down one swipe (540,1800 → 540,600). Verify "Downloads"
  row text (currently missing), icon colours, etc.
- AppForge Settings direct launch:
  `adb shell am start -n com.google.android.youtube.appforge/dev.appforge.settings.AppForgeSettingsActivity`
  Theme list: Themes row ~ (300,350), Normal Themes ~ (300,880).

### Black/grey (dark) theme smoke check

- Select Chakra Grey or Kajal Black in AppForge Settings -> Themes -> Normal
  Themes.
- Verify Home titles are light (`#F2F2F2` on grey / `#FFFFFF` on black),
  secondary metadata uses subtle (`#ADB8C8` / `#B0B0B0`), watch title, channel
  handle/stats, comments and description text are legible, Subscribe pill is
  full accent with white text, bottom-nav selected item is accent, and
  AppForge Settings surfaces stay dark. Verified Android 9
  (`test-2123-final31`, `97e425d` / `1.9.20-patches32`) on Chakra Grey and
  Kajal Black; restore Chandan White after checking.
- Dark UI regression check (`718f34b` / `1.9.20-patches34`, verified
  `test-2123-final54` on Kumkum Grey): watch Like/Dislike/Share/More actions,
  comments Like/Dislike/Reply actions, Home/watch 3-dot Action menus, search
  and notifications icons must show light `#F2F2F2` pixels (active/selected
  accent); Mix "Next" playlist bar background must be theme grey `#1E1F22`
  (not video-derived light `#D4D9E1`/`#E1DBD4`); expanded video details must
  show `#F2F2F2` body/stats counts/date and `#EF5350` links/hashtags (no
  `#0F0F0F`/`#390907`/`#071739` dark text on dark card). Restore Chandan White
  and verify white Home `#FFFFFF`/`#0F0F0F`.
- Theme picker check: AppForge Settings -> Themes -> Normal Themes should list
  stock `Default White`/`Default Dark`, then grouped white themes (`Chandan
  White`, `Lotus White`, `Neelkanth White`, `Mehndi White`, `Haldi White`,
  `Kumkum White`, `Jamun White`) before black/grey groups; Material You warning
  shown on Android 9.
- Remaining broader dark/grey checks: video-tinted Cairo card surfaces
  (description/stats card observed `#232A38` on grey), dialogs/menus, Shorts,
  YouTube Settings and search surfaces.

### Home feed / filters / Shorts shelf

- Home tab (135,2120). Swipe up (540,1850 → 540,500, ~200-250ms) to scroll.
  Do not start slow swipes on video cards (long-press opens Share sheet).
- Filter bar appears at y228-372 with `Explore Menu` and chips ("All", "Music", ...).
- Community post cards and other Subscribe buttons should use a filled accent
  button background with white text (matching watch/channel Subscribe buttons).
  Community post Subscribe is Litho-rendered (`ComponentHost` mount-item
  TextDrawable) rather than a TextView; `ThemePatch` hooks its TextDrawable
  draw(Canvas) so `AppForgeTheme.beforeTextDrawableDraw` paints the accent pill
  behind the text and switches text to white while preserving touch spans.
  Regular TextView Subscribe buttons get the rounded accent background + white
  text via the runtime UI pass. The watch-page Subscribe is a Litho
  `ComponentHost`; `styleSubscribeContainer` matches it and
  `recolorSubscribeHostBackground` tints its mounted background drawable to
  accent (with `beforeTextDrawableDraw` drawing white text) so the entire pill
  is accent with no stock dark border. Verified Android 9 (`test-2123-final28`,
  `276fe3b` / `1.9.20-patches30`): watch Subscribe box `156,930-388,1025` has
  18,372 accent pixels, 0 dark pixels and 3,081 white pixels; Home channel
  avatars have 0 accent pixels (default avatar `VectorDrawable` and accent
  `uhe` image placeholders are neutralized). Community-post Litho Subscribe
  pill was verified earlier (`test-2123-final22`/`final23`, `f8f3be9` /
  `1.9.20-patches29`): 9,954 accent + 9,067 white pixels, 0 dark pixels.
  Profile/image placeholders should remain neutral (no accent-filled
  avatar/image blobs). Channel profile pics must show the channel's real image
  (or neutral default person avatar), never the Shorts logo; the Shorts shelf
  logo tint heuristic should only fire for unlabeled Shorts shelf header rows
  (verified `test-2123-final29`, `116aacf` / `1.9.20-patches31`: Home avatars
  showed real photos with thousands of unique colours and scroll thumbnails
  loaded within 300ms).
- Shorts shelf header has an icon ImageView at the left of "Shorts" text and a
  3-dot ImageView on the right. Tapping the shelf 3-dot previously opened a
  dimmed bottom sheet with a spinner forever; `693168c` / `1.9.20-patches12`
  dismisses empty `MenuBottomSheetDialogFragment` sheets after 300 ms while
  keeping populated action menus intact.

### Watch / playback

- Open directly:
  `adb shell am start -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=uJuBJ6YPHXs" com.google.android.youtube.appforge`
- HLS-only live/VOD fallback check (`99eeb65` / `1.9.20-patches33`): open a
  live stream or a video where ios_producer returns `manifest.googlevideo.com`
  (`C8tl0JmF6rA` tested); logcat should show ios_producer HLS response rejected,
  then `Fetched VisionOS streams ...` and playback without
  `fmt.noneavailable`/`invalidStreamingData`.
- Wait 70+ seconds; ensure video frames change and logcat has no `rc.403` /
  `net.badstatus`. Check `adb logcat -d | Select-String 'AppForgeSpoof'` shows
  `IOS_PRODUCER` fetch + `Rewriting videoplayback requests`.
- Status bar during playback: top crop should contain dark clock/icons on white.
- Watch action bar currently exposes stock "Download" which spins; known issue.

### Shorts

- Shorts bottom tab (405,2120) opens Shorts player; top-right 3-dot at
  (1008,156) opens bottom sheet (Description/Clear Screen/Captions/Quality/Report/Send feedback).
- Shorts shelf 3-dot on Home is a different menu (empty-sheet dismissal fix in
  `693168c` / `1.9.20-patches12`).
- AppForge Settings -> Shorts should list:
  - Shorts player (submenu with 32 component toggles: Like, Dislike, Comments,
    Share, Remix, Sound, Join, Subscribe, paused overlay buttons, Save music,
    Use this sound, Use this template, Upcoming, Effect, Green screen, Hashtag,
    live preview, New posts, Shop, tagged products, search suggestions, Buy
    Super Thanks, stickers, AI button, Auto-dubbed label, location label,
    channel bar, info panel, video link label, video title, sound metadata
    label, navigation bar)
  - Autoplay Shorts, Autoplay Shorts background play, Disable resuming Shorts
    player, Disable Shorts background play, Hide Shorts in channel page / Home
    feed / search results / Subscriptions feed / video description / watch
    history, and Open Shorts with (Shorts player / Regular player / Regular
    player fullscreen)
- Shorts component toggles default OFF; enabling Like/Subscribe/Share should
  hide those controls in the Shorts player. Logcat should show
  `AppForgeShorts: Filtered shorts-subscribe-button` / `shorts-like-button` /
  `shorts-share-button` with component paths.
- Enable Hide navigation bar and open the Shorts tab; the bottom navigation
  should be hidden while watching Shorts and restored on another tab. Logcat
  shows `AppForgeShorts: Nav tab=SHORTS`.
- Enable Hide Shorts in Home feed / search results / Subscriptions /
  video description / watch history and verify Shorts shelves/cards disappear
  in that surface. Search results activate via `AppForgeShorts: Nav tab=...`
  plus the search-fragment state hook.
- Test Open Shorts with Regular player / Regular player fullscreen by opening a
  Short from a feed/shelf; it should open as a normal watch video (fullscreen
  for the fullscreen choice).
- Toggle Autoplay Shorts and Disable Shorts background play; verify Shorts
  repeat vs auto-advance and background playback behavior.

### General (ReVanced Extended-style)

- AppForge Settings -> General should show: Custom filter, Navigation buttons,
  Toolbar, Change start page, Always change start page, Disable translucent
  status bar, Enable gradient loading screen, Header logo, Layout form factor,
  Remove viewer discretion dialog, Restore old settings menus, Show AppForge
  setting icons, Disable bold icons, Show settings search history, Splash
  screen style (+ Spoof app version/target when the optional spoof patch is
  applied).
- Custom filter submenu: Enable custom filter + multiline path list. Enter
  `video_lockup_with_attachment`, open a watch page and check
  `AppForgeGeneral: Filtered general-custom-filter`.
- Navigation buttons submenu: Hide Home/Shorts/Create/Subscriptions/
  Notifications, Switch Create with Notifications, Hide navigation button
  labels, Enable narrow navigation buttons. Verified logs:
  `Hidden navigation tab SHORTS`, `Hid navigation button labels`,
  `Applied narrow navigation buttons`.
- Toolbar submenu: Hide Create/Notifications/Search; verify the toolbar icons
  disappear on Home.
- Change start page picker: select Subscriptions and relaunch; logcat shows
  `AppForgeGeneral: Opening start page SUBSCRIPTIONS` and the Subscriptions feed
  opens.
- Header logo picker: Default/Regular/Premium/AppForge/AppForge minimal.
  AppForge shows a custom text logo in the Home toolbar.
- Layout form factor picker: Default/Phone/Tablet/Automotive. Tablet applied
  without crash on Android 9.
- Disable translucent status bar, Enable gradient loading screen, Splash screen
  style and AppForge setting icon toggles need the remaining visual pass noted
  in `docs/known-issues.md`.

### Video (ReVanced Extended-style)

- AppForge Settings -> Video should show: Default video quality on mobile
  network, Default video quality on Wi-Fi network, Remember video quality
  changes, Default Shorts quality on mobile network, Default Shorts quality on
  Wi-Fi network, Remember Shorts quality changes, Show toast on video quality
  changes, Show advanced video quality menu, Hide Premium quality options,
  Disable HDR video, Force AVC (H.264), Force original audio language, Custom
  playback speed menu, Restore old playback speed menu, Custom playback speeds,
  Custom tap and hold speed, Default playback speed, Remember playback speed
  changes, Show toast on playback speed changes.
- Default playback speed: choose 1.5x, open a video and check logcat for
  `AppForgePlayer: Playback speed set to 1.5` and
  `AppForgeVideo: Applied startup playback speed 1.5x`.
- Quality pickers list Auto, 2160p, 1440p, 1080p, 720p, 480p, 360p, 240p, 144p;
  Default playback speed picker lists Auto plus custom speeds.
- Stream filters (Force AVC / Disable HDR / default quality max height) are
  applied in `SpoofStreams`; look for `Filtered video formats removed=...` when
  the spoofed stream offers filtered formats.
- Custom tap and hold speed: hold on the player; check logcat for
  `AppForgeVideo: Touch hold speed 2.0x` and
  `AppForgeVideo: Touch hold speed restored 1.0x` (verified
  `test-2123-final9`).
- Remaining verification/limitations are tracked in `docs/known-issues.md`
  (Shorts quality runtime, quality toasts/advanced/premium/audio-language hooks,
  old/native speed menu hooks, native YouTube speed menu).

### Player

### Seekbar (ReVanced Extended-style)

- AppForge Settings -> Seekbar should show: Disable precise seeking gesture,
  Enable custom seekbar color, Custom seekbar color, Custom seekbar accent
  color, Enable fullscreen large seekbar, Enable slide to seek, Enable tap to
  seek, Hide video player seekbar, Hide video thumbnails seekbar, Hide video
  timestamp.
- Toggle custom seekbar color / large fullscreen seekbar / slide-to-seek /
  tap-to-seek / hide seekbar options and verify player overlay behavior.
- Enable custom seekbar color, open fullscreen playback and check logcat for
  `AppForgeSeekbar: Tinted custom timebar main=... accent=...`; the custom-drawn
  timebar progress should show the configured color (verified red pixels across
  the timebar on `test-2123-final13`).
- In fullscreen, tap or drag on the timebar when tap/slide-to-seek is enabled;
  logcat should show `AppForgeSeekbar: Seekbar seek to ...ms (NN%)`.
- Remaining follow-ups are tracked in `docs/known-issues.md` (precise seeking
  gesture guard retest, distinct custom vs accent color check, large
  seekbar/thumbnail seekbar visuals).

### Alternative thumbnails (ReVanced Extended-style)

- AppForge Settings -> Alternative thumbnails should show: Home tab,
  Subscriptions tab, You tab, Player playlists & recommendations, Search
  results (each launches dialog with Original thumbnails / DeArrow & Original
  thumbnails / DeArrow & Still captures / Still captures), DeArrow toggle,
  Tap here to learn more about DeArrow, Show a toast if API is not available,
  DeArrow API endpoint, Still video captures info, Use fast still captures and
  Video time to take still captures from (Beginning/Middle/End of video).
- API verification: `https://sponsor.ajay.app/api/branding?videoID=dQw4w9WgXcQ`
  returns JSON titles/thumbnails; `https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=dQw4w9WgXcQ&time=10`
  returns image/webp; still capture URLs `i.ytimg.com/vi/<id>/maxres2.jpg` and
  `hq2.jpg` return 200.
- Runtime thumbnail replacement is wired through
  `SpoofStreams.prepareRequest`: switch a surface to a mode/DeArrow and check
  logcat for `AppForgeAlternativeThumbnails` rewrite lines and spoof request
  paths (`/vi/<id>/maxres2.jpg` verified in original fallback on
  `test-2123-final7`).
- DeArrow branding cache/fallback (verified `test-2123-final11` and
  `test-2123-final29`):
  - Video with DeArrow data (`dQw4w9WgXcQ`): logs `Branding loaded ... time=3.92349
    hasThumbnail=true`, `DeArrow cached ...`, then repeated requests rewrite to
    `...getThumbnail?videoID=dQw4w9WgXcQ&time=3.92`.
  - Video without DeArrow submission: logs `Branding miss (404) for ...`,
    `DeArrow miss for ...; using fallback`. Since `116aacf` / `1.9.20-patches31`,
    the first request immediately rewrites to the original `i.ytimg.com` URL
    (or still capture for `DeArrow & Still captures`) while branding resolves
    asynchronously, so no grey thumbnail placeholder remains stuck waiting for
    a scroll/rebind. Verified `final29`: Home mode `DeArrow & Original` logged
    direct original `i.ytimg.com/.../hq720.jpg` / `hqdefault.jpg` rewrites and a
    Home swipe captured 300ms later already had loaded thumbnails.
  - Still captures / DeArrow & Still captures fallback and API-unavailable toast
    path still need focused verification; remaining follow-ups are tracked in
    `docs/known-issues.md`.

### Swipe controls (ReVanced Extended-style)

- AppForge Settings -> Swipe controls should show: Enable brightness gesture,
  Enable volume gesture, Enable press to swipe gesture, Enable haptic feedback,
  Save and restore brightness, Enable auto-brightness gesture, Swipe overlay
  style (Horizontal overlay / Vertical overlay), Swipe overlay background
  opacity, Swipe overlay brightness color, Swipe overlay volume color, Swipe
  overlay text size, Swipe overlay timeout, Swipe magnitude threshold, Volume
  swipe sensitivity.
- Enable brightness and volume gestures, open a video, enter fullscreen and
  swipe vertically on the left half for brightness / right half for volume:
  check logcat for `AppForgeSwipe: Swipe start kind=1/2`,
  `Brightness set NN%` / `Volume set N/M`, and OCR the custom overlay text.
- Brightness restore: after adjusting brightness, exit fullscreen and check
  `AppForgeSwipe: Restored brightness ...`.
- Toggle overlay style to Vertical overlay, adjust opacity/colors/text size/
  timeout/threshold/sensitivity and verify visual changes.
- Remaining follow-ups are tracked in `docs/known-issues.md` (fullscreen
  rotation/enter-exit restore edge cases, press-to-swipe semantics, overlay
  style/threshold/sensitivity visual checks, portrait gesture decision,
  color/number validation).

### Return YouTube Dislike (ReVanced Extended-style)

- AppForge Settings -> Return YouTube Dislike should show: Return YouTube
  Dislike (enable), Show dislikes on Shorts, Limitation / Dislikes may not
  appear in incognito mode, Dislikes as percentage, Compact Like button, Show
  estimated likes, Show a toast if API is not available, and ReturnYouTubeDislike.com
  about link.
- API check: `https://returnyoutubedislikeapi.com/votes?videoId=dQw4w9WgXcQ`
  returns HTTP 200 JSON; enable RYD, open the video and check logcat for
  `AppForgeRYD: Loaded likes=... dislikes=... for dQw4w9WgXcQ`.
- Historical overlay-bar check: early builds (`test-2123-ryd3`, `final10`) showed
  `Dislikes: 524K` / `Likes: 20M  Dislikes: 2.6%` in the top-right AppForge
  overlay bar and logged `AppForgePlayer: Overlay bar ryd:...`. This was
  superseded by the inline watch-page label below the Like/Dislike row in
  `f8f3be9` / `1.9.20-patches29`; no RYD top-right overlay remains.
- Toggles for Dislikes as percentage / Show estimated likes change the label
  format (`Dislikes: 2.6%`, `Likes: 20M  Dislikes: 2.6%`); verified visually on
  Android 9 (`test-2123-final10`, and inline on `final22`/`final23`/`final28`).
  Toggle rows are at `row 1 ~y350`, percentage ~y950, estimated likes ~y1380 on
  the RYD page.
- Watch page RYD inline check (`f8f3be9` / `1.9.20-patches29`, still passing
  `276fe3b` / `1.9.20-patches30` and `116aacf` / `1.9.20-patches31`): with RYD enabled
  and a watch video open, the neutral `Likes: ... Dislikes: ...` label should
  appear below the Like/Dislike row (OCR around `y≈1140-1170`), not in the
  top-right corner. Navigate Home and confirm no `Likes:/Dislikes:` label remains
  and no AppForge top-right overlay bar is left behind.
- Persistent cache check (`test-2123-final14`): fetch a video once, force-stop
  and relaunch it; logcat should show `AppForgeRYD: Loaded cached likes=...
  stale=false for <id>` and the overlay label should populate from cache.
- API failures should not crash; with Show a toast if API is not available on,
  a toast should appear; logcat logs `AppForgeRYD: API not available for ...`
  (or `keeping cached data` when persisted data exists).
- Remaining RYD follow-ups are tracked in `docs/known-issues.md` (native
  Like/Dislike button injection/compact styling, hidden-likes edge case,
  Shorts gating live check, offline/stale fallback trigger check).

### SponsorBlock (ReVanced Extended-style)

- AppForge Settings -> SponsorBlock should show: Enable SponsorBlock,
  Appearance (Show voting button, Use compact Skip button, Automatically hide
  Skip button, Skip button duration, Show undo skip toast, Skip toast duration,
  Show video length without segments, Use square layout), Change segment
  behavior with 10 categories (Sponsor, Unpaid / Self Promotion, Interaction
  Reminder (Subscribe), Highlight, Intermission / Intro Animation, Endcards /
  Credits, Preview / Recap, Hook / Greetings, Tangent / Jokes, Music: Non-Music
  Section) with descriptions/behavior/color, Creating new segments (Show Create
  new segment button, Adjust new segment step 150, View guidelines), General
  (Show API toast, Enable skip count tracking, Minimum segment duration 0.0,
  Your private user id, Change API URL https://sponsor.ajay.app, Import /
  Export settings), Stats and About.
- Category tap opens behavior dialog with Skip automatically, Skip automatically
  once, Show a Skip button, Show in seekbar, Disable, color hex editor and
  Reset color/Cancel/OK; changing behavior updates the row summary.
- Skip button duration / Skip toast duration open 1-10 seconds choice pages;
  Back returns to SponsorBlock.
- Import / Export settings opens JSON editor with categories behaviors/colors;
  Copy copies JSON, Import parses SponsorBlock JSON.
- Runtime check: enable SponsorBlock, open Despacito
  (`https://www.youtube.com/watch?v=kJQP7kiw5Fk`) and check logcat for
  `AppForgeSponsorBlock: Loaded ... segments` and
  `Skipped music_offtopic 0:00-0:21 behavior=skip`. Open SponsorBlock Stats to
  see skipped segments/time increase.
- With Music: Non-Music Section behavior set to Show a Skip button, reopening
  Despacito should log `Showing skip button for music_offtopic` and show the
  Skip overlay button near player controls.
- Remaining SponsorBlock follow-ups are tracked in `docs/known-issues.md`
  (seekbar color markers, voting/square/length/create-segment UI, leaderboard
  tracking, undo visual check, mute/full actions, external JSON compatibility,
  numeric/URL dialogs, GMS ClassValue stack trace noise, refetch after settings
  change).

### Miscellaneous (ReVanced Extended-style)

- AppForge Settings -> Miscellaneous should show: Debugging, GmsCore, Spoof
  video streams, Bypass image region restrictions, Bypass URL redirects,
  Disable 'Sign in to TV' popup, Import / Export, Open links in browser,
  App language, Sanitize sharing links, Spoof device dimensions.
- Debugging submenu: Debug logging, Log protocol buffer, Log stack traces,
  Show toast on AppForge error, Export debug logs, Clear debug logs, Feature
  flags manager. Debug logging defaults OFF: AppForge runtime logcat output
  should be silent until it is enabled (verified `test-2123-final12`). With
  Debug logging + Log protocol buffer ON, playback should log helper messages
  and `request body len=... preview=...` / client `response len=...` summaries.
  Export should toast `AppForge debug snapshot copied`, log
  `AppForgeMisc: Exported debug snapshot to clipboard`, and append
  `Recent AppForge logs`; Clear logs clears the snapshot; Feature flags manager
  shows info toast. Show toast on error surfaces caught helper errors
  (`AppForgeLog.warn(..., Throwable)`).
- GmsCore submenu: Open GmsCore Settings launches microG settings
  (`app.revanced.android.gms/org.microg.gms.ui.SettingsActivity`); Check for
  GmsCore updates toggle is stored.
- Spoof video streams submenu: Spoof video streams toggle (same key as
  Fix video playback), Default client picker (Default (AppForge), Android Reel,
  Android Reel (no auth), Android Studio, Android VR, visionOS), side-effects
  info, Allow Android VR AV1 and Show in Stats for nerds. Back from Default
  client must return to Spoof video streams.
  - Default/AppForge client logs `Fetched IOS_PRODUCER streams` on watch.
  - Selecting Android Reel logs `Fetched preferred ANDROID_REEL streams`.
  - With Show in Stats for nerds enabled, the AppForge overlay bar shows
    `Client: <name>` (`3904ee9` / `1.9.20-patches21`).
- Bypass image region restrictions rewrites yt3/lh3 image URLs in
  `SpoofStreams.prepareRequest` (`AppForgeMisc.rewriteImageHost`); verify a
  live yt3/lh3 request log if one appears.
- Import / Export dialog: Copy copies JSON to clipboard (`AppForge settings
  copied`), Import validates JSON and toasts `Imported N settings`.
- Disable 'Sign in to TV' popup: enable and launch a video; check
  `AppForgeMisc: Sign in to TV watcher active` in logcat. Real popup dismissal
  still needs a prompt to verify.
- App language picker: Default/English.
- Remaining Miscellaneous follow-ups are tracked in `docs/known-issues.md`
  (image-region/URL-redirect hooks, debug logging gates, feature flag editor,
  GmsCore update check, Stats client label, Android Studio client, language
  translation, share-sheet sanitisation, device-dimension spoofing).

- AppForge Settings → Player should list the seven submenus (Action buttons,
  Comments, External downloads, Flyout menu, Haptic feedback, Miniplayer,
  Video description) and the main Player options: Disable Ambient mode in
  fullscreen, Disable auto captions, Disable double tap chapter skip, Disable
  rolling number animations, Enable loop video, Exit fullscreen mode at end of
  video, Hide Autoplay/Captions/Cast/Collapse/Fullscreen/Previous & Next
  buttons, Hide channel bar/watermark, Hide crowdfunding/emergency/info/medical
  panels, Hide Join/Live chat replay, Hide player controls background, Hide
  player popup panels, Hide quick actions, Hide related videos/overlay, Hide
  subscribers guidelines, Hide timed reactions, Hide video title, Open videos
  in fullscreen portrait, Player overlay opacity, and Show copy timestamp URL /
  copy video URL / loop video / speed dialog / video quality buttons.
- Player submenus should list all entries:
  - Action buttons: Disable Like and Subscribe glow, Hide Comments, Download,
    Like and Dislike, Remix, Save, Share.
  - Comments: 11 toggles (AI chat/comments summary, channel/community
    guidelines, Comments by members header, comments section / home feed,
    Create a Short, Emoji and Timestamp, preview comment, Thanks).
  - External downloads: show external download button, override Download
    action button, downloader package name.
  - Flyout menu: 14 hide toggles (Additional settings, Ambient mode, Audio
    track, Captions, Help & feedback, Listen with YouTube Music, Lock screen,
    Loop video, Playback speed, Sleep timer, Stable volume, video quality menu,
    quality footer, Watch in VR).
  - Haptic feedback: chapters, precise seeking, seek undo, tap and hold, zoom.
  - Miniplayer: Miniplayer type (Disabled/Default/Minimal/Modern 1-4), Disable
    drag and drop, Disable horizontal drag gesture, Disable rounded corners,
    Hide subtexts, Hide overlay buttons, Initial size, Overlay opacity.
  - Video description: 20 hide sections (AI summary, Ask, Attributes, Chapters,
    Course progress, Explore, podcast/course, Featured links/places/videos,
    Gaming, How this content was made, Hype points, Info cards, Key concepts,
    Music, Quizzes, Subscribe button, Transcript).
- Filter verification: on the test watch page, enabling Hide Share + Hide Like
  and Dislike hides those action buttons (`AppForgePlayer: Filtered
  action-share`), Hide comments section removes the comments panel
  (`Filtered comments-section` on `video_metadata_carousel`), and Hide video
  title removes the overlay heading (`Filtered player-video-title`).
- Controls verification: enable Hide Fullscreen button; open a video and tap
  the fullscreen button area (~1015,650 portrait) — the screen must stay
  portrait and `dumpsys activity top` shows `fullscreen_button` bounds width 0.
  Enable Player overlay opacity and verify `scrim_overlay` image alpha changes.
- Overlay buttons: enable Show copy video URL / copy timestamp URL / loop /
  speed buttons; open a video and show controls. A custom `URL+T URL Loop ON
  Speed` row appears near the top of the player overlay. Tapping URL/URL+T logs
  `AppForgePlayer: Copied URL https://www.youtube.com/watch?v=...` (timestamp
  includes `&t=NNs`), Speed opens a speed dialog and selecting 1.5x logs
  `Playback speed set to 1.5`.
- Related videos/loop verification (`test-2123-known6`): enable Hide related
  videos; watch page related list disappears (`AppForgePlayer: Filtered
  player-related-videos` on `video_lockup_with_attachment`) while Home feed
  cards remain visible after Back. Enable Enable loop video on a short video
  ("Me at the zoo", 19 s); each `Playback reached ENDED` should log one
  `Looped video` and playback repeats every ~20 s.
- Haptic sub-toggles use the existing haptic controller fingerprints; each
  granular key is ORed with the existing master Disable haptic feedback key.
- Miniplayer type/flags and view hooks are injected via stock feature-flag
  literals (`45623000`, `45628752`, `45630429`, `45628823`, `45652224`,
  `45658112`, `45644360`, `45640023`, `45657015`) and `Lndu` resource IDs;
  verify modern/minimal/disabled styles, drag, subtexts and overlay buttons on
  a real miniplayer transition.
- External downloads: enable Override Download action button and set a real
  installed downloader package name (default `com.deniscerri.ytdl`); tapping
  Download should launch that app with the current watch URL.

### Feed

- AppForge Settings → Feed should list the Channel page, Filter bar and Hide
  keyword content subpages plus all main Feed switches:
  - Channel page: Enable channel tab filter, Channel tab filter text box, Hide
    Community button, Hide 'For You' shelf, Hide Join button, Hide links
    preview, Hide members shelf, Hide Store button, Hide Subscribe button.
  - Filter bar: Hide in feeds, Hide in related videos, Hide in search results,
    Hide in watch history.
  - Hide keyword content: Hide Home videos by keywords, Hide Subscriptions
    videos by keywords, Hide search results by keywords, Keywords to hide text
    box, Match whole words.
  - Main Feed page: Enable feed flyout menu filter + Feed flyout menu filter
    text box, Hide album cards, Hide artist cards, Hide chips shelf, Hide
    community posts, Hide floating microphone button, Hide horizontal shelves,
    Hide image shelf, Hide latest posts, Hide 'Latest videos' button, Hide mix
    playlists, Hide movies section, Hide 'Notify me' button, Hide show more
    button, Hide surveys, Hide ticket shelf, Hide upload time, Hide video
    recommendation labels, Hide view count, Hide visual spacer, Hide 'You may
    like' section, Hide YouTube Doodles.
- Back navigation: open AppForge Settings → Player and swipe/press Back; it
  must return to the AppForge Settings home page (regression fixed in
  `5bfc50d` where `parentPage(PAGE_PLAYER)` returned `PAGE_PLAYER`).
- Component filter verification on Android 9 (`test-2123-feed3`):
  - Home feed with keyword `Daily` / `Vishnu` hides matching video cards
    (`AppForgeFeed: Filtered feed-keyword-content`); community posts hide
    (`Filtered feed-community-posts`), visual spacers hide
    (`Filtered feed-visual-spacer`), view counts and upload times disappear
    from card subtitles (`hide view count` / `hide upload time`).
  - Search results with Hide in search results enabled have no filter chip row
    (search filter bar height hook) and keyword filtering removes matching
    search cards; "Shorts" in Channel tab filter removes the Shorts tab
    (`AppForgeFeed: Filtered channel tab Shorts`).
  - Channel page with links preview and Subscribe hidden logs
    `Filtered feed-links-preview` and `Filtered feed-channel-subscribe-button`.
  - Feed flyout menu filter list containing `Not interested` removes that item
    from the video overflow sheet (`Filtered feed flyout item Not interested`).
  - Hide YouTube Doodles replaces the doodle drawable with the regular
    wordmark; Hide floating microphone button logs at startup.
  - No `VerifyError`/crash on launch, Home, search, channel page or overflow
    menu.
- Known follow-up / device checks:
  - "You may like" search suggestion clearing only triggers when that section
    appears (signed-in/region dependent).
  - Related-videos filter bar and watch-history filter bar should be checked on
    a signed-in device with those surfaces.
  - Show more button is hidden through both the `expand_button` component path
    and the inflated `expand_button_down` view binder; a long search-results
    list should confirm the trailing button is absent.
  - Album cards and 'Latest videos' buttons depend on content that shows those
    surfaces (music search / channel page).

### Ads (full ad blocker)

- AppForge Settings -> Ads should list 13 entries when all Hide Ads options
  were enabled at patch time: In-stream video ads, Hide creator store shelf,
  Hide end screen store banner, Hide fullscreen ads, Hide general ads, Hide
  merchandise banners, Hide paid promotion label, Hide player popup ads, Hide
  self sponsored cards, Hide shopping links, Hide view products banner, Hide
  YouTube Premium promotions, Shorts ads.
- Launch a video and watch start/mid-roll; confirm no ad playback and no
  `rc.403`/`net.badstatus`.
- Open watch end screen and confirm no `gstatic.com/shopping` store banner;
  open a video with a product overlay and confirm the View Products banner is
  hidden. On Home, a card/badge reading `3 products in this video` should be
  hidden by Hide view products banner (`97e425d` / `1.9.20-patches32`); logcat
  should show `Filtered view-products` (buffer/pattern) or
  `Hid products-in-video overlay view` (runtime fallback).
- Refresh/scroll Home and Search feeds; watch logcat for
  `AppForgeAds: Filtered general-ad` / `Filtered merchandise-banners` /
  `Filtered self-sponsored` / `Filtered shopping-links` / `Filtered
  view-products` / `Filtered premium-promotion` / `Filtered creator-store-shelf`
  lines and `Hid ad attribution view`.
- Open Shorts and swipe a few videos; ensure the bottom navigation bar still
  has only 4 tabs (Home, Shorts, Subscriptions, You) and no extra
  **Notifications** tab. The Shorts spoof changes the request OS name to
  Android Automotive, while the `/guide` hook restores it.
- Fullscreen/interstitial ads should close immediately; look for
  `AppForgeAds: Fullscreen ad dialog detected` / `Dismissed fullscreen ad
  dialog`. Popup panels (`PAproduct`/`jumpahead`) should not open; look for
  `Blocked player popup ad panel`. Shorts paid-promotion labels should be
  hidden.
- If an ad still appears, capture its component identifier/path from
  `AppForgeAds` logs or `dumpsys activity top` before adding a pattern.

## Logcat filters

```powershell
adb logcat -d | Select-String -Pattern 'AppForgeSpoof|AppForgeAds|AppForgeShorts|rc\.403|net\.badstatus|I18N_REGION'
```

Location reset investigation evidence: `SetClientSettingCommand: Failed to update
client setting: I18N_REGION` happens on stock/Default White too, independent of
theme engine (appears to be YouTube/microG logged-out client-setting behavior).

## Cleanup

Keep temporary APKs/screenshots/log dumps under `%TEMP%` only; delete obsolete
build directories and screenshots after a test round.
