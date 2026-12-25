package com.example.cad.engine

import com.example.cad.model.*
import kotlin.math.*

object CadModifyOps {

    fun translate(entity: CadEntity, delta: Vec2, copy: Boolean = false): CadEntity {
        val id = if (copy) newEntityId() else entity.id
        return when (entity) {
            is LineEntity -> entity.copy(id = id, start = entity.start + delta, end = entity.end + delta)
            is PolylineEntity -> entity.copy(id = id, vertices = entity.vertices.map { it + delta })
            is CircleEntity -> entity.copy(id = id, center = entity.center + delta)
            is ArcEntity -> entity.copy(id = id, center = entity.center + delta)
            is EllipseEntity -> entity.copy(id = id, center = entity.center + delta)
            is SplineEntity -> entity.copy(id = id, controlPoints = entity.controlPoints.map { it + delta })
            is PointEntity -> entity.copy(id = id, position = entity.position + delta)
            is RayEntity -> entity.copy(id = id, origin = entity.origin + delta)
            is DonutEntity -> entity.copy(id = id, center = entity.center + delta)
            is HatchEntity -> entity.copy(id = id, boundary = entity.boundary.map { it + delta })
            is TextEntity -> entity.copy(id = id, position = entity.position + delta)
            is DimensionEntity -> entity.copy(id = id, p1 = entity.p1 + delta, p2 = entity.p2 + delta, dimLinePoint = entity.dimLinePoint + delta)
            is LeaderEntity -> entity.copy(id = id, points = entity.points.map { it + delta })
            is BlockRefEntity -> entity.copy(id = id, insertionPoint = entity.insertionPoint + delta)
            is Solid3DEntity -> entity.copy(id = id, profilePoints = entity.profilePoints.map { it + delta })
        }
    }

    fun rotate(entity: CadEntity, pivot: Vec2, angleRad: Double): CadEntity {
        val angleDeg = Math.toDegrees(angleRad)
        return when (entity) {
            is LineEntity -> entity.copy(start = entity.start.rotateAround(pivot, angleRad), end = entity.end.rotateAround(pivot, angleRad))
            is PolylineEntity -> entity.copy(vertices = entity.vertices.map { it.rotateAround(pivot, angleRad) })
            is CircleEntity -> entity.copy(center = entity.center.rotateAround(pivot, angleRad))
            is ArcEntity -> entity.copy(
                center = entity.center.rotateAround(pivot, angleRad),
                startAngleDeg = CadGeometry.normalizeDeg(entity.startAngleDeg + angleDeg),
                endAngleDeg = CadGeometry.normalizeDeg(entity.endAngleDeg + angleDeg)
            )
            is EllipseEntity -> entity.copy(
                center = entity.center.rotateAround(pivot, angleRad),
                rotationDeg = CadGeometry.normalizeDeg(entity.rotationDeg + angleDeg)
            )
            is SplineEntity -> entity.copy(controlPoints = entity.controlPoints.map { it.rotateAround(pivot, angleRad) })
            is PointEntity -> entity.copy(position = entity.position.rotateAround(pivot, angleRad))
            is RayEntity -> entity.copy(
                origin = entity.origin.rotateAround(pivot, angleRad),
                direction = entity.direction.rotateAround(Vec2(0.0, 0.0), angleRad)
            )
            is DonutEntity -> entity.copy(center = entity.center.rotateAround(pivot, angleRad))
            is HatchEntity -> entity.copy(boundary = entity.boundary.map { it.rotateAround(pivot, angleRad) })
            is TextEntity -> entity.copy(
                position = entity.position.rotateAround(pivot, angleRad),
                rotationDeg = CadGeometry.normalizeDeg(entity.rotationDeg + angleDeg)
            )
            is DimensionEntity -> entity.copy(
                p1 = entity.p1.rotateAround(pivot, angleRad),
                p2 = entity.p2.rotateAround(pivot, angleRad),
                dimLinePoint = entity.dimLinePoint.rotateAround(pivot, angleRad)
            )
            is LeaderEntity -> entity.copy(points = entity.points.map { it.rotateAround(pivot, angleRad) })
            is BlockRefEntity -> entity.copy(
                insertionPoint = entity.insertionPoint.rotateAround(pivot, angleRad),
                rotationDeg = CadGeometry.normalizeDeg(entity.rotationDeg + angleDeg)
            )
            is Solid3DEntity -> entity.copy(profilePoints = entity.profilePoints.map { it.rotateAround(pivot, angleRad) })
        }
    }

