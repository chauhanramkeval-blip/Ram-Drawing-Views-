package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.cad.io.DwgEngine
import com.example.cad.model.CadUnit
import com.example.ui.theme.*
import com.example.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit
) {
    val s by viewModel.settings.collectAsState()

    Scaffold(
        containerColor = CadCharcoal,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CadCharcoal, titleContentColor = CadTextPrimary),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                },
                title = { Text("CAD Settings") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Default Drawing Units", style = MaterialTheme.typography.labelLarge, color = CadCyan)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CadUnit.entries.forEach { u ->
                    FilterChip(
                        selected = s.defaultUnit == u,
                        onClick = { viewModel.update { it.copy(defaultUnit = u) } },
                        label = { Text("${u.label} (${u.symbol})") }
                    )
                }
            }

            Surface(color = CadSurface, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    SettingSwitch("Show CAD Grid", s.gridVisible) { v -> viewModel.update { it.copy(gridVisible = v) } }
                    HorizontalDivider(color = CadBorder)
                    SettingSwitch("Object Snap (OSNAP)", s.osnapEnabled) { v -> viewModel.update { it.copy(osnapEnabled = v) } }
                    HorizontalDivider(color = CadBorder)
                    SettingSwitch("Grid Snap", s.gridSnapEnabled) { v -> viewModel.update { it.copy(gridSnapEnabled = v) } }
                    HorizontalDivider(color = CadBorder)
                    SettingSwitch("Ortho Mode (0°/90°)", s.orthoEnabled) { v -> viewModel.update { it.copy(orthoEnabled = v) } }
                    HorizontalDivider(color = CadBorder)
                    SettingSwitch("Polar Tracking", s.polarEnabled) { v -> viewModel.update { it.copy(polarEnabled = v) } }
                    HorizontalDivider(color = CadBorder)
                    SettingSwitch("Dynamic Input Coordinates", s.dynamicInput) { v -> viewModel.update { it.copy(dynamicInput = v) } }
                    HorizontalDivider(color = CadBorder)
                    SettingSwitch("Display Lineweights", s.showLineWeights) { v -> viewModel.update { it.copy(showLineWeights = v) } }
                    HorizontalDivider(color = CadBorder)
                    SettingSwitch("Full-Screen Crosshair", s.crosshairFullScreen) { v -> viewModel.update { it.copy(crosshairFullScreen = v) } }
                }
            }

            Surface(color = CadSurface, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Grid Spacing: ${s.gridSpacing.toInt()} ${s.defaultUnit.symbol}", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = s.gridSpacing.toFloat().coerceIn(5f, 100f),
                        onValueChange = { v -> viewModel.update { it.copy(gridSpacing = v.toDouble()) } },
                        valueRange = 5f..100f
                    )
                    Text("Default Fillet Radius: ${"%.1f".format(s.defaultFilletRadius)}", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = s.defaultFilletRadius.toFloat().coerceIn(0f, 50f),
                        onValueChange = { v -> viewModel.update { it.copy(defaultFilletRadius = v.toDouble()) } },
                        valueRange = 0f..50f
                    )
                    Text("Default Offset Distance: ${"%.1f".format(s.defaultOffsetDist)}", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = s.defaultOffsetDist.toFloat().coerceIn(1f, 80f),
                        onValueChange = { v -> viewModel.update { it.copy(defaultOffsetDist = v.toDouble()) } },
                        valueRange = 1f..80f
                    )
                }
            }

            // Honest CAD Engine Status Card
            Surface(
                color = CadSurface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, CadAmber.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("CAD File Engine Status", style = MaterialTheme.typography.titleSmall, color = CadAmber)
                    Text("DXF Engine: Active (Full R/W • AC1024)", style = MaterialTheme.typography.bodySmall, color = CadTurquoise)
                    Text("DWG Binary Engine: ${DwgEngine.adapter.sdkName}", style = MaterialTheme.typography.bodySmall, color = CadTextSecondary)
                    Text(
                        "Native .dwg entity editing requires linking the licensed ODA Drawings SDK (.so + JNI) via the DwgSdkAdapter interface in DwgEngine.kt. Header parsing and embedded preview extraction are built in.",
                        style = MaterialTheme.typography.labelSmall,
                        color = CadTextTertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = CadTextPrimary)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
