package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dwgpro.engine.DwgEngineDiagnostics
import com.dwgpro.engine.DwgEngineManager
import com.dwgpro.engine.DwgErrorHandler
import com.example.cad.command.*
import com.example.cad.engine.*
import com.example.cad.io.DwgLoadProgress
import com.example.cad.io.LibreDwgNativeBridge
import com.example.cad.model.*
import com.example.data.DrawingRepository
import com.example.data.SettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

data class ViewportState(
    val panX: Double = 0.0,
    val panY: Double = 0.0,
    val zoom: Float = 1.4f // pixels per world unit
)

data class MeasurementResult(
    val title: String,
    val primaryValue: String,
    val details: String
)

data class PendingTextPrompt(
    val position: Vec2,
    val isMultiline: Boolean = false,
    val isLeader: Boolean = false,
    val leaderPoints: List<Vec2> = emptyList()
)

enum class SpecialCommandMode {
    NONE,
    ZOOM_WINDOW,
    MEASURE_RADIUS,
    MEASURE_DIAMETER
}

data class EditorUiState(
    val document: CadDocument = CadDocument(id = "empty", name = "Untitled"),
    val isLoading: Boolean = true,
    val activeTool: CadTool = CadTool.SELECT,
    val selectedIds: Set<String> = emptySet(),
    val pendingPoints: List<Vec2> = emptyList(),
    val cursorWorld: Vec2 = Vec2(0.0, 0.0),
    val activeOsnap: OsnapResult? = null,
    val viewport: ViewportState = ViewportState(),
    val gridVisible: Boolean = true,
    val snapConfig: SnapConfig = SnapConfig(),
    val dynamicInput: Boolean = true,
    val showLineWeights: Boolean = true,
    val crosshairFullScreen: Boolean = false,
    val polygonSides: Int = 6,
    val filletRadius: Double = 12.0,
    val chamferDist: Double = 12.0,
    val offsetDist: Double = 15.0,
    val hatchPattern: HatchPattern = HatchPattern.ANSI31,
    val commandHistory: List<String> = listOf("Ram Drawing ready. Tap COMMAND or type alias."),
    val lastMeasurement: MeasurementResult? = null,
    val pendingTextPrompt: PendingTextPrompt? = null,
    val pendingFirstEntityId: String? = null, // for Fillet / Chamfer two-pick
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isDirty: Boolean = false,
    val toastMessage: String? = null,
    val activeMenuTab: String = "Draw",
    val activeBlockToInsert: String = "HEX_BOLT",
    val measurementHistory: List<MeasurementResult> = emptyList(),
    val solids3D: List<Solid3DEntity> = emptyList(),
    val selected3DSolidId: String? = null,
    // Upgraded Command System & LINE Numeric Input State
    val commandState: CommandState = CommandState.Idle,
    val activeCommandName: String? = null,
    val lineInputState: LineInputState = LineInputState(),
    val previewEndPoint: Vec2? = null,
    val lineSegmentCount: Int = 0,
    val structuredHistory: List<CommandHistoryEntry> = emptyList(),
    val favoriteCommandIds: Set<String> = emptySet(),
    val recentCommandIds: List<String> = emptyList(),
    val lastCommandId: String? = null,
    val specialMode: SpecialCommandMode = SpecialCommandMode.NONE,
    val openLayersRequestId: Int = 0,
    val dwgPreviewBitmap: android.graphics.Bitmap? = null,
    val shapeInputState: ShapeInputState = ShapeInputState(),
    val loadProgress: DwgLoadProgress? = null,
    val isConvertingDwg: Boolean = false,
    val showDwgUnderlay: Boolean = true,
    val showDwgBanner: Boolean = true,
    val dwgConverterUrl: String = "",
    val showConverterDialog: Boolean = false,
    val dwgEngineDiagnostics: DwgEngineDiagnostics = DwgEngineManager.currentDiagnostics()
)

