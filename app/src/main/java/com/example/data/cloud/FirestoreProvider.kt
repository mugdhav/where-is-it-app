package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

object FirestoreProvider {
    private const val TAG = "FirestoreProvider"
    private val configuredDatabases = mutableSetOf<String>()

    fun getDatabase(context: Context): FirebaseFirestore {
        val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
        return getDatabase(databaseId)
    }

    fun getDatabase(databaseId: String): FirebaseFirestore {
        require(databaseId.isNotBlank()) { "firestore_database_id must not be blank." }
        val db = FirebaseFirestore.getInstance(databaseId)
        synchronized(configuredDatabases) {
            if (configuredDatabases.add(databaseId)) {
                runCatching {
                    val settings = firestoreSettings {
                        setLocalCacheSettings(
                            persistentCacheSettings {
                                setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                            }
                        )
                    }
                    db.firestoreSettings = settings
                    Log.d(TAG, "Offline persistent cache enabled for Firestore database $databaseId")
                }.onFailure { err ->
                    Log.w(TAG, "Firestore settings already initialized for $databaseId: ${err.message}")
                }
            }
        }
        return db
    }
}
