# Contributing

AI agents must read `AGENTS.md` first. Human contributors should follow the same
rules.

## Principles

- Keep changes small, focused and verifiable.
- Never modify or replace stock YouTube; all output is a `.appforge` clone.
- Preserve custom microG compatibility (`app.revanced.android.gms`).
- Keep Default White/Dark stock themes untouched by custom colour overrides.
- Keep default theme Chandan White (`#FFFFFF` background, `#E07B00` accent).
- Write independent implementations; do not copy ReVanced code. Credit
  ReVanced/yt-dlp/NewPipeExtractor in code/README/commits where approaches were
  inspired.
- Do not commit `signing/`, `temp-store/`, APKs, logs, generated build
  directories, or private test artifacts.

## Development workflow

1. Read `AGENTS.md`, `docs/handoff.md`, and `docs/known-issues.md`.
2. Edit source under `appforge-patches/` (or other module).
3. If any Java helper under `appforge-patches/tools/**` changed, regenerate the
   embedded DEX files:

   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts/build-helper-dex.ps1
   ```

4. Run unit tests and build the patch jar:

   ```powershell
   cd appforge-patches
   gradle test jar --console=plain
   cd ..
   ```

5. For device-visible changes, build a local test clone and verify on Android 9:

   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts/build-local-apk.ps1 `
     -Apk "temp-store\<youtube-21.23.485>.apk" -OutName test-2123-uiN
   ```

   See `docs/testing-android9.md` for install/capture steps.

6. Update `docs/known-issues.md` and `docs/handoff.md`.

## Commits

Use concise conventional-style messages, e.g.:

- `fix(theme): ...`
- `fix(playback): ...`
- `feat(settings): ...`
- `docs(agents): ...`

Commit docs/scripts separately from behavior changes when practical.

## Patch bundle releases

Patch-only changes ship as signed DEX bundles; Manager APK is rebuilt only when
Manager behavior changes. See `docs/releasing.md`.
