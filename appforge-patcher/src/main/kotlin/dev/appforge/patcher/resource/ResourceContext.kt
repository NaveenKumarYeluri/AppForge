/**
 * # ResourceContext — The "World View" for Resource Patches
 *
 * This class is the primary API surface that patch authors interact with when writing
 * [ResourcePatch][dev.appforge.patcher.patch.ResourcePatch]es. It provides access to
 * the **decoded** Android resources — XML files, string values, drawables, and the
 * AndroidManifest.
 *
 * ## How it works (big picture)
 * 1. Before any resource patch runs, the patcher decodes the APK's binary resources
 *    using Apktool, producing human-readable XML files in a temporary directory.
 * 2. This class wraps that directory and provides convenience methods for common
 *    operations: reading/writing the manifest, modifying strings, etc.
 * 3. After all resource patches finish, the patcher re-encodes the modified resources
 *    back into binary format and packs them into the output APK.
 *
 * ## Example inside a patch
 * ```kotlin
 * override fun execute(context: ResourceContext) {
 *     // Change the app name
 *     context.setStringResource("app_name", "My Custom App")
 *
 *     // Add a new permission to the manifest
 *     val manifest = context.readManifest()
 *     val modified = manifest.replace(
 *         "</manifest>",
 *         """    <uses-permission android:name="android.permission.INTERNET"/>
 *         |</manifest>""".trimMargin()
 *     )
 *     context.writeManifest(modified)
 * }
 * ```
 */
package dev.appforge.patcher.resource

import java.io.File

/**
 * Provides access to decoded APK resources and convenience methods for modifying them.
 *
 * This is the context object injected into every
 * [ResourcePatch][dev.appforge.patcher.patch.ResourcePatch] before its `execute`
 * method is called.
 *
 * @param resourceDir The root directory containing the decoded APK resources. This is
 *                    typically a temporary folder managed by the patcher. It has a
 *                    structure like:
 *                    ```
 *                    resourceDir/
 *                    ├── AndroidManifest.xml
 *                    ├── res/
 *                    │   ├── values/
 *                    │   │   ├── strings.xml
 *                    │   │   ├── colors.xml
 *                    │   │   └── …
 *                    │   ├── layout/
 *                    │   ├── drawable/
 *                    │   └── …
 *                    └── …
 *                    ```
 */
