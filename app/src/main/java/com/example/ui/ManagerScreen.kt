package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.WorkflowStage
import com.example.ui.components.AdminApprovalCard
import com.example.ui.components.ComposeStageCard
import com.example.ui.components.GeneratingStageCard
import com.example.ui.components.HeroHeaderCard
import com.example.ui.components.PolicyModalSheet
import com.example.ui.components.PublishFailedCard
import com.example.ui.components.PublishedClearedCard
import com.example.ui.components.PublishingStageCard
import com.example.ui.components.TelegramChannelCard
import com.example.ui.components.TemporaryPreviewCard
import com.example.ui.components.WorkflowStepper
import com.example.viewmodel.ManagerViewModel

@Composable
fun ManagerScreen(
    viewModel: ManagerViewModel = viewModel()
) {
    val formState by viewModel.formState.collectAsStateWithLifecycle()
    val workflowStage by viewModel.workflowStage.collectAsStateWithLifecycle()
    val generationError by viewModel.generationError.collectAsStateWithLifecycle()
    val channelCheckState by viewModel.channelCheckState.collectAsStateWithLifecycle()
    val groupDiscoveryState by viewModel.groupDiscoveryState.collectAsStateWithLifecycle()

    var showPolicySheet by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    // Hardware/gesture back handling for secondary workflow stages
    BackHandler(enabled = workflowStage is WorkflowStage.TemporaryPreview) {
        showDiscardDialog = true
    }
    BackHandler(enabled = workflowStage is WorkflowStage.AdminApproval) {
        viewModel.backToPreview()
    }
    BackHandler(enabled = workflowStage is WorkflowStage.PublishFailed) {
        viewModel.backToPreview()
    }
    BackHandler(enabled = workflowStage is WorkflowStage.PublishedAndCleared) {
        viewModel.startFreshAfterReceipt()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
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
                            onOpenPolicySheet = { showPolicySheet = true }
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
                            enabled = workflowStage !is WorkflowStage.Publishing
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1.25f)
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        WorkflowStepper(stage = workflowStage)
                        WorkflowStageContent(
                            stage = workflowStage,
                            viewModel = viewModel,
                            formState = formState,
                            generationError = generationError,
                            onRequestDiscard = { showDiscardDialog = true }
                        )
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
                        onOpenPolicySheet = { showPolicySheet = true }
                    )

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
                        enabled = workflowStage !is WorkflowStage.Publishing
                    )

                    WorkflowStageContent(
                        stage = workflowStage,
                        viewModel = viewModel,
                        formState = formState,
                        generationError = generationError,
                        onRequestDiscard = { showDiscardDialog = true }
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showPolicySheet) {
        PolicyModalSheet(onDismiss = { showPolicySheet = false })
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
private fun WorkflowStageContent(
    stage: WorkflowStage,
    viewModel: ManagerViewModel,
    formState: com.example.viewmodel.ComposerFormState,
    generationError: String?,
    onRequestDiscard: () -> Unit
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
                    onSelectContentType = viewModel::selectContentType,
                    onTopicChange = viewModel::updateTopicPrompt,
                    onAudienceChange = viewModel::updateAudience,
                    onSelectCategory = viewModel::selectNoticeCategory,
                    onSelectDifficulty = viewModel::selectQuizDifficulty,
                    onQuestionCountChange = viewModel::updateQuizQuestionCount,
                    onGenerateClick = viewModel::generateDraft
                )
            }

            is WorkflowStage.Generating -> {
                GeneratingStageCard(contentType = currentStage.contentType)
            }

            is WorkflowStage.TemporaryPreview -> {
                TemporaryPreviewCard(
                    draft = currentStage.draft,
                    onUpdateNotice = viewModel::updateNoticeDraftInMemory,
                    onUpdateMcq = viewModel::updateMcqItemInMemory,
                    onRemoveMcq = viewModel::removeMcqItemInMemory,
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
                    totalSteps = currentStage.totalSteps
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
                    onStartFresh = viewModel::startFreshAfterReceipt
                )
            }
        }
    }
}
