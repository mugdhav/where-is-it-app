package com.example.ui.screens

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.cloud.CloudSavedItem
import com.example.data.cloud.CloudStorageHelper
import com.example.media.VoicePlayerManager
import com.example.ui.components.YaadRakhoButton
import com.example.ui.components.YaadRakhoOutlinedButton
import com.example.ui.components.YaadRakhoScreenHeader
import com.example.ui.components.rememberAuthenticatedItemPhoto
import kotlinx.coroutines.launch
import com.example.ui.theme.CrispBorder
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.DeepCrimson
import com.example.ui.theme.DeepGreen
import com.example.ui.theme.DeepGreenLight
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmOffWhite
import com.google.firebase.Timestamp
import java.io.File

@Composable
fun ResultScreen(
    item: CloudSavedItem?,
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storageHelper = remember { CloudStorageHelper() }
    val playerManager = remember { VoicePlayerManager() }
    var isPlaying by remember { mutableStateOf(false) }
    var resolvedAudioFile by remember(item?.id, item?.audioPath) { mutableStateOf<File?>(null) }
    var audioMissingOrFailed by remember { mutableStateOf(false) }

    fun playVoiceFile(audioFile: File?) {
        if (audioFile == null || !audioFile.exists() || audioFile.length() <= 0L) {
            audioMissingOrFailed = true
            isPlaying = false
            return
        }
        audioMissingOrFailed = false
        playerManager.play(
            audioPath = audioFile.absolutePath,
            onStarted = { isPlaying = true },
            onCompleted = { isPlaying = false },
            onError = {
                isPlaying = false
                audioMissingOrFailed = true
            }
        )
    }

    LaunchedEffect(item?.id, item?.audioPath, item?.userId) {
        if (item != null) {
            val file = storageHelper.resolveAudioFile(context, item)
            resolvedAudioFile = file
            if (file != null) {
                playVoiceFile(file)
            } else {
                audioMissingOrFailed = true
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            playerManager.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(WarmOffWhite)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            YaadRakhoScreenHeader(
                title = stringResource(R.string.result_screen_title),
                onBack = {
                    playerManager.stop()
                    onBack()
                },
                backTestTag = "result_back_button"
            )

            if (item == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = DeepBlue,
                        modifier = Modifier.size(56.dp),
                        strokeWidth = 5.dp
                    )
                }
            } else {
                val imageFile = rememberAuthenticatedItemPhoto(item = item, storageHelper = storageHelper)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AsyncImage(
                        model = imageFile ?: File(item.photoPath),
                        contentDescription = item.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 360.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .border(3.dp, CrispBorder, RoundedCornerShape(24.dp)),
                        contentScale = ContentScale.Crop
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
                        border = BorderStroke(2.5.dp, CrispBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.headlineLarge,
                                color = DarkCharcoal
                            )

                            if (item.canonicalName.isNotBlank() &&
                                !item.canonicalName.equals(item.title, ignoreCase = true)
                            ) {
                                Text(
                                    text = item.canonicalName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = DeepBlue
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(DeepGreenLight)
                                    .padding(16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = DeepGreen,
                                    modifier = Modifier.size(34.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.result_location_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = DeepGreen
                                    )
                                    Text(
                                        text = item.locationDescription,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = DarkCharcoal
                                    )
                                }
                            }

                            if (item.visualSignature.isNotBlank()) {
                                Text(
                                    text = stringResource(R.string.label_visual_clue, item.visualSignature),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (item.transcript.isNotBlank() &&
                                !item.transcript.equals(item.locationDescription, ignoreCase = true)
                            ) {
                                Text(
                                    text = "\"${item.transcript}\"",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            val displayTimestamp = item.updatedAt ?: item.createdAt ?: Timestamp.now()
                            val formattedDate = remember(displayTimestamp) {
                                DateFormat.getMediumDateFormat(context).format(displayTimestamp.toDate())
                            }
                            Text(
                                text = formattedDate,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (audioMissingOrFailed) {
                        Text(
                            text = stringResource(R.string.result_no_audio),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    } else if (isPlaying) {
                        Text(
                            text = stringResource(R.string.result_voice_playing),
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepBlue,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }

                if (!audioMissingOrFailed) {
                    YaadRakhoButton(
                        text = if (isPlaying) {
                            stringResource(R.string.btn_stop_voice)
                        } else {
                            stringResource(R.string.btn_replay_voice)
                        },
                        icon = if (isPlaying) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                        containerColor = if (isPlaying) DeepCrimson else DeepBlue,
                        minHeightDp = 84,
                        testTag = "replay_voice_button",
                        onClick = {
                            if (isPlaying) {
                                playerManager.stop()
                                isPlaying = false
                            } else {
                                val cached = resolvedAudioFile
                                if (cached != null && cached.exists()) {
                                    playVoiceFile(cached)
                                } else {
                                    scope.launch {
                                        val downloaded = storageHelper.resolveAudioFile(context, item)
                                        resolvedAudioFile = downloaded
                                        playVoiceFile(downloaded)
                                    }
                                }
                            }
                        }
                    )
                }

                YaadRakhoOutlinedButton(
                    text = stringResource(R.string.btn_home),
                    icon = Icons.Filled.Home,
                    testTag = "result_home_button",
                    onClick = {
                        playerManager.stop()
                        onHome()
                    }
                )
            }
        }
    }
}
