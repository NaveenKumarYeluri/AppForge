package dev.appforge.patches.youtube.theme

import dev.appforge.patcher.patch.PatchException
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Adds theme-specific `color` resource configurations to a compiled
 * `resources.arsc` without aapt2.
 *
 * Android resource selection matches the most specific configuration. Each
 * theme chunk uses a reserved MCC (901..999) so the runtime helper can switch
 * themes by updating `Configuration.mnc` on the app's resources. The color
 * entries themselves are copied from the APK's default color table, keeping
 * every resource key/offset layout identical; only the values we theme change.
 */
internal object ThemeArscWriter {

    private const val RES_TABLE_TYPE = 0x0002
    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val RES_TABLE_TYPE_TYPE = 0x0201
    private const val FLAG_COMPLEX = 0x0001
    private const val TYPE_REFERENCE = 0x01
    private const val TYPE_INT_COLOR_ARGB8 = 0x1c
    private const val CONFIG_SIZE = 64

    fun inject(file: File, chunks: List<ThemeArscChunk>): Int {
        if (chunks.isEmpty()) return 0
        val original = file.readBytes()
        val buf = ByteBuffer.wrap(original).order(ByteOrder.LITTLE_ENDIAN)
        if (original.size < 12 || u16(buf, 0) != RES_TABLE_TYPE) {
            throw PatchException("resources.arsc is not a valid resource table")
        }
        val headerSize = u16(buf, 2)
        val totalSize = minOf(buf.getInt(4), original.size)

        var pkgPos = -1
        var pkgSize = 0
        var pos = headerSize
        while (pos + 8 <= totalSize) {
            val type = u16(buf, pos)
            val size = buf.getInt(pos + 4)
            if (size < 8 || pos + size > totalSize) break
            if (type == RES_TABLE_PACKAGE_TYPE) {
                pkgPos = pos
                pkgSize = size
                break
            }
            pos += size
        }
        if (pkgPos < 0) throw PatchException("No package chunk in resources.arsc")

        val pkgHeaderSize = u16(buf, pkgPos + 2)
        val typeStringsOffset = buf.getInt(pkgPos + 268)
        val keyStringsOffset = buf.getInt(pkgPos + 276)
        val typeStrings = parseStringPool(original, pkgPos + typeStringsOffset)
        val keyStrings = parseStringPool(original, pkgPos + keyStringsOffset)
        val colorTypeId = typeStrings.indexOf("color") + 1
        if (colorTypeId <= 0) throw PatchException("No color resource type")

        var templateStart = -1
        var templateSize = 0
        var templateScore = Int.MAX_VALUE
        var scan = pkgPos + pkgHeaderSize
        val pkgEnd = pkgPos + pkgSize
        while (scan + 8 <= pkgEnd) {
            val type = u16(buf, scan)
            val size = buf.getInt(scan + 4)
            if (size < 8 || scan + size > pkgEnd) break
            if (type == RES_TABLE_TYPE_TYPE &&
                (buf.get(scan + 8).toInt() and 0xFF) == colorTypeId
            ) {
                val flags = buf.get(scan + 9).toInt() and 0xFF
                if (flags == 0) {
                    val cfg = scan + 20
                    val mcc = u16(buf, cfg + 4)
                    val sdk = u16(buf, cfg + 24)
                    val uiMode = buf.get(cfg + 29).toInt() and 0xFF
                    val score = if (mcc == 0 && sdk == 0 && uiMode == 0) 0 else 1
                    if (score < templateScore) {
                        templateScore = score
                        templateStart = scan
                        templateSize = size
                    }
                }
            }
            scan += size
        }
        if (templateStart < 0) {
            throw PatchException("No simple color resource chunks found in resources.arsc")
        }

        val chunkHeaderSize = u16(buf, templateStart + 2)
        val entryCount = buf.getInt(templateStart + 12)
        val entriesStart = buf.getInt(templateStart + 16)
        val entriesBase = templateStart + entriesStart

        val entryOffsets = HashMap<String, Int>()
        val templateBuf = ByteBuffer.wrap(original).order(ByteOrder.LITTLE_ENDIAN)
        for (index in 0 until entryCount) {
            val offset = templateBuf.getInt(templateStart + chunkHeaderSize + index * 4)
            if (offset == -1) continue
            val entry = entriesBase + offset
            if (entry + 8 > original.size) continue
            val entryFlags = u16(templateBuf, entry + 2)
            if (entryFlags and FLAG_COMPLEX != 0) continue
            val keyIndex = templateBuf.getInt(entry + 4)
            val name = keyStrings.getOrNull(keyIndex) ?: continue
            entryOffsets[name] = offset
        }

        val compiled = ByteArrayOutputStream()
        for (chunk in chunks) {
            val clone = original.copyOfRange(templateStart, templateStart + templateSize)
            val cloneBuf = ByteBuffer.wrap(clone).order(ByteOrder.LITTLE_ENDIAN)

            // Reset the 64-byte ResTable_config to defaults, then set theme
            // selectors: MNC carries the theme id while MCC stays wildcard so
            // YouTube's region/location detection is not affected.
            val cfg = 20
            for (i in cfg + 4 until cfg + CONFIG_SIZE) clone[i] = 0
            cloneBuf.putShort(cfg + 4, 0)                    // mcc untouched/wildcard
            cloneBuf.putShort(cfg + 6, chunk.selector.toShort()) // mnc selector
            cloneBuf.putShort(cfg + 24, chunk.sdkVersion.toShort())
            cloneBuf.put(cfg + 29, (if (chunk.uiModeNight) 0x20 else 0x10).toByte())

            var patched = 0
            for ((name, offset) in entryOffsets) {
                val color = ThemeCatalog.colorForResource(name, chunk) ?: continue
                if (setColor(clone, entriesStart + offset, color)) patched++
            }
            if (patched > 0) compiled.write(clone)
        }

        val extra = compiled.toByteArray()
        if (extra.isEmpty()) throw PatchException("No theme color resources were matched")

        val result = ByteArray(original.size + extra.size)
        System.arraycopy(original, 0, result, 0, original.size)
        System.arraycopy(extra, 0, result, original.size, extra.size)
        val outBuf = ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN)
        outBuf.putInt(4, result.size)
        outBuf.putInt(pkgPos + 4, pkgSize + extra.size)
        file.writeBytes(result)
        return chunks.size
    }

    private fun setColor(chunk: ByteArray, entryOffset: Int, color: ThemeColor): Boolean {
        val buf = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN)
        if (entryOffset + 8 > chunk.size) return false
        val entrySize = u16(buf, entryOffset)
        val entryFlags = u16(buf, entryOffset + 2)
        if (entryFlags and FLAG_COMPLEX != 0) return false
        val valuePos = entryOffset + entrySize
        if (valuePos + 8 > chunk.size) return false
        val dataType: Byte
        val data: Int
        when (color) {
            is ThemeColor.Argb -> {
                dataType = TYPE_INT_COLOR_ARGB8.toByte()
                data = color.value
            }
            is ThemeColor.Reference -> {
                dataType = TYPE_REFERENCE.toByte()
                data = color.resId
            }
        }
        buf.putShort(valuePos, 8.toShort())
        buf.put(valuePos + 2, 0)
        buf.put(valuePos + 3, dataType)
        buf.putInt(valuePos + 4, data)
        return true
    }

    private fun parseStringPool(data: ByteArray, chunkPos: Int): List<String> {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        if (chunkPos + 28 > data.size || u16(buf, chunkPos) != 0x0001) {
            throw PatchException("Invalid string pool in resources.arsc")
        }
        val headerSize = u16(buf, chunkPos + 2)
        val stringCount = buf.getInt(chunkPos + 8)
        val flags = buf.getInt(chunkPos + 16)
        val stringsStart = buf.getInt(chunkPos + 20)
        val utf8 = (flags and 0x100) != 0
        val result = ArrayList<String>(stringCount)
        for (i in 0 until stringCount) {
            val offset = buf.getInt(chunkPos + headerSize + i * 4)
            val stringPos = chunkPos + stringsStart + offset
            result += if (utf8) readUtf8(buf, stringPos) else readUtf16(buf, stringPos)
        }
        return result
    }

    private fun readUtf8(buf: ByteBuffer, pos: Int): String {
        val (_, afterLen) = readVarint8(buf, pos)
        val (byteLen, dataPos) = readVarint8(buf, afterLen)
        val bytes = ByteArray(byteLen) { buf.get(dataPos + it) }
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
