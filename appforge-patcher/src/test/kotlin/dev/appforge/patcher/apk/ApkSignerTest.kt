package dev.appforge.patcher.apk

import org.junit.jupiter.api.Test
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Guards the keystore generation path.
 *
 * A property initialisation-order bug previously left the key alias `null`
 * during generation, which only crashed at runtime. Generating and saving a
 * keystore here catches that on the JVM before it reaches a device.
 */
class ApkSignerTest {

    @Test
    fun `aligner aligns resources and native libraries`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "appforge-align-test-${System.nanoTime()}")
        dir.mkdirs()
        val unsigned = File(dir, "unsigned.apk")
        val aligned = File(dir, "aligned.apk")
        try {
            val resources = ByteArray(101) { it.toByte() }
            val library = ByteArray(333) { (it * 7).toByte() }
            ZipOutputStream(FileOutputStream(unsigned)).use { zip ->
                val manifest = ZipEntry("AndroidManifest.xml")
                manifest.method = ZipEntry.DEFLATED
                zip.putNextEntry(manifest)
                zip.write("manifest".toByteArray())
                zip.closeEntry()

                for ((name, bytes) in listOf(
                    "resources.arsc" to resources,
                    "lib/arm64-v8a/libtest.so" to library
                )) {
                    val entry = ZipEntry(name)
                    entry.method = ZipEntry.STORED
                    entry.size = bytes.size.toLong()
                    entry.compressedSize = bytes.size.toLong()
                    entry.crc = CRC32().apply { update(bytes) }.value
                    zip.putNextEntry(entry)
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }

            ApkAligner().align(unsigned, aligned)

            ZipFile(aligned).use { zip ->
                assertTrue(zip.getEntry("resources.arsc") != null)
                assertTrue(zip.getEntry("lib/arm64-v8a/libtest.so") != null)
            }
            val offsets = storedEntryOffsets(aligned)
            assertEquals(0, offsets.getValue("resources.arsc") % 4)
            assertEquals(0, offsets.getValue("lib/arm64-v8a/libtest.so") % (16 * 1024))
        } finally {
            dir.deleteRecursively()
        }
    }

    /** Returns the data offset of each STORED entry by parsing the central directory. */
    private fun storedEntryOffsets(apk: File): Map<String, Int> {
        val bytes = apk.readBytes()
        var eocd = bytes.size - 22
        while (eocd >= 0 && readInt(bytes, eocd) != 0x06054b50) eocd--
        require(eocd >= 0) { "EOCD not found" }
        val centralCount = readU16(bytes, eocd + 10)
        val centralOffset = readInt(bytes, eocd + 16)
        var pos = centralOffset
        val result = mutableMapOf<String, Int>()
        repeat(centralCount) {
            require(readInt(bytes, pos) == 0x02014b50) { "Bad central header" }
            val method = readU16(bytes, pos + 10)
            val nameLen = readU16(bytes, pos + 28)
            val extraLen = readU16(bytes, pos + 30)
            val commentLen = readU16(bytes, pos + 32)
            val localOffset = readInt(bytes, pos + 42)
            val name = String(bytes, pos + 46, nameLen, Charsets.UTF_8)
            if (method == ZipEntry.STORED) {
                val localNameLen = readU16(bytes, localOffset + 26)
                val localExtraLen = readU16(bytes, localOffset + 28)
                result[name] = localOffset + 30 + localNameLen + localExtraLen
            }
            pos += 46 + nameLen + extraLen + commentLen
        }
        return result
    }

    private fun readU16(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)

    private fun readInt(bytes: ByteArray, offset: Int): Int =
        (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)

    @Test
    fun `generates and persists a debug keystore`() {
        val signer = ApkSigner()

        val file = File.createTempFile("appforge-keystore", ".p12")
        try {
            signer.saveKeystore(file)

            assertTrue(file.length() > 0, "keystore should not be empty")
        } finally {
            file.delete()
        }
    }

    @Test
    fun `reloads a saved keystore`() {
        val source = File.createTempFile("appforge-keystore", ".p12")
        try {
            ApkSigner().saveKeystore(source)

            // Constructing from the saved keystore exercises loadKeystore + alias.
            ApkSigner(keystorePath = source)
        } finally {
            source.delete()
        }
    }
}
