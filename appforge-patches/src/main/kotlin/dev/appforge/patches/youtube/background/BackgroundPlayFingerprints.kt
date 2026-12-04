package dev.appforge.patches.youtube.background

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for locating YouTube's background playback eligibility checks.
 *
 * The policy check is string-gated with `stringsAny`, and a fallback drops the
 * opcode pattern so a compiler change does not break the patch outright.
 */
object BackgroundPlayFingerprints {

    /** Boolean check: may playback continue in the background? */
    val backgroundPlaybackPolicyFingerprint = MethodFingerprint.build {
        name("backgroundPolicy")
        returnType("Z")
        strings("background_playback_policy")
        stringsAny("background_transition", "background_playback")
        opcodes(Opcode.CONST_STRING, Opcode.RETURN)
        alternatives(
            listOf(
                MethodFingerprint.build {
                    name("backgroundPolicy#fallback")
                    returnType("Z")
                    stringsAny("background_playback_policy", "background_playback", "background_transition")
                }
            )
        )
    }

    /** Void handler invoked when the screen turns off during playback. */
    val screenOffHandlerFingerprint = MethodFingerprint.build {
        name("screenOffHandler")
        returnType("V")
        stringsAny("screen_off_stop_playback", "screen_off", "stop_on_screen_off")
        opcodes(Opcode.CONST_STRING, Opcode.INVOKE_VIRTUAL)
    }
}
