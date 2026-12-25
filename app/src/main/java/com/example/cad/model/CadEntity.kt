package com.example.cad.model

import java.util.UUID

sealed class CadEntity {
    abstract val id: String
    abstract val layerName: String
    abstract val colorAci: Int? // null = BYLAYER
    abstract val linetype: CadLinetype? // null = BYLAYER
    abstract val lineWeightMm: Float? // null = BYLAYER
    abstract val spaceLayout: LayoutMode
}

data class LineEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val start: Vec2,
    val end: Vec2
) : CadEntity()

data class PolylineEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val vertices: List<Vec2>,
    val isClosed: Boolean = false
) : CadEntity()

data class CircleEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val center: Vec2,
    val radius: Double
) : CadEntity()

data class ArcEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val center: Vec2,
    val radius: Double,
    val startAngleDeg: Double,
    val endAngleDeg: Double
) : CadEntity()

data class EllipseEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val center: Vec2,
    val radiusX: Double,
    val radiusY: Double,
    val rotationDeg: Double = 0.0
) : CadEntity()

data class SplineEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val controlPoints: List<Vec2>,
    val isClosed: Boolean = false
) : CadEntity()

data class PointEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val position: Vec2
) : CadEntity()

data class RayEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val origin: Vec2,
    val direction: Vec2,
    val isInfiniteBothWays: Boolean = false // false = RAY, true = XLINE
) : CadEntity()

data class DonutEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val center: Vec2,
    val innerRadius: Double,
    val outerRadius: Double
) : CadEntity()

data class HatchEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val boundary: List<Vec2>,
    val pattern: HatchPattern = HatchPattern.ANSI31,
    val scale: Double = 1.0,
    val angleDeg: Double = 45.0
) : CadEntity()

data class TextEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val position: Vec2,
    val text: String,
    val height: Double = 12.0,
    val rotationDeg: Double = 0.0,
    val isMultiline: Boolean = false,
    val styleName: String = "Standard"
) : CadEntity()

enum class DimensionKind(val label: String) {
    LINEAR("Linear"),
    ALIGNED("Aligned"),
    ANGULAR("Angular"),
    RADIUS("Radius"),
    DIAMETER("Diameter"),
    ARC("Arc Length"),
    ORDINATE("Ordinate"),
    BASELINE("Baseline"),
    CONTINUE("Continue")
}

data class DimensionEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "DIMENSIONS",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val kind: DimensionKind,
    val p1: Vec2,
    val p2: Vec2,
    val dimLinePoint: Vec2,
    val measuredValue: Double,
    val overrideText: String? = null,
    val styleName: String = "ISO-25"
) : CadEntity()

data class LeaderEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "ANNOTATIONS",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val points: List<Vec2>,
    val label: String,
    val isMultiLeader: Boolean = false,
    val textHeight: Double = 10.0
) : CadEntity()

data class BlockRefEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "0",
    override val colorAci: Int? = null,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val blockName: String,
    val insertionPoint: Vec2,
    val scaleX: Double = 1.0,
    val scaleY: Double = 1.0,
    val rotationDeg: Double = 0.0
) : CadEntity()

enum class Solid3DKind(val label: String) {
    EXTRUDE("Extrude"),
    REVOLVE("Revolve"),
    SWEEP("Sweep"),
    LOFT("Loft"),
    PRESSPULL("PressPull")
}

data class Solid3DEntity(
    override val id: String = newEntityId(),
    override val layerName: String = "3D_SOLIDS",
    override val colorAci: Int? = 4,
    override val linetype: CadLinetype? = null,
    override val lineWeightMm: Float? = null,
    override val spaceLayout: LayoutMode = LayoutMode.MODEL,
    val kind: Solid3DKind,
    val profilePoints: List<Vec2>,
    val height: Double = 40.0,
    val baseElevation: Double = 0.0,
    val rotationXDeg: Double = 0.0,
    val rotationYDeg: Double = 0.0,
    val rotationZDeg: Double = 0.0,
    val offset3D: Vec3 = Vec3(0.0, 0.0, 0.0),
    val topScale: Double = 1.0, // for Loft / taper
    val revolveAngleDeg: Double = 360.0,
    val booleanOp: CadBooleanOp = CadBooleanOp.NONE
) : CadEntity()

fun newEntityId(): String = UUID.randomUUID().toString().take(12)

fun CadEntity.typeLabel(): String = when (this) {
    is LineEntity -> "Line"
    is PolylineEntity -> if (isClosed) "Polyline (Closed)" else "Polyline"
    is CircleEntity -> "Circle"
    is ArcEntity -> "Arc"
    is EllipseEntity -> "Ellipse"
    is SplineEntity -> "Spline"
    is PointEntity -> "Point"
    is RayEntity -> if (isInfiniteBothWays) "XLine" else "Ray"
    is DonutEntity -> "Donut"
    is HatchEntity -> "Hatch (${pattern.label})"
    is TextEntity -> if (isMultiline) "MText" else "Text"
    is DimensionEntity -> "Dim (${kind.label})"
    is LeaderEntity -> if (isMultiLeader) "MLeader" else "Leader"
    is BlockRefEntity -> "Block ($blockName)"
    is Solid3DEntity -> "3D ${kind.label}"
}
