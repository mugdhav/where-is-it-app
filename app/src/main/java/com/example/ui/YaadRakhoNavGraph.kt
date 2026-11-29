package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.screens.AllItemsScreen
import com.example.ui.screens.FindScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.screens.SaveScreen

object YaadRakhoRoutes {
    const val HOME = "home"
    const val SAVE = "save"
    const val FIND = "find"
    const val ALL_ITEMS = "all_items"
    const val RESULT_ARG_ITEM_ID = "itemId"
    const val RESULT = "result/{$RESULT_ARG_ITEM_ID}"

    fun resultRoute(itemId: Long): String = "result/$itemId"
}

@Composable
fun YaadRakhoNavGraph(
    viewModel: YaadRakhoViewModel = viewModel()
) {
    val navController = rememberNavController()
    val activeItems by viewModel.activeItems.collectAsStateWithLifecycle()
    val archivedItems by viewModel.archivedItems.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = YaadRakhoRoutes.HOME
    ) {
        composable(YaadRakhoRoutes.HOME) {
            HomeScreen(
                onSaveItemClick = { navController.navigate(YaadRakhoRoutes.SAVE) },
                onFindItemClick = { navController.navigate(YaadRakhoRoutes.FIND) },
                onAllItemsClick = { navController.navigate(YaadRakhoRoutes.ALL_ITEMS) }
            )
        }

        composable(YaadRakhoRoutes.SAVE) {
            SaveScreen(
                onSaveConfirmed = { title, location, transcript, photoPath, audioPath ->
                    viewModel.saveItem(
                        title = title,
                        locationDescription = location,
                        transcript = transcript,
                        photoPath = photoPath,
                        audioPath = audioPath,
                        onSaved = {
                            navController.navigate(YaadRakhoRoutes.ALL_ITEMS) {
                                popUpTo(YaadRakhoRoutes.HOME)
                            }
                        }
                    )
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(YaadRakhoRoutes.FIND) {
            FindScreen(
                findBestMatch = { query -> viewModel.findBestMatch(query) },
                onMatchFound = { itemId ->
                    navController.navigate(YaadRakhoRoutes.resultRoute(itemId))
                },
                onSeeAllItems = {
                    navController.navigate(YaadRakhoRoutes.ALL_ITEMS) {
                        popUpTo(YaadRakhoRoutes.HOME)
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = YaadRakhoRoutes.RESULT,
            arguments = listOf(navArgument(YaadRakhoRoutes.RESULT_ARG_ITEM_ID) { type = NavType.LongType })
        ) { backStackEntry ->
            val itemId = backStackEntry.arguments?.getLong(YaadRakhoRoutes.RESULT_ARG_ITEM_ID) ?: -1L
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
                activeItems = activeItems,
                archivedItems = archivedItems,
                onItemClick = { itemId ->
                    navController.navigate(YaadRakhoRoutes.resultRoute(itemId))
                },
                onArchiveItem = { id, archived ->
                    viewModel.archiveItem(id, archived)
                },
                onDeleteItem = { id ->
                    viewModel.deleteItemPermanently(id)
                },
                onSaveNewClick = {
                    navController.navigate(YaadRakhoRoutes.SAVE)
                },
                onBack = { navController.popBackStack() }
            )
        }
    }
}
