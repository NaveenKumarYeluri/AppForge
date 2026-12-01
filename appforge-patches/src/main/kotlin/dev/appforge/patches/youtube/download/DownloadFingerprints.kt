package dev.appforge.patches.youtube.download

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for the YouTube offline / download button integration.
 */
object DownloadFingerprints {

    /**
     * Matches the button visibility logic for the download action in the video action bar.
     */
    val downloadButtonVisibilityFingerprint = MethodFingerprint.build {
        returnType("Z") // boolean visibility/availability
        strings("offline_button_visible", "download_action_button")
        opcodes(
            Opcode.CONST_STRING,
            Opcode.RETURN
        )
    }

    /**
     * Matches the click handler for the download action button.
     */
    val downloadButtonActionFingerprint = MethodFingerprint.build {
        returnType("V")
        strings("offline_download_request")
        opcodes(
            Opcode.CONST_STRING,
            Opcode.INVOKE_VIRTUAL
        )
    }
}

