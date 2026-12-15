# AppForge Manager

Native Android front end for AppForge, built with Kotlin and Jetpack Compose.

## Capabilities

- Detects the selected APK's package, version and label.
- Shows the app-specific patch bundle registered for that package (YouTube is
  currently the only bundled app).
- Imports the source APK once into per-package storage so failed runs can be
  retried without selecting or downloading it again.
- Runs DEX patching, optional package cloning (`<package>.appforge`) and signing
  entirely on the device.
- Reports patch failures and installs the result through the package installer
  (silent in-place updates on Android 12+ where allowed).
- Saves the finished APK anywhere through the system file picker (Downloads,
  Drive, other folders) in addition to installing it.
- Downloads signed patch bundles from the release feed, verifies the bundle
  against the Manager's own signing certificate, and loads it with
  `DexClassLoader`. Built-in patches remain the fallback.

## Building

The engine and patch JARs must be built first:

```bash
cd ../appforge-patcher && gradle test jar publishToMavenLocal
cd ../appforge-patches && gradle test jar publishToMavenLocal
cd ../appforge-manager && gradle :app:assembleDebug
```

Output: `appforge-manager/app/build/outputs/apk/debug/app-debug.apk`.

Release builds use the signing configuration described in the repository
README. Requires JDK 17, Gradle 9.9.3 and Android SDK 36.
