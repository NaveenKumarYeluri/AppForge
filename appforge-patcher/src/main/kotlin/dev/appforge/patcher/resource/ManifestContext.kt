package dev.appforge.patcher.resource

import dev.appforge.patcher.resource.arsc.ResourceTable
import dev.appforge.patcher.resource.axml.AndroidBinaryXml
import java.io.File

/**
 * Edits the **compiled** `AndroidManifest.xml` of the APK being patched.
 *
 * This works entirely on-device: [AndroidBinaryXml] rewrites attribute values in
 * place, so no `aapt2` or Apktool is required. Only existing attributes can be
 * changed; adding new elements is out of scope.
 *
 * ```kotlin
 * override fun execute(context: ManifestContext) {
 *     context.setBoolean("application", "debuggable", true)
 * }
 * ```
 *
 * @param manifestFile The extracted, compiled `AndroidManifest.xml`.
 */
class ManifestContext(val manifestFile: File) {

    init {
        require(manifestFile.exists() && manifestFile.isFile) {
            "AndroidManifest.xml not found at ${manifestFile.absolutePath}"
        }
    }

    /** Sets a boolean attribute such as `android:allowBackup`. */
    fun setBoolean(element: String, attribute: String, value: Boolean): Boolean =
        AndroidBinaryXml.setBoolean(manifestFile, element, attribute, value)

    /** Sets a decimal integer attribute such as `android:versionCode`. */
    fun setInt(element: String, attribute: String, value: Int): Boolean =
        AndroidBinaryXml.setInt(manifestFile, element, attribute, value)

    /** Reads the current typed value of an attribute, or `null` if absent. */
    fun read(element: String, attribute: String): AndroidBinaryXml.AttributeValue? =
        AndroidBinaryXml.read(manifestFile, element, attribute)

    /** Reads a string attribute, or `null` when it is absent or not a string. */
    fun readString(element: String, attribute: String): String? =
        AndroidBinaryXml.readString(manifestFile, element, attribute)

    /** The package name declared by `<manifest package="…">`. */
    fun packageName(): String? = readString("manifest", "package")

    /** Rewrites manifest string-pool entries; useful for `<queries>` package names. */
    fun replaceStrings(transform: (String) -> String): Int =
        AndroidBinaryXml.replaceStrings(manifestFile, transform)

    /**
     * Appends [suffix] to the manifest package name, producing a clone that can be
     * installed alongside the original app.
     *
     * Every occurrence of the old package name in the manifest (provider
     * authorities, custom permissions, process names, …) and in `resources.arsc`
     * is rewritten, so the clone behaves like an independent app.
     *
     * @return The new package name.
     * @throws IllegalStateException if the manifest has no package name.
     */
    fun renamePackage(suffix: String): String {
        val current = packageName()
            ?: error("AndroidManifest.xml does not declare a package name")
        if (suffix.isEmpty()) return current
        require(suffix.startsWith(".")) { "Package suffix must start with '.', got '$suffix'" }

        val target = current + suffix

        // Rename package-qualified values (authorities, permissions, process
        // names, …) first. The exact package string is left alone so values such
        // as microG's spoofed package declaration keep the original name.
        AndroidBinaryXml.replaceStrings(manifestFile) { value ->
            if (value.startsWith("$current.")) {
                target + value.removePrefix(current)
            } else {
                value
            }
        }
        AndroidBinaryXml.setString(manifestFile, "manifest", "package", target)

        val resourceTable = File(manifestFile.parentFile, "resources.arsc")
        if (resourceTable.isFile) {
            ResourceTable.renamePackage(resourceTable, current, target)
        }
        return target
    }

    /**
     * Adds a `<meta-data>` entries to the `<application>` element.
     *
     * @return `true` if the entries were inserted.
     */
    fun addMetaData(entries: List<Pair<String, String>>): Boolean =
        AndroidBinaryXml.addMetaData(manifestFile, entries)

    /**
     * Adds a leaf `<activity android:name="...">` entry to `<application>`.
     *
     * @return `true` if the activity was inserted.
     */
    fun addActivity(className: String, label: String? = null): Boolean =
        AndroidBinaryXml.addActivity(manifestFile, className, label)

    /**
     * Throws if an attribute could not be updated.
     *
     * Use this in patches when the attribute is expected to exist; it turns a
     * silent no-op into a clear, attributable failure.
     */
    fun requireBoolean(element: String, attribute: String, value: Boolean) {
        check(setBoolean(element, attribute, value)) {
            "Attribute '$attribute' on <$element> was not found in AndroidManifest.xml"
        }
    }
}
