package com.dwgpro.engine

import kotlin.math.max

data class DwgViewport(
    val widthPx: Float,
    val heightPx: Float,
    val centerWorld: DwgVec2,
    val pixelsPerWorldUnit: Float
) {
    fun visibleWorldBounds(): DwgBounds {
        val halfW = (widthPx * 0.5f) / max(1e-6f, pixelsPerWorldUnit)
        val halfH = (heightPx * 0.5f) / max(1e-6f, pixelsPerWorldUnit)
        return DwgBounds(
            minX = centerWorld.x - halfW,
            minY = centerWorld.y - halfH,
            maxX = centerWorld.x + halfW,
            maxY = centerWorld.y + halfH
        )
    }

    fun worldToScreen(pt: DwgVec2): Pair<Float, Float> {
        val sx = (widthPx * 0.5f + (pt.x - centerWorld.x) * pixelsPerWorldUnit).toFloat()
        // CAD Y-axis points upward; Android screen Y points downward.
        val sy = (heightPx * 0.5f - (pt.y - centerWorld.y) * pixelsPerWorldUnit).toFloat()
        return sx to sy
    }
}

data class DwgStrokeStyle(
    val argbColor: Long,
    val strokeWidthPx: Float,
    val dashPatternPx: FloatArray = FloatArray(0)
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DwgStrokeStyle) return false
        return argbColor == other.argbColor &&
            strokeWidthPx == other.strokeWidthPx &&
            dashPatternPx.contentEquals(other.dashPatternPx)
    }

    override fun hashCode(): Int {
        var result = argbColor.hashCode()
        result = 31 * result + strokeWidthPx.hashCode()
        result = 31 * result + dashPatternPx.contentHashCode()
        return result
    }
}

/** GPU-friendly, Compose/OpenGL/Canvas-agnostic render commands emitted by [DwgRenderer]. */
sealed interface DwgRenderCommand {
    val handle: String
    val style: DwgStrokeStyle

    data class Line(
        override val handle: String,
        override val style: DwgStrokeStyle,
        val x1: Float, val y1: Float, val x2: Float, val y2: Float
    ) : DwgRenderCommand

    data class Polyline(
        override val handle: String,
        override val style: DwgStrokeStyle,
        val screenPoints: List<Pair<Float, Float>>,
        val isClosed: Boolean
    ) : DwgRenderCommand

    data class Circle(
        override val handle: String,
        override val style: DwgStrokeStyle,
        val cx: Float, val cy: Float, val radiusPx: Float
    ) : DwgRenderCommand

    data class Arc(
        override val handle: String,
        override val style: DwgStrokeStyle,
        val cx: Float, val cy: Float, val radiusPx: Float,
        val startAngleDeg: Float, val sweepAngleDeg: Float
    ) : DwgRenderCommand

    data class Text(
        override val handle: String,
        override val style: DwgStrokeStyle,
        val x: Float, val y: Float,
        val text: String,
        val heightPx: Float,
        val rotationDeg: Float
    ) : DwgRenderCommand

    data class Point(
        override val handle: String,
        override val style: DwgStrokeStyle,
        val x: Float, val y: Float
    ) : DwgRenderCommand
}

data class DwgRenderFrame(
    val space: DwgSpace,
    val layoutName: String,
    val commands: List<DwgRenderCommand>,
    val totalEntitiesScanned: Int,
    val culledCount: Int,
    val lodSkippedCount: Int
)

/**
 * Generates viewport-culled, LOD-filtered render commands preserving CAD coordinates,
 * layer visibility/freeze flags, BYLAYER colors, line weights, linetypes, and Model/Paper space.
 */
class DwgRenderer {

