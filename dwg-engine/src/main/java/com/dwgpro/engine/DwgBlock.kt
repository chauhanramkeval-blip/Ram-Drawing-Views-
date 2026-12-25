package com.dwgpro.engine

data class DwgBlockAttribute(
    val tag: String,
    val prompt: String = "",
    val defaultValue: String = "",
    val position: DwgVec3 = DwgVec3.ZERO,
    val height: Double = 2.5
)

data class DwgBlock(
    val name: String,
    val basePoint: DwgVec3 = DwgVec3.ZERO,
    val entities: List<DwgEntity> = emptyList(),
    val attributes: List<DwgBlockAttribute> = emptyList(),
    val description: String = "",
    val isAnonymous: Boolean = false,
    val isXref: Boolean = false,
    val isXrefBound: Boolean = false,
    val xrefPath: String = ""
)

data class DwgImageReference(
    val name: String,
    val sourceUri: String,
    val insertionPoint: DwgVec3 = DwgVec3.ZERO,
    val widthUnits: Double = 100.0,
    val heightUnits: Double = 100.0,
    val rotationDeg: Double = 0.0,
    val transparencyPercent: Int = 0,
    val layerName: String = "0",
    val isVisible: Boolean = true
)
