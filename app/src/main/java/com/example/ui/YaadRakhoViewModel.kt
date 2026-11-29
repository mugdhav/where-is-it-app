package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SavedItemEntity
import com.example.data.local.SavedItemRepository
import com.example.data.local.YaadRakhoDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class YaadRakhoViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: SavedItemRepository

    init {
        val dao = YaadRakhoDatabase.getInstance(application).savedItemDao()
        repository = SavedItemRepository(dao)
    }

    val activeItems: StateFlow<List<SavedItemEntity>> = repository.activeItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val archivedItems: StateFlow<List<SavedItemEntity>> = repository.archivedItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    fun observeItem(id: Long): Flow<SavedItemEntity?> = repository.observeItem(id)

    fun saveItem(
        title: String,
        locationDescription: String,
        transcript: String,
        photoPath: String,
        audioPath: String?,
        onSaved: (Long) -> Unit
    ) {
        viewModelScope.launch {
            val cleanTitle = title.trim().ifEmpty { "Saved Item" }
            val cleanLocation = locationDescription.trim().ifEmpty { "Location not specified" }
            val entity = SavedItemEntity(
                title = cleanTitle,
                locationDescription = cleanLocation,
                transcript = transcript.trim(),
                photoPath = photoPath,
                audioPath = audioPath
            )
            val newId = repository.insertItem(entity)
            onSaved(newId)
        }
    }

    fun archiveItem(id: Long, archived: Boolean) {
        viewModelScope.launch {
            repository.setArchived(id, archived)
        }
    }

    fun deleteItemPermanently(id: Long) {
        viewModelScope.launch {
            repository.deleteItemPermanently(id)
        }
    }

    fun findBestMatch(query: String): SavedItemEntity? {
        val matches = repository.findBestMatches(query, activeItems.value)
        return matches.firstOrNull()
    }
}
