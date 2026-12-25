package com.example.cad.io

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.dwgpro.engine.DwgEngineManager
import com.dwgpro.engine.DwgErrorHandler
import com.example.cad.model.*
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Clean abstraction bridging `:app` to the genuine `:dwg-engine` module (ODA Drawings SDK or
 * optional GPLv3 LibreDWG NDK). Native binary DWG read/write is NOT faked: without a licensed SDK
 * linked via JNI, DwgEngine performs authentic DWG binary header parsing, version detection, and
 * embedded preview image extraction.
 */
interface DwgSdkAdapter {
    val sdkName: String
    val isAvailable: Boolean
    fun readDwgToDocument(bytes: ByteArray, documentId: String, fileName: String): Result<CadDocument>
    fun writeDocumentToDwg(doc: CadDocument, targetVersion: String = "AC1032"): Result<ByteArray>
}

class ManagedDwgSdkAdapter : DwgSdkAdapter {
    override val sdkName: String
        get() = DwgEngineManager.currentDiagnostics().activeBackendKind.displayName

    override val isAvailable: Boolean
        get() = DwgEngineManager.currentDiagnostics().initialized &&
            DwgEngineManager.currentDiagnostics().capabilities.supportsNativeRead

    override fun readDwgToDocument(bytes: ByteArray, documentId: String, fileName: String): Result<CadDocument> {
        val diag = DwgEngineManager.currentDiagnostics()
        val msg = diag.lastError?.let { DwgErrorHandler.userFriendlyMessage(it) }
            ?: "Native DWG database reading requires linking ODA Drawings SDK (C++/JNI + commercial license) or GPLv3 LibreDWG. See dwg-engine/README_SDK_SETUP.md."
        return Result.failure(IllegalStateException(msg))
    }

    override fun writeDocumentToDwg(doc: CadDocument, targetVersion: String): Result<ByteArray> {
        val diag = DwgEngineManager.currentDiagnostics()
        val msg = diag.lastError?.let { DwgErrorHandler.userFriendlyMessage(it) }
            ?: "Native DWG binary writing ($targetVersion) requires linking a licensed ODA Drawings SDK. Use Save As DXF for lossless vector export."
        return Result.failure(IllegalStateException(msg))
    }
}

enum class DwgPreviewFormat(val label: String) {
    PNG("PNG"),
    BMP("BMP"),
    WMF("WMF")
}

data class DwgPreviewData(
    val bytes: ByteArray,
    val format: DwgPreviewFormat,
    val isSynthesizedBmpHeader: Boolean = false
)

object DwgEngine {

    val adapter: DwgSdkAdapter = ManagedDwgSdkAdapter()

    // Official AutoCAD DWG Preview Image Data Start Sentinel (16 bytes)
    internal val PREVIEW_START_SENTINEL = byteArrayOf(
        0x1F.toByte(), 0x25.toByte(), 0x6D.toByte(), 0x07.toByte(),
        0xD4.toByte(), 0x36.toByte(), 0x28.toByte(), 0x28.toByte(),
        0x9D.toByte(), 0x57.toByte(), 0xCA.toByte(), 0x3F.toByte(),
        0x9D.toByte(), 0x44.toByte(), 0x10.toByte(), 0x2B.toByte()
    )

    private val PNG_MAGIC = byteArrayOf(
        0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(),
        0x0D.toByte(), 0x0A.toByte(), 0x1A.toByte(), 0x0A.toByte()
    )

    // Short, crisp version labels that never overflow inspector headers or cards
    private val versionMap = mapOf(
        "AC1009" to "AutoCAD R12",
        "AC1012" to "AutoCAD R13",
        "AC1014" to "AutoCAD R14",
        "AC1015" to "AutoCAD 2000–2002",
        "AC1018" to "AutoCAD 2004–2006",
        "AC1021" to "AutoCAD 2007–2009",
        "AC1024" to "AutoCAD 2010–2012",
        "AC1027" to "AutoCAD 2013–2017",
        "AC1032" to "AutoCAD 2018–2024+"
    )

