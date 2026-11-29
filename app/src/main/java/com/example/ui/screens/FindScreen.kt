package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.media.MultilingualSpeechHelper
import com.example.media.SpeechLanguage
import com.example.media.VoiceRecorderManager
import com.example.ui.FindUiState
import com.example.ui.TranscriptionUiState
import com.example.ui.components.YaadRakhoButton
import com.example.ui.components.YaadRakhoOutlinedButton
import com.example.ui.components.YaadRakhoScreenHeader
import com.example.ui.theme.CrispBorder
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DarkSlate
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.DeepBlueLight
import com.example.ui.theme.DeepCrimson
import com.example.ui.theme.DeepCrimsonLight
import com.example.ui.theme.DeepGreen
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmOffWhite
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun FindScreen(
    transcriptionState: TranscriptionUiState,
    findState: FindUiState,
    onTranscribeAudio: (File) -> Unit,
    onResetTranscription: () -> Unit,
    onSearchQuery: (String) -> Unit,
    onResetFindState: () -> Unit,
    onClearSearch: (audioPath: String?, reason: String) -> Unit,
    onMatchFound: (String) -> Unit,
    onSeeAllItems: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRequestedOnce = true
        hasAudioPermission = granted
    }

    var isListening by remember { mutableStateOf(false) }
    var isRecordingForGemini by remember { mutableStateOf(false) }
    var recordedSearchAudioPath by remember { mutableStateOf<String?>(null) }
    var spokenText by remember { mutableStateOf("") }
    var typedQuery by remember { mutableStateOf("") }
    var searchElapsedSeconds by remember { mutableIntStateOf(0) }
    var recordingElapsedSeconds by remember { mutableIntStateOf(0) }

    val speechHelper = remember { MultilingualSpeechHelper(context) }
    val recorderManager = remember { VoiceRecorderManager(context) }

    val isSearching = transcriptionState is TranscriptionUiState.Loading ||
        findState is FindUiState.Matching

    fun clearSearchFlow(reason: String) {
        speechHelper.stopListening()
        recorderManager.cancelRecording()
        isListening = false
        isRecordingForGemini = false
        val pathToDelete = recordedSearchAudioPath
        recordedSearchAudioPath = null
        spokenText = ""
        typedQuery = ""
        searchElapsedSeconds = 0
        recordingElapsedSeconds = 0
        onClearSearch(pathToDelete, reason)
    }

    fun executeQuery(query: String) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) {
            onResetFindState()
            return
        }
        onSearchQuery(cleaned)
    }

    fun startVoiceSearch() {
        if (!hasAudioPermission) return
        spokenText = ""
        onResetTranscription()
        onResetFindState()
        isListening = true
        speechHelper.startListening(
            primaryLanguage = SpeechLanguage.ENGLISH_IN,
            onPartialResult = { partial ->
                spokenText = partial
            },
            onFinalResult = { finalQuery ->
                isListening = false
                spokenText = finalQuery
                typedQuery = finalQuery
                executeQuery(finalQuery)
            },
            onErrorOrTimeout = { partialSoFar ->
                isListening = false
                if (partialSoFar.isNotEmpty()) {
                    spokenText = partialSoFar
                    typedQuery = partialSoFar
                    executeQuery(partialSoFar)
                }
            }
        )
    }

    LaunchedEffect(isSearching) {
        if (isSearching) {
            searchElapsedSeconds = 0
            while (isSearching) {
                delay(1000L)
                searchElapsedSeconds += 1
            }
        } else {
            searchElapsedSeconds = 0
        }
    }

    LaunchedEffect(isRecordingForGemini) {
        if (isRecordingForGemini) {
            recordingElapsedSeconds = 0
            while (isRecordingForGemini) {
                delay(1000L)
                recordingElapsedSeconds += 1
            }
        } else {
            recordingElapsedSeconds = 0
        }
    }

    LaunchedEffect(findState) {
        if (findState is FindUiState.MatchFound) {
            speechHelper.stopListening()
            recorderManager.cancelRecording()
            onMatchFound(findState.itemId)
        }
    }

    LaunchedEffect(transcriptionState) {
        if (transcriptionState is TranscriptionUiState.Success) {
            val transcribed = transcriptionState.transcript.trim()
            if (transcribed.isNotEmpty()) {
                spokenText = transcribed
                typedQuery = transcribed
                executeQuery(transcribed)
            }
        }
    }

    LaunchedEffect(hasAudioPermission) {
        onResetTranscription()
        onResetFindState()
        if (hasAudioPermission) {
            startVoiceSearch()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            speechHelper.stopListening()
            recorderManager.release()
            onResetTranscription()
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
                .widthIn(max = 640.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            YaadRakhoScreenHeader(
                title = stringResource(R.string.find_screen_title),
                onBack = {
                    speechHelper.stopListening()
                    recorderManager.cancelRecording()
                    onClearSearch(recordedSearchAudioPath, "header_back")
                    onBack()
                },
                backTestTag = "find_back_button"
            )

            if (!hasAudioPermission) {
                PermissionPromptCard(
                    title = stringResource(R.string.perm_audio_title),
                    description = stringResource(R.string.perm_audio_desc),
                    showSettingsButton = permissionRequestedOnce,
                    onAllowClick = {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    onOpenSettingsClick = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                        context.startActivity(intent)
                    }
                )
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isRecordingForGemini) DeepCrimsonLight else DeepBlueLight
                    ),
                    border = BorderStroke(
                        2.5.dp,
                        if (isRecordingForGemini) DeepCrimson else DeepBlue
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ListeningPulseAnimation(
                            isActive = isListening || isRecordingForGemini,
                            ringColor = if (isRecordingForGemini) DeepCrimson else DeepBlue
                        )

                        Text(
                            text = when {
                                isRecordingForGemini -> stringResource(R.string.recording_active_title)
                                isListening -> stringResource(R.string.find_listening_now)
                                else -> stringResource(R.string.find_tap_again_hint)
                            },
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (isRecordingForGemini) DeepCrimson else DeepBlue,
                            textAlign = TextAlign.Center
                        )

                        if (isRecordingForGemini && recordingElapsedSeconds > 0) {
                            Text(
                                text = stringResource(R.string.recording_elapsed_label, recordingElapsedSeconds),
                                style = MaterialTheme.typography.titleLarge,
                                color = DarkCharcoal
                            )
                        }

                        Text(
                            text = stringResource(R.string.find_listening_sub),
                            style = MaterialTheme.typography.bodyLarge,
                            color = DarkCharcoal,
                            textAlign = TextAlign.Center
                        )

                        if (spokenText.isNotBlank()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
                                border = BorderStroke(1.5.dp, CrispBorder)
                            ) {
                                Text(
                                    text = "\"$spokenText\"",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = DarkCharcoal,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                )
                            }
                        }
                    }
                }

                if (isSearching) {
                    val searchMsg = when {
                        searchElapsedSeconds >= 2 -> stringResource(
                            R.string.searching_elapsed_label,
                            searchElapsedSeconds
                        )
                        transcriptionState is TranscriptionUiState.Loading ->
                            stringResource(R.string.transcribing_audio_msg)
                        else ->
                            stringResource(R.string.find_matching_gemini_msg)
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = DeepBlueLight),
                        border = BorderStroke(2.dp, DeepBlue)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = DeepBlue,
                                    modifier = Modifier.size(32.dp),
                                    strokeWidth = 3.5.dp
                                )
                                Text(
                                    text = searchMsg,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = DeepBlue
                                )
                            }
                            YaadRakhoOutlinedButton(
                                text = stringResource(R.string.btn_clear_try_again),
                                icon = Icons.Filled.Clear,
                                testTag = "clear_find_searching_button",
                                onClick = { clearSearchFlow("clear_long_search") }
                            )
                        }
                    }
                } else if (transcriptionState is TranscriptionUiState.Error) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = DeepCrimsonLight),
                        border = BorderStroke(2.dp, DeepCrimson)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = transcriptionState.message,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = DeepCrimson
                            )
                            if (transcriptionState.operationId.isNotBlank()) {
                                Text(
                                    text = stringResource(R.string.error_ref_id, transcriptionState.operationId),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DarkCharcoal
                                )
                            }
                            YaadRakhoOutlinedButton(
                                text = stringResource(R.string.btn_clear_try_again),
                                icon = Icons.Filled.Clear,
                                testTag = "clear_find_transcribe_error_button",
                                onClick = { clearSearchFlow("clear_transcribe_error") }
                            )
                        }
                    }
                } else if (findState is FindUiState.Error) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = DeepCrimsonLight),
                        border = BorderStroke(2.dp, DeepCrimson)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = findState.message,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = DeepCrimson
                            )
                            if (findState.operationId.isNotBlank()) {
                                Text(
                                    text = stringResource(R.string.error_ref_id, findState.operationId),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DarkCharcoal
                                )
                            }
                            YaadRakhoOutlinedButton(
                                text = stringResource(R.string.btn_clear_try_again),
                                icon = Icons.Filled.Clear,
                                testTag = "clear_find_error_button",
                                onClick = { clearSearchFlow("clear_find_error") }
                            )
                        }
                    }
                }

                YaadRakhoButton(
                    text = stringResource(R.string.btn_tap_speak_again),
                    icon = Icons.Filled.Mic,
                    containerColor = DeepBlue,
                    minHeightDp = 84,
                    enabled = !isRecordingForGemini && !isSearching,
                    testTag = "tap_speak_again_button",
                    onClick = { startVoiceSearch() }
                )

                YaadRakhoButton(
                    text = if (isRecordingForGemini) {
                        stringResource(R.string.btn_done_speaking)
                    } else {
                        stringResource(R.string.btn_record_ai_transcribe)
                    },
                    icon = if (isRecordingForGemini) Icons.Filled.Stop else Icons.Filled.GraphicEq,
                    containerColor = if (isRecordingForGemini) DeepCrimson else DeepGreen,
                    enabled = !isSearching,
                    testTag = "find_gemini_transcribe_button",
                    onClick = {
                        if (isRecordingForGemini) {
                            isRecordingForGemini = false
                            val recorded = recorderManager.stopRecording()
                            recordedSearchAudioPath = recorded?.absolutePath
                            if (recorded != null) {
                                onTranscribeAudio(recorded)
                            }
                        } else {
                            speechHelper.stopListening()
                            isListening = false
                            onResetFindState()
                            onResetTranscription()
                            if (recorderManager.startRecording()) {
                                isRecordingForGemini = true
                            }
                        }
                    }
                )

                if (isRecordingForGemini) {
                    YaadRakhoOutlinedButton(
                        text = stringResource(R.string.btn_clear_try_again),
                        icon = Icons.Filled.Clear,
                        testTag = "clear_find_recording_button",
                        onClick = { clearSearchFlow("clear_find_recording") }
                    )
                }
            }

            if (findState is FindUiState.NoMatch) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
                    border = BorderStroke(2.5.dp, DeepCrimson)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.find_no_match_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = DeepCrimson
                        )
                        Text(
                            text = stringResource(R.string.find_no_match_desc),
                            style = MaterialTheme.typography.bodyLarge,
                            color = DarkCharcoal
                        )
                        YaadRakhoOutlinedButton(
                            text = stringResource(R.string.btn_all_items_title),
                            icon = Icons.Filled.PhotoLibrary,
                            onClick = {
                                speechHelper.stopListening()
                                recorderManager.cancelRecording()
                                onSeeAllItems()
                            },
                            testTag = "find_see_all_button"
                        )
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
                border = BorderStroke(2.dp, CrispBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.find_or_type_label),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = DarkCharcoal
                    )
                    OutlinedTextField(
                        value = typedQuery,
                        onValueChange = {
                            typedQuery = it
                            if (findState is FindUiState.NoMatch || findState is FindUiState.Error) {
                                onResetFindState()
                            }
                        },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.find_type_hint),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 22.sp,
                            color = DarkCharcoal
                        ),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                speechHelper.stopListening()
                                isListening = false
                                executeQuery(typedQuery)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("find_text_input"),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = WarmOffWhite,
                            unfocusedContainerColor = WarmOffWhite,
                            focusedBorderColor = DeepBlue,
                            unfocusedBorderColor = CrispBorder
                        )
                    )
                    YaadRakhoButton(
                        text = stringResource(R.string.btn_search_text),
                        icon = Icons.Filled.Search,
                        containerColor = DarkSlate,
                        enabled = typedQuery.isNotBlank() && !isSearching,
                        testTag = "text_search_button",
                        onClick = {
                            speechHelper.stopListening()
                            isListening = false
                            executeQuery(typedQuery)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ListeningPulseAnimation(
    isActive: Boolean,
    ringColor: Color,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "listeningRings")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ringPhase"
    )

    Box(
        modifier = modifier.size(160.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val maxRadius = size.minDimension / 2f
            if (isActive) {
                val r1 = maxRadius * (0.45f + 0.55f * phase)
                val alpha1 = (1f - phase) * 0.45f
                drawCircle(
                    color = ringColor.copy(alpha = alpha1),
                    radius = r1
                )

                val phase2 = (phase + 0.5f) % 1f
                val r2 = maxRadius * (0.45f + 0.55f * phase2)
                val alpha2 = (1f - phase2) * 0.45f
                drawCircle(
                    color = ringColor.copy(alpha = alpha2),
                    radius = r2
                )
            } else {
                drawCircle(
                    color = ringColor.copy(alpha = 0.18f),
                    radius = maxRadius * 0.68f
                )
            }
        }

        Box(
            modifier = Modifier
                .size(92.dp)
                .clip(CircleShape)
                .background(ringColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = stringResource(R.string.find_listening_now),
                tint = WarmOffWhite,
                modifier = Modifier.size(48.dp)
            )
        }
    }
}
