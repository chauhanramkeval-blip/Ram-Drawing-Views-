package com.dwgpro.engine

import java.util.UUID

/**
 * Editable in-memory CAD database backing DWG open/edit/save lifecycles.
 * Supports full CRUD, selection, geometric transforms, layer/property updates,
 * Model/Paper space separation, layouts, blocks, and round-trip proxy preservation.
 */
class DwgDocument(
    val documentId: String = UUID.randomUUID().toString(),
    var fileName: String,
    var sourceUri: String? = null,
    var nativeHandleId: String? = null,
    val headerMetadata: DwgHeaderMetadata? = null,
    var activeSpace: DwgSpace = DwgSpace.MODEL,
    var activeLayoutName: String = "Model",
    var currentLayerName: String = "0"
) {
    private val layersMap = linkedMapOf<String, DwgLayer>()
    private val blocksMap = linkedMapOf<String, DwgBlock>()
    private val textStylesMap = linkedMapOf<String, DwgTextStyle>()
    private val linetypesMap = linkedMapOf<String, DwgLinetype>()
    private val dimStylesMap = linkedMapOf<String, DwgDimensionStyle>()
    private val layoutsList = mutableListOf<DwgLayout>()
    private val entitiesMap = linkedMapOf<String, DwgEntity>()
    private val selectedHandlesSet = linkedSetOf<String>()

    var isDirty: Boolean = false
        private set

    init {
        layersMap["0"] = DwgLayer(name = "0")
        linetypesMap["Continuous"] = DwgLinetype(name = "Continuous", description = "Solid line")
        textStylesMap["Standard"] = DwgTextStyle(name = "Standard")
        dimStylesMap["Standard"] = DwgDimensionStyle(name = "Standard")
        layoutsList.add(DwgLayout(name = "Model", space = DwgSpace.MODEL, tabOrder = 0))
    }

    // ---- Queries ----

    fun layers(): List<DwgLayer> = layersMap.values.toList()
    fun blocks(): List<DwgBlock> = blocksMap.values.toList()
    fun textStyles(): List<DwgTextStyle> = textStylesMap.values.toList()
    fun linetypes(): List<DwgLinetype> = linetypesMap.values.toList()
    fun dimensionStyles(): List<DwgDimensionStyle> = dimStylesMap.values.toList()
    fun layouts(): List<DwgLayout> = layoutsList.sortedBy { it.tabOrder }
    fun allEntities(): List<DwgEntity> = entitiesMap.values.toList()
    fun modelSpaceEntities(): List<DwgEntity> = entitiesMap.values.filter { it.meta.space == DwgSpace.MODEL }
    fun paperSpaceEntities(layoutName: String? = null): List<DwgEntity> =
        entitiesMap.values.filter {
            it.meta.space == DwgSpace.PAPER && (layoutName == null || it.meta.layoutName == layoutName)
        }
    fun proxyEntities(): List<DwgEntity.UnsupportedProxyEntity> =
        entitiesMap.values.filterIsInstance<DwgEntity.UnsupportedProxyEntity>()

    fun findEntity(handle: String): DwgEntity? = entitiesMap[handle]
    fun selectedHandles(): Set<String> = selectedHandlesSet.toSet()
    fun selectedEntities(): List<DwgEntity> = selectedHandlesSet.mapNotNull { entitiesMap[it] }

    fun extents(space: DwgSpace = activeSpace): DwgBounds? {
        val list = if (space == DwgSpace.MODEL) modelSpaceEntities() else paperSpaceEntities(activeLayoutName)
        var combined: DwgBounds? = null
        for (entity in list) {
            if (!entity.meta.isVisible) continue
            val b = entity.bounds()
            combined = if (combined == null) b else combined.union(b)
        }
        return combined
    }

    // ---- Table Management ----

    fun upsertLayer(layer: DwgLayer) {
        layersMap[layer.name] = layer
        isDirty = true
    }

    fun upsertBlock(block: DwgBlock) {
        blocksMap[block.name] = block
        isDirty = true
    }

    fun upsertTextStyle(style: DwgTextStyle) {
        textStylesMap[style.name] = style
        isDirty = true
    }

    fun upsertLinetype(linetype: DwgLinetype) {
        linetypesMap[linetype.name] = linetype
        isDirty = true
    }

    fun upsertDimensionStyle(style: DwgDimensionStyle) {
        dimStylesMap[style.name] = style
        isDirty = true
    }

    fun upsertLayout(layout: DwgLayout) {
        layoutsList.removeAll { it.name.equals(layout.name, ignoreCase = true) }
        layoutsList.add(layout)
        isDirty = true
    }

    // ---- Selection ----

    fun selectEntity(handle: String, additive: Boolean = false): Boolean {
        if (!entitiesMap.containsKey(handle)) return false
        if (!additive) selectedHandlesSet.clear()
        selectedHandlesSet.add(handle)
        return true
    }

    fun clearSelection() {
        selectedHandlesSet.clear()
    }

    // ---- Editable Entity API ----

    fun createEntity(entity: DwgEntity): DwgEntity {
        val handle = entity.meta.handle.ifBlank { nextHandle() }
        val normalized = entity.withMeta(entity.meta.copy(handle = handle))
        entitiesMap[handle] = normalized
        if (!layersMap.containsKey(normalized.meta.layerName)) {
            layersMap[normalized.meta.layerName] = DwgLayer(name = normalized.meta.layerName)
        }
        isDirty = true
        return normalized
    }

    fun updateEntity(entity: DwgEntity): Boolean {
        if (!entitiesMap.containsKey(entity.meta.handle)) return false
        entitiesMap[entity.meta.handle] = entity
        isDirty = true
        return true
    }

    fun deleteEntity(handle: String): Boolean {
        val removed = entitiesMap.remove(handle) != null
        selectedHandlesSet.remove(handle)
        if (removed) isDirty = true
        return removed
    }

    fun moveEntities(handles: Collection<String>, dx: Double, dy: Double, dz: Double = 0.0): Int {
        var count = 0
        for (h in handles) {
            val e = entitiesMap[h] ?: continue
            entitiesMap[h] = e.translated(dx, dy, dz)
            count++
        }
        if (count > 0) isDirty = true
        return count
    }

    fun copyEntities(handles: Collection<String>, dx: Double, dy: Double, dz: Double = 0.0): List<DwgEntity> {
        val copies = mutableListOf<DwgEntity>()
        for (h in handles) {
            val e = entitiesMap[h] ?: continue
            val newHandle = nextHandle()
            val copy = e.translated(dx, dy, dz).withMeta(e.meta.copy(handle = newHandle))
            entitiesMap[newHandle] = copy
            copies.add(copy)
        }
        if (copies.isNotEmpty()) isDirty = true
        return copies
    }

    fun rotateEntities(handles: Collection<String>, pivot: DwgVec2, angleDeg: Double): Int {
        val rad = Math.toRadians(angleDeg)
        var count = 0
        for (h in handles) {
            val e = entitiesMap[h] ?: continue
            entitiesMap[h] = e.rotated(pivot, rad)
            count++
        }
        if (count > 0) isDirty = true
        return count
    }

    fun scaleEntities(handles: Collection<String>, pivot: DwgVec2, factor: Double): Int {
        if (factor == 0.0) return 0
        var count = 0
        for (h in handles) {
            val e = entitiesMap[h] ?: continue
            entitiesMap[h] = e.scaled(pivot, factor)
            count++
        }
        if (count > 0) isDirty = true
        return count
    }

    fun changeLayer(handles: Collection<String>, targetLayerName: String): Int {
        if (!layersMap.containsKey(targetLayerName)) {
            layersMap[targetLayerName] = DwgLayer(name = targetLayerName)
        }
        var count = 0
        for (h in handles) {
            val e = entitiesMap[h] ?: continue
            entitiesMap[h] = e.withMeta(e.meta.copy(layerName = targetLayerName))
            count++
        }
        if (count > 0) isDirty = true
        return count
    }

    fun updateProperties(
        handles: Collection<String>,
        colorArgb: Long? = null,
        linetypeOverride: String? = null,
        lineWeightOverride: Int? = null,
        isVisible: Boolean? = null
    ): Int {
        var count = 0
        for (h in handles) {
            val e = entitiesMap[h] ?: continue
            val m = e.meta
            entitiesMap[h] = e.withMeta(
                m.copy(
                    colorArgb = colorArgb ?: m.colorArgb,
                    linetypeOverride = linetypeOverride ?: m.linetypeOverride,
                    lineWeightOverride = lineWeightOverride ?: m.lineWeightOverride,
                    isVisible = isVisible ?: m.isVisible
                )
            )
            count++
        }
        if (count > 0) isDirty = true
        return count
    }

    /** Trims a Line entity to a specified parameter distance from start (used by CAD Trim ops). */
    fun trimLine(handle: String, newEnd: DwgVec3, trimEnd: Boolean = true): Boolean {
        val line = entitiesMap[handle] as? DwgEntity.Line ?: return false
        entitiesMap[handle] = if (trimEnd) line.copy(end = newEnd) else line.copy(start = newEnd)
        isDirty = true
        return true
    }

    /** Extends a Line entity to a target boundary point. */
    fun extendLine(handle: String, targetPoint: DwgVec3, extendEnd: Boolean = true): Boolean =
        trimLine(handle, targetPoint, extendEnd)

    /** Offsets a Line entity perpendicular to its direction vector in the XY plane. */
    fun offsetLine(handle: String, signedDistance: Double): DwgEntity.Line? {
        val line = entitiesMap[handle] as? DwgEntity.Line ?: return null
        val dx = line.end.x - line.start.x
        val dy = line.end.y - line.start.y
        val len = kotlin.math.hypot(dx, dy)
        if (len <= 1e-9) return null
        val nx = -dy / len * signedDistance
        val ny = dx / len * signedDistance
        val copy = line.copy(
            meta = line.meta.copy(handle = nextHandle()),
            start = line.start.translate(nx, ny, 0.0),
            end = line.end.translate(nx, ny, 0.0)
        )
        entitiesMap[copy.meta.handle] = copy
        isDirty = true
        return copy
    }

    fun markSaved() {
        isDirty = false
    }

    private fun nextHandle(): String =
        Integer.toHexString(entitiesMap.size + 1).uppercase().padStart(4, '0') +
            "_" + UUID.randomUUID().toString().take(4).uppercase()
}
