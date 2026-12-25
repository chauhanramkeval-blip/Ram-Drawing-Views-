package com.example.cad.command

import com.example.cad.engine.OsnapEngine
import com.example.cad.engine.SnapConfig
import com.example.cad.model.CadDocument
import com.example.cad.model.OsnapResult
import com.example.cad.model.Vec2

data class DrawingCursorUpdate(
    val snappedPoint: Vec2,
    val osnapResult: OsnapResult?,
    val previewEndPoint: Vec2?,
    val lineInputState: LineInputState
)

/**
 * Coordinates touch/crosshair movement, OSNAP/Ortho/Polar tracking,
 * and the numeric CommandInputController so previews stay in sync from both sources.
 */
class DrawingInputController(
    val inputController: CommandInputController = CommandInputController()
) {
    fun onCursorMove(
        rawWorld: Vec2,
        anchor: Vec2?,
        doc: CadDocument,
        snapConfig: SnapConfig,
        pickRadiusWorld: Double,
        isLineCommandActive: Boolean
    ): DrawingCursorUpdate {
        val (snapped, osnap) = OsnapEngine.resolvePoint(
            rawWorld = rawWorld,
            anchor = anchor,
            doc = doc,
            snapConfig = snapConfig,
            pickRadiusWorld = pickRadiusWorld
        )
        val inputState = if (isLineCommandActive) {
            if (inputController.state.startPoint != anchor) {
                inputController.setStartPoint(anchor)
            }
            inputController.syncFromCursor(snapped)
        } else {
            inputController.state
        }
        return DrawingCursorUpdate(
            snappedPoint = snapped,
            osnapResult = osnap,
            previewEndPoint = if (isLineCommandActive) inputState.previewEndPoint ?: snapped else null,
            lineInputState = inputState
        )
    }

    fun onResolveConfirmPoint(fallbackCursor: Vec2?): Pair<Vec2?, String?> {
        val error = inputController.validateForConfirm(fallbackCursor)
        if (error != null) return null to error
        val target = inputController.resolveTargetPoint(fallbackCursor)
            ?: return null to "Invalid point input"
        return target to null
    }
}
