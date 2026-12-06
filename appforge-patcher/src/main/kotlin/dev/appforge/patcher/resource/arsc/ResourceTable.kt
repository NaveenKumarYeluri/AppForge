package dev.appforge.patcher.resource.arsc

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal editor for `resources.arsc` (the compiled resource table).
 *
 * A cloned APK not only needs a new manifest package name — the resource table
 * stores the package name as well. Leaving it unchanged makes resources harder
 * to resolve for the renamed app and trips some install validators, so the
 * packaging step rewrites it too.
 *
 * Only the package name is touched: the package id, type/key strings and all
 * resource values stay byte-identical. The name field is a fixed 128-UTF-16
 * buffer, so no chunk resizing is required.
 */
object ResourceTable {

    private const val RES_TABLE_TYPE = 0x0002
    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val PACKAGE_NAME_OFFSET = 12
    private const val PACKAGE_NAME_CHARS = 128

    /**
     * Renames every package chunk whose name equals [oldName].
     *
     * @return `true` when at least one package was renamed.
     */
    fun renamePackage(file: File, oldName: String, newName: String): Boolean {
        require(newName.length <= PACKAGE_NAME_CHARS - 1) {
            "Package name '$newName' exceeds ${PACKAGE_NAME_CHARS - 1} characters"
        }
        if (!file.isFile) return false

        val bytes = file.readBytes()
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buf.capacity() < 8 || u16(buf, 0) != RES_TABLE_TYPE) return false

        val headerSize = u16(buf, 2)
        val totalSize = minOf(buf.getInt(4), bytes.size)
        var position = headerSize
        var renamed = false

        while (position + 8 <= totalSize) {
            val type = u16(buf, position)
            val size = buf.getInt(position + 4)
            if (size < 8 || position + size > totalSize) break

            if (type == RES_TABLE_PACKAGE_TYPE &&
                position + PACKAGE_NAME_OFFSET + PACKAGE_NAME_CHARS * 2 <= totalSize
            ) {
                val current = readName(buf, position + PACKAGE_NAME_OFFSET)
                if (current == oldName) {
                    writeName(buf, position + PACKAGE_NAME_OFFSET, newName)
                    renamed = true
                }
            }
            position += size
        }

        if (renamed) file.writeBytes(bytes)
        return renamed
    }

    private fun readName(buf: ByteBuffer, offset: Int): String {
        val builder = StringBuilder()
        for (index in 0 until PACKAGE_NAME_CHARS) {
            val value = u16(buf, offset + index * 2)
            if (value == 0) break
            builder.append(value.toChar())
        }
        return builder.toString()
    }

    private fun writeName(buf: ByteBuffer, offset: Int, name: String) {
        for (index in 0 until PACKAGE_NAME_CHARS) {
            val value = if (index < name.length) name[index].code else 0
            buf.putShort(offset + index * 2, value.toShort())
        }
    }

    private fun u16(buf: ByteBuffer, pos: Int): Int = buf.getShort(pos).toInt() and 0xFFFF
}
