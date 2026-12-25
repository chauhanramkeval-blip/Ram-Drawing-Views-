package com.example.cad.model

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class Vec2(val x: Double = 0.0, val y: Double = 0.0) {
    operator fun plus(other: Vec2) = Vec2(x + other.x, y + other.y)
    operator fun minus(other: Vec2) = Vec2(x - other.x, y - other.y)
    operator fun times(scalar: Double) = Vec2(x * scalar, y * scalar)
    operator fun div(scalar: Double) = if (abs(scalar) < 1e-12) Vec2(0.0, 0.0) else Vec2(x / scalar, y / scalar)

    fun length(): Double = hypot(x, y)
    fun distanceTo(other: Vec2): Double = hypot(x - other.x, y - other.y)
    fun normalized(): Vec2 {
        val len = length()
        return if (len < 1e-12) Vec2(0.0, 0.0) else Vec2(x / len, y / len)
    }
    fun dot(other: Vec2): Double = x * other.x + y * other.y
    fun cross(other: Vec2): Double = x * other.y - y * other.x
    fun angleRad(): Double = atan2(y, x)
    fun rotateAround(center: Vec2, angleRad: Double): Vec2 {
        val dx = x - center.x
        val dy = y - center.y
        val c = cos(angleRad)
        val s = sin(angleRad)
        return Vec2(center.x + dx * c - dy * s, center.y + dx * s + dy * c)
    }
    fun mirrorAcross(a: Vec2, b: Vec2): Vec2 {
        val dir = (b - a).normalized()
        if (dir.length() < 1e-12) return this
        val rel = this - a
        val proj = dir * rel.dot(dir)
        val perp = rel - proj
        return a + proj - perp
    }
    fun scaleAround(center: Vec2, factor: Double): Vec2 =
        center + (this - center) * factor

    fun midpointTo(other: Vec2): Vec2 = Vec2((x + other.x) * 0.5, (y + other.y) * 0.5)
}

data class Vec3(val x: Double = 0.0, val y: Double = 0.0, val z: Double = 0.0) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Double) = Vec3(x * s, y * s, z * s)
    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )
    fun length(): Double = kotlin.math.sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3 {
        val l = length()
        return if (l < 1e-12) Vec3(0.0, 0.0, 1.0) else Vec3(x / l, y / l, z / l)
    }
}

data class Bounds2D(
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double
) {
    val width: Double get() = maxX - minX
    val height: Double get() = maxY - minY
    val center: Vec2 get() = Vec2((minX + maxX) * 0.5, (minY + maxY) * 0.5)

    fun union(other: Bounds2D): Bounds2D = Bounds2D(
        min(minX, other.minX),
        min(minY, other.minY),
        max(maxX, other.maxX),
        max(maxY, other.maxY)
    )

    fun expand(margin: Double): Bounds2D = Bounds2D(
        minX - margin,
        minY - margin,
        maxX + margin,
        maxY + margin
    )

    fun contains(p: Vec2): Boolean =
        p.x in minX..maxX && p.y in minY..maxY

    fun intersects(other: Bounds2D): Boolean =
        !(other.maxX < minX || other.minX > maxX || other.maxY < minY || other.minY > maxY)

    companion object {
        fun fromPoints(points: List<Vec2>): Bounds2D? {
            if (points.isEmpty()) return null
            var minX = points[0].x
            var minY = points[0].y
            var maxX = points[0].x
            var maxY = points[0].y
            for (p in points) {
                if (p.x < minX) minX = p.x
                if (p.y < minY) minY = p.y
                if (p.x > maxX) maxX = p.x
                if (p.y > maxY) maxY = p.y
            }
            return Bounds2D(minX, minY, maxX, maxY)
        }
    }
}

enum class CadUnit(val symbol: String, val label: String, val toMmFactor: Double, val dxfCode: Int) {
    MM("mm", "Millimeters", 1.0, 4),
    CM("cm", "Centimeters", 10.0, 5),
    M("m", "Meters", 1000.0, 6),
    INCH("in", "Inches", 25.4, 1),
    FEET("ft", "Feet", 304.8, 2);

    fun fromMm(mm: Double): Double = mm / toMmFactor
    fun toMm(value: Double): Double = value * toMmFactor
    fun convert(value: Double, target: CadUnit): Double = target.fromMm(toMm(value))
}

