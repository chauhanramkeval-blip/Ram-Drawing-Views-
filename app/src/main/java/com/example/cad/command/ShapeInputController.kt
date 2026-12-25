package com.example.cad.command

import com.example.cad.model.CadTool
import com.example.cad.model.CadUnit
import com.example.cad.model.Vec2
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

enum class ShapeField(val label: String, val unitSuffix: String = "") {
    WIDTH("Width"),
    HEIGHT("Height"),
    RADIUS("Radius"),
    DIAMETER("Diameter"),
    ANGLE("Angle", "°"),
    SIDES("Sides"),
    MAJOR_RX("Major Rx"),
    MINOR_RY("Minor Ry"),
    INNER_RADIUS("Inner R"),
    OUTER_RADIUS("Outer R"),
    INNER_DIA("Inner Ø"),
    OUTER_DIA("Outer Ø"),
    LENGTH("Length"),
    X("X"),
    Y("Y")
}

data class ShapeInputState(
    val tool: CadTool = CadTool.SELECT,
    val anchor: Vec2? = null,
    val widthText: String = "",
    val heightText: String = "",
    val radiusText: String = "",
    val diameterText: String = "",
    val angleText: String = "0",
    val sidesText: String = "6",
    val majorRxText: String = "",
    val minorRyText: String = "",
    val innerRadiusText: String = "",
    val outerRadiusText: String = "",
    val innerDiaText: String = "",
    val outerDiaText: String = "",
    val lengthText: String = "",
    val xText: String = "0",
    val yText: String = "0",
    val lockedFields: Set<ShapeField> = emptySet(),
    val unit: CadUnit = CadUnit.MM,
    val validationError: String? = null
) {
    val isLocked: Boolean get() = lockedFields.isNotEmpty()
    val hasActiveAnchor: Boolean get() = anchor != null
}

data class ShapeHudReadout(
    val title: String,
    val primaryValue: String,
    val details: String
)

/**
 * Pure-Kotlin state manager and geometry calculator for live real-time dimensions
 * and exact editable numeric inputs across all Draw tools (except LINE, which uses
 * CommandInputController).
 */
object ShapeInputController {

    private const val MIN_SIDES = 3
    private const val MAX_SIDES = 24

    fun reset(
        tool: CadTool,
        anchor: Vec2? = null,
        polygonSides: Int = 6,
        unit: CadUnit = CadUnit.MM
    ): ShapeInputState = ShapeInputState(
        tool = tool,
        anchor = anchor,
        sidesText = polygonSides.coerceIn(MIN_SIDES, MAX_SIDES).toString(),
        xText = anchor?.let { fmt(it.x) } ?: "0",
        yText = anchor?.let { fmt(it.y) } ?: "0",
        unit = unit
    )

