package com.example.ui.canvas

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import com.example.cad.command.ShapeInputController
import com.example.cad.engine.CadGeometry
import com.example.cad.model.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.EditorUiState
import kotlin.math.*

@Composable
fun CadViewportCanvas(
    state: EditorUiState,
    onCanvasSize: (IntSize) -> Unit,
    onTapWorld: (Vec2, Double) -> Unit,
    onCursorMove: (Vec2, Double) -> Unit,
    onPanScreen: (Float, Float) -> Unit,
    onZoomScreen: (Float, Float, Float, Float, Float) -> Unit,
    onLongPress: (Offset, Vec2) -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize(1080, 1600)) }
    val currentState by rememberUpdatedState(state)
    val dwgUnderlayImage = remember(state.dwgPreviewBitmap) {
        state.dwgPreviewBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    fun screenToWorld(offset: Offset, size: IntSize): Vec2 {
        val vp = currentState.viewport
        val cx = size.width * 0.5
        val cy = size.height * 0.5
        val wx = (offset.x - cx - vp.panX) / vp.zoom
        val wy = -(offset.y - cy - vp.panY) / vp.zoom
        return Vec2(wx, wy)
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(CadVoidBlack)
            .semantics { contentDescription = "Interactive CAD drawing workspace" }
            .onSizeChanged {
                canvasSize = it
                onCanvasSize(it)
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val downTime = System.currentTimeMillis()
                    val isStylus = down.type == PointerType.Stylus
                    var movedTotal = 0f
                    var multiTouchUsed = false
                    var longPressFired = false

                    val worldAtDown = screenToWorld(downPos, canvasSize)
                    val pickRad = (22f / currentState.viewport.zoom.coerceAtLeast(0.05f)).toDouble()
                    onCursorMove(worldAtDown, pickRad)

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            multiTouchUsed = true
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (abs(zoom - 1f) > 0.004f) {
                                onZoomScreen(
                                    zoom,
                                    centroid.x,
                                    centroid.y,
                                    canvasSize.width.toFloat(),
                                    canvasSize.height.toFloat()
                                )
                            }
                            if (pan.getDistance() > 0.5f) {
                                onPanScreen(pan.x, pan.y)
                            }
                            event.changes.forEach { it.consume() }
                        } else {
                            val change = pressed.first()
                            val delta = change.position - change.previousPosition
                            movedTotal += delta.getDistance()
                            val curWorld = screenToWorld(change.position, canvasSize)
                            val pr = (22f / currentState.viewport.zoom.coerceAtLeast(0.05f)).toDouble()

                            if (currentState.activeTool == CadTool.PAN ||
                                (currentState.activeTool == CadTool.SELECT && movedTotal > 10f && !isStylus)
                            ) {
                                onPanScreen(delta.x, delta.y)
                                change.consume()
                            } else {
                                onCursorMove(curWorld, pr)
                                if (!longPressFired && movedTotal < 12f && System.currentTimeMillis() - downTime > 580L) {
                                    longPressFired = true
                                    onLongPress(change.position, curWorld)
                                }
                            }
                        }
                    }

                    if (!multiTouchUsed && !longPressFired && movedTotal < 18f) {
                        val tapWorld = screenToWorld(downPos, canvasSize)
                        val pr = (24f / currentState.viewport.zoom.coerceAtLeast(0.05f)).toDouble()
                        onTapWorld(tapWorld, pr)
                    }
                }
            }
    ) {
        val vp = state.viewport
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f

        fun toScreen(p: Vec2): Offset = Offset(
            (cx + vp.panX + p.x * vp.zoom).toFloat(),
            (cy + vp.panY - p.y * vp.zoom).toFloat()
        )

        // 1. Adaptive Grid
        if (state.gridVisible) {
            drawAdaptiveGrid(vp.panX, vp.panY, vp.zoom, state.snapConfig.gridSpacing, cx, cy)
        }

        // 2. Layout paper frame when in Layout1 mode
        if (state.document.activeLayout == LayoutMode.LAYOUT1) {
            val tl = toScreen(Vec2(-420.0, 297.0))
            val br = toScreen(Vec2(420.0, -297.0))
            drawRect(
                color = Color.White.copy(alpha = 0.04f),
                topLeft = tl,
                size = Size(br.x - tl.x, br.y - tl.y)
            )
            drawRect(
                color = CadCyan.copy(alpha = 0.6f),
                topLeft = tl,
                size = Size(br.x - tl.x, br.y - tl.y),
                style = Stroke(width = 2f)
            )
        }

        // 2.5 Embedded DWG Preview Underlay (allows instant viewing, pan/zoom, and tracing on AC1032 DWGs)
        val previewBmp = state.dwgPreviewBitmap
        if (state.showDwgUnderlay && previewBmp != null && !previewBmp.isRecycled && dwgUnderlayImage != null) {
            val aspect = (previewBmp.width.toFloat() / previewBmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 4f)
            val worldW = 480.0
            val worldH = worldW / aspect
            val tl = toScreen(Vec2(-worldW * 0.5, worldH * 0.5))
            val br = toScreen(Vec2(worldW * 0.5, -worldH * 0.5))
            val drawW = (br.x - tl.x).roundToInt().coerceAtLeast(1)
            val drawH = (br.y - tl.y).roundToInt().coerceAtLeast(1)
            drawImage(
                image = dwgUnderlayImage,
                dstOffset = androidx.compose.ui.unit.IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
                dstSize = androidx.compose.ui.unit.IntSize(drawW, drawH),
                alpha = if (state.document.entities.isEmpty()) 0.92f else 0.35f
            )
            drawRect(
                color = CadCyan.copy(alpha = 0.45f),
                topLeft = tl,
                size = Size(br.x - tl.x, br.y - tl.y),
                style = Stroke(width = 1.5f)
            )
        }

        // 3. UCS Triad Icon
        drawUcsIcon(toScreen(state.document.ucs.origin), state.document.ucs.rotationDeg)

        // 4. All Visible CAD Entities
        val doc = state.document
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.MONOSPACE
            textAlign = Paint.Align.LEFT
        }

        for (entity in doc.entities) {
            if (!doc.isEntityVisible(entity)) continue
            val isSelected = entity.id in state.selectedIds
            val isFirstPick = entity.id == state.pendingFirstEntityId
            val layer = doc.getLayer(entity.layerName)
            val rawColor = when {
                isSelected -> CadAmber
                isFirstPick -> CadTurquoise
                else -> aciToColor(doc.resolveColorAci(entity))
            }
            val color = rawColor.copy(alpha = (1f - layer.transparency).coerceIn(0.15f, 1f))
            val lwPx = if (state.showLineWeights) {
                (doc.resolveLineWeight(entity) * 5.2f).coerceIn(1.3f, 6.5f)
            } else {
                2.0f
            } + (if (isSelected) 1.5f else 0f)

            val lt = doc.resolveLinetype(entity)
            val effect = lt.dashPatternPx?.let { PathEffect.dashPathEffect(it, 0f) }

            drawCadEntity(
                entity = entity,
                doc = doc,
                color = color,
                strokeWidth = lwPx,
                pathEffect = effect,
                zoom = vp.zoom,
                textPaint = textPaint,
                toScreen = ::toScreen
            )

            // Draw selection grips
            if (isSelected) {
                CadGeometry.gripPoints(entity).forEach { gp ->
                    val sp = toScreen(gp)
                    drawRect(
                        color = CadAmber,
                        topLeft = Offset(sp.x - 6f, sp.y - 6f),
                        size = Size(12f, 12f)
                    )
                    drawRect(
                        color = CadVoidBlack,
                        topLeft = Offset(sp.x - 6f, sp.y - 6f),
                        size = Size(12f, 12f),
                        style = Stroke(width = 1.5f)
                    )
                }
            }
        }

        // 5. Rubberband live preview while drawing
        drawRubberbandPreview(state, ::toScreen, textPaint)

        // 6. OSNAP Marker Glyph
        state.activeOsnap?.let { snap ->
            drawOsnapMarker(toScreen(snap.point), snap.type, textPaint)
        }

        // 7. Crosshair cursor
        val isLineMode = state.activeTool == CadTool.LINE
        val targetWorld = if (isLineMode && state.previewEndPoint != null) state.previewEndPoint else state.cursorWorld
        val curScreen = toScreen(targetWorld)
        drawCrosshair(
            pos = curScreen,
            fullScreen = state.crosshairFullScreen || isLineMode,
            dynamicInput = state.dynamicInput,
            world = targetWorld,
            unit = doc.unit,
            textPaint = textPaint,
            whiteLineCrosshair = isLineMode
        )
    }
}

