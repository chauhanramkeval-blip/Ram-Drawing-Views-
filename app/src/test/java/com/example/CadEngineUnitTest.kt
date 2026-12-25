package com.example

import com.example.cad.engine.*
import com.example.cad.io.DwgEngine
import com.example.cad.io.DxfParser
import com.example.cad.io.DxfWriter
import com.example.cad.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class CadEngineUnitTest {

    @Test
    fun dxfRoundTripPreservesEntitiesLayersAndUnits() {
        val original = CadDocument(
            id = "test_doc",
            name = "UnitTestSheet",
            unit = CadUnit.CM,
            layers = listOf(
                CadLayer("0", 7),
                CadLayer("WALLS", 4, CadLinetype.DASHED, 0.4f)
            ),
            entities = listOf(
                LineEntity(layerName = "WALLS", start = Vec2(0.0, 0.0), end = Vec2(120.5, 45.25)),
                CircleEntity(layerName = "0", center = Vec2(50.0, 50.0), radius = 25.0),
                PolylineEntity(
                    layerName = "WALLS",
                    vertices = listOf(Vec2(0.0, 0.0), Vec2(100.0, 0.0), Vec2(100.0, 60.0), Vec2(0.0, 60.0)),
                    isClosed = true
                ),
                TextEntity(layerName = "0", position = Vec2(10.0, 20.0), text = "ROOM A", height = 12.0),
                DimensionEntity(
                    layerName = "0", kind = DimensionKind.ALIGNED,
                    p1 = Vec2(0.0, 0.0), p2 = Vec2(100.0, 0.0), dimLinePoint = Vec2(50.0, -15.0),
                    measuredValue = 100.0
                )
            )
        )

        val dxf = DxfWriter.serialize(original)
        assertTrue(dxf.contains("AC1024"))
        assertTrue(dxf.contains("WALLS"))
        assertTrue(dxf.contains("LWPOLYLINE"))

        val parsed = DxfParser.parse(dxf, "test_doc", "UnitTestSheet.dxf")
        assertEquals(CadUnit.CM, parsed.unit)
        assertEquals(original.entities.size, parsed.entities.size)
        assertTrue(parsed.layers.any { it.name == "WALLS" && it.linetype == CadLinetype.DASHED })
        val line = parsed.entities.filterIsInstance<LineEntity>().first()
        assertEquals(120.5, line.end.x, 0.01)
        assertEquals(45.25, line.end.y, 0.01)
    }

    @Test
    fun dwgHeaderInspectorDetectsAutoCadVersions() {
        val fake2018 = "AC1032\u0000\u0000\u0000\u0000\u0000\u0003\u0000\u0000\u0000\u0000\u0000\u0000\u0000\u0000\u0000\u0000".toByteArray(Charsets.US_ASCII)
        val info = DwgEngine.inspectBytes(fake2018)
        assertEquals("AC1032", info.signature)
        assertTrue(info.isSupportedBinary)
        assertTrue(info.autoCadVersion.contains("2018"))

        val invalid = "NOTDWG1234567890123456".toByteArray(Charsets.US_ASCII)
        assertFalse(DwgEngine.inspectBytes(invalid).isSupportedBinary)
    }

    @Test
    fun geometryCalculationsAndModifyOpsAreAccurate() {
        val rect = CadGeometry.rectangleVertices(Vec2(0.0, 0.0), Vec2(100.0, 50.0))
        assertEquals(5000.0, CadGeometry.polygonArea(rect), 0.01)
        assertEquals(300.0, CadGeometry.polygonPerimeter(rect, true), 0.01)

        val inter = CadGeometry.lineLineIntersection(
            Vec2(0.0, 0.0), Vec2(10.0, 10.0),
            Vec2(0.0, 10.0), Vec2(10.0, 0.0)
        )
        assertNotNull(inter)
        assertEquals(5.0, inter!!.x, 0.001)
        assertEquals(5.0, inter.y, 0.001)

        val l1 = LineEntity(start = Vec2(0.0, 0.0), end = Vec2(100.0, 0.0))
        val l2 = LineEntity(start = Vec2(100.0, 0.0), end = Vec2(100.0, 80.0))
        val filleted = CadModifyOps.filletTwoLines(l1, l2, 10.0)
        assertNotNull(filleted)
        assertNotNull(filleted!!.third)
        assertEquals(10.0, filleted.third!!.radius, 0.01)

        val joined = CadModifyOps.joinLines(listOf(l1, l2))
        assertNotNull(joined)
        assertEquals(3, joined!!.vertices.size)
    }

    @Test
    fun osnapAndCommandLineParserWorkCorrectly() {
        val doc = CadDocument(
            id = "s", name = "S",
            entities = listOf(LineEntity(start = Vec2(0.0, 0.0), end = Vec2(100.0, 0.0)))
        )
        val (snapped, osnap) = OsnapEngine.resolvePoint(
            rawWorld = Vec2(49.0, 2.0),
            anchor = null,
            doc = doc,
            snapConfig = SnapConfig(osnapEnabled = true),
            pickRadiusWorld = 10.0
        )
        assertEquals(OsnapType.MIDPOINT, osnap?.type)
        assertEquals(50.0, snapped.x, 0.01)

        assertEquals(ParsedCliInput.SwitchTool(CadTool.CIRCLE), CadCommandParser.parse("c", null))
        val polar = CadCommandParser.parse("@100<90", Vec2(10.0, 10.0)) as ParsedCliInput.Point
        assertTrue(abs(polar.point.x - 10.0) < 0.01)
        assertTrue(abs(polar.point.y - 110.0) < 0.01)
    }

    @Test
    fun unitConversionMatchesIsoFactors() {
        assertEquals(25.4, CadUnit.INCH.convert(1.0, CadUnit.MM), 0.001)
        assertEquals(1.0, CadUnit.FEET.convert(1.0, CadUnit.FEET), 0.001)
        assertEquals(100.0, CadUnit.M.convert(1.0, CadUnit.CM), 0.001)
    }
}
