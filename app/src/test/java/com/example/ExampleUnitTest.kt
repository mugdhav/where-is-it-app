package com.example

import com.example.data.local.SavedItemDao
import com.example.data.local.SavedItemEntity
import com.example.data.local.SavedItemRepository
import com.example.media.MultilingualSpeechHelper
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  private val fakeDao = object : SavedItemDao {
    override fun getActiveItems(): Flow<List<SavedItemEntity>> = emptyFlow()
    override fun getArchivedItems(): Flow<List<SavedItemEntity>> = emptyFlow()
    override fun getAllItems(): Flow<List<SavedItemEntity>> = emptyFlow()
    override fun getItemById(id: Long): Flow<SavedItemEntity?> = emptyFlow()
    override suspend fun getItemByIdOnce(id: Long): SavedItemEntity? = null
    override suspend fun insertItem(item: SavedItemEntity): Long = 1L
    override suspend fun setArchived(id: Long, archived: Boolean) {}
    override suspend fun deleteItemById(id: Long) {}
  }

  @Test
  fun `parse spoken item splits English phrase cleanly`() {
    val parsed = MultilingualSpeechHelper.parseSpokenItem("My reading glasses are on the dining table")
    assertEquals("Reading glasses", parsed.title)
    assertEquals("Are on the dining table", parsed.location)
  }

  @Test
  fun `parse spoken item handles Hindi phrase`() {
    val parsed = MultilingualSpeechHelper.parseSpokenItem("चाबी अलमारी में है")
    assertEquals("चाबी अलमारी", parsed.title)
    assertEquals("चाबी अलमारी में है", parsed.location)
  }

  @Test
  fun `findBestMatches matches bilingual synonyms`() {
    val repo = SavedItemRepository(fakeDao)
    val items = listOf(
      SavedItemEntity(
        id = 1L,
        title = "House Keys",
        locationDescription = "Near main door hook",
        transcript = "House keys near main door hook",
        photoPath = "/tmp/keys.jpg",
        audioPath = null
      ),
      SavedItemEntity(
        id = 2L,
        title = "Reading Glasses",
        locationDescription = "Bedside table",
        transcript = "Reading glasses on bedside table",
        photoPath = "/tmp/glasses.jpg",
        audioPath = null
      )
    )

    val hindiKeyMatch = repo.findBestMatches("मेरी चाबी कहाँ है", items)
    assertTrue(hindiKeyMatch.isNotEmpty())
    assertEquals(1L, hindiKeyMatch.first().id)

    val marathiGlassesMatch = repo.findBestMatches("माझा चष्मा कुठे आहे", items)
    assertTrue(marathiGlassesMatch.isNotEmpty())
    assertEquals(2L, marathiGlassesMatch.first().id)
  }
}
