package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.example.cad.engine.ViewPreset3D
import com.example.cad.model.CadBooleanOp
import com.example.cad.model.Solid3DKind
import com.example.ui.canvas.Cad3DViewportCanvas
import com.example.ui.theme.*
import com.example.ui.viewmodel.CadEditorViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Workspace3DScreen(
    viewModel: CadEditorViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    var yaw by remember { mutableFloatStateOf(45f) }
    var pitch by remember { mutableFloatStateOf(32f) }
    var zoom by remember { mutableFloatStateOf(1.1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var wireframeOnly by remember { mutableStateOf(false) }

    val selectedSolid = remember(state.solids3D, state.selected3DSolidId) {
        state.solids3D.firstOrNull { it.id == state.selected3DSolidId } ?: state.solids3D.lastOrNull()
    }

    Scaffold(
        containerColor = CadVoidBlack,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CadCharcoal, titleContentColor = CadTextPrimary),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back to 2D")
                    }
                },
                title = {
                    Column {
                        Text("3D CAD Workspace", style = MaterialTheme.typography.titleMedium)
                        Text("${state.solids3D.size} solid(s) • Drag to Orbit • Pinch to Zoom", style = MaterialTheme.typography.labelSmall, color = CadTurquoise)
                    }
                },
                actions = {
                    IconButton(onClick = { wireframeOnly = !wireframeOnly }) {
                        Icon(
                            if (wireframeOnly) Icons.Outlined.GridOn else Icons.Outlined.ViewInAr,
                            contentDescription = "Toggle wireframe",
                            tint = CadCyan
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(CadCharcoal)
        ) {
            // View Presets Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CadSurface)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ViewPreset3D.entries.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = { yaw = preset.yawDeg; pitch = preset.pitchDeg },
                        label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // 3D Viewport
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Cad3DViewportCanvas(
                    solids = state.solids3D,
                    selectedSolidId = selectedSolid?.id,
                    yawDeg = yaw,
                    pitchDeg = pitch,
                    zoom = zoom,
                    panOffset = pan,
                    wireframeOnly = wireframeOnly,
                    onOrbitPanZoom = { dYaw, dPitch, zf, p ->
                        yaw += dYaw
                        pitch = (pitch + dPitch).coerceIn(-85f, 89f)
                        zoom = (zoom * zf).coerceIn(0.35f, 4.5f)
                        pan += p
                    }
                )

                Surface(
                    color = CadCharcoal.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .border(1.dp, CadBorder, RoundedCornerShape(8.dp))
                ) {
                    Text(
                        text = "Yaw ${yaw.toInt()}° • Pitch ${pitch.toInt()}° • ${"%.1f".format(zoom)}×",
                        style = MaterialTheme.typography.labelSmall,
                        color = CadCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Bottom 3D Modeling Controls
            Surface(
                color = CadSurface,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Create Solid Ops
                    Text("3D Modeling", style = MaterialTheme.typography.labelMedium, color = CadTextSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Solid3DKind.entries.forEach { kind ->
                            FilledTonalButton(
                                onClick = { viewModel.addSolid3D(kind) },
                                colors = ButtonDefaults.filledTonalButtonColors(containerColor = CadCyanContainer, contentColor = CadCyan)
                            ) {
                                Text(kind.label)
                            }
                        }
                    }

                    // Boolean Ops + Transforms
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CadBooleanOp.entries.filter { it != CadBooleanOp.NONE }.forEach { op ->
                            FilterChip(
                                selected = selectedSolid?.booleanOp == op,
                                onClick = { viewModel.applyBooleanOpToSelected3D(op) },
                                label = { Text(op.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        selectedSolid?.let { solid ->
                            SuggestionChip(
                                onClick = { viewModel.updateSolid3D(solid.id) { it.copy(rotationZDeg = it.rotationZDeg + 15.0) } },
                                label = { Text("Rotate Z +15°") }
                            )
                            SuggestionChip(
                                onClick = { viewModel.updateSolid3D(solid.id) { it.copy(offset3D = it.offset3D.copy(z = it.offset3D.z + 15.0)) } },
                                label = { Text("Move Z +15") }
                            )
                        }
                    }

                    selectedSolid?.let { solid ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Extrude H: ${solid.height.toInt()}", style = MaterialTheme.typography.labelSmall, color = CadTurquoise)
                            Slider(
                                value = solid.height.toFloat().coerceIn(5f, 180f),
                                onValueChange = { h -> viewModel.updateSolid3D(solid.id) { it.copy(height = h.toDouble()) } },
                                valueRange = 5f..180f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
