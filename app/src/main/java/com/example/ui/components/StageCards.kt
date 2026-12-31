package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.material3.Switch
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
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.R
import com.example.model.ContentType
import com.example.model.EphemeralDraft
import com.example.model.GalleryMediaKind
import com.example.model.GalleryPhotoSendMode
import com.example.model.GeneratedPoster
import com.example.model.McqItem
import com.example.model.NotesBatchProgress
import com.example.model.NotesBatchRecord
import com.example.model.NoticeCategory
import com.example.model.NoticeDraft
import com.example.model.PosterErrorInfo
import com.example.model.PosterImageModel
import com.example.model.PublishReceipt
import com.example.model.QuizDifficulty
import com.example.model.QuizItemSendStatus
import com.example.model.QuizPublishMode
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
    quizSourceImages: List<QuizSourceImage>,
    isLoadingSourceImage: Boolean,
    sourceImageLoadProgress: String?,
    sourceImageCompressionBadge: String? = null,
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
    onPickQuizImagesGalleryClick: () -> Unit,
    onPickQuizImagesFolderClick: () -> Unit,
    onRemoveQuizImageByIdClick: (String) -> Unit,
    onClearAllQuizImagesClick: () -> Unit,
    onPickGalleryMediaClick: () -> Unit,
    onRemoveGalleryMediaClick: () -> Unit,
    onGalleryCaptionChange: (String) -> Unit,
    onGalleryPhotoSendModeChange: (GalleryPhotoSendMode) -> Unit = {},
    onOpenSettingsClick: () -> Unit = {},
    onProceedGalleryToPreviewClick: () -> Unit,
    dailyPosterCount: Int = 0,
    lastPosterProviderLabel: String = "",
    lastAiProviderBadge: String = "",
    quotaSaverMode: Boolean = true,
    onToggleQuotaSaver: (Boolean) -> Unit = {},
    onOpenManualMcqEditor: () -> Unit = {},
    onParseOfflineQuizClick: () -> Unit = {},
    onLoadSampleMcqClick: () -> Unit = {},
    hasCustomBotApiUrl: Boolean = false,
    hasWebhookConfigured: Boolean = false,
    onScheduleNotice: ((Long, Boolean) -> Unit)? = null,
    onSchedulePoster: ((Long, Boolean) -> Unit)? = null,
    onScheduleGallery: ((Long, Boolean) -> Unit)? = null,
    onSendDirectNoticeClick: () -> Unit = {},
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

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = premiumGlassBorder(accentGold = false)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = when (form.contentType) {
                            ContentType.GALLERY_MEDIA -> "1. Share Gallery Photo or Video"
                            ContentType.NOTICE -> "1. Send Text Directly to Group"
                            ContentType.MCQ_QUIZ -> "1. Paste Text → Auto Quiz"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when (form.contentType) {
                            ContentType.GALLERY_MEDIA -> "Upload photos or videos directly from your gallery to Telegram with live progress."
                            ContentType.NOTICE -> "Type your message below and send it straight to the verified Telegram group."
                            ContentType.MCQ_QUIZ -> "100% offline & zero API needed. Supports Hindi, Hinglish & English formats instantly."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val badgeText = when {
                    form.contentType == ContentType.MCQ_QUIZ -> "Zero-API • Offline"
                    lastAiProviderBadge.isNotBlank() && form.contentType != ContentType.GALLERY_MEDIA -> lastAiProviderBadge
                    else -> ""
                }
                if (badgeText.isNotBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("ai_provider_badge")
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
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
            } else if (form.contentType == ContentType.NOTICE) {
                var showPosterPanel by remember {
                    mutableStateOf(composerPoster != null || isGeneratingPoster || posterErrorInfo != null)
                }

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
                    label = { Text("Notice / Message Text") },
                    placeholder = { Text("Type your announcement or message to send straight to the group…") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("topic_prompt_input")
                )

                if (onScheduleNotice != null) {
                    InlineScheduleControl(
                        sectionLabel = "Notice",
                        canSchedule = form.topicPrompt.isNotBlank(),
                        disabledHint = "Enter message text above first.",
                        hasWebhookConfigured = hasWebhookConfigured,
                        onSchedule = onScheduleNotice
                    )
                }

                OutlinedButton(
                    onClick = { showPosterPanel = !showPosterPanel },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("toggle_poster_panel_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (showPosterPanel) "Hide AI Poster Generator" else "AI Poster Generator (Optional)"
                    )
                }
                if (showPosterPanel) {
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
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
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
                    onClick = onSendDirectNoticeClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("send_direct_notice_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Send Directly to Group")
                }
            } else {
                // PRIMARY DEFAULT: 100% AI-Free Offline "Paste Text → Auto Quiz Builder"
                var showOptionalAiTools by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Paste Questions (Zero-API)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Non-Anonymous (Tracked) • is_anonymous: false",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    TextButton(
                        onClick = onLoadSampleMcqClick,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("load_sample_mcq_button")
                    ) {
                        Text("Load Sample Format", maxLines = 1)
                    }
                }

                OutlinedTextField(
                    value = form.topicPrompt,
                    onValueChange = onTopicChange,
                    label = { Text("Paste Hindi, Hinglish, or English MCQs") },
                    placeholder = {
                        Text(
                            "1. Question text\n(A) Option 1\n(B) Option 2 *\n(C) Option 3\n(D) Option 4\nAnswer: B\nExplanation: Optional..."
                        )
                    },
                    minLines = 6,
                    maxLines = 12,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offline_mcq_paste_input")
                )

                Text(
                    text = "Supports 1./Q1./प्रश्न 1:, (A)/A./A)/(क)/1), Answer:/Ans:/उत्तर:/सही उत्तर: or * / ✓, and Explanation:/व्याख्या: — instant offline parsing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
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
                            OutlinedButton(
                                onClick = onOpenManualMcqEditor,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("open_manual_mcq_editor_button")
                            ) {
                                Text("Create / Edit MCQs Manually")
                            }
                        }
                    }
                }

                Button(
                    onClick = onParseOfflineQuizClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("parse_offline_quiz_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Poll,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Parse into Quiz Mode")
                }

                OutlinedButton(
                    onClick = onOpenManualMcqEditor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("manual_quiz_builder_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Or Start Blank Manual Quiz")
                }

                HorizontalDivider()

                // Collapsed Optional AI Tools Accordion (Disabled by Default)
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showOptionalAiTools = !showOptionalAiTools }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("toggle_optional_ai_tools_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Optional AI Tools (Disabled by Default)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "AI topic generator, unlimited photo OCR & quota controls.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (showOptionalAiTools) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (showOptionalAiTools) "Collapse optional AI tools" else "Expand optional AI tools",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (showOptionalAiTools) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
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
                                }

                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (quotaSaverMode) "Quota Saver ON (limit: 20 safe)" else "Turbo Mode ON (parallel)",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = if (quotaSaverMode) "6 photos/call • sequential (1 request at a time)" else "3 photos/call • 3 parallel batches",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Switch(
                                            checked = quotaSaverMode,
                                            onCheckedChange = onToggleQuotaSaver,
                                            modifier = Modifier.testTag("mcq_quota_saver_switch")
                                        )
                                    }
                                }

                                ImageToMcqUploadPanel(
                                    sourceImages = quizSourceImages,
                                    isLoading = isLoadingSourceImage,
                                    loadProgressLabel = sourceImageLoadProgress,
                                    compressionBadge = sourceImageCompressionBadge,
                                    errorMessage = sourceImageError,
                                    onPickGalleryClick = onPickQuizImagesGalleryClick,
                                    onPickFolderClick = onPickQuizImagesFolderClick,
                                    onRemoveImageById = onRemoveQuizImageByIdClick,
                                    onClearAllClick = onClearAllQuizImagesClick
                                )

                                OutlinedButton(
                                    onClick = onGenerateClick,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("generate_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (quizSourceImages.isNotEmpty()) {
                                            "Extract from ${quizSourceImages.size} Photo(s) (AI)"
                                        } else {
                                            "Generate ${form.quizQuestionCount} MCQ(s) with AI"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GeneratingStageCard(
    contentType: ContentType,
    batchProgress: NotesBatchProgress? = null,
    onCancelClick: () -> Unit = {},
    onRetryClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = premiumGlassBorder(accentGold = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(44.dp),
                strokeWidth = 3.5.dp
            )
            Text(
                text = if (batchProgress != null && batchProgress.totalBatches > 1) {
                    "Processing Batch ${batchProgress.completedBatches.coerceAtMost(batchProgress.totalBatches)} of ${batchProgress.totalBatches}…"
                } else {
                    "Drafting ${contentType.label} (Fast Mode)…"
                },
                style = MaterialTheme.typography.titleLarge
            )
            if (batchProgress != null) {
                LinearProgressIndicator(
                    progress = {
                        (batchProgress.completedBatches.toFloat() / batchProgress.totalBatches.coerceAtLeast(1))
                            .coerceIn(0.05f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (batchProgress.currentBatchLabel.isNotBlank()) {
                    Text(
                        text = batchProgress.currentBatchLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (batchProgress.failedCount > 0) {
                    Text(
                        text = "${batchProgress.failedCount} batch(es) hit an OCR error — continuing remaining batches.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Text(
                text = "15s per-request timeout active • Questions appear live as soon as Batch 1 finishes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onCancelClick,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("cancel_generation_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel generation",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cancel", maxLines = 1)
                }
                Button(
                    onClick = onRetryClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("retry_generation_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Retry generation now",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry Now", maxLines = 1)
                }
            }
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
    onSelectQuizPublishMode: (QuizPublishMode) -> Unit = {},
    onRetryQuizItem: (Int) -> Unit = {},
    onRetryFailedBatch: (Int) -> Unit = {},
    onUpdateGalleryCaption: (String) -> Unit,
    onUpdateGalleryPhotoSendMode: (GalleryPhotoSendMode) -> Unit = {},
    dailyPosterCount: Int = 0,
    lastPosterProviderLabel: String = "",
    hasWebhookConfigured: Boolean = false,
    onScheduleNotice: ((Long, Boolean) -> Unit)? = null,
    onScheduleQuiz: ((Long, Boolean) -> Unit)? = null,
    onSchedulePoster: ((Long, Boolean) -> Unit)? = null,
    onScheduleGallery: ((Long, Boolean) -> Unit)? = null,
    onCancelGeneration: () -> Unit = {},
    onAddMcq: () -> Unit = {},
    lastAiProviderBadge: String = "",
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
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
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
                        text = if (lastAiProviderBadge.isNotBlank()) {
                            "Temporary Preview • $lastAiProviderBadge"
                        } else {
                            "Temporary Preview (RAM Only)"
                        },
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
                    quizState = draft,
                    hasWebhookConfigured = hasWebhookConfigured,
                    onSelectPublishMode = onSelectQuizPublishMode,
                    onScheduleQuiz = onScheduleQuiz,
                    onRetryItem = onRetryQuizItem,
                    onRetryFailedBatch = onRetryFailedBatch,
                    onCancelStreaming = onCancelGeneration,
                    onUpdateMcq = onUpdateMcq,
                    onRemoveMcq = onRemoveMcq,
                    onAddMcq = onAddMcq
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
                draft.liveBatchProgress == null &&
                    draft.draft.items.isNotEmpty() &&
                    draft.draft.items.all { it.isTelegramValid }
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

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = premiumGlassBorder(accentGold = false),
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

            var showPreviewPoster by remember(notice.poster != null) {
                mutableStateOf(notice.poster != null || isGeneratingPoster || posterErrorInfo != null)
            }
            OutlinedButton(
                onClick = { showPreviewPoster = !showPreviewPoster },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (showPreviewPoster) "Hide AI Poster Generator" else "AI Poster Generator (Optional)")
            }
            if (showPreviewPoster) {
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
            }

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
                text = "Telegram Message Preview",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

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
        contentColor = MaterialTheme.colorScheme.onSurface,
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
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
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
    sourceImages: List<QuizSourceImage>,
    isLoading: Boolean,
    loadProgressLabel: String? = null,
    compressionBadge: String? = null,
    errorMessage: String?,
    onPickGalleryClick: () -> Unit,
    onPickFolderClick: () -> Unit,
    onRemoveImageById: (String) -> Unit,
    onClearAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var stripExpanded by remember { mutableStateOf(true) }
    val totalCompressedBytes = remember(sourceImages) {
        sourceImages.sumOf { it.imageBytes.size.toLong() }
    }
    val totalOriginalBytes = remember(sourceImages) {
        sourceImages.sumOf { it.originalSizeBytes }
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        contentColor = MaterialTheme.colorScheme.onSurface,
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
                        text = "Unlimited Notes Photos to MCQ",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Unlimited JPEG/PNG/WebP pages • Fast-compressed <= 1100px JPEG q72 & parallel batched (3/batch).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (sourceImages.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${sourceImages.size} photo(s) queued",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = buildString {
                                        append("RAM: ${SelectedGalleryMedia.formatFileSize(totalCompressedBytes)}")
                                        if (totalOriginalBytes > totalCompressedBytes + 1024L) {
                                            append(" (from ${SelectedGalleryMedia.formatFileSize(totalOriginalBytes)})")
                                        }
                                        val batches = (sourceImages.size + 2) / 3
                                        append(" • $batches parallel batch(es)")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { stripExpanded = !stripExpanded },
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("toggle_notes_thumbnails_button")
                                ) {
                                    Icon(
                                        imageVector = if (stripExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = if (stripExpanded) "Collapse thumbnails" else "Expand thumbnails",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(if (stripExpanded) "Hide" else "Show")
                                }
                                TextButton(
                                    onClick = onClearAllClick,
                                    enabled = !isLoading,
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("clear_all_quiz_images_button")
                                ) {
                                    Text("Clear All")
                                }
                            }
                        }

                        AnimatedVisibility(visible = stripExpanded) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quiz_notes_thumbnail_strip")
                            ) {
                                itemsIndexed(
                                    items = sourceImages,
                                    key = { _, img -> img.id }
                                ) { idx, img ->
                                    val thumbBitmap = remember(img.id) {
                                        try {
                                            val opts = BitmapFactory.Options().apply {
                                                inSampleSize = 4
                                            }
                                            BitmapFactory.decodeByteArray(
                                                img.imageBytes,
                                                0,
                                                img.imageBytes.size,
                                                opts
                                            )?.asImageBitmap()
                                        } catch (_: Exception) {
                                            null
                                        }
                                    }
                                    Box(
                                        modifier = Modifier.size(82.dp)
                                    ) {
                                        if (thumbBitmap != null) {
                                            Image(
                                                bitmap = thumbBitmap,
                                                contentDescription = "Notes photo ${idx + 1}: ${img.displayName}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(76.dp)
                                                    .align(Alignment.BottomStart)
                                                    .clip(RoundedCornerShape(10.dp))
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(76.dp)
                                                    .align(Alignment.BottomStart)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Image,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.72f),
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(4.dp)
                                        ) {
                                            Text(
                                                text = "#${idx + 1}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .minimumInteractiveComponentSize()
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.errorContainer)
                                                .clickable(enabled = !isLoading) {
                                                    onRemoveImageById(img.id)
                                                }
                                                .testTag("remove_quiz_image_$idx"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove photo ${idx + 1}",
                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!compressionBadge.isNullOrBlank() && sourceImages.isNotEmpty() && !isLoading) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("compression_summary_badge")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = compressionBadge,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            if (isLoading) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = loadProgressLabel ?: "Fast-compressing photos in parallel…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickGalleryClick,
                    enabled = !isLoading,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("upload_quiz_image_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Image,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (sourceImages.isEmpty()) "Add Photos" else "Add More", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onPickFolderClick,
                    enabled = !isLoading,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("upload_quiz_folder_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Files / Folder", maxLines = 1)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuizPreviewEditor(
    quizState: EphemeralDraft.Quiz,
    hasWebhookConfigured: Boolean = false,
    onSelectPublishMode: (QuizPublishMode) -> Unit,
    onScheduleQuiz: ((Long, Boolean) -> Unit)? = null,
    onRetryItem: (Int) -> Unit,
    onRetryFailedBatch: (Int) -> Unit,
    onCancelStreaming: () -> Unit = {},
    onUpdateMcq: (Int, (McqItem) -> McqItem) -> Unit,
    onRemoveMcq: (Int) -> Unit,
    onAddMcq: () -> Unit = {}
) {
    val topicTitle = quizState.draft.topicTitle
    val extractedConcepts = quizState.draft.extractedConcepts
    val items = quizState.draft.items
    val publishedIndices = quizState.publishedItemIndices
    val liveProgress = quizState.liveBatchProgress

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (liveProgress != null) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = premiumGlassBorder(accentGold = true),
                modifier = Modifier.testTag("live_batch_stream_banner")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Streaming remaining batches…",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Completed ${liveProgress.completedBatches}/${liveProgress.totalBatches} batches • ${items.size} questions ready",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        TextButton(
                            onClick = onCancelStreaming,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("stop_streaming_batches_button")
                        ) {
                            Text("Stop", maxLines = 1)
                        }
                    }
                    LinearProgressIndicator(
                        progress = {
                            (liveProgress.completedBatches.toFloat() / liveProgress.totalBatches.coerceAtLeast(1))
                                .coerceIn(0.08f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        // Telegram Publish Mode selector (Polls vs Formatted Text vs Polls + Answer Key)
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Telegram Upload Format",
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (quizState.publishMode != QuizPublishMode.FORMATTED_MESSAGES) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.testTag("non_anonymous_tracked_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "Non-Anonymous (Tracked)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    QuizPublishMode.entries.forEach { mode ->
                        FilterChip(
                            selected = quizState.publishMode == mode,
                            onClick = { onSelectPublishMode(mode) },
                            label = { Text(mode.label, maxLines = 1) },
                            modifier = Modifier.testTag("quiz_mode_${mode.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = quizState.publishMode.shortHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Enforced Non-Anonymous lock for student-tracked quiz polls
                if (quizState.publishMode != QuizPublishMode.FORMATTED_MESSAGES) {
                    var showAnonLockWarning by remember { mutableStateOf(false) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Track Student Names & Scores",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Locked ON (is_anonymous: false) so Check Details receives student poll_answer updates.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = true,
                            onCheckedChange = { requested ->
                                if (!requested) showAnonLockWarning = true
                            },
                            modifier = Modifier.testTag("non_anonymous_lock_switch")
                        )
                    }
                    if (showAnonLockWarning) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("anonymous_warning_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Anonymous mode is blocked for tracked quizzes. Telegram stops sending student names & poll_answer updates when anonymous is ON.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        // Failed OCR Batch retry panel (partial batch resilience)
        if (quizState.failedBatches.isNotEmpty()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${quizState.failedBatches.size} Photo Batch(es) Failed OCR",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "Your other questions are ready below. Retry failed batch(es) to merge them in.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    quizState.failedBatches.forEach { batch ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Batch ${batch.batchIndex + 1} (${batch.images.size} photo(s))",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = batch.errorMessage.take(120),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            OutlinedButton(
                                onClick = { onRetryFailedBatch(batch.batchIndex) },
                                enabled = !quizState.isRetryingBatch,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("retry_failed_batch_${batch.batchIndex}")
                            ) {
                                if (quizState.isRetryingBatch) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
            }
        }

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
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            contentColor = MaterialTheme.colorScheme.onSurface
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Poll,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = topicTitle,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2
                    )
                }
                Text(
                    text = "${items.size} MCQ(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (extractedConcepts.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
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
            val status = quizState.statusOf(qIndex)
            val alreadyPosted = status == QuizItemSendStatus.SENT || qIndex in publishedIndices
            val itemErr = quizState.itemErrors[qIndex].orEmpty()
            val (badgeBg, badgeFg) = when (status) {
                QuizItemSendStatus.SENT -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
                QuizItemSendStatus.FAILED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                QuizItemSendStatus.SENDING -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                QuizItemSendStatus.PENDING -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
            }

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
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = badgeBg,
                                modifier = Modifier.testTag("mcq_status_badge_$qIndex")
                            ) {
                                Text(
                                    text = status.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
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

                    if (status == QuizItemSendStatus.FAILED) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = itemErr.ifBlank { "Upload failed." },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { onRetryItem(qIndex) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("retry_mcq_item_$qIndex")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Retry")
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

        OutlinedButton(
            onClick = onAddMcq,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("add_mcq_question_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Add Question")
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
        is EphemeralDraft.Quiz -> when (draft.publishMode) {
            QuizPublishMode.NATIVE_POLLS -> "${draft.draft.items.size} Permanent Telegram Quiz Poll(s)"
            QuizPublishMode.FORMATTED_MESSAGES -> "${draft.draft.items.size} MCQ(s) as Formatted Message(s)"
            QuizPublishMode.POLLS_AND_KEY -> "${draft.draft.items.size} Quiz Poll(s) + Answer Key"
        }
        is EphemeralDraft.GalleryMedia -> if (draft.draft.media.kind == GalleryMediaKind.VIDEO) {
            "1 Telegram Video (sendVideo)"
        } else {
            "1 Telegram Photo (sendPhoto)"
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = premiumGlassBorder(accentGold = true)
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

            if (draft is EphemeralDraft.Quiz && draft.publishMode != QuizPublishMode.FORMATTED_MESSAGES) {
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
                            text = "Non-Anonymous (Tracked) • is_anonymous: false",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                contentColor = MaterialTheme.colorScheme.onSurface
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
                contentColor = MaterialTheme.colorScheme.onSurface,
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
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = premiumGlassBorder(accentGold = true)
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

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f))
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
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.50f))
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
