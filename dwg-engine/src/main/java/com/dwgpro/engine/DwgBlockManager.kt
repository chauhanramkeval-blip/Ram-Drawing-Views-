package com.dwgpro.engine

/**
 * Dedicated CAD Block, Attribute, XREF, and Image Reference Manager for [DwgDocument].
 */
class DwgBlockManager(
    private val document: DwgDocument,
    private val onMutate: (() -> Unit)? = null
) {
    fun library(): List<DwgBlock> = document.blocks().filter { !it.isAnonymous }

    fun xrefs(): List<DwgBlock> = document.blocks().filter { it.isXref && !it.isXrefBound }

    fun getBlock(name: String): DwgBlock? = document.findBlock(name)

    fun createBlock(
        name: String,
        basePoint: DwgVec3,
        entities: List<DwgEntity>,
        attributes: List<DwgBlockAttribute> = emptyList(),
        description: String = ""
    ): DwgResult<DwgBlock> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Block name cannot be blank."))
        }
        if (document.findBlock(trimmed) != null) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Block '$trimmed' already exists."))
        }
        // Normalize geometry relative to the block base point.
        val normalizedEntities = entities.map { it.translated(-basePoint.x, -basePoint.y, -basePoint.z) }
        val block = DwgBlock(
            name = trimmed,
            basePoint = basePoint,
            entities = normalizedEntities,
            attributes = attributes,
            description = description
        )
        onMutate?.invoke()
        document.upsertBlock(block)
        return DwgResult.Success(block)
    }

    fun editBlock(name: String, transform: (DwgBlock) -> DwgBlock): DwgResult<DwgBlock> {
        val existing = document.findBlock(name)
            ?: return DwgResult.Failure(DwgEngineError.FailedSave("Block '$name' not found."))
        onMutate?.invoke()
        val updated = transform(existing).copy(name = existing.name)
        document.upsertBlock(updated)
        return DwgResult.Success(updated)
    }

    fun deleteBlock(name: String): DwgResult<Unit> {
        if (document.findBlock(name) == null) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Block '$name' not found."))
        }
        val referenced = document.allEntities().any {
            it is DwgEntity.Insert && it.blockName == name
        }
        if (referenced) {
            return DwgResult.Failure(
                DwgEngineError.FailedSave("Block '$name' has active references in the drawing and cannot be deleted.")
            )
        }
        onMutate?.invoke()
        document.removeBlock(name)
        return DwgResult.Success(Unit)
    }

    fun insertBlock(
        blockName: String,
        insertionPoint: DwgVec3,
        scaleX: Double = 1.0,
        scaleY: Double = 1.0,
        scaleZ: Double = 1.0,
        rotationDeg: Double = 0.0,
        attributeValues: Map<String, String> = emptyMap(),
        layerName: String = document.currentLayerName,
        space: DwgSpace = document.activeSpace
    ): DwgResult<DwgEntity.Insert> {
        val block = document.findBlock(blockName)
            ?: return DwgResult.Failure(DwgEngineError.FailedSave("Block '$blockName' is not defined in the block library."))
        val mergedAttrs = block.attributes.associate { it.tag to (attributeValues[it.tag] ?: it.defaultValue) } +
            attributeValues
        onMutate?.invoke()
        val insert = document.createEntity(
            DwgEntity.Insert(
                meta = DwgEntityMetadata(
                    handle = "",
                    layerName = layerName,
                    space = space,
                    layoutName = document.activeLayoutName
                ),
                blockName = blockName,
                insertionPoint = insertionPoint,
                scaleX = scaleX,
                scaleY = scaleY,
                scaleZ = scaleZ,
                rotationDeg = rotationDeg,
                attributes = mergedAttrs
            )
        ) as DwgEntity.Insert
        return DwgResult.Success(insert)
    }

    // ---- External References (XREF) ----

    fun attachXref(name: String, xrefPathOrUri: String, description: String = ""): DwgResult<DwgBlock> {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || xrefPathOrUri.isBlank()) {
            return DwgResult.Failure(DwgEngineError.FailedOpen("XREF name and source path/URI are required."))
        }
        onMutate?.invoke()
        val xrefBlock = DwgBlock(
            name = trimmed,
            description = description,
            isXref = true,
            isXrefBound = false,
            xrefPath = xrefPathOrUri.trim()
        )
        document.upsertBlock(xrefBlock)
        return DwgResult.Success(xrefBlock)
    }

    fun bindXref(name: String): DwgResult<DwgBlock> {
        val xref = document.findBlock(name)
            ?: return DwgResult.Failure(DwgEngineError.FailedSave("XREF '$name' not found."))
        if (!xref.isXref) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Block '$name' is not an external reference."))
        }
        onMutate?.invoke()
        val bound = xref.copy(isXref = false, isXrefBound = true, xrefPath = "")
        document.upsertBlock(bound)
        return DwgResult.Success(bound)
    }

    fun detachXref(name: String): DwgResult<Unit> {
        val xref = document.findBlock(name)
            ?: return DwgResult.Failure(DwgEngineError.FailedSave("XREF '$name' not found."))
        if (!xref.isXref) {
            return DwgResult.Failure(DwgEngineError.FailedSave("Block '$name' is not an external reference."))
        }
        val activeInserts = document.allEntities().filter { it is DwgEntity.Insert && it.blockName == name }
        onMutate?.invoke()
        activeInserts.forEach { document.deleteEntity(it.meta.handle) }
        document.removeBlock(name)
        return DwgResult.Success(Unit)
    }

    // ---- Image Underlay References ----

    fun imageReferences(): List<DwgImageReference> = document.imageReferences()

    fun attachImageReference(ref: DwgImageReference): DwgResult<DwgImageReference> {
        if (ref.name.isBlank() || ref.sourceUri.isBlank()) {
            return DwgResult.Failure(DwgEngineError.FailedOpen("Image reference name and source URI are required."))
        }
        onMutate?.invoke()
        document.upsertImageReference(ref.copy(transparencyPercent = ref.transparencyPercent.coerceIn(0, 90)))
        return DwgResult.Success(ref)
    }

    fun detachImageReference(name: String): Boolean {
        if (document.findImageReference(name) == null) return false
        onMutate?.invoke()
        return document.removeImageReference(name)
    }
}
