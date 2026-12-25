package com.example.cad.engine

import com.example.cad.model.*
import kotlin.math.*

data class SnapConfig(
    val osnapEnabled: Boolean = true,
    val enabledTypes: Set<OsnapType> = OsnapType.entries.toSet(),
    val gridSnapEnabled: Boolean = false,
    val gridSpacing: Double = 10.0,
    val orthoEnabled: Boolean = false,
    val polarEnabled: Boolean = true,
    val polarAngleDeg: Double = 45.0
)

object OsnapEngine {

    fun resolvePoint(
        rawWorld: Vec2,
        anchor: Vec2?,
        doc: CadDocument,
        snapConfig: SnapConfig,
        pickRadiusWorld: Double
    ): Pair<Vec2, OsnapResult?> {
        // 1. Try Object Snap first (highest precision)
        if (snapConfig.osnapEnabled) {
            val osnap = findOsnap(rawWorld, anchor, doc, snapConfig.enabledTypes, pickRadiusWorld)
            if (osnap != null) return osnap.point to osnap
        }

        // 2. Apply Ortho / Polar constraints relative to anchor
        var pt = rawWorld
        if (anchor != null) {
            val dx = pt.x - anchor.x
            val dy = pt.y - anchor.y
            val dist = hypot(dx, dy)
            if (dist > 1e-6) {
                if (snapConfig.orthoEnabled) {
                    pt = if (abs(dx) >= abs(dy)) Vec2(rawWorld.x, anchor.y) else Vec2(anchor.x, rawWorld.y)
                } else if (snapConfig.polarEnabled && snapConfig.polarAngleDeg > 0.0) {
                    val deg = Math.toDegrees(atan2(dy, dx))
                    val step = snapConfig.polarAngleDeg
                    val nearest = (deg / step).roundToInt() * step
                    if (abs(deg - nearest) < 6.0) {
                        val rad = Math.toRadians(nearest)
                        pt = Vec2(anchor.x + dist * cos(rad), anchor.y + dist * sin(rad))
                    }
                }
            }
        }

        // 3. Apply Grid Snap if enabled
        if (snapConfig.gridSnapEnabled && snapConfig.gridSpacing > 0.0) {
            val g = snapConfig.gridSpacing
            pt = Vec2((pt.x / g).roundToInt() * g, (pt.y / g).roundToInt() * g)
        }

        return pt to null
    }

    private fun findOsnap(
        p: Vec2,
        anchor: Vec2?,
        doc: CadDocument,
        enabled: Set<OsnapType>,
        radius: Double
    ): OsnapResult? {
        var best: OsnapResult? = null
        var bestDist = radius

        fun consider(pt: Vec2, type: OsnapType, entityId: String? = null) {
            if (type !in enabled) return
            val d = p.distanceTo(pt)
            if (d < bestDist) {
                bestDist = d
                best = OsnapResult(pt, type, entityId)
            }
        }

        val visible = doc.entities.filter { doc.isEntityVisible(it) }

        for (e in visible) {
            when (e) {
                is LineEntity -> {
                    consider(e.start, OsnapType.ENDPOINT, e.id)
                    consider(e.end, OsnapType.ENDPOINT, e.id)
                    consider(e.start.midpointTo(e.end), OsnapType.MIDPOINT, e.id)
                    if (anchor != null && OsnapType.PERPENDICULAR in enabled) {
                        val foot = CadGeometry.projectPointOnSegment(anchor, e.start, e.end)
                        consider(foot, OsnapType.PERPENDICULAR, e.id)
                    }
                }
                is PolylineEntity -> {
                    for (v in e.vertices) consider(v, OsnapType.ENDPOINT, e.id)
                    for (seg in CadGeometry.entitySegments(e)) {
                        consider(seg.first.midpointTo(seg.second), OsnapType.MIDPOINT, e.id)
                        if (anchor != null && OsnapType.PERPENDICULAR in enabled) {
                            consider(CadGeometry.projectPointOnSegment(anchor, seg.first, seg.second), OsnapType.PERPENDICULAR, e.id)
                        }
                    }
                }
                is CircleEntity -> {
                    consider(e.center, OsnapType.CENTER, e.id)
                    if (anchor != null && OsnapType.TANGENT in enabled) {
                        tangentPoints(anchor, e.center, e.radius).forEach {
                            consider(it, OsnapType.TANGENT, e.id)
                        }
                    }
                }
                is ArcEntity -> {
                    consider(e.center, OsnapType.CENTER, e.id)
                    consider(CadGeometry.pointOnCircle(e.center, e.radius, e.startAngleDeg), OsnapType.ENDPOINT, e.id)
                    consider(CadGeometry.pointOnCircle(e.center, e.radius, e.endAngleDeg), OsnapType.ENDPOINT, e.id)
                    val midAngle = e.startAngleDeg + CadGeometry.normalizeDeg(e.endAngleDeg - e.startAngleDeg) * 0.5
                    consider(CadGeometry.pointOnCircle(e.center, e.radius, midAngle), OsnapType.MIDPOINT, e.id)
                }
                is EllipseEntity -> consider(e.center, OsnapType.CENTER, e.id)
                is DonutEntity -> consider(e.center, OsnapType.CENTER, e.id)
                is PointEntity -> consider(e.position, OsnapType.ENDPOINT, e.id)
                is BlockRefEntity -> consider(e.insertionPoint, OsnapType.CENTER, e.id)
                is HatchEntity -> {
                    e.boundary.forEach { consider(it, OsnapType.ENDPOINT, e.id) }
                }
                else -> Unit
            }
        }

        // Intersections among nearby line segments (bounded for speed)
        if (OsnapType.INTERSECTION in enabled && bestDist > radius * 0.25) {
            val segs = visible.take(80).flatMap { e ->
                CadGeometry.entitySegments(e).map { e.id to it }
            }
            for (i in segs.indices) {
                for (j in i + 1 until segs.size) {
                    if (segs[i].first == segs[j].first) continue
                    val inter = CadGeometry.lineLineIntersection(
                        segs[i].second.first, segs[i].second.second,
                        segs[j].second.first, segs[j].second.second,
                        segmentsOnly = true
                    )
                    if (inter != null) consider(inter, OsnapType.INTERSECTION, segs[i].first)
                }
            }
        }

        // Nearest fallback (lower priority)
        if (best == null && OsnapType.NEAREST in enabled) {
            for (e in visible) {
                when (e) {
                    is LineEntity -> consider(CadGeometry.projectPointOnSegment(p, e.start, e.end), OsnapType.NEAREST, e.id)
                    is CircleEntity -> {
                        val dir = (p - e.center).normalized()
                        if (dir.length() > 0.5) consider(e.center + dir * e.radius, OsnapType.NEAREST, e.id)
                    }
                    else -> Unit
                }
            }
        }

        return best
    }

    private fun tangentPoints(external: Vec2, center: Vec2, radius: Double): List<Vec2> {
        val d = external.distanceTo(center)
        if (d <= radius + 1e-6) return emptyList()
        val baseAngle = atan2(external.y - center.y, external.x - center.x)
        val delta = acos((radius / d).coerceIn(-1.0, 1.0))
        return listOf(
            Vec2(center.x + radius * cos(baseAngle + delta), center.y + radius * sin(baseAngle + delta)),
            Vec2(center.x + radius * cos(baseAngle - delta), center.y + radius * sin(baseAngle - delta))
        )
    }
}