enum class CadLinetype(val dxfName: String, val label: String, val dashPatternPx: FloatArray?) {
    CONTINUOUS("CONTINUOUS", "Continuous", null),
    DASHED("DASHED", "Dashed", floatArrayOf(18f, 10f)),
    HIDDEN("HIDDEN", "Hidden", floatArrayOf(10f, 8f)),
    CENTER("CENTER", "Center", floatArrayOf(28f, 8f, 6f, 8f)),
    DASHDOT("DASHDOT", "Dash-Dot", floatArrayOf(20f, 8f, 4f, 8f)),
    DOTTED("DOTTED", "Dotted", floatArrayOf(4f, 8f)),
    PHANTOM("PHANTOM", "Phantom", floatArrayOf(28f, 8f, 6f, 8f, 6f, 8f));

    companion object {
        fun fromDxf(name: String?): CadLinetype =
            entries.firstOrNull { it.dxfName.equals(name?.trim(), ignoreCase = true) } ?: CONTINUOUS
    }
}

enum class HatchPattern(val dxfName: String, val label: String) {
    ANSI31("ANSI31", "Diagonal 45°"),
    ANSI32("ANSI32", "Double Diagonal"),
    CROSS("NET", "Cross Grid"),
    HORIZONTAL("LINE", "Horizontal Lines"),
    VERTICAL("VERT", "Vertical Lines"),
    SOLID("SOLID", "Solid Fill"),
    CONCRETE("AR-CONC", "Concrete Dots");

    companion object {
        fun fromDxf(name: String?): HatchPattern =
            entries.firstOrNull { it.dxfName.equals(name?.trim(), ignoreCase = true) } ?: ANSI31
    }
}

data class CadLayer(
    val name: String,
    val colorAci: Int = 7,
    val linetype: CadLinetype = CadLinetype.CONTINUOUS,
    val lineWeightMm: Float = 0.25f,
    val transparency: Float = 0f, // 0f opaque .. 0.9f transparent
    val isVisible: Boolean = true,
    val isFrozen: Boolean = false,
    val isLocked: Boolean = false
)

data class TextStyle(
    val name: String = "Standard",
    val height: Double = 12.0,
    val widthFactor: Double = 1.0,
    val obliqueDeg: Double = 0.0
)

data class DimensionStyle(
    val name: String = "ISO-25",
    val arrowSize: Double = 6.0,
    val textHeight: Double = 10.0,
    val extensionOffset: Double = 3.0,
    val precision: Int = 2,
    val unitSuffix: Boolean = true
)

data class CadBlock(
    val name: String,
    val basePoint: Vec2 = Vec2(0.0, 0.0),
    val entities: List<CadEntity> = emptyList(),
    val description: String = ""
)

enum class OsnapType(val label: String, val shortCode: String) {
    ENDPOINT("Endpoint", "END"),
    MIDPOINT("Midpoint", "MID"),
    CENTER("Center", "CEN"),
    INTERSECTION("Intersection", "INT"),
    PERPENDICULAR("Perpendicular", "PER"),
    TANGENT("Tangent", "TAN"),
    NEAREST("Nearest", "NEA")
}

data class OsnapResult(
    val point: Vec2,
    val type: OsnapType,
    val sourceEntityId: String? = null
)

data class UcsDefinition(
    val origin: Vec2 = Vec2(0.0, 0.0),
    val rotationDeg: Double = 0.0
)

data class XrefEntry(
    val id: String,
    val name: String,
    val uriString: String,
    val isImageUnderlay: Boolean = false,
    val isPdfUnderlay: Boolean = false,
    val insertionPoint: Vec2 = Vec2(0.0, 0.0),
    val scale: Double = 1.0,
    val opacity: Float = 0.65f,
    val isVisible: Boolean = true
)

data class DwgHeaderInfo(
    val signature: String,
    val autoCadVersion: String,
    val isSupportedBinary: Boolean,
    val fileSizeBytes: Long,
    val hasEmbeddedPreview: Boolean,
    val previewOffsetBytes: Int = -1,
    val maintenanceVersion: Int = 0,
    val codePage: Int = 0,
    val notes: String = "",
    val previewFormat: String? = null,
    val sectionCount: Int = 0,
    val needsDwgConversion: Boolean = false,
    val nativeEngineStatus: String = "Native LibreDWG (.so) not bundled"
)

enum class LayoutMode(val label: String) {
    MODEL("Model"),
    LAYOUT1("Layout1")
}

enum class SelectionFilterType(val label: String) {
    ALL("All Entities"),
    LINES("Lines & Polylines"),
    CURVES("Circles, Arcs & Ellipses"),
    ANNOTATIONS("Text & Dimensions"),
    HATCH("Hatches"),
    BLOCKS("Blocks")
}

enum class ArrayMode(val label: String) {
    RECTANGULAR("Rectangular"),
    POLAR("Polar")
}

enum class CadBooleanOp(val label: String) {
    NONE("Solid"),
    UNION("Union"),
    SUBTRACT("Subtract"),
    INTERSECT("Intersect")
}
