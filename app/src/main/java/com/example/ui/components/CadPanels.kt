package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.cad.engine.CadGeometry
import com.example.cad.model.*
import com.example.ui.theme.*
import com.example.ui.viewmodel.MeasurementResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayerManagerSheet(
    document: CadDocument,
    onDismiss: () -> Unit,
    onSetCurrent: (String) -> Unit,
    onCreateLayer: (String, Int, CadLinetype, Float) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onRenameLayer: (String, String) -> Unit,
    onUpdateLayer: (String, (CadLayer) -> CadLayer) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var selectedAci by remember { mutableIntStateOf(4) }
    var selectedLt by remember { mutableStateOf(CadLinetype.CONTINUOUS) }
    var selectedLw by remember { mutableFloatStateOf(0.25f) }
    var renamingLayer by remember { mutableStateOf<CadLayer?>(null) }
    var renameText by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CadSurface,
        contentColor = CadTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Layer Manager", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Current: ${document.currentLayerName} • ${document.layers.size} layers",
                        style = MaterialTheme.typography.bodySmall,
                        color = CadCyan
                    )
                }
                FilledTonalButton(
                    onClick = { showCreate = !showCreate },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = CadCyanContainer,
                        contentColor = CadCyan
                    ),
                    modifier = Modifier.testTag("layer_add_button")
                ) {
                    Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }

            if (showCreate) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = CadSurfaceHigh,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            label = { Text("Layer Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AciColorPalette.forEach { (aci, color) ->
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(if (aci == selectedAci) 3.dp else 1.dp, if (aci == selectedAci) CadTextPrimary else CadBorder, CircleShape)
                                        .clickable { selectedAci = aci }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CadLinetype.entries.forEach { lt ->
                                FilterChip(
                                    selected = selectedLt == lt,
                                    onClick = { selectedLt = lt },
                                    label = { Text(lt.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Weight: ${"%.2f".format(selectedLw)} mm", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Slider(value = selectedLw, onValueChange = { selectedLw = it }, valueRange = 0.05f..1.2f, modifier = Modifier.weight(1.4f))
                        }
                        Button(
                            onClick = {
                                if (newName.isNotBlank()) {
                                    onCreateLayer(newName, selectedAci, selectedLt, selectedLw)
                                    newName = ""
                                    showCreate = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Create Layer")
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(document.layers, key = { it.name }) { layer ->
                    val isCurrent = layer.name.equals(document.currentLayerName, true)
                    Surface(
                        color = if (isCurrent) CadCyanContainer.copy(alpha = 0.55f) else CadSurfaceHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, if (isCurrent) CadCyan else CadBorder, RoundedCornerShape(12.dp))
                            .clickable { onSetCurrent(layer.name) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(aciToColor(layer.colorAci))
                                        .border(1.dp, CadBorder, CircleShape)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        layer.name + if (isCurrent) "  (Active)" else "",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isCurrent) CadCyan else CadTextPrimary
                                    )
                                    Text(
                                        "${layer.linetype.label} • ${"%.2f".format(layer.lineWeightMm)}mm • ${((1f - layer.transparency) * 100).toInt()}% opaque",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CadTextSecondary
                                    )
                                }
                                IconButton(onClick = { onUpdateLayer(layer.name) { it.copy(isVisible = !it.isVisible) } }) {
                                    Icon(
                                        if (layer.isVisible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                        contentDescription = "Toggle visibility",
                                        tint = if (layer.isVisible) CadCyan else CadTextTertiary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(onClick = { onUpdateLayer(layer.name) { it.copy(isFrozen = !it.isFrozen) } }) {
                                    Icon(
                                        Icons.Outlined.AcUnit,
                                        contentDescription = "Toggle freeze",
                                        tint = if (layer.isFrozen) CadBlue else CadTextTertiary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(onClick = { onUpdateLayer(layer.name) { it.copy(isLocked = !it.isLocked) } }) {
                                    Icon(
                                        if (layer.isLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                        contentDescription = "Toggle lock",
                                        tint = if (layer.isLocked) CadAmber else CadTextTertiary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (layer.name != "0") {
                                    IconButton(onClick = { renameText = layer.name; renamingLayer = layer }) {
                                        Icon(Icons.Outlined.Edit, "Rename layer", tint = CadTextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDeleteLayer(layer.name) }) {
                                        Icon(Icons.Outlined.Delete, "Delete layer", tint = CadCoral, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Text("Opacity", style = MaterialTheme.typography.labelSmall, color = CadTextTertiary)
                                Slider(
                                    value = 1f - layer.transparency,
                                    onValueChange = { op -> onUpdateLayer(layer.name) { it.copy(transparency = (1f - op).coerceIn(0f, 0.85f)) } },
                                    valueRange = 0.2f..1f,
                                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    renamingLayer?.let { layer ->
        AlertDialog(
            onDismissRequest = { renamingLayer = null },
            containerColor = CadSurfaceHighest,
            title = { Text("Rename Layer") },
            text = {
                OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true, label = { Text("New name") })
            },
            confirmButton = {
                TextButton(onClick = { onRenameLayer(layer.name, renameText); renamingLayer = null }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renamingLayer = null }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropertiesInspectorSheet(
    document: CadDocument,
    selectedIds: Set<String>,
    onDismiss: () -> Unit,
    onUpdateEntity: (CadEntity) -> Unit,
    onDeleteSelected: () -> Unit
) {
    val selected = document.entities.filter { it.id in selectedIds }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CadSurface,
        contentColor = CadTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Properties Inspector", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (selected.isEmpty()) "Document: ${document.name}" else "${selected.size} object(s) selected",
                        style = MaterialTheme.typography.bodySmall,
                        color = CadCyan
                    )
                }
                if (selected.isNotEmpty()) {
                    IconButton(onClick = { onDeleteSelected(); onDismiss() }) {
                        Icon(Icons.Outlined.Delete, "Erase selection", tint = CadCoral)
                    }
                }
            }

            if (selected.isEmpty()) {
                Surface(color = CadSurfaceHigh, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PropRow("Format", document.fileFormat)
                        PropRow("Units", "${document.unit.label} (${document.unit.symbol})")
                        PropRow("Entities", document.entities.size.toString())
                        PropRow("Layers", document.layers.size.toString())
                        PropRow("Blocks", document.blocks.size.toString())
                        PropRow("Active Layout", document.activeLayout.label)
                        document.dwgHeaderInfo?.let {
                            HorizontalDivider(color = CadBorder, modifier = Modifier.padding(vertical = 4.dp))
                            PropRow("DWG Signature", it.signature)
                            PropRow("AutoCAD Ver", it.autoCadVersion)
                            PropRow("Preview", if (it.hasEmbeddedPreview) "Embedded" else "None")
                        }
                    }
                }
            } else {
                val e = selected.first()
                Surface(color = CadSurfaceHigh, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PropRow("Type", e.typeLabel())
                        PropRow("ID", e.id)
                        PropRow("Measure", CadGeometry.entityMeasureSummary(e, document.unit))
                    }
                }

                Text("Layer", style = MaterialTheme.typography.labelLarge, color = CadTextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    document.layers.forEach { l ->
                        FilterChip(
                            selected = e.layerName == l.name,
                            onClick = {
                                val next = reassignEntityLayer(e, l.name)
                                onUpdateEntity(next)
                            },
                            label = { Text(l.name) }
                        )
                    }
                }

                Text("Color Override", style = MaterialTheme.typography.labelLarge, color = CadTextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = e.colorAci == null,
                        onClick = { onUpdateEntity(reassignEntityColor(e, null)) },
                        label = { Text("ByLayer") }
                    )
                    AciColorPalette.forEach { (aci, col) ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(col)
                                .border(if (e.colorAci == aci) 3.dp else 1.dp, if (e.colorAci == aci) CadTextPrimary else CadBorder, CircleShape)
                                .clickable { onUpdateEntity(reassignEntityColor(e, aci)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PropRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = CadTextSecondary)
        Text(value, style = CadMonoStyle, color = CadTextPrimary, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeasurementSheet(
    unit: CadUnit,
    history: List<MeasurementResult>,
    onChangeUnit: (CadUnit) -> Unit,
    onStartMeasureTool: (CadTool) -> Unit,
    onDismiss: () -> Unit
) {
    var convValue by remember { mutableStateOf("100") }
    var targetUnit by remember { mutableStateOf(CadUnit.INCH) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CadSurface,
        contentColor = CadTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Measurement & Unit Converter", style = MaterialTheme.typography.titleLarge)

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(CadTool.MEASURE_DIST, CadTool.MEASURE_AREA, CadTool.MEASURE_ANGLE, CadTool.MEASURE_COORD).forEach { t ->
                    FilledTonalButton(
                        onClick = { onStartMeasureTool(t); onDismiss() },
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = CadCyanContainer, contentColor = CadCyan)
                    ) {
                        Text(t.label)
                    }
                }
            }

            Text("Drawing Units", style = MaterialTheme.typography.labelLarge, color = CadTextSecondary)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CadUnit.entries.forEach { u ->
                    FilterChip(
                        selected = unit == u,
                        onClick = { onChangeUnit(u) },
                        label = { Text("${u.label} (${u.symbol})") }
                    )
                }
            }

            Surface(color = CadSurfaceHigh, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Unit Converter", style = MaterialTheme.typography.titleSmall, color = CadCyan)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = convValue,
                            onValueChange = { convValue = it },
                            label = { Text(unit.symbol) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        val converted = convValue.toDoubleOrNull()?.let { unit.convert(it, targetUnit) } ?: 0.0
                        Column(modifier = Modifier.weight(1f)) {
                            Text("= ${"%.4f".format(converted)} ${targetUnit.symbol}", style = CadMonoStyle, color = CadTurquoise)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                CadUnit.entries.forEach { u ->
                                    TextButton(onClick = { targetUnit = u }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                        Text(u.symbol, color = if (targetUnit == u) CadCyan else CadTextTertiary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (history.isNotEmpty()) {
                Text("Recent Measurements", style = MaterialTheme.typography.labelLarge, color = CadTextSecondary)
                history.take(4).forEach { m ->
                    Surface(color = CadSurfaceHigh, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text(m.title, style = MaterialTheme.typography.labelMedium, color = CadTextSecondary)
                                Text(m.details, style = MaterialTheme.typography.labelSmall, color = CadTextTertiary)
                            }
                            Text(m.primaryValue, style = CadMonoStyle, color = CadAmber)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsExtrasSheet(
    document: CadDocument,
    activeHatch: HatchPattern,
    selectedCount: Int,
    onDismiss: () -> Unit,
    onInsertBlock: (String) -> Unit,
    onCreateBlock: (String) -> Unit,
    onSelectHatch: (HatchPattern) -> Unit,
    onQuickSelect: (SelectionFilterType) -> Unit,
    onApplyArray: (ArrayMode, Int, Int, Double, Double, Int) -> Unit,
    onSetUcs: (Vec2, Double) -> Unit
) {
    var blockName by remember { mutableStateOf("MY_BLOCK") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CadSurface,
        contentColor = CadTextPrimary
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item { Text("Blocks, Hatch, Select & Tools", style = MaterialTheme.typography.titleLarge) }
            item {
                Text("Insert Block", style = MaterialTheme.typography.labelLarge, color = CadCyan)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    document.blocks.forEach { blk ->
                        FilledTonalButton(onClick = { onInsertBlock(blk.name); onDismiss() }) {
                            Text(blk.name)
                        }
                    }
                }
            }
            item {
                Text("Create Block from Selection ($selectedCount selected)", style = MaterialTheme.typography.labelLarge, color = CadCyan)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = blockName, onValueChange = { blockName = it }, singleLine = true, label = { Text("Block name") }, modifier = Modifier.weight(1f))
                    Button(onClick = { onCreateBlock(blockName); onDismiss() }) { Text("Create") }
                }
            }
            item {
                Text("Hatch Pattern", style = MaterialTheme.typography.labelLarge, color = CadCyan)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HatchPattern.entries.forEach { hp ->
                        FilterChip(selected = activeHatch == hp, onClick = { onSelectHatch(hp) }, label = { Text(hp.label) })
                    }
                }
            }
            item {
                Text("Quick Select Filter", style = MaterialTheme.typography.labelLarge, color = CadCyan)
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SelectionFilterType.entries.forEach { f ->
                        SuggestionChip(onClick = { onQuickSelect(f); onDismiss() }, label = { Text(f.label) })
                    }
                }
            }
            item {
                Text("Array & UCS", style = MaterialTheme.typography.labelLarge, color = CadCyan)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { onApplyArray(ArrayMode.RECTANGULAR, 2, 3, 60.0, 60.0, 6); onDismiss() }) {
                        Text("2×3 Rect Array")
                    }
                    FilledTonalButton(onClick = { onApplyArray(ArrayMode.POLAR, 1, 1, 0.0, 0.0, 6); onDismiss() }) {
                        Text("6× Polar Array")
                    }
                    FilledTonalButton(onClick = { onSetUcs(Vec2(0.0, 0.0), 0.0); onDismiss() }) {
                        Text("Reset UCS")
                    }
                }
            }
        }
    }
}

@Composable
fun HelpAndSdkDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CadSurfaceHighest,
        title = { Text("DWG Engine & Shortcuts", color = CadCyan) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "DXF Engine (Active — Full R/W)",
                    style = MaterialTheme.typography.titleSmall,
                    color = CadTurquoise
                )
                Text(
                    "Complete native ASCII DXF R2010/R2013 parser & writer preserving layers, ACI colors, linetypes, lineweights, blocks, text, dimensions, hatches, and coordinates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CadTextSecondary
                )
                HorizontalDivider(color = CadBorder)
                Text(
                    "DWG Binary Engine (SDK Required)",
                    style = MaterialTheme.typography.titleSmall,
                    color = CadAmber
                )
                Text(
                    "Reading authentic AutoCAD .dwg binary headers (AC1009–AC1032) and embedded thumbnails works natively. Full binary entity R/W requires linking the licensed ODA Drawings SDK via JNI (implement DwgSdkAdapter in DwgEngine.kt).",
                    style = MaterialTheme.typography.bodySmall,
                    color = CadTextSecondary
                )
                HorizontalDivider(color = CadBorder)
                Text("Command Line Aliases", style = MaterialTheme.typography.titleSmall, color = CadCyan)
                Text(
                    "L Line • PL Pline • C Circle • A Arc • REC Rect • POL Poly • EL Ellipse • SPL Spline • H Hatch • M Move • CO Copy • RO Rotate • MI Mirror • SC Scale • TR Trim • EX Extend • O Offset • F Fillet • CHA Chamfer • J Join • X Explode • E Erase • DIM Linear • T Text • DI Dist • Z Zoom Extents • @dx,dy • @d<deg",
                    style = MaterialTheme.typography.labelSmall,
                    color = CadTextPrimary
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun reassignEntityLayer(e: CadEntity, layer: String): CadEntity = when (e) {
    is LineEntity -> e.copy(layerName = layer)
    is PolylineEntity -> e.copy(layerName = layer)
    is CircleEntity -> e.copy(layerName = layer)
    is ArcEntity -> e.copy(layerName = layer)
    is EllipseEntity -> e.copy(layerName = layer)
    is SplineEntity -> e.copy(layerName = layer)
    is PointEntity -> e.copy(layerName = layer)
    is RayEntity -> e.copy(layerName = layer)
    is DonutEntity -> e.copy(layerName = layer)
    is HatchEntity -> e.copy(layerName = layer)
    is TextEntity -> e.copy(layerName = layer)
    is DimensionEntity -> e.copy(layerName = layer)
    is LeaderEntity -> e.copy(layerName = layer)
    is BlockRefEntity -> e.copy(layerName = layer)
    is Solid3DEntity -> e.copy(layerName = layer)
}

private fun reassignEntityColor(e: CadEntity, aci: Int?): CadEntity = when (e) {
    is LineEntity -> e.copy(colorAci = aci)
    is PolylineEntity -> e.copy(colorAci = aci)
    is CircleEntity -> e.copy(colorAci = aci)
    is ArcEntity -> e.copy(colorAci = aci)
    is EllipseEntity -> e.copy(colorAci = aci)
    is SplineEntity -> e.copy(colorAci = aci)
    is PointEntity -> e.copy(colorAci = aci)
    is RayEntity -> e.copy(colorAci = aci)
    is DonutEntity -> e.copy(colorAci = aci)
    is HatchEntity -> e.copy(colorAci = aci)
    is TextEntity -> e.copy(colorAci = aci)
    is DimensionEntity -> e.copy(colorAci = aci)
    is LeaderEntity -> e.copy(colorAci = aci)
    is BlockRefEntity -> e.copy(colorAci = aci)
    is Solid3DEntity -> e.copy(colorAci = aci)
}
