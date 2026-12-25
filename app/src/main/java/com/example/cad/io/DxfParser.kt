package com.example.cad.io

import com.example.cad.model.*
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import kotlin.math.abs

object DxfParser {

    fun parse(inputStream: InputStream, documentId: String, fileName: String): CadDocument {
        val text = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { it.readText() }
        return parse(text, documentId, fileName)
    }

    fun parse(content: String, documentId: String, fileName: String): CadDocument {
        val lines = content.lineSequence().map { it.trimEnd('\r') }.toList()
        val pairs = ArrayList<Pair<Int, String>>(lines.size / 2)
        var i = 0
        while (i + 1 < lines.size) {
            val code = lines[i].trim().toIntOrNull()
            val value = lines[i + 1].trim()
            if (code != null) pairs.add(code to value)
            i += 2
        }

        val layers = mutableListOf<CadLayer>()
        val entities = mutableListOf<CadEntity>()
        val blocks = mutableListOf<CadBlock>()
        var unit = CadUnit.MM

        var section = ""
        var idx = 0
        while (idx < pairs.size) {
            val (code, value) = pairs[idx]
            if (code == 0 && value.equals("SECTION", true)) {
                idx++
                if (idx < pairs.size && pairs[idx].first == 2) {
                    section = pairs[idx].second.uppercase()
                }
                idx++
                continue
            }
            if (code == 0 && value.equals("ENDSEC", true)) {
                section = ""
                idx++
                continue
            }

            when (section) {
                "HEADER" -> {
                    if (code == 9 && value.equals("\$INSUNITS", true) && idx + 1 < pairs.size) {
                        val uCode = pairs[idx + 1].second.toIntOrNull() ?: 4
                        unit = CadUnit.entries.firstOrNull { it.dxfCode == uCode } ?: CadUnit.MM
                        idx += 2
                        continue
                    }
                }
                "TABLES" -> {
                    if (code == 0 && value.equals("LAYER", true)) {
                        idx++
                        val fields = mutableListOf<Pair<Int, String>>()
                        while (idx < pairs.size && pairs[idx].first != 0) {
                            fields.add(pairs[idx])
                            idx++
                        }
                        parseLayer(fields)?.let { layer ->
                            if (layers.none { it.name.equals(layer.name, true) }) layers.add(layer)
                        }
                        continue
                    }
                }
                "BLOCKS" -> {
                    if (code == 0 && value.equals("BLOCK", true)) {
                        idx++
                        var blkName = ""
                        var bx = 0.0
                        var by = 0.0
                        while (idx < pairs.size && pairs[idx].first != 0) {
                            when (pairs[idx].first) {
                                2 -> blkName = pairs[idx].second
                                10 -> bx = pairs[idx].second.toDoubleOrNull() ?: 0.0
                                20 -> by = pairs[idx].second.toDoubleOrNull() ?: 0.0
                            }
                            idx++
                        }
                        val blkEntities = mutableListOf<CadEntity>()
                        while (idx < pairs.size && !(pairs[idx].first == 0 && pairs[idx].second.equals("ENDBLK", true))) {
                            if (pairs[idx].first == 0) {
                                val type = pairs[idx].second.uppercase()
                                idx++
                                val eFields = mutableListOf<Pair<Int, String>>()
                                while (idx < pairs.size && pairs[idx].first != 0) {
                                    eFields.add(pairs[idx])
                                    idx++
                                }
                                parseEntity(type, eFields)?.let { blkEntities.add(it) }
                            } else idx++
                        }
                        if (blkName.isNotBlank() && !blkName.startsWith("*")) {
                            blocks.add(CadBlock(name = blkName, basePoint = Vec2(bx, by), entities = blkEntities))
                        }
                        idx++
                        continue
                    }
                }
                "ENTITIES" -> {
                    if (code == 0) {
                        val type = value.uppercase()
                        idx++
                        val fields = mutableListOf<Pair<Int, String>>()
                        while (idx < pairs.size && pairs[idx].first != 0) {
                            fields.add(pairs[idx])
                            idx++
                        }
                        if (type == "POLYLINE") {
                            val verts = mutableListOf<Vec2>()
                            val closed = ((fields.firstOrNull { it.first == 70 }?.second?.toIntOrNull() ?: 0) and 1) != 0
                            val layer = fields.firstOrNull { it.first == 8 }?.second ?: "0"
                            while (idx < pairs.size && !(pairs[idx].first == 0 && pairs[idx].second.equals("SEQEND", true))) {
                                if (pairs[idx].first == 0 && pairs[idx].second.equals("VERTEX", true)) {
                                    idx++
                                    var vx = 0.0; var vy = 0.0
                                    while (idx < pairs.size && pairs[idx].first != 0) {
                                        if (pairs[idx].first == 10) vx = pairs[idx].second.toDoubleOrNull() ?: 0.0
                                        if (pairs[idx].first == 20) vy = pairs[idx].second.toDoubleOrNull() ?: 0.0
                                        idx++
                                    }
                                    verts.add(Vec2(vx, vy))
                                } else idx++
                            }
                            if (verts.size >= 2) {
                                entities.add(PolylineEntity(layerName = layer, vertices = verts, isClosed = closed))
                            }
                        } else {
                            parseEntity(type, fields)?.let { entities.add(it) }
                        }
                        continue
                    }
                }
            }
            idx++
        }

        val finalLayers = if (layers.isEmpty()) CadDocument.defaultLayers() else {
            val base = layers.toMutableList()
            if (base.none { it.name == "0" }) base.add(0, CadLayer("0", 7))
            base
        }
        // Ensure any layer referenced by entities exists
        val layerSet = finalLayers.map { it.name.uppercase() }.toMutableSet()
        val extraLayers = mutableListOf<CadLayer>()
        entities.forEach { e ->
            if (e.layerName.uppercase() !in layerSet) {
                layerSet.add(e.layerName.uppercase())
                extraLayers.add(CadLayer(name = e.layerName, colorAci = 7))
            }
        }
        val mergedLayers = finalLayers + extraLayers
        val mergedBlocks = if (blocks.isEmpty()) CadDocument.defaultBlocks() else (CadDocument.defaultBlocks() + blocks).distinctBy { it.name.uppercase() }

        return CadDocument(
            id = documentId,
            name = fileName.removeSuffix(".dxf").removeSuffix(".DXF"),
            entities = entities,
            layers = mergedLayers,
            currentLayerName = mergedLayers.first().name,
            blocks = mergedBlocks,
            unit = unit,
            fileFormat = "DXF"
        )
    }

