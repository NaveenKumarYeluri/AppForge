package dev.appforge.manager.service

import android.content.Context
import android.os.Build
import android.util.Log
import dev.appforge.manager.source.AbiFilter
import dev.appforge.manager.source.SourceApkStore
import dev.appforge.manager.source.SourcePreferences
import dev.appforge.manager.diagnostics.DiagnosticsLog
import dev.appforge.manager.util.AppBranding
import dev.appforge.manager.util.PatchSigningKey
import dev.appforge.patcher.Patcher
import dev.appforge.patcher.PatcherConfig
import dev.appforge.patcher.PatcherResult
import dev.appforge.patcher.patch.Patch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Manages the background execution of the AppForge patcher on an Android device.
 */
class PatcherExecutionEngine(private val context: Context) {

    private companion object {
        private const val TAG = "AppForge"
    }

    sealed class PatchState {
        object Idle : PatchState()
        data class Progress(val stepName: String, val message: String, val percent: Float) : PatchState()
        data class Completed(
            val outputFile: File,
            val appliedCount: Int,
            val failedPatches: List<String> = emptyList()
        ) : PatchState()
        data class Error(val message: String) : PatchState()
    }

    private val _patchState = MutableStateFlow<PatchState>(PatchState.Idle)
    val patchState: StateFlow<PatchState> = _patchState

