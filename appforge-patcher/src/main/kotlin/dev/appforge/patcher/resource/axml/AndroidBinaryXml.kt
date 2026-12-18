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

        writeStringPool(file, bytes, buf, pool, strings)
        return changed
    }

    /**
     * Appends [values] to the string pool and returns their indices.
     *
     * Existing indices are preserved, so references in XML chunks remain valid.
     */
    fun addStrings(file: File, values: List<String>): List<Int> {
        if (values.isEmpty()) return emptyList()

        val bytes = file.readBytes()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.capacity() < 8 || u16(buf, 0) != RES_XML_TYPE) return emptyList()
        val pool = findStringPool(bytes) ?: return emptyList()

        val strings = pool.strings + values
        writeStringPool(file, bytes, buf, pool, strings)
        return (pool.strings.size until strings.size).toList()
    }

    /**
     * Adds `<meta-data android:name="…" android:value="…">` elements to the
     * `<application>` element.
     *
     * Existing chunks are used as templates, so the new elements are structurally
     * identical to ones produced by `aapt2`. This is required for microG host
     * declarations, which cannot be expressed by editing existing attributes.
     *
     * @return `true` if the elements were inserted.
     */
    fun addMetaData(file: File, entries: List<Pair<String, String>>): Boolean {
        if (entries.isEmpty()) return false

        val added = addStrings(file, entries.flatMap { listOf(it.first, it.second) })
        if (added.isEmpty()) return false
        val indices = added.chunked(2).map { it[0] to it[1] }

        var bytes = file.readBytes()
        var buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (u16(buf, 0) != RES_XML_TYPE) return false
        val headerSize = u16(buf, 2)
        val totalSize = minOf(buf.getInt(4), bytes.size)
        val pool = findStringPool(bytes) ?: return false

        val metaDataName = pool.strings.indexOf("meta-data")
        val applicationName = pool.strings.indexOf("application")
        val nameAttribute = pool.strings.indexOf("name")
        val valueAttribute = pool.strings.indexOf("value")
        if (metaDataName < 0 || applicationName < 0 || nameAttribute < 0 || valueAttribute < 0) {
            return false
        }

        var templateStart = -1
        var templateEnd = -1
        var templateSize = 0
        var nameAttributeOffset = -1
        var valueAttributeOffset = -1

        var insertionPoint = -1
        var depth = 0
        var insideApplication = false

        var pos = headerSize
        while (pos + 8 <= totalSize) {
            val type = u16(buf, pos)
            val size = buf.getInt(pos + 4)
            if (size < 8 || pos + size > totalSize) break

            if (type == RES_XML_START_ELEMENT_TYPE) {
                val elementHeaderSize = u16(buf, pos + 2)
                val elementNameIndex = buf.getInt(pos + 20)
                val elementName = pool.strings.getOrNull(elementNameIndex)

                if (templateStart < 0 && elementName == "meta-data") {
                    val attributeStart = u16(buf, pos + 24)
                    val attributeSize = u16(buf, pos + 26)
                    val attributeCount = u16(buf, pos + 28)
                    val attributesPos = pos + elementHeaderSize + attributeStart
                    var namePos = -1
                    var valuePos = -1
                    for (i in 0 until attributeCount) {
                        val attrPos = attributesPos + i * attributeSize
                        if (attrPos + 20 > totalSize) break
                        when (pool.strings.getOrNull(buf.getInt(attrPos + 4))) {
                            "name" -> namePos = attrPos
                            "value" -> valuePos = attrPos
                        }
                    }
                    if (namePos >= 0 && valuePos >= 0 &&
                        (buf.get(namePos + 15).toInt() and 0xFF) == TYPE_STRING &&
                        (buf.get(valuePos + 15).toInt() and 0xFF) == TYPE_STRING
                    ) {
                        var end = pos + size
                        while (end + 8 <= totalSize) {
                            val endType = u16(buf, end)
                            if (endType == 0x0103) {
                                templateStart = pos
                                templateSize = size
                                templateEnd = end
                                nameAttributeOffset = namePos - pos
                                valueAttributeOffset = valuePos - pos
                                break
                            }
                            val endSize = buf.getInt(end + 4)
                            if (endSize < 8) break
                            end += endSize
                        }
                    }
                }

                if (!insideApplication && elementName == "application") {
                    insideApplication = true
                    depth = 1
                } else if (insideApplication) {
                    depth++
                }
            } else if (type == 0x0103 && insideApplication) {
                depth--
                if (depth == 0) {
                    insertionPoint = pos
                    break
                }
            }
            pos += size
        }

        if (templateStart < 0 || templateEnd < 0 || insertionPoint < 0) return false

        val templateEndSize = buf.getInt(templateEnd + 4)
        val template = bytes.copyOfRange(templateStart, templateEnd + templateEndSize)
        val endOffset = templateEnd - templateStart
        val output = ByteArrayOutputStream()

        entries.forEachIndexed { index, _ ->
            val clone = template.copyOf()
            val cloneBuf = ByteBuffer.wrap(clone).order(ByteOrder.LITTLE_ENDIAN)
            val (nameIndex, valueIndex) = indices[index]

            cloneBuf.putInt(nameAttributeOffset + 8, nameIndex)
            cloneBuf.putShort(nameAttributeOffset + 12, 8.toShort())
            cloneBuf.put(nameAttributeOffset + 14, 0)
            cloneBuf.put(nameAttributeOffset + 15, TYPE_STRING.toByte())
            cloneBuf.putInt(nameAttributeOffset + 16, nameIndex)

            cloneBuf.putInt(valueAttributeOffset + 8, valueIndex)
            cloneBuf.putShort(valueAttributeOffset + 12, 8.toShort())
            cloneBuf.put(valueAttributeOffset + 14, 0)
            cloneBuf.put(valueAttributeOffset + 15, TYPE_STRING.toByte())
            cloneBuf.putInt(valueAttributeOffset + 16, valueIndex)

            output.write(clone, 0, endOffset + templateEndSize)
        }

        val inserted = output.toByteArray()
        val result = ByteArray(totalSize + inserted.size)
        System.arraycopy(bytes, 0, result, 0, insertionPoint)
        System.arraycopy(inserted, 0, result, insertionPoint, inserted.size)
        System.arraycopy(
            bytes,
            insertionPoint,
            result,
            insertionPoint + inserted.size,
            totalSize - insertionPoint
        )
        ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).putInt(4, result.size)
        file.writeBytes(result)
        return true
    }

    /**
     * Adds a leaf `<activity android:name="...">` element to `<application>`.
     *
     * The new element is cloned from an existing simple activity chunk, preserving
     * the compiled XML structure and resource-id attribute map. This lets a patch
     * register a helper Activity (e.g. a settings page) without aapt2.
     *
     * @return `true` if the activity was inserted.
     */
    fun addActivity(file: File, className: String, label: String? = null): Boolean {
        val nameIndex = addStrings(file, listOf(className)).firstOrNull() ?: return false
        val labelIndex = label?.let { addStrings(file, listOf(it)).firstOrNull() }
        val bytes = file.readBytes()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.capacity() < 8 || u16(buf, 0) != RES_XML_TYPE) return false
        val headerSize = u16(buf, 2)
        val totalSize = minOf(buf.getInt(4), bytes.size)
        val pool = findStringPool(bytes)?.strings ?: return false

        val activityName = pool.indexOf("activity")
        val applicationName = pool.indexOf("application")
        if (activityName < 0 || applicationName < 0) return false

        var insertionPoint = -1
        var insideApplication = false
        var depth = 0
        var bestStart = -1
        var bestEnd = -1
        var bestEndSize = 0
        var bestAttributeCount = Int.MAX_VALUE
        var bestNameOffset = -1
        var bestLabelOffset = -1
        var bestExportedOffset = -1
        val blockedAttributes = setOf(
            "process", "permission", "taskAffinity", "sharedUserId", "multiprocess"
        )

        var pos = headerSize
        while (pos + 8 <= totalSize) {
            val type = u16(buf, pos)
            val size = buf.getInt(pos + 4)
            if (size < 8 || pos + size > totalSize) break

            if (type == RES_XML_START_ELEMENT_TYPE) {
                val elementHeaderSize = u16(buf, pos + 2)
                val elementName = pool.getOrNull(buf.getInt(pos + 20))
                if (!insideApplication && elementName == "application") {
                    insideApplication = true
                    depth = 1
                } else if (insideApplication) {
                    depth++
                    if (elementName == "activity" && pos + size + 8 <= totalSize &&
                        u16(buf, pos + size) == 0x0103
                    ) {
                        val attributeStart = u16(buf, pos + 24)
                        val attributeSize = u16(buf, pos + 26)
                        val attributeCount = u16(buf, pos + 28)
                        val attributesPos = pos + elementHeaderSize + attributeStart
                        var nameOffset = -1
                        var labelOffset = -1
                        var exportedOffset = -1
                        var blocked = false
                        var valid = true
                        for (i in 0 until attributeCount) {
                            val attrPos = attributesPos + i * attributeSize
                            if (attrPos + 20 > totalSize) {
                                valid = false
                                break
                            }
                            val attrName = pool.getOrNull(buf.getInt(attrPos + 4))
                            if (attrName in blockedAttributes) blocked = true
                            val dataType = buf.get(attrPos + 15).toInt() and 0xFF
                            when (attrName) {
                                "name" -> {
                                    if (dataType != TYPE_STRING) valid = false
                                    nameOffset = attrPos - pos
                                }
                                "label" -> labelOffset = attrPos - pos
                                "exported" -> exportedOffset = attrPos - pos
                            }
                        }
                        if (valid && !blocked && nameOffset >= 0 &&
                            attributeCount < bestAttributeCount
                        ) {
                            val endPos = pos + size
                            val endSize = buf.getInt(endPos + 4)
                            bestStart = pos
                            bestEnd = endPos
                            bestEndSize = endSize
                            bestAttributeCount = attributeCount
                            bestNameOffset = nameOffset
                            bestLabelOffset = labelOffset
                            bestExportedOffset = exportedOffset
                        }
                    }
                }
            } else if (type == 0x0103 && insideApplication) {
                depth--
                if (depth == 0) {
                    insertionPoint = pos
                    break
                }
            }
            pos += size
        }

        if (bestStart < 0 || bestEnd < 0 || insertionPoint < 0) return false

        val template = bytes.copyOfRange(bestStart, bestEnd + bestEndSize)
        val cloneBuf = ByteBuffer.wrap(template).order(ByteOrder.LITTLE_ENDIAN)
        cloneBuf.putInt(bestNameOffset + 8, nameIndex)
        cloneBuf.putShort(bestNameOffset + 12, 8.toShort())
        cloneBuf.put(bestNameOffset + 14, 0)
        cloneBuf.put(bestNameOffset + 15, TYPE_STRING.toByte())
        cloneBuf.putInt(bestNameOffset + 16, nameIndex)

        if (labelIndex != null && bestLabelOffset >= 0) {
            cloneBuf.putInt(bestLabelOffset + 8, labelIndex)
            cloneBuf.putShort(bestLabelOffset + 12, 8.toShort())
            cloneBuf.put(bestLabelOffset + 14, 0)
            cloneBuf.put(bestLabelOffset + 15, TYPE_STRING.toByte())
            cloneBuf.putInt(bestLabelOffset + 16, labelIndex)
        }
        if (bestExportedOffset >= 0) {
            cloneBuf.putInt(bestExportedOffset + 8, NO_ENTRY)
            cloneBuf.putShort(bestExportedOffset + 12, 8.toShort())
            cloneBuf.put(bestExportedOffset + 14, 0)
            cloneBuf.put(bestExportedOffset + 15, TYPE_INT_BOOLEAN.toByte())
            cloneBuf.putInt(bestExportedOffset + 16, 1)
        }

        val result = ByteArray(totalSize + template.size)
        System.arraycopy(bytes, 0, result, 0, insertionPoint)
        System.arraycopy(template, 0, result, insertionPoint, template.size)
        System.arraycopy(
            bytes,
            insertionPoint,
            result,
            insertionPoint + template.size,
            totalSize - insertionPoint
        )
        ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).putInt(4, result.size)
        file.writeBytes(result)
        return true
    }

    /** Rebuilds the string-pool chunk with [strings] and shifts following chunks. */
    private fun writeStringPool(
        file: File,
        bytes: ByteArray,
        buf: ByteBuffer,
        pool: StringPool,
        strings: List<String>
    ) {
        val totalSize = minOf(buf.getInt(4), bytes.size)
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
        val stringsStart = pool.headerSize + 4 * strings.size + 4 * pool.styleCount
        val styleDataSize =
            if (pool.styleCount > 0) pool.chunkSize - pool.stylesStart else 0
        val stylesStart =
            if (pool.styleCount > 0) stringsStart + paddedDataSize else 0
        val newChunkSize = stringsStart + paddedDataSize + styleDataSize

        val chunk = ByteBuffer.allocate(newChunkSize).order(ByteOrder.LITTLE_ENDIAN)
        chunk.putShort(0, RES_STRING_POOL_TYPE.toShort())
        chunk.putShort(2, pool.headerSize.toShort())
        chunk.putInt(4, newChunkSize)
        chunk.putInt(8, strings.size)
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
                pool.headerSize + 4 * strings.size + index * 4,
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
    }

    /**
     * Rewrites an attribute's typed value in place.
     *
     * @return `true` if at least one matching attribute was updated.
     */
    fun patch(file: File, element: String, attribute: String, dataType: Int, data: Int): Boolean {        var bytes = file.readBytes()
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

    /**
     * Sets a string attribute, appending [value] to the pool when needed.
     *
     * @return `true` if the attribute was found and updated.
     */
    fun setString(file: File, element: String, attribute: String, value: String): Boolean {
        val index = addStrings(file, listOf(value)).firstOrNull() ?: return false
        val bytes = file.readBytes()
        val position = findAttribute(bytes, element, attribute) ?: return false
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        buf.putInt(position + 8, index)
        buf.putShort(position + 12, 8.toShort())
        buf.put(position + 14, 0.toByte())
        buf.put(position + 15, TYPE_STRING.toByte())
        buf.putInt(position + 16, index)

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
