package dev.appforge.patches.youtube.clone

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.fingerprint.MethodFingerprint
import dev.appforge.patcher.patch.BytecodePatch
import dev.appforge.patcher.patch.CompatiblePackage
import dev.appforge.patcher.patch.PatchException
import dev.appforge.patcher.patch.PatchMetadata
import dev.appforge.patches.youtube.YouTubePatches

/**
 * Makes a cloned YouTube build behave like a known installation at startup.
 *
 * Three things break when the package is renamed and re-signed:
 * 1. Primes keeps an allow-list of Google app packages and aborts when its own
 *    package is missing.
 * 2. The bundled Play Services client points at `com.google.android.gms`, which
 *    rejects the unknown signature.
 * 3. Play Services availability checks report error 9 for microG's signature.
 *
 * The patch adds the clone to the Primes allow-list, redirects GMS references to
 * microG, and relaxes the availability/service checks. It is applied only when
 * the Manager installs alongside the original app.
 */
@PatchMetadata(
    name = "Standalone Compatibility",
    description = "Allows the cloned build to initialise Primes and use microG " +
        "instead of Play Services.",
    compatiblePackages = [
        CompatiblePackage(
            packageName = YouTubePatches.PACKAGE_NAME,
            versions = [YouTubePatches.VERSION_21_23, YouTubePatches.TARGET_VERSION]
        )
    ],
    enabled = true
)
class StandaloneCompatPatch : BytecodePatch(
    fingerprints = setOf(primesLifecycleFingerprint)
) {
    override fun execute(context: BytecodeContext) {
        // Keep this as a safety net on versions where the allow-list anchor moves.
        val result = primesLifecycleFingerprint.result
            ?: throw PatchException("Primes lifecycle check was not found")
        context.proxy(result.classDef)
            .findMutableMethod(result.method.name)
            ?.replaceBodyWithReturnVoid()

        addCloneToPrimesAllowList(context)

        val redirected = context.replaceStringConstants { value ->
            redirectGmsReference(value)
        }
        if (redirected == 0) {
            throw PatchException("No Google Play Services references were found")
        }

        val relaxed = relaxPlayServicesChecks(context)

        // YouTube's bundled GMS client can still post a "Google Play services
        // is missing" notification that opens the Play Store. MicroG users
        // must never be sent there. Done even when the availability hooks could
        // not be located on a newer version.
        suppressPlayServicesNotifications(context)
    }

    /**
     * Adds the clone package to Primes' list of known Google app packages.
     *
     * @return `true` when the package constant was found and rewritten.
     */
    private fun addCloneToPrimesAllowList(context: BytecodeContext): Boolean {
        val classDef = context.findClassByType("Lyhf;") ?: return false
        val mutableClass = context.proxy(classDef)
        val method = (mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods)
            .firstOrNull {
                it.name == "a" &&
                    it.returnType == "Z" &&
                    it.original.parameterTypes.isEmpty()
            } ?: return false
        val implementation = method.implementation ?: return false

        var replaced = 0
        implementation.instructions.forEachIndexed { index, instruction ->
            val reference = (instruction as? ReferenceInstruction)?.reference
                as? StringReference ?: return@forEachIndexed
            if (reference.string != YouTubePatches.PACKAGE_NAME) return@forEachIndexed

            val register = (instruction as? OneRegisterInstruction)?.registerA
                ?: return@forEachIndexed
            method.replaceInstruction(
                index,
                BuilderInstruction31c(
                    Opcode.CONST_STRING_JUMBO,
                    register,
                    ImmutableStringReference(CLONE_PACKAGE)
                )
            )
            replaced++
        }
        return replaced > 0
    }

    /**
     * Redirects GMS **authorities and content URIs** to microG while leaving
     * service actions and AIDL class names untouched. Actions such as
     * `com.google.android.gms.phenotype.service.START` are registered verbatim by
     * microG, so renaming them would break the connection.
     */
    private fun redirectGmsReference(value: String): String {
        if (value == "com.google") return "app.revanced"
        if (value == GOOGLE_PLAY_SERVICES_PACKAGE) return GMS_CORE_PACKAGE
        if (value in GMS_AUTHORITIES) {
            return value.replaceFirst("com.google", "app.revanced")
        }
        if (value.startsWith("content://")) {
            val rest = value.removePrefix("content://")
            val authority = rest.substringBefore('/')
            if (authority in GMS_AUTHORITIES) {
                return "content://" +
                    authority.replaceFirst("com.google", "app.revanced") +
                    rest.removePrefix(authority)
            }
        }
        return value
    }

    private fun methodContainsString(method: Method, value: String): Boolean {
        val implementation = method.implementation ?: return false
        return implementation.instructions.any { instruction ->
            val reference = (instruction as? ReferenceInstruction)?.reference
            reference is StringReference && reference.string == value
        }
    }

    internal fun relaxPlayServicesChecks(context: BytecodeContext): Int {
        // Locate the bundled GMS availability helper by its stable log strings
        // rather than a version-specific obfuscated class name.
        val availabilityClass = context.classes.firstOrNull { classDef ->
            classDef.methods.any { method ->
                methodContainsString(method, "Google Play services is missing.")
            }
        } ?: context.classes.firstOrNull { classDef ->
            classDef.methods.any { method ->
                methodContainsString(
                    method,
                    " requires Google Play services, but they are missing."
                )
            }
        } ?: return 0

        val mutableClass = context.proxy(availabilityClass)
        var patched = 0
        val methods = mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods
        for (method in methods) {
            val parameters = method.original.parameterTypes
            if (parameters.isEmpty() ||
                parameters.first() != "Landroid/content/Context;"
            ) {
                continue
            }
            when {
                method.returnType == "I" &&
                    (parameters.size == 1 ||
                        (parameters.size == 2 && parameters[1] == "I")) -> {
                    method.replaceBodyWithInt(0)
                    patched++
                }
                method.returnType == "Z" && parameters.size == 1 -> {
                    method.replaceBodyWithBoolean(true)
                    patched++
                }
                method.returnType == "V" &&
                    parameters.size == 2 && parameters[1] == "I" -> {
                    method.replaceBodyWithReturnVoid()
                    patched++
                }
            }
        }
        return patched
    }

    /**
     * Suppresses the Play-services-missing notification built by YouTube's
     * bundled GMS client. The notification opens the Play Store, which is wrong
     * for a clone that is served by microG.
     *
     * Every void method referencing the stable notification channel id
     * `com.google.android.gms.availability` is neutralized.
     */
    internal fun suppressPlayServicesNotifications(context: BytecodeContext): Int {
        var patched = 0
        for (classDef in context.classes.toList()) {
            val targets = classDef.methods.filter { method ->
                method.returnType == "V" &&
                    methodContainsString(method, "com.google.android.gms.availability")
            }
            if (targets.isEmpty()) continue
            val mutableClass = context.proxy(classDef)
            val allMethods =
                mutableClass.mutableDirectMethods + mutableClass.mutableVirtualMethods
            for (target in targets) {
                val method = allMethods.firstOrNull { it.original == target } ?: continue
                method.replaceBodyWithReturnVoid()
                patched++
            }
        }
        return patched
    }

    companion object {
        const val GOOGLE_PLAY_SERVICES_PACKAGE = "com.google.android.gms"
        const val GMS_CORE_PACKAGE = "app.revanced.android.gms"
        const val CLONE_PACKAGE = "${YouTubePatches.PACKAGE_NAME}.appforge"

        /** GMS provider authorities that microG exposes under its own package. */
        val GMS_AUTHORITIES = setOf(
            "com.google.android.gms.chimera",
            "com.google.android.gms.phenotype",
            "com.google.android.gms.fonts",
            "com.google.android.gms.fileprovider",
            "com.google.android.gms.auth.accounts",
            "com.google.android.gsf.gservices",
            "com.google.settings",
            "com.google.subscribedfeeds"
        )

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
