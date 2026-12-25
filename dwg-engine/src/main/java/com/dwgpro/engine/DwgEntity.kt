package com.dwgpro.engine

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

data class DwgVec2(val x: Double, val y: Double) {
    fun distanceTo(other: DwgVec2): Double = hypot(other.x - x, other.y - y)
    operator fun plus(other: DwgVec2): DwgVec2 = DwgVec2(x + other.x, y + other.y)
    operator fun minus(other: DwgVec2): DwgVec2 = DwgVec2(x - other.x, y - other.y)

    fun rotateAround(pivot: DwgVec2, radians: Double): DwgVec2 {
        val dx = x - pivot.x
        val dy = y - pivot.y
        val c = cos(radians)
        val s = sin(radians)
        return DwgVec2(pivot.x + dx * c - dy * s, pivot.y + dx * s + dy * c)
    }

    fun scaleAround(pivot: DwgVec2, factor: Double): DwgVec2 =
        DwgVec2(pivot.x + (x - pivot.x) * factor, pivot.y + (y - pivot.y) * factor)

    companion object {
        val ZERO = DwgVec2(0.0, 0.0)
    }
}

data class DwgVec3(val x: Double, val y: Double, val z: Double = 0.0) {
    fun toVec2(): DwgVec2 = DwgVec2(x, y)

    fun translate(dx: Double, dy: Double, dz: Double = 0.0): DwgVec3 =
        DwgVec3(x + dx, y + dy, z + dz)

    fun rotateZ(pivot: DwgVec2, radians: Double): DwgVec3 {
        val r = toVec2().rotateAround(pivot, radians)
        return DwgVec3(r.x, r.y, z)
    }

    fun scaleAround(pivot: DwgVec2, factor: Double): DwgVec3 {
        val s = toVec2().scaleAround(pivot, factor)
        return DwgVec3(s.x, s.y, z * factor)
    }

    companion object {
        val ZERO = DwgVec3(0.0, 0.0, 0.0)
    }
}

data class DwgBounds(val minX: Double, val minY: Double, val maxX: Double, val maxY: Double) {
    val width: Double get() = max(0.0, maxX - minX)
    val height: Double get() = max(0.0, maxY - minY)
    val center: DwgVec2 get() = DwgVec2((minX + maxX) * 0.5, (minY + maxY) * 0.5)

    fun intersects(other: DwgBounds): Boolean =
        maxX >= other.minX && minX <= other.maxX && maxY >= other.minY && minY <= other.maxY

    fun expand(padding: Double): DwgBounds =
        DwgBounds(minX - padding, minY - padding, maxX + padding, maxY + padding)

    fun union(other: DwgBounds): DwgBounds =
        DwgBounds(
            minX = min(minX, other.minX),
            minY = min(minY, other.minY),
            maxX = max(maxX, other.maxX),
            maxY = max(maxY, other.maxY)
        )

    companion object {
        fun ofPoints(points: List<DwgVec2>): DwgBounds? {
            if (points.isEmpty()) return null
            var minX = Double.POSITIVE_INFINITY
            var minY = Double.POSITIVE_INFINITY
            var maxX = Double.NEGATIVE_INFINITY
            var maxY = Double.NEGATIVE_INFINITY
            for (p in points) {
                if (p.x < minX) minX = p.x
                if (p.y < minY) minY = p.y
                if (p.x > maxX) maxX = p.x
                if (p.y > maxY) maxY = p.y
            }
            return DwgBounds(minX, minY, maxX, maxY)
        }
    }
}

data class DwgEntityMetadata(
    val handle: String,
    val layerName: String = "0",
    val space: DwgSpace = DwgSpace.MODEL,
    val layoutName: String = "Model",
    val colorArgb: Long? = null, // null => BYLAYER
    val linetypeOverride: String? = null, // null => BYLAYER
    val lineWeightOverride: Int? = null, // null => BYLAYER
    val transparencyOverridePercent: Int? = null, // null => BYLAYER
    val extendedData: Map<String, String> = emptyMap(),
    val isVisible: Boolean = true
)

enum class DwgEntityType {
    LINE,
    POLYLINE,
    LWPOLYLINE,
    CIRCLE,
    ARC,
    ELLIPSE,
    SPLINE,
    POINT,
    TEXT,
    MTEXT,
    DIMENSION,
    HATCH,
    SOLID,
    INSERT,
    BLOCK_REF,
    SOLID_3D,
    FACE_3D,
    MESH,
    SURFACE,
    REGION,
    PROXY_UNKNOWN
}

