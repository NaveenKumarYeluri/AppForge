package dev.appforge.patches.youtube.haptic

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for YouTube's dedicated player haptic-feedback controllers.
 *
 * Each controller only logs and triggers a vibration, so switching the method
 * off at runtime cleanly disables that haptic surface without touching the
 * surrounding seek/zoom/scrub logic.
 */
object HapticFeedbackFingerprints {

    /** Marker/chapter haptics controller. */
    val markerHapticsFingerprint = MethodFingerprint.build {
        name("markerHaptics")
        returnType("V")
        strings("Failed to execute markers haptics vibrate.")
        opcodes(Opcode.CONST_STRING)
    }

    /** Fine scrubbing haptics controller. */
    val scrubbingHapticsFingerprint = MethodFingerprint.build {
        name("scrubbingHaptics")
        returnType("V")
        strings("Failed to haptics vibrate for fine scrubbing.")
        opcodes(Opcode.CONST_STRING)
    }

    /** Easy-seek haptics controller (a Runnable `run()` method). */
    val seekHapticsFingerprint = MethodFingerprint.build {
        name("seekHaptics")
        returnType("V")
        strings("Failed to easy seek haptics vibrate.")
        opcodes(Opcode.CONST_STRING)
    }

    /** Seek-undo haptics controller. */
    val seekUndoHapticsFingerprint = MethodFingerprint.build {
        name("seekUndoHaptics")
        returnType("V")
        strings("Failed to execute seek undo haptics vibrate.")
        opcodes(Opcode.CONST_STRING)
    }

    /** Pinch-to-zoom haptics controller. */
    val zoomHapticsFingerprint = MethodFingerprint.build {
        name("zoomHaptics")
        returnType("V")
        strings("Failed to haptics vibrate for video zoom")
        opcodes(Opcode.CONST_STRING)
    }
}
