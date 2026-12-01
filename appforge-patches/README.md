# AppForge Patches

The official patch repository for the AppForge ecosystem, targeting YouTube modifications.

## Included Patches

| Patch | Category | Description |
|---|---|---|
| **Hide Ads** | Media / Ads | Blocks video stream ads and promotional banner cards in feeds and search results. |
| **Background Playback** | Media / Audio | Keeps audio playing when YouTube is minimized or screen is locked. |
| **Download Button** | UI / Actions | Displays the download action button in the player control bar. |
| **Custom Theme (AMOLED)** | UI / Theme | Replaces dark gray theme with pure pitch black (#000000) for OLED power saving. |

## Integration with AppForge Manager

The patches are bundled directly into the `appforge-manager` Android app using the `YouTubePatches` registry:

```kotlin
// In the Manager App:
val selectedPatches = YouTubePatches.getPatchDescriptions()
    .filter { userToggledState[it.name] == true }
    .map { it.patchFactory() }

val patcher = Patcher(config)
patcher.patch(selectedPatches, progressCallback)
```