sealed interface DwgEntity {
    val meta: DwgEntityMetadata
    val entityType: DwgEntityType

    fun bounds(): DwgBounds
    fun withMeta(newMeta: DwgEntityMetadata): DwgEntity
    fun translated(dx: Double, dy: Double, dz: Double = 0.0): DwgEntity
    fun rotated(pivot: DwgVec2, radians: Double): DwgEntity
    fun scaled(pivot: DwgVec2, factor: Double): DwgEntity

    // ---- 2D Entities ----

    data class Line(
        override val meta: DwgEntityMetadata,
        val start: DwgVec3,
        val end: DwgVec3
    ) : DwgEntity {
        override val entityType = DwgEntityType.LINE
        override fun bounds() = DwgBounds.ofPoints(listOf(start.toVec2(), end.toVec2()))!!
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) =
            copy(start = start.translate(dx, dy, dz), end = end.translate(dx, dy, dz))
        override fun rotated(pivot: DwgVec2, radians: Double) =
            copy(start = start.rotateZ(pivot, radians), end = end.rotateZ(pivot, radians))
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(start = start.scaleAround(pivot, factor), end = end.scaleAround(pivot, factor))
    }

    data class LwPolyline(
        override val meta: DwgEntityMetadata,
        val vertices: List<DwgVec2>,
        val bulges: List<Double> = emptyList(),
        val isClosed: Boolean = false,
        val constantWidth: Double = 0.0,
        val elevation: Double = 0.0
    ) : DwgEntity {
        override val entityType = DwgEntityType.LWPOLYLINE
        override fun bounds() = DwgBounds.ofPoints(vertices) ?: DwgBounds(0.0, 0.0, 0.0, 0.0)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) =
            copy(vertices = vertices.map { DwgVec2(it.x + dx, it.y + dy) }, elevation = elevation + dz)
        override fun rotated(pivot: DwgVec2, radians: Double) =
            copy(vertices = vertices.map { it.rotateAround(pivot, radians) })
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(vertices = vertices.map { it.scaleAround(pivot, factor) }, constantWidth = constantWidth * abs(factor))
    }

    data class Polyline3D(
        override val meta: DwgEntityMetadata,
        val vertices: List<DwgVec3>,
        val isClosed: Boolean = false
    ) : DwgEntity {
        override val entityType = DwgEntityType.POLYLINE
        override fun bounds() = DwgBounds.ofPoints(vertices.map { it.toVec2() }) ?: DwgBounds(0.0, 0.0, 0.0, 0.0)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) =
            copy(vertices = vertices.map { it.translate(dx, dy, dz) })
        override fun rotated(pivot: DwgVec2, radians: Double) =
            copy(vertices = vertices.map { it.rotateZ(pivot, radians) })
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(vertices = vertices.map { it.scaleAround(pivot, factor) })
    }

    data class Circle(
        override val meta: DwgEntityMetadata,
        val center: DwgVec3,
        val radius: Double
    ) : DwgEntity {
        override val entityType = DwgEntityType.CIRCLE
        override fun bounds() = DwgBounds(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) = copy(center = center.translate(dx, dy, dz))
        override fun rotated(pivot: DwgVec2, radians: Double) = copy(center = center.rotateZ(pivot, radians))
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(center = center.scaleAround(pivot, factor), radius = radius * abs(factor))
    }

    data class Arc(
        override val meta: DwgEntityMetadata,
        val center: DwgVec3,
        val radius: Double,
        val startAngleDeg: Double,
        val endAngleDeg: Double
    ) : DwgEntity {
        override val entityType = DwgEntityType.ARC
        override fun bounds() = DwgBounds(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) = copy(center = center.translate(dx, dy, dz))
        override fun rotated(pivot: DwgVec2, radians: Double): DwgEntity {
            val deg = Math.toDegrees(radians)
            return copy(
                center = center.rotateZ(pivot, radians),
                startAngleDeg = startAngleDeg + deg,
                endAngleDeg = endAngleDeg + deg
            )
        }
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(center = center.scaleAround(pivot, factor), radius = radius * abs(factor))
    }

    data class Ellipse(
        override val meta: DwgEntityMetadata,
        val center: DwgVec3,
        val majorRadius: Double,
        val minorRadius: Double,
        val rotationDeg: Double = 0.0
    ) : DwgEntity {
        override val entityType = DwgEntityType.ELLIPSE
        override fun bounds(): DwgBounds {
            val r = max(majorRadius, minorRadius)
            return DwgBounds(center.x - r, center.y - r, center.x + r, center.y + r)
        }
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) = copy(center = center.translate(dx, dy, dz))
        override fun rotated(pivot: DwgVec2, radians: Double) =
            copy(center = center.rotateZ(pivot, radians), rotationDeg = rotationDeg + Math.toDegrees(radians))
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(
                center = center.scaleAround(pivot, factor),
                majorRadius = majorRadius * abs(factor),
                minorRadius = minorRadius * abs(factor)
            )
    }

    data class Spline(
        override val meta: DwgEntityMetadata,
        val controlPoints: List<DwgVec3>,
        val degree: Int = 3,
        val isClosed: Boolean = false
    ) : DwgEntity {
        override val entityType = DwgEntityType.SPLINE
        override fun bounds() = DwgBounds.ofPoints(controlPoints.map { it.toVec2() }) ?: DwgBounds(0.0, 0.0, 0.0, 0.0)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) =
            copy(controlPoints = controlPoints.map { it.translate(dx, dy, dz) })
        override fun rotated(pivot: DwgVec2, radians: Double) =
            copy(controlPoints = controlPoints.map { it.rotateZ(pivot, radians) })
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(controlPoints = controlPoints.map { it.scaleAround(pivot, factor) })
    }

    data class Point(
        override val meta: DwgEntityMetadata,
        val location: DwgVec3
    ) : DwgEntity {
        override val entityType = DwgEntityType.POINT
        override fun bounds() = DwgBounds(location.x, location.y, location.x, location.y)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) = copy(location = location.translate(dx, dy, dz))
        override fun rotated(pivot: DwgVec2, radians: Double) = copy(location = location.rotateZ(pivot, radians))
        override fun scaled(pivot: DwgVec2, factor: Double) = copy(location = location.scaleAround(pivot, factor))
    }

    data class Text(
        override val meta: DwgEntityMetadata,
        val content: String,
        val insertionPoint: DwgVec3,
        val height: Double = 2.5,
        val rotationDeg: Double = 0.0,
        val styleName: String = "Standard",
        val isMultiline: Boolean = false
    ) : DwgEntity {
        override val entityType = if (isMultiline) DwgEntityType.MTEXT else DwgEntityType.TEXT
        override fun bounds(): DwgBounds {
            val approxW = max(height, content.length * height * 0.6)
            return DwgBounds(insertionPoint.x, insertionPoint.y, insertionPoint.x + approxW, insertionPoint.y + height)
        }
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) =
            copy(insertionPoint = insertionPoint.translate(dx, dy, dz))
        override fun rotated(pivot: DwgVec2, radians: Double) =
            copy(insertionPoint = insertionPoint.rotateZ(pivot, radians), rotationDeg = rotationDeg + Math.toDegrees(radians))
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(insertionPoint = insertionPoint.scaleAround(pivot, factor), height = height * abs(factor))
    }

    data class Dimension(
        override val meta: DwgEntityMetadata,
        val dimType: String,
        val defPoint1: DwgVec3,
        val defPoint2: DwgVec3,
        val dimLinePoint: DwgVec3,
        val overrideText: String? = null,
        val styleName: String = "Standard"
    ) : DwgEntity {
        override val entityType = DwgEntityType.DIMENSION
        override fun bounds() = DwgBounds.ofPoints(listOf(defPoint1.toVec2(), defPoint2.toVec2(), dimLinePoint.toVec2()))!!
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) = copy(
            defPoint1 = defPoint1.translate(dx, dy, dz),
            defPoint2 = defPoint2.translate(dx, dy, dz),
            dimLinePoint = dimLinePoint.translate(dx, dy, dz)
        )
        override fun rotated(pivot: DwgVec2, radians: Double) = copy(
            defPoint1 = defPoint1.rotateZ(pivot, radians),
            defPoint2 = defPoint2.rotateZ(pivot, radians),
            dimLinePoint = dimLinePoint.rotateZ(pivot, radians)
        )
        override fun scaled(pivot: DwgVec2, factor: Double) = copy(
            defPoint1 = defPoint1.scaleAround(pivot, factor),
            defPoint2 = defPoint2.scaleAround(pivot, factor),
            dimLinePoint = dimLinePoint.scaleAround(pivot, factor)
        )
    }

    data class Hatch(
        override val meta: DwgEntityMetadata,
        val patternName: String,
        val boundary: List<DwgVec2>,
        val scale: Double = 1.0,
        val angleDeg: Double = 0.0,
        val isSolid: Boolean = false
    ) : DwgEntity {
        override val entityType = DwgEntityType.HATCH
        override fun bounds() = DwgBounds.ofPoints(boundary) ?: DwgBounds(0.0, 0.0, 0.0, 0.0)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) =
            copy(boundary = boundary.map { DwgVec2(it.x + dx, it.y + dy) })
        override fun rotated(pivot: DwgVec2, radians: Double) =
            copy(boundary = boundary.map { it.rotateAround(pivot, radians) }, angleDeg = angleDeg + Math.toDegrees(radians))
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(boundary = boundary.map { it.scaleAround(pivot, factor) }, scale = scale * abs(factor))
    }

    data class Solid2D(
        override val meta: DwgEntityMetadata,
        val corners: List<DwgVec3>
    ) : DwgEntity {
        override val entityType = DwgEntityType.SOLID
        override fun bounds() = DwgBounds.ofPoints(corners.map { it.toVec2() }) ?: DwgBounds(0.0, 0.0, 0.0, 0.0)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) =
            copy(corners = corners.map { it.translate(dx, dy, dz) })
        override fun rotated(pivot: DwgVec2, radians: Double) =
            copy(corners = corners.map { it.rotateZ(pivot, radians) })
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(corners = corners.map { it.scaleAround(pivot, factor) })
    }

    data class Insert(
        override val meta: DwgEntityMetadata,
        val blockName: String,
        val insertionPoint: DwgVec3,
        val scaleX: Double = 1.0,
        val scaleY: Double = 1.0,
        val scaleZ: Double = 1.0,
        val rotationDeg: Double = 0.0,
        val attributes: Map<String, String> = emptyMap(),
        val isBlockRefAlias: Boolean = false
    ) : DwgEntity {
        override val entityType = if (isBlockRefAlias) DwgEntityType.BLOCK_REF else DwgEntityType.INSERT
        override fun bounds() = DwgBounds(insertionPoint.x, insertionPoint.y, insertionPoint.x, insertionPoint.y)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) =
            copy(insertionPoint = insertionPoint.translate(dx, dy, dz))
        override fun rotated(pivot: DwgVec2, radians: Double) =
            copy(insertionPoint = insertionPoint.rotateZ(pivot, radians), rotationDeg = rotationDeg + Math.toDegrees(radians))
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(
                insertionPoint = insertionPoint.scaleAround(pivot, factor),
                scaleX = scaleX * factor,
                scaleY = scaleY * factor,
                scaleZ = scaleZ * factor
            )
    }

    // ---- 3D Entities ----

    data class Solid3D(
        override val meta: DwgEntityMetadata,
        val anchor: DwgVec3,
        val boundingBox: DwgBounds,
        val acisPayloadRef: String? = null
    ) : DwgEntity {
        override val entityType = DwgEntityType.SOLID_3D
        override fun bounds() = boundingBox
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) = copy(
            anchor = anchor.translate(dx, dy, dz),
            boundingBox = DwgBounds(boundingBox.minX + dx, boundingBox.minY + dy, boundingBox.maxX + dx, boundingBox.maxY + dy)
        )
        override fun rotated(pivot: DwgVec2, radians: Double) = copy(anchor = anchor.rotateZ(pivot, radians))
        override fun scaled(pivot: DwgVec2, factor: Double) = copy(anchor = anchor.scaleAround(pivot, factor))
    }

    data class Face3D(
        override val meta: DwgEntityMetadata,
        val vertices: List<DwgVec3>
    ) : DwgEntity {
        override val entityType = DwgEntityType.FACE_3D
        override fun bounds() = DwgBounds.ofPoints(vertices.map { it.toVec2() }) ?: DwgBounds(0.0, 0.0, 0.0, 0.0)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) = copy(vertices = vertices.map { it.translate(dx, dy, dz) })
        override fun rotated(pivot: DwgVec2, radians: Double) = copy(vertices = vertices.map { it.rotateZ(pivot, radians) })
        override fun scaled(pivot: DwgVec2, factor: Double) = copy(vertices = vertices.map { it.scaleAround(pivot, factor) })
    }

    data class Mesh(
        override val meta: DwgEntityMetadata,
        val vertices: List<DwgVec3>,
        val faces: List<IntArray>
    ) : DwgEntity {
        override val entityType = DwgEntityType.MESH
        override fun bounds() = DwgBounds.ofPoints(vertices.map { it.toVec2() }) ?: DwgBounds(0.0, 0.0, 0.0, 0.0)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) = copy(vertices = vertices.map { it.translate(dx, dy, dz) })
        override fun rotated(pivot: DwgVec2, radians: Double) = copy(vertices = vertices.map { it.rotateZ(pivot, radians) })
        override fun scaled(pivot: DwgVec2, factor: Double) = copy(vertices = vertices.map { it.scaleAround(pivot, factor) })
    }

    data class Surface(
        override val meta: DwgEntityMetadata,
        val controlPoints: List<DwgVec3>,
        val surfaceClassName: String = "AcDbSurface"
    ) : DwgEntity {
        override val entityType = DwgEntityType.SURFACE
        override fun bounds() = DwgBounds.ofPoints(controlPoints.map { it.toVec2() }) ?: DwgBounds(0.0, 0.0, 0.0, 0.0)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) =
            copy(controlPoints = controlPoints.map { it.translate(dx, dy, dz) })
        override fun rotated(pivot: DwgVec2, radians: Double) =
            copy(controlPoints = controlPoints.map { it.rotateZ(pivot, radians) })
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(controlPoints = controlPoints.map { it.scaleAround(pivot, factor) })
    }

    data class Region(
        override val meta: DwgEntityMetadata,
        val outerLoop: List<DwgVec2>,
        val acisPayloadRef: String? = null
    ) : DwgEntity {
        override val entityType = DwgEntityType.REGION
        override fun bounds() = DwgBounds.ofPoints(outerLoop) ?: DwgBounds(0.0, 0.0, 0.0, 0.0)
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) =
            copy(outerLoop = outerLoop.map { DwgVec2(it.x + dx, it.y + dy) })
        override fun rotated(pivot: DwgVec2, radians: Double) =
            copy(outerLoop = outerLoop.map { it.rotateAround(pivot, radians) })
        override fun scaled(pivot: DwgVec2, factor: Double) =
            copy(outerLoop = outerLoop.map { it.scaleAround(pivot, factor) })
    }

    // ---- Round-Trip Proxy Preservation ----

    /**
     * Preserves unsupported, proprietary, or custom-object entities verbatim so saving
     * a drawing through a capable SDK never silently drops AEC/Civil/proxy objects.
     */
    data class UnsupportedProxyEntity(
        override val meta: DwgEntityMetadata,
        val dxfClassName: String,
        val boundingBox: DwgBounds,
        val rawBinaryPayload: ByteArray = ByteArray(0)
    ) : DwgEntity {
        override val entityType = DwgEntityType.PROXY_UNKNOWN
        override fun bounds() = boundingBox
        override fun withMeta(newMeta: DwgEntityMetadata) = copy(meta = newMeta)
        override fun translated(dx: Double, dy: Double, dz: Double) = copy(
            boundingBox = DwgBounds(boundingBox.minX + dx, boundingBox.minY + dy, boundingBox.maxX + dx, boundingBox.maxY + dy)
        )
        override fun rotated(pivot: DwgVec2, radians: Double) = this
        override fun scaled(pivot: DwgVec2, factor: Double) = this

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is UnsupportedProxyEntity) return false
            return meta == other.meta &&
                dxfClassName == other.dxfClassName &&
                boundingBox == other.boundingBox &&
                rawBinaryPayload.contentEquals(other.rawBinaryPayload)
        }

        override fun hashCode(): Int {
            var result = meta.hashCode()
            result = 31 * result + dxfClassName.hashCode()
            result = 31 * result + boundingBox.hashCode()
            result = 31 * result + rawBinaryPayload.contentHashCode()
            return result
        }
    }
}