    fun inspectBytes(bytes: ByteArray): DwgHeaderInfo {
        if (bytes.size < 18) {
            return DwgHeaderInfo(
                signature = "INVALID",
                autoCadVersion = "Unknown / Corrupted",
                isSupportedBinary = false,
                fileSizeBytes = bytes.size.toLong(),
                hasEmbeddedPreview = false,
                notes = "File too small to be a valid AutoCAD DWG binary."
            )
        }

        val sig = String(bytes, 0, 6, Charsets.US_ASCII)
        val versionName = versionMap[sig] ?: "Unrecognized ($sig)"
        val isKnownDwg = versionMap.containsKey(sig)
        val maintVer = bytes[11].toInt() and 0xFF
        val previewOffset = if (bytes.size >= 17) {
            ByteBuffer.wrap(bytes, 13, 4).order(ByteOrder.LITTLE_ENDIAN).int
        } else -1
        val codePage = if (bytes.size >= 21) {
            ByteBuffer.wrap(bytes, 19, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
        } else 0
        val hasPreviewSeeker = previewOffset in 32 until bytes.size

        // Probe preview format without allocating a Bitmap
        val detectedPreview = if (isKnownDwg) {
            detectPreviewFormat(bytes, if (hasPreviewSeeker) previewOffset else -1)
        } else null
        val hasPreview = hasPreviewSeeker || detectedPreview != null

        val notes = if (isKnownDwg) {
            "Authentic DWG header detected ($sig • $versionName). Full binary entity editing requires linking ODA Drawings SDK (C++/JNI). Convert to DXF using ODA File Converter or AutoCAD for full native editing."
        } else {
            "File does not begin with a standard AutoCAD AC10xx binary signature."
        }

        return DwgHeaderInfo(
            signature = sig,
            autoCadVersion = versionName,
            isSupportedBinary = isKnownDwg,
            fileSizeBytes = bytes.size.toLong(),
            hasEmbeddedPreview = hasPreview,
            previewOffsetBytes = if (hasPreviewSeeker) previewOffset else -1,
            maintenanceVersion = maintVer,
            codePage = codePage,
            notes = notes,
            previewFormat = detectedPreview?.label
        )
    }

    fun inspectStream(inputStream: InputStream): Pair<DwgHeaderInfo, ByteArray> {
        val bytes = inputStream.use { it.readBytes() }
        return inspectBytes(bytes) to bytes
    }

    private fun detectPreviewFormat(bytes: ByteArray, previewOffset: Int): DwgPreviewFormat? {
        return extractEmbeddedPreviewBytes(
            bytes = bytes,
            previewOffsetBytes = previewOffset,
            allowFallbackScan = true
        )?.format
    }

    /**
     * Pure-JVM parser for AutoCAD DWG embedded thumbnail previews.
     * Supports:
     *  - Official 16-byte DWG preview sentinel table (PNG code 6, raw DIB/BMP code 2, WMF code 3).
     *  - Raw DIB-to-BMP conversion by synthesizing the 14-byte BITMAPFILEHEADER so Android BitmapFactory decodes it.
     *  - Fallback magic-byte scan for PNG (89 50 4E 47...) and complete BMP ("BM") near the image seeker offset.
     */
    fun extractEmbeddedPreviewBytes(
        bytes: ByteArray,
        previewOffsetBytes: Int,
        allowFallbackScan: Boolean = true
    ): DwgPreviewData? {
        // 1. Parse official AutoCAD preview sentinel right at previewOffsetBytes
        if (previewOffsetBytes in 0 until bytes.size - 21 && matchesSentinel(bytes, previewOffsetBytes)) {
            parseSentinelTable(bytes, previewOffsetBytes)?.let { return it }
        }

        if (!allowFallbackScan) return null

        // 2. Some DWG writers shift the seeker slightly or point to a wrapper — scan near previewOffsetBytes and start of file
        val nearStart = if (previewOffsetBytes > 4096) previewOffsetBytes - 4096 else 0
        val nearEnd = if (previewOffsetBytes >= 0) minOf(bytes.size - 21, previewOffsetBytes + 8192) else -1
        if (nearEnd > nearStart) {
            findSentinel(bytes, nearStart, nearEnd)?.let { pos ->
                parseSentinelTable(bytes, pos)?.let { return it }
            }
        }

        // 3. Direct PNG magic scan near previewOffsetBytes (or first 512 KB if offset missing)
        val scanStart = if (previewOffsetBytes in 0 until bytes.size) maxOf(0, previewOffsetBytes - 256) else 0
        val scanEnd = if (previewOffsetBytes in 0 until bytes.size) {
            minOf(bytes.size - PNG_MAGIC.size, previewOffsetBytes + 65536)
        } else {
            minOf(bytes.size - PNG_MAGIC.size, 524288)
        }

        for (i in scanStart..scanEnd) {
            if (matchesBytes(bytes, i, PNG_MAGIC)) {
                val pngSlice = extractPngSlice(bytes, i)
                if (pngSlice != null) {
                    return DwgPreviewData(pngSlice, DwgPreviewFormat.PNG)
                }
            }
        }

        // 4. Direct complete BMP ("BM") magic scan with header validation
        val bmpScanEnd = if (previewOffsetBytes in 0 until bytes.size) {
            minOf(bytes.size - 54, previewOffsetBytes + 65536)
        } else {
            minOf(bytes.size - 54, 524288)
        }
        for (i in scanStart..bmpScanEnd) {
            if (bytes[i] == 'B'.code.toByte() && bytes[i + 1] == 'M'.code.toByte()) {
                val bmpSlice = extractValidatedBmpSlice(bytes, i)
                if (bmpSlice != null) {
                    return DwgPreviewData(bmpSlice, DwgPreviewFormat.BMP)
                }
            }
        }

        return null
    }

    private fun parseSentinelTable(bytes: ByteArray, sentinelOffset: Int): DwgPreviewData? {
        val headerPos = sentinelOffset + PREVIEW_START_SENTINEL.size
        if (headerPos + 5 > bytes.size) return null

        val overallSize = readInt32LE(bytes, headerPos)
        if (overallSize <= 0) return null

        val numImages = bytes[headerPos + 4].toInt() and 0xFF
        if (numImages == 0 || numImages > 16) return null

        var wmfFallback: DwgPreviewData? = null
        var bmpCandidate: DwgPreviewData? = null

        var recPos = headerPos + 5
        for (idx in 0 until numImages) {
            if (recPos + 9 > bytes.size) break
            val code = bytes[recPos].toInt() and 0xFF
            val dataStart = readInt32LE(bytes, recPos + 1)
            val dataSize = readInt32LE(bytes, recPos + 5)
            recPos += 9

            if (dataStart < 0 || dataSize <= 0 || dataStart.toLong() + dataSize.toLong() > bytes.size.toLong()) {
                continue
            }

            when (code) {
                6 -> {
                    // PNG preview — prefer PNG when both PNG and BMP exist (crisper & smaller)
                    val slice = bytes.copyOfRange(dataStart, dataStart + dataSize)
                    if (slice.size >= 8 && matchesBytes(slice, 0, PNG_MAGIC)) {
                        return DwgPreviewData(slice, DwgPreviewFormat.PNG)
                    }
                }
                2 -> {
                    // BMP preview — AutoCAD typically writes a raw DIB (BITMAPINFOHEADER without 14-byte BITMAPFILEHEADER)
                    val raw = bytes.copyOfRange(dataStart, dataStart + dataSize)
                    if (raw.size >= 40) {
                        if (raw[0] == 'B'.code.toByte() && raw[1] == 'M'.code.toByte()) {
                            bmpCandidate = DwgPreviewData(raw, DwgPreviewFormat.BMP, isSynthesizedBmpHeader = false)
                        } else {
                            val wrapped = wrapDibAsBmp(raw)
                            if (wrapped != null) {
                                bmpCandidate = DwgPreviewData(wrapped, DwgPreviewFormat.BMP, isSynthesizedBmpHeader = true)
                            }
                        }
                    }
                }
                3 -> {
                    // WMF preview — recorded so UI can honestly note WMF isn't natively decoded
                    wmfFallback = DwgPreviewData(bytes.copyOfRange(dataStart, dataStart + dataSize), DwgPreviewFormat.WMF)
                }
            }
        }

        return bmpCandidate ?: wmfFallback
    }

    /**
     * Converts a raw Windows DIB (starting with BITMAPINFOHEADER) into a complete BMP file
     * by prepending a valid 14-byte BITMAPFILEHEADER.
     */
    internal fun wrapDibAsBmp(dib: ByteArray): ByteArray? {
        if (dib.size < 40) return null
        val biSize = readInt32LE(dib, 0)
        // Standard BITMAPINFOHEADER = 40, BITMAPV4HEADER = 108, BITMAPV5HEADER = 124
        if (biSize !in listOf(40, 52, 56, 108, 124) || biSize > dib.size) return null

        val width = readInt32LE(dib, 4)
        val height = readInt32LE(dib, 8)
        val bitCount = readUInt16LE(dib, 14)
        val compression = readInt32LE(dib, 16)
        val clrUsed = readInt32LE(dib, 32)

        if (width <= 0 || width > 8192 || height == 0 || kotlin.math.abs(height) > 8192) return null
        if (bitCount !in listOf(1, 4, 8, 16, 24, 32)) return null

        val paletteBytes = when {
            clrUsed > 0 && clrUsed <= 256 -> clrUsed * 4
            bitCount <= 8 -> (1 shl bitCount) * 4
            compression == 3 && biSize == 40 -> 12 // BI_BITFIELDS 3 DWORD masks
            else -> 0
        }

        val pixelOffset = 14 + biSize + paletteBytes
        val totalFileSize = 14 + dib.size
        if (pixelOffset >= totalFileSize) return null

        val bmp = ByteArray(totalFileSize)
        bmp[0] = 'B'.code.toByte()
        bmp[1] = 'M'.code.toByte()
        writeInt32LE(bmp, 2, totalFileSize)
        // reserved bytes 6..9 remain 0
        writeInt32LE(bmp, 10, pixelOffset)
        System.arraycopy(dib, 0, bmp, 14, dib.size)
        return bmp
    }

    /**
     * Decodes an embedded DWG thumbnail (PNG or BMP/DIB) into an Android Bitmap.
     */
    fun extractEmbeddedPreview(bytes: ByteArray, header: DwgHeaderInfo): Bitmap? {
        return try {
            val preview = extractEmbeddedPreviewBytes(
                bytes = bytes,
                previewOffsetBytes = header.previewOffsetBytes,
                allowFallbackScan = true
            ) ?: return null

            if (preview.format == DwgPreviewFormat.WMF) return null

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(preview.bytes, 0, preview.bytes.size, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return null

            // Cap decode resolution to stay memory-safe on large thumbnails
            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > 1280 || boundsOpts.outHeight / sampleSize > 1280) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(preview.bytes, 0, preview.bytes.size, decodeOpts)
        } catch (_: Exception) {
            null
        }
    }

    private fun extractPngSlice(bytes: ByteArray, start: Int): ByteArray? {
        // Locate IEND chunk (00 00 00 00 'I' 'E' 'N' 'D' + 4-byte CRC)
        val iend = byteArrayOf('I'.code.toByte(), 'E'.code.toByte(), 'N'.code.toByte(), 'D'.code.toByte())
        val limit = minOf(bytes.size - 8, start + 4 * 1024 * 1024)
        var pos = start + 8
        while (pos < limit) {
            if (matchesBytes(bytes, pos, iend)) {
                val end = minOf(bytes.size, pos + 8) // IEND + 4-byte CRC
                return bytes.copyOfRange(start, end)
            }
            pos++
        }
        // Fallback: return remaining slice up to 2MB if IEND not found strictly
        val fallbackEnd = minOf(bytes.size, start + 2 * 1024 * 1024)
        return bytes.copyOfRange(start, fallbackEnd)
    }

    private fun extractValidatedBmpSlice(bytes: ByteArray, start: Int): ByteArray? {
        if (start + 54 > bytes.size) return null
        val declaredSize = readInt32LE(bytes, start + 2)
        val pixelOffset = readInt32LE(bytes, start + 10)
        val biSize = readInt32LE(bytes, start + 14)
        val width = readInt32LE(bytes, start + 18)
        val height = readInt32LE(bytes, start + 22)
        val bitCount = readUInt16LE(bytes, start + 28)

        if (declaredSize !in 54..(8 * 1024 * 1024)) return null
        if (start.toLong() + declaredSize.toLong() > bytes.size.toLong()) return null
        if (pixelOffset !in 54 until declaredSize) return null
        if (biSize !in listOf(40, 52, 56, 108, 124)) return null
        if (width <= 0 || width > 4096 || height == 0 || kotlin.math.abs(height) > 4096) return null
        if (bitCount !in listOf(1, 4, 8, 16, 24, 32)) return null

        return bytes.copyOfRange(start, start + declaredSize)
    }

    private fun matchesSentinel(bytes: ByteArray, offset: Int): Boolean =
        matchesBytes(bytes, offset, PREVIEW_START_SENTINEL)

    private fun findSentinel(bytes: ByteArray, from: Int, toInclusive: Int): Int? {
        val safeEnd = minOf(toInclusive, bytes.size - PREVIEW_START_SENTINEL.size)
        for (i in maxOf(0, from)..safeEnd) {
            if (matchesSentinel(bytes, i)) return i
        }
        return null
    }

    private fun matchesBytes(haystack: ByteArray, offset: Int, needle: ByteArray): Boolean {
        if (offset < 0 || offset + needle.size > haystack.size) return false
        for (j in needle.indices) {
            if (haystack[offset + j] != needle[j]) return false
        }
        return true
    }

    private fun readInt32LE(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int

    private fun readUInt16LE(bytes: ByteArray, offset: Int): Int =
        ByteBuffer.wrap(bytes, offset, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF

    private fun writeInt32LE(bytes: ByteArray, offset: Int, value: Int) {
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(value)
    }

    fun createInspectionDocument(id: String, fileName: String, header: DwgHeaderInfo): CadDocument {
        // Widened card geometry & shortened version text so fallback PNG/PDF exports never clip
        val entities = listOf(
            PolylineEntity(
                layerName = "0",
                colorAci = 4,
                vertices = listOf(Vec2(-210.0, -96.0), Vec2(210.0, -96.0), Vec2(210.0, 96.0), Vec2(-210.0, 96.0)),
                isClosed = true
            ),
            TextEntity(
                layerName = "ANNOTATIONS",
                colorAci = 4,
                position = Vec2(-186.0, 56.0),
                text = "DWG BINARY INSPECTOR",
                height = 15.0
            ),
            TextEntity(
                layerName = "0",
                colorAci = 7,
                position = Vec2(-186.0, 20.0),
                text = "Format: ${header.signature} | ${header.autoCadVersion}",
                height = 10.0
            ),
            TextEntity(
                layerName = "0",
                colorAci = 7,
                position = Vec2(-186.0, -8.0),
                text = "Size: ${header.fileSizeBytes / 1024} KB | Preview: ${previewStatusLabel(header)}",
                height = 10.0
            ),
            TextEntity(
                layerName = "ANNOTATIONS",
                colorAci = 30,
                position = Vec2(-186.0, -44.0),
                text = "Native DWG editing requires ODA SDK (JNI).",
                height = 8.5
            ),
            TextEntity(
                layerName = "ANNOTATIONS",
                colorAci = 30,
                position = Vec2(-186.0, -66.0),
                text = "Convert to DXF for full native editing.",
                height = 8.5
            )
        )
        return CadDocument(
            id = id,
            name = fileName.removeSuffix(".dwg").removeSuffix(".DWG"),
            entities = entities,
            dwgHeaderInfo = header,
            fileFormat = "DWG",
            isReadOnlyDwgStub = true
        )
    }

    fun previewStatusLabel(header: DwgHeaderInfo): String = when {
        header.previewFormat != null -> "Present (${header.previewFormat})"
        header.hasEmbeddedPreview -> "Present"
        else -> "None"
    }
}
