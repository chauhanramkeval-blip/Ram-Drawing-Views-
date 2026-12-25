package com.example.cad.command

import com.example.cad.model.CadUnit
import com.example.cad.model.Vec2
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToLong
import kotlin.math.sin

enum class NumericInputField(val label: String, val unitHint: String = "") {
    X("X"),
    Y("Y"),
    LENGTH("Length"),
    ANGLE("Angle", "°")
}

data class LineInputState(
    val startPoint: Vec2? = null,
    val lengthText: String = "",
    val angleText: String = "0",
    val xText: String = "0",
    val yText: String = "0",
    val focusedField: NumericInputField = NumericInputField.LENGTH,
    val isKeypadExpanded: Boolean = true,
    val isManuallyEdited: Boolean = false,
    val validationError: String? = null,
    val previewEndPoint: Vec2? = null,
    val unit: CadUnit = CadUnit.MM
)

class CommandInputController {

    private var _state = LineInputState()
    val state: LineInputState get() = _state

    fun setUnit(unit: CadUnit): LineInputState {
        _state = _state.copy(unit = unit)
        return _state
    }

    fun reset(startPoint: Vec2? = null, unit: CadUnit = _state.unit, keepExpanded: Boolean = true): LineInputState {
        _state = LineInputState(
            startPoint = startPoint,
            lengthText = "",
            angleText = "0",
            xText = startPoint?.let { formatNumber(it.x) } ?: "0",
            yText = startPoint?.let { formatNumber(it.y) } ?: "0",
            focusedField = if (startPoint == null) NumericInputField.X else NumericInputField.LENGTH,
            isKeypadExpanded = keepExpanded,
            isManuallyEdited = false,
            validationError = null,
            previewEndPoint = null,
            unit = unit
        )
        return _state
    }

    fun setStartPoint(start: Vec2?): LineInputState {
        val nextFocus = if (start == null) NumericInputField.X else NumericInputField.LENGTH
        _state = _state.copy(
            startPoint = start,
            focusedField = nextFocus,
            lengthText = if (start != null) "" else _state.lengthText,
            xText = start?.let { formatNumber(it.x) } ?: _state.xText,
            yText = start?.let { formatNumber(it.y) } ?: _state.yText,
            isManuallyEdited = false,
            validationError = null,
            previewEndPoint = null
        )
        return _state
    }

    fun selectField(field: NumericInputField): LineInputState {
        _state = _state.copy(
            focusedField = field,
            isKeypadExpanded = true,
            validationError = null
        )
        return _state
    }

    fun toggleKeypad(): LineInputState {
        _state = _state.copy(isKeypadExpanded = !_state.isKeypadExpanded)
        return _state
    }

    fun setKeypadExpanded(expanded: Boolean): LineInputState {
        _state = _state.copy(isKeypadExpanded = expanded)
        return _state
    }

    fun appendDigit(digit: Char): LineInputState {
        if (!digit.isDigit()) return _state
        val current = currentFieldText()
        if (current.length >= 12) return _state
        val next = when {
            current == "0" -> digit.toString()
            current == "-0" -> "-$digit"
            else -> current + digit
        }
        return applyFieldText(_state.focusedField, next, manual = true)
    }

    fun appendDecimal(): LineInputState {
        val current = currentFieldText()
        if (current.contains('.')) return _state
        val next = when {
            current.isEmpty() -> "0."
            current == "-" -> "-0."
            else -> "$current."
        }
        return applyFieldText(_state.focusedField, next, manual = true)
    }

    fun appendMinusOrToggleSign(): LineInputState {
        val field = _state.focusedField
        // Length cannot be negative — reject minus gracefully
        if (field == NumericInputField.LENGTH) {
            _state = _state.copy(validationError = "Length must be positive")
            return _state
        }
        val current = currentFieldText()
        val next = when {
            current.isEmpty() -> "-"
            current == "-" -> ""
            current.startsWith("-") -> current.removePrefix("-")
            else -> "-$current"
        }
        return applyFieldText(field, next, manual = true)
    }

    fun backspace(): LineInputState {
        val current = currentFieldText()
        if (current.isEmpty()) return _state
        val next = current.dropLast(1)
        return applyFieldText(_state.focusedField, next, manual = true)
    }

    fun clearFocusedField(): LineInputState {
        return applyFieldText(_state.focusedField, "", manual = true)
    }

