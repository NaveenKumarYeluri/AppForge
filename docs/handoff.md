# Session Handoff

Last updated: 2026-12-20

## Current release state

- Latest commit on `main`: `ea178aa` — `fix(playback,ui): use IOS_PRODUCER streams and restore resumed insets`
- Latest published signed patch bundle: **`1.9.20-patches5`** on release `v1.9.20`
- Manager APK: **`1.9.20`** (unchanged; patch-only update)
- Workflow used: `.github/workflows/patch-bundle.yml`
  (`bundleVersion=1.9.20-patches5`, `releaseTag=v1.9.20`).

## Verified on Android 9 (OPPO CPH1859, SDK 28)

Using local test build `test-2123-ui8` (same source as `ea178aa`):
- Playback with IOS_PRODUCER (`AppForgeSpoof: Fetched IOS_PRODUCER streams`)
  continued past 2 minutes with **0** `rc.403`/`net.badstatus` errors.
- Status bar stayed white with dark clock/icons during playback.
- You tab toolbar stayed below status bar after YouTube Settings → Back
  (`requestApplyInsets` fix).
- AppForge Settings flat white layout; dark back arrow.
- Earlier verified in ui5: dark video title, accent watch Subscribe button,
  accent selected PivotBar tab, distinct switch/radio tints, Shorts bottom app
  bar white with dark icons.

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

1. Fix open issues in `docs/known-issues.md`, highest value first:
   - filter chips / Explore sidebar accent; community post Subscribe accent;
     AppForge Settings toolbar gear tint; Download row text; hide Download watch
     action; Shorts shelf icon; Shorts shelf 3-dot menu spinner.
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
- Download Button patch was removed in `8690310`; stock YouTube still shows the
  Download action/spinner, which needs a new hide/disable approach.
