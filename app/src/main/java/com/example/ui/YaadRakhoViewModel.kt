package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.cloud.CloudSavedItem
import com.example.data.cloud.FirestoreItemRepository
import com.example.media.DuplicateDetectionResult
import com.example.media.GeminiAudioTranscriber
import com.example.media.GeminiItemIntelligence
import com.example.media.MultimodalItemIndex
import com.example.telemetry.OperationFlow
import com.example.telemetry.OperationLogger
import com.example.telemetry.OperationStage
import com.example.telemetry.OperationStatus
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface ItemsUiState {
    data object Loading : ItemsUiState
    data class Success(val items: List<CloudSavedItem>) : ItemsUiState
    data class Error(val message: String) : ItemsUiState
}

sealed interface TranscriptionUiState {
    data object Idle : TranscriptionUiState
    data class Loading(val operationId: String) : TranscriptionUiState
    data class Success(val transcript: String, val operationId: String) : TranscriptionUiState
    data class Error(val message: String, val operationId: String) : TranscriptionUiState
}

sealed interface IndexingUiState {
    data object Idle : IndexingUiState
    data class TranscribingAudio(val operationId: String) : IndexingUiState
    data class IndexingWithGemini(val operationId: String) : IndexingUiState
    data class Ready(
        val index: MultimodalItemIndex,
        val transcript: String,
        val potentialDuplicate: DuplicateDetectionResult? = null,
        val usedFallback: Boolean = false,
        val fallbackNotice: String? = null,
        val operationId: String = ""
    ) : IndexingUiState
    data class Error(
        val message: String,
        val transcript: String = "",
        val operationId: String = ""
    ) : IndexingUiState
}

sealed interface FindUiState {
    data object Idle : FindUiState
    data class Matching(val query: String, val operationId: String) : FindUiState
    data class MatchFound(val itemId: String, val reason: String = "", val operationId: String = "") : FindUiState
    data class NoMatch(val query: String, val operationId: String = "") : FindUiState
    data class Error(val message: String, val operationId: String = "") : FindUiState
}

data class MutationErrorInfo(
    val message: String,
    val operationId: String
)

