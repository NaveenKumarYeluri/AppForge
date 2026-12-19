package dev.appforge.patches.youtube.captions

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/** Fingerprints for YouTube's automatic-caption track selection. */
object AutoCaptionsFingerprints {

    /**
     * Boolean method that decides whether an automatic caption track should be
     * disabled. Anchored on YouTube's stable `DISABLE_CAPTIONS_OPTION` literal.
     */
    val subtitleTrackFingerprint = MethodFingerprint.build {
        name("subtitleTrack")
        returnType("Z")
        strings("DISABLE_CAPTIONS_OPTION")
        opcodes(Opcode.CONST_STRING)
    }
}
