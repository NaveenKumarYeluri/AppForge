package dev.appforge.patches.youtube.spoof

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/** Fingerprints for the player request's client identity fields. */
object SpoofClientFingerprints {

    /** Method that seeds the player request's ClientInfo with placeholder values. */
    val playerClientInfoSetterFingerprint = MethodFingerprint.build {
        name("playerClientInfoSetter")
        strings("10.29")
        opcodes(Opcode.IGET, Opcode.IPUT)
    }

    /** Method that validates and finalises the player request body. */
    val createPlayerRequestBodyFingerprint = MethodFingerprint.build {
        name("createPlayerRequestBody")
        returnType("V")
        accessFlags(AccessFlags.PUBLIC.value or AccessFlags.FINAL.value)
        opcodes(Opcode.CHECK_CAST, Opcode.IGET, Opcode.AND_INT_LIT16)
        strings("ms")
        customFilter { method, _ ->
            method.parameterTypes.size == 1 && method.parameterTypes[0].startsWith("L")
        }
    }
}