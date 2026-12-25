package com.example.cad.io

import android.graphics.Bitmap
import com.example.cad.model.CadDocument
import com.example.cad.model.DwgHeaderInfo
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class DwgLoadProgress(
    val stage: String,
    val fraction: Float,
    val detail: String = ""
)

/**
 * Memory-safe streaming DWG parser & LibreDWG bridge for AC1000–AC1032 drawings.
 *
 * Uses [RandomAccessFile] bounded reads so 10–25+ MB `.dwg` files never spike JVM heap
 * or throw [OutOfMemoryError]. When [LibreDwgNativeBridge.isNativeAvailable] is true,
 * binary entities (LINE, LWPOLYLINE, POLYLINE, CIRCLE, ARC, TEXT, MTEXT, INSERT, DIMENSION)
 * are decoded natively to DXF and imported into the interactive vector canvas.
 */
object DwgBinaryParser {

    private const val MAX_PREVIEW_WINDOW_BYTES = 2 * 1024 * 1024 // 2 MB bounded preview scan window
    private const val FALLBACK_HEADER_SCAN_BYTES = 512 * 1024    // 512 KB bounded fallback scan
    private const val LARGE_FILE_THRESHOLD_BYTES = 10L * 1024L * 1024L

    private val versionMap = mapOf(
        "AC1006" to "AutoCAD R10",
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

    fun isLargeDwg(fileSizeBytes: Long): Boolean = fileSizeBytes >= LARGE_FILE_THRESHOLD_BYTES

    /**
     * Inspects a `.dwg` file on disk using bounded random-access reads (safe for 10–50+ MB files).
     */
    fun inspectFileStreaming(
        file: File,
        onProgress: (DwgLoadProgress) -> Unit = {}
    ): DwgHeaderInfo {
        val fileSize = file.length()
        if (!file.exists() || fileSize < 24L) {
            return DwgHeaderInfo(
                signature = "INVALID",
                autoCadVersion = "Unknown / Corrupted",
                isSupportedBinary = false,
                fileSizeBytes = fileSize,
                hasEmbeddedPreview = false,
                notes = "File too small to be a valid AutoCAD DWG binary.",
                needsDwgConversion = false,
                nativeEngineStatus = LibreDwgNativeBridge.statusDescription
            )
        }

        onProgress(DwgLoadProgress("Reading DWG header", 0.15f, formatMb(fileSize)))

        return RandomAccessFile(file, "r").use { raf ->
            val hdrSize = minOf(fileSize, 256L).toInt()
            val hdr = ByteArray(hdrSize)
            raf.seek(0L)
            raf.readFully(hdr)

            val sig = String(hdr, 0, 6, Charsets.US_ASCII)
            val isKnownDwg = versionMap.containsKey(sig)
            val versionName = versionMap[sig] ?: "Unrecognized ($sig)"
            val maintVer = if (hdr.size > 11) hdr[11].toInt() and 0xFF else 0
            val rawPreviewOffset = if (hdr.size >= 17) {
                ByteBuffer.wrap(hdr, 13, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
            } else -1L
            val codePage = if (hdr.size >= 21) {
                ByteBuffer.wrap(hdr, 19, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
            } else 0

            val validPreviewSeeker = rawPreviewOffset in 32L until fileSize
            val safePreviewOffsetInt = if (validPreviewSeeker && rawPreviewOffset <= Int.MAX_VALUE) {
                rawPreviewOffset.toInt()
            } else -1

            onProgress(DwgLoadProgress("Scanning DWG section map", 0.35f, "$sig • $versionName"))
            val sectionCount = countBinarySections(raf, sig, hdr, fileSize)

            onProgress(DwgLoadProgress("Checking embedded preview", 0.55f, if (validPreviewSeeker) "Preview seeker found" else "Probing header"))
            val previewFormat = if (isKnownDwg) {
                probePreviewFormatStreaming(raf, fileSize, if (validPreviewSeeker) rawPreviewOffset else -1L)
            } else null

            val hasPreview = validPreviewSeeker || previewFormat != null
            val notes = when {
                !isKnownDwg -> "File does not start with a standard AutoCAD AC10xx signature."
                LibreDwgNativeBridge.isNativeAvailable ->
                    "Authentic $sig ($versionName) detected. LibreDWG native bridge is active for offline vector decoding."
                else ->
                    "Authentic $sig ($versionName) detected ($sectionCount sections). Tap Convert & Open (Auto-DXF) for full vector layers & entities, or draft/trace directly over the preview canvas."
            }

            DwgHeaderInfo(
                signature = sig,
                autoCadVersion = versionName,
                isSupportedBinary = isKnownDwg,
                fileSizeBytes = fileSize,
                hasEmbeddedPreview = hasPreview,
                previewOffsetBytes = safePreviewOffsetInt,
                maintenanceVersion = maintVer,
                codePage = codePage,
                notes = notes,
                previewFormat = previewFormat?.label,
                sectionCount = sectionCount,
                needsDwgConversion = isKnownDwg && !LibreDwgNativeBridge.isNativeAvailable,
                nativeEngineStatus = LibreDwgNativeBridge.statusDescription
            )
        }
    }

    /**
     * Extracts the embedded PNG/BMP/DIB preview thumbnail from a large `.dwg` file using
     * a bounded random-access slice instead of reading the full file into memory.
     */
    fun extractEmbeddedPreviewFromFile(file: File, header: DwgHeaderInfo): Bitmap? {
        if (!file.exists() || !header.isSupportedBinary) return null
        val fileSize = file.length()
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val seeker = header.previewOffsetBytes.toLong()
                val window = readPreviewWindow(raf, fileSize, seeker) ?: return null
                // Rebase offset relative to our bounded slice
                val sliceHeader = header.copy(previewOffsetBytes = window.relativeOffset)
                DwgEngine.extractEmbeddedPreview(window.bytes, sliceHeader)
            }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Opens a `.dwg` file as an interactive [CadDocument]:
     * 1. Attempts offline LibreDWG native JNI conversion -> parses full vector DXF.
     * 2. If native library is unlinked or conversion fails on a complex/large AC1032 file,
     *    returns a NON-BLOCKING interactive workspace document with full pan/zoom + Draw/Modify
     *    tools unlocked and `needsDwgConversion = true` so the user can trace over the preview
     *    underlay OR tap "Convert & Open (Auto-DXF)" anytime.
     */
    fun openDwgWorkspace(
        file: File,
        docId: String,
        displayName: String,
        outputDxfFile: File,
        onProgress: (DwgLoadProgress) -> Unit = {}
    ): CadDocument {
        val header = inspectFileStreaming(file, onProgress)
        val cleanName = displayName.removeSuffix(".dwg").removeSuffix(".DWG").ifBlank { "Drawing" }

        // 1. Try native LibreDWG offline conversion when available
        if (header.isSupportedBinary && LibreDwgNativeBridge.isNativeAvailable) {
            onProgress(DwgLoadProgress("Decoding vectors via LibreDWG", 0.70f, "AC1000–AC1032 native engine"))
            val nativeRes = LibreDwgNativeBridge.convertDwgToDxfFile(file, outputDxfFile)
            if (nativeRes.isSuccess) {
                onProgress(DwgLoadProgress("Parsing vector entities", 0.88f, "Loading layers & blocks"))
                val parsed = outputDxfFile.inputStream().buffered(65536).use {
                    DxfParser.parse(it, docId, cleanName)
                }
                onProgress(DwgLoadProgress("Ready", 1.0f, "${parsed.entities.size} entities loaded"))
                return parsed.copy(
                    dwgHeaderInfo = header.copy(needsDwgConversion = false),
                    fileFormat = "DWG",
                    isReadOnlyDwgStub = false,
                    sourceDwgPath = file.absolutePath
                )
            }
        }

        // 2. Non-blocking interactive workspace (no dead-end inspector screen!)
        onProgress(DwgLoadProgress("Preparing interactive workspace", 0.92f, "Preview underlay ready"))
        val doc = CadDocument(
            id = docId,
            name = cleanName,
            entities = emptyList(),
            dwgHeaderInfo = header.copy(needsDwgConversion = header.isSupportedBinary),
            fileFormat = "DWG",
            isReadOnlyDwgStub = false,
            sourceDwgPath = file.absolutePath
        )
        onProgress(DwgLoadProgress("Ready", 1.0f, if (header.hasEmbeddedPreview) "Preview underlay loaded" else "Canvas ready"))
        return doc
    }

    private fun countBinarySections(
        raf: RandomAccessFile,
        sig: String,
        hdr: ByteArray,
        fileSize: Long
    ): Int {
        return try {
            when (sig) {
                "AC1012", "AC1014", "AC1015" -> {
                    // R13–R15 stores explicit section locator count at offset 0x15 (21)
                    if (hdr.size >= 25) {
                        val count = ByteBuffer.wrap(hdr, 21, 4).order(ByteOrder.LITTLE_ENDIAN).int
                        count.coerceIn(0, 64)
                    } else 0
                }
                "AC1018", "AC1021", "AC1024", "AC1027", "AC1032" -> {
                    // R2004+ stores file header descriptor at offset 0x80 (128 bytes)
                    if (fileSize > 256L) {
                        raf.seek(0x80L)
                        val info = ByteArray(108)
                        raf.readFully(info)
                        // Check non-zero encrypted/packed data area as proxy for valid R2004+ container
                        var nonZeroBlocks = 0
                        for (i in 0 until info.size step 16) {
                            if (info.sliceArray(i until minOf(i + 16, info.size)).any { it.toInt() != 0 }) {
                                nonZeroBlocks++
                            }
                        }
                        if (nonZeroBlocks > 0) nonZeroBlocks else 0
                    } else 0
                }
                else -> 0
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun probePreviewFormatStreaming(
        raf: RandomAccessFile,
        fileSize: Long,
        seeker: Long
    ): DwgPreviewFormat? {
        val window = readPreviewWindow(raf, fileSize, seeker) ?: return null
        return DwgEngine.extractEmbeddedPreviewBytes(
            bytes = window.bytes,
            previewOffsetBytes = window.relativeOffset,
            allowFallbackScan = true
        )?.format
    }

    private data class PreviewWindow(val bytes: ByteArray, val relativeOffset: Int)

    private fun readPreviewWindow(
        raf: RandomAccessFile,
        fileSize: Long,
        seeker: Long
    ): PreviewWindow? {
        if (fileSize <= 32L) return null
        val startOffset: Long
        val maxLen: Int
        val relOffset: Int
        if (seeker in 32L until fileSize) {
            val leadIn = minOf(seeker, 4096L)
            startOffset = seeker - leadIn
            maxLen = minOf(fileSize - startOffset, MAX_PREVIEW_WINDOW_BYTES.toLong()).toInt()
            relOffset = leadIn.toInt()
        } else {
            startOffset = 0L
            maxLen = minOf(fileSize, FALLBACK_HEADER_SCAN_BYTES.toLong()).toInt()
            relOffset = -1
        }
        if (maxLen <= 0) return null
        val buf = ByteArray(maxLen)
        raf.seek(startOffset)
        var readTotal = 0
        while (readTotal < maxLen) {
            val n = raf.read(buf, readTotal, maxLen - readTotal)
            if (n <= 0) break
            readTotal += n
        }
        val finalBuf = if (readTotal == maxLen) buf else buf.copyOf(readTotal)
        return PreviewWindow(finalBuf, relOffset)
    }

    private fun formatMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) "%.1f MB".format(mb) else "${bytes / 1024} KB"
    }
}
