package dev.appforge.patcher.fingerprint

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import com.android.tools.smali.dexlib2.iface.MethodImplementation
import dev.appforge.patcher.bytecode.BytecodeContext
import org.junit.jupiter.api.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Exercises the hardened matcher against synthetic dexlib2 classes, so the
 * matching rules are verified without needing a real APK fixture.
 */
class MethodFingerprintTest {

    private fun contextWith(method: ImmutableMethod): BytecodeContext {
        val classDef = ImmutableClassDef(
            "Lcom/example/Target;",       // type
            AccessFlags.PUBLIC.value,     // access flags
            "Ljava/lang/Object;",         // superclass
            null,                         // interfaces
            null,                         // source file
            null,                         // annotations
            null,                         // fields
            listOf(method)                // methods
        )
        return BytecodeContext(emptyList()).apply { classes.add(classDef) }
    }

    private fun method(
        name: String = "target",
        returnType: String = "V",
        flags: Int = AccessFlags.PUBLIC.value,
        strings: List<String> = emptyList(),
        nopBeforeReturn: Boolean = false
    ): ImmutableMethod {
        val impl: MethodImplementation = MutableMethodImplementation(2).apply {
            strings.forEach {
                addInstruction(
                    BuilderInstruction21c(Opcode.CONST_STRING, 0, ImmutableStringReference(it))
                )
            }
            if (nopBeforeReturn) {
                addInstruction(BuilderInstruction10x(Opcode.NOP))
            }
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }

        return ImmutableMethod(
            "Lcom/example/Target;", name, null, returnType, flags, null, null, impl
        )
    }

    @Test
    fun `matches when required string is present`() {
        val fingerprint = MethodFingerprint.build {
            name("requiresAdBreak")
            strings("ad_break")
        }

        assertTrue(fingerprint.resolve(contextWith(method(strings = listOf("ad_break", "other")))))
        assertNotNull(fingerprint.result)
    }

    @Test
    fun `does not match when required string is absent`() {
        val fingerprint = MethodFingerprint.build { strings("ad_break") }

        assertFalse(fingerprint.resolve(contextWith(method(strings = listOf("unrelated")))))
        assertNull(fingerprint.result)
    }

    @Test
    fun `stringsAny matches when at least one candidate is present`() {
        val fingerprint = MethodFingerprint.build {
            stringsAny("missing_one", "ad_break", "missing_two")
        }

        assertTrue(fingerprint.resolve(contextWith(method(strings = listOf("ad_break")))))
    }

    @Test
    fun `access flags are matched as a bitmask`() {
        val fingerprint = MethodFingerprint.build {
            accessFlags(AccessFlags.PUBLIC.value)
        }

        // PUBLIC | FINAL must still satisfy a PUBLIC requirement.
        val flags = AccessFlags.PUBLIC.value or AccessFlags.FINAL.value
        assertTrue(fingerprint.resolve(contextWith(method(flags = flags))))
    }

    @Test
    fun `forbidden access flags prevent a match`() {
        val fingerprint = MethodFingerprint.build {
            accessFlags(AccessFlags.PUBLIC.value)
            forbiddenAccessFlags(AccessFlags.STATIC.value)
        }

        val flags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value
        assertFalse(fingerprint.resolve(contextWith(method(flags = flags))))
    }

    @Test
    fun `name regex is honoured`() {
        val fingerprint = MethodFingerprint.build { nameRegex(Regex("isAdPlayback")) }

        assertTrue(fingerprint.resolve(contextWith(method(name = "isAdPlayback"))))
        assertFalse(fingerprint.resolve(contextWith(method(name = "somethingElse"))))
    }

    @Test
    fun `opcode pattern ignores NOP padding`() {
        val fingerprint = MethodFingerprint.build {
            opcodes(Opcode.CONST_STRING, Opcode.RETURN_VOID)
        }

        assertTrue(
            fingerprint.resolve(
                contextWith(method(strings = listOf("x"), nopBeforeReturn = true))
            )
        )
    }

    @Test
    fun `falls back to alternative when primary fails`() {
        val fingerprint = MethodFingerprint.build {
            name("primary")
            strings("string_that_no_longer_exists")
            alternatives(
                listOf(
                    MethodFingerprint.build {
                        name("fallback")
                        strings("ad_break")
                    }
                )
            )
        }

        assertTrue(fingerprint.resolve(contextWith(method(strings = listOf("ad_break")))))
        assertNotNull(fingerprint.result)
    }
}
