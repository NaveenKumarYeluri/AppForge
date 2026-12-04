# AppForge Ecosystem

AppForge is an independent personal Android app patching platform inspired by ReVanced. It enables modifying Android applications (starting with YouTube) directly on your Android phone or via PC build tools.

## Repository Architecture

The ecosystem consists of three decoupled repositories:

```
appforge/
├── appforge-patcher/     # Core Kotlin bytecode & DEX manipulation engine
├── appforge-patches/     # Official patch definitions (Hide Ads, Background Play, etc.)
├── appforge-resources/   # Optional Apktool decoder (decoded XML / arsc, desktop)
└── appforge-manager/     # Native Android Manager app (Jetpack Compose + Material 3)
```

---

### 1. [`appforge-patcher`](./appforge-patcher) — Core Engine Library
- **What it is**: A pure Kotlin JVM / Android library that provides DEX parsing, AST traversal, bytecode mutation, and resource editing.
- **Key Features**:
  - `MethodFingerprint`: Resilient pattern matcher that locates methods even through aggressive ProGuard/R8 obfuscation.
  - `BytecodeContext`: In-memory DEX file representation using `dexlib2`.
  - `ApkBundle`, `ApkAligner`, `ApkSigner`: APK extraction, zipalign 4-byte optimization, and self-signed debug cryptographic signing.

### 2. [`appforge-patches`](./appforge-patches) — Patch Definitions
- **What it is**: The collection of patch implementations targeting YouTube.
- **Current Patches**:
  1. **Hide Ads**: Eliminates in-stream video ad interruptions and sponsored feed banner cards.
  2. **Background Playback**: Continues audio playback when YouTube is minimized or screen is locked.
  3. **Download Button**: Enables the offline download button in the video controls bar.
  4. **Custom Theme (AMOLED Black)**: Overrides dark gray background with pure `#000000` pitch black for battery efficiency and high contrast.

### 3. [`appforge-manager`](./appforge-manager) — Android App (Mobile Phone)
- **What it is**: An Android APK installed directly on your smartphone (no laptop needed during daily patching).
- **Key Features**:
  - Built with **Kotlin** and modern **Jetpack Compose + Material 3**.
  - Integrated with Android Storage Access Framework (SAF) to pick YouTube APKs from your phone's Downloads folder.
  - Interactive patch toggles.
  - Live progress display during on-device extraction, bytecode mutation, and signing.
  - Native APK installation prompt via `FileProvider`.

---

## Building with GitHub Actions (no local build required)

This repository builds entirely in the cloud — your PC only needs **Git** and the **GitHub CLI**.

### CI (runs on every push to `main`)
- **`engine`** job — tests & builds `appforge-patcher` and `appforge-patches` JARs.
- **`manager-apk`** job — builds the **signed release APK** and uploads it as a downloadable artifact.

Grab the APK from: **repo → Actions → latest run → Artifacts → `appforge-manager`**

### Download

The latest signed APK is published at
**[Releases → latest](https://github.com/NaveenKumarYeluri/AppForge/releases/latest)**
(`appforge-manager.apk`), together with the engine JARs.

Installed builds also check this feed on launch: when a newer release exists the
dashboard shows a one-tap **Download & Install** button (the APK is fetched from
this repository and installed through the system package installer).

### Release (runs on tags like `v1.0.0`)
Publishes a GitHub Release containing the signed APK and engine JARs:

```bash
git tag v1.0.0
git push origin v1.0.0
```

### APK Signing — seamless updates

Every build is signed with the **same release keystore** so Android installs new
versions as in-place updates (never requiring uninstall/reinstall).

| Where | Keystore source |
| --- | --- |
| GitHub Actions | Encrypted [repository secrets](https://docs.github.com/actions/security-guides/using-secrets-in-github-actions): `APPFORGE_KEYSTORE_BASE64`, `APPFORGE_STORE_PASSWORD`, `APPFORGE_KEY_ALIAS`, `APPFORGE_KEY_PASSWORD` |
| Local builds | `signing/keystore.properties` (gitignored) |

> **⚠️ Backup `signing/` privately (e.g. a password manager or private cloud drive).**
> The keystore is never committed to the repo. If it is lost, existing installs
> can never be updated and must be reinstalled from scratch.

### Patched-app signing

The APKs produced *by* the patcher are independent of the Manager's signature.
`ApkSigner` signs them with **v1 + v2 + v3** using Google's official `apksig`
library (the same engine `apksigner` uses):

- **v2** is required for apps targeting API 30+ on Android 11 and newer, so a
  v1-only signature would simply be rejected on modern phones.
- The Manager keeps a single key at `filesDir/appforge-signing.p12` (created on
  first use). Re-patched builds therefore install as **in-place updates** instead
  of forcing an uninstall.

---

## Building locally (optional)

The repository intentionally ships **no Gradle wrapper** — cloud builds are the
primary path. If you do want a local build, install Gradle 8.5 and JDK 17, then:

```bash
# 1. Build the engine and publish it to ~/.m2
cd appforge-patcher && gradle jar publishToMavenLocal
cd ../appforge-patches && gradle jar publishToMavenLocal

# 2. Build the Manager (signed if signing/keystore.properties exists)
cd ../appforge-manager && gradle assembleRelease
```

Output: `appforge-manager/app/build/outputs/apk/release/app-release.apk`

### Using the App on Your Phone

The dashboard offers three ways to obtain the YouTube APK:

1. **Select APK from storage** — pick a file you already have.
2. **Download from APKMirror** — opens an in-app browser on the suggested version's
   listing. Split bundles (`.apkm`) are merged into a single APK automatically
   (same approach as ReVanced Manager), so no extra tooling is needed.
3. **Download from URL** — paste a direct link to an `.apk`/`.apkm`.

The dashboard picks a **target version from your Android version**: Android 10+
gets the current stable (`21.47.483`), Android 9 the last compatible build
(`21.23.485`), and Android 8 `20.26.46`. Override it any time with **Change**.

The in-app APKMirror browser opens the **API-filtered variant listing** for your
device, so it only lists builds that can actually be installed there.

Then choose patches → **Start** → **Install**. GmsCore is required for Google
account sign-in (the patched app is re-signed).

### Themes

Pick an accent (Ember, Cyan, Violet, Forest, Rose, Ocean) plus dark/light mode in the
dashboard. On **Android 12+** you can also enable **Material You** wallpaper colours;
the option is hidden on older versions because the dynamic-colour API does not exist
there (calling it would crash).

---

## Status & limitations

- **Fingerprints need per-version tuning.** YouTube renames and restructures code
  every release. The matcher now tolerates that better: access flags are matched
  as a bitmask, `stringsAny` accepts renamed constants, NOPs are ignored in opcode
  patterns, and each target can declare fallback fingerprints. If nothing matches,
  the patch **fails with a descriptive error** instead of silently applying nothing.
- **Resource patching works on-device for file-level changes and manifest edits.**
  Resource patches get a `ResourceContext` over the extracted APK (add/replace/
  delete assets, drawables, raw files), and `ManifestPatch` rewrites attributes in
  the compiled `AndroidManifest.xml` in place (e.g. `debuggable`, `allowBackup`,
  version fields) via a pure-Kotlin binary-XML editor. Changing `resources.arsc`
  string values or decoded XML still needs Apktool + `aapt2` (optional desktop
  module).
- **Patched YouTube needs GmsCore.** Because the APK is re-signed, Google account
  sign-in requires a microG/GmsCore build installed alongside it.
- **Signing capability:** patched APKs are now signed with v1 + v2 + v3 using the
  same key for every run, so re-patched builds install as in-place updates.



