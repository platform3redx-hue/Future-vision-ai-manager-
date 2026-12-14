package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Poll
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ContentType
import com.example.model.EphemeralDraft
import com.example.model.McqItem
import com.example.model.NoticeCategory
import com.example.model.NoticeDraft
import com.example.model.PublishReceipt
import com.example.model.QuizDifficulty
import com.example.viewmodel.ComposerFormState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComposeStageCard(
    form: ComposerFormState,
    errorMessage: String?,
    onSelectContentType: (ContentType) -> Unit,
    onTopicChange: (String) -> Unit,
    onAudienceChange: (String) -> Unit,
    onSelectCategory: (NoticeCategory) -> Unit,
    onSelectDifficulty: (QuizDifficulty) -> Unit,
    onQuestionCountChange: (Int) -> Unit,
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
                    text = "1. Draft with AI",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Generated content opens in temporary memory for your approval before touching Telegram.",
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
                                imageVector = if (type == ContentType.NOTICE) {
                                    Icons.Outlined.Campaign
                                } else {
                                    Icons.Outlined.Quiz
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("content_type_${type.name.lowercase()}")
                    ) {
                        Text(type.label)
                    }
                }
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
                label = {
                    Text(
                        if (form.contentType == ContentType.NOTICE) {
                            "Notice Topic & Key Details"
                        } else {
                            "MCQ Subject & Focus Areas"
                        }
                    )
                },
                placeholder = {
                    Text(
                        if (form.contentType == ContentType.NOTICE) {
                            "e.g., Tomorrow's Physics lecture moved to Auditorium B at 10:30 AM"
                        } else {
                            "e.g., Python decorators, generators, and time complexity"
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

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                            text = "${form.quizQuestionCount} poll(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = form.quizQuestionCount.toFloat(),
                        onValueChange = { onQuestionCountChange(it.roundToInt()) },
                        valueRange = 1f..5f,
                        steps = 3,
                        modifier = Modifier.testTag("quiz_count_slider")
                    )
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
                    text = if (form.contentType == ContentType.NOTICE) {
                        "Generate Temporary Notice"
                    } else {
                        "Generate ${form.quizQuestionCount} Temporary MCQ(s)"
                    }
                )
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
    onUpdateNotice: ((NoticeDraft) -> NoticeDraft) -> Unit,
    onUpdateMcq: (Int, (McqItem) -> McqItem) -> Unit,
    onRemoveMcq: (Int) -> Unit,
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
                    onUpdateNotice = onUpdateNotice
                )
            }
            is EphemeralDraft.Quiz -> {
                QuizPreviewEditor(
                    topicTitle = draft.draft.topicTitle,
                    items = draft.draft.items,
                    publishedIndices = draft.publishedItemIndices,
                    onUpdateMcq = onUpdateMcq,
                    onRemoveMcq = onRemoveMcq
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

@Composable
private fun QuizPreviewEditor(
    topicTitle: String,
    items: List<McqItem>,
    publishedIndices: Set<Int>,
    onUpdateMcq: (Int, (McqItem) -> McqItem) -> Unit,
    onRemoveMcq: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
        is EphemeralDraft.Notice -> "1 Permanent Telegram Notice Message"
        is EphemeralDraft.Quiz -> "${draft.draft.items.size} Permanent Telegram Quiz Poll(s)"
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
                        text = "Once published, Telegram messages and quiz polls remain permanently in your group. This app will immediately clear the temporary draft from memory upon verified success.",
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
            CircularProgressIndicator(modifier = Modifier.size(44.dp))
            Text(
                text = "Publishing to Telegram ($currentStep of $totalSteps)…",
                style = MaterialTheme.typography.titleLarge
            )
            LinearProgressIndicator(
                progress = { currentStep.toFloat() / totalSteps.coerceAtLeast(1) },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Verifying Telegram delivery receipt before clearing temporary memory.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
                    ReceiptRow("Broadcast Type", receipt.contentType.label)
                    ReceiptRow("Items Posted", "${receipt.postedCount}")
                    ReceiptRow("Telegram Message ID", "#${receipt.firstMessageId}")
                    ReceiptRow("App Memory State", "Cleared (0 drafts retained)")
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
