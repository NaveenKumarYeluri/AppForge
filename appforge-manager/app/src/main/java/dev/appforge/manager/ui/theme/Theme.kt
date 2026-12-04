package dev.appforge.manager.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightBackground = Color(0xFFF6F4F1)
private val LightSurface = Color(0xFFFFFFFF)

@Composable
fun AppForgeTheme(
    accent: AccentPalette = AccentPalette.EMBER,
    darkTheme: Boolean = true,
    /**
     * Use the wallpaper-derived Material You palette. Only honoured on Android 12+
     * — on older versions the fixed [accent] palette is used to avoid the crash
     * that `dynamicDarkColorScheme` causes there.
     */
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val colorScheme = when {
        useDynamic -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkScheme(accent)
        else -> lightScheme(accent)
    }

    MaterialTheme(colorScheme = colorScheme, content = content)
}

private fun darkScheme(accent: AccentPalette) = darkColorScheme(
    primary = accent.primary,
    secondary = accent.secondary,
    tertiary = accent.secondary,
    background = DarkBackground,
    surface = DarkSurface,
    onPrimary = accent.onPrimary,
    onSecondary = Color.Black,
    onBackground = Color.White,
    onSurface = Color.White,
    primaryContainer = accent.primary.copy(alpha = 0.22f),
    onPrimaryContainer = Color.White,
    surfaceVariant = Color(0xFF1E1E1E),
    onSurfaceVariant = Color(0xFFD6D6D6)
)

private fun lightScheme(accent: AccentPalette) = lightColorScheme(
    primary = accent.primary,
    secondary = accent.secondary,
    tertiary = accent.secondary,
    background = LightBackground,
    surface = LightSurface,
    onPrimary = accent.onPrimary,
    onBackground = Color(0xFF1A1A1A),
    onSurface = Color(0xFF1A1A1A),
    primaryContainer = accent.primary.copy(alpha = 0.18f),
    onPrimaryContainer = Color(0xFF1A1A1A),
    surfaceVariant = Color(0xFFEDEAE5),
    onSurfaceVariant = Color(0xFF3A3A3A)
)
