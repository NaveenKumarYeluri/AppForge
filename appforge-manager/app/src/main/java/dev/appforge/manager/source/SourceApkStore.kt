package dev.appforge.manager.source

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

/**
 * Durable, per-app storage for APKs the user is patching.
 *
 * A source APK is kept in app-private `filesDir/sources/<package>.apk` until the
 * user removes it or a successful patch run discards it (depending on the
 * "keep source APK" preference). Keeping one file per package means switching
 * between supported apps no longer throws away the previous download.
 */
object SourceApkStore {

    private const val DIR_NAME = "sources"
    private const val LAST_FILE = "last.txt"

    /** Metadata read from an APK's manifest via [PackageManager]. */
    data class SourceApk(
        val file: File,
        val packageName: String,
        val label: String,
        val versionName: String?,
        val versionCode: Long
    )

    /** The stored APK for [packageName] (may not exist yet). */
    fun fileFor(context: Context, packageName: String): File =
        File(sourcesDir(context), "$packageName.apk")

    /** Imports the APK behind [uri], replacing any previous build of the same app. */
    @Throws(IOException::class)
    fun import(context: Context, uri: Uri): SourceApk {
        // "Use saved APK" points at a file we already own: read it in place.
        if (uri.authority == "${context.packageName}.fileprovider") {
            val name = File(uri.lastPathSegment ?: "").name
            val existing = File(sourcesDir(context), name)
            if (existing.isFile && existing.length() > 0) {
                return remember(context, inspect(context, existing))
            }
        }

        val temp = File(context.cacheDir, "source-import-${System.nanoTime()}.apk")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IOException("Unable to read the selected APK (permission denied?)")

            if (!temp.isFile || temp.length() == 0L) {
                throw IOException("The selected APK is empty or unreadable")
            }

            val inspected = inspect(context, temp)
            val target = fileFor(context, inspected.packageName)
            temp.copyTo(target, overwrite = true)
            return remember(context, inspected.copy(file = target))
        } finally {
            temp.delete()
        }
    }

    /** The most recently imported source, or `null` when none is stored. */
    fun last(context: Context): SourceApk? {
        val marker = lastMarker(context)
        if (!marker.isFile) return null
        val packageName = marker.readText().trim()
        if (packageName.isEmpty()) return null
        val file = fileFor(context, File(packageName).name)
        if (!file.isFile || file.length() == 0L) return null
        return runCatching { inspect(context, file) }.getOrNull()
    }

    /** Deletes the most recently used source APK. */
    fun remove(context: Context): Boolean {
        val source = last(context) ?: return false
        return remove(context, source)
    }

    /** Deletes [source], clearing the "last used" marker when it points at it. */
    fun remove(context: Context, source: SourceApk): Boolean {
        val marker = lastMarker(context)
        if (marker.isFile && marker.readText().trim() == source.packageName) {
            marker.delete()
        }
        return source.file.delete()
    }

    /** Whether a usable source APK is stored. */
    fun hasSource(context: Context): Boolean = last(context) != null

    /** Size of the most recent stored APK in bytes, or `0` when absent. */
    fun sizeBytes(context: Context): Long =
        last(context)?.file?.takeIf { it.isFile }?.length() ?: 0L

    /** A `content://` URI for [source], suitable for [android.content.ContentResolver]. */
    fun uri(context: Context, source: SourceApk): Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        source.file
    )

    /** Reads package metadata from an APK file. */
    @Throws(IOException::class)
    fun inspect(context: Context, file: File): SourceApk {
        val manager = context.packageManager
        @Suppress("DEPRECATION")
        val info = manager.getPackageArchiveInfo(file.absolutePath, 0)
        val app = info?.applicationInfo
            ?: throw IOException("This file is not a readable APK")

        // PackageManager needs these paths to resolve the label from resources.
        app.sourceDir = file.absolutePath
        app.publicSourceDir = file.absolutePath

        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

        return SourceApk(
            file = file,
            packageName = info.packageName,
            label = runCatching { manager.getApplicationLabel(app).toString() }
                .getOrDefault(info.packageName),
            versionName = info.versionName,
            versionCode = versionCode
        )
    }

    private fun remember(context: Context, source: SourceApk): SourceApk {
        lastMarker(context).writeText(source.packageName)
        return source
    }

    private fun lastMarker(context: Context): File = File(sourcesDir(context), LAST_FILE)

    private fun sourcesDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }
}