    fun buildFrame(
        document: DwgDocument,
        viewport: DwgViewport,
        space: DwgSpace = document.activeSpace,
        layoutName: String = document.activeLayoutName,
        minFeaturePixels: Float = 0.75f
    ): DwgResult<DwgRenderFrame> {
        return try {
            val layerIndex = document.layers().associateBy { it.name }
            val linetypeIndex = document.linetypes().associateBy { it.name }
            val visibleBounds = viewport.visibleWorldBounds().expand(4.0 / max(1e-6f, viewport.pixelsPerWorldUnit))
            val sourceEntities = if (space == DwgSpace.MODEL) {
                document.modelSpaceEntities()
            } else {
                document.paperSpaceEntities(layoutName)
            }

            val commands = ArrayList<DwgRenderCommand>(sourceEntities.size)
            var culled = 0
            var lodSkipped = 0

            for (entity in sourceEntities) {
                if (!entity.meta.isVisible) {
                    culled++
                    continue
                }
                val layer = layerIndex[entity.meta.layerName]
                if (layer != null && (!layer.isVisible || layer.isFrozen)) {
                    culled++
                    continue
                }
                val bounds = entity.bounds()
                if (!bounds.intersects(visibleBounds)) {
                    culled++
                    continue
                }
                val maxDimPx = max(bounds.width, bounds.height).toFloat() * viewport.pixelsPerWorldUnit
                if (entity !is DwgEntity.Point && maxDimPx < minFeaturePixels) {
                    lodSkipped++
                    continue
                }

                val style = resolveStyle(entity.meta, layer, linetypeIndex, viewport.pixelsPerWorldUnit)
                emitEntityCommands(entity, style, viewport, commands)
            }

            DwgResult.Success(
                DwgRenderFrame(
                    space = space,
                    layoutName = layoutName,
                    commands = commands,
                    totalEntitiesScanned = sourceEntities.size,
                    culledCount = culled,
                    lodSkippedCount = lodSkipped
                )
            )
        } catch (t: Throwable) {
            DwgResult.Failure(DwgEngineError.FailedRender(t.message ?: "Failed to build render frame", t))
        }
    }

    private fun resolveStyle(
        meta: DwgEntityMetadata,
        layer: DwgLayer?,
        linetypes: Map<String, DwgLinetype>,
        pixelsPerWorldUnit: Float
    ): DwgStrokeStyle {
        val baseColor = meta.colorArgb ?: layer?.argbColor ?: 0xFFFFFFFFL
        val transparency = (meta.transparencyOverridePercent ?: layer?.transparencyPercent ?: 0).coerceIn(0, 90)
        val alphaFactor = (100 - transparency) / 100.0
        val baseAlpha = ((baseColor ushr 24) and 0xFFL).toDouble()
        val finalAlpha = (baseAlpha * alphaFactor).toLong().coerceIn(0L, 255L)
        val color = (finalAlpha shl 24) or (baseColor and 0x00FFFFFFL)
        val weightHundredthsMm = meta.lineWeightOverride ?: layer?.lineWeightHundredthsMm ?: 25
        val widthPx = (weightHundredthsMm / 100f * 2.2f).coerceIn(1f, 8f)
        val ltName = meta.linetypeOverride ?: layer?.linetypeName ?: "Continuous"
        val dash = linetypes[ltName]?.takeUnless { it.isContinuous }?.dashPattern
            ?.map { (it * pixelsPerWorldUnit).toFloat().coerceAtLeast(2f) }
            ?.toFloatArray()
            ?: FloatArray(0)
        return DwgStrokeStyle(argbColor = color, strokeWidthPx = widthPx, dashPatternPx = dash)
    }

