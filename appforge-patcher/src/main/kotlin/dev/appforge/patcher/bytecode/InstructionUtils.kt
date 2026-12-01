/**
 * # InstructionUtils — Extension Functions for DEX Instruction Manipulation
 *
 * This file provides a toolkit of **extension functions** and **factory helpers** that
 * make it easy for patch authors to add, remove, replace, and construct Dalvik bytecode
 * instructions without having to memorise dexlib2's verbose builder API.
 *
 * ## Quick example inside a patch
 * ```kotlin
 * override fun execute(context: BytecodeContext) {
 *     val method = SomeFingerprint.result!!.method
 *     val impl = method.implementation as MutableMethodImplementation
 *
 *     // Insert "return-void" at the very start of the method
 *     impl.addInstruction(0, buildReturnVoid())
 *
 *     // Replace the second instruction with const/4 v0, 0x1
 *     impl.replaceInstruction(1, buildConst4(register = 0, value = 1))
 * }
 * ```
 *
 * All factory functions are **top-level**, so you can import them directly:
 * ```kotlin
 * import dev.appforge.patcher.bytecode.buildReturnVoid
 * import dev.appforge.patcher.bytecode.buildConstString
 * ```
 */
package dev.appforge.patcher.bytecode

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference

// ─────────────────────────────────────────────────────────────────────────────
// Extension functions on MutableMethodImplementation
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Inserts [instruction] at position [index] in this method's instruction list.
 *
 * All instructions after [index] are shifted down by one. This is the most common
 * way to **inject** new behaviour into an existing method — for example, adding a
 * logging call at the beginning of a method.
 *
 * ### Example
 * ```kotlin
 * // Inject a return-void at the very start of a method (effectively disabling it)
 * impl.addInstruction(0, buildReturnVoid())
 * ```
 *
 * @param index       Zero-based position where the instruction should be inserted.
 *                    Must be in `0..instructionCount`.
 * @param instruction The [BuilderInstruction] to insert.
 * @throws IndexOutOfBoundsException if [index] is negative or greater than the
 *         current instruction count.
 */
fun MutableMethodImplementation.addInstruction(index: Int, instruction: BuilderInstruction) {
    // Delegate to dexlib2's built-in addInstruction method.
    // We wrap it here for discoverability and to add documentation.
    this.addInstruction(index, instruction)
}

/**
 * Removes the instruction at position [index].
 *
 * All subsequent instructions are shifted up by one. Use this to **delete** unwanted
 * behaviour from a method — for example, removing a call to an ad-display function.
 *
 * ### Example
 * ```kotlin
 * // Remove the third instruction (index 2)
 * impl.removeInstruction(2)
 * ```
 *
 * @param index Zero-based index of the instruction to remove.
 * @throws IndexOutOfBoundsException if [index] is out of range.
 */
fun MutableMethodImplementation.removeInstruction(index: Int) {
    this.removeInstruction(index)
}

/**
 * Replaces the instruction at position [index] with [instruction].
 *
 * This is equivalent to removing the old instruction and inserting the new one at
 * the same position, but more efficient. Use this when you want to **change** what
 * an instruction does without affecting surrounding code.
 *
 * ### Example
 * ```kotlin
 * // Replace the first instruction with a const/4 that sets v0 = 0
 * impl.replaceInstruction(0, buildConst4(register = 0, value = 0))
 * ```
 *
 * @param index       Zero-based index of the instruction to replace.
 * @param instruction The new [BuilderInstruction] to put in its place.
 * @throws IndexOutOfBoundsException if [index] is out of range.
 */
fun MutableMethodImplementation.replaceInstruction(index: Int, instruction: BuilderInstruction) {
    this.replaceInstruction(index, instruction)
}

/**
 * Inserts multiple [instructions] starting at position [index].
 *
 * Instructions are inserted **in order** — the first element of [instructions] ends
 * up at [index], the second at [index] + 1, etc. This is useful for injecting a
 * multi-instruction sequence (e.g., loading a string and calling a method).
 *
 * ### Example
 * ```kotlin
 * impl.addInstructions(0, listOf(
 *     buildConstString(register = 0, value = "Hello"),
 *     buildReturnVoid()
 * ))
 * ```
 *
 * @param index        Zero-based position where the first instruction is inserted.
 * @param instructions The list of [BuilderInstruction]s to insert, in order.
 */
