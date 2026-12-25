package com.example.cad.engine

import com.example.cad.model.*
import kotlin.math.*

object CadGeometry {

    fun distancePointToSegment(p: Vec2, a: Vec2, b: Vec2): Double {
        val proj = projectPointOnSegment(p, a, b)
        return p.distanceTo(proj)
    }

    fun projectPointOnSegment(p: Vec2, a: Vec2, b: Vec2): Vec2 {
        val ab = b - a
        val lenSq = ab.dot(ab)
        if (lenSq < 1e-12) return a
        val t = ((p - a).dot(ab) / lenSq).coerceIn(0.0, 1.0)
        return a + ab * t
    }

    fun projectPointOnLine(p: Vec2, a: Vec2, b: Vec2): Vec2 {
        val ab = b - a
        val lenSq = ab.dot(ab)
        if (lenSq < 1e-12) return a
        val t = (p - a).dot(ab) / lenSq
        return a + ab * t
    }

    fun lineLineIntersection(a1: Vec2, a2: Vec2, b1: Vec2, b2: Vec2, segmentsOnly: Boolean = true): Vec2? {
        val d1 = a2 - a1
        val d2 = b2 - b1
        val denom = d1.cross(d2)
        if (abs(denom) < 1e-9) return null
        val diff = b1 - a1
        val t = diff.cross(d2) / denom
        val u = diff.cross(d1) / denom
        if (segmentsOnly && (t < -1e-6 || t > 1.0 + 1e-6 || u < -1e-6 || u > 1.0 + 1e-6)) {
            return null
        }
        return a1 + d1 * t
    }

    fun lineCircleIntersections(a: Vec2, b: Vec2, center: Vec2, radius: Double, segmentOnly: Boolean = true): List<Vec2> {
        val d = b - a
        val f = a - center
        val aa = d.dot(d)
        if (aa < 1e-12) return emptyList()
        val bb = 2.0 * f.dot(d)
        val cc = f.dot(f) - radius * radius
        var disc = bb * bb - 4.0 * aa * cc
        if (disc < 0.0) return emptyList()
        disc = sqrt(disc)
        val res = mutableListOf<Vec2>()
        for (t in listOf((-bb - disc) / (2.0 * aa), (-bb + disc) / (2.0 * aa))) {
            if (!segmentOnly || (t in -1e-6..(1.0 + 1e-6))) {
                res.add(a + d * t)
            }
        }
        return res
    }

    fun circleCircleIntersections(c1: Vec2, r1: Double, c2: Vec2, r2: Double): List<Vec2> {
        val d = c1.distanceTo(c2)
        if (d < 1e-9 || d > r1 + r2 + 1e-6 || d < abs(r1 - r2) - 1e-6) return emptyList()
        val a = (r1 * r1 - r2 * r2 + d * d) / (2.0 * d)
        val hSq = (r1 * r1 - a * a).coerceAtLeast(0.0)
        val h = sqrt(hSq)
        val dir = (c2 - c1) / d
        val p2 = c1 + dir * a
        val perp = Vec2(-dir.y, dir.x) * h
        return if (h < 1e-6) listOf(p2) else listOf(p2 + perp, p2 - perp)
    }

    fun arcFromThreePoints(p1: Vec2, p2: Vec2, p3: Vec2): ArcEntity? {
        val d = 2.0 * (p1.x * (p2.y - p3.y) + p2.x * (p3.y - p1.y) + p3.x * (p1.y - p2.y))
        if (abs(d) < 1e-6) return null
        val p1Sq = p1.x * p1.x + p1.y * p1.y
        val p2Sq = p2.x * p2.x + p2.y * p2.y
        val p3Sq = p3.x * p3.x + p3.y * p3.y
        val cx = (p1Sq * (p2.y - p3.y) + p2Sq * (p3.y - p1.y) + p3Sq * (p1.y - p2.y)) / d
        val cy = (p1Sq * (p3.x - p2.x) + p2Sq * (p1.x - p3.x) + p3Sq * (p2.x - p1.x)) / d
        val center = Vec2(cx, cy)
        val radius = center.distanceTo(p1)
        val a1 = normalizeDeg(Math.toDegrees(atan2(p1.y - cy, p1.x - cx)))
        val a2 = normalizeDeg(Math.toDegrees(atan2(p2.y - cy, p2.x - cx)))
        val a3 = normalizeDeg(Math.toDegrees(atan2(p3.y - cy, p3.x - cx)))
        val sweep13 = normalizeDeg(a3 - a1)
        val sweep12 = normalizeDeg(a2 - a1)
        return if (sweep12 <= sweep13) {
            ArcEntity(center = center, radius = radius, startAngleDeg = a1, endAngleDeg = a3)
        } else {
            ArcEntity(center = center, radius = radius, startAngleDeg = a3, endAngleDeg = a1)
        }
    }

