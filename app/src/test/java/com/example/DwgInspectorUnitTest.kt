package com.example

import com.example.cad.io.DwgEngine
import com.example.cad.io.DwgPreviewFormat
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DwgInspectorUnitTest {

    private fun writeInt32LE(buf: ByteArray, offset: Int, value: Int) {
        ByteBuffer.wrap(buf, offset, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(value)
    }

    private fun writeInt16LE(buf: ByteArray, offset: Int, value: Int) {
        ByteBuffer.wrap(buf, offset, 2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort())
    }

    @Test
    fun inspectAc1032_usesShortVersionStringAndNoClippingText() {
        val fake = ByteArray(128)
        "AC1032".toByteArray(Charsets.US_ASCII).copyInto(fake, 0)
        writeInt32LE(fake, 13, 64)

        val info = DwgEngine.inspectBytes(fake)
        assertTrue(info.isSupportedBinary)
        assertEquals("AC1032", info.signature)
        assertEquals("AutoCAD 2018–2024+", info.autoCadVersion)

        val doc = DwgEngine.createInspectionDocument("d1", "Sample.dwg", info)
        assertTrue(doc.isReadOnlyDwgStub)
        assertEquals("DWG", doc.fileFormat)
    }

    @Test
    fun extractPreview_parsesOfficialSentinelWithPngPayload() {
        val pngBytes = byteArrayOf(
            0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(),
            0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x00, 'I'.code.toByte(), 'E'.code.toByte(), 'N'.code.toByte(), 'D'.code.toByte(),
            0xAE.toByte(), 0x42, 0x60, 0x82.toByte()
        )
        val sentinelOffset = 64
        val dataOffset = sentinelOffset + 16 + 5 + 9 // sentinel + size(4) + count(1) + 1 entry(9)
        val dwg = ByteArray(dataOffset + pngBytes.size + 16)
        "AC1032".toByteArray(Charsets.US_ASCII).copyInto(dwg, 0)
        writeInt32LE(dwg, 13, sentinelOffset)

        // Write official 16-byte preview sentinel
        DwgEngine.PREVIEW_START_SENTINEL.copyInto(dwg, sentinelOffset)
        writeInt32LE(dwg, sentinelOffset + 16, 1 + 9 + pngBytes.size) // overall size
        dwg[sentinelOffset + 20] = 1 // numImages = 1
        dwg[sentinelOffset + 21] = 6 // code 6 = PNG
        writeInt32LE(dwg, sentinelOffset + 22, dataOffset)
        writeInt32LE(dwg, sentinelOffset + 26, pngBytes.size)
        pngBytes.copyInto(dwg, dataOffset)

        val info = DwgEngine.inspectBytes(dwg)
        assertTrue(info.hasEmbeddedPreview)
        assertEquals("PNG", info.previewFormat)

        val preview = DwgEngine.extractEmbeddedPreviewBytes(dwg, info.previewOffsetBytes)
        assertNotNull(preview)
        assertEquals(DwgPreviewFormat.PNG, preview!!.format)
        assertArrayEquals(pngBytes, preview.bytes)
    }

    @Test
    fun extractPreview_parsesOfficialSentinelWithRawDibAndSynthesizesBmpHeader() {
        // Minimal 24-bit 2x2 raw DIB (BITMAPINFOHEADER 40 bytes + 16 bytes pixel data)
        val dib = ByteArray(40 + 16)
        writeInt32LE(dib, 0, 40) // biSize
        writeInt32LE(dib, 4, 2)  // width
        writeInt32LE(dib, 8, 2)  // height
        writeInt16LE(dib, 12, 1) // planes
        writeInt16LE(dib, 14, 24) // bitCount = 24
        writeInt32LE(dib, 16, 0) // BI_RGB

        val sentinelOffset = 64
        val dataOffset = sentinelOffset + 16 + 5 + 9
        val dwg = ByteArray(dataOffset + dib.size + 16)
        "AC1032".toByteArray(Charsets.US_ASCII).copyInto(dwg, 0)
        writeInt32LE(dwg, 13, sentinelOffset)

        DwgEngine.PREVIEW_START_SENTINEL.copyInto(dwg, sentinelOffset)
        writeInt32LE(dwg, sentinelOffset + 16, 1 + 9 + dib.size)
        dwg[sentinelOffset + 20] = 1
        dwg[sentinelOffset + 21] = 2 // code 2 = BMP (raw DIB)
        writeInt32LE(dwg, sentinelOffset + 22, dataOffset)
        writeInt32LE(dwg, sentinelOffset + 26, dib.size)
        dib.copyInto(dwg, dataOffset)

        val info = DwgEngine.inspectBytes(dwg)
        assertTrue(info.hasEmbeddedPreview)
        assertEquals("BMP", info.previewFormat)

        val preview = DwgEngine.extractEmbeddedPreviewBytes(dwg, info.previewOffsetBytes)
        assertNotNull(preview)
        assertEquals(DwgPreviewFormat.BMP, preview!!.format)
        assertTrue(preview.isSynthesizedBmpHeader)
        assertEquals('B'.code.toByte(), preview.bytes[0])
        assertEquals('M'.code.toByte(), preview.bytes[1])
        assertEquals(14 + dib.size, preview.bytes.size)
        // Pixel data offset for 40-byte BITMAPINFOHEADER with 24-bit no palette = 54
        val pixelOffset = ByteBuffer.wrap(preview.bytes, 10, 4).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(54, pixelOffset)
    }

    @Test
    fun extractPreview_prefersPngOverBmpWhenBothPresent() {
        val dib = ByteArray(40 + 16)
        writeInt32LE(dib, 0, 40)
        writeInt32LE(dib, 4, 2)
        writeInt32LE(dib, 8, 2)
        writeInt16LE(dib, 12, 1)
        writeInt16LE(dib, 14, 24)

        val pngBytes = byteArrayOf(
            0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(),
            0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x00, 'I'.code.toByte(), 'E'.code.toByte(), 'N'.code.toByte(), 'D'.code.toByte(),
            0xAE.toByte(), 0x42, 0x60, 0x82.toByte()
        )

        val sentinelOffset = 48
        val dibStart = sentinelOffset + 16 + 5 + 18
        val pngStart = dibStart + dib.size
        val dwg = ByteArray(pngStart + pngBytes.size + 16)
        "AC1027".toByteArray(Charsets.US_ASCII).copyInto(dwg, 0)
        writeInt32LE(dwg, 13, sentinelOffset)

        DwgEngine.PREVIEW_START_SENTINEL.copyInto(dwg, sentinelOffset)
        writeInt32LE(dwg, sentinelOffset + 16, 1 + 18 + dib.size + pngBytes.size)
        dwg[sentinelOffset + 20] = 2
        // Record 1: BMP
        dwg[sentinelOffset + 21] = 2
        writeInt32LE(dwg, sentinelOffset + 22, dibStart)
        writeInt32LE(dwg, sentinelOffset + 26, dib.size)
        // Record 2: PNG
        dwg[sentinelOffset + 30] = 6
        writeInt32LE(dwg, sentinelOffset + 31, pngStart)
        writeInt32LE(dwg, sentinelOffset + 35, pngBytes.size)

        dib.copyInto(dwg, dibStart)
        pngBytes.copyInto(dwg, pngStart)

        val preview = DwgEngine.extractEmbeddedPreviewBytes(dwg, sentinelOffset)
        assertNotNull(preview)
        assertEquals(DwgPreviewFormat.PNG, preview!!.format)
    }

    @Test
    fun wrapDibAsBmp_computes8BitPaletteOffsetProperly() {
        val dib = ByteArray(40 + 256 * 4 + 16)
        writeInt32LE(dib, 0, 40)
        writeInt32LE(dib, 4, 4)
        writeInt32LE(dib, 8, 4)
        writeInt16LE(dib, 12, 1)
        writeInt16LE(dib, 14, 8) // 8-bit indexed -> 256 * 4 palette bytes

        val bmp = DwgEngine.wrapDibAsBmp(dib)
        assertNotNull(bmp)
        val pixelOffset = ByteBuffer.wrap(bmp!!, 10, 4).order(ByteOrder.LITTLE_ENDIAN).int
        assertEquals(14 + 40 + 256 * 4, pixelOffset)
    }
}
