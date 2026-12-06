package dev.appforge.patcher.resource.arsc

import org.junit.jupiter.api.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Unit tests for the fixed-size package-name field in `resources.arsc`. */
class ResourceTableTest {

    private val little: ByteOrder = ByteOrder.LITTLE_ENDIAN

    @Test
    fun `renames a package chunk`() {
        val file = resourceTable("com.example.app")

        assertTrue(ResourceTable.renamePackage(file, "com.example.app", "com.example.app.forge"))

        assertEquals("com.example.app.forge", readPackageName(file))
    }

    @Test
    fun `leaves other package names untouched`() {
        val file = resourceTable("com.example.app")

        assertFalse(ResourceTable.renamePackage(file, "com.other.app", "com.other.app.forge"))

        assertEquals("com.example.app", readPackageName(file))
    }

    // ── Fixture construction ──────────────────────────────────────────────

    private fun resourceTable(packageName: String): File {
        val file = File.createTempFile("resources", ".arsc")
        file.writeBytes(buildResourceTable(packageName))
        file.deleteOnExit()
        return file
    }

    private fun buildResourceTable(packageName: String): ByteArray {
        val tableHeaderSize = 12
        val packageHeaderSize = 288
        val packageSize = 288
        val total = tableHeaderSize + packageSize

        val buf = ByteBuffer.allocate(total).order(little)
        buf.putShort(0, 0x0002.toShort())        // RES_TABLE_TYPE
        buf.putShort(2, tableHeaderSize.toShort())
        buf.putInt(4, total)
        buf.putInt(8, 1)                         // package count

        val packagePos = tableHeaderSize
        buf.putShort(packagePos, 0x0200.toShort()) // RES_TABLE_PACKAGE_TYPE
        buf.putShort(packagePos + 2, packageHeaderSize.toShort())
        buf.putInt(packagePos + 4, packageSize)
        buf.putInt(packagePos + 8, 0x7F)         // package id
        writePackageName(buf, packagePos + 12, packageName)
        buf.putInt(packagePos + 268, packageHeaderSize) // typeStrings
        buf.putInt(packagePos + 272, 0)          // lastPublicType
        buf.putInt(packagePos + 276, 0)          // keyStrings
        buf.putInt(packagePos + 280, 0)          // lastPublicKey
        buf.putInt(packagePos + 284, 0)          // typeIdOffset
        return buf.array()
    }

    private fun writePackageName(buf: ByteBuffer, offset: Int, name: String) {
        for (index in 0 until 128) {
            val value = if (index < name.length) name[index].code else 0
            buf.putShort(offset + index * 2, value.toShort())
        }
    }

    private fun readPackageName(file: File): String {
        val buf = ByteBuffer.wrap(file.readBytes()).order(little)
        val offset = 12 + 12
        val builder = StringBuilder()
        for (index in 0 until 128) {
            val value = buf.getShort(offset + index * 2).toInt() and 0xFFFF
            if (value == 0) break
            builder.append(value.toChar())
        }
        return builder.toString()
    }
}
