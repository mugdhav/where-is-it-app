package com.example.data.cloud

import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.File

data class UploadedMediaUrls(
    val photoUrl: String? = null,
    val audioUrl: String? = null,
    val warning: String? = null
)

class CloudStorageHelper {

    private val storage by lazy { Firebase.storage }

    suspend fun uploadItemMedia(
        userId: String,
        itemId: String,
        photoPath: String,
        audioPath: String?
    ): UploadedMediaUrls {
        var uploadedPhotoUrl: String? = null
        var uploadedAudioUrl: String? = null
        var warningMessage: String? = null

        val photoFile = File(photoPath)
        if (photoFile.exists() && photoFile.length() > 0L) {
            try {
                uploadedPhotoUrl = withTimeout(UPLOAD_TIMEOUT_MS) {
                    val photoRef = storage.reference
                        .child("users")
                        .child(userId)
                        .child("items")
                        .child(itemId)
                        .child("photo.jpg")
                    val metadata = storageMetadata { contentType = "image/jpeg" }
                    photoRef.putFile(Uri.fromFile(photoFile), metadata).await()
                    photoRef.downloadUrl.await().toString()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cloud Storage photo upload skipped/failed; using local cache", e)
                warningMessage = e.localizedMessage
            }
        }

        val audioFile = audioPath?.let(::File)
        if (audioFile != null && audioFile.exists() && audioFile.length() > 0L) {
            try {
                uploadedAudioUrl = withTimeout(UPLOAD_TIMEOUT_MS) {
                    val audioRef = storage.reference
                        .child("users")
                        .child(userId)
                        .child("items")
                        .child(itemId)
                        .child("voice.m4a")
                    val metadata = storageMetadata { contentType = "audio/mp4" }
                    audioRef.putFile(Uri.fromFile(audioFile), metadata).await()
                    audioRef.downloadUrl.await().toString()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cloud Storage audio upload skipped/failed; using local cache", e)
                if (warningMessage == null) warningMessage = e.localizedMessage
            }
        }

        return UploadedMediaUrls(
            photoUrl = uploadedPhotoUrl,
            audioUrl = uploadedAudioUrl,
            warning = warningMessage
        )
    }

    suspend fun deleteItemMedia(userId: String, itemId: String) {
        val baseRef = storage.reference
            .child("users")
            .child(userId)
            .child("items")
            .child(itemId)
        try {
            withTimeout(DELETE_TIMEOUT_MS) {
                runCatching { baseRef.child("photo.jpg").delete().await() }
                runCatching { baseRef.child("voice.m4a").delete().await() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Cloud Storage delete skipped for $itemId", e)
        }
    }

    private companion object {
        const val TAG = "CloudStorageHelper"
        const val UPLOAD_TIMEOUT_MS = 12_000L
        const val DELETE_TIMEOUT_MS = 6_000L
    }
}
