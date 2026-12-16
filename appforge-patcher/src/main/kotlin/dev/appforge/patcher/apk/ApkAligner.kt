package dev.appforge.patcher.apk

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Aligns uncompressed entries in an APK file to 4-byte boundaries (or 16 KiB
 * for native libraries).
 *
 * Android 11+ rejects APKs targeting API 30+ when `resources.arsc` is not
 * STORED and aligned on a 4-byte boundary. Native libraries need 16 KiB
 * alignment on Android 15+ devices with 16 KiB page kernels.
 *
 * ZIP does not allow arbitrary gaps between entries, so alignment is achieved
 * by adding a valid padding record (ID 0xD935) to the local header's extra
 * field before each aligned entry.
 */
class ApkAligner {

    /**
     * Aligns an APK so that stored entries fall on alignment boundaries.
     *
     * @param inputApk The unaligned APK file.
     * @param outputApk The aligned output APK file.
     * @param alignment The alignment boundary in bytes (standard is 4).
     */
    fun align(inputApk: File, outputApk: File, alignment: Int = 4) {
        if (!inputApk.exists()) {
            throw IllegalArgumentException("Input APK does not exist: ${inputApk.absolutePath}")
        }
        require(alignment >= 4) { "Alignment must be at least 4 bytes" }

        outputApk.parentFile?.mkdirs()
        if (inputApk.absoluteFile == outputApk.absoluteFile) {
            throw IllegalArgumentException("Input and output must be different files")
        }

        ZipFile(inputApk).use { zip ->
            val counting = CountingOutputStream(
                BufferedOutputStream(FileOutputStream(outputApk))
            )
            ZipOutputStream(counting).use { zos ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue

                    val newEntry = ZipEntry(entry.name)
                    newEntry.time = entry.time
                    newEntry.comment = entry.comment
                    val originalExtra = entry.extra

                    if (entry.method == ZipEntry.STORED) {
                        newEntry.method = ZipEntry.STORED
                        newEntry.size = entry.size
                        newEntry.compressedSize = entry.size
                        newEntry.crc = entry.crc

                        val entryAlignment = if (entry.name.endsWith(".so")) {
                            maxOf(alignment, 16 * 1024)
                        } else {
                            alignment
                        }
                        val baseExtraSize = originalExtra?.size ?: 0
                        val nameLength = entry.name.toByteArray(Charsets.UTF_8).size
                        val headerLength = 30 + nameLength + baseExtraSize
                        val needed = ((entryAlignment - ((counting.count + headerLength) % entryAlignment)) %
                            entryAlignment).toInt()
                        val padTotal = when {
                            needed == 0 -> 0
                            needed >= 4 -> needed
                            else -> needed + entryAlignment
                        }
                        val padding = if (padTotal > 0) paddingExtra(padTotal) else ByteArray(0)
                        newEntry.extra = if (originalExtra != null && originalExtra.isNotEmpty()) {
                            originalExtra + padding
                        } else {
                            padding
                        }
                    } else {
                        newEntry.method = ZipEntry.DEFLATED
                        if (originalExtra != null && originalExtra.isNotEmpty()) {
                            newEntry.extra = originalExtra
                        }
                    }

                    zos.putNextEntry(newEntry)
                    zip.getInputStream(entry).use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
    }

    /**
     * Builds a valid ZIP extra-field record that adds exactly [totalBytes]
     * bytes to the local header. The 4-byte header is followed by zero bytes.
     */
    private fun paddingExtra(totalBytes: Int): ByteArray {
        val dataSize = totalBytes - 4
        val bytes = ByteArray(totalBytes)
        bytes[0] = 0x35
        bytes[1] = 0xD9.toByte() // 0xD935 = Android zip alignment extra field
        bytes[2] = (dataSize and 0xFF).toByte()
        bytes[3] = ((dataSize ushr 8) and 0xFF).toByte()
        return bytes
    }

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var count: Long = 0
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }
}