    fun mirror(entity: CadEntity, a: Vec2, b: Vec2, copy: Boolean = true): CadEntity {
        val id = if (copy) newEntityId() else entity.id
        return when (entity) {
            is LineEntity -> entity.copy(id = id, start = entity.start.mirrorAcross(a, b), end = entity.end.mirrorAcross(a, b))
            is PolylineEntity -> entity.copy(id = id, vertices = entity.vertices.map { it.mirrorAcross(a, b) })
            is CircleEntity -> entity.copy(id = id, center = entity.center.mirrorAcross(a, b))
            is ArcEntity -> {
                val p1 = CadGeometry.pointOnCircle(entity.center, entity.radius, entity.startAngleDeg).mirrorAcross(a, b)
                val p2 = CadGeometry.pointOnCircle(entity.center, entity.radius, entity.endAngleDeg).mirrorAcross(a, b)
                val mc = entity.center.mirrorAcross(a, b)
                entity.copy(
                    id = id,
                    center = mc,
                    startAngleDeg = CadGeometry.normalizeDeg(Math.toDegrees(atan2(p2.y - mc.y, p2.x - mc.x))),
                    endAngleDeg = CadGeometry.normalizeDeg(Math.toDegrees(atan2(p1.y - mc.y, p1.x - mc.x)))
                )
            }
            is EllipseEntity -> entity.copy(id = id, center = entity.center.mirrorAcross(a, b))
            is SplineEntity -> entity.copy(id = id, controlPoints = entity.controlPoints.map { it.mirrorAcross(a, b) })
            is PointEntity -> entity.copy(id = id, position = entity.position.mirrorAcross(a, b))
            is RayEntity -> entity.copy(
                id = id,
                origin = entity.origin.mirrorAcross(a, b),
                direction = (entity.origin + entity.direction).mirrorAcross(a, b) - entity.origin.mirrorAcross(a, b)
            )
            is DonutEntity -> entity.copy(id = id, center = entity.center.mirrorAcross(a, b))
            is HatchEntity -> entity.copy(id = id, boundary = entity.boundary.map { it.mirrorAcross(a, b) })
            is TextEntity -> entity.copy(id = id, position = entity.position.mirrorAcross(a, b))
            is DimensionEntity -> entity.copy(
                id = id,
                p1 = entity.p1.mirrorAcross(a, b),
                p2 = entity.p2.mirrorAcross(a, b),
                dimLinePoint = entity.dimLinePoint.mirrorAcross(a, b)
            )
            is LeaderEntity -> entity.copy(id = id, points = entity.points.map { it.mirrorAcross(a, b) })
            is BlockRefEntity -> entity.copy(id = id, insertionPoint = entity.insertionPoint.mirrorAcross(a, b), scaleX = -entity.scaleX)
            is Solid3DEntity -> entity.copy(id = id, profilePoints = entity.profilePoints.map { it.mirrorAcross(a, b) })
        }
    }

    fun scale(entity: CadEntity, center: Vec2, factor: Double): CadEntity {
        val f = factor.coerceIn(0.01, 100.0)
        return when (entity) {
            is LineEntity -> entity.copy(start = entity.start.scaleAround(center, f), end = entity.end.scaleAround(center, f))
            is PolylineEntity -> entity.copy(vertices = entity.vertices.map { it.scaleAround(center, f) })
            is CircleEntity -> entity.copy(center = entity.center.scaleAround(center, f), radius = entity.radius * f)
            is ArcEntity -> entity.copy(center = entity.center.scaleAround(center, f), radius = entity.radius * f)
            is EllipseEntity -> entity.copy(center = entity.center.scaleAround(center, f), radiusX = entity.radiusX * f, radiusY = entity.radiusY * f)
            is SplineEntity -> entity.copy(controlPoints = entity.controlPoints.map { it.scaleAround(center, f) })
            is PointEntity -> entity.copy(position = entity.position.scaleAround(center, f))
            is DonutEntity -> entity.copy(center = entity.center.scaleAround(center, f), innerRadius = entity.innerRadius * f, outerRadius = entity.outerRadius * f)
            is HatchEntity -> entity.copy(boundary = entity.boundary.map { it.scaleAround(center, f) })
            is TextEntity -> entity.copy(position = entity.position.scaleAround(center, f), height = entity.height * f)
            is DimensionEntity -> entity.copy(
                p1 = entity.p1.scaleAround(center, f),
                p2 = entity.p2.scaleAround(center, f),
                dimLinePoint = entity.dimLinePoint.scaleAround(center, f),
                measuredValue = entity.measuredValue * f
            )
            is BlockRefEntity -> entity.copy(
                insertionPoint = entity.insertionPoint.scaleAround(center, f),
                scaleX = entity.scaleX * f,
                scaleY = entity.scaleY * f
            )
            is Solid3DEntity -> entity.copy(profilePoints = entity.profilePoints.map { it.scaleAround(center, f) }, height = entity.height * f)
            else -> entity
        }
    }

