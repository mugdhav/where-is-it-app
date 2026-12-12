package com.example.data.cloud

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

data class UploadedMediaResult(
    val photoUploaded: Boolean = false,
    val audioUploaded: Boolean = false,
    val warning: String? = null
)

class CloudStorageHelper(
    private val auth: FirebaseAuth = Firebase.auth
) {

    private val storage by lazy { Firebase.storage }

    suspend fun uploadItemMedia(
        userId: String,
        itemId: String,
        photoPath: String,
        audioPath: String?
    ): UploadedMediaResult {
        if (userId.isBlank() || itemId.isBlank() || auth.currentUser?.uid != userId) {
            return UploadedMediaResult(warning = "Authenticated owner mismatch; upload skipped.")
        }

        var photoUploaded = false
        var audioUploaded = false
        var warningMessage: String? = null

        val photoFile = File(photoPath)
        if (photoFile.exists() && photoFile.length() in 1L..MAX_PHOTO_BYTES) {
            try {
                withTimeout(UPLOAD_TIMEOUT_MS) {
                    val photoRef = storage.reference.child(photoObjectPath(userId, itemId))
                    val metadata = storageMetadata { contentType = PHOTO_MIME_TYPE }
                    photoRef.putFile(Uri.fromFile(photoFile), metadata).await()
                }
                photoUploaded = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cloud Storage photo upload skipped/failed; using local cache", e)
                warningMessage = e.localizedMessage
            }
        } else if (photoFile.exists() && photoFile.length() > MAX_PHOTO_BYTES) {
            warningMessage = "Photo exceeds 5 MB upload limit."
            Log.w(TAG, warningMessage)
        }

        val audioFile = audioPath?.let(::File)
        if (audioFile != null && audioFile.exists() && audioFile.length() in 1L..MAX_AUDIO_BYTES) {
            try {
                withTimeout(UPLOAD_TIMEOUT_MS) {
                    val audioRef = storage.reference.child(audioObjectPath(userId, itemId))
                    val metadata = storageMetadata { contentType = AUDIO_MIME_TYPE }
                    audioRef.putFile(Uri.fromFile(audioFile), metadata).await()
                }
                audioUploaded = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cloud Storage audio upload skipped/failed; using local cache", e)
                if (warningMessage == null) warningMessage = e.localizedMessage
            }
        } else if (audioFile != null && audioFile.exists() && audioFile.length() > MAX_AUDIO_BYTES) {
            val sizeMsg = "Voice note exceeds 10 MB upload limit."
            if (warningMessage == null) warningMessage = sizeMsg
            Log.w(TAG, sizeMsg)
        }

        return UploadedMediaResult(
            photoUploaded = photoUploaded,
            audioUploaded = audioUploaded,
            warning = warningMessage
        )
    }

    suspend fun resolvePhotoFile(context: Context, item: CloudSavedItem): File? {
        val localFile = item.photoPath.takeIf { it.isNotBlank() }?.let(::File)
        if (localFile != null && localFile.exists() && localFile.length() > 0L) {
            return localFile
        }
        val cached = cachedPhotoFileIfExists(context, item.id)
        if (cached != null) return cached

        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || item.userId.isBlank() || item.id.isBlank() || currentUid != item.userId) {
            return null
        }

        return downloadAuthenticatedFile(
            context = context,
            objectPath = photoObjectPath(item.userId, item.id),
            itemId = item.id,
            fileName = PHOTO_FILE_NAME
        )
    }

    suspend fun resolveAudioFile(context: Context, item: CloudSavedItem): File? {
        val localFile = item.audioPath?.takeIf { it.isNotBlank() }?.let(::File)
        if (localFile != null && localFile.exists() && localFile.length() > 0L) {
            return localFile
        }
        // Skip remote lookup if no voice note was ever recorded for this item.
        if (item.audioPath.isNullOrBlank() && item.audioUrl.isNullOrBlank()) {
            return null
        }
        val cached = cachedAudioFileIfExists(context, item.id)
        if (cached != null) return cached

        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || item.userId.isBlank() || item.id.isBlank() || currentUid != item.userId) {
            return null
        }

        return downloadAuthenticatedFile(
            context = context,
            objectPath = audioObjectPath(item.userId, item.id),
            itemId = item.id,
            fileName = AUDIO_FILE_NAME
        )
    }

    private suspend fun downloadAuthenticatedFile(
        context: Context,
        objectPath: String,
        itemId: String,
        fileName: String
    ): File? = withContext(Dispatchers.IO) {
        val targetDir = cachedMediaDir(context, itemId)
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        val finalFile = File(targetDir, fileName)
        if (finalFile.exists() && finalFile.length() > 0L) {
            return@withContext finalFile
        }
        val tempFile = File(targetDir, "$fileName.tmp")
        try {
            withTimeout(DOWNLOAD_TIMEOUT_MS) {
                storage.reference.child(objectPath).getFile(tempFile).await()
            }
            if (tempFile.exists() && tempFile.length() > 0L) {
                if (finalFile.exists()) finalFile.delete()
                if (tempFile.renameTo(finalFile)) {
                    finalFile
                } else {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                    finalFile
                }
            } else {
                tempFile.delete()
                null
            }
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            Log.w(TAG, "Authenticated Storage download failed for $objectPath", e)
            null
        }
    }

    suspend fun deleteItemMedia(userId: String, itemId: String) {
        if (userId.isBlank() || itemId.isBlank() || auth.currentUser?.uid != userId) return
        try {
            withTimeout(DELETE_TIMEOUT_MS) {
                runCatching { storage.reference.child(photoObjectPath(userId, itemId)).delete().await() }
                runCatching { storage.reference.child(audioObjectPath(userId, itemId)).delete().await() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cloud Storage delete skipped for $itemId", e)
        }
    }

    companion object {
        private const val TAG = "CloudStorageHelper"
        private const val UPLOAD_TIMEOUT_MS = 12_000L
        private const val DOWNLOAD_TIMEOUT_MS = 12_000L
        private const val DELETE_TIMEOUT_MS = 6_000L

        const val PHOTO_FILE_NAME = "photo.jpg"
        const val AUDIO_FILE_NAME = "voice.m4a"
        const val PHOTO_MIME_TYPE = "image/jpeg"
        const val AUDIO_MIME_TYPE = "audio/mp4"
        const val MAX_PHOTO_BYTES = 5L * 1024 * 1024
        const val MAX_AUDIO_BYTES = 10L * 1024 * 1024

        fun photoObjectPath(userId: String, itemId: String): String =
            "users/$userId/items/$itemId/$PHOTO_FILE_NAME"

        fun audioObjectPath(userId: String, itemId: String): String =
            "users/$userId/items/$itemId/$AUDIO_FILE_NAME"

        fun cachedMediaDir(context: Context, itemId: String): File =
            File(File(context.cacheDir, "cloud_media"), itemId)

        fun cachedPhotoFileIfExists(context: Context, itemId: String): File? {
            if (itemId.isBlank()) return null
            return File(cachedMediaDir(context, itemId), PHOTO_FILE_NAME)
                .takeIf { it.exists() && it.length() > 0L }
        }

        fun cachedAudioFileIfExists(context: Context, itemId: String): File? {
            if (itemId.isBlank()) return null
            return File(cachedMediaDir(context, itemId), AUDIO_FILE_NAME)
                .takeIf { it.exists() && it.length() > 0L }
        }

        fun clearCachedMedia(context: Context, itemId: String) {
            if (itemId.isBlank()) return
            runCatching { cachedMediaDir(context, itemId).deleteRecursively() }
        }
    }
}
