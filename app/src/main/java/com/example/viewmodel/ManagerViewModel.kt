package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiContentRepository
import com.example.data.TelegramChannelStatus
import com.example.data.TelegramConfig
import com.example.data.TelegramRepository
import com.example.model.ContentType
import com.example.model.EphemeralDraft
import com.example.model.McqItem
import com.example.model.NoticeCategory
import com.example.model.NoticeDraft
import com.example.model.PublishReceipt
import com.example.model.QuizDifficulty
import com.example.model.QuizDraft
import com.example.model.WorkflowStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ManagerViewModel"

data class ComposerFormState(
    val contentType: ContentType = ContentType.NOTICE,
    val topicPrompt: String = "",
    val audience: String = "",
    val noticeCategory: NoticeCategory = NoticeCategory.ACADEMIC,
    val quizDifficulty: QuizDifficulty = QuizDifficulty.INTERMEDIATE,
    val quizQuestionCount: Int = 3,
    val targetChatIdInput: String = if (TelegramConfig.isDefaultChatIdConfigured()) {
        TelegramConfig.defaultChatId()
    } else {
        ""
    }
)

sealed interface ChannelCheckState {
    data object Idle : ChannelCheckState
    data object Checking : ChannelCheckState
    data class Verified(val status: TelegramChannelStatus) : ChannelCheckState
    data class Failed(val message: String) : ChannelCheckState
}

/**
 * Purely in-memory ViewModel.
 * Never uses SavedStateHandle, Room, Firestore, DataStore, SharedPreferences, or disk cache.
 * Process close/restart leaves zero recoverable draft data.
 */