    /**
     * Executes the patching pipeline asynchronously for an already-imported
     * source APK.
     *
     * @param packageSuffix When set (e.g. `".appforge"`), the output is a clone
     *                      that installs alongside the original app.
     */
    suspend fun executePatching(
        source: SourceApkStore.SourceApk,
        patchesToApply: List<Patch>,
        packageSuffix: String? = null,
        branding: AppBranding.Options? = null
    ): PatcherResult = withContext(Dispatchers.IO) {
        val cacheDir = context.cacheDir
        val workDir = File(cacheDir, "patcher_work_${System.currentTimeMillis()}").apply { mkdirs() }
        val outputDir = context.getExternalFilesDir(null) ?: context.filesDir
        val outputApkFile = File(outputDir, "${source.packageName}-patched.apk")

        try {
            DiagnosticsLog.log(
                context,
                "PATCH",
                "start ${source.packageName} ${source.versionName} suffix=${packageSuffix ?: "none"} " +
                    "patches=${patchesToApply.joinToString { it.javaClass.simpleName }}"
            )
            _patchState.value = PatchState.Progress("Preparing", "Preparing ${source.label}...", 0.05f)

            val config = PatcherConfig(
                apkPath = source.file,
                outputPath = outputApkFile,
                tempDir = workDir,
                resourceDecodingEnabled = true,
                // Reuse one persistent key so re-patched APKs update in place.
                keystorePath = PatchSigningKey.keystore(context),
                keystorePassword = PatchSigningKey.PASSWORD,
                // Universal APKs carry every ABI; keep only the one this device uses.
                entryFilter = AbiFilter.forPrimaryAbi(Build.SUPPORTED_ABIS.firstOrNull()),
                packageSuffix = packageSuffix
            )

            val patcher = Patcher(config)

            val patchStartedAt = System.currentTimeMillis()
            val callback = object : Patcher.ProgressCallback {
                override fun onStepStarted(step: Patcher.PatchStep, message: String) {
                    DiagnosticsLog.log(
                        context,
                        "PATCH",
                        "step ${step.name} +${System.currentTimeMillis() - patchStartedAt}ms"
                    )
                    val progressFraction = when (step) {
                        Patcher.PatchStep.EXTRACTING -> 0.15f
                        Patcher.PatchStep.LOADING_BYTECODE -> 0.30f
                        Patcher.PatchStep.DECODING_RESOURCES -> 0.45f
                        Patcher.PatchStep.PATCHING -> 0.60f
                        Patcher.PatchStep.RENAMING -> 0.65f
                        Patcher.PatchStep.WRITING_BYTECODE -> 0.75f
                        Patcher.PatchStep.REBUILDING -> 0.85f
                        Patcher.PatchStep.ALIGNING -> 0.90f
                        Patcher.PatchStep.SIGNING -> 0.95f
                        Patcher.PatchStep.COMPLETE -> 1.0f
                    }
                    _patchState.value = PatchState.Progress(step.name, message, progressFraction)
                }

                override fun onPatchStarted(patchName: String, index: Int, total: Int) {
                    _patchState.value = PatchState.Progress("Patching ($index/$total)", "Applying: $patchName", 0.60f)
                }

                override fun onPatchCompleted(patchName: String) {
                    // Patch applied
                }

                override fun onPatchFailed(patchName: String, error: Throwable) {
                    Log.e(TAG, "Patch '$patchName' failed", error)
                    DiagnosticsLog.log(context, "PATCH", "failed $patchName: ${error.message}")
                }
            }

            val result = patcher.patch(patchesToApply, callback)

            // Brand the clone before reporting success: the label/icon are part
            // of the APK the user installs, and re-branding re-signs with the
            // same persistent key so future updates still match.
            result.outputApkOrNull?.let { output ->
                if (branding != null) {
                    _patchState.value = PatchState.Progress(
                        "Branding",
                        "Applying app name and icon...",
                        0.98f
                    )
                    val branded = AppBranding.apply(context, output, branding)
                    DiagnosticsLog.log(
                        context,
                        "PATCH",
                        "branding ${if (branded) "applied" else "skipped"} name=${branding.appName} icon=${branding.iconId}"
                    )
                }
            }

            when (result) {
                is PatcherResult.Success -> {
                    _patchState.value = PatchState.Completed(
                        outputFile = result.outputApk,
                        appliedCount = result.appliedPatches.size
                    )
                }
                is PatcherResult.PartialSuccess -> {
                    _patchState.value = PatchState.Completed(
                        outputFile = result.outputApk,
                        appliedCount = result.appliedPatches.size,
                        failedPatches = result.failedPatches.map { it.patchName }
                    )
                }
                is PatcherResult.Failure -> {
                    Log.e(TAG, "Patching failed", result.error)
                    _patchState.value = PatchState.Error(describeFailure(result.error))
                }
            }

            val appliedCount = when (result) {
                is PatcherResult.Success -> result.appliedPatches.size
                is PatcherResult.PartialSuccess -> result.appliedPatches.size
                is PatcherResult.Failure -> 0
            }
            val failedNames = (result as? PatcherResult.PartialSuccess)
                ?.failedPatches?.joinToString { it.patchName }.orEmpty()
            DiagnosticsLog.log(
                context,
                "PATCH",
                "finished applied=$appliedCount failed=$failedNames " +
                    "output=${result.outputApkOrNull?.name ?: "none"}"
            )

            // A failed run keeps the source APK for a cheap retry; a successful one
            // removes it unless the user prefers to keep it.
            if (result.outputApkOrNull != null && !SourcePreferences.keepAfterPatch(context)) {
                SourceApkStore.remove(context, source)
            }

            result
        } catch (cancellation: kotlin.coroutines.cancellation.CancellationException) {
            throw cancellation
        } catch (t: Throwable) {
            // Report instead of crashing — an OOM on a large APK lands here.
            Log.e(TAG, "Unexpected failure while patching", t)
            _patchState.value = PatchState.Error(describeFailure(t))
            PatcherResult.Failure(t, null)
        }
    }

    /**
     * Turns a failure into a message the user can act on.
     *
     * Out-of-memory is the most common failure when loading a multi-dex APK and
     * its raw message is not helpful, so it gets a dedicated explanation.
     */
    private fun describeFailure(error: Throwable): String {
        var current: Throwable? = error
        while (current != null) {
            if (current is OutOfMemoryError) {
                return "Not enough memory to patch this APK. Close other apps and " +
                    "try again, or use a smaller APK."
            }
            current = current.cause
        }
        return error.message ?: error.javaClass.simpleName
    }
}

