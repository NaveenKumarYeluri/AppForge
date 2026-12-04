package dev.appforge.patches.youtube.download

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for the YouTube offline / download button integration.
 */
object DownloadFingerprints {

    /** Boolean visibility check for the download action button. */
    val downloadButtonVisibilityFingerprint = MethodFingerprint.build {
        name("downloadButtonVisibility")
        returnType("Z")
        stringsAny("offline_button_visible", "download_action_button", "offline_download")
        opcodes(Opcode.CONST_STRING, Opcode.RETURN)
    }

    /** Void click handler that starts an offline download request. */
    val downloadButtonActionFingerprint = MethodFingerprint.build {
        name("downloadButtonAction")
        returnType("V")
        stringsAny("offline_download_request", "download_request", "offline_download")
        opcodes(Opcode.CONST_STRING, Opcode.INVOKE_VIRTUAL)
    }
}