    /**
     * Updates dimension text fields smoothly from cursor movement while preserving
     * any fields the user explicitly typed and locked.
     */
    fun syncFromCursor(
        current: ShapeInputState,
        tool: CadTool,
        anchor: Vec2?,
        cursor: Vec2,
        polygonSides: Int,
        unit: CadUnit
    ): ShapeInputState {
        val base = if (current.tool != tool || current.unit != unit) {
            reset(tool, anchor, polygonSides, unit)
        } else {
            current.copy(anchor = anchor, unit = unit)
        }

        val locked = base.lockedFields
        val sidesStr = if (ShapeField.SIDES in locked) {
            base.sidesText
        } else {
            polygonSides.coerceIn(MIN_SIDES, MAX_SIDES).toString()
        }

        if (anchor == null) {
            return base.copy(
                xText = if (ShapeField.X in locked) base.xText else fmt(cursor.x),
                yText = if (ShapeField.Y in locked) base.yText else fmt(cursor.y),
                sidesText = sidesStr,
                validationError = null
            )
        }

        val dx = cursor.x - anchor.x
        val dy = cursor.y - anchor.y
        val (dist, cursorAngleDeg) = CommandInputController.polarFromPoints(anchor, cursor)

        return when (tool) {
            CadTool.RECTANGLE, CadTool.HATCH -> {
                val angleDeg = if (ShapeField.ANGLE in locked) {
                    base.angleText.toDoubleOrNull() ?: 0.0
                } else {
                    0.0
                }
                val (localDx, localDy) = rotateVector(dx, dy, -angleDeg)
                base.copy(
                    widthText = if (ShapeField.WIDTH in locked) base.widthText else fmt(abs(localDx)),
                    heightText = if (ShapeField.HEIGHT in locked) base.heightText else fmt(abs(localDy)),
                    angleText = if (ShapeField.ANGLE in locked) base.angleText else fmt(angleDeg),
                    xText = if (ShapeField.X in locked) base.xText else fmt(cursor.x),
                    yText = if (ShapeField.Y in locked) base.yText else fmt(cursor.y),
                    validationError = null
                )
            }
            CadTool.CIRCLE -> {
                val r = if (ShapeField.RADIUS in locked) {
                    base.radiusText.toDoubleOrNull() ?: dist
                } else if (ShapeField.DIAMETER in locked) {
                    (base.diameterText.toDoubleOrNull() ?: (dist * 2.0)) * 0.5
                } else {
                    dist
                }
                base.copy(
                    radiusText = if (ShapeField.RADIUS in locked) base.radiusText else fmt(r),
                    diameterText = if (ShapeField.DIAMETER in locked) base.diameterText else fmt(r * 2.0),
                    angleText = if (ShapeField.ANGLE in locked) base.angleText else fmt(cursorAngleDeg),
                    xText = if (ShapeField.X in locked) base.xText else fmt(cursor.x),
                    yText = if (ShapeField.Y in locked) base.yText else fmt(cursor.y),
                    validationError = null
                )
            }
            CadTool.POLYGON -> {
                base.copy(
                    radiusText = if (ShapeField.RADIUS in locked) base.radiusText else fmt(dist),
                    angleText = if (ShapeField.ANGLE in locked) base.angleText else fmt(cursorAngleDeg),
                    sidesText = sidesStr,
                    xText = if (ShapeField.X in locked) base.xText else fmt(cursor.x),
                    yText = if (ShapeField.Y in locked) base.yText else fmt(cursor.y),
                    validationError = null
                )
            }
            CadTool.ELLIPSE -> {
                val angleDeg = if (ShapeField.ANGLE in locked) {
                    base.angleText.toDoubleOrNull() ?: 0.0
                } else {
                    0.0
                }
                val (localDx, localDy) = rotateVector(dx, dy, -angleDeg)
                base.copy(
                    majorRxText = if (ShapeField.MAJOR_RX in locked) base.majorRxText else fmt(abs(localDx)),
                    minorRyText = if (ShapeField.MINOR_RY in locked) base.minorRyText else fmt(abs(localDy)),
                    angleText = if (ShapeField.ANGLE in locked) base.angleText else fmt(angleDeg),
                    xText = if (ShapeField.X in locked) base.xText else fmt(cursor.x),
                    yText = if (ShapeField.Y in locked) base.yText else fmt(cursor.y),
                    validationError = null
                )
            }
            CadTool.DONUT -> {
                val outer = when {
                    ShapeField.OUTER_RADIUS in locked -> base.outerRadiusText.toDoubleOrNull() ?: dist.coerceAtLeast(4.0)
                    ShapeField.OUTER_DIA in locked -> (base.outerDiaText.toDoubleOrNull() ?: (dist * 2.0)) * 0.5
                    else -> dist.coerceAtLeast(0.0)
                }
                val inner = when {
                    ShapeField.INNER_RADIUS in locked -> base.innerRadiusText.toDoubleOrNull() ?: (outer * 0.55)
                    ShapeField.INNER_DIA in locked -> (base.innerDiaText.toDoubleOrNull() ?: (outer * 1.1)) * 0.5
                    else -> outer * 0.55
                }
                base.copy(
                    outerRadiusText = if (ShapeField.OUTER_RADIUS in locked) base.outerRadiusText else fmt(outer),
                    outerDiaText = if (ShapeField.OUTER_DIA in locked) base.outerDiaText else fmt(outer * 2.0),
                    innerRadiusText = if (ShapeField.INNER_RADIUS in locked) base.innerRadiusText else fmt(inner),
                    innerDiaText = if (ShapeField.INNER_DIA in locked) base.innerDiaText else fmt(inner * 2.0),
                    xText = if (ShapeField.X in locked) base.xText else fmt(cursor.x),
                    yText = if (ShapeField.Y in locked) base.yText else fmt(cursor.y),
                    validationError = null
                )
            }
            else -> {
                // PLINE, ARC, SPLINE, BOUNDARY, RAY, XLINE, POINT
                val effLen = if (ShapeField.LENGTH in locked) {
                    base.lengthText.toDoubleOrNull() ?: dist
                } else dist
                val effAng = if (ShapeField.ANGLE in locked) {
                    base.angleText.toDoubleOrNull() ?: cursorAngleDeg
                } else cursorAngleDeg
                val resolved = if (ShapeField.LENGTH in locked || ShapeField.ANGLE in locked) {
                    CommandInputController.endpointFromPolar(anchor, effLen.coerceAtLeast(0.0), effAng)
                } else cursor

                base.copy(
                    lengthText = if (ShapeField.LENGTH in locked) base.lengthText else fmt(dist),
                    angleText = if (ShapeField.ANGLE in locked) base.angleText else fmt(cursorAngleDeg),
                    xText = if (ShapeField.X in locked) base.xText else fmt(resolved.x),
                    yText = if (ShapeField.Y in locked) base.yText else fmt(resolved.y),
                    validationError = null
                )
            }
        }
    }

