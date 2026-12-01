/**
 * # SmaliCompiler — Compile Smali Text into DEX Instructions at Runtime
 *
 * Writing patches by manually constructing [BuilderInstruction] objects is tedious and
 * error-prone. This class lets you write Smali assembly as a **String** and get back
 * a list of [BuilderInstruction]s ready to be inserted into a method.
 *
 * ## Supported instructions (initial implementation)
 * This is a **simplified** parser that covers the instructions most frequently used in
 * patches. A full Smali parser (using the `smali` library) can be plugged in later for
 * 100% instruction coverage.
 *
 * | Smali syntax                                         | Example                                              |
 * |------------------------------------------------------|------------------------------------------------------|
 * | `const/4 vX, #Y`                                    | `const/4 v0, 0x1`                                    |
 * | `const-string vX, "string"`                          | `const-string v0, "hello"`                            |
 * | `return vX`                                          | `return v0`                                          |
 * | `return-void`                                        | `return-void`                                        |
 * | `invoke-virtual {vA, vB, …}, Lclass;->method(…)R`   | `invoke-virtual {v0, v1}, Ljava/io/PrintStream;->println(Ljava/lang/String;)V` |
 *
 * ## Example usage in a patch
 * ```kotlin
 * val compiler = SmaliCompiler()
 * val instructions = compiler.compile("""
 *     const/4 v0, 0x0
 *     return v0
 * """.trimIndent())
 *
 * // Insert at the top of a method to make it always return false
 * mutableMethod.implementation!!.addInstructions(0, instructions)
 * ```
 *
 * > **Future enhancement:** Integrate the full `com.android.tools.smali:smali` parser
 * > so that _any_ valid Smali instruction is supported, including labels, try-catch
 * > blocks, and packed-switch tables.
 */
package dev.appforge.patcher.bytecode

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference

/**
 * Compiles Smali assembly text into dexlib2 [BuilderInstruction] objects.
 *
 * This is a lightweight, self-contained compiler for the most common instructions.
 * For full Smali support, consider delegating to the `smali` library's parser.
 *
 * Thread-safe: this class holds no mutable state and can be shared freely.
 */
class SmaliCompiler {

    // ── Regex patterns for parsing ────────────────────────────────────────────

    companion object {
        /**
         * Matches `const/4 vN, 0xH` or `const/4 vN, N` (decimal or hex literal).
         *
         * Groups: 1 = register number, 2 = literal value (possibly with `0x` prefix).
         *
         * Examples:
         *   - `const/4 v0, 0x1`
         *   - `const/4 v3, -1`
         */
        private val CONST_4_REGEX = Regex(
            """const/4\s+v(\d+)\s*,\s*(-?(?:0x[\da-fA-F]+|\d+))"""
        )

        /**
         * Matches `const-string vN, "some string"`.
         *
         * Groups: 1 = register number, 2 = string content (without quotes).
         *
         * Example: `const-string v0, "Hello, world!"`
         */
        private val CONST_STRING_REGEX = Regex(
            """const-string\s+v(\d+)\s*,\s*"((?:[^"\\]|\\.)*)""""
        )

        /**
         * Matches `return vN`.
         *
         * Groups: 1 = register number.
         *
         * Example: `return v0`
         */
        private val RETURN_REGEX = Regex(
            """return\s+v(\d+)"""
        )

        /**
         * Matches `return-void` (no operands).
         */
        private val RETURN_VOID_REGEX = Regex(
            """return-void"""
        )

        /**
         * Matches `invoke-virtual {vA, vB, ...}, Lclass;->methodName(paramTypes)returnType`.
         *
         * Groups:
         *   1 = register list (e.g., "v0, v1, v2")
         *   2 = defining class (e.g., "Ljava/io/PrintStream;")
         *   3 = method name (e.g., "println")
         *   4 = parameter type string (e.g., "Ljava/lang/String;")
         *   5 = return type (e.g., "V")
         *
         * Example: `invoke-virtual {v0, v1}, Ljava/io/PrintStream;->println(Ljava/lang/String;)V`
         */
        private val INVOKE_VIRTUAL_REGEX = Regex(
            """invoke-virtual\s+\{([^}]*)}\s*,\s*(L[^;]+;)->(\w+)\(([^)]*)\)(\S+)"""
        )
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Compiles a multi-line block of Smali instructions into [BuilderInstruction]s.
     *
     * Each non-blank, non-comment line is parsed as a single instruction. Lines that
     * start with `#` are treated as comments and skipped.
     *
     * ### Example
     * ```kotlin
     * val instructions = SmaliCompiler().compile("""
     *     # Set v0 to false
     *     const/4 v0, 0x0
     *     return v0
     * """.trimIndent())
     * ```
     *
     * @param smaliCode One or more lines of Smali assembly.
     * @return A list of [BuilderInstruction]s in the same order as the source lines.
     * @throws SmaliCompileException if a line cannot be parsed.
     */
    fun compile(smaliCode: String): List<BuilderInstruction> {
        return smaliCode
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("#") }  // skip blanks & comments
            .mapIndexed { lineNumber, line -> parseLine(line, lineNumber + 1) }
    }

