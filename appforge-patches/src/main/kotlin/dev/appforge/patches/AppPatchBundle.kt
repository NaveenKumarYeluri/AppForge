package dev.appforge.patches

import dev.appforge.patcher.patch.Patch
import dev.appforge.patcher.patch.PatchMetadata

/** A user-facing option of a patch (mirrors [dev.appforge.patcher.patch.PatchOption]). */
data class PatchOptionInfo(
    val id: String,
    val label: String,
    val description: String,
    val defaultEnabled: Boolean
)

/** UI-facing description of one patch, including its factory and options. */
data class PatchDescription(
    val name: String,
    val description: String,
    val defaultEnabled: Boolean,
    /** Versions this patch declares compatibility with (empty = any). */
    val supportedVersions: List<String>,
    /** Fine-grained toggles rendered under the patch. */
    val options: List<PatchOptionInfo>,
    /** Fully-qualified patch class, used by signed runtime bundles. */
    val factoryClass: String,
    /** `"options"` when the class has a `(Set<String>)` constructor, else `"noarg"`. */
    val factoryKind: String,
    /** Creates the patch with the chosen option ids. */
    val patchFactory: (Set<String>) -> Patch
)

/**
 * Patches that belong to one Android application.
 *
 * The Manager detects the package name of the selected APK and asks the
 * [PatchCatalog] for the matching bundle. Adding support for a new app means
 * adding a bundle here — no UI changes are required.
 *
 * A bundle is **app-specific by design**: patches are written against that
 * app's code and versions, so there is deliberately no "works everywhere"
 * patch collection.
 */
interface AppPatchBundle {

    /** Android package this bundle targets (e.g. `com.google.android.youtube`). */
    val packageName: String

    /** Human-readable app name shown in the Manager. */
    val displayName: String

    /** All patches in this bundle, in display order. */
    val patchDescriptions: List<PatchDescription>

    /** Version most patches were written for, if the bundle pins versions. */
    val recommendedVersion: String?
        get() = recommendedVersionFrom(patchDescriptions)

    /** Instantiates every patch enabled by default. */
    fun createDefaultPatches(): List<Patch> =
        patchDescriptions
            .filter { it.defaultEnabled }
            .map { it.patchFactory(defaultOptions(it)) }

    /**
     * Patches applied automatically when the result is installed as a clone
     * (alongside the original app). They fix package-name assumptions in the
     * target app and are not offered as user-facing toggles.
     */
    fun cloneSupportPatches(): List<Patch> = emptyList()

    /**
     * Class names corresponding to [cloneSupportPatches], used by signed runtime
     * bundles to recreate them through reflection.
     */
    val cloneSupportClassNames: List<String>
        get() = emptyList()

    /** Option ids enabled by default for [description]. */
    fun defaultOptions(description: PatchDescription): Set<String> =
        description.options.filter { it.defaultEnabled }.map { it.id }.toSet()
}

/**
 * Builds a [PatchDescription] from the [PatchMetadata] annotation on the class
 * produced by [factory]. Keeping metadata in one place avoids drift between the
 * patch and the UI.
 */
fun patchDescription(
    defaultEnabled: Boolean = true,
    factory: (Set<String>) -> Patch
): PatchDescription {
    val sample = factory(emptySet())
    val metadata = sample.javaClass.getAnnotation(PatchMetadata::class.java)

    val factoryKind = if (
        sample.javaClass.constructors.any { constructor ->
            constructor.parameterTypes.size == 1 &&
                constructor.parameterTypes[0] == Set::class.java
        }
    ) {
        "options"
    } else {
        "noarg"
    }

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
        name = metadata?.name ?: sample.javaClass.simpleName,
        description = metadata?.description ?: "",
        defaultEnabled = defaultEnabled,
        supportedVersions = versions,
        options = options,
        factoryClass = sample.javaClass.name,
        factoryKind = factoryKind,
        patchFactory = factory
    )
}

/** The version most patches in [descriptions] declare support for. */
fun recommendedVersionFrom(descriptions: List<PatchDescription>): String? {
    val counts = mutableMapOf<String, Int>()
    descriptions.forEach { description ->
        description.supportedVersions.forEach { version ->
            counts[version] = (counts[version] ?: 0) + 1
        }
    }
    return counts.maxByOrNull { it.value }?.key
}
