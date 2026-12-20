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
| `tools/appforge-settings/dev/appforge/settings/*.java` | `youtube/settings/AppForgeSettingsDex.kt` | Preferences, theme runtime, AppForge Settings UI, menu entry |
| `tools/spoof-streams/dev/appforge/streams/SpoofStreams.java` | `youtube/spoof/SpoofStreamsDex.kt` | Stream fetch/rewrite/injection |
| `tools/clone-diag/dev/appforge/diag/CloneDiag.java` | `youtube/diag/CloneDiagDex.kt` | Diagnostics log file |

**Whenever any Java helper changes**, run:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/build-helper-dex.ps1
```

The generated `*Dex.kt` files are build artifacts committed for reproducibility;
do not hand-edit them.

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