    fun stretch(entity: CadEntity, regionCenter: Vec2, radius: Double, delta: Vec2): CadEntity {
        fun stretchPt(p: Vec2): Vec2 = if (p.distanceTo(regionCenter) <= radius) p + delta else p
        return when (entity) {
            is LineEntity -> entity.copy(start = stretchPt(entity.start), end = stretchPt(entity.end))
            is PolylineEntity -> entity.copy(vertices = entity.vertices.map { stretchPt(it) })
            is SplineEntity -> entity.copy(controlPoints = entity.controlPoints.map { stretchPt(it) })
            is HatchEntity -> entity.copy(boundary = entity.boundary.map { stretchPt(it) })
            else -> translate(entity, delta)
        }
    }

    fun offset(entity: CadEntity, dist: Double, sideHint: Vec2? = null): CadEntity? {
        val d = abs(dist).coerceAtLeast(0.5)
        return when (entity) {
            is LineEntity -> {
                val dir = (entity.end - entity.start).normalized()
                var normal = Vec2(-dir.y, dir.x)
                if (sideHint != null && (sideHint - entity.start).dot(normal) < 0) {
                    normal = normal * -1.0
                }
                entity.copy(id = newEntityId(), start = entity.start + normal * d, end = entity.end + normal * d)
            }
            is CircleEntity -> {
                val outward = sideHint == null || sideHint.distanceTo(entity.center) >= entity.radius
                val newR = if (outward) entity.radius + d else (entity.radius - d).coerceAtLeast(1.0)
                entity.copy(id = newEntityId(), radius = newR)
            }
            is ArcEntity -> {
                val outward = sideHint == null || sideHint.distanceTo(entity.center) >= entity.radius
                val newR = if (outward) entity.radius + d else (entity.radius - d).coerceAtLeast(1.0)
                entity.copy(id = newEntityId(), radius = newR)
            }
            is PolylineEntity -> {
                if (entity.vertices.size < 2) return null
                val bounds = CadGeometry.entityBounds(entity) ?: return null
                val sign = if (sideHint != null && CadGeometry.pointInPolygon(sideHint, entity.vertices)) -1.0 else 1.0
                val c = bounds.center
                val pts = entity.vertices.map { v ->
                    val dir = (v - c).normalized()
                    v + dir * (d * sign)
                }
                entity.copy(id = newEntityId(), vertices = pts)
            }
            else -> null
        }
    }

    fun trimLine(target: LineEntity, pickPoint: Vec2, allEntities: List<CadEntity>): List<CadEntity> {
        val hits = mutableListOf<Double>()
        val len = target.start.distanceTo(target.end)
        if (len < 1e-6) return emptyList()
        for (other in allEntities) {
            if (other.id == target.id) continue
            when (other) {
                is CircleEntity -> CadGeometry.lineCircleIntersections(target.start, target.end, other.center, other.radius)
                    .forEach { hits.add(target.start.distanceTo(it) / len) }
                else -> CadGeometry.entitySegments(other).forEach { seg ->
                    CadGeometry.lineLineIntersection(target.start, target.end, seg.first, seg.second, true)
                        ?.let { hits.add(target.start.distanceTo(it) / len) }
                }
            }
        }
        val clean = hits.filter { it in 0.01..0.99 }.sorted()
        if (clean.isEmpty()) return emptyList() // erase entire line if no trimmer intersects
        val pickT = ((pickPoint - target.start).dot(target.end - target.start) / (len * len)).coerceIn(0.0, 1.0)
        val lo = clean.lastOrNull { it < pickT } ?: 0.0
        val hi = clean.firstOrNull { it > pickT } ?: 1.0
        val dir = target.end - target.start
        val out = mutableListOf<CadEntity>()
        if (lo > 0.01) out.add(target.copy(end = target.start + dir * lo))
        if (hi < 0.99) out.add(target.copy(id = newEntityId(), start = target.start + dir * hi))
        return out
    }

