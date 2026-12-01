/**
 * # Patcher Result
 *
 * After the patcher finishes processing an APK, it returns a [PatcherResult] that
 * tells you **exactly** what happened: full success, partial success (some patches
 * failed but the APK is still usable), or total failure.
 *
 * ## Typical usage
 * ```kotlin
 * when (val result = patcher.run()) {
 *     is PatcherResult.Success        -> println("All ${result.appliedPatches.size} patches applied!")
 *     is PatcherResult.PartialSuccess -> println("${result.failedPatches.size} patches failed.")
 *     is PatcherResult.Failure        -> println("Patching failed: ${result.error.message}")
 * }
 * ```
 */
package dev.appforge.patcher

import java.io.File
import kotlin.time.Duration

/**
 * Sealed class representing the outcome of a patching session.
 *
 * Because this is a **sealed** class, the compiler knows every possible subtype at
 * compile time. That means a `when` expression over [PatcherResult] is exhaustive
 * — the compiler will warn you if you forget to handle a case.
 */
sealed class PatcherResult {

    // ── Helper properties ────────────────────────────────────────────────

    /**
     * `true` when every requested patch was applied without errors.
     *
     * [PartialSuccess] is intentionally **not** considered a full success because
     * some patches did fail; use [outputApkOrNull] if you still want the APK.
     */
    val isSuccess: Boolean
        get() = this is Success

    /**
     * Returns the output APK [File] if one was produced, or `null` on total failure.
     *
     * Both [Success] and [PartialSuccess] produce an APK, so this is a convenient
     * way to grab it without pattern-matching.
     */
    val outputApkOrNull: File?
        get() = when (this) {
            is Success        -> outputApk
            is PartialSuccess -> outputApk
            is Failure        -> null   // no APK was produced
        }

    // ── Subtypes ─────────────────────────────────────────────────────────

    /**
     * Every patch was applied successfully and the signed APK is ready.
     *
     * @property outputApk      Path to the final, signed, patched APK file.
     * @property appliedPatches Names of all patches that were applied (in order).
     * @property duration       Wall-clock time the entire patching process took.
     */
    data class Success(
        val outputApk: File,
        val appliedPatches: List<String>,
        val duration: Duration
    ) : PatcherResult()

    /**
     * Some patches were applied but one or more failed.
     *
     * The APK is still produced — the failed patches are simply skipped. This lets
     * users decide whether the partially-patched APK is acceptable.
     *
     * @property outputApk      Path to the final, signed, patched APK file.
     * @property appliedPatches Names of patches that succeeded.
     * @property failedPatches  Details about each patch that failed.
     * @property duration       Wall-clock time the entire patching process took.
     */
    data class PartialSuccess(
        val outputApk: File,
        val appliedPatches: List<String>,
        val failedPatches: List<PatchFailure>,
        val duration: Duration
    ) : PatcherResult()

    /**
     * The patching process failed catastrophically — no usable APK was produced.
     *
     * @property error         The root-cause exception.
     * @property failedAtPatch Name of the patch that was being executed when the
     *                         failure occurred, or `null` if the failure happened
     *                         outside of patch execution (e.g., during APK decoding).
     */
    data class Failure(
        val error: Throwable,
        val failedAtPatch: String? = null
    ) : PatcherResult()
}

/**
 * Describes a single patch that failed during a [PatcherResult.PartialSuccess] run.
 *
 * @property patchName Human-readable name of the patch (taken from [PatchMetadata]).
 * @property error     The exception the patch threw.
 */
data class PatchFailure(
    val patchName: String,
    val error: Throwable
)
