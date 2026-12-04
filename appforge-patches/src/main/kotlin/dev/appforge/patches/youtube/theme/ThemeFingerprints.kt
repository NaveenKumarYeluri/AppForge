package dev.appforge.patches.youtube.theme

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for the YouTube dark theme / AMOLED theme override.
 */
object ThemeFingerprints {

    /** Boolean resolver that decides whether the dark/AMOLED theme is active. */
    val themeResolverFingerprint = MethodFingerprint.build {
        name("themeResolver")
        returnType("Z")
        stringsAny("app_theme_dark", "theme_style", "amoled", "dark_theme")
        opcodes(Opcode.CONST_STRING, Opcode.RETURN)
    }
}
