package dev.appforge.patches.youtube.theme

import com.android.tools.smali.dexlib2.Opcode
import dev.appforge.patcher.fingerprint.MethodFingerprint

/**
 * Fingerprints for the YouTube dark theme / AMOLED theme override.
 */
object ThemeFingerprints {

    /**
     * Matches the theme resolver method that checks if dark theme is active or forces dark theme colors.
     */
    val themeResolverFingerprint = MethodFingerprint.build {
        returnType("Z")
        strings("app_theme_dark", "theme_style")
        opcodes(
            Opcode.CONST_STRING,
            Opcode.RETURN
        )
    }
}

