package com.example.cad.command

import com.example.cad.model.CadTool
import com.example.cad.model.Vec2

enum class CadCommandCategory(val label: String) {
    DRAW("Draw"),
    MODIFY("Modify"),
    ANNOTATION("Annotation"),
    MEASUREMENT("Measurement"),
    VIEW("View"),
    LAYERS("Layers")
}

enum class CommandActionType {
    TOOL,
    ZOOM_IN,
    ZOOM_EXTENTS,
    ZOOM_WINDOW,
    REGEN,
    LAYER_DIALOG,
    LAYER_ON,
    LAYER_OFF,
    LAYER_LOCK,
    LAYER_UNLOCK,
    MEASURE_RADIUS,
    MEASURE_DIAMETER
}

sealed class CommandState {
    data object Idle : CommandState()
    data class WaitingFirstPoint(val prompt: String = "Specify first point") : CommandState()
    data class WaitingNextPoint(
        val prompt: String = "Specify next point",
        val anchor: Vec2,
        val segmentCount: Int = 0
    ) : CommandState()
    data class WaitingValue(val prompt: String, val label: String) : CommandState()
    data class Completed(val summary: String) : CommandState()
    data object Cancelled : CommandState()
    data class Error(val message: String) : CommandState()

    val instructionText: String
        get() = when (this) {
            Idle -> ""
            is WaitingFirstPoint -> prompt
            is WaitingNextPoint -> prompt
            is WaitingValue -> prompt
            is Completed -> summary
            Cancelled -> "Command cancelled"
            is Error -> message
        }
}

data class CadCommandDescriptor(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val description: String,
    val category: CadCommandCategory,
    val iconKey: String,
    val tool: CadTool? = null,
    val actionType: CommandActionType = CommandActionType.TOOL
) {
    val primaryAlias: String? get() = aliases.firstOrNull()
}

interface CadCommand {
    val name: String
    val aliases: List<String>
    val description: String
    val category: CadCommandCategory
    var onComplete: ((String) -> Unit)?

    fun execute()
    fun validateInput(input: String): Boolean
    fun cancel()
}

data class CommandHistoryEntry(
    val id: Long,
    val commandId: String,
    val commandName: String,
    val summary: String,
    val timestampMs: Long,
    val canRepeat: Boolean = true
)

class CommandHistory(
    private val maxEntries: Int = 50,
    private val maxRecents: Int = 12
) {
    private var nextId = 1L
    private val _entries = mutableListOf<CommandHistoryEntry>()
    private val _recentIds = mutableListOf<String>()
    private val _favoriteIds = linkedSetOf<String>()

    val entries: List<CommandHistoryEntry> get() = _entries.toList()
    val recentCommandIds: List<String> get() = _recentIds.toList()
    val favoriteCommandIds: Set<String> get() = _favoriteIds.toSet()

    val lastExecutedCommandId: String?
        get() = _entries.lastOrNull { it.canRepeat }?.commandId

    fun record(
        commandId: String,
        commandName: String,
        summary: String,
        canRepeat: Boolean = true,
        timestampMs: Long = System.currentTimeMillis()
    ): CommandHistoryEntry {
        val entry = CommandHistoryEntry(
            id = nextId++,
            commandId = commandId,
            commandName = commandName,
            summary = summary,
            timestampMs = timestampMs,
            canRepeat = canRepeat
        )
        _entries.add(entry)
        if (_entries.size > maxEntries) {
            _entries.removeAt(0)
        }
        recordRecent(commandId)
        return entry
    }

    fun recordRecent(commandId: String) {
        _recentIds.remove(commandId)
        _recentIds.add(0, commandId)
        while (_recentIds.size > maxRecents) {
            _recentIds.removeAt(_recentIds.lastIndex)
        }
    }

    fun toggleFavorite(commandId: String): Boolean {
        return if (commandId in _favoriteIds) {
            _favoriteIds.remove(commandId)
            false
        } else {
            _favoriteIds.add(commandId)
            true
        }
    }

    fun hydrate(recents: List<String>, favorites: Set<String>) {
        _recentIds.clear()
        _recentIds.addAll(recents.distinct().take(maxRecents))
        _favoriteIds.clear()
        _favoriteIds.addAll(favorites)
    }

    fun clear() {
        _entries.clear()
    }
}
