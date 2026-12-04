package dev.appforge.patcher.resource

import java.io.File

/**
 * Decodes an APK's compiled resources into an editable directory tree and can
 * re-encode that tree back into an APK fragment.
 *
 * ## Why an interface?
 * Resource decoding needs a full AAPT-compatible toolchain. The reference
 * implementation is [Apktool][dev.appforge.resources.ApktoolResourceDecoder],
 * which invokes the `aapt2` binary during re-encoding and therefore only runs on
 * a desktop JVM. Keeping it behind this interface means the on-device engine can
 * stay lightweight and simply reject resource patches with a clear message.
 *
 * ## Contract
 * [decode] must produce a directory containing at least:
 * ```
 * outputDir/
 * ├── AndroidManifest.xml   (decoded, human-readable XML)
 * ├── res/                  (values/, layout/, drawable/, …)
 * └── apktool.yml           (metadata required by [encode])
 * ```
 *
 * [encode] must consume that same directory (after patches have edited it) and
 * write a complete APK that the patcher can merge back into its extracted tree.
 */
interface ResourceDecoder {

    /**
     * Decodes [apkFile]'s resources into [outputDir].
     *
     * The directory is created (and replaced if it already exists).
     *
     * @throws Exception if decoding fails.
     */
    fun decode(apkFile: File, outputDir: File)

    /**
     * Re-encodes the patched [inputDir] into a fresh APK at [outputApk].
     *
     * @throws Exception if encoding fails.
     */
    fun encode(inputDir: File, outputApk: File)
}
