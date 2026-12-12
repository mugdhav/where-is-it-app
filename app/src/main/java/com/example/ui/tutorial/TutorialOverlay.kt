package com.example.ui.tutorial

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.media.TutorialVoiceNarrator
import com.example.ui.components.YaadRakhoButton
import com.example.ui.components.YaadRakhoOutlinedButton
import com.example.ui.components.rememberGentleHaptic
import com.example.ui.theme.CrispBorder
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DarkSlate
import com.example.ui.theme.DarkSlateLight
import com.example.ui.theme.DeepBlue
import com.example.ui.theme.DeepBlueLight
import com.example.ui.theme.DeepGreen
import com.example.ui.theme.DeepGreenLight
import com.example.ui.theme.PureWhite
import com.example.ui.theme.WarmCardSurface
import com.example.ui.theme.WarmOffWhite
import kotlinx.coroutines.launch

@Composable
fun TutorialOverlay(
    visible: Boolean,
    onDismiss: (completed: Boolean) -> Unit,
    onTryFeature: (TutorialHighlightTarget) -> Unit,
    onSlideDisplayed: (slideId: String, pageIndex: Int, language: TutorialLanguage) -> Unit,
    onVoicePlaybackToggled: (enabled: Boolean, slideId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val triggerHaptic = rememberGentleHaptic()

    val narrator = remember { TutorialVoiceNarrator(context) }
    val isSpeaking by narrator.isSpeaking.collectAsStateWithLifecycle()

    var selectedLanguage by remember { mutableStateOf(TutorialLanguage.ENGLISH) }
    var isVoiceEnabled by remember { mutableStateOf(true) }
    var isExportingPdf by remember { mutableStateOf(false) }
    var pdfStatusMessage by remember { mutableStateOf<String?>(null) }

    val slides = TutorialDeckContent.slides
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { slides.size })

    BackHandler(enabled = visible) {
        narrator.stop()
        onDismiss(false)
    }

    DisposableEffect(Unit) {
        onDispose {
            narrator.release()
        }
    }

    LaunchedEffect(visible) {
        if (!visible) {
            narrator.stop()
            pdfStatusMessage = null
        } else {
            pagerState.scrollToPage(0)
        }
    }

    LaunchedEffect(visible, pagerState.currentPage, selectedLanguage, isVoiceEnabled) {
        if (visible) {
            val slide = slides[pagerState.currentPage]
            onSlideDisplayed(slide.id, pagerState.currentPage, selectedLanguage)
            if (isVoiceEnabled) {
                narrator.speak(slide.voiceScriptFor(selectedLanguage), selectedLanguage)
            } else {
                narrator.stop()
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(initialScale = 0.96f),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkCharcoal.copy(alpha = 0.78f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
                    .testTag("tutorial_overlay_card"),
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = WarmOffWhite),
                border = BorderStroke(3.dp, CrispBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Top Bar: Step dots + PDF Download + Voice Mute/Unmute + Close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            slides.forEachIndexed { idx, _ ->
                                val active = idx == pagerState.currentPage
                                val pillWidth by animateDpAsState(
                                    targetValue = if (active) 24.dp else 10.dp,
                                    label = "dotWidth"
                                )
                                Box(
                                    modifier = Modifier
                                        .height(10.dp)
                                        .width(pillWidth)
                                        .clip(CircleShape)
                                        .background(if (active) DeepBlue else CrispBorder.copy(alpha = 0.35f))
                                )
                            }
                            Text(
                                text = "${pagerState.currentPage + 1}/${slides.size}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = DarkCharcoal,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (isExportingPdf) return@OutlinedButton
                                    triggerHaptic()
                                    isExportingPdf = true
                                    pdfStatusMessage = null
                                    scope.launch {
                                        val exportResult = TutorialPdfExporter.exportTutorialDeckPdf(
                                            context = context,
                                            language = selectedLanguage
                                        )
                                        isExportingPdf = false
                                        exportResult.onSuccess { exported ->
                                            pdfStatusMessage = if (exported.savedToDownloads) {
                                                context.getString(R.string.tutorial_pdf_saved)
                                            } else {
                                                context.getString(R.string.tutorial_pdf_ready_share)
                                            }
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "application/pdf"
                                                putExtra(Intent.EXTRA_STREAM, exported.shareUri)
                                                putExtra(
                                                    Intent.EXTRA_SUBJECT,
                                                    context.getString(R.string.tutorial_pdf_ready_share)
                                                )
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            runCatching {
                                                context.startActivity(
                                                    Intent.createChooser(
                                                        shareIntent,
                                                        context.getString(R.string.tutorial_pdf_ready_share)
                                                    )
                                                )
                                            }
                                        }.onFailure {
                                            pdfStatusMessage = context.getString(R.string.tutorial_pdf_failed)
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(2.dp, DeepGreen),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = DeepGreenLight,
                                    contentColor = DeepGreen
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("tutorial_download_pdf_button")
                            ) {
                                if (isExportingPdf) {
                                    CircularProgressIndicator(
                                        color = DeepGreen,
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.PictureAsPdf,
                                        contentDescription = stringResource(R.string.cd_download_tutorial_pdf),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.tutorial_btn_pdf),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }

                            IconButton(
                                onClick = {
                                    triggerHaptic()
                                    val nextState = !isVoiceEnabled
                                    isVoiceEnabled = nextState
                                    val currentSlide = slides[pagerState.currentPage]
                                    onVoicePlaybackToggled(nextState, currentSlide.id)
                                    if (!nextState) {
                                        narrator.stop()
                                    } else {
                                        narrator.speak(
                                            currentSlide.voiceScriptFor(selectedLanguage),
                                            selectedLanguage
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(if (isVoiceEnabled) DeepBlueLight else DarkSlateLight)
                                    .testTag("tutorial_voice_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isVoiceEnabled) {
                                        Icons.AutoMirrored.Filled.VolumeUp
                                    } else {
                                        Icons.AutoMirrored.Filled.VolumeOff
                                    },
                                    contentDescription = stringResource(R.string.cd_toggle_tutorial_voice),
                                    tint = if (isVoiceEnabled) DeepBlue else DarkSlate,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    triggerHaptic()
                                    narrator.stop()
                                    onDismiss(false)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(WarmCardSurface)
                                    .border(2.dp, CrispBorder, CircleShape)
                                    .testTag("tutorial_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_close_tutorial),
                                    tint = DarkCharcoal,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }

                    if (!pdfStatusMessage.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = DeepGreenLight,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = pdfStatusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                color = DeepGreen,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Trilingual Language Selector Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TutorialLanguage.entries.forEach { lang ->
                            val selected = lang == selectedLanguage
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) DarkCharcoal else WarmCardSurface,
                                border = BorderStroke(2.dp, if (selected) DarkCharcoal else CrispBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        triggerHaptic()
                                        selectedLanguage = lang
                                    }
                                    .testTag("tutorial_lang_${lang.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = lang.chipLabel,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (selected) PureWhite else DarkCharcoal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Swipeable Slide Deck Pager
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) { pageIndex ->
                        val slide = slides[pageIndex]
                        TutorialSlidePage(
                            slide = slide,
                            language = selectedLanguage,
                            isVoiceEnabled = isVoiceEnabled,
                            isSpeaking = isSpeaking,
                            onReplayOrPauseVoice = {
                                triggerHaptic()
                                if (isSpeaking) {
                                    narrator.stop()
                                } else {
                                    isVoiceEnabled = true
                                    narrator.speak(
                                        slide.voiceScriptFor(selectedLanguage),
                                        selectedLanguage
                                    )
                                }
                            },
                            onTryFeature = {
                                triggerHaptic()
                                narrator.stop()
                                onTryFeature(slide.target)
                            }
                        )
                    }

                    // Large Accessible Navigation Footer (>= 72dp targets, 16dp spacing)
                    val isFirstPage = pagerState.currentPage == 0
                    val isLastPage = pagerState.currentPage == slides.lastIndex

                    if (isFirstPage) {
                        YaadRakhoButton(
                            text = stringResource(R.string.tutorial_btn_next),
                            icon = Icons.AutoMirrored.Filled.ArrowForward,
                            containerColor = DeepBlue,
                            minHeightDp = 72,
                            testTag = "tutorial_next_done_button",
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(1)
                                }
                            }
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            YaadRakhoOutlinedButton(
                                text = stringResource(R.string.tutorial_btn_prev),
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                modifier = Modifier.weight(0.85f),
                                testTag = "tutorial_prev_button",
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    }
                                }
                            )

                            YaadRakhoButton(
                                text = if (isLastPage) {
                                    stringResource(R.string.tutorial_btn_done)
                                } else {
                                    stringResource(R.string.tutorial_btn_next)
                                },
                                icon = if (isLastPage) {
                                    Icons.Filled.CheckCircle
                                } else {
                                    Icons.AutoMirrored.Filled.ArrowForward
                                },
                                containerColor = if (isLastPage) DeepGreen else DeepBlue,
                                minHeightDp = 72,
                                modifier = Modifier.weight(1.3f),
                                testTag = "tutorial_next_done_button",
                                onClick = {
                                    if (isLastPage) {
                                        narrator.stop()
                                        onDismiss(true)
                                    } else {
                                        scope.launch {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TutorialSlidePage(
    slide: TutorialSlide,
    language: TutorialLanguage,
    isVoiceEnabled: Boolean,
    isSpeaking: Boolean,
    onReplayOrPauseVoice: () -> Unit,
    onTryFeature: () -> Unit
) {
    val (accentColor, accentBg) = when (slide.accent) {
        TutorialAccent.GREEN -> DeepGreen to DeepGreenLight
        TutorialAccent.BLUE -> DeepBlue to DeepBlueLight
        TutorialAccent.SLATE -> DarkSlate to DarkSlateLight
    }

    val drawableRes = when (slide.id) {
        "save_item" -> R.drawable.img_slide_save
        "find_item" -> R.drawable.img_slide_find
        "all_items" -> R.drawable.img_slide_browse
        else -> R.drawable.img_empty_items
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accentBg
            ) {
                Text(
                    text = slide.stepLabelFor(language),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            // Replay / Pause audio chip
            OutlinedButton(
                onClick = onReplayOrPauseVoice,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(2.dp, accentColor),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = WarmCardSurface,
                    contentColor = accentColor
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("tutorial_replay_voice")
            ) {
                Icon(
                    imageVector = if (isSpeaking) Icons.Filled.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isSpeaking) {
                        stringResource(R.string.tutorial_btn_stop_voice)
                    } else {
                        stringResource(R.string.tutorial_btn_listen_again)
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }

        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = slide.titleFor(language),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(20.dp))
                .border(2.dp, CrispBorder, RoundedCornerShape(20.dp)),
            contentScale = ContentScale.Crop
        )

        if (isVoiceEnabled && isSpeaking) {
            Text(
                text = stringResource(R.string.tutorial_voice_speaking),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = DeepBlue
            )
        }

        Text(
            text = slide.titleFor(language),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 32.sp
            ),
            color = DarkCharcoal
        )

        Text(
            text = slide.bodyFor(language),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 22.sp,
                lineHeight = 30.sp
            ),
            color = DarkCharcoal
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = accentBg),
            border = BorderStroke(1.5.dp, accentColor)
        ) {
            Text(
                text = slide.exampleTipFor(language),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = accentColor,
                modifier = Modifier.padding(14.dp)
            )
        }

        val spotlight = slide.spotlightLabelFor(language)
        if (spotlight.isNotBlank() && slide.target != TutorialHighlightTarget.NONE) {
            val targetIcon = when (slide.target) {
                TutorialHighlightTarget.SAVE_BUTTON -> Icons.Filled.AddAPhoto
                TutorialHighlightTarget.FIND_BUTTON -> Icons.Filled.Mic
                TutorialHighlightTarget.ALL_ITEMS_BUTTON -> Icons.Filled.PhotoLibrary
                TutorialHighlightTarget.NONE -> Icons.Filled.PlayArrow
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = WarmCardSurface),
                border = BorderStroke(2.dp, accentColor)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = targetIcon,
                            contentDescription = null,
                            tint = PureWhite,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Text(
                        text = spotlight,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = DarkCharcoal,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onTryFeature,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = PureWhite
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tutorial_try_${slide.id}")
                    ) {
                        Text(
                            text = stringResource(R.string.tutorial_btn_try_now),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }
}
