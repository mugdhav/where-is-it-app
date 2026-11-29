package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.cloud.CloudSavedItem
import com.example.ui.ItemsUiState
import com.example.ui.components.YaadRakhoButton
import com.example.ui.components.YaadRakhoOutlinedButton
import com.example.ui.components.YaadRakhoScreenHeader
import com.example.ui.components.rememberGentleHaptic
import com.example.ui.theme.CrispBorder
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DarkSlate
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.DeepCrimson
import com.example.ui.theme.DeepCrimsonLight
import com.example.ui.theme.DeepGreen
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmOffWhite
import java.io.File

@Composable
fun AllItemsScreen(
    itemsState: ItemsUiState,
    userEmail: String?,
    onItemClick: (String) -> Unit,
    onArchiveItem: (String, Boolean) -> Unit,
    onDeleteItem: (CloudSavedItem) -> Unit,
    onSaveNewClick: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showArchived by remember { mutableStateOf(false) }
    var itemPendingAction by remember { mutableStateOf<CloudSavedItem?>(null) }

    val allItems = (itemsState as? ItemsUiState.Success)?.items.orEmpty()
    val activeItems = remember(allItems) { allItems.filter { !it.archived } }
    val archivedItems = remember(allItems) { allItems.filter { it.archived } }
    val displayedItems = if (showArchived) archivedItems else activeItems
    val triggerHaptic = rememberGentleHaptic()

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
                .widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            YaadRakhoScreenHeader(
                title = stringResource(R.string.all_items_title),
                onBack = onBack,
                backTestTag = "all_items_back_button"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!showArchived) {
                    YaadRakhoButton(
                        text = "${stringResource(R.string.tab_active_items)} (${activeItems.size})",
                        containerColor = DarkSlate,
                        onClick = { showArchived = false },
                        modifier = Modifier.weight(1f),
                        testTag = "tab_active_button"
                    )
                } else {
                    YaadRakhoOutlinedButton(
                        text = "${stringResource(R.string.tab_active_items)} (${activeItems.size})",
                        onClick = { showArchived = false },
                        modifier = Modifier.weight(1f),
                        testTag = "tab_active_button"
                    )
                }

                if (showArchived) {
                    YaadRakhoButton(
                        text = "${stringResource(R.string.tab_archived_items)} (${archivedItems.size})",
                        containerColor = DarkSlate,
                        onClick = { showArchived = true },
                        modifier = Modifier.weight(1f),
                        testTag = "tab_archived_button"
                    )
                } else {
                    YaadRakhoOutlinedButton(
                        text = "${stringResource(R.string.tab_archived_items)} (${archivedItems.size})",
                        onClick = { showArchived = true },
                        modifier = Modifier.weight(1f),
                        testTag = "tab_archived_button"
                    )
                }
            }

            when (itemsState) {
                is ItemsUiState.Loading -> {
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
                }
                is ItemsUiState.Error -> {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = DeepCrimsonLight),
                        border = BorderStroke(2.5.dp, DeepCrimson)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = itemsState.message,
                                style = MaterialTheme.typography.titleLarge,
                                color = DeepCrimson,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                is ItemsUiState.Success -> {
                    if (displayedItems.isEmpty()) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
                            border = BorderStroke(2.dp, CrispBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_empty_items),
                                    contentDescription = stringResource(R.string.all_items_empty_title),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(18.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Text(
                                    text = stringResource(R.string.all_items_empty_title),
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = DarkCharcoal,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.all_items_empty_desc),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (!showArchived) {
                                    YaadRakhoButton(
                                        text = stringResource(R.string.btn_save_item_title),
                                        secondaryText = stringResource(R.string.btn_save_item_hi),
                                        icon = Icons.Filled.AddAPhoto,
                                        containerColor = DeepGreen,
                                        onClick = onSaveNewClick,
                                        testTag = "empty_save_item_button"
                                    )
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("saved_items_grid"),
                            contentPadding = PaddingValues(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(
                                items = displayedItems,
                                key = { it.id }
                            ) { item ->
                                SavedItemGridCard(
                                    item = item,
                                    isArchivedView = showArchived,
                                    onCardClick = {
                                        triggerHaptic()
                                        onItemClick(item.id)
                                    },
                                    onManageClick = { itemPendingAction = item }
                                )
                            }
                        }
                    }
                }
            }

            if (!userEmail.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.signed_in_as, userEmail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            YaadRakhoOutlinedButton(
                text = stringResource(R.string.btn_sign_out),
                icon = Icons.AutoMirrored.Filled.Logout,
                borderColor = DarkSlate,
                contentColor = DarkSlate,
                onClick = onSignOut,
                testTag = "sign_out_button"
            )
        }
    }

    val pending = itemPendingAction
    if (pending != null) {
        AlertDialog(
            onDismissRequest = { itemPendingAction = null },
            containerColor = WarmCardSurface,
            title = {
                Text(
                    text = stringResource(R.string.dialog_delete_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = DarkCharcoal
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = stringResource(R.string.dialog_delete_body, pending.title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = DarkCharcoal
                    )

                    if (!pending.archived) {
                        YaadRakhoButton(
                            text = stringResource(R.string.btn_archive_action),
                            icon = Icons.Filled.Archive,
                            containerColor = DeepBlue,
                            testTag = "dialog_archive_button",
                            onClick = {
                                onArchiveItem(pending.id, true)
                                itemPendingAction = null
                            }
                        )
                    } else {
                        YaadRakhoButton(
                            text = stringResource(R.string.btn_restore_action),
                            icon = Icons.Filled.Restore,
                            containerColor = DeepGreen,
                            testTag = "dialog_restore_button",
                            onClick = {
                                onArchiveItem(pending.id, false)
                                itemPendingAction = null
                            }
                        )
                    }

                    YaadRakhoButton(
                        text = stringResource(R.string.btn_confirm_delete),
                        icon = Icons.Filled.Delete,
                        containerColor = DeepCrimson,
                        testTag = "dialog_delete_button",
                        onClick = {
                            onDeleteItem(pending)
                            itemPendingAction = null
                        }
                    )

                    YaadRakhoOutlinedButton(
                        text = stringResource(R.string.btn_cancel),
                        testTag = "dialog_cancel_button",
                        onClick = { itemPendingAction = null }
                    )
                }
            },
            confirmButton = {}
        )
    }
}

@Composable
private fun SavedItemGridCard(
    item: CloudSavedItem,
    isArchivedView: Boolean,
    onCardClick: () -> Unit,
    onManageClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_item_card_${item.id}")
            .clickable(onClick = onCardClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
        border = BorderStroke(2.dp, CrispBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val imageModel: Any = if (File(item.photoPath).exists()) {
                File(item.photoPath)
            } else {
                item.photoUrl ?: File(item.photoPath)
            }
            AsyncImage(
                model = imageModel,
                contentDescription = item.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop
            )

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = DarkCharcoal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = item.locationDescription,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 22.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            YaadRakhoOutlinedButton(
                text = if (isArchivedView) {
                    stringResource(R.string.btn_restore_action)
                } else {
                    stringResource(R.string.btn_archive_item)
                },
                icon = if (isArchivedView) Icons.Filled.Restore else Icons.Filled.Delete,
                borderColor = if (isArchivedView) DeepGreen else DeepCrimson,
                contentColor = if (isArchivedView) DeepGreen else DeepCrimson,
                onClick = onManageClick,
                testTag = "delete_item_${item.id}"
            )
        }
    }
}
