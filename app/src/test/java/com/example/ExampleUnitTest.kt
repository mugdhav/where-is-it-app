package com.example

import com.example.data.cloud.CloudSavedItem
import com.example.data.cloud.CloudStorageHelper
import com.example.data.cloud.FirestoreItemRepository
import com.example.media.GeminiItemIntelligence
import com.example.media.MultilingualSpeechHelper
import com.example.media.MultimodalItemIndex
import com.example.telemetry.OperationFlow
import com.example.telemetry.OperationLogger
import com.example.telemetry.OperationStage
import com.example.telemetry.OperationStatus
import com.example.ui.tutorial.TutorialDeckContent
import com.example.ui.tutorial.TutorialLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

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
  fun `findBestMatches matches bilingual synonyms and multilingualAliases on CloudSavedItem`() {
    val items = listOf(
      CloudSavedItem(
        id = "item_1",
        userId = "user_1",
        title = "House Keys",
        canonicalName = "House Keys",
        displayName = "House Keys",
        multilingualAliases = listOf("house keys", "chabi", "चाबी", "किल्ली"),
        locationDescription = "Near main door hook",
        transcript = "House keys near main door hook",
        photoPath = "/tmp/keys.jpg"
      ),
      CloudSavedItem(
        id = "item_2",
        userId = "user_1",
        title = "अचार की बरनी",
        canonicalName = "Pickle Jar",
        displayName = "अचार की बरनी",
        multilingualAliases = listOf(
          "jar of pickle",
          "pickle jar",
          "achar ki barni",
          "lonchyachi barni",
          "लोणच्याची बरणी"
        ),
        visualSignature = "Clear glass jar with red cap",
        detectedLanguage = "hi",
        locationSummary = "Top kitchen shelf",
        locationDescription = "Top kitchen shelf",
        transcript = "अचार की बरनी ऊपर वाली शेल्फ में है",
        photoPath = "/tmp/pickle.jpg"
      )
    )

    val hindiKeyMatch = FirestoreItemRepository.findBestMatches("मेरी चाबी कहाँ है", items)
    assertTrue(hindiKeyMatch.isNotEmpty())
    assertEquals("item_1", hindiKeyMatch.first().id)

    val marathiPickleMatch = FirestoreItemRepository.findBestMatches("lonchyachi barni", items)
    assertTrue(marathiPickleMatch.isNotEmpty())
    assertEquals("item_2", marathiPickleMatch.first().id)
  }

  @Test
  fun `findDeterministicDuplicate detects same household item across languages`() {
    val existing = listOf(
      CloudSavedItem(
        id = "existing_pickle",
        userId = "user_1",
        title = "अचार की बरनी",
        canonicalName = "Pickle Jar",
        displayName = "अचार की बरनी",
        multilingualAliases = listOf("pickle jar", "achar ki barni", "lonchyachi barni"),
        locationDescription = "Kitchen shelf",
        photoPath = "/tmp/p1.jpg"
      )
    )

    val duplicateCandidate = MultimodalItemIndex(
      canonicalName = "Pickle Jar",
      displayName = "लोणच्याची बरणी",
      multilingualAliases = listOf("jar of pickle", "lonchyachi barni", "achar ki barni"),
      visualSignature = "Glass jar with red lid",
      detectedLanguage = "mr",
      locationSummary = "Dining cupboard"
    )
    val dupResult = GeminiItemIntelligence.findDeterministicDuplicate(duplicateCandidate, existing)
    assertNotNull(dupResult)
    assertEquals("existing_pickle", dupResult?.existingItem?.id)

    val distinctCandidate = MultimodalItemIndex(
      canonicalName = "TV Remote",
      displayName = "TV Remote",
      multilingualAliases = listOf("remote", "tv remote", "रिमोट"),
      visualSignature = "Black plastic remote control",
      detectedLanguage = "en",
      locationSummary = "Sofa side table"
    )
    assertNull(GeminiItemIntelligence.findDeterministicDuplicate(distinctCandidate, existing))
  }

  @Test
  fun `operation logger tracks unique operationId, failure stages, and frequent usage counts`() {
    val emitted = mutableListOf<Pair<String, Boolean>>()
    val logger = OperationLogger(logSink = { line, isFail -> emitted.add(line to isFail) })

    val op1 = logger.startOperation(OperationFlow.SAVE, OperationStage.CAMERA_CAPTURE)
    val op2 = logger.startOperation(OperationFlow.SAVE, OperationStage.CAMERA_CAPTURE)
    val op3 = logger.startOperation(OperationFlow.FIND, OperationStage.SPEECH_RECOGNITION)

    assertNotEquals(op1, op2)
    assertTrue(op1.startsWith("OP-SAVE-"))
    assertTrue(op3.startsWith("OP-FIND-"))

    logger.logStage(
      operationId = op1,
      flow = OperationFlow.SAVE,
      stage = OperationStage.GEMINI_INDEXING,
      status = OperationStatus.TIMEOUT,
      durationMs = 25_000L,
      errorMessage = "Timed out"
    )
    logger.logStage(
      operationId = op1,
      flow = OperationFlow.SAVE,
      stage = OperationStage.LOCAL_FALLBACK,
      status = OperationStatus.FALLBACK,
      durationMs = 2L
    )
    logger.logStage(
      operationId = op2,
      flow = OperationFlow.SAVE,
      stage = OperationStage.CLEAR_RESET,
      status = OperationStatus.CANCELLED
    )

    val topFlows = logger.getTopFrequentFlows()
    assertEquals("SAVE" to 2, topFlows.first())
    assertEquals(1, logger.getFailureBreakdown()["SAVE:GEMINI_INDEXING"])
    assertTrue(emitted.any { (line, isFail) -> isFail && line.contains(op1) && line.contains("\"status\":\"TIMEOUT\"") })
    assertTrue(emitted.any { (line, isFail) -> !isFail && line.contains(op2) && line.contains("\"status\":\"CANCELLED\"") })
  }

  @Test
  fun `local fallback index builds searchable trilingual aliases on timeout`() {
    val index = GeminiItemIntelligence.buildLocalFallbackIndex("My house keys are kept on the kitchen hook")
    assertEquals("House keys", index.canonicalName)
    assertTrue(index.locationSummary.contains("kitchen hook", ignoreCase = true))
    assertTrue(index.multilingualAliases.contains("चाबी"))
    assertTrue(index.multilingualAliases.contains("किल्ली"))
    assertEquals("en", index.detectedLanguage)
  }

  @Test
  fun `tutorial slide deck has complete trilingual slides and voice scripts`() {
    assertEquals(4, TutorialDeckContent.slides.size)
    TutorialDeckContent.slides.forEach { slide ->
      TutorialLanguage.entries.forEach { lang ->
        assertTrue(slide.stepLabelFor(lang).isNotBlank())
        assertTrue(slide.titleFor(lang).isNotBlank())
        assertTrue(slide.bodyFor(lang).isNotBlank())
        assertTrue(slide.exampleTipFor(lang).isNotBlank())
        assertTrue(slide.voiceScriptFor(lang).isNotBlank())
      }
    }
  }

  @Test
  fun `cloud storage paths and size limits match storage rules contract`() {
    assertEquals(
      "users/uid_123/items/item_456/photo.jpg",
      CloudStorageHelper.photoObjectPath("uid_123", "item_456")
    )
    assertEquals(
      "users/uid_123/items/item_456/voice.m4a",
      CloudStorageHelper.audioObjectPath("uid_123", "item_456")
    )
    assertEquals(5L * 1024 * 1024, CloudStorageHelper.MAX_PHOTO_BYTES)
    assertEquals(10L * 1024 * 1024, CloudStorageHelper.MAX_AUDIO_BYTES)
    assertEquals("image/jpeg", CloudStorageHelper.PHOTO_MIME_TYPE)
    assertEquals("audio/mp4", CloudStorageHelper.AUDIO_MIME_TYPE)
  }
}
