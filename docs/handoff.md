# Session Handoff

Last updated: 2026-12-20

## Current release state

- Latest commit on `main`: `7f0eaef` — `fix(ui): accent filter/shelf controls and repair Settings rows`
- Latest published signed patch bundle: **`1.9.20-patches6`** on release `v1.9.20`
- Manager APK: **`1.9.20`** (unchanged; patch-only update)
- Workflow used: `.github/workflows/patch-bundle.yml`
  (`bundleVersion=1.9.20-patches6`, `releaseTag=v1.9.20`).

## Verified on Android 9 (OPPO CPH1859, SDK 28)

Using local test build `test-2123-ui13` (same source as `7f0eaef`):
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

1. Deep-dive the two remaining open issues in `docs/known-issues.md`:
   - Community post header "Subscribe" is Litho-rendered text (no TextView);
     stale-theme-cache was ruled out. Find its RichText/component paint color or
     drawable hook and map to accent.
   - Shorts shelf header 3-dot menu opens `MenuBottomSheetDialogFragment` with a
     spinner forever (also with Default White and layout-updates off). Trace
     menu command/Cast loading or find a safe way to hide the dead control
     without mutating a ComponentHost child.
   - Do not leave runtime experiments uncommitted; keep Chandan White default
     and Disable layout updates ON on the local test device between sessions.
2. After Java helper edits run:
   `powershell -ExecutionPolicy Bypass -File scripts/build-helper-dex.ps1`.
3. Run `gradle test jar` in `appforge-patches`, build local APK with
   `scripts/build-local-apk.ps1`, install and verify on Android 9.
4. Commit, push, publish next bundle (`1.9.20-patches6`) with
   `gh workflow run patch-bundle.yml -f bundleVersion=1.9.20-patches6 -f releaseTag=v1.9.20`.
5. Update this file and `docs/known-issues.md`.
6. Keep `%TEMP%` clean of obsolete screenshots/test build dirs.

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
