package dev.appforge.patcher.fingerprint

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import dev.appforge.patcher.bytecode.BytecodeContext
import dev.appforge.patcher.patch.FingerprintMatchException
import dev.appforge.patcher.patch.PatchException

/**
 * A **method fingerprint** — a set of criteria used to locate a specific method
 * inside a potentially obfuscated APK.
 *
 * Android app updates frequently rename classes and methods (via ProGuard / R8),
 * so patches cannot rely on hardcoded names like `com.example.Foo.bar`. Instead,
 * a fingerprint describes *what the method looks like* — its return type, access
 * flags, parameter list, opcode pattern, and string constants — so the patcher can
 * find it regardless of its current name.
 *
 * **All specified criteria use AND logic**: a method must satisfy every non-null
 * criterion to be considered a match. Criteria left as `null` are ignored (wildcard).
 *
 * ## Quick start — creating a fingerprint
 *
 * ```kotlin
 * // Using the DSL builder (recommended)
 * val myFingerprint = MethodFingerprint.build {
 *     returnType("V")                       // void
 *     accessFlags(AccessFlags.PUBLIC.value or AccessFlags.FINAL.value)
 *     parameters("I", "Ljava/lang/String;") // int, String
 *     opcodes(Opcode.CONST_STRING, Opcode.INVOKE_VIRTUAL, Opcode.RETURN_VOID)
 *     strings("streaming_url", "playback")
 *     customFilter { method, classDef ->
 *         classDef.type.contains("Player")
 *     }
 * }
 * ```
 *
 * ```kotlin
 * // Using the constructor directly
 * val myFingerprint = MethodFingerprint(
 *     returnType  = "V",
 *     accessFlags = AccessFlags.PUBLIC.value,
 *     parameters  = listOf("I"),
 *     opcodes     = listOf(Opcode.CONST_STRING, Opcode.RETURN_VOID),
 *     strings     = listOf("ads_url"),
 * )
 * ```
 *
 * ## Resolving a fingerprint
 *
 * ```kotlin
 * if (myFingerprint.resolve(bytecodeContext)) {
 *     val result = myFingerprint.resultOrThrow
 *     println("Found: ${result.methodSignature}")
 * }
 * ```
 *
 * @property returnType     Expected Smali return type (e.g. `"V"`, `"Z"`,
 *     `"Ljava/lang/String;"`). `null` to match any return type.
 * @property accessFlags    Expected access flag bitmask (e.g.
 *     `AccessFlags.PUBLIC.value or AccessFlags.STATIC.value`). `null` to skip
 *     this check.
 * @property parameters     Expected parameter types **in order**. `null` to match
 *     any parameter list.
 * @property opcodes        Contiguous opcode sequence that must appear somewhere
 *     inside the method's instruction list. `null` to skip this check.
 * @property strings        String constants that must all appear as
 *     `const-string` operands in the method. `null` to skip this check.
 * @property customFilter   An arbitrary predicate for advanced matching logic
 *     that cannot be expressed with the other fields. `null` to skip.
 */
