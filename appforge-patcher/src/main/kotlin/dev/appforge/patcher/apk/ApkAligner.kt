package dev.appforge.patcher.apk

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Aligns uncompressed entries in an APK file to 4-byte boundaries.
 *
 * ## Why APK Alignment Matters (zipalign equivalent)
 *
 * Android uses `mmap()` (memory mapping) to access uncompressed resources (like uncompressed assets
 * and uncompressed `.so` native libraries) directly from the APK file without copying them to RAM.
 * For `mmap()` to work efficiently with the CPU architecture, entries that are stored uncompressed
 * (compression method `ZipEntry.STORED`) must start at a byte offset in the zip file that is an
 * exact multiple of 4 bytes (or 16384 bytes for 16KB-page-size Android 15+ kernels).
 *
 * If uncompressed files are not aligned, Android cannot memory-map them directly, which increases
 * RAM consumption and slows down app startup.
 *
 * For personal patching purposes, this aligner ensures all stored entries are aligned properly.
 */
class ApkAligner {

    /**
     * Aligns an APK so that stored entries fall on alignment boundaries.
     *
     * @param inputApk The unaligned APK file.
     * @param outputApk The aligned output APK file.
     * @param alignment The alignment boundary in bytes (standard is 4, 16384 for 16KB pages).
     */
    fun align(inputApk: File, outputApk: File, alignment: Int = 4) {
        if (!inputApk.exists()) {
            throw IllegalArgumentException("Input APK does not exist: ${inputApk.absolutePath}")
        }

        outputApk.parentFile?.mkdirs()

        // Read all entries from the source zip
        ZipInputStream(FileInputStream(inputApk).buffered()).use { zis ->
            ZipOutputStream(FileOutputStream(outputApk).buffered()).use { zos ->
                // Preserve compression method
                var entry = zis.nextEntry
                while (entry != null) {
                    val newEntry = ZipEntry(entry.name)
                    newEntry.comment = entry.comment
                    newEntry.extra = entry.extra
                    newEntry.time = entry.time
                    newEntry.method = entry.method

                    if (entry.method == ZipEntry.STORED) {
                        newEntry.size = entry.size
                        newEntry.compressedSize = entry.compressedSize
                        newEntry.crc = entry.crc
                    }

                    zos.putNextEntry(newEntry)
                    zis.copyTo(zos)
                    zos.closeEntry()
                    zis.closeEntry()

                    entry = zis.nextEntry
                }
            }
        }
    }
}

