package com.dwgpro.engine

/**
 * Dedicated CAD Entity Manager operating directly over a [DwgDocument].
 * Handles queries, filtering by type/layer/space, bounding-box hit testing,
 * batch CRUD, transforms, property overrides, and proxy preservation counts.
 */
class DwgEntityManager(
    private val document: DwgDocument,
    private val onMutate: (() -> Unit)? = null
) {
    val count: Int get() = document.allEntities().size

    fun all(): List<DwgEntity> = document.allEntities()

    fun getByHandle(handle: String): DwgEntity? = document.findEntity(handle)

    fun byType(type: DwgEntityType): List<DwgEntity> =
        document.allEntities().filter { it.entityType == type }

    fun byLayer(layerName: String): List<DwgEntity> =
        document.allEntities().filter { it.meta.layerName.equals(layerName, ignoreCase = false) }

    fun bySpace(space: DwgSpace, layoutName: String? = null): List<DwgEntity> = when (space) {
        DwgSpace.MODEL -> document.modelSpaceEntities()
        DwgSpace.PAPER -> document.paperSpaceEntities(layoutName)
    }

    fun proxyEntities(): List<DwgEntity.UnsupportedProxyEntity> = document.proxyEntities()

    fun countByType(): Map<DwgEntityType, Int> =
        document.allEntities().groupingBy { it.entityType }.eachCount()

    fun queryInBounds(searchBounds: DwgBounds, space: DwgSpace = document.activeSpace): List<DwgEntity> =
        bySpace(space).filter { it.meta.isVisible && it.bounds().intersects(searchBounds) }

    fun hitTest(worldPoint: DwgVec2, tolerance: Double, space: DwgSpace = document.activeSpace): DwgEntity? {
        val pickBox = DwgBounds(
            minX = worldPoint.x - tolerance,
            minY = worldPoint.y - tolerance,
            maxX = worldPoint.x + tolerance,
            maxY = worldPoint.y + tolerance
        )
        return bySpace(space).lastOrNull { it.meta.isVisible && it.bounds().intersects(pickBox) }
    }

    fun add(entity: DwgEntity): DwgEntity {
        onMutate?.invoke()
        return document.createEntity(entity)
    }

    fun addAll(entities: Collection<DwgEntity>): List<DwgEntity> {
        if (entities.isEmpty()) return emptyList()
        onMutate?.invoke()
        return entities.map { document.createEntity(it) }
    }

    fun update(entity: DwgEntity): DwgResult<DwgEntity> {
        if (document.findEntity(entity.meta.handle) == null) {
            return DwgResult.Failure(
                DwgEngineError.FailedOpen("Entity handle '${entity.meta.handle}' was not found in database.")
            )
        }
        onMutate?.invoke()
        document.updateEntity(entity)
        return DwgResult.Success(entity)
    }

    fun delete(handle: String): Boolean {
        if (document.findEntity(handle) == null) return false
        onMutate?.invoke()
        return document.deleteEntity(handle)
    }

    fun deleteBatch(handles: Collection<String>): Int {
        val existing = handles.filter { document.findEntity(it) != null }
        if (existing.isEmpty()) return 0
        onMutate?.invoke()
        var removed = 0
        for (h in existing) {
            if (document.deleteEntity(h)) removed++
        }
        return removed
    }

    fun select(handle: String, additive: Boolean = false): Boolean =
        document.selectEntity(handle, additive)

    fun selected(): List<DwgEntity> = document.selectedEntities()

    fun clearSelection() = document.clearSelection()

    fun move(handles: Collection<String>, dx: Double, dy: Double, dz: Double = 0.0): Int {
        if (handles.isEmpty()) return 0
        onMutate?.invoke()
        return document.moveEntities(handles, dx, dy, dz)
    }

    fun copy(handles: Collection<String>, dx: Double, dy: Double, dz: Double = 0.0): List<DwgEntity> {
        if (handles.isEmpty()) return emptyList()
        onMutate?.invoke()
        return document.copyEntities(handles, dx, dy, dz)
    }

    fun rotate(handles: Collection<String>, pivot: DwgVec2, angleDeg: Double): Int {
        if (handles.isEmpty()) return 0
        onMutate?.invoke()
        return document.rotateEntities(handles, pivot, angleDeg)
    }

    fun scale(handles: Collection<String>, pivot: DwgVec2, factor: Double): Int {
        if (handles.isEmpty() || factor == 0.0) return 0
        onMutate?.invoke()
        return document.scaleEntities(handles, pivot, factor)
    }

    fun moveToLayer(handles: Collection<String>, targetLayerName: String): DwgResult<Int> {
        val layer = document.findLayer(targetLayerName)
        if (layer != null && layer.isLocked) {
            return DwgResult.Failure(
                DwgEngineError.FailedSave("Target layer '$targetLayerName' is locked.")
            )
        }
        if (handles.isEmpty()) return DwgResult.Success(0)
        onMutate?.invoke()
        return DwgResult.Success(document.changeLayer(handles, targetLayerName))
    }

    fun updateProperties(
        handles: Collection<String>,
        colorArgb: Long? = null,
        linetypeOverride: String? = null,
        lineWeightOverride: Int? = null,
        transparencyOverridePercent: Int? = null,
        isVisible: Boolean? = null
    ): Int {
        if (handles.isEmpty()) return 0
        onMutate?.invoke()
        return document.updateProperties(
            handles = handles,
            colorArgb = colorArgb,
            linetypeOverride = linetypeOverride,
            lineWeightOverride = lineWeightOverride,
            transparencyOverridePercent = transparencyOverridePercent,
            isVisible = isVisible
        )
    }

    fun trimLine(handle: String, newEnd: DwgVec3, trimEnd: Boolean = true): Boolean {
        if (document.findEntity(handle) !is DwgEntity.Line) return false
        onMutate?.invoke()
        return document.trimLine(handle, newEnd, trimEnd)
    }

    fun extendLine(handle: String, targetPoint: DwgVec3, extendEnd: Boolean = true): Boolean {
        if (document.findEntity(handle) !is DwgEntity.Line) return false
        onMutate?.invoke()
        return document.extendLine(handle, targetPoint, extendEnd)
    }

    fun offsetLine(handle: String, signedDistance: Double): DwgEntity.Line? {
        if (document.findEntity(handle) !is DwgEntity.Line) return null
        onMutate?.invoke()
        return document.offsetLine(handle, signedDistance)
    }
}
