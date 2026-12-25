package com.example.cad.model

data class CadDocument(
    val id: String,
    val name: String,
    val entities: List<CadEntity> = emptyList(),
    val layers: List<CadLayer> = defaultLayers(),
    val currentLayerName: String = "0",
    val blocks: List<CadBlock> = defaultBlocks(),
    val textStyles: List<TextStyle> = listOf(TextStyle()),
    val dimensionStyles: List<DimensionStyle> = listOf(DimensionStyle()),
    val unit: CadUnit = CadUnit.MM,
    val ucs: UcsDefinition = UcsDefinition(),
    val xrefs: List<XrefEntry> = emptyList(),
    val activeLayout: LayoutMode = LayoutMode.MODEL,
    val dwgHeaderInfo: DwgHeaderInfo? = null,
    val fileFormat: String = "DXF",
    val lastModified: Long = System.currentTimeMillis(),
    val scaleLabel: String = "1:1",
    val isReadOnlyDwgStub: Boolean = false,
    val sourceDwgPath: String? = null
) {
    fun getLayer(name: String): CadLayer =
        layers.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: layers.first()

    fun getBlock(name: String): CadBlock? =
        blocks.firstOrNull { it.name.equals(name, ignoreCase = true) }

    fun isEntityVisible(entity: CadEntity): Boolean {
        if (entity.spaceLayout != activeLayout && activeLayout == LayoutMode.MODEL) return false
        val layer = getLayer(entity.layerName)
        return layer.isVisible && !layer.isFrozen
    }

    fun isEntityEditable(entity: CadEntity): Boolean {
        val layer = getLayer(entity.layerName)
        return layer.isVisible && !layer.isFrozen && !layer.isLocked
    }

    fun resolveColorAci(entity: CadEntity): Int =
        entity.colorAci ?: getLayer(entity.layerName).colorAci

    fun resolveLinetype(entity: CadEntity): CadLinetype =
        entity.linetype ?: getLayer(entity.layerName).linetype

    fun resolveLineWeight(entity: CadEntity): Float =
        entity.lineWeightMm ?: getLayer(entity.layerName).lineWeightMm

    companion object {
        fun defaultLayers(): List<CadLayer> = listOf(
            CadLayer(name = "0", colorAci = 7, lineWeightMm = 0.25f),
            CadLayer(name = "WALLS", colorAci = 4, lineWeightMm = 0.40f),
            CadLayer(name = "DOORS", colorAci = 30, lineWeightMm = 0.20f),
            CadLayer(name = "DIMENSIONS", colorAci = 2, lineWeightMm = 0.15f),
            CadLayer(name = "ANNOTATIONS", colorAci = 140, lineWeightMm = 0.18f),
            CadLayer(name = "CENTERLINE", colorAci = 1, linetype = CadLinetype.CENTER, lineWeightMm = 0.13f),
            CadLayer(name = "HATCH", colorAci = 8, lineWeightMm = 0.10f),
            CadLayer(name = "3D_SOLIDS", colorAci = 4, lineWeightMm = 0.30f)
        )

        fun defaultBlocks(): List<CadBlock> = listOf(
            CadBlock(
                name = "DOOR_90",
                description = "900mm Architectural Swing Door",
                entities = listOf(
                    LineEntity(start = Vec2(0.0, 0.0), end = Vec2(0.0, 90.0), colorAci = 30),
                    ArcEntity(center = Vec2(0.0, 0.0), radius = 90.0, startAngleDeg = 0.0, endAngleDeg = 90.0, colorAci = 30)
                )
            ),
            CadBlock(
                name = "WINDOW_120",
                description = "1200mm Double-Glazed Window",
                entities = listOf(
                    LineEntity(start = Vec2(-60.0, -8.0), end = Vec2(60.0, -8.0), colorAci = 4),
                    LineEntity(start = Vec2(-60.0, 8.0), end = Vec2(60.0, 8.0), colorAci = 4),
                    LineEntity(start = Vec2(-60.0, 0.0), end = Vec2(60.0, 0.0), colorAci = 9),
                    LineEntity(start = Vec2(-60.0, -8.0), end = Vec2(-60.0, 8.0), colorAci = 4),
                    LineEntity(start = Vec2(60.0, -8.0), end = Vec2(60.0, 8.0), colorAci = 4)
                )
            ),
            CadBlock(
                name = "HEX_BOLT",
                description = "M16 Hex Bolt Top View",
                entities = listOf(
                    CircleEntity(center = Vec2(0.0, 0.0), radius = 14.0, colorAci = 7),
                    PolylineEntity(
                        vertices = (0 until 6).map { i ->
                            val a = Math.toRadians(i * 60.0)
                            Vec2(24.0 * kotlin.math.cos(a), 24.0 * kotlin.math.sin(a))
                        },
                        isClosed = true,
                        colorAci = 4
                    ),
                    LineEntity(start = Vec2(-30.0, 0.0), end = Vec2(30.0, 0.0), colorAci = 1, linetype = CadLinetype.CENTER),
                    LineEntity(start = Vec2(0.0, -30.0), end = Vec2(0.0, 30.0), colorAci = 1, linetype = CadLinetype.CENTER)
                )
            ),
            CadBlock(
                name = "NORTH_ARROW",
                description = "Architectural North Arrow",
                entities = listOf(
                    CircleEntity(center = Vec2(0.0, 0.0), radius = 35.0, colorAci = 7),
                    PolylineEntity(
                        vertices = listOf(Vec2(0.0, 50.0), Vec2(-16.0, -15.0), Vec2(0.0, -5.0), Vec2(16.0, -15.0)),
                        isClosed = true,
                        colorAci = 140
                    ),
                    TextEntity(position = Vec2(-8.0, 58.0), text = "N", height = 22.0, colorAci = 140)
                )
            )
        )
    }
}
