package com.example.media

import android.util.Log
import com.example.data.cloud.CloudSavedItem
import com.example.telemetry.OperationFlow
import com.example.telemetry.OperationLogger
import com.example.telemetry.OperationStage
import com.example.telemetry.OperationStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class MultimodalItemIndex(
    val canonicalName: String,
    val displayName: String,
    val multilingualAliases: List<String>,
    val visualSignature: String,
    val detectedLanguage: String,
    val locationSummary: String
)

data class IndexingOutcome(
    val index: MultimodalItemIndex,
    val resolvedTranscript: String,
    val usedFallback: Boolean = false,
    val fallbackReason: String? = null
)

data class GeminiMatchResult(
    val matchedItemId: String?,
    val confidence: String,
    val reason: String
)

data class DuplicateDetectionResult(
    val existingItem: CloudSavedItem,
    val reason: String
)

class GeminiItemIntelligence(
    private val logger: OperationLogger? = null
) {

    private val indexingSchema = Schema.obj(
        properties = mapOf(
            "canonicalName" to Schema.string(
                description = "Standardized English object name (e.g., 'Pickle Jar', 'House Keys', 'Reading Glasses')."
            ),
            "displayName" to Schema.string(
                description = "Friendly item name in the spoken language (English, Hindi, or Marathi)."
            ),
            "multilingualAliases" to Schema.array(
                items = Schema.string(),
                description = "Comprehensive list of synonyms and translations across English, Hindi, and Marathi, including both Devanagari and Romanized spellings (e.g., 'jar of pickle', 'pickle jar', 'achar ki barni', 'अचार की बरनी', 'lonchyachi barni', 'लोणच्याची बरणी')."
            ),
            "visualSignature" to Schema.string(
                description = "Brief description of the object's appearance, color, and container."
            ),
            "detectedLanguage" to Schema.enumeration(
                values = listOf("en", "hi", "mr", "mixed"),
                description = "Detected primary language of the voice clue: en, hi, mr, or mixed."
            ),
            "locationSummary" to Schema.string(
                description = "Clean, clear description of where the item was placed."
            ),
            "spokenTranscript" to Schema.string(
                description = "Verbatim transcript of the attached voice note if audio was provided, or null.",
                nullable = true
            )
        )
    )

    private val matchingSchema = Schema.obj(
        properties = mapOf(
            "matchedItemId" to Schema.string(
                description = "ID of the single best matching saved item, or null if none matches.",
                nullable = true
            ),
            "confidence" to Schema.enumeration(
                values = listOf("high", "medium", "low", "none"),
                description = "Match confidence level."
            ),
            "reason" to Schema.string(
                description = "Brief explanation of why this item matched in English, Hindi, or Marathi."
            )
        )
    )

    private val duplicateSchema = Schema.obj(
        properties = mapOf(
            "duplicateItemId" to Schema.string(
                description = "ID of an existing active saved item that represents the exact same personal object being relocated/saved again, or null if this is a distinct item.",
                nullable = true
            ),
            "reason" to Schema.string(
                description = "Short senior-friendly explanation of the match."
            )
        )
    )

    private val indexingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = indexingSchema
            }
        )
    }

    private val fallbackIndexingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = indexingSchema
            }
        )
    }

    private val matchingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = matchingSchema
            }
        )
    }

    private val fallbackMatchingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = matchingSchema
            }
        )
    }

    private val duplicateModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = duplicateSchema
            }
        )
    }

    /**
     * Single-shot multimodal indexing:
     * - Reads already-resized JPEG bytes directly (no slow Bitmap decode/re-encode).
     * - When liveSpeechTranscript already has >= 2 words, avoids shipping extra audio bytes for speed.
     * - When liveSpeechTranscript is missing/short AND audioFile exists, embeds the .m4a inline in
     *   the SAME Gemini call (eliminating the slow serial pre-transcription network hop).
     * - On timeout or transient failure, automatically falls back to gemini-3.5-flash-lite, then to
     *   local trilingual speech indexing when a usable spoken clue exists (throws only when necessary).
     */
    suspend fun indexCapturedItem(
        photoFile: File,
        voiceTranscript: String,
        audioFile: File? = null,
        operationId: String? = null
    ): Result<IndexingOutcome> {
        if (!photoFile.exists() || photoFile.length() == 0L) {
            return Result.failure(IllegalArgumentException("Captured photo is missing. Clear and try again."))
        }
        if (photoFile.length() > MAX_INLINE_MEDIA_BYTES) {
            return Result.failure(IllegalArgumentException("Photo is too large. Clear and try again."))
        }

        val cleanedTranscript = voiceTranscript.trim()
        val hasRichLiveTranscript = cleanedTranscript.split(Regex("\\s+")).count { it.isNotBlank() } >= 2
        val usableAudioFile = audioFile?.takeIf {
            !hasRichLiveTranscript && it.exists() && it.length() in 1L..MAX_INLINE_MEDIA_BYTES
        }

        val photoBytes: ByteArray
        val audioBytes: ByteArray?
        try {
            val loaded = withContext(Dispatchers.IO) {
                photoFile.readBytes() to usableAudioFile?.readBytes()
            }
            photoBytes = loaded.first
            audioBytes = loaded.second
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("Could not read captured photo. Clear and try again.", e))
        }

        val prompt = buildString {
            appendLine("Help a senior citizen save a household item with concise trilingual metadata.")
            appendLine("Analyze the attached JPEG photo" + if (audioBytes != null) " and attached voice note audio." else " and voice clue transcript.")
            appendLine("Live speech transcript: \"${cleanedTranscript.ifEmpty { "(None captured; use attached audio or photo)" }}\"")
            appendLine()
            appendLine("Return strict JSON:")
            appendLine("- canonicalName: Short English item name (e.g., 'Pickle Jar', 'Reading Glasses').")
            appendLine("- displayName: Friendly item name in the spoken language (English, Hindi, or Marathi).")
            appendLine("- multilingualAliases: 10 to 16 synonyms/translations across English, Hindi (Devanagari + Romanized), and Marathi (Devanagari + Romanized).")
            appendLine("- visualSignature: Brief object appearance, color, and container.")
            appendLine("- detectedLanguage: 'en', 'hi', 'mr', or 'mixed'.")
            appendLine("- locationSummary: Clean description of where it was placed (or 'Location not spoken' if unclear).")
            appendLine("- spokenTranscript: Exact spoken text from audio if audio was attached, otherwise null.")
        }

        suspend fun runIndexingCall(
            model: GenerativeModel,
            modelName: String,
            timeoutMs: Long
        ): Pair<MultimodalItemIndex, String> {
            val response = withTimeout(timeoutMs) {
                model.generateContent(
                    content {
                        inlineData(photoBytes, JPEG_MIME_TYPE)
                        if (audioBytes != null) {
                            inlineData(audioBytes, AUDIO_MIME_TYPE)
                        }
                        text(prompt)
                    }
                )
            }
            val jsonString = response.text
                ?: throw IllegalStateException("Empty indexing response from $modelName.")
            val extractedTranscript = JSONObject(jsonString)
                .takeIf { !it.isNull("spokenTranscript") }
                ?.optString("spokenTranscript", "")
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
            val resolvedTranscript = extractedTranscript ?: cleanedTranscript
            val index = parseIndexingJson(jsonString, resolvedTranscript)
            return index to resolvedTranscript
        }

        val primaryStart = System.currentTimeMillis()
        try {
            val (index, resolvedTranscript) = runIndexingCall(
                model = indexingModel,
                modelName = MODEL_NAME,
                timeoutMs = INDEX_PRIMARY_TIMEOUT_MS
            )
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.SAVE,
                    stage = OperationStage.GEMINI_INDEXING,
                    status = OperationStatus.SUCCESS,
                    durationMs = System.currentTimeMillis() - primaryStart,
                    detail = "model=$MODEL_NAME audioAttached=${audioBytes != null}"
                )
            }
            return Result.success(
                IndexingOutcome(
                    index = index,
                    resolvedTranscript = resolvedTranscript,
                    usedFallback = false
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Primary Gemini indexing timed out after ${INDEX_PRIMARY_TIMEOUT_MS}ms; trying lite fallback", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.SAVE,
                    stage = OperationStage.GEMINI_INDEXING,
                    status = OperationStatus.TIMEOUT,
                    durationMs = System.currentTimeMillis() - primaryStart,
                    error = e,
                    detail = "model=$MODEL_NAME"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Primary Gemini indexing failed; trying lite fallback", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.SAVE,
                    stage = OperationStage.GEMINI_INDEXING,
                    status = OperationStatus.ERROR,
                    durationMs = System.currentTimeMillis() - primaryStart,
                    error = e,
                    detail = "model=$MODEL_NAME"
                )
            }
        }

        // Fast fallback attempt using gemini-3.5-flash-lite
        val liteStart = System.currentTimeMillis()
        var lastError: Exception? = null
        var timedOutOnLite = false
        try {
            val (index, resolvedTranscript) = runIndexingCall(
                model = fallbackIndexingModel,
                modelName = FALLBACK_MODEL_NAME,
                timeoutMs = INDEX_FALLBACK_TIMEOUT_MS
            )
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.SAVE,
                    stage = OperationStage.GEMINI_FALLBACK_LITE,
                    status = OperationStatus.FALLBACK,
                    durationMs = System.currentTimeMillis() - liteStart,
                    detail = "model=$FALLBACK_MODEL_NAME"
                )
            }
            return Result.success(
                IndexingOutcome(
                    index = index,
                    resolvedTranscript = resolvedTranscript,
                    usedFallback = true,
                    fallbackReason = "Indexed using fast AI mode."
                )
            )
        } catch (e: TimeoutCancellationException) {
            timedOutOnLite = true
            lastError = e
            Log.w(TAG, "Lite Gemini indexing also timed out", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.SAVE,
                    stage = OperationStage.GEMINI_FALLBACK_LITE,
                    status = OperationStatus.TIMEOUT,
                    durationMs = System.currentTimeMillis() - liteStart,
                    error = e
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lastError = e
            Log.w(TAG, "Lite Gemini indexing failed", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.SAVE,
                    stage = OperationStage.GEMINI_FALLBACK_LITE,
                    status = OperationStatus.ERROR,
                    durationMs = System.currentTimeMillis() - liteStart,
                    error = e
                )
            }
        }

        // Degrade gracefully when the user already gave a usable voice clue; throw only when truly necessary
        if (cleanedTranscript.length >= MIN_LOCAL_FALLBACK_TRANSCRIPT_LEN) {
            val localIndex = buildLocalFallbackIndex(cleanedTranscript)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.SAVE,
                    stage = OperationStage.LOCAL_FALLBACK,
                    status = OperationStatus.FALLBACK,
                    durationMs = 0L,
                    detail = "reason=${if (timedOutOnLite) "timeout" else "ai_error"}"
                )
            }
            return Result.success(
                IndexingOutcome(
                    index = localIndex,
                    resolvedTranscript = cleanedTranscript,
                    usedFallback = true,
                    fallbackReason = "AI took too long, so your voice note was filled in automatically."
                )
            )
        }

        val actionableMessage = if (timedOutOnLite) {
            "Not saved yet — AI indexing timed out. Clear and try again."
        } else {
            "Not saved yet — could not analyze photo and voice. Clear and try again."
        }
        return Result.failure(IllegalStateException(actionableMessage, lastError))
    }

    suspend fun findSemanticMatch(
        query: String,
        candidates: List<CloudSavedItem>,
        operationId: String? = null
    ): Result<GeminiMatchResult> {
        val cleanedQuery = query.trim()
        if (cleanedQuery.isEmpty() || candidates.isEmpty()) {
            return Result.success(GeminiMatchResult(null, "none", "No query or saved items."))
        }

        val candidatesJson = JSONArray().apply {
            candidates.take(50).forEach { item ->
                put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("canonicalName", item.canonicalName)
                        put("displayName", item.displayName)
                        put("multilingualAliases", JSONArray(item.multilingualAliases.take(16)))
                        put("visualSignature", item.visualSignature)
                        put("locationDescription", item.locationDescription)
                        put("transcript", item.transcript)
                    }
                )
            }
        }

        val prompt = buildString {
            appendLine("A senior citizen is trying to find a household item they previously saved.")
            appendLine("Query (English, Hindi, Marathi, Devanagari, Romanized, or visual): \"$cleanedQuery\"")
            appendLine("Saved active items:")
            appendLine(candidatesJson.toString())
            appendLine("Select the single best matching item ID, or null if none reasonably matches.")
        }

        suspend fun runMatch(model: GenerativeModel, timeoutMs: Long): GeminiMatchResult {
            val response = withTimeout(timeoutMs) {
                model.generateContent(prompt)
            }
            val jsonString = response.text
                ?: throw IllegalStateException("Empty search response.")
            val json = JSONObject(jsonString)
            val rawId = if (json.isNull("matchedItemId")) null else json.optString("matchedItemId").trim().ifEmpty { null }
            val validId = rawId?.takeIf { id -> candidates.any { it.id == id } }
            val confidence = json.optString("confidence", if (validId != null) "medium" else "none")
                .lowercase()
                .takeIf { it in ALLOWED_CONFIDENCES } ?: "none"
            val reason = json.optString("reason", "").trim()
            return GeminiMatchResult(
                matchedItemId = if (confidence == "none") null else validId,
                confidence = if (validId == null) "none" else confidence,
                reason = reason
            )
        }

        val primaryStart = System.currentTimeMillis()
        try {
            val result = runMatch(matchingModel, SEARCH_PRIMARY_TIMEOUT_MS)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.FIND,
                    stage = OperationStage.GEMINI_SEARCH,
                    status = OperationStatus.SUCCESS,
                    durationMs = System.currentTimeMillis() - primaryStart,
                    detail = "matched=${result.matchedItemId != null}"
                )
            }
            return Result.success(result)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Primary Gemini search timed out; trying lite fallback", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.FIND,
                    stage = OperationStage.GEMINI_SEARCH,
                    status = OperationStatus.TIMEOUT,
                    durationMs = System.currentTimeMillis() - primaryStart,
                    error = e
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Primary Gemini search failed; trying lite fallback", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.FIND,
                    stage = OperationStage.GEMINI_SEARCH,
                    status = OperationStatus.ERROR,
                    durationMs = System.currentTimeMillis() - primaryStart,
                    error = e
                )
            }
        }

        val liteStart = System.currentTimeMillis()
        return try {
            val result = runMatch(fallbackMatchingModel, SEARCH_FALLBACK_TIMEOUT_MS)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.FIND,
                    stage = OperationStage.GEMINI_FALLBACK_LITE,
                    status = OperationStatus.FALLBACK,
                    durationMs = System.currentTimeMillis() - liteStart,
                    detail = "matched=${result.matchedItemId != null}"
                )
            }
            Result.success(result)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Lite Gemini search timed out", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.FIND,
                    stage = OperationStage.GEMINI_FALLBACK_LITE,
                    status = OperationStatus.TIMEOUT,
                    durationMs = System.currentTimeMillis() - liteStart,
                    error = e
                )
            }
            Result.failure(IllegalStateException("Search took too long. Clear and try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Lite Gemini search failed", e)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.FIND,
                    stage = OperationStage.GEMINI_FALLBACK_LITE,
                    status = OperationStatus.ERROR,
                    durationMs = System.currentTimeMillis() - liteStart,
                    error = e
                )
            }
            Result.failure(e)
        }
    }

    suspend fun detectDuplicateItem(
        candidateIndex: MultimodalItemIndex,
        existingActiveItems: List<CloudSavedItem>,
        allowNetworkCheck: Boolean = true,
        operationId: String? = null
    ): DuplicateDetectionResult? {
        if (existingActiveItems.isEmpty()) return null

        findDeterministicDuplicate(candidateIndex, existingActiveItems)?.let { deterministic ->
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.SAVE,
                    stage = OperationStage.DUPLICATE_CHECK,
                    status = OperationStatus.SUCCESS,
                    detail = "mode=deterministic matched=${deterministic.existingItem.id}"
                )
            }
            return deterministic
        }

        if (!allowNetworkCheck) return null

        val startMs = System.currentTimeMillis()
        return try {
            val candidatesJson = JSONArray().apply {
                existingActiveItems.take(30).forEach { item ->
                    put(
                        JSONObject().apply {
                            put("id", item.id)
                            put("canonicalName", item.canonicalName)
                            put("displayName", item.displayName)
                            put("locationDescription", item.locationDescription)
                            put("multilingualAliases", JSONArray(item.multilingualAliases.take(10)))
                        }
                    )
                }
            }

            val prompt = buildString {
                appendLine("Check if this newly saved household item is the exact same personal object as an existing active item.")
                appendLine("New item: canonicalName=${candidateIndex.canonicalName}, displayName=${candidateIndex.displayName}, aliases=${candidateIndex.multilingualAliases.take(8).joinToString(", ")}")
                appendLine("Existing items: $candidatesJson")
                appendLine("Return duplicateItemId only when clearly the same object; otherwise null.")
            }

            val response = withTimeout(DUPLICATE_TIMEOUT_MS) {
                duplicateModel.generateContent(prompt)
            }
            val jsonString = response.text ?: return null
            val json = JSONObject(jsonString)
            val rawId = if (json.isNull("duplicateItemId")) null else json.optString("duplicateItemId").trim().ifEmpty { null }
            val matchedItem = rawId?.let { id -> existingActiveItems.firstOrNull { it.id == id } }
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.SAVE,
                    stage = OperationStage.DUPLICATE_CHECK,
                    status = OperationStatus.SUCCESS,
                    durationMs = System.currentTimeMillis() - startMs,
                    detail = "mode=ai matched=${matchedItem?.id ?: "none"}"
                )
            }
            val reason = json.optString("reason", "Same item already saved earlier.").trim()
            matchedItem?.let { DuplicateDetectionResult(existingItem = it, reason = reason) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Quick duplicate detection skipped", e)
            null
        }
    }

    companion object {
        private const val TAG = "GeminiItemIntelligence"
        private const val MODEL_NAME = "gemini-3.8-flash"
        private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
        private const val JPEG_MIME_TYPE = "image/jpeg"
        private const val AUDIO_MIME_TYPE = "audio/mp4"
        private const val INDEX_PRIMARY_TIMEOUT_MS = 25_000L
        private const val INDEX_FALLBACK_TIMEOUT_MS = 15_000L
        private const val SEARCH_PRIMARY_TIMEOUT_MS = 18_000L
        private const val SEARCH_FALLBACK_TIMEOUT_MS = 10_000L
        private const val DUPLICATE_TIMEOUT_MS = 5_000L
        private const val MIN_LOCAL_FALLBACK_TRANSCRIPT_LEN = 3
        private const val MAX_INLINE_MEDIA_BYTES = 19 * 1024 * 1024L
        private val ALLOWED_LANGUAGES = setOf("en", "hi", "mr", "mixed")
        private val ALLOWED_CONFIDENCES = setOf("high", "medium", "low", "none")

        fun buildLocalFallbackIndex(voiceTranscript: String): MultimodalItemIndex {
            val cleaned = voiceTranscript.trim()
            val parsed = MultilingualSpeechHelper.parseSpokenItem(cleaned)
            val title = parsed.title.ifEmpty { "Saved Item" }.take(120)
            val location = parsed.location.ifEmpty { "Location not specified" }.take(500)
            val lower = cleaned.lowercase()
            val expandedAliases = buildList {
                add(title)
                if (cleaned.isNotEmpty()) add(cleaned.take(100))
                for (group in TRILINGUAL_SYNONYM_GROUPS) {
                    if (group.any { syn -> lower.contains(syn) }) {
                        addAll(group)
                    }
                }
            }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .take(40)

            val hasDevanagari = cleaned.any { it in '\u0900'..'\u097F' }
            val hasLatin = cleaned.any { it in 'A'..'Z' || it in 'a'..'z' }
            val detectedLanguage = when {
                hasDevanagari && hasLatin -> "mixed"
                hasDevanagari -> "hi"
                hasLatin -> "en"
                else -> "mixed"
            }

            return MultimodalItemIndex(
                canonicalName = title,
                displayName = title,
                multilingualAliases = expandedAliases,
                visualSignature = "",
                detectedLanguage = detectedLanguage,
                locationSummary = location
            )
        }

        fun parseIndexingJson(jsonString: String, fallbackTranscript: String): MultimodalItemIndex {
            val json = JSONObject(jsonString)
            val parsedFallback = MultilingualSpeechHelper.parseSpokenItem(fallbackTranscript)

            val canonicalName = json.optString("canonicalName", "")
                .trim()
                .ifEmpty { parsedFallback.title.ifEmpty { "Saved Item" } }
                .take(120)

            val displayName = json.optString("displayName", "")
                .trim()
                .ifEmpty { parsedFallback.title.ifEmpty { canonicalName } }
                .take(120)

            val aliasesArray = json.optJSONArray("multilingualAliases")
            val aliasList = buildList {
                if (aliasesArray != null) {
                    for (i in 0 until aliasesArray.length()) {
                        val alias = aliasesArray.optString(i, "").trim().take(100)
                        if (alias.isNotEmpty()) add(alias)
                    }
                }
                add(canonicalName)
                add(displayName)
            }
                .distinctBy { it.lowercase() }
                .take(60)

            val visualSignature = json.optString("visualSignature", "")
                .trim()
                .take(500)

            val detectedLanguage = json.optString("detectedLanguage", "mixed")
                .trim()
                .lowercase()
                .takeIf { it in ALLOWED_LANGUAGES } ?: "mixed"

            val locationSummary = json.optString("locationSummary", "")
                .trim()
                .ifEmpty { parsedFallback.location.ifEmpty { "Location not specified" } }
                .take(500)

            return MultimodalItemIndex(
                canonicalName = canonicalName,
                displayName = displayName,
                multilingualAliases = aliasList,
                visualSignature = visualSignature,
                detectedLanguage = detectedLanguage,
                locationSummary = locationSummary
            )
        }

        fun findDeterministicDuplicate(
            candidate: MultimodalItemIndex,
            existingActiveItems: List<CloudSavedItem>
        ): DuplicateDetectionResult? {
            val candidateCanonical = normalizeKey(candidate.canonicalName)
            val candidateDisplay = normalizeKey(candidate.displayName)
            val candidateTerms = (candidate.multilingualAliases + candidate.canonicalName + candidate.displayName)
                .map(::normalizeKey)
                .filter { it.length >= 2 }
                .toSet()

            for (item in existingActiveItems) {
                val existingCanonical = normalizeKey(item.canonicalName)
                val existingTitle = normalizeKey(item.title)
                val existingDisplay = normalizeKey(item.displayName)

                if (candidateCanonical.isNotEmpty() &&
                    (candidateCanonical == existingCanonical || candidateCanonical == existingTitle)
                ) {
                    return DuplicateDetectionResult(
                        existingItem = item,
                        reason = "Matches saved item \"${item.title}\""
                    )
                }
                if (candidateDisplay.isNotEmpty() &&
                    (candidateDisplay == existingDisplay || candidateDisplay == existingTitle)
                ) {
                    return DuplicateDetectionResult(
                        existingItem = item,
                        reason = "Matches saved item \"${item.title}\""
                    )
                }

                val existingTerms = (item.multilingualAliases + item.canonicalName + item.displayName + item.title)
                    .map(::normalizeKey)
                    .filter { it.length >= 3 }
                    .toSet()

                val overlap = candidateTerms.intersect(existingTerms)
                if (overlap.size >= 2) {
                    return DuplicateDetectionResult(
                        existingItem = item,
                        reason = "Similar to saved item \"${item.title}\""
                    )
                }
            }
            return null
        }

        private fun normalizeKey(text: String): String =
            text.trim().lowercase().replace(Regex("\\s+"), " ")

        private val TRILINGUAL_SYNONYM_GROUPS = listOf(
            listOf("key", "keys", "chabi", "चाबी", "चाबियाँ", "किल्ली", "किल्या"),
            listOf("glasses", "spectacles", "chashma", "चश्मा", "चष्मा"),
            listOf("medicine", "medicines", "pill", "pills", "tablet", "tablets", "dawai", "दवाई", "दवा", "औषध", "गोळ्या"),
            listOf("wallet", "purse", "batua", "बटुआ", "पर्स", "पाकिट"),
            listOf("phone", "mobile", "फोन", "मोबाइल", "मोबाईल"),
            listOf("watch", "ghadi", "घड़ी", "घड्याळ"),
            listOf("remote", "रिमोट"),
            listOf("umbrella", "chhatri", "छतरी", "छत्री"),
            listOf("bag", "thaila", "बॅग", "थैला", "बैग"),
            listOf("pickle", "achar", "loncha", "barni", "अचार", "बरनी", "लोणचे", "बरणी"),
            listOf("passport", "aadhar", "aadhaar", "card", "पासपोर्ट", "आधार", "कार्ड"),
            listOf("hearing", "aid", "कान की मशीन", "मशीन")
        )
    }
}