private fun DrawScope.drawAdaptiveGrid(
    panX: Double,
    panY: Double,
    zoom: Float,
    baseSpacing: Double,
    cx: Float,
    cy: Float
) {
    var spacing = baseSpacing.coerceAtLeast(1.0)
    while (spacing * zoom < 18f) spacing *= 5.0
    while (spacing * zoom > 110f) spacing /= 2.0

    val minWx = (-cx - panX) / zoom
    val maxWx = (size.width - cx - panX) / zoom
    val minWy = -(size.height - cy - panY) / zoom
    val maxWy = (cy + panY) / zoom

    val startX = floor(minWx / spacing) * spacing
    val startY = floor(minWy / spacing) * spacing
    val majorEvery = 5

    var x = startX
    var safety = 0
    while (x <= maxWx && safety < 160) {
        val sx = (cx + panX + x * zoom).toFloat()
        val isAxis = abs(x) < spacing * 0.01
        val isMajor = (x / spacing).roundToInt() % majorEvery == 0
        drawLine(
            color = when {
                isAxis -> CadGreen.copy(alpha = 0.42f)
                isMajor -> CadBorder.copy(alpha = 0.55f)
                else -> CadBorder.copy(alpha = 0.22f)
            },
            start = Offset(sx, 0f),
            end = Offset(sx, size.height),
            strokeWidth = if (isAxis) 1.8f else if (isMajor) 1.2f else 0.7f
        )
        x += spacing
        safety++
    }

    var y = startY
    safety = 0
    while (y <= maxWy && safety < 160) {
        val sy = (cy + panY - y * zoom).toFloat()
        val isAxis = abs(y) < spacing * 0.01
        val isMajor = (y / spacing).roundToInt() % majorEvery == 0
        drawLine(
            color = when {
                isAxis -> CadCoral.copy(alpha = 0.42f)
                isMajor -> CadBorder.copy(alpha = 0.55f)
                else -> CadBorder.copy(alpha = 0.22f)
            },
            start = Offset(0f, sy),
            end = Offset(size.width, sy),
            strokeWidth = if (isAxis) 1.8f else if (isMajor) 1.2f else 0.7f
        )
        y += spacing
        safety++
    }
}

