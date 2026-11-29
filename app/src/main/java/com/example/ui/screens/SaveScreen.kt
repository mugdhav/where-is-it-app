package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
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
import com.example.media.MultilingualSpeechHelper
import com.example.media.PhotoStorageHelper
import com.example.media.SpeechLanguage
import com.example.media.VoicePlayerManager
import com.example.media.VoiceRecorderManager
import com.example.ui.components.YaadRakhoButton
import com.example.ui.components.YaadRakhoOutlinedButton
import com.example.ui.components.YaadRakhoScreenHeader
import com.example.ui.theme.CrispBorder
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.DeepCrimson
import com.example.ui.theme.DeepCrimsonLight
import com.example.ui.theme.DeepGreen
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmOffWhite
import kotlinx.coroutines.launch
import java.io.File

private enum class SaveStep {
    CAMERA_PREVIEW,
    RECORDING_VOICE,
    REVIEW_DETAILS
}

@Composable
fun SaveScreen(
    onSaveConfirmed: (title: String, location: String, transcript: String, photoPath: String, audioPath: String?) -> Unit,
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
    var isPlayingPreview by remember { mutableStateOf(false) }

    val recorderManager = remember { VoiceRecorderManager(context) }
    val speechHelper = remember { MultilingualSpeechHelper(context) }
    val playerManager = remember { VoicePlayerManager() }

    DisposableEffect(Unit) {
        onDispose {
            speechHelper.stopListening()
            recorderManager.release()
            playerManager.release()
        }
    }

    fun finishVoiceCapture(finalText: String) {
        speechHelper.stopListening()
        val audioFile = recorderManager.stopRecording()
        recordedAudioPath = audioFile?.absolutePath
        val resolvedTranscript = finalText.trim().ifEmpty { liveTranscript.trim() }
        liveTranscript = resolvedTranscript
        val parsed = MultilingualSpeechHelper.parseSpokenItem(resolvedTranscript)
        if (parsed.title.isNotEmpty()) itemTitle = parsed.title
        if (parsed.location.isNotEmpty()) itemLocation = parsed.location
        currentStep = SaveStep.REVIEW_DETAILS
    }

    fun startVoiceAndSpeechCapture() {
        liveTranscript = ""
        errorMessage = null
        recorderManager.startRecording()
        speechHelper.startListening(
            primaryLanguage = SpeechLanguage.ENGLISH_IN,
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
                    finishVoiceCapture(partialSoFar)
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
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyLarge,
                                color = DeepCrimson
                            )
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
                                                runCatching {
                                                    PhotoStorageHelper.saveResizedJpeg(
                                                        context = context,
                                                        sourceFile = tempFile,
                                                        maxWidthPx = 800,
                                                        quality = 75
                                                    )
                                                }.onSuccess { resizedFile ->
                                                    capturedPhotoPath = resizedFile.absolutePath
                                                    isProcessingPhoto = false
                                                    currentStep = SaveStep.RECORDING_VOICE
                                                    startVoiceAndSpeechCapture()
                                                }.onFailure { err ->
                                                    isProcessingPhoto = false
                                                    errorMessage = err.localizedMessage ?: "Failed to save photo"
                                                }
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            isProcessingPhoto = false
                                            errorMessage = exception.localizedMessage ?: "Photo capture failed"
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
                                        .height(220.dp)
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

                                    Text(
                                        text = stringResource(R.string.recording_active_hint),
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
                    }

                    SaveStep.REVIEW_DETAILS -> {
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
                                    icon = if (isPlayingPreview) Icons.Filled.Stop else Icons.Filled.VolumeUp,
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

                        YaadRakhoButton(
                            text = stringResource(R.string.btn_confirm_save),
                            icon = Icons.Filled.CheckCircle,
                            containerColor = DeepGreen,
                            testTag = "confirm_save_button",
                            onClick = {
                                playerManager.stop()
                                val photo = capturedPhotoPath ?: return@YaadRakhoButton
                                onSaveConfirmed(
                                    itemTitle,
                                    itemLocation,
                                    liveTranscript,
                                    photo,
                                    recordedAudioPath
                                )
                            }
                        )

                        YaadRakhoOutlinedButton(
                            text = stringResource(R.string.btn_retake_photo),
                            icon = Icons.Filled.Refresh,
                            testTag = "retake_photo_button",
                            onClick = {
                                playerManager.stop()
                                capturedPhotoPath?.let { runCatching { File(it).delete() } }
                                recordedAudioPath?.let { runCatching { File(it).delete() } }
                                capturedPhotoPath = null
                                recordedAudioPath = null
                                liveTranscript = ""
                                itemTitle = ""
                                itemLocation = ""
                                currentStep = SaveStep.CAMERA_PREVIEW
                            }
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
