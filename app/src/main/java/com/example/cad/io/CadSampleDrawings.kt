package com.example.cad.io

import com.example.cad.engine.CadGeometry
import com.example.cad.model.*

/**
 * Generates authentic, fully editable vector CAD drawings saved directly as real ASCII DXF files
 * so first-time users can immediately open, pan, zoom, edit, measure, extrude to 3D, and export.
 */
object CadSampleDrawings {

    fun apartmentFloorplan(): CadDocument {
        val entities = mutableListOf<CadEntity>(
            // Exterior structural walls
            PolylineEntity(
                layerName = "WALLS",
                vertices = listOf(Vec2(0.0, 0.0), Vec2(600.0, 0.0), Vec2(600.0, 420.0), Vec2(0.0, 420.0)),
                isClosed = true
            ),
            PolylineEntity(
                layerName = "WALLS",
                vertices = listOf(Vec2(15.0, 15.0), Vec2(585.0, 15.0), Vec2(585.0, 405.0), Vec2(15.0, 405.0)),
                isClosed = true
            ),
            // Interior partition walls
            LineEntity(layerName = "WALLS", start = Vec2(280.0, 15.0), end = Vec2(280.0, 260.0)),
            LineEntity(layerName = "WALLS", start = Vec2(280.0, 330.0), end = Vec2(280.0, 405.0)),
            LineEntity(layerName = "WALLS", start = Vec2(280.0, 210.0), end = Vec2(585.0, 210.0)),
            LineEntity(layerName = "WALLS", start = Vec2(15.0, 220.0), end = Vec2(170.0, 220.0)),
            LineEntity(layerName = "WALLS", start = Vec2(230.0, 220.0), end = Vec2(280.0, 220.0)),
            // Floor hatch in bathroom / foyer
            HatchEntity(
                layerName = "HATCH",
                boundary = listOf(Vec2(15.0, 220.0), Vec2(280.0, 220.0), Vec2(280.0, 405.0), Vec2(15.0, 405.0)),
                pattern = HatchPattern.CROSS,
                scale = 1.0,
                angleDeg = 45.0
            ),
            // Doors & Windows (real Block References)
            BlockRefEntity(layerName = "DOORS", blockName = "DOOR_90", insertionPoint = Vec2(15.0, 90.0), scaleX = 0.85, scaleY = 0.85, rotationDeg = 0.0),
            BlockRefEntity(layerName = "DOORS", blockName = "DOOR_90", insertionPoint = Vec2(280.0, 260.0), scaleX = 0.72, scaleY = 0.72, rotationDeg = -90.0),
            BlockRefEntity(layerName = "DOORS", blockName = "WINDOW_120", insertionPoint = Vec2(140.0, 412.0), scaleX = 1.0, scaleY = 1.0),
            BlockRefEntity(layerName = "DOORS", blockName = "WINDOW_120", insertionPoint = Vec2(430.0, 412.0), scaleX = 1.0, scaleY = 1.0),
            BlockRefEntity(layerName = "DOORS", blockName = "WINDOW_120", insertionPoint = Vec2(440.0, 8.0), scaleX = 1.1, scaleY = 1.0),
            BlockRefEntity(layerName = "ANNOTATIONS", blockName = "NORTH_ARROW", insertionPoint = Vec2(690.0, 340.0), scaleX = 1.0, scaleY = 1.0),
            // Labels
            TextEntity(layerName = "ANNOTATIONS", position = Vec2(95.0, 115.0), text = "LIVING ROOM\n26.5 m²", height = 14.0, isMultiline = true),
            TextEntity(layerName = "ANNOTATIONS", position = Vec2(85.0, 315.0), text = "KITCHEN & DINING\n18.2 m²", height = 13.0, isMultiline = true),
            TextEntity(layerName = "ANNOTATIONS", position = Vec2(380.0, 115.0), text = "MASTER BEDROOM\n21.0 m²", height = 14.0, isMultiline = true),
            TextEntity(layerName = "ANNOTATIONS", position = Vec2(385.0, 305.0), text = "STUDIO / BATH\n17.4 m²", height = 13.0, isMultiline = true),
            // Dimensions
            DimensionEntity(
                layerName = "DIMENSIONS", kind = DimensionKind.LINEAR,
                p1 = Vec2(0.0, 0.0), p2 = Vec2(600.0, 0.0), dimLinePoint = Vec2(300.0, -55.0),
                measuredValue = 600.0
            ),
            DimensionEntity(
                layerName = "DIMENSIONS", kind = DimensionKind.LINEAR,
                p1 = Vec2(0.0, 0.0), p2 = Vec2(0.0, 420.0), dimLinePoint = Vec2(-65.0, 210.0),
                measuredValue = 420.0
            ),
            LeaderEntity(
                layerName = "ANNOTATIONS",
                points = listOf(Vec2(15.0, 405.0), Vec2(-35.0, 465.0), Vec2(-130.0, 465.0)),
                label = "EXT WALL 150MM"
            )
        )
        return CadDocument(
            id = "sample_floorplan",
            name = "Residential_Floorplan_A1",
            entities = entities,
            unit = CadUnit.CM,
            fileFormat = "DXF"
        )
    }

