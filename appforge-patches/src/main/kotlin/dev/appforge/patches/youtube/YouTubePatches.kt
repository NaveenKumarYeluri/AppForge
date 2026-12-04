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
 * Besides listing patches this exposes a **suggested version**: the version that
 * the most patches declare compatibility with. Latest YouTube releases routinely
 * break patches, so the Manager pins and advertises this version instead of
 * letting users waste time on the newest build.
 */
object YouTubePatches {

    /** Target package name for YouTube. */
    const val PACKAGE_NAME = "com.google.android.youtube"

    /**
     * Suggested YouTube version for patching.
     *
     * Set to the latest stable release at the time of writing (Nov 2026). Google
     * blocks very old clients server-side, so this must track reality — and users
     * can override it from the dashboard, because patch compatibility and the
     * device's Android version both constrain the choice.
     */
    const val TARGET_VERSION = "21.47.483"

    /** List of all patch classes for YouTube. */
    val allPatches: List<Class<out Patch>> = listOf(
        HideAdsPatch::class.java,
        BackgroundPlayPatch::class.java,
        DownloadPatch::class.java,
        CustomThemePatch::class.java
    )

    /** Factory function to instantiate fresh patch objects. */
    fun createDefaultPatches(): List<Patch> = listOf(
        HideAdsPatch(),
        BackgroundPlayPatch(),
        DownloadPatch(),
        CustomThemePatch()
    )

    /** Information helper for UI display in the Manager app. */
    data class PatchDescription(
        val name: String,
        val description: String,
        val defaultEnabled: Boolean,
        /** Versions this patch declares compatibility with (empty = any). */
        val supportedVersions: List<String>,
        val patchFactory: () -> Patch
    )

    fun getPatchDescriptions(): List<PatchDescription> = listOf(
        describe(
            name = "Hide Ads",
            description = "Blocks video stream ads and promotional banner cards.",
            defaultEnabled = true,
            factory = { HideAdsPatch() }
        ),
        describe(
            name = "Background Playback",
            description = "Allows playback to continue when app is minimized or screen is locked.",
            defaultEnabled = true,
            factory = { BackgroundPlayPatch() }
        ),
        describe(
            name = "Download Button",
            description = "Shows the download/offline button in the player action bar.",
            defaultEnabled = true,
            factory = { DownloadPatch() }
        ),
        describe(
            name = "Custom Theme (AMOLED Black)",
            description = "Forces pure black background for high contrast and OLED power saving.",
            defaultEnabled = false,
            factory = { CustomThemePatch() }
        )
    )

    /**
     * The version most patches support — i.e. the least likely to break.
     *
     * @return A version string, or `null` when no patch pins a version.
     */
    fun recommendedVersion(): String? {
        val counts = mutableMapOf<String, Int>()
        getPatchDescriptions().forEach { description ->
            description.supportedVersions.forEach { version ->
                counts[version] = (counts[version] ?: 0) + 1
            }
        }
        return counts.maxByOrNull { it.value }?.key
    }

    private fun describe(
        name: String,
        description: String,
        defaultEnabled: Boolean,
        factory: () -> Patch
    ): PatchDescription {
        val versions = factory().javaClass
            .getAnnotation(PatchMetadata::class.java)
            ?.compatiblePackages
            ?.flatMap { it.versions.toList() }
            ?: emptyList()

        return PatchDescription(
            name = name,
            description = description,
            defaultEnabled = defaultEnabled,
            supportedVersions = versions,
            patchFactory = factory
        )
    }
}