    fun normalizeDeg(angle: Double): Double {
        var a = angle % 360.0
        if (a < 0.0) a += 360.0
        return a
    }

    fun isAngleBetween(angleDeg: Double, startDeg: Double, endDeg: Double): Boolean {
        val a = normalizeDeg(angleDeg)
        val s = normalizeDeg(startDeg)
        val e = normalizeDeg(endDeg)
        return if (s <= e) a in s..e else (a >= s || a <= e)
    }

    fun polygonVertices(center: Vec2, radius: Double, sides: Int, startAngleRad: Double = 0.0): List<Vec2> {
        val n = sides.coerceIn(3, 64)
        return (0 until n).map { i ->
            val a = startAngleRad + 2.0 * PI * i / n
            Vec2(center.x + radius * cos(a), center.y + radius * sin(a))
        }
    }

    fun rectangleVertices(a: Vec2, b: Vec2): List<Vec2> = listOf(
        Vec2(min(a.x, b.x), min(a.y, b.y)),
        Vec2(max(a.x, b.x), min(a.y, b.y)),
        Vec2(max(a.x, b.x), max(a.y, b.y)),
        Vec2(min(a.x, b.x), max(a.y, b.y))
    )

    fun sampleSpline(controlPoints: List<Vec2>, segmentsPerSpan: Int = 12, closed: Boolean = false): List<Vec2> {
        if (controlPoints.size < 2) return controlPoints
        if (controlPoints.size == 2) return controlPoints
        val pts = if (closed) {
            listOf(controlPoints.last()) + controlPoints + listOf(controlPoints[0], controlPoints[1])
        } else {
            listOf(controlPoints.first()) + controlPoints + listOf(controlPoints.last())
        }
        val out = mutableListOf<Vec2>()
        for (i in 1 until pts.size - 2) {
            val p0 = pts[i - 1]
            val p1 = pts[i]
            val p2 = pts[i + 1]
            val p3 = pts[i + 2]
            for (step in 0 until segmentsPerSpan) {
                val t = step.toDouble() / segmentsPerSpan
                val t2 = t * t
                val t3 = t2 * t
                val x = 0.5 * ((2 * p1.x) + (-p0.x + p2.x) * t +
                    (2 * p0.x - 5 * p1.x + 4 * p2.x - p3.x) * t2 +
                    (-p0.x + 3 * p1.x - 3 * p2.x + p3.x) * t3)
                val y = 0.5 * ((2 * p1.y) + (-p0.y + p2.y) * t +
                    (2 * p0.y - 5 * p1.y + 4 * p2.y - p3.y) * t2 +
                    (-p0.y + 3 * p1.y - 3 * p2.y + p3.y) * t3)
                out.add(Vec2(x, y))
            }
        }
        out.add(if (closed) controlPoints.first() else controlPoints.last())
        return out
    }

    fun polygonArea(vertices: List<Vec2>): Double {
        if (vertices.size < 3) return 0.0
        var sum = 0.0
        for (i in vertices.indices) {
            val a = vertices[i]
            val b = vertices[(i + 1) % vertices.size]
            sum += (a.x * b.y - b.x * a.y)
        }
        return abs(sum) * 0.5
    }

    fun polygonPerimeter(vertices: List<Vec2>, closed: Boolean = true): Double {
        if (vertices.size < 2) return 0.0
        var len = 0.0
        for (i in 0 until vertices.size - 1) {
            len += vertices[i].distanceTo(vertices[i + 1])
        }
        if (closed) len += vertices.last().distanceTo(vertices.first())
        return len
    }

