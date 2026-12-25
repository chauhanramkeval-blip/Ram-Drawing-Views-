package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.cad.io.CadExportEngine
import com.example.cad.io.PaperSize
import com.example.ui.theme.*
import com.example.ui.viewmodel.CadEditorViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportPrintScreen(
    viewModel: CadEditorViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val doc = state.document

    var paperSize by remember { mutableStateOf(PaperSize.A3_LANDSCAPE) }
    var monochrome by remember { mutableStateOf(false) }
    var darkBg by remember { mutableStateOf(false) }
    var includeTitleBlock by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf<String?>(null) }

    val saveDxfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/dxf")
    ) { uri ->
        if (uri != null) {
            viewModel.saveDrawing(safUri = uri)
            status = "Saved DXF copy successfully."
        }
    }

    fun shareFile(file: File, mime: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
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
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
                },
                title = { Text("Export & Print") }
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
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(doc.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text("${doc.entities.size} entities • ${doc.layers.size} layers • Units: ${doc.unit.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Text("Sheet Size (PDF & Print)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaperSize.entries.forEach { ps ->
                    FilterChip(selected = paperSize == ps, onClick = { paperSize = ps }, label = { Text(ps.label) })
                }
            }

            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    ExportToggleRow("Monochrome (Black/White plot)", monochrome) { monochrome = it }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ExportToggleRow("Dark Blueprint Background", darkBg) { darkBg = it }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ExportToggleRow("Include Title Block & Border", includeTitleBlock) { includeTitleBlock = it }
                }
            }

            Button(
                onClick = {
                    scope.launch {
                        val file = withContext(Dispatchers.IO) {
                            CadExportEngine.exportPdf(
                                doc,
                                File(context.cacheDir, "exports/${doc.name}.pdf"),
                                paperSize, monochrome, darkBg, includeTitleBlock
                            )
                        }
                        status = "Exported PDF (${file.length() / 1024} KB)"
                        shareFile(file, "application/pdf")
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Outlined.PictureAsPdf, null)
                Spacer(Modifier.width(8.dp))
                Text("Export Vector PDF")
            }

            FilledTonalButton(
                onClick = {
                    scope.launch {
                        val file = withContext(Dispatchers.IO) {
                            CadExportEngine.exportPng(doc, File(context.cacheDir, "exports/${doc.name}.png"), 1920, 1080, darkBg, monochrome)
                        }
                        status = "Exported PNG (${file.length() / 1024} KB)"
                        shareFile(file, "image/png")
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Outlined.Image, null)
                Spacer(Modifier.width(8.dp))
                Text("Export High-Res PNG (1080p)")
            }

            FilledTonalButton(
                onClick = { saveDxfLauncher.launch("${doc.name}.dxf") },
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Outlined.FileDownload, null)
                Spacer(Modifier.width(8.dp))
                Text("Save As DXF (R2010 AC1024)")
            }

            OutlinedButton(
                onClick = { CadExportEngine.printDocument(context, doc, paperSize) },
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Icon(Icons.Outlined.Print, null)
                Spacer(Modifier.width(8.dp))
                Text("Print via Android Print Manager")
            }

            status?.let {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(12.dp))
                }
            }
        }
    }
}

@Composable
private fun ExportToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
