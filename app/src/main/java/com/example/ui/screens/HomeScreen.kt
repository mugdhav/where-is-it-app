package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.YaadRakhoButton
import com.example.ui.components.rememberGentleHaptic
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DarkSlate
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.DeepBlueLight
import com.example.ui.theme.DeepGreen
import com.example.ui.theme.WarmOffWhite

@Composable
fun HomeScreen(
    onSaveItemClick: () -> Unit,
    onFindItemClick: () -> Unit,
    onAllItemsClick: () -> Unit,
    onOpenTutorialClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val triggerHaptic = rememberGentleHaptic()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(WarmOffWhite)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 36.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )

                    OutlinedButton(
                        onClick = {
                            triggerHaptic()
                            onOpenTutorialClick()
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(2.dp, DeepBlue),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = DeepBlueLight,
                            contentColor = DeepBlue
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("home_tutorial_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = stringResource(R.string.cd_open_tutorial),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_open_tutorial),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = DeepBlue
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.home_subtitle),
                    style = MaterialTheme.typography.bodyLarge,
                    color = DarkCharcoal.copy(alpha = 0.78f)
                )
            }

            YaadRakhoButton(
                text = stringResource(R.string.btn_save_item_title),
                secondaryText = stringResource(R.string.btn_save_item_hi),
                icon = Icons.Filled.AddAPhoto,
                containerColor = DeepGreen,
                onClick = onSaveItemClick,
                modifier = Modifier.weight(1f),
                testTag = "home_save_item_button"
            )

            YaadRakhoButton(
                text = stringResource(R.string.btn_find_item_title),
                secondaryText = stringResource(R.string.btn_find_item_hi),
                icon = Icons.Filled.Mic,
                containerColor = DeepBlue,
                onClick = onFindItemClick,
                modifier = Modifier.weight(1f),
                testTag = "home_find_item_button"
            )

            YaadRakhoButton(
                text = stringResource(R.string.btn_all_items_title),
                secondaryText = stringResource(R.string.btn_all_items_hi),
                icon = Icons.Filled.PhotoLibrary,
                containerColor = DarkSlate,
                onClick = onAllItemsClick,
                modifier = Modifier.weight(1f),
                testTag = "home_all_items_button"
            )
        }
    }
}