open class MethodFingerprint(
    val returnType: String? = null,
    val accessFlags: Int? = null,
    val parameters: List<String>? = null,
    val opcodes: List<Opcode>? = null,
    val strings: List<String>? = null,
    val customFilter: ((Method, ClassDef) -> Boolean)? = null
) {

    // ──────────────────────────────────────────────────────────────
    //  Result
    // ──────────────────────────────────────────────────────────────

    /**
     * The match result, or `null` if [resolve] has not been called yet or
     * no match was found.
     */
    var result: FingerprintResult? = null
        private set

    /**
     * Returns the [FingerprintResult] or throws a descriptive
     * [FingerprintMatchException] explaining which criteria were used.
     *
     * Use this inside a patch when you **expect** the fingerprint to match:
     * ```kotlin
     * val matched = myFingerprint.resultOrThrow
     * ```
     *
     * @throws FingerprintMatchException if [result] is `null`.
     */
    val resultOrThrow: FingerprintResult
        get() = result ?: throw FingerprintMatchException(
            fingerprintName = this::class.simpleName ?: "MethodFingerprint",
            details = toString()
        )

    // ──────────────────────────────────────────────────────────────
    //  Resolve — the main scanning entry point
    // ──────────────────────────────────────────────────────────────

    /**
     * Scans every class and method in [context] to find the first method that
     * matches **all** specified fingerprint criteria.
     *
     * On the first match the [result] property is populated and the function
     * returns `true`. If no method matches, [result] stays `null` and the
     * function returns `false`.
     *
     * **Performance note**: criteria are checked in cheapest-first order so
     * that mismatches short-circuit as early as possible.
     *
     * @param context The bytecode context containing all DEX classes to scan.
     * @return `true` if a matching method was found, `false` otherwise.
     */
    fun resolve(context: BytecodeContext): Boolean {
        // Iterate over every class loaded from the APK's DEX files.
        for (classDef in context.classes) {
            // Iterate over every method declared in this class.
            // We check both direct methods (static, private, constructors)
            // and virtual methods (public, protected, package-private instance methods).
            for (method in classDef.methods) {

                // ── Short-circuit checks (cheapest first) ───────────

                // 1. Return type — simple string comparison, very cheap.
                if (!matchesReturnType(method)) continue

                // 2. Access flags — bitwise comparison, very cheap.
                if (!matchesAccessFlags(method)) continue

                // 3. Parameter types — list comparison, cheap.
                if (!matchesParameters(method)) continue

                // 4. String constants — requires iterating instructions.
                if (!matchesStrings(method)) continue

                // 5. Opcode pattern — sliding window over instructions.
                val opcodeMatchRange = matchesOpcodes(method)
                if (opcodes != null && opcodeMatchRange == null) continue

                // 6. Custom filter — arbitrary user logic, run last.
                if (!matchesCustomFilter(method, classDef)) continue

                // ── All criteria passed — we have a match! ──────────
                val (patternStart, patternEnd) = opcodeMatchRange ?: (-1 to -1)

                result = FingerprintResult(
                    classDef = classDef,
                    method = method,
                    patternScanStartIndex = patternStart,
                    patternScanEndIndex = patternEnd
                )
                return true
            }
        }

        // No method in any class satisfied all criteria.
        return false
    }

    // ──────────────────────────────────────────────────────────────
    //  Private matching helpers
    // ──────────────────────────────────────────────────────────────

    /**
     * Checks whether [method]'s return type matches the fingerprint's
     * [returnType]. Returns `true` if [returnType] is `null` (wildcard).
     */
    private fun matchesReturnType(method: Method): Boolean {
        // null means "don't care" — treat it as a wildcard.
        return returnType == null || method.returnType == returnType
    }

    /**
     * Checks whether [method]'s access flags exactly equal the fingerprint's
     * [accessFlags]. Returns `true` if [accessFlags] is `null` (wildcard).
     *
     * We compare the full bitmask so that `public static` does not match a
     * method that is only `public`.
     */
    private fun matchesAccessFlags(method: Method): Boolean {
        // null means "don't care" — treat it as a wildcard.
        return accessFlags == null || method.accessFlags == accessFlags
    }

    /**
     * Checks whether [method]'s parameter types match the fingerprint's
     * [parameters] list in exact order. Returns `true` if [parameters] is
     * `null` (wildcard).
     */
    private fun matchesParameters(method: Method): Boolean {
        // null means "don't care" — treat it as a wildcard.
        if (parameters == null) return true

        val methodParams = method.parameterTypes
        // Quick size check before comparing each element.
        if (methodParams.size != parameters.size) return false

        // Compare each parameter type in order.
        return methodParams.zip(parameters).all { (actual, expected) ->
            actual == expected
        }
    }

    /**
     * Checks whether **all** fingerprint [strings] appear as `const-string`
     * operands somewhere in [method]'s instruction list.
     *
     * Returns `true` if [strings] is `null` (wildcard) or if the method
     * contains every required string.
     *
     * ### Algorithm
     * 1. Collect all string constants referenced by the method into a set.
     * 2. Check that every fingerprint string is present in that set.
     *
     * We build a set instead of searching one-by-one so that methods with
     * many instructions are only scanned once, regardless of how many strings
     * the fingerprint requires.
     */
    private fun matchesStrings(method: Method): Boolean {
        // null means "don't care" — treat it as a wildcard.
        if (strings == null) return true

        // Methods without an implementation (abstract / native) have no
        // instructions to scan, so they cannot contain any strings.
        val implementation = method.implementation ?: return false

        // Step 1: Walk every instruction and collect referenced string values.
        //   - Only instructions that implement ReferenceInstruction can hold
        //     a reference operand.
        //   - Among those, only references of type StringReference are string
        //     constants (from const-string and const-string/jumbo opcodes).
        val methodStrings: Set<String> = buildSet {
            for (instruction in implementation.instructions) {
                if (instruction is ReferenceInstruction) {
                    val reference = instruction.reference
                    if (reference is StringReference) {
                        add(reference.string)
                    }
                }
            }
        }

        // Step 2: Verify that every fingerprint string exists in the method.
        return strings.all { requiredString -> requiredString in methodStrings }
    }

    /**
     * Searches for the fingerprint's [opcodes] as a **contiguous subsequence**
     * within [method]'s instruction list.
     *
     * @return A [Pair] of `(startIndex, endIndex)` (both inclusive) if found,
     *     or `null` if the sequence is not present. Also returns `null` when
     *     [opcodes] is `null` (wildcard) — but the caller handles that case.
     *
     * ### Algorithm — Sliding window
     *
     * Given a method with instructions `[A, B, C, D, E]` and a fingerprint
     * opcode pattern `[C, D]`, the algorithm slides a window of size 2 across
     * the instruction list:
     *
     * ```
     * Window 0: [A, B] → no match
     * Window 1: [B, C] → no match
     * Window 2: [C, D] → MATCH at indices 2..3
     * ```
     *
     * This is essentially the "substring search" problem applied to opcodes.
     */
    private fun matchesOpcodes(method: Method): Pair<Int, Int>? {
        // null means "don't care" — caller should treat a null return
        // as "not applicable" rather than "no match".
        if (opcodes == null) return null

        // Abstract and native methods have no instruction body.
        val implementation = method.implementation ?: return null

        // Materialise the instruction list so we can index into it.
        val instructions: List<Instruction> = implementation.instructions.toList()
        val patternSize = opcodes.size

        // Edge case: if the pattern is empty, it trivially matches at index 0.
        if (patternSize == 0) return 0 to -1

        // Edge case: the method has fewer instructions than the pattern —
        // no possible window can contain the full pattern.
        if (instructions.size < patternSize) return null

        // Slide a window of `patternSize` across the instruction list.
        // `windowStart` is the index of the first instruction in the current window.
        val lastPossibleStart = instructions.size - patternSize
        for (windowStart in 0..lastPossibleStart) {

            // Check every opcode in the pattern against the corresponding
            // instruction in the current window.
            var matched = true
            for (offset in opcodes.indices) {
                if (instructions[windowStart + offset].opcode != opcodes[offset]) {
                    // Mismatch — break out of the inner loop immediately.
                    matched = false
                    break
                }
            }

            if (matched) {
                // The entire pattern was found starting at `windowStart`.
                val windowEnd = windowStart + patternSize - 1
                return windowStart to windowEnd
            }
        }

        // No window matched — the pattern is not in this method.
        return null
    }

    /**
     * Runs the fingerprint's [customFilter] predicate against [method] and
     * [classDef]. Returns `true` if [customFilter] is `null` (wildcard).
     */
    private fun matchesCustomFilter(method: Method, classDef: ClassDef): Boolean {
        // null means "don't care" — treat it as a wildcard.
        return customFilter == null || customFilter.invoke(method, classDef)
    }

    // ──────────────────────────────────────────────────────────────
    //  Companion — DSL builder
    // ──────────────────────────────────────────────────────────────

    companion object {
        /**
         * DSL builder for creating fingerprints in a clean, readable way.
         *
         * ```kotlin
         * val fp = MethodFingerprint.build {
         *     returnType("Z")
         *     strings("ad_url", "tracking")
         *     opcodes(Opcode.CONST_4, Opcode.RETURN)
         * }
         * ```
         *
         * @param block Configuration block applied to a [FingerprintBuilder].
         * @return A fully configured [MethodFingerprint].
         */
        fun build(block: FingerprintBuilder.() -> Unit): MethodFingerprint {
            return FingerprintBuilder().apply(block).build()
        }
    }

    // ──────────────────────────────────────────────────────────────
    //  toString — useful for debugging and error messages
    // ──────────────────────────────────────────────────────────────

    override fun toString(): String = buildString {
        append("MethodFingerprint(")
        val parts = mutableListOf<String>()
        returnType?.let { parts += "returnType=$it" }
        accessFlags?.let { parts += "accessFlags=$it" }
        parameters?.let { parts += "parameters=$it" }
        opcodes?.let { parts += "opcodes=[${it.joinToString()}] (${it.size} ops)" }
        strings?.let { parts += "strings=$it" }
        customFilter?.let { parts += "customFilter=<present>" }
        append(parts.joinToString(", "))
        append(")")
    }
}