    /**
     * Handles manual editing of a dimension input chip. Locks the field so live
     * pointer moves keep the typed value, and synchronizes coupled fields (R <-> Ø).
     */
    fun updateField(current: ShapeInputState, field: ShapeField, raw: String): ShapeInputState {
        val allowNegative = field == ShapeField.ANGLE || field == ShapeField.X || field == ShapeField.Y
        val sanitized = CommandInputController.sanitizeNumericString(raw, allowNegative = allowNegative)
            ?: return current.copy(validationError = "Invalid numeric value")

        if (field == ShapeField.SIDES && sanitized.contains('.')) {
            return current.copy(validationError = "Sides must be a whole number ($MIN_SIDES–$MAX_SIDES)")
        }

        val parsed = sanitized.toDoubleOrNull()
        val nextLocked = current.lockedFields + field
        var next = current.copy(lockedFields = nextLocked, validationError = null)

        when (field) {
            ShapeField.WIDTH -> next = next.copy(widthText = sanitized)
            ShapeField.HEIGHT -> next = next.copy(heightText = sanitized)
            ShapeField.ANGLE -> next = next.copy(angleText = sanitized)
            ShapeField.MAJOR_RX -> next = next.copy(majorRxText = sanitized)
            ShapeField.MINOR_RY -> next = next.copy(minorRyText = sanitized)
            ShapeField.LENGTH -> next = next.copy(lengthText = sanitized)
            ShapeField.X -> next = next.copy(xText = sanitized, lockedFields = (nextLocked - ShapeField.LENGTH - ShapeField.ANGLE))
            ShapeField.Y -> next = next.copy(yText = sanitized, lockedFields = (nextLocked - ShapeField.LENGTH - ShapeField.ANGLE))
            ShapeField.SIDES -> {
                val n = sanitized.toIntOrNull()
                val err = if (sanitized.isNotEmpty() && (n == null || n < MIN_SIDES || n > MAX_SIDES)) {
                    "Sides must be $MIN_SIDES–$MAX_SIDES"
                } else null
                next = next.copy(sidesText = sanitized, validationError = err)
            }
            ShapeField.RADIUS -> {
                val dStr = if (parsed != null && parsed >= 0.0) fmt(parsed * 2.0) else ""
                next = next.copy(
                    radiusText = sanitized,
                    diameterText = dStr,
                    lockedFields = (nextLocked - ShapeField.DIAMETER)
                )
            }
            ShapeField.DIAMETER -> {
                val rStr = if (parsed != null && parsed >= 0.0) fmt(parsed * 0.5) else ""
                next = next.copy(
                    diameterText = sanitized,
                    radiusText = rStr,
                    lockedFields = (nextLocked - ShapeField.RADIUS)
                )
            }
            ShapeField.INNER_RADIUS -> {
                val idStr = if (parsed != null && parsed >= 0.0) fmt(parsed * 2.0) else ""
                next = next.copy(
                    innerRadiusText = sanitized,
                    innerDiaText = idStr,
                    lockedFields = (nextLocked - ShapeField.INNER_DIA)
                )
            }
            ShapeField.INNER_DIA -> {
                val irStr = if (parsed != null && parsed >= 0.0) fmt(parsed * 0.5) else ""
                next = next.copy(
                    innerDiaText = sanitized,
                    innerRadiusText = irStr,
                    lockedFields = (nextLocked - ShapeField.INNER_RADIUS)
                )
            }
            ShapeField.OUTER_RADIUS -> {
                val odStr = if (parsed != null && parsed >= 0.0) fmt(parsed * 2.0) else ""
                next = next.copy(
                    outerRadiusText = sanitized,
                    outerDiaText = odStr,
                    lockedFields = (nextLocked - ShapeField.OUTER_DIA)
                )
            }
            ShapeField.OUTER_DIA -> {
                val orStr = if (parsed != null && parsed >= 0.0) fmt(parsed * 0.5) else ""
                next = next.copy(
                    outerDiaText = sanitized,
                    outerRadiusText = orStr,
                    lockedFields = (nextLocked - ShapeField.OUTER_RADIUS)
                )
            }
        }

        // Keep X/Y in sync when editing Length/Angle on segment tools
        val anchor = next.anchor
        if (anchor != null && (field == ShapeField.LENGTH || field == ShapeField.ANGLE) &&
            next.tool in setOf(CadTool.PLINE, CadTool.ARC, CadTool.SPLINE, CadTool.BOUNDARY, CadTool.RAY, CadTool.XLINE)
        ) {
            val l = next.lengthText.toDoubleOrNull()
            val a = next.angleText.toDoubleOrNull()
            if (l != null && l >= 0.0 && a != null) {
                val ep = CommandInputController.endpointFromPolar(anchor, l, a)
                next = next.copy(xText = fmt(ep.x), yText = fmt(ep.y))
            }
        }

        // Validate Donut inner < outer
        if (next.tool == CadTool.DONUT) {
            val ir = next.innerRadiusText.toDoubleOrNull()
            val or = next.outerRadiusText.toDoubleOrNull()
            if (ir != null && or != null && or > 0.0 && ir >= or) {
                next = next.copy(validationError = "Inner must be smaller than outer")
            }
        }

        return next
    }