    // ── Private parsing ───────────────────────────────────────────────────────

    /**
     * Parses a single line of Smali into a [BuilderInstruction].
     *
     * The line is matched against known patterns in priority order. The first match wins.
     *
     * @param line       The trimmed Smali line to parse.
     * @param lineNumber 1-based line number (for error messages).
     * @return The parsed [BuilderInstruction].
     * @throws SmaliCompileException if the line doesn't match any known pattern.
     */
    private fun parseLine(line: String, lineNumber: Int): BuilderInstruction {
        // Try each pattern in order — return as soon as one matches.

        // ── const/4 ─────────────────────────────────────────────────────
        CONST_4_REGEX.matchEntire(line)?.let { match ->
            val register = match.groupValues[1].toInt()
            val value = parseIntLiteral(match.groupValues[2])
            return buildConst4(register, value)
        }

        // ── const-string ────────────────────────────────────────────────
        CONST_STRING_REGEX.matchEntire(line)?.let { match ->
            val register = match.groupValues[1].toInt()
            // Unescape basic escape sequences (\\, \", \n, \t)
            val value = unescapeSmaliString(match.groupValues[2])
            return buildConstString(register, value)
        }

        // ── return-void (must check before "return" to avoid partial match) ──
        RETURN_VOID_REGEX.matchEntire(line)?.let {
            return buildReturnVoid()
        }

        // ── return ──────────────────────────────────────────────────────
        RETURN_REGEX.matchEntire(line)?.let { match ->
            val register = match.groupValues[1].toInt()
            return buildReturn(register)
        }

        // ── invoke-virtual ──────────────────────────────────────────────
        INVOKE_VIRTUAL_REGEX.matchEntire(line)?.let { match ->
            val registers = parseRegisterList(match.groupValues[1])
            val definingClass = match.groupValues[2]
            val methodName = match.groupValues[3]
            val paramString = match.groupValues[4]
            val returnType = match.groupValues[5]

            // Parse the parameter type string into individual types.
            // Smali concatenates them without separators, e.g., "ILjava/lang/String;Z"
            val parameterTypes = parseParameterTypes(paramString)

            return buildInvokeVirtual(
                definingClass = definingClass,
                methodName = methodName,
                returnType = returnType,
                parameterTypes = parameterTypes,
                registers = registers
            )
        }

        // ── No match — error ────────────────────────────────────────────
        throw SmaliCompileException(
            "Unsupported or malformed Smali instruction at line $lineNumber: \"$line\". " +
                "This simplified compiler supports: const/4, const-string, return, " +
                "return-void, invoke-virtual. For full Smali support, integrate the " +
                "smali library parser."
        )
    }

    // ── Helper utilities ──────────────────────────────────────────────────────

