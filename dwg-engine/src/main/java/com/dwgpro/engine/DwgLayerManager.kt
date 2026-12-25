package com.dwgpro.engine

enum class DwgLayerFilter {
    ALL,
    USED,
    UNUSED,
    VISIBLE,
    HIDDEN,
    FROZEN,
    LOCKED
}

/**
 * Dedicated CAD Layer Manager implementing full AutoCAD-style layer lifecycle operations:
 * create, delete, rename (with entity reassignment), set current, ACI/ARGB color, lineweight,
 * linetype, transparency (0–90%), lock/unlock, freeze/thaw, show/hide, isolate/unisolate,
 * and layer filters.
 */
class DwgLayerManager(
    private val document: DwgDocument,
    private val onMutate: (() -> Unit)? = null
) {
    private var preIsolateVisibility: Map<String, Boolean>? = null

    val currentLayerName: String get() = document.currentLayerName
    val isIsolated: Boolean get() = preIsolateVisibility != null

    fun allLayers(): List<DwgLayer> = document.layers()

    fun getLayer(name: String): DwgLayer? = document.findLayer(name)

    fun filter(filter: DwgLayerFilter, searchQuery: String = ""): List<DwgLayer> {
        val usedNames = if (filter == DwgLayerFilter.USED || filter == DwgLayerFilter.UNUSED) {
            document.allEntities().map { it.meta.layerName }.toSet()
        } else emptySet()
        val q = searchQuery.trim()
        return document.layers().filter { layer ->
            val matchesFilter = when (filter) {
                DwgLayerFilter.ALL -> true
                DwgLayerFilter.USED -> layer.name in usedNames
                DwgLayerFilter.UNUSED -> layer.name !in usedNames && layer.name != "0"
                DwgLayerFilter.VISIBLE -> layer.isVisible && !layer.isFrozen
                DwgLayerFilter.HIDDEN -> !layer.isVisible
                DwgLayerFilter.FROZEN -> layer.isFrozen
                DwgLayerFilter.LOCKED -> layer.isLocked
            }
            val matchesQuery = q.isEmpty() ||
                layer.name.contains(q, ignoreCase = true) ||
                layer.description.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    fun createLayer(layer: DwgLayer): DwgResult<DwgLayer> {
        val trimmed = layer.name.trim()
        if (trimmed.isEmpty()) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Layer name cannot be blank."))
        }
        if (document.findLayer(trimmed) != null) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Layer '$trimmed' already exists."))
        }
        val sanitized = layer.copy(
            name = trimmed,
            transparencyPercent = layer.transparencyPercent.coerceIn(0, 90)
        )
        onMutate?.invoke()
        document.upsertLayer(sanitized)
        return DwgResult.Success(sanitized)
    }

    fun deleteLayer(name: String): DwgResult<Unit> {
        if (name == "0") {
            return DwgResult.Failure(DwgEngineError.FailedSave("Default layer '0' cannot be deleted."))
        }
        if (name == document.currentLayerName) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Active layer '$name' cannot be deleted. Switch current layer first."))
        }
        if (document.findLayer(name) == null) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Layer '$name' does not exist."))
        }
        val hasEntities = document.allEntities().any { it.meta.layerName == name }
        if (hasEntities) {
            return DwgResult.Failure(
                DwgEngineError.FailedSave("Layer '$name' is in use by existing entities and cannot be deleted.")
            )
        }
        onMutate?.invoke()
        document.removeLayer(name)
        return DwgResult.Success(Unit)
    }

    fun renameLayer(oldName: String, newName: String): DwgResult<DwgLayer> {
        val trimmed = newName.trim()
        if (oldName == "0") {
            return DwgResult.Failure(DwgEngineError.FailedSave("Default layer '0' cannot be renamed."))
        }
        if (trimmed.isEmpty()) {
            return DwgResult.Failure(DwgEngineError.FailedSave("New layer name cannot be blank."))
        }
        val existing = document.findLayer(oldName)
            ?: return DwgResult.Failure(DwgEngineError.FailedSave("Layer '$oldName' not found."))
        if (oldName != trimmed && document.findLayer(trimmed) != null) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Layer '$trimmed' already exists."))
        }
        onMutate?.invoke()
        val renamed = existing.copy(name = trimmed)
        document.upsertLayer(renamed)
        val affectedHandles = document.allEntities().filter { it.meta.layerName == oldName }.map { it.meta.handle }
        if (affectedHandles.isNotEmpty()) {
            document.changeLayer(affectedHandles, trimmed)
        }
        if (document.currentLayerName == oldName) {
            document.currentLayerName = trimmed
        }
        document.removeLayer(oldName)
        return DwgResult.Success(renamed)
    }

    fun setCurrentLayer(name: String): DwgResult<DwgLayer> {
        val layer = document.findLayer(name)
            ?: return DwgResult.Failure(DwgEngineError.FailedSave("Layer '$name' not found."))
        if (layer.isFrozen) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Frozen layer '$name' cannot be set as current."))
        }
        onMutate?.invoke()
        document.currentLayerName = name
        return DwgResult.Success(layer)
    }

    fun setColor(name: String, aciColor: Int, argbColor: Long): DwgResult<DwgLayer> =
        updateLayer(name) { it.copy(aciColor = aciColor, argbColor = argbColor) }

    fun setLineWeight(name: String, hundredthsMm: Int): DwgResult<DwgLayer> =
        updateLayer(name) { it.copy(lineWeightHundredthsMm = hundredthsMm.coerceAtLeast(0)) }

    fun setLinetype(name: String, linetypeName: String): DwgResult<DwgLayer> =
        updateLayer(name) { it.copy(linetypeName = linetypeName.ifBlank { "Continuous" }) }

    fun setTransparency(name: String, percent: Int): DwgResult<DwgLayer> =
        updateLayer(name) { it.copy(transparencyPercent = percent.coerceIn(0, 90)) }

    fun setLocked(name: String, locked: Boolean): DwgResult<DwgLayer> =
        updateLayer(name) { it.copy(isLocked = locked) }

    fun setFrozen(name: String, frozen: Boolean): DwgResult<DwgLayer> {
        if (frozen && name == document.currentLayerName) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Current layer '$name' cannot be frozen."))
        }
        return updateLayer(name) { it.copy(isFrozen = frozen) }
    }

    fun setVisible(name: String, visible: Boolean): DwgResult<DwgLayer> =
        updateLayer(name) { it.copy(isVisible = visible) }

    fun isolateLayer(name: String): DwgResult<Unit> {
        if (document.findLayer(name) == null) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Layer '$name' not found."))
        }
        onMutate?.invoke()
        if (preIsolateVisibility == null) {
            preIsolateVisibility = document.layers().associate { it.name to it.isVisible }
        }
        for (layer in document.layers()) {
            document.upsertLayer(layer.copy(isVisible = layer.name == name))
        }
        return DwgResult.Success(Unit)
    }

    fun unisolateLayers(): Boolean {
        val saved = preIsolateVisibility ?: return false
        onMutate?.invoke()
        for (layer in document.layers()) {
            val prevVisible = saved[layer.name] ?: true
            document.upsertLayer(layer.copy(isVisible = prevVisible))
        }
        preIsolateVisibility = null
        return true
    }

    private fun updateLayer(name: String, transform: (DwgLayer) -> DwgLayer): DwgResult<DwgLayer> {
        val existing = document.findLayer(name)
            ?: return DwgResult.Failure(DwgEngineError.FailedSave("Layer '$name' not found."))
        onMutate?.invoke()
        val updated = transform(existing)
        document.upsertLayer(updated)
        return DwgResult.Success(updated)
    }
}