private fun DrawScope.drawUcsIcon(origin: Offset, rotationDeg: Double) {
    val len = 34f
    rotate(degrees = -rotationDeg.toFloat(), pivot = origin) {
        // X axis (red)
        drawLine(CadCoral, origin, Offset(origin.x + len, origin.y), strokeWidth = 2.4f)
        // Y axis (green)
        drawLine(CadGreen, origin, Offset(origin.x, origin.y - len), strokeWidth = 2.4f)
        drawRect(CadCyan, Offset(origin.x - 4f, origin.y - 4f), Size(8f, 8f), style = Stroke(1.5f))
    }
}

private fun DrawScope.drawCadEntity(
    entity: CadEntity,
    doc: CadDocument,
    color: Color,
    strokeWidth: Float,
    pathEffect: PathEffect?,
    zoom: Float,
    textPaint: Paint,
    toScreen: (Vec2) -> Offset
) {
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = pathEffect)
    when (entity) {
        is LineEntity -> drawLine(color, toScreen(entity.start), toScreen(entity.end), strokeWidth = strokeWidth, cap = StrokeCap.Round, pathEffect = pathEffect)
        is PolylineEntity -> {
            if (entity.vertices.size >= 2) {
                val path = Path().apply {
                    val p0 = toScreen(entity.vertices[0])
                    moveTo(p0.x, p0.y)
                    for (i in 1 until entity.vertices.size) {
                        val pt = toScreen(entity.vertices[i])
                        lineTo(pt.x, pt.y)
                    }
                    if (entity.isClosed) close()
                }
                drawPath(path, color, style = stroke)
            }
        }
        is CircleEntity -> {
            drawCircle(color, radius = (entity.radius * zoom).toFloat().coerceAtLeast(1f), center = toScreen(entity.center), style = stroke)
        }
        is ArcEntity -> {
            val c = toScreen(entity.center)
            val r = (entity.radius * zoom).toFloat().coerceAtLeast(1f)
            val sweep = CadGeometry.normalizeDeg(entity.endAngleDeg - entity.startAngleDeg).toFloat()
            drawArc(
                color = color,
                startAngle = -entity.startAngleDeg.toFloat(),
                sweepAngle = -sweep,
                useCenter = false,
                topLeft = Offset(c.x - r, c.y - r),
                size = Size(r * 2f, r * 2f),
                style = stroke
            )
        }
        is EllipseEntity -> {
            val c = toScreen(entity.center)
            val rx = (entity.radiusX * zoom).toFloat().coerceAtLeast(1f)
            val ry = (entity.radiusY * zoom).toFloat().coerceAtLeast(1f)
            rotate(-entity.rotationDeg.toFloat(), pivot = c) {
                drawOval(color, topLeft = Offset(c.x - rx, c.y - ry), size = Size(rx * 2f, ry * 2f), style = stroke)
            }
        }
        is SplineEntity -> {
            val pts = CadGeometry.sampleSpline(entity.controlPoints, 10, entity.isClosed)
            if (pts.size >= 2) {
                val path = Path().apply {
                    val p0 = toScreen(pts[0])
                    moveTo(p0.x, p0.y)
                    pts.drop(1).forEach { val pt = toScreen(it); lineTo(pt.x, pt.y) }
                }
                drawPath(path, color, style = stroke)
            }
        }
        is PointEntity -> {
            val p = toScreen(entity.position)
            drawLine(color, Offset(p.x - 6f, p.y), Offset(p.x + 6f, p.y), 2f)
            drawLine(color, Offset(p.x, p.y - 6f), Offset(p.x, p.y + 6f), 2f)
            drawCircle(color, 3f, p, style = Stroke(1.2f))
        }
        is RayEntity -> {
            val d = entity.direction.normalized() * 3000.0
            val a = if (entity.isInfiniteBothWays) toScreen(entity.origin - d) else toScreen(entity.origin)
            val b = toScreen(entity.origin + d)
            drawLine(color.copy(alpha = 0.7f), a, b, strokeWidth = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f))
        }
        is DonutEntity -> {
            val c = toScreen(entity.center)
            val ro = (entity.outerRadius * zoom).toFloat().coerceAtLeast(2f)
            val ri = (entity.innerRadius * zoom).toFloat().coerceAtLeast(1f)
            val mid = (ro + ri) * 0.5f
            drawCircle(color.copy(alpha = 0.45f), radius = mid, center = c, style = Stroke(width = (ro - ri).coerceAtLeast(1f)))
            drawCircle(color, radius = ro, center = c, style = Stroke(1.6f))
            drawCircle(color, radius = ri, center = c, style = Stroke(1.6f))
        }
        is HatchEntity -> {
            if (entity.boundary.size >= 3) {
                val path = Path().apply {
                    val p0 = toScreen(entity.boundary[0])
                    moveTo(p0.x, p0.y)
                    entity.boundary.drop(1).forEach { val pt = toScreen(it); lineTo(pt.x, pt.y) }
                    close()
                }
                if (entity.pattern == HatchPattern.SOLID) {
                    drawPath(path, color.copy(alpha = 0.28f))
                } else {
                    drawPath(path, color.copy(alpha = 0.08f))
                    // Draw clipped hatch lines inside polygon bounds
                    val bounds = Bounds2D.fromPoints(entity.boundary)
                    if (bounds != null) {
                        val tl = toScreen(Vec2(bounds.minX, bounds.maxY))
                        val br = toScreen(Vec2(bounds.maxX, bounds.minY))
                        val step = (14f / entity.scale.toFloat()).coerceIn(6f, 36f)
                        drawIntoCanvas { canvas ->
                            canvas.save()
                            canvas.clipPath(path)
                            val maxSpan = max(br.x - tl.x, br.y - tl.y) * 2f
                            var d = -maxSpan
                            val hp = android.graphics.Paint().apply {
                                this.color = color.copy(alpha = 0.52f).toArgb()
                                this.strokeWidth = 1f
                                isAntiAlias = true
                            }
                            while (d <= maxSpan) {
                                when (entity.pattern) {
                                    HatchPattern.ANSI31, HatchPattern.ANSI32 -> {
                                        canvas.nativeCanvas.drawLine(tl.x + d, tl.y, tl.x + d - maxSpan, tl.y + maxSpan, hp)
                                        if (entity.pattern == HatchPattern.ANSI32) {
                                            canvas.nativeCanvas.drawLine(tl.x + d + 4f, tl.y, tl.x + d + 4f - maxSpan, tl.y + maxSpan, hp)
                                        }
                                    }
                                    HatchPattern.CROSS -> {
                                        canvas.nativeCanvas.drawLine(tl.x + d, tl.y, tl.x + d, br.y, hp)
                                        canvas.nativeCanvas.drawLine(tl.x, tl.y + d, br.x, tl.y + d, hp)
                                    }
                                    HatchPattern.HORIZONTAL -> canvas.nativeCanvas.drawLine(tl.x, tl.y + d, br.x, tl.y + d, hp)
                                    HatchPattern.VERTICAL -> canvas.nativeCanvas.drawLine(tl.x + d, tl.y, tl.x + d, br.y, hp)
                                    else -> canvas.nativeCanvas.drawLine(tl.x + d, tl.y, tl.x + d - maxSpan, tl.y + maxSpan, hp)
                                }
                                d += step
                            }
                            canvas.restore()
                        }
                    }
                }
                drawPath(path, color.copy(alpha = 0.7f), style = Stroke(width = 1.2f))
            }
        }
        is TextEntity -> {
            val pos = toScreen(entity.position)
            textPaint.color = color.toArgb()
            textPaint.textSize = (entity.height * zoom).toFloat().coerceIn(9f, 64f)
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.save()
                canvas.nativeCanvas.rotate(-entity.rotationDeg.toFloat(), pos.x, pos.y)
                entity.text.split("\n").forEachIndexed { idx, line ->
                    canvas.nativeCanvas.drawText(line, pos.x, pos.y + idx * textPaint.textSize * 1.22f, textPaint)
                }
                canvas.nativeCanvas.restore()
            }
        }
        is DimensionEntity -> {
            val a = toScreen(entity.p1)
            val b = toScreen(entity.p2)
            val d = toScreen(entity.dimLinePoint)
            val dimColor = if (color == CadAmber) CadAmber else color
            drawLine(dimColor.copy(alpha = 0.65f), a, d, 1.2f)
            drawLine(dimColor.copy(alpha = 0.65f), b, d, 1.2f)
            drawCircle(dimColor, 3.5f, a)
            drawCircle(dimColor, 3.5f, b)
            textPaint.color = dimColor.toArgb()
            textPaint.textSize = 24f
            val label = entity.overrideText ?: "${"%.1f".format(entity.measuredValue)} ${doc.unit.symbol}"
            val tw = textPaint.measureText(label)
            drawRect(CadVoidBlack.copy(alpha = 0.85f), Offset(d.x - tw * 0.5f - 6f, d.y - 26f), Size(tw + 12f, 32f))
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(label, d.x - tw * 0.5f, d.y - 3f, textPaint)
            }
        }
        is LeaderEntity -> {
            if (entity.points.size >= 2) {
                val path = Path().apply {
                    val p0 = toScreen(entity.points[0])
                    moveTo(p0.x, p0.y)
                    entity.points.drop(1).forEach { val pt = toScreen(it); lineTo(pt.x, pt.y) }
                }
                drawPath(path, color, style = Stroke(width = 1.6f))
                val tip = toScreen(entity.points.first())
                drawCircle(color, 4.5f, tip)
                val end = toScreen(entity.points.last())
                textPaint.color = color.toArgb()
                textPaint.textSize = 23f
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(entity.label, end.x + 8f, end.y + 6f, textPaint)
                }
            }
        }
        is BlockRefEntity -> {
            val blk = doc.getBlock(entity.blockName) ?: return
            val rad = Math.toRadians(entity.rotationDeg)
            val cR = cos(rad); val sR = sin(rad)
            fun tx(p: Vec2): Vec2 = Vec2(
                entity.insertionPoint.x + (p.x * cR - p.y * sR) * entity.scaleX,
                entity.insertionPoint.y + (p.x * sR + p.y * cR) * entity.scaleY
            )
            blk.entities.forEach { child ->
                val transformed = when (child) {
                    is LineEntity -> child.copy(start = tx(child.start), end = tx(child.end))
                    is CircleEntity -> child.copy(center = tx(child.center), radius = child.radius * abs(entity.scaleX))
                    is ArcEntity -> child.copy(
                        center = tx(child.center),
                        radius = child.radius * abs(entity.scaleX),
                        startAngleDeg = child.startAngleDeg + entity.rotationDeg,
                        endAngleDeg = child.endAngleDeg + entity.rotationDeg
                    )
                    is PolylineEntity -> child.copy(vertices = child.vertices.map(::tx))
                    is TextEntity -> child.copy(position = tx(child.position), height = child.height * abs(entity.scaleX))
                    else -> child
                }
                val chColor = child.colorAci?.let { aciToColor(it) } ?: color
                drawCadEntity(transformed, doc, chColor, strokeWidth, pathEffect, zoom, textPaint, toScreen)
            }
        }
        is Solid3DEntity -> {
            if (entity.profilePoints.size >= 2) {
                val path = Path().apply {
                    val p0 = toScreen(entity.profilePoints[0])
                    moveTo(p0.x, p0.y)
                    entity.profilePoints.drop(1).forEach { val pt = toScreen(it); lineTo(pt.x, pt.y) }
                    close()
                }
                drawPath(path, color.copy(alpha = 0.14f))
                drawPath(path, color, style = Stroke(width = strokeWidth, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)))
            }
        }
    }
}

