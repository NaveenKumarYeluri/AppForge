package dev.appforge.patcher.bytecode

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod

/**
 * # MutableMethod — an editable view over an immutable dexlib2 [Method]
 *
 * dexlib2 hands back **immutable** [Method] objects. Patches need to rewrite a
 * method's instruction body, so this wrapper owns a
 * [MutableMethodImplementation] (a copy of the original body) and exposes
 * intention-revealing helpers instead of raw opcode plumbing.
 *
 * Obtain instances through [MutableClassDef.findMutableMethod]; the class
 * converts every live [MutableMethod] back to an [ImmutableMethod] when the DEX
 * file is serialised, so edits are picked up automatically.
 *
 * ## Example
 * ```kotlin
 * val mutableClass = context.proxy(result.classDef)
 * val method = mutableClass.findMutableMethod(result.method.name) ?: return
 * method.replaceBodyWithBoolean(true)   // const/4 v0, 1 ; return v0
 * ```
 *
 * ## Why helpers instead of `instructions.add(...)`?
 * `MutableMethodImplementation.getInstructions()` deliberately returns a
 * *read-only view*; the only supported mutations are `addInstruction`,
 * `replaceInstruction` and `removeInstruction`, which keep branch offsets,
 * payload alignment and debug info consistent. These helpers wrap those calls.
 *
 * @param original The immutable method being wrapped.
 */
class MutableMethod(val original: Method) {

    /** The method name (unchanged from [original]). */
    val name: String get() = original.name

    /** Smali return-type descriptor (e.g. `"V"`, `"Z"`). */
    val returnType: String get() = original.returnType

    /** Whether this method actually has a body to rewrite. */
    val hasBody: Boolean get() = original.implementation != null

    /**
     * The live mutable implementation, or `null` for abstract / native methods.
     * Replaced wholesale if the original body had too few registers for a rewrite.
     */
    var implementation: MutableMethodImplementation? = original.implementation?.let {
        MutableMethodImplementation(it)
    }
        private set

    /** Set once a helper mutates the body, so unchanged methods stay untouched. */
    private var dirty = false

    // ── Body rewriting helpers ────────────────────────────────────

    /**
     * Replaces the entire method body with a single `return-void`.
     *
     * Only valid for methods that return `void`.
     */
    fun replaceBodyWithReturnVoid() {
        if (implementation == null) return
        val impl = freshImplementation(0)
        impl.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        dirty = true
    }

    /**
     * Inserts an early `return-void` as the first instruction, short-circuiting
     * the rest of the body. Only valid for methods that return `void`.
     */
    fun insertReturnVoidAtStart() {
        val impl = implementation ?: return
        impl.addInstruction(0, BuilderInstruction10x(Opcode.RETURN_VOID))
        dirty = true
    }

    /**
     * Replaces the body so the method always returns the given boolean:
     * `const/4 v0, <0|1>` followed by `return v0`.
     *
     * Only valid for methods that return `Z` (boolean).
     */
    fun replaceBodyWithBoolean(value: Boolean) {
        if (implementation == null) return
        val impl = freshImplementation(1)
        impl.addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, if (value) 1 else 0))
        impl.addInstruction(BuilderInstruction11x(Opcode.RETURN, 0))
        dirty = true
    }

    /**
     * Replaces the body so the method always returns the given int:
     * `const/4 v0, <literal>` followed by `return v0`.
     *
     * @param literal A value that fits in a 4-bit signed literal (-8..7).
     *                Use [replaceBodyWithReturnVoid] / [replaceBodyWithBoolean]
     *                for the common cases.
     */
    fun replaceBodyWithInt(literal: Int) {
        require(literal in -8..7) { "Literal $literal does not fit in const/4 (-8..7)" }
        if (implementation == null) return
        val impl = freshImplementation(1)
        impl.addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, literal))
        impl.addInstruction(BuilderInstruction11x(Opcode.RETURN, 0))
        dirty = true
    }

    // ── Serialisation ─────────────────────────────────────────────

    /**
     * Inserts one instruction at [index], shifting existing instructions down.
     * Marks the method dirty so [toImmutable] serialises the modified body.
     */
    fun insertInstruction(index: Int, instruction: BuilderInstruction) {
        val impl = implementation ?: return
        impl.addInstruction(index, instruction)
        dirty = true
    }

    /**
     * Replaces one instruction and marks the method dirty so [toImmutable] emits
     * the modified implementation. Prefer this over mutating [implementation]
     * directly: dexlib2's mutable bodies do not notify this wrapper.
     */
    fun replaceInstruction(index: Int, instruction: BuilderInstruction) {
        val impl = implementation ?: return
        impl.replaceInstruction(index, instruction)
        dirty = true
    }

    /**
     * Converts this mutable view back into an immutable [Method] for DEX
     * serialisation. Returns [original] untouched if no helper was called.
     */
    fun toImmutable(): Method {
        if (!dirty) return original
        return ImmutableMethod(
            original.definingClass,
            original.name,
            original.parameters,
            original.returnType,
            original.accessFlags,
            original.annotations,
            original.hiddenApiRestrictions,
            implementation
        )
    }

    // ── Internals ─────────────────────────────────────────────────

    /**
     * Replaces the implementation with a fresh, empty body that keeps the
     * original register count (but at least [minRegisters]).
     *
     * Whole-body rewrites must not reuse the old implementation: its try/catch
     * ranges and debug items refer to instructions that no longer exist. A fresh
     * body avoids invalid handler addresses when the DEX is verified.
     */
    private fun freshImplementation(minRegisters: Int): MutableMethodImplementation {
        val registerCount = maxOf(implementation?.registerCount ?: 0, minRegisters)
        val fresh = MutableMethodImplementation(registerCount)
        implementation = fresh
        return fresh
    }
}
