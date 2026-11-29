package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedItemDao {
    @Query("SELECT * FROM saved_items WHERE isArchived = 0 ORDER BY createdAtMillis DESC")
    fun getActiveItems(): Flow<List<SavedItemEntity>>

    @Query("SELECT * FROM saved_items WHERE isArchived = 1 ORDER BY createdAtMillis DESC")
    fun getArchivedItems(): Flow<List<SavedItemEntity>>

    @Query("SELECT * FROM saved_items ORDER BY createdAtMillis DESC")
    fun getAllItems(): Flow<List<SavedItemEntity>>

    @Query("SELECT * FROM saved_items WHERE id = :id LIMIT 1")
    fun getItemById(id: Long): Flow<SavedItemEntity?>

    @Query("SELECT * FROM saved_items WHERE id = :id LIMIT 1")
    suspend fun getItemByIdOnce(id: Long): SavedItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: SavedItemEntity): Long

    @Query("UPDATE saved_items SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("DELETE FROM saved_items WHERE id = :id")
    suspend fun deleteItemById(id: Long)
}
