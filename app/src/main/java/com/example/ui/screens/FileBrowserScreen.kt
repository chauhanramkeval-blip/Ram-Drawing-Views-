package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.DrawingRecord
import com.example.ui.components.DrawingRecordCard
import com.example.ui.theme.*
import com.example.ui.viewmodel.HomeUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileBrowserScreen(
    initialMode: String,
    state: HomeUiState,
    onBack: () -> Unit,
    onOpenDrawing: (String) -> Unit,
    onImportUri: (android.net.Uri) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onRenameDrawing: (String, String) -> Unit,
    onDuplicateDrawing: (String) -> Unit,
    onDeleteDrawing: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(if (initialMode == "RECENT") "RECENT" else "ALL") }
    var renaming by remember { mutableStateOf<DrawingRecord?>(null) }
    var renameText by remember { mutableStateOf("") }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportUri(uri)
    }

    val filtered = remember(state.allDrawings, state.recentDrawings, search, filter) {
        val base = when (filter) {
            "RECENT" -> state.recentDrawings
            "DXF" -> state.allDrawings.filter { it.format.equals("DXF", true) }
            "DWG" -> state.allDrawings.filter { it.format.equals("DWG", true) }
            else -> state.allDrawings
        }
        if (search.isBlank()) base else base.filter { it.name.contains(search, ignoreCase = true) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(if (filter == "RECENT") "Recent Drawings" else "Drawing Browser") },
                actions = {
                    IconButton(onClick = { launcher.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Outlined.FileUpload, contentDescription = "Import CAD file", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search DXF or DWG files...") },
                leadingIcon = { Icon(Icons.Outlined.Search, null, tint = CadTextSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL" to "All (${state.allDrawings.size})", "RECENT" to "Recent", "DXF" to "DXF", "DWG" to "DWG").forEach { (key, label) ->
                    FilterChip(
                        selected = filter == key,
                        onClick = { filter = key },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AsyncImage(
                            model = R.drawable.img_empty_drawings,
                            contentDescription = "Empty browser",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(width = 200.dp, height = 140.dp).clip(RoundedCornerShape(14.dp))
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("No matching drawings found", style = MaterialTheme.typography.titleMedium, color = CadTextSecondary)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { launcher.launch(arrayOf("*/*")) }) {
                            Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Browse Device Files")
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    items(filtered, key = { it.id }) { rec ->
                        DrawingRecordCard(
                            record = rec,
                            onOpen = { onOpenDrawing(rec.id) },
                            onTogglePin = { onTogglePin(rec.id, rec.isPinned) },
                            onRename = { renameText = rec.name; renaming = rec },
                            onDuplicate = { onDuplicateDrawing(rec.id) },
                            onDelete = { onDeleteDrawing(rec.id) }
                        )
                    }
                }
            }
        }
    }

    renaming?.let { rec ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            containerColor = CadSurfaceHighest,
            title = { Text("Rename Drawing") },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { onRenameDrawing(rec.id, renameText); renaming = null }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } }
        )
    }
}
