package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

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

val CadShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun DwgProTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = CadDarkColorScheme,
        typography = CadTypography,
        shapes = CadShapes,
        content = content
    )
}
