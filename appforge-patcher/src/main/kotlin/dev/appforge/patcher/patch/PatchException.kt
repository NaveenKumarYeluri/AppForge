/**
 * # Patch Exceptions
 *
 * Custom exception types thrown when something goes wrong during patch execution.
 *
 * These exceptions carry descriptive messages so developers can quickly diagnose
 * **what** failed and **why**, without having to dig through stack traces.
 *
 * ## Exception hierarchy
 * ```
 * Exception
 *  └─ PatchException              – general patch failure
 *      └─ FingerprintMatchException – a fingerprint couldn't locate its target method
 * ```
 */
package dev.appforge.patcher.patch

/**
 * General-purpose exception thrown when a patch fails to apply.
 *
 * Patches should throw this (or a subclass) from their `execute()` method whenever
 * they encounter an unrecoverable problem — for example, an unexpected bytecode
 * layout or a missing resource file.
 *
 * @param message Human-readable description of what went wrong.
 * @param cause   Optional underlying exception that triggered this failure.
 *
 * ### Example
 * ```kotlin
 * throw PatchException(
 *     "Expected 3 instructions in target method but found 7",
 *     cause = originalError
 * )
 * ```
 */
open class PatchException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Thrown when a [dev.appforge.patcher.fingerprint.MethodFingerprint] cannot find a
 * matching method inside the APK's bytecode.
 *
 * This usually means the target app version changed and the method signature or
 * opcode pattern no longer matches. The patch author should update the fingerprint.
 *
 * @param fingerprintName The simple name of the fingerprint class that failed.
 * @param details         Extra context (e.g., which part of the match failed).
 * @param cause           Optional underlying exception.
 *
 * ### Example
 * ```kotlin
 * throw FingerprintMatchException(
 *     fingerprintName = "VideoAdsFingerprint",
 *     details = "No method matched the expected opcode pattern [INVOKE_VIRTUAL, MOVE_RESULT]"
 * )
 * ```
 */
class FingerprintMatchException(
    fingerprintName: String,
    details: String? = null,
    cause: Throwable? = null
) : PatchException(
    buildString {
        append("Fingerprint \"$fingerprintName\" failed to find a matching method")
        if (details != null) {
            append(": $details")
        }
        append(". The target app may have been updated — please update the fingerprint.")
    },
    cause
)
