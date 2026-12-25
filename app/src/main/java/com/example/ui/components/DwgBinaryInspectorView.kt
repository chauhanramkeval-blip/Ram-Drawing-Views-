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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.cad.io.DwgEngine
import com.example.cad.model.DwgHeaderInfo
import com.example.ui.theme.*
import java.util.Locale

/**
 * Responsive Material 3 DWG Binary Inspector view shown when opening a native binary .dwg file.
 * Prevents any text clipping/overflow, renders extracted PNG/BMP preview thumbnails when available,
 * and provides a direct SAF action to open a DXF file instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DwgBinaryInspectorView(
    fileName: String,
    header: DwgHeaderInfo?,
    previewBitmap: Bitmap?,
    onOpenDxfInstead: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showConvertGuide by remember { mutableStateOf(false) }
    val imageBitmap = remember(previewBitmap) { previewBitmap?.asImageBitmap() }
    val sizeText = remember(header?.fileSizeBytes) { formatDwgByteSize(header?.fileSizeBytes ?: 0L) }
    val previewLabel = remember(header, previewBitmap) {
        when {
            previewBitmap != null && header?.previewFormat != null -> "Present (${header.previewFormat})"
            previewBitmap != null -> "Present"
            header != null -> DwgEngine.previewStatusLabel(header)
            else -> "None"
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CadVoidBlack)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cyan-bordered DWG Binary Inspector Card
            Surface(
                color = CadCharcoal,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.5.dp, CadCyan, RoundedCornerShape(16.dp))
                    .testTag("dwg_inspector_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(CadCyanContainer)
                                .border(1.dp, CadCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Description,
                                contentDescription = "DWG binary inspector",
                                tint = CadCyan,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DWG BINARY INSPECTOR",
                                style = MaterialTheme.typography.titleMedium,
                                color = CadCyan,
                                fontWeight = FontWeight.Bold,
                                softWrap = true
                            )
                            Text(
                                text = fileName,
                                style = MaterialTheme.typography.bodySmall,
                                color = CadTextSecondary,
                                softWrap = true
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

                    HorizontalDivider(color = CadBorder)

                    // Embedded Preview Thumbnail Area
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "EMBEDDED PREVIEW",
                                style = MaterialTheme.typography.labelSmall,
                                color = CadTextSecondary,
                                fontWeight = FontWeight.Bold
                            )
                            if (previewBitmap != null) {
                                Text(
                                    text = "${previewBitmap.width}×${previewBitmap.height} px" +
                                        (header?.previewFormat?.let { " • $it" } ?: ""),
                                    style = CadMonoStyle.copy(color = CadTurquoise)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 160.dp, max = 260.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CadVoidBlack)
                                .border(1.dp, CadBorder, RoundedCornerShape(12.dp))
                                .testTag("dwg_preview_container"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (imageBitmap != null) {
                                Image(
                                    bitmap = imageBitmap,
                                    contentDescription = "Embedded DWG drawing preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 160.dp, max = 256.dp)
                                        .padding(8.dp)
                                        .testTag("dwg_preview_image")
                                )
                            } else {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ImageNotSupported,
                                        contentDescription = "Preview unavailable",
                                        tint = CadTextTertiary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                    Text(
                                        text = when {
                                            header?.previewFormat == "WMF" ->
                                                "Embedded WMF preview found, which cannot be rendered natively on Android."
                                            header?.hasEmbeddedPreview == true ->
                                                "Preview header detected, but no decodable PNG/BMP thumbnail stream was found."
                                            else ->
                                                "No embedded preview thumbnail is stored in this DWG file."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CadTextSecondary,
                                        textAlign = TextAlign.Center,
                                        softWrap = true
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = CadBorder)

                    // Metadata rows with softWrap = true so nothing ever clips or overflows
                    if (header != null) {
                        InspectorMetaRow(
                            label = "Format",
                            value = "${header.signature}  |  ${header.autoCadVersion}",
                            valueColor = CadTextPrimary
                        )
                        InspectorMetaRow(
                            label = "File Size",
                            value = sizeText,
                            valueColor = CadTextPrimary
                        )
                        InspectorMetaRow(
                            label = "Preview",
                            value = previewLabel,
                            valueColor = if (previewBitmap != null) CadTurquoise else CadTextSecondary
                        )
                        InspectorMetaRow(
                            label = "Maintenance",
                            value = "v${header.maintenanceVersion}  •  Code Page ${header.codePage}",
                            valueColor = CadTextSecondary
                        )
                    } else {
                        Text(
                            text = "DWG binary metadata unavailable.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = CadTextSecondary,
                            softWrap = true
                        )
                    }
                }
            }

            // Primary DXF Fallback Action Button
            Button(
                onClick = onOpenDxfInstead,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CadCyan,
                    contentColor = CadVoidBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("open_dxf_instead_button")
            ) {
                Icon(
                    Icons.Outlined.FolderOpen,
                    contentDescription = "Open DXF file",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Open DXF File Instead",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("dwg_inspector_back_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back to drawings",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Back to Drawings")
            }

            // Compact Conversion Help Card (opens expandable bottom sheet with exact steps)
            Surface(
                color = CadAmberContainer.copy(alpha = 0.48f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CadAmber.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .clickable { showConvertGuide = true }
                    .testTag("dwg_convert_guide_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = "Conversion help",
                        tint = CadAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "How to Convert to DXF",
                            style = MaterialTheme.typography.labelLarge,
                            color = CadAmber,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = "Tap for ODA File Converter & AutoCAD SAVEAS steps",
                            style = MaterialTheme.typography.bodySmall,
                            color = CadTextSecondary,
                            softWrap = true
                        )
                    }
                    Icon(
                        Icons.Outlined.ChevronRight,
                        contentDescription = "Open conversion guide",
                        tint = CadAmber,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (showConvertGuide) {
        ModalBottomSheet(
            onDismissRequest = { showConvertGuide = false },
            containerColor = CadCharcoal,
            contentColor = CadTextPrimary,
            dragHandle = { BottomSheetDefaults.DragHandle(color = CadBorder) },
            modifier = Modifier.testTag("dwg_convert_guide_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.SwapHoriz, "Convert DWG", tint = CadAmber, modifier = Modifier.size(22.dp))
                    Text(
                        text = "Convert ${header?.signature ?: "DWG"} to DXF",
                        style = MaterialTheme.typography.titleMedium,
                        color = CadAmber,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = "Native editing of proprietary binary .dwg files requires a licensed ODA Drawings SDK. Convert your file to DXF for full vector editing in Ram Drawing:",
                    style = MaterialTheme.typography.bodySmall,
                    color = CadTextSecondary,
                    softWrap = true
                )

                ConvertStepCard(
                    title = "Option 1 — ODA File Converter (Free)",
                    steps = listOf(
                        "1. Open ODA File Converter on desktop.",
                        "2. Set Input Folder to the directory containing your .dwg file and choose an Output Folder.",
                        "3. Select Output Version: 2018 ASCII DXF (or R2010 DXF).",
                        "4. Click Start to convert cleanly without losing layers or geometry."
                    )
                )

                ConvertStepCard(
                    title = "Option 2 — AutoCAD / DraftSight SAVEAS",
                    steps = listOf(
                        "1. Open the .dwg drawing in AutoCAD or DraftSight.",
                        "2. Type SAVEAS and press Enter.",
                        "3. Choose Files of type: AutoCAD 2018 DXF (*.dxf) or AutoCAD 2010 DXF (*.dxf).",
                        "4. Save and transfer the .dxf file to your Android device."
                    )
                )

                Button(
                    onClick = {
                        showConvertGuide = false
                        onOpenDxfInstead()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CadCyan, contentColor = CadVoidBlack),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("guide_open_dxf_button")
                ) {
                    Icon(Icons.Outlined.FolderOpen, "Open DXF", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open DXF File Instead", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ConvertStepCard(title: String, steps: List<String>) {
    Surface(
        color = CadSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CadBorder, RoundedCornerShape(10.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = CadTurquoise, fontWeight = FontWeight.SemiBold)
            steps.forEach { step ->
                Text(step, style = MaterialTheme.typography.bodySmall, color = CadTextPrimary, softWrap = true)
            }
        }
    }
}

@Composable
private fun InspectorMetaRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = CadTextTertiary,
            modifier = Modifier.width(88.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                color = valueColor
            ),
            softWrap = true,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatDwgByteSize(bytes: Long): String = when {
    bytes <= 0L -> "0 B"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}
