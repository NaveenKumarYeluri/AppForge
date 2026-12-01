# AppForge Ecosystem

AppForge is an independent personal Android app patching platform inspired by ReVanced. It enables modifying Android applications (starting with YouTube) directly on your Android phone or via PC build tools.

## Repository Architecture

The ecosystem consists of three decoupled repositories:

```
personal-image-editing-tool/
├── appforge-patcher/     # Core Kotlin bytecode & DEX manipulation engine
├── appforge-patches/     # Official patch definitions (Hide Ads, Background Play, etc.)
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

## Getting Started: Building the Manager APK

### Requirements on your PC:
- **Java JDK 17 or 21**
- **Android SDK** or **Android Studio** (for assembling the Manager APK)
- **Git**

### Steps to Build the Manager APK:
1. Open the project in Android Studio or navigate to `appforge-manager`:
   ```bash
   cd appforge-manager
   ./gradlew assembleDebug
   ```
2. The generated APK will be located at:
   `appforge-manager/app/build/outputs/apk/debug/app-debug.apk`
3. Transfer and install `app-debug.apk` onto your Android phone.

### Using the App on Your Phone:
1. Download a compatible stock YouTube APK (e.g. from APKMirror) onto your phone.
2. Open **AppForge Manager**.
3. Tap **Select YouTube APK to Patch**.
4. Choose the patches you wish to enable (Hide Ads, Background Play, Download Button, AMOLED Black).
5. Tap **Start Patching** and wait for the engine to complete.
6. Tap **Install Patched App**!

