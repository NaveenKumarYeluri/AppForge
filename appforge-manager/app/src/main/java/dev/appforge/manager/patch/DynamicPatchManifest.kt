package dev.appforge.manager.patch

import org.json.JSONObject

/**
 * Metadata embedded in a signed patch bundle.
 *
 * This is read without loading any bundle code, so the UI can render patches
 * before a verified [DexClassLoader] is created.
 */
data class DynamicPatchManifest(
    val apiVersion: Int,
    val bundleVersion: String,
    val minManagerVersion: String?,
    val apps: List<DynamicPatchApp>
) {
    companion object {
        const val API_VERSION = 1

        fun parse(json: String): DynamicPatchManifest? = runCatching {
            val root = JSONObject(json)
            val appsJson = root.optJSONArray("apps") ?: return null
            val apps = buildList {
                for (i in 0 until appsJson.length()) {
                    val appJson = appsJson.getJSONObject(i)
                    val patchesJson = appJson.optJSONArray("patches") ?: continue
                    val patches = buildList {
                        for (p in 0 until patchesJson.length()) {
                            val patchJson = patchesJson.getJSONObject(p)
                            val optionsJson = patchJson.optJSONArray("options")
                            val options = buildList {
                                if (optionsJson != null) {
                                    for (o in 0 until optionsJson.length()) {
                                        val optionJson = optionsJson.getJSONObject(o)
                                        add(
                                            DynamicPatchOption(
                                                id = optionJson.getString("id"),
                                                label = optionJson.optString("label"),
                                                description = optionJson.optString("description"),
                                                defaultEnabled = optionJson.optBoolean("defaultEnabled", true)
                                            )
                                        )
                                    }
                                }
                            }
                            val versionsJson = patchJson.optJSONArray("supportedVersions")
                            val versions = buildList {
                                if (versionsJson != null) {
                                    for (v in 0 until versionsJson.length()) {
                                        add(versionsJson.getString(v))
                                    }
                                }
                            }
                            add(
                                DynamicPatch(
                                    name = patchJson.getString("name"),
                                    description = patchJson.optString("description"),
                                    defaultEnabled = patchJson.optBoolean("defaultEnabled", true),
                                    supportedVersions = versions,
                                    options = options,
                                    factoryClass = patchJson.getString("factoryClass"),
                                    factoryKind = patchJson.optString("factoryKind", "noarg")
                                )
                            )
                        }
                    }
                    val cloneJson = appJson.optJSONArray("cloneSupportClasses")
                    val cloneClasses = buildList {
                        if (cloneJson != null) {
                            for (c in 0 until cloneJson.length()) add(cloneJson.getString(c))
                        }
                    }
                    add(
                        DynamicPatchApp(
                            packageName = appJson.getString("packageName"),
                            displayName = appJson.optString("displayName", appJson.getString("packageName")),
                            recommendedVersion = appJson.optString("recommendedVersion")
                                .takeIf { it.isNotBlank() && it != "null" },
                            patches = patches,
                            cloneSupportClasses = cloneClasses
                        )
                    )
                }
            }
            DynamicPatchManifest(
                apiVersion = root.getInt("apiVersion"),
                bundleVersion = root.optString("bundleVersion", "0"),
                minManagerVersion = root.optString("minManagerVersion")
                    .takeIf { it.isNotBlank() && it != "null" },
                apps = apps
            )
        }.getOrNull()
    }
}

data class DynamicPatchApp(
    val packageName: String,
    val displayName: String,
    val recommendedVersion: String?,
    val patches: List<DynamicPatch>,
    val cloneSupportClasses: List<String>
)

data class DynamicPatch(
    val name: String,
    val description: String,
    val defaultEnabled: Boolean,
    val supportedVersions: List<String>,
    val options: List<DynamicPatchOption>,
    val factoryClass: String,
    val factoryKind: String
)

data class DynamicPatchOption(
    val id: String,
    val label: String,
    val description: String,
    val defaultEnabled: Boolean
)