private fun DrawScope.drawRubberbandPreview(
    state: EditorUiState,
    toScreen: (Vec2) -> Offset,
    textPaint: Paint
) {
    val pts = state.pendingPoints
    if (pts.isEmpty()) return
    val isLineMode = state.activeTool == CadTool.LINE
    val cur = if (isLineMode && state.previewEndPoint != null) state.previewEndPoint else state.cursorWorld
    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
    val previewColor = if (isLineMode) CadTurquoise else CadCyan.copy(alpha = 0.85f)

    if (state.specialMode == com.example.ui.viewmodel.SpecialCommandMode.ZOOM_WINDOW) {
        val verts = CadGeometry.rectangleVertices(pts[0], cur)
        val p = Path().apply {
            val p0 = toScreen(verts[0]); moveTo(p0.x, p0.y)
            verts.drop(1).forEach { val sp = toScreen(it); lineTo(sp.x, sp.y) }
            close()
        }
        drawPath(p, CadBlue.copy(alpha = 0.14f))
        drawPath(p, CadBlue, style = Stroke(2f, pathEffect = dash))
        return
    }

    when (state.activeTool) {
        CadTool.LINE -> {
            val startWorld = pts.last()
            val a = toScreen(startWorld)
            val b = toScreen(cur)
            // Crisp real-time preview line + subtle cyan endpoint handle
            drawLine(previewColor, a, b, strokeWidth = 2.6f, pathEffect = if (state.lineInputState.isManuallyEdited) null else dash)
            drawCircle(CadCyan, 5.5f, b, style = Stroke(2f))
            val d = startWorld.distanceTo(cur)
            val angleDeg = Math.toDegrees(atan2(cur.y - startWorld.y, cur.x - startWorld.x))
            val label = "${"%.1f".format(d)} ${state.document.unit.symbol}  ∠${"%.1f".format(angleDeg)}°"
            textPaint.color = CadTurquoise.toArgb()
            textPaint.textSize = 23f
            val tw = textPaint.measureText(label)
            val lx = ((a.x + b.x) * 0.5f - tw * 0.5f).coerceIn(10f, size.width - tw - 10f)
            val ly = ((a.y + b.y) * 0.5f - 14f).coerceIn(28f, size.height - 14f)
            drawRect(CadVoidBlack.copy(alpha = 0.82f), Offset(lx - 6f, ly - 20f), Size(tw + 12f, 26f))
            drawIntoCanvas { c ->
                c.nativeCanvas.drawText(label, lx, ly, textPaint)
            }
        }
        CadTool.RAY, CadTool.XLINE -> {
            val target = ShapeInputController.resolveTargetPoint(state.shapeInputState, pts[0], cur)
            val a = toScreen(pts[0]); val b = toScreen(target)
            val strokeEffect = if (state.shapeInputState.isLocked) null else dash
            drawLine(previewColor, a, b, strokeWidth = 2.2f, pathEffect = strokeEffect)
            drawCircle(CadCyan, 5f, b, style = Stroke(1.8f))
            val (d, ang) = com.example.cad.command.CommandInputController.polarFromPoints(pts[0], target)
            drawDimTag(
                label = "${"%.1f".format(d)} ${state.document.unit.symbol}  ∠${"%.1f".format(ang)}°",
                anchor = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f - 12f),
                textPaint = textPaint
            )
        }
        CadTool.DIM_LINEAR, CadTool.DIM_ALIGNED,
        CadTool.MEASURE_DIST, CadTool.LEADER, CadTool.MLEADER, CadTool.MOVE, CadTool.COPY,
        CadTool.ROTATE, CadTool.MIRROR, CadTool.SCALE, CadTool.STRETCH -> {
            val a = toScreen(pts.last()); val b = toScreen(cur)
            drawLine(previewColor, a, b, strokeWidth = 2f, pathEffect = dash)
            val d = pts.last().distanceTo(cur)
            val ang = Math.toDegrees(atan2(cur.y - pts.last().y, cur.x - pts.last().x))
            drawDimTag(
                label = "${"%.1f".format(d)} ${state.document.unit.symbol}  ∠${"%.1f".format(ang)}°",
                anchor = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f - 10f),
                textPaint = textPaint
            )
        }
        CadTool.CIRCLE -> {
            val (radW, angDeg) = ShapeInputController.resolveCircle(state.shapeInputState, pts[0], cur)
            val c = toScreen(pts[0])
            val r = (radW * state.viewport.zoom).toFloat().coerceAtLeast(1f)
            val radEnd = com.example.cad.command.CommandInputController.endpointFromPolar(pts[0], radW, angDeg)
            val endPx = toScreen(radEnd)
            val strokeEffect = if (state.shapeInputState.isLocked) null else dash
            drawCircle(previewColor, r, c, style = Stroke(2.2f, pathEffect = strokeEffect))
            drawLine(previewColor.copy(alpha = 0.6f), c, endPx, 1.5f)
            drawCircle(CadCyan, 4.5f, endPx, style = Stroke(1.6f))
            drawDimTag(
                label = "R ${"%.1f".format(radW)} (Ø${"%.1f".format(radW * 2.0)})  ∠${"%.1f".format(angDeg)}°",
                anchor = Offset((c.x + endPx.x) * 0.5f, (c.y + endPx.y) * 0.5f - 14f),
                textPaint = textPaint
            )
        }
        CadTool.DONUT -> {
            val spec = ShapeInputController.resolveDonut(state.shapeInputState, pts[0], cur)
            val c = toScreen(pts[0])
            val ro = (spec.outerRadius * state.viewport.zoom).toFloat().coerceAtLeast(2f)
            val ri = (spec.innerRadius * state.viewport.zoom).toFloat().coerceAtLeast(1f)
            val ringColor = if (spec.isValid) previewColor else CadCoral
            val strokeEffect = if (state.shapeInputState.isLocked) null else dash
            if (ro > ri) {
                val mid = (ro + ri) * 0.5f
                drawCircle(ringColor.copy(alpha = 0.25f), mid, c, style = Stroke(width = (ro - ri).coerceAtLeast(1f)))
            }
            drawCircle(ringColor, ro, c, style = Stroke(2f, pathEffect = strokeEffect))
            drawCircle(ringColor, ri, c, style = Stroke(1.8f, pathEffect = strokeEffect))
            drawDimTag(
                label = "OR ${"%.1f".format(spec.outerRadius)}  IR ${"%.1f".format(spec.innerRadius)}  (OD ${"%.1f".format(spec.outerRadius * 2)})",
                anchor = Offset(c.x, c.y - ro - 16f),
                textPaint = textPaint
            )
        }
        CadTool.RECTANGLE, CadTool.HATCH -> {
            val spec = ShapeInputController.resolveRectangleParams(state.shapeInputState, pts[0], cur)
            val strokeEffect = if (state.shapeInputState.isLocked) null else dash
            val p = Path().apply {
                val p0 = toScreen(spec.vertices[0]); moveTo(p0.x, p0.y)
                spec.vertices.drop(1).forEach { val sp = toScreen(it); lineTo(sp.x, sp.y) }
                close()
            }
            drawPath(p, previewColor.copy(alpha = 0.08f))
            drawPath(p, previewColor, style = Stroke(2.2f, pathEffect = strokeEffect))
            val c0 = toScreen(spec.vertices[0])
            val c2 = toScreen(spec.vertices[2])
            drawDimTag(
                label = "${"%.1f".format(spec.width)} × ${"%.1f".format(spec.height)}  ∠${"%.1f".format(spec.angleDeg)}°",
                anchor = Offset((c0.x + c2.x) * 0.5f, min(c0.y, c2.y) - 16f),
                textPaint = textPaint
            )
        }
        CadTool.POLYGON -> {
            val spec = ShapeInputController.resolvePolygon(state.shapeInputState, pts[0], cur, state.polygonSides)
            val strokeEffect = if (state.shapeInputState.isLocked) null else dash
            val p = Path().apply {
                val p0 = toScreen(spec.vertices[0]); moveTo(p0.x, p0.y)
                spec.vertices.drop(1).forEach { val sp = toScreen(it); lineTo(sp.x, sp.y) }
                close()
            }
            drawPath(p, previewColor, style = Stroke(2.2f, pathEffect = strokeEffect))
            val c = toScreen(pts[0])
            val v0 = toScreen(spec.vertices[0])
            drawLine(previewColor.copy(alpha = 0.5f), c, v0, 1.4f)
            drawDimTag(
                label = "${spec.sides} sides  R ${"%.1f".format(spec.radius)}  ∠${"%.1f".format(spec.angleDeg)}°",
                anchor = Offset((c.x + v0.x) * 0.5f, (c.y + v0.y) * 0.5f - 14f),
                textPaint = textPaint
            )
        }
        CadTool.ELLIPSE -> {
            val spec = ShapeInputController.resolveEllipse(state.shapeInputState, pts[0], cur)
            val c = toScreen(pts[0])
            val rx = (spec.radiusX * state.viewport.zoom).toFloat().coerceAtLeast(2f)
            val ry = (spec.radiusY * state.viewport.zoom).toFloat().coerceAtLeast(2f)
            val strokeEffect = if (state.shapeInputState.isLocked) null else dash
            rotate(-spec.rotationDeg.toFloat(), pivot = c) {
                drawOval(previewColor, Offset(c.x - rx, c.y - ry), Size(rx * 2f, ry * 2f), style = Stroke(2.2f, pathEffect = strokeEffect))
                drawLine(previewColor.copy(alpha = 0.45f), Offset(c.x - rx, c.y), Offset(c.x + rx, c.y), 1.2f)
                drawLine(previewColor.copy(alpha = 0.45f), Offset(c.x, c.y - ry), Offset(c.x, c.y + ry), 1.2f)
            }
            drawDimTag(
                label = "Rx ${"%.1f".format(spec.radiusX)}  Ry ${"%.1f".format(spec.radiusY)}  ∠${"%.1f".format(spec.rotationDeg)}°",
                anchor = Offset(c.x, c.y - max(rx, ry) - 16f),
                textPaint = textPaint
            )
        }
        CadTool.PLINE, CadTool.SPLINE, CadTool.BOUNDARY, CadTool.ARC -> {
            val target = ShapeInputController.resolveTargetPoint(state.shapeInputState, pts.last(), cur)
            val all = pts + target
            val p = Path().apply {
                val p0 = toScreen(all[0]); moveTo(p0.x, p0.y)
                all.drop(1).forEach { val sp = toScreen(it); lineTo(sp.x, sp.y) }
            }
            drawPath(p, previewColor, style = Stroke(2.1f, pathEffect = if (state.shapeInputState.isLocked) null else dash))
            val a = toScreen(pts.last()); val b = toScreen(target)
            drawCircle(CadCyan, 4.5f, b, style = Stroke(1.6f))
            val (d, ang) = com.example.cad.command.CommandInputController.polarFromPoints(pts.last(), target)
            drawDimTag(
                label = "${"%.1f".format(d)} ${state.document.unit.symbol}  ∠${"%.1f".format(ang)}°",
                anchor = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f - 14f),
                textPaint = textPaint
            )
        }
        CadTool.MEASURE_AREA -> {
            val all = pts + cur
            val p = Path().apply {
                val p0 = toScreen(all[0]); moveTo(p0.x, p0.y)
                all.drop(1).forEach { val sp = toScreen(it); lineTo(sp.x, sp.y) }
            }
            drawPath(p, previewColor, style = Stroke(2f, pathEffect = dash))
        }
        else -> Unit
    }

    pts.forEach { pt ->
        val sp = toScreen(pt)
        drawCircle(CadCyan, 5.5f, sp)
    }
}

