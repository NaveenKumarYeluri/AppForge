package dev.appforge.patches.youtube.spoof

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Locates the protobuf method that fills the Innertube client info used for
 * playback.
 *
 * The method reads Android build/version fields and writes the client version
 * into a `ClientInfo` field before setting the OS version. Anchoring on those
 * fields survives obfuscation better than class/method names.
 */
object SpoofAppVersionFingerprints {

    private const val BUILD_BRAND = "Landroid/os/Build;"
    private const val BUILD_VERSION = "Landroid/os/Build\$VERSION;"

    private fun methodReadsField(
        method: com.android.tools.smali.dexlib2.iface.Method,
        definingClass: String,
        name: String
    ): Boolean {
        val implementation = method.implementation ?: return false
        return implementation.instructions.any { instruction ->
            val reference = (instruction as? ReferenceInstruction)?.reference
            reference is FieldReference &&
                reference.definingClass == definingClass &&
                reference.name == name
        }
    }

    val playerClientInfoFingerprint = MethodFingerprint.build {
        name("playerClientInfo")
        accessFlags(AccessFlags.PUBLIC.value or AccessFlags.FINAL.value)
        parameters(emptyList())
        opcodes(Opcode.OR_INT_LIT16)
        customFilter { method, _ ->
            method.returnType.startsWith("L") &&
                methodReadsField(method, BUILD_BRAND, "BRAND") &&
                methodReadsField(method, BUILD_BRAND, "MANUFACTURER") &&
                methodReadsField(method, BUILD_BRAND, "MODEL") &&
                methodReadsField(method, BUILD_VERSION, "RELEASE")
        }
    }

    /** Resolves the app's own versionName accessor (e.g. `Ladua.b(Context)`). */
    val appVersionNameFingerprint = MethodFingerprint.build {
        name("appVersionName")
        returnType("Ljava/lang/String;")
        parameters("Landroid/content/Context;")
        strings("pref_override_build_version_name")
    }
}