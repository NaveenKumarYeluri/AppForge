package dev.appforge.patches.youtube.clone

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.fingerprint.MethodFingerprint
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches

/**
 * Keeps a cloned YouTube build alive at startup.
 *
 * Primes (Google's performance/logging library) has a safety check that aborts
 * when lifecycle events arrive for a package it does not recognise. Cloning
 * changes the package name, so the check fires on the first activity destroy and
 * kills the process. Neutralising the check is enough for the clone to run; the
 * library is not required for playback.
 *
 * This is applied only when the Manager installs the build alongside the
 * original app.
 */
@PatchMetadata(
    name = "Standalone Compatibility",
    description = "Prevents the cloned build from being killed by Primes' " +
        "package-name lifecycle check.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true
)
class StandaloneCompatPatch : BytecodePatch(
    fingerprints = setOf(primesLifecycleFingerprint)
) {
    override fun execute(context: BytecodeContext) {
        val result = primesLifecycleFingerprint.result
            ?: throw PatchException("Primes lifecycle check was not found")

        val method = context.proxy(result.classDef)
            .findMutableMethod(result.method.name)
            ?: throw PatchException("Primes lifecycle method disappeared")

        method.replaceBodyWithReturnVoid()

        // A re-signed app is rejected by the real Play Services package verifier.
        // Point the bundled GMS client at microG/GmsCore instead; the AIDL
        // interface names stay untouched, only the host package changes.
        val redirected = context.replaceStringConstants { value ->
            if (value == GOOGLE_PLAY_SERVICES_PACKAGE) GMS_CORE_PACKAGE else value
        }
        if (redirected == 0) {
            throw PatchException("No Google Play Services package references were found")
        }
    }

    companion object {
        const val GOOGLE_PLAY_SERVICES_PACKAGE = "com.google.android.gms"
        const val GMS_CORE_PACKAGE = "app.revanced.android.gms"
        /**
         * The method that logs/throws when a lifecycle event arrives before the
         * application finished Primes initialisation. It contains the full error
         * message, which is stable even when the class is obfuscated.
         */
        val primesLifecycleFingerprint = MethodFingerprint(
            name = "PrimesLifecycleCheck",
            returnType = "V",
            strings = listOf(
                "Primes did not observe lifecycle events in the expected order. " +
                    "%s is not initializing in Application#onCreate"
            )
        )
    }
}
