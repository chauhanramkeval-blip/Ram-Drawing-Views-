package com.example

import com.example.cad.command.*
import com.example.cad.model.LineEntity
import com.example.cad.model.Vec2
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class CommandSystemUnitTest {

    @Test
    fun polarEndpointCalculation_matchesAutoCadFormula() {
        val start = Vec2(0.0, 0.0)
        val end45 = CommandInputController.endpointFromPolar(start, 1000.0, 45.0)
        assertEquals(707.1068, end45.x, 0.001)
        assertEquals(707.1068, end45.y, 0.001)

        val endNeg30 = CommandInputController.endpointFromPolar(Vec2(100.0, 50.0), 200.0, -30.0)
        assertEquals(100.0 + 173.205, endNeg30.x, 0.01)
        assertEquals(50.0 - 100.0, endNeg30.y, 0.01)

        val end90 = CommandInputController.endpointFromPolar(Vec2(10.0, 20.0), 50.0, 90.0)
        assertEquals(10.0, end90.x, 1e-6)
        assertEquals(70.0, end90.y, 1e-6)
    }

    @Test
    fun commandInputController_independentFieldEditingAndValidation() {
        val ctrl = CommandInputController()
        ctrl.reset(startPoint = Vec2(0.0, 0.0))

        // Type Length = 1000 via numeric keypad
        ctrl.selectField(NumericInputField.LENGTH)
        listOf('1', '0', '0', '0').forEach { ctrl.appendDigit(it) }
        assertEquals("1000", ctrl.state.lengthText)

        // Type Angle = 45°
        ctrl.selectField(NumericInputField.ANGLE)
        ctrl.clearFocusedField()
        listOf('4', '5').forEach { ctrl.appendDigit(it) }
        assertEquals("45", ctrl.state.angleText)

        val preview = ctrl.state.previewEndPoint!!
        assertEquals(707.1068, preview.x, 0.01)
        assertEquals(707.1068, preview.y, 0.01)
        assertNull(ctrl.validateForConfirm(preview))

        // Reverse direction (+180° -> -135°)
        ctrl.reverseDirection()
        assertEquals("-135", ctrl.state.angleText)
        val revPreview = ctrl.state.previewEndPoint!!
        assertTrue(revPreview.x < 0.0 && revPreview.y < 0.0)

        // Edit X/Y directly and verify Length/Angle update
        ctrl.selectField(NumericInputField.X)
        ctrl.setFieldText(NumericInputField.X, "300")
        ctrl.selectField(NumericInputField.Y)
        ctrl.setFieldText(NumericInputField.Y, "400")
        assertEquals("500", ctrl.state.lengthText)

        // Reject negative length
        ctrl.selectField(NumericInputField.LENGTH)
        ctrl.appendMinusOrToggleSign()
        assertNotNull(ctrl.state.validationError)

        // Reject multiple decimals & letters
        assertNull(CommandInputController.sanitizeNumericString("12.3.4", allowNegative = true))
        assertNull(CommandInputController.sanitizeNumericString("12abc", allowNegative = true))
        assertNull(CommandInputController.sanitizeNumericString("12-3", allowNegative = true))
        assertEquals("-45.5", CommandInputController.sanitizeNumericString("-45.5", allowNegative = true))
    }

    @Test
    fun lineCommand_continuousWorkflowUndoFinishAndCancel() {
        val committed = mutableListOf<LineEntity>()
        var lastState: CommandState = CommandState.Idle
        var completedSummary: String? = null

        val line = LineCommand(
            layerNameProvider = { "WALLS" },
            onCommitLine = { committed.add(it) },
            onUndoLastSegment = { if (committed.isNotEmpty()) committed.removeAt(committed.lastIndex) },
            onStateChanged = { lastState = it },
            onComplete = { completedSummary = it }
        )

        line.execute()
        assertTrue(lastState is CommandState.WaitingFirstPoint)
        assertEquals("Specify first point", lastState.instructionText)

        assertTrue(line.submitPoint(Vec2(0.0, 0.0)))
        assertTrue(lastState is CommandState.WaitingNextPoint)
        assertEquals("Specify next point", lastState.instructionText)
        assertEquals(0, line.segmentCount)

        // Segment 1: Length 1000 @ 45°
        assertTrue(line.submitPolar(1000.0, 45.0))
        assertEquals(1, committed.size)
        assertEquals("WALLS", committed[0].layerName)
        assertEquals(707.1068, committed[0].end.x, 0.01)
        assertEquals(707.1068, committed[0].end.y, 0.01)

        // Segment 2: continuous chain from previous endpoint
        assertTrue(line.submitPolar(500.0, -90.0))
        assertEquals(2, committed.size)
        assertEquals(committed[0].end.x, committed[1].start.x, 1e-6)
        assertEquals(committed[0].end.y, committed[1].start.y, 1e-6)
        assertTrue(abs(committed[1].end.y - (707.1068 - 500.0)) < 0.01)

        // Undo last segment
        assertTrue(line.undoLastSegment())
        assertEquals(1, committed.size)
        assertEquals(1, line.segmentCount)

        // Finish
        line.finish()
        assertNotNull(completedSummary)
        assertTrue(completedSummary!!.contains("1 segment"))
        assertTrue(lastState is CommandState.Completed)

        // Cancel flow
        line.execute()
        line.submitPoint(Vec2(10.0, 10.0))
        line.cancel()
        assertTrue(lastState is CommandState.Cancelled)
        assertNull(line.currentAnchor)
    }

    @Test
    fun commandRegistry_containsAllRequiredCommandsAndAliases() {
        val requiredNames = listOf(
            // Draw
            "LINE", "PLINE", "CIRCLE", "ARC", "RECTANGLE", "POLYGON", "ELLIPSE", "SPLINE", "POINT", "RAY", "XLINE", "HATCH",
            // Modify
            "MOVE", "COPY", "ROTATE", "MIRROR", "SCALE", "STRETCH", "TRIM", "EXTEND", "OFFSET", "FILLET", "CHAMFER", "BREAK", "JOIN", "EXPLODE", "ARRAY", "ALIGN", "ERASE",
            // Annotation
            "TEXT", "MTEXT", "DIMLINEAR", "DIMALIGNED", "DIMANGULAR", "DIMRADIUS", "DIMDIAMETER", "LEADER", "MLEADER",
            // Measurement
            "DISTANCE", "AREA", "ANGLE", "RADIUS", "DIAMETER", "COORDINATE",
            // View
            "ZOOM", "PAN", "ZOOM EXTENTS", "ZOOM WINDOW", "REGEN",
            // Layers
            "LAYER", "LAYER ON", "LAYER OFF", "LAYER LOCK", "LAYER UNLOCK"
        )

        for (name in requiredNames) {
            assertNotNull("Missing required command: $name", CommandRegistry.findByNameOrAlias(name))
        }

        // Alias checks from specification
        assertEquals("LINE", CommandRegistry.findByNameOrAlias("L")?.name)
        assertEquals("PLINE", CommandRegistry.findByNameOrAlias("PL")?.name)
        assertEquals("CIRCLE", CommandRegistry.findByNameOrAlias("C")?.name)
        assertEquals("RECTANGLE", CommandRegistry.findByNameOrAlias("REC")?.name)
        assertEquals("MOVE", CommandRegistry.findByNameOrAlias("M")?.name)
        assertEquals("COPY", CommandRegistry.findByNameOrAlias("CO")?.name)
        assertEquals("ROTATE", CommandRegistry.findByNameOrAlias("RO")?.name)
        assertEquals("OFFSET", CommandRegistry.findByNameOrAlias("O")?.name)
        assertEquals("TRIM", CommandRegistry.findByNameOrAlias("TR")?.name)
        assertEquals("EXTEND", CommandRegistry.findByNameOrAlias("EX")?.name)
        assertEquals("ERASE", CommandRegistry.findByNameOrAlias("E")?.name)
        assertEquals("DIMLINEAR", CommandRegistry.findByNameOrAlias("D")?.name)

        // Search ranking check
        val results = CommandRegistry.search("REC")
        assertEquals("RECTANGLE", results.first().name)
    }

    @Test
    fun commandManager_historyFavoritesRecentsAndRepeat() {
        val manager = CommandManager()
        val lineDesc = CommandRegistry.findById("LINE")!!
        val circleDesc = CommandRegistry.findById("CIRCLE")!!

        manager.startDescriptor(lineDesc)
        manager.startDescriptor(circleDesc)

        assertEquals("CIRCLE", manager.lastExecutedCommandId)
        assertEquals("CIRCLE", manager.repeatLastDescriptor()?.id)
        assertEquals(listOf("CIRCLE", "LINE"), manager.getRecentCommands().map { it.id })

        assertTrue(manager.toggleFavorite("LINE"))
        assertEquals(listOf("LINE"), manager.getFavoriteCommands().map { it.id })
        assertFalse(manager.toggleFavorite("LINE"))
        assertTrue(manager.getFavoriteCommands().isEmpty())
    }
}
