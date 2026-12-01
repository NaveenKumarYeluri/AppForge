/**
 * # BytecodePatch — Abstract Base for DEX Bytecode Modifications
 *
 * Extend this class when your patch needs to modify **Dalvik bytecode** — that is,
 * the compiled Java/Kotlin code inside an APK's `classes.dex` files.
 *
 * ## What it does for you
 * 1. **Fingerprint resolution** — Before your `execute(context)` method is called,
 *    every [MethodFingerprint] you declare in [fingerprints] is automatically
 *    resolved against the APK's bytecode. This means you can immediately use
 *    `fingerprint.result` to access the matched method.
 * 2. **Context injection** — The patcher sets [context] so you have full access to
 *    all DEX classes and methods without any boilerplate.
 *
 * ## Minimal example
 * ```kotlin
 * @PatchMetadata(
 *     name = "Remove Video Ads",
 *     description = "Skips all in-stream video advertisements."
 * )
 * class RemoveVideoAdsPatch : BytecodePatch(
 *     fingerprints = setOf(ShowAdFingerprint)
 * ) {
 *     override fun execute(context: BytecodeContext) {
 *         val method = ShowAdFingerprint.result!!.mutableMethod
 *         // Replace the first instruction with a return-void
 *         method.replaceInstruction(0, "return-void")
 *     }
 * }
 * ```
 */
package dev.appforge.patcher.patch

import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Abstract base class for patches that modify **DEX bytecode**.
 *
 * Subclasses must override [execute] (the one that receives a [BytecodeContext]).
 * The no-arg [execute] inherited from [Patch] is already implemented: it resolves
 * fingerprints and then delegates to your implementation.
 *
 * @param fingerprints Set of [MethodFingerprint]s that should be resolved against
 *                      the APK's classes **before** [execute] runs. Fingerprints let
 *                      you locate specific methods by their signature, opcode pattern,
 *                      or string references — even when obfuscation renames them.
 *                      Pass an empty set (the default) if your patch locates methods
 *                      on its own.
 */
abstract class BytecodePatch(
    val fingerprints: Set<MethodFingerprint> = emptySet()
) : Patch {

    /**
     * The bytecode context for the APK being patched.
     *
     * This is set by the patcher **before** [execute] is called. It gives you access
     * to every class and method in the APK's DEX files, and provides helpers for
     * common operations like finding classes, proxying methods, and adding new code.
     *
     * > **Note for beginners:** `lateinit` means this property isn't assigned at
     * > construction time — the patcher fills it in later. If you try to read it
     * > before the patcher sets it, you'll get an `UninitializedPropertyAccessException`.
     */
    lateinit var context: BytecodeContext

    /**
     * Implement this to apply your bytecode modifications.
     *
     * By the time this method is called:
     * - [context] has been set and is ready to use.
     * - Every fingerprint in [fingerprints] has been resolved (or has thrown a
     *   [FingerprintMatchException] if no match was found).
     *
     * @param context The [BytecodeContext] providing access to all DEX classes.
     * @throws PatchException if the patch cannot be applied.
     */
    abstract fun execute(context: BytecodeContext)

    /**
     * Internal entry point called by the patcher. You should **not** override this;
     * override [execute(BytecodeContext)] instead.
     *
     * This method:
     * 1. Resolves every fingerprint in [fingerprints] against the current [context].
     * 2. Calls your [execute(BytecodeContext)] implementation.
     */
    override fun execute() {
        // Step 1: Resolve all fingerprints so patches can use their results.
        // Each fingerprint scans the DEX classes to find the method matching its
        // criteria (return type, parameter types, opcode pattern, etc.).
        fingerprints.forEach { fingerprint ->
            fingerprint.resolve(context)
        }

        // Step 2: Hand control to the patch author's implementation.
        execute(context)
    }
}
