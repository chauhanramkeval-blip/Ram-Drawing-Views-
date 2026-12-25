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

    suspend fun loadDocument(id: String): CadDocument? = withContext(Dispatchers.IO) {
        val record = dao.getById(id) ?: return@withContext null
        val file = File(record.filePath)
        if (!file.exists()) return@withContext null
        if (record.format.equals("DWG", true) && file.extension.equals("dwg", true)) {
            val (header, _) = DwgEngine.inspectStream(file.inputStream())
            return@withContext DwgEngine.createInspectionDocument(id, record.name, header)
        }
        file.inputStream().use { DxfParser.parse(it, id, record.name) }.copy(
            lastModified = record.modifiedAt,
            fileFormat = record.format
        )
    }

    suspend fun loadDwgPreview(id: String): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        val record = dao.getById(id) ?: return@withContext null
        val file = File(record.filePath)
        if (!file.exists() || !file.extension.equals("dwg", true)) return@withContext null
        val (header, bytes) = DwgEngine.inspectStream(file.inputStream())
        DwgEngine.extractEmbeddedPreview(bytes, header)
    }

    suspend fun importFromUri(uri: Uri): Result<CadDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(uri) ?: "Imported_${System.currentTimeMillis() % 10000}.dxf"
            val isDwg = displayName.endsWith(".dwg", ignoreCase = true)
            val id = "imp_${UUID.randomUUID().toString().take(8)}"

            if (isDwg) {
                val input = context.contentResolver.openInputStream(uri)
                    ?: error("Cannot open selected DWG file")
                val (header, bytes) = DwgEngine.inspectStream(input)
                val dest = File(drawingsDir, "$id.dwg")
                dest.writeBytes(bytes)
                val doc = DwgEngine.createInspectionDocument(id, displayName, header)
                val thumbFile = File(thumbsDir, "$id.png")
                val embedded = DwgEngine.extractEmbeddedPreview(bytes, header)
                if (embedded != null) {
                    FileOutputStream(thumbFile).use { embedded.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
                    embedded.recycle()
                } else {
                    CadExportEngine.exportPng(doc, thumbFile, 480, 300, darkBackground = true)
                }
                dao.upsert(
                    DrawingRecord(
                        id = id,
                        name = doc.name,
                        filePath = dest.absolutePath,
                        safUri = uri.toString(),
                        format = "DWG",
                        fileSizeBytes = bytes.size.toLong(),
                        entityCount = doc.entities.size,
                        layerCount = doc.layers.size,
                        modifiedAt = System.currentTimeMillis(),
                        thumbnailPath = thumbFile.takeIf { it.exists() }?.absolutePath,
                        dwgVersion = header.signature
                    )
                )
                doc
            } else {
                val input = context.contentResolver.openInputStream(uri)
                    ?: error("Cannot open selected DXF file")
                val doc = DxfParser.parse(input, id, displayName)
                saveDocument(doc, safUri = uri)
                doc
            }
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
