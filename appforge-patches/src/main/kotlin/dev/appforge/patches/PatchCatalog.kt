package dev.appforge.patches

import dev.appforge.patches.youtube.YouTubePatches

/**
 * Registry of app-specific patch bundles.
 *
 * This is the single place the Manager asks "what can I patch in this APK?".
 * Unknown packages deliberately return `null` so the UI can say the app is not
 * supported yet instead of offering patches that would fail.
 */
object PatchCatalog {

    /** Every supported app. Add new bundles here. */
    val bundles: List<AppPatchBundle> = listOf(
        YouTubePatches
    )

    /** The bundle for [packageName], or `null` when the app is not supported. */
    fun bundleFor(packageName: String): AppPatchBundle? =
        bundles.firstOrNull { it.packageName == packageName }

    /** Patches available for [packageName] (empty when unsupported). */
    fun descriptionsFor(packageName: String): List<PatchDescription> =
        bundleFor(packageName)?.patchDescriptions ?: emptyList()

    /** Packages with a dedicated patch bundle. */
    fun supportedPackages(): List<String> = bundles.map { it.packageName }
}
