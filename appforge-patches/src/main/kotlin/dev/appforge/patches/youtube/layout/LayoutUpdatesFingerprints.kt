package dev.appforge.patches.youtube.layout

import com.android.tools.smali.dexlib2.AccessFlags
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprint for the Cronet request-builder header method used by YouTube's
 * layout-update headers. Ported from ReVanced's "Disable layout updates".
 */
object LayoutUpdatesFingerprints {

    val cronetHeaderFingerprint = MethodFingerprint.build {
        name("cronetHeader")
        returnType("V")
        accessFlags(AccessFlags.PUBLIC.value or AccessFlags.FINAL.value)
        parameters("Ljava/lang/String;", "Ljava/lang/String;")
        strings("Accept-Encoding")
        customFilter { _, classDef ->
            classDef.fields.any { field -> field.type == "J" }
        }
    }
}
