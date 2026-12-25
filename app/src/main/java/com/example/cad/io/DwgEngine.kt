package com.example.cad.io

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.cad.model.*
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Clean abstraction for plugging in a licensed native DWG SDK (e.g., ODA Drawings SDK or LibreDWG NDK).
 * Native binary DWG read/write is NOT faked: without a licensed SDK linked via JNI, DwgEngine
 * performs authentic DWG binary header parsing, version detection, and preview image extraction.
 */
interface DwgSdkAdapter {
    val sdkName: String
    val isAvailable: Boolean
    fun readDwgToDocument(bytes: ByteArray, documentId: String, fileName: String): Result<CadDocument>
    fun writeDocumentToDwg(doc: CadDocument, targetVersion: String = "AC1032"): Result<ByteArray>
}

class UnlinkedOdaSdkAdapter : DwgSdkAdapter {
    override val sdkName: String = "ODA Drawings SDK (Not Linked)"
    override val isAvailable: Boolean = false

    override fun readDwgToDocument(bytes: ByteArray, documentId: String, fileName: String): Result<CadDocument> =
        Result.failure(IllegalStateException("Native DWG database reading requires linking ODA Drawings SDK (.so + JNI license key). Export as DXF R2010/R2018 for full native editing."))

    override fun writeDocumentToDwg(doc: CadDocument, targetVersion: String): Result<ByteArray> =
        Result.failure(IllegalStateException("Native DWG binary writing requires linking a licensed ODA Drawings SDK. Use Save As DXF for lossless vector export."))
}

object DwgEngine {

    val adapter: DwgSdkAdapter = UnlinkedOdaSdkAdapter()

    private val versionMap = mapOf(
        "AC1009" to "AutoCAD R12",
        "AC1012" to "AutoCAD R13",
        "AC1014" to "AutoCAD R14",
        "AC1015" to "AutoCAD 2000 / 2000i / 2002",
        "AC1018" to "AutoCAD 2004 / 2005 / 2006",
        "AC1021" to "AutoCAD 2007 / 2008 / 2009",
        "AC1024" to "AutoCAD 2010 / 2011 / 2012",
        "AC1027" to "AutoCAD 2013 / 2014 / 2015 / 2016 / 2017",
        "AC1032" to "AutoCAD 2018 / 2019 / 2020 / 2021 / 2024+"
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
        val hasPreview = previewOffset in 32 until bytes.size

        val notes = if (isKnownDwg) {
            "Authentic DWG header detected ($sig • $versionName). Full binary entity editing requires linking ODA Drawings SDK (C++/JNI). You can inspect metadata here or open DXF exports for full editing."
        } else {
            "File does not begin with a standard AutoCAD AC10xx binary signature."
        }

        return DwgHeaderInfo(
            signature = sig,
            autoCadVersion = versionName,
            isSupportedBinary = isKnownDwg,
            fileSizeBytes = bytes.size.toLong(),
            hasEmbeddedPreview = hasPreview,
            previewOffsetBytes = if (hasPreview) previewOffset else -1,
            maintenanceVersion = maintVer,
            codePage = codePage,
            notes = notes
        )
    }

    fun inspectStream(inputStream: InputStream): Pair<DwgHeaderInfo, ByteArray> {
        val bytes = inputStream.use { it.readBytes() }
        return inspectBytes(bytes) to bytes
    }

    /**
     * Scans the DWG image sentinel table for an embedded PNG or BMP preview thumbnail if present.
     */
    fun extractEmbeddedPreview(bytes: ByteArray, header: DwgHeaderInfo): Bitmap? {
        if (!header.hasEmbeddedPreview || header.previewOffsetBytes < 0) return null
        return try {
            val start = header.previewOffsetBytes
            // Search for PNG magic (89 50 4E 47) within 4KB of sentinel
            val searchLimit = minOf(bytes.size - 8, start + 4096)
            for (i in start until searchLimit) {
                if ((bytes[i].toInt() and 0xFF) == 0x89 &&
                    bytes[i + 1] == 'P'.code.toByte() &&
                    bytes[i + 2] == 'N'.code.toByte() &&
                    bytes[i + 3] == 'G'.code.toByte()
                ) {
                    return BitmapFactory.decodeByteArray(bytes, i, bytes.size - i)
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun createInspectionDocument(id: String, fileName: String, header: DwgHeaderInfo): CadDocument {
        val entities = listOf(
            PolylineEntity(
                layerName = "0",
                colorAci = 4,
                vertices = listOf(Vec2(-180.0, -90.0), Vec2(180.0, -90.0), Vec2(180.0, 90.0), Vec2(-180.0, 90.0)),
                isClosed = true
            ),
            TextEntity(
                layerName = "ANNOTATIONS",
                colorAci = 4,
                position = Vec2(-160.0, 50.0),
                text = "DWG BINARY INSPECTOR",
                height = 16.0
            ),
            TextEntity(
                layerName = "0",
                colorAci = 7,
                position = Vec2(-160.0, 15.0),
                text = "Format: ${header.signature}  |  ${header.autoCadVersion}",
                height = 10.0
            ),
            TextEntity(
                layerName = "0",
                colorAci = 7,
                position = Vec2(-160.0, -10.0),
                text = "Size: ${header.fileSizeBytes / 1024} KB  |  Preview: ${if (header.hasEmbeddedPreview) "Present" else "None"}",
                height = 10.0
            ),
            TextEntity(
                layerName = "ANNOTATIONS",
                colorAci = 30,
                position = Vec2(-160.0, -45.0),
                text = "Link ODA Drawings SDK for native DWG entity R/W,",
                height = 8.5
            ),
            TextEntity(
                layerName = "ANNOTATIONS",
                colorAci = 30,
                position = Vec2(-160.0, -65.0),
                text = "or save/convert to DXF for full native editing.",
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
}