    fun unlockAll(current: ShapeInputState): ShapeInputState =
        current.copy(lockedFields = emptySet(), validationError = null)

    // ------------------------------------------------------------------
    // Shared Preview + Commit Geometry Resolvers (single source of truth)
    // ------------------------------------------------------------------

    /**
     * Resolves a rectangle's (width, height, angleDeg, signX, signY) from locked fields or cursor.
     */
    fun resolveRectangleParams(
        state: ShapeInputState,
        anchor: Vec2,
        cursor: Vec2
    ): RectangleSpec {
        val angleDeg = if (ShapeField.ANGLE in state.lockedFields) {
            state.angleText.toDoubleOrNull() ?: 0.0
        } else 0.0

        val dx = cursor.x - anchor.x
        val dy = cursor.y - anchor.y
        val (localDx, localDy) = rotateVector(dx, dy, -angleDeg)

        val rawW = if (ShapeField.WIDTH in state.lockedFields) {
            state.widthText.toDoubleOrNull() ?: abs(localDx)
        } else abs(localDx)
        val rawH = if (ShapeField.HEIGHT in state.lockedFields) {
            state.heightText.toDoubleOrNull() ?: abs(localDy)
        } else abs(localDy)

        val signX = if (localDx < -1e-4) -1.0 else 1.0
        val signY = if (localDy < -1e-4) -1.0 else 1.0
        val w = rawW.coerceAtLeast(0.0)
        val h = rawH.coerceAtLeast(0.0)
        return RectangleSpec(
            width = w,
            height = h,
            angleDeg = angleDeg,
            vertices = buildRectangleVertices(anchor, w * signX, h * signY, angleDeg)
        )
    }