    fun mechanicalFlange(): CadDocument {
        val entities = mutableListOf<CadEntity>(
            // Centerlines
            LineEntity(layerName = "CENTERLINE", start = Vec2(-190.0, 0.0), end = Vec2(190.0, 0.0)),
            LineEntity(layerName = "CENTERLINE", start = Vec2(0.0, -190.0), end = Vec2(0.0, 190.0)),
            // Main Flange Circles
            CircleEntity(layerName = "WALLS", center = Vec2(0.0, 0.0), radius = 150.0),
            CircleEntity(layerName = "WALLS", center = Vec2(0.0, 0.0), radius = 92.0),
            CircleEntity(layerName = "0", center = Vec2(0.0, 0.0), radius = 58.0),
            CircleEntity(layerName = "CENTERLINE", center = Vec2(0.0, 0.0), radius = 122.0, linetype = CadLinetype.CENTER),
            // Keyway slot
            PolylineEntity(
                layerName = "0",
                vertices = listOf(Vec2(-12.0, 56.0), Vec2(12.0, 56.0), Vec2(12.0, 72.0), Vec2(-12.0, 72.0)),
                isClosed = true
            ),
            // Cross-hatched hub ring
            HatchEntity(
                layerName = "HATCH",
                boundary = CadGeometry.polygonVertices(Vec2(0.0, 0.0), 92.0, 20),
                pattern = HatchPattern.ANSI31,
                scale = 1.0,
                angleDeg = 45.0
            ),
            // 8 Bolt holes + Hex Bolt blocks on bolt circle
            *(0 until 8).flatMap { i ->
                val p = CadGeometry.pointOnCircle(Vec2(0.0, 0.0), 122.0, i * 45.0)
                listOf(
                    CircleEntity(layerName = "DOORS", center = p, radius = 13.0),
                    BlockRefEntity(layerName = "DOORS", blockName = "HEX_BOLT", insertionPoint = p, scaleX = 0.52, scaleY = 0.52, rotationDeg = i * 45.0)
                )
            }.toTypedArray(),
            // Annotations & Dimensions
            DimensionEntity(
                layerName = "DIMENSIONS", kind = DimensionKind.DIAMETER,
                p1 = Vec2(-150.0, 0.0), p2 = Vec2(150.0, 0.0), dimLinePoint = Vec2(0.0, -185.0),
                measuredValue = 300.0
            ),
            DimensionEntity(
                layerName = "DIMENSIONS", kind = DimensionKind.RADIUS,
                p1 = Vec2(0.0, 0.0), p2 = Vec2(65.0, 65.0), dimLinePoint = Vec2(140.0, 140.0),
                measuredValue = 92.0
            ),
            LeaderEntity(
                layerName = "ANNOTATIONS",
                points = listOf(Vec2(122.0, 0.0), Vec2(185.0, 75.0), Vec2(250.0, 75.0)),
                label = "8× Ø26 PCD 244"
            ),
            TextEntity(layerName = "ANNOTATIONS", position = Vec2(-145.0, 185.0), text = "ISO FLANGE COUPLING — MAT: 316L", height = 12.0),
            // Pre-seeded 3D solid equivalent for instant 3D workspace viewing
            Solid3DEntity(
                layerName = "3D_SOLIDS", colorAci = 4, kind = Solid3DKind.EXTRUDE,
                profilePoints = CadGeometry.polygonVertices(Vec2(0.0, 0.0), 145.0, 24),
                height = 24.0
            ),
            Solid3DEntity(
                layerName = "3D_SOLIDS", colorAci = 140, kind = Solid3DKind.EXTRUDE,
                profilePoints = CadGeometry.polygonVertices(Vec2(0.0, 0.0), 75.0, 20),
                height = 55.0, baseElevation = 24.0
            )
        )
        return CadDocument(
            id = "sample_flange",
            name = "Mechanical_Flange_M16",
            entities = entities,
            unit = CadUnit.MM,
            fileFormat = "DXF"
        )
    }
}
