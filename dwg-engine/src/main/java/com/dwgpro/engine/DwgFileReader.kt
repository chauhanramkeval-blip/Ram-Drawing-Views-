package com.dwgpro.engine

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Safe DWG file reader built for Android Scoped Storage (`content://` URIs via ContentResolver).
 * Never assumes direct filesystem paths; streams large drawings into an app-private cache copy
 * when a native C/C++ CAD SDK requires a file descriptor or path.
 */
class DwgFileReader(
    private val context: Context,
    private val backend: DwgEngineBackend = DwgEngineManager.backend
) {
    private val openTempFiles = mutableMapOf<String, File>()

    suspend fun openDwg(uri: Uri): DwgResult<DwgDocument> = withContext(Dispatchers.IO) {
        val tempCopy = when (val copyRes = copyUriToPrivateCache(context.contentResolver, uri)) {
            is DwgResult.Success -> copyRes.value
            is DwgResult.Failure -> return@withContext copyRes
        }

        // Always validate the real binary header signature before invoking any SDK.
        val headerMeta = when (val hdr = readHeaderFromFile(tempCopy.file, backend.kind)) {
            is DwgResult.Success -> hdr.value
            is DwgResult.Failure -> {
                tempCopy.file.delete()
                return@withContext hdr
            }
        }

        if (!headerMeta.versionInfo.isKnownDwgSignature) {
            tempCopy.file.delete()
            return@withContext DwgResult.Failure(
                DwgEngineError.UnsupportedVersion(
                    detectedVersion = headerMeta.versionInfo.signature,
                    supportedRange = "AC1004–AC1032"
                )
            )
        }

        when (val openRes = backend.openFile(tempCopy.file)) {
            is DwgResult.Success -> {
                val doc = openRes.value.apply {
                    fileName = tempCopy.displayName
                    sourceUri = uri.toString()
                }
                openTempFiles[doc.documentId] = tempCopy.file
                DwgResult.Success(doc)
            }
            is DwgResult.Failure -> {
                tempCopy.file.delete()
                openRes
            }
        }
    }

    suspend fun readDwgHeader(uri: Uri): DwgResult<DwgHeaderMetadata> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val bytes = ByteArray(128)
            val readCount = resolver.openInputStream(uri)?.use { stream ->
                var total = 0
                while (total < bytes.size) {
                    val r = stream.read(bytes, total, bytes.size - total)
                    if (r <= 0) break
                    total += r
                }
                total
            } ?: return@withContext DwgResult.Failure(
                DwgEngineError.FailedOpen("ContentResolver could not open URI: $uri")
            )
            val size = queryUriSize(resolver, uri)
            val trimmed = if (readCount < bytes.size) bytes.copyOf(readCount) else bytes
            DwgVersionDetector.detectFromBytes(trimmed, size, backend.kind)
        } catch (t: Throwable) {
            DwgResult.Failure(DwgErrorHandler.fromThrowable(t, "readDwgHeader"))
        }
    }

    suspend fun detectDwgVersion(uri: Uri): DwgResult<DwgVersionInfo> =
        readDwgHeader(uri).map { it.versionInfo }

    fun readModelSpace(document: DwgDocument): List<DwgEntity> = document.modelSpaceEntities()
    fun readPaperSpace(document: DwgDocument, layoutName: String? = null): List<DwgEntity> =
        document.paperSpaceEntities(layoutName)
    fun readEntities(document: DwgDocument): List<DwgEntity> = document.allEntities()
    fun readLayers(document: DwgDocument): List<DwgLayer> = document.layers()
    fun readBlocks(document: DwgDocument): List<DwgBlock> = document.blocks()
    fun readDimensions(document: DwgDocument): List<DwgEntity.Dimension> =
        document.allEntities().filterIsInstance<DwgEntity.Dimension>()
    fun readTextStyles(document: DwgDocument): List<DwgTextStyle> = document.textStyles()
    fun readLinetypes(document: DwgDocument): List<DwgLinetype> = document.linetypes()
    fun readLayouts(document: DwgDocument): List<DwgLayout> = document.layouts()

    fun closeDwg(document: DwgDocument) {
        backend.closeDocument(document)
        openTempFiles.remove(document.documentId)?.delete()
    }

    private data class CachedCopy(val file: File, val displayName: String)

    private fun copyUriToPrivateCache(resolver: ContentResolver, uri: Uri): DwgResult<CachedCopy> {
        return try {
            val displayName = queryDisplayName(resolver, uri) ?: "drawing.dwg"
            val cacheDir = File(context.cacheDir, "dwg_engine_io").apply { mkdirs() }
            val target = File.createTempFile("dwg_open_", ".dwg", cacheDir)
            val input = resolver.openInputStream(uri)
                ?: return DwgResult.Failure(DwgEngineError.FailedOpen("ContentResolver returned null stream for $uri"))
            input.use { src ->
                FileOutputStream(target).use { dst ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = src.read(buffer)
                        if (n <= 0) break
                        dst.write(buffer, 0, n)
                    }
                    dst.flush()
                }
            }
            if (target.length() == 0L) {
                target.delete()
                return DwgResult.Failure(DwgEngineError.CorruptedDrawing("Selected DWG file is empty (0 bytes)."))
            }
            DwgResult.Success(CachedCopy(target, displayName))
        } catch (t: Throwable) {
            DwgResult.Failure(DwgErrorHandler.fromThrowable(t, "copy content:// URI"))
        }
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun queryUriSize(resolver: ContentResolver, uri: Uri): Long = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)

    companion object {
        fun readHeaderFromFile(
            file: File,
            backendKind: DwgBackendKind = DwgBackendKind.UNLINKED
        ): DwgResult<DwgHeaderMetadata> {
            if (!file.exists()) {
                return DwgResult.Failure(DwgEngineError.FailedOpen("File does not exist: ${file.name}"))
            }
            return try {
                val buf = ByteArray(minOf(128L, file.length()).toInt())
                FileInputStream(file).use { fis ->
                    var total = 0
                    while (total < buf.size) {
                        val r = fis.read(buf, total, buf.size - total)
                        if (r <= 0) break
                        total += r
                    }
                }
                DwgVersionDetector.detectFromBytes(buf, file.length(), backendKind)
            } catch (t: Throwable) {
                DwgResult.Failure(DwgErrorHandler.fromThrowable(t, "readHeaderFromFile"))
            }
        }
    }
}
