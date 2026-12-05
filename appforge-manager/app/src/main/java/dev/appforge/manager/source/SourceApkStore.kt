package dev.appforge.manager.source

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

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