    fun entitySegments(entity: CadEntity): List<Pair<Vec2, Vec2>> = when (entity) {
        is LineEntity -> listOf(entity.start to entity.end)
        is PolylineEntity -> {
            if (entity.vertices.size < 2) emptyList()
            else {
                val segs = mutableListOf<Pair<Vec2, Vec2>>()
                for (i in 0 until entity.vertices.size - 1) {
                    segs.add(entity.vertices[i] to entity.vertices[i + 1])
                }
                if (entity.isClosed) segs.add(entity.vertices.last() to entity.vertices.first())
                segs
            }
        }
        is HatchEntity -> {
            if (entity.boundary.size < 2) emptyList()
            else entity.boundary.indices.map { i ->
                entity.boundary[i] to entity.boundary[(i + 1) % entity.boundary.size]
            }
        }
        is SplineEntity -> {
            val s = sampleSpline(entity.controlPoints, 8, entity.isClosed)
            if (s.size < 2) emptyList() else (0 until s.size - 1).map { s[it] to s[it + 1] }
        }
        is LeaderEntity -> {
            if (entity.points.size < 2) emptyList() else (0 until entity.points.size - 1).map {
                entity.points[it] to entity.points[it + 1]
            }
        }
        else -> emptyList()
    }

    fun entityBounds(entity: CadEntity, blocks: List<CadBlock> = emptyList()): Bounds2D? = when (entity) {
        is LineEntity -> Bounds2D.fromPoints(listOf(entity.start, entity.end))
        is PolylineEntity -> Bounds2D.fromPoints(entity.vertices)
        is CircleEntity -> Bounds2D(
            entity.center.x - entity.radius, entity.center.y - entity.radius,
            entity.center.x + entity.radius, entity.center.y + entity.radius
        )
        is ArcEntity -> Bounds2D(
            entity.center.x - entity.radius, entity.center.y - entity.radius,
            entity.center.x + entity.radius, entity.center.y + entity.radius
        )
        is EllipseEntity -> {
            val maxR = max(entity.radiusX, entity.radiusY)
            Bounds2D(
                entity.center.x - maxR, entity.center.y - maxR,
                entity.center.x + maxR, entity.center.y + maxR
            )
        }
        is SplineEntity -> Bounds2D.fromPoints(entity.controlPoints)
        is PointEntity -> Bounds2D(entity.position.x - 1, entity.position.y - 1, entity.position.x + 1, entity.position.y + 1)
        is RayEntity -> Bounds2D.fromPoints(listOf(entity.origin, entity.origin + entity.direction.normalized() * 100.0))
        is DonutEntity -> Bounds2D(
            entity.center.x - entity.outerRadius, entity.center.y - entity.outerRadius,
            entity.center.x + entity.outerRadius, entity.center.y + entity.outerRadius
        )
        is HatchEntity -> Bounds2D.fromPoints(entity.boundary)
        is TextEntity -> {
            val w = entity.text.length * entity.height * 0.6
            Bounds2D(entity.position.x, entity.position.y - entity.height, entity.position.x + w, entity.position.y + entity.height * 0.3)
        }
        is DimensionEntity -> Bounds2D.fromPoints(listOf(entity.p1, entity.p2, entity.dimLinePoint))
        is LeaderEntity -> Bounds2D.fromPoints(entity.points)
        is BlockRefEntity -> {
            val blk = blocks.firstOrNull { it.name.equals(entity.blockName, ignoreCase = true) }
            if (blk == null) Bounds2D(entity.insertionPoint.x - 20, entity.insertionPoint.y - 20, entity.insertionPoint.x + 20, entity.insertionPoint.y + 20)
            else {
                val inner = blk.entities.mapNotNull { entityBounds(it, blocks) }
                    .reduceOrNull { a, b -> a.union(b) }
                if (inner == null) Bounds2D(entity.insertionPoint.x - 10, entity.insertionPoint.y - 10, entity.insertionPoint.x + 10, entity.insertionPoint.y + 10)
                else Bounds2D(
                    entity.insertionPoint.x + inner.minX * entity.scaleX,
                    entity.insertionPoint.y + inner.minY * entity.scaleY,
                    entity.insertionPoint.x + inner.maxX * entity.scaleX,
                    entity.insertionPoint.y + inner.maxY * entity.scaleY
                )
            }
        }
        is Solid3DEntity -> Bounds2D.fromPoints(entity.profilePoints)
    }

