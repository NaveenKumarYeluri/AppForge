package dev.appforge.patches.youtube.background

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for YouTube's background-playback restriction.
 *
 * YouTube 21.x no longer exposes the policy behind a stable string, but the
 * eligibility method's instruction pattern is stable. The opcode sequence below
 * is matched against a public static `boolean` method taking one object
 * parameter; on 21.23.485 it resolves to exactly one method.
 */
object BackgroundPlayFingerprints {

    /** Boolean check: may playback continue in the background? */
    val backgroundPlaybackPolicyFingerprint = MethodFingerprint.build {
        name("backgroundPolicy")
        accessFlags(AccessFlags.PUBLIC.value or AccessFlags.STATIC.value)
        returnType("Z")
        customFilter { method, _ ->
            method.parameterTypes.size == 1 && method.parameterTypes[0].startsWith("L")
        }
        opcodes(
            Opcode.CONST_4,
            Opcode.IF_EQZ,
            Opcode.IGET,
            Opcode.AND_INT_LIT16,
            Opcode.IF_EQZ,
            Opcode.IGET_OBJECT,
            Opcode.IF_NEZ,
            Opcode.SGET_OBJECT,
            Opcode.IGET,
            Opcode.CONST,
            Opcode.IF_NE,
            Opcode.IGET_OBJECT,
            Opcode.IF_NEZ,
            Opcode.SGET_OBJECT,
            Opcode.IGET,
            Opcode.IF_NE,
            Opcode.IGET_OBJECT,
            Opcode.CHECK_CAST,
            Opcode.GOTO,
            Opcode.SGET_OBJECT,
            Opcode.GOTO,
            Opcode.CONST_4,
            Opcode.IF_EQZ,
            Opcode.IGET_BOOLEAN,
            Opcode.IF_EQZ
        )
        alternatives(
            listOf(
                MethodFingerprint.build {
                    name("backgroundPolicy#strings")
                    returnType("Z")
                    stringsAny(
                        "background_playback_policy",
                        "background_playback",
                        "background_transition"
                    )
                }
            )
        )
    }
}
