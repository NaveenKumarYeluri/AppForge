/**
 * # AppForge Patcher — Main Orchestrator
 *
 * This is the central class that coordinates the entire patching process:
 * 1. Load and extract the target APK
 * 2. Parse DEX bytecode into an inspectable/mutable context
 * 3. Decode resources (if needed)
 * 4. Execute each selected patch in order
 * 5. Write modified DEX files back
 * 6. Rebuild the APK
 * 7. Align and sign the output APK
 *
 * ## Usage Example
 * ```kotlin
 * val config = PatcherConfig(
 *     apkPath = File("youtube.apk"),
 *     outputPath = File("youtube-patched.apk")
 * )
 *
 * val patcher = Patcher(config)
 * val result = patcher.patch(listOf(HideAdsPatch(), BackgroundPlayPatch()))
 *
 * when (result) {
 *     is PatcherResult.Success -> println("Patched! Output: ${result.outputApk}")
 *     is PatcherResult.PartialSuccess -> println("Some patches failed: ${result.failedPatches}")
 *     is PatcherResult.Failure -> println("Patching failed: ${result.error}")
 * }
 * ```
 */
package dev.appforge.patcher

import dev.appforge.patcher.apk.ApkBundle
import dev.appforge.patcher.apk.ApkSigner
import dev.appforge.patcher.apk.ApkAligner
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.ManifestPatch
import dev.appforge.patcher.patch.Patch
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patcher.patch.ResourcePatch
import dev.appforge.patcher.resource.ManifestContext
import dev.appforge.patcher.resource.ResourceContext
import java.io.File
import kotlin.time.Duration
import kotlin.time.measureTimedValue

/**
 * The main patcher orchestrator. Takes a configuration and a list of patches,
 * then produces a patched APK.
 *
 * @param config Configuration specifying input APK, output path, and options.
 */
class Patcher(private val config: PatcherConfig) {

    /**
     * Callback interface for receiving progress updates during patching.
     * Useful for showing a progress bar in the Manager app.
     */
    interface ProgressCallback {
        /** Called when a major step starts. */
        fun onStepStarted(step: PatchStep, message: String)

        /** Called when a patch starts executing. */
        fun onPatchStarted(patchName: String, index: Int, total: Int)

        /** Called when a patch completes successfully. */
        fun onPatchCompleted(patchName: String)

        /** Called when a patch fails. */
        fun onPatchFailed(patchName: String, error: Throwable)
    }

    /**
     * Represents the major steps in the patching pipeline.
     */
    enum class PatchStep {
        /** Extracting the APK file */
        EXTRACTING,
        /** Parsing DEX bytecode */
        LOADING_BYTECODE,
        /** Decoding resources */
        DECODING_RESOURCES,
        /** Applying patches */
        PATCHING,
        /** Renaming the package so the clone installs alongside the original */
        RENAMING,
        /** Writing modified bytecode back to DEX */
        WRITING_BYTECODE,
        /** Rebuilding the APK file */
        REBUILDING,
        /** Aligning the APK for Android */
        ALIGNING,
        /** Signing the APK */
        SIGNING,
        /** Done! */
        COMPLETE
    }

    /**
     * Execute the patching process with the given list of patches.
     *
     * @param patches List of patch instances to apply (in order).
     * @param progressCallback Optional callback for progress updates.
     * @return [PatcherResult] indicating success, partial success, or failure.
     */
    fun patch(
        patches: List<Patch>,
        progressCallback: ProgressCallback? = null
    ): PatcherResult {
        val (result, duration) = measureTimedValue {
            executePatchPipeline(patches, progressCallback)
        }
        return result
    }

