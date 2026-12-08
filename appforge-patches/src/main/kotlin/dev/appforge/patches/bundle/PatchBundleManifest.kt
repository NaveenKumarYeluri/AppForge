package dev.appforge.patches.bundle

import dev.appforge.patches.PatchCatalog

/**
 * JSON contract shared by the build pipeline and the Manager.
 *
 * The manifest is stored inside `appforge-patch-bundle.jar` next to
 * `classes.dex`. The Manager reads it without loading any bundle code, renders
 * the patch list, and only then creates classes through a verified
 * `DexClassLoader`.
 */
data class PatchBundleManifest(
    val apiVersion: Int = API_VERSION,
    val bundleVersion: String,
    val minManagerVersion: String? = null,
    val apps: List<PatchBundleApp>
) {
    fun toJson(): String = buildString {
        append('{')
        append("\"apiVersion\":").append(apiVersion).append(',')
        append("\"bundleVersion\":").append(bundleVersion.json()).append(',')
        append("\"minManagerVersion\":")
        if (minManagerVersion == null) append("null") else append(minManagerVersion.json())
        append(",\"apps\":[")
        apps.forEachIndexed { appIndex, app ->
            if (appIndex > 0) append(',')
            append('{')
            append("\"packageName\":").append(app.packageName.json()).append(',')
            append("\"displayName\":").append(app.displayName.json()).append(',')
            append("\"recommendedVersion\":")
            if (app.recommendedVersion == null) append("null")
            else append(app.recommendedVersion.json())
            append(",\"cloneSupportClasses\":[")
            app.cloneSupportClasses.forEachIndexed { index, className ->
                if (index > 0) append(',')
                append(className.json())
            }
            append("],\"patches\":[")
            app.patches.forEachIndexed { patchIndex, patch ->
                if (patchIndex > 0) append(',')
                append('{')
                append("\"name\":").append(patch.name.json()).append(',')
                append("\"description\":").append(patch.description.json()).append(',')
                append("\"defaultEnabled\":").append(patch.defaultEnabled).append(',')
                append("\"factoryClass\":").append(patch.factoryClass.json()).append(',')
                append("\"factoryKind\":").append(patch.factoryKind.json()).append(',')
                append("\"supportedVersions\":[")
                patch.supportedVersions.forEachIndexed { index, version ->
                    if (index > 0) append(',')
                    append(version.json())
                }
                append("],\"options\":[")
                patch.options.forEachIndexed { index, option ->
                    if (index > 0) append(',')
                    append('{')
                    append("\"id\":").append(option.id.json()).append(',')
                    append("\"label\":").append(option.label.json()).append(',')
                    append("\"description\":").append(option.description.json()).append(',')
                    append("\"defaultEnabled\":").append(option.defaultEnabled)
                    append('}')
                }
                append("]}")
            }
            append("]}")
        }
        append("]}")
    }

    companion object {
        const val API_VERSION = 1
    }
}

data class PatchBundleApp(
    val packageName: String,
    val displayName: String,
    val recommendedVersion: String?,
    val patches: List<PatchBundlePatch>,
    val cloneSupportClasses: List<String> = emptyList()
)

data class PatchBundlePatch(
    val name: String,
    val description: String,
    val defaultEnabled: Boolean,
    val supportedVersions: List<String>,
    val options: List<PatchBundleOption>,
    val factoryClass: String,
    val factoryKind: String
)

data class PatchBundleOption(
    val id: String,
    val label: String,
    val description: String,
    val defaultEnabled: Boolean
)

/** Build-time entry point used by the `generatePatchBundleManifest` Gradle task. */
object GenerateBundleManifest {
    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size >= 2) { "Usage: <output.json> <bundleVersion>" }

        val apps = PatchCatalog.bundles.map { bundle ->
            PatchBundleApp(
                packageName = bundle.packageName,
                displayName = bundle.displayName,
                recommendedVersion = bundle.recommendedVersion,
                cloneSupportClasses = bundle.cloneSupportClassNames,
                patches = bundle.patchDescriptions.map { patch ->
                    PatchBundlePatch(
                        name = patch.name,
                        description = patch.description,
                        defaultEnabled = patch.defaultEnabled,
                        supportedVersions = patch.supportedVersions,
                        factoryClass = patch.factoryClass,
                        factoryKind = patch.factoryKind,
                        options = patch.options.map { option ->
                            PatchBundleOption(
                                id = option.id,
                                label = option.label,
                                description = option.description,
                                defaultEnabled = option.defaultEnabled
                            )
                        }
                    )
                }
            )
        }

        val output = java.io.File(args[0])
        output.parentFile?.mkdirs()
        output.writeText(
            PatchBundleManifest(
                bundleVersion = args[1],
                apps = apps
            ).toJson()
        )
    }
}

private fun String.json(): String = buildString {
    append('"')
    for (char in this@json) {
        when (char) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> {
                if (char < ' ') {
                    append("\\u").append(char.code.toString(16).padStart(4, '0'))
                } else {
                    append(char)
                }
            }
        }
    }
    append('"')
}
