package dev.appforge.manager.source

import android.util.Log
import com.reandroid.apk.APKLogger
import com.reandroid.apk.ApkBundle
import com.reandroid.app.AndroidManifest
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * Merges a split-APK bundle (`.apkm` / `.xapk`) into a single installable APK.
 *
 * APKMirror distributes YouTube as a bundle: a `base.apk` plus configuration
 * splits (ABI, density, language). The patcher needs one APK, so — exactly like
 * ReVanced Manager's downloader — we use ARSCLib to merge the modules and then
 * strip the split-related manifest flags that would otherwise make Android
 * reject a non-split install:
 *
 * - `isSplitRequired` and `extractNativeLibs`
 * - `requiredSplitTypes` / `splitTypes`
 * - Play `com.android.stamp.*` / `com.android.vending.*` metadata
 */
object ApkMerger {

    private val logger = object : APKLogger {
        override fun logMessage(msg: String) {
            Log.i("ApkMerger", msg)
        }

        override fun logError(msg: String, tr: Throwable?) {
            Log.e("ApkMerger", msg, tr)
        }

        override fun logVerbose(msg: String) {
            Log.v("ApkMerger", msg)
        }
    }

    /**
     * Thrown when a bundle cannot be merged; carries a user-facing message.
     */
    class MergeException(message: String, cause: Throwable? = null) : IOException(message, cause)

    /**
     * Merges [bundleFile] into [outputApk].
     *
     * @throws MergeException if the bundle is malformed or ARSCLib fails.
     */
    fun merge(bundleFile: File, outputApk: File) {
        val workDir = File(bundleFile.parentFile, "merge-${System.nanoTime()}")
        try {
            extract(bundleFile, workDir)

            val bundle = ApkBundle().apply {
                setAPKLogger(logger)
                loadApkDirectory(workDir)
            }

            val merged = bundle.mergeModules()

            merged.androidManifest.apply {
                arrayOf(
                    AndroidManifest.ID_isSplitRequired,
                    AndroidManifest.ID_extractNativeLibs
                ).forEach { attributeId ->
                    applicationElement.removeAttributesWithId(attributeId)
                    manifestElement.removeAttributesWithId(attributeId)
                }

                arrayOf(
                    AndroidManifest.NAME_requiredSplitTypes,
                    AndroidManifest.NAME_splitTypes
                ).forEach { attributeName ->
                    manifestElement.removeAttributeIf { attribute -> attribute.name == attributeName }
                }

                // Drop Play Store signing/vending metadata; it is invalid after re-signing.
                val ignoredMetadata = Regex("^com\\.android\\.(stamp|vending)\\.")
                applicationElement.removeElementsIf { element ->
                    if (element.name != AndroidManifest.TAG_meta_data) return@removeElementsIf false
                    val nameAttribute = element
                        .getAttributes { it.nameId == AndroidManifest.ID_name }
                        .asSequence()
                        .singleOrNull()
                        ?: return@removeElementsIf false
                    ignoredMetadata.containsMatchIn(nameAttribute.valueString)
                }

                refresh()
            }

            outputApk.parentFile?.mkdirs()
            outputApk.outputStream().use { merged.writeApk(it) }

            merged.close()
            bundle.close()
        } catch (e: MergeException) {
            throw e
        } catch (e: Exception) {
            throw MergeException(
                "Could not merge the split bundle: ${e.message ?: e.javaClass.simpleName}", e
            )
        } finally {
            workDir.deleteRecursively()
        }
    }

    /** @return `true` when [file] is a ZIP containing split APKs. */
    fun isSplitBundle(file: File): Boolean = try {
        ZipFile(file).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            val apkEntries = names.count { it.endsWith(".apk", ignoreCase = true) }
            apkEntries > 1 || names.any { it.equals("base.apk", ignoreCase = true) }
        }
    } catch (_: Exception) {
        false
    }

    private fun extract(zipFile: File, targetDir: File) {
        targetDir.mkdirs()
        val canonicalRoot = targetDir.canonicalPath

        ZipFile(zipFile).use { zip ->
            for (entry in zip.entries()) {
                if (entry.isDirectory) continue

                val outFile = File(targetDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                    throw MergeException("Bundle contains an unsafe path: ${entry.name}")
                }
                outFile.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
    }
}
