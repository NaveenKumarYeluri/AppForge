package dev.appforge.patcher.resource.arsc

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal read-only access to `resources.arsc`.
 *
 * Only what branding needs is implemented: resolving a resource id to the file
 * paths it points at (for example a mipmap PNG or an adaptive-icon XML) and
 * finding an id by type/entry name. Values are read from every configuration
 * (mdpi … anydpi), so callers can replace each density variant.
 */
object ArscReader {

    private const val RES_TABLE_TYPE = 0x0002
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val RES_TABLE_TYPE_TYPE = 0x0201
    private const val FLAG_SPARSE = 0x01
    private const val FLAG_OFFSET16 = 0x02
    private const val TYPE_STRING = 0x03

    /** File paths referenced by [resId] across all configurations. */
    fun filePaths(table: File, resId: Int): List<String> {
        if (!table.isFile) return emptyList()
        val parser = Parser(table.readBytes())
        return parser.filePaths(resId)
    }

    /** Resource id for `type/name` (e.g. `mipmap/ic_launcher`), or `null`. */
    fun findId(table: File, typeName: String, entryName: String): Int? {
        if (!table.isFile) return null
        return Parser(table.readBytes()).findId(typeName, entryName)
    }

    private class Parser(private val bytes: ByteArray) {

        private val buf: ByteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        private val globalStrings: List<String> = run {
            if (bytes.size < 12 || u16(0) != RES_TABLE_TYPE) return@run emptyList()
            val headerSize = u16(2)
            if (headerSize + 12 > bytes.size) return@run emptyList()
            parseStringPool(headerSize) ?: emptyList()
        }

        private data class PackageInfo(
            val start: Int,
            val size: Int,
            val headerSize: Int,
            val id: Int,
            val typeStrings: List<String>,
            val keyStrings: List<String>,
            val typeIdOffset: Int
        )

        private data class TypeInfo(
            val pos: Int,
            val size: Int,
            val headerSize: Int,
            val id: Int,
            val flags: Int,
            val entryCount: Int,
            val entriesStart: Int,
            val pkg: PackageInfo
        )

        fun findId(typeName: String, entryName: String): Int? {
            for (pkg in packages()) {
                for (type in types(pkg)) {
                    val name = pkg.typeStrings.getOrNull(type.id - 1) ?: continue
                    if (name != typeName) continue
                    forEachEntry(type) { index, keyIndex, _, _ ->
                        if (pkg.keyStrings.getOrNull(keyIndex) == entryName) {
                            return (pkg.id shl 24) or
                                ((type.id + pkg.typeIdOffset) shl 16) or
                                index
                        }
                    }
                }
            }
            return null
        }

        fun filePaths(resId: Int): List<String> {
            val pkgId = (resId ushr 24) and 0xFF
            val typeId = (resId ushr 16) and 0xFF
            val entryIndex = resId and 0xFFFF
            val result = linkedSetOf<String>()

            for (pkg in packages()) {
                if (pkg.id != pkgId) continue
                for (type in types(pkg)) {
                    if (type.id + pkg.typeIdOffset != typeId) continue
                    forEachEntry(type) { index, _, dataType, data ->
                        if (index == entryIndex &&
                            dataType == TYPE_STRING &&
                            data in globalStrings.indices
                        ) {
                            result += globalStrings[data]
                        }
                    }
                }
            }
            return result.toList()
        }

        private fun packages(): List<PackageInfo> {
            val headerSize = u16(2)
            val total = minOf(getInt(4), bytes.size)
            val result = mutableListOf<PackageInfo>()
            var pos = headerSize
            while (pos + 8 <= total) {
                val type = u16(pos)
                val size = getInt(pos + 4)
                if (size < 8 || pos + size > total) break
                if (type == RES_TABLE_PACKAGE_TYPE) {
                    packageAt(pos, size)?.let { result += it }
                }
                pos += size
            }
            return result
        }

        private fun packageAt(start: Int, size: Int): PackageInfo? {
            if (start + 284 > bytes.size) return null
            val headerSize = u16(start + 2)
            val pkgId = getInt(start + 8)
            val typeStringsOffset = getInt(start + 268)
            val keyStringsOffset = getInt(start + 276)
            val typeIdOffset = if (headerSize >= 288) getInt(start + 284) else 0
            val typeStrings = parseStringPool(start + typeStringsOffset) ?: emptyList()
            val keyStrings = parseStringPool(start + keyStringsOffset) ?: emptyList()
            return PackageInfo(start, size, headerSize, pkgId, typeStrings, keyStrings, typeIdOffset)
        }