    fun setFieldText(field: NumericInputField, raw: String): LineInputState {
        val sanitized = sanitizeNumericString(raw, allowNegative = field != NumericInputField.LENGTH)
            ?: run {
                _state = _state.copy(validationError = "Invalid numeric input")
                return _state
            }
        return applyFieldText(field, sanitized, manual = true)
    }

    /**
     * Reverses direction by rotating the angle 180° while keeping length unchanged.
     */
    fun reverseDirection(): LineInputState {
        val curAngle = _state.angleText.toDoubleOrNull() ?: 0.0
        val reversed = normalizeAngleSigned(curAngle + 180.0)
        return applyFieldText(NumericInputField.ANGLE, formatNumber(reversed), manual = true)
    }

    /**
     * Updates dynamic values from cursor movement on the CAD canvas.
     */
    fun syncFromCursor(cursor: Vec2): LineInputState {
        val start = _state.startPoint
        if (start == null) {
            _state = _state.copy(
                xText = formatNumber(cursor.x),
                yText = formatNumber(cursor.y),
                isManuallyEdited = false,
                validationError = null,
                previewEndPoint = cursor
            )
            return _state
        }
        val (len, angleDeg) = polarFromPoints(start, cursor)
        _state = _state.copy(
            xText = formatNumber(cursor.x),
            yText = formatNumber(cursor.y),
            lengthText = if (len < 1e-4) "" else formatNumber(len),
            angleText = formatNumber(angleDeg),
            isManuallyEdited = false,
            validationError = null,
            previewEndPoint = cursor
        )
        return _state
    }

    /**
     * Returns the current resolved target point from numeric inputs or fallback cursor.
     */
    fun resolveTargetPoint(fallbackCursor: Vec2?): Vec2? {
        if (!_state.isManuallyEdited) return fallbackCursor
        val start = _state.startPoint
        return if (start == null) {
            val x = _state.xText.toDoubleOrNull()
            val y = _state.yText.toDoubleOrNull()
            if (x != null && y != null && x.isFinite() && y.isFinite()) Vec2(x, y) else null
        } else {
            _state.previewEndPoint
        }
    }

    /**
     * Validates the currently focused/typed values before confirming a point.
     * Returns null when valid, or a user-friendly error message otherwise.
     */
    fun validateForConfirm(fallbackCursor: Vec2?): String? {
        val start = _state.startPoint
        if (start == null) {
            val x = _state.xText.toDoubleOrNull()
            val y = _state.yText.toDoubleOrNull()
            if (!_state.isManuallyEdited && fallbackCursor != null) return null
            if (x == null || y == null || !x.isFinite() || !y.isFinite()) {
                return "Enter valid X and Y coordinates"
            }
            return null
        }

        if (!_state.isManuallyEdited) {
            val target = fallbackCursor ?: return "Specify next point"
            if (start.distanceTo(target) < 1e-4) {
                return "Line length must be greater than zero"
            }
            return null
        }

        return when (_state.focusedField) {
            NumericInputField.LENGTH, NumericInputField.ANGLE -> {
                val len = _state.lengthText.toDoubleOrNull()
                val ang = _state.angleText.toDoubleOrNull()
                when {
                    len == null || !len.isFinite() -> "Enter a valid line length"
                    len <= 0.0 -> "Line length must be greater than zero"
                    ang == null || !ang.isFinite() -> "Enter a valid angle in degrees"
                    else -> null
                }
            }
            NumericInputField.X, NumericInputField.Y -> {
                val x = _state.xText.toDoubleOrNull()
                val y = _state.yText.toDoubleOrNull()
                when {
                    x == null || y == null || !x.isFinite() || !y.isFinite() -> "Enter valid X and Y coordinates"
                    start.distanceTo(Vec2(x, y)) < 1e-4 -> "End point must differ from start point"
                    else -> null
                }
            }
        }
    }

    private fun currentFieldText(): String = when (_state.focusedField) {
        NumericInputField.X -> _state.xText
        NumericInputField.Y -> _state.yText
        NumericInputField.LENGTH -> _state.lengthText
        NumericInputField.ANGLE -> _state.angleText
    }

