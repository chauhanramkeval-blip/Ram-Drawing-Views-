package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.cad.command.CommandRegistry
import com.example.cad.command.ShapeInputController
import com.example.cad.model.*
import com.example.ui.canvas.CadViewportCanvas
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.CadEditorViewModel
import com.example.ui.viewmodel.EditorUiState
import com.example.ui.viewmodel.SpecialCommandMode

private val ribbonTabs = listOf(
    "File", "Edit", "View", "Insert", "Draw", "Modify", "Annotate", "Layers", "Tools", "Settings"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CadEditorScreen(
    drawingId: String,
    viewModel: CadEditorViewModel,
    onBack: () -> Unit,
    onOpen3D: () -> Unit,
    onOpenExport: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    var canvasSize by remember { mutableStateOf(IntSize(1080, 1600)) }
    var commandText by remember { mutableStateOf("") }
    var showLayers by remember { mutableStateOf(false) }
    var showProperties by remember { mutableStateOf(false) }
    var showMeasure by remember { mutableStateOf(false) }
    var showToolsExtras by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showContextMenu by remember { mutableStateOf(false) }
    var showSaveAsDialog by remember { mutableStateOf(false) }
    var showCommandHistory by remember { mutableStateOf(false) }
    var showCommandPanel by remember { mutableStateOf(false) }
    var showFileInfo by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(drawingId) {
        viewModel.openDocument(drawingId, canvasSize.width.toFloat(), canvasSize.height.toFloat())
    }
    LaunchedEffect(state.openLayersRequestId) {
        if (state.openLayersRequestId > 0) showLayers = true
    }
    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/dxf")
    ) { uri ->
        if (uri != null) viewModel.saveDrawing(safUri = uri)
    }

    val openDxfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAndOpenDxf(uri, canvasSize.width.toFloat(), canvasSize.height.toFloat())
        }
    }

    Scaffold(
        containerColor = CadVoidBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier.onPreviewKeyEvent { keyEvent ->
            if (keyEvent.type == KeyEventType.KeyDown) {
                val isLineMode = state.activeTool == CadTool.LINE
                when {
                    keyEvent.isCtrlPressed && keyEvent.key == Key.Z -> { viewModel.undo(); true }
                    keyEvent.isCtrlPressed && keyEvent.key == Key.Y -> { viewModel.redo(); true }
                    keyEvent.isCtrlPressed && keyEvent.key == Key.S -> { viewModel.saveDrawing(); true }
                    keyEvent.key == Key.Escape -> { viewModel.cancelActiveTool(); true }
                    keyEvent.key == Key.Delete -> { viewModel.deleteSelected(); true }
                    isLineMode && commandText.isEmpty() -> {
                        when (keyEvent.key) {
                            Key.Zero, Key.NumPad0 -> { viewModel.onLineKeypadDigit('0'); true }
                            Key.One, Key.NumPad1 -> { viewModel.onLineKeypadDigit('1'); true }
                            Key.Two, Key.NumPad2 -> { viewModel.onLineKeypadDigit('2'); true }
                            Key.Three, Key.NumPad3 -> { viewModel.onLineKeypadDigit('3'); true }
                            Key.Four, Key.NumPad4 -> { viewModel.onLineKeypadDigit('4'); true }
                            Key.Five, Key.NumPad5 -> { viewModel.onLineKeypadDigit('5'); true }
                            Key.Six, Key.NumPad6 -> { viewModel.onLineKeypadDigit('6'); true }
                            Key.Seven, Key.NumPad7 -> { viewModel.onLineKeypadDigit('7'); true }
                            Key.Eight, Key.NumPad8 -> { viewModel.onLineKeypadDigit('8'); true }
                            Key.Nine, Key.NumPad9 -> { viewModel.onLineKeypadDigit('9'); true }
                            Key.Period, Key.NumPadDot -> { viewModel.onLineKeypadDecimal(); true }
                            Key.Minus, Key.NumPadSubtract -> { viewModel.onLineKeypadMinus(); true }
                            Key.Backspace -> { viewModel.onLineKeypadBackspace(); true }
                            Key.Enter, Key.NumPadEnter -> {
                                if (state.lineInputState.isManuallyEdited) viewModel.onLineConfirmInput()
                                else viewModel.finishActiveTool()
                                true
                            }
                            else -> false
                        }
                    }
                    keyEvent.key == Key.Enter && commandText.isEmpty() -> { viewModel.finishActiveTool(); true }
                    else -> false
                }
            } else false
        }
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CadCharcoal)
                .statusBarsPadding()
        ) {
            // 1. Compact Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(CadCharcoal)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = CadTextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = state.document.name + (if (state.isDirty) " *" else ""),
                            style = MaterialTheme.typography.titleSmall,
                            color = CadTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .wrapContentWidth(unbounded = true)
                                .background(
                                    if (state.document.isReadOnlyDwgStub) CadAmberContainer else CadCyanContainer,
                                    RoundedCornerShape(6.dp)
                                )
                                .border(
                                    1.dp,
                                    if (state.document.isReadOnlyDwgStub) CadAmber.copy(alpha = 0.55f) else CadCyan.copy(alpha = 0.55f),
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                .testTag("editor_format_badge")
                        ) {
                            Text(
                                text = state.document.fileFormat,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.document.isReadOnlyDwgStub) CadAmber else CadCyan,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Text(
                        text = "${state.document.entities.size} entities • Layer: ${state.document.currentLayerName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CadTextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { viewModel.undo() },
                    enabled = state.canUndo,
                    modifier = Modifier.testTag("editor_undo_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, "Undo", tint = if (state.canUndo) CadTextPrimary else CadTextTertiary, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = { viewModel.redo() },
                    enabled = state.canRedo,
                    modifier = Modifier.testTag("editor_redo_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Redo, "Redo", tint = if (state.canRedo) CadTextPrimary else CadTextTertiary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { viewModel.saveDrawing() }, modifier = Modifier.testTag("editor_save_button")) {
                    Icon(Icons.Outlined.Save, "Save DXF", tint = if (state.isDirty) CadCyan else CadTextSecondary, modifier = Modifier.size(20.dp))
                }
                if (state.document.dwgHeaderInfo != null) {
                    IconButton(
                        onClick = { showFileInfo = true },
                        modifier = Modifier.testTag("editor_file_info_button")
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = "File Info",
                            tint = if (state.document.dwgHeaderInfo?.needsDwgConversion == true) CadAmber else CadCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(onClick = onOpen3D, modifier = Modifier.testTag("editor_3d_button")) {
                    Icon(Icons.Outlined.ViewInAr, "3D Workspace", tint = CadTurquoise, modifier = Modifier.size(21.dp))
                }
            }

            // 2. Top Menu Tabs (File / Edit / View / Insert / Draw / Modify / Annotate / Layers / Tools / Settings)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CadSurface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ribbonTabs.forEach { tab ->
                    val selected = state.activeMenuTab == tab
                    Surface(
                        color = if (selected) CadCyanContainer else Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable {
                                when (tab) {
                                    "Layers" -> showLayers = true
                                    "Settings" -> onOpenSettings()
                                    else -> viewModel.setMenuTab(tab)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .testTag("tab_${tab.lowercase()}")
                    ) {
                        Text(
                            text = tab,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) CadCyan else CadTextSecondary
                        )
                    }
                }
            }

            // 3. Context Tool Strip matching active tab
            EditorRibbonContent(
                activeTab = state.activeMenuTab,
                state = state,
                onSelectTool = { viewModel.selectTool(it) },
                onSave = { viewModel.saveDrawing() },
                onSaveAs = { showSaveAsDialog = true },
                onExportSaf = { saveAsLauncher.launch("${state.document.name}.dxf") },
                onOpenExportScreen = onOpenExport,
                onOpen3D = onOpen3D,
                onOpenLayers = { showLayers = true },
                onOpenProperties = { showProperties = true },
                onOpenMeasure = { showMeasure = true },
                onOpenToolsExtras = { showToolsExtras = true },
                onOpenHelp = { showHelp = true },
                onZoomExtents = { viewModel.zoomExtents(canvasSize.width.toFloat(), canvasSize.height.toFloat()) },
                onZoomBy = { f -> viewModel.zoomAround(f, canvasSize.width * 0.5f, canvasSize.height * 0.5f, canvasSize.width.toFloat(), canvasSize.height.toFloat()) },
                onDeleteSelected = { viewModel.deleteSelected() },
                onQuickSelectAll = { viewModel.selectByFilter(SelectionFilterType.ALL) },
                onInsertBlock = { viewModel.insertBlock(it) }
            )

            // 4. Main Interactive CAD Drafting Canvas (never blocks users on a dead-end DWG screen!)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .background(CadVoidBlack)
            ) {
                CadViewportCanvas(
                    state = state,
                    onCanvasSize = { canvasSize = it },
                    onTapWorld = { p, r -> viewModel.onCanvasTap(p, r, canvasSize.width.toFloat(), canvasSize.height.toFloat()) },
                    onCursorMove = { p, r -> viewModel.updateCursor(p, r) },
                    onPanScreen = { dx, dy -> viewModel.panByScreenDelta(dx, dy) },
                    onZoomScreen = { z, fx, fy, w, h -> viewModel.zoomAround(z, fx, fy, w, h) },
                    onLongPress = { _, _ -> showContextMenu = true }
                )

                // Smooth progress overlay for large 10–25+ MB DWG/DXF loads & Auto-DXF conversions
                if (state.isLoading || state.isConvertingDwg) {
                    DwgProgressOverlay(
                        progress = state.loadProgress,
                        modifier = Modifier.matchParentSize()
                    )
                }

                    // Turquoise Step-by-Step Instruction Banner for LINE / Special Modes, or Standard Tool Prompt
                    val isLineMode = state.activeTool == CadTool.LINE
                    val isShapeDrawMode = state.activeTool.category == ToolCategory.DRAW && state.activeTool != CadTool.LINE
                    val isMeasureActive = state.activeTool.category == ToolCategory.MEASURE ||
                        state.specialMode == SpecialCommandMode.MEASURE_RADIUS ||
                        state.specialMode == SpecialCommandMode.MEASURE_DIAMETER
                    val liveDrawReadout = if (state.activeTool.category == ToolCategory.DRAW) {
                        ShapeInputController.buildLiveReadout(
                            tool = state.activeTool,
                            anchor = state.pendingPoints.lastOrNull(),
                            cursor = state.cursorWorld,
                            shapeState = state.shapeInputState,
                            lineInputState = state.lineInputState,
                            polygonSides = state.polygonSides,
                            unit = state.document.unit
                        )
                    } else null
                    val instructionText = when {
                        isLineMode -> state.commandState.instructionText.ifEmpty { "Specify first point" }
                        state.specialMode != SpecialCommandMode.NONE -> state.commandState.instructionText
                        else -> state.activeTool.promptHint
                    }
                    val bannerTitle = when {
                        isLineMode -> "LINE" + (if (state.lineSegmentCount > 0) " • ${state.lineSegmentCount} seg" else "")
                        state.specialMode != SpecialCommandMode.NONE -> state.activeCommandName ?: "COMMAND"
                        else -> state.activeTool.command + (if (state.selectedIds.isNotEmpty()) " • ${state.selectedIds.size} sel" else "")
                    }

                // Top overlay Row: instruction banner (left) + live measurement (right) so they never overlap
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(
                        color = if (isLineMode || state.specialMode != SpecialCommandMode.NONE) {
                            CadTurquoiseContainer.copy(alpha = 0.94f)
                        } else {
                            CadCharcoal.copy(alpha = 0.88f)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .border(
                                1.dp,
                                if (isLineMode || state.specialMode != SpecialCommandMode.NONE) CadTurquoise else CadBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .testTag("editor_instruction_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isLineMode || state.activeOsnap != null) CadTurquoise else CadCyan)
                            )
                            Column {
                                Text(
                                    text = bannerTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isLineMode || state.specialMode != SpecialCommandMode.NONE) CadTurquoise else CadCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = instructionText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isLineMode) Color.White else CadTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Dynamic live readout: active Draw dimensions OR active Measure result (never stale!)
                    if (liveDrawReadout != null) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = CadTurquoiseContainer.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .widthIn(max = 195.dp)
                                .border(1.dp, CadTurquoise.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                                .testTag("live_draw_readout_badge")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(liveDrawReadout.title, style = MaterialTheme.typography.labelSmall, color = CadTurquoise, maxLines = 1)
                                Text(liveDrawReadout.primaryValue, style = CadMonoStyle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(liveDrawReadout.details, style = MaterialTheme.typography.labelSmall, color = CadTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else if (isMeasureActive && state.lastMeasurement != null) {
                        val m = state.lastMeasurement!!
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = CadAmberContainer.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .widthIn(max = 175.dp)
                                .border(1.dp, CadAmber.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                .clickable { showMeasure = true }
                                .testTag("measure_readout_badge")
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(m.title, style = MaterialTheme.typography.labelSmall, color = CadAmber, maxLines = 1)
                                Text(m.primaryValue, style = CadMonoStyle, color = CadTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(m.details, style = MaterialTheme.typography.labelSmall, color = CadTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }

                // Floating CAD Utility Pill (Right side) — shifts upward during Draw input panels so nothing overlaps
                val shiftUtilityUp = isLineMode || isShapeDrawMode
                Column(
                    modifier = Modifier
                        .align(if (shiftUtilityUp) Alignment.TopEnd else Alignment.CenterEnd)
                        .padding(top = if (shiftUtilityUp) 86.dp else 0.dp, end = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CadCharcoal.copy(alpha = 0.90f))
                        .border(1.dp, CadBorder, RoundedCornerShape(14.dp))
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    IconButton(onClick = { viewModel.selectTool(CadTool.SELECT) }) {
                        Icon(Icons.Outlined.NearMe, "Select", tint = if (state.activeTool == CadTool.SELECT) CadCyan else CadTextSecondary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { viewModel.selectTool(CadTool.PAN) }) {
                        Icon(Icons.Outlined.PanTool, "Pan", tint = if (state.activeTool == CadTool.PAN) CadCyan else CadTextSecondary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { viewModel.zoomExtents(canvasSize.width.toFloat(), canvasSize.height.toFloat()) }) {
                        Icon(Icons.Outlined.FitScreen, "Zoom Extents", tint = CadTextSecondary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { showProperties = true }) {
                        Icon(Icons.Outlined.Tune, "Properties", tint = if (state.selectedIds.isNotEmpty()) CadAmber else CadTextSecondary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { showLayers = true }) {
                        Icon(Icons.Outlined.Layers, "Layers", tint = CadTextSecondary, modifier = Modifier.size(20.dp))
                    }
                    if (!isLineMode && state.pendingPoints.isNotEmpty()) {
                        IconButton(onClick = { viewModel.finishActiveTool() }) {
                            Icon(Icons.Outlined.CheckCircle, "Finish", tint = CadTurquoise, modifier = Modifier.size(22.dp))
                        }
                        IconButton(onClick = { viewModel.cancelActiveTool() }) {
                            Icon(Icons.Outlined.Close, "Cancel", tint = CadCoral, modifier = Modifier.size(20.dp))
                        }
                    }
                    if (!isLineMode && state.selectedIds.isNotEmpty()) {
                        IconButton(onClick = { viewModel.deleteSelected() }) {
                            Icon(Icons.Outlined.Delete, "Erase", tint = CadCoral, modifier = Modifier.size(20.dp))
                        }
                    }
                }

                // Floating Collapsible LINE Dynamic Input & Numeric Keypad Panel
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.activeTool == CadTool.LINE,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    LineNumericInputPanel(
                        inputState = state.lineInputState,
                        instructionText = state.commandState.instructionText.ifEmpty { "Specify first point" },
                        segmentCount = state.lineSegmentCount,
                        onSelectField = { viewModel.onLineFieldSelected(it) },
                        onFieldTextChange = { f, v -> viewModel.onLineFieldTextChanged(f, v) },
                        onToggleExpanded = { viewModel.onLineToggleKeypadExpanded() },
                        onDigit = { viewModel.onLineKeypadDigit(it) },
                        onDecimal = { viewModel.onLineKeypadDecimal() },
                        onMinusOrSign = { viewModel.onLineKeypadMinus() },
                        onBackspace = { viewModel.onLineKeypadBackspace() },
                        onReverseDirection = { viewModel.onLineReverseDirection() },
                        onConfirm = { viewModel.onLineConfirmInput() },
                        onFinish = { viewModel.finishActiveTool() },
                        onUndoSegment = { viewModel.onLineUndoLastSegment() },
                        onCancel = { viewModel.cancelActiveTool() }
                    )
                }

                // Floating Dynamic Dimension & Editable Numeric Input Panel for all other Draw tools
                androidx.compose.animation.AnimatedVisibility(
                    visible = isShapeDrawMode,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    ShapeDimensionPanel(
                        tool = state.activeTool,
                        shapeState = state.shapeInputState,
                        pointCount = state.pendingPoints.size,
                        onFieldChange = { f, v -> viewModel.onShapeFieldChanged(f, v) },
                        onUnlockAll = { viewModel.onShapeUnlockAll() },
                        onApply = { viewModel.onApplyShapeInput() },
                        onFinishMulti = { viewModel.finishActiveTool() },
                        onCancel = { viewModel.cancelActiveTool() }
                    )
                }

                // Non-blocking Auto-DXF Conversion Banner (bottom of canvas when no Draw keypad is open)
                val dwgHeader = state.document.dwgHeaderInfo
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isLineMode && !isShapeDrawMode && state.showDwgBanner && dwgHeader?.needsDwgConversion == true,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    if (dwgHeader != null) {
                        DwgAutoConvertBanner(
                            header = dwgHeader,
                            hasUnderlay = state.dwgPreviewBitmap != null,
                            showUnderlay = state.showDwgUnderlay,
                            isConverting = state.isConvertingDwg,
                            onConvertAutoDxf = {
                                viewModel.convertCurrentDwgToDxf(
                                    canvasSize.width.toFloat(),
                                    canvasSize.height.toFloat()
                                )
                            },
                            onToggleUnderlay = { viewModel.toggleDwgUnderlay() },
                            onOpenFileInfo = { showFileInfo = true },
                            onDismiss = { viewModel.dismissDwgBanner() }
                        )
                    }
                }

                // Long-Press Context Menu
                DropdownMenu(
                    expanded = showContextMenu,
                    onDismissRequest = { showContextMenu = false },
                    modifier = Modifier.background(CadSurfaceHighest)
                ) {
                    DropdownMenuItem(text = { Text("Finish / Enter") }, leadingIcon = { Icon(Icons.Outlined.Check, null) }, onClick = { showContextMenu = false; viewModel.finishActiveTool() })
                    DropdownMenuItem(text = { Text("Repeat Last") }, leadingIcon = { Icon(Icons.Outlined.Replay, null) }, onClick = { showContextMenu = false; viewModel.repeatLastCommand(canvasSize.width.toFloat(), canvasSize.height.toFloat()) })
                    DropdownMenuItem(text = { Text("Properties") }, leadingIcon = { Icon(Icons.Outlined.Tune, null) }, onClick = { showContextMenu = false; showProperties = true })
                    DropdownMenuItem(text = { Text("Zoom Extents") }, leadingIcon = { Icon(Icons.Outlined.FitScreen, null) }, onClick = { showContextMenu = false; viewModel.zoomExtents(canvasSize.width.toFloat(), canvasSize.height.toFloat()) })
                    DropdownMenuItem(text = { Text("Measure Distance") }, leadingIcon = { Icon(Icons.Outlined.Straighten, null) }, onClick = { showContextMenu = false; viewModel.selectTool(CadTool.MEASURE_DIST) })
                    DropdownMenuItem(text = { Text("Erase Selection", color = CadCoral) }, leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = CadCoral) }, onClick = { showContextMenu = false; viewModel.deleteSelected() })
                    DropdownMenuItem(text = { Text("Cancel Tool") }, leadingIcon = { Icon(Icons.Outlined.Close, null) }, onClick = { showContextMenu = false; viewModel.cancelActiveTool() })
                }
            }

            // 5. Bottom Toolbar: Command Line + Status Strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CadSurface)
                    .navigationBarsPadding()
            ) {
                // Command Line Bar + COMMAND Panel Button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .background(CadCanvasDark)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = CadCyanContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .border(1.dp, CadCyan.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                            .clickable { showCommandPanel = true }
                            .testTag("bottom_command_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Terminal, "Open commands", tint = CadCyan, modifier = Modifier.size(16.dp))
                            Text("COMMAND", style = MaterialTheme.typography.labelSmall, color = CadCyan)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (commandText.isEmpty()) {
                            Text(
                                text = "L, PL, C, REC, M, CO, TR, D, ZW...",
                                style = MaterialTheme.typography.bodySmall,
                                color = CadTextTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = commandText,
                            onValueChange = { commandText = it },
                            singleLine = true,
                            textStyle = CadMonoStyle.copy(color = CadTextPrimary),
                            cursorBrush = SolidColor(CadCyan),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = {
                                viewModel.submitCommandLine(commandText, canvasSize.width.toFloat(), canvasSize.height.toFloat())
                                commandText = ""
                            }),
                            modifier = Modifier.fillMaxWidth().testTag("command_line_input")
                        )
                    }
                    if (state.lastCommandId != null) {
                        IconButton(
                            onClick = { viewModel.repeatLastCommand(canvasSize.width.toFloat(), canvasSize.height.toFloat()) },
                            modifier = Modifier.testTag("bottom_repeat_button")
                        ) {
                            Icon(Icons.Outlined.Replay, "Repeat last command", tint = CadTurquoise, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(
                        onClick = { showCommandHistory = true },
                        modifier = Modifier.testTag("bottom_history_button")
                    ) {
                        Icon(Icons.Outlined.History, "Command history", tint = CadTextSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            viewModel.submitCommandLine(commandText, canvasSize.width.toFloat(), canvasSize.height.toFloat())
                            commandText = ""
                        },
                        modifier = Modifier.testTag("command_line_send")
                    ) {
                        Icon(Icons.Outlined.KeyboardReturn, "Run command", tint = CadCyan, modifier = Modifier.size(18.dp))
                    }
                }

                // Bottom Status Row: Coordinates | Model/Layout | Grid | Snap | Ortho | Polar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${"%.1f".format(state.cursorWorld.x)}, ${"%.1f".format(state.cursorWorld.y)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CadCyan,
                        modifier = Modifier
                            .background(CadSurfaceHigh, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                    StatusTogglePill(
                        label = state.document.activeLayout.label,
                        active = state.document.activeLayout == LayoutMode.LAYOUT1,
                        activeColor = CadAmber,
                        onClick = { viewModel.toggleLayout() }
                    )
                    StatusTogglePill("GRID", state.gridVisible, CadCyan) { viewModel.toggleGrid() }
                    StatusTogglePill("SNAP", state.snapConfig.osnapEnabled, CadTurquoise) { viewModel.toggleSnap() }
                    StatusTogglePill("ORTHO", state.snapConfig.orthoEnabled, CadCyan) { viewModel.toggleOrtho() }
                    StatusTogglePill("POLAR", state.snapConfig.polarEnabled, CadTurquoise) { viewModel.togglePolar() }
                    StatusTogglePill(state.document.unit.symbol.uppercase(), true, CadViolet) { showMeasure = true }
                }
            }
        }
    }

    // Modal Sheets & Dialogs
    if (showLayers) {
        LayerManagerSheet(
            document = state.document,
            onDismiss = { showLayers = false },
            onSetCurrent = { viewModel.setCurrentLayer(it) },
            onCreateLayer = { n, aci, lt, lw -> viewModel.createLayer(n, aci, lt, lw) },
            onDeleteLayer = { viewModel.deleteLayer(it) },
            onRenameLayer = { o, n -> viewModel.renameLayer(o, n) },
            onUpdateLayer = { n, tx -> viewModel.updateLayer(n, tx) }
        )
    }
    if (showProperties) {
        PropertiesInspectorSheet(
            document = state.document,
            selectedIds = state.selectedIds,
            onDismiss = { showProperties = false },
            onUpdateEntity = { viewModel.updateEntity(it) },
            onDeleteSelected = { viewModel.deleteSelected() }
        )
    }
    if (showMeasure) {
        MeasurementSheet(
            unit = state.document.unit,
            history = state.measurementHistory,
            onChangeUnit = { viewModel.setUnit(it) },
            onStartMeasureTool = { viewModel.selectTool(it) },
            onDismiss = { showMeasure = false }
        )
    }
    if (showToolsExtras) {
        ToolsExtrasSheet(
            document = state.document,
            activeHatch = state.hatchPattern,
            selectedCount = state.selectedIds.size,
            onDismiss = { showToolsExtras = false },
            onInsertBlock = { viewModel.insertBlock(it) },
            onCreateBlock = { viewModel.createBlockFromSelection(it) },
            onSelectHatch = { viewModel.setHatchPattern(it) },
            onQuickSelect = { viewModel.selectByFilter(it) },
            onApplyArray = { mode, r, c, rs, cs, pc -> viewModel.applyArray(mode, r, c, rs, cs, pc) },
            onSetUcs = { o, rot -> viewModel.setUcsOrigin(o, rot) }
        )
    }
    if (showHelp) HelpAndSdkDialog { showHelp = false }
    if (showFileInfo) {
        DwgFileInfoSheet(
            fileName = "${state.document.name}.${state.document.fileFormat.lowercase()}",
            header = state.document.dwgHeaderInfo,
            previewBitmap = state.dwgPreviewBitmap,
            converterUrl = state.dwgConverterUrl,
            onConvertAutoDxf = {
                viewModel.convertCurrentDwgToDxf(
                    canvasSize.width.toFloat(),
                    canvasSize.height.toFloat()
                )
            },
            onConfigureConverter = { viewModel.openConverterDialog() },
            onOpenDxfInstead = {
                openDxfLauncher.launch(
                    arrayOf(
                        "application/dxf",
                        "application/x-dxf",
                        "image/vnd.dxf",
                        "text/plain",
                        "application/octet-stream"
                    )
                )
            },
            onDismiss = { showFileInfo = false }
        )
    }
    if (state.showConverterDialog) {
        DwgConverterConfigDialog(
            currentUrl = state.dwgConverterUrl,
            onSaveAndConvert = { url ->
                viewModel.convertCurrentDwgToDxf(
                    canvasSize.width.toFloat(),
                    canvasSize.height.toFloat(),
                    overrideUrl = url
                )
            },
            onOpenDxfInstead = {
                openDxfLauncher.launch(
                    arrayOf(
                        "application/dxf",
                        "application/x-dxf",
                        "image/vnd.dxf",
                        "text/plain",
                        "application/octet-stream"
                    )
                )
            },
            onDismiss = { viewModel.dismissConverterDialog() }
        )
    }
    if (showCommandPanel) {
        CommandSelectionPanel(
            favoriteIds = state.favoriteCommandIds,
            recentIds = state.recentCommandIds,
            lastCommand = state.lastCommandId?.let { CommandRegistry.findById(it) },
            onSelectCommand = { desc ->
                viewModel.executeCommandDescriptor(desc, canvasSize.width.toFloat(), canvasSize.height.toFloat())
            },
            onToggleFavorite = { viewModel.toggleFavoriteCommand(it) },
            onRepeatLast = { viewModel.repeatLastCommand(canvasSize.width.toFloat(), canvasSize.height.toFloat()) },
            onOpenHistory = { showCommandHistory = true },
            onDismiss = { showCommandPanel = false }
        )
    }
    if (showCommandHistory) {
        CommandHistorySheet(
            entries = state.structuredHistory,
            canUndo = state.canUndo,
            canRedo = state.canRedo,
            activeCommandName = state.activeCommandName,
            onUndo = { viewModel.undo() },
            onRedo = { viewModel.redo() },
            onRepeatLast = { viewModel.repeatLastCommand(canvasSize.width.toFloat(), canvasSize.height.toFloat()) },
            onRepeatEntry = { entry -> viewModel.repeatHistoryEntry(entry, canvasSize.width.toFloat(), canvasSize.height.toFloat()) },
            onCancelActive = { viewModel.cancelActiveTool() },
            onClearHistory = { viewModel.clearStructuredHistory() },
            onDismiss = { showCommandHistory = false }
        )
    }

    state.pendingTextPrompt?.let { prompt ->
        var input by remember { mutableStateOf("") }
        var heightText by remember { mutableStateOf("14") }
        AlertDialog(
            onDismissRequest = { viewModel.dismissTextPrompt() },
            containerColor = CadSurfaceHighest,
            title = { Text(if (prompt.isLeader) "Leader Callout" else if (prompt.isMultiline) "Multiline Text (MTEXT)" else "Single-Line Text") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        label = { Text("Text Content") },
                        singleLine = !prompt.isMultiline,
                        minLines = if (prompt.isMultiline) 3 else 1
                    )
                    OutlinedTextField(
                        value = heightText,
                        onValueChange = { heightText = it },
                        label = { Text("Text Height") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.submitTextAnnotation(input, heightText.toDoubleOrNull() ?: 14.0) }) {
                    Text("Place")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissTextPrompt() }) { Text("Cancel") }
            }
        )
    }

    if (showSaveAsDialog) {
        var newName by remember { mutableStateOf("${state.document.name}_v2") }
        AlertDialog(
            onDismissRequest = { showSaveAsDialog = false },
            containerColor = CadSurfaceHighest,
            title = { Text("Save As DXF") },
            text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true, label = { Text("Drawing Name") }) },
            confirmButton = {
                Button(onClick = { viewModel.saveDrawing(saveAsName = newName); showSaveAsDialog = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSaveAsDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun EditorRibbonContent(
    activeTab: String,
    state: EditorUiState,
    onSelectTool: (CadTool) -> Unit,
    onSave: () -> Unit,
    onSaveAs: () -> Unit,
    onExportSaf: () -> Unit,
    onOpenExportScreen: () -> Unit,
    onOpen3D: () -> Unit,
    onOpenLayers: () -> Unit,
    onOpenProperties: () -> Unit,
    onOpenMeasure: () -> Unit,
    onOpenToolsExtras: () -> Unit,
    onOpenHelp: () -> Unit,
    onZoomExtents: () -> Unit,
    onZoomBy: (Float) -> Unit,
    onDeleteSelected: () -> Unit,
    onQuickSelectAll: () -> Unit,
    onInsertBlock: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .background(CadSurfaceHigh)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (activeTab) {
            "File" -> {
                RibbonButton("Save", Icons.Outlined.Save, onClick = onSave)
                RibbonButton("Save As", Icons.Outlined.SaveAs, onClick = onSaveAs)
                RibbonButton("Export DXF", Icons.Outlined.FileDownload, onClick = onExportSaf)
                RibbonButton("PDF/Print", Icons.Outlined.PictureAsPdf, onClick = onOpenExportScreen)
                RibbonButton("3D Studio", Icons.Outlined.ViewInAr, onClick = onOpen3D)
                RibbonButton("SDK Info", Icons.Outlined.HelpOutline, onClick = onOpenHelp)
            }
            "Edit" -> {
                RibbonButton("Select", Icons.Outlined.NearMe, state.activeTool == CadTool.SELECT) { onSelectTool(CadTool.SELECT) }
                RibbonButton("Select All", Icons.Outlined.SelectAll, onClick = onQuickSelectAll)
                RibbonButton("Erase", Icons.Outlined.Delete, state.activeTool == CadTool.ERASE, tint = CadCoral) {
                    if (state.selectedIds.isNotEmpty()) onDeleteSelected() else onSelectTool(CadTool.ERASE)
                }
                RibbonButton("Props", Icons.Outlined.Tune, onClick = onOpenProperties)
            }
            "View" -> {
                RibbonButton("Extents", Icons.Outlined.FitScreen, onClick = onZoomExtents)
                RibbonButton("Zoom +", Icons.Outlined.ZoomIn) { onZoomBy(1.35f) }
                RibbonButton("Zoom −", Icons.Outlined.ZoomOut) { onZoomBy(0.74f) }
                RibbonButton("Pan", Icons.Outlined.PanTool, state.activeTool == CadTool.PAN) { onSelectTool(CadTool.PAN) }
                RibbonButton("3D View", Icons.Outlined.ViewInAr, onClick = onOpen3D)
                RibbonButton("Layers", Icons.Outlined.Layers, onClick = onOpenLayers)
            }
            "Insert" -> {
                state.document.blocks.forEach { blk ->
                    RibbonButton(blk.name.take(8), Icons.Outlined.Widgets) { onInsertBlock(blk.name) }
                }
                RibbonButton("Manage", Icons.Outlined.AddBox, onClick = onOpenToolsExtras)
            }
            "Draw" -> {
                listOf(
                    CadTool.LINE to Icons.Outlined.ShowChart,
                    CadTool.PLINE to Icons.Outlined.Timeline,
                    CadTool.CIRCLE to Icons.Outlined.Circle,
                    CadTool.ARC to Icons.Outlined.Architecture,
                    CadTool.RECTANGLE to Icons.Outlined.CropSquare,
                    CadTool.POLYGON to Icons.Outlined.Hexagon,
                    CadTool.ELLIPSE to Icons.Outlined.Lens,
                    CadTool.SPLINE to Icons.Outlined.Gesture,
                    CadTool.POINT to Icons.Outlined.FiberManualRecord,
                    CadTool.RAY to Icons.Outlined.ArrowRightAlt,
                    CadTool.XLINE to Icons.Outlined.HorizontalRule,
                    CadTool.DONUT to Icons.Outlined.DonutLarge,
                    CadTool.HATCH to Icons.Outlined.Texture,
                    CadTool.BOUNDARY to Icons.Outlined.BorderOuter
                ).forEach { (tool, icon) ->
                    RibbonButton(tool.label, icon, state.activeTool == tool) { onSelectTool(tool) }
                }
            }
            "Modify" -> {
                listOf(
                    CadTool.MOVE to Icons.Outlined.OpenWith,
                    CadTool.COPY to Icons.Outlined.ContentCopy,
                    CadTool.ROTATE to Icons.Outlined.RotateRight,
                    CadTool.MIRROR to Icons.Outlined.Flip,
                    CadTool.SCALE to Icons.Outlined.ZoomOutMap,
                    CadTool.STRETCH to Icons.Outlined.Expand,
                    CadTool.TRIM to Icons.Outlined.ContentCut,
                    CadTool.EXTEND to Icons.Outlined.ArrowOutward,
                    CadTool.OFFSET to Icons.Outlined.FilterNone,
                    CadTool.FILLET to Icons.Outlined.RoundedCorner,
                    CadTool.CHAMFER to Icons.Outlined.ChangeHistory,
                    CadTool.BREAK to Icons.Outlined.LinkOff,
                    CadTool.JOIN to Icons.Outlined.Link,
                    CadTool.EXPLODE to Icons.Outlined.Grain,
                    CadTool.ARRAY to Icons.Outlined.GridOn,
                    CadTool.ALIGN to Icons.Outlined.AlignHorizontalLeft,
                    CadTool.LENGTHEN to Icons.Outlined.Straighten,
                    CadTool.ERASE to Icons.Outlined.Delete
                ).forEach { (tool, icon) ->
                    RibbonButton(tool.label, icon, state.activeTool == tool) { onSelectTool(tool) }
                }
            }
            "Annotate" -> {
                listOf(
                    CadTool.DIM_LINEAR to Icons.Outlined.Straighten,
                    CadTool.DIM_ALIGNED to Icons.Outlined.SquareFoot,
                    CadTool.DIM_ANGULAR to Icons.Outlined.Architecture,
                    CadTool.DIM_RADIUS to Icons.Outlined.RadioButtonChecked,
                    CadTool.DIM_DIAMETER to Icons.Outlined.PanoramaFishEye,
                    CadTool.DIM_ARC to Icons.Outlined.Waves,
                    CadTool.DIM_ORDINATE to Icons.Outlined.PinDrop,
                    CadTool.DIM_BASELINE to Icons.Outlined.FormatLineSpacing,
                    CadTool.DIM_CONTINUE to Icons.Outlined.LinearScale,
                    CadTool.TEXT to Icons.Outlined.TextFields,
                    CadTool.MTEXT to Icons.Outlined.Notes,
                    CadTool.LEADER to Icons.Outlined.CallMade,
                    CadTool.MLEADER to Icons.Outlined.Comment
                ).forEach { (tool, icon) ->
                    RibbonButton(tool.label, icon, state.activeTool == tool) { onSelectTool(tool) }
                }
            }
            "Tools" -> {
                RibbonButton("Measure", Icons.Outlined.Straighten, onClick = onOpenMeasure)
                RibbonButton("Distance", Icons.Outlined.LinearScale, state.activeTool == CadTool.MEASURE_DIST) { onSelectTool(CadTool.MEASURE_DIST) }
                RibbonButton("Area", Icons.Outlined.Pentagon, state.activeTool == CadTool.MEASURE_AREA) { onSelectTool(CadTool.MEASURE_AREA) }
                RibbonButton("Angle", Icons.Outlined.Architecture, state.activeTool == CadTool.MEASURE_ANGLE) { onSelectTool(CadTool.MEASURE_ANGLE) }
                RibbonButton("Coords", Icons.Outlined.MyLocation, state.activeTool == CadTool.MEASURE_COORD) { onSelectTool(CadTool.MEASURE_COORD) }
                RibbonButton("Blocks", Icons.Outlined.Widgets, onClick = onOpenToolsExtras)
                RibbonButton("Properties", Icons.Outlined.Tune, onClick = onOpenProperties)
                RibbonButton("3D Mode", Icons.Outlined.ViewInAr, onClick = onOpen3D)
            }
        }
    }
}

@Composable
private fun RibbonButton(
    label: String,
    icon: ImageVector,
    selected: Boolean = false,
    tint: Color = if (selected) CadCyan else CadTextPrimary,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) CadCyanContainer else CadSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .height(48.dp)
            .widthIn(min = 56.dp)
            .border(1.dp, if (selected) CadCyan else CadBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("tool_${label.lowercase().replace(" ", "_")}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) CadCyan else CadTextSecondary, maxLines = 1)
        }
    }
}

@Composable
private fun StatusTogglePill(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Surface(
        color = if (active) activeColor.copy(alpha = 0.18f) else CadSurfaceHigh,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .border(1.dp, if (active) activeColor.copy(alpha = 0.7f) else CadBorder, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) activeColor else CadTextTertiary
        )
    }
}
