package dev.appforge.patches.youtube.share

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/** Fingerprint for the method that builds YouTube's in-app share-sheet app list. */
object ShareSheetFingerprints {

    val queryIntentListFingerprint = MethodFingerprint.build {
        name("queryIntentList")
        returnType("Ljava/util/List;")
        accessFlags(AccessFlags.PUBLIC.value or AccessFlags.STATIC.value)
        parameters("Landroid/content/pm/PackageManager;")
        customFilter { method, _ ->
            method.implementation?.instructions?.any { instruction ->
                val reference = (instruction as? com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction)
                    ?.reference
                (instruction.opcode == Opcode.INVOKE_VIRTUAL ||
                    instruction.opcode == Opcode.INVOKE_INTERFACE) &&
                    reference is com.android.tools.smali.dexlib2.iface.reference.MethodReference &&
                    reference.name == "queryIntentActivities"
            } == true
        }
    }
}
