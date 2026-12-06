package dev.appforge.patcher.resource.axml

import java.io.ByteArrayOutputStream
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
     * Reads a string attribute, such as the `<manifest package="…">` value.
     *
     * @return The string value, or `null` when the attribute is absent or not a
     *         string (e.g. an integer or boolean attribute with the same name).
     */
    fun readString(file: File, element: String, attribute: String): String? {
        val bytes = file.readBytes()
        val position = findAttribute(bytes, element, attribute) ?: return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if ((buf.get(position + 15).toInt() and 0xFF) != TYPE_STRING) return null
        val index = buf.getInt(position + 16)
        return findStringPool(bytes)?.strings?.getOrNull(index)
    }

    /**
     * Rewrites every string in the pool for which [transform] returns a different
     * value.
     *
     * The string pool is rebuilt (UTF-8 or UTF-16, preserving the original
     * encoding) and every following chunk is shifted, so the document stays valid.
     * This is what makes package renaming possible without `aapt2`.
     *
     * @return The number of strings that changed.
     */
    fun replaceStrings(file: File, transform: (String) -> String): Int {
        val bytes = file.readBytes()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.capacity() < 8 || u16(buf, 0) != RES_XML_TYPE) return 0

        val headerSize = u16(buf, 2)
        val totalSize = minOf(buf.getInt(4), bytes.size)
        val pool = findStringPool(bytes) ?: return 0

        val strings = pool.strings.map(transform)
        val changed = strings.indices.count { strings[it] != pool.strings[it] }
        if (changed == 0) return 0

        val utf8 = (pool.flags and 0x100) != 0
        val encoded = strings.map { if (utf8) encodeUtf8(it) else encodeUtf16(it) }

        val offsets = IntArray(encoded.size)
        val data = ByteArrayOutputStream()
        encoded.forEachIndexed { index, bytesForString ->
            offsets[index] = data.size()
            data.write(bytesForString)
        }
        val stringData = data.toByteArray()
        val paddedDataSize = align4(stringData.size)

        // Layout: header | string offsets | style offsets | string data | style data
        val stringsStart = pool.headerSize + 4 * pool.stringCount + 4 * pool.styleCount
        val styleDataSize =
            if (pool.styleCount > 0) pool.chunkSize - pool.stylesStart else 0
        val stylesStart =
            if (pool.styleCount > 0) stringsStart + paddedDataSize else 0
        val newChunkSize = stringsStart + paddedDataSize + styleDataSize

        val chunk = ByteBuffer.allocate(newChunkSize).order(ByteOrder.LITTLE_ENDIAN)
        chunk.putShort(0, RES_STRING_POOL_TYPE.toShort())
        chunk.putShort(2, pool.headerSize.toShort())
        chunk.putInt(4, newChunkSize)
        chunk.putInt(8, pool.stringCount)
        chunk.putInt(12, pool.styleCount)
        // Clear the SORTED flag only: the new values may no longer be sorted.
        // (`and 0xFE` would also drop the UTF-8 flag at bit 8.)
        chunk.putInt(16, pool.flags and 0x1.inv())
        chunk.putInt(20, stringsStart)
        chunk.putInt(24, stylesStart)

        offsets.forEachIndexed { index, offset ->
            chunk.putInt(pool.headerSize + index * 4, offset)
        }

        // Style offsets are relative to stylesStart, so they can be copied as-is.
        val styleOffsetsStart = pool.chunkPos + pool.headerSize + 4 * pool.stringCount
        for (index in 0 until pool.styleCount) {
            chunk.putInt(
                pool.headerSize + 4 * pool.stringCount + index * 4,
                buf.getInt(styleOffsetsStart + index * 4)
            )
        }

        chunk.position(stringsStart)
        chunk.put(stringData)
        if (styleDataSize > 0) {
            chunk.position(stylesStart)
            chunk.put(bytes, pool.chunkPos + pool.stylesStart, styleDataSize)
        }

        val prefix = bytes.copyOfRange(0, pool.chunkPos)
        val suffix = bytes.copyOfRange(pool.chunkPos + pool.chunkSize, totalSize)
        val output = ByteArray(prefix.size + newChunkSize + suffix.size)
        System.arraycopy(prefix, 0, output, 0, prefix.size)
        System.arraycopy(chunk.array(), 0, output, prefix.size, newChunkSize)
        System.arraycopy(suffix, 0, output, prefix.size + newChunkSize, suffix.size)
        ByteBuffer.wrap(output).order(ByteOrder.LITTLE_ENDIAN).putInt(4, output.size)

        file.writeBytes(output)
        return changed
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
        val pool = findStringPool(bytes)?.strings ?: return null

        // Scan start-element chunks.
        var pos = headerSize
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

    /** Parsed string-pool chunk, including its position in the file. */
    private data class StringPool(
        val chunkPos: Int,
        val chunkSize: Int,
        val headerSize: Int,
        val stringCount: Int,
        val styleCount: Int,
        val flags: Int,
        val stringsStart: Int,
        val stylesStart: Int,
        val strings: List<String>
    )

    /** Locates the `RES_STRING_POOL_TYPE` chunk that every AXML document starts with. */
    private fun findStringPool(bytes: ByteArray): StringPool? {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.capacity() < 8 || u16(buf, 0) != RES_XML_TYPE) return null

        val headerSize = u16(buf, 2)
        val totalSize = minOf(buf.getInt(4), buf.capacity())
        var pos = headerSize
        while (pos + 8 <= totalSize) {
            val type = u16(buf, pos)
            val size = buf.getInt(pos + 4)
            if (size < 8 || pos + size > totalSize) break
            if (type == RES_STRING_POOL_TYPE) {
                return StringPool(
                    chunkPos = pos,
                    chunkSize = size,
                    headerSize = u16(buf, pos + 2),
                    stringCount = buf.getInt(pos + 8),
                    styleCount = buf.getInt(pos + 12),
                    flags = buf.getInt(pos + 16),
                    stringsStart = buf.getInt(pos + 20),
                    stylesStart = buf.getInt(pos + 24),
                    strings = parseStringPool(buf, pos)
                )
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

    private fun encodeUtf8(value: String): ByteArray {
        val encoded = value.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        writeVarint8(out, value.length)
        writeVarint8(out, encoded.size)
        out.write(encoded)
        out.write(0)
        return out.toByteArray()
    }

    private fun writeVarint8(out: ByteArrayOutputStream, value: Int) {
        require(value in 0..0x7FFF) {
            "AXML UTF-8 string length $value is too large (max 32767)"
        }
        var remaining = value
        while (remaining > 0x7F) {
            out.write((remaining and 0x7F) or 0x80)
            remaining = remaining ushr 7
        }
        out.write(remaining)
    }

    private fun encodeUtf16(value: String): ByteArray {
        val out = ByteArrayOutputStream()
        val length = value.length
        if (length > 0x7FFF) {
            val high = (length ushr 16) or 0x8000
            out.write(high and 0xFF)
            out.write((high ushr 8) and 0xFF)
            out.write(length and 0xFF)
            out.write((length ushr 8) and 0xFF)
        } else {
            out.write(length and 0xFF)
            out.write((length ushr 8) and 0xFF)
        }
        value.forEach { char ->
            out.write(char.code and 0xFF)
            out.write((char.code ushr 8) and 0xFF)
        }
        out.write(0)
        out.write(0)
        return out.toByteArray()
    }

    private fun align4(value: Int): Int = (value + 3) / 4 * 4

    private fun u16(buf: ByteBuffer, pos: Int): Int = buf.getShort(pos).toInt() and 0xFFFF
}
