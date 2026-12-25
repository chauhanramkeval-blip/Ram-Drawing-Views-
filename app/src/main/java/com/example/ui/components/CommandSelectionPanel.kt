package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.cad.command.CadCommandCategory
import com.example.cad.command.CadCommandDescriptor
import com.example.cad.command.CommandHistoryEntry
import com.example.cad.command.CommandRegistry
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CommandFilterTab(val label: String, val category: CadCommandCategory? = null) {
    ALL("All"),
    FAVORITES("Favorites"),
    RECENT("Recent"),
    DRAW("Draw", CadCommandCategory.DRAW),
    MODIFY("Modify", CadCommandCategory.MODIFY),
    ANNOTATION("Annotation", CadCommandCategory.ANNOTATION),
    MEASUREMENT("Measure", CadCommandCategory.MEASUREMENT),
    VIEW("View", CadCommandCategory.VIEW),
    LAYERS("Layers", CadCommandCategory.LAYERS)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandSelectionPanel(
    favoriteIds: Set<String>,
    recentIds: List<String>,
    lastCommand: CadCommandDescriptor?,
    onSelectCommand: (CadCommandDescriptor) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onRepeatLast: () -> Unit,
    onOpenHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf(CommandFilterTab.ALL) }

    val favoriteCommands = remember(favoriteIds) {
        favoriteIds.mapNotNull { CommandRegistry.findById(it) }
    }
    val recentCommands = remember(recentIds) {
        recentIds.mapNotNull { CommandRegistry.findById(it) }
    }

    val filteredCommands = remember(searchQuery, activeTab, favoriteIds, recentIds) {
        when {
            searchQuery.isNotBlank() -> CommandRegistry.search(searchQuery, activeTab.category)
            activeTab == CommandFilterTab.FAVORITES -> favoriteCommands
            activeTab == CommandFilterTab.RECENT -> recentCommands
            activeTab.category != null -> CommandRegistry.byCategory(activeTab.category!!)
            else -> CommandRegistry.allCommands
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CadCharcoal,
        contentColor = CadTextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CadBorder) },
        modifier = Modifier.testTag("command_selection_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CAD COMMANDS",
                        style = MaterialTheme.typography.titleMedium,
                        color = CadCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${CommandRegistry.allCommands.size} commands with AutoCAD aliases",
                        style = MaterialTheme.typography.labelSmall,
                        color = CadTextSecondary
                    )
                }
                if (lastCommand != null) {
                    Surface(
                        color = CadTurquoiseContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .border(1.dp, CadTurquoise.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .clickable {
                                onRepeatLast()
                                onDismiss()
                            }
                            .testTag("repeat_last_command_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Replay, "Repeat last", tint = CadTurquoise, modifier = Modifier.size(16.dp))
                            Text(lastCommand.name, style = MaterialTheme.typography.labelSmall, color = CadTurquoise)
                        }
                    }
                }
                IconButton(onClick = {
                    onDismiss()
                    onOpenHistory()
                }, modifier = Modifier.testTag("open_command_history_button")) {
                    Icon(Icons.Outlined.History, "Command history", tint = CadTextSecondary)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_command_panel_button")) {
                    Icon(Icons.Outlined.Close, "Close commands", tint = CadTextSecondary)
                }
            }

            // Instant Search Field
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CadCanvasDark)
                    .border(1.dp, if (searchQuery.isNotEmpty()) CadCyan else CadBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, "Search commands", tint = CadCyan, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search name or alias (L, PL, C, REC, M, CO, TR, D...)",
                            style = MaterialTheme.typography.bodySmall,
                            color = CadTextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = CadTextPrimary),
                        cursorBrush = SolidColor(CadCyan),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("command_search_input")
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }, modifier = Modifier.testTag("clear_command_search")) {
                        Icon(Icons.Outlined.Close, "Clear search", tint = CadTextSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Category Filter Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CommandFilterTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Surface(
                        color = if (selected) CadCyanContainer else CadSurface,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .border(1.dp, if (selected) CadCyan else CadBorder, RoundedCornerShape(8.dp))
                            .clickable { activeTab = tab }
                            .testTag("cmd_filter_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = when (tab) {
                                CommandFilterTab.FAVORITES -> "★ ${tab.label} (${favoriteIds.size})"
                                CommandFilterTab.RECENT -> "${tab.label} (${recentIds.size})"
                                else -> tab.label
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) CadCyan else CadTextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Command List
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (searchQuery.isBlank() && activeTab == CommandFilterTab.ALL) {
                    if (recentCommands.isNotEmpty()) {
                        item(key = "hdr_recent") { SectionHeader("RECENTLY USED", CadTurquoise) }
                        items(recentCommands.take(4), key = { "rec_${it.id}" }) { cmd ->
                            CommandListRow(
                                command = cmd,
                                isFavorite = cmd.id in favoriteIds,
                                onSelect = {
                                    onSelectCommand(cmd)
                                    onDismiss()
                                },
                                onToggleFavorite = { onToggleFavorite(cmd.id) }
                            )
                        }
                    }
                    if (favoriteCommands.isNotEmpty()) {
                        item(key = "hdr_fav") { SectionHeader("FAVORITES", CadAmber) }
                        items(favoriteCommands, key = { "fav_${it.id}" }) { cmd ->
                            CommandListRow(
                                command = cmd,
                                isFavorite = true,
                                onSelect = {
                                    onSelectCommand(cmd)
                                    onDismiss()
                                },
                                onToggleFavorite = { onToggleFavorite(cmd.id) }
                            )
                        }
                    }
                    CadCommandCategory.entries.forEach { cat ->
                        val cmds = CommandRegistry.byCategory(cat)
                        item(key = "hdr_${cat.name}") {
                            SectionHeader("${cat.label.uppercase()} COMMANDS (${cmds.size})", categoryAccent(cat))
                        }
                        items(cmds, key = { "cat_${cat.name}_${it.id}" }) { cmd ->
                            CommandListRow(
                                command = cmd,
                                isFavorite = cmd.id in favoriteIds,
                                onSelect = {
                                    onSelectCommand(cmd)
                                    onDismiss()
                                },
                                onToggleFavorite = { onToggleFavorite(cmd.id) }
                            )
                        }
                    }
                } else if (filteredCommands.isEmpty()) {
                    item(key = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when (activeTab) {
                                    CommandFilterTab.FAVORITES -> "No favorite commands yet. Tap ★ on any command."
                                    CommandFilterTab.RECENT -> "No recently used commands yet."
                                    else -> "No commands matching '$searchQuery'"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = CadTextSecondary
                            )
                        }
                    }
                } else {
                    items(filteredCommands, key = { "flt_${it.id}" }) { cmd ->
                        CommandListRow(
                            command = cmd,
                            isFavorite = cmd.id in favoriteIds,
                            onSelect = {
                                onSelectCommand(cmd)
                                onDismiss()
                            },
                            onToggleFavorite = { onToggleFavorite(cmd.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, color: Color) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp, start = 2.dp)
    )
}

@Composable
private fun CommandListRow(
    command: CadCommandDescriptor,
    isFavorite: Boolean,
    onSelect: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val accent = categoryAccent(command.category)
    Surface(
        color = CadSurface,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CadBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onSelect)
            .testTag("cmd_item_${command.id.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = commandIcon(command.iconKey),
                    contentDescription = command.name,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = command.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = CadTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    if (command.aliases.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .background(CadSurfaceHigh, RoundedCornerShape(4.dp))
                                .border(1.dp, CadBorder, RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = command.aliases.joinToString(" / "),
                                style = CadMonoStyle.copy(color = accent),
                                maxLines = 1
                            )
                        }
                    }
                }
                Text(
                    text = command.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = CadTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.testTag("cmd_fav_${command.id.lowercase()}")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = if (isFavorite) "Remove ${command.name} from favorites" else "Add ${command.name} to favorites",
                    tint = if (isFavorite) CadAmber else CadTextTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandHistorySheet(
    entries: List<CommandHistoryEntry>,
    canUndo: Boolean,
    canRedo: Boolean,
    activeCommandName: String?,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRepeatLast: () -> Unit,
    onRepeatEntry: (CommandHistoryEntry) -> Unit,
    onCancelActive: () -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CadCharcoal,
        contentColor = CadTextPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CadBorder) },
        modifier = Modifier.testTag("command_history_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.70f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("COMMAND HISTORY", style = MaterialTheme.typography.titleMedium, color = CadCyan, fontWeight = FontWeight.Bold)
                TextButton(onClick = onClearHistory, modifier = Modifier.testTag("clear_history_button")) {
                    Text("Clear", color = CadTextSecondary)
                }
            }

            // Quick Actions Row: Undo | Redo | Repeat | Cancel Active
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, "Undo", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Undo")
                }
                OutlinedButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.Redo, "Redo", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Redo")
                }
                Button(
                    onClick = { onRepeatLast(); onDismiss() },
                    colors = ButtonDefaults.buttonColors(containerColor = CadTurquoise, contentColor = CadVoidBlack),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Outlined.Replay, "Repeat Last", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Repeat")
                }
                if (activeCommandName != null) {
                    OutlinedButton(
                        onClick = { onCancelActive(); onDismiss() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CadCoral),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Close, "Cancel", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel $activeCommandName")
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No commands recorded yet.", color = CadTextSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(entries.reversed(), key = { it.id }) { entry ->
                        Surface(
                            color = CadSurface,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, CadBorder, RoundedCornerShape(8.dp))
                                .clickable(enabled = entry.canRepeat) {
                                    onRepeatEntry(entry)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(entry.commandName, style = MaterialTheme.typography.labelLarge, color = CadCyan)
                                        Text(formatter.format(Date(entry.timestampMs)), style = MaterialTheme.typography.labelSmall, color = CadTextTertiary)
                                    }
                                    Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = CadTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (entry.canRepeat) {
                                    Icon(Icons.Outlined.Replay, "Repeat ${entry.commandName}", tint = CadTurquoise, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun categoryAccent(category: CadCommandCategory): Color = when (category) {
    CadCommandCategory.DRAW -> CadCyan
    CadCommandCategory.MODIFY -> CadAmber
    CadCommandCategory.ANNOTATION -> CadViolet
    CadCommandCategory.MEASUREMENT -> CadTurquoise
    CadCommandCategory.VIEW -> CadBlue
    CadCommandCategory.LAYERS -> CadGreen
}

private fun commandIcon(iconKey: String): ImageVector = when (iconKey) {
    "line" -> Icons.Outlined.ShowChart
    "polyline" -> Icons.Outlined.Timeline
    "circle" -> Icons.Outlined.Circle
    "arc" -> Icons.Outlined.Architecture
    "rect" -> Icons.Outlined.CropSquare
    "polygon" -> Icons.Outlined.Hexagon
    "ellipse" -> Icons.Outlined.Lens
    "spline" -> Icons.Outlined.Gesture
    "point" -> Icons.Outlined.FiberManualRecord
    "ray" -> Icons.Outlined.ArrowRightAlt
    "xline" -> Icons.Outlined.HorizontalRule
    "hatch" -> Icons.Outlined.Texture
    "donut" -> Icons.Outlined.DonutLarge
    "boundary" -> Icons.Outlined.BorderOuter
    "move" -> Icons.Outlined.OpenWith
    "copy" -> Icons.Outlined.ContentCopy
    "rotate" -> Icons.Outlined.RotateRight
    "mirror" -> Icons.Outlined.Flip
    "scale" -> Icons.Outlined.ZoomOutMap
    "stretch" -> Icons.Outlined.Expand
    "trim" -> Icons.Outlined.ContentCut
    "extend" -> Icons.Outlined.ArrowOutward
    "offset" -> Icons.Outlined.FilterNone
    "fillet" -> Icons.Outlined.RoundedCorner
    "chamfer" -> Icons.Outlined.ChangeHistory
    "break" -> Icons.Outlined.LinkOff
    "join" -> Icons.Outlined.Link
    "explode" -> Icons.Outlined.Grain
    "array" -> Icons.Outlined.GridOn
    "align" -> Icons.Outlined.AlignHorizontalLeft
    "lengthen" -> Icons.Outlined.Straighten
    "erase" -> Icons.Outlined.Delete
    "text" -> Icons.Outlined.TextFields
    "mtext" -> Icons.Outlined.Notes
    "dimlinear" -> Icons.Outlined.Straighten
    "dimaligned" -> Icons.Outlined.SquareFoot
    "dimangular" -> Icons.Outlined.Architecture
    "dimradius" -> Icons.Outlined.RadioButtonChecked
    "dimdiameter" -> Icons.Outlined.PanoramaFishEye
    "leader" -> Icons.Outlined.CallMade
    "mleader" -> Icons.Outlined.Comment
    "distance" -> Icons.Outlined.LinearScale
    "area" -> Icons.Outlined.Pentagon
    "angle" -> Icons.Outlined.Architecture
    "radius" -> Icons.Outlined.RadioButtonChecked
    "diameter" -> Icons.Outlined.PanoramaFishEye
    "coordinate" -> Icons.Outlined.MyLocation
    "zoom" -> Icons.Outlined.ZoomIn
    "pan" -> Icons.Outlined.PanTool
    "zoom_extents" -> Icons.Outlined.FitScreen
    "zoom_window" -> Icons.Outlined.CropFree
    "regen" -> Icons.Outlined.Refresh
    "layer" -> Icons.Outlined.Layers
    "layer_on" -> Icons.Outlined.Visibility
    "layer_off" -> Icons.Outlined.VisibilityOff
    "layer_lock" -> Icons.Outlined.Lock
    "layer_unlock" -> Icons.Outlined.LockOpen
    else -> Icons.Outlined.Terminal
}
