package dev.appforge.manager.source

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

/**
 * Durable storage for the APK the user is patching.
 *
 * Downloads used to live in the cache directory, which meant a failed patch threw
 * the file away (and the OS could clear it anyway). YouTube builds are 60–200 MB,
 * so re-downloading on every retry is painful. This store keeps the prepared APK
 * in app-private `filesDir` until:
 *
 * - the user removes it from the dashboard, or
 * - a patch run succeeds and the "keep" preference is disabled.
 */
object SourceApkStore {

    private const val DIR_NAME = "sources"
    private const val FILE_NAME = "source.apk"

    /** The persisted source APK (may not exist yet). */
    fun file(context: Context): File = File(sourcesDir(context), FILE_NAME)

    /** Whether a usable source APK is stored. */
    fun hasSource(context: Context): Boolean = file(context).let { it.isFile && it.length() > 0 }

    /** Copies [source] into persistent storage, replacing any previous build. */
    fun save(context: Context, source: File): File {
        val target = file(context)
        source.copyTo(target, overwrite = true)
        return target
    }

    /**
     * Persists the APK behind [uri] (storage pick, download, or the saved build).
     *
     * Called at the start of every patch run so a failure can be retried without
     * asking the user to pick or download the file again.
     *
     * @throws IOException if the URI cannot be read.
     */
    fun saveFromUri(context: Context, uri: Uri): File {
        val target = file(context)

        // "Use saved APK" hands us a URI for this very file; don't copy it onto itself.
        if (uri.authority == "${context.packageName}.fileprovider" &&
            uri.lastPathSegment == FILE_NAME &&
            target.isFile && target.length() > 0
        ) {
            return target
        }

        val temp = File(context.cacheDir, "source-import.apk")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IOException("Unable to read the selected APK (permission denied?)")

            if (!temp.isFile || temp.length() == 0L) {
                throw IOException("The selected APK is empty or unreadable")
            }

            temp.copyTo(target, overwrite = true)
            return target
        } finally {
            temp.delete()
        }
    }

    /** Deletes the stored APK. @return `true` if a file was removed. */
    fun remove(context: Context): Boolean = file(context).delete()

    /** Size of the stored APK in bytes, or `0` when absent. */
    fun sizeBytes(context: Context): Long =
        file(context).takeIf { it.isFile }?.length() ?: 0L

    /** A `content://` URI for the stored APK, suitable for [android.content.ContentResolver]. */
    fun uri(context: Context): Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file(context)
    )

    private fun sourcesDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }
}
