package dev.appforge.manager.patch

import android.content.Context
import android.util.Log
import dev.appforge.patcher.patch.Patch
import dev.appforge.patches.PatchCatalog
import dev.appforge.patches.PatchDescription
import dev.appforge.manager.diagnostics.DiagnosticsLog
import dev.appforge.manager.update.UpdateChecker
import dev.appforge.patches.PatchOptionInfo

/**
 * The patch source shown in the Manager.
 *
 * A verified downloaded bundle takes precedence for the apps it declares; the
 * compile-time bundle remains the fallback, so the app is never left without
 * patches when offline or before the first bundle update.
 */
object PatchRepository {

    @Volatile
    private var loaded: PatchBundleStore.Loaded? = null

    /** Reloads the installed bundle. Cheap enough to call at startup. */
    fun refresh(context: Context) {
        val candidate = PatchBundleStore.load(context)
        val managerVersion = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
        val stale = candidate != null && managerVersion != null &&
            UpdateChecker.compareVersions(candidate.manifest.bundleVersion, managerVersion) < 0
        if (stale) {
            DiagnosticsLog.log(
                context,
                "PATCH",
                "ignoring older downloaded bundle ${candidate!!.manifest.bundleVersion} " +
                    "(manager $managerVersion); using newer built-in patches"
            )
        }
        loaded = if (stale) null else candidate
        val version = loaded?.manifest?.bundleVersion ?: "built-in"
        Log.i("AppForge", "Patch bundle loaded: $version")
        DiagnosticsLog.log(context, "PATCH", "bundle loaded: $version")
    }

    /** Installed bundle version, or `null` when using the built-in catalog. */
    fun bundleVersion(): String? = loaded?.manifest?.bundleVersion

    fun isSupported(packageName: String): Boolean =
        dynamicApp(packageName) != null || PatchCatalog.bundleFor(packageName) != null

    fun displayName(packageName: String): String =
        dynamicApp(packageName)?.displayName
            ?: PatchCatalog.bundleFor(packageName)?.displayName
            ?: packageName

    fun recommendedVersion(packageName: String): String? =
        dynamicApp(packageName)?.recommendedVersion
            ?: PatchCatalog.bundleFor(packageName)?.recommendedVersion

    fun descriptionsFor(packageName: String): List<PatchDescription> {
        val bundle = loaded
        val app = dynamicApp(packageName)
        if (bundle != null && app != null) {
            return app.patches.map { patch ->
                patch.toDescription(bundle.classLoader, packageName)
            }
        }
        return PatchCatalog.descriptionsFor(packageName)
    }

    /** Extra patches required for a side-by-side clone. */
    fun cloneSupportPatches(packageName: String): List<Patch> {
        val bundle = loaded
        val app = dynamicApp(packageName)
        if (bundle != null && app != null) {
            val patches = app.cloneSupportClasses.mapNotNull { className ->
                runCatching {
                    instantiate(bundle.classLoader, className, emptySet(), "noarg")
                }.getOrNull()
            }
            if (patches.isNotEmpty()) return patches
        }
        return PatchCatalog.bundleFor(packageName)?.cloneSupportPatches() ?: emptyList()
    }

    /** Supported apps as `(packageName, displayName)`, dynamic bundle first. */
    fun supportedApps(): List<Pair<String, String>> {
        val result = linkedMapOf<String, String>()
        loaded?.manifest?.apps?.forEach { result[it.packageName] = it.displayName }
        PatchCatalog.bundles.forEach { bundle ->
            result.putIfAbsent(bundle.packageName, bundle.displayName)
        }
        return result.map { it.key to it.value }
    }

    private fun dynamicApp(packageName: String): DynamicPatchApp? =
        loaded?.manifest?.apps?.firstOrNull { it.packageName == packageName }

    private fun DynamicPatch.toDescription(
        loader: ClassLoader,
        packageName: String
    ): PatchDescription = PatchDescription(
        name = name,
        description = description,
        defaultEnabled = defaultEnabled,
        supportedVersions = supportedVersions,
        options = options.map { option ->
            PatchOptionInfo(
                id = option.id,
                label = option.label,
                description = option.description,
                defaultEnabled = option.defaultEnabled
            )
        },
        factoryClass = factoryClass,
        factoryKind = factoryKind,
        patchFactory = { chosenOptions ->
            runCatching {
                instantiate(loader, factoryClass, chosenOptions, factoryKind)
            }.getOrElse { error ->
                // A stale bundle must not brick the app: fall back to the
                // built-in patch with the same display name.
                val fallback = PatchCatalog.descriptionsFor(packageName)
                    .firstOrNull { it.name == name }
                fallback?.patchFactory?.invoke(chosenOptions) ?: throw error
            }
        }
    )

    private fun instantiate(
        loader: ClassLoader,
        className: String,
        options: Set<String>,
        kind: String
    ): Patch {
        val type = Class.forName(className, true, loader)
        return if (kind == "options") {
            type.getConstructor(Set::class.java).newInstance(options) as Patch
        } else {
            type.getDeclaredConstructor().newInstance() as Patch
        }
    }
}
