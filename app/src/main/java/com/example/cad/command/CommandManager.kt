package com.example.cad.command

/**
 * Central orchestrator for active CAD commands, command history, favorites, recents, and Repeat Last.
 */
class CommandManager(
    val registry: CommandRegistry = CommandRegistry,
    val history: CommandHistory = CommandHistory(),
    val drawingInput: DrawingInputController = DrawingInputController()
) {
    var activeDescriptor: CadCommandDescriptor? = null
        private set

    var activeCommand: CadCommand? = null
        private set

    var commandState: CommandState = CommandState.Idle
        private set

    val lastExecutedCommandId: String?
        get() = history.lastExecutedCommandId

    fun startDescriptor(
        descriptor: CadCommandDescriptor,
        commandInstance: CadCommand? = null,
        initialPrompt: String? = null,
        recordInHistory: Boolean = true
    ) {
        activeCommand?.cancel()
        activeDescriptor = descriptor
        activeCommand = commandInstance
        if (recordInHistory) {
            history.record(
                commandId = descriptor.id,
                commandName = descriptor.name,
                summary = descriptor.description
            )
        } else {
            history.recordRecent(descriptor.id)
        }

        if (commandInstance != null) {
            commandInstance.execute()
            if (commandInstance is LineCommand) {
                commandState = commandInstance.state
            }
        } else {
            commandState = if (initialPrompt != null) {
                CommandState.WaitingFirstPoint(initialPrompt)
            } else {
                CommandState.Completed("${descriptor.name} executed")
            }
        }
    }

    fun updateState(next: CommandState) {
        commandState = next
    }

    fun recordOperation(commandId: String, commandName: String, summary: String, canRepeat: Boolean = true) {
        history.record(commandId, commandName, summary, canRepeat)
    }

    fun repeatLastDescriptor(): CadCommandDescriptor? {
        val lastId = lastExecutedCommandId ?: return null
        return registry.findById(lastId)
    }

    fun toggleFavorite(commandId: String): Boolean {
        return history.toggleFavorite(commandId)
    }

    fun getFavoriteCommands(): List<CadCommandDescriptor> =
        history.favoriteCommandIds.mapNotNull { registry.findById(it) }

    fun getRecentCommands(): List<CadCommandDescriptor> =
        history.recentCommandIds.mapNotNull { registry.findById(it) }

    fun finishActive() {
        val cmd = activeCommand
        if (cmd is LineCommand) {
            cmd.finish()
        }
        commandState = CommandState.Idle
        activeCommand = null
        activeDescriptor = null
    }

    fun cancelActive() {
        activeCommand?.cancel()
        activeCommand = null
        activeDescriptor = null
        commandState = CommandState.Idle
        drawingInput.inputController.reset(startPoint = null, keepExpanded = true)
    }
}