class CadEditorViewModel(
    private val drawingRepo: DrawingRepository,
    private val settingsRepo: SettingsRepository
) : ViewModel() {

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val undoStack = ArrayDeque<CadDocument>()
    private val redoStack = ArrayDeque<CadDocument>()
    private val maxHistory = 60

    val commandManager = CommandManager()
    private var activeLineCommand: LineCommand? = null
    private var hasHydratedCommandPrefs = false

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { s ->
                if (!hasHydratedCommandPrefs) {
                    hasHydratedCommandPrefs = true
                    commandManager.history.hydrate(s.recentCommandIds, s.favoriteCommandIds)
                }
                commandManager.drawingInput.inputController.setUnit(s.defaultUnit)
                _state.update { st ->
                    st.copy(
                        gridVisible = s.gridVisible,
                        snapConfig = st.snapConfig.copy(
                            osnapEnabled = s.osnapEnabled,
                            gridSnapEnabled = s.gridSnapEnabled,
                            gridSpacing = s.gridSpacing,
                            orthoEnabled = s.orthoEnabled,
                            polarEnabled = s.polarEnabled,
                            polarAngleDeg = s.polarAngleDeg
                        ),
                        dynamicInput = s.dynamicInput,
                        showLineWeights = s.showLineWeights,
                        crosshairFullScreen = s.crosshairFullScreen,
                        filletRadius = s.defaultFilletRadius,
                        offsetDist = s.defaultOffsetDist,
                        favoriteCommandIds = commandManager.history.favoriteCommandIds,
                        recentCommandIds = commandManager.history.recentCommandIds,
                        dwgConverterUrl = s.dwgConverterUrl
                    )
                }
            }
        }
        // Periodic autosave recovery snapshot
        viewModelScope.launch {
            while (true) {
                delay(45_000L)
                val st = _state.value
                if (st.isDirty && !st.document.isReadOnlyDwgStub && st.document.id != "empty") {
                    drawingRepo.writeAutosave(st.document)
                }
            }
        }
    }

    fun openDocument(id: String, viewportWidthPx: Float = 1080f, viewportHeightPx: Float = 1600f) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = true,
                    loadProgress = DwgLoadProgress("Opening drawing", 0.08f),
                    dwgPreviewBitmap = null,
                    showDwgBanner = true
                )
            }
            val loaded = drawingRepo.loadDocument(id) { prog ->
                _state.update { it.copy(loadProgress = prog) }
            } ?: drawingRepo.createNewDrawing("Drawing_1", CadUnit.MM)

            val previewBmp = if (loaded.dwgHeaderInfo != null && loaded.entities.isEmpty()) {
                drawingRepo.loadDwgPreview(loaded.id)
            } else null

            undoStack.clear()
            redoStack.clear()
            val solids = Cad3DEngine.convertEntitiesToSolids(loaded)
            _state.update {
                it.copy(
                    document = loaded,
                    dwgPreviewBitmap = previewBmp,
                    showDwgUnderlay = previewBmp != null,
                    showDwgBanner = loaded.dwgHeaderInfo?.needsDwgConversion == true,
                    isLoading = false,
                    loadProgress = null,
                    selectedIds = emptySet(),
                    pendingPoints = emptyList(),
                    pendingFirstEntityId = null,
                    lastMeasurement = null,
                    shapeInputState = ShapeInputController.reset(CadTool.SELECT, null, it.polygonSides, loaded.unit),
                    canUndo = false,
                    canRedo = false,
                    isDirty = false,
                    solids3D = solids,
                    dwgEngineDiagnostics = DwgEngineManager.currentDiagnostics(),
                    commandHistory = listOf(
                        "Opened '${loaded.name}' (${loaded.fileFormat}) — ${loaded.entities.size} entities, ${loaded.layers.size} layers"
                    )
                )
            }
            zoomExtents(viewportWidthPx, viewportHeightPx)
        }
    }

    fun importAndOpenDxf(uri: Uri, viewportWidthPx: Float = 1080f, viewportHeightPx: Float = 1600f) {
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isLoading = true,
                    loadProgress = DwgLoadProgress("Importing drawing", 0.05f),
                    showDwgBanner = true
                )
            }
            val res = drawingRepo.importFromUri(uri) { prog ->
                _state.update { it.copy(loadProgress = prog) }
            }
            res.onSuccess { doc ->
                val previewBmp = if (doc.dwgHeaderInfo != null && doc.entities.isEmpty()) {
                    drawingRepo.loadDwgPreview(doc.id)
                } else null
                undoStack.clear()
                redoStack.clear()
                val solids = Cad3DEngine.convertEntitiesToSolids(doc)
                _state.update {
                    it.copy(
                        document = doc,
                        dwgPreviewBitmap = previewBmp,
                        showDwgUnderlay = previewBmp != null,
                        showDwgBanner = doc.dwgHeaderInfo?.needsDwgConversion == true,
                        isLoading = false,
                        loadProgress = null,
                        selectedIds = emptySet(),
                        pendingPoints = emptyList(),
                        pendingFirstEntityId = null,
                        lastMeasurement = null,
                        shapeInputState = ShapeInputController.reset(CadTool.SELECT, null, it.polygonSides, doc.unit),
                        canUndo = false,
                        canRedo = false,
                        isDirty = false,
                        solids3D = solids,
                        toastMessage = when {
                            doc.dwgHeaderInfo?.needsDwgConversion == true ->
                                "Opened ${doc.name}.dwg — trace over preview or tap Convert & Open (Auto-DXF)"
                            else ->
                                "Opened ${doc.name} (${doc.entities.size} entities)"
                        },
                        commandHistory = listOf("Imported '${doc.name}' (${doc.fileFormat})")
                    )
                }
                zoomExtents(viewportWidthPx, viewportHeightPx)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        loadProgress = null,
                        toastMessage = "Could not open file: ${err.message}"
                    )
                }
            }
        }
    }

    fun convertCurrentDwgToDxf(
        viewW: Float = 1080f,
        viewH: Float = 1600f,
        overrideUrl: String? = null
    ) {
        val st = _state.value
        val targetUrl = (overrideUrl ?: st.dwgConverterUrl).trim()
        if (!LibreDwgNativeBridge.isNativeAvailable && targetUrl.isEmpty()) {
            _state.update { it.copy(showConverterDialog = true) }
            return
        }
        viewModelScope.launch {
            if (overrideUrl != null) {
                settingsRepo.update { it.copy(dwgConverterUrl = targetUrl) }
            }
            _state.update {
                it.copy(
                    isConvertingDwg = true,
                    showConverterDialog = false,
                    dwgConverterUrl = targetUrl,
                    loadProgress = DwgLoadProgress("Preparing Auto-DXF conversion", 0.04f, st.document.name)
                )
            }
            val res = drawingRepo.convertDwgToDxfAndSave(st.document, targetUrl) { prog ->
                _state.update { it.copy(loadProgress = prog) }
            }
            res.onSuccess { convertedDoc ->
                undoStack.clear()
                redoStack.clear()
                val solids = Cad3DEngine.convertEntitiesToSolids(convertedDoc)
                _state.update {
                    it.copy(
                        document = convertedDoc,
                        isConvertingDwg = false,
                        loadProgress = null,
                        showDwgBanner = false,
                        showDwgUnderlay = false,
                        canUndo = false,
                        canRedo = false,
                        isDirty = false,
                        solids3D = solids,
                        toastMessage = "Converted ${convertedDoc.name} to editable DXF (${convertedDoc.entities.size} entities)",
                        commandHistory = (it.commandHistory + "Auto-DXF converted: ${convertedDoc.entities.size} entities").takeLast(30)
                    )
                }
                zoomExtents(viewW, viewH)
            }.onFailure { err ->
                val engineNote = DwgEngineManager.currentDiagnostics().lastError
                    ?.let { " • ${DwgErrorHandler.userFriendlyMessage(it)}" }
                    .orEmpty()
                _state.update {
                    it.copy(
                        isConvertingDwg = false,
                        loadProgress = null,
                        dwgEngineDiagnostics = DwgEngineManager.currentDiagnostics(),
                        toastMessage = "Auto-DXF failed: ${err.message}$engineNote"
                    )
                }
            }
        }
    }

    fun toggleDwgUnderlay() {
        _state.update { it.copy(showDwgUnderlay = !it.showDwgUnderlay) }
    }

    fun dismissDwgBanner() {
        _state.update { it.copy(showDwgBanner = false) }
    }

    fun openConverterDialog() {
        _state.update { it.copy(showConverterDialog = true) }
    }

    fun dismissConverterDialog() {
        _state.update { it.copy(showConverterDialog = false) }
    }

    fun log(msg: String) {
        _state.update { st ->
            st.copy(commandHistory = (st.commandHistory + msg).takeLast(30))
        }
    }

    fun clearToast() { _state.update { it.copy(toastMessage = null) } }
    fun setMenuTab(tab: String) {
        _state.update { st ->
            st.copy(
                activeMenuTab = tab,
                lastMeasurement = null,
                shapeInputState = if (tab != "Draw") {
                    ShapeInputController.reset(CadTool.SELECT, null, st.polygonSides, st.document.unit)
                } else {
                    st.shapeInputState
                }
            )
        }
    }
    fun dismissTextPrompt() { _state.update { it.copy(pendingTextPrompt = null, pendingPoints = emptyList()) } }

    fun selectTool(tool: CadTool) {
        if (tool == CadTool.LINE) {
            activateLineCommand()
            return
        }
        activeLineCommand?.cancel()
        activeLineCommand = null
        commandManager.cancelActive()
        val desc = CommandRegistry.allCommands.firstOrNull { it.tool == tool }
        if (desc != null) {
            commandManager.startDescriptor(
                descriptor = desc,
                initialPrompt = tool.promptHint,
                recordInHistory = tool != CadTool.SELECT
            )
            persistRecentCommands()
        }
        _state.update {
            it.copy(
                activeTool = tool,
                specialMode = SpecialCommandMode.NONE,
                pendingPoints = emptyList(),
                pendingFirstEntityId = null,
                previewEndPoint = null,
                lineSegmentCount = 0,
                lastMeasurement = null,
                shapeInputState = ShapeInputController.reset(
                    tool = tool,
                    anchor = null,
                    polygonSides = it.polygonSides,
                    unit = it.document.unit
                ),
                commandState = if (desc != null) CommandState.WaitingFirstPoint(tool.promptHint) else CommandState.Idle,
                activeCommandName = desc?.name ?: if (tool != CadTool.SELECT) tool.command else null,
                structuredHistory = commandManager.history.entries,
                recentCommandIds = commandManager.history.recentCommandIds,
                lastCommandId = commandManager.lastExecutedCommandId,
                commandHistory = (it.commandHistory + "Command: ${tool.command} — ${tool.promptHint}").takeLast(30)
            )
        }
    }

    fun executeCommandDescriptor(
        descriptor: CadCommandDescriptor,
        viewW: Float = 1080f,
        viewH: Float = 1600f
    ) {
        when (descriptor.actionType) {
            CommandActionType.TOOL -> {
                val tool = descriptor.tool ?: return
                selectTool(tool)
            }
            CommandActionType.ZOOM_IN -> {
                zoomAround(1.35f, viewW * 0.5f, viewH * 0.5f, viewW, viewH)
                recordSimpleCommand(descriptor, "Zoomed in 135%")
            }
            CommandActionType.ZOOM_EXTENTS -> {
                zoomExtents(viewW, viewH)
                recordSimpleCommand(descriptor, "Fitted all entities in view")
            }
            CommandActionType.ZOOM_WINDOW -> {
                activeLineCommand?.cancel()
                activeLineCommand = null
                commandManager.startDescriptor(descriptor, initialPrompt = "Specify first corner of zoom window")
                persistRecentCommands()
                _state.update {
                    it.copy(
                        specialMode = SpecialCommandMode.ZOOM_WINDOW,
                        activeTool = CadTool.SELECT,
                        pendingPoints = emptyList(),
                        previewEndPoint = null,
                        lastMeasurement = null,
                        shapeInputState = ShapeInputController.reset(CadTool.SELECT, null, it.polygonSides, it.document.unit),
                        commandState = CommandState.WaitingFirstPoint("Specify first corner of zoom window"),
                        activeCommandName = descriptor.name,
                        structuredHistory = commandManager.history.entries,
                        recentCommandIds = commandManager.history.recentCommandIds,
                        lastCommandId = commandManager.lastExecutedCommandId
                    )
                }
                log("ZOOM WINDOW: tap 2 opposite corners")
            }
            CommandActionType.REGEN -> {
                val solids = Cad3DEngine.convertEntitiesToSolids(_state.value.document)
                _state.update { it.copy(solids3D = solids, toastMessage = "REGEN complete (${it.document.entities.size} entities)") }
                recordSimpleCommand(descriptor, "Regenerated ${_state.value.document.entities.size} entities")
            }
            CommandActionType.LAYER_DIALOG -> {
                _state.update { it.copy(openLayersRequestId = it.openLayersRequestId + 1) }
                recordSimpleCommand(descriptor, "Opened Layer Manager")
            }
            CommandActionType.LAYER_ON -> {
                val doc = _state.value.document
                pushDocument(doc.copy(layers = doc.layers.map { it.copy(isVisible = true, isFrozen = false) }), "LAYER ON: all layers visible")
                recordSimpleCommand(descriptor, "Turned all layers ON")
            }
            CommandActionType.LAYER_OFF -> {
                val doc = _state.value.document
                val cur = doc.currentLayerName
                pushDocument(doc.copy(layers = doc.layers.map { if (it.name == cur) it.copy(isVisible = false) else it }), "LAYER OFF: hid '$cur'")
                recordSimpleCommand(descriptor, "Turned layer '$cur' OFF")
            }
            CommandActionType.LAYER_LOCK -> {
                val doc = _state.value.document
                val cur = doc.currentLayerName
                pushDocument(doc.copy(layers = doc.layers.map { if (it.name == cur) it.copy(isLocked = true) else it }), "LAYER LOCK: locked '$cur'")
                recordSimpleCommand(descriptor, "Locked layer '$cur'")
            }
            CommandActionType.LAYER_UNLOCK -> {
                val doc = _state.value.document
                pushDocument(doc.copy(layers = doc.layers.map { it.copy(isLocked = false) }), "LAYER UNLOCK: all layers unlocked")
                recordSimpleCommand(descriptor, "Unlocked all layers")
            }
            CommandActionType.MEASURE_RADIUS, CommandActionType.MEASURE_DIAMETER -> {
                activeLineCommand?.cancel()
                activeLineCommand = null
                val mode = if (descriptor.actionType == CommandActionType.MEASURE_RADIUS) {
                    SpecialCommandMode.MEASURE_RADIUS
                } else {
                    SpecialCommandMode.MEASURE_DIAMETER
                }
                val prompt = "Tap a circle or arc to measure ${descriptor.name.lowercase()}"
                commandManager.startDescriptor(descriptor, initialPrompt = prompt)
                persistRecentCommands()
                _state.update {
                    it.copy(
                        specialMode = mode,
                        activeTool = CadTool.SELECT,
                        pendingPoints = emptyList(),
                        lastMeasurement = null,
                        shapeInputState = ShapeInputController.reset(CadTool.SELECT, null, it.polygonSides, it.document.unit),
                        commandState = CommandState.WaitingFirstPoint(prompt),
                        activeCommandName = descriptor.name,
                        structuredHistory = commandManager.history.entries,
                        recentCommandIds = commandManager.history.recentCommandIds,
                        lastCommandId = commandManager.lastExecutedCommandId
                    )
                }
                log(prompt)
            }
        }
    }

    private fun recordSimpleCommand(descriptor: CadCommandDescriptor, summary: String) {
        commandManager.recordOperation(descriptor.id, descriptor.name, summary, canRepeat = true)
        persistRecentCommands()
        _state.update {
            it.copy(
                structuredHistory = commandManager.history.entries,
                recentCommandIds = commandManager.history.recentCommandIds,
                lastCommandId = commandManager.lastExecutedCommandId,
                commandHistory = (it.commandHistory + "${descriptor.name}: $summary").takeLast(30)
            )
        }
    }

    fun activateLineCommand() {
        val doc = _state.value.document
        val lineDesc = CommandRegistry.findById("LINE")!!
        val lineCmd = LineCommand(
            layerNameProvider = { _state.value.document.currentLayerName },
            onCommitLine = { entity ->
                val curDoc = _state.value.document
                val len = entity.start.distanceTo(entity.end)
                val (_, ang) = CommandInputController.polarFromPoints(entity.start, entity.end)
                val summary = "LINE L=${CommandInputController.formatNumber(len)} ${curDoc.unit.symbol} ∠${CommandInputController.formatNumber(ang)}°"
                pushDocument(curDoc.copy(entities = curDoc.entities + entity), summary)
                commandManager.recordOperation("LINE", "LINE", summary, canRepeat = true)
                _state.update {
                    it.copy(
                        structuredHistory = commandManager.history.entries,
                        lastCommandId = commandManager.lastExecutedCommandId
                    )
                }
            },
            onUndoLastSegment = {
                undo()
            },
            onStateChanged = { nextState ->
                commandManager.updateState(nextState)
                val anchor = (nextState as? CommandState.WaitingNextPoint)?.anchor
                val inputSt = commandManager.drawingInput.inputController.setStartPoint(anchor)
                _state.update {
                    it.copy(
                        commandState = nextState,
                        pendingPoints = if (anchor != null) listOf(anchor) else emptyList(),
                        lineInputState = inputSt,
                        previewEndPoint = inputSt.previewEndPoint,
                        lineSegmentCount = (nextState as? CommandState.WaitingNextPoint)?.segmentCount ?: 0
                    )
                }
            },
            onComplete = { summary ->
                commandManager.recordOperation("LINE", "LINE", summary, canRepeat = true)
                log(summary)
                _state.update {
                    it.copy(
                        activeTool = CadTool.SELECT,
                        activeCommandName = null,
                        commandState = CommandState.Idle,
                        pendingPoints = emptyList(),
                        previewEndPoint = null,
                        lineSegmentCount = 0,
                        structuredHistory = commandManager.history.entries,
                        lastCommandId = commandManager.lastExecutedCommandId
                    )
                }
            }
        )
        activeLineCommand = lineCmd
        commandManager.drawingInput.inputController.reset(startPoint = null, unit = doc.unit, keepExpanded = true)
        commandManager.startDescriptor(lineDesc, lineCmd, recordInHistory = true)
        persistRecentCommands()
        _state.update {
            it.copy(
                activeTool = CadTool.LINE,
                specialMode = SpecialCommandMode.NONE,
                activeCommandName = "LINE",
                commandState = lineCmd.state,
                pendingPoints = emptyList(),
                pendingFirstEntityId = null,
                lastMeasurement = null,
                shapeInputState = ShapeInputController.reset(CadTool.LINE, null, it.polygonSides, it.document.unit),
                lineInputState = commandManager.drawingInput.inputController.state,
                previewEndPoint = null,
                lineSegmentCount = 0,
                structuredHistory = commandManager.history.entries,
                recentCommandIds = commandManager.history.recentCommandIds,
                lastCommandId = commandManager.lastExecutedCommandId,
                commandHistory = (it.commandHistory + "Command: LINE — Specify first point").takeLast(30)
            )
        }
    }

    // Numeric Keypad & Dynamic Input Handlers for LINE
    fun onLineFieldSelected(field: NumericInputField) {
        val next = commandManager.drawingInput.inputController.selectField(field)
        syncLineInputState(next)
    }

    fun onLineFieldTextChanged(field: NumericInputField, text: String) {
        val next = commandManager.drawingInput.inputController.setFieldText(field, text)
        syncLineInputState(next)
    }

    fun onLineKeypadDigit(digit: Char) {
        val next = commandManager.drawingInput.inputController.appendDigit(digit)
        syncLineInputState(next)
    }

    fun onLineKeypadDecimal() {
        val next = commandManager.drawingInput.inputController.appendDecimal()
        syncLineInputState(next)
    }

    fun onLineKeypadMinus() {
        val next = commandManager.drawingInput.inputController.appendMinusOrToggleSign()
        syncLineInputState(next)
    }

    fun onLineKeypadBackspace() {
        val next = commandManager.drawingInput.inputController.backspace()
        syncLineInputState(next)
    }

    fun onLineToggleKeypadExpanded() {
        val next = commandManager.drawingInput.inputController.toggleKeypad()
        syncLineInputState(next)
    }

    fun onLineReverseDirection() {
        val next = commandManager.drawingInput.inputController.reverseDirection()
        syncLineInputState(next)
    }

    fun onLineConfirmInput() {
        val lineCmd = activeLineCommand ?: run {
            activateLineCommand()
            return
        }
        val (target, error) = commandManager.drawingInput.onResolveConfirmPoint(_state.value.cursorWorld)
        if (error != null || target == null) {
            val errState = commandManager.drawingInput.inputController.state.copy(validationError = error ?: "Invalid input")
            _state.update { it.copy(lineInputState = errState) }
            return
        }
        if (_state.value.document.isReadOnlyDwgStub) {
            _state.update { it.copy(toastMessage = "DWG inspection mode — Save/Convert to DXF for editing") }
            return
        }
        if (lineCmd.submitPoint(target)) {
            _state.update { it.copy(cursorWorld = target) }
        }
    }

    fun onLineUndoLastSegment() {
        val lineCmd = activeLineCommand ?: return
        lineCmd.undoLastSegment()
    }

    private fun syncLineInputState(next: LineInputState) {
        _state.update {
            it.copy(
                lineInputState = next,
                previewEndPoint = next.previewEndPoint
            )
        }
    }

    // Dynamic Shape Dimension Input Handlers (all Draw tools except LINE)
    fun onShapeFieldChanged(field: ShapeField, raw: String) {
        _state.update { st ->
            val updated = ShapeInputController.updateField(st.shapeInputState, field, raw)
            val nextSides = if (field == ShapeField.SIDES) {
                updated.sidesText.toIntOrNull()?.coerceIn(3, 24) ?: st.polygonSides
            } else {
                st.polygonSides
            }
            st.copy(
                shapeInputState = updated,
                polygonSides = nextSides
            )
        }
    }

    fun onShapeUnlockAll() {
        _state.update { st ->
            val unlocked = ShapeInputController.unlockAll(st.shapeInputState)
            val synced = ShapeInputController.syncFromCursor(
                current = unlocked,
                tool = st.activeTool,
                anchor = st.pendingPoints.lastOrNull(),
                cursor = st.cursorWorld,
                polygonSides = st.polygonSides,
                unit = st.document.unit
            )
            st.copy(shapeInputState = synced)
        }
    }

    fun onApplyShapeInput() {
        val st = _state.value
        val doc = st.document
        if (doc.isReadOnlyDwgStub) {
            _state.update { it.copy(toastMessage = "DWG inspection mode — Save/Convert to DXF for editing") }
            return
        }
        val tool = st.activeTool
        val pts = st.pendingPoints
        val layer = doc.currentLayerName
        val sState = st.shapeInputState

        if (tool == CadTool.POINT) {
            val target = ShapeInputController.resolveTargetPoint(sState, null, st.cursorWorld)
            pushDocument(doc.copy(entities = doc.entities + PointEntity(layerName = layer, position = target)), "POINT ${fmt(target)}")
            _state.update {
                it.copy(shapeInputState = ShapeInputController.reset(tool, null, it.polygonSides, doc.unit))
            }
            return
        }

        if (pts.isEmpty()) {
            val firstPt = ShapeInputController.resolveTargetPoint(sState, null, st.cursorWorld)
            _state.update {
                it.copy(
                    pendingPoints = listOf(firstPt),
                    shapeInputState = ShapeInputController.syncFromCursor(
                        current = it.shapeInputState.copy(
                            anchor = firstPt,
                            lockedFields = it.shapeInputState.lockedFields - ShapeField.X - ShapeField.Y
                        ),
                        tool = tool,
                        anchor = firstPt,
                        cursor = firstPt,
                        polygonSides = it.polygonSides,
                        unit = doc.unit
                    )
                )
            }
            return
        }

        when (tool) {
            CadTool.RECTANGLE -> {
                val spec = ShapeInputController.resolveRectangleParams(sState, pts[0], st.cursorWorld)
                if (spec.width < 1e-3 || spec.height < 1e-3) {
                    _state.update { it.copy(shapeInputState = sState.copy(validationError = "Width and height must be > 0")) }
                    return
                }
                val e = PolylineEntity(layerName = layer, vertices = spec.vertices, isClosed = true)
                pushDocument(
                    doc.copy(entities = doc.entities + e),
                    "RECTANGLE ${"%.1f".format(spec.width)}×${"%.1f".format(spec.height)} ∠${"%.1f".format(spec.angleDeg)}°"
                )
                resetPendingShapeState(tool, doc.unit)
            }
            CadTool.HATCH -> {
                val spec = ShapeInputController.resolveRectangleParams(sState, pts[0], st.cursorWorld)
                if (spec.width < 1e-3 || spec.height < 1e-3) {
                    _state.update { it.copy(shapeInputState = sState.copy(validationError = "Width and height must be > 0")) }
                    return
                }
                val h = HatchEntity(layerName = "HATCH", boundary = spec.vertices, pattern = st.hatchPattern)
                pushDocument(doc.copy(entities = doc.entities + h), "HATCH (${st.hatchPattern.label}) ${"%.1f".format(spec.width)}×${"%.1f".format(spec.height)}")
                resetPendingShapeState(tool, doc.unit)
            }
            CadTool.CIRCLE -> {
                val (r, ang) = ShapeInputController.resolveCircle(sState, pts[0], st.cursorWorld)
                if (r < 1e-3) {
                    _state.update { it.copy(shapeInputState = sState.copy(validationError = "Radius must be > 0")) }
                    return
                }
                val e = CircleEntity(layerName = layer, center = pts[0], radius = r)
                pushDocument(doc.copy(entities = doc.entities + e), "CIRCLE R=${"%.2f".format(r)} (Ø${"%.2f".format(r * 2)}) ∠${"%.1f".format(ang)}°")
                resetPendingShapeState(tool, doc.unit)
            }
            CadTool.POLYGON -> {
                val spec = ShapeInputController.resolvePolygon(sState, pts[0], st.cursorWorld, st.polygonSides)
                if (spec.radius < 1e-3) {
                    _state.update { it.copy(shapeInputState = sState.copy(validationError = "Radius must be > 0")) }
                    return
                }
                val e = PolylineEntity(layerName = layer, vertices = spec.vertices, isClosed = true)
                pushDocument(doc.copy(entities = doc.entities + e), "POLYGON ${spec.sides}-sided R=${"%.1f".format(spec.radius)} ∠${"%.1f".format(spec.angleDeg)}°")
                resetPendingShapeState(tool, doc.unit)
            }
            CadTool.ELLIPSE -> {
                val spec = ShapeInputController.resolveEllipse(sState, pts[0], st.cursorWorld)
                if (spec.radiusX < 1e-3 || spec.radiusY < 1e-3) {
                    _state.update { it.copy(shapeInputState = sState.copy(validationError = "Major & Minor radii must be > 0")) }
                    return
                }
                val e = EllipseEntity(layerName = layer, center = pts[0], radiusX = spec.radiusX, radiusY = spec.radiusY, rotationDeg = spec.rotationDeg)
                pushDocument(doc.copy(entities = doc.entities + e), "ELLIPSE Rx=${"%.1f".format(spec.radiusX)} Ry=${"%.1f".format(spec.radiusY)} ∠${"%.1f".format(spec.rotationDeg)}°")
                resetPendingShapeState(tool, doc.unit)
            }
            CadTool.DONUT -> {
                val spec = ShapeInputController.resolveDonut(sState, pts[0], st.cursorWorld)
                if (!spec.isValid) {
                    _state.update { it.copy(shapeInputState = sState.copy(validationError = "Inner must be smaller than outer")) }
                    return
                }
                val e = DonutEntity(layerName = layer, center = pts[0], innerRadius = spec.innerRadius, outerRadius = spec.outerRadius)
                pushDocument(doc.copy(entities = doc.entities + e), "DONUT ID=${"%.1f".format(spec.innerRadius * 2)} OD=${"%.1f".format(spec.outerRadius * 2)}")
                resetPendingShapeState(tool, doc.unit)
            }
            CadTool.RAY, CadTool.XLINE -> {
                val target = ShapeInputController.resolveTargetPoint(sState, pts[0], st.cursorWorld)
                val dir = (target - pts[0]).normalized()
                if (dir.length() < 0.5) {
                    _state.update { it.copy(shapeInputState = sState.copy(validationError = "Specify a direction length > 0")) }
                    return
                }
                val e = RayEntity(layerName = layer, origin = pts[0], direction = dir, isInfiniteBothWays = tool == CadTool.XLINE)
                pushDocument(doc.copy(entities = doc.entities + e), "${tool.command} ∠${sState.angleText}° created")
                resetPendingShapeState(tool, doc.unit)
            }
            CadTool.ARC -> {
                val target = ShapeInputController.resolveTargetPoint(sState, pts.last(), st.cursorWorld)
                if (pts.size < 2) {
                    _state.update {
                        it.copy(
                            pendingPoints = pts + target,
                            shapeInputState = ShapeInputController.reset(tool, target, it.polygonSides, doc.unit)
                        )
                    }
                } else {
                    val arc = CadGeometry.arcFromThreePoints(pts[0], pts[1], target)
                    if (arc != null) {
                        pushDocument(doc.copy(entities = doc.entities + arc.copy(layerName = layer)), "ARC R=${"%.2f".format(arc.radius)}")
                    } else log("ARC: points are collinear.")
                    resetPendingShapeState(tool, doc.unit)
                }
            }
            CadTool.PLINE, CadTool.SPLINE, CadTool.BOUNDARY -> {
                val target = ShapeInputController.resolveTargetPoint(sState, pts.last(), st.cursorWorld)
                _state.update {
                    it.copy(
                        pendingPoints = it.pendingPoints + target,
                        shapeInputState = ShapeInputController.reset(tool, target, it.polygonSides, doc.unit)
                    )
                }
            }
            else -> Unit
        }
    }

    private fun resetPendingShapeState(tool: CadTool, unit: CadUnit) {
        _state.update {
            it.copy(
                pendingPoints = emptyList(),
                lastMeasurement = null,
                shapeInputState = ShapeInputController.reset(tool, null, it.polygonSides, unit)
            )
        }
    }

    fun repeatLastCommand(viewW: Float = 1080f, viewH: Float = 1600f) {
        val last = commandManager.repeatLastDescriptor() ?: return
        executeCommandDescriptor(last, viewW, viewH)
    }

    fun repeatHistoryEntry(entry: CommandHistoryEntry, viewW: Float = 1080f, viewH: Float = 1600f) {
        val desc = CommandRegistry.findById(entry.commandId) ?: return
        executeCommandDescriptor(desc, viewW, viewH)
    }

    fun toggleFavoriteCommand(commandId: String) {
        commandManager.toggleFavorite(commandId)
        val favs = commandManager.history.favoriteCommandIds
        _state.update { it.copy(favoriteCommandIds = favs) }
        viewModelScope.launch {
            settingsRepo.update { it.copy(favoriteCommandIds = favs) }
        }
    }

    fun clearStructuredHistory() {
        commandManager.history.clear()
        _state.update {
            it.copy(
                structuredHistory = emptyList(),
                lastCommandId = null
            )
        }
    }

    private fun persistRecentCommands() {
        val recents = commandManager.history.recentCommandIds
        viewModelScope.launch {
            settingsRepo.update { it.copy(recentCommandIds = recents) }
        }
    }

    fun setViewport(vp: ViewportState) {
        _state.update { it.copy(viewport = vp) }
    }

    fun panByScreenDelta(dxPx: Float, dyPx: Float) {
        _state.update { st ->
            st.copy(
                viewport = st.viewport.copy(
                    panX = st.viewport.panX + dxPx,
                    panY = st.viewport.panY + dyPx
                )
            )
        }
    }

    fun zoomAround(scaleFactor: Float, focusX: Float, focusY: Float, viewW: Float, viewH: Float) {
        _state.update { st ->
            val vp = st.viewport
            val oldZoom = vp.zoom
            val newZoom = (oldZoom * scaleFactor).coerceIn(0.05f, 40f)
            val ratio = newZoom / oldZoom
            val cx = viewW * 0.5
            val cy = viewH * 0.5
            val newPanX = (focusX - cx) - ((focusX - cx) - vp.panX) * ratio
            val newPanY = (focusY - cy) - ((focusY - cy) - vp.panY) * ratio
            st.copy(viewport = vp.copy(panX = newPanX, panY = newPanY, zoom = newZoom))
        }
    }

    fun zoomExtents(viewW: Float, viewH: Float) {
        val doc = _state.value.document
        val b = CadGeometry.documentBounds(doc)
        if (b == null || b.width < 1e-3 && b.height < 1e-3) {
            _state.update { it.copy(viewport = ViewportState(0.0, 0.0, 1.5f)) }
            return
        }
        val pad = 0.80f
        val zx = (viewW * pad / b.width.coerceAtLeast(10.0)).toFloat()
        val zy = (viewH * pad / b.height.coerceAtLeast(10.0)).toFloat()
        val newZoom = minOf(zx, zy).coerceIn(0.08f, 18f)
        val bc = b.center
        val panX = -bc.x * newZoom
        val panY = bc.y * newZoom
        _state.update { it.copy(viewport = ViewportState(panX, panY, newZoom)) }
        log("ZOOM Extents")
    }

    fun updateCursor(rawWorld: Vec2, pickRadiusWorld: Double) {
        val st = _state.value
        val anchor = st.pendingPoints.lastOrNull()
        val update = commandManager.drawingInput.onCursorMove(
            rawWorld = rawWorld,
            anchor = anchor,
            doc = st.document,
            snapConfig = st.snapConfig,
            pickRadiusWorld = pickRadiusWorld,
            isLineCommandActive = st.activeTool == CadTool.LINE
        )
        val nextShapeInput = if (st.activeTool.category == ToolCategory.DRAW && st.activeTool != CadTool.LINE) {
            ShapeInputController.syncFromCursor(
                current = st.shapeInputState,
                tool = st.activeTool,
                anchor = anchor,
                cursor = update.snappedPoint,
                polygonSides = st.polygonSides,
                unit = st.document.unit
            )
        } else {
            st.shapeInputState
        }
        _state.update {
            it.copy(
                cursorWorld = update.snappedPoint,
                activeOsnap = update.osnapResult,
                previewEndPoint = update.previewEndPoint,
                lineInputState = if (st.activeTool == CadTool.LINE) update.lineInputState else it.lineInputState,
                shapeInputState = nextShapeInput
            )
        }
    }

    private fun pushDocument(next: CadDocument, logMsg: String? = null) {
        val current = _state.value.document
        undoStack.addLast(current)
        if (undoStack.size > maxHistory) undoStack.removeFirst()
        redoStack.clear()
        val solids = if (next.entities.any { it is Solid3DEntity }) {
            next.entities.filterIsInstance<Solid3DEntity>()
        } else {
            Cad3DEngine.convertEntitiesToSolids(next)
        }
        _state.update { st ->
            st.copy(
                document = next.copy(lastModified = System.currentTimeMillis()),
                canUndo = undoStack.isNotEmpty(),
                canRedo = false,
                isDirty = true,
                solids3D = solids,
                commandHistory = if (logMsg != null) (st.commandHistory + logMsg).takeLast(30) else st.commandHistory
            )
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) {
            log("Nothing to undo.")
            return
        }
        val prev = undoStack.removeLast()
        redoStack.addLast(_state.value.document)
        _state.update {
            it.copy(
                document = prev,
                selectedIds = emptySet(),
                pendingPoints = emptyList(),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isDirty = true,
                solids3D = Cad3DEngine.convertEntitiesToSolids(prev),
                commandHistory = (it.commandHistory + "UNDO").takeLast(30)
            )
        }
    }

    fun redo() {
        if (redoStack.isEmpty()) {
            log("Nothing to redo.")
            return
        }
        val next = redoStack.removeLast()
        undoStack.addLast(_state.value.document)
        _state.update {
            it.copy(
                document = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                isDirty = true,
                solids3D = Cad3DEngine.convertEntitiesToSolids(next),
                commandHistory = (it.commandHistory + "REDO").takeLast(30)
            )
        }
    }

    fun onCanvasTap(rawWorld: Vec2, pickRadiusWorld: Double, viewW: Float = 1080f, viewH: Float = 1600f) {
        val st = _state.value
        val doc = st.document
        val anchor = st.pendingPoints.lastOrNull()
        val (pt, osnap) = OsnapEngine.resolvePoint(rawWorld, anchor, doc, st.snapConfig, pickRadiusWorld)
        _state.update { it.copy(cursorWorld = pt, activeOsnap = osnap) }

        // Handle special non-CadTool interactive commands (ZOOM WINDOW, RADIUS, DIAMETER)
        when (st.specialMode) {
            SpecialCommandMode.ZOOM_WINDOW -> {
                if (st.pendingPoints.isEmpty()) {
                    val prompt = "Specify opposite corner of zoom window"
                    commandManager.updateState(CommandState.WaitingNextPoint(prompt, pt, 0))
                    _state.update {
                        it.copy(
                            pendingPoints = listOf(pt),
                            commandState = CommandState.WaitingNextPoint(prompt, pt, 0)
                        )
                    }
                } else {
                    val p1 = st.pendingPoints[0]
                    val minX = minOf(p1.x, pt.x)
                    val maxX = maxOf(p1.x, pt.x)
                    val minY = minOf(p1.y, pt.y)
                    val maxY = maxOf(p1.y, pt.y)
                    val bw = (maxX - minX).coerceAtLeast(10.0)
                    val bh = (maxY - minY).coerceAtLeast(10.0)
                    val zoom = minOf((viewW * 0.9f / bw).toFloat(), (viewH * 0.9f / bh).toFloat()).coerceIn(0.08f, 35f)
                    val center = Vec2((minX + maxX) * 0.5, (minY + maxY) * 0.5)
                    _state.update {
                        it.copy(
                            viewport = ViewportState(-center.x * zoom, center.y * zoom, zoom),
                            pendingPoints = emptyList(),
                            specialMode = SpecialCommandMode.NONE,
                            activeCommandName = null,
                            commandState = CommandState.Idle
                        )
                    }
                    commandManager.recordOperation("ZOOM_WINDOW", "ZOOM WINDOW", "Zoomed to window (${"%.0f".format(bw)}×${"%.0f".format(bh)})")
                    log("ZOOM WINDOW applied")
                }
                return
            }
            SpecialCommandMode.MEASURE_RADIUS, SpecialCommandMode.MEASURE_DIAMETER -> {
                val hit = findNearestEntity(rawWorld, pickRadiusWorld * 2.0)
                val isDia = st.specialMode == SpecialCommandMode.MEASURE_DIAMETER
                val radiusVal = when (hit) {
                    is CircleEntity -> hit.radius
                    is ArcEntity -> hit.radius
                    is DonutEntity -> hit.outerRadius
                    else -> null
                }
                if (radiusVal != null) {
                    val valOut = if (isDia) radiusVal * 2.0 else radiusVal
                    val label = if (isDia) "Diameter" else "Radius"
                    val prefix = if (isDia) "Ø" else "R"
                    val res = MeasurementResult(
                        title = label,
                        primaryValue = "$prefix ${"%.3f".format(valOut)} ${doc.unit.symbol}",
                        details = "Radius: ${"%.2f".format(radiusVal)} • Diameter: ${"%.2f".format(radiusVal * 2.0)}"
                    )
                    commandManager.recordOperation(if (isDia) "DIAMETER" else "RADIUS", label.uppercase(), res.primaryValue)
                    _state.update {
                        it.copy(
                            lastMeasurement = res,
                            measurementHistory = (listOf(res) + it.measurementHistory).take(12),
                            specialMode = SpecialCommandMode.NONE,
                            activeCommandName = null,
                            commandState = CommandState.Idle,
                            structuredHistory = commandManager.history.entries,
                            lastCommandId = commandManager.lastExecutedCommandId
                        )
                    }
                    log("$label = ${res.primaryValue}")
                } else {
                    log("Tap a circle, arc, or donut to measure.")
                }
                return
            }
            SpecialCommandMode.NONE -> Unit
        }

        if (doc.isReadOnlyDwgStub && st.activeTool != CadTool.SELECT && st.activeTool != CadTool.PAN && st.activeTool.category != ToolCategory.MEASURE) {
            _state.update { it.copy(toastMessage = "DWG inspection mode — Save/Convert to DXF for editing") }
            return
        }

        val layer = doc.currentLayerName
        val pts = st.pendingPoints

        when (st.activeTool) {
            CadTool.SELECT -> {
                val hit = findNearestEntity(rawWorld, pickRadiusWorld * 1.4)
                _state.update { s ->
                    if (hit == null) s.copy(selectedIds = emptySet())
                    else {
                        val nextSel = if (hit.id in s.selectedIds) s.selectedIds - hit.id else s.selectedIds + hit.id
                        s.copy(
                            selectedIds = nextSel,
                            commandHistory = (s.commandHistory + "Selected ${hit.typeLabel()} on layer ${hit.layerName}").takeLast(30)
                        )
                    }
                }
            }
            CadTool.PAN -> Unit

            // DRAW TOOLS
            CadTool.LINE -> {
                val lineCmd = activeLineCommand
                if (lineCmd != null) {
                    lineCmd.submitPoint(pt)
                } else {
                    activateLineCommand()
                    activeLineCommand?.submitPoint(pt)
                }
            }
            CadTool.PLINE, CadTool.SPLINE, CadTool.BOUNDARY -> {
                val target = if (pts.isEmpty()) pt else ShapeInputController.resolveTargetPoint(st.shapeInputState, pts.last(), pt)
                _state.update {
                    it.copy(
                        pendingPoints = it.pendingPoints + target,
                        lastMeasurement = null,
                        shapeInputState = ShapeInputController.reset(st.activeTool, target, it.polygonSides, doc.unit)
                    )
                }
            }
            CadTool.CIRCLE -> {
                if (pts.isEmpty()) {
                    _state.update {
                        it.copy(
                            pendingPoints = listOf(pt),
                            lastMeasurement = null,
                            shapeInputState = ShapeInputController.syncFromCursor(
                                ShapeInputController.reset(CadTool.CIRCLE, pt, it.polygonSides, doc.unit)
                                    .copy(lockedFields = it.shapeInputState.lockedFields, radiusText = it.shapeInputState.radiusText, diameterText = it.shapeInputState.diameterText, angleText = it.shapeInputState.angleText),
                                CadTool.CIRCLE, pt, pt, it.polygonSides, doc.unit
                            )
                        )
                    }
                } else {
                    val (resolvedR, resolvedAng) = ShapeInputController.resolveCircle(st.shapeInputState, pts[0], pt)
                    val r = resolvedR.coerceAtLeast(1.0)
                    val e = CircleEntity(layerName = layer, center = pts[0], radius = r)
                    pushDocument(doc.copy(entities = doc.entities + e), "CIRCLE R=${"%.2f".format(r)} ∠${"%.1f".format(resolvedAng)}°")
                    resetPendingShapeState(CadTool.CIRCLE, doc.unit)
                }
            }
            CadTool.ARC -> {
                val target = if (pts.isEmpty()) pt else ShapeInputController.resolveTargetPoint(st.shapeInputState, pts.last(), pt)
                if (pts.size < 2) {
                    _state.update {
                        it.copy(
                            pendingPoints = pts + target,
                            lastMeasurement = null,
                            shapeInputState = ShapeInputController.reset(CadTool.ARC, target, it.polygonSides, doc.unit)
                        )
                    }
                } else {
                    val arc = CadGeometry.arcFromThreePoints(pts[0], pts[1], target)
                    if (arc != null) {
                        pushDocument(doc.copy(entities = doc.entities + arc.copy(layerName = layer)), "ARC R=${"%.2f".format(arc.radius)}")
                    } else log("ARC: points are collinear.")
                    resetPendingShapeState(CadTool.ARC, doc.unit)
                }
            }
            CadTool.RECTANGLE -> {
                if (pts.isEmpty()) {
                    _state.update {
                        it.copy(
                            pendingPoints = listOf(pt),
                            lastMeasurement = null,
                            shapeInputState = ShapeInputController.syncFromCursor(
                                it.shapeInputState.copy(anchor = pt),
                                CadTool.RECTANGLE, pt, pt, it.polygonSides, doc.unit
                            )
                        )
                    }
                } else {
                    val spec = ShapeInputController.resolveRectangleParams(st.shapeInputState, pts[0], pt)
                    val e = PolylineEntity(layerName = layer, vertices = spec.vertices, isClosed = true)
                    pushDocument(doc.copy(entities = doc.entities + e), "RECTANGLE ${"%.1f".format(spec.width)}×${"%.1f".format(spec.height)} ∠${"%.1f".format(spec.angleDeg)}°")
                    resetPendingShapeState(CadTool.RECTANGLE, doc.unit)
                }
            }
            CadTool.POLYGON -> {
                if (pts.isEmpty()) {
                    _state.update {
                        it.copy(
                            pendingPoints = listOf(pt),
                            lastMeasurement = null,
                            shapeInputState = ShapeInputController.syncFromCursor(
                                it.shapeInputState.copy(anchor = pt),
                                CadTool.POLYGON, pt, pt, it.polygonSides, doc.unit
                            )
                        )
                    }
                } else {
                    val spec = ShapeInputController.resolvePolygon(st.shapeInputState, pts[0], pt, st.polygonSides)
                    val r = spec.radius.coerceAtLeast(2.0)
                    val verts = ShapeInputController.buildPolygonVertices(pts[0], r, spec.sides, spec.angleDeg)
                    val e = PolylineEntity(layerName = layer, vertices = verts, isClosed = true)
                    pushDocument(doc.copy(entities = doc.entities + e), "POLYGON ${spec.sides}-sided R=${"%.1f".format(r)} ∠${"%.1f".format(spec.angleDeg)}°")
                    resetPendingShapeState(CadTool.POLYGON, doc.unit)
                }
            }
            CadTool.ELLIPSE -> {
                if (pts.isEmpty()) {
                    _state.update {
                        it.copy(
                            pendingPoints = listOf(pt),
                            lastMeasurement = null,
                            shapeInputState = ShapeInputController.syncFromCursor(
                                it.shapeInputState.copy(anchor = pt),
                                CadTool.ELLIPSE, pt, pt, it.polygonSides, doc.unit
                            )
                        )
                    }
                } else {
                    val spec = ShapeInputController.resolveEllipse(st.shapeInputState, pts[0], pt)
                    val rx = spec.radiusX.coerceAtLeast(2.0)
                    val ry = spec.radiusY.coerceAtLeast(2.0)
                    val e = EllipseEntity(layerName = layer, center = pts[0], radiusX = rx, radiusY = ry, rotationDeg = spec.rotationDeg)
                    pushDocument(doc.copy(entities = doc.entities + e), "ELLIPSE Rx=${"%.1f".format(rx)} Ry=${"%.1f".format(ry)} ∠${"%.1f".format(spec.rotationDeg)}°")
                    resetPendingShapeState(CadTool.ELLIPSE, doc.unit)
                }
            }
            CadTool.POINT -> {
                val target = ShapeInputController.resolveTargetPoint(st.shapeInputState, null, pt)
                pushDocument(doc.copy(entities = doc.entities + PointEntity(layerName = layer, position = target)), "POINT ${fmt(target)}")
                resetPendingShapeState(CadTool.POINT, doc.unit)
            }
            CadTool.RAY, CadTool.XLINE -> {
                if (pts.isEmpty()) {
                    _state.update {
                        it.copy(
                            pendingPoints = listOf(pt),
                            lastMeasurement = null,
                            shapeInputState = ShapeInputController.syncFromCursor(
                                it.shapeInputState.copy(anchor = pt),
                                st.activeTool, pt, pt, it.polygonSides, doc.unit
                            )
                        )
                    }
                } else {
                    val target = ShapeInputController.resolveTargetPoint(st.shapeInputState, pts[0], pt)
                    val dir = (target - pts[0]).normalized()
                    if (dir.length() > 0.5) {
                        val e = RayEntity(layerName = layer, origin = pts[0], direction = dir, isInfiniteBothWays = st.activeTool == CadTool.XLINE)
                        pushDocument(doc.copy(entities = doc.entities + e), "${st.activeTool.command} created")
                    }
                    resetPendingShapeState(st.activeTool, doc.unit)
                }
            }
            CadTool.DONUT -> {
                if (pts.isEmpty()) {
                    _state.update {
                        it.copy(
                            pendingPoints = listOf(pt),
                            lastMeasurement = null,
                            shapeInputState = ShapeInputController.syncFromCursor(
                                it.shapeInputState.copy(anchor = pt),
                                CadTool.DONUT, pt, pt, it.polygonSides, doc.unit
                            )
                        )
                    }
                } else {
                    val spec = ShapeInputController.resolveDonut(st.shapeInputState, pts[0], pt)
                    val outer = spec.outerRadius.coerceAtLeast(4.0)
                    val inner = if (spec.innerRadius in 0.1..(outer - 0.5)) spec.innerRadius else (outer * 0.55).coerceAtLeast(1.0)
                    val e = DonutEntity(layerName = layer, center = pts[0], innerRadius = inner, outerRadius = outer)
                    pushDocument(doc.copy(entities = doc.entities + e), "DONUT ID=${"%.1f".format(inner * 2)} OD=${"%.1f".format(outer * 2)}")
                    resetPendingShapeState(CadTool.DONUT, doc.unit)
                }
            }
            CadTool.HATCH -> {
                // Tap inside an existing closed polyline/circle, or 2-corner box hatch
                val closedPoly = doc.entities.filterIsInstance<PolylineEntity>()
                    .firstOrNull { it.isClosed && CadGeometry.pointInPolygon(pt, it.vertices) }
                if (closedPoly != null && pts.isEmpty()) {
                    val h = HatchEntity(layerName = "HATCH", boundary = closedPoly.vertices, pattern = st.hatchPattern)
                    pushDocument(doc.copy(entities = doc.entities + h), "HATCH (${st.hatchPattern.label}) applied")
                } else if (pts.isEmpty()) {
                    _state.update {
                        it.copy(
                            pendingPoints = listOf(pt),
                            lastMeasurement = null,
                            shapeInputState = ShapeInputController.syncFromCursor(
                                it.shapeInputState.copy(anchor = pt),
                                CadTool.HATCH, pt, pt, it.polygonSides, doc.unit
                            )
                        )
                    }
                } else {
                    val spec = ShapeInputController.resolveRectangleParams(st.shapeInputState, pts[0], pt)
                    val h = HatchEntity(layerName = "HATCH", boundary = spec.vertices, pattern = st.hatchPattern)
                    pushDocument(doc.copy(entities = doc.entities + h), "HATCH (${st.hatchPattern.label}) box")
                    resetPendingShapeState(CadTool.HATCH, doc.unit)
                }
            }

            // MODIFY TOOLS
            CadTool.ERASE -> {
                val hit = findNearestEntity(rawWorld, pickRadiusWorld * 1.5)
                if (hit != null && doc.isEntityEditable(hit)) {
                    pushDocument(doc.copy(entities = doc.entities.filterNot { it.id == hit.id }), "ERASED ${hit.typeLabel()}")
                    _state.update { it.copy(selectedIds = it.selectedIds - hit.id) }
                }
            }
            CadTool.MOVE -> handleTwoPointModify(pt, "MOVE") { e, p1, p2 -> CadModifyOps.translate(e, p2 - p1, copy = false) }
            CadTool.COPY -> handleCopyModify(pt)
            CadTool.ROTATE -> handleTwoPointModify(pt, "ROTATE") { e, p1, p2 ->
                val angle = atan2(p2.y - p1.y, p2.x - p1.x)
                CadModifyOps.rotate(e, p1, angle)
            }
            CadTool.MIRROR -> handleMirrorModify(pt)
            CadTool.SCALE -> handleTwoPointModify(pt, "SCALE") { e, p1, p2 ->
                val factor = (p1.distanceTo(p2) / 50.0).coerceIn(0.2, 5.0)
                CadModifyOps.scale(e, p1, factor)
            }
            CadTool.STRETCH -> handleTwoPointModify(pt, "STRETCH") { e, p1, p2 ->
                CadModifyOps.stretch(e, p1, 45.0, p2 - p1)
            }
            CadTool.ALIGN -> handleTwoPointModify(pt, "ALIGN") { e, p1, p2 ->
                val delta = p2 - p1
                CadModifyOps.translate(e, delta, copy = false)
            }
            CadTool.OFFSET -> {
                val hit = findNearestEntity(rawWorld, pickRadiusWorld * 1.5)
                if (hit != null) {
                    val created = CadModifyOps.offset(hit, st.offsetDist, pt)
                    if (created != null) {
                        pushDocument(doc.copy(entities = doc.entities + created), "OFFSET by ${"%.1f".format(st.offsetDist)}")
                    } else log("OFFSET not supported for ${hit.typeLabel()}")
                }
            }
            CadTool.TRIM -> {
                val hit = findNearestEntity(rawWorld, pickRadiusWorld * 1.6)
                if (hit is LineEntity && doc.isEntityEditable(hit)) {
                    val trimmed = CadModifyOps.trimLine(hit, rawWorld, doc.entities)
                    pushDocument(doc.copy(entities = doc.entities.filterNot { it.id == hit.id } + trimmed), "TRIM line")
                } else log("TRIM: tap a line segment to trim.")
            }
            CadTool.EXTEND -> {
                val hit = findNearestEntity(rawWorld, pickRadiusWorld * 1.6)
                if (hit is LineEntity && doc.isEntityEditable(hit)) {
                    val ext = CadModifyOps.extendLine(hit, rawWorld, doc.entities)
                    if (ext != null) {
                        pushDocument(doc.copy(entities = doc.entities.map { if (it.id == hit.id) ext else it }), "EXTEND line")
                    } else log("EXTEND: no boundary found ahead.")
                }
            }
            CadTool.FILLET, CadTool.CHAMFER -> {
                val hit = findNearestEntity(rawWorld, pickRadiusWorld * 1.6)
                if (hit is LineEntity) {
                    val firstId = st.pendingFirstEntityId
                    if (firstId == null) {
                        _state.update { it.copy(pendingFirstEntityId = hit.id, toastMessage = "Tap second line") }
                    } else if (firstId != hit.id) {
                        val first = doc.entities.firstOrNull { it.id == firstId } as? LineEntity
                        if (first != null) {
                            if (st.activeTool == CadTool.FILLET) {
                                val res = CadModifyOps.filletTwoLines(first, hit, st.filletRadius)
                                if (res != null) {
                                    val updated = doc.entities.map {
                                        when (it.id) { first.id -> res.first; hit.id -> res.second; else -> it }
                                    } + listOfNotNull(res.third)
                                    pushDocument(doc.copy(entities = updated), "FILLET R=${st.filletRadius}")
                                } else log("FILLET: lines are parallel.")
                            } else {
                                val res = CadModifyOps.chamferTwoLines(first, hit, st.chamferDist, st.chamferDist)
                                if (res != null) {
                                    val updated = doc.entities.map {
                                        when (it.id) { first.id -> res.first; hit.id -> res.second; else -> it }
                                    } + res.third
                                    pushDocument(doc.copy(entities = updated), "CHAMFER D=${st.chamferDist}")
                                } else log("CHAMFER: lines are parallel.")
                            }
                        }
                        _state.update { it.copy(pendingFirstEntityId = null) }
                    }
                }
            }
            CadTool.BREAK -> {
                val hit = findNearestEntity(rawWorld, pickRadiusWorld * 1.5)
                if (hit is LineEntity) {
                    val parts = CadModifyOps.breakLine(hit, pt)
                    pushDocument(doc.copy(entities = doc.entities.filterNot { it.id == hit.id } + parts), "BREAK line into ${parts.size}")
                }
            }
            CadTool.LENGTHEN -> {
                val hit = findNearestEntity(rawWorld, pickRadiusWorld * 1.5)
                if (hit is LineEntity) {
                    val longer = CadModifyOps.lengthenLine(hit, st.offsetDist, pt)
                    pushDocument(doc.copy(entities = doc.entities.map { if (it.id == hit.id) longer else it }), "LENGTHEN +${st.offsetDist}")
                }
            }
            CadTool.JOIN -> {
                val selLines = doc.entities.filter { it.id in st.selectedIds }.filterIsInstance<LineEntity>()
                if (selLines.size >= 2) {
                    val poly = CadModifyOps.joinLines(selLines)
                    if (poly != null) {
                        val removeIds = selLines.map { it.id }.toSet()
                        pushDocument(doc.copy(entities = doc.entities.filterNot { it.id in removeIds } + poly), "JOIN ${selLines.size} lines → Polyline")
                        _state.update { it.copy(selectedIds = setOf(poly.id)) }
                    }
                } else {
                    log("JOIN: select 2+ connected lines first.")
                }
            }
            CadTool.EXPLODE -> {
                val hit = findNearestEntity(rawWorld, pickRadiusWorld * 1.5)
                if (hit != null) {
                    val pieces = CadModifyOps.explode(hit, doc.blocks)
                    pushDocument(doc.copy(entities = doc.entities.filterNot { it.id == hit.id } + pieces), "EXPLODE → ${pieces.size} entities")
                }
            }
            CadTool.ARRAY -> {
                val targets = doc.entities.filter { it.id in st.selectedIds }
                if (targets.isNotEmpty()) {
                    val copies = CadModifyOps.arrayRectangular(targets, 2, 3, 60.0, 60.0)
                    pushDocument(doc.copy(entities = doc.entities + copies), "ARRAY 2×3 created (${copies.size} copies)")
                } else log("ARRAY: select entities first, then tap canvas.")
            }

            // ANNOTATIONS & DIMENSIONS
            CadTool.DIM_LINEAR, CadTool.DIM_ALIGNED, CadTool.DIM_BASELINE, CadTool.DIM_CONTINUE -> {
                if (pts.isEmpty()) {
                    _state.update { it.copy(pendingPoints = listOf(pt)) }
                } else {
                    val p1 = pts[0]
                    val dist = when (st.activeTool) {
                        CadTool.DIM_LINEAR -> if (abs(pt.x - p1.x) >= abs(pt.y - p1.y)) abs(pt.x - p1.x) else abs(pt.y - p1.y)
                        else -> p1.distanceTo(pt)
                    }
                    val mid = p1.midpointTo(pt)
                    val offset = Vec2(-(pt.y - p1.y), pt.x - p1.x).normalized() * 24.0
                    val kind = when (st.activeTool) {
                        CadTool.DIM_LINEAR -> DimensionKind.LINEAR
                        CadTool.DIM_BASELINE -> DimensionKind.BASELINE
                        CadTool.DIM_CONTINUE -> DimensionKind.CONTINUE
                        else -> DimensionKind.ALIGNED
                    }
                    val dim = DimensionEntity(kind = kind, p1 = p1, p2 = pt, dimLinePoint = mid + offset, measuredValue = dist)
                    pushDocument(doc.copy(entities = doc.entities + dim), "${kind.label} = ${"%.2f".format(dist)} ${doc.unit.symbol}")
                    _state.update {
                        it.copy(pendingPoints = if (st.activeTool == CadTool.DIM_CONTINUE) listOf(pt) else if (st.activeTool == CadTool.DIM_BASELINE) listOf(p1) else emptyList())
                    }
                }
            }
            CadTool.DIM_RADIUS, CadTool.DIM_DIAMETER, CadTool.DIM_ARC -> {
                val hit = findNearestEntity(rawWorld, pickRadiusWorld * 2.0)
                when (hit) {
                    is CircleEntity -> {
                        val isDia = st.activeTool == CadTool.DIM_DIAMETER
                        val value = if (isDia) hit.radius * 2 else hit.radius
                        val dim = DimensionEntity(
                            kind = if (isDia) DimensionKind.DIAMETER else DimensionKind.RADIUS,
                            p1 = hit.center,
                            p2 = hit.center + Vec2(hit.radius, 0.0),
                            dimLinePoint = hit.center + Vec2(hit.radius * 1.35, hit.radius * 0.6),
                            measuredValue = value,
                            overrideText = "${if (isDia) "Ø" else "R"}${"%.2f".format(value)}"
                        )
                        pushDocument(doc.copy(entities = doc.entities + dim), "${dim.overrideText}")
                    }
                    is ArcEntity -> {
                        val sweep = CadGeometry.normalizeDeg(hit.endAngleDeg - hit.startAngleDeg)
                        val isArcLen = st.activeTool == CadTool.DIM_ARC
                        val value = if (isArcLen) hit.radius * Math.toRadians(sweep) else hit.radius
                        val dim = DimensionEntity(
                            kind = if (isArcLen) DimensionKind.ARC else DimensionKind.RADIUS,
                            p1 = hit.center,
                            p2 = CadGeometry.pointOnCircle(hit.center, hit.radius, hit.startAngleDeg),
                            dimLinePoint = hit.center + Vec2(hit.radius * 1.2, hit.radius * 0.5),
                            measuredValue = value,
                            overrideText = "${if (isArcLen) "ARC " else "R"}${"%.2f".format(value)}"
                        )
                        pushDocument(doc.copy(entities = doc.entities + dim), "${dim.overrideText}")
                    }
                    else -> log("Tap a circle or arc to dimension.")
                }
            }
            CadTool.DIM_ANGULAR -> {
                if (pts.size < 2) {
                    _state.update { it.copy(pendingPoints = pts + pt) }
                } else {
                    val v = pts[0]
                    val a1 = atan2(pts[1].y - v.y, pts[1].x - v.x)
                    val a2 = atan2(pt.y - v.y, pt.x - v.x)
                    var deg = abs(Math.toDegrees(a2 - a1))
                    if (deg > 180.0) deg = 360.0 - deg
                    val dim = DimensionEntity(
                        kind = DimensionKind.ANGULAR, p1 = pts[1], p2 = pt, dimLinePoint = v.midpointTo(pt),
                        measuredValue = deg, overrideText = "${"%.1f".format(deg)}°"
                    )
                    pushDocument(doc.copy(entities = doc.entities + dim), "DIMANGULAR = ${"%.1f".format(deg)}°")
                    _state.update { it.copy(pendingPoints = emptyList()) }
                }
            }
            CadTool.DIM_ORDINATE -> {
                val dim = DimensionEntity(
                    kind = DimensionKind.ORDINATE, p1 = pt, p2 = pt + Vec2(0.0, 28.0),
                    dimLinePoint = pt + Vec2(8.0, 28.0), measuredValue = pt.x,
                    overrideText = "X:${"%.1f".format(pt.x)} Y:${"%.1f".format(pt.y)}"
                )
                pushDocument(doc.copy(entities = doc.entities + dim), "ORDINATE ${dim.overrideText}")
            }
            CadTool.TEXT -> {
                _state.update { it.copy(pendingTextPrompt = PendingTextPrompt(pt, isMultiline = false)) }
            }
            CadTool.MTEXT -> {
                _state.update { it.copy(pendingTextPrompt = PendingTextPrompt(pt, isMultiline = true)) }
            }
            CadTool.LEADER, CadTool.MLEADER -> {
                if (pts.isEmpty()) {
                    _state.update { it.copy(pendingPoints = listOf(pt)) }
                } else {
                    _state.update {
                        it.copy(
                            pendingTextPrompt = PendingTextPrompt(
                                position = pt,
                                isLeader = true,
                                leaderPoints = listOf(pts[0], pt)
                            ),
                            pendingPoints = emptyList()
                        )
                    }
                }
            }

            // MEASURE TOOLS
            CadTool.MEASURE_DIST -> {
                if (pts.isEmpty()) {
                    _state.update { it.copy(pendingPoints = listOf(pt)) }
                } else {
                    val d = pts[0].distanceTo(pt)
                    val dx = pt.x - pts[0].x
                    val dy = pt.y - pts[0].y
                    val deg = CadGeometry.normalizeDeg(Math.toDegrees(atan2(dy, dx)))
                    val res = MeasurementResult(
                        title = "Distance",
                        primaryValue = "${"%.3f".format(d)} ${doc.unit.symbol}",
                        details = "ΔX: ${"%.2f".format(dx)}  ΔY: ${"%.2f".format(dy)}  ∠ ${"%.1f".format(deg)}°"
                    )
                    _state.update {
                        it.copy(
                            lastMeasurement = res,
                            measurementHistory = (listOf(res) + it.measurementHistory).take(12),
                            pendingPoints = emptyList(),
                            commandHistory = (it.commandHistory + "DIST = ${res.primaryValue} (${res.details})").takeLast(30)
                        )
                    }
                }
            }
            CadTool.MEASURE_AREA -> {
                val updated = pts + pt
                val area = CadGeometry.polygonArea(updated)
                val perim = CadGeometry.polygonPerimeter(updated, updated.size >= 3)
                val res = MeasurementResult(
                    title = "Area (${updated.size} pts)",
                    primaryValue = "${"%.2f".format(area)} ${doc.unit.symbol}²",
                    details = "Perimeter: ${"%.2f".format(perim)} ${doc.unit.symbol}"
                )
                _state.update { it.copy(pendingPoints = updated, lastMeasurement = res) }
            }
            CadTool.MEASURE_ANGLE -> {
                if (pts.size < 2) {
                    _state.update { it.copy(pendingPoints = pts + pt) }
                } else {
                    val v = pts[0]
                    var deg = abs(Math.toDegrees(atan2(pt.y - v.y, pt.x - v.x) - atan2(pts[1].y - v.y, pts[1].x - v.x)))
                    if (deg > 180.0) deg = 360.0 - deg
                    val res = MeasurementResult("Angle", "${"%.2f".format(deg)}°", "Rad: ${"%.4f".format(Math.toRadians(deg))}")
                    _state.update {
                        it.copy(
                            lastMeasurement = res,
                            measurementHistory = (listOf(res) + it.measurementHistory).take(12),
                            pendingPoints = emptyList()
                        )
                    }
                }
            }
            CadTool.MEASURE_COORD -> {
                val res = MeasurementResult(
                    title = "Coordinates (UCS)",
                    primaryValue = "X ${"%.2f".format(pt.x - doc.ucs.origin.x)}  Y ${"%.2f".format(pt.y - doc.ucs.origin.y)}",
                    details = "World: (${"%.2f".format(pt.x)}, ${"%.2f".format(pt.y)}) ${doc.unit.symbol}"
                )
                _state.update {
                    it.copy(
                        lastMeasurement = res,
                        measurementHistory = (listOf(res) + it.measurementHistory).take(12)
                    )
                }
            }
        }
    }

    fun finishActiveTool() {
        val st = _state.value
        val doc = st.document
        val pts = st.pendingPoints
        if (st.activeTool == CadTool.LINE) {
            activeLineCommand?.finish()
            activeLineCommand = null
            commandManager.finishActive()
            return
        }
        when (st.activeTool) {
            CadTool.PLINE, CadTool.BOUNDARY -> if (pts.size >= 2) {
                val closed = st.activeTool == CadTool.BOUNDARY && pts.size >= 3
                val poly = PolylineEntity(layerName = doc.currentLayerName, vertices = pts, isClosed = closed)
                pushDocument(doc.copy(entities = doc.entities + poly), "${st.activeTool.command} (${pts.size} vertices)")
            }
            CadTool.SPLINE -> if (pts.size >= 2) {
                val sp = SplineEntity(layerName = doc.currentLayerName, controlPoints = pts)
                pushDocument(doc.copy(entities = doc.entities + sp), "SPLINE (${pts.size} control pts)")
            }
            CadTool.MEASURE_AREA -> if (pts.size >= 3) {
                val res = st.lastMeasurement
                if (res != null) {
                    _state.update { it.copy(measurementHistory = (listOf(res) + it.measurementHistory).take(12)) }
                }
            }
            else -> Unit
        }
        _state.update {
            it.copy(
                pendingPoints = emptyList(),
                pendingFirstEntityId = null,
                previewEndPoint = null,
                lastMeasurement = null,
                shapeInputState = ShapeInputController.reset(it.activeTool, null, it.polygonSides, it.document.unit),
                specialMode = SpecialCommandMode.NONE,
                commandState = CommandState.Idle,
                activeCommandName = null
            )
        }
    }

    fun cancelActiveTool() {
        activeLineCommand?.cancel()
        activeLineCommand = null
        commandManager.cancelActive()
        _state.update {
            it.copy(
                pendingPoints = emptyList(),
                pendingFirstEntityId = null,
                pendingTextPrompt = null,
                previewEndPoint = null,
                lineSegmentCount = 0,
                lastMeasurement = null,
                shapeInputState = ShapeInputController.reset(CadTool.SELECT, null, it.polygonSides, it.document.unit),
                activeTool = CadTool.SELECT,
                specialMode = SpecialCommandMode.NONE,
                commandState = CommandState.Idle,
                activeCommandName = null,
                lineInputState = commandManager.drawingInput.inputController.state
            )
        }
        log("*Cancel*")
    }

    fun submitTextAnnotation(text: String, height: Double = 14.0) {
        val prompt = _state.value.pendingTextPrompt ?: return
        val doc = _state.value.document
        val clean = text.trim()
        if (clean.isNotEmpty()) {
            val entity = if (prompt.isLeader) {
                LeaderEntity(
                    layerName = "ANNOTATIONS",
                    points = prompt.leaderPoints,
                    label = clean,
                    isMultiLeader = _state.value.activeTool == CadTool.MLEADER,
                    textHeight = height
                )
            } else {
                TextEntity(
                    layerName = "ANNOTATIONS",
                    position = prompt.position,
                    text = clean,
                    height = height,
                    isMultiline = prompt.isMultiline
                )
            }
            pushDocument(doc.copy(entities = doc.entities + entity), "${if (prompt.isLeader) "LEADER" else "TEXT"}: $clean")
        }
        _state.update { it.copy(pendingTextPrompt = null) }
    }

    fun submitCommandLine(raw: String, viewW: Float = 1080f, viewH: Float = 1600f) {
        val st = _state.value
        val trimmed = raw.trim()
        // First check full CommandRegistry (supports D=DIMLINEAR, ZW, LA, LON, LOFF, LLK, LUL, RAD, DIA, etc.)
        if (trimmed.isNotEmpty() && !trimmed.contains(",") && !trimmed.startsWith("@") && trimmed.toDoubleOrNull() == null) {
            val upper = trimmed.uppercase()
            if (upper == "LAST" || upper == "REPEAT") {
                repeatLastCommand(viewW, viewH)
                return
            }
            val desc = CommandRegistry.findByNameOrAlias(trimmed)
            if (desc != null && upper !in setOf("U", "UNDO", "REDO", "ESC", "CANCEL", "DONE", "ENTER", "CLOSE", "CL")) {
                executeCommandDescriptor(desc, viewW, viewH)
                return
            }
        }
        when (val parsed = CadCommandParser.parse(raw, st.pendingPoints.lastOrNull() ?: st.cursorWorld)) {
            is ParsedCliInput.SwitchTool -> selectTool(parsed.tool)
            is ParsedCliInput.Point -> onCanvasTap(parsed.point, 12.0 / st.viewport.zoom.coerceAtLeast(0.1f), viewW, viewH)
            is ParsedCliInput.Scalar -> {
                val anchor = st.pendingPoints.lastOrNull()
                when (st.activeTool) {
                    CadTool.CIRCLE -> if (anchor != null) {
                        val e = CircleEntity(layerName = st.document.currentLayerName, center = anchor, radius = parsed.value.coerceAtLeast(0.5))
                        pushDocument(st.document.copy(entities = st.document.entities + e), "CIRCLE R=${parsed.value}")
                        _state.update { it.copy(pendingPoints = emptyList()) }
                    }
                    CadTool.OFFSET -> {
                        _state.update { it.copy(offsetDist = parsed.value.coerceAtLeast(0.5)) }
                        log("Offset distance set to ${parsed.value}")
                    }
                    CadTool.FILLET -> {
                        _state.update { it.copy(filletRadius = parsed.value.coerceAtLeast(0.0)) }
                        log("Fillet radius set to ${parsed.value}")
                    }
                    CadTool.LINE -> if (anchor != null) {
                        val ang = st.lineInputState.angleText.toDoubleOrNull() ?: 0.0
                        activeLineCommand?.submitPolar(parsed.value, ang)
                            ?: onLineConfirmInput()
                    }
                    else -> log("Value: ${parsed.value}")
                }
            }
            ParsedCliInput.Undo -> undo()
            ParsedCliInput.Redo -> redo()
            ParsedCliInput.ZoomExtents -> zoomExtents(viewW, viewH)
            ParsedCliInput.Cancel -> cancelActiveTool()
            ParsedCliInput.Finish -> finishActiveTool()
            ParsedCliInput.Regen -> log("REGEN complete (${st.document.entities.size} entities)")
            ParsedCliInput.ToggleGrid -> toggleGrid()
            ParsedCliInput.ToggleOrtho -> toggleOrtho()
            ParsedCliInput.ToggleSnap -> toggleSnap()
            is ParsedCliInput.Unknown -> log("Unknown command '${parsed.text}'. Tap COMMAND or try L, PL, C, REC, M, CO, TR, D, ZW.")
        }
    }

    fun deleteSelected() {
        val st = _state.value
        if (st.selectedIds.isEmpty()) return
        val doc = st.document
        val remaining = doc.entities.filterNot { it.id in st.selectedIds && doc.isEntityEditable(it) }
        val removed = doc.entities.size - remaining.size
        if (removed > 0) {
            pushDocument(doc.copy(entities = remaining), "ERASED $removed entity(s)")
            _state.update { it.copy(selectedIds = emptySet()) }
        }
    }

    fun selectByFilter(filter: SelectionFilterType) {
        val doc = _state.value.document
        val ids = doc.entities.filter { doc.isEntityVisible(it) }.filter { e ->
            when (filter) {
                SelectionFilterType.ALL -> true
                SelectionFilterType.LINES -> e is LineEntity || e is PolylineEntity || e is RayEntity || e is SplineEntity
                SelectionFilterType.CURVES -> e is CircleEntity || e is ArcEntity || e is EllipseEntity || e is DonutEntity
                SelectionFilterType.ANNOTATIONS -> e is TextEntity || e is DimensionEntity || e is LeaderEntity
                SelectionFilterType.HATCH -> e is HatchEntity
                SelectionFilterType.BLOCKS -> e is BlockRefEntity
            }
        }.map { it.id }.toSet()
        _state.update { it.copy(selectedIds = ids) }
        log("Quick Select (${filter.label}): ${ids.size} selected")
    }

    fun applyArray(mode: ArrayMode, rows: Int, cols: Int, rowSpacing: Double, colSpacing: Double, polarCount: Int) {
        val st = _state.value
        val targets = st.document.entities.filter { it.id in st.selectedIds }
        if (targets.isEmpty()) {
            _state.update { it.copy(toastMessage = "Select at least one entity first") }
            return
        }
        val copies = when (mode) {
            ArrayMode.RECTANGULAR -> CadModifyOps.arrayRectangular(targets, rows, cols, rowSpacing, colSpacing)
            ArrayMode.POLAR -> {
                val center = CadGeometry.entityBounds(targets.first())?.center ?: Vec2(0.0, 0.0)
                CadModifyOps.arrayPolar(targets, center, polarCount)
            }
        }
        pushDocument(st.document.copy(entities = st.document.entities + copies), "ARRAY ${mode.label}: +${copies.size} copies")
    }

    // LAYER MANAGER OPS
    fun createLayer(name: String, colorAci: Int, linetype: CadLinetype, lineWeightMm: Float) {
        val doc = _state.value.document
        val clean = name.trim().ifBlank { return }
        if (doc.layers.any { it.name.equals(clean, true) }) {
            _state.update { it.copy(toastMessage = "Layer '$clean' already exists") }
            return
        }
        val layer = CadLayer(clean, colorAci, linetype, lineWeightMm)
        pushDocument(doc.copy(layers = doc.layers + layer, currentLayerName = clean), "Layer '$clean' created")
    }

    fun deleteLayer(name: String) {
        if (name == "0") return
        val doc = _state.value.document
        val nextLayers = doc.layers.filterNot { it.name == name }
        val nextEntities = doc.entities.map { if (it.layerName == name) reassignLayer(it, "0") else it }
        val current = if (doc.currentLayerName == name) "0" else doc.currentLayerName
        pushDocument(doc.copy(layers = nextLayers, entities = nextEntities, currentLayerName = current), "Layer '$name' deleted")
    }

    fun renameLayer(oldName: String, newName: String) {
        if (oldName == "0" || newName.isBlank()) return
        val doc = _state.value.document
        val clean = newName.trim()
        val nextLayers = doc.layers.map { if (it.name == oldName) it.copy(name = clean) else it }
        val nextEntities = doc.entities.map { if (it.layerName == oldName) reassignLayer(it, clean) else it }
        val cur = if (doc.currentLayerName == oldName) clean else doc.currentLayerName
        pushDocument(doc.copy(layers = nextLayers, entities = nextEntities, currentLayerName = cur), "Renamed layer $oldName → $clean")
    }

    fun updateLayer(name: String, transform: (CadLayer) -> CadLayer) {
        val doc = _state.value.document
        pushDocument(doc.copy(layers = doc.layers.map { if (it.name == name) transform(it) else it }))
    }

    fun setCurrentLayer(name: String) {
        _state.update { it.copy(document = it.document.copy(currentLayerName = name)) }
        log("Current layer: $name")
    }

    // PROPERTIES INSPECTOR
    fun updateEntity(updated: CadEntity) {
        val doc = _state.value.document
        pushDocument(doc.copy(entities = doc.entities.map { if (it.id == updated.id) updated else it }), "Properties updated")
    }

    // BLOCKS
    fun insertBlock(blockName: String) {
        val st = _state.value
        val doc = st.document
        val blk = doc.getBlock(blockName) ?: return
        val ref = BlockRefEntity(
            layerName = doc.currentLayerName,
            blockName = blk.name,
            insertionPoint = st.cursorWorld
        )
        pushDocument(doc.copy(entities = doc.entities + ref), "INSERT block '${blk.name}'")
        _state.update { it.copy(activeBlockToInsert = blk.name) }
    }

    fun createBlockFromSelection(name: String) {
        val st = _state.value
        val doc = st.document
        val selected = doc.entities.filter { it.id in st.selectedIds }
        if (selected.isEmpty() || name.isBlank()) {
            _state.update { it.copy(toastMessage = "Select entities and enter a block name") }
            return
        }
        val bounds = selected.mapNotNull { CadGeometry.entityBounds(it, doc.blocks) }.reduceOrNull { a, b -> a.union(b) }
        val base = bounds?.center ?: Vec2(0.0, 0.0)
        val localEntities = selected.map { CadModifyOps.translate(it, Vec2(-base.x, -base.y), copy = true) }
        val newBlock = CadBlock(name = name.trim().uppercase(), basePoint = Vec2(0.0, 0.0), entities = localEntities, description = "User Block (${localEntities.size} entities)")
        pushDocument(doc.copy(blocks = doc.blocks + newBlock), "Created BLOCK '${newBlock.name}'")
    }

    // XREF & UNIT & UCS & LAYOUT
    fun setUnit(unit: CadUnit) {
        pushDocument(_state.value.document.copy(unit = unit), "Drawing units → ${unit.label}")
    }

    fun toggleLayout() {
        _state.update { st ->
            val next = if (st.document.activeLayout == LayoutMode.MODEL) LayoutMode.LAYOUT1 else LayoutMode.MODEL
            st.copy(document = st.document.copy(activeLayout = next))
        }
    }

    fun setUcsOrigin(origin: Vec2, rotDeg: Double = 0.0) {
        _state.update { it.copy(document = it.document.copy(ucs = UcsDefinition(origin, rotDeg))) }
        log("UCS set to (${"%.1f".format(origin.x)}, ${"%.1f".format(origin.y)}) ∠${rotDeg}°")
    }

    fun setHatchPattern(p: HatchPattern) { _state.update { it.copy(hatchPattern = p) } }
    fun setPolygonSides(n: Int) {
        val clamped = n.coerceIn(3, 24)
        _state.update {
            it.copy(
                polygonSides = clamped,
                shapeInputState = it.shapeInputState.copy(sidesText = clamped.toString())
            )
        }
    }
    fun setFilletRadius(r: Double) { _state.update { it.copy(filletRadius = r.coerceAtLeast(0.0)) } }
    fun setOffsetDistance(d: Double) { _state.update { it.copy(offsetDist = d.coerceAtLeast(0.5)) } }

    // STATUS TOGGLES
    fun toggleGrid() { _state.update { it.copy(gridVisible = !it.gridVisible) } }
    fun toggleSnap() { _state.update { it.copy(snapConfig = it.snapConfig.copy(osnapEnabled = !it.snapConfig.osnapEnabled)) } }
    fun toggleOrtho() { _state.update { it.copy(snapConfig = it.snapConfig.copy(orthoEnabled = !it.snapConfig.orthoEnabled)) } }
    fun togglePolar() { _state.update { it.copy(snapConfig = it.snapConfig.copy(polarEnabled = !it.snapConfig.polarEnabled)) } }
    fun toggleOsnapType(type: OsnapType) {
        _state.update { st ->
            val cur = st.snapConfig.enabledTypes
            val next = if (type in cur) cur - type else cur + type
            st.copy(snapConfig = st.snapConfig.copy(enabledTypes = next))
        }
    }

    // 3D WORKSPACE OPS
    fun addSolid3D(kind: Solid3DKind, width: Double = 80.0, depth: Double = 60.0, height: Double = 50.0) {
        val doc = _state.value.document
        val offset = (_state.value.solids3D.size * 25.0)
        val profile = listOf(
            Vec2(-width / 2 + offset, -depth / 2),
            Vec2(width / 2 + offset, -depth / 2),
            Vec2(width / 2 + offset, depth / 2),
            Vec2(-width / 2 + offset, depth / 2)
        )
        val solid = Solid3DEntity(
            layerName = "3D_SOLIDS",
            colorAci = when (kind) {
                Solid3DKind.EXTRUDE -> 4
                Solid3DKind.REVOLVE -> 140
                Solid3DKind.SWEEP -> 30
                Solid3DKind.LOFT -> 5
                Solid3DKind.PRESSPULL -> 3
            },
            kind = kind,
            profilePoints = profile,
            height = height,
            topScale = if (kind == Solid3DKind.LOFT) 0.55 else 1.0
        )
        val nextEntities = doc.entities + solid
        pushDocument(doc.copy(entities = nextEntities), "3D ${kind.label} added")
        _state.update { it.copy(selected3DSolidId = solid.id) }
    }

    fun updateSolid3D(id: String, transform: (Solid3DEntity) -> Solid3DEntity) {
        val st = _state.value
        val doc = st.document
        val existsInDoc = doc.entities.any { it.id == id && it is Solid3DEntity }
        val nextDoc = if (existsInDoc) {
            doc.copy(entities = doc.entities.map { if (it.id == id && it is Solid3DEntity) transform(it) else it })
        } else {
            val updated = st.solids3D.map { if (it.id == id) transform(it) else it }
            return _state.update { it.copy(solids3D = updated) }
        }
        pushDocument(nextDoc)
    }

    fun selectSolid3D(id: String?) { _state.update { it.copy(selected3DSolidId = id) } }

    fun applyBooleanOpToSelected3D(op: CadBooleanOp) {
        val id = _state.value.selected3DSolidId ?: _state.value.solids3D.lastOrNull()?.id ?: return
        updateSolid3D(id) { it.copy(booleanOp = op) }
        log("3D Boolean ${op.label} applied")
    }

    // SAVE & EXPORT
    fun saveDrawing(safUri: Uri? = null, saveAsName: String? = null) {
        viewModelScope.launch {
            val doc = _state.value.document.let {
                if (!saveAsName.isNullOrBlank()) it.copy(name = saveAsName.trim()) else it
            }
            if (doc.isReadOnlyDwgStub) {
                val convertible = doc.copy(fileFormat = "DXF", isReadOnlyDwgStub = false)
                drawingRepo.saveDocument(convertible, safUri)
                _state.update { it.copy(document = convertible, isDirty = false, toastMessage = "Saved editable DXF copy: ${convertible.name}.dxf") }
                return@launch
            }
            val rec = drawingRepo.saveDocument(doc, safUri)
            _state.update { it.copy(document = doc, isDirty = false, toastMessage = "Saved ${rec.name}.dxf (${rec.fileSizeBytes / 1024} KB)") }
            log("QSAVE complete: ${rec.name}.dxf")
        }
    }

    // Helpers
    private fun handleTwoPointModify(pt: Vec2, name: String, transform: (CadEntity, Vec2, Vec2) -> CadEntity) {
        val st = _state.value
        val doc = st.document
        if (st.pendingPoints.isEmpty()) {
            _state.update { it.copy(pendingPoints = listOf(pt)) }
            return
        }
        val base = st.pendingPoints[0]
        val ids = if (st.selectedIds.isNotEmpty()) st.selectedIds else findNearestEntity(base, 25.0)?.let { setOf(it.id) } ?: emptySet()
        if (ids.isEmpty()) {
            log("$name: select entity first.")
            _state.update { it.copy(pendingPoints = emptyList()) }
            return
        }
        val next = doc.entities.map { if (it.id in ids && doc.isEntityEditable(it)) transform(it, base, pt) else it }
        pushDocument(doc.copy(entities = next), "$name applied to ${ids.size} entity(s)")
        _state.update { it.copy(pendingPoints = emptyList()) }
    }

    private fun handleCopyModify(pt: Vec2) {
        val st = _state.value
        val doc = st.document
        if (st.pendingPoints.isEmpty()) {
            _state.update { it.copy(pendingPoints = listOf(pt)) }
            return
        }
        val base = st.pendingPoints[0]
        val ids = if (st.selectedIds.isNotEmpty()) st.selectedIds else findNearestEntity(base, 25.0)?.let { setOf(it.id) } ?: emptySet()
        val copies = doc.entities.filter { it.id in ids }.map { CadModifyOps.translate(it, pt - base, copy = true) }
        if (copies.isNotEmpty()) {
            pushDocument(doc.copy(entities = doc.entities + copies), "COPY ${copies.size} entity(s)")
        }
        _state.update { it.copy(pendingPoints = emptyList()) }
    }

    private fun handleMirrorModify(pt: Vec2) {
        val st = _state.value
        val doc = st.document
        if (st.pendingPoints.isEmpty()) {
            _state.update { it.copy(pendingPoints = listOf(pt)) }
            return
        }
        val p1 = st.pendingPoints[0]
        val ids = st.selectedIds
        if (ids.isEmpty()) {
            log("MIRROR: select entities first.")
            _state.update { it.copy(pendingPoints = emptyList()) }
            return
        }
        val mirrored = doc.entities.filter { it.id in ids }.map { CadModifyOps.mirror(it, p1, pt, copy = true) }
        pushDocument(doc.copy(entities = doc.entities + mirrored), "MIRROR ${mirrored.size} entity(s)")
        _state.update { it.copy(pendingPoints = emptyList()) }
    }

    private fun findNearestEntity(p: Vec2, maxDist: Double): CadEntity? {
        val doc = _state.value.document
        return doc.entities
            .filter { doc.isEntityVisible(it) }
            .map { it to CadGeometry.distanceToEntity(p, it, doc.blocks) }
            .filter { it.second <= maxDist }
            .minByOrNull { it.second }
            ?.first
    }

    private fun reassignLayer(e: CadEntity, layerName: String): CadEntity = when (e) {
        is LineEntity -> e.copy(layerName = layerName)
        is PolylineEntity -> e.copy(layerName = layerName)
        is CircleEntity -> e.copy(layerName = layerName)
        is ArcEntity -> e.copy(layerName = layerName)
        is EllipseEntity -> e.copy(layerName = layerName)
        is SplineEntity -> e.copy(layerName = layerName)
        is PointEntity -> e.copy(layerName = layerName)
        is RayEntity -> e.copy(layerName = layerName)
        is DonutEntity -> e.copy(layerName = layerName)
        is HatchEntity -> e.copy(layerName = layerName)
        is TextEntity -> e.copy(layerName = layerName)
        is DimensionEntity -> e.copy(layerName = layerName)
        is LeaderEntity -> e.copy(layerName = layerName)
        is BlockRefEntity -> e.copy(layerName = layerName)
        is Solid3DEntity -> e.copy(layerName = layerName)
    }

    private fun fmt(p: Vec2): String = "${"%.1f".format(p.x)},${"%.1f".format(p.y)}"
}
