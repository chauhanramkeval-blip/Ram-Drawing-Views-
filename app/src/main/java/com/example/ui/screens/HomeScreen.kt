package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.cad.model.CadUnit
import com.example.data.DrawingRecord
import com.example.ui.components.DrawingRecordCard
import com.example.ui.components.HelpAndSdkDialog
import com.example.ui.theme.*
import com.example.ui.viewmodel.HomeUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onOpenDrawing: (String) -> Unit,
    onOpenBrowser: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onCreateDrawing: (String, CadUnit) -> Unit,
    onImportUri: (android.net.Uri) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onRenameDrawing: (String, String) -> Unit,
    onDuplicateDrawing: (String) -> Unit,
    onDeleteDrawing: (String) -> Unit,
    onClearMessage: () -> Unit
) {
    var showNewDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var renamingRecord by remember { mutableStateOf<DrawingRecord?>(null) }
    var renameText by remember { mutableStateOf("") }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.statusMessage) {
        state.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            onClearMessage()
        }
    }

    val fileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onImportUri(uri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Architecture, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Ram Drawing", style = MaterialTheme.typography.titleLarge)
                            Text("Offline CAD Workstation", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showHelpDialog = true }, modifier = Modifier.testTag("home_help_button")) {
                        Icon(Icons.Outlined.HelpOutline, contentDescription = "Help & DWG engine info", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("home_settings_button")) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showNewDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Outlined.Add, null) },
                text = { Text("New Drawing") },
                modifier = Modifier.testTag("fab_new_drawing")
            )
        }
    ) { padding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWide = maxWidth >= 600.dp
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 960.dp)
                    .padding(horizontal = if (isWide) 24.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 96.dp, top = 6.dp)
            ) {
            // Hero Banner
            item {
                val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_cad_hero) else null
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(164.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, CadBorder, RoundedCornerShape(18.dp))
                        .clickable { showNewDialog = true }
                ) {
                    AsyncImage(
                        model = R.drawable.img_cad_hero,
                        contentDescription = "Architectural CAD blueprint preview",
                        placeholder = preview,
                        error = preview,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(CadVoidBlack.copy(alpha = 0.88f), CadVoidBlack.copy(alpha = 0.30f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(20.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(CadCyanContainer.copy(alpha = 0.9f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("DXF R2010 • DWG INSPECT • 3D", style = MaterialTheme.typography.labelSmall, color = CadCyan)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Precision CAD\non Mobile & Tablet",
                            style = MaterialTheme.typography.headlineMedium,
                            color = CadTextPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${state.allDrawings.size} local drawings ready offline",
                            style = MaterialTheme.typography.bodySmall,
                            color = CadTextSecondary
                        )
                    }
                }
            }

            // Primary Dashboard Actions
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Workspace Actions", style = MaterialTheme.typography.titleMedium, color = CadTextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        QuickActionTile(
                            icon = Icons.Outlined.NoteAdd,
                            label = "New Drawing",
                            accent = CadCyan,
                            modifier = Modifier.weight(1f).testTag("action_new_drawing"),
                            onClick = { showNewDialog = true }
                        )
                        QuickActionTile(
                            icon = Icons.Outlined.FolderOpen,
                            label = "Open DXF",
                            accent = CadTurquoise,
                            modifier = Modifier.weight(1f).testTag("action_open_dxf"),
                            onClick = { fileLauncher.launch(arrayOf("*/*")) }
                        )
                        QuickActionTile(
                            icon = Icons.Outlined.Description,
                            label = "Open DWG",
                            accent = CadAmber,
                            modifier = Modifier.weight(1f).testTag("action_open_dwg"),
                            onClick = { fileLauncher.launch(arrayOf("*/*")) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        QuickActionTile(
                            icon = Icons.Outlined.FileUpload,
                            label = "Import Files",
                            accent = CadBlue,
                            modifier = Modifier.weight(1f).testTag("action_import"),
                            onClick = { fileLauncher.launch(arrayOf("*/*")) }
                        )
                        QuickActionTile(
                            icon = Icons.Outlined.GridView,
                            label = "All Drawings",
                            accent = CadTextPrimary,
                            modifier = Modifier.weight(1f).testTag("action_all_drawings"),
                            onClick = { onOpenBrowser("ALL") }
                        )
                        QuickActionTile(
                            icon = Icons.Outlined.History,
                            label = "Recent Files",
                            accent = CadViolet,
                            modifier = Modifier.weight(1f).testTag("action_recent"),
                            onClick = { onOpenBrowser("RECENT") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        QuickActionTile(
                            icon = Icons.Outlined.Settings,
                            label = "Settings",
                            accent = CadTextSecondary,
                            modifier = Modifier.weight(1f).testTag("action_settings"),
                            onClick = onOpenSettings
                        )
                        QuickActionTile(
                            icon = Icons.Outlined.BuildCircle,
                            label = "DWG Engine",
                            accent = CadTurquoise,
                            modifier = Modifier.weight(1f).testTag("action_sdk_info"),
                            onClick = { showHelpDialog = true }
                        )
                        QuickActionTile(
                            icon = Icons.Outlined.HelpOutline,
                            label = "Help",
                            accent = CadCyan,
                            modifier = Modifier.weight(1f).testTag("action_help"),
                            onClick = { showHelpDialog = true }
                        )
                    }
                }
            }

            // Recent Drawings Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent Drawings", style = MaterialTheme.typography.titleMedium, color = CadTextSecondary)
                    TextButton(onClick = { onOpenBrowser("ALL") }) {
                        Text("See All", color = CadCyan)
                    }
                }
            }

            if (state.recentDrawings.isEmpty()) {
                item {
                    Surface(
                        color = CadSurface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, CadBorder, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            AsyncImage(
                                model = R.drawable.img_empty_drawings,
                                contentDescription = "No drawings yet",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(width = 180.dp, height = 120.dp).clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(Modifier.height(12.dp))
                            Text("Start Your First Blueprint", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Create a blank DXF drawing or import an existing CAD file via Storage Access Framework.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CadTextSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else if (isWide) {
                val rows = state.recentDrawings.take(8).chunked(2)
                items(rows) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { rec ->
                            DrawingRecordCard(
                                record = rec,
                                onOpen = { onOpenDrawing(rec.id) },
                                onTogglePin = { onTogglePin(rec.id, rec.isPinned) },
                                onRename = { renameText = rec.name; renamingRecord = rec },
                                onDuplicate = { onDuplicateDrawing(rec.id) },
                                onDelete = { onDeleteDrawing(rec.id) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else {
                items(state.recentDrawings.take(6), key = { it.id }) { rec ->
                    DrawingRecordCard(
                        record = rec,
                        onOpen = { onOpenDrawing(rec.id) },
                        onTogglePin = { onTogglePin(rec.id, rec.isPinned) },
                        onRename = { renameText = rec.name; renamingRecord = rec },
                        onDuplicate = { onDuplicateDrawing(rec.id) },
                        onDelete = { onDeleteDrawing(rec.id) }
                    )
                }
            }
        }
        }
    }

    if (showNewDialog) {
        NewDrawingDialog(
            defaultUnit = state.defaultUnit,
            onDismiss = { showNewDialog = false },
            onCreate = { name, unit ->
                showNewDialog = false
                onCreateDrawing(name, unit)
            }
        )
    }

    if (showHelpDialog) {
        HelpAndSdkDialog(onDismiss = { showHelpDialog = false })
    }

    renamingRecord?.let { rec ->
        AlertDialog(
            onDismissRequest = { renamingRecord = null },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = { Text("Rename Drawing") },
            text = {
                OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true, label = { Text("Drawing Name") })
            },
            confirmButton = {
                TextButton(onClick = { onRenameDrawing(rec.id, renameText); renamingRecord = null }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renamingRecord = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(82.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(7.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}

@Composable
private fun NewDrawingDialog(
    defaultUnit: CadUnit,
    onDismiss: () -> Unit,
    onCreate: (String, CadUnit) -> Unit
) {
    var name by remember { mutableStateOf("Sheet_${System.currentTimeMillis() % 1000}") }
    var unit by remember { mutableStateOf(defaultUnit) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        title = { Text("New CAD Drawing") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Drawing Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_drawing_name_input")
                )
                Text("Units", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(CadUnit.MM, CadUnit.CM, CadUnit.M, CadUnit.INCH, CadUnit.FEET).forEach { u ->
                        FilterChip(
                            selected = unit == u,
                            onClick = { unit = u },
                            label = { Text(u.symbol) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, unit) },
                modifier = Modifier.testTag("confirm_new_drawing_button")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