    fun buildRectangleVertices(
        anchor: Vec2,
        signedWidth: Double,
        signedHeight: Double,
        angleDeg: Double
    ): List<Vec2> {
        val local = listOf(
            Vec2(0.0, 0.0),
            Vec2(signedWidth, 0.0),
            Vec2(signedWidth, signedHeight),
            Vec2(0.0, signedHeight)
        )
        return local.map { p ->
            val (rx, ry) = rotateVector(p.x, p.y, angleDeg)
            Vec2(anchor.x + rx, anchor.y + ry)
        }
    }

    fun resolveCircle(state: ShapeInputState, anchor: Vec2, cursor: Vec2): Pair<Double, Double> {
        val (dist, cursorAng) = CommandInputController.polarFromPoints(anchor, cursor)
        val r = when {
            ShapeField.RADIUS in state.lockedFields -> state.radiusText.toDoubleOrNull() ?: dist
            ShapeField.DIAMETER in state.lockedFields -> (state.diameterText.toDoubleOrNull() ?: (dist * 2.0)) * 0.5
            else -> dist
        }.coerceAtLeast(0.0)
        val ang = if (ShapeField.ANGLE in state.lockedFields) {
            state.angleText.toDoubleOrNull() ?: cursorAng
        } else cursorAng
        return r to ang
    }

    fun resolvePolygon(
        state: ShapeInputState,
        anchor: Vec2,
        cursor: Vec2,
        fallbackSides: Int
    ): PolygonSpec {
        val (dist, cursorAng) = CommandInputController.polarFromPoints(anchor, cursor)
        val r = if (ShapeField.RADIUS in state.lockedFields) {
            state.radiusText.toDoubleOrNull() ?: dist
        } else dist
        val ang = if (ShapeField.ANGLE in state.lockedFields) {
            state.angleText.toDoubleOrNull() ?: cursorAng
        } else cursorAng
        val sides = if (ShapeField.SIDES in state.lockedFields) {
            (state.sidesText.toIntOrNull() ?: fallbackSides).coerceIn(MIN_SIDES, MAX_SIDES)
        } else {
            fallbackSides.coerceIn(MIN_SIDES, MAX_SIDES)
        }
        return PolygonSpec(
            radius = r.coerceAtLeast(0.0),
            angleDeg = ang,
            sides = sides,
            vertices = buildPolygonVertices(anchor, r.coerceAtLeast(0.0), sides, ang)
        )
    }

    fun buildPolygonVertices(center: Vec2, radius: Double, sides: Int, angleDeg: Double): List<Vec2> {
        val n = sides.coerceIn(MIN_SIDES, MAX_SIDES)
        val startRad = Math.toRadians(angleDeg)
        return (0 until n).map { i ->
            val a = startRad + 2.0 * Math.PI * i / n
            Vec2(center.x + radius * cos(a), center.y + radius * sin(a))
        }
    }

