package dev.appforge.patcher.resource.axml

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal editor for **Android binary XML** (AXML), such as a compiled
 * `AndroidManifest.xml`.
 *
 * ## Why this exists
 * On a phone we cannot re-encode resources with `aapt2`, but we *can* safely edit
 * attribute values in place. The chunk structure and string pool stay untouched;
 * only the 8-byte `Res_value` of a matching attribute is rewritten. That is enough
 * for manifest-level patches (toggling `android:debuggable`,
 * `android:allowBackup`, `android:usesCleartextTraffic`, integer versions, …)
 * without any desktop toolchain.
 *
 * ## Scope
 * - **Supported:** changing an existing attribute's typed value.
 * - **Not supported:** adding/removing elements or attributes (that would require
 *   rebuilding the string pool and resource map).
 *
 * ## Matching
 * Attributes are matched by their **local name** as stored in the string pool
 * (`debuggable`, not `android:debuggable`) and elements by their name
 * (`application`). Namespace is ignored.
 */
object AndroidBinaryXml {

    const val TYPE_STRING = 0x03
    const val TYPE_INT_DEC = 0x10
    const val TYPE_INT_HEX = 0x11
    const val TYPE_INT_BOOLEAN = 0x12

    private const val RES_XML_TYPE = 0x0003
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val NO_ENTRY = -1 // 0xFFFFFFFF

    /** A typed attribute value (see `Res_value`). */
    data class AttributeValue(val dataType: Int, val data: Int)

    /** Sets a boolean attribute, e.g. `setBoolean(file, "application", "debuggable", true)`. */
    fun setBoolean(file: File, element: String, attribute: String, value: Boolean): Boolean =
        patch(file, element, attribute, TYPE_INT_BOOLEAN, if (value) 1 else 0)

    /** Sets a decimal integer attribute (e.g. `versionCode`). */
    fun setInt(file: File, element: String, attribute: String, value: Int): Boolean =
        patch(file, element, attribute, TYPE_INT_DEC, value)

    /** Reads the current typed value of an attribute, or `null` when absent. */
    fun read(file: File, element: String, attribute: String): AttributeValue? {
        val bytes = file.readBytes()
        val position = findAttribute(bytes, element, attribute) ?: return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return AttributeValue(
            dataType = buf.get(position + 15).toInt() and 0xFF,
            data = buf.getInt(position + 16)
        )
    }

    /**
     * Rewrites an attribute's typed value in place.
     *
     * @return `true` if at least one matching attribute was updated.
     */
    fun patch(file: File, element: String, attribute: String, dataType: Int, data: Int): Boolean {
        var bytes = file.readBytes()
        val position = findAttribute(bytes, element, attribute) ?: return false

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(position + 8, NO_ENTRY)              // rawValue: no raw string
        buf.putShort(position + 12, 8.toShort())         // Res_value.size
        buf.put(position + 14, 0.toByte())               // Res_value.res0
        buf.put(position + 15, dataType.toByte())        // Res_value.dataType
        buf.putInt(position + 16, data)                  // Res_value.data

        file.writeBytes(bytes)
        return true
    }

    // ── Parsing ───────────────────────────────────────────────────────────

    /**
     * Locates the first attribute chunk matching [element]/[attribute] and returns
     * its byte offset, or `null`.
     */
    private fun findAttribute(bytes: ByteArray, element: String, attribute: String): Int? {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.capacity() < 8) return null
        if (u16(buf, 0) != RES_XML_TYPE) return null

        val headerSize = u16(buf, 2)
        val totalSize = minOf(buf.getInt(4), buf.capacity())

        // First pass: the string pool.
        var strings: List<String>? = null
        var pos = headerSize
        while (pos + 8 <= totalSize) {
            val type = u16(buf, pos)
            val size = buf.getInt(pos + 4)
            if (size < 8 || pos + size > totalSize) break
            if (type == RES_STRING_POOL_TYPE) {
                strings = parseStringPool(buf, pos)
            }
            pos += size
        }
        val pool = strings ?: return null

        // Second pass: start-element chunks.
        pos = headerSize
        while (pos + 8 <= totalSize) {
            val type = u16(buf, pos)
            val size = buf.getInt(pos + 4)
            if (size < 8 || pos + size > totalSize) break

            if (type == RES_XML_START_ELEMENT_TYPE) {
                val elementHeaderSize = u16(buf, pos + 2)
                val nameIndex = buf.getInt(pos + 20)
                if (pool.getOrNull(nameIndex) == element) {
                    val attributeStart = u16(buf, pos + 24)
                    val attributeSize = u16(buf, pos + 26)
                    val attributeCount = u16(buf, pos + 28)
                    val attributesPos = pos + elementHeaderSize + attributeStart

                    for (i in 0 until attributeCount) {
                        val attrPos = attributesPos + i * attributeSize
                        if (attrPos + 20 > totalSize) break
                        val attrNameIndex = buf.getInt(attrPos + 4)
                        if (pool.getOrNull(attrNameIndex) == attribute) {
                            return attrPos
                        }
                    }
                }
            }
            pos += size
        }
        return null
    }

    private fun parseStringPool(buf: ByteBuffer, chunkPos: Int): List<String> {
        val headerSize = u16(buf, chunkPos + 2)
        val stringCount = buf.getInt(chunkPos + 8)
        val flags = buf.getInt(chunkPos + 16)
        val stringsStart = buf.getInt(chunkPos + 20)
        val isUtf8 = (flags and 0x100) != 0

        val result = ArrayList<String>(stringCount)
        for (i in 0 until stringCount) {
            val offset = buf.getInt(chunkPos + headerSize + i * 4)
            val stringPos = chunkPos + stringsStart + offset
            result += if (isUtf8) readUtf8(buf, stringPos) else readUtf16(buf, stringPos)
        }
        return result
    }

    private fun readUtf8(buf: ByteBuffer, pos: Int): String {
        // UTF-8 strings are: u8varint(utf16Length), u8varint(byteLength), bytes, 0x00
        val (_, afterUtf16Length) = readVarint8(buf, pos)
        val (byteLength, dataPos) = readVarint8(buf, afterUtf16Length)
        val bytes = ByteArray(byteLength) { buf.get(dataPos + it) }
        return String(bytes, Charsets.UTF_8)
    }

    private fun readVarint8(buf: ByteBuffer, pos: Int): Pair<Int, Int> {
        var value = 0
        var shift = 0
        var p = pos
        while (true) {
            val b = buf.get(p).toInt() and 0xFF
            p++
            value = value or ((b and 0x7F) shl shift)
            if (b and 0x80 == 0) break
            shift += 7
            if (shift > 28) break
        }
        return value to p
    }

    private fun readUtf16(buf: ByteBuffer, pos: Int): String {
        var length = u16(buf, pos)
        var p = pos + 2
        if (length and 0x8000 != 0) {
            val high = length and 0x7FFF
            val low = u16(buf, p)
            p += 2
            length = (high shl 16) or low
        }
        val chars = CharArray(length) { u16(buf, p + it * 2).toChar() }
        return String(chars)
    }

    private fun u16(buf: ByteBuffer, pos: Int): Int = buf.getShort(pos).toInt() and 0xFFFF
}