private fun DrawScope.drawDimTag(
    label: String,
    anchor: Offset,
    textPaint: Paint
) {
    textPaint.color = CadTurquoise.toArgb()
    textPaint.textSize = 21f
    val tw = textPaint.measureText(label)
    val lx = (anchor.x - tw * 0.5f).coerceIn(10f, (size.width - tw - 10f).coerceAtLeast(10f))
    val ly = anchor.y.coerceIn(28f, (size.height - 14f).coerceAtLeast(28f))
    drawRect(CadVoidBlack.copy(alpha = 0.84f), Offset(lx - 6f, ly - 19f), Size(tw + 12f, 25f))
    drawRect(CadTurquoise.copy(alpha = 0.45f), Offset(lx - 6f, ly - 19f), Size(tw + 12f, 25f), style = Stroke(1f))
    drawIntoCanvas { c ->
        c.nativeCanvas.drawText(label, lx, ly, textPaint)
    }
}

private fun DrawScope.drawOsnapMarker(pos: Offset, type: OsnapType, textPaint: Paint) {
    val c = CadTurquoise
    val r = 10f
    when (type) {
        OsnapType.ENDPOINT -> drawRect(c, Offset(pos.x - r, pos.y - r), Size(r * 2f, r * 2f), style = Stroke(2.5f))
        OsnapType.MIDPOINT -> {
            val p = Path().apply {
                moveTo(pos.x, pos.y - r - 2f)
                lineTo(pos.x - r - 1f, pos.y + r)
                lineTo(pos.x + r + 1f, pos.y + r)
                close()
            }
            drawPath(p, c, style = Stroke(2.5f))
        }
        OsnapType.CENTER -> drawCircle(c, r, pos, style = Stroke(2.5f))
        OsnapType.INTERSECTION -> {
            drawLine(c, Offset(pos.x - r, pos.y - r), Offset(pos.x + r, pos.y + r), 2.5f)
            drawLine(c, Offset(pos.x - r, pos.y + r), Offset(pos.x + r, pos.y - r), 2.5f)
        }
        else -> drawCircle(c, r, pos, style = Stroke(2.2f))
    }
    textPaint.color = c.toArgb()
    textPaint.textSize = 20f
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawText(type.shortCode, pos.x + 14f, pos.y - 12f, textPaint)
    }
}

