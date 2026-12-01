package dev.appforge.patches.youtube.background

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for locating YouTube's background playback eligibility checks.
 *
 * Stock YouTube checks whether the user has an active YouTube Premium subscription
 * or if background playback policy allows audio to continue playing when the app
 * is minimized or the screen turns off.
 */
object BackgroundPlayFingerprints {

    /**
     * Matches the method responsible for checking background playback capability.
     * Searches for strings indicating background transition policies or playback state.
     */
    val backgroundPlaybackPolicyFingerprint = MethodFingerprint.build {
        returnType("Z") // returns boolean (eligible or not)
        strings("background_playback_policy", "background_transition")
        opcodes(
            Opcode.CONST_STRING,
            Opcode.RETURN
        )
    }

    /**
     * Matches the YouTube playback controller's screen-off stop handler.
     */
    val screenOffHandlerFingerprint = MethodFingerprint.build {
        returnType("V")
        strings("screen_off_stop_playback")
        opcodes(
            Opcode.CONST_STRING,
            Opcode.INVOKE_VIRTUAL
        )
    }
}

