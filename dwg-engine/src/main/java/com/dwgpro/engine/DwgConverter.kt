package com.dwgpro.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Format conversion and strict output-validation pipeline (`DWG↔DXF`, `DWG→PDF`, preview extraction).
 * Always validates the real output signature before returning success.
 */
class DwgConverter(
    private val backend: DwgEngineBackend = DwgEngineManager.backend
) {
    suspend fun dwgToDxf(inputDwg: File, outputDxf: File): DwgResult<File> = withContext(Dispatchers.IO) {
        if (!inputDwg.exists() || inputDwg.length() == 0L) {
            return@withContext DwgResult.Failure(DwgEngineError.FailedOpen("Input DWG file is missing or empty."))
        }
        val res = backend.convertDwgToDxf(inputDwg, outputDxf)
        if (res is DwgResult.Failure) return@withContext res
        validateDxfOutput(outputDxf)
    }

    suspend fun dxfToDwg(
        inputDxf: File,
        outputDwg: File,
        targetVersion: String = "AC1032"
    ): DwgResult<File> = withContext(Dispatchers.IO) {
        if (!inputDxf.exists() || inputDxf.length() == 0L) {
            return@withContext DwgResult.Failure(DwgEngineError.FailedOpen("Input DXF file is missing or empty."))
        }
        val res = backend.convertDxfToDwg(inputDxf, outputDwg, targetVersion)
        if (res is DwgResult.Failure) return@withContext res
        DwgFileWriter(backend).validateDwg(outputDwg).map { outputDwg }
    }

    suspend fun dwgToPdf(document: DwgDocument, outputPdf: File): DwgResult<File> = withContext(Dispatchers.IO) {
        val res = backend.exportPdf(document, outputPdf)
        if (res is DwgResult.Failure) return@withContext res
        validatePdfOutput(outputPdf)
    }

    suspend fun exportPreview(inputDwg: File, outputImage: File): DwgResult<File> = withContext(Dispatchers.IO) {
        val bitmap = extractEmbeddedPreview(inputDwg)
            ?: return@withContext DwgResult.Failure(
                DwgEngineError.FailedRender("No decodable embedded preview thumbnail found in '${inputDwg.name}'.")
            )
        return@withContext try {
            FileOutputStream(outputImage).use { fos ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)) {
                    return@withContext DwgResult.Failure(
                        DwgEngineError.InvalidOutput("PNG", "Failed to compress preview bitmap.")
                    )
                }
            }
            DwgResult.Success(outputImage)
        } catch (t: Throwable) {
            DwgResult.Failure(DwgErrorHandler.fromThrowable(t, "exportPreview"))
        }
    }

    fun validateDxfOutput(file: File): DwgResult<File> {
        if (!file.exists() || file.length() < 32L) {
            return DwgResult.Failure(
                DwgEngineError.InvalidOutput("DXF", "Converted DXF file is missing or empty.")
            )
        }
        val sample = readSample(file, 4096)
        return if (DwgVersionDetector.isAsciiDxfPayload(sample)) {
            DwgResult.Success(file)
        } else {
            DwgResult.Failure(
                DwgEngineError.InvalidOutput("DXF", "Output does not start with valid DXF section markers.")
            )
        }
    }

    fun validatePdfOutput(file: File): DwgResult<File> {
        if (!file.exists() || file.length() < 16L) {
            return DwgResult.Failure(
                DwgEngineError.InvalidOutput("PDF", "Exported PDF file is missing or empty.")
            )
        }
        val sample = readSample(file, 16)
        return if (DwgVersionDetector.isPdfPayload(sample)) {
            DwgResult.Success(file)
        } else {
            DwgResult.Failure(
                DwgEngineError.InvalidOutput("PDF", "Exported file is missing the %PDF- header.")
            )
        }
    }

    private fun extractEmbeddedPreview(dwgFile: File): Bitmap? {
        if (!dwgFile.exists() || dwgFile.length() < 64L) return null
        return runCatching {
            val bytes = readSample(dwgFile, minOf(dwgFile.length(), 2 * 1024 * 1024L).toInt())
            val pngMagic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            val idx = indexOfBytes(bytes, pngMagic)
            if (idx >= 0) {
                BitmapFactory.decodeByteArray(bytes, idx, bytes.size - idx)
            } else null
        }.getOrNull()
    }

    private fun readSample(file: File, maxBytes: Int): ByteArray {
        val len = minOf(file.length(), maxBytes.toLong()).toInt()
        val buf = ByteArray(len)
        FileInputStream(file).use { fis ->
            var total = 0
            while (total < len) {
                val r = fis.read(buf, total, len - total)
                if (r <= 0) break
                total += r
            }
        }
        return buf
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
