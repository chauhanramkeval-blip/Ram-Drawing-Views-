package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
@Composable
fun DwgBinaryInspectorView(
    fileName: String,
    header: DwgHeaderInfo?,
    previewBitmap: Bitmap?,
    onOpenDxfInstead: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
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
                                modifier = Modifier.border(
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

            // Helpful AC1032 Conversion Guide
            Surface(
                color = CadAmberContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, CadAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .testTag("dwg_convert_guide_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = "Conversion instructions",
                        tint = CadAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "How to Edit This AC1032 DWG File",
                            style = MaterialTheme.typography.labelLarge,
                            color = CadAmber,
                            fontWeight = FontWeight.Bold,
                            softWrap = true
                        )
                        Text(
                            text = "Full vector editing of proprietary binary .dwg files requires a licensed native SDK (ODA Drawings SDK). To edit this drawing natively in Ram Drawing:",
                            style = MaterialTheme.typography.bodySmall,
                            color = CadTextPrimary,
                            softWrap = true
                        )
                        Text(
                            text = "• ODA File Converter (Free): Select your folder, choose Output Version \"2018 ASCII DXF\" (or R2010 DXF), and click Convert.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CadTextSecondary,
                            softWrap = true
                        )
                        Text(
                            text = "• AutoCAD / DraftSight: Open the .dwg file, run SAVEAS, and choose \"AutoCAD 2018 DXF (*.dxf)\" or \"2010 DXF\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = CadTextSecondary,
                            softWrap = true
                        )
                        Text(
                            text = "• Then tap \"Open DXF File Instead\" above to view, edit, dimension, and export it natively.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CadTurquoise,
                            softWrap = true
                        )
                    }
                }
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
