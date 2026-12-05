package dev.appforge.manager.source

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * Turns a download URL into a single, patch-ready APK [Uri].
 *
 * Handles three shapes:
 * - a plain `.apk` (used as-is),
 * - a split bundle (`.apkm` / `.xapk`) merged by [ApkMerger],
 * - a ZIP containing exactly one nested APK (extracted).
 */
object ApkSourceRepository {

    /** User-facing failure while preparing a source APK. */
    class SourceException(message: String, cause: Throwable? = null) : IOException(message, cause)

    /**
     * Downloads [url] and prepares it for patching.
     *
     * @param onProgress Receives 0–100, or `null` when the size is unknown.
     * @throws SourceException with a message suitable for display.
     */
    suspend fun fetch(
        context: Context,
        url: String,
        userAgent: String? = null,
        cookies: String? = null,
        onProgress: (Int?) -> Unit = {}
    ): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "apk-sources").apply { mkdirs() }
        // Transient download area only; the usable APK is persisted by SourceApkStore.
        dir.listFiles()?.forEach { it.delete() }

        val downloaded = File(dir, "download.bin")
        try {
            HttpDownloader.download(url, downloaded, userAgent, cookies, onProgress)
        } catch (e: IOException) {
            throw SourceException(e.message ?: "Download failed", e)
        }

        val prepared = File(dir, "prepared.apk")
        prepare(downloaded, prepared)
        downloaded.delete()

        // The patch run copies this into SourceApkStore when it starts, so failed
        // runs can be retried without downloading again.
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            prepared
        )
    }

    private fun prepare(downloaded: File, output: File) {
        val entries = zipEntries(downloaded)
        if (entries.isEmpty()) {
            throw SourceException("The downloaded file is not a valid APK archive.")
        }

        val apkEntries = entries.filter { it.endsWith(".apk", ignoreCase = true) }
        val hasManifest = entries.any { it.equals("AndroidManifest.xml", ignoreCase = true) }

        when {
            // Split bundle: base.apk + configuration splits.
            apkEntries.size > 1 || apkEntries.any { it.equals("base.apk", ignoreCase = true) } -> {
                ApkMerger.merge(downloaded, output)
            }
            // Plain APK.
            hasManifest -> {
                downloaded.copyTo(output, overwrite = true)
            }
            // A ZIP wrapping a single APK.
            apkEntries.size == 1 -> {
                extractEntry(downloaded, apkEntries.first(), output)
            }
            else -> throw SourceException(
                "This download does not contain an APK. Choose an APK or a split bundle (.apkm/.xapk)."
            )
        }

        if (zipEntries(output).none { it.equals("AndroidManifest.xml", ignoreCase = true) }) {
            throw SourceException("The prepared file is not a valid Android APK.")
        }
    }

    private fun zipEntries(file: File): List<String> = try {
        ZipFile(file).use { zip -> zip.entries().asSequence().map { it.name }.toList() }
    } catch (_: Exception) {
        emptyList()
    }

    private fun extractEntry(zipFile: File, entryName: String, output: File) {
        ZipFile(zipFile).use { zip ->
            val entry = zip.getEntry(entryName)
                ?: throw SourceException("APK entry is missing from the archive: $entryName")
            zip.getInputStream(entry).use { input ->
                output.outputStream().use { out -> input.copyTo(out) }
            }
        }
    }
}
