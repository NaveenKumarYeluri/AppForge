package dev.appforge.resources

import brut.androlib.ApkBuilder
import brut.androlib.ApkDecoder
import brut.androlib.Config
import brut.directory.ExtFile
import dev.appforge.patcher.resource.ResourceDecoder
import java.io.File

/**
 * [ResourceDecoder] backed by **Apktool 2.9.3**.
 *
 * Decoding is pure Java, but re-encoding drives `aapt2` as an external process,
 * so this implementation is intended for **desktop/JVM** use (CI builds, a future
 * CLI, developer machines). It is deliberately kept out of the Android Manager.
 *
 * ```kotlin
 * val patcher = Patcher(
 *     PatcherConfig(
 *         apkPath = input,
 *         outputPath = output,
 *         resourceDecoder = ApktoolResourceDecoder()
 *     )
 * )
 * ```
 */
class ApktoolResourceDecoder : ResourceDecoder {

    /**
     * Decodes resources and the manifest, but **not** sources: the patcher has
     * already parsed the DEX files with dexlib2 and must not recompile smali.
     */
    override fun decode(apkFile: File, outputDir: File) {
        val config = Config.getDefaultConfig().apply {
            decodeResources = Config.DECODE_RESOURCES_FULL
            decodeSources = Config.DECODE_SOURCES_NONE
            decodeAssets = Config.DECODE_ASSETS_NONE
            // Replace any leftover output from a previous run.
            forceDelete = true
        }
        ApkDecoder(config, apkFile).decode(outputDir)
    }

    /** Rebuilds the APK fragment from the patched directory. */
    override fun encode(inputDir: File, outputApk: File) {
        val config = Config.getDefaultConfig().apply {
            // Always rebuild: patch edits are not tracked by timestamps.
            forceBuildAll = true
            // Signatures and META-INF are handled by the patcher's signer.
            copyOriginalFiles = false
        }
        outputApk.parentFile?.mkdirs()
        ApkBuilder(config, ExtFile(inputDir)).build(outputApk)
    }
}
