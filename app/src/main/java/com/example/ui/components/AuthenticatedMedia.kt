package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.data.cloud.CloudSavedItem
import com.example.data.cloud.CloudStorageHelper
import java.io.File

@Composable
fun rememberAuthenticatedItemPhoto(
    item: CloudSavedItem,
    storageHelper: CloudStorageHelper = remember { CloudStorageHelper() }
): File? {
    val context = LocalContext.current
    var resolvedFile by remember(item.id, item.photoPath) {
        mutableStateOf(
            item.photoPath
                .takeIf { it.isNotBlank() }
                ?.let(::File)
                ?.takeIf { it.exists() && it.length() > 0L }
                ?: CloudStorageHelper.cachedPhotoFileIfExists(context, item.id)
        )
    }

    LaunchedEffect(item.id, item.userId, item.photoPath) {
        if (resolvedFile == null) {
            resolvedFile = storageHelper.resolvePhotoFile(context, item)
        }
    }

    return resolvedFile
}
