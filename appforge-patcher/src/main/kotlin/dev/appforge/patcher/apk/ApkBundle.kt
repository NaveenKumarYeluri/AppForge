package dev.appforge.patcher.apk

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Handles loading, extracting, and repackaging an Android APK file.
 *
 * An APK is just a ZIP archive with a specific structure. This class provides
 * methods to unzip it for modification and then re-zip it back into a valid APK.
 *
 * ## Typical Usage
 * ```kotlin
 * val bundle = ApkBundle(File("app.apk"), File("work/"))
 * bundle.extract()
 *
 * // … modify files inside bundle.extractedDir …
 *
 * bundle.repackage(File("patched.apk"))
 * bundle.close()
 * ```
 *
 * @property apkFile The original APK file to work with.
 * @property workDir A working directory where extracted files will be placed.
 *                   This directory is created automatically if it doesn't exist.
 */
class ApkBundle(
    val apkFile: File,
    val workDir: File,
    /** Optional entry filter; entries for which this returns `false` are skipped. */
    private val entryFilter: ((String) -> Boolean)? = null
) {
    /**
     * The package name of the APK (e.g., "com.example.app").
     *
     * This is extracted from `AndroidManifest.xml` during resource decoding.
     * It starts empty and gets populated when manifest parsing is implemented.
     */
    var packageName: String = ""
        private set

    /**
     * The directory where APK contents are extracted to.
     *
     * After calling [extract], this directory will contain all the files from
     * the APK, preserving the original directory structure.
     */
    val extractedDir: File = File(workDir, "extracted")

    /**
     * List of DEX files found in the APK after extraction.
     *
     * Android apps compile their Java/Kotlin code into DEX (Dalvik Executable)
     * format. An APK can contain multiple DEX files:
     * - `classes.dex` — the primary DEX file
     * - `classes2.dex`, `classes3.dex`, etc. — additional DEX files for
     *   apps that exceed the 65K method limit (multidex)
     *
     * This list is populated after [extract] is called.
     */
    var dexFiles: List<File> = emptyList()
        private set

    /**
     * Maps the relative path of an extracted file on disk back to its original
     * ZIP entry name.
     *
     * Obfuscated resource names in YouTube APKs sometimes differ only by case
     * (`res/0mX.xml` and `res/0Mx.xml`). On case-insensitive filesystems such as
     * Windows they cannot both exist under their original names, so the second
     * one is extracted under a unique suffixed name and restored while
     * repackaging. Without this, patched APKs lose hundreds of resources on
     * Windows and fail to start.
     */
    private val originalEntryNames = mutableMapOf<String, String>()
    private val usedDiskPaths = mutableSetOf<String>()

    /**
     * The directory where decoded resources (layouts, drawables, etc.) go.
     *
     * Resources in an APK are compiled into a binary format. When decoded
     * (using apktool), they are placed here in human-readable XML form.
     */
    val resourcesDir: File = File(workDir, "resources")

    /**
     * Extracts the contents of the APK file into [extractedDir].
     *
     * This method unzips every entry in the APK archive, preserving the
     * original directory structure. After extraction, [dexFiles] will be
     * populated with any `.dex` files found.
     *
     * @throws IllegalStateException if the APK file does not exist.
     * @throws ApkExtractionException if any I/O error occurs during extraction.
     */
    fun extract() {
        // Validate that the APK file actually exists before trying to open it
        check(apkFile.exists()) {
            "APK file does not exist: ${apkFile.absolutePath}"
        }

        // Create the output directory if it doesn't already exist
        extractedDir.mkdirs()
        originalEntryNames.clear()
        usedDiskPaths.clear()

        try {
            // ZipFile gives us random access to entries, which is more
            // efficient than ZipInputStream for reading an entire archive
            ZipFile(apkFile).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry: ZipEntry = entries.nextElement()

                    // Skip entries the caller does not need (e.g. other ABIs' libs).
                    if (entryFilter?.invoke(entry.name) == false) continue

                    val originalName = entry.name.replace("\\", "/")
                    val diskName = if (entry.isDirectory) {
                        originalName
                    } else {
                        uniqueDiskName(originalName).also { chosen ->
                            originalEntryNames[chosen.lowercase()] = originalName
                        }
                    }
                    val outputFile = File(extractedDir, diskName)

                    // Security check: prevent "Zip Slip" vulnerability where a
                    // malicious ZIP entry could write files outside the target
                    // directory using paths like "../../etc/passwd"
                    val canonicalDest = outputFile.canonicalPath
                    val canonicalDir = extractedDir.canonicalPath
                    if (!canonicalDest.startsWith(canonicalDir)) {
                        throw ApkExtractionException(
                            "Zip entry '${entry.name}' would escape the extraction directory. " +
                                "This may indicate a malicious APK (Zip Slip attack)."
                        )
                    }

                    if (entry.isDirectory) {
                        // Create the directory (and any missing parents)
                        outputFile.mkdirs()
                    } else {
                        // Make sure the parent directory exists before writing the file
                        outputFile.parentFile?.mkdirs()

                        // Copy the entry content to the output file
                        zip.getInputStream(entry).use { input: InputStream ->
                            FileOutputStream(outputFile).use { output ->
                                input.copyTo(output, bufferSize = DEFAULT_BUFFER_SIZE)
                            }
                        }
                    }
                }
            }

            // After extraction, scan for all .dex files (classes.dex,
            // classes2.dex, etc.) in the root of the extracted directory.
            // Sort them so classes.dex comes first, then classes2.dex, etc.
            dexFiles = extractedDir.listFiles()
                ?.filter { it.extension == "dex" }
                ?.sortedBy { it.name }
                ?: emptyList()

        } catch (e: ApkExtractionException) {
            // Re-throw our own exceptions as-is
            throw e
        } catch (e: Exception) {
            throw ApkExtractionException(
                "Failed to extract APK '${apkFile.name}': ${e.message}", e
            )
        }
    }

    /**
     * Repackages the (possibly modified) extracted directory back into an APK file.
     *
     * This method walks through all files in [extractedDir] and writes them
     * into a new ZIP/APK file. It applies appropriate compression:
     * - **STORED** (no compression): for files that are already compressed or
     *   that Android expects to memory-map (`.arsc`, `.png`, `.jpg`, etc.)
     * - **DEFLATED** (compressed): for everything else (`.dex`, `.xml`, etc.)
     *
     * @param outputFile The destination file for the repackaged APK.
     * @throws ApkRepackageException if any I/O error occurs during repackaging.
     */
    fun repackage(outputFile: File) {
        try {
            // Ensure the output directory exists
            outputFile.parentFile?.mkdirs()

            ZipOutputStream(FileOutputStream(outputFile)).use { zipOut ->
                // Walk through every file in the extracted directory
                val basePath = extractedDir.toPath()

                extractedDir.walkTopDown()
                    .filter { it.isFile } // Skip directories; ZIP creates them implicitly
                    .forEach { file ->
                        // Calculate the relative path so the ZIP structure matches
                        // the original APK layout (e.g., "res/layout/main.xml")
                        val diskPath = basePath.relativize(file.toPath()).toString()
                            .replace("\\", "/") // ZIP always uses forward slashes
                        val relativePath = originalEntryNames[diskPath.lowercase()] ?: diskPath

                        val entry = ZipEntry(relativePath)

                        // Decide compression method based on file type.
                        // Some file types should NOT be compressed because:
                        // 1. They're already compressed (PNG, JPG) — recompressing wastes CPU
                        // 2. Android needs to memory-map them (resources.arsc) — must be stored flat
                        if (shouldStore(file)) {
                            entry.method = ZipEntry.STORED
                            // STORED entries require size and CRC to be set explicitly
                            entry.size = file.length()
                            entry.compressedSize = file.length()
                            entry.crc = computeCrc32(file)
                        } else {
                            entry.method = ZipEntry.DEFLATED
                        }

                        zipOut.putNextEntry(entry)
                        file.inputStream().use { input ->
                            input.copyTo(zipOut, bufferSize = DEFAULT_BUFFER_SIZE)
                        }
                        zipOut.closeEntry()
                    }
            }
        } catch (e: Exception) {
            throw ApkRepackageException(
                "Failed to repackage APK to '${outputFile.name}': ${e.message}", e
            )
        }
    }

    /**
     * Merges entries from a rebuilt APK (typically the output of a resource
     * decoder's `encode`) into [extractedDir].
     *
     * Stale compiled resource outputs are removed first so renames and deletions
     * are reflected. DEX files and `META-INF/` are skipped: the DEX files are
     * owned by [dev.appforge.patcher.bytecode.BytecodeContext] and signatures are
     * regenerated later by the signer.
     *
     * @param sourceApk The APK whose entries should be merged in.
     */
    fun mergeEntriesFrom(sourceApk: File) {
        // Drop stale outputs so the merged tree matches the rebuilt APK.
        File(extractedDir, "res").deleteRecursively()
        File(extractedDir, "resources.arsc").delete()
        File(extractedDir, "AndroidManifest.xml").delete()

        ZipFile(sourceApk).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.name.endsWith(".dex")) continue
                if (entry.name.startsWith("META-INF/")) continue

                val outputFile = File(extractedDir, entry.name)
                if (entry.isDirectory) {
                    outputFile.mkdirs()
                    continue
                }
                outputFile.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    FileOutputStream(outputFile).use { output ->
                        input.copyTo(output, bufferSize = DEFAULT_BUFFER_SIZE)
                    }
                }
            }
        }
    }

    /**
     * Cleans up the working directory by deleting all extracted files.
     *
     * Call this when you're done working with the APK to free disk space.
     * After calling [close], this [ApkBundle] should not be used further.
     */
    fun close() {
        // deleteRecursively removes the directory and all its contents
        workDir.deleteRecursively()
    }

    // ── Private helpers ─────────────────────────────────────────────────

    /**
     * Determines whether a file should be stored without compression.
     *
     * Files that are already compressed (images, media) or that Android
     * needs to access via memory-mapping (resources.arsc) should be stored
     * with the STORED method instead of DEFLATED.
     */
    /**
     * Returns a disk path that does not collide case-insensitively with an entry
     * already extracted, suffixing colliding names with `.afdupN`.
     */
    private fun uniqueDiskName(originalName: String): String {
        var candidate = originalName
        var suffix = 1
        while (candidate.lowercase() in usedDiskPaths ||
            File(extractedDir, candidate).exists()
        ) {
            candidate = "$originalName.afdup$suffix"
            suffix++
        }
        usedDiskPaths += candidate.lowercase()
        return candidate
    }

    private fun shouldStore(file: File): Boolean {
        // Extensions that should not be re-compressed
        val storedExtensions = setOf(
            "arsc",  // Compiled Android resources — must be memory-mappable
            "png",   // Already compressed with DEFLATE internally
            "jpg",   // Already JPEG-compressed
            "jpeg",  // Same as jpg
            "gif",   // Already LZW-compressed
            "webp",  // Already compressed
            "mp3",   // Already compressed audio
            "mp4",   // Already compressed video
            "ogg",   // Already compressed audio
            "wav",   // Some build tools expect this stored
        )
        return file.extension.lowercase() in storedExtensions
    }

    /**
     * Computes the CRC-32 checksum of a file.
     *
     * This is required for STORED ZIP entries because the ZIP format
     * needs a checksum even when data isn't compressed.
     */
    private fun computeCrc32(file: File): Long {
        val crc = java.util.zip.CRC32()
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                crc.update(buffer, 0, bytesRead)
            }
        }
        return crc.value
    }
}

/**
 * Thrown when APK extraction fails due to I/O errors or invalid APK structure.
 *
 * @param message A human-readable description of what went wrong.
 * @param cause The underlying exception, if any.
 */
class ApkExtractionException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * Thrown when APK repackaging fails due to I/O errors.
 *
 * @param message A human-readable description of what went wrong.
 * @param cause The underlying exception, if any.
 */
class ApkRepackageException(message: String, cause: Throwable? = null) :
    Exception(message, cause)