    /**
     * Parses a decimal or hexadecimal integer literal.
     *
     * @param text The literal text, e.g., `"0x1"`, `"-3"`, `"42"`.
     * @return The parsed integer value.
     */
    private fun parseIntLiteral(text: String): Int {
        return if (text.startsWith("0x", ignoreCase = true) || text.startsWith("-0x", ignoreCase = true)) {
            // Handle hex: strip "0x" prefix and parse, preserving the sign.
            val negative = text.startsWith("-")
            val hexPart = text.removePrefix("-").removePrefix("0x").removePrefix("0X")
            val value = hexPart.toInt(16)
            if (negative) -value else value
        } else {
            text.toInt()
        }
    }

    /**
     * Parses a register list like `"v0, v1, v2"` into a list of register numbers.
     *
     * @param text The raw register list string (contents between `{` and `}`).
     * @return List of integer register numbers.
     */
    private fun parseRegisterList(text: String): List<Int> {
        if (text.isBlank()) return emptyList()
        return text.split(",")
            .map { it.trim().removePrefix("v").removePrefix("p").toInt() }
    }

    /**
     * Parses a concatenated Smali parameter type string into individual types.
     *
     * Smali concatenates parameter types without separators, which makes parsing
     * non-trivial. For example, `"ILjava/lang/String;Z"` represents three parameters:
     * `I` (int), `Ljava/lang/String;` (String), and `Z` (boolean).
     *
     * @param paramString The concatenated parameter string.
     * @return A list of individual type descriptors.
     */
    private fun parseParameterTypes(paramString: String): List<String> {
        if (paramString.isEmpty()) return emptyList()

        val types = mutableListOf<String>()
        var i = 0

        while (i < paramString.length) {
            when (paramString[i]) {
                // Object type: starts with 'L', ends with ';'
                'L' -> {
                    val end = paramString.indexOf(';', i)
                    if (end < 0) {
                        // Malformed, but be lenient — take the rest of the string
                        types.add(paramString.substring(i))
                        break
                    }
                    types.add(paramString.substring(i, end + 1))
                    i = end + 1
                }

                // Array type: one or more '[' followed by the component type
                '[' -> {
                    val start = i
                    // Skip all array dimension markers
                    while (i < paramString.length && paramString[i] == '[') i++
                    // Now parse the component type
                    if (i < paramString.length && paramString[i] == 'L') {
                        val end = paramString.indexOf(';', i)
                        if (end >= 0) {
                            types.add(paramString.substring(start, end + 1))
                            i = end + 1
                        } else {
                            types.add(paramString.substring(start))
                            break
                        }
                    } else if (i < paramString.length) {
                        // Primitive array, e.g., "[I" or "[[B"
                        types.add(paramString.substring(start, i + 1))
                        i++
                    }
                }

                // Primitive types: single character
                'V', 'Z', 'B', 'S', 'C', 'I', 'J', 'F', 'D' -> {
                    types.add(paramString[i].toString())
                    i++
                }

                else -> {
                    // Unknown character — skip it (defensive)
                    i++
                }
            }
        }

        return types
    }

    /**
     * Unescapes basic Smali/Java string escape sequences.
     *
     * Handles: `\\`, `\"`, `\n`, `\t`, `\r`.
     *
     * @param text The escaped string content (without surrounding quotes).
     * @return The unescaped string.
     */
    private fun unescapeSmaliString(text: String): String {
        return text
            .replace("\\\\", "\u0000")    // temp placeholder for literal backslash
            .replace("\\\"", "\"")
            .replace("\\n", "\n")
            .replace("\\t", "\t")
            .replace("\\r", "\r")
            .replace("\u0000", "\\")       // restore literal backslash
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Exception
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Thrown when the [SmaliCompiler] encounters a Smali line it cannot parse.
 *
 * @param message A human-readable description of the error, including the offending
 *                line number and content.
 */
class SmaliCompileException(message: String) : RuntimeException(message)
