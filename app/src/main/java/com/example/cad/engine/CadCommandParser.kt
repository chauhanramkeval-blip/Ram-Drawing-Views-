package com.example.cad.engine

import com.example.cad.model.CadTool
import com.example.cad.model.Vec2
import kotlin.math.cos
import kotlin.math.sin

sealed class ParsedCliInput {
    data class SwitchTool(val tool: CadTool) : ParsedCliInput()
    data class Point(val point: Vec2) : ParsedCliInput()
    data class Scalar(val value: Double) : ParsedCliInput()
    data object Undo : ParsedCliInput()
    data object Redo : ParsedCliInput()
    data object ZoomExtents : ParsedCliInput()
    data object Cancel : ParsedCliInput()
    data object Finish : ParsedCliInput()
    data object Regen : ParsedCliInput()
    data object ToggleGrid : ParsedCliInput()
    data object ToggleOrtho : ParsedCliInput()
    data object ToggleSnap : ParsedCliInput()
    data class Unknown(val text: String) : ParsedCliInput()
}

object CadCommandParser {
    fun parse(raw: String, lastPoint: Vec2?): ParsedCliInput {
        val s = raw.trim()
        if (s.isEmpty()) return ParsedCliInput.Finish
        val upper = s.uppercase()

        when (upper) {
            "U", "UNDO" -> return ParsedCliInput.Undo
            "REDO" -> return ParsedCliInput.Redo
            "Z", "ZE", "EXTENTS", "ZOOM" -> return ParsedCliInput.ZoomExtents
            "ESC", "CANCEL" -> return ParsedCliInput.Cancel
            "DONE", "ENTER", "CLOSE", "CL" -> return ParsedCliInput.Finish
            "RE", "REGEN" -> return ParsedCliInput.Regen
            "GRID" -> return ParsedCliInput.ToggleGrid
            "ORTHO" -> return ParsedCliInput.ToggleOrtho
            "SNAP", "OSNAP" -> return ParsedCliInput.ToggleSnap
        }

        // Command/Alias match
        CadTool.fromCommand(upper)?.let { return ParsedCliInput.SwitchTool(it) }

        // Polar relative: @dist<angle
        if (s.startsWith("@") && s.contains("<")) {
            val parts = s.removePrefix("@").split("<")
            val dist = parts.getOrNull(0)?.toDoubleOrNull()
            val deg = parts.getOrNull(1)?.toDoubleOrNull()
            if (dist != null && deg != null) {
                val base = lastPoint ?: Vec2(0.0, 0.0)
                val rad = Math.toRadians(deg)
                return ParsedCliInput.Point(Vec2(base.x + dist * cos(rad), base.y + dist * sin(rad)))
            }
        }

        // Relative cartesian: @dx,dy
        if (s.startsWith("@") && s.contains(",")) {
            val parts = s.removePrefix("@").split(",")
            val dx = parts.getOrNull(0)?.trim()?.toDoubleOrNull()
            val dy = parts.getOrNull(1)?.trim()?.toDoubleOrNull()
            if (dx != null && dy != null) {
                val base = lastPoint ?: Vec2(0.0, 0.0)
                return ParsedCliInput.Point(Vec2(base.x + dx, base.y + dy))
            }
        }

        // Absolute cartesian: x,y
        if (s.contains(",")) {
            val parts = s.split(",")
            val x = parts.getOrNull(0)?.trim()?.toDoubleOrNull()
            val y = parts.getOrNull(1)?.trim()?.toDoubleOrNull()
            if (x != null && y != null) {
                return ParsedCliInput.Point(Vec2(x, y))
            }
        }

        // Single numeric value (radius / length / offset / angle)
        s.toDoubleOrNull()?.let { return ParsedCliInput.Scalar(it) }

        return ParsedCliInput.Unknown(s)
    }
}