        private fun types(pkg: PackageInfo): List<TypeInfo> {
            val end = minOf(pkg.start + pkg.size, bytes.size)
            val result = mutableListOf<TypeInfo>()
            var pos = pkg.start + pkg.headerSize
            while (pos + 8 <= end) {
                val type = u16(pos)
                val size = getInt(pos + 4)
                if (size < 8 || pos + size > end) break
                if (type == RES_TABLE_TYPE_TYPE && pos + 20 <= bytes.size) {
                    result += TypeInfo(
                        pos = pos,
                        size = size,
                        headerSize = u16(pos + 2),
                        id = getUByte(pos + 8),
                        flags = getUByte(pos + 9),
                        entryCount = getInt(pos + 12),
                        entriesStart = getInt(pos + 16),
                        pkg = pkg
                    )
                }
                pos += size
            }
            return result
        }

        private inline fun forEachEntry(
            type: TypeInfo,
            action: (index: Int, keyIndex: Int, dataType: Int, data: Int) -> Unit
        ) {
            val offsetsPos = type.pos + type.headerSize
            val entriesBase = type.pos + type.entriesStart
            for (i in 0 until type.entryCount) {
                var index = i
                var offset = -1
                when {
                    type.flags and FLAG_SPARSE != 0 -> {
                        val at = offsetsPos + i * 4
                        if (at + 4 > bytes.size) return
                        index = u16(at)
                        offset = u16(at + 2) * 4
                    }
                    type.flags and FLAG_OFFSET16 != 0 -> {
                        val at = offsetsPos + i * 2
                        if (at + 2 > bytes.size) return
                        val value = u16(at)
                        if (value != 0xFFFF) offset = value * 4
                    }
                    else -> {
                        val at = offsetsPos + i * 4
                        if (at + 4 > bytes.size) return
                        val value = getInt(at)
                        if (value != -1) offset = value
                    }
                }
                if (offset < 0) continue
                val entry = entriesBase + offset
                if (entry + 8 > bytes.size) continue
                val entrySize = u16(entry)
                val keyIndex = getInt(entry + 4)
                val valuePos = entry + entrySize
                if (valuePos + 8 > bytes.size) continue
                val dataType = getUByte(valuePos + 3)
                val data = getInt(valuePos + 4)
                action(index, keyIndex, dataType, data)
            }
        }

        private fun parseStringPool(chunkPos: Int): List<String>? {
            if (chunkPos < 0 || chunkPos + 28 > bytes.size) return null
            if (u16(chunkPos) != RES_STRING_POOL_TYPE) return null
            val headerSize = u16(chunkPos + 2)
            val size = getInt(chunkPos + 4)
            if (size < headerSize || chunkPos + size > bytes.size) return null

            val stringCount = getInt(chunkPos + 8)
            val flags = getInt(chunkPos + 16)
            val stringsStart = getInt(chunkPos + 20)
            val utf8 = flags and 0x100 != 0
            val offsetsPos = chunkPos + headerSize
            val dataPos = chunkPos + stringsStart
            if (stringCount < 0 || offsetsPos + stringCount * 4 > chunkPos + size) return null

            return (0 until stringCount).map { index ->
                val offset = getInt(offsetsPos + index * 4)
                val at = dataPos + offset
                if (at < 0 || at >= chunkPos + size) "" else readString(at, utf8)
            }
        }

        private fun readString(position: Int, utf8: Boolean): String {
            if (utf8) {
                var pos = position
                pos += if (bytes[pos].toInt() and 0x80 != 0) 2 else 1
                val length = bytes[pos].toInt() and 0xFF
                pos += if (length and 0x80 != 0) 2 else 1
                val count = if (length and 0x80 != 0) {
                    ((length and 0x7F) shl 8) or (bytes[position + 1].toInt() and 0xFF)
                } else {
                    length
                }
                return String(bytes, pos, count, Charsets.UTF_8)
            }
            var pos = position
            var count = u16(pos)
            pos += 2
            if (count and 0x8000 != 0) {
                count = ((count and 0x7FFF) shl 16) or u16(pos)
                pos += 2
            }
            return String(bytes, pos, count * 2, Charsets.UTF_16LE)
        }

        private fun u16(pos: Int): Int =
            if (pos + 2 <= bytes.size) buf.getShort(pos).toInt() and 0xFFFF else 0

        private fun getUByte(pos: Int): Int =
            if (pos < bytes.size) bytes[pos].toInt() and 0xFF else 0

        private fun getInt(pos: Int): Int =
            if (pos + 4 <= bytes.size) buf.getInt(pos) else 0
    }
}