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

### Home feed / filters / Shorts shelf

- Home tab (135,2120). Swipe up (540,1850 → 540,500, ~200-250ms) to scroll.
  Do not start slow swipes on video cards (long-press opens Share sheet).
- Filter bar appears at y228-372 with `Explore Menu` and chips ("All", "Music", ...).
- Community post cards contain a "Subscribe" text button in the header.
- Shorts shelf header has an icon ImageView at the left of "Shorts" text and a
  3-dot ImageView on the right. Tapping the shelf 3-dot currently opens a dimmed
  bottom sheet that spins indefinitely.

### Watch / playback

- Open directly:
  `adb shell am start -a android.intent.action.VIEW -d "https://www.youtube.com/watch?v=uJuBJ6YPHXs" com.google.android.youtube.appforge`
- Wait 70+ seconds; ensure video frames change and logcat has no `rc.403` /
  `net.badstatus`. Check `adb logcat -d | Select-String 'AppForgeSpoof'` shows
  `IOS_PRODUCER` fetch + `Rewriting videoplayback requests`.
- Status bar during playback: top crop should contain dark clock/icons on white.
- Watch action bar currently exposes stock "Download" which spins; known issue.

### Shorts

- Shorts bottom tab (405,2120) opens Shorts player; top-right 3-dot at
  (1008,156) opens bottom sheet (Description/Clear Screen/Captions/Quality/Report/Send feedback).
- Shorts shelf 3-dot on Home is a different menu (currently spinning).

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
  hidden.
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
adb logcat -d | Select-String -Pattern 'AppForgeSpoof|AppForgeAds|rc\.403|net\.badstatus|I18N_REGION'
```

Location reset investigation evidence: `SetClientSettingCommand: Failed to update
client setting: I18N_REGION` happens on stock/Default White too, independent of
theme engine (appears to be YouTube/microG logged-out client-setting behavior).

## Cleanup

Keep temporary APKs/screenshots/log dumps under `%TEMP%` only; delete obsolete
build directories and screenshots after a test round.
