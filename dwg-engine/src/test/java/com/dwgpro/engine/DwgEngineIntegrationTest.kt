package com.dwgpro.engine

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.charset.StandardCharsets

class DwgEngineIntegrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun makeHeader(sig: String, sizeBytes: Int = 128, maintenance: Int = 4, codePage: Int = 30): ByteArray {
        val bytes = ByteArray(sizeBytes)
        val ascii = sig.toByteArray(StandardCharsets.US_ASCII)
        System.arraycopy(ascii, 0, bytes, 0, minOf(ascii.size, bytes.size))
        if (bytes.size > 11) bytes[11] = maintenance.toByte()
        if (bytes.size > 20) {
            bytes[19] = (codePage and 0xFF).toByte()
            bytes[20] = ((codePage shr 8) and 0xFF).toByte()
        }
        return bytes
    }

    @Test
    fun `version detector identifies AC1009 through AC1032 accurately`() {
        val versions = listOf("AC1009", "AC1012", "AC1014", "AC1015", "AC1018", "AC1021", "AC1024", "AC1027", "AC1032")
        for (sig in versions) {
            val res = DwgVersionDetector.detectFromBytes(
                headerBytes = makeHeader(sig),
                fileSizeBytes = 2048L,
                backendKind = DwgBackendKind.ODA_DRAWINGS_SDK
            )
            assertTrue("Expected success for $sig", res is DwgResult.Success)
            val info = (res as DwgResult.Success).value.versionInfo
            assertEquals(sig, info.signature)
            assertTrue(info.odaSupportedRead)
            assertTrue(info.odaSupportedWrite)
            assertEquals(DwgCompatibilityStatus.SUPPORTED_READ_WRITE, info.status)
        }
    }

    @Test
    fun `version detector flags unlinked backend honestly as requiring conversion`() {
        val res = DwgVersionDetector.detectFromBytes(
            headerBytes = makeHeader("AC1032"),
            fileSizeBytes = 13L * 1024L * 1024L,
            backendKind = DwgBackendKind.UNLINKED
        )
        assertTrue(res is DwgResult.Success)
        val info = (res as DwgResult.Success).value.versionInfo
        assertTrue(info.odaSupportedRead)
        assertFalse(info.activeBackendReadSupported)
        assertFalse(info.activeBackendWriteSupported)
        assertTrue(info.requiresConversion)
        assertEquals(DwgCompatibilityStatus.REQUIRES_CONVERSION, info.status)
    }

    @Test
    fun `version detector marks LibreDWG AC1032 as read only`() {
        val info = DwgVersionDetector.evaluateSignature("AC1032", DwgBackendKind.LIBREDWG_GPLV3)
        assertTrue(info.libreDwgSupportedRead)
        assertFalse(info.libreDwgSupportedWrite)
        assertEquals(DwgCompatibilityStatus.SUPPORTED_READ_ONLY, info.status)
    }

    @Test
    fun `version detector rejects corrupted header and unsupported future version`() {
        val tooShort = DwgVersionDetector.detectFromBytes(byteArrayOf(0x41, 0x43))
        assertTrue(tooShort is DwgResult.Failure)
        assertTrue(tooShort.errorOrNull() is DwgEngineError.CorruptedDrawing)

        val garbage = DwgVersionDetector.detectFromBytes("NOTDWG123456".toByteArray())
        assertTrue(garbage is DwgResult.Failure)
        assertTrue(garbage.errorOrNull() is DwgEngineError.CorruptedDrawing)

        val future = DwgVersionDetector.evaluateSignature("AC1099", DwgBackendKind.ODA_DRAWINGS_SDK)
        assertFalse(future.isKnownDwgSignature)
        assertEquals(DwgCompatibilityStatus.UNSUPPORTED_OR_CORRUPT, future.status)
    }

    @Test
    fun `editable document supports CRUD transforms spaces layers and proxy preservation`() {
        val doc = DwgDocument(fileName = "site_plan.dwg")
        doc.upsertLayer(DwgLayer(name = "WALLS", argbColor = 0xFF00E5FFL, lineWeightHundredthsMm = 50))
        doc.upsertLayout(DwgLayout(name = "Layout1", space = DwgSpace.PAPER, tabOrder = 1))

        val line = doc.createEntity(
            DwgEntity.Line(
                meta = DwgEntityMetadata(handle = "L1", layerName = "WALLS", space = DwgSpace.MODEL),
                start = DwgVec3(0.0, 0.0, 0.0),
                end = DwgVec3(100.0, 0.0, 0.0)
            )
        )
        doc.createEntity(
            DwgEntity.Text(
                meta = DwgEntityMetadata(handle = "T1", layerName = "0", space = DwgSpace.PAPER, layoutName = "Layout1"),
                content = "SHEET A1",
                insertionPoint = DwgVec3(10.0, 10.0, 0.0)
            )
        )
        doc.createEntity(
            DwgEntity.UnsupportedProxyEntity(
                meta = DwgEntityMetadata(handle = "P1", layerName = "0", space = DwgSpace.MODEL),
                dxfClassName = "AEC_WALL",
                boundingBox = DwgBounds(0.0, 0.0, 50.0, 10.0),
                rawBinaryPayload = byteArrayOf(0x01, 0x02, 0x03)
            )
        )

        assertTrue(doc.isDirty)
        assertEquals(2, doc.modelSpaceEntities().size)
        assertEquals(1, doc.paperSpaceEntities("Layout1").size)
        assertEquals(1, doc.proxyEntities().size)

        assertTrue(doc.selectEntity(line.meta.handle))
        assertEquals(1, doc.selectedEntities().size)

        assertEquals(1, doc.moveEntities(listOf("L1"), dx = 25.0, dy = 10.0))
        val moved = doc.findEntity("L1") as DwgEntity.Line
        assertEquals(25.0, moved.start.x, 1e-6)
        assertEquals(125.0, moved.end.x, 1e-6)

        assertEquals(1, doc.rotateEntities(listOf("L1"), DwgVec2(25.0, 10.0), angleDeg = 90.0))
        val rotated = doc.findEntity("L1") as DwgEntity.Line
        assertEquals(25.0, rotated.end.x, 1e-5)
        assertEquals(110.0, rotated.end.y, 1e-5)

        assertEquals(1, doc.scaleEntities(listOf("L1"), DwgVec2(25.0, 10.0), factor = 2.0))
        val scaled = doc.findEntity("L1") as DwgEntity.Line
        assertEquals(210.0, scaled.end.y, 1e-5)

        assertEquals(1, doc.changeLayer(listOf("L1"), "DOORS"))
        assertEquals("DOORS", doc.findEntity("L1")!!.meta.layerName)
        assertEquals(1, doc.updateProperties(listOf("L1"), colorArgb = 0xFFFFAB00L, lineWeightOverride = 70))
        assertEquals(0xFFFFAB00L, doc.findEntity("L1")!!.meta.colorArgb)

        val offset = doc.offsetLine("L1", signedDistance = 15.0)
        assertNotNull(offset)
        assertEquals(3, doc.modelSpaceEntities().size)

        assertTrue(doc.deleteEntity(offset!!.meta.handle))
        assertEquals(2, doc.modelSpaceEntities().size)

        // Proxy payload preserved intact across edits
        assertEquals("AEC_WALL", doc.proxyEntities().first().dxfClassName)
        assertEquals(3, doc.proxyEntities().first().rawBinaryPayload.size)

        doc.markSaved()
        assertFalse(doc.isDirty)
    }

    @Test
    fun `file writer strictly rejects DXF renamed as DWG and refuses unlinked saves`() = runTest {
        val writer = DwgFileWriter(UnlinkedDwgBackend())
        val fakeDwg = tempFolder.newFile("fake_renamed.dwg")
        fakeDwg.writeText(
            """
            0
            SECTION
            2
            HEADER
            9
            ${'$'}ACADVER
            1
            AC1024
            0
            ENDSEC
            0
            EOF
            """.trimIndent()
        )

        val validateRes = writer.validateDwg(fakeDwg)
        assertTrue(validateRes is DwgResult.Failure)
        assertTrue(validateRes.errorOrNull() is DwgEngineError.InvalidOutput)
        assertTrue(validateRes.errorOrNull()!!.message.contains("DXF"))

        val saveRes = writer.saveDwg(DwgDocument(fileName = "out.dwg"), tempFolder.newFile("out.dwg"), "AC1032")
        assertTrue(saveRes is DwgResult.Failure)
        assertTrue(saveRes.errorOrNull() is DwgEngineError.MissingSdk)
    }

    @Test
    fun `file writer accepts genuine AC1032 binary signature header`() {
        val writer = DwgFileWriter(UnlinkedDwgBackend())
        val dwgFile = File(tempFolder.root, "header_valid.dwg")
        dwgFile.writeBytes(makeHeader("AC1032", sizeBytes = 256))
        val res = writer.validateDwg(dwgFile)
        assertTrue(res is DwgResult.Success)
        assertEquals("AC1032", (res as DwgResult.Success).value.signature)
    }

    @Test
    fun `renderer applies viewport culling layer visibility and CAD Y axis inversion`() {
        val doc = DwgDocument(fileName = "render_test.dwg")
        doc.upsertLayer(DwgLayer(name = "HIDDEN_LAYER", isVisible = false))
        doc.createEntity(
            DwgEntity.Line(
                meta = DwgEntityMetadata(handle = "VISIBLE", layerName = "0"),
                start = DwgVec3(0.0, 0.0, 0.0),
                end = DwgVec3(0.0, 50.0, 0.0)
            )
        )
        doc.createEntity(
            DwgEntity.Line(
                meta = DwgEntityMetadata(handle = "HIDDEN", layerName = "HIDDEN_LAYER"),
                start = DwgVec3(0.0, 0.0, 0.0),
                end = DwgVec3(50.0, 0.0, 0.0)
            )
        )
        doc.createEntity(
            DwgEntity.Line(
                meta = DwgEntityMetadata(handle = "OUT_OF_VIEW", layerName = "0"),
                start = DwgVec3(5000.0, 5000.0, 0.0),
                end = DwgVec3(5100.0, 5100.0, 0.0)
            )
        )

        val vp = DwgViewport(widthPx = 400f, heightPx = 400f, centerWorld = DwgVec2.ZERO, pixelsPerWorldUnit = 2f)
        val frameRes = DwgRenderer().buildFrame(doc, vp)
        assertTrue(frameRes is DwgResult.Success)
        val frame = (frameRes as DwgResult.Success).value
        assertEquals(1, frame.commands.size)
        assertEquals(2, frame.culledCount)

        val cmd = frame.commands.first() as DwgRenderCommand.Line
        assertEquals("VISIBLE", cmd.handle)
        assertEquals(200f, cmd.x1, 0.01f)
        assertEquals(200f, cmd.y1, 0.01f)
        // +50 CAD Y maps UP on screen => smaller screen Y (200 - 100 = 100)
        assertEquals(100f, cmd.y2, 0.01f)
    }

    @Test
    fun `converter validates DXF and PDF outputs and reports missing SDK honestly`() = runTest {
        val converter = DwgConverter(UnlinkedDwgBackend())

        val validDxf = tempFolder.newFile("valid.dxf").apply {
            writeText("0\nSECTION\n2\nHEADER\n9\n\$ACADVER\n1\nAC1024\n0\nENDSEC\n0\nEOF\n")
        }
        assertTrue(converter.validateDxfOutput(validDxf) is DwgResult.Success)

        val badDxf = tempFolder.newFile("bad.dxf").apply { writeText("random garbage not dxf content here") }
        assertTrue(converter.validateDxfOutput(badDxf) is DwgResult.Failure)

        val validPdf = tempFolder.newFile("valid.pdf").apply { writeText("%PDF-1.7\n1 0 obj<<>>endobj\n%%EOF\n") }
        assertTrue(converter.validatePdfOutput(validPdf) is DwgResult.Success)

        val badPdf = tempFolder.newFile("bad.pdf").apply { writeText("not a pdf document at all") }
        assertTrue(converter.validatePdfOutput(badPdf) is DwgResult.Failure)

        val dwg = tempFolder.newFile("input.dwg").apply { writeBytes(makeHeader("AC1032", 256)) }
        val convRes = converter.dwgToDxf(dwg, tempFolder.newFile("out.dxf"))
        assertTrue(convRes is DwgResult.Failure)
        assertTrue(convRes.errorOrNull() is DwgEngineError.MissingSdk)
    }

    @Test
    fun `error handler maps all 11 error cases to non blank user friendly messages`() {
        val errors = listOf(
            DwgEngineError.MissingSdk(),
            DwgEngineError.InvalidLicense(),
            DwgEngineError.UnsupportedVersion("AC1099", "AC1004–AC1032"),
            DwgEngineError.CorruptedDrawing(),
            DwgEngineError.FailedOpen("IO error"),
            DwgEngineError.FailedRender("Bad arc"),
            DwgEngineError.FailedSave("Disk full"),
            DwgEngineError.MissingNativeLibrary(),
            DwgEngineError.AbiIncompatibility(listOf("arm64-v8a"), listOf("x86_64")),
            DwgEngineError.MemoryLimitation(),
            DwgEngineError.InvalidOutput("DWG")
        )
        assertEquals(11, errors.size)
        for (err in errors) {
            assertTrue("Blank message for ${err::class.simpleName}", DwgErrorHandler.userFriendlyMessage(err).isNotBlank())
        }
    }
}