    private fun parseLayer(fields: List<Pair<Int, String>>): CadLayer? {
        val name = fields.firstOrNull { it.first == 2 }?.second?.takeIf { it.isNotBlank() } ?: return null
        val rawColor = fields.firstOrNull { it.first == 62 }?.second?.toIntOrNull() ?: 7
        val flags = fields.firstOrNull { it.first == 70 }?.second?.toIntOrNull() ?: 0
        val ltName = fields.firstOrNull { it.first == 6 }?.second
        val lwRaw = fields.firstOrNull { it.first == 370 }?.second?.toIntOrNull()
        val lwMm = if (lwRaw != null && lwRaw > 0) (lwRaw / 100f).coerceIn(0.05f, 2.0f) else 0.25f
        return CadLayer(
            name = name,
            colorAci = abs(rawColor).coerceAtLeast(1),
            linetype = CadLinetype.fromDxf(ltName),
            lineWeightMm = lwMm,
            isVisible = rawColor >= 0,
            isFrozen = (flags and 1) != 0,
            isLocked = (flags and 4) != 0
        )
    }

    private fun parseEntity(type: String, fields: List<Pair<Int, String>>): CadEntity? {
        val layer = fields.firstOrNull { it.first == 8 }?.second ?: "0"
        val color = fields.firstOrNull { it.first == 62 }?.second?.toIntOrNull()?.takeIf { it in 1..255 }
        val lt = fields.firstOrNull { it.first == 6 }?.second?.let { CadLinetype.fromDxf(it) }
        val lw = fields.firstOrNull { it.first == 370 }?.second?.toIntOrNull()?.takeIf { it > 0 }?.let { it / 100f }
        fun d(code: Int, def: Double = 0.0): Double = fields.firstOrNull { it.first == code }?.second?.toDoubleOrNull() ?: def
        fun s(code: Int, def: String = ""): String = fields.firstOrNull { it.first == code }?.second ?: def
        fun i(code: Int, def: Int = 0): Int = fields.firstOrNull { it.first == code }?.second?.toIntOrNull() ?: def

        return when (type) {
            "LINE" -> LineEntity(
                layerName = layer, colorAci = color, linetype = lt, lineWeightMm = lw,
                start = Vec2(d(10), d(20)), end = Vec2(d(11), d(21))
            )
            "LWPOLYLINE" -> {
                val verts = mutableListOf<Vec2>()
                var pendingX: Double? = null
                for ((c, v) in fields) {
                    when (c) {
                        10 -> pendingX = v.toDoubleOrNull()
                        20 -> {
                            val vy = v.toDoubleOrNull()
                            if (pendingX != null && vy != null) {
                                verts.add(Vec2(pendingX, vy))
                                pendingX = null
                            }
                        }
                    }
                }
                if (verts.size < 2) return null
                PolylineEntity(
                    layerName = layer, colorAci = color, linetype = lt, lineWeightMm = lw,
                    vertices = verts, isClosed = (i(70) and 1) != 0
                )
            }
            "CIRCLE" -> CircleEntity(
                layerName = layer, colorAci = color, linetype = lt, lineWeightMm = lw,
                center = Vec2(d(10), d(20)), radius = d(40, 10.0).coerceAtLeast(0.1)
            )
            "ARC" -> ArcEntity(
                layerName = layer, colorAci = color, linetype = lt, lineWeightMm = lw,
                center = Vec2(d(10), d(20)), radius = d(40, 10.0).coerceAtLeast(0.1),
                startAngleDeg = d(50, 0.0), endAngleDeg = d(51, 90.0)
            )
            "ELLIPSE" -> {
                val major = Vec2(d(11, 20.0), d(21, 0.0))
                val rx = major.length().coerceAtLeast(0.5)
                val ratio = d(40, 0.5).coerceIn(0.05, 1.0)
                val rot = Math.toDegrees(major.angleRad())
                EllipseEntity(
                    layerName = layer, colorAci = color, linetype = lt, lineWeightMm = lw,
                    center = Vec2(d(10), d(20)), radiusX = rx, radiusY = rx * ratio, rotationDeg = rot
                )
            }
            "SPLINE" -> {
                val pts = mutableListOf<Vec2>()
                var px: Double? = null
                for ((c, v) in fields) {
                    if (c == 10 || c == 11) px = v.toDoubleOrNull()
                    else if ((c == 20 || c == 21) && px != null) {
                        val py = v.toDoubleOrNull()
                        if (py != null) { pts.add(Vec2(px, py)); px = null }
                    }
                }
                if (pts.size < 2) return null
                SplineEntity(layerName = layer, colorAci = color, linetype = lt, lineWeightMm = lw, controlPoints = pts)
            }
            "POINT" -> PointEntity(
                layerName = layer, colorAci = color, position = Vec2(d(10), d(20))
            )
            "RAY", "XLINE" -> RayEntity(
                layerName = layer, colorAci = color, linetype = lt,
                origin = Vec2(d(10), d(20)),
                direction = Vec2(d(11, 1.0), d(21, 0.0)),
                isInfiniteBothWays = type == "XLINE"
            )
            "TEXT", "MTEXT" -> {
                val raw = s(1, "Text").replace("\\P", "\n")
                TextEntity(
                    layerName = layer, colorAci = color,
                    position = Vec2(d(10), d(20)),
                    text = raw,
                    height = d(40, 12.0).coerceAtLeast(2.0),
                    rotationDeg = d(50, 0.0),
                    isMultiline = type == "MTEXT"
                )
            }
            "DIMENSION" -> {
                val p1 = Vec2(d(13, d(10)), d(23, d(20)))
                val p2 = Vec2(d(14, p1.x + 50), d(24, p1.y))
                val dl = Vec2(d(10, (p1.x + p2.x) * 0.5), d(20, p1.y + 20))
                val value = d(42, p1.distanceTo(p2))
                DimensionEntity(
                    layerName = layer, colorAci = color,
                    kind = DimensionKind.ALIGNED, p1 = p1, p2 = p2, dimLinePoint = dl,
                    measuredValue = value, overrideText = s(1).takeIf { it.isNotBlank() && it != "<>" }
                )
            }
            "LEADER" -> {
                val pts = mutableListOf<Vec2>()
                var px: Double? = null
                for ((c, v) in fields) {
                    if (c == 10) px = v.toDoubleOrNull()
                    else if (c == 20 && px != null) {
                        val py = v.toDoubleOrNull()
                        if (py != null) { pts.add(Vec2(px, py)); px = null }
                    }
                }
                if (pts.size < 2) return null
                LeaderEntity(layerName = layer, colorAci = color, points = pts, label = s(3, "NOTE"))
            }
            "HATCH" -> {
                val pts = mutableListOf<Vec2>()
                var px: Double? = null
                for ((c, v) in fields) {
                    if (c == 10) px = v.toDoubleOrNull()
                    else if (c == 20 && px != null) {
                        val py = v.toDoubleOrNull()
                        if (py != null) { pts.add(Vec2(px, py)); px = null }
                    }
                }
                val clean = if (pts.size > 3 && pts.first().distanceTo(Vec2(0.0, 0.0)) < 0.001) pts.drop(1) else pts
                if (clean.size < 3) return null
                HatchEntity(
                    layerName = layer, colorAci = color, boundary = clean,
                    pattern = HatchPattern.fromDxf(s(2, "ANSI31")),
                    scale = d(41, 1.0).coerceAtLeast(0.1),
                    angleDeg = d(52, 45.0)
                )
            }
            "INSERT" -> BlockRefEntity(
                layerName = layer, colorAci = color,
                blockName = s(2, "HEX_BOLT"),
                insertionPoint = Vec2(d(10), d(20)),
                scaleX = d(41, 1.0),
                scaleY = d(42, 1.0),
                rotationDeg = d(50, 0.0)
            )
            else -> null
        }
    }
}
