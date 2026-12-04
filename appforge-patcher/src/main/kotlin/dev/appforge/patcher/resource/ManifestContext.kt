package dev.appforge.patcher.resource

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