fun MutableMethodImplementation.addInstructions(index: Int, instructions: List<BuilderInstruction>) {
    // Insert each instruction at successive positions. We add an offset because
    // each insertion shifts subsequent indices.
    instructions.forEachIndexed { offset, instruction ->
        this.addInstruction(index + offset, instruction)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Factory helpers — common Dalvik instructions
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Creates a `const/4 vX, #Y` instruction.
 *
 * `const/4` loads a 4-bit signed integer (−8 to 7) into a register. It's commonly
 * used to set boolean flags (`0` = false, `1` = true) or small constants.
 *
 * ### Dalvik equivalent
 * ```smali
 * const/4 v0, 0x1    # set v0 = 1 (true)
 * ```
 *
 * ### Example
 * ```kotlin
 * // Build "const/4 v0, 0x1"
 * val instr = buildConst4(register = 0, value = 1)
 * ```
 *
 * @param register The destination register number (v0, v1, …). Must be 0–15.
 * @param value    The 4-bit signed literal (−8 to 7).
 * @return A [BuilderInstruction11n] representing `const/4 vRegister, #value`.
 */
fun buildConst4(register: Int, value: Int): BuilderInstruction11n {
    require(register in 0..15) {
        "const/4 register must be 0–15, got $register"
    }
    require(value in -8..7) {
        "const/4 value must be a 4-bit signed integer (-8 to 7), got $value"
    }
    return BuilderInstruction11n(Opcode.CONST_4, register, value)
}

/**
 * Creates a `const-string vX, "string"` instruction.
 *
 * `const-string` loads a string constant into a register. This is used heavily in
 * patches that modify log tags, URLs, or display text.
 *
 * ### Dalvik equivalent
 * ```smali
 * const-string v0, "Hello, world!"
 * ```
 *
 * ### Example
 * ```kotlin
 * // Build "const-string v0, "patched_url""
 * val instr = buildConstString(register = 0, value = "https://patched.example.com")
 * ```
 *
 * @param register The destination register number (v0–v255).
 * @param value    The string literal to load.
 * @return A [BuilderInstruction21c] representing `const-string vRegister, "value"`.
 */
fun buildConstString(register: Int, value: String): BuilderInstruction21c {
    require(register in 0..255) {
        "const-string register must be 0–255, got $register"
    }
    // ImmutableStringReference wraps the string in dexlib2's reference system
    // so it can be serialised into the DEX string table.
    return BuilderInstruction21c(Opcode.CONST_STRING, register, ImmutableStringReference(value))
}

/**
 * Creates a `return vX` instruction.
 *
 * `return` returns a 32-bit value from a method. Use this for methods that return
 * `int`, `float`, `boolean`, or an object reference.
 *
 * ### Dalvik equivalent
 * ```smali
 * return v0
 * ```
 *
 * ### Example
 * ```kotlin
 * // Build "return v0" — return whatever is in register 0
 * val instr = buildReturn(register = 0)
 * ```
 *
 * @param register The register containing the return value (v0–v255).
 * @return A [BuilderInstruction11x] representing `return vRegister`.
 */
fun buildReturn(register: Int): BuilderInstruction11x {
    require(register in 0..255) {
        "return register must be 0–255, got $register"
    }
    return BuilderInstruction11x(Opcode.RETURN, register)
}

/**
 * Creates a `return-void` instruction.
 *
 * `return-void` returns from a `void` method (one that doesn't produce a value).
 * This is one of the most commonly used instructions in patches — inserting
 * `return-void` at the start of a method effectively **disables** it.
 *
 * ### Dalvik equivalent
 * ```smali
 * return-void
 * ```
 *
 * ### Example
 * ```kotlin
 * // Disable a method by making it return immediately
 * impl.addInstruction(0, buildReturnVoid())
 * ```
 *
 * @return A [BuilderInstruction10x] representing `return-void`.
 */
fun buildReturnVoid(): BuilderInstruction10x {
    return BuilderInstruction10x(Opcode.RETURN_VOID)
}

/**
 * Creates an `invoke-virtual` instruction.
 *
 * `invoke-virtual` calls an instance method using virtual dispatch (the standard
 * way Java calls non-static, non-private, non-constructor methods).
 *
 * ### Dalvik equivalent
 * ```smali
 * invoke-virtual {v0, v1}, Lcom/example/Foo;->bar(I)V
 * ```
 *
 * ### Example
 * ```kotlin
 * // Build "invoke-virtual {v0, v1}, Ljava/io/PrintStream;->println(Ljava/lang/String;)V"
 * val instr = buildInvokeVirtual(
 *     definingClass = "Ljava/io/PrintStream;",
 *     methodName    = "println",
 *     returnType    = "V",
 *     parameterTypes = listOf("Ljava/lang/String;"),
 *     registers      = listOf(0, 1)  // v0 = the PrintStream, v1 = the String argument
 * )
 * ```
 *
 * @param definingClass  Smali type of the class that defines the method (e.g., `"Ljava/io/PrintStream;"`).
 * @param methodName     The method name (e.g., `"println"`).
 * @param returnType     Smali return type (e.g., `"V"` for void, `"I"` for int).
 * @param parameterTypes Smali parameter types (e.g., `["Ljava/lang/String;", "I"]`).
 * @param registers      Register numbers to pass as arguments. The **first** register is
 *                       always the receiver object (`this`), followed by the method parameters.
 *                       Maximum 5 registers for `invoke-virtual` (use `invoke-virtual/range`
 *                       for more, which is not covered by this helper).
 * @return A [BuilderInstruction35c] representing the `invoke-virtual` instruction.
 * @throws IllegalArgumentException if more than 5 registers are specified.
 */
fun buildInvokeVirtual(
    definingClass: String,
    methodName: String,
    returnType: String,
    parameterTypes: List<String> = emptyList(),
    registers: List<Int> = emptyList()
): BuilderInstruction35c {
    require(registers.size <= 5) {
        "invoke-virtual supports at most 5 registers (got ${registers.size}). " +
            "Use invoke-virtual/range for more."
    }

    // Create a method reference that identifies the target method in the DEX file.
    val methodRef = ImmutableMethodReference(
        definingClass,
        methodName,
        parameterTypes,
        returnType
    )

    // Pad the register list to exactly 5 entries (dexlib2's BuilderInstruction35c
    // always takes 5 register arguments; unused ones are set to 0).
    val regs = registers + List(5 - registers.size) { 0 }

    return BuilderInstruction35c(
        Opcode.INVOKE_VIRTUAL,
        registers.size,      // registerCount — how many of the 5 slots are actually used
        regs[0],             // C (first register)
        regs[1],             // D
        regs[2],             // E
        regs[3],             // F
        regs[4],             // G
        methodRef
    )
}