    /**
     * The core patching pipeline. Broken into clear steps so the flow is easy to follow.
     */
    private fun executePatchPipeline(
        patches: List<Patch>,
        callback: ProgressCallback?
    ): PatcherResult {
        // Ensure the working directory exists
        config.tempDir.mkdirs()

        var apkBundle: ApkBundle? = null

        try {
            // Resolve dependencies and execution order before touching the APK.
            val orderedPatches = PatchPlanner.plan(patches)

            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Step 1: Extract the APK
            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            callback?.onStepStarted(PatchStep.EXTRACTING, "Extracting APK...")
            apkBundle = ApkBundle(config.apkPath, config.tempDir, config.entryFilter)
            apkBundle.extract()

            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Step 2: Load DEX bytecode into memory
            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            callback?.onStepStarted(PatchStep.LOADING_BYTECODE, "Loading bytecode...")
            val bytecodeContext = BytecodeContext(apkBundle.dexFiles)

            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Step 3: Decode resources (only when a patch needs them)
            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Building a ResourceContext requires a decoded resource directory. Skip
            // it entirely for bytecode-only patch sets — otherwise every run would
            // fail on a missing directory even though no patch touches resources.
            val needsResources = orderedPatches.any { it is ResourcePatch }
            val resourceContext: ResourceContext? = if (config.resourceDecodingEnabled && needsResources) {
                val decoder = config.resourceDecoder
                if (decoder != null) {
                    callback?.onStepStarted(PatchStep.DECODING_RESOURCES, "Decoding resources...")
                    decoder.decode(apkBundle.apkFile, apkBundle.resourcesDir)
                    ResourceContext(apkBundle.resourcesDir, ResourceContext.Mode.DECODED)
                } else {
                    // On-device path: edit the extracted APK tree directly. File-level
                    // resource patches (assets, drawables, raw files) need no aapt2.
                    callback?.onStepStarted(PatchStep.DECODING_RESOURCES, "Preparing resources...")
                    ResourceContext(apkBundle.extractedDir, ResourceContext.Mode.RAW)
                }
            } else {
                null
            }

            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Step 4: Execute patches
            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            callback?.onStepStarted(PatchStep.PATCHING, "Applying patches...")
            val appliedPatches = mutableListOf<String>()
            val failedPatches = mutableListOf<PatchFailure>()

            // Manifest patches edit the compiled binary XML in place (on-device).
            val manifestContext: ManifestContext? = if (orderedPatches.any { it is ManifestPatch }) {
                ManifestContext(File(apkBundle.extractedDir, "AndroidManifest.xml"))
            } else {
                null
            }

            orderedPatches.forEachIndexed { index, patch ->
                val patchName = getPatchName(patch)
                callback?.onPatchStarted(patchName, index + 1, orderedPatches.size)

                try {
                    // Inject the appropriate context based on patch type
                    when (patch) {
                        is BytecodePatch -> {
                            patch.context = bytecodeContext
                        }
                        is ResourcePatch -> {
                            if (resourceContext == null) {
                                throw PatchException(
                                    "Patch '$patchName' requires resource decoding, " +
                                    "but resourceDecodingEnabled is false in PatcherConfig."
                                )
                            }
                            patch.context = resourceContext
                        }
                        is ManifestPatch -> {
                            patch.context = manifestContext ?: throw PatchException(
                                "Manifest patch '$patchName' requires AndroidManifest.xml, " +
                                "but none was found in the APK."
                            )
                        }
                    }

                    // Execute the patch!
                    patch.execute()
                    appliedPatches.add(patchName)
                    callback?.onPatchCompleted(patchName)

                } catch (t: Throwable) {
                    failedPatches.add(PatchFailure(patchName, t))
                    callback?.onPatchFailed(patchName, t)
                    // Continue with remaining patches — don't abort everything
                } finally {
                    // Let the patch clean up
                    try { patch.close() } catch (_: Exception) { }
                }
            }

            // If ALL patches failed, treat it as a total failure and surface the
            // individual reasons — a bare "all failed" message is impossible to act on.
            if (appliedPatches.isEmpty() && failedPatches.isNotEmpty()) {
                val details = failedPatches.joinToString("; ") { failure ->
                    "${failure.patchName}: ${failure.error.message ?: failure.error.javaClass.simpleName}"
                }
                return PatcherResult.Failure(
                    error = PatchException(
                        "All ${failedPatches.size} patches failed. $details",
                        failedPatches.first().error
                    ),
                    failedAtPatch = failedPatches.firstOrNull()?.patchName
                )
            }

            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Step 4b: Re-encode patched resources and merge them back
            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            if (resourceContext != null && resourceContext.mode == ResourceContext.Mode.DECODED) {
                callback?.onStepStarted(PatchStep.REBUILDING, "Repacking resources...")
                val rebuiltApk = File(config.tempDir, "rebuilt-resources.apk")
                config.resourceDecoder!!.encode(apkBundle.resourcesDir, rebuiltApk)
                apkBundle.mergeEntriesFrom(rebuiltApk)
            }

            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Step 4c: Optional package rename for a side-by-side install
            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            if (!config.packageSuffix.isNullOrEmpty()) {
                callback?.onStepStarted(PatchStep.RENAMING, "Renaming package...")
                val renameContext = manifestContext
                    ?: ManifestContext(File(apkBundle.extractedDir, "AndroidManifest.xml"))
                renameContext.renamePackage(config.packageSuffix)
            }

            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Step 5: Write modified bytecode back to DEX files
            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            callback?.onStepStarted(PatchStep.WRITING_BYTECODE, "Writing modified bytecode...")
            val newDexFiles = bytecodeContext.writeDexFiles(apkBundle.extractedDir)

            // Remove old DEX files and replace with new ones
            apkBundle.dexFiles.forEach { oldDex ->
                if (oldDex.exists() && !newDexFiles.contains(oldDex)) {
                    oldDex.delete()
                }
            }

            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Step 6: Rebuild the APK
            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            callback?.onStepStarted(PatchStep.REBUILDING, "Rebuilding APK...")
            val unsignedApk = File(config.tempDir, "unsigned.apk")
            apkBundle.repackage(unsignedApk)

            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Step 7: Align the APK
            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            callback?.onStepStarted(PatchStep.ALIGNING, "Aligning APK...")
            val alignedApk = File(config.tempDir, "aligned.apk")
            val aligner = ApkAligner()
            aligner.align(unsignedApk, alignedApk)

            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Step 8: Sign the APK
            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            callback?.onStepStarted(PatchStep.SIGNING, "Signing APK...")
            val signer = ApkSigner(config.keystorePath, config.keystorePassword)
            signer.sign(alignedApk, config.outputPath)

            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            // Done!
            // ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
            callback?.onStepStarted(PatchStep.COMPLETE, "Patching complete!")

            return if (failedPatches.isEmpty()) {
                PatcherResult.Success(
                    outputApk = config.outputPath,
                    appliedPatches = appliedPatches,
                    duration = Duration.ZERO  // Will be set by the wrapper
                )
            } else {
                PatcherResult.PartialSuccess(
                    outputApk = config.outputPath,
                    appliedPatches = appliedPatches,
                    failedPatches = failedPatches,
                    duration = Duration.ZERO
                )
            }

        } catch (t: Throwable) {
            // A fatal error that stopped the entire pipeline. Catching Throwable
            // (not just Exception) means an OutOfMemoryError on a huge APK becomes a
            // reported failure instead of crashing the app.
            return PatcherResult.Failure(
                error = t,
                failedAtPatch = null
            )
        } finally {
            // Clean up temporary files
            apkBundle?.close()
        }
    }

    companion object {
        /** Library version string. */
        const val VERSION = "0.1.0"

        /**
         * Extracts the human-readable name of a patch from its [PatchMetadata]
         * annotation. Falls back to the class name if no annotation is present.
         */
        internal fun getPatchName(patch: Patch): String {
            // Java reflection: Android builds do not ship kotlin-reflect, so
            // `patch::class.annotations` throws KotlinReflectionNotSupportedError.
            val metadata = patch.javaClass.getAnnotation(PatchMetadata::class.java)
            return metadata?.name ?: patch.javaClass.simpleName ?: "Unknown Patch"
        }
    }
}

