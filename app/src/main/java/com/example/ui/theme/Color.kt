package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Dark Charcoal CAD Surface Palette
val CadVoidBlack = Color(0xFF05070A)      // Drafting model-space background
val CadCanvasDark = Color(0xFF0B0D11)     // Secondary viewport / splash
val CadCharcoal = Color(0xFF12151B)       // Chrome background
val CadSurface = Color(0xFF181C24)        // Cards, drawers, panels
val CadSurfaceHigh = Color(0xFF212630)    // Active toolbars, buttons, chips
val CadSurfaceHighest = Color(0xFF2B313E) // Elevated dialogs, pressed controls
val CadBorder = Color(0xFF2F3746)         // Subtle technical hairline dividers

// CAD Brand & Precision Accents
val CadCyan = Color(0xFF00E5FF)           // Primary interactive accent
val CadCyanDim = Color(0xFF0097A7)        // Pressed / container stroke
val CadCyanContainer = Color(0xFF072B33)  // Selected tool pill background
val CadTurquoise = Color(0xFF1DE9B6)      // Snap / OSNAP / Ortho confirmation
val CadTurquoiseContainer = Color(0xFF0A2E26)

// Semantic CAD Drafting Colors
val CadAmber = Color(0xFFFFB300)          // Grips, selection highlight, measure
val CadAmberContainer = Color(0xFF332400)
val CadCoral = Color(0xFFFF5252)          // Delete, locked, error
val CadCoralContainer = Color(0xFF381414)
val CadBlue = Color(0xFF448AFF)           // 3D Z/axis/info
val CadGreen = Color(0xFF69F0AE)          // Success / saved
val CadViolet = Color(0xFFB388FF)         // Dimensions / hatch accent

// Text & Iconography
val CadTextPrimary = Color(0xFFE6EDF3)
val CadTextSecondary = Color(0xFF94A0B2)
val CadTextTertiary = Color(0xFF626F82)

// AutoCAD Standard Layer Palette (ACI Subset)
val AciColorPalette: List<Pair<Int, Color>> = listOf(
    7 to Color(0xFFFFFFFF),   // White (ACI 7)
    1 to Color(0xFFFF5252),   // Red
    2 to Color(0xFFFFEA00),   // Yellow
    3 to Color(0xFF69F0AE),   // Green
    4 to Color(0xFF00E5FF),   // Cyan
    5 to Color(0xFF448AFF),   // Blue
    6 to Color(0xFFFF4081),   // Magenta
    30 to Color(0xFFFFAB40),  // Orange
    40 to Color(0xFFFFD740),  // Amber
    8 to Color(0xFF90A4AE),   // Dark Gray
    9 to Color(0xFFCFD8DC),   // Light Gray
    140 to Color(0xFF1DE9B6)  // Turquoise
)

fun aciToColor(aci: Int): Color {
    return AciColorPalette.firstOrNull { it.first == aci }?.second ?: Color.White
}

fun aciToIntArgb(aci: Int): Int {
    val c = aciToColor(aci)
    return android.graphics.Color.argb(
        255,
        (c.red * 255).toInt(),
        (c.green * 255).toInt(),
        (c.blue * 255).toInt()
    )
}