    private fun applyFieldText(field: NumericInputField, text: String, manual: Boolean): LineInputState {
        var next = when (field) {
            NumericInputField.X -> _state.copy(xText = text)
            NumericInputField.Y -> _state.copy(yText = text)
            NumericInputField.LENGTH -> _state.copy(lengthText = text)
            NumericInputField.ANGLE -> _state.copy(angleText = text)
        }.copy(isManuallyEdited = manual, validationError = null)

        val start = next.startPoint
        if (start == null) {
            val x = next.xText.toDoubleOrNull()
            val y = next.yText.toDoubleOrNull()
            next = next.copy(
                previewEndPoint = if (x != null && y != null && x.isFinite() && y.isFinite()) Vec2(x, y) else null
            )
            _state = next
            return _state
        }

        // Independent editing rules:
        // - Editing LENGTH or ANGLE recalculates (X, Y) from polar math.
        // - Editing X or Y recalculates (Length, Angle) from cartesian delta.
        when (field) {
            NumericInputField.LENGTH, NumericInputField.ANGLE -> {
                val len = next.lengthText.toDoubleOrNull()
                val ang = next.angleText.toDoubleOrNull()
                if (len != null && len >= 0.0 && len.isFinite() && ang != null && ang.isFinite()) {
                    val end = endpointFromPolar(start, len, ang)
                    next = next.copy(
                        xText = formatNumber(end.x),
                        yText = formatNumber(end.y),
                        previewEndPoint = if (len > 1e-4) end else null
                    )
                } else {
                    next = next.copy(previewEndPoint = null)
                }
            }
            NumericInputField.X, NumericInputField.Y -> {
                val x = next.xText.toDoubleOrNull()
                val y = next.yText.toDoubleOrNull()
                if (x != null && y != null && x.isFinite() && y.isFinite()) {
                    val end = Vec2(x, y)
                    val (len, ang) = polarFromPoints(start, end)
                    next = next.copy(
                        lengthText = if (len < 1e-4) "0" else formatNumber(len),
                        angleText = formatNumber(ang),
                        previewEndPoint = if (len > 1e-4) end else null
                    )
                } else {
                    next = next.copy(previewEndPoint = null)
                }
            }
        }

        _state = next
        return _state
    }

    companion object {
        /**
         * Exact CAD polar endpoint formula:
         * endX = startX + length * cos(radians(angle))
         * endY = startY + length * sin(radians(angle))
         */
        fun endpointFromPolar(start: Vec2, length: Double, angleDeg: Double): Vec2 {
            val rad = Math.toRadians(angleDeg)
            return Vec2(
                x = start.x + length * cos(rad),
                y = start.y + length * sin(rad)
            )
        }

        /**
         * Computes (length, angleDeg in (-180, 180]) from start to end.
         */
        fun polarFromPoints(start: Vec2, end: Vec2): Pair<Double, Double> {
            val dx = end.x - start.x
            val dy = end.y - start.y
            val len = hypot(dx, dy)
            val deg = if (len < 1e-9) 0.0 else normalizeAngleSigned(Math.toDegrees(atan2(dy, dx)))
            return len to deg
        }

        fun normalizeAngleSigned(deg: Double): Double {
            var a = deg % 360.0
            if (a > 180.0) a -= 360.0
            if (a <= -180.0) a += 360.0
            return if (abs(a) < 1e-9) 0.0 else a
        }

        fun sanitizeNumericString(raw: String, allowNegative: Boolean): String? {
            if (raw.isEmpty()) return ""
            var dotSeen = false
            val out = StringBuilder()
            for ((idx, ch) in raw.withIndex()) {
                when {
                    ch.isDigit() -> out.append(ch)
                    ch == '.' -> {
                        if (dotSeen) return null
                        dotSeen = true
                        out.append(ch)
                    }
                    ch == '-' -> {
                        if (!allowNegative || idx != 0) return null
                        out.append(ch)
                    }
                    else -> return null
                }
            }
            return out.toString()
        }

        fun isValidNumberInput(input: String, allowNegative: Boolean = true): Boolean {
            val cleaned = input.trim()
            if (cleaned.isEmpty()) return false
            if (sanitizeNumericString(cleaned, allowNegative) == null) return false
            val parsed = cleaned.toDoubleOrNull() ?: return false
            return parsed.isFinite()
        }

        fun formatNumber(value: Double): String {
            if (!value.isFinite()) return "0"
            val rounded = (value * 100.0).roundToLong() / 100.0
            val clean = if (abs(rounded) < 1e-9) 0.0 else rounded
            return if (abs(clean - clean.roundToLong()) < 1e-6) {
                clean.roundToLong().toString()
            } else {
                String.format(Locale.US, "%.2f", clean).trimEnd('0').trimEnd('.')
            }
        }
    }
}
