package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.cloud.CloudStorageHelper
import com.example.data.cloud.FirestoreItemRepository
import com.example.data.cloud.FirestoreProvider
import com.example.media.GeminiAudioTranscriber
import com.example.media.GeminiItemIntelligence
import com.example.telemetry.OperationFlow
import com.example.telemetry.OperationLogger
import com.example.telemetry.OperationStage
import com.example.telemetry.OperationStatus
import com.example.ui.screens.AllItemsScreen
import com.example.ui.screens.FindScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.screens.SaveScreen
import com.example.ui.tutorial.TutorialHighlightTarget
import com.example.ui.tutorial.TutorialOverlay

object YaadRakhoRoutes {
    const val HOME = "home"
    const val SAVE = "save"
    const val FIND = "find"
    const val ALL_ITEMS = "all_items"
    const val RESULT_ARG_ITEM_ID = "itemId"
    const val RESULT = "result/{$RESULT_ARG_ITEM_ID}"

    fun resultRoute(itemId: String): String = "result/${Uri.encode(itemId)}"
}

private const val TUTORIAL_PREFS = "yaad_rakho_tutorial_prefs"
private const val KEY_TUTORIAL_SEEN_PREFIX = "tutorial_seen_"

@Composable
fun YaadRakhoNavGraph(
    currentUserId: String,
    userEmail: String?,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val viewModel: YaadRakhoViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirestoreProvider.getDatabase(databaseId)
                val logger = OperationLogger.forAndroid(app)
                YaadRakhoViewModel(
                    repository = FirestoreItemRepository(
                        db = db,
                        storageHelper = CloudStorageHelper(),
                        logger = logger,
                        appContext = app.applicationContext
                    ),
                    transcriber = GeminiAudioTranscriber(logger = logger),
                    intelligence = GeminiItemIntelligence(logger = logger),
                    currentUserId = currentUserId,
                    logger = logger
                )
            }
        }
    )

    val tutorialPrefs = remember(context) {
        context.applicationContext.getSharedPreferences(TUTORIAL_PREFS, Context.MODE_PRIVATE)
    }
    var showTutorialOverlay by remember(currentUserId) {
        mutableStateOf(!tutorialPrefs.getBoolean("$KEY_TUTORIAL_SEEN_PREFIX$currentUserId", false))
    }

    fun markTutorialSeen() {
        tutorialPrefs.edit()
            .putBoolean("$KEY_TUTORIAL_SEEN_PREFIX$currentUserId", true)
            .apply()
    }

    val navController = rememberNavController()
    val itemsState by viewModel.itemsState.collectAsStateWithLifecycle()
    val transcriptionState by viewModel.transcriptionState.collectAsStateWithLifecycle()
    val indexingState by viewModel.indexingState.collectAsStateWithLifecycle()
    val findState by viewModel.findState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val mutationError by viewModel.mutationError.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = YaadRakhoRoutes.HOME
        ) {
            composable(YaadRakhoRoutes.HOME) {
                HomeScreen(
                    onSaveItemClick = { navController.navigate(YaadRakhoRoutes.SAVE) },
                    onFindItemClick = { navController.navigate(YaadRakhoRoutes.FIND) },
                    onAllItemsClick = { navController.navigate(YaadRakhoRoutes.ALL_ITEMS) },
                    onOpenTutorialClick = {
                        viewModel.logUiStage(
                            flow = OperationFlow.TUTORIAL,
                            stage = OperationStage.TUTORIAL_VIEW,
                            status = OperationStatus.STARTED,
                            detail = "source=home_button"
                        )
                        showTutorialOverlay = true
                    }
                )
            }

            composable(YaadRakhoRoutes.SAVE) {
                SaveScreen(
                    indexingState = indexingState,
                    isSaving = isSaving,
                    saveError = mutationError,
                    onAnalyzeCapturedItem = { photoFile, liveSpeech, audioFile ->
                        viewModel.analyzeCapturedItem(photoFile, liveSpeech, audioFile)
                    },
                    onResetIndexing = {
                        viewModel.resetIndexingState()
                        viewModel.clearMutationError()
                    },
                    onClearCapture = { photoPath, audioPath, reason ->
                        viewModel.clearCaptureAndReset(photoPath, audioPath, reason)
                    },
                    onLogStage = { stage, status, durationMs, errorMsg, detail ->
                        viewModel.logUiStage(
                            flow = OperationFlow.SAVE,
                            stage = stage,
                            status = status,
                            durationMs = durationMs,
                            errorMessage = errorMsg,
                            detail = detail
                        )
                    },
                    onSaveConfirmed = { title, location, transcript, photoPath, audioPath, indexedData, existingDuplicate ->
                        viewModel.saveItem(
                            title = title,
                            locationDescription = location,
                            transcript = transcript,
                            photoPath = photoPath,
                            audioPath = audioPath,
                            indexedData = indexedData,
                            existingItemToUpdate = existingDuplicate,
                            onSaved = {
                                navController.navigate(YaadRakhoRoutes.ALL_ITEMS) {
                                    popUpTo(YaadRakhoRoutes.HOME)
                                }
                            }
                        )
                    },
                    onBack = {
                        viewModel.clearCaptureAndReset(reason = "navigate_back")
                        navController.popBackStack()
                    }
                )
            }

            composable(YaadRakhoRoutes.FIND) {
                FindScreen(
                    transcriptionState = transcriptionState,
                    findState = findState,
                    onTranscribeAudio = { file -> viewModel.transcribeAudio(file) },
                    onResetTranscription = { viewModel.resetTranscriptionState() },
                    onSearchQuery = { query -> viewModel.searchItems(query) },
                    onResetFindState = { viewModel.resetFindState() },
                    onClearSearch = { audioPath, reason ->
                        viewModel.clearSearchAndReset(audioPath, reason)
                    },
                    onMatchFound = { itemId ->
                        viewModel.resetFindState()
                        navController.navigate(YaadRakhoRoutes.resultRoute(itemId))
                    },
                    onSeeAllItems = {
                        viewModel.resetFindState()
                        navController.navigate(YaadRakhoRoutes.ALL_ITEMS) {
                            popUpTo(YaadRakhoRoutes.HOME)
                        }
                    },
                    onBack = {
                        viewModel.clearSearchAndReset(reason = "navigate_back")
                        navController.popBackStack()
                    }
                )
            }

            composable(
                route = YaadRakhoRoutes.RESULT,
                arguments = listOf(
                    navArgument(YaadRakhoRoutes.RESULT_ARG_ITEM_ID) { type = NavType.StringType }
                )
            ) { backStackEntry ->
                val itemId = backStackEntry.arguments?.getString(YaadRakhoRoutes.RESULT_ARG_ITEM_ID).orEmpty()
                val item by viewModel.observeItem(itemId).collectAsStateWithLifecycle(initialValue = null)
                ResultScreen(
                    item = item,
                    onBack = { navController.popBackStack() },
                    onHome = {
                        navController.popBackStack(
                            route = YaadRakhoRoutes.HOME,
                            inclusive = false
                        )
                    }
                )
            }

            composable(YaadRakhoRoutes.ALL_ITEMS) {
                AllItemsScreen(
                    itemsState = itemsState,
                    userEmail = userEmail,
                    onItemClick = { itemId ->
                        navController.navigate(YaadRakhoRoutes.resultRoute(itemId))
                    },
                    onArchiveItem = { id, archived ->
                        viewModel.archiveItem(id, archived)
                    },
                    onDeleteItem = { item ->
                        viewModel.deleteItemPermanently(item)
                    },
                    onSaveNewClick = {
                        navController.navigate(YaadRakhoRoutes.SAVE)
                    },
                    onSignOut = onSignOut,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        TutorialOverlay(
            visible = showTutorialOverlay,
            onDismiss = { completed ->
                markTutorialSeen()
                showTutorialOverlay = false
                viewModel.logUiStage(
                    flow = OperationFlow.TUTORIAL,
                    stage = OperationStage.FLOW_COMPLETE,
                    status = if (completed) OperationStatus.SUCCESS else OperationStatus.CANCELLED,
                    detail = "completed=$completed"
                )
            },
            onTryFeature = { target ->
                markTutorialSeen()
                showTutorialOverlay = false
                viewModel.logUiStage(
                    flow = OperationFlow.TUTORIAL,
                    stage = OperationStage.FLOW_COMPLETE,
                    status = OperationStatus.SUCCESS,
                    detail = "tryTarget=${target.name}"
                )
                when (target) {
                    TutorialHighlightTarget.SAVE_BUTTON -> navController.navigate(YaadRakhoRoutes.SAVE)
                    TutorialHighlightTarget.FIND_BUTTON -> navController.navigate(YaadRakhoRoutes.FIND)
                    TutorialHighlightTarget.ALL_ITEMS_BUTTON -> navController.navigate(YaadRakhoRoutes.ALL_ITEMS)
                    TutorialHighlightTarget.NONE -> Unit
                }
            },
            onSlideDisplayed = { slideId, pageIndex, language ->
                viewModel.logUiStage(
                    flow = OperationFlow.TUTORIAL,
                    stage = OperationStage.TUTORIAL_VIEW,
                    status = OperationStatus.SUCCESS,
                    detail = "slide=$slideId index=$pageIndex lang=${language.name}"
                )
            },
            onVoicePlaybackToggled = { enabled, slideId ->
                viewModel.logUiStage(
                    flow = OperationFlow.TUTORIAL,
                    stage = OperationStage.TUTORIAL_VOICE,
                    status = OperationStatus.SUCCESS,
                    detail = "voiceEnabled=$enabled slide=$slideId"
                )
            }
        )
    }
}