class ManagerViewModel(
    private val aiRepository: AiContentRepository = AiContentRepository(),
    private val telegramRepository: TelegramRepository = TelegramRepository()
) : ViewModel() {

    private val _formState = MutableStateFlow(ComposerFormState())
    val formState: StateFlow<ComposerFormState> = _formState.asStateFlow()

    private val _workflowStage = MutableStateFlow<WorkflowStage>(WorkflowStage.Compose)
    val workflowStage: StateFlow<WorkflowStage> = _workflowStage.asStateFlow()

    private val _generationError = MutableStateFlow<String?>(null)
    val generationError: StateFlow<String?> = _generationError.asStateFlow()

    private val _channelCheckState = MutableStateFlow<ChannelCheckState>(ChannelCheckState.Idle)
    val channelCheckState: StateFlow<ChannelCheckState> = _channelCheckState.asStateFlow()

    val isBotTokenConfigured: Boolean
        get() = TelegramConfig.isBotTokenConfigured()

    fun selectContentType(type: ContentType) {
        _formState.update { it.copy(contentType = type) }
        _generationError.value = null
    }

    fun updateTopicPrompt(value: String) {
        _formState.update { it.copy(topicPrompt = value) }
        _generationError.value = null
    }

    fun updateAudience(value: String) {
        _formState.update { it.copy(audience = value) }
    }

    fun selectNoticeCategory(category: NoticeCategory) {
        _formState.update { it.copy(noticeCategory = category) }
    }

    fun selectQuizDifficulty(difficulty: QuizDifficulty) {
        _formState.update { it.copy(quizDifficulty = difficulty) }
    }

    fun updateQuizQuestionCount(count: Int) {
        _formState.update { it.copy(quizQuestionCount = count.coerceIn(1, 5)) }
    }

    fun updateTargetChatId(chatId: String) {
        _formState.update { it.copy(targetChatIdInput = chatId) }
        _channelCheckState.value = ChannelCheckState.Idle
    }

    fun verifyTelegramChannel() {
        val chatId = _formState.value.targetChatIdInput.trim()
        viewModelScope.launch {
            _channelCheckState.value = ChannelCheckState.Checking
            telegramRepository.verifyChannel(chatId)
                .onSuccess { status ->
                    _channelCheckState.value = ChannelCheckState.Verified(status)
                }
                .onFailure { err ->
                    _channelCheckState.value = ChannelCheckState.Failed(
                        err.localizedMessage ?: "Telegram channel verification failed."
                    )
                }
        }
    }

    fun generateDraft() {
        val currentForm = _formState.value
        if (currentForm.topicPrompt.isBlank()) {
            _generationError.value = "Please enter a topic or instructions for AI generation."
            return
        }

        _generationError.value = null
        _workflowStage.value = WorkflowStage.Generating(currentForm.contentType)

        viewModelScope.launch {
            try {
                val draft: EphemeralDraft = when (currentForm.contentType) {
                    ContentType.NOTICE -> {
                        val notice = aiRepository.generateNotice(
                            topic = currentForm.topicPrompt,
                            category = currentForm.noticeCategory,
                            audience = currentForm.audience
                        )
                        EphemeralDraft.Notice(notice)
                    }
                    ContentType.MCQ_QUIZ -> {
                        val quiz = aiRepository.generateQuiz(
                            topic = currentForm.topicPrompt,
                            difficulty = currentForm.quizDifficulty,
                            questionCount = currentForm.quizQuestionCount
                        )
                        EphemeralDraft.Quiz(quiz)
                    }
                }
                _workflowStage.value = WorkflowStage.TemporaryPreview(draft)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out after failover.")
                _generationError.value = "AI generation timed out. Please try a shorter prompt or retry."
                _workflowStage.value = WorkflowStage.Compose
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed: ${e.javaClass.simpleName}")
                _generationError.value = e.localizedMessage
                    ?: "Failed to generate content. Check Firebase connection and try again."
                _workflowStage.value = WorkflowStage.Compose
            }
        }
    }

    fun updateNoticeDraftInMemory(transform: (NoticeDraft) -> NoticeDraft) {
        val stage = _workflowStage.value
        val currentDraft = when (stage) {
            is WorkflowStage.TemporaryPreview -> stage.draft
            is WorkflowStage.PublishFailed -> stage.draft
            else -> return
        }
        if (currentDraft is EphemeralDraft.Notice) {
            _workflowStage.value = WorkflowStage.TemporaryPreview(
                EphemeralDraft.Notice(transform(currentDraft.draft))
            )
        }
    }

    fun updateMcqItemInMemory(index: Int, transform: (McqItem) -> McqItem) {
        val stage = _workflowStage.value
        val currentDraft = when (stage) {
            is WorkflowStage.TemporaryPreview -> stage.draft
            is WorkflowStage.PublishFailed -> stage.draft
            else -> return
        }
        if (currentDraft is EphemeralDraft.Quiz && index in currentDraft.draft.items.indices) {
            // Do not edit items already posted to Telegram permanently
            if (index in currentDraft.publishedItemIndices) return
            val updatedItems = currentDraft.draft.items.toMutableList()
            updatedItems[index] = transform(updatedItems[index])
            _workflowStage.value = WorkflowStage.TemporaryPreview(
                currentDraft.copy(draft = currentDraft.draft.copy(items = updatedItems))
            )
        }
    }

    fun removeMcqItemInMemory(index: Int) {
        val stage = _workflowStage.value
        if (stage !is WorkflowStage.TemporaryPreview) return
        val currentDraft = stage.draft as? EphemeralDraft.Quiz ?: return
        if (currentDraft.draft.items.size <= 1 || index in currentDraft.publishedItemIndices) return
        val updatedItems = currentDraft.draft.items.filterIndexed { i, _ -> i != index }
        _workflowStage.value = WorkflowStage.TemporaryPreview(
            currentDraft.copy(draft = QuizDraft(currentDraft.draft.topicTitle, updatedItems))
        )
    }

    fun proceedToAdminApproval() {
        val currentDraft = when (val stage = _workflowStage.value) {
            is WorkflowStage.TemporaryPreview -> stage.draft
            is WorkflowStage.PublishFailed -> stage.draft
            else -> return
        }
        _workflowStage.value = WorkflowStage.AdminApproval(
            draft = currentDraft,
            adminConfirmed = false
        )
    }

    fun backToPreview() {
        val currentDraft = when (val stage = _workflowStage.value) {
            is WorkflowStage.AdminApproval -> stage.draft
            is WorkflowStage.PublishFailed -> stage.draft
            else -> return
        }
        _workflowStage.value = WorkflowStage.TemporaryPreview(currentDraft)
    }

    fun setAdminConfirmed(confirmed: Boolean) {
        val stage = _workflowStage.value as? WorkflowStage.AdminApproval ?: return
        _workflowStage.value = stage.copy(adminConfirmed = confirmed)
    }

    /**
     * Immediately discards temporary draft from application memory.
     * Never calls Telegram delete APIs.
     */
    fun rejectAndClearDraft() {
        _workflowStage.value = WorkflowStage.Compose
        _generationError.value = null
        _formState.update { it.copy(topicPrompt = "") }
        Log.i(TAG, "Temporary draft rejected and cleared from memory.")
    }

    fun publishApprovedToTelegram() {
        val draftToPublish: EphemeralDraft = when (val stage = _workflowStage.value) {
            is WorkflowStage.AdminApproval -> {
                if (!stage.adminConfirmed) return
                stage.draft
            }
            is WorkflowStage.PublishFailed -> stage.draft
            else -> return
        }

        val chatId = _formState.value.targetChatIdInput.trim()

        viewModelScope.launch {
            when (draftToPublish) {
                is EphemeralDraft.Notice -> {
                    _workflowStage.value = WorkflowStage.Publishing(
                        draft = draftToPublish,
                        currentStepIndex = 1,
                        totalSteps = 1
                    )
                    telegramRepository.publishNotice(chatId, draftToPublish.draft)
                        .onSuccess { msgId ->
                            // Verify success -> immediately clear temporary content from memory
                            clearAfterSuccessfulPublish(
                                PublishReceipt(
                                    contentType = ContentType.NOTICE,
                                    postedCount = 1,
                                    firstMessageId = msgId
                                )
                            )
                        }
                        .onFailure { err ->
                            // Never clear content before successful publishing
                            _workflowStage.value = WorkflowStage.PublishFailed(
                                draft = draftToPublish,
                                errorMessage = err.localizedMessage ?: "Telegram publishing failed."
                            )
                        }
                }

                is EphemeralDraft.Quiz -> {
                    val items = draftToPublish.draft.items
                    val alreadyPublished = draftToPublish.publishedItemIndices.toMutableSet()
                    var firstMessageId: Long? = null

                    for (index in items.indices) {
                        if (index in alreadyPublished) continue

                        _workflowStage.value = WorkflowStage.Publishing(
                            draft = draftToPublish.copy(publishedItemIndices = alreadyPublished.toSet()),
                            currentStepIndex = index + 1,
                            totalSteps = items.size
                        )

                        val result = telegramRepository.publishMcqPoll(chatId, items[index])
                        if (result.isSuccess) {
                            val msgId = result.getOrThrow()
                            if (firstMessageId == null) {
                                firstMessageId = msgId
                            }
                            alreadyPublished.add(index)
                        } else {
                            val err = result.exceptionOrNull()
                            // Preserve remaining unpublished content in RAM for safe retry without duplicating posted polls
                            _workflowStage.value = WorkflowStage.PublishFailed(
                                draft = draftToPublish.copy(publishedItemIndices = alreadyPublished.toSet()),
                                errorMessage = err?.localizedMessage
                                    ?: "Failed while publishing question ${index + 1} of ${items.size}."
                            )
                            return@launch
                        }
                    }

                    // All items verified published -> immediately clear temporary content from memory
                    clearAfterSuccessfulPublish(
                        PublishReceipt(
                            contentType = ContentType.MCQ_QUIZ,
                            postedCount = items.size,
                            firstMessageId = firstMessageId ?: 0L
                        )
                    )
                }
            }
        }
    }

    private fun clearAfterSuccessfulPublish(receipt: PublishReceipt) {
        // Clear prompt and all generated content from memory; retain only non-content receipt
        _formState.update { it.copy(topicPrompt = "") }
        _generationError.value = null
        _workflowStage.value = WorkflowStage.PublishedAndCleared(receipt)
        Log.i(TAG, "Published permanently to Telegram; temporary draft cleared from RAM.")
    }

    fun startFreshAfterReceipt() {
        _workflowStage.value = WorkflowStage.Compose
        _generationError.value = null
    }
}
