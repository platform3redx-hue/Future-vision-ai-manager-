package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.GeneratedPoster
import com.example.model.PosterErrorInfo
import com.example.model.SelectedGalleryMedia
import com.example.model.WorkflowStage
import com.example.ui.components.AdminApprovalCard
import com.example.ui.components.CheckDetailsSection
import com.example.ui.components.ComposeStageCard
import com.example.ui.components.FloatingVoiceAssistantOverlay
import com.example.ui.components.GeneratingStageCard
import com.example.ui.components.HeroHeaderCard
import com.example.ui.components.PolicyModalSheet
import com.example.ui.components.PublishFailedCard
import com.example.ui.components.PublishedClearedCard
import com.example.ui.components.PublishingStageCard
import com.example.ui.components.ScheduledQueuePanel
import com.example.ui.components.StudioAtmosphericBackdrop
import com.example.ui.components.StudioSettingsModalSheet
import com.example.ui.components.TelegramChannelCard
import com.example.ui.components.TemporaryPreviewCard
import com.example.ui.components.WorkflowStepper
import com.example.ui.components.premiumGlassBorder
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GoldInkDark
import com.example.data.TelegramConfig
import com.example.viewmodel.ManagerViewModel
import com.example.viewmodel.StudioTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ManagerScreen(
    viewModel: ManagerViewModel = viewModel()
) {
    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val workflowStage by viewModel.workflowStage.collectAsStateWithLifecycle()
    val generationError by viewModel.generationError.collectAsStateWithLifecycle()
    val channelCheckState by viewModel.channelCheckState.collectAsStateWithLifecycle()
    val groupDiscoveryState by viewModel.groupDiscoveryState.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val pollResultsState by viewModel.pollResultsState.collectAsStateWithLifecycle()
    val composerPoster by viewModel.composerPoster.collectAsStateWithLifecycle()
    val isGeneratingPoster by viewModel.isGeneratingPoster.collectAsStateWithLifecycle()
    val isEnhancingPoster by viewModel.isEnhancingPoster.collectAsStateWithLifecycle()
    val posterError by viewModel.posterError.collectAsStateWithLifecycle()
    val quizSourceImages by viewModel.quizSourceImages.collectAsStateWithLifecycle()
    val isLoadingSourceImage by viewModel.isLoadingSourceImage.collectAsStateWithLifecycle()
    val sourceImageLoadProgress by viewModel.sourceImageLoadProgress.collectAsStateWithLifecycle()
    val sourceImageCompressionBadge by viewModel.sourceImageCompressionBadge.collectAsStateWithLifecycle()
    val sourceImageError by viewModel.sourceImageError.collectAsStateWithLifecycle()
    val selectedGalleryMedia by viewModel.selectedGalleryMedia.collectAsStateWithLifecycle()
    val isLoadingGalleryMedia by viewModel.isLoadingGalleryMedia.collectAsStateWithLifecycle()
    val galleryMediaError by viewModel.galleryMediaError.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val studioSettings by viewModel.studioSettings.collectAsStateWithLifecycle()
    val geminiSpeedCheckState by viewModel.geminiSpeedCheckState.collectAsStateWithLifecycle()
    val keyStatuses by viewModel.keyStatuses.collectAsStateWithLifecycle()
    val testingKeyFingerprints by viewModel.testingKeyFingerprints.collectAsStateWithLifecycle()
    val lastAiProviderBadge by viewModel.lastAiProviderBadge.collectAsStateWithLifecycle()
    val scheduledJobs by viewModel.scheduledJobs.collectAsStateWithLifecycle()
    val assistantState by viewModel.assistantState.collectAsStateWithLifecycle()

    val hasCustomBotApiUrl = TelegramConfig.isCustomLocalBotApi(studioSettings.effectiveTelegramBaseUrl())
    val hasWebhookConfigured = studioSettings.schedulerWebhookUrl.isNotBlank()
    val dailyPosterCount = studioSettings.todayPosterCount()

    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleAssistantListening()
        } else {
            viewModel.onAssistantMicPermissionDenied()
        }
    }
    val handleAssistantMicClick: () -> Unit = {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            viewModel.toggleAssistantListening()
        } else {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val assistantNotesPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachAssistantNote(uri)
        }
    }
    val launchAssistantNotesPicker: () -> Unit = {
        assistantNotesPickerLauncher.launch(
            arrayOf("image/*", "application/pdf", "text/*")
        )
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeToastMessage()
    }

    val quizGalleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.attachQuizSourceImages(uris)
        }
    }
    val launchQuizGalleryPicker: () -> Unit = {
        quizGalleryPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val quizFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.attachQuizSourceImages(uris)
        }
    }
    val launchQuizFolderPicker: () -> Unit = {
        quizFolderPickerLauncher.launch(arrayOf("image/*"))
    }

    val galleryMediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachGalleryMedia(uri)
        }
    }
    val launchGalleryMediaPicker: () -> Unit = {
        galleryMediaPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
        )
    }

    var pendingPosterToSave by remember { mutableStateOf<GeneratedPoster?>(null) }
    val savePosterLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/*")
    ) { uri ->
        val poster = pendingPosterToSave
        pendingPosterToSave = null
        if (uri != null && poster != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(poster.imageBytes)
                            out.flush()
                        } != null
                    } catch (_: Exception) {
                        false
                    }
                }
                if (saved) {
                    snackbarHostState.showSnackbar("Poster downloaded!")
                } else {
                    snackbarHostState.showSnackbar("Could not save poster to that location.")
                }
            }
        }
    }
    val launchPosterDownload: (GeneratedPoster) -> Unit = { poster ->
        pendingPosterToSave = poster
        savePosterLauncher.launch("future_vision_poster_${System.currentTimeMillis()}.${poster.fileExtension}")
    }

    var showPolicySheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    // Hardware/gesture back handling
    BackHandler(enabled = assistantState.isPanelOpen) {
        viewModel.closeAssistantPanel()
    }
    BackHandler(enabled = activeTab == StudioTab.CHECK_DETAILS && !assistantState.isPanelOpen) {
        viewModel.selectTab(StudioTab.BROADCAST)
    }
    BackHandler(enabled = activeTab == StudioTab.BROADCAST && workflowStage is WorkflowStage.TemporaryPreview && !assistantState.isPanelOpen) {
        showDiscardDialog = true
    }
    BackHandler(enabled = activeTab == StudioTab.BROADCAST && workflowStage is WorkflowStage.AdminApproval && !assistantState.isPanelOpen) {
        viewModel.backToPreview()
    }
    BackHandler(enabled = activeTab == StudioTab.BROADCAST && workflowStage is WorkflowStage.PublishFailed && !assistantState.isPanelOpen) {
        viewModel.backToPreview()
    }
    BackHandler(enabled = activeTab == StudioTab.BROADCAST && workflowStage is WorkflowStage.PublishedAndCleared && !assistantState.isPanelOpen) {
        viewModel.startFreshAfterReceipt()
    }

    val handleCopyLeaderboard: () -> Unit = {
        val text = viewModel.formatCurrentLeaderboardForTelegram()
        clipboardManager.setText(AnnotatedString(text))
        scope.launch {
            snackbarHostState.showSnackbar("Leaderboard copied! Paste it into Telegram.")
        }
    }

    StudioAtmosphericBackdrop {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
            ) {
            BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWideLayout = maxWidth >= 720.dp
            val scrollState = rememberScrollState()

            if (isWideLayout) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 1120.dp)
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        HeroHeaderCard(
                            onOpenPolicySheet = { showPolicySheet = true },
                            onOpenSettingsSheet = { showSettingsSheet = true }
                        )
                        StudioTabSwitcher(
                            activeTab = activeTab,
                            trackedCount = pollResultsState.totalSyncedAnswers,
                            onSelectTab = viewModel::selectTab
                        )
                        TelegramChannelCard(
                            isGeminiKeyConfigured = viewModel.isGeminiKeyConfigured,
                            isBotTokenConfigured = viewModel.isBotTokenConfigured,
                            botTokenValidationError = viewModel.botTokenValidationError,
                            targetChatId = formState.targetChatIdInput,
                            savedGroupName = formState.savedGroupName,
                            onTargetChatIdChange = viewModel::updateTargetChatId,
                            channelCheckState = channelCheckState,
                            groupDiscoveryState = groupDiscoveryState,
                            onDiscoverGroups = viewModel::discoverTelegramGroups,
                            onSelectGroup = viewModel::selectAndSaveDiscoveredGroup,
                            onVerifyGroup = viewModel::verifyTelegramGroup,
                            isCustomBotApiActive = hasCustomBotApiUrl,
                            enabled = workflowStage !is WorkflowStage.Publishing
                        )
                        ScheduledQueuePanel(
                            jobs = scheduledJobs,
                            onSendNow = viewModel::sendScheduledJobNow,
                            onCancelJob = viewModel::cancelScheduledJob,
                            onRetryJob = viewModel::retryScheduledJob,
                            onDeleteJob = viewModel::deleteScheduledJob,
                            onClearFinished = viewModel::clearFinishedScheduledJobs
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1.25f)
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (activeTab == StudioTab.BROADCAST) {
                            WorkflowStepper(stage = workflowStage)
                            WorkflowStageContent(
                                stage = workflowStage,
                                viewModel = viewModel,
                                formState = formState,
                                generationError = generationError,
                                composerPoster = composerPoster,
                                isGeneratingPoster = isGeneratingPoster,
                                isEnhancingPoster = isEnhancingPoster,
                                posterErrorInfo = posterError,
                                quizSourceImages = quizSourceImages,
                                isLoadingSourceImage = isLoadingSourceImage,
                                sourceImageLoadProgress = sourceImageLoadProgress,
                                sourceImageCompressionBadge = sourceImageCompressionBadge,
                                sourceImageError = sourceImageError,
                                selectedGalleryMedia = selectedGalleryMedia,
                                isLoadingGalleryMedia = isLoadingGalleryMedia,
                                galleryMediaError = galleryMediaError,
                                dailyPosterCount = dailyPosterCount,
                                lastPosterProviderLabel = studioSettings.lastPosterProviderLabel,
                                hasCustomBotApiUrl = hasCustomBotApiUrl,
                                hasWebhookConfigured = hasWebhookConfigured,
                                onOpenSettingsSheet = { showSettingsSheet = true },
                                onPickQuizImagesGallery = launchQuizGalleryPicker,
                                onPickQuizImagesFolder = launchQuizFolderPicker,
                                onPickGalleryMedia = launchGalleryMediaPicker,
                                onDownloadPoster = launchPosterDownload,
                                onRequestDiscard = { showDiscardDialog = true },
                                onOpenCheckDetails = { viewModel.selectTab(StudioTab.CHECK_DETAILS) }
                            )
                        } else {
                            CheckDetailsSection(
                                state = pollResultsState,
                                isBotTokenConfigured = viewModel.isBotTokenConfigured,
                                botTokenValidationError = viewModel.botTokenValidationError,
                                onSyncLiveResults = viewModel::syncLivePollResults,
                                onRegradeSavedResponses = viewModel::regradeSavedPollResponses,
                                onSelectTopic = viewModel::selectResultsTopic,
                                onCopyLeaderboard = handleCopyLeaderboard,
                                onDeleteTopicData = viewModel::deleteResultsData,
                                onResetAnswerKeys = viewModel::resetTrackedAnswerKeys
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    HeroHeaderCard(
                        onOpenPolicySheet = { showPolicySheet = true },
                        onOpenSettingsSheet = { showSettingsSheet = true }
                    )

                    StudioTabSwitcher(
                        activeTab = activeTab,
                        trackedCount = pollResultsState.totalSyncedAnswers,
                        onSelectTab = viewModel::selectTab
                    )

                    AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "studio_tab_content"
                    ) { currentTab ->
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            when (currentTab) {
                                StudioTab.BROADCAST -> {
                                    WorkflowStepper(stage = workflowStage)

                                    TelegramChannelCard(
                                        isGeminiKeyConfigured = viewModel.isGeminiKeyConfigured,
                                        isBotTokenConfigured = viewModel.isBotTokenConfigured,
                                        botTokenValidationError = viewModel.botTokenValidationError,
                                        targetChatId = formState.targetChatIdInput,
                                        savedGroupName = formState.savedGroupName,
                                        onTargetChatIdChange = viewModel::updateTargetChatId,
                                        channelCheckState = channelCheckState,
                                        groupDiscoveryState = groupDiscoveryState,
                                        onDiscoverGroups = viewModel::discoverTelegramGroups,
                                        onSelectGroup = viewModel::selectAndSaveDiscoveredGroup,
                                        onVerifyGroup = viewModel::verifyTelegramGroup,
                                        isCustomBotApiActive = hasCustomBotApiUrl,
                                        enabled = workflowStage !is WorkflowStage.Publishing
                                    )

                                    WorkflowStageContent(
                                        stage = workflowStage,
                                        viewModel = viewModel,
                                        formState = formState,
                                        generationError = generationError,
                                        composerPoster = composerPoster,
                                        isGeneratingPoster = isGeneratingPoster,
                                        isEnhancingPoster = isEnhancingPoster,
                                        posterErrorInfo = posterError,
                                        quizSourceImages = quizSourceImages,
                                        isLoadingSourceImage = isLoadingSourceImage,
                                        sourceImageLoadProgress = sourceImageLoadProgress,
                                        sourceImageCompressionBadge = sourceImageCompressionBadge,
                                        sourceImageError = sourceImageError,
                                        selectedGalleryMedia = selectedGalleryMedia,
                                        isLoadingGalleryMedia = isLoadingGalleryMedia,
                                        galleryMediaError = galleryMediaError,
                                        dailyPosterCount = dailyPosterCount,
                                        lastPosterProviderLabel = studioSettings.lastPosterProviderLabel,
                                        lastAiProviderBadge = lastAiProviderBadge,
                                        quotaSaverMode = studioSettings.quotaSaverMode,
                                        hasCustomBotApiUrl = hasCustomBotApiUrl,
                                        hasWebhookConfigured = hasWebhookConfigured,
                                        onOpenSettingsSheet = { showSettingsSheet = true },
                                        onPickQuizImagesGallery = launchQuizGalleryPicker,
                                        onPickQuizImagesFolder = launchQuizFolderPicker,
                                        onPickGalleryMedia = launchGalleryMediaPicker,
                                        onDownloadPoster = launchPosterDownload,
                                        onRequestDiscard = { showDiscardDialog = true },
                                        onOpenCheckDetails = { viewModel.selectTab(StudioTab.CHECK_DETAILS) }
                                    )

                                    ScheduledQueuePanel(
                                        jobs = scheduledJobs,
                                        onSendNow = viewModel::sendScheduledJobNow,
                                        onCancelJob = viewModel::cancelScheduledJob,
                                        onRetryJob = viewModel::retryScheduledJob,
                                        onDeleteJob = viewModel::deleteScheduledJob,
                                        onClearFinished = viewModel::clearFinishedScheduledJobs
                                    )
                                }

                                StudioTab.CHECK_DETAILS -> {
                                    CheckDetailsSection(
                                        state = pollResultsState,
                                        isBotTokenConfigured = viewModel.isBotTokenConfigured,
                                        botTokenValidationError = viewModel.botTokenValidationError,
                                        onSyncLiveResults = viewModel::syncLivePollResults,
                                        onRegradeSavedResponses = viewModel::regradeSavedPollResponses,
                                        onSelectTopic = viewModel::selectResultsTopic,
                                        onCopyLeaderboard = handleCopyLeaderboard,
                                        onDeleteTopicData = viewModel::deleteResultsData,
                                        onResetAnswerKeys = viewModel::resetTrackedAnswerKeys
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(88.dp))
                }
            }
        }

        // Global Floating Female AI Voice Avatar Assistant across all tabs
        FloatingVoiceAssistantOverlay(
            state = assistantState,
            onTogglePanel = viewModel::toggleAssistantPanel,
            onClosePanel = viewModel::closeAssistantPanel,
            onToggleVoice = viewModel::setAssistantVoiceEnabled,
            onMicClick = handleAssistantMicClick,
            onStopSpeakingClick = viewModel::stopAssistantSpeaking,
            onAttachNotesClick = launchAssistantNotesPicker,
            onRemoveAttachedNote = viewModel::removeAssistantNote,
            onSubmitTextCommand = viewModel::submitAssistantCommand
        )
        }
        }
    }

    if (showPolicySheet) {
        PolicyModalSheet(onDismiss = { showPolicySheet = false })
    }

    if (showSettingsSheet) {
        StudioSettingsModalSheet(
            settings = studioSettings,
            hasPrimaryGeminiKey = viewModel.isGeminiKeyConfigured,
            primaryGeminiKeyOrNull = viewModel.getPrimaryGeminiKeyOrNull(),
            keyStatuses = keyStatuses,
            testingKeyFingerprints = testingKeyFingerprints,
            speedCheckState = geminiSpeedCheckState,
            onTestKeySpeed = viewModel::testGeminiKeySpeed,
            onTestSingleKey = viewModel::testSingleGeminiKey,
            onAddExtraGeminiKey = viewModel::addExtraGeminiKey,
            onAddExtraGeminiKeysBulk = viewModel::addExtraGeminiKeysBulk,
            onRemoveExtraGeminiKey = viewModel::removeExtraGeminiKey,
            onSaveProviderSettings = viewModel::saveProviderSettings,
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard Temporary Draft?") },
            text = {
                Text("This draft exists only in temporary memory. Rejecting will immediately clear it and cannot be recovered.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        viewModel.rejectAndClearDraft()
                    }
                ) {
                    Text("Reject & Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep Editing")
                }
            }
        )
    }
}

@Composable
private fun StudioTabSwitcher(
    activeTab: StudioTab,
    trackedCount: Int,
    onSelectTab: (StudioTab) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = premiumGlassBorder(accentGold = false)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StudioTab.entries.forEach { tab ->
                val isSelected = activeTab == tab
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) GoldInkDark else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "tab_content_color"
                )
                val labelText = if (tab == StudioTab.CHECK_DETAILS && trackedCount > 0) {
                    "${tab.label} ($trackedCount)"
                } else {
                    tab.label
                }
                val tabModifier = if (isSelected) {
                    Modifier.background(
                        brush = Brush.horizontalGradient(
                            colors = listOf(ChampagneGold, BurnishedGold)
                        ),
                        shape = RoundedCornerShape(16.dp)
                    )
                } else {
                    Modifier.background(
                        color = Color.Transparent,
                        shape = RoundedCornerShape(16.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .then(tabModifier)
                        .clickable { onSelectTab(tab) }
                        .testTag("tab_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = if (tab == StudioTab.BROADCAST) {
                                Icons.Rounded.AutoAwesome
                            } else {
                                Icons.Rounded.Assessment
                            },
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = labelText,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkflowStageContent(
    stage: WorkflowStage,
    viewModel: ManagerViewModel,
    formState: com.example.viewmodel.ComposerFormState,
    generationError: String?,
    composerPoster: GeneratedPoster?,
    isGeneratingPoster: Boolean,
    isEnhancingPoster: Boolean,
    posterErrorInfo: PosterErrorInfo?,
    quizSourceImages: List<com.example.model.QuizSourceImage>,
    isLoadingSourceImage: Boolean,
    sourceImageLoadProgress: String?,
    sourceImageCompressionBadge: String? = null,
    sourceImageError: String?,
    selectedGalleryMedia: SelectedGalleryMedia?,
    isLoadingGalleryMedia: Boolean,
    galleryMediaError: String?,
    dailyPosterCount: Int,
    lastPosterProviderLabel: String,
    lastAiProviderBadge: String = "",
    quotaSaverMode: Boolean = true,
    hasCustomBotApiUrl: Boolean,
    hasWebhookConfigured: Boolean,
    onOpenSettingsSheet: () -> Unit,
    onPickQuizImagesGallery: () -> Unit,
    onPickQuizImagesFolder: () -> Unit,
    onPickGalleryMedia: () -> Unit,
    onDownloadPoster: (GeneratedPoster) -> Unit,
    onRequestDiscard: () -> Unit,
    onOpenCheckDetails: () -> Unit
) {
    AnimatedContent(
        targetState = stage,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        contentKey = { it::class },
        label = "workflow_stage"
    ) { currentStage ->
        when (currentStage) {
            is WorkflowStage.Compose -> {
                ComposeStageCard(
                    form = formState,
                    errorMessage = generationError,
                    composerPoster = composerPoster,
                    isGeneratingPoster = isGeneratingPoster,
                    isEnhancingPoster = isEnhancingPoster,
                    posterErrorInfo = posterErrorInfo,
                    quizSourceImages = quizSourceImages,
                    isLoadingSourceImage = isLoadingSourceImage,
                    sourceImageLoadProgress = sourceImageLoadProgress,
                    sourceImageCompressionBadge = sourceImageCompressionBadge,
                    sourceImageError = sourceImageError,
                    selectedGalleryMedia = selectedGalleryMedia,
                    isLoadingGalleryMedia = isLoadingGalleryMedia,
                    galleryMediaError = galleryMediaError,
                    onSelectContentType = viewModel::selectContentType,
                    onTopicChange = viewModel::updateTopicPrompt,
                    onAudienceChange = viewModel::updateAudience,
                    onSelectCategory = viewModel::selectNoticeCategory,
                    onSelectDifficulty = viewModel::selectQuizDifficulty,
                    onQuestionCountChange = viewModel::updateQuizQuestionCount,
                    onSelectPosterModel = viewModel::selectPosterModel,
                    onPosterPromptChange = viewModel::updatePosterPrompt,
                    onEnhancePosterPromptClick = viewModel::enhancePosterPrompt,
                    onGeneratePosterClick = viewModel::generateNoticePoster,
                    onSwitchFallbackPosterModel = viewModel::retryPosterWithFallback,
                    onDownloadPosterClick = onDownloadPoster,
                    onApprovePosterClick = viewModel::approveNoticeWithPoster,
                    onRemovePosterClick = viewModel::removeNoticePoster,
                    onPickQuizImagesGalleryClick = onPickQuizImagesGallery,
                    onPickQuizImagesFolderClick = onPickQuizImagesFolder,
                    onRemoveQuizImageByIdClick = viewModel::removeQuizSourceImageById,
                    onClearAllQuizImagesClick = viewModel::clearAllQuizSourceImages,
                    onPickGalleryMediaClick = onPickGalleryMedia,
                    onRemoveGalleryMediaClick = viewModel::removeGalleryMedia,
                    onGalleryCaptionChange = viewModel::updateGalleryCaption,
                    onGalleryPhotoSendModeChange = viewModel::updateGalleryPhotoSendMode,
                    onOpenSettingsClick = onOpenSettingsSheet,
                    onProceedGalleryToPreviewClick = viewModel::proceedGalleryToPreview,
                    dailyPosterCount = dailyPosterCount,
                    lastPosterProviderLabel = lastPosterProviderLabel,
                    lastAiProviderBadge = lastAiProviderBadge,
                    quotaSaverMode = quotaSaverMode,
                    onToggleQuotaSaver = viewModel::setQuotaSaverMode,
                    onOpenManualMcqEditor = viewModel::startManualMcqEditor,
                    onParseOfflineQuizClick = viewModel::parsePastedMcqsOffline,
                    onLoadSampleMcqClick = viewModel::loadSampleMcqFormat,
                    hasCustomBotApiUrl = hasCustomBotApiUrl,
                    hasWebhookConfigured = hasWebhookConfigured,
                    onScheduleNotice = viewModel::scheduleNoticeJob,
                    onSchedulePoster = viewModel::schedulePosterJob,
                    onScheduleGallery = viewModel::scheduleGalleryJob,
                    onSendDirectNoticeClick = viewModel::sendDirectNoticeTextToGroup,
                    onGenerateClick = viewModel::generateDraft
                )
            }

            is WorkflowStage.Generating -> {
                GeneratingStageCard(
                    contentType = currentStage.contentType,
                    batchProgress = currentStage.batchProgress,
                    onCancelClick = viewModel::cancelActiveGeneration,
                    onRetryClick = viewModel::retryActiveGeneration
                )
            }

            is WorkflowStage.TemporaryPreview -> {
                TemporaryPreviewCard(
                    draft = currentStage.draft,
                    selectedPosterModel = formState.selectedPosterModel,
                    posterPrompt = formState.posterPrompt,
                    isGeneratingPoster = isGeneratingPoster,
                    isEnhancingPoster = isEnhancingPoster,
                    posterErrorInfo = posterErrorInfo,
                    onSelectPosterModel = viewModel::selectPosterModel,
                    onPosterPromptChange = viewModel::updatePosterPrompt,
                    onEnhancePosterPrompt = viewModel::enhancePosterPrompt,
                    onGeneratePoster = viewModel::generateNoticePoster,
                    onSwitchFallbackPosterModel = viewModel::retryPosterWithFallback,
                    onDownloadPoster = onDownloadPoster,
                    onApprovePoster = viewModel::approveNoticeWithPoster,
                    onRemovePoster = viewModel::removeNoticePoster,
                    onUpdateNotice = viewModel::updateNoticeDraftInMemory,
                    onUpdateMcq = viewModel::updateMcqItemInMemory,
                    onRemoveMcq = viewModel::removeMcqItemInMemory,
                    onSelectQuizPublishMode = viewModel::selectQuizPublishMode,
                    onRetryQuizItem = viewModel::retrySingleMcqItem,
                    onRetryFailedBatch = viewModel::retryFailedNotesBatch,
                    onUpdateGalleryCaption = viewModel::updateGalleryCaptionInMemory,
                    onUpdateGalleryPhotoSendMode = viewModel::updateGalleryPhotoSendMode,
                    dailyPosterCount = dailyPosterCount,
                    lastPosterProviderLabel = lastPosterProviderLabel,
                    hasWebhookConfigured = hasWebhookConfigured,
                    onScheduleNotice = viewModel::scheduleNoticeJob,
                    onScheduleQuiz = viewModel::scheduleQuizJob,
                    onSchedulePoster = viewModel::schedulePosterJob,
                    onScheduleGallery = viewModel::scheduleGalleryJob,
                    onCancelGeneration = viewModel::cancelActiveGeneration,
                    onAddMcq = viewModel::addBlankMcqItemInMemory,
                    lastAiProviderBadge = lastAiProviderBadge,
                    onRejectAndClear = onRequestDiscard,
                    onProceedToApproval = viewModel::proceedToAdminApproval
                )
            }

            is WorkflowStage.AdminApproval -> {
                AdminApprovalCard(
                    draft = currentStage.draft,
                    targetChatId = formState.targetChatIdInput,
                    adminConfirmed = currentStage.adminConfirmed,
                    onToggleConfirm = viewModel::setAdminConfirmed,
                    onBackToPreview = viewModel::backToPreview,
                    onRejectAndClear = onRequestDiscard,
                    onPublishPermanently = viewModel::publishApprovedToTelegram
                )
            }

            is WorkflowStage.Publishing -> {
                PublishingStageCard(
                    currentStep = currentStage.currentStepIndex,
                    totalSteps = currentStage.totalSteps,
                    uploadProgress = currentStage.uploadProgress,
                    onCancelUpload = viewModel::cancelActiveUpload
                )
            }

            is WorkflowStage.PublishFailed -> {
                PublishFailedCard(
                    draft = currentStage.draft,
                    errorMessage = currentStage.errorMessage,
                    onRetryPublish = viewModel::publishApprovedToTelegram,
                    onBackToPreview = viewModel::backToPreview,
                    onDiscardDraft = onRequestDiscard
                )
            }

            is WorkflowStage.PublishedAndCleared -> {
                PublishedClearedCard(
                    receipt = currentStage.receipt,
                    onStartFresh = viewModel::startFreshAfterReceipt,
                    onOpenCheckDetails = onOpenCheckDetails
                )
            }
        }
    }
}

