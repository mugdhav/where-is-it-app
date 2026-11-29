package com.example.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class SavedItemRepository(private val dao: SavedItemDao) {

    val activeItems: Flow<List<SavedItemEntity>> = dao.getActiveItems()
    val archivedItems: Flow<List<SavedItemEntity>> = dao.getArchivedItems()
    val allItems: Flow<List<SavedItemEntity>> = dao.getAllItems()

    fun observeItem(id: Long): Flow<SavedItemEntity?> = dao.getItemById(id)

    suspend fun insertItem(item: SavedItemEntity): Long = dao.insertItem(item)

    suspend fun setArchived(id: Long, archived: Boolean) = dao.setArchived(id, archived)

    suspend fun deleteItemPermanently(id: Long) {
        val existing = dao.getItemByIdOnce(id)
        dao.deleteItemById(id)
        if (existing != null) {
            withContext(Dispatchers.IO) {
                runCatching { File(existing.photoPath).delete() }
                existing.audioPath?.let { path ->
                    runCatching { File(path).delete() }
                }
            }
        }
    }

    fun findBestMatches(query: String, candidates: List<SavedItemEntity>): List<SavedItemEntity> {
        val normalizedQuery = query.trim().lowercase()
        if (normalizedQuery.isEmpty()) return emptyList()

        val stopWords = setOf(
            "where", "is", "are", "my", "the", "a", "an", "find", "show", "me", "i", "kept",
            "मेरा", "मेरी", "मेरे", "कहाँ", "कहां", "है", "हैं", "दिखाओ", "ढूंढो", "को", "में", "पर",
            "माझा", "माझी", "माझे", "कुठे", "आहे", "आहेत", "दाखवा", "शोधा"
        )

        val queryTokens = normalizedQuery
            .split(Regex("[\\s,?.!।]+"))
            .map { it.trim() }
            .filter { it.length >= 2 && it !in stopWords }

        val expandedTokens = buildSet {
            addAll(queryTokens)
            for (token in queryTokens) {
                for (group in SYNONYM_GROUPS) {
                    if (group.any { synonym -> synonym == token || token.contains(synonym) || synonym.contains(token) }) {
                        addAll(group)
                    }
                }
            }
        }

        return candidates
            .mapNotNull { item ->
                val titleLower = item.title.lowercase()
                val locationLower = item.locationDescription.lowercase()
                val transcriptLower = item.transcript.lowercase()
                val combined = "$titleLower $locationLower $transcriptLower"

                var score = 0
                if (titleLower == normalizedQuery) score += 200
                if (titleLower.contains(normalizedQuery)) score += 120
                if (combined.contains(normalizedQuery)) score += 80

                for (token in queryTokens) {
                    if (titleLower.contains(token)) score += 50
                    if (locationLower.contains(token)) score += 30
                    if (transcriptLower.contains(token)) score += 25
                }

                for (syn in expandedTokens) {
                    if (titleLower.contains(syn)) score += 35
                    else if (combined.contains(syn)) score += 15
                }

                if (score > 0) item to score else null
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    companion object {
        private val SYNONYM_GROUPS = listOf(
            listOf("key", "keys", "chabi", "चाबी", "चाबियाँ", "किल्ली", "किल्या"),
            listOf("glasses", "spectacles", "chashma", "चश्मा", "चष्मा"),
            listOf("medicine", "medicines", "pill", "pills", "tablet", "tablets", "dawai", "दवाई", "दवा", "औषध", "गोळ्या"),
            listOf("wallet", "purse", "batua", "बटुआ", "पर्स", "पाकिट"),
            listOf("phone", "mobile", "फोन", "मोबाइल", "मोबाईल"),
            listOf("watch", "ghadi", "घड़ी", "घड्याळ"),
            listOf("remote", "रिमोट"),
            listOf("umbrella", "chhatri", "छतरी", "छत्री"),
            listOf("bag", "thaila", "बॅग", "थैला", "बैग"),
            listOf("passport", "aadhar", "aadhaar", "card", "पासपोर्ट", "आधार", "कार्ड"),
            listOf("hearing", "aid", "कान की मशीन", "मशीन")
        )
    }
}
