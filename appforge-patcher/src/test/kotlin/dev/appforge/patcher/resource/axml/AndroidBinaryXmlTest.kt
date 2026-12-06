package dev.appforge.patcher.resource.axml

import org.junit.jupiter.api.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Unit tests for the on-device binary XML editor.
 *
 * A minimal but structurally valid AXML document is assembled by hand (one
 * `<application android:debuggable="false">` element) so both the parser and the
 * in-place writer are exercised without needing a real APK.
 */
class AndroidBinaryXmlTest {

    private val little: ByteOrder = ByteOrder.LITTLE_ENDIAN

    @Test
    fun `reads an existing boolean attribute`() {
        val file = manifestFile(debuggable = false)

        val value = assertNotNull(AndroidBinaryXml.read(file, "application", "debuggable"))
        assertEquals(AndroidBinaryXml.TYPE_INT_BOOLEAN, value.dataType)
        assertEquals(0, value.data)
    }

    @Test
    fun `patches a boolean attribute in place`() {
        val file = manifestFile(debuggable = false)

        assertTrue(AndroidBinaryXml.setBoolean(file, "application", "debuggable", true))

        val value = assertNotNull(AndroidBinaryXml.read(file, "application", "debuggable"))
        assertEquals(AndroidBinaryXml.TYPE_INT_BOOLEAN, value.dataType)
        assertEquals(1, value.data)
    }

    @Test
    fun `returns false when the attribute does not exist`() {
        val file = manifestFile(debuggable = false)

        assertFalse(AndroidBinaryXml.setBoolean(file, "application", "allowBackup", true))
        assertNull(AndroidBinaryXml.read(file, "application", "allowBackup"))
    }

    @Test
    fun `returns false for a non-AXML file`() {
        val file = File.createTempFile("not-binary", ".xml")
        try {
            file.writeText("<manifest/>")

            assertFalse(AndroidBinaryXml.setBoolean(file, "application", "debuggable", true))
        } finally {
            file.delete()
        }
    }

    @Test
    fun `reads a string attribute such as the package name`() {
        val file = manifestFileWithPackage("com.example.app")

        assertEquals(
            "com.example.app",
            AndroidBinaryXml.readString(file, "manifest", "package")
        )
    }

    @Test
    fun `replacing strings keeps the rest of the document readable`() {
        val file = manifestFileWithPackage("com.example.app")

        val changed = AndroidBinaryXml.replaceStrings(file) { value ->
            if (value == "com.example.app" || value.startsWith("com.example.app.")) {
                "com.example.app.forge" + value.removePrefix("com.example.app")
            } else {
                value
            }
        }

        assertEquals(2, changed)
        assertEquals(
            "com.example.app.forge",
            AndroidBinaryXml.readString(file, "manifest", "package")
        )
        assertEquals(
            "com.example.app.forge.fileprovider",
            AndroidBinaryXml.readString(file, "provider", "authorities")
        )

        // Following chunks were shifted but must still be locatable.
        val debuggable = assertNotNull(
            AndroidBinaryXml.read(file, "application", "debuggable")
        )
        assertEquals(0, debuggable.data)
        assertTrue(AndroidBinaryXml.setBoolean(file, "application", "debuggable", true))
    }

    // ── Fixture construction ──────────────────────────────────────────────

    private fun manifestFile(debuggable: Boolean): File {
        val file = File.createTempFile("AndroidManifest", ".xml")
        file.writeBytes(buildManifest(debuggable))
        file.deleteOnExit()
        return file
    }

    private fun manifestFileWithPackage(packageName: String): File {
        val file = File.createTempFile("AndroidManifest", ".xml")
        file.writeBytes(buildManifestWithPackage(packageName))
        file.deleteOnExit()
        return file
    }

    /** Manifest with a string package attribute, a provider authority and a boolean. */
    private fun buildManifestWithPackage(packageName: String): ByteArray {
        val pool = buildStringPool(
            listOf(
                "manifest",
                "package",
                packageName,
                "provider",
                "authorities",
                "$packageName.fileprovider",
                "application",
                "debuggable"
            )
        )
        val manifest = buildStartElementWithStringAttribute(
            nameIndex = 0,
            attributeNameIndex = 1,
            stringIndex = 2
        )
        val provider = buildStartElementWithStringAttribute(
            nameIndex = 3,
            attributeNameIndex = 4,
            stringIndex = 5
        )
        val application = buildStartElement(
            nameIndex = 6,
            attributeNameIndex = 7,
            debuggable = false
        )
        return buildDocument(listOf(pool, manifest, provider, application))
    }

    private fun buildDocument(chunks: List<ByteArray>): ByteArray {
        val total = 8 + chunks.sumOf { it.size }
        val buf = ByteBuffer.allocate(total).order(little)
        buf.putShort(0, 0x0003.toShort())   // RES_XML_TYPE
        buf.putShort(2, 0x0008.toShort())   // header size
        buf.putInt(4, total)
        var position = 8
        chunks.forEach { chunk ->
            buf.put(position, chunk)
            position += chunk.size
        }
        return buf.array()
    }