    fun documentBounds(doc: CadDocument): Bounds2D? {
        val visible = doc.entities.filter { doc.isEntityVisible(it) && it !is RayEntity }
        return visible.mapNotNull { entityBounds(it, doc.blocks) }
            .reduceOrNull { acc, b -> acc.union(b) }
    }

    fun distanceToEntity(p: Vec2, entity: CadEntity, blocks: List<CadBlock> = emptyList()): Double = when (entity) {
        is LineEntity -> distancePointToSegment(p, entity.start, entity.end)
        is PolylineEntity -> {
            val segs = entitySegments(entity)
            segs.minOfOrNull { distancePointToSegment(p, it.first, it.second) } ?: Double.MAX_VALUE
        }
        is CircleEntity -> abs(p.distanceTo(entity.center) - entity.radius)
        is ArcEntity -> {
            val angle = normalizeDeg(Math.toDegrees(atan2(p.y - entity.center.y, p.x - entity.center.x)))
            if (isAngleBetween(angle, entity.startAngleDeg, entity.endAngleDeg)) {
                abs(p.distanceTo(entity.center) - entity.radius)
            } else {
                val s = pointOnCircle(entity.center, entity.radius, entity.startAngleDeg)
                val e = pointOnCircle(entity.center, entity.radius, entity.endAngleDeg)
                min(p.distanceTo(s), p.distanceTo(e))
            }
        }
        is EllipseEntity -> {
            val rel = p.rotateAround(entity.center, -Math.toRadians(entity.rotationDeg)) - entity.center
            val rx = entity.radiusX.coerceAtLeast(1e-3)
            val ry = entity.radiusY.coerceAtLeast(1e-3)
            val norm = hypot(rel.x / rx, rel.y / ry)
            if (norm < 1e-6) min(rx, ry) else abs(norm - 1.0) * min(rx, ry)
        }
        is SplineEntity -> {
            val segs = entitySegments(entity)
            segs.minOfOrNull { distancePointToSegment(p, it.first, it.second) } ?: Double.MAX_VALUE
        }
        is PointEntity -> p.distanceTo(entity.position)
        is RayEntity -> {
            val dir = entity.direction.normalized()
            val rel = p - entity.origin
            val proj = rel.dot(dir)
            if (!entity.isInfiniteBothWays && proj < 0.0) p.distanceTo(entity.origin)
            else abs(rel.cross(dir))
        }
        is DonutEntity -> {
            val d = p.distanceTo(entity.center)
            min(abs(d - entity.outerRadius), abs(d - entity.innerRadius))
        }
        is HatchEntity -> {
            if (pointInPolygon(p, entity.boundary)) 0.0
            else entitySegments(entity).minOfOrNull { distancePointToSegment(p, it.first, it.second) } ?: Double.MAX_VALUE
        }
        is TextEntity -> {
            val b = entityBounds(entity) ?: return Double.MAX_VALUE
            if (b.contains(p)) 0.0 else p.distanceTo(b.center)
        }
        is DimensionEntity -> min(
            distancePointToSegment(p, entity.p1, entity.dimLinePoint),
            min(
                distancePointToSegment(p, entity.p2, entity.dimLinePoint),
                p.distanceTo(entity.dimLinePoint)
            )
        )
        is LeaderEntity -> entitySegments(entity).minOfOrNull { distancePointToSegment(p, it.first, it.second) } ?: Double.MAX_VALUE
        is BlockRefEntity -> {
            val b = entityBounds(entity, blocks) ?: return p.distanceTo(entity.insertionPoint)
            if (b.contains(p)) 0.0 else p.distanceTo(entity.insertionPoint)
        }
        is Solid3DEntity -> {
            if (pointInPolygon(p, entity.profilePoints)) 0.0
            else entitySegments(entity).minOfOrNull { distancePointToSegment(p, it.first, it.second) } ?: Double.MAX_VALUE
        }
    }

    fun pointOnCircle(center: Vec2, radius: Double, angleDeg: Double): Vec2 {
        val r = Math.toRadians(angleDeg)
        return Vec2(center.x + radius * cos(r), center.y + radius * sin(r))
    }

