package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_items")
data class SavedItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val locationDescription: String,
    val transcript: String,
    val photoPath: String,
    val audioPath: String?,
    val isArchived: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)
