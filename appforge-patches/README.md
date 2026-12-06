# AppForge Patches

App-specific patch bundles for AppForge.

## Structure

Each supported app has one bundle implementing `AppPatchBundle` (package name,
display name, patch list and recommended version). Bundles are registered in
`PatchCatalog`; the Manager selects one by the package name of the APK being
patched.

```kotlin
object MyAppPatches : AppPatchBundle {
    override val packageName = "com.example.app"
    override val displayName = "Example App"

    override val patchDescriptions = listOf(
        patchDescription(factory = { options -> MyPatch(options) })
    )
}
```

`patchDescription` reads the patch's `@PatchMetadata`, so names, descriptions,
compatible versions and per-patch switches stay defined next to the patch code.

**Generic/universal patches are intentionally not provided.** Every patch is
written for a specific app and its supported versions.

## Included app: YouTube

| Patch | Description |
|---|---|
| Hide Ads | Granular toggles for in-stream video, feed, Shorts and overlay ads. |
| Background Playback | Continues audio when minimized or the screen is off. |
| Download Button | Restores the offline download action. |
| Custom Theme (AMOLED) | Pure black background. |

## Building

```bash
gradle test jar publishToMavenLocal
```

Requires JDK 17 and Gradle 9.9.3. The `appforge-patcher` JAR must be published
to Maven Local first.
