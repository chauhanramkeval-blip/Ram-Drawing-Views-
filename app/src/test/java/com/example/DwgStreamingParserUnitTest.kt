package com.example

import com.example.cad.io.DwgBinaryParser
import com.example.cad.io.DwgConversionService
import com.example.cad.io.DwgLoadProgress
import com.example.cad.io.LibreDwgNativeBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DwgStreamingParserUnitTest {

    @Test
    fun streamingInspect_handles12MbAc1032WithoutOomAndReportsProgress() {
        val temp = File.createTempFile("large_ac1032_", ".dwg")
        try {
            val totalSize = 12L * 1024L * 1024L // 12 MB
            RandomAccessFile(temp, "rw").use { raf ->
                raf.setLength(totalSize)
                raf.seek(0L)
                raf.write("AC1032".toByteArray(Charsets.US_ASCII))
                raf.seek(11L)
                raf.writeByte(3) // maintenance version
                raf.seek(13L)
                val off = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(1024).array()
                raf.write(off)
                raf.seek(19L)
                val cp = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(30).array()
                raf.write(cp)
                // Write a few non-zero bytes in R2004+ file header area at 0x80
                raf.seek(0x80L)
                raf.write(ByteArray(32) { 0x5A })
            }

            val progressEvents = mutableListOf<DwgLoadProgress>()
            val header = DwgBinaryParser.inspectFileStreaming(temp) { progressEvents.add(it) }

            assertEquals("AC1032", header.signature)
            assertTrue(header.isSupportedBinary)
            assertEquals("AutoCAD 2018–2024+", header.autoCadVersion)
            assertEquals(totalSize, header.fileSizeBytes)
            assertEquals(3, header.maintenanceVersion)
            assertEquals(30, header.codePage)
            assertTrue(header.hasEmbeddedPreview)
            assertTrue(header.sectionCount > 0)
            assertTrue(progressEvents.isNotEmpty())
            assertTrue(DwgBinaryParser.isLargeDwg(header.fileSizeBytes))
        } finally {
            temp.delete()
        }
    }

    @Test
    fun openDwgWorkspace_neverBlocksWithReadOnlyStub() {
        val dwg = File.createTempFile("sample_ac1032_", ".dwg")
        val outDxf = File.createTempFile("sample_out_", ".dxf")
        try {
            val headerBytes = ByteArray(256)
            System.arraycopy("AC1032".toByteArray(Charsets.US_ASCII), 0, headerBytes, 0, 6)
            dwg.writeBytes(headerBytes)

            val doc = DwgBinaryParser.openDwgWorkspace(dwg, "test_id", "FloorPlan.dwg", outDxf)
            assertFalse(doc.isReadOnlyDwgStub)
            assertEquals("FloorPlan", doc.name)
            assertEquals(dwg.absolutePath, doc.sourceDwgPath)
            assertEquals("DWG", doc.fileFormat)
            assertTrue(doc.dwgHeaderInfo?.isSupportedBinary == true)
        } finally {
            dwg.delete()
            outDxf.delete()
        }
    }

    @Test
    fun converterUrlValidation_enforcesHttpsOrLocalHosts() {
        assertTrue(DwgConversionService.validateEndpointUrl("https://cad.example.com/convert").isSuccess)
        assertTrue(DwgConversionService.validateEndpointUrl("http://10.0.2.2:8080/dwg2dxf").isSuccess)
        assertTrue(DwgConversionService.validateEndpointUrl("http://localhost:5000/convert").isSuccess)
        assertTrue(DwgConversionService.validateEndpointUrl("http://192.168.1.25:3000/convert").isSuccess)

        assertTrue(DwgConversionService.validateEndpointUrl("").isFailure)
        assertTrue(DwgConversionService.validateEndpointUrl("http://public.example.com/convert").isFailure)
        assertTrue(DwgConversionService.validateEndpointUrl("ftp://example.com/file").isFailure)
    }

    @Test
    fun looksLikeDxf_acceptsValidDxfAndRejectsHtml() {
        val valid = File.createTempFile("valid_", ".dxf")
        val html = File.createTempFile("error_", ".dxf")
        try {
            valid.writeText("0\nSECTION\n2\nHEADER\n0\nENDSEC\n0\nEOF\n")
            html.writeText("<html><body>500 Internal Server Error</body></html>")
            assertTrue(DwgConversionService.looksLikeDxf(valid))
            assertFalse(DwgConversionService.looksLikeDxf(html))
        } finally {
            valid.delete()
            html.delete()
        }
    }

    @Test
    fun libreDwgBridge_degradesGracefullyWhenNativeLibraryUnlinked() {
        if (!LibreDwgNativeBridge.isNativeAvailable) {
            val dummyIn = File.createTempFile("in_", ".dwg")
            val dummyOut = File.createTempFile("out_", ".dxf")
            try {
                dummyIn.writeBytes(ByteArray(32))
                val res = LibreDwgNativeBridge.convertDwgToDxfFile(dummyIn, dummyOut)
                assertTrue(res.isFailure)
            } finally {
                dummyIn.delete()
                dummyOut.delete()
            }
        }
    }
}