private fun DrawScope.drawCrosshair(
    pos: Offset,
    fullScreen: Boolean,
    dynamicInput: Boolean,
    world: Vec2,
    unit: CadUnit,
    textPaint: Paint,
    whiteLineCrosshair: Boolean = false
) {
    val col = if (whiteLineCrosshair) Color.White else CadCyan.copy(alpha = 0.65f)
    if (fullScreen) {
        drawLine(col.copy(alpha = if (whiteLineCrosshair) 0.55f else 0.35f), Offset(0f, pos.y), Offset(size.width, pos.y), if (whiteLineCrosshair) 1.2f else 1f)
        drawLine(col.copy(alpha = if (whiteLineCrosshair) 0.55f else 0.35f), Offset(pos.x, 0f), Offset(pos.x, size.height), if (whiteLineCrosshair) 1.2f else 1f)
    } else {
        drawLine(col, Offset(pos.x - 24f, pos.y), Offset(pos.x + 24f, pos.y), 1.4f)
        drawLine(col, Offset(pos.x, pos.y - 24f), Offset(pos.x, pos.y + 24f), 1.4f)
    }
    drawRect(col, Offset(pos.x - 4.5f, pos.y - 4.5f), Size(9f, 9f), style = Stroke(if (whiteLineCrosshair) 1.6f else 1.3f))
    if (dynamicInput || whiteLineCrosshair) {
        val label = "${"%.1f".format(world.x)}, ${"%.1f".format(world.y)} ${unit.symbol}"
        textPaint.color = if (whiteLineCrosshair) CadCyan.toArgb() else CadTextPrimary.toArgb()
        textPaint.textSize = 20f
        val tw = textPaint.measureText(label)
        val bx = (pos.x + 16f).coerceAtMost(size.width - tw - 24f)
        val by = (pos.y + 34f).coerceAtMost(size.height - 16f)
        drawRect(CadCharcoal.copy(alpha = 0.90f), Offset(bx - 6f, by - 21f), Size(tw + 12f, 28f))
        if (whiteLineCrosshair) {
            drawRect(CadCyan.copy(alpha = 0.65f), Offset(bx - 6f, by - 21f), Size(tw + 12f, 28f), style = Stroke(1f))
        }
        drawIntoCanvas { c -> c.nativeCanvas.drawText(label, bx, by, textPaint) }
    }
}
