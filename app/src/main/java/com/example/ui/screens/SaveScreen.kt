package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.R
import com.example.data.cloud.CloudSavedItem
import com.example.media.MultimodalItemIndex
import com.example.media.MultilingualSpeechHelper
import com.example.media.PhotoStorageHelper
import com.example.media.SpeechLanguage
import com.example.media.VoicePlayerManager
import com.example.media.VoiceRecorderManager
import com.example.telemetry.OperationStage
import com.example.telemetry.OperationStatus
import com.example.ui.IndexingUiState
import com.example.ui.MutationErrorInfo
import com.example.ui.components.YaadRakhoButton
import com.example.ui.components.YaadRakhoOutlinedButton
import com.example.ui.components.YaadRakhoScreenHeader
import com.example.ui.theme.CrispBorder
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.DeepBlueLight
import com.example.ui.theme.DeepCrimson
import com.example.ui.theme.DeepCrimsonLight
import com.example.ui.theme.DeepGreen
import com.example.ui.theme.DeepGreenLight
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmOffWhite
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private enum class SaveStep {
    CAMERA_PREVIEW,
    RECORDING_VOICE,
    REVIEW_DETAILS
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SaveScreen(
    indexingState: IndexingUiState,
    isSaving: Boolean,
    saveError: MutationErrorInfo?,
    onAnalyzeCapturedItem: (photoFile: File, liveSpeech: String, audioFile: File?) -> Unit,
    onResetIndexing: () -> Unit,
    onClearCapture: (photoPath: String?, audioPath: String?, reason: String) -> Unit,
    onLogStage: (stage: OperationStage, status: OperationStatus, durationMs: Long, errorMsg: String?, detail: String) -> Unit,
    onSaveConfirmed: (
        title: String,
        location: String,
        transcript: String,
        photoPath: String,
        audioPath: String?,
        indexedData: MultimodalItemIndex?,
        existingDuplicate: CloudSavedItem?
    ) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        permissionRequestedOnce = true
        hasPermissions = result[Manifest.permission.CAMERA] == true &&
            result[Manifest.permission.RECORD_AUDIO] == true
    }

    LaunchedEffect(Unit) {
        onResetIndexing()
        if (!hasPermissions) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    var currentStep by remember { mutableStateOf(SaveStep.CAMERA_PREVIEW) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var capturedPhotoPath by remember { mutableStateOf<String?>(null) }
    var recordedAudioPath by remember { mutableStateOf<String?>(null) }
    var liveTranscript by remember { mutableStateOf("") }
    var itemTitle by remember { mutableStateOf("") }
    var itemLocation by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var recordingFailedToStart by remember { mutableStateOf(false) }
    var recordingElapsedSeconds by remember { mutableIntStateOf(0) }
    var indexingElapsedSeconds by remember { mutableIntStateOf(0) }
    var isPlayingPreview by remember { mutableStateOf(false) }

    val recorderManager = remember { VoiceRecorderManager(context) }
    val speechHelper = remember { MultilingualSpeechHelper(context) }
    val playerManager = remember { VoicePlayerManager() }

    val isBusyAnalyzing = indexingState is IndexingUiState.TranscribingAudio ||
        indexingState is IndexingUiState.IndexingWithGemini

    fun clearAllAndReturnToCamera(reason: String) {
        speechHelper.stopListening()
        recorderManager.cancelRecording()
        playerManager.stop()
        isPlayingPreview = false
        onClearCapture(capturedPhotoPath, recordedAudioPath, reason)
        capturedPhotoPath = null
        recordedAudioPath = null
        liveTranscript = ""
        itemTitle = ""
        itemLocation = ""
        errorMessage = null
        recordingFailedToStart = false
        recordingElapsedSeconds = 0
        indexingElapsedSeconds = 0
        currentStep = SaveStep.CAMERA_PREVIEW
    }

    BackHandler(enabled = currentStep != SaveStep.CAMERA_PREVIEW) {
        clearAllAndReturnToCamera("back_handler")
    }

    LaunchedEffect(currentStep) {
        if (currentStep == SaveStep.RECORDING_VOICE) {
            recordingElapsedSeconds = 0
            while (currentStep == SaveStep.RECORDING_VOICE) {
                delay(1000L)
                recordingElapsedSeconds += 1
            }
        } else {
            recordingElapsedSeconds = 0
        }
    }

    LaunchedEffect(isBusyAnalyzing) {
        if (isBusyAnalyzing) {
            indexingElapsedSeconds = 0
            while (isBusyAnalyzing) {
                delay(1000L)
                indexingElapsedSeconds += 1
            }
        } else {
            indexingElapsedSeconds = 0
        }
    }

    LaunchedEffect(indexingState) {
        when (indexingState) {
            is IndexingUiState.Ready -> {
                if (indexingState.transcript.isNotBlank()) {
                    liveTranscript = indexingState.transcript
                }
                if (indexingState.index.displayName.isNotBlank()) {
                    itemTitle = indexingState.index.displayName
                }
                if (indexingState.index.locationSummary.isNotBlank()) {
                    itemLocation = indexingState.index.locationSummary
                }
            }
            is IndexingUiState.Error -> {
                if (indexingState.transcript.isNotBlank() && liveTranscript.isBlank()) {
                    liveTranscript = indexingState.transcript
                    val parsed = MultilingualSpeechHelper.parseSpokenItem(indexingState.transcript)
                    if (itemTitle.isBlank() && parsed.title.isNotEmpty()) itemTitle = parsed.title
                    if (itemLocation.isBlank() && parsed.location.isNotEmpty()) itemLocation = parsed.location
                }
            }
            else -> Unit
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            speechHelper.stopListening()
            recorderManager.release()
            playerManager.release()
            onResetIndexing()
        }
    }

    fun finishVoiceCapture(finalText: String) {
        speechHelper.stopListening()
        val audioFile = recorderManager.stopRecording()
        recordedAudioPath = audioFile?.absolutePath
        onLogStage(
            OperationStage.AUDIO_RECORD,
            if (audioFile != null) OperationStatus.SUCCESS else OperationStatus.FALLBACK,
            recordingElapsedSeconds * 1000L,
            null,
            "bytes=${audioFile?.length() ?: 0L}"
        )
        val resolvedTranscript = finalText.trim().ifEmpty { liveTranscript.trim() }
        liveTranscript = resolvedTranscript
        val parsed = MultilingualSpeechHelper.parseSpokenItem(resolvedTranscript)
        if (parsed.title.isNotEmpty()) itemTitle = parsed.title
        if (parsed.location.isNotEmpty()) itemLocation = parsed.location
        currentStep = SaveStep.REVIEW_DETAILS
        val photoFile = capturedPhotoPath?.let(::File)
        if (photoFile != null && photoFile.exists()) {
            onAnalyzeCapturedItem(photoFile, resolvedTranscript, audioFile)
        }
    }

    fun startVoiceAndSpeechCapture() {
        liveTranscript = ""
        errorMessage = null
        onResetIndexing()
        val started = recorderManager.startRecording()
        recordingFailedToStart = !started
        if (!started) {
            onLogStage(
                OperationStage.AUDIO_RECORD,
                OperationStatus.ERROR,
                0L,
                "MediaRecorder failed to start",
                "audio_init_failed"
            )
        } else {
            onLogStage(
                OperationStage.AUDIO_RECORD,
                OperationStatus.STARTED,
                0L,
                null,
                "mic_recording_started"
            )
        }
        speechHelper.startListening(
            primaryLanguage = SpeechLanguage.ENGLISH_IN,
            ignoreEmptyHardwareError = started,
            onPartialResult = { partial ->
                liveTranscript = partial
            },
            onFinalResult = { finalText ->
                if (currentStep == SaveStep.RECORDING_VOICE) {
                    finishVoiceCapture(finalText)
                }
            },
            onErrorOrTimeout = { partialSoFar ->
                if (currentStep == SaveStep.RECORDING_VOICE) {
                    if (partialSoFar.isNotBlank() || !started) {
                        finishVoiceCapture(partialSoFar)
                    }
                }
            }
        )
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
                title = stringResource(R.string.save_screen_title),
                onBack = {
                    speechHelper.stopListening()
                    recorderManager.cancelRecording()
                    playerManager.stop()
                    onClearCapture(capturedPhotoPath, recordedAudioPath, "header_back")
                    onBack()
                },
                backTestTag = "save_back_button"
            )

            if (!hasPermissions) {
                PermissionPromptCard(
                    title = stringResource(R.string.perm_camera_audio_title),
                    description = stringResource(R.string.perm_camera_audio_desc),
                    showSettingsButton = permissionRequestedOnce,
                    onAllowClick = {
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                        )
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
                when (currentStep) {
                    SaveStep.CAMERA_PREVIEW -> {
                        var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

                        Text(
                            text = stringResource(R.string.save_camera_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .border(3.dp, CrispBorder, RoundedCornerShape(24.dp))
                                .background(DarkCharcoal)
                        ) {
                            AndroidView(
                                factory = { ctx ->
                                    PreviewView(ctx).apply {
                                        scaleType = PreviewView.ScaleType.FILL_CENTER
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                                update = { previewView ->
                                    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                                    cameraProviderFuture.addListener({
                                        runCatching {
                                            val cameraProvider = cameraProviderFuture.get()
                                            val preview = Preview.Builder().build().apply {
                                                surfaceProvider = previewView.surfaceProvider
                                            }
                                            val capture = ImageCapture.Builder()
                                                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                                .build()
                                            imageCapture = capture
                                            cameraProvider.unbindAll()
                                            cameraProvider.bindToLifecycle(
                                                lifecycleOwner,
                                                CameraSelector.DEFAULT_BACK_CAMERA,
                                                preview,
                                                capture
                                            )
                                        }.onFailure {
                                            errorMessage = it.localizedMessage ?: "Camera unavailable"
                                            onLogStage(
                                                OperationStage.CAMERA_CAPTURE,
                                                OperationStatus.ERROR,
                                                0L,
                                                it.localizedMessage,
                                                "camera_bind_failed"
                                            )
                                        }
                                    }, ContextCompat.getMainExecutor(context))
                                }
                            )

                            if (isProcessingPhoto) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(DarkCharcoal.copy(alpha = 0.7f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = WarmOffWhite,
                                            modifier = Modifier.size(56.dp),
                                            strokeWidth = 5.dp
                                        )
                                        Text(
                                            text = stringResource(R.string.saving_in_progress),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = WarmOffWhite
                                        )
                                    }
                                }
                            }
                        }

                        if (!errorMessage.isNullOrBlank()) {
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
                                        text = errorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = DeepCrimson
                                    )
                                    YaadRakhoOutlinedButton(
                                        text = stringResource(R.string.btn_clear_try_again),
                                        icon = Icons.Filled.Clear,
                                        onClick = { clearAllAndReturnToCamera("camera_error_clear") },
                                        testTag = "clear_camera_error_button"
                                    )
                                }
                            }
                        }

                        YaadRakhoButton(
                            text = stringResource(R.string.btn_take_photo),
                            icon = Icons.Filled.CameraAlt,
                            containerColor = DeepGreen,
                            minHeightDp = 84,
                            enabled = !isProcessingPhoto,
                            testTag = "take_photo_button",
                            onClick = {
                                val capture = imageCapture ?: return@YaadRakhoButton
                                val captureStart = System.currentTimeMillis()
                                isProcessingPhoto = true
                                errorMessage = null
                                val tempFile = PhotoStorageHelper.createTempCaptureFile(context)
                                val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                                capture.takePicture(
                                    outputOptions,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                            scope.launch {
                                                val resizeStart = System.currentTimeMillis()
                                                runCatching {
                                                    PhotoStorageHelper.saveResizedJpeg(
                                                        context = context,
                                                        sourceFile = tempFile,
                                                        maxWidthPx = 800,
                                                        quality = 75
                                                    )
                                                }.onSuccess { resizedFile ->
                                                    onLogStage(
                                                        OperationStage.PHOTO_RESIZE,
                                                        OperationStatus.SUCCESS,
                                                        System.currentTimeMillis() - resizeStart,
                                                        null,
                                                        "bytes=${resizedFile.length()}"
                                                    )
                                                    capturedPhotoPath = resizedFile.absolutePath
                                                    isProcessingPhoto = false
                                                    currentStep = SaveStep.RECORDING_VOICE
                                                    startVoiceAndSpeechCapture()
                                                }.onFailure { err ->
                                                    onLogStage(
                                                        OperationStage.PHOTO_RESIZE,
                                                        OperationStatus.ERROR,
                                                        System.currentTimeMillis() - resizeStart,
                                                        err.localizedMessage,
                                                        "resize_failed"
                                                    )
                                                    isProcessingPhoto = false
                                                    errorMessage = "Not saved. Clear and try again."
                                                }
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            onLogStage(
                                                OperationStage.CAMERA_CAPTURE,
                                                OperationStatus.ERROR,
                                                System.currentTimeMillis() - captureStart,
                                                exception.localizedMessage,
                                                "take_picture_failed"
                                            )
                                            isProcessingPhoto = false
                                            errorMessage = "Not saved. Clear and try again."
                                        }
                                    }
                                )
                            }
                        )
                    }

                    SaveStep.RECORDING_VOICE -> {
                        val pulseTransition = rememberInfiniteTransition(label = "micPulse")
                        val pulseScale by pulseTransition.animateFloat(
                            initialValue = 1f,
                            targetValue = 1.15f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(700),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "pulseScale"
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            capturedPhotoPath?.let { path ->
                                AsyncImage(
                                    model = File(path),
                                    contentDescription = stringResource(R.string.save_screen_title),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .border(2.dp, CrispBorder, RoundedCornerShape(20.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                colors = CardDefaults.cardColors(containerColor = DeepCrimsonLight),
                                border = BorderStroke(2.5.dp, DeepCrimson)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(84.dp)
                                            .scale(pulseScale)
                                            .clip(CircleShape)
                                            .background(DeepCrimson),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Mic,
                                            contentDescription = null,
                                            tint = WarmOffWhite,
                                            modifier = Modifier.size(44.dp)
                                        )
                                    }

                                    Text(
                                        text = stringResource(R.string.recording_active_title),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = DeepCrimson
                                    )

                                    if (recordingElapsedSeconds > 0) {
                                        Text(
                                            text = stringResource(
                                                R.string.recording_elapsed_label,
                                                recordingElapsedSeconds
                                            ),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = DarkCharcoal
                                        )
                                    }

                                    Text(
                                        text = when {
                                            recordingFailedToStart -> stringResource(R.string.recording_mic_unavailable_hint)
                                            recordingElapsedSeconds >= 8 -> stringResource(R.string.recording_long_hint)
                                            else -> stringResource(R.string.recording_active_hint)
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = DarkCharcoal
                                    )

                                    if (liveTranscript.isNotBlank()) {
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp),
                                            colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
                                            border = BorderStroke(1.5.dp, CrispBorder)
                                        ) {
                                            Text(
                                                text = "\"$liveTranscript\"",
                                                style = MaterialTheme.typography.titleLarge,
                                                color = DarkCharcoal,
                                                modifier = Modifier.padding(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        YaadRakhoButton(
                            text = stringResource(R.string.btn_done_speaking),
                            icon = Icons.Filled.Stop,
                            containerColor = DeepCrimson,
                            minHeightDp = 84,
                            testTag = "done_speaking_button",
                            onClick = { finishVoiceCapture(liveTranscript) }
                        )

                        YaadRakhoOutlinedButton(
                            text = stringResource(R.string.btn_clear_recording),
                            icon = Icons.Filled.Clear,
                            testTag = "clear_recording_button",
                            onClick = { clearAllAndReturnToCamera("clear_during_recording") }
                        )
                    }

                    SaveStep.REVIEW_DETAILS -> {
                        val readyState = indexingState as? IndexingUiState.Ready
                        val duplicate = readyState?.potentialDuplicate

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.save_review_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = DarkCharcoal
                            )

                            capturedPhotoPath?.let { path ->
                                AsyncImage(
                                    model = File(path),
                                    contentDescription = stringResource(R.string.save_screen_title),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 10f)
                                        .clip(RoundedCornerShape(20.dp))
                                        .border(2.dp, CrispBorder, RoundedCornerShape(20.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }

                            when (indexingState) {
                                is IndexingUiState.TranscribingAudio,
                                is IndexingUiState.IndexingWithGemini -> {
                                    val loadingMsg = when {
                                        indexingElapsedSeconds >= 2 -> stringResource(
                                            R.string.analyzing_elapsed_label,
                                            indexingElapsedSeconds
                                        )
                                        indexingState is IndexingUiState.TranscribingAudio ->
                                            stringResource(R.string.transcribing_audio_msg)
                                        else ->
                                            stringResource(R.string.indexing_multimodal_msg)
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
                                            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                                                    text = loadingMsg,
                                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = DeepBlue
                                                )
                                            }
                                            YaadRakhoOutlinedButton(
                                                text = stringResource(R.string.btn_clear_try_again),
                                                icon = Icons.Filled.Clear,
                                                testTag = "clear_long_indexing_button",
                                                onClick = { clearAllAndReturnToCamera("clear_long_indexing") }
                                            )
                                        }
                                    }
                                }
                                is IndexingUiState.Error -> {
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
                                                text = indexingState.message,
                                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                                color = DeepCrimson
                                            )
                                            if (indexingState.operationId.isNotBlank()) {
                                                Text(
                                                    text = stringResource(R.string.error_ref_id, indexingState.operationId),
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = DarkCharcoal
                                                )
                                            }
                                            capturedPhotoPath?.let { path ->
                                                val photoFile = File(path)
                                                if (photoFile.exists()) {
                                                    YaadRakhoOutlinedButton(
                                                        text = stringResource(R.string.btn_retry_transcription),
                                                        icon = Icons.Filled.Refresh,
                                                        onClick = {
                                                            onAnalyzeCapturedItem(
                                                                photoFile,
                                                                liveTranscript,
                                                                recordedAudioPath?.let(::File)
                                                            )
                                                        },
                                                        testTag = "retry_indexing_button"
                                                    )
                                                }
                                            }
                                            YaadRakhoOutlinedButton(
                                                text = stringResource(R.string.btn_clear_try_again),
                                                icon = Icons.Filled.Clear,
                                                testTag = "clear_indexing_error_button",
                                                onClick = { clearAllAndReturnToCamera("clear_indexing_error") }
                                            )
                                        }
                                    }
                                }
                                is IndexingUiState.Ready -> {
                                    val idx = indexingState.index
                                    val langLabel = when (idx.detectedLanguage) {
                                        "en" -> "English"
                                        "hi" -> "हिंदी"
                                        "mr" -> "मराठी"
                                        else -> "EN • हि • म"
                                    }
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
                                        border = BorderStroke(2.dp, DeepGreen)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.label_ai_index_card),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = DeepGreen
                                            )
                                            if (indexingState.usedFallback) {
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = DeepBlueLight
                                                ) {
                                                    Text(
                                                        text = indexingState.fallbackNotice
                                                            ?: stringResource(R.string.fallback_fast_mode_notice),
                                                        style = MaterialTheme.typography.bodyMedium.copy(
                                                            fontWeight = FontWeight.SemiBold
                                                        ),
                                                        color = DeepBlue,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = stringResource(
                                                    R.string.label_canonical_lang,
                                                    idx.canonicalName,
                                                    langLabel
                                                ),
                                                style = MaterialTheme.typography.titleLarge,
                                                color = DarkCharcoal
                                            )
                                            if (idx.visualSignature.isNotBlank()) {
                                                Text(
                                                    text = stringResource(R.string.label_visual_clue, idx.visualSignature),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (indexingState.transcript.isNotBlank()) {
                                                Text(
                                                    text = "\"${indexingState.transcript}\"",
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = DarkCharcoal
                                                )
                                            }
                                            if (idx.multilingualAliases.isNotEmpty()) {
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    idx.multilingualAliases.take(6).forEach { alias ->
                                                        Surface(
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = DeepGreenLight
                                                        ) {
                                                            Text(
                                                                text = alias,
                                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                                    fontWeight = FontWeight.SemiBold
                                                                ),
                                                                color = DeepGreen,
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (duplicate != null) {
                                        val existing = duplicate.existingItem
                                        val existingImageModel: Any = if (File(existing.photoPath).exists()) {
                                            File(existing.photoPath)
                                        } else {
                                            existing.photoUrl ?: File(existing.photoPath)
                                        }
                                        Card(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(20.dp),
                                            colors = CardDefaults.cardColors(containerColor = DeepBlueLight),
                                            border = BorderStroke(2.5.dp, DeepBlue)
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(16.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Warning,
                                                        contentDescription = null,
                                                        tint = DeepBlue,
                                                        modifier = Modifier.size(30.dp)
                                                    )
                                                    Text(
                                                        text = stringResource(R.string.duplicate_detected_title),
                                                        style = MaterialTheme.typography.titleLarge,
                                                        color = DeepBlue
                                                    )
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    AsyncImage(
                                                        model = existingImageModel,
                                                        contentDescription = existing.title,
                                                        modifier = Modifier
                                                            .size(72.dp)
                                                            .clip(RoundedCornerShape(14.dp))
                                                            .border(1.5.dp, CrispBorder, RoundedCornerShape(14.dp)),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Text(
                                                            text = existing.title,
                                                            style = MaterialTheme.typography.titleLarge,
                                                            color = DarkCharcoal
                                                        )
                                                        Text(
                                                            text = stringResource(
                                                                R.string.duplicate_detected_location,
                                                                existing.locationDescription
                                                            ),
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            color = DarkCharcoal
                                                        )
                                                    }
                                                }
                                                if (duplicate.reason.isNotBlank()) {
                                                    Text(
                                                        text = duplicate.reason,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        color = DeepBlue
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                IndexingUiState.Idle -> Unit
                            }

                            if (saveError != null) {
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
                                            text = saveError.message,
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                            color = DeepCrimson
                                        )
                                        if (saveError.operationId.isNotBlank()) {
                                            Text(
                                                text = stringResource(R.string.error_ref_id, saveError.operationId),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = DarkCharcoal
                                            )
                                        }
                                        YaadRakhoOutlinedButton(
                                            text = stringResource(R.string.btn_clear_try_again),
                                            icon = Icons.Filled.Clear,
                                            testTag = "clear_save_error_button",
                                            onClick = { clearAllAndReturnToCamera("clear_save_error") }
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = itemTitle,
                                onValueChange = { itemTitle = it },
                                label = {
                                    Text(
                                        text = stringResource(R.string.label_item_name),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.hint_item_name),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 22.sp,
                                    color = DarkCharcoal
                                ),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("item_name_input"),
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = WarmCardSurface,
                                    unfocusedContainerColor = WarmCardSurface,
                                    focusedBorderColor = DeepGreen,
                                    unfocusedBorderColor = CrispBorder
                                )
                            )

                            OutlinedTextField(
                                value = itemLocation,
                                onValueChange = { itemLocation = it },
                                label = {
                                    Text(
                                        text = stringResource(R.string.label_item_location),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                },
                                placeholder = {
                                    Text(
                                        text = stringResource(R.string.hint_item_location),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 22.sp,
                                    color = DarkCharcoal
                                ),
                                minLines = 2,
                                maxLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("item_location_input"),
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = WarmCardSurface,
                                    unfocusedContainerColor = WarmCardSurface,
                                    focusedBorderColor = DeepGreen,
                                    unfocusedBorderColor = CrispBorder
                                )
                            )

                            val audioPath = recordedAudioPath
                            if (!audioPath.isNullOrBlank()) {
                                YaadRakhoButton(
                                    text = if (isPlayingPreview) {
                                        stringResource(R.string.btn_stop_voice)
                                    } else {
                                        stringResource(R.string.btn_replay_voice)
                                    },
                                    icon = if (isPlayingPreview) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    containerColor = DeepBlue,
                                    testTag = "preview_voice_button",
                                    onClick = {
                                        if (isPlayingPreview) {
                                            playerManager.stop()
                                            isPlayingPreview = false
                                        } else {
                                            playerManager.play(
                                                audioPath = audioPath,
                                                onStarted = { isPlayingPreview = true },
                                                onCompleted = { isPlayingPreview = false },
                                                onError = { isPlayingPreview = false }
                                            )
                                        }
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        if (duplicate != null) {
                            YaadRakhoButton(
                                text = if (isSaving) {
                                    stringResource(R.string.saving_to_cloud)
                                } else {
                                    stringResource(R.string.btn_update_existing_item)
                                },
                                icon = Icons.Filled.Sync,
                                containerColor = DeepBlue,
                                enabled = !isSaving && !isBusyAnalyzing,
                                testTag = "update_existing_item_button",
                                onClick = {
                                    playerManager.stop()
                                    val photo = capturedPhotoPath ?: return@YaadRakhoButton
                                    onSaveConfirmed(
                                        itemTitle,
                                        itemLocation,
                                        liveTranscript,
                                        photo,
                                        recordedAudioPath,
                                        readyState?.index,
                                        duplicate.existingItem
                                    )
                                }
                            )

                            YaadRakhoButton(
                                text = stringResource(R.string.btn_save_as_new_item),
                                icon = Icons.Filled.CheckCircle,
                                containerColor = DeepGreen,
                                enabled = !isSaving && !isBusyAnalyzing,
                                testTag = "save_as_new_item_button",
                                onClick = {
                                    playerManager.stop()
                                    val photo = capturedPhotoPath ?: return@YaadRakhoButton
                                    onSaveConfirmed(
                                        itemTitle,
                                        itemLocation,
                                        liveTranscript,
                                        photo,
                                        recordedAudioPath,
                                        readyState?.index,
                                        null
                                    )
                                }
                            )
                        } else {
                            YaadRakhoButton(
                                text = if (isSaving) {
                                    stringResource(R.string.saving_to_cloud)
                                } else {
                                    stringResource(R.string.btn_confirm_save)
                                },
                                icon = Icons.Filled.CheckCircle,
                                containerColor = DeepGreen,
                                enabled = !isSaving && !isBusyAnalyzing,
                                testTag = "confirm_save_button",
                                onClick = {
                                    playerManager.stop()
                                    val photo = capturedPhotoPath ?: return@YaadRakhoButton
                                    onSaveConfirmed(
                                        itemTitle,
                                        itemLocation,
                                        liveTranscript,
                                        photo,
                                        recordedAudioPath,
                                        readyState?.index,
                                        null
                                    )
                                }
                            )
                        }

                        YaadRakhoOutlinedButton(
                            text = stringResource(R.string.btn_retake_photo),
                            icon = Icons.Filled.Refresh,
                            enabled = !isSaving,
                            testTag = "retake_photo_button",
                            onClick = { clearAllAndReturnToCamera("retake_photo") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionPromptCard(
    title: String,
    description: String,
    showSettingsButton: Boolean,
    onAllowClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
        border = BorderStroke(2.5.dp, CrispBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = DarkCharcoal
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            YaadRakhoButton(
                text = stringResource(R.string.btn_allow_permission),
                containerColor = DeepGreen,
                onClick = onAllowClick,
                testTag = "allow_permission_button"
            )
            if (showSettingsButton) {
                YaadRakhoOutlinedButton(
                    text = stringResource(R.string.btn_open_settings),
                    icon = Icons.Filled.Settings,
                    onClick = onOpenSettingsClick,
                    testTag = "open_settings_button"
                )
            }
        }
    }
}
