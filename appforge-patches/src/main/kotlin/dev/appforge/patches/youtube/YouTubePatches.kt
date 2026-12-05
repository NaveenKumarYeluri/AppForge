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

    /** Factory function to instantiate fresh patch objects with default options. */
    fun createDefaultPatches(): List<Patch> = getPatchDescriptions().map { description ->
        description.patchFactory(defaultOptions(description))
    }

    /** A user-facing option of a patch (mirrors [dev.appforge.patcher.patch.PatchOption]). */
    data class PatchOptionInfo(
        val id: String,
        val label: String,
        val description: String,
        val defaultEnabled: Boolean
    )

    /** Information helper for UI display in the Manager app. */
    data class PatchDescription(
        val name: String,
        val description: String,
        val defaultEnabled: Boolean,
        /** Versions this patch declares compatibility with (empty = any). */
        val supportedVersions: List<String>,
        /** Fine-grained toggles rendered under the patch. */
        val options: List<PatchOptionInfo>,
        /** Creates the patch with the chosen option ids. */
        val patchFactory: (Set<String>) -> Patch
    )

    fun getPatchDescriptions(): List<PatchDescription> = listOf(
        describe(
            name = "Hide Ads",
            description = "Blocks selected ad types: in-stream video ads, feed cards, Shorts ads and overlays.",
            defaultEnabled = true,
            factory = { options -> HideAdsPatch(options) }
        ),
        describe(
            name = "Background Playback",
            description = "Allows playback to continue when app is minimized or screen is locked.",
            defaultEnabled = true,
            factory = { _ -> BackgroundPlayPatch() }
        ),
        describe(
            name = "Download Button",
            description = "Shows the download/offline button in the player action bar.",
            defaultEnabled = true,
            factory = { _ -> DownloadPatch() }
        ),
        describe(
            name = "Custom Theme (AMOLED Black)",
            description = "Forces pure black background for high contrast and OLED power saving.",
            defaultEnabled = false,
            factory = { _ -> CustomThemePatch() }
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

    /** Option ids enabled by default for [description]. */
    fun defaultOptions(description: PatchDescription): Set<String> =
        description.options.filter { it.defaultEnabled }.map { it.id }.toSet()

    private fun describe(
        name: String,
        description: String,
        defaultEnabled: Boolean,
        factory: (Set<String>) -> Patch
    ): PatchDescription {
        val metadata = factory(emptySet()).javaClass.getAnnotation(PatchMetadata::class.java)

        val versions = metadata?.compatiblePackages
            ?.flatMap { it.versions.toList() }
            ?: emptyList()

        val options = metadata?.options
            ?.map { option ->
                PatchOptionInfo(
                    id = option.id,
                    label = option.label,
                    description = option.description,
                    defaultEnabled = option.defaultEnabled
                )
            }
            ?: emptyList()

        return PatchDescription(
            name = name,
            description = description,
            defaultEnabled = defaultEnabled,
            supportedVersions = versions,
            options = options,
            patchFactory = factory
        )
    }
}
