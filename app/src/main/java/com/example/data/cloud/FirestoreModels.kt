package com.example.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudSavedItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val canonicalName: String = "",
    val displayName: String = "",
    val multilingualAliases: List<String> = emptyList(),
    val visualSignature: String = "",
    val detectedLanguage: String = "mixed",
    val locationSummary: String = "",
    val locationDescription: String = "",
    val transcript: String = "",
    val photoPath: String = "",
    val photoUrl: String? = null,
    val audioPath: String? = null,
    val audioUrl: String? = null,
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
