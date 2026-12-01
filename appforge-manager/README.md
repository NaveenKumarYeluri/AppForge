# AppForge Manager (Android Mobile App)

AppForge Manager is a native Android application built with **Kotlin** and **Jetpack Compose** that allows you to patch Android apps directly on your Android phone without needing a computer.

## Key Capabilities

- **100% On-Device Patching**: Parses DEX bytecode, resolves method fingerprints, and rebuilds APKs directly using Android device hardware.
- **Pre-Bundled Patches**: Patches for YouTube (Ad blocking, Background playback, Download button, AMOLED black theme) are built directly into the app.
- **Modern Jetpack Compose UI**: Clean Material 3 dark interface with live progress monitoring across every stage of the patching lifecycle.
- **Seamless Package Installation**: Uses Android `FileProvider` to prompt system installation of the modified APK once patching completes.

## Building the Manager APK

To build the Manager APK on your PC using Android Studio or Gradle:

```bash
cd appforge-manager
./gradlew assembleDebug
```

The compiled APK will be generated at:
`appforge-manager/app/build/outputs/apk/debug/app-debug.apk`

Copy this APK to your phone and install it to use AppForge Manager!

