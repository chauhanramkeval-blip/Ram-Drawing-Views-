package com.dwgpro.engine

/** Drawing space classification matching DWG Model Space vs Paper Space layouts. */
enum class DwgSpace {
    MODEL,
    PAPER
}

/** CAD layer definition with AutoCAD ACI color index and ARGB override support. */
data class DwgLayer(
    val name: String,
    val aciColor: Int = 7,
    val argbColor: Long = 0xFFFFFFFFL,
    val lineWeightHundredthsMm: Int = 25,
    val linetypeName: String = "Continuous",
    val transparencyPercent: Int = 0, // 0 = opaque, 90 = max AutoCAD transparency
    val isVisible: Boolean = true,
    val isFrozen: Boolean = false,
    val isLocked: Boolean = false,
    val isPlottable: Boolean = true,
    val description: String = ""
)

data class DwgLinetype(
    val name: String,
    val description: String = "",
    val dashPattern: List<Double> = emptyList()
) {
    val isContinuous: Boolean get() = dashPattern.isEmpty() || name.equals("Continuous", ignoreCase = true)
}

data class DwgTextStyle(
    val name: String,
    val fontFamily: String = "txt.shx",
    val height: Double = 0.0,
    val widthFactor: Double = 1.0,
    val obliqueAngleDeg: Double = 0.0,
    val isBigFont: Boolean = false
)

data class DwgDimensionStyle(
    val name: String = "Standard",
    val arrowSize: Double = 2.5,
    val textHeight: Double = 2.5,
    val textOffset: Double = 0.625,
    val precision: Int = 2,
    val linearScale: Double = 1.0,
    val unitSuffix: String = ""
)

data class DwgLayout(
    val name: String,
    val space: DwgSpace,
    val tabOrder: Int,
    val plotPaperWidthMm: Double = 420.0,
    val plotPaperHeightMm: Double = 297.0,
    val viewportBounds: DwgBounds? = null
)