    fun resolveEllipse(state: ShapeInputState, anchor: Vec2, cursor: Vec2): EllipseSpec {
        val angleDeg = if (ShapeField.ANGLE in state.lockedFields) {
            state.angleText.toDoubleOrNull() ?: 0.0
        } else 0.0
        val (localDx, localDy) = rotateVector(cursor.x - anchor.x, cursor.y - anchor.y, -angleDeg)
        val rx = if (ShapeField.MAJOR_RX in state.lockedFields) {
            state.majorRxText.toDoubleOrNull() ?: abs(localDx)
        } else abs(localDx)
        val ry = if (ShapeField.MINOR_RY in state.lockedFields) {
            state.minorRyText.toDoubleOrNull() ?: abs(localDy)
        } else abs(localDy)
        return EllipseSpec(
            radiusX = rx.coerceAtLeast(0.0),
            radiusY = ry.coerceAtLeast(0.0),
            rotationDeg = angleDeg
        )
    }

    fun resolveDonut(state: ShapeInputState, anchor: Vec2, cursor: Vec2): DonutSpec {
        val dist = anchor.distanceTo(cursor)
        val outer = when {
            ShapeField.OUTER_RADIUS in state.lockedFields -> state.outerRadiusText.toDoubleOrNull() ?: dist
            ShapeField.OUTER_DIA in state.lockedFields -> (state.outerDiaText.toDoubleOrNull() ?: (dist * 2.0)) * 0.5
            else -> dist
        }.coerceAtLeast(0.0)
        val rawInner = when {
            ShapeField.INNER_RADIUS in state.lockedFields -> state.innerRadiusText.toDoubleOrNull() ?: (outer * 0.55)
            ShapeField.INNER_DIA in state.lockedFields -> (state.innerDiaText.toDoubleOrNull() ?: (outer * 1.1)) * 0.5
            else -> outer * 0.55
        }.coerceAtLeast(0.0)
        val isValid = outer > 0.0 && rawInner >= 0.0 && rawInner < outer
        return DonutSpec(
            innerRadius = rawInner,
            outerRadius = outer,
            isValid = isValid
        )
    }

    fun resolveTargetPoint(state: ShapeInputState, anchor: Vec2?, cursor: Vec2): Vec2 {
        val locked = state.lockedFields
        if (anchor == null) {
            val x = if (ShapeField.X in locked) state.xText.toDoubleOrNull() else null
            val y = if (ShapeField.Y in locked) state.yText.toDoubleOrNull() else null
            return Vec2(x ?: cursor.x, y ?: cursor.y)
        }
        if (ShapeField.LENGTH in locked || ShapeField.ANGLE in locked) {
            val (dist, cursorAng) = CommandInputController.polarFromPoints(anchor, cursor)
            val l = if (ShapeField.LENGTH in locked) state.lengthText.toDoubleOrNull() ?: dist else dist
            val a = if (ShapeField.ANGLE in locked) state.angleText.toDoubleOrNull() ?: cursorAng else cursorAng
            return CommandInputController.endpointFromPolar(anchor, l.coerceAtLeast(0.0), a)
        }
        if (ShapeField.X in locked || ShapeField.Y in locked) {
            val x = if (ShapeField.X in locked) state.xText.toDoubleOrNull() ?: cursor.x else cursor.x
            val y = if (ShapeField.Y in locked) state.yText.toDoubleOrNull() ?: cursor.y else cursor.y
            return Vec2(x, y)
        }
        return cursor
    }

