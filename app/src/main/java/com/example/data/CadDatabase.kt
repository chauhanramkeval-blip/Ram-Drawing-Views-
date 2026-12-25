package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CadDao {
    @Query("SELECT * FROM drawings ORDER BY isPinned DESC, modifiedAt DESC")
    fun observeAllDrawings(): Flow<List<DrawingRecord>>

    @Query("SELECT * FROM drawings ORDER BY modifiedAt DESC LIMIT 12")
    fun observeRecentDrawings(): Flow<List<DrawingRecord>>

    @Query("SELECT * FROM drawings WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DrawingRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DrawingRecord)

    @Query("DELETE FROM drawings WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE drawings SET name = :name, modifiedAt = :now WHERE id = :id")
    suspend fun rename(id: String, name: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE drawings SET isPinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)
}

@Database(entities = [DrawingRecord::class], version = 1, exportSchema = false)
abstract class CadDatabase : RoomDatabase() {
    abstract fun cadDao(): CadDao
}