    private fun emitEntityCommands(
        entity: DwgEntity,
        style: DwgStrokeStyle,
        vp: DwgViewport,
        out: MutableList<DwgRenderCommand>
    ) {
        val h = entity.meta.handle
        when (entity) {
            is DwgEntity.Line -> {
                val (x1, y1) = vp.worldToScreen(entity.start.toVec2())
                val (x2, y2) = vp.worldToScreen(entity.end.toVec2())
                out.add(DwgRenderCommand.Line(h, style, x1, y1, x2, y2))
            }
            is DwgEntity.LwPolyline -> {
                if (entity.vertices.size >= 2) {
                    out.add(DwgRenderCommand.Polyline(h, style, entity.vertices.map { vp.worldToScreen(it) }, entity.isClosed))
                }
            }
            is DwgEntity.Polyline3D -> {
                if (entity.vertices.size >= 2) {
                    out.add(DwgRenderCommand.Polyline(h, style, entity.vertices.map { vp.worldToScreen(it.toVec2()) }, entity.isClosed))
                }
            }
            is DwgEntity.Circle -> {
                val (cx, cy) = vp.worldToScreen(entity.center.toVec2())
                out.add(DwgRenderCommand.Circle(h, style, cx, cy, (entity.radius * vp.pixelsPerWorldUnit).toFloat()))
            }
            is DwgEntity.Arc -> {
                val (cx, cy) = vp.worldToScreen(entity.center.toVec2())
                val sweep = ((entity.endAngleDeg - entity.startAngleDeg) % 360.0).let {
                    if (it <= 0.0) it + 360.0 else it
                }
                out.add(
                    DwgRenderCommand.Arc(
                        h, style, cx, cy,
                        radiusPx = (entity.radius * vp.pixelsPerWorldUnit).toFloat(),
                        startAngleDeg = -entity.startAngleDeg.toFloat(),
                        sweepAngleDeg = -sweep.toFloat()
                    )
                )
            }
            is DwgEntity.Spline -> {
                if (entity.controlPoints.size >= 2) {
                    out.add(DwgRenderCommand.Polyline(h, style, entity.controlPoints.map { vp.worldToScreen(it.toVec2()) }, entity.isClosed))
                }
            }
            is DwgEntity.Point -> {
                val (x, y) = vp.worldToScreen(entity.location.toVec2())
                out.add(DwgRenderCommand.Point(h, style, x, y))
            }
            is DwgEntity.Text -> {
                val (x, y) = vp.worldToScreen(entity.insertionPoint.toVec2())
                out.add(
                    DwgRenderCommand.Text(
                        h, style, x, y, entity.content,
                        heightPx = (entity.height * vp.pixelsPerWorldUnit).toFloat().coerceAtLeast(8f),
                        rotationDeg = entity.rotationDeg.toFloat()
                    )
                )
            }
            is DwgEntity.Hatch -> {
                if (entity.boundary.size >= 2) {
                    out.add(DwgRenderCommand.Polyline(h, style, entity.boundary.map { vp.worldToScreen(it) }, isClosed = true))
                }
            }
            is DwgEntity.Dimension -> {
                val (x1, y1) = vp.worldToScreen(entity.defPoint1.toVec2())
                val (x2, y2) = vp.worldToScreen(entity.defPoint2.toVec2())
                out.add(DwgRenderCommand.Line(h, style, x1, y1, x2, y2))
            }
            is DwgEntity.Face3D -> {
                if (entity.vertices.size >= 2) {
                    out.add(DwgRenderCommand.Polyline(h, style, entity.vertices.map { vp.worldToScreen(it.toVec2()) }, isClosed = true))
                }
            }
            is DwgEntity.Region -> {
                if (entity.outerLoop.size >= 2) {
                    out.add(DwgRenderCommand.Polyline(h, style, entity.outerLoop.map { vp.worldToScreen(it) }, isClosed = true))
                }
            }
            is DwgEntity.Solid2D -> {
                if (entity.corners.size >= 2) {
                    out.add(DwgRenderCommand.Polyline(h, style, entity.corners.map { vp.worldToScreen(it.toVec2()) }, isClosed = true))
                }
            }
            is DwgEntity.Ellipse,
            is DwgEntity.Insert,
            is DwgEntity.Solid3D,
            is DwgEntity.Mesh,
            is DwgEntity.Surface,
            is DwgEntity.UnsupportedProxyEntity -> {
                val b = entity.bounds()
                val pts = listOf(
                    DwgVec2(b.minX, b.minY),
                    DwgVec2(b.maxX, b.minY),
                    DwgVec2(b.maxX, b.maxY),
                    DwgVec2(b.minX, b.maxY)
                ).map { vp.worldToScreen(it) }
                out.add(DwgRenderCommand.Polyline(h, style, pts, isClosed = true))
            }
        }
    }
}