    fun pointInPolygon(p: Vec2, vertices: List<Vec2>): Boolean {
        if (vertices.size < 3) return false
        var inside = false
        var j = vertices.size - 1
        for (i in vertices.indices) {
            val vi = vertices[i]
            val vj = vertices[j]
            if (((vi.y > p.y) != (vj.y > p.y)) &&
                (p.x < (vj.x - vi.x) * (p.y - vi.y) / ((vj.y - vi.y).takeIf { abs(it) > 1e-12 } ?: 1e-12) + vi.x)
            ) {
                inside = !inside
            }
            j = i
        }
        return inside
    }

    fun gripPoints(entity: CadEntity): List<Vec2> = when (entity) {
        is LineEntity -> listOf(entity.start, entity.start.midpointTo(entity.end), entity.end)
        is PolylineEntity -> entity.vertices
        is CircleEntity -> listOf(
            entity.center,
            entity.center + Vec2(entity.radius, 0.0),
            entity.center + Vec2(-entity.radius, 0.0),
            entity.center + Vec2(0.0, entity.radius),
            entity.center + Vec2(0.0, -entity.radius)
        )
        is ArcEntity -> listOf(
            entity.center,
            pointOnCircle(entity.center, entity.radius, entity.startAngleDeg),
            pointOnCircle(entity.center, entity.radius, entity.endAngleDeg)
        )
        is EllipseEntity -> listOf(
            entity.center,
            entity.center + Vec2(entity.radiusX, 0.0).rotateAround(Vec2(0.0, 0.0), Math.toRadians(entity.rotationDeg)),
            entity.center + Vec2(0.0, entity.radiusY).rotateAround(Vec2(0.0, 0.0), Math.toRadians(entity.rotationDeg))
        )
        is SplineEntity -> entity.controlPoints
        is PointEntity -> listOf(entity.position)
        is RayEntity -> listOf(entity.origin, entity.origin + entity.direction.normalized() * 60.0)
        is DonutEntity -> listOf(entity.center, entity.center + Vec2(entity.outerRadius, 0.0))
        is HatchEntity -> entity.boundary
        is TextEntity -> listOf(entity.position)
        is DimensionEntity -> listOf(entity.p1, entity.p2, entity.dimLinePoint)
        is LeaderEntity -> entity.points
        is BlockRefEntity -> listOf(entity.insertionPoint)
        is Solid3DEntity -> entity.profilePoints
    }

    fun entityMeasureSummary(entity: CadEntity, unit: CadUnit): String = when (entity) {
        is LineEntity -> "Length: ${"%.2f".format(entity.start.distanceTo(entity.end))} ${unit.symbol}"
        is PolylineEntity -> {
            val perim = polygonPerimeter(entity.vertices, entity.isClosed)
            if (entity.isClosed) {
                "Area: ${"%.2f".format(polygonArea(entity.vertices))} ${unit.symbol}²  •  Perim: ${"%.2f".format(perim)} ${unit.symbol}"
            } else {
                "Length: ${"%.2f".format(perim)} ${unit.symbol}  •  Vertices: ${entity.vertices.size}"
            }
        }
        is CircleEntity -> "R: ${"%.2f".format(entity.radius)}  •  Ø: ${"%.2f".format(entity.radius * 2)}  •  Area: ${"%.2f".format(PI * entity.radius * entity.radius)} ${unit.symbol}²"
        is ArcEntity -> {
            val sweep = normalizeDeg(entity.endAngleDeg - entity.startAngleDeg)
            val arcLen = entity.radius * Math.toRadians(sweep)
            "R: ${"%.2f".format(entity.radius)}  •  Sweep: ${"%.1f".format(sweep)}°  •  Len: ${"%.2f".format(arcLen)} ${unit.symbol}"
        }
        is EllipseEntity -> "Rx: ${"%.2f".format(entity.radiusX)}  •  Ry: ${"%.2f".format(entity.radiusY)}"
        is DonutEntity -> "Inner R: ${"%.2f".format(entity.innerRadius)}  •  Outer R: ${"%.2f".format(entity.outerRadius)}"
        is HatchEntity -> "Area: ${"%.2f".format(polygonArea(entity.boundary))} ${unit.symbol}²  •  Pattern: ${entity.pattern.label}"
        is DimensionEntity -> "${entity.kind.label}: ${"%.2f".format(entity.measuredValue)} ${if (entity.kind == DimensionKind.ANGULAR) "°" else unit.symbol}"
        else -> "Layer: ${entity.layerName}"
    }
}
