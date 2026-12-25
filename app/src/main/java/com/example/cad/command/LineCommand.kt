package com.example.cad.command

import com.example.cad.model.LineEntity
import com.example.cad.model.Vec2

/**
 * Professional AutoCAD-style LINE command supporting continuous chaining,
 * exact polar/cartesian input, segment undo, finish, and cancel.
 */
class LineCommand(
    private val layerNameProvider: () -> String,
    private val onCommitLine: (LineEntity) -> Unit,
    private val onUndoLastSegment: () -> Unit,
    private val onStateChanged: (CommandState) -> Unit,
    override var onComplete: ((String) -> Unit)? = null
) : CadCommand {

    override val name: String = "LINE"
    override val aliases: List<String> = listOf("L")
    override val description: String = "Draw straight line segments by tapping or entering Length & Angle"
    override val category: CadCommandCategory = CadCommandCategory.DRAW

    var state: CommandState = CommandState.Idle
        private set

    private val vertexHistory = mutableListOf<Vec2>()
    val segmentCount: Int get() = (vertexHistory.size - 1).coerceAtLeast(0)
    val currentAnchor: Vec2? get() = vertexHistory.lastOrNull()
    val vertices: List<Vec2> get() = vertexHistory.toList()

    override fun execute() {
        vertexHistory.clear()
        updateState(CommandState.WaitingFirstPoint("Specify first point"))
    }

    /**
     * Submits a world point (from canvas tap or resolved Length/Angle/X/Y numeric input).
     * Returns true if a segment was committed or first point was placed.
     */
    fun submitPoint(point: Vec2): Boolean {
        if (!point.x.isFinite() || !point.y.isFinite()) {
            updateState(CommandState.Error("Invalid coordinates"))
            return false
        }

        return if (vertexHistory.isEmpty()) {
            vertexHistory.add(point)
            updateState(
                CommandState.WaitingNextPoint(
                    prompt = "Specify next point",
                    anchor = point,
                    segmentCount = 0
                )
            )
            true
        } else {
            val start = vertexHistory.last()
            if (start.distanceTo(point) < 1e-4) {
                return false
            }
            val entity = LineEntity(
                layerName = layerNameProvider(),
                start = start,
                end = point
            )
            vertexHistory.add(point)
            onCommitLine(entity)
            updateState(
                CommandState.WaitingNextPoint(
                    prompt = "Specify next point",
                    anchor = point,
                    segmentCount = segmentCount
                )
            )
            true
        }
    }

    /**
     * Submits a polar segment from the active anchor using exact trigonometric math.
     */
    fun submitPolar(length: Double, angleDeg: Double): Boolean {
        val start = currentAnchor ?: return false
        if (!length.isFinite() || length <= 0.0 || !angleDeg.isFinite()) return false
        val end = CommandInputController.endpointFromPolar(start, length, angleDeg)
        return submitPoint(end)
    }

    /**
     * Steps back one line segment inside the active LINE session.
     */
    fun undoLastSegment(): Boolean {
        if (vertexHistory.size <= 1) {
            if (vertexHistory.size == 1) {
                vertexHistory.removeAt(0)
                updateState(CommandState.WaitingFirstPoint("Specify first point"))
                return true
            }
            return false
        }
        vertexHistory.removeAt(vertexHistory.lastIndex)
        onUndoLastSegment()
        val anchor = vertexHistory.last()
        updateState(
            CommandState.WaitingNextPoint(
                prompt = "Specify next point",
                anchor = anchor,
                segmentCount = segmentCount
            )
        )
        return true
    }

    fun finish() {
        val summary = if (segmentCount > 0) {
            "LINE completed ($segmentCount segment${if (segmentCount == 1) "" else "s"})"
        } else {
            "LINE finished"
        }
        vertexHistory.clear()
        updateState(CommandState.Completed(summary))
        onComplete?.invoke(summary)
    }

    override fun validateInput(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return false
        // Accepts "x,y", "@dx,dy", "@len<angle", or plain number
        if (trimmed.startsWith("@") && trimmed.contains("<")) {
            val parts = trimmed.removePrefix("@").split("<")
            return parts.size == 2 &&
                CommandInputController.isValidNumberInput(parts[0], allowNegative = false) &&
                CommandInputController.isValidNumberInput(parts[1], allowNegative = true)
        }
        if (trimmed.contains(",")) {
            val parts = trimmed.removePrefix("@").split(",")
            return parts.size == 2 &&
                CommandInputController.isValidNumberInput(parts[0], allowNegative = true) &&
                CommandInputController.isValidNumberInput(parts[1], allowNegative = true)
        }
        return CommandInputController.isValidNumberInput(trimmed, allowNegative = false)
    }

    override fun cancel() {
        vertexHistory.clear()
        updateState(CommandState.Cancelled)
    }

    private fun updateState(next: CommandState) {
        state = next
        onStateChanged(next)
    }
}
