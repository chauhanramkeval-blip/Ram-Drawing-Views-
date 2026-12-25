package com.example.cad.io

import com.example.cad.engine.CadGeometry
import com.example.cad.model.*
import java.io.OutputStream
import java.io.OutputStreamWriter
import kotlin.math.cos
import kotlin.math.sin

object DxfWriter {

    fun write(doc: CadDocument, outputStream: OutputStream) {
        OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(serialize(doc)) }
    }

    fun serialize(doc: CadDocument): String {
        val sb = StringBuilder(8192)
        fun p(code: Int, value: Any) {
            sb.append(code).append('\n').append(value).append('\n')
        }
        fun fmt(v: Double): String = "%.4f".format(java.util.Locale.US, v)

        // HEADER
        val bounds = CadGeometry.documentBounds(doc) ?: Bounds2D(-100.0, -100.0, 100.0, 100.0)
        p(0, "SECTION"); p(2, "HEADER")
        p(9, "\$ACADVER"); p(1, "AC1024")
        p(9, "\$INSUNITS"); p(70, doc.unit.dxfCode)
        p(9, "\$EXTMIN"); p(10, fmt(bounds.minX)); p(20, fmt(bounds.minY)); p(30, "0.0")
        p(9, "\$EXTMAX"); p(10, fmt(bounds.maxX)); p(20, fmt(bounds.maxY)); p(30, "0.0")
        p(9, "\$CLAYER"); p(8, doc.currentLayerName)
        p(0, "ENDSEC")

        // TABLES (LTYPE + LAYER)
        p(0, "SECTION"); p(2, "TABLES")
        p(0, "TABLE"); p(2, "LTYPE"); p(70, CadLinetype.entries.size)
        for (lt in CadLinetype.entries) {
            p(0, "LTYPE"); p(2, lt.dxfName); p(70, 0); p(3, lt.label); p(72, 65)
            val pattern = lt.dashPatternPx
            if (pattern == null) {
                p(73, 0); p(40, "0.0")
            } else {
                p(73, pattern.size); p(40, fmt(pattern.sum().toDouble()))
                pattern.forEachIndexed { idx, v ->
                    p(49, fmt(if (idx % 2 == 0) v.toDouble() else -v.toDouble()))
                }
            }
        }
        p(0, "ENDTAB")

        p(0, "TABLE"); p(2, "LAYER"); p(70, doc.layers.size)
        for (layer in doc.layers) {
            p(0, "LAYER")
            p(2, layer.name)
            val flags = (if (layer.isFrozen) 1 else 0) or (if (layer.isLocked) 4 else 0)
            p(70, flags)
            p(62, if (layer.isVisible) layer.colorAci else -layer.colorAci)
            p(6, layer.linetype.dxfName)
            p(370, (layer.lineWeightMm * 100).toInt())
        }
        p(0, "ENDTAB")
        p(0, "ENDSEC")

        // BLOCKS
        p(0, "SECTION"); p(2, "BLOCKS")
        for (blk in doc.blocks) {
            p(0, "BLOCK")
            p(8, "0"); p(2, blk.name); p(70, 0)
            p(10, fmt(blk.basePoint.x)); p(20, fmt(blk.basePoint.y)); p(30, "0.0")
            blk.entities.forEach { writeEntity(it, sb, ::fmt) }
            p(0, "ENDBLK")
        }
        p(0, "ENDSEC")

        // ENTITIES
        p(0, "SECTION"); p(2, "ENTITIES")
        for (entity in doc.entities) {
            writeEntity(entity, sb, ::fmt)
        }
        p(0, "ENDSEC")

        p(0, "EOF")
        return sb.toString()
    }

    private fun writeEntity(entity: CadEntity, sb: StringBuilder, fmt: (Double) -> String) {
        fun p(code: Int, value: Any) { sb.append(code).append('\n').append(value).append('\n') }
        fun writeCommon() {
            p(8, entity.layerName)
            entity.colorAci?.let { p(62, it) }
            entity.linetype?.let { p(6, it.dxfName) }
            entity.lineWeightMm?.let { p(370, (it * 100).toInt()) }
        }

        when (entity) {
            is LineEntity -> {
                p(0, "LINE"); writeCommon()
                p(10, fmt(entity.start.x)); p(20, fmt(entity.start.y)); p(30, "0.0")
                p(11, fmt(entity.end.x)); p(21, fmt(entity.end.y)); p(31, "0.0")
            }
            is PolylineEntity -> {
                p(0, "LWPOLYLINE"); writeCommon()
                p(90, entity.vertices.size)
                p(70, if (entity.isClosed) 1 else 0)
                entity.vertices.forEach { v -> p(10, fmt(v.x)); p(20, fmt(v.y)) }
            }
            is CircleEntity -> {
                p(0, "CIRCLE"); writeCommon()
                p(10, fmt(entity.center.x)); p(20, fmt(entity.center.y)); p(30, "0.0")
                p(40, fmt(entity.radius))
            }
            is ArcEntity -> {
                p(0, "ARC"); writeCommon()
                p(10, fmt(entity.center.x)); p(20, fmt(entity.center.y)); p(30, "0.0")
                p(40, fmt(entity.radius))
                p(50, fmt(entity.startAngleDeg)); p(51, fmt(entity.endAngleDeg))
            }
            is EllipseEntity -> {
                p(0, "ELLIPSE"); writeCommon()
                p(10, fmt(entity.center.x)); p(20, fmt(entity.center.y)); p(30, "0.0")
                val r = Math.toRadians(entity.rotationDeg)
                p(11, fmt(entity.radiusX * cos(r))); p(21, fmt(entity.radiusX * sin(r))); p(31, "0.0")
                p(40, fmt((entity.radiusY / entity.radiusX.coerceAtLeast(0.01)).coerceIn(0.01, 1.0)))
                p(41, "0.0"); p(42, "6.283185")
            }
            is SplineEntity -> {
                p(0, "SPLINE"); writeCommon()
                p(70, if (entity.isClosed) 9 else 8)
                p(71, 3); p(73, entity.controlPoints.size)
                entity.controlPoints.forEach { pt ->
                    p(10, fmt(pt.x)); p(20, fmt(pt.y)); p(30, "0.0")
                }
            }
            is PointEntity -> {
                p(0, "POINT"); writeCommon()
                p(10, fmt(entity.position.x)); p(20, fmt(entity.position.y)); p(30, "0.0")
            }
            is RayEntity -> {
                p(0, if (entity.isInfiniteBothWays) "XLINE" else "RAY"); writeCommon()
                p(10, fmt(entity.origin.x)); p(20, fmt(entity.origin.y)); p(30, "0.0")
                val d = entity.direction.normalized()
                p(11, fmt(d.x)); p(21, fmt(d.y)); p(31, "0.0")
            }
            is DonutEntity -> {
                // Save as two concentric circles for universal DXF compatibility
                p(0, "CIRCLE"); writeCommon()
                p(10, fmt(entity.center.x)); p(20, fmt(entity.center.y)); p(30, "0.0"); p(40, fmt(entity.outerRadius))
                p(0, "CIRCLE"); writeCommon()
                p(10, fmt(entity.center.x)); p(20, fmt(entity.center.y)); p(30, "0.0"); p(40, fmt(entity.innerRadius))
            }
            is HatchEntity -> {
                p(0, "HATCH"); writeCommon()
                p(2, entity.pattern.dxfName)
                p(70, if (entity.pattern == HatchPattern.SOLID) 1 else 0)
                p(41, fmt(entity.scale)); p(52, fmt(entity.angleDeg))
                entity.boundary.forEach { v -> p(10, fmt(v.x)); p(20, fmt(v.y)) }
            }
            is TextEntity -> {
                p(0, if (entity.isMultiline) "MTEXT" else "TEXT"); writeCommon()
                p(10, fmt(entity.position.x)); p(20, fmt(entity.position.y)); p(30, "0.0")
                p(40, fmt(entity.height))
                p(50, fmt(entity.rotationDeg))
                p(1, entity.text.replace("\n", "\\P"))
            }
            is DimensionEntity -> {
                p(0, "DIMENSION"); writeCommon()
                p(10, fmt(entity.dimLinePoint.x)); p(20, fmt(entity.dimLinePoint.y)); p(30, "0.0")
                p(13, fmt(entity.p1.x)); p(23, fmt(entity.p1.y)); p(33, "0.0")
                p(14, fmt(entity.p2.x)); p(24, fmt(entity.p2.y)); p(34, "0.0")
                p(42, fmt(entity.measuredValue))
                p(1, entity.overrideText ?: "<>")
            }
            is LeaderEntity -> {
                p(0, "LEADER"); writeCommon()
                p(3, entity.label)
                entity.points.forEach { pt -> p(10, fmt(pt.x)); p(20, fmt(pt.y)); p(30, "0.0") }
            }
            is BlockRefEntity -> {
                p(0, "INSERT"); writeCommon()
                p(2, entity.blockName)
                p(10, fmt(entity.insertionPoint.x)); p(20, fmt(entity.insertionPoint.y)); p(30, "0.0")
                p(41, fmt(entity.scaleX)); p(42, fmt(entity.scaleY)); p(50, fmt(entity.rotationDeg))
            }
            is Solid3DEntity -> {
                // Export base footprint as LWPOLYLINE with note
                p(0, "LWPOLYLINE"); writeCommon()
                p(90, entity.profilePoints.size); p(70, 1)
                entity.profilePoints.forEach { v -> p(10, fmt(v.x)); p(20, fmt(v.y)) }
            }
        }
    }
}