class ResourceContext(
    val resourceDir: File,
    /**
     * How [resourceDir] is laid out.
     *
     * - [Mode.RAW] — the APK exactly as extracted. AndroidManifest.xml is still
     *   compiled binary XML and `resources.arsc` is untouched. File-level edits
     *   (assets, drawables, raw files) work directly and need no toolchain, so
     *   this is the mode used on-device.
     * - [Mode.DECODED] — Apktool output, where manifest/values are human-readable
     *   XML and changes must be re-encoded before repackaging.
     */
    val mode: Mode = Mode.DECODED
) {

    /** Layout of [resourceDir]. */
    enum class Mode { RAW, DECODED }

    init {
        require(resourceDir.exists() && resourceDir.isDirectory) {
            "Resource directory does not exist or is not a directory: ${resourceDir.absolutePath}"
        }
    }

    // ── Well-known paths ──────────────────────────────────────────────────────

    /**
     * Path to the decoded `AndroidManifest.xml`.
     *
     * The manifest declares the app's package name, permissions, activities, services,
     * and other components. Patches frequently modify it to add permissions or change
     * component attributes.
     */
    val manifestFile: File = File(resourceDir, "AndroidManifest.xml")

    /**
     * Path to the `res/` directory, which contains all Android resources organised
     * into type-specific subdirectories (`values/`, `layout/`, `drawable/`, etc.).
     */
    val resDir: File = File(resourceDir, "res")

    /**
     * Path to `res/values/`, which contains XML files defining strings, colours,
     * dimensions, styles, and other value resources.
     */
    val valuesDir: File = File(resDir, "values")

    // ── Manifest operations ───────────────────────────────────────────────────

    /**
     * Reads the entire `AndroidManifest.xml` as a UTF-8 string.
     *
     * ### Example
     * ```kotlin
     * val manifest = context.readManifest()
     * println(manifest) // prints the full XML
     * ```
     *
     * @return The manifest XML content as a string.
     * @throws IllegalStateException if the manifest file does not exist.
     */
    fun readManifest(): String {
        check(manifestFile.exists()) {
            "AndroidManifest.xml not found at ${manifestFile.absolutePath}. " +
                "Was the APK decoded with resource decoding enabled?"
        }
        return manifestFile.readText(Charsets.UTF_8)
    }

    /**
     * Overwrites `AndroidManifest.xml` with [content].
     *
     * **Warning:** This replaces the entire file. If you only want to make a small
     * edit, read the manifest first with [readManifest], modify the string, and then
     * write it back. For structured XML editing, consider using
     * [XmlEditor] instead.
     *
     * ### Example
     * ```kotlin
     * val manifest = context.readManifest()
     * val patched = manifest.replace("android:debuggable=\"false\"", "android:debuggable=\"true\"")
     * context.writeManifest(patched)
     * ```
     *
     * @param content The new manifest XML content.
     */
    fun writeManifest(content: String) {
        manifestFile.writeText(content, Charsets.UTF_8)
    }

    // ── Generic XML operations ────────────────────────────────────────────────

    /**
     * Reads an XML file from the `res/` directory.
     *
     * The [relativePath] is resolved relative to [resDir], e.g., `"values/strings.xml"`
     * or `"layout/activity_main.xml"`.
     *
     * ### Example
     * ```kotlin
     * val stringsXml = context.readXml("values/strings.xml")
     * ```
     *
     * @param relativePath Path relative to `res/` (e.g., `"values/strings.xml"`).
     * @return The XML file content as a string.
     * @throws IllegalStateException if the file does not exist.
     */
    fun readXml(relativePath: String): String {
        val file = File(resDir, relativePath)
        check(file.exists()) {
            "XML file not found: ${file.absolutePath}"
        }
        return file.readText(Charsets.UTF_8)
    }

    /**
     * Writes content to an XML file in the `res/` directory.
     *
     * If the file (or its parent directories) doesn't exist, it is created.
     *
     * ### Example
     * ```kotlin
     * context.writeXml("values/strings.xml", modifiedStringsXml)
     * ```
     *
     * @param relativePath Path relative to `res/` (e.g., `"values/strings.xml"`).
     * @param content      The new XML content.
     */
    fun writeXml(relativePath: String, content: String) {
        val file = File(resDir, relativePath)
        // Ensure parent directories exist (e.g., when creating a brand-new resource folder)
        file.parentFile?.mkdirs()
        file.writeText(content, Charsets.UTF_8)
    }

    // ── String resource helpers ───────────────────────────────────────────────

    /**
     * Retrieves the value of a `<string>` resource by its `name` attribute from
     * `res/values/strings.xml`.
     *
     * This uses simple XML parsing to find the matching element. For complex scenarios
     * (multiple values directories, locale-specific overrides), use [XmlEditor] directly.
     *
     * ### Example
     * ```kotlin
     * val appName = context.getStringResource("app_name")
     * // Returns e.g., "MyApp" or null if not found
     * ```
     *
     * @param name The `name` attribute of the `<string>` element (e.g., `"app_name"`).
     * @return The string value, or `null` if no string with that name exists.
     */
    fun getStringResource(name: String): String? {
        val stringsFile = File(valuesDir, "strings.xml")
        if (!stringsFile.exists()) return null

        // Use XmlEditor for robust XML parsing rather than fragile regex
        val editor = XmlEditor(stringsFile)
        val element = editor.findElementByAttribute("string", "name", name)
        return element?.textContent
    }

    /**
     * Sets or adds a `<string>` resource in `res/values/strings.xml`.
     *
     * If a string with the given [name] already exists, its value is updated.
     * If it doesn't exist, a new `<string>` element is appended to the root
     * `<resources>` element.
     *
     * ### Example
     * ```kotlin
     * // Change the app name
     * context.setStringResource("app_name", "Patched App")
     *
     * // Add a new string
     * context.setStringResource("patch_version", "1.0.0")
     * ```
     *
     * @param name  The `name` attribute of the `<string>` element.
     * @param value The new string value.
     */
    fun setStringResource(name: String, value: String) {
        val stringsFile = File(valuesDir, "strings.xml")

        // If strings.xml doesn't exist yet, create a minimal one
        if (!stringsFile.exists()) {
            valuesDir.mkdirs()
            stringsFile.writeText(
                """<?xml version="1.0" encoding="utf-8"?>
                |<resources>
                |</resources>
                |""".trimMargin(),
                Charsets.UTF_8
            )
        }

        val editor = XmlEditor(stringsFile)

        // Try to find an existing <string name="..."> element
        val existing = editor.findElementByAttribute("string", "name", name)

        if (existing != null) {
            // Update the existing element's text content
            existing.textContent = value
        } else {
            // Add a new <string> element to the root <resources> element
            val root = editor.document.documentElement
            val newElement = editor.addElement(root, "string", mapOf("name" to name))
            newElement.textContent = value
        }

        // Write the changes back to the file
        editor.save()
    }

    // ── File operations ───────────────────────────────────────────────────────

    /**
     * Adds a new file to the decoded APK directory.
     *
     * The [relativePath] is resolved relative to [resourceDir] (the APK root, **not**
     * `res/`). This can be used to add raw assets, new resource files, or any other
     * file that should end up in the final APK.
     *
     * Parent directories are created automatically if they don't exist.
     *
     * ### Example
     * ```kotlin
     * // Add a custom asset
     * context.addFile("assets/config.json", configJsonBytes)
     *
     * // Add a new drawable
     * context.addFile("res/drawable/custom_icon.png", iconBytes)
     * ```
     *
     * @param relativePath Path relative to the APK root directory.
     * @param content      The raw bytes to write.
     */
    fun addFile(relativePath: String, content: ByteArray) {
        val file = File(resourceDir, relativePath)
        // Create parent directories if they don't exist (e.g., "assets/" might not
        // be present in all APKs).
        file.parentFile?.mkdirs()
        file.writeBytes(content)
    }

    // ── Raw file operations (work in both RAW and DECODED mode) ──────────────

    /**
     * Reads a file from the APK tree as raw bytes.
     *
     * @throws IllegalStateException if the file does not exist.
     */
    fun readFile(relativePath: String): ByteArray {
        val file = File(resourceDir, relativePath)
        check(file.exists()) { "File not found in APK: ${file.absolutePath}" }
        return file.readBytes()
    }

    /** @return `true` when [relativePath] exists in the APK tree. */
    fun hasFile(relativePath: String): Boolean = File(resourceDir, relativePath).isFile

    /**
     * Replaces an existing file in the APK tree.
     *
     * Unlike [addFile] this refuses to create a new file, which catches typo'd
     * paths early (e.g. a drawable that does not exist in this app version).
     *
     * @throws IllegalStateException if the file does not exist.
     */
    fun replaceFile(relativePath: String, content: ByteArray) {
        val file = File(resourceDir, relativePath)
        check(file.exists()) { "Cannot replace missing file: ${file.absolutePath}" }
        file.writeBytes(content)
    }

    /**
     * Deletes a file from the APK tree.
     *
     * @return `true` if the file existed and was deleted.
     */
    fun deleteFile(relativePath: String): Boolean = File(resourceDir, relativePath).delete()

    /**
     * Lists file names directly inside [relativeDir] (non-recursive).
     *
     * @param relativeDir Directory relative to the APK root, `""` for the root.
     */
    fun listFiles(relativeDir: String = ""): List<String> =
        File(resourceDir, relativeDir).listFiles()
            ?.filter { it.isFile }
            ?.map { it.name }
            ?: emptyList()
}