// ══════════════════════════════════════════════════════════════════
//  FingerprintBuilder — fluent DSL for building MethodFingerprint
// ══════════════════════════════════════════════════════════════════

/**
 * A fluent builder for constructing [MethodFingerprint] instances using a
 * DSL-style syntax.
 *
 * This builder is not typically used directly — prefer [MethodFingerprint.build]:
 *
 * ```kotlin
 * val fp = MethodFingerprint.build {
 *     returnType("V")
 *     accessFlags(AccessFlags.PUBLIC.value or AccessFlags.FINAL.value)
 *     parameters("I", "Ljava/lang/String;")
 *     opcodes(Opcode.CONST_STRING, Opcode.INVOKE_VIRTUAL)
 *     strings("stream_url")
 *     customFilter { method, classDef -> classDef.type.contains("Player") }
 * }
 * ```
 */
class FingerprintBuilder {

    // Internal mutable state — each field starts as null (wildcard).
    private var returnType: String? = null
    private var accessFlags: Int? = null
    private var parameters: List<String>? = null
    private var opcodes: List<Opcode>? = null
    private var strings: List<String>? = null
    private var customFilter: ((Method, ClassDef) -> Boolean)? = null

    /**
     * Sets the expected Smali return type.
     *
     * Common values:
     * - `"V"` — void
     * - `"Z"` — boolean
     * - `"I"` — int
     * - `"J"` — long
     * - `"Ljava/lang/String;"` — String
     *
     * @param type The Smali type descriptor.
     * @return This builder for chaining.
     */
    fun returnType(type: String): FingerprintBuilder = apply {
        this.returnType = type
    }

