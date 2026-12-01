package dev.appforge.patches.youtube

import dev.appforge.patcher.patch.Patch
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.ad.HideAdsPatch
import dev.appforge.patches.youtube.background.BackgroundPlayPatch
import dev.appforge.patches.youtube.download.DownloadPatch
import dev.appforge.patches.youtube.theme.CustomThemePatch

/**
 * Registry of all available YouTube patches in AppForge.
 *
 * This provides an easy bundle entry point for the AppForge Manager Android application.
 */
object YouTubePatches {

    /**
     * Target package name for YouTube.
     */
    const val PACKAGE_NAME = "com.google.android.youtube"

    /**
     * List of all patch classes for YouTube.
     */
    val allPatches: List<Class<out Patch>> = listOf(
        HideAdsPatch::class.java,
        BackgroundPlayPatch::class.java,
        DownloadPatch::class.java,
        CustomThemePatch::class.java
    )

    /**
     * Factory function to instantiate fresh patch objects.
     */
    fun createDefaultPatches(): List<Patch> = listOf(
        HideAdsPatch(),
        BackgroundPlayPatch(),
        DownloadPatch(),
        CustomThemePatch()
    )

    /**
     * Information helper for UI display in the Manager app.
     */
    data class PatchDescription(
        val name: String,
        val description: String,
        val defaultEnabled: Boolean,
        val patchFactory: () -> Patch
    )

    fun getPatchDescriptions(): List<PatchDescription> {
        return listOf(
            PatchDescription(
                name = "Hide Ads",
                description = "Blocks video stream ads and promotional banner cards.",
                defaultEnabled = true,
                patchFactory = { HideAdsPatch() }
            ),
            PatchDescription(
                name = "Background Playback",
                description = "Allows playback to continue when app is minimized or screen is locked.",
                defaultEnabled = true,
                patchFactory = { BackgroundPlayPatch() }
            ),
            PatchDescription(
                name = "Download Button",
                description = "Shows the download/offline button in the player action bar.",
                defaultEnabled = true,
                patchFactory = { DownloadPatch() }
            ),
            PatchDescription(
                name = "Custom Theme (AMOLED Black)",
                description = "Forces pure black background for high contrast and OLED power saving.",
                defaultEnabled = false,
                patchFactory = { CustomThemePatch() }
            )
        )
    }
}

