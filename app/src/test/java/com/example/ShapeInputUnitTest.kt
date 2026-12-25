package com.example

import com.example.cad.command.LineInputState
import com.example.cad.command.ShapeField
import com.example.cad.command.ShapeInputController
import com.example.cad.model.CadTool
import com.example.cad.model.CadUnit
import com.example.cad.model.Vec2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ShapeInputUnitTest {

    @Test
    fun rectangle_liveSyncAndRotatedVertices() {
        val anchor = Vec2(10.0, 20.0)
        var state = ShapeInputController.reset(CadTool.RECTANGLE, anchor, unit = CadUnit.MM)
        state = ShapeInputController.syncFromCursor(state, CadTool.RECTANGLE, anchor, Vec2(110.0, 70.0), 6, CadUnit.MM)
        assertEquals("100", state.widthText)
        assertEquals("50", state.heightText)
        assertEquals("0", state.angleText)

        // Lock width to 80 and angle to 90°
        state = ShapeInputController.updateField(state, ShapeField.WIDTH, "80")
        state = ShapeInputController.updateField(state, ShapeField.ANGLE, "90")
        // Moving cursor must not overwrite locked width or angle
        state = ShapeInputController.syncFromCursor(state, CadTool.RECTANGLE, anchor, Vec2(200.0, 200.0), 6, CadUnit.MM)
        assertEquals("80", state.widthText)
        assertEquals("90", state.angleText)

        val verts = ShapeInputController.buildRectangleVertices(Vec2(0.0, 0.0), 100.0, 50.0, 90.0)
        assertEquals(4, verts.size)
        // Corner (100, 0) rotated 90° CCW -> (0, 100)
        assertEquals(0.0, verts[1].x, 1e-4)
        assertEquals(100.0, verts[1].y, 1e-4)
    }

    @Test
    fun circle_radiusAndDiameterStaySynchronized() {
        val anchor = Vec2(0.0, 0.0)
        var state = ShapeInputController.reset(CadTool.CIRCLE, anchor, unit = CadUnit.MM)
        state = ShapeInputController.updateField(state, ShapeField.RADIUS, "25")
        assertEquals("25", state.radiusText)
        assertEquals("50", state.diameterText)

        // Editing diameter updates radius automatically
        state = ShapeInputController.updateField(state, ShapeField.DIAMETER, "120")
        assertEquals("60", state.radiusText)
        assertEquals("120", state.diameterText)

        // Cursor move must preserve locked diameter/radius
        state = ShapeInputController.syncFromCursor(state, CadTool.CIRCLE, anchor, Vec2(500.0, 0.0), 6, CadUnit.MM)
        val (r, _) = ShapeInputController.resolveCircle(state, anchor, Vec2(500.0, 0.0))
        assertEquals(60.0, r, 1e-4)
    }

    @Test
    fun polygon_sidesValidationAndClamping() {
        val anchor = Vec2(0.0, 0.0)
        var state = ShapeInputController.reset(CadTool.POLYGON, anchor, polygonSides = 6, unit = CadUnit.MM)
        state = ShapeInputController.updateField(state, ShapeField.SIDES, "2")
        assertNotNull(state.validationError)

        state = ShapeInputController.updateField(state, ShapeField.SIDES, "8")
        assertNull(state.validationError)
        state = ShapeInputController.updateField(state, ShapeField.RADIUS, "40")
        state = ShapeInputController.updateField(state, ShapeField.ANGLE, "45")
        val spec = ShapeInputController.resolvePolygon(state, anchor, Vec2(200.0, 200.0), 6)
        assertEquals(8, spec.sides)
        assertEquals(40.0, spec.radius, 1e-4)
        assertEquals(45.0, spec.angleDeg, 1e-4)
        assertEquals(8, spec.vertices.size)
    }

    @Test
    fun ellipse_axesAndRotationLock() {
        val anchor = Vec2(0.0, 0.0)
        var state = ShapeInputController.reset(CadTool.ELLIPSE, anchor, unit = CadUnit.MM)
        state = ShapeInputController.updateField(state, ShapeField.MAJOR_RX, "60")
        state = ShapeInputController.updateField(state, ShapeField.MINOR_RY, "30")
        state = ShapeInputController.updateField(state, ShapeField.ANGLE, "30")
        val spec = ShapeInputController.resolveEllipse(state, anchor, Vec2(10.0, 10.0))
        assertEquals(60.0, spec.radiusX, 1e-4)
        assertEquals(30.0, spec.radiusY, 1e-4)
        assertEquals(30.0, spec.rotationDeg, 1e-4)
    }

    @Test
    fun donut_validatesInnerLessThanOuter() {
        val anchor = Vec2(0.0, 0.0)
        var state = ShapeInputController.reset(CadTool.DONUT, anchor, unit = CadUnit.MM)
        state = ShapeInputController.updateField(state, ShapeField.OUTER_RADIUS, "40")
        state = ShapeInputController.updateField(state, ShapeField.INNER_RADIUS, "45")
        assertNotNull(state.validationError)
        assertFalse(ShapeInputController.resolveDonut(state, anchor, Vec2(100.0, 0.0)).isValid)

        state = ShapeInputController.updateField(state, ShapeField.INNER_DIA, "40") // inner R = 20
        assertNull(state.validationError)
        val spec = ShapeInputController.resolveDonut(state, anchor, Vec2(100.0, 0.0))
        assertTrue(spec.isValid)
        assertEquals(20.0, spec.innerRadius, 1e-4)
        assertEquals(40.0, spec.outerRadius, 1e-4)
    }

    @Test
    fun segmentTools_polarLockComputesExactTarget() {
        val anchor = Vec2(10.0, 10.0)
        var state = ShapeInputController.reset(CadTool.PLINE, anchor, unit = CadUnit.MM)
        state = ShapeInputController.updateField(state, ShapeField.LENGTH, "100")
        state = ShapeInputController.updateField(state, ShapeField.ANGLE, "60")
        val target = ShapeInputController.resolveTargetPoint(state, anchor, Vec2(300.0, 300.0))
        assertTrue(abs(target.x - 60.0) < 1e-3)
        assertTrue(abs(target.y - (10.0 + 100.0 * kotlin.math.sin(Math.toRadians(60.0)))) < 1e-3)
    }

    @Test
    fun liveReadout_hiddenWhenNoAnchorForShapeTools() {
        val state = ShapeInputController.reset(CadTool.RECTANGLE, null, unit = CadUnit.MM)
        val readout = ShapeInputController.buildLiveReadout(
            tool = CadTool.RECTANGLE,
            anchor = null,
            cursor = Vec2(10.0, 20.0),
            shapeState = state,
            lineInputState = LineInputState(),
            polygonSides = 6,
            unit = CadUnit.MM
        )
        assertNull(readout)
    }
}
