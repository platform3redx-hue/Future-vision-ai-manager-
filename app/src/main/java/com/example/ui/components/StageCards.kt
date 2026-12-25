package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ContentType
import com.example.model.EphemeralDraft
import com.example.model.GalleryMediaKind
import com.example.model.GalleryPhotoSendMode
import com.example.model.GeneratedPoster
import com.example.model.McqItem
import com.example.model.NoticeCategory
import com.example.model.NoticeDraft
import com.example.model.PosterErrorInfo
import com.example.model.PosterImageModel
import com.example.model.PublishReceipt
import com.example.model.QuizDifficulty
import com.example.model.QuizSourceImage
import com.example.model.SelectedGalleryMedia
import com.example.viewmodel.ComposerFormState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComposeStageCard(
    form: ComposerFormState,
    errorMessage: String?,
    composerPoster: GeneratedPoster?,
    isGeneratingPoster: Boolean,
    isEnhancingPoster: Boolean,
    posterErrorInfo: PosterErrorInfo?,
    quizSourceImage: QuizSourceImage?,
    isLoadingSourceImage: Boolean,
    sourceImageError: String?,
    selectedGalleryMedia: SelectedGalleryMedia?,
    isLoadingGalleryMedia: Boolean,
    galleryMediaError: String?,
    onSelectContentType: (ContentType) -> Unit,
    onTopicChange: (String) -> Unit,
    onAudienceChange: (String) -> Unit,
    onSelectCategory: (NoticeCategory) -> Unit,
    onSelectDifficulty: (QuizDifficulty) -> Unit,
    onQuestionCountChange: (Int) -> Unit,
    onSelectPosterModel: (PosterImageModel) -> Unit,
    onPosterPromptChange: (String) -> Unit,
    onEnhancePosterPromptClick: () -> Unit,
    onGeneratePosterClick: () -> Unit,
    onSwitchFallbackPosterModel: (PosterImageModel) -> Unit,
    onDownloadPosterClick: (GeneratedPoster) -> Unit,
    onApprovePosterClick: () -> Unit,
    onRemovePosterClick: () -> Unit,
    onPickQuizImageClick: () -> Unit,
    onRemoveQuizImageClick: () -> Unit,
    onPickGalleryMediaClick: () -> Unit,
    onRemoveGalleryMediaClick: () -> Unit,
    onGalleryCaptionChange: (String) -> Unit,
    onGalleryPhotoSendModeChange: (GalleryPhotoSendMode) -> Unit = {},
    onOpenSettingsClick: () -> Unit = {},
    onProceedGalleryToPreviewClick: () -> Unit,
    dailyPosterCount: Int = 0,
    lastPosterProviderLabel: String = "",
    hasCustomBotApiUrl: Boolean = false,
    hasWebhookConfigured: Boolean = false,
    onScheduleNotice: ((Long, Boolean) -> Unit)? = null,
    onSchedulePoster: ((Long, Boolean) -> Unit)? = null,
    onScheduleGallery: ((Long, Boolean) -> Unit)? = null,
    onGenerateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val starterPrompts = if (form.contentType == ContentType.NOTICE) {
        listOf(
            "Rescheduled AI & ML lab to Friday 2 PM in Lab 3B",
            "Midterm exam hall tickets & reporting rules",
            "Hackathon registration deadline extended to Monday"
        )
    } else {
        listOf(
            "Data Structures: Binary Search Trees & Traversals",
            "Operating Systems: Deadlocks & CPU Scheduling",
            "Computer Networks: TCP vs UDP & HTTP Basics"
        )
    }

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (form.contentType == ContentType.GALLERY_MEDIA) {
                        "1. Share Gallery Photo or Video"
                    } else {
                        "1. Draft with AI"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = if (form.contentType == ContentType.GALLERY_MEDIA) {
                        "Upload photos or videos directly from your gallery to Telegram with live progress."
                    } else {
                        "Generated content opens in temporary memory for your approval before touching Telegram."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ContentType.entries.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = form.contentType == type,
                        onClick = { onSelectContentType(type) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = ContentType.entries.size
                        ),
                        icon = {
                            Icon(
                                imageVector = when (type) {
                                    ContentType.NOTICE -> Icons.Outlined.Campaign
                                    ContentType.MCQ_QUIZ -> Icons.Outlined.Quiz
                                    ContentType.GALLERY_MEDIA -> Icons.Rounded.PermMedia
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("content_type_${type.name.lowercase()}")
                    ) {
                        Text(type.label, maxLines = 1)
                    }
                }
            }

            if (form.contentType == ContentType.GALLERY_MEDIA) {
                GalleryMediaComposeCard(
                    media = selectedGalleryMedia,
                    caption = form.galleryCaption,
                    photoSendMode = form.galleryPhotoSendMode,
                    hasCustomBotApiUrl = hasCustomBotApiUrl,
                    hasWebhookConfigured = hasWebhookConfigured,
                    isLoadingMedia = isLoadingGalleryMedia,
                    errorMessage = galleryMediaError,
                    onPickMediaClick = onPickGalleryMediaClick,
                    onRemoveMediaClick = onRemoveGalleryMediaClick,
                    onCaptionChange = onGalleryCaptionChange,
                    onPhotoSendModeChange = onGalleryPhotoSendModeChange,
                    onOpenSettingsClick = onOpenSettingsClick,
                    onScheduleGallery = onScheduleGallery,
                    onProceedToPreviewClick = onProceedGalleryToPreviewClick
                )
            } else {

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Quick Starters",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    starterPrompts.forEach { prompt ->
                        AssistChip(
                            onClick = { onTopicChange(prompt) },
                            label = {
                                Text(
                                    text = prompt,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = form.topicPrompt,
                onValueChange = onTopicChange,
                label = {
                    Text(
                        when {
                            form.contentType == ContentType.NOTICE -> "Notice Topic & Key Details"
                            quizSourceImage != null -> "Extra Focus Instructions (Optional)"
                            else -> "MCQ Subject & Focus Areas"
                        }
                    )
                },
                placeholder = {
                    Text(
                        when {
                            form.contentType == ContentType.NOTICE -> "e.g., Tomorrow's Physics lecture moved to Auditorium B at 10:30 AM"
                            quizSourceImage != null -> "e.g., Focus on formulas or definitions highlighted in the photo"
                            else -> "e.g., Python decorators, generators, and time complexity"
                        }
                    )
                },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("topic_prompt_input")
            )

            if (form.contentType == ContentType.NOTICE) {
                OutlinedTextField(
                    value = form.audience,
                    onValueChange = onAudienceChange,
                    singleLine = true,
                    label = { Text("Target Audience (Optional)") },
                    placeholder = { Text("e.g., B.Tech Semester 4 / All Students") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audience_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Notice Category",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        NoticeCategory.entries.forEach { category ->
                            FilterChip(
                                selected = form.noticeCategory == category,
                                onClick = { onSelectCategory(category) },
                                label = { Text(category.label) }
                            )
                        }
                    }
                }

                PosterGeneratorPanel(
                    selectedModel = form.selectedPosterModel,
                    posterPrompt = form.posterPrompt,
                    poster = composerPoster,
                    isGenerating = isGeneratingPoster,
                    isEnhancing = isEnhancingPoster,
                    errorInfo = posterErrorInfo,
                    dailyPosterCount = dailyPosterCount,
                    lastPosterProviderLabel = lastPosterProviderLabel,
                    hasWebhookConfigured = hasWebhookConfigured,
                    onSchedulePoster = onSchedulePoster,
                    onSelectModel = onSelectPosterModel,
                    onPromptChange = onPosterPromptChange,
                    onEnhancePromptClick = onEnhancePosterPromptClick,
                    onGenerateClick = onGeneratePosterClick,
                    onSwitchFallbackModel = onSwitchFallbackPosterModel,
                    onDownloadPoster = onDownloadPosterClick,
                    onApprovePoster = onApprovePosterClick,
                    onRemovePoster = onRemovePosterClick
                )

                if (onScheduleNotice != null) {
                    InlineScheduleControl(
                        sectionLabel = "Notice",
                        canSchedule = form.topicPrompt.isNotBlank(),
                        disabledHint = "Enter notice text above or generate a draft first.",
                        hasWebhookConfigured = hasWebhookConfigured,
                        onSchedule = onScheduleNotice
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Difficulty Level",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        QuizDifficulty.entries.forEach { difficulty ->
                            FilterChip(
                                selected = form.quizDifficulty == difficulty,
                                onClick = { onSelectDifficulty(difficulty) },
                                label = { Text(difficulty.label) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Questions in Temporary Batch",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${form.quizQuestionCount} / 20 poll(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = form.quizQuestionCount.toFloat(),
                        onValueChange = { onQuestionCountChange(it.roundToInt()) },
                        valueRange = 1f..20f,
                        steps = 18,
                        modifier = Modifier.testTag("quiz_count_slider")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(5, 10, 15, 20).forEach { preset ->
                            FilterChip(
                                selected = form.quizQuestionCount == preset,
                                onClick = { onQuestionCountChange(preset) },
                                label = { Text("$preset Quizzes") },
                                modifier = Modifier.testTag("quiz_count_preset_$preset")
                            )
                        }
                    }
                    if (form.quizQuestionCount > 10) {
                        Text(
                            text = "Large batch (${form.quizQuestionCount} polls) sends safely with 1.5s spacing between Telegram polls.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                ImageToMcqUploadPanel(
                    sourceImage = quizSourceImage,
                    isLoading = isLoadingSourceImage,
                    errorMessage = sourceImageError,
                    onPickImageClick = onPickQuizImageClick,
                    onRemoveImageClick = onRemoveQuizImageClick
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Button(
                onClick = onGenerateClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("generate_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        form.contentType == ContentType.NOTICE -> "Generate Temporary Notice"
                        quizSourceImage != null -> "Extract & Generate ${form.quizQuestionCount} MCQ(s)"
                        else -> "Generate ${form.quizQuestionCount} Temporary MCQ(s)"
                    }
                )
            }
            }
        }
    }
}

@Composable
fun GeneratingStageCard(
    contentType: ContentType,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(44.dp),
                strokeWidth = 3.5.dp
            )
            Text(
                text = "Drafting ${contentType.label} in RAM…",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Nothing is written to any database or cache. You will review and approve before publishing.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun TemporaryPreviewCard(
    draft: EphemeralDraft,
    selectedPosterModel: PosterImageModel,
    posterPrompt: String,
    isGeneratingPoster: Boolean,
    isEnhancingPoster: Boolean,
    posterErrorInfo: PosterErrorInfo?,
    onSelectPosterModel: (PosterImageModel) -> Unit,
    onPosterPromptChange: (String) -> Unit,
    onEnhancePosterPrompt: () -> Unit,
    onGeneratePoster: () -> Unit,
    onSwitchFallbackPosterModel: (PosterImageModel) -> Unit,
    onDownloadPoster: (GeneratedPoster) -> Unit,
    onApprovePoster: () -> Unit,
    onRemovePoster: () -> Unit,
    onUpdateNotice: ((NoticeDraft) -> NoticeDraft) -> Unit,
    onUpdateMcq: (Int, (McqItem) -> McqItem) -> Unit,
    onRemoveMcq: (Int) -> Unit,
    onUpdateGalleryCaption: (String) -> Unit,
    onUpdateGalleryPhotoSendMode: (GalleryPhotoSendMode) -> Unit = {},
    dailyPosterCount: Int = 0,
    lastPosterProviderLabel: String = "",
    hasWebhookConfigured: Boolean = false,
    onScheduleNotice: ((Long, Boolean) -> Unit)? = null,
    onScheduleQuiz: ((Long, Boolean) -> Unit)? = null,
    onSchedulePoster: ((Long, Boolean) -> Unit)? = null,
    onScheduleGallery: ((Long, Boolean) -> Unit)? = null,
    onRejectAndClear: () -> Unit,
    onProceedToApproval: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Temporary Preview (RAM Only)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Not saved to any database. Edit inline if needed, then approve or reject.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        when (draft) {
            is EphemeralDraft.Notice -> {
                NoticePreviewEditor(
                    notice = draft.draft,
                    selectedPosterModel = selectedPosterModel,
                    posterPrompt = posterPrompt,
                    isGeneratingPoster = isGeneratingPoster,
                    isEnhancingPoster = isEnhancingPoster,
                    posterErrorInfo = posterErrorInfo,
                    dailyPosterCount = dailyPosterCount,
                    lastPosterProviderLabel = lastPosterProviderLabel,
                    hasWebhookConfigured = hasWebhookConfigured,
                    onScheduleNotice = onScheduleNotice,
                    onSchedulePoster = onSchedulePoster,
                    onSelectPosterModel = onSelectPosterModel,
                    onPosterPromptChange = onPosterPromptChange,
                    onEnhancePosterPrompt = onEnhancePosterPrompt,
                    onGeneratePoster = onGeneratePoster,
                    onSwitchFallbackPosterModel = onSwitchFallbackPosterModel,
                    onDownloadPoster = onDownloadPoster,
                    onApprovePoster = onApprovePoster,
                    onRemovePoster = onRemovePoster,
                    onUpdateNotice = onUpdateNotice
                )
            }
            is EphemeralDraft.Quiz -> {
                QuizPreviewEditor(
                    topicTitle = draft.draft.topicTitle,
                    extractedConcepts = draft.draft.extractedConcepts,
                    items = draft.draft.items,
                    publishedIndices = draft.publishedItemIndices,
                    hasWebhookConfigured = hasWebhookConfigured,
                    onScheduleQuiz = onScheduleQuiz,
                    onUpdateMcq = onUpdateMcq,
                    onRemoveMcq = onRemoveMcq
                )
            }
            is EphemeralDraft.GalleryMedia -> {
                GalleryMediaPreviewEditor(
                    draft = draft.draft,
                    onCaptionChange = onUpdateGalleryCaption,
                    onPhotoSendModeChange = onUpdateGalleryPhotoSendMode,
                    hasWebhookConfigured = hasWebhookConfigured,
                    onScheduleGallery = onScheduleGallery
                )
            }
        }

        val isReadyForApproval = when (draft) {
            is EphemeralDraft.Notice -> {
                val msgLen = draft.draft.toTelegramMessageText().length
                draft.draft.title.isNotBlank() && draft.draft.body.isNotBlank() && msgLen <= 4096
            }
            is EphemeralDraft.Quiz -> {
                draft.draft.items.isNotEmpty() && draft.draft.items.all { it.isTelegramValid }
            }
            is EphemeralDraft.GalleryMedia -> {
                draft.draft.caption.length <= NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onRejectAndClear,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("reject_draft_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteSweep,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reject & Clear")
            }

            Button(
                onClick = onProceedToApproval,
                enabled = isReadyForApproval,
                modifier = Modifier
                    .weight(1.3f)
                    .height(52.dp)
                    .testTag("proceed_approval_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Approve Step")
            }
        }
    }
}

@Composable
private fun NoticePreviewEditor(
    notice: NoticeDraft,
    selectedPosterModel: PosterImageModel,
    posterPrompt: String,
    isGeneratingPoster: Boolean,
    isEnhancingPoster: Boolean,
    posterErrorInfo: PosterErrorInfo?,
    dailyPosterCount: Int = 0,
    lastPosterProviderLabel: String = "",
    hasWebhookConfigured: Boolean = false,
    onScheduleNotice: ((Long, Boolean) -> Unit)? = null,
    onSchedulePoster: ((Long, Boolean) -> Unit)? = null,
    onSelectPosterModel: (PosterImageModel) -> Unit,
    onPosterPromptChange: (String) -> Unit,
    onEnhancePosterPrompt: () -> Unit,
    onGeneratePoster: () -> Unit,
    onSwitchFallbackPosterModel: (PosterImageModel) -> Unit,
    onDownloadPoster: (GeneratedPoster) -> Unit,
    onApprovePoster: () -> Unit,
    onRemovePoster: () -> Unit,
    onUpdateNotice: ((NoticeDraft) -> NoticeDraft) -> Unit
) {
    val telegramText = notice.toTelegramMessageText()
    val overLimit = telegramText.length > 4096

    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Notice Draft", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${telegramText.length} / 4096 chars",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (overLimit) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            OutlinedTextField(
                value = notice.title,
                onValueChange = { v -> onUpdateNotice { it.copy(title = v) } },
                label = { Text("Headline") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = notice.category,
                    onValueChange = { v -> onUpdateNotice { it.copy(category = v) } },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = notice.audience,
                    onValueChange = { v -> onUpdateNotice { it.copy(audience = v) } },
                    label = { Text("Audience") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = notice.body,
                onValueChange = { v -> onUpdateNotice { it.copy(body = v) } },
                label = { Text("Notice Body") },
                minLines = 4,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notice.actionNote,
                onValueChange = { v -> onUpdateNotice { it.copy(actionNote = v) } },
                label = { Text("Action / Deadline Note") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            PosterGeneratorPanel(
                selectedModel = selectedPosterModel,
                posterPrompt = posterPrompt,
                poster = notice.poster,
                isGenerating = isGeneratingPoster,
                isEnhancing = isEnhancingPoster,
                errorInfo = posterErrorInfo,
                dailyPosterCount = dailyPosterCount,
                lastPosterProviderLabel = lastPosterProviderLabel,
                hasWebhookConfigured = hasWebhookConfigured,
                onSchedulePoster = onSchedulePoster,
                onSelectModel = onSelectPosterModel,
                onPromptChange = onPosterPromptChange,
                onEnhancePromptClick = onEnhancePosterPrompt,
                onGenerateClick = onGeneratePoster,
                onSwitchFallbackModel = onSwitchFallbackPosterModel,
                onDownloadPoster = onDownloadPoster,
                onApprovePoster = onApprovePoster,
                onRemovePoster = onRemovePoster
            )

            if (onScheduleNotice != null) {
                InlineScheduleControl(
                    sectionLabel = "Notice",
                    canSchedule = notice.title.isNotBlank() && notice.body.isNotBlank() && !overLimit,
                    disabledHint = "Ensure headline and body are filled within 4,096 characters.",
                    hasWebhookConfigured = hasWebhookConfigured,
                    onSchedule = onScheduleNotice
                )
            }

            HorizontalDivider()

            Text(
                text = if (notice.poster != null) {
                    "Telegram Photo + Caption Preview"
                } else {
                    "Telegram Message Preview"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            if (notice.poster != null && telegramText.length > NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT) {
                Text(
                    text = "Caption exceeds 1,024 chars — photo will post with a header caption followed immediately by the full notice text.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            Surface(
                shape = RoundedCornerShape(
                    topStart = 4.dp,
                    topEnd = 16.dp,
                    bottomEnd = 16.dp,
                    bottomStart = 16.dp
                ),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = telegramText,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosterGeneratorPanel(
    selectedModel: PosterImageModel,
    posterPrompt: String,
    poster: GeneratedPoster?,
    isGenerating: Boolean,
    isEnhancing: Boolean,
    errorInfo: PosterErrorInfo?,
    dailyPosterCount: Int = 0,
    lastPosterProviderLabel: String = "",
    hasWebhookConfigured: Boolean = false,
    onSchedulePoster: ((Long, Boolean) -> Unit)? = null,
    onSelectModel: (PosterImageModel) -> Unit,
    onPromptChange: (String) -> Unit,
    onEnhancePromptClick: () -> Unit,
    onGenerateClick: () -> Unit,
    onSwitchFallbackModel: (PosterImageModel) -> Unit,
    onDownloadPoster: (GeneratedPoster) -> Unit,
    onApprovePoster: () -> Unit,
    onRemovePoster: () -> Unit,
    modifier: Modifier = Modifier
) {
    var modelMenuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Poster Generator (Optional)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Multi-provider fallback chain • sends via Telegram sendPhoto.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (dailyPosterCount > 0 || lastPosterProviderLabel.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.testTag("poster_daily_counter_badge")
                ) {
                    Text(
                        text = buildString {
                            append("Today: $dailyPosterCount poster(s)")
                            if (lastPosterProviderLabel.isNotBlank()) {
                                append(" • Last: $lastPosterProviderLabel")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            ExposedDropdownMenuBox(
                expanded = modelMenuExpanded,
                onExpandedChange = {
                    if (!isGenerating && !isEnhancing) {
                        modelMenuExpanded = !modelMenuExpanded
                    }
                }
            ) {
                OutlinedTextField(
                    value = selectedModel.displayName,
                    onValueChange = {},
                    readOnly = true,
                    enabled = !isGenerating && !isEnhancing,
                    label = { Text("Image Generation Model") },
                    supportingText = { Text(selectedModel.shortHint) },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelMenuExpanded)
                    },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                        .testTag("poster_model_selector")
                )
                ExposedDropdownMenu(
                    expanded = modelMenuExpanded,
                    onDismissRequest = { modelMenuExpanded = false }
                ) {
                    PosterImageModel.entries.forEach { model ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(model.displayName, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        model.shortHint,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                onSelectModel(model)
                                modelMenuExpanded = false
                            },
                            modifier = Modifier.testTag("poster_model_option_${model.name.lowercase()}")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI Poster Prompt",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onEnhancePromptClick,
                    enabled = !isGenerating && !isEnhancing && posterPrompt.isNotBlank(),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("enhance_poster_prompt_button")
                ) {
                    if (isEnhancing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Enhancing…")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = "Enhance poster prompt",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Enhance Prompt")
                    }
                }
            }

            OutlinedTextField(
                value = posterPrompt,
                onValueChange = onPromptChange,
                enabled = !isGenerating && !isEnhancing,
                placeholder = { Text("e.g., future vision classes exam poster banao with royal blue & gold look") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_poster_prompt_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onGenerateClick,
                    enabled = !isGenerating && !isEnhancing && posterPrompt.isNotBlank(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("generate_poster_button")
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generating Poster…")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (poster == null) "Generate AI Poster" else "Regenerate")
                    }
                }

                if (poster != null && !isGenerating) {
                    TextButton(
                        onClick = onRemovePoster,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("remove_poster_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove generated poster",
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove")
                    }
                }
            }

            if (errorInfo != null) {
                PosterQuotaWarningCard(
                    errorInfo = errorInfo,
                    onSwitchFallbackModel = onSwitchFallbackModel
                )
            }

            if (poster != null) {
                PosterImagePreview(
                    poster = poster,
                    onDownloadClick = { onDownloadPoster(poster) },
                    onApproveSendClick = onApprovePoster
                )
            }

            if (onSchedulePoster != null) {
                InlineScheduleControl(
                    sectionLabel = "AI Poster",
                    canSchedule = poster != null,
                    disabledHint = "Generate an AI poster first before adding it to the schedule queue.",
                    hasWebhookConfigured = hasWebhookConfigured,
                    onSchedule = onSchedulePoster
                )
            }
        }
    }
}

@Composable
fun PosterImagePreview(
    poster: GeneratedPoster,
    onDownloadClick: (() -> Unit)? = null,
    onApproveSendClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(poster) {
        try {
            BitmapFactory.decodeByteArray(poster.imageBytes, 0, poster.imageBytes.size)
                ?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    if (bitmap != null) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = "Generated AI notice poster preview",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(14.dp))
                    .testTag("generated_poster_preview")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "In RAM (${(poster.imageBytes.size / 1024).coerceAtLeast(1)} KB) • ${poster.modelUsed}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (poster.providerLabel.contains("Fallback", ignoreCase = true)) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    modifier = Modifier.testTag("poster_provider_badge")
                ) {
                    Text(
                        text = poster.providerLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (poster.providerLabel.contains("Fallback", ignoreCase = true)) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            if (onDownloadClick != null || onApproveSendClick != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onDownloadClick != null) {
                        OutlinedButton(
                            onClick = onDownloadClick,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("download_poster_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Download poster image",
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Download", maxLines = 1)
                        }
                    }
                    if (onApproveSendClick != null) {
                        Button(
                            onClick = onApproveSendClick,
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("approve_send_poster_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Approve & Send", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ImageToMcqUploadPanel(
    sourceImage: QuizSourceImage?,
    isLoading: Boolean,
    errorMessage: String?,
    onPickImageClick: () -> Unit,
    onRemoveImageClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.UploadFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Image to MCQ Pipeline (Optional)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Upload JPEG/PNG notes, textbook pages, or slides. AI Vision extracts concepts and drafts Quiz Polls.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (sourceImage != null) {
                val bitmap = remember(sourceImage) {
                    try {
                        BitmapFactory.decodeByteArray(
                            sourceImage.imageBytes,
                            0,
                            sourceImage.imageBytes.size
                        )?.asImageBitmap()
                    } catch (_: Exception) {
                        null
                    }
                }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap,
                                contentDescription = "Selected quiz source image preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .testTag("quiz_source_image_preview")
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = sourceImage.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                            Text(
                                text = "Ready in RAM • ${(sourceImage.imageBytes.size / 1024).coerceAtLeast(1)} KB (${sourceImage.mimeType.substringAfter('/').uppercase()})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickImageClick,
                    enabled = !isLoading,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("upload_quiz_image_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Loading Image…")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (sourceImage == null) "Upload Image (JPEG/PNG)" else "Change Image")
                    }
                }

                if (sourceImage != null && !isLoading) {
                    TextButton(
                        onClick = onRemoveImageClick,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("remove_quiz_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove selected image",
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove")
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizPreviewEditor(
    topicTitle: String,
    extractedConcepts: String = "",
    items: List<McqItem>,
    publishedIndices: Set<Int>,
    hasWebhookConfigured: Boolean = false,
    onScheduleQuiz: ((Long, Boolean) -> Unit)? = null,
    onUpdateMcq: (Int, (McqItem) -> McqItem) -> Unit,
    onRemoveMcq: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (onScheduleQuiz != null) {
            InlineScheduleControl(
                sectionLabel = "MCQ Quiz",
                canSchedule = items.isNotEmpty() && items.all { it.isTelegramValid },
                disabledHint = "Ensure all quiz questions & options satisfy Telegram limits before scheduling.",
                hasWebhookConfigured = hasWebhookConfigured,
                onSchedule = onScheduleQuiz
            )
        }
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Poll,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = topicTitle,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    text = "${items.size} Quiz Poll(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (extractedConcepts.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "AI Vision Extracted Concepts",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    Text(
                        text = extractedConcepts,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        items.forEachIndexed { qIndex, item ->
            val alreadyPosted = qIndex in publishedIndices
            ElevatedCard(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Question ${qIndex + 1}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (alreadyPosted) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                ) {
                                    Text(
                                        text = "Posted",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${item.question.length}/300",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.question.length > 300) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            if (items.size > 1 && !alreadyPosted) {
                                IconButton(
                                    onClick = { onRemoveMcq(qIndex) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_remove_question)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = item.question,
                        onValueChange = { v ->
                            onUpdateMcq(qIndex) { it.copy(question = v) }
                        },
                        enabled = !alreadyPosted,
                        label = { Text("Poll Question") },
                        minLines = 2,
                        maxLines = 4,
                        isError = item.question.isBlank() || item.question.length > 300,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "Options (tap radio button to mark correct answer)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    item.options.forEachIndexed { optIdx, optText ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            RadioButton(
                                selected = item.correctOptionIndex == optIdx,
                                onClick = {
                                    if (!alreadyPosted) {
                                        onUpdateMcq(qIndex) { it.copy(correctOptionIndex = optIdx) }
                                    }
                                },
                                enabled = !alreadyPosted
                            )
                            OutlinedTextField(
                                value = optText,
                                onValueChange = { v ->
                                    onUpdateMcq(qIndex) { prev ->
                                        val nextOpts = prev.options.toMutableList()
                                        nextOpts[optIdx] = v
                                        prev.copy(options = nextOpts)
                                    }
                                },
                                enabled = !alreadyPosted,
                                singleLine = true,
                                label = { Text("Option ${('A' + optIdx)} (${optText.length}/100)") },
                                isError = optText.isBlank() || optText.length > 100,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = item.explanation,
                        onValueChange = { v ->
                            onUpdateMcq(qIndex) { it.copy(explanation = v) }
                        },
                        enabled = !alreadyPosted,
                        label = { Text("Quiz Explanation (${item.explanation.length}/200)") },
                        minLines = 1,
                        maxLines = 3,
                        isError = item.explanation.length > 200,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun AdminApprovalCard(
    draft: EphemeralDraft,
    targetChatId: String,
    adminConfirmed: Boolean,
    onToggleConfirm: (Boolean) -> Unit,
    onBackToPreview: () -> Unit,
    onRejectAndClear: () -> Unit,
    onPublishPermanently: () -> Unit,
    modifier: Modifier = Modifier
) {
    val summaryLabel = when (draft) {
        is EphemeralDraft.Notice -> if (draft.draft.poster != null) {
            "1 Telegram Photo + Caption"
        } else {
            "1 Permanent Telegram Notice Message"
        }
        is EphemeralDraft.Quiz -> "${draft.draft.items.size} Permanent Telegram Quiz Poll(s)"
        is EphemeralDraft.GalleryMedia -> if (draft.draft.media.kind == GalleryMediaKind.VIDEO) {
            "1 Telegram Video (sendVideo)"
        } else {
            "1 Telegram Photo (sendPhoto)"
        }
    }

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                IconButton(
                    onClick = onBackToPreview,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to preview"
                    )
                }
                Column {
                    Text(
                        text = "Admin Approval Gate",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Final verification before permanent broadcast",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedCard(
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Broadcast Payload", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(summaryLabel, style = MaterialTheme.typography.titleSmall)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Target Chat ID", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = targetChatId.ifBlank { "Not specified" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (draft is EphemeralDraft.Notice && draft.draft.poster != null) {
                        HorizontalDivider()
                        PosterImagePreview(
                            poster = draft.draft.poster,
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .align(Alignment.CenterHorizontally)
                        )
                    }
                    if (draft is EphemeralDraft.GalleryMedia) {
                        HorizontalDivider()
                        GalleryMediaPreviewContent(
                            media = draft.draft.media,
                            showInlineVideoPlayer = false
                        )
                        if (draft.draft.caption.isNotBlank()) {
                            Text(
                                text = "Caption: ${draft.draft.caption}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (draft is EphemeralDraft.Quiz) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = "Anonymous Mode: OFF (Student names will be tracked)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (draft is EphemeralDraft.Quiz) {
                            "Published quiz polls stay permanently in Telegram with student tracking enabled. Their poll IDs and answer key are saved locally on this device for Check Details, while the draft clears from RAM."
                        } else {
                            "Once published, Telegram messages and quiz polls remain permanently in your group. This app will immediately clear the temporary draft from memory upon verified success."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleConfirm(!adminConfirmed) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = adminConfirmed,
                        onCheckedChange = onToggleConfirm,
                        modifier = Modifier.testTag("admin_confirm_checkbox")
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "I confirm this educational content is accurate and approve permanent publishing to the Telegram group.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRejectAndClear,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Text("Reject & Clear")
                }

                Button(
                    onClick = onPublishPermanently,
                    enabled = adminConfirmed,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                        .testTag("publish_telegram_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Publish Permanently")
                }
            }
        }
    }
}

@Composable
fun PublishingStageCard(
    currentStep: Int,
    totalSteps: Int,
    uploadProgress: Float? = null,
    onCancelUpload: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val percent = uploadProgress?.let { (it * 100f).roundToInt().coerceIn(0, 100) }
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(44.dp))
            Text(
                text = if (percent != null) {
                    "Uploading to Telegram… $percent%"
                } else {
                    "Publishing to Telegram ($currentStep of $totalSteps)…"
                },
                style = MaterialTheme.typography.titleLarge
            )
            LinearProgressIndicator(
                progress = {
                    uploadProgress?.coerceIn(0f, 1f)
                        ?: (currentStep.toFloat() / totalSteps.coerceAtLeast(1))
                },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Verifying Telegram delivery receipt before clearing temporary memory.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (onCancelUpload != null) {
                OutlinedButton(
                    onClick = onCancelUpload,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cancel_upload_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Abort / Cancel Upload")
                }
            }
        }
    }
}

@Composable
fun PublishFailedCard(
    draft: EphemeralDraft,
    errorMessage: String,
    onRetryPublish: () -> Unit,
    onBackToPreview: () -> Unit,
    onDiscardDraft: () -> Unit,
    modifier: Modifier = Modifier
) {
    val partialQuizNote = if (draft is EphemeralDraft.Quiz && draft.publishedItemIndices.isNotEmpty()) {
        "${draft.publishedItemIndices.size} of ${draft.draft.items.size} poll(s) already posted permanently. Retry will only send remaining poll(s)."
    } else {
        null
    }

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
                Column {
                    Text(
                        text = "Telegram Publish Failed",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "Your approved draft is still safe in temporary memory.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                )
            }

            if (partialQuizNote != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = partialQuizNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            Button(
                onClick = onRetryPublish,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("retry_publish_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry Telegram Publish")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBackToPreview,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Edit in Preview")
                }
                TextButton(
                    onClick = onDiscardDraft,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Discard Draft")
                }
            }
        }
    }
}

@Composable
fun PublishedClearedCard(
    receipt: PublishReceipt,
    onStartFresh: () -> Unit,
    onOpenCheckDetails: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Box(
                        modifier = Modifier.padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Column {
                    Text(
                        text = "Published Permanently",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Temporary draft immediately cleared from app memory.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            OutlinedCard(
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReceiptRow(
                        "Broadcast Type",
                        when {
                            receipt.sentAsVideo -> "Gallery Video (sendVideo)"
                            receipt.sentAsDocument -> "Gallery Photo (sendDocument)"
                            receipt.contentType == ContentType.GALLERY_MEDIA && receipt.sentAsPhoto -> "Gallery Photo (sendPhoto)"
                            receipt.sentAsPhoto -> "Notice Poster (sendPhoto)"
                            else -> receipt.contentType.label
                        }
                    )
                    ReceiptRow("Items Posted", "${receipt.postedCount}")
                    ReceiptRow("Telegram Message ID", "#${receipt.firstMessageId}")
                    ReceiptRow("App Memory State", "Cleared (0 drafts retained)")
                }
            }

            if (receipt.contentType == ContentType.MCQ_QUIZ && onOpenCheckDetails != null) {
                Button(
                    onClick = onOpenCheckDetails,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("open_check_details_from_receipt")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Poll,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Check Details")
                }
            }

            Button(
                onClick = onStartFresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("new_broadcast_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Create New Broadcast")
            }
        }
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
