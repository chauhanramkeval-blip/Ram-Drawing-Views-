package com.dwgpro.engine

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Safe binary DWG writer enforcing temp-file creation, genuine DWG header validation,
 * and atomic replacement.
 *
 * Strictly refuses to fabricate binary DWG output or rename a DXF file to `.dwg`.
 */
class DwgFileWriter(
    private val backend: DwgEngineBackend = DwgEngineManager.backend
) {
    suspend fun saveDwg(
        document: DwgDocument,
        destinationFile: File,
        targetVersion: String = document.headerMetadata?.versionInfo?.signature ?: "AC1032"
    ): DwgResult<File> = saveAsDwg(document, destinationFile, targetVersion)

    suspend fun saveAsDwg(
        document: DwgDocument,
        destinationFile: File,
        targetVersion: String = "AC1032"
    ): DwgResult<File> = withContext(Dispatchers.IO) {
        if (!backend.capabilities.supportsNativeWrite) {
            return@withContext DwgResult.Failure(
                DwgEngineError.MissingSdk(
                    "Cannot save genuine '$targetVersion' binary DWG: ${backend.kind.displayName} does not have active native write capability."
                )
            )
        }

        val parentDir = destinationFile.parentFile ?: destinationFile.absoluteFile.parentFile
        if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
            return@withContext DwgResult.Failure(
                DwgEngineError.FailedSave("Unable to create destination directory: ${parentDir.name}")
            )
        }

        val tempFile = File.createTempFile("dwg_save_", ".dwg.tmp", parentDir)
        try {
            val writeRes = backend.saveFile(document, tempFile, targetVersion)
            if (writeRes is DwgResult.Failure) {
                tempFile.delete()
                return@withContext writeRes
            }

            // Verify temp file is a genuine binary DWG before replacing the user's file.
            val validation = validateDwg(tempFile)
            if (validation is DwgResult.Failure) {
                tempFile.delete()
                return@withContext validation
            }

            // Atomic replacement preserving original file on failure.
            if (!atomicReplace(tempFile, destinationFile)) {
                tempFile.delete()
                return@withContext DwgResult.Failure(
                    DwgEngineError.FailedSave("Atomic replacement failed for '${destinationFile.name}'. Original file preserved.")
                )
            }
            document.markSaved()
            DwgResult.Success(destinationFile)
        } catch (t: Throwable) {
            tempFile.delete()
            DwgResult.Failure(DwgErrorHandler.fromThrowable(t, "saveAsDwg"))
        }
    }

    suspend fun exportDwg(
        document: DwgDocument,
        resolver: ContentResolver,
        destinationUri: Uri,
        cacheDir: File,
        targetVersion: String = "AC1032"
    ): DwgResult<Uri> = withContext(Dispatchers.IO) {
        val tempFile = File.createTempFile("dwg_export_", ".dwg", cacheDir)
        try {
            val saveRes = saveAsDwg(document, tempFile, targetVersion)
            if (saveRes is DwgResult.Failure) {
                return@withContext saveRes
            }
            val out = resolver.openOutputStream(destinationUri, "wt")
                ?: return@withContext DwgResult.Failure(
                    DwgEngineError.FailedSave("ContentResolver could not open output URI for writing.")
                )
            out.use { dst ->
                FileInputStream(tempFile).use { src -> src.copyTo(dst, bufferSize = 64 * 1024) }
                dst.flush()
            }
            DwgResult.Success(destinationUri)
        } catch (t: Throwable) {
            DwgResult.Failure(DwgErrorHandler.fromThrowable(t, "exportDwg"))
        } finally {
            tempFile.delete()
        }
    }

    /**
     * Strictly validates that [file] contains a real `ACxxxx` binary DWG signature and is NOT
     * empty or an ASCII DXF file renamed with a `.dwg` extension.
     */
    fun validateDwg(file: File): DwgResult<DwgVersionInfo> {
        if (!file.exists() || file.length() < 32L) {
            return DwgResult.Failure(
                DwgEngineError.InvalidOutput(
                    expectedFormat = "DWG",
                    message = "DWG file '${file.name}' is missing or too small (${file.length()} bytes)."
                )
            )
        }
        val sample = ByteArray(minOf(4096L, file.length()).toInt())
        return try {
            FileInputStream(file).use { it.read(sample) }
            if (DwgVersionDetector.isAsciiDxfPayload(sample)) {
                return DwgResult.Failure(
                    DwgEngineError.InvalidOutput(
                        expectedFormat = "binary DWG",
                        message = "Rejected '${file.name}': file payload is ASCII DXF disguised as DWG."
                    )
                )
            }
            if (!DwgVersionDetector.isValidDwgSignature(sample)) {
                return DwgResult.Failure(
                    DwgEngineError.InvalidOutput(
                        expectedFormat = "binary DWG (AC1004–AC1032)",
                        message = "Rejected '${file.name}': missing valid AutoCAD DWG binary header signature."
                    )
                )
            }
            val meta = DwgVersionDetector.detectFromBytes(sample, file.length(), backend.kind)
            meta.map { it.versionInfo }
        } catch (t: Throwable) {
            DwgResult.Failure(DwgErrorHandler.fromThrowable(t, "validateDwg"))
        }
    }

    fun closeDwg(document: DwgDocument) {
        backend.closeDocument(document)
    }

    private fun atomicReplace(tempFile: File, destinationFile: File): Boolean {
        if (tempFile.renameTo(destinationFile)) return true
        return try {
            val backup = File(destinationFile.parentFile, "${destinationFile.name}.bak")
            val hadOriginal = destinationFile.exists()
            if (hadOriginal) {
                backup.delete()
                if (!destinationFile.renameTo(backup)) return false
            }
            if (tempFile.renameTo(destinationFile)) {
                backup.delete()
                true
            } else {
                // Rollback original file safely.
                if (hadOriginal && backup.exists()) backup.renameTo(destinationFile)
                false
            }
        } catch (_: Throwable) {
            false
        }
    }
}