    fun extendLine(target: LineEntity, pickPoint: Vec2, allEntities: List<CadEntity>): LineEntity? {
        val extendEnd = pickPoint.distanceTo(target.end) <= pickPoint.distanceTo(target.start)
        val anchor = if (extendEnd) target.start else target.end
        val moving = if (extendEnd) target.end else target.start
        val dir = (moving - anchor).normalized()
        val far = moving + dir * 10000.0

        var closest: Vec2? = null
        var minDist = Double.MAX_VALUE
        for (other in allEntities) {
            if (other.id == target.id) continue
            val pts = when (other) {
                is CircleEntity -> CadGeometry.lineCircleIntersections(moving, far, other.center, other.radius, true)
                else -> CadGeometry.entitySegments(other).mapNotNull {
                    CadGeometry.lineLineIntersection(moving, far, it.first, it.second, true)
                }
            }
            for (pt in pts) {
                val d = moving.distanceTo(pt)
                if (d > 0.5 && d < minDist) {
                    minDist = d
                    closest = pt
                }
            }
        }
        val hit = closest ?: return null
        return if (extendEnd) target.copy(end = hit) else target.copy(start = hit)
    }

    fun filletTwoLines(l1: LineEntity, l2: LineEntity, radius: Double): Triple<LineEntity, LineEntity, ArcEntity?>? {
        val inter = CadGeometry.lineLineIntersection(l1.start, l1.end, l2.start, l2.end, false) ?: return null
        val d1 = if (l1.start.distanceTo(inter) < l1.end.distanceTo(inter)) (l1.end - inter).normalized() else (l1.start - inter).normalized()
        val d2 = if (l2.start.distanceTo(inter) < l2.end.distanceTo(inter)) (l2.end - inter).normalized() else (l2.start - inter).normalized()
        val angle = acos(d1.dot(d2).coerceIn(-1.0, 1.0))
        if (angle < 0.05 || angle > PI - 0.05) return null
        if (radius <= 0.1) {
            val nl1 = if (l1.start.distanceTo(inter) < l1.end.distanceTo(inter)) l1.copy(start = inter) else l1.copy(end = inter)
            val nl2 = if (l2.start.distanceTo(inter) < l2.end.distanceTo(inter)) l2.copy(start = inter) else l2.copy(end = inter)
            return Triple(nl1, nl2, null)
        }
        val tangentDist = radius / tan(angle * 0.5)
        val t1 = inter + d1 * tangentDist
        val t2 = inter + d2 * tangentDist
        val bisector = (d1 + d2).normalized()
        val centerDist = radius / sin(angle * 0.5)
        val center = inter + bisector * centerDist
        val nl1 = if (l1.start.distanceTo(inter) < l1.end.distanceTo(inter)) l1.copy(start = t1) else l1.copy(end = t1)
        val nl2 = if (l2.start.distanceTo(inter) < l2.end.distanceTo(inter)) l2.copy(start = t2) else l2.copy(end = t2)
        val a1 = CadGeometry.normalizeDeg(Math.toDegrees(atan2(t1.y - center.y, t1.x - center.x)))
        val a2 = CadGeometry.normalizeDeg(Math.toDegrees(atan2(t2.y - center.y, t2.x - center.x)))
        val sweep = CadGeometry.normalizeDeg(a2 - a1)
        val arc = if (sweep <= 180.0) {
            ArcEntity(layerName = l1.layerName, center = center, radius = radius, startAngleDeg = a1, endAngleDeg = a2)
        } else {
            ArcEntity(layerName = l1.layerName, center = center, radius = radius, startAngleDeg = a2, endAngleDeg = a1)
        }
        return Triple(nl1, nl2, arc)
    }

    fun chamferTwoLines(l1: LineEntity, l2: LineEntity, dist1: Double, dist2: Double): Triple<LineEntity, LineEntity, LineEntity>? {
        val inter = CadGeometry.lineLineIntersection(l1.start, l1.end, l2.start, l2.end, false) ?: return null
        val d1 = if (l1.start.distanceTo(inter) < l1.end.distanceTo(inter)) (l1.end - inter).normalized() else (l1.start - inter).normalized()
        val d2 = if (l2.start.distanceTo(inter) < l2.end.distanceTo(inter)) (l2.end - inter).normalized() else (l2.start - inter).normalized()
        val p1 = inter + d1 * dist1
        val p2 = inter + d2 * dist2
        val nl1 = if (l1.start.distanceTo(inter) < l1.end.distanceTo(inter)) l1.copy(start = p1) else l1.copy(end = p1)
        val nl2 = if (l2.start.distanceTo(inter) < l2.end.distanceTo(inter)) l2.copy(start = p2) else l2.copy(end = p2)
        val bevel = LineEntity(layerName = l1.layerName, start = p1, end = p2)
        return Triple(nl1, nl2, bevel)
    }

