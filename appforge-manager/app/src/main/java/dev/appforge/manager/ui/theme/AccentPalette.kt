package dev.appforge.manager.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Accent palettes the user can choose between.
 *
 * Dynamic (Material You) colour is deliberately disabled in [AppForgeTheme] so
 * these accents are what the user actually sees on every Android version.
 */
enum class AccentPalette(
    val label: String,
    val primary: Color,
    val secondary: Color,
    val onPrimary: Color
) {
    EMBER("Ember", Color(0xFFFF6D00), Color(0xFF00E5FF), Color(0xFF1B0C00)),
    CYAN("Cyan", Color(0xFF00E5FF), Color(0xFFFF6D00), Color(0xFF002028)),
    VIOLET("Violet", Color(0xFF9D7BFF), Color(0xFF00E5C3), Color(0xFF150029)),
    FOREST("Forest", Color(0xFF3DDC84), Color(0xFFFFD54F), Color(0xFF00220F)),
    ROSE("Rose", Color(0xFFFF5C8A), Color(0xFF7C4DFF), Color(0xFF2B0011)),
    OCEAN("Ocean", Color(0xFF4D8DFF), Color(0xFF00E5FF), Color(0xFF001A3D))
}
