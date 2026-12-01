package dev.appforge.patcher.fingerprint

import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method

/**
 * Result of a successful fingerprint match.
 *
 * When a [MethodFingerprint] resolves against a [BytecodeContext][dev.appforge.patcher.bytecode.BytecodeContext],
 * it produces a [FingerprintResult] that gives patch authors direct access to the
 * matched method and its enclosing class. This is the primary entry point for
 * inspecting and modifying bytecode inside a patch.
 *
 * ## Example usage inside a patch
 * ```kotlin
 * val result = myFingerprint.resultOrThrow
 *
 * // Read the matched method signature
 * println(result.methodSignature) // e.g. "Lcom/example/Foo;->bar(I)V"
 *
 * // Access the ClassDef to enumerate other methods or fields
 * val classDef = result.classDef
 *
 * // Access the Method to read/modify instructions
 * val method = result.method
 * ```
 *
 * @property classDef  The class definition that contains the matched method.
 * @property method    The method that matched every fingerprint criterion.
 * @property patternScanStartIndex  Zero-based index within the method's instruction
 *     list where the opcode pattern match begins.  `-1` when no opcode pattern was
 *     specified in the fingerprint.
 * @property patternScanEndIndex  Zero-based index within the method's instruction
 *     list where the opcode pattern match ends (inclusive).  `-1` when no opcode
 *     pattern was specified in the fingerprint.
 */
data class FingerprintResult(
    /** The class definition containing the matched method. */
    val classDef: ClassDef,

    /** The matched method. */
    val method: Method,

    /**
     * Index of the pattern match start within the method's instructions.
     * `-1` if no opcode pattern was used in the fingerprint.
     */
    val patternScanStartIndex: Int = -1,

    /**
     * Index of the pattern match end within the method's instructions.
     * `-1` if no opcode pattern was used in the fingerprint.
     */
    val patternScanEndIndex: Int = -1
) {
    /**
     * The fully qualified Smali-style method signature.
     *
     * Format: `ClassName->methodName(paramTypes)returnType`
     *
     * Example: `Lcom/example/Foo;->bar(ILjava/lang/String;)V`
     */
    val methodSignature: String
        get() = "${classDef.type}->${method.name}(${method.parameterTypes.joinToString("")})${method.returnType}"
}