    fun breakLine(entity: LineEntity, breakPt: Vec2): List<LineEntity> {
        val proj = CadGeometry.projectPointOnSegment(breakPt, entity.start, entity.end)
        if (proj.distanceTo(entity.start) < 1.0 || proj.distanceTo(entity.end) < 1.0) return listOf(entity)
        return listOf(
            entity.copy(end = proj),
            entity.copy(id = newEntityId(), start = proj)
        )
    }

    fun joinLines(lines: List<LineEntity>): PolylineEntity? {
        if (lines.isEmpty()) return null
        val remaining = lines.toMutableList()
        val pts = mutableListOf(remaining.first().start, remaining.first().end)
        remaining.removeAt(0)
        var changed = true
        while (changed && remaining.isNotEmpty()) {
            changed = false
            val iter = remaining.iterator()
            while (iter.hasNext()) {
                val seg = iter.next()
                when {
                    seg.start.distanceTo(pts.last()) < 2.0 -> { pts.add(seg.end); iter.remove(); changed = true }
                    seg.end.distanceTo(pts.last()) < 2.0 -> { pts.add(seg.start); iter.remove(); changed = true }
                    seg.end.distanceTo(pts.first()) < 2.0 -> { pts.add(0, seg.start); iter.remove(); changed = true }
                    seg.start.distanceTo(pts.first()) < 2.0 -> { pts.add(0, seg.end); iter.remove(); changed = true }
                }
            }
        }
        val closed = pts.size > 2 && pts.first().distanceTo(pts.last()) < 2.0
        val clean = if (closed) pts.dropLast(1) else pts
        return PolylineEntity(layerName = lines.first().layerName, vertices = clean, isClosed = closed)
    }

    fun explode(entity: CadEntity, blocks: List<CadBlock>): List<CadEntity> = when (entity) {
        is PolylineEntity -> CadGeometry.entitySegments(entity).map { (a, b) ->
            LineEntity(layerName = entity.layerName, colorAci = entity.colorAci, linetype = entity.linetype, start = a, end = b)
        }
        is HatchEntity -> CadGeometry.entitySegments(entity).map { (a, b) ->
            LineEntity(layerName = entity.layerName, colorAci = entity.colorAci, start = a, end = b)
        }
        is DonutEntity -> listOf(
            CircleEntity(layerName = entity.layerName, center = entity.center, radius = entity.innerRadius),
            CircleEntity(layerName = entity.layerName, center = entity.center, radius = entity.outerRadius)
        )
        is BlockRefEntity -> {
            val blk = blocks.firstOrNull { it.name.equals(entity.blockName, ignoreCase = true) } ?: return listOf(entity)
            blk.entities.map { child ->
                val s = scale(child, Vec2(0.0, 0.0), entity.scaleX)
                val r = rotate(s, Vec2(0.0, 0.0), Math.toRadians(entity.rotationDeg))
                translate(r, entity.insertionPoint, copy = true)
            }
        }
        else -> listOf(entity)
    }

    fun lengthenLine(entity: LineEntity, deltaLength: Double, nearPoint: Vec2?): LineEntity {
        val dir = (entity.end - entity.start).normalized()
        val len = entity.start.distanceTo(entity.end)
        val newLen = (len + deltaLength).coerceAtLeast(1.0)
        val extendEnd = nearPoint == null || nearPoint.distanceTo(entity.end) <= nearPoint.distanceTo(entity.start)
        return if (extendEnd) {
            entity.copy(end = entity.start + dir * newLen)
        } else {
            entity.copy(start = entity.end - dir * newLen)
        }
    }

    fun arrayRectangular(entities: List<CadEntity>, rows: Int, cols: Int, rowSpacing: Double, colSpacing: Double): List<CadEntity> {
        val out = mutableListOf<CadEntity>()
        for (r in 0 until rows.coerceIn(1, 20)) {
            for (c in 0 until cols.coerceIn(1, 20)) {
                if (r == 0 && c == 0) continue
                val delta = Vec2(c * colSpacing, r * rowSpacing)
                entities.forEach { out.add(translate(it, delta, copy = true)) }
            }
        }
        return out
    }

    fun arrayPolar(entities: List<CadEntity>, center: Vec2, count: Int, totalAngleDeg: Double = 360.0): List<CadEntity> {
        val n = count.coerceIn(2, 36)
        val stepDeg = if (totalAngleDeg >= 359.9) 360.0 / n else totalAngleDeg / (n - 1)
        val out = mutableListOf<CadEntity>()
        for (i in 1 until n) {
            val rad = Math.toRadians(stepDeg * i)
            entities.forEach { e ->
                val copied = translate(e, Vec2(0.0, 0.0), copy = true)
                out.add(rotate(copied, center, rad))
            }
        }
        return out
    }
}
