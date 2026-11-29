package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.telemetry.OperationFlow
import com.example.telemetry.OperationLogger
import com.example.telemetry.OperationStage
import com.example.telemetry.OperationStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

class FirestoreItemRepository(
    private val db: FirebaseFirestore,
    private val storageHelper: CloudStorageHelper = CloudStorageHelper(),
    private val auth: FirebaseAuth = Firebase.auth,
    private val logger: OperationLogger? = null
) {
    constructor(context: Context) : this(
        db = FirestoreProvider.getDatabase(context),
        logger = OperationLogger.forAndroid(context)
    )

    private val backgroundUploadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeItems(userId: String): Flow<List<CloudSavedItem>> = flow {
        require(userId.isNotBlank()) { "Authenticated userId must not be blank." }
        val path = "users/$userId/items"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("items")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudSavedItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeItem(userId: String, itemId: String): Flow<CloudSavedItem?> = flow {
        require(userId.isNotBlank()) { "Authenticated userId must not be blank." }
        require(itemId.isNotBlank()) { "Item ID must not be blank." }
        val docRef = db.collection("users").document(userId).collection("items").document(itemId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            CloudSavedItem::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun addItem(
        userId: String,
        title: String,
        canonicalName: String,
        displayName: String,
        multilingualAliases: List<String>,
        visualSignature: String,
        detectedLanguage: String,
        locationSummary: String,
        locationDescription: String,
        transcript: String,
        photoPath: String,
        audioPath: String?,
        operationId: String? = null
    ): Result<String> {
        var docPath = "users/$userId/items"
        val startMs = System.currentTimeMillis()
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }

            val cleanTitle = title.trim().ifEmpty { displayName.trim() }.ifEmpty { "Saved Item" }.take(120)
            val cleanCanonical = canonicalName.trim().ifEmpty { cleanTitle }.take(120)
            val cleanDisplay = displayName.trim().ifEmpty { cleanTitle }.take(120)
            val cleanAliases = (multilingualAliases + cleanCanonical + cleanDisplay + cleanTitle)
                .map { it.trim().take(100) }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .take(60)
            val cleanVisual = visualSignature.trim().take(500)
            val cleanLang = detectedLanguage.trim().lowercase()
                .takeIf { it in ALLOWED_LANGUAGES } ?: "mixed"
            val cleanLocationSummary = locationSummary.trim()
                .ifEmpty { locationDescription.trim() }
                .ifEmpty { "Location not specified" }
                .take(500)
            val cleanLocation = locationDescription.trim()
                .ifEmpty { cleanLocationSummary }
                .take(500)
            val cleanTranscript = transcript.trim().take(2000)
            val cleanPhotoPath = photoPath.trim().take(500)
            require(cleanPhotoPath.isNotEmpty()) { "Photo path must not be empty." }
            val cleanAudioPath = audioPath?.trim()?.takeIf { it.isNotEmpty() }?.take(500)

            val docRef = db.collection("users").document(uid).collection("items").document()
            docPath = docRef.path

            val rawPayload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "canonicalName" to cleanCanonical,
                "displayName" to cleanDisplay,
                "multilingualAliases" to cleanAliases,
                "visualSignature" to cleanVisual,
                "detectedLanguage" to cleanLang,
                "locationSummary" to cleanLocationSummary,
                "locationDescription" to cleanLocation,
                "transcript" to cleanTranscript,
                "photoPath" to cleanPhotoPath,
                "audioPath" to cleanAudioPath,
                "archived" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val payload = rawPayload.filterValues { it != null }.mapValues { it.value!! }

            val task = docRef.set(payload)
            val completedOnline = withTimeoutOrNull(OFFLINE_WRITE_WAIT_MS) {
                task.await()
                true
            } ?: false
            if (!completedOnline) {
                Log.i(TAG, "Item ${docRef.id} queued in Firestore offline cache for sync.")
            }

            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.SAVE,
                    stage = OperationStage.FIRESTORE_SAVE,
                    status = OperationStatus.SUCCESS,
                    durationMs = System.currentTimeMillis() - startMs,
                    detail = "itemId=${docRef.id} syncedOnline=$completedOnline"
                )
            }

            scheduleBackgroundMediaUpload(
                docRef = docRef,
                userId = uid,
                itemId = docRef.id,
                photoPath = cleanPhotoPath,
                audioPath = cleanAudioPath,
                flow = OperationFlow.SAVE,
                operationId = operationId
            )

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.SAVE,
                    stage = OperationStage.FIRESTORE_SAVE,
                    status = OperationStatus.ERROR,
                    durationMs = System.currentTimeMillis() - startMs,
                    error = e,
                    detail = "path=$docPath"
                )
            }
            Result.failure(e)
        }
    }

    suspend fun relocateOrUpdateExistingItem(
        userId: String,
        existingItem: CloudSavedItem,
        title: String,
        canonicalName: String,
        displayName: String,
        multilingualAliases: List<String>,
        visualSignature: String,
        detectedLanguage: String,
        locationSummary: String,
        locationDescription: String,
        transcript: String,
        photoPath: String,
        audioPath: String?,
        operationId: String? = null
    ): Result<String> {
        var docPath = "users/$userId/items/${existingItem.id}"
        val startMs = System.currentTimeMillis()
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(existingItem.id.isNotBlank()) { "Existing item ID must not be blank." }

            val cleanTitle = title.trim().ifEmpty { displayName.trim() }.ifEmpty { existingItem.title }.take(120)
            val cleanCanonical = canonicalName.trim().ifEmpty { cleanTitle }.take(120)
            val cleanDisplay = displayName.trim().ifEmpty { cleanTitle }.take(120)
            val cleanAliases = (multilingualAliases + existingItem.multilingualAliases + cleanCanonical + cleanDisplay + cleanTitle)
                .map { it.trim().take(100) }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .take(60)
            val cleanVisual = visualSignature.trim().ifEmpty { existingItem.visualSignature }.take(500)
            val cleanLang = detectedLanguage.trim().lowercase()
                .takeIf { it in ALLOWED_LANGUAGES } ?: "mixed"
            val cleanLocationSummary = locationSummary.trim()
                .ifEmpty { locationDescription.trim() }
                .ifEmpty { "Location not specified" }
                .take(500)
            val cleanLocation = locationDescription.trim()
                .ifEmpty { cleanLocationSummary }
                .take(500)
            val cleanTranscript = transcript.trim().take(2000)
            val cleanPhotoPath = photoPath.trim().take(500)
            require(cleanPhotoPath.isNotEmpty()) { "Photo path must not be empty." }
            val cleanAudioPath = audioPath?.trim()?.takeIf { it.isNotEmpty() }?.take(500)

            val docRef = db.collection("users").document(uid).collection("items").document(existingItem.id)
            docPath = docRef.path

            val rawUpdates = mapOf(
                "title" to cleanTitle,
                "canonicalName" to cleanCanonical,
                "displayName" to cleanDisplay,
                "multilingualAliases" to cleanAliases,
                "visualSignature" to cleanVisual,
                "detectedLanguage" to cleanLang,
                "locationSummary" to cleanLocationSummary,
                "locationDescription" to cleanLocation,
                "transcript" to cleanTranscript,
                "photoPath" to cleanPhotoPath,
                "photoUrl" to existingItem.photoUrl,
                "audioPath" to cleanAudioPath,
                "audioUrl" to existingItem.audioUrl,
                "archived" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val updates = rawUpdates.filterValues { it != null }.mapValues { it.value!! }

            val task = docRef.update(updates)
            val completedOnline = withTimeoutOrNull(OFFLINE_WRITE_WAIT_MS) {
                task.await()
                true
            } ?: false

            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.RELOCATE,
                    stage = OperationStage.FIRESTORE_SAVE,
                    status = OperationStatus.SUCCESS,
                    durationMs = System.currentTimeMillis() - startMs,
                    detail = "itemId=${existingItem.id} syncedOnline=$completedOnline"
                )
            }

            if (existingItem.photoPath != cleanPhotoPath ||
                (existingItem.audioPath != null && existingItem.audioPath != cleanAudioPath)
            ) {
                withContext(Dispatchers.IO) {
                    if (existingItem.photoPath != cleanPhotoPath) {
                        runCatching { File(existingItem.photoPath).delete() }
                    }
                    if (existingItem.audioPath != null && existingItem.audioPath != cleanAudioPath) {
                        runCatching { File(existingItem.audioPath).delete() }
                    }
                }
            }

            scheduleBackgroundMediaUpload(
                docRef = docRef,
                userId = uid,
                itemId = existingItem.id,
                photoPath = cleanPhotoPath,
                audioPath = cleanAudioPath,
                flow = OperationFlow.RELOCATE,
                operationId = operationId
            )

            Result.success(existingItem.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.RELOCATE,
                    stage = OperationStage.FIRESTORE_SAVE,
                    status = OperationStatus.ERROR,
                    durationMs = System.currentTimeMillis() - startMs,
                    error = e,
                    detail = "path=$docPath"
                )
            }
            Result.failure(e)
        }
    }

    private fun scheduleBackgroundMediaUpload(
        docRef: DocumentReference,
        userId: String,
        itemId: String,
        photoPath: String,
        audioPath: String?,
        flow: OperationFlow,
        operationId: String?
    ) {
        backgroundUploadScope.launch {
            val uploadStart = System.currentTimeMillis()
            try {
                val uploaded = storageHelper.uploadItemMedia(
                    userId = userId,
                    itemId = itemId,
                    photoPath = photoPath,
                    audioPath = audioPath
                )
                val urlUpdates = buildMap<String, Any> {
                    uploaded.photoUrl?.take(1000)?.let { put("photoUrl", it) }
                    uploaded.audioUrl?.take(1000)?.let { put("audioUrl", it) }
                    if (isNotEmpty()) {
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                }
                if (urlUpdates.isNotEmpty()) {
                    withTimeoutOrNull(OFFLINE_WRITE_WAIT_MS) {
                        docRef.update(urlUpdates).await()
                    }
                }
                if (operationId != null) {
                    val status = if (uploaded.warning == null) OperationStatus.SUCCESS else OperationStatus.FALLBACK
                    logger?.logStage(
                        operationId = operationId,
                        flow = flow,
                        stage = OperationStage.STORAGE_UPLOAD,
                        status = status,
                        durationMs = System.currentTimeMillis() - uploadStart,
                        errorMessage = uploaded.warning,
                        detail = "itemId=$itemId photoUploaded=${uploaded.photoUrl != null} audioUploaded=${uploaded.audioUrl != null}"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Background storage upload skipped for $itemId", e)
                if (operationId != null) {
                    logger?.logStage(
                        operationId = operationId,
                        flow = flow,
                        stage = OperationStage.STORAGE_UPLOAD,
                        status = OperationStatus.FALLBACK,
                        durationMs = System.currentTimeMillis() - uploadStart,
                        error = e,
                        detail = "itemId=$itemId usingLocalCache=true"
                    )
                }
            }
        }
    }

    suspend fun setArchived(
        userId: String,
        itemId: String,
        archived: Boolean,
        operationId: String? = null
    ): Result<Unit> {
        var docPath = "users/$userId/items/$itemId"
        val startMs = System.currentTimeMillis()
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(itemId.isNotBlank()) { "Item ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("items").document(itemId)
            docPath = docRef.path
            val task = docRef.update(
                mapOf(
                    "archived" to archived,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            withTimeoutOrNull(OFFLINE_WRITE_WAIT_MS) {
                task.await()
            }
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.ARCHIVE,
                    stage = OperationStage.ARCHIVE_ITEM,
                    status = OperationStatus.SUCCESS,
                    durationMs = System.currentTimeMillis() - startMs,
                    detail = "itemId=$itemId archived=$archived"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.ARCHIVE,
                    stage = OperationStage.ARCHIVE_ITEM,
                    status = OperationStatus.ERROR,
                    durationMs = System.currentTimeMillis() - startMs,
                    error = e
                )
            }
            Result.failure(e)
        }
    }

    suspend fun deleteItem(
        userId: String,
        item: CloudSavedItem,
        operationId: String? = null
    ): Result<Unit> {
        var docPath = "users/$userId/items/${item.id}"
        val startMs = System.currentTimeMillis()
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(item.id.isNotBlank()) { "Item ID must not be blank." }
            val docRef = db.collection("users").document(uid).collection("items").document(item.id)
            docPath = docRef.path
            val task = docRef.delete()
            withTimeoutOrNull(OFFLINE_WRITE_WAIT_MS) {
                task.await()
            }
            backgroundUploadScope.launch {
                storageHelper.deleteItemMedia(uid, item.id)
            }
            withContext(Dispatchers.IO) {
                runCatching { File(item.photoPath).delete() }
                item.audioPath?.let { path -> runCatching { File(path).delete() } }
            }
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.DELETE,
                    stage = OperationStage.DELETE_ITEM,
                    status = OperationStatus.SUCCESS,
                    durationMs = System.currentTimeMillis() - startMs,
                    detail = "itemId=${item.id}"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            if (operationId != null) {
                logger?.logStage(
                    operationId = operationId,
                    flow = OperationFlow.DELETE,
                    stage = OperationStage.DELETE_ITEM,
                    status = OperationStatus.ERROR,
                    durationMs = System.currentTimeMillis() - startMs,
                    error = e
                )
            }
            Result.failure(e)
        }
    }

    fun findBestMatches(query: String, candidates: List<CloudSavedItem>): List<CloudSavedItem> =
        Companion.findBestMatches(query, candidates)

    companion object {
        private const val TAG = "FirestoreItemRepo"
        private const val OFFLINE_WRITE_WAIT_MS = 4_000L
        private val ALLOWED_LANGUAGES = setOf("en", "hi", "mr", "mixed")

        fun findBestMatches(query: String, candidates: List<CloudSavedItem>): List<CloudSavedItem> {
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
                    val canonicalLower = item.canonicalName.lowercase()
                    val displayLower = item.displayName.lowercase()
                    val aliasesLower = item.multilingualAliases.map { it.lowercase() }
                    val aliasesText = aliasesLower.joinToString(" ")
                    val visualLower = item.visualSignature.lowercase()
                    val locationLower = "${item.locationDescription} ${item.locationSummary}".lowercase()
                    val transcriptLower = item.transcript.lowercase()
                    val combined = "$titleLower $canonicalLower $displayLower $aliasesText $visualLower $locationLower $transcriptLower"

                    var score = 0
                    if (titleLower == normalizedQuery || canonicalLower == normalizedQuery || displayLower == normalizedQuery) {
                        score += 220
                    }
                    if (aliasesLower.any { it == normalizedQuery }) score += 200
                    if (titleLower.contains(normalizedQuery) || canonicalLower.contains(normalizedQuery) || displayLower.contains(normalizedQuery)) {
                        score += 130
                    }
                    if (aliasesLower.any { it.contains(normalizedQuery) || normalizedQuery.contains(it) }) score += 110
                    if (combined.contains(normalizedQuery)) score += 80

                    for (token in queryTokens) {
                        if (titleLower.contains(token) || canonicalLower.contains(token) || displayLower.contains(token)) score += 55
                        if (aliasesLower.any { it.contains(token) }) score += 45
                        if (visualLower.contains(token)) score += 30
                        if (locationLower.contains(token)) score += 30
                        if (transcriptLower.contains(token)) score += 25
                    }

                    for (syn in expandedTokens) {
                        if (titleLower.contains(syn) || canonicalLower.contains(syn) || aliasesLower.any { it.contains(syn) }) {
                            score += 35
                        } else if (combined.contains(syn)) {
                            score += 15
                        }
                    }

                    if (score > 0) item to score else null
                }
                .sortedByDescending { it.second }
                .map { it.first }
        }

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
            listOf("pickle", "achar", "loncha", "barni", "अचार", "बरनी", "लोणचे", "बरणी"),
            listOf("passport", "aadhar", "aadhaar", "card", "पासपोर्ट", "आधार", "कार्ड"),
            listOf("hearing", "aid", "कान की मशीन", "मशीन")
        )
    }
}
