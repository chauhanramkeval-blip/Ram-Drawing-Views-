package com.dwgpro.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DwgManagersUnitTest {

    @Test
    fun `database undo and redo restore entities layers and current layer`() {
        val db = DwgDatabase(DwgDocument(fileName = "undo_test.dwg"))
        val createLayer = db.layers.createLayer(DwgLayer(name = "WALLS", argbColor = 0xFF00E5FFL))
        assertTrue(createLayer is DwgResult.Success)
        assertTrue(db.layers.setCurrentLayer("WALLS") is DwgResult.Success)

        val line = db.entities.add(
            DwgEntity.Line(
                meta = DwgEntityMetadata(handle = "L1", layerName = "WALLS"),
                start = DwgVec3(0.0, 0.0, 0.0),
                end = DwgVec3(120.0, 0.0, 0.0)
            )
        )
        assertEquals(1, db.entities.count)
        assertTrue(db.canUndo)

        // Undo line creation
        assertTrue(db.undo())
        assertEquals(0, db.entities.count)
        assertTrue(db.canRedo)

        // Redo line creation
        assertTrue(db.redo())
        assertNotNull(db.entities.getByHandle(line.meta.handle))
        assertEquals("WALLS", db.layers.currentLayerName)
    }

    @Test
    fun `layer manager supports rename cascade isolate unisolate freeze lock filters and guards`() {
        val db = DwgDatabase(DwgDocument(fileName = "layers_test.dwg"))
        assertTrue(db.layers.deleteLayer("0") is DwgResult.Failure)

        db.layers.createLayer(DwgLayer(name = "ARCH", argbColor = 0xFFFFAB00L, transparencyPercent = 30))
        db.layers.createLayer(DwgLayer(name = "MEP", argbColor = 0xFF26C6DAL, isFrozen = true))
        db.layers.createLayer(DwgLayer(name = "UNUSED_TMP", isLocked = true))

        db.entities.add(
            DwgEntity.Line(
                meta = DwgEntityMetadata(handle = "E1", layerName = "ARCH"),
                start = DwgVec3(0.0, 0.0, 0.0),
                end = DwgVec3(50.0, 50.0, 0.0)
            )
        )

        // Cannot delete layer in use
        assertTrue(db.layers.deleteLayer("ARCH") is DwgResult.Failure)
        // Can delete unused non-default layer
        assertTrue(db.layers.deleteLayer("UNUSED_TMP") is DwgResult.Success)
        // Cannot set frozen layer as current
        assertTrue(db.layers.setCurrentLayer("MEP") is DwgResult.Failure)

        // Rename cascades entity layer references and active layer
        assertTrue(db.layers.setCurrentLayer("ARCH") is DwgResult.Success)
        assertTrue(db.layers.renameLayer("ARCH", "WALLS") is DwgResult.Success)
        assertEquals("WALLS", db.layers.currentLayerName)
        assertEquals("WALLS", db.entities.getByHandle("E1")!!.meta.layerName)

        // Transparency clamped to 0..90
        assertTrue(db.layers.setTransparency("WALLS", 120) is DwgResult.Success)
        assertEquals(90, db.layers.getLayer("WALLS")!!.transparencyPercent)

        // Isolate & unisolate
        assertTrue(db.layers.isolateLayer("WALLS") is DwgResult.Success)
        assertTrue(db.layers.isIsolated)
        assertTrue(db.layers.getLayer("WALLS")!!.isVisible)
        assertFalse(db.layers.getLayer("0")!!.isVisible)
        assertFalse(db.layers.getLayer("MEP")!!.isVisible)

        assertTrue(db.layers.unisolateLayers())
        assertFalse(db.layers.isIsolated)
        assertTrue(db.layers.getLayer("0")!!.isVisible)

        // Filters
        assertEquals(1, db.layers.filter(DwgLayerFilter.FROZEN).size)
        assertEquals(1, db.layers.filter(DwgLayerFilter.USED).size)
        assertEquals(1, db.layers.filter(DwgLayerFilter.ALL, searchQuery = "wall").size)
    }

    @Test
    fun `entity manager hit tests filters blocks locked layers and counts types`() {
        val db = DwgDatabase(DwgDocument(fileName = "entity_mgr.dwg"))
        db.layers.createLayer(DwgLayer(name = "LOCKED", isLocked = true))
        val line = db.entities.add(
            DwgEntity.Line(
                meta = DwgEntityMetadata(handle = "L1", layerName = "0"),
                start = DwgVec3(10.0, 10.0, 0.0),
                end = DwgVec3(100.0, 10.0, 0.0)
            )
        )
        db.entities.add(
            DwgEntity.Circle(
                meta = DwgEntityMetadata(handle = "C1", layerName = "0"),
                center = DwgVec3(200.0, 200.0, 0.0),
                radius = 25.0
            )
        )

        assertEquals(1, db.entities.byType(DwgEntityType.LINE).size)
        assertEquals(1, db.entities.countByType()[DwgEntityType.CIRCLE])
        assertEquals("L1", db.entities.hitTest(DwgVec2(50.0, 12.0), tolerance = 5.0)?.meta?.handle)
        assertTrue(db.entities.moveToLayer(listOf(line.meta.handle), "LOCKED") is DwgResult.Failure)

        val offset = db.entities.offsetLine("L1", 20.0)
        assertNotNull(offset)
        assertEquals(30.0, offset!!.start.y, 1e-6)
    }

    @Test
    fun `block manager handles blocks attributes xref lifecycle and image references`() {
        val db = DwgDatabase(DwgDocument(fileName = "blocks_test.dwg"))
        val geom = listOf(
            DwgEntity.Line(
                meta = DwgEntityMetadata(handle = "B_L1", layerName = "0"),
                start = DwgVec3(10.0, 10.0, 0.0),
                end = DwgVec3(30.0, 10.0, 0.0)
            )
        )
        val created = db.blocks.createBlock(
            name = "DOOR_90",
            basePoint = DwgVec3(10.0, 10.0, 0.0),
            entities = geom,
            attributes = listOf(DwgBlockAttribute(tag = "TAG", defaultValue = "D-01")),
            description = "900mm door swing"
        )
        assertTrue(created is DwgResult.Success)
        // Normalized to base point
        val storedLine = (created as DwgResult.Success).value.entities.first() as DwgEntity.Line
        assertEquals(0.0, storedLine.start.x, 1e-6)
        assertEquals(20.0, storedLine.end.x, 1e-6)

        val ins = db.blocks.insertBlock("DOOR_90", DwgVec3(50.0, 25.0, 0.0), attributeValues = mapOf("TAG" to "D-14"))
        assertTrue(ins is DwgResult.Success)
        assertEquals("D-14", (ins as DwgResult.Success).value.attributes["TAG"])
        // Cannot delete block with active insert
        assertTrue(db.blocks.deleteBlock("DOOR_90") is DwgResult.Failure)

        // XREF attach -> bind -> verify
        assertTrue(db.blocks.attachXref("SITE_BASE", "content://docs/site.dwg") is DwgResult.Success)
        assertEquals(1, db.blocks.xrefs().size)
        assertTrue(db.blocks.bindXref("SITE_BASE") is DwgResult.Success)
        assertEquals(0, db.blocks.xrefs().size)
        assertTrue(db.blocks.getBlock("SITE_BASE")!!.isXrefBound)

        // Image reference attach / detach
        assertTrue(
            db.blocks.attachImageReference(
                DwgImageReference(name = "SURVEY_MAP", sourceUri = "content://media/survey.png", transparencyPercent = 40)
            ) is DwgResult.Success
        )
        assertEquals(1, db.blocks.imageReferences().size)
        assertTrue(db.blocks.detachImageReference("SURVEY_MAP"))
        assertEquals(0, db.blocks.imageReferences().size)
    }

    @Test
    fun `renderer applies layer and entity transparency to stroke alpha`() {
        val doc = DwgDocument(fileName = "alpha.dwg")
        doc.upsertLayer(DwgLayer(name = "GLASS", argbColor = 0xFF00E5FFL, transparencyPercent = 50))
        doc.createEntity(
            DwgEntity.Line(
                meta = DwgEntityMetadata(handle = "G1", layerName = "GLASS"),
                start = DwgVec3(0.0, 0.0, 0.0),
                end = DwgVec3(100.0, 0.0, 0.0)
            )
        )
        val vp = DwgViewport(400f, 400f, DwgVec2(50.0, 0.0), 2f)
        val frame = (DwgRenderer().buildFrame(doc, vp) as DwgResult.Success).value
        val alpha = (frame.commands.first().style.argbColor ushr 24) and 0xFFL
        // 50% transparency of 255 => ~127
        assertTrue("Expected alpha near 127, got $alpha", alpha in 126L..128L)
    }
}