    /**
     * Sets the expected access flags as a bitmask.
     *
     * Use the dexlib2 `AccessFlags` enum to compose:
     * ```kotlin
     * accessFlags(AccessFlags.PUBLIC.value or AccessFlags.STATIC.value)
     * ```
     *
     * @param flags Combined access flag bitmask.
     * @return This builder for chaining.
     */
    fun accessFlags(flags: Int): FingerprintBuilder = apply {
        this.accessFlags = flags
    }

    /**
     * Sets the expected parameter types in order.
     *
     * Example:
     * ```kotlin
     * parameters("I", "Ljava/lang/String;", "Z")
     * // matches method(int, String, boolean)
     * ```
     *
     * @param types Smali type descriptors for each parameter, in order.
     * @return This builder for chaining.
     */
    fun parameters(vararg types: String): FingerprintBuilder = apply {
        this.parameters = types.toList()
    }

    /**
     * Sets the expected parameter types from a pre-built list.
     *
     * @param types List of Smali type descriptors for each parameter.
     * @return This builder for chaining.
     */
    fun parameters(types: List<String>): FingerprintBuilder = apply {
        this.parameters = types
    }

    /**
     * Sets the opcode pattern to search for within the method body.
     *
     * The pattern must appear as a **contiguous** sequence of opcodes
     * somewhere in the method's instruction list.
     *
     * ```kotlin
     * opcodes(Opcode.CONST_STRING, Opcode.INVOKE_VIRTUAL, Opcode.RETURN_VOID)
     * ```
     *
     * @param opcodeList Opcodes in order.
     * @return This builder for chaining.
     */
    fun opcodes(vararg opcodeList: Opcode): FingerprintBuilder = apply {
        this.opcodes = opcodeList.toList()
    }

    /**
     * Sets the opcode pattern from a pre-built list.
     *
     * @param opcodeList List of opcodes in order.
     * @return This builder for chaining.
     */
    fun opcodes(opcodeList: List<Opcode>): FingerprintBuilder = apply {
        this.opcodes = opcodeList
    }

    /**
     * Sets the string constants that must appear in the method body.
     *
     * Every listed string must be referenced by a `const-string` (or
     * `const-string/jumbo`) instruction in the method. Order does not matter.
     *
     * ```kotlin
     * strings("ad_url", "tracking_pixel", "interstitial")
     * ```
     *
     * @param stringList Required string constants.
     * @return This builder for chaining.
     */
    fun strings(vararg stringList: String): FingerprintBuilder = apply {
        this.strings = stringList.toList()
    }

    /**
     * Sets the string constants from a pre-built list.
     *
     * @param stringList List of required string constants.
     * @return This builder for chaining.
     */
    fun strings(stringList: List<String>): FingerprintBuilder = apply {
        this.strings = stringList
    }

    /**
     * Sets an arbitrary custom filter predicate for advanced matching.
     *
     * The predicate receives the candidate [Method] and its enclosing
     * [ClassDef] and must return `true` for a match.
     *
     * ```kotlin
     * customFilter { method, classDef ->
     *     classDef.type.contains("Player") && method.name.length < 5
     * }
     * ```
     *
     * @param predicate The custom matching function.
     * @return This builder for chaining.
     */
    fun customFilter(predicate: (Method, ClassDef) -> Boolean): FingerprintBuilder = apply {
        this.customFilter = predicate
    }

    /**
     * Builds the [MethodFingerprint] from the currently configured criteria.
     *
     * Any criterion left unset will act as a wildcard (matches everything).
     *
     * @return A new [MethodFingerprint] instance.
     */
    fun build(): MethodFingerprint = MethodFingerprint(
        returnType = returnType,
        accessFlags = accessFlags,
        parameters = parameters,
        opcodes = opcodes,
        strings = strings,
        customFilter = customFilter
    )
}
