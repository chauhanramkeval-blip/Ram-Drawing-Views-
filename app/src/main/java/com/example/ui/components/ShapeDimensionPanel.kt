package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cad.command.ShapeField
import com.example.cad.command.ShapeInputState
import com.example.cad.model.CadTool
import com.example.ui.theme.*

/**
 * Compact dark CAD floating dimension readout & editable numeric input panel
 * displayed at the bottom of the viewport for all Draw tools except LINE
 * (which uses LineNumericInputPanel).
 */
@Composable
fun ShapeDimensionPanel(
    tool: CadTool,
    shapeState: ShapeInputState,
    pointCount: Int,
    onFieldChange: (ShapeField, String) -> Unit,
    onUnlockAll: () -> Unit,
    onApply: () -> Unit,
    onFinishMulti: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var donutUseDiameter by remember(tool) { mutableStateOf(false) }
    val isMultiVertex = tool == CadTool.PLINE || tool == CadTool.SPLINE || tool == CadTool.BOUNDARY

    val hintText = when {
        shapeState.validationError != null -> shapeState.validationError
        tool == CadTool.POINT -> "Enter X/Y or tap canvas to place"
        pointCount == 0 -> when (tool) {
            CadTool.CIRCLE, CadTool.POLYGON, CadTool.ELLIPSE, CadTool.DONUT -> "Tap center point on canvas"
            CadTool.RECTANGLE, CadTool.HATCH -> "Tap first corner on canvas"
            CadTool.ARC -> "Tap start point of arc"
            CadTool.RAY, CadTool.XLINE -> "Tap origin point"
            else -> "Tap first point on canvas"
        }
        tool == CadTool.ARC && pointCount == 1 -> "Tap midpoint or type Length/Angle"
        tool == CadTool.ARC && pointCount >= 2 -> "Tap end point or ✓ to commit"
        shapeState.isLocked -> "Locked — tap ✓ to apply"
        isMultiVertex -> "Drag/type next pt • $pointCount pts"
        else -> "Live dimensions • type exact or tap"
    }

    Surface(
        color = CadCharcoal.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
        tonalElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CadBorder, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            .testTag("shape_dimension_panel")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Compact Header Row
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
                        .background(
                            when {
                                shapeState.validationError != null -> CadCoral
                                shapeState.isLocked -> CadAmber
                                else -> CadTurquoise
                            }
                        )
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tool.command,
                    style = MaterialTheme.typography.labelMedium,
                    color = CadTurquoise,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = hintText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (shapeState.validationError != null) CadCoral else CadTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (tool == CadTool.DONUT) {
                    Surface(
                        color = if (donutUseDiameter) CadCyanContainer else CadCanvasDark,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .border(1.dp, if (donutUseDiameter) CadCyan else CadBorder, RoundedCornerShape(6.dp))
                            .clickable { donutUseDiameter = !donutUseDiameter }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("donut_mode_toggle")
                    ) {
                        Text(
                            text = if (donutUseDiameter) "Ø Mode" else "R Mode",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (donutUseDiameter) CadCyan else CadTextSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (shapeState.isLocked) {
                    IconButton(
                        onClick = onUnlockAll,
                        modifier = Modifier.testTag("shape_unlock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LockOpen,
                            contentDescription = "Unlock dimensions to follow cursor",
                            tint = CadAmber,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                if (isMultiVertex && pointCount >= 2) {
                    IconButton(
                        onClick = onFinishMulti,
                        modifier = Modifier.testTag("shape_finish_multi_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DoneAll,
                            contentDescription = "Finish shape",
                            tint = CadCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("shape_cancel_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cancel drawing tool",
                        tint = CadCoral,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Editable Numeric Input Row + Primary Apply Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CadCanvasDark)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val unitSym = shapeState.unit.symbol
                    when (tool) {
                        CadTool.RECTANGLE, CadTool.HATCH -> {
                            ShapeNumericField(
                                label = "Width (ΔX)",
                                value = shapeState.widthText,
                                unitSuffix = unitSym,
                                locked = ShapeField.WIDTH in shapeState.lockedFields,
                                testTag = "shape_input_width",
                                onValueChange = { onFieldChange(ShapeField.WIDTH, it) },
                                onDone = onApply
                            )
                            ShapeNumericField(
                                label = "Height (ΔY)",
                                value = shapeState.heightText,
                                unitSuffix = unitSym,
                                locked = ShapeField.HEIGHT in shapeState.lockedFields,
                                testTag = "shape_input_height",
                                onValueChange = { onFieldChange(ShapeField.HEIGHT, it) },
                                onDone = onApply
                            )
                            ShapeNumericField(
                                label = "Angle",
                                value = shapeState.angleText,
                                unitSuffix = "°",
                                locked = ShapeField.ANGLE in shapeState.lockedFields,
                                allowNegative = true,
                                testTag = "shape_input_angle",
                                onValueChange = { onFieldChange(ShapeField.ANGLE, it) },
                                onDone = onApply
                            )
                        }
                        CadTool.CIRCLE -> {
                            ShapeNumericField(
                                label = "Radius",
                                value = shapeState.radiusText,
                                unitSuffix = unitSym,
                                locked = ShapeField.RADIUS in shapeState.lockedFields,
                                testTag = "shape_input_radius",
                                onValueChange = { onFieldChange(ShapeField.RADIUS, it) },
                                onDone = onApply
                            )
                            ShapeNumericField(
                                label = "Diameter",
                                value = shapeState.diameterText,
                                unitSuffix = unitSym,
                                locked = ShapeField.DIAMETER in shapeState.lockedFields,
                                testTag = "shape_input_diameter",
                                onValueChange = { onFieldChange(ShapeField.DIAMETER, it) },
                                onDone = onApply
                            )
                            ShapeNumericField(
                                label = "Angle",
                                value = shapeState.angleText,
                                unitSuffix = "°",
                                locked = ShapeField.ANGLE in shapeState.lockedFields,
                                allowNegative = true,
                                testTag = "shape_input_angle",
                                onValueChange = { onFieldChange(ShapeField.ANGLE, it) },
                                onDone = onApply
                            )
                        }
                        CadTool.POLYGON -> {
                            ShapeNumericField(
                                label = "Radius",
                                value = shapeState.radiusText,
                                unitSuffix = unitSym,
                                locked = ShapeField.RADIUS in shapeState.lockedFields,
                                testTag = "shape_input_radius",
                                onValueChange = { onFieldChange(ShapeField.RADIUS, it) },
                                onDone = onApply
                            )
                            ShapeNumericField(
                                label = "Angle",
                                value = shapeState.angleText,
                                unitSuffix = "°",
                                locked = ShapeField.ANGLE in shapeState.lockedFields,
                                allowNegative = true,
                                testTag = "shape_input_angle",
                                onValueChange = { onFieldChange(ShapeField.ANGLE, it) },
                                onDone = onApply
                            )
                            ShapeNumericField(
                                label = "Sides",
                                value = shapeState.sidesText,
                                unitSuffix = "",
                                locked = ShapeField.SIDES in shapeState.lockedFields,
                                isInteger = true,
                                testTag = "shape_input_sides",
                                onValueChange = { onFieldChange(ShapeField.SIDES, it) },
                                onDone = onApply,
                                widthDp = 76
                            )
                        }
                        CadTool.ELLIPSE -> {
                            ShapeNumericField(
                                label = "Major (Rx)",
                                value = shapeState.majorRxText,
                                unitSuffix = unitSym,
                                locked = ShapeField.MAJOR_RX in shapeState.lockedFields,
                                testTag = "shape_input_major_rx",
                                onValueChange = { onFieldChange(ShapeField.MAJOR_RX, it) },
                                onDone = onApply
                            )
                            ShapeNumericField(
                                label = "Minor (Ry)",
                                value = shapeState.minorRyText,
                                unitSuffix = unitSym,
                                locked = ShapeField.MINOR_RY in shapeState.lockedFields,
                                testTag = "shape_input_minor_ry",
                                onValueChange = { onFieldChange(ShapeField.MINOR_RY, it) },
                                onDone = onApply
                            )
                            ShapeNumericField(
                                label = "Angle",
                                value = shapeState.angleText,
                                unitSuffix = "°",
                                locked = ShapeField.ANGLE in shapeState.lockedFields,
                                allowNegative = true,
                                testTag = "shape_input_angle",
                                onValueChange = { onFieldChange(ShapeField.ANGLE, it) },
                                onDone = onApply
                            )
                        }
                        CadTool.DONUT -> {
                            if (donutUseDiameter) {
                                ShapeNumericField(
                                    label = "Inner Ø",
                                    value = shapeState.innerDiaText,
                                    unitSuffix = unitSym,
                                    locked = ShapeField.INNER_DIA in shapeState.lockedFields,
                                    testTag = "shape_input_inner_dia",
                                    onValueChange = { onFieldChange(ShapeField.INNER_DIA, it) },
                                    onDone = onApply
                                )
                                ShapeNumericField(
                                    label = "Outer Ø",
                                    value = shapeState.outerDiaText,
                                    unitSuffix = unitSym,
                                    locked = ShapeField.OUTER_DIA in shapeState.lockedFields,
                                    testTag = "shape_input_outer_dia",
                                    onValueChange = { onFieldChange(ShapeField.OUTER_DIA, it) },
                                    onDone = onApply
                                )
                            } else {
                                ShapeNumericField(
                                    label = "Inner R",
                                    value = shapeState.innerRadiusText,
                                    unitSuffix = unitSym,
                                    locked = ShapeField.INNER_RADIUS in shapeState.lockedFields,
                                    testTag = "shape_input_inner_r",
                                    onValueChange = { onFieldChange(ShapeField.INNER_RADIUS, it) },
                                    onDone = onApply
                                )
                                ShapeNumericField(
                                    label = "Outer R",
                                    value = shapeState.outerRadiusText,
                                    unitSuffix = unitSym,
                                    locked = ShapeField.OUTER_RADIUS in shapeState.lockedFields,
                                    testTag = "shape_input_outer_r",
                                    onValueChange = { onFieldChange(ShapeField.OUTER_RADIUS, it) },
                                    onDone = onApply
                                )
                            }
                        }
                        CadTool.POINT -> {
                            ShapeNumericField(
                                label = "X",
                                value = shapeState.xText,
                                unitSuffix = unitSym,
                                locked = ShapeField.X in shapeState.lockedFields,
                                allowNegative = true,
                                testTag = "shape_input_x",
                                onValueChange = { onFieldChange(ShapeField.X, it) },
                                onDone = onApply
                            )
                            ShapeNumericField(
                                label = "Y",
                                value = shapeState.yText,
                                unitSuffix = unitSym,
                                locked = ShapeField.Y in shapeState.lockedFields,
                                allowNegative = true,
                                testTag = "shape_input_y",
                                onValueChange = { onFieldChange(ShapeField.Y, it) },
                                onDone = onApply
                            )
                        }
                        else -> {
                            // PLINE, ARC, SPLINE, BOUNDARY, RAY, XLINE
                            if (pointCount == 0) {
                                ShapeNumericField(
                                    label = "X",
                                    value = shapeState.xText,
                                    unitSuffix = unitSym,
                                    locked = ShapeField.X in shapeState.lockedFields,
                                    allowNegative = true,
                                    testTag = "shape_input_x",
                                    onValueChange = { onFieldChange(ShapeField.X, it) },
                                    onDone = onApply
                                )
                                ShapeNumericField(
                                    label = "Y",
                                    value = shapeState.yText,
                                    unitSuffix = unitSym,
                                    locked = ShapeField.Y in shapeState.lockedFields,
                                    allowNegative = true,
                                    testTag = "shape_input_y",
                                    onValueChange = { onFieldChange(ShapeField.Y, it) },
                                    onDone = onApply
                                )
                            } else {
                                ShapeNumericField(
                                    label = "Length",
                                    value = shapeState.lengthText,
                                    unitSuffix = unitSym,
                                    locked = ShapeField.LENGTH in shapeState.lockedFields,
                                    testTag = "shape_input_length",
                                    onValueChange = { onFieldChange(ShapeField.LENGTH, it) },
                                    onDone = onApply
                                )
                                ShapeNumericField(
                                    label = "Angle",
                                    value = shapeState.angleText,
                                    unitSuffix = "°",
                                    locked = ShapeField.ANGLE in shapeState.lockedFields,
                                    allowNegative = true,
                                    testTag = "shape_input_angle",
                                    onValueChange = { onFieldChange(ShapeField.ANGLE, it) },
                                    onDone = onApply
                                )
                            }
                        }
                    }
                }

                // Apply / Place Confirm Button (48.dp touch target)
                Surface(
                    color = CadTurquoise,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .size(48.dp)
                        .clickable { onApply() }
                        .testTag("shape_apply_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Apply dimensions and place",
                            tint = CadVoidBlack,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShapeNumericField(
    label: String,
    value: String,
    unitSuffix: String,
    locked: Boolean,
    testTag: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    allowNegative: Boolean = false,
    isInteger: Boolean = false,
    widthDp: Int = 96
) {
    val borderColor = if (locked) CadAmber else CadBorder
    val bgColor = if (locked) CadAmberContainer.copy(alpha = 0.24f) else CadCharcoal

    Column(
        modifier = Modifier
            .width(widthDp.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = if (locked) CadAmber else CadTextSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (locked) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(CadAmber)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = "0",
                        style = CadMonoStyle.copy(fontSize = 13.sp, color = CadTextTertiary),
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = CadMonoStyle.copy(
                        fontSize = 13.sp,
                        color = if (locked) CadAmber else CadCyan
                    ),
                    cursorBrush = SolidColor(CadCyan),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (isInteger) {
                            KeyboardType.Number
                        } else if (allowNegative) {
                            KeyboardType.Number
                        } else {
                            KeyboardType.Decimal
                        },
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { onDone() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(testTag)
                )
            }
            if (unitSuffix.isNotEmpty()) {
                Spacer(Modifier.width(2.dp))
                Text(
                    text = unitSuffix,
                    fontSize = 10.sp,
                    color = CadTextTertiary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