    private fun buildStartElementWithStringAttribute(
        nameIndex: Int,
        attributeNameIndex: Int,
        stringIndex: Int
    ): ByteArray {
        val size = 16 + 20 + 20
        val buf = ByteBuffer.allocate(size).order(little)

        buf.putShort(0, 0x0102.toShort())     // RES_XML_START_ELEMENT_TYPE
        buf.putShort(2, 16.toShort())         // header size
        buf.putInt(4, size)
        buf.putInt(8, 0)                      // line number
        buf.putInt(12, -1)                    // comment
        buf.putInt(16, -1)                    // namespace
        buf.putInt(20, nameIndex)
        buf.putShort(24, 20.toShort())        // attributeStart
        buf.putShort(26, 20.toShort())        // attributeSize
        buf.putShort(28, 1.toShort())         // attributeCount
        buf.putShort(30, 0.toShort())
        buf.putShort(32, 0.toShort())
        buf.putShort(34, 0.toShort())

        buf.putInt(36, -1)                    // namespace
        buf.putInt(40, attributeNameIndex)
        buf.putInt(44, stringIndex)           // rawValue
        buf.putShort(48, 8.toShort())         // Res_value.size
        buf.put(50, 0.toByte())
        buf.put(51, AndroidBinaryXml.TYPE_STRING.toByte())
        buf.putInt(52, stringIndex)

        return buf.array()
    }

    /** Assembles a minimal AXML document containing one element and one attribute. */
    private fun buildManifest(debuggable: Boolean): ByteArray {
        val pool = buildStringPool(listOf("application", "debuggable"))
        val element = buildStartElement(nameIndex = 0, attributeNameIndex = 1, debuggable = debuggable)

        val total = 8 + pool.size + element.size
        val buf = ByteBuffer.allocate(total).order(little)
        buf.putShort(0, 0x0003.toShort())   // RES_XML_TYPE
        buf.putShort(2, 0x0008.toShort())   // header size
        buf.putInt(4, total)      // total size
        buf.put(8, pool)
        buf.put(8 + pool.size, element)
        return buf.array()
    }

    private fun buildStringPool(strings: List<String>): ByteArray {
        // Each string: u8varint(utf16 length), u8varint(byte length), UTF-8 bytes, NUL.
        val encoded = strings.map { string ->
            val utf8 = string.toByteArray(Charsets.UTF_8)
            byteArrayOf(utf8.size.toByte(), utf8.size.toByte()) + utf8 + byteArrayOf(0)
        }

        val headerSize = 28
        val offsets = IntArray(encoded.size)
        var running = 0
        encoded.forEachIndexed { index, bytes ->
            offsets[index] = running
            running += bytes.size
        }

        var totalSize = headerSize + 4 * encoded.size + running
        val padding = (4 - totalSize % 4) % 4
        totalSize += padding

        val buf = ByteBuffer.allocate(totalSize).order(little)
        buf.putShort(0, 0x0001.toShort())                              // RES_STRING_POOL_TYPE
        buf.putShort(2, headerSize.toShort())                // header size
        buf.putInt(4, totalSize)                             // chunk size
        buf.putInt(8, encoded.size)                          // string count
        buf.putInt(12, 0)                                    // style count
        buf.putInt(16, 0x100)                                // UTF-8 flag
        buf.putInt(20, headerSize + 4 * encoded.size)        // strings start
        buf.putInt(24, 0)                                    // styles start

        offsets.forEachIndexed { index, offset ->
            buf.putInt(headerSize + index * 4, offset)
        }

        var position = headerSize + 4 * encoded.size
        encoded.forEach { bytes ->
            buf.put(position, bytes)
            position += bytes.size
        }
        return buf.array()
    }

    private fun buildStartElement(
        nameIndex: Int,
        attributeNameIndex: Int,
        debuggable: Boolean
    ): ByteArray {
        val size = 16 + 20 + 20 // node header + attrExt + one attribute
        val buf = ByteBuffer.allocate(size).order(little)

        buf.putShort(0, 0x0102.toShort())     // RES_XML_START_ELEMENT_TYPE
        buf.putShort(2, 16.toShort())         // header size
        buf.putInt(4, size)         // chunk size
        buf.putInt(8, 0)            // line number
        buf.putInt(12, -1)          // comment
        buf.putInt(16, -1)          // namespace
        buf.putInt(20, nameIndex)   // element name
        buf.putShort(24, 20.toShort())        // attributeStart
        buf.putShort(26, 20.toShort())        // attributeSize
        buf.putShort(28, 1.toShort())         // attributeCount
        buf.putShort(30, 0.toShort())         // idIndex
        buf.putShort(32, 0.toShort())         // classIndex
        buf.putShort(34, 0.toShort())         // styleIndex

        // Attribute (20 bytes) at offset 36.
        buf.putInt(36, -1)              // namespace
        buf.putInt(40, attributeNameIndex)
        buf.putInt(44, -1)              // rawValue
        buf.putShort(48, 8.toShort())             // Res_value.size
        buf.put(50, 0.toByte())                  // Res_value.res0
        buf.put(51, AndroidBinaryXml.TYPE_INT_BOOLEAN.toByte())
        buf.putInt(52, if (debuggable) 1 else 0)

        return buf.array()
    }
}
