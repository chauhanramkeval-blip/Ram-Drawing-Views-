package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dwgpro.engine.DwgEngineManager
import com.dwgpro.engine.DwgErrorHandler
import com.dwgpro.engine.DwgVersionDetector
import com.example.cad.io.DwgConversionService
import com.example.cad.io.DwgEngine
import com.example.cad.io.DwgLoadProgress
import com.example.cad.io.LibreDwgNativeBridge
import com.example.cad.model.DwgHeaderInfo
import com.example.ui.theme.*
import java.util.Locale

/**
 * Compact, non-blocking floating banner shown inside the interactive CAD canvas when an
 * AC1000–AC1032 binary DWG file is opened without decoded vector entities yet.
 * Users keep full pan/zoom + Draw/Modify access and can trigger 1-tap Auto-DXF conversion
 * or open the optional File Info bottom sheet anytime.
 */
@Composable
fun DwgAutoConvertBanner(
    header: DwgHeaderInfo,
    hasUnderlay: Boolean,
    showUnderlay: Boolean,
    isConverting: Boolean,
    onConvertAutoDxf: () -> Unit,
    onToggleUnderlay: () -> Unit,
    onOpenFileInfo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CadCharcoal.copy(alpha = 0.94f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, CadAmber.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
            .testTag("dwg_auto_convert_banner")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoFixHigh,
                    contentDescription = "Auto-DXF available",
                    tint = CadAmber,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${header.signature} • ${header.autoCadVersion}",
                        style = MaterialTheme.typography.labelMedium,
                        color = CadAmber,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (hasUnderlay) {
                            "Preview underlay active — draw/trace or convert to full vectors"
                        } else {
                            "Interactive canvas ready — convert to unlock original DWG vectors"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = CadTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dwg_banner_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss banner",
                        tint = CadTextTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onConvertAutoDxf,
                    enabled = !isConverting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CadCyan,
                        contentColor = CadVoidBlack
                    ),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("convert_open_auto_dxf_button")
                ) {
                    Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isConverting) "Converting..." else "Convert & Open (Auto-DXF)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (hasUnderlay) {
                    Surface(
                        color = if (showUnderlay) CadTurquoiseContainer else CadSurfaceHigh,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .border(
                                1.dp,
                                if (showUnderlay) CadTurquoise else CadBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onToggleUnderlay() }
                            .padding(horizontal = 10.dp)
                            .testTag("dwg_toggle_underlay_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (showUnderlay) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = "Toggle preview underlay",
                                tint = if (showUnderlay) CadTurquoise else CadTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Surface(
                    color = CadSurfaceHigh,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .border(1.dp, CadBorder, RoundedCornerShape(8.dp))
                        .clickable { onOpenFileInfo() }
                        .padding(horizontal = 10.dp)
                        .testTag("dwg_open_file_info_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "File Info",
                            tint = CadCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Optional Material 3 "File Info" bottom sheet replacing the old dead-end blocking
 * DWG Binary Inspector screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DwgFileInfoSheet(
    fileName: String,
    header: DwgHeaderInfo?,
    previewBitmap: Bitmap?,
    converterUrl: String,
    onConvertAutoDxf: () -> Unit,
    onConfigureConverter: () -> Unit,
    onOpenDxfInstead: () -> Unit,
    onDismiss: () -> Unit
) {
    val imageBitmap = remember(previewBitmap) { previewBitmap?.asImageBitmap() }
    val sizeText = remember(header?.fileSizeBytes) { formatDwgSheetBytes(header?.fileSizeBytes ?: 0L) }
    val previewLabel = remember(header, previewBitmap) {
        when {
            previewBitmap != null && header?.previewFormat != null -> "Present (${header.previewFormat})"
            previewBitmap != null -> "Present"
            header != null -> DwgEngine.previewStatusLabel(header)
            else -> "None"
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CadCharcoal,
        contentColor = CadTextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CadBorder) },
        modifier = Modifier.testTag("dwg_file_info_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.Description, "File Info", tint = CadCyan, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "File Info",
                        style = MaterialTheme.typography.titleMedium,
                        color = CadCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = CadTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (header != null) {
                    Surface(
                        color = if (header.isSupportedBinary) CadCyanContainer else CadCoralContainer,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .wrapContentWidth(unbounded = true)
                            .border(
                                1.dp,
                                if (header.isSupportedBinary) CadCyan.copy(alpha = 0.6f) else CadCoral,
                                RoundedCornerShape(6.dp)
                            )
                    ) {
                        Text(
                            text = header.signature,
                            style = CadMonoStyle.copy(
                                color = if (header.isSupportedBinary) CadCyan else CadCoral,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (imageBitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 210.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CadVoidBlack)
                        .border(1.dp, CadBorder, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = "Embedded DWG preview thumbnail",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 204.dp)
                            .padding(8.dp)
                    )
                }
            }

            HorizontalDivider(color = CadBorder)

            if (header != null) {
                val engineDiag = remember { DwgEngineManager.currentDiagnostics() }
                val versionInfo = remember(header.signature, engineDiag.activeBackendKind) {
                    DwgVersionDetector.evaluateSignature(header.signature, engineDiag.activeBackendKind)
                }
                val compatText = when {
                    versionInfo.activeBackendReadSupported && versionInfo.activeBackendWriteSupported -> "Native Read + Write"
                    versionInfo.activeBackendReadSupported -> "Native Read-Only"
                    versionInfo.odaSupportedRead -> "Requires SDK (ODA R/W) or Auto-DXF"
                    else -> "Unsupported / Conversion Required"
                }
                SheetInfoRow("Format", "${header.signature}  |  ${header.autoCadVersion}", CadTextPrimary)
                SheetInfoRow("Compatibility", compatText, if (versionInfo.activeBackendReadSupported) CadTurquoise else CadAmber)
                SheetInfoRow("File Size", sizeText, CadTextPrimary)
                SheetInfoRow("Preview", previewLabel, if (previewBitmap != null) CadTurquoise else CadTextSecondary)
                SheetInfoRow("Sections", if (header.sectionCount > 0) "${header.sectionCount} detected" else "Container packed", CadTextSecondary)
                SheetInfoRow("Maintenance", "v${header.maintenanceVersion}  •  Code Page ${header.codePage}", CadTextSecondary)
                SheetInfoRow(
                    "CAD Engine",
                    engineDiag.activeBackendKind.displayName,
                    if (engineDiag.initialized) CadTurquoise else CadAmber
                )
                SheetInfoRow(
                    "ABI Target",
                    engineDiag.configuredAbis.joinToString(", ").ifBlank { "arm64-v8a" },
                    CadTextSecondary
                )
                engineDiag.lastError?.let { err ->
                    SheetInfoRow(
                        "Engine Status",
                        DwgErrorHandler.userFriendlyMessage(err),
                        CadAmber
                    )
                }
                SheetInfoRow(
                    "Native Bridge",
                    LibreDwgNativeBridge.engineName,
                    if (LibreDwgNativeBridge.isNativeAvailable) CadTurquoise else CadTextTertiary
                )
                SheetInfoRow(
                    "Auto-DXF API",
                    if (converterUrl.isNotBlank()) converterUrl else "Not configured (optional)",
                    if (converterUrl.isNotBlank()) CadCyan else CadTextTertiary
                )
            } else {
                Text(
                    text = "This drawing is stored in standard editable DXF vector format.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CadTextSecondary
                )
            }

            HorizontalDivider(color = CadBorder)

            if (header != null && header.isSupportedBinary) {
                Button(
                    onClick = {
                        onDismiss()
                        onConvertAutoDxf()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CadCyan, contentColor = CadVoidBlack),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sheet_convert_auto_dxf_button")
                ) {
                    Icon(Icons.Outlined.Sync, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Convert & Open (Auto-DXF)", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onConfigureConverter()
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sheet_configure_converter_button")
                ) {
                    Icon(Icons.Outlined.CloudUpload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (converterUrl.isBlank()) "Set Auto-DXF Converter URL" else "Edit Converter URL")
                }
            }

            TextButton(
                onClick = {
                    onDismiss()
                    onOpenDxfInstead()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sheet_open_dxf_button")
            ) {
                Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Import DXF File from Device")
            }
        }
    }
}

/**
 * Clean dialog to configure an optional HTTPS LibreDWG / Cloud `dwg2dxf` conversion endpoint.
 */
@Composable
fun DwgConverterConfigDialog(
    currentUrl: String,
    onSaveAndConvert: (String) -> Unit,
    onOpenDxfInstead: () -> Unit,
    onDismiss: () -> Unit
) {
    var urlInput by remember(currentUrl) { mutableStateOf(currentUrl) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CadCharcoal,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.CloudUpload, null, tint = CadCyan)
                Text("Auto-DXF Converter Setup", color = CadCyan, style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Offline LibreDWG native libraries (.so) are not bundled in this APK. Enter a LibreDWG dwg2dxf REST endpoint URL to automatically convert AC1032 .dwg files into full editable DXF vectors, or keep tracing right over the preview canvas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = CadTextSecondary,
                    softWrap = true
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = {
                        urlInput = it
                        errorMsg = null
                    },
                    label = { Text("Converter Endpoint URL") },
                    placeholder = { Text("https://your-server.example/convert/dwg-to-dxf") },
                    singleLine = true,
                    isError = errorMsg != null,
                    supportingText = errorMsg?.let { msg -> { Text(msg, color = CadCoral) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dwg_converter_url_input")
                )
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenDxfInstead()
                    },
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Or pick an existing .dxf file")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val res = DwgConversionService.validateEndpointUrl(urlInput)
                    if (res.isSuccess) {
                        onSaveAndConvert(urlInput.trim())
                    } else {
                        errorMsg = res.exceptionOrNull()?.message ?: "Enter a valid https:// URL"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CadCyan, contentColor = CadVoidBlack),
                modifier = Modifier.testTag("dwg_converter_save_button")
            ) {
                Text("Save & Convert", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

/**
 * Smooth dark CAD loading & conversion progress overlay for large (10–25+ MB) DWG/DXF files.
 */
@Composable
fun DwgProgressOverlay(
    progress: DwgLoadProgress?,
    modifier: Modifier = Modifier
) {
    val stage = progress?.stage ?: "Opening drawing..."
    val detail = progress?.detail.orEmpty()
    val fraction = progress?.fraction?.coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CadVoidBlack.copy(alpha = 0.78f))
            .testTag("dwg_progress_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = CadCharcoal,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .widthIn(min = 260.dp, max = 340.dp)
                .border(1.dp, CadCyan.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                .padding(20.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Architecture,
                    contentDescription = null,
                    tint = CadCyan,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = stage,
                    style = MaterialTheme.typography.titleSmall,
                    color = CadTextPrimary,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                if (fraction != null && fraction > 0.01f) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        color = CadCyan,
                        trackColor = CadSurfaceHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = "${(fraction * 100).toInt()}%" + (if (detail.isNotBlank()) "  •  $detail" else ""),
                        style = CadMonoStyle.copy(color = CadTurquoise),
                        textAlign = TextAlign.Center
                    )
                } else {
                    LinearProgressIndicator(
                        color = CadCyan,
                        trackColor = CadSurfaceHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    if (detail.isNotBlank()) {
                        Text(
                            text = detail,
                            style = CadMonoStyle.copy(color = CadTextSecondary),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetInfoRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = CadTextTertiary,
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                color = valueColor,
                fontWeight = FontWeight.Medium
            ),
            softWrap = true,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatDwgSheetBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}