    /**
     * Produces a live, human-readable readout for the top-right HUD badge while drawing.
     * Never returns stale values because it derives strictly from active tool state.
     */
    fun buildLiveReadout(
        tool: CadTool,
        anchor: Vec2?,
        cursor: Vec2,
        shapeState: ShapeInputState,
        lineInputState: LineInputState,
        polygonSides: Int,
        unit: CadUnit
    ): ShapeHudReadout? {
        if (tool == CadTool.LINE) {
            val start = anchor ?: return null
            val end = lineInputState.previewEndPoint ?: cursor
            val (len, ang) = CommandInputController.polarFromPoints(start, end)
            val dx = end.x - start.x
            val dy = end.y - start.y
            return ShapeHudReadout(
                title = "LINE",
                primaryValue = "${fmt(len)} ${unit.symbol}  ∠${fmt(ang)}°",
                details = "ΔX: ${fmt(dx)}  ΔY: ${fmt(dy)}"
            )
        }
        if (tool == CadTool.POINT) {
            val pt = resolveTargetPoint(shapeState, null, cursor)
            return ShapeHudReadout(
                title = "POINT",
                primaryValue = "X ${fmt(pt.x)}  Y ${fmt(pt.y)}",
                details = unit.symbol
            )
        }
        val start = anchor ?: return null
        return when (tool) {
            CadTool.RECTANGLE, CadTool.HATCH -> {
                val r = resolveRectangleParams(shapeState, start, cursor)
                ShapeHudReadout(
                    title = tool.command,
                    primaryValue = "${fmt(r.width)} × ${fmt(r.height)} ${unit.symbol}",
                    details = "ΔX: ${fmt(r.width)}  ΔY: ${fmt(r.height)}  ∠${fmt(r.angleDeg)}°"
                )
            }
            CadTool.CIRCLE -> {
                val (rad, ang) = resolveCircle(shapeState, start, cursor)
                ShapeHudReadout(
                    title = "CIRCLE",
                    primaryValue = "R ${fmt(rad)} ${unit.symbol}",
                    details = "Ø ${fmt(rad * 2.0)}  ∠${fmt(ang)}°"
                )
            }
            CadTool.POLYGON -> {
                val p = resolvePolygon(shapeState, start, cursor, polygonSides)
                ShapeHudReadout(
                    title = "POLYGON (${p.sides})",
                    primaryValue = "R ${fmt(p.radius)} ${unit.symbol}",
                    details = "${p.sides} sides  ∠${fmt(p.angleDeg)}°"
                )
            }
            CadTool.ELLIPSE -> {
                val e = resolveEllipse(shapeState, start, cursor)
                ShapeHudReadout(
                    title = "ELLIPSE",
                    primaryValue = "Rx ${fmt(e.radiusX)}  Ry ${fmt(e.radiusY)}",
                    details = "∠${fmt(e.rotationDeg)}°  (${unit.symbol})"
                )
            }
            CadTool.DONUT -> {
                val d = resolveDonut(shapeState, start, cursor)
                ShapeHudReadout(
                    title = "DONUT",
                    primaryValue = "OR ${fmt(d.outerRadius)}  IR ${fmt(d.innerRadius)}",
                    details = "OD ${fmt(d.outerRadius * 2.0)}  ID ${fmt(d.innerRadius * 2.0)}"
                )
            }
            else -> {
                val target = resolveTargetPoint(shapeState, start, cursor)
                val (len, ang) = CommandInputController.polarFromPoints(start, target)
                val dx = target.x - start.x
                val dy = target.y - start.y
                ShapeHudReadout(
                    title = tool.command,
                    primaryValue = "${fmt(len)} ${unit.symbol}  ∠${fmt(ang)}°",
                    details = "ΔX: ${fmt(dx)}  ΔY: ${fmt(dy)}"
                )
            }
        }
    }

    fun rotateVector(x: Double, y: Double, angleDeg: Double): Pair<Double, Double> {
        if (kotlin.math.abs(angleDeg) < 1e-9) return x to y
        val rad = Math.toRadians(angleDeg)
        val c = cos(rad)
        val s = sin(rad)
        return (x * c - y * s) to (x * s + y * c)
    }

    private fun fmt(v: Double): String = CommandInputController.formatNumber(v)
}

data class RectangleSpec(
    val width: Double,
    val height: Double,
    val angleDeg: Double,
    val vertices: List<Vec2>
)

data class PolygonSpec(
    val radius: Double,
    val angleDeg: Double,
    val sides: Int,
    val vertices: List<Vec2>
)

data class EllipseSpec(
    val radiusX: Double,
    val radiusY: Double,
    val rotationDeg: Double
)

data class DonutSpec(
    val innerRadius: Double,
    val outerRadius: Double,
    val isValid: Boolean
)
