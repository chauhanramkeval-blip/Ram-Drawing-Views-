package com.dwgpro.engine

/**
 * Unified CAD Drawing Database façade for Module 1.
 * Coordinates [DwgDocument], [DwgEntityManager], [DwgLayerManager], [DwgBlockManager],
 * and bounded undo/redo snapshots with zero loss of round-trip proxy data.
 */
class DwgDatabase(
    val document: DwgDocument,
    private val maxHistorySteps: Int = 60
) {
    private val undoStack = ArrayDeque<DwgDocument.Snapshot>()
    private val redoStack = ArrayDeque<DwgDocument.Snapshot>()

    private fun recordUndoPoint() {
        undoStack.addLast(document.captureSnapshot())
        while (undoStack.size > maxHistorySteps) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    val entities = DwgEntityManager(document, onMutate = ::recordUndoPoint)
    val layers = DwgLayerManager(document, onMutate = ::recordUndoPoint)
    val blocks = DwgBlockManager(document, onMutate = ::recordUndoPoint)

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val isDirty: Boolean get() = document.isDirty

    fun undo(): Boolean {
        val previous = undoStack.removeLastOrNull() ?: return false
        redoStack.addLast(document.captureSnapshot())
        document.restoreSnapshot(previous)
        return true
    }

    fun redo(): Boolean {
        val next = redoStack.removeLastOrNull() ?: return false
        undoStack.addLast(document.captureSnapshot())
        document.restoreSnapshot(next)
        return true
    }

    fun clearHistory() {
        undoStack.clear()
        redoStack.clear()
    }

    fun extents(space: DwgSpace = document.activeSpace): DwgBounds? = document.extents(space)

    fun switchSpace(space: DwgSpace, layoutName: String = if (space == DwgSpace.MODEL) "Model" else document.activeLayoutName) {
        document.activeSpace = space
        document.activeLayoutName = layoutName
    }

    fun summary(): DwgDatabaseSummary = DwgDatabaseSummary(
        fileName = document.fileName,
        detectedVersion = document.headerMetadata?.versionInfo?.signature ?: "DXF/NEW",
        entityCount = document.allEntities().size,
        layerCount = document.layers().size,
        blockCount = document.blocks().size,
        layoutCount = document.layouts().size,
        proxyEntityCount = document.proxyEntities().size,
        imageRefCount = document.imageReferences().size,
        isDirty = document.isDirty
    )
}

data class DwgDatabaseSummary(
    val fileName: String,
    val detectedVersion: String,
    val entityCount: Int,
    val layerCount: Int,
    val blockCount: Int,
    val layoutCount: Int,
    val proxyEntityCount: Int,
    val imageRefCount: Int,
    val isDirty: Boolean
)
