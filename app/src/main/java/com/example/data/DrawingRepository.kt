package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.cad.io.*
import com.example.cad.model.CadDocument
import com.example.cad.model.CadUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class DrawingRepository(
    private val context: Context,
    private val dao: CadDao
) {
    private val drawingsDir: File = File(context.filesDir, "drawings").apply { mkdirs() }
    private val thumbsDir: File = File(context.filesDir, "thumbnails").apply { mkdirs() }
    private val autosaveDir: File = File(context.filesDir, "autosave").apply { mkdirs() }

    val allDrawings: Flow<List<DrawingRecord>> = dao.observeAllDrawings()
    val recentDrawings: Flow<List<DrawingRecord>> = dao.observeRecentDrawings()

    suspend fun ensureSampleDrawingsSeeded() = withContext(Dispatchers.IO) {
        if (drawingsDir.listFiles()?.isNotEmpty() == true) return@withContext
        saveDocument(CadSampleDrawings.apartmentFloorplan())
        saveDocument(CadSampleDrawings.mechanicalFlange())
    }

    suspend fun createNewDrawing(name: String, unit: CadUnit): CadDocument = withContext(Dispatchers.IO) {
        val doc = CadDocument(
            id = "dwg_${UUID.randomUUID().toString().take(8)}",
            name = name.ifBlank { "Drawing_${System.currentTimeMillis() % 10000}" },
            unit = unit,
            fileFormat = "DXF"
        )
        saveDocument(doc)
        doc
    }

    suspend fun saveDocument(doc: CadDocument, safUri: Uri? = null): DrawingRecord = withContext(Dispatchers.IO) {
        val file = File(drawingsDir, "${doc.id}.dxf")
        FileOutputStream(file).use { DxfWriter.write(doc, it) }

        val thumb = File(thumbsDir, "${doc.id}.png")
        try {
            CadExportEngine.exportPng(doc, thumb, widthPx = 480, heightPx = 300, darkBackground = true)
        } catch (_: Exception) {
        }

        if (safUri != null) {
            try {
                context.contentResolver.openOutputStream(safUri, "wt")?.use { out ->
                    DxfWriter.write(doc, out)
                }
            } catch (_: Exception) {
            }
        }

        val existing = dao.getById(doc.id)
        val record = DrawingRecord(
            id = doc.id,
            name = doc.name,
            filePath = file.absolutePath,
            safUri = safUri?.toString() ?: existing?.safUri,
            format = doc.fileFormat,
            fileSizeBytes = file.length(),
            entityCount = doc.entities.size,
            layerCount = doc.layers.size,
            modifiedAt = System.currentTimeMillis(),
            thumbnailPath = thumb.takeIf { it.exists() }?.absolutePath,
            dwgVersion = doc.dwgHeaderInfo?.signature ?: existing?.dwgVersion,
            isPinned = existing?.isPinned ?: false,
            isRecovered = false
        )
        dao.upsert(record)
        // Clear autosave recovery file after clean save
        File(autosaveDir, "${doc.id}.dxf").delete()
        record
    }

    suspend fun writeAutosave(doc: CadDocument) = withContext(Dispatchers.IO) {
        try {
            val file = File(autosaveDir, "${doc.id}.dxf")
            FileOutputStream(file).use { DxfWriter.write(doc, it) }
        } catch (_: Exception) {
        }
    }

    suspend fun loadDocument(
        id: String,
        onProgress: (DwgLoadProgress) -> Unit = {}
    ): CadDocument? = withContext(Dispatchers.IO) {
        val record = dao.getById(id) ?: return@withContext null
        val file = File(record.filePath)
        if (!file.exists()) return@withContext null
        if (record.format.equals("DWG", true) && file.extension.equals("dwg", true)) {
            val convertedDxf = File(drawingsDir, "${id}_converted.dxf")
            if (convertedDxf.exists() && convertedDxf.length() > 16L) {
                onProgress(DwgLoadProgress("Opening converted DXF", 0.50f, record.name))
                val parsed = convertedDxf.inputStream().buffered(65536).use {
                    DxfParser.parse(it, id, record.name)
                }
                val hdr = DwgBinaryParser.inspectFileStreaming(file).copy(needsDwgConversion = false)
                onProgress(DwgLoadProgress("Ready", 1.0f, "${parsed.entities.size} entities"))
                return@withContext parsed.copy(
                    lastModified = record.modifiedAt,
                    fileFormat = "DXF",
                    dwgHeaderInfo = hdr,
                    isReadOnlyDwgStub = false,
                    sourceDwgPath = file.absolutePath
                )
            }
            return@withContext DwgBinaryParser.openDwgWorkspace(
                file = file,
                docId = id,
                displayName = record.name,
                outputDxfFile = convertedDxf,
                onProgress = onProgress
            )
        }
        onProgress(DwgLoadProgress("Loading vector drawing", 0.45f, record.name))
        val parsed = file.inputStream().buffered(65536).use {
            DxfParser.parse(it, id, record.name)
        }.copy(
            lastModified = record.modifiedAt,
            fileFormat = record.format
        )
        onProgress(DwgLoadProgress("Ready", 1.0f, "${parsed.entities.size} entities"))
        parsed
    }

    suspend fun loadDwgPreview(id: String): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        val record = dao.getById(id) ?: return@withContext null
        val file = File(record.filePath)
        if (!file.exists() || !file.extension.equals("dwg", true)) return@withContext null
        val header = DwgBinaryParser.inspectFileStreaming(file)
        DwgBinaryParser.extractEmbeddedPreviewFromFile(file, header)
    }

    suspend fun importFromUri(
        uri: Uri,
        onProgress: (DwgLoadProgress) -> Unit = {}
    ): Result<CadDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri) ?: "Imported_${System.currentTimeMillis() % 10000}.dxf"
            val isDwg = displayName.endsWith(".dwg", ignoreCase = true)
            val id = "imp_${UUID.randomUUID().toString().take(8)}"

            if (isDwg) {
                val expectedSize = queryDisplaySize(uri)
                val dest = File(drawingsDir, "$id.dwg")
                val input = context.contentResolver.openInputStream(uri)
                    ?: error("Cannot open selected DWG file")
                input.use { src ->
                    FileOutputStream(dest).buffered(65536).use { out ->
                        val buf = ByteArray(65536)
                        var copied = 0L
                        var read = src.read(buf)
                        while (read >= 0) {
                            if (read > 0) {
                                out.write(buf, 0, read)
                                copied += read
                                if (expectedSize > 0L) {
                                    val frac = (copied.toFloat() / expectedSize).coerceIn(0f, 1f) * 0.25f
                                    onProgress(
                                        DwgLoadProgress(
                                            stage = "Copying DWG to workspace",
                                            fraction = frac,
                                            detail = "${copied / 1024} / ${expectedSize / 1024} KB"
                                        )
                                    )
                                }
                            }
                            read = src.read(buf)
                        }
                        out.flush()
                    }
                }

                val convertedDxf = File(drawingsDir, "${id}_converted.dxf")
                val doc = DwgBinaryParser.openDwgWorkspace(
                    file = dest,
                    docId = id,
                    displayName = displayName,
                    outputDxfFile = convertedDxf,
                    onProgress = onProgress
                )
                val header = doc.dwgHeaderInfo ?: DwgBinaryParser.inspectFileStreaming(dest)

                val thumbFile = File(thumbsDir, "$id.png")
                if (doc.entities.isNotEmpty()) {
                    try {
                        CadExportEngine.exportPng(doc, thumbFile, 480, 300, darkBackground = true)
                    } catch (_: Exception) {}
                } else {
                    val embedded = DwgBinaryParser.extractEmbeddedPreviewFromFile(dest, header)
                    if (embedded != null) {
                        FileOutputStream(thumbFile).use {
                            embedded.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it)
                        }
                        embedded.recycle()
                    } else {
                        try {
                            CadExportEngine.exportPng(doc, thumbFile, 480, 300, darkBackground = true)
                        } catch (_: Exception) {}
                    }
                }

                dao.upsert(
                    DrawingRecord(
                        id = id,
                        name = doc.name,
                        filePath = dest.absolutePath,
                        safUri = uri.toString(),
                        format = if (doc.entities.isNotEmpty()) "DXF" else "DWG",
                        fileSizeBytes = dest.length(),
                        entityCount = doc.entities.size,
                        layerCount = doc.layers.size,
                        modifiedAt = System.currentTimeMillis(),
                        thumbnailPath = thumbFile.takeIf { it.exists() }?.absolutePath,
                        dwgVersion = header.signature
                    )
                )
                doc
            } else {
                onProgress(DwgLoadProgress("Parsing DXF drawing", 0.45f, displayName))
                val input = context.contentResolver.openInputStream(uri)
                    ?: error("Cannot open selected DXF file")
                val doc = input.buffered(65536).use { DxfParser.parse(it, id, displayName) }
                saveDocument(doc, safUri = uri)
                onProgress(DwgLoadProgress("Ready", 1.0f, "${doc.entities.size} entities"))
                doc
            }
        }
    }

    /**
     * Converts a local `.dwg` file to `.dxf` using LibreDWG native JNI (if bundled) or
     * the configured Auto-DXF REST converter endpoint, parses the resulting vectors,
     * saves them to disk/Room, and returns the editable [CadDocument].
     */
    suspend fun convertDwgToDxfAndSave(
        doc: CadDocument,
        converterUrl: String,
        onProgress: (DwgLoadProgress) -> Unit = {}
    ): Result<CadDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val sourcePath = doc.sourceDwgPath ?: dao.getById(doc.id)?.filePath
                ?: error("Original DWG file path not found.")
            val sourceFile = File(sourcePath)
            if (!sourceFile.exists() || !sourceFile.extension.equals("dwg", true)) {
                error("Source DWG file is no longer available on device.")
            }

            val outDxf = File(drawingsDir, "${doc.id}_converted.dxf")

            if (LibreDwgNativeBridge.isNativeAvailable) {
                onProgress(DwgLoadProgress("Decoding with LibreDWG", 0.35f, sourceFile.name))
                LibreDwgNativeBridge.convertDwgToDxfFile(sourceFile, outDxf).getOrThrow()
            } else {
                DwgConversionService.convertDwgToDxfStreaming(
                    dwgFile = sourceFile,
                    outputDxfFile = outDxf,
                    endpointUrl = converterUrl,
                    onProgress = onProgress
                ).getOrThrow()
            }

            onProgress(DwgLoadProgress("Parsing converted DXF vectors", 0.92f, "Building layers & entities"))
            val parsed = outDxf.inputStream().buffered(65536).use {
                DxfParser.parse(it, doc.id, doc.name)
            }.copy(
                fileFormat = "DXF",
                dwgHeaderInfo = doc.dwgHeaderInfo?.copy(needsDwgConversion = false),
                isReadOnlyDwgStub = false,
                sourceDwgPath = sourceFile.absolutePath
            )
            saveDocument(parsed)
            onProgress(DwgLoadProgress("Conversion complete", 1.0f, "${parsed.entities.size} entities loaded"))
            parsed
        }
    }

    private fun queryDisplaySize(uri: Uri): Long {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
            } ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }

    suspend fun exportDxfToUri(doc: CadDocument, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("Cannot write to target URI")
            DxfWriter.write(doc, out)
        }
    }

    suspend fun renameDrawing(id: String, newName: String) = withContext(Dispatchers.IO) {
        dao.rename(id, newName.trim().ifBlank { "Untitled" })
    }

    suspend fun deleteDrawing(id: String) = withContext(Dispatchers.IO) {
        val rec = dao.getById(id)
        if (rec != null) {
            File(rec.filePath).delete()
            rec.thumbnailPath?.let { File(it).delete() }
            File(autosaveDir, "$id.dxf").delete()
        }
        dao.deleteById(id)
    }

    suspend fun duplicateDrawing(id: String): CadDocument? = withContext(Dispatchers.IO) {
        val doc = loadDocument(id) ?: return@withContext null
        val copy = doc.copy(
            id = "dwg_${UUID.randomUUID().toString().take(8)}",
            name = "${doc.name}_Copy",
            lastModified = System.currentTimeMillis()
        )
        saveDocument(copy)
        copy
    }

    suspend fun togglePin(id: String, current: Boolean) = withContext(Dispatchers.IO) {
        dao.setPinned(id, !current)
    }

    suspend fun getRecord(id: String): DrawingRecord? = withContext(Dispatchers.IO) {
        dao.getById(id)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }
}
