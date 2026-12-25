package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cad.command.LineInputState
import com.example.cad.command.NumericInputField
import com.example.ui.theme.*

/**
 * Floating collapsible DWG FastView-inspired dynamic input & numeric keypad panel for the LINE command.
 * Supports independent editing of X, Y, Length, and Angle (°) via either the custom dark grey keypad
 * or the device/hardware keyboard.
 */
@Composable
fun LineNumericInputPanel(
    inputState: LineInputState,
    instructionText: String,
    segmentCount: Int,
    onSelectField: (NumericInputField) -> Unit,
    onFieldTextChange: (NumericInputField, String) -> Unit,
    onToggleExpanded: () -> Unit,
    onDigit: (Char) -> Unit,
    onDecimal: () -> Unit,
    onMinusOrSign: () -> Unit,
    onBackspace: () -> Unit,
    onReverseDirection: () -> Unit,
    onConfirm: () -> Unit,
    onFinish: () -> Unit,
    onUndoSegment: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var useSystemKeyboard by remember { mutableStateOf(false) }

    Surface(
        color = CadCharcoal.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
        tonalElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CadBorder, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .testTag("line_numeric_input_panel")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact Top Header Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CadSurfaceHigh)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(CadTurquoise)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (segmentCount > 0) "LINE • $segmentCount seg" else "LINE",
                    style = MaterialTheme.typography.labelMedium,
                    color = CadTurquoise,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = instructionText,
                    style = MaterialTheme.typography.labelSmall,
                    color = CadTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (segmentCount > 0 || inputState.startPoint != null) {
                    IconButton(
                        onClick = onUndoSegment,
                        modifier = Modifier.testTag("line_undo_segment_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.Undo,
                            contentDescription = "Undo last segment",
                            tint = CadAmber,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { useSystemKeyboard = !useSystemKeyboard },
                    modifier = Modifier.testTag("line_toggle_ime_button")
                ) {
                    Icon(
                        imageVector = if (useSystemKeyboard) Icons.Outlined.Dialpad else Icons.Outlined.Keyboard,
                        contentDescription = if (useSystemKeyboard) "Show numeric keypad" else "Use system keyboard",
                        tint = if (useSystemKeyboard) CadCyan else CadTextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.testTag("line_collapse_keypad_button")
                ) {
                    Icon(
                        imageVector = if (inputState.isKeypadExpanded) Icons.Outlined.KeyboardArrowDown else Icons.Outlined.KeyboardArrowUp,
                        contentDescription = if (inputState.isKeypadExpanded) "Collapse input panel" else "Expand input panel",
                        tint = CadTextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Input Fields Row: X | Y | Length | Angle (°) | Reverse 180°
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CadCanvasDark)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NumericFieldChip(
                    field = NumericInputField.X,
                    value = inputState.xText,
                    unitSuffix = inputState.unit.symbol,
                    focused = inputState.focusedField == NumericInputField.X,
                    useSystemKeyboard = useSystemKeyboard,
                    onFocus = { onSelectField(NumericInputField.X) },
                    onValueChange = { onFieldTextChange(NumericInputField.X, it) },
                    onDone = onConfirm,
                    modifier = Modifier.weight(1f)
                )
                NumericFieldChip(
                    field = NumericInputField.Y,
                    value = inputState.yText,
                    unitSuffix = inputState.unit.symbol,
                    focused = inputState.focusedField == NumericInputField.Y,
                    useSystemKeyboard = useSystemKeyboard,
                    onFocus = { onSelectField(NumericInputField.Y) },
                    onValueChange = { onFieldTextChange(NumericInputField.Y, it) },
                    onDone = onConfirm,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CadCanvasDark)
                    .padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NumericFieldChip(
                    field = NumericInputField.LENGTH,
                    value = inputState.lengthText,
                    unitSuffix = inputState.unit.symbol,
                    focused = inputState.focusedField == NumericInputField.LENGTH,
                    useSystemKeyboard = useSystemKeyboard,
                    enabled = inputState.startPoint != null,
                    placeholder = "Length",
                    onFocus = { onSelectField(NumericInputField.LENGTH) },
                    onValueChange = { onFieldTextChange(NumericInputField.LENGTH, it) },
                    onDone = onConfirm,
                    modifier = Modifier.weight(1.15f)
                )
                NumericFieldChip(
                    field = NumericInputField.ANGLE,
                    value = inputState.angleText,
                    unitSuffix = "°",
                    focused = inputState.focusedField == NumericInputField.ANGLE,
                    useSystemKeyboard = useSystemKeyboard,
                    enabled = inputState.startPoint != null,
                    placeholder = "0°",
                    onFocus = { onSelectField(NumericInputField.ANGLE) },
                    onValueChange = { onFieldTextChange(NumericInputField.ANGLE, it) },
                    onDone = onConfirm,
                    modifier = Modifier.weight(1f)
                )
                // Swap / Reverse direction (+180°)
                Surface(
                    color = CadSurfaceHigh,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .size(48.dp)
                        .border(1.dp, CadBorder, RoundedCornerShape(8.dp))
                        .clickable(enabled = inputState.startPoint != null) { onReverseDirection() }
                        .testTag("line_reverse_angle_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Outlined.SwapHoriz,
                            contentDescription = "Reverse angle by 180 degrees",
                            tint = if (inputState.startPoint != null) CadCyan else CadTextTertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Validation Error Indicator
            inputState.validationError?.let { error ->
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelSmall,
                    color = CadCoral,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CadCoralContainer)
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("line_validation_error")
                )
            }

            // Collapsible Dark Grey 4×4 Numeric Keypad
            AnimatedVisibility(
                visible = inputState.isKeypadExpanded && !useSystemKeyboard,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CadVoidBlack)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    // Row 1: 7 | 8 | 9 | Backspace
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        KeypadKey("7", Modifier.weight(1f)) { onDigit('7') }
                        KeypadKey("8", Modifier.weight(1f)) { onDigit('8') }
                        KeypadKey("9", Modifier.weight(1f)) { onDigit('9') }
                        KeypadActionKey(
                            contentDescription = "Backspace",
                            background = CadSurfaceHighest,
                            tint = CadTextPrimary,
                            modifier = Modifier.weight(1.1f).testTag("keypad_backspace"),
                            onClick = onBackspace
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Backspace, "Backspace", tint = CadTextPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                    // Row 2: 4 | 5 | 6 | Cancel (Red)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        KeypadKey("4", Modifier.weight(1f)) { onDigit('4') }
                        KeypadKey("5", Modifier.weight(1f)) { onDigit('5') }
                        KeypadKey("6", Modifier.weight(1f)) { onDigit('6') }
                        KeypadActionKey(
                            contentDescription = "Cancel line command",
                            background = CadCoral,
                            tint = Color.White,
                            modifier = Modifier.weight(1.1f).testTag("keypad_cancel"),
                            onClick = onCancel
                        ) {
                            Text("Cancel", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }
                    // Row 3: 1 | 2 | 3 | Confirm (Turquoise)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        KeypadKey("1", Modifier.weight(1f)) { onDigit('1') }
                        KeypadKey("2", Modifier.weight(1f)) { onDigit('2') }
                        KeypadKey("3", Modifier.weight(1f)) { onDigit('3') }
                        KeypadActionKey(
                            contentDescription = "Confirm line segment",
                            background = CadTurquoise,
                            tint = CadVoidBlack,
                            modifier = Modifier.weight(1.1f).testTag("keypad_confirm"),
                            onClick = onConfirm
                        ) {
                            Text("Confirm", color = CadVoidBlack, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                    // Row 4: 0 | - | . | Enter (Finish/Done)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        KeypadKey("0", Modifier.weight(1f)) { onDigit('0') }
                        KeypadKey("-", Modifier.weight(1f), testTag = "keypad_minus") { onMinusOrSign() }
                        KeypadKey(".", Modifier.weight(1f), testTag = "keypad_dot") { onDecimal() }
                        KeypadActionKey(
                            contentDescription = if (segmentCount > 0) "Finish line command" else "Enter value",
                            background = CadCyanContainer,
                            tint = CadCyan,
                            borderColor = CadCyan.copy(alpha = 0.7f),
                            modifier = Modifier.weight(1.1f).testTag("keypad_enter"),
                            onClick = { if (inputState.isManuallyEdited) onConfirm() else onFinish() }
                        ) {
                            Text(
                                text = if (inputState.isManuallyEdited || segmentCount == 0) "Enter" else "Done",
                                color = CadCyan,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NumericFieldChip(
    field: NumericInputField,
    value: String,
    unitSuffix: String,
    focused: Boolean,
    useSystemKeyboard: Boolean,
    enabled: Boolean = true,
    placeholder: String = "0",
    onFocus: () -> Unit,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderCol = when {
        !enabled -> CadBorder.copy(alpha = 0.45f)
        focused -> CadCyan
        else -> CadBorder
    }
    val bgCol = when {
        !enabled -> CadSurface.copy(alpha = 0.5f)
        focused -> CadCyanContainer.copy(alpha = 0.75f)
        else -> CadSurfaceHigh
    }
    Surface(
        color = bgCol,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .height(48.dp)
            .border(if (focused) 1.5.dp else 1.dp, borderCol, RoundedCornerShape(8.dp))
            .clickable(enabled = enabled) { onFocus() }
            .testTag("line_field_${field.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = field.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (focused) CadCyan else if (enabled) CadTextSecondary else CadTextTertiary,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(6.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (useSystemKeyboard && enabled) {
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        singleLine = true,
                        textStyle = CadMonoStyle.copy(
                            color = CadTextPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        cursorBrush = SolidColor(CadCyan),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (field == NumericInputField.LENGTH) KeyboardType.Decimal else KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onDone() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = if (value.isEmpty()) placeholder else value,
                        style = CadMonoStyle.copy(
                            color = if (value.isEmpty()) CadTextTertiary else if (enabled) CadTextPrimary else CadTextTertiary,
                            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (unitSuffix.isNotEmpty()) {
                Text(
                    text = unitSuffix,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (focused) CadTurquoise else CadTextTertiary
                )
            }
        }
    }
}

@Composable
private fun KeypadKey(
    label: String,
    modifier: Modifier = Modifier,
    testTag: String = "keypad_$label",
    onClick: () -> Unit
) {
    Surface(
        color = CadSurfaceHigh,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .height(48.dp)
            .border(1.dp, CadBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = CadMonoStyle.copy(
                    color = CadTextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}

@Composable
private fun KeypadActionKey(
    contentDescription: String,
    background: Color,
    tint: Color,
    borderColor: Color = background,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        color = background,
        contentColor = tint,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
            .height(48.dp)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}