class YaadRakhoViewModel(
    private val repository: FirestoreItemRepository,
    private val transcriber: GeminiAudioTranscriber,
    private val intelligence: GeminiItemIntelligence,
    private val currentUserId: String,
    val logger: OperationLogger = OperationLogger()
) : ViewModel() {

    val itemsState: StateFlow<ItemsUiState> = repository.observeItems(currentUserId)
        .map<List<CloudSavedItem>, ItemsUiState> { items ->
            val sorted = items.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            ItemsUiState.Success(sorted)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing saved items", rootError)
            emit(ItemsUiState.Error(rootError.localizedMessage ?: "Failed to load saved items."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ItemsUiState.Loading
        )

    private val _transcriptionState = MutableStateFlow<TranscriptionUiState>(TranscriptionUiState.Idle)
    val transcriptionState: StateFlow<TranscriptionUiState> = _transcriptionState.asStateFlow()

    private val _indexingState = MutableStateFlow<IndexingUiState>(IndexingUiState.Idle)
    val indexingState: StateFlow<IndexingUiState> = _indexingState.asStateFlow()

    private val _findState = MutableStateFlow<FindUiState>(FindUiState.Idle)
    val findState: StateFlow<FindUiState> = _findState.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _mutationError = MutableStateFlow<MutationErrorInfo?>(null)
    val mutationError: StateFlow<MutationErrorInfo?> = _mutationError.asStateFlow()

    private var activeSaveOpId: String? = null
    private var activeFindOpId: String? = null

    private var indexingJob: Job? = null
    private var duplicateCheckJob: Job? = null
    private var transcribeJob: Job? = null
    private var searchJob: Job? = null
    private var saveJob: Job? = null

    fun ensureSaveOperationId(): String {
        val current = activeSaveOpId
        if (!current.isNullOrBlank()) return current
        val created = logger.startOperation(OperationFlow.SAVE, OperationStage.CAMERA_CAPTURE)
        activeSaveOpId = created
        return created
    }

    fun ensureFindOperationId(): String {
        val current = activeFindOpId
        if (!current.isNullOrBlank()) return current
        val created = logger.startOperation(OperationFlow.FIND, OperationStage.SPEECH_RECOGNITION)
        activeFindOpId = created
        return created
    }

    fun logUiStage(
        flow: OperationFlow,
        stage: OperationStage,
        status: OperationStatus,
        durationMs: Long = 0L,
        errorMessage: String? = null,
        detail: String = ""
    ) {
        val opId = when (flow) {
            OperationFlow.SAVE -> ensureSaveOperationId()
            OperationFlow.FIND -> ensureFindOperationId()
            else -> logger.startOperation(flow, stage, detail)
        }
        logger.logStage(
            operationId = opId,
            flow = flow,
            stage = stage,
            status = status,
            durationMs = durationMs,
            errorMessage = errorMessage,
            detail = detail
        )
    }

    fun observeItem(itemId: String): Flow<CloudSavedItem?> =
        repository.observeItem(currentUserId, itemId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing item $itemId", firestoreError ?: error)
                emit(null)
            }

    fun analyzeCapturedItem(
        photoFile: File,
        liveSpeechTranscript: String,
        audioFile: File?
    ) {
        indexingJob?.cancel()
        duplicateCheckJob?.cancel()

        val opId = ensureSaveOperationId()
        val cleanedSpeech = liveSpeechTranscript.trim()
        logger.logStage(
            operationId = opId,
            flow = OperationFlow.SAVE,
            stage = OperationStage.GEMINI_INDEXING,
            status = OperationStatus.STARTED,
            detail = "speechChars=${cleanedSpeech.length} hasAudio=${audioFile != null && audioFile.exists()}"
        )

        indexingJob = viewModelScope.launch {
            _indexingState.value = IndexingUiState.IndexingWithGemini(opId)
            val indexResult = intelligence.indexCapturedItem(
                photoFile = photoFile,
                voiceTranscript = cleanedSpeech,
                audioFile = audioFile,
                operationId = opId
            )

            indexResult.onSuccess { outcome ->
                val activeItems = (itemsState.value as? ItemsUiState.Success)
                    ?.items
                    ?.filter { !it.archived }
                    .orEmpty()

                val deterministicDup = intelligence.detectDuplicateItem(
                    candidateIndex = outcome.index,
                    existingActiveItems = activeItems,
                    allowNetworkCheck = false,
                    operationId = opId
                )

                _indexingState.value = IndexingUiState.Ready(
                    index = outcome.index,
                    transcript = outcome.resolvedTranscript,
                    potentialDuplicate = deterministicDup,
                    usedFallback = outcome.usedFallback,
                    fallbackNotice = outcome.fallbackReason,
                    operationId = opId
                )

                if (deterministicDup == null && activeItems.isNotEmpty() && !outcome.usedFallback) {
                    duplicateCheckJob = launch {
                        val aiDup = intelligence.detectDuplicateItem(
                            candidateIndex = outcome.index,
                            existingActiveItems = activeItems,
                            allowNetworkCheck = true,
                            operationId = opId
                        )
                        if (aiDup != null) {
                            val currentReady = _indexingState.value as? IndexingUiState.Ready
                            if (currentReady != null && currentReady.operationId == opId) {
                                _indexingState.value = currentReady.copy(potentialDuplicate = aiDup)
                            }
                        }
                    }
                }
            }.onFailure { err ->
                _indexingState.value = IndexingUiState.Error(
                    message = err.localizedMessage ?: "Not saved yet. Clear and try again.",
                    transcript = cleanedSpeech,
                    operationId = opId
                )
            }
        }
    }

    fun clearCaptureAndReset(
        photoPath: String? = null,
        audioPath: String? = null,
        reason: String = "user_clear"
    ) {
        indexingJob?.cancel()
        duplicateCheckJob?.cancel()
        saveJob?.cancel()

        val opId = activeSaveOpId
        if (!opId.isNullOrBlank()) {
            logger.logStage(
                operationId = opId,
                flow = OperationFlow.SAVE,
                stage = OperationStage.CLEAR_RESET,
                status = OperationStatus.CANCELLED,
                detail = "reason=$reason"
            )
        }
        activeSaveOpId = null
        _isSaving.value = false
        _mutationError.value = null
        _indexingState.value = IndexingUiState.Idle

        if (!photoPath.isNullOrBlank() || !audioPath.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                photoPath?.takeIf { it.isNotBlank() }?.let { runCatching { File(it).delete() } }
                audioPath?.takeIf { it.isNotBlank() }?.let { runCatching { File(it).delete() } }
            }
        }
    }

    fun resetIndexingState() {
        indexingJob?.cancel()
        duplicateCheckJob?.cancel()
        _indexingState.value = IndexingUiState.Idle
    }

    fun transcribeAudio(audioFile: File) {
        transcribeJob?.cancel()
        val opId = logger.startOperation(OperationFlow.TRANSCRIBE, OperationStage.GEMINI_TRANSCRIBE)
        activeFindOpId = opId

        transcribeJob = viewModelScope.launch {
            _transcriptionState.value = TranscriptionUiState.Loading(opId)
            val result = transcriber.transcribeAudioFile(
                audioFile = audioFile,
                operationId = opId,
                flow = OperationFlow.TRANSCRIBE
            )
            result.onSuccess { text ->
                _transcriptionState.value = TranscriptionUiState.Success(text, opId)
            }.onFailure { error ->
                _transcriptionState.value = TranscriptionUiState.Error(
                    message = error.localizedMessage ?: "Could not hear voice clearly. Clear and try again.",
                    operationId = opId
                )
            }
        }
    }

    fun resetTranscriptionState() {
        transcribeJob?.cancel()
        _transcriptionState.value = TranscriptionUiState.Idle
    }

    fun resetFindState() {
        searchJob?.cancel()
        _findState.value = FindUiState.Idle
    }

    fun clearSearchAndReset(audioPath: String? = null, reason: String = "user_clear") {
        transcribeJob?.cancel()
        searchJob?.cancel()
        val opId = activeFindOpId
        if (!opId.isNullOrBlank()) {
            logger.logStage(
                operationId = opId,
                flow = OperationFlow.FIND,
                stage = OperationStage.CLEAR_RESET,
                status = OperationStatus.CANCELLED,
                detail = "reason=$reason"
            )
        }
        activeFindOpId = null
        _transcriptionState.value = TranscriptionUiState.Idle
        _findState.value = FindUiState.Idle

        if (!audioPath.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { File(audioPath).delete() }
            }
        }
    }

    fun searchItems(query: String) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) {
            _findState.value = FindUiState.Idle
            return
        }

        searchJob?.cancel()
        val opId = ensureFindOperationId()

        val currentItems = (itemsState.value as? ItemsUiState.Success)?.items.orEmpty()
        val activeOnly = currentItems.filter { !it.archived }
        if (activeOnly.isEmpty()) {
            logger.logStage(
                operationId = opId,
                flow = OperationFlow.FIND,
                stage = OperationStage.LOCAL_SEARCH,
                status = OperationStatus.SUCCESS,
                detail = "activeItems=0"
            )
            _findState.value = FindUiState.NoMatch(cleaned, opId)
            activeFindOpId = null
            return
        }

        searchJob = viewModelScope.launch {
            _findState.value = FindUiState.Matching(cleaned, opId)
            val localStart = System.currentTimeMillis()
            val localTop = repository.findBestMatches(cleaned, activeOnly).firstOrNull()
            logger.logStage(
                operationId = opId,
                flow = OperationFlow.FIND,
                stage = OperationStage.LOCAL_SEARCH,
                status = OperationStatus.SUCCESS,
                durationMs = System.currentTimeMillis() - localStart,
                detail = "localHit=${localTop != null}"
            )

            val geminiResult = intelligence.findSemanticMatch(
                query = cleaned,
                candidates = activeOnly,
                operationId = opId
            )

            geminiResult.onSuccess { match ->
                val matchedId = match.matchedItemId
                when {
                    !matchedId.isNullOrBlank() -> {
                        logger.logStage(opId, OperationFlow.FIND, OperationStage.FLOW_COMPLETE, OperationStatus.SUCCESS, detail = "source=gemini")
                        _findState.value = FindUiState.MatchFound(matchedId, match.reason, opId)
                    }
                    localTop != null -> {
                        logger.logStage(opId, OperationFlow.FIND, OperationStage.FLOW_COMPLETE, OperationStatus.FALLBACK, detail = "source=local")
                        _findState.value = FindUiState.MatchFound(localTop.id, "", opId)
                    }
                    else -> {
                        logger.logStage(opId, OperationFlow.FIND, OperationStage.FLOW_COMPLETE, OperationStatus.SUCCESS, detail = "matched=false")
                        _findState.value = FindUiState.NoMatch(cleaned, opId)
                    }
                }
            }.onFailure { err ->
                if (localTop != null) {
                    logger.logStage(opId, OperationFlow.FIND, OperationStage.FLOW_COMPLETE, OperationStatus.FALLBACK, error = err, detail = "source=local_after_ai_failure")
                    _findState.value = FindUiState.MatchFound(localTop.id, "", opId)
                } else {
                    logger.logStage(opId, OperationFlow.FIND, OperationStage.FLOW_COMPLETE, OperationStatus.ERROR, error = err)
                    _findState.value = FindUiState.Error(
                        message = err.localizedMessage ?: "Search could not finish. Clear and try again.",
                        operationId = opId
                    )
                }
            }
            activeFindOpId = null
        }
    }

    fun clearMutationError() {
        _mutationError.value = null
    }

    fun saveItem(
        title: String,
        locationDescription: String,
        transcript: String,
        photoPath: String,
        audioPath: String?,
        indexedData: MultimodalItemIndex?,
        existingItemToUpdate: CloudSavedItem? = null,
        onSaved: (String) -> Unit
    ) {
        saveJob?.cancel()
        val opId = ensureSaveOperationId()
        val flow = if (existingItemToUpdate != null) OperationFlow.RELOCATE else OperationFlow.SAVE
        val saveStartMs = System.currentTimeMillis()

        saveJob = viewModelScope.launch {
            _isSaving.value = true
            _mutationError.value = null

            val canonical = indexedData?.canonicalName?.takeIf { it.isNotBlank() } ?: title.trim()
            val display = indexedData?.displayName?.takeIf { it.isNotBlank() } ?: title.trim()
            val aliases = indexedData?.multilingualAliases.orEmpty()
            val visual = indexedData?.visualSignature.orEmpty()
            val language = indexedData?.detectedLanguage ?: "mixed"
            val locSummary = indexedData?.locationSummary?.takeIf { it.isNotBlank() } ?: locationDescription.trim()

            val result = if (existingItemToUpdate != null) {
                repository.relocateOrUpdateExistingItem(
                    userId = currentUserId,
                    existingItem = existingItemToUpdate,
                    title = title,
                    canonicalName = canonical,
                    displayName = display,
                    multilingualAliases = aliases,
                    visualSignature = visual,
                    detectedLanguage = language,
                    locationSummary = locSummary,
                    locationDescription = locationDescription,
                    transcript = transcript,
                    photoPath = photoPath,
                    audioPath = audioPath,
                    operationId = opId
                )
            } else {
                repository.addItem(
                    userId = currentUserId,
                    title = title,
                    canonicalName = canonical,
                    displayName = display,
                    multilingualAliases = aliases,
                    visualSignature = visual,
                    detectedLanguage = language,
                    locationSummary = locSummary,
                    locationDescription = locationDescription,
                    transcript = transcript,
                    photoPath = photoPath,
                    audioPath = audioPath,
                    operationId = opId
                )
            }

            _isSaving.value = false
            result.onSuccess { itemId ->
                logger.logStage(
                    operationId = opId,
                    flow = flow,
                    stage = OperationStage.FLOW_COMPLETE,
                    status = OperationStatus.SUCCESS,
                    durationMs = System.currentTimeMillis() - saveStartMs,
                    detail = "itemId=$itemId"
                )
                activeSaveOpId = null
                onSaved(itemId)
            }.onFailure { error ->
                logger.logStage(
                    operationId = opId,
                    flow = flow,
                    stage = OperationStage.FLOW_COMPLETE,
                    status = OperationStatus.ERROR,
                    durationMs = System.currentTimeMillis() - saveStartMs,
                    error = error
                )
                _mutationError.value = MutationErrorInfo(
                    message = "Not saved. Clear and try again.",
                    operationId = opId
                )
            }
        }
    }

    fun archiveItem(itemId: String, archived: Boolean) {
        val opId = logger.startOperation(OperationFlow.ARCHIVE, OperationStage.ARCHIVE_ITEM, detail = "itemId=$itemId")
        viewModelScope.launch {
            _mutationError.value = null
            repository.setArchived(currentUserId, itemId, archived, operationId = opId).onFailure {
                _mutationError.value = MutationErrorInfo(
                    message = "Not updated. Clear and try again.",
                    operationId = opId
                )
            }
        }
    }

    fun deleteItemPermanently(item: CloudSavedItem) {
        val opId = logger.startOperation(OperationFlow.DELETE, OperationStage.DELETE_ITEM, detail = "itemId=${item.id}")
        viewModelScope.launch {
            _mutationError.value = null
            repository.deleteItem(currentUserId, item, operationId = opId).onFailure {
                _mutationError.value = MutationErrorInfo(
                    message = "Not deleted. Clear and try again.",
                    operationId = opId
                )
            }
        }
    }

    private companion object {
        const val TAG = "YaadRakhoVM"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
