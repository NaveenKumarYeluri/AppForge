package dev.appforge.manager.util

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.appforge.patcher.apk.ApkAligner
import dev.appforge.patcher.apk.ApkSigner
import dev.appforge.patcher.resource.arsc.ArscReader
import dev.appforge.patcher.resource.axml.AndroidBinaryXml
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Gives the cloned app a user-chosen name and launcher icon.
 *
 * Android keeps one label/icon per installed package, so this runs on the final
 * patched APK: it rewrites the manifest label and replaces the launcher mipmap
 * files that `resources.arsc` points at. The APK is then aligned and re-signed
 * with the same persistent key, so later patches still update in place.
 */
object AppBranding {

    data class Options(val appName: String, val iconId: String = DEFAULT_ICON)

    data class IconPreset(val id: String, val label: String)

    /** Preset names offered next to the free-form text field. */
    val NAME_PRESETS = listOf("AppForge", "YouTube", "MyTube", "YT")

    val ICON_PRESETS = listOf(
        IconPreset("classic", "Classic"),
        IconPreset("amoled", "AMOLED"),
        IconPreset("ocean", "Ocean"),
        IconPreset("forge", "Forge")
    )

    const val DEFAULT_ICON = "classic"

    /** Loads a preset icon for previews in the Manager. */
    fun previewIcon(context: Context, iconId: String): ImageBitmap? = runCatching {
        context.assets.open("branding/$iconId/icon.png").use { stream ->
            BitmapFactory.decodeStream(stream)
        }?.asImageBitmap()
    }.getOrNull()

    /**
     * Applies [options] to [apk].
     *
     * @return `true` when the APK was rewritten.
     */
    fun apply(context: Context, apk: File, options: Options): Boolean {
        if (!apk.isFile) return false
        val work = File(context.cacheDir, "branding-${System.nanoTime()}").apply { mkdirs() }
        try {
            val manifest = File(work, "AndroidManifest.xml")
            val table = File(work, "resources.arsc")
            extract(apk, "AndroidManifest.xml", manifest)
            extract(apk, "resources.arsc", table)
            if (!manifest.isFile || !table.isFile) return false

            val replacements = mutableMapOf<String, ByteArray>()

            // Resolve the icons declared by the manifest (legacy and adaptive).
            val legacyPaths = mutableSetOf<String>()
            val iconIds = listOfNotNull(
                AndroidBinaryXml.read(manifest, "application", "icon")?.referenceId(),
                AndroidBinaryXml.read(manifest, "application", "roundIcon")?.referenceId(),
                ArscReader.findId(table, "mipmap", "ic_launcher")
            )

            val backgroundIds = mutableSetOf<Int>()
            val foregroundIds = mutableSetOf<Int>()
            val monochromeIds = mutableSetOf<Int>()
            for (id in iconIds) {
                for (path in ArscReader.filePaths(table, id)) {
                    if (!path.endsWith(".xml")) {
                        legacyPaths += path
                        continue
                    }
                    val xml = File(work, path.substringAfterLast('/'))
                    extract(apk, path, xml)
                    if (!xml.isFile) continue
                    AndroidBinaryXml.read(xml, "background", "drawable")
                        ?.referenceId()?.let { backgroundIds += it }
                    AndroidBinaryXml.read(xml, "foreground", "drawable")
                        ?.referenceId()?.let { foregroundIds += it }
                    AndroidBinaryXml.read(xml, "monochrome", "drawable")
                        ?.referenceId()?.let { monochromeIds += it }
                }
            }

            val iconDir = "branding/${options.iconId}"
            val iconBytes = asset(context, "$iconDir/icon.png") ?: return false
            val backgroundBytes = asset(context, "$iconDir/background.png") ?: return false
            val foregroundBytes = asset(context, "$iconDir/foreground.png") ?: return false

            for (path in legacyPaths) {
                if (path.endsWith(".png")) replacements[path] = iconBytes
            }
            for (id in backgroundIds) {
                for (path in ArscReader.filePaths(table, id)) {
                    if (path.endsWith(".png")) replacements[path] = backgroundBytes
                }
            }
            for (id in foregroundIds + monochromeIds) {
                for (path in ArscReader.filePaths(table, id)) {
                    if (path.endsWith(".png")) replacements[path] = foregroundBytes
                }
            }

            if (options.appName.isNotBlank()) {
                AndroidBinaryXml.setString(manifest, "application", "label", options.appName)
            }

            val branded = File(work, "branded.apk")
            repackage(apk, branded, replacements + ("AndroidManifest.xml" to manifest.readBytes()))
            val aligned = File(work, "aligned.apk")
            ApkAligner().align(branded, aligned)
            val signed = File(work, "signed.apk")
            ApkSigner(
                keystorePath = PatchSigningKey.keystore(context),
                keystorePassword = PatchSigningKey.PASSWORD
            ).sign(aligned, signed)

            if (!signed.isFile || signed.length() == 0L) return false
            signed.copyTo(apk, overwrite = true)
            return true
        } finally {
            work.deleteRecursively()
        }
    }

    private fun AndroidBinaryXml.AttributeValue.referenceId(): Int? =
        takeIf { dataType == 0x01 }?.data

    private fun asset(context: Context, path: String): ByteArray? = runCatching {
        context.assets.open(path).use { it.readBytes() }
    }.getOrNull()

    private fun extract(apk: File, entryName: String, destination: File) {
        ZipFile(apk).use { zip ->
            val entry = zip.getEntry(entryName) ?: return
            zip.getInputStream(entry).use { input ->
                destination.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    private fun repackage(
        source: File,
        destination: File,
        replacements: Map<String, ByteArray>
    ) {
        ZipFile(source).use { zip ->
            ZipOutputStream(destination.outputStream().buffered()).use { output ->
                for (entry in zip.entries()) {
                    val data = replacements[entry.name]
                    val newEntry = ZipEntry(entry.name).apply {
                        time = entry.time
                        method = entry.method
                    }
                    if (newEntry.method == ZipEntry.STORED) {
                        val bytes = data ?: zip.getInputStream(entry).use { it.readBytes() }
                        val crc = CRC32().apply { update(bytes) }
                        newEntry.size = bytes.size.toLong()
                        newEntry.compressedSize = bytes.size.toLong()
                        newEntry.crc = crc.value
                        output.putNextEntry(newEntry)
                        output.write(bytes)
                    } else {
                        output.putNextEntry(newEntry)
                        output.write(
                            data ?: zip.getInputStream(entry).use { it.readBytes() }
                        )
                    }
                    output.closeEntry()
                }
            }
        }
    }
}