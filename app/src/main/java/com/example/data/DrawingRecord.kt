package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "drawings")
data class DrawingRecord(
    @PrimaryKey val id: String,
    val name: String,
    val filePath: String,
    val safUri: String? = null,
    val format: String = "DXF", // "DXF" or "DWG"
    val fileSizeBytes: Long = 0L,
    val entityCount: Int = 0,
    val layerCount: Int = 0,
    val modifiedAt: Long = System.currentTimeMillis(),
    val thumbnailPath: String? = null,
    val dwgVersion: String? = null,
    val isPinned: Boolean = false,
    val isRecovered: Boolean = false
)
