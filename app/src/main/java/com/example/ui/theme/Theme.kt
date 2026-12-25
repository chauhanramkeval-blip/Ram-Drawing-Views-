package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

private val CadDarkColorScheme = darkColorScheme(
    primary = CadCyan,
    onPrimary = CadVoidBlack,
    primaryContainer = CadCyanContainer,
    onPrimaryContainer = CadCyan,
    secondary = CadTurquoise,
    onSecondary = CadVoidBlack,
    secondaryContainer = CadTurquoiseContainer,
    onSecondaryContainer = CadTurquoise,
    tertiary = CadAmber,
    onTertiary = CadVoidBlack,
    tertiaryContainer = CadAmberContainer,
    onTertiaryContainer = CadAmber,
    error = CadCoral,
    onError = CadVoidBlack,
    errorContainer = CadCoralContainer,
    onErrorContainer = CadCoral,
    background = CadCharcoal,
    onBackground = CadTextPrimary,
    surface = CadSurface,
    onSurface = CadTextPrimary,
    surfaceVariant = CadSurfaceHigh,
    onSurfaceVariant = CadTextSecondary,
    outline = CadBorder,
    outlineVariant = CadSurfaceHighest
)

private val CadLightColorScheme = lightColorScheme(
    primary = Color(0xFF007B8F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F4F9),
    onPrimaryContainer = Color(0xFF004E5C),
    secondary = Color(0xFF00897B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F3EE),
    onSecondaryContainer = Color(0xFF004D44),
    tertiary = Color(0xFFB26A00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFECC9),
    onTertiaryContainer = Color(0xFF4D2B00),
    error = Color(0xFFC62828),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF3F6FA),
    onBackground = Color(0xFF141923),
    surface = Color.White,
    onSurface = Color(0xFF141923),
    surfaceVariant = Color(0xFFE7EDF5),
    onSurfaceVariant = Color(0xFF4C576B),
    outline = Color(0xFFCBD4E1),
    outlineVariant = Color(0xFFDCE3EE)
)

val CadShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun DwgProTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (useDark) CadDarkColorScheme else CadLightColorScheme,
        typography = CadTypography,
        shapes = CadShapes,
        content = content
    )
}
