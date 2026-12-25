package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiContentRepository
import com.example.data.AssistantNotesHelper
import com.example.data.ConnectionSettingsStore
import com.example.data.DiscoveredTelegramGroup
import com.example.data.GalleryMediaHelper
import com.example.data.GeminiConfig
import com.example.data.ImageCompressionHelper
import com.example.data.PollResultsStore
import com.example.data.PosterGenerationException
import com.example.data.ScheduledJobsStore
import com.example.data.StudioSettings
import com.example.data.StudioSettingsStore
import com.example.data.TelegramChannelStatus
import com.example.data.TelegramConfig
import com.example.data.TelegramRepository
import com.example.data.VoiceAssistantEngine
import com.example.model.AssistantActionType
import com.example.model.AssistantDefaults
import com.example.model.AssistantParsedIntent
import com.example.model.AssistantUiState
import com.example.model.AttachedAssistantNote
import com.example.model.ContentType
import com.example.model.EphemeralDraft
import com.example.model.GalleryMediaDraft
import com.example.model.GalleryMediaKind
import com.example.model.GalleryPhotoSendMode
import com.example.model.GeneratedPoster
import com.example.model.McqItem
import com.example.model.NoticeCategory
import com.example.model.NoticeDraft
import com.example.model.PollLeaderboardCalculator
import com.example.model.PollResultsSummary
import com.example.model.PosterErrorInfo
import com.example.model.PosterImageModel
import com.example.model.PublishedPollRecord
import com.example.model.PublishReceipt
import com.example.model.QuizDifficulty
import com.example.model.QuizDraft
import com.example.model.QuizSourceImage
import com.example.model.ScheduledJobRecord
import com.example.model.ScheduledJobStatus
import com.example.model.ScheduledJobType
import com.example.model.ScheduledMcqItemPayload
import com.example.model.SelectedGalleryMedia
import com.example.model.StudentLeaderboardRow
import com.example.model.TOPIC_ALL_QUIZZES
import com.example.model.VoiceAvatarState
import com.example.model.WorkflowStage
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

private const val TAG = "ManagerViewModel"
private const val POLL_PUBLISH_SPACING_MS = 1_500L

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
    },
    val savedGroupName: String = "",
    val posterPrompt: String = "",
    val selectedPosterModel: PosterImageModel = PosterImageModel.GEMINI_3_1_FLASH_IMAGE,
    val galleryCaption: String = "",
    val galleryPhotoSendMode: GalleryPhotoSendMode = GalleryPhotoSendMode.AUTO_COMPRESS_PHOTO
)

sealed interface ChannelCheckState {
    data object Idle : ChannelCheckState
    data object Checking : ChannelCheckState
    data class Verified(val status: TelegramChannelStatus) : ChannelCheckState
    data class Failed(val message: String) : ChannelCheckState
}

sealed interface GroupDiscoveryState {
    data object Idle : GroupDiscoveryState
    data object Loading : GroupDiscoveryState
    data class Loaded(val groups: List<DiscoveredTelegramGroup>) : GroupDiscoveryState
    data class Failed(val message: String) : GroupDiscoveryState
}

enum class StudioTab(val label: String) {
    BROADCAST("Broadcast Studio"),
    CHECK_DETAILS("Check Details")
}

data class PollResultsUiState(
    val selectedTopic: String = TOPIC_ALL_QUIZZES,
    val availableTopics: List<String> = listOf(TOPIC_ALL_QUIZZES),
    val summary: PollResultsSummary = PollResultsSummary(),
    val leaderboard: List<StudentLeaderboardRow> = emptyList(),
    val totalPublishedPolls: Int = 0,
    val totalSyncedAnswers: Int = 0,
    val lastPollAnswerOffset: Long? = null,
    val isSyncing: Boolean = false,
    val syncStatusMessage: String? = null,
    val syncError: String? = null
)

/**
 * Generated content drafts remain purely in RAM (never SavedStateHandle, Room, Firestore, or disk cache).
 * Only the non-sensitive Telegram Group Chat ID and published Quiz Poll tracking data (no Firebase)
 * are stored locally via DataStore for the Check Details leaderboard.
 */
class ManagerViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val aiRepository = AiContentRepository()
    private val telegramRepository = TelegramRepository()
    private val connectionStore = ConnectionSettingsStore(application.applicationContext)
    private val pollResultsStore = PollResultsStore(application.applicationContext)
    private val studioSettingsStore = StudioSettingsStore(application.applicationContext)
    private val scheduledJobsStore = ScheduledJobsStore(application.applicationContext)

    private val _studioSettings = MutableStateFlow(StudioSettings())
    val studioSettings: StateFlow<StudioSettings> = _studioSettings.asStateFlow()

    private val _scheduledJobs = MutableStateFlow<List<ScheduledJobRecord>>(emptyList())
    val scheduledJobs: StateFlow<List<ScheduledJobRecord>> = _scheduledJobs.asStateFlow()

    private var activePublishJob: Job? = null
    private val activeScheduledJobIds = mutableSetOf<String>()

    private val _assistantState = MutableStateFlow(AssistantUiState())
    val assistantState: StateFlow<AssistantUiState> = _assistantState.asStateFlow()

    private val voiceAssistantEngine = VoiceAssistantEngine(
        context = application.applicationContext,
        onTtsReady = { localeLabel ->
            _assistantState.update {
                it.copy(isTtsReady = true, voiceLocaleUsed = localeLabel)
            }
            if (_assistantState.value.isVoiceEnabled && !_assistantState.value.hasGreetedThisSession) {
                greetAssistantSession()
            }
        },
        onSpeakingChanged = { isSpeaking ->
            _assistantState.update { cur ->
                val next = when {
                    isSpeaking -> VoiceAvatarState.SPEAKING
                    cur.isProcessingCommand -> VoiceAvatarState.THINKING
                    cur.avatarState == VoiceAvatarState.SPEAKING -> VoiceAvatarState.IDLE
                    else -> cur.avatarState
                }
                cur.copy(avatarState = next)
            }
        },
        onListeningChanged = { isListening ->
            _assistantState.update { cur ->
                val next = when {
                    isListening -> VoiceAvatarState.LISTENING
                    cur.isProcessingCommand -> VoiceAvatarState.THINKING
                    cur.avatarState == VoiceAvatarState.LISTENING -> VoiceAvatarState.IDLE
                    else -> cur.avatarState
                }
                cur.copy(
                    avatarState = next,
                    partialTranscript = if (isListening) cur.partialTranscript else ""
                )
            }
        },
        onPartialTranscript = { partial ->
            _assistantState.update { it.copy(partialTranscript = partial, errorMessage = null) }
        },
        onFinalTranscript = { finalText ->
            _assistantState.update {
                it.copy(
                    userTranscript = finalText,
                    partialTranscript = "",
                    errorMessage = null
                )
            }
            submitAssistantCommand(finalText)
        },
        onSpeechError = { message ->
            _assistantState.update {
                it.copy(
                    errorMessage = message,
                    avatarState = if (it.isProcessingCommand) VoiceAvatarState.THINKING else VoiceAvatarState.IDLE
                )
            }
        }
    )

    private val _formState = MutableStateFlow(ComposerFormState())
    val formState: StateFlow<ComposerFormState> = _formState.asStateFlow()

    private val _workflowStage = MutableStateFlow<WorkflowStage>(WorkflowStage.Compose)
    val workflowStage: StateFlow<WorkflowStage> = _workflowState()

    private fun _workflowState() = _workflowStage.asStateFlow()

    private val _generationError = MutableStateFlow<String?>(null)
    val generationError: StateFlow<String?> = _generationError.asStateFlow()

    private val _composerPoster = MutableStateFlow<GeneratedPoster?>(null)
    val composerPoster: StateFlow<GeneratedPoster?> = _composerPoster.asStateFlow()

    private val _isGeneratingPoster = MutableStateFlow(false)
    val isGeneratingPoster: StateFlow<Boolean> = _isGeneratingPoster.asStateFlow()

    private val _isEnhancingPoster = MutableStateFlow(false)
    val isEnhancingPoster: StateFlow<Boolean> = _isEnhancingPoster.asStateFlow()

    private val _posterError = MutableStateFlow<PosterErrorInfo?>(null)
    val posterError: StateFlow<PosterErrorInfo?> = _posterError.asStateFlow()

    private val _quizSourceImage = MutableStateFlow<QuizSourceImage?>(null)
    val quizSourceImage: StateFlow<QuizSourceImage?> = _quizSourceImage.asStateFlow()

    private val _isLoadingSourceImage = MutableStateFlow(false)
    val isLoadingSourceImage: StateFlow<Boolean> = _isLoadingSourceImage.asStateFlow()

    private val _sourceImageError = MutableStateFlow<String?>(null)
    val sourceImageError: StateFlow<String?> = _sourceImageError.asStateFlow()

    private val _selectedGalleryMedia = MutableStateFlow<SelectedGalleryMedia?>(null)
    val selectedGalleryMedia: StateFlow<SelectedGalleryMedia?> = _selectedGalleryMedia.asStateFlow()

    private val _isLoadingGalleryMedia = MutableStateFlow(false)
    val isLoadingGalleryMedia: StateFlow<Boolean> = _isLoadingGalleryMedia.asStateFlow()

    private val _galleryMediaError = MutableStateFlow<String?>(null)
    val galleryMediaError: StateFlow<String?> = _galleryMediaError.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _channelCheckState = MutableStateFlow<ChannelCheckState>(ChannelCheckState.Idle)
    val channelCheckState: StateFlow<ChannelCheckState> = _channelCheckState.asStateFlow()

    private val _groupDiscoveryState = MutableStateFlow<GroupDiscoveryState>(GroupDiscoveryState.Idle)
    val groupDiscoveryState: StateFlow<GroupDiscoveryState> = _groupDiscoveryState.asStateFlow()

    private val _activeTab = MutableStateFlow(StudioTab.BROADCAST)
    val activeTab: StateFlow<StudioTab> = _activeTab.asStateFlow()

    private val _pollResultsState = MutableStateFlow(PollResultsUiState())
    val pollResultsState: StateFlow<PollResultsUiState> = _pollResultsState.asStateFlow()

    private var latestSnapshotPolls: List<PublishedPollRecord> = emptyList()
    private var latestSnapshotAnswers: List<com.example.model.StudentAnswerRecord> = emptyList()

    val isBotTokenConfigured: Boolean
        get() = TelegramConfig.isBotTokenConfigured()

    val botTokenValidationError: String?
        get() = TelegramConfig.botTokenValidationError()

    val isGeminiKeyConfigured: Boolean
        get() = GeminiConfig.isConfigured()

    init {
        viewModelScope.launch {
            val saved = connectionStore.savedConnection.first()
            if (saved.chatId.isNotBlank()) {
                _formState.update {
                    it.copy(
                        targetChatIdInput = saved.chatId,
                        savedGroupName = saved.groupName
                    )
                }
            }
        }
        viewModelScope.launch {
            pollResultsStore.snapshot.collect { snap ->
                latestSnapshotPolls = snap.publishedPolls
                latestSnapshotAnswers = snap.studentAnswers
                val topics = PollLeaderboardCalculator.availableTopics(
                    polls = snap.publishedPolls,
                    answers = snap.studentAnswers
                )
                val currentTopic = _pollResultsState.value.selectedTopic
                val effectiveTopic = if (currentTopic in topics) currentTopic else TOPIC_ALL_QUIZZES
                val (summary, leaderboard) = PollLeaderboardCalculator.compute(
                    polls = snap.publishedPolls,
                    answers = snap.studentAnswers,
                    selectedTopic = effectiveTopic
                )
                _pollResultsState.update {
                    it.copy(
                        selectedTopic = effectiveTopic,
                        availableTopics = topics,
                        summary = summary,
                        leaderboard = leaderboard,
                        totalPublishedPolls = snap.publishedPolls.size,
                        totalSyncedAnswers = snap.studentAnswers.size,
                        lastPollAnswerOffset = snap.lastPollAnswerOffset
                    )
                }
            }
        }
        viewModelScope.launch {
            studioSettingsStore.settings.collect { settings ->
                _studioSettings.value = settings
                telegramRepository.updateBaseUrl(settings.effectiveTelegramBaseUrl())
            }
        }
        viewModelScope.launch {
            scheduledJobsStore.jobs.collect { jobs ->
                _scheduledJobs.value = jobs
            }
        }
        // In-app queue runner: checks due scheduled jobs every 5 seconds while app is open
        viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                processDueScheduledJobs()
            }
        }
    }

    fun addExtraGeminiKey(rawKey: String) {
        viewModelScope.launch {
            studioSettingsStore.addExtraGeminiKey(rawKey)
                .onSuccess {
                    _toastMessage.value = "Backup Gemini key added to rotation pool."
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Invalid Gemini API key."
                }
        }
    }

    fun removeExtraGeminiKey(key: String) {
        viewModelScope.launch {
            studioSettingsStore.removeExtraGeminiKey(key)
            _toastMessage.value = "Backup Gemini key removed."
        }
    }

    fun saveProviderSettings(
        enablePollinationsFallback: Boolean,
        huggingFaceToken: String,
        customTelegramBaseUrl: String,
        schedulerWebhookUrl: String
    ) {
        viewModelScope.launch {
            studioSettingsStore.saveProviderSettings(
                enablePollinationsFallback = enablePollinationsFallback,
                huggingFaceToken = huggingFaceToken,
                customTelegramBaseUrl = customTelegramBaseUrl,
                schedulerWebhookUrl = schedulerWebhookUrl
            ).onSuccess {
                _toastMessage.value = "Studio settings saved."
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "Could not save settings."
            }
        }
    }

    fun selectTab(tab: StudioTab) {
        _activeTab.value = tab
    }

    fun selectResultsTopic(topic: String) {
        val (summary, leaderboard) = PollLeaderboardCalculator.compute(
            polls = latestSnapshotPolls,
            answers = latestSnapshotAnswers,
            selectedTopic = topic
        )
        _pollResultsState.update {
            it.copy(
                selectedTopic = topic,
                summary = summary,
                leaderboard = leaderboard
            )
        }
    }

    fun syncLivePollResults() {
        if (_pollResultsState.value.isSyncing) return
        viewModelScope.launch {
            _pollResultsState.update {
                it.copy(
                    isSyncing = true,
                    syncError = null,
                    syncStatusMessage = null
                )
            }
            val currentOffset = _pollResultsState.value.lastPollAnswerOffset
            telegramRepository.fetchPollAnswers(currentOffset)
                .onSuccess { batch ->
                    val applied = pollResultsStore.applyPollAnswerBatch(
                        answers = batch.answers,
                        nextOffset = batch.nextOffset
                    )
                    val statusMsg = when {
                        applied > 0 -> "Synced $applied student response(s) from Telegram."
                        batch.rawUpdateCount > 0 -> "Checked ${batch.rawUpdateCount} update(s); no new quiz votes found."
                        else -> "Up to date — no new poll answers waiting in Telegram."
                    }
                    _pollResultsState.update {
                        it.copy(
                            isSyncing = false,
                            syncStatusMessage = statusMsg,
                            syncError = null
                        )
                    }
                }
                .onFailure { err ->
                    _pollResultsState.update {
                        it.copy(
                            isSyncing = false,
                            syncStatusMessage = null,
                            syncError = err.localizedMessage
                                ?: "Unable to sync poll answers from Telegram."
                        )
                    }
                }
        }
    }

    fun deleteResultsData(selectedTopicOnly: Boolean) {
        viewModelScope.launch {
            val target = if (selectedTopicOnly) _pollResultsState.value.selectedTopic else TOPIC_ALL_QUIZZES
            pollResultsStore.deleteTopicData(target)
            val msg = if (target == TOPIC_ALL_QUIZZES) {
                "Cleared all local quiz tracking records (Telegram polls remain untouched)."
            } else {
                "Deleted local tracking data for \"$target\" (Telegram polls remain untouched)."
            }
            _pollResultsState.update {
                it.copy(
                    selectedTopic = if (selectedTopicOnly) TOPIC_ALL_QUIZZES else it.selectedTopic,
                    syncStatusMessage = msg,
                    syncError = null
                )
            }
        }
    }

    fun formatCurrentLeaderboardForTelegram(): String {
        val state = _pollResultsState.value
        return PollLeaderboardCalculator.formatLeaderboardForTelegram(
            topicLabel = state.selectedTopic,
            summary = state.summary,
            leaderboard = state.leaderboard
        )
    }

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
        _formState.update { it.copy(quizQuestionCount = AiContentRepository.clampQuizCount(count)) }
    }

    fun updateTargetChatId(chatId: String) {
        _formState.update {
            it.copy(
                targetChatIdInput = chatId,
                savedGroupName = if (chatId.trim() == it.targetChatIdInput.trim()) it.savedGroupName else ""
            )
        }
        _channelCheckState.value = ChannelCheckState.Idle
    }

    fun discoverTelegramGroups() {
        viewModelScope.launch {
            _groupDiscoveryState.value = GroupDiscoveryState.Loading
            telegramRepository.discoverBotGroups()
                .onSuccess { groups ->
                    _groupDiscoveryState.value = GroupDiscoveryState.Loaded(groups)
                }
                .onFailure { err ->
                    _groupDiscoveryState.value = GroupDiscoveryState.Failed(
                        err.localizedMessage ?: "Unable to discover Telegram groups."
                    )
                }
        }
    }

    fun selectAndSaveDiscoveredGroup(group: DiscoveredTelegramGroup) {
        _formState.update {
            it.copy(
                targetChatIdInput = group.chatId,
                savedGroupName = group.groupName
            )
        }
        _channelCheckState.value = ChannelCheckState.Idle
        viewModelScope.launch {
            connectionStore.saveSelectedGroup(
                chatId = group.chatId,
                groupName = group.groupName
            )
        }
    }

    fun verifyTelegramGroup() {
        val rawChatId = _formState.value.targetChatIdInput
        val normalizedChatId = TelegramConfig.normalizeAndValidateChatId(rawChatId).getOrElse { err ->
            _channelCheckState.value = ChannelCheckState.Failed(
                err.localizedMessage ?: "Invalid Telegram Chat ID."
            )
            return
        }
        if (normalizedChatId != rawChatId.trim()) {
            _formState.update { it.copy(targetChatIdInput = normalizedChatId) }
        }
        viewModelScope.launch {
            _channelCheckState.value = ChannelCheckState.Checking
            telegramRepository.verifyGroup(normalizedChatId)
                .onSuccess { status ->
                    val verifiedTitle = status.chatTitle.orEmpty()
                    _formState.update {
                        it.copy(
                            targetChatIdInput = status.chatId,
                            savedGroupName = verifiedTitle
                        )
                    }
                    connectionStore.saveSelectedGroup(
                        chatId = status.chatId,
                        groupName = verifiedTitle
                    )
                    _channelCheckState.value = ChannelCheckState.Verified(status)
                }
                .onFailure { err ->
                    _channelCheckState.value = ChannelCheckState.Failed(
                        err.localizedMessage ?: "Telegram group verification failed."
                    )
                }
        }
    }

    fun consumeToastMessage() {
        _toastMessage.value = null
    }

    fun selectPosterModel(model: PosterImageModel) {
        _formState.update { it.copy(selectedPosterModel = model) }
        _posterError.value = null
    }

    fun updatePosterPrompt(value: String) {
        _formState.update { it.copy(posterPrompt = value) }
        _posterError.value = null
    }

    fun enhancePosterPrompt() {
        val rawIdea = _formState.value.posterPrompt.trim()
        if (rawIdea.isBlank()) {
            _posterError.value = PosterErrorInfo(
                modelName = _formState.value.selectedPosterModel.modelId,
                reason = "Enter a short Hinglish or English idea in the AI Poster Prompt box first."
            )
            return
        }
        if (_isEnhancingPoster.value || _isGeneratingPoster.value) return

        val stage = _workflowStage.value
        val existingNotice = when (stage) {
            is WorkflowStage.TemporaryPreview -> (stage.draft as? EphemeralDraft.Notice)?.draft
            is WorkflowStage.PublishFailed -> (stage.draft as? EphemeralDraft.Notice)?.draft
            else -> null
        }

        _isEnhancingPoster.value = true
        _posterError.value = null

        viewModelScope.launch {
            try {
                val enhanced = aiRepository.enhancePosterPrompt(
                    rawIdea = rawIdea,
                    noticeTitleHint = existingNotice?.title ?: _formState.value.topicPrompt.trim().take(80),
                    categoryHint = existingNotice?.category ?: _formState.value.noticeCategory.label
                )
                _formState.update { it.copy(posterPrompt = enhanced) }
                _toastMessage.value = "Prompt enhanced! Review or tap Generate Poster."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Poster prompt enhancement failed: ${e.javaClass.simpleName}")
                _posterError.value = PosterErrorInfo(
                    modelName = "Prompt Enhancer",
                    reason = GeminiConfig.redactSensitive(e.localizedMessage)
                        .ifBlank { "Unable to enhance prompt right now. Please try again." }
                )
            } finally {
                _isEnhancingPoster.value = false
            }
        }
    }

    fun retryPosterWithFallback(model: PosterImageModel) {
        _formState.update { it.copy(selectedPosterModel = model) }
        _posterError.value = null
        generateNoticePoster()
    }

    fun generateNoticePoster() {
        val currentPrompt = _formState.value.posterPrompt.trim()
        val activeModel = _formState.value.selectedPosterModel
        if (currentPrompt.isBlank()) {
            _posterError.value = PosterErrorInfo(
                modelName = activeModel.modelId,
                reason = "Enter an AI Poster Prompt to generate a visual poster."
            )
            return
        }
        if (_isGeneratingPoster.value) return

        val stage = _workflowStage.value
        val existingNotice = when (stage) {
            is WorkflowStage.TemporaryPreview -> (stage.draft as? EphemeralDraft.Notice)?.draft
            is WorkflowStage.PublishFailed -> (stage.draft as? EphemeralDraft.Notice)?.draft
            else -> null
        }

        _isGeneratingPoster.value = true
        _posterError.value = null

        viewModelScope.launch {
            val s = _studioSettings.value
            try {
                val poster = aiRepository.generatePoster(
                    prompt = currentPrompt,
                    selectedModel = activeModel,
                    noticeTitleHint = existingNotice?.title ?: _formState.value.topicPrompt.trim().take(80),
                    categoryHint = existingNotice?.category ?: _formState.value.noticeCategory.label,
                    extraGeminiKeys = s.extraGeminiKeys,
                    enablePollinationsFallback = s.enablePollinationsFallback,
                    huggingFaceToken = s.huggingFaceToken
                )
                _composerPoster.value = poster
                studioSettingsStore.recordPosterGenerated(poster.providerLabel)

                // Also attach directly if user is currently editing a Notice draft in Preview
                val liveStage = _workflowStage.value
                val liveNoticeDraft = when (liveStage) {
                    is WorkflowStage.TemporaryPreview -> liveStage.draft as? EphemeralDraft.Notice
                    is WorkflowStage.PublishFailed -> liveStage.draft as? EphemeralDraft.Notice
                    else -> null
                }
                if (liveNoticeDraft != null) {
                    _workflowStage.value = WorkflowStage.TemporaryPreview(
                        EphemeralDraft.Notice(liveNoticeDraft.draft.copy(poster = poster))
                    )
                }
                _toastMessage.value = "Poster ready in RAM via ${poster.providerLabel} (${poster.modelUsed})."
            } catch (e: CancellationException) {
                throw e
            } catch (e: PosterGenerationException) {
                Log.w(TAG, "AI poster generation error on ${e.errorInfo.modelName} (quota=${e.errorInfo.isQuotaOrRateLimit})")
                _posterError.value = e.errorInfo
            } catch (e: Exception) {
                Log.e(TAG, "AI poster generation failed: ${e.javaClass.simpleName}")
                _posterError.value = PosterErrorInfo(
                    modelName = activeModel.modelId,
                    reason = GeminiConfig.redactSensitive(e.localizedMessage)
                        .ifBlank { "Unable to generate poster. Check GEMINI_API_KEY or fallback providers in Settings." },
                    suggestedFallbackModel = activeModel.fallbackCandidates().firstOrNull()
                )
            } finally {
                _isGeneratingPoster.value = false
            }
        }
    }

    fun approveNoticeWithPoster() {
        val stage = _workflowStage.value
        val activeNoticeDraft = when (stage) {
            is WorkflowStage.TemporaryPreview -> (stage.draft as? EphemeralDraft.Notice)?.draft
            is WorkflowStage.PublishFailed -> (stage.draft as? EphemeralDraft.Notice)?.draft
            else -> null
        }
        val poster = activeNoticeDraft?.poster ?: _composerPoster.value ?: return
        val form = _formState.value

        val draftToApprove = activeNoticeDraft?.copy(poster = poster) ?: NoticeDraft(
            title = form.topicPrompt.trim().take(80).ifBlank { "Official Announcement" },
            category = form.noticeCategory.label,
            audience = form.audience.trim(),
            body = form.topicPrompt.trim().ifBlank { form.posterPrompt.trim() },
            actionNote = "",
            poster = poster
        )
        _workflowStage.value = WorkflowStage.AdminApproval(
            draft = EphemeralDraft.Notice(draftToApprove),
            adminConfirmed = false
        )
    }

    fun removeNoticePoster() {
        _composerPoster.value = null
        _posterError.value = null
        val stage = _workflowStage.value
        val noticeDraft = when (stage) {
            is WorkflowStage.TemporaryPreview -> stage.draft as? EphemeralDraft.Notice
            is WorkflowStage.PublishFailed -> stage.draft as? EphemeralDraft.Notice
            else -> null
        }
        if (noticeDraft != null) {
            _workflowStage.value = WorkflowStage.TemporaryPreview(
                EphemeralDraft.Notice(noticeDraft.draft.copy(poster = null))
            )
        }
    }

    fun attachGalleryMedia(uri: Uri) {
        if (_isLoadingGalleryMedia.value) return
        _isLoadingGalleryMedia.value = true
        _galleryMediaError.value = null
        _generationError.value = null

        viewModelScope.launch {
            GalleryMediaHelper.inspectAndValidate(getApplication(), uri)
                .onSuccess { selected ->
                    _selectedGalleryMedia.value = selected
                    _galleryMediaError.value = null
                }
                .onFailure { err ->
                    _galleryMediaError.value = err.localizedMessage
                        ?: "Could not validate the selected photo or video."
                }
            _isLoadingGalleryMedia.value = false
        }
    }

    fun removeGalleryMedia() {
        _selectedGalleryMedia.value = null
        _galleryMediaError.value = null
    }

    fun updateGalleryCaption(caption: String) {
        val limited = caption.take(NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT)
        _formState.update { it.copy(galleryCaption = limited) }
    }

    fun updateGalleryCaptionInMemory(caption: String) {
        val limited = caption.take(NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT)
        _formState.update { it.copy(galleryCaption = limited) }
        val stage = _workflowStage.value
        val currentDraft = when (stage) {
            is WorkflowStage.TemporaryPreview -> stage.draft as? EphemeralDraft.GalleryMedia
            is WorkflowStage.PublishFailed -> stage.draft as? EphemeralDraft.GalleryMedia
            else -> null
        } ?: return
        _workflowStage.value = WorkflowStage.TemporaryPreview(
            EphemeralDraft.GalleryMedia(currentDraft.draft.copy(caption = limited))
        )
    }

    fun updateGalleryPhotoSendMode(mode: GalleryPhotoSendMode) {
        _formState.update { it.copy(galleryPhotoSendMode = mode) }
        val stage = _workflowStage.value
        val currentDraft = when (stage) {
            is WorkflowStage.TemporaryPreview -> stage.draft as? EphemeralDraft.GalleryMedia
            is WorkflowStage.PublishFailed -> stage.draft as? EphemeralDraft.GalleryMedia
            else -> null
        } ?: return
        _workflowStage.value = WorkflowStage.TemporaryPreview(
            EphemeralDraft.GalleryMedia(currentDraft.draft.copy(photoSendMode = mode))
        )
    }

    fun proceedGalleryToPreview() {
        val media = _selectedGalleryMedia.value
        if (media == null) {
            _galleryMediaError.value = "Select a photo or video from your gallery first."
            return
        }
        _galleryMediaError.value = null
        _workflowStage.value = WorkflowStage.TemporaryPreview(
            EphemeralDraft.GalleryMedia(
                GalleryMediaDraft(
                    media = media,
                    caption = _formState.value.galleryCaption,
                    photoSendMode = _formState.value.galleryPhotoSendMode
                )
            )
        )
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun attachQuizSourceImage(uri: Uri) {
        if (_isLoadingSourceImage.value) return
        _isLoadingSourceImage.value = true
        _sourceImageError.value = null
        _generationError.value = null

        viewModelScope.launch {
            ImageCompressionHelper.loadQuizSourceImage(getApplication(), uri)
                .onSuccess { source ->
                    _quizSourceImage.value = source
                    _sourceImageError.value = null
                }
                .onFailure { err ->
                    _sourceImageError.value = err.localizedMessage
                        ?: "Could not load selected image."
                }
            _isLoadingSourceImage.value = false
        }
    }

    fun removeQuizSourceImage() {
        _quizSourceImage.value = null
        _sourceImageError.value = null
    }

    fun generateDraft() {
        val currentForm = _formState.value
        if (currentForm.contentType == ContentType.GALLERY_MEDIA) {
            proceedGalleryToPreview()
            return
        }
        val activeSourceImage = if (currentForm.contentType == ContentType.MCQ_QUIZ) {
            _quizSourceImage.value
        } else {
            null
        }

        if (currentForm.topicPrompt.isBlank() && activeSourceImage == null) {
            _generationError.value = if (currentForm.contentType == ContentType.MCQ_QUIZ) {
                "Enter a quiz topic or upload an image (JPEG/PNG) for AI Vision extraction."
            } else {
                "Please enter a topic or instructions for AI generation."
            }
            return
        }

        _generationError.value = null
        _posterError.value = null
        _sourceImageError.value = null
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
                        // Attach already-generated poster, or generate one if user supplied a poster prompt
                        val s = _studioSettings.value
                        val attachedPoster = _composerPoster.value ?: if (currentForm.posterPrompt.isNotBlank()) {
                            try {
                                val generated = aiRepository.generatePoster(
                                    prompt = currentForm.posterPrompt,
                                    selectedModel = currentForm.selectedPosterModel,
                                    noticeTitleHint = notice.title,
                                    categoryHint = notice.category,
                                    extraGeminiKeys = s.extraGeminiKeys,
                                    enablePollinationsFallback = s.enablePollinationsFallback,
                                    huggingFaceToken = s.huggingFaceToken
                                )
                                _composerPoster.value = generated
                                studioSettingsStore.recordPosterGenerated(generated.providerLabel)
                                generated
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: PosterGenerationException) {
                                _posterError.value = e.errorInfo
                                null
                            } catch (e: Exception) {
                                _posterError.value = PosterErrorInfo(
                                    modelName = currentForm.selectedPosterModel.modelId,
                                    reason = GeminiConfig.redactSensitive(e.localizedMessage)
                                        .ifBlank { "Poster could not be generated; you can retry in Preview." },
                                    suggestedFallbackModel = currentForm.selectedPosterModel.fallbackCandidates().firstOrNull()
                                )
                                null
                            }
                        } else {
                            null
                        }
                        EphemeralDraft.Notice(notice.copy(poster = attachedPoster))
                    }
                    ContentType.MCQ_QUIZ -> {
                        val quiz = if (activeSourceImage != null) {
                            aiRepository.generateQuizFromImage(
                                sourceImage = activeSourceImage,
                                optionalFocusPrompt = currentForm.topicPrompt,
                                difficulty = currentForm.quizDifficulty,
                                questionCount = currentForm.quizQuestionCount
                            )
                        } else {
                            aiRepository.generateQuiz(
                                topic = currentForm.topicPrompt,
                                difficulty = currentForm.quizDifficulty,
                                questionCount = currentForm.quizQuestionCount
                            )
                        }
                        EphemeralDraft.Quiz(quiz)
                    }
                    ContentType.GALLERY_MEDIA -> {
                        val media = _selectedGalleryMedia.value
                            ?: throw IllegalStateException("Select a gallery photo or video first.")
                        EphemeralDraft.GalleryMedia(
                            GalleryMediaDraft(
                                media = media,
                                caption = currentForm.galleryCaption,
                                photoSendMode = currentForm.galleryPhotoSendMode
                            )
                        )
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
                _generationError.value = GeminiConfig.redactSensitive(e.localizedMessage)
                    .ifBlank { "Failed to generate content. Check GEMINI_API_KEY and internet connection." }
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

    fun rejectAndClearDraft() {
        _workflowStage.value = WorkflowStage.Compose
        _generationError.value = null
        _posterError.value = null
        _sourceImageError.value = null
        _galleryMediaError.value = null
        _composerPoster.value = null
        _quizSourceImage.value = null
        _selectedGalleryMedia.value = null
        _formState.update { it.copy(topicPrompt = "", posterPrompt = "", galleryCaption = "") }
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

        val rawChatId = _formState.value.targetChatIdInput
        val chatId = TelegramConfig.normalizeAndValidateChatId(rawChatId).getOrElse { err ->
            _workflowStage.value = WorkflowStage.PublishFailed(
                draft = draftToPublish,
                errorMessage = err.localizedMessage ?: "Invalid target Telegram Chat ID."
            )
            return
        }
        if (chatId != rawChatId.trim()) {
            _formState.update { it.copy(targetChatIdInput = chatId) }
        }

        activePublishJob?.cancel()
        activePublishJob = viewModelScope.launch {
            when (draftToPublish) {
                is EphemeralDraft.Notice -> {
                    _workflowStage.value = WorkflowStage.Publishing(
                        draft = draftToPublish,
                        currentStepIndex = 1,
                        totalSteps = 1
                    )
                    val poster = draftToPublish.draft.poster
                    if (poster != null) {
                        telegramRepository.publishNoticePhoto(chatId, draftToPublish.draft, poster)
                            .onSuccess { res ->
                                clearAfterSuccessfulPublish(
                                    PublishReceipt(
                                        contentType = ContentType.NOTICE,
                                        postedCount = 1,
                                        firstMessageId = res.messageId,
                                        sentAsPhoto = true
                                    )
                                )
                            }
                            .onFailure { err ->
                                _workflowStage.value = WorkflowStage.PublishFailed(
                                    draft = draftToPublish,
                                    errorMessage = err.localizedMessage ?: "Telegram photo publishing failed."
                                )
                            }
                    } else {
                        telegramRepository.publishNotice(chatId, draftToPublish.draft)
                            .onSuccess { msgId ->
                                clearAfterSuccessfulPublish(
                                    PublishReceipt(
                                        contentType = ContentType.NOTICE,
                                        postedCount = 1,
                                        firstMessageId = msgId,
                                        sentAsPhoto = false
                                    )
                                )
                            }
                            .onFailure { err ->
                                _workflowStage.value = WorkflowStage.PublishFailed(
                                    draft = draftToPublish,
                                    errorMessage = err.localizedMessage ?: "Telegram publishing failed."
                                )
                            }
                    }
                }

                is EphemeralDraft.Quiz -> {
                    val items = draftToPublish.draft.items
                    val alreadyPublished = draftToPublish.publishedItemIndices.toMutableSet()
                    var firstMessageId: Long? = null
                    var sentInThisAttempt = 0

                    for (index in items.indices) {
                        if (index in alreadyPublished) continue

                        if (sentInThisAttempt > 0) {
                            delay(POLL_PUBLISH_SPACING_MS)
                        }

                        _workflowStage.value = WorkflowStage.Publishing(
                            draft = draftToPublish.copy(publishedItemIndices = alreadyPublished.toSet()),
                            currentStepIndex = index + 1,
                            totalSteps = items.size
                        )

                        val result = telegramRepository.publishMcqPoll(chatId, items[index])
                        if (result.isSuccess) {
                            val published = result.getOrThrow()
                            if (firstMessageId == null) {
                                firstMessageId = published.messageId
                            }
                            pollResultsStore.savePublishedPoll(
                                PublishedPollRecord(
                                    pollId = published.pollId,
                                    messageId = published.messageId,
                                    topicName = draftToPublish.draft.topicTitle.trim()
                                        .ifBlank { "General Quiz" },
                                    questionText = items[index].question.trim(),
                                    options = items[index].options.map { it.trim() },
                                    correctOptionId = items[index].correctOptionIndex,
                                    targetChatId = chatId,
                                    publishedAtEpochMs = System.currentTimeMillis()
                                )
                            )
                            alreadyPublished.add(index)
                            sentInThisAttempt++
                        } else {
                            val err = result.exceptionOrNull()
                            _workflowStage.value = WorkflowStage.PublishFailed(
                                draft = draftToPublish.copy(publishedItemIndices = alreadyPublished.toSet()),
                                errorMessage = err?.localizedMessage
                                    ?: "Failed while publishing question ${index + 1} of ${items.size}."
                            )
                            return@launch
                        }
                    }

                    clearAfterSuccessfulPublish(
                        PublishReceipt(
                            contentType = ContentType.MCQ_QUIZ,
                            postedCount = items.size,
                            firstMessageId = firstMessageId ?: 0L
                        )
                    )
                }

                is EphemeralDraft.GalleryMedia -> {
                    val mediaDraft = draftToPublish.draft
                    _workflowStage.value = WorkflowStage.Publishing(
                        draft = draftToPublish,
                        currentStepIndex = 1,
                        totalSteps = 1,
                        uploadProgress = 0f
                    )
                    telegramRepository.publishGalleryMedia(
                        context = getApplication(),
                        targetChatId = chatId,
                        media = mediaDraft.media,
                        caption = mediaDraft.caption,
                        photoSendMode = mediaDraft.photoSendMode,
                        onProgress = { progress ->
                            _workflowStage.value = WorkflowStage.Publishing(
                                draft = draftToPublish,
                                currentStepIndex = 1,
                                totalSteps = 1,
                                uploadProgress = progress
                            )
                        }
                    ).onSuccess { result ->
                        val isVideo = result.kind == GalleryMediaKind.VIDEO
                        _toastMessage.value = when {
                            isVideo -> "Video sent to Telegram!"
                            result.sentAsDocument -> "Photo sent uncompressed via sendDocument!"
                            else -> "Photo sent to Telegram!"
                        }
                        clearAfterSuccessfulPublish(
                            PublishReceipt(
                                contentType = ContentType.GALLERY_MEDIA,
                                postedCount = 1,
                                firstMessageId = result.messageId,
                                sentAsPhoto = !isVideo && !result.sentAsDocument,
                                sentAsVideo = isVideo,
                                sentAsDocument = result.sentAsDocument
                            )
                        )
                    }.onFailure { err ->
                        val msg = err.localizedMessage
                            ?: "Failed to upload ${mediaDraft.media.kind.label.lowercase()} to Telegram."
                        _toastMessage.value = msg
                        _workflowStage.value = WorkflowStage.PublishFailed(
                            draft = draftToPublish,
                            errorMessage = msg
                        )
                    }
                }
            }
        }
    }

    fun cancelActiveUpload() {
        val current = _workflowStage.value as? WorkflowStage.Publishing ?: return
        activePublishJob?.cancel()
        activePublishJob = null
        _workflowStage.value = WorkflowStage.TemporaryPreview(current.draft)
        _toastMessage.value = "Upload cancelled."
    }

    // ---- Per-Section Scheduled Auto-Upload Queue ----

    private fun resolveNormalizedChatIdOrToast(): String? {
        val raw = _formState.value.targetChatIdInput
        return TelegramConfig.normalizeAndValidateChatId(raw).getOrElse { err ->
            _toastMessage.value = err.localizedMessage ?: "Enter a valid Telegram Chat ID first."
            null
        }
    }

    fun scheduleNoticeJob(scheduledAtMs: Long, autoSendSkipApproval: Boolean) {
        val chatId = resolveNormalizedChatIdOrToast() ?: return
        val form = _formState.value
        val previewNotice = when (val stage = _workflowStage.value) {
            is WorkflowStage.TemporaryPreview -> (stage.draft as? EphemeralDraft.Notice)?.draft
            is WorkflowStage.PublishFailed -> (stage.draft as? EphemeralDraft.Notice)?.draft
            else -> null
        }
        val noticeTitle = previewNotice?.title?.ifBlank { null }
            ?: form.topicPrompt.trim().take(80).ifBlank { "Scheduled Notice" }
        val noticeBody = previewNotice?.body?.ifBlank { null } ?: form.topicPrompt.trim()
        if (noticeBody.isBlank()) {
            _toastMessage.value = "Enter notice text or generate a preview before scheduling."
            return
        }
        val poster = previewNotice?.poster ?: _composerPoster.value
        val encodedPoster = poster?.let { encodePosterCompactly(it) }
        enqueueAndNotify(
            ScheduledJobRecord(
                id = UUID.randomUUID().toString(),
                type = ScheduledJobType.NOTICE,
                title = noticeTitle,
                targetChatId = chatId,
                scheduledAtEpochMs = scheduledAtMs,
                autoSendSkipApproval = autoSendSkipApproval,
                noticeTitle = noticeTitle,
                noticeCategory = previewNotice?.category ?: form.noticeCategory.label,
                noticeAudience = previewNotice?.audience ?: form.audience.trim(),
                noticeBody = noticeBody,
                noticeActionNote = previewNotice?.actionNote.orEmpty(),
                posterBase64 = encodedPoster?.first,
                posterMimeType = encodedPoster?.second ?: "image/jpeg"
            )
        )
    }

    fun scheduleQuizJob(scheduledAtMs: Long, autoSendSkipApproval: Boolean) {
        val chatId = resolveNormalizedChatIdOrToast() ?: return
        val quizDraft = when (val stage = _workflowStage.value) {
            is WorkflowStage.TemporaryPreview -> (stage.draft as? EphemeralDraft.Quiz)?.draft
            is WorkflowStage.PublishFailed -> (stage.draft as? EphemeralDraft.Quiz)?.draft
            else -> null
        }
        if (quizDraft == null || quizDraft.items.isEmpty()) {
            _toastMessage.value = "Generate an MCQ quiz preview first to schedule it."
            return
        }
        val payloads = quizDraft.items.map {
            ScheduledMcqItemPayload(
                question = it.question,
                options = it.options,
                correctOptionIndex = it.correctOptionIndex,
                explanation = it.explanation
            )
        }
        enqueueAndNotify(
            ScheduledJobRecord(
                id = UUID.randomUUID().toString(),
                type = ScheduledJobType.MCQ_QUIZ,
                title = "${quizDraft.topicTitle.take(40)} (${payloads.size} polls)",
                targetChatId = chatId,
                scheduledAtEpochMs = scheduledAtMs,
                autoSendSkipApproval = autoSendSkipApproval,
                quizTopicTitle = quizDraft.topicTitle.ifBlank { "Scheduled Quiz" },
                quizItems = payloads
            )
        )
    }

    fun schedulePosterJob(scheduledAtMs: Long, autoSendSkipApproval: Boolean) {
        val chatId = resolveNormalizedChatIdOrToast() ?: return
        val previewNotice = when (val stage = _workflowStage.value) {
            is WorkflowStage.TemporaryPreview -> (stage.draft as? EphemeralDraft.Notice)?.draft
            is WorkflowStage.PublishFailed -> (stage.draft as? EphemeralDraft.Notice)?.draft
            else -> null
        }
        val poster = previewNotice?.poster ?: _composerPoster.value
        if (poster == null) {
            _toastMessage.value = "Generate an AI poster first before scheduling it."
            return
        }
        val encoded = encodePosterCompactly(poster)
        val caption = previewNotice?.toTelegramPhotoCaption()?.first
            ?: _formState.value.topicPrompt.trim().take(NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT)
        enqueueAndNotify(
            ScheduledJobRecord(
                id = UUID.randomUUID().toString(),
                type = ScheduledJobType.AI_POSTER,
                title = previewNotice?.title?.take(45)?.ifBlank { "AI Poster" } ?: "AI Poster",
                targetChatId = chatId,
                scheduledAtEpochMs = scheduledAtMs,
                autoSendSkipApproval = autoSendSkipApproval,
                posterBase64 = encoded.first,
                posterMimeType = encoded.second,
                posterCaption = caption
            )
        )
    }

    fun scheduleGalleryJob(scheduledAtMs: Long, autoSendSkipApproval: Boolean) {
        val chatId = resolveNormalizedChatIdOrToast() ?: return
        val previewGallery = when (val stage = _workflowStage.value) {
            is WorkflowStage.TemporaryPreview -> (stage.draft as? EphemeralDraft.GalleryMedia)?.draft
            is WorkflowStage.PublishFailed -> (stage.draft as? EphemeralDraft.GalleryMedia)?.draft
            else -> null
        }
        val media = previewGallery?.media ?: _selectedGalleryMedia.value
        if (media == null) {
            _toastMessage.value = "Select a gallery photo or video first before scheduling."
            return
        }
        enqueueAndNotify(
            ScheduledJobRecord(
                id = UUID.randomUUID().toString(),
                type = ScheduledJobType.GALLERY_MEDIA,
                title = media.displayName,
                targetChatId = chatId,
                scheduledAtEpochMs = scheduledAtMs,
                autoSendSkipApproval = autoSendSkipApproval,
                galleryUriString = media.uriString,
                galleryDisplayName = media.displayName,
                galleryMimeType = media.mimeType,
                gallerySizeBytes = media.sizeBytes,
                galleryIsVideo = media.kind == GalleryMediaKind.VIDEO,
                galleryCaption = previewGallery?.caption ?: _formState.value.galleryCaption,
                gallerySendMode = (previewGallery?.photoSendMode ?: _formState.value.galleryPhotoSendMode).name
            )
        )
    }

    private fun encodePosterCompactly(poster: GeneratedPoster): Pair<String, String> {
        val b64 = Base64.encodeToString(poster.imageBytes, Base64.NO_WRAP)
        return b64 to poster.mimeType
    }

    private fun enqueueAndNotify(job: ScheduledJobRecord) {
        viewModelScope.launch {
            scheduledJobsStore.enqueueJob(job)
            _toastMessage.value = "Added ${job.type.label} to Scheduled Queue."
            val webhookUrl = _studioSettings.value.schedulerWebhookUrl
            if (webhookUrl.isNotBlank()) {
                val payload = JSONObject().apply {
                    put("jobId", job.id)
                    put("type", job.type.name)
                    put("title", job.title)
                    put("targetChatId", job.targetChatId)
                    put("scheduledAtEpochMs", job.scheduledAtEpochMs)
                    put("autoSendSkipApproval", job.autoSendSkipApproval)
                }.toString()
                telegramRepository.dispatchScheduledWebhook(webhookUrl, payload)
                    .onSuccess {
                        scheduledJobsStore.updateJob(job.id) { it.copy(webhookDispatched = true) }
                    }
                    .onFailure {
                        Log.w(TAG, "Optional scheduler webhook dispatch failed.")
                    }
            }
        }
    }

    private fun processDueScheduledJobs() {
        val now = System.currentTimeMillis()
        val due = _scheduledJobs.value.filter { job ->
            job.status == ScheduledJobStatus.SCHEDULED &&
                job.autoSendSkipApproval &&
                job.scheduledAtEpochMs <= now &&
                job.id !in activeScheduledJobIds
        }
        due.forEach { executeScheduledJob(it) }
    }

    fun sendScheduledJobNow(jobId: String) {
        val job = _scheduledJobs.value.firstOrNull { it.id == jobId } ?: return
        executeScheduledJob(job)
    }

    fun cancelScheduledJob(jobId: String) {
        viewModelScope.launch {
            scheduledJobsStore.updateJob(jobId) {
                it.copy(status = ScheduledJobStatus.CANCELLED)
            }
            _toastMessage.value = "Scheduled job cancelled."
        }
    }

    fun retryScheduledJob(jobId: String) {
        val job = _scheduledJobs.value.firstOrNull { it.id == jobId } ?: return
        executeScheduledJob(job.copy(status = ScheduledJobStatus.SCHEDULED, lastError = ""))
    }

    fun deleteScheduledJob(jobId: String) {
        viewModelScope.launch {
            scheduledJobsStore.deleteJob(jobId)
        }
    }

    fun clearFinishedScheduledJobs() {
        viewModelScope.launch {
            scheduledJobsStore.clearFinished()
        }
    }

    private fun executeScheduledJob(job: ScheduledJobRecord) {
        if (!activeScheduledJobIds.add(job.id)) return
        viewModelScope.launch {
            try {
                scheduledJobsStore.updateJob(job.id) {
                    it.copy(status = ScheduledJobStatus.SENDING, lastError = "")
                }
                val result: Result<Long> = when (job.type) {
                    ScheduledJobType.NOTICE -> {
                        val draft = NoticeDraft(
                            title = job.noticeTitle.ifBlank { job.title },
                            category = job.noticeCategory.ifBlank { "Academic" },
                            audience = job.noticeAudience,
                            body = job.noticeBody,
                            actionNote = job.noticeActionNote
                        )
                        val posterBytes = job.posterBase64?.takeIf { it.isNotBlank() }?.let {
                            runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull()
                        }
                        if (posterBytes != null && posterBytes.isNotEmpty()) {
                            telegramRepository.publishNoticePhoto(
                                targetChatId = job.targetChatId,
                                notice = draft,
                                poster = GeneratedPoster(
                                    imageBytes = posterBytes,
                                    mimeType = job.posterMimeType
                                )
                            ).map { it.messageId }
                        } else {
                            telegramRepository.publishNotice(job.targetChatId, draft)
                        }
                    }

                    ScheduledJobType.AI_POSTER -> {
                        val posterBytes = job.posterBase64?.takeIf { it.isNotBlank() }?.let {
                            runCatching { Base64.decode(it, Base64.NO_WRAP) }.getOrNull()
                        }
                        if (posterBytes == null || posterBytes.isEmpty()) {
                            Result.failure(IllegalStateException("Scheduled poster data is missing."))
                        } else {
                            val stubNotice = NoticeDraft(
                                title = job.title,
                                category = "Notice",
                                audience = "",
                                body = job.posterCaption,
                                actionNote = ""
                            )
                            telegramRepository.publishNoticePhoto(
                                targetChatId = job.targetChatId,
                                notice = stubNotice,
                                poster = GeneratedPoster(
                                    imageBytes = posterBytes,
                                    mimeType = job.posterMimeType
                                )
                            ).map { it.messageId }
                        }
                    }

                    ScheduledJobType.MCQ_QUIZ -> {
                        var firstMsgId = 0L
                        var failure: Throwable? = null
                        job.quizItems.forEachIndexed { idx, payload ->
                            if (failure != null) return@forEachIndexed
                            if (idx > 0) delay(POLL_PUBLISH_SPACING_MS)
                            val item = McqItem(
                                question = payload.question,
                                options = payload.options,
                                correctOptionIndex = payload.correctOptionIndex,
                                explanation = payload.explanation
                            )
                            telegramRepository.publishMcqPoll(job.targetChatId, item)
                                .onSuccess { published ->
                                    if (firstMsgId == 0L) firstMsgId = published.messageId
                                    pollResultsStore.savePublishedPoll(
                                        PublishedPollRecord(
                                            pollId = published.pollId,
                                            messageId = published.messageId,
                                            topicName = job.quizTopicTitle.ifBlank { "Scheduled Quiz" },
                                            questionText = item.question.trim(),
                                            options = item.options.map { it.trim() },
                                            correctOptionId = item.correctOptionIndex,
                                            targetChatId = job.targetChatId,
                                            publishedAtEpochMs = System.currentTimeMillis()
                                        )
                                    )
                                }
                                .onFailure { err -> failure = err }
                        }
                        if (failure != null) Result.failure(failure!!) else Result.success(firstMsgId)
                    }

                    ScheduledJobType.GALLERY_MEDIA -> {
                        val sendMode = runCatching {
                            GalleryPhotoSendMode.valueOf(job.gallerySendMode)
                        }.getOrDefault(GalleryPhotoSendMode.AUTO_COMPRESS_PHOTO)
                        val media = SelectedGalleryMedia(
                            uriString = job.galleryUriString,
                            displayName = job.galleryDisplayName.ifBlank { "media" },
                            mimeType = job.galleryMimeType.ifBlank { if (job.galleryIsVideo) "video/mp4" else "image/jpeg" },
                            sizeBytes = job.gallerySizeBytes,
                            kind = if (job.galleryIsVideo) GalleryMediaKind.VIDEO else GalleryMediaKind.PHOTO
                        )
                        telegramRepository.publishGalleryMedia(
                            context = getApplication(),
                            targetChatId = job.targetChatId,
                            media = media,
                            caption = job.galleryCaption,
                            photoSendMode = sendMode,
                            onProgress = {}
                        ).map { it.messageId }
                    }
                }

                result.onSuccess { msgId ->
                    scheduledJobsStore.updateJob(job.id) {
                        it.copy(
                            status = ScheduledJobStatus.SENT,
                            postedMessageId = msgId,
                            lastError = ""
                        )
                    }
                    _toastMessage.value = "Scheduled ${job.type.label} sent to Telegram!"
                }.onFailure { err ->
                    scheduledJobsStore.updateJob(job.id) {
                        it.copy(
                            status = ScheduledJobStatus.FAILED,
                            lastError = TelegramConfig.redactSensitive(err.localizedMessage)
                                .ifBlank { "Scheduled upload failed." }
                        )
                    }
                    _toastMessage.value = "Scheduled ${job.type.label} failed — check queue."
                }
            } finally {
                activeScheduledJobIds.remove(job.id)
            }
        }
    }

    private fun clearAfterSuccessfulPublish(receipt: PublishReceipt) {
        _formState.update { it.copy(topicPrompt = "", posterPrompt = "", galleryCaption = "") }
        _composerPoster.value = null
        _quizSourceImage.value = null
        _selectedGalleryMedia.value = null
        _posterError.value = null
        _sourceImageError.value = null
        _galleryMediaError.value = null
        _generationError.value = null
        _workflowStage.value = WorkflowStage.PublishedAndCleared(receipt)
        Log.i(TAG, "Published permanently to Telegram; temporary draft cleared from RAM.")
    }

    fun startFreshAfterReceipt() {
        _workflowStage.value = WorkflowStage.Compose
        _generationError.value = null
    }

    // ---- Floating Female AI Voice Avatar Assistant ----

    fun toggleAssistantPanel() {
        val nextOpen = !_assistantState.value.isPanelOpen
        _assistantState.update {
            it.copy(
                isPanelOpen = nextOpen,
                errorMessage = if (nextOpen) it.errorMessage else null
            )
        }
        if (nextOpen && _assistantState.value.isVoiceEnabled && !_assistantState.value.hasGreetedThisSession) {
            greetAssistantSession()
        }
        if (!nextOpen) {
            voiceAssistantEngine.stopListening()
        }
    }

    fun closeAssistantPanel() {
        voiceAssistantEngine.stopListening()
        _assistantState.update {
            it.copy(
                isPanelOpen = false,
                partialTranscript = "",
                avatarState = if (it.isProcessingCommand) VoiceAvatarState.THINKING else VoiceAvatarState.IDLE
            )
        }
    }

    fun setAssistantVoiceEnabled(enabled: Boolean) {
        _assistantState.update {
            it.copy(
                isVoiceEnabled = enabled,
                statusNotice = if (enabled) "Voice mode ON (hi-IN / en-IN)" else "Voice mode muted (text mode active)",
                errorMessage = null
            )
        }
        if (enabled) {
            if (!_assistantState.value.hasGreetedThisSession) {
                greetAssistantSession()
            }
        } else {
            voiceAssistantEngine.stopSpeaking()
            voiceAssistantEngine.stopListening()
        }
    }

    private fun greetAssistantSession() {
        val greeting = AssistantDefaults.GREETING_HINGLISH
        _assistantState.update {
            it.copy(
                hasGreetedThisSession = true,
                assistantReply = greeting,
                errorMessage = null
            )
        }
        if (_assistantState.value.isVoiceEnabled && _assistantState.value.isTtsReady) {
            voiceAssistantEngine.speak(greeting)
        }
    }

    fun onAssistantMicPermissionDenied() {
        _assistantState.update {
            it.copy(
                errorMessage = "Microphone permission denied. Aap niche text box me command type kar sakte hain aur notes attach kar sakte hain.",
                avatarState = VoiceAvatarState.IDLE
            )
        }
    }

    fun toggleAssistantListening() {
        if (_assistantState.value.avatarState == VoiceAvatarState.LISTENING) {
            voiceAssistantEngine.stopListening()
            return
        }
        _assistantState.update {
            it.copy(
                errorMessage = null,
                statusNotice = "Listening in Hindi / Hinglish…",
                partialTranscript = ""
            )
        }
        voiceAssistantEngine.startListening()
    }

    fun stopAssistantSpeaking() {
        voiceAssistantEngine.stopSpeaking()
    }

    fun attachAssistantNote(uri: Uri) {
        if (_assistantState.value.isLoadingNote) return
        _assistantState.update { it.copy(isLoadingNote = true, errorMessage = null) }
        viewModelScope.launch {
            AssistantNotesHelper.loadNoteFromUri(getApplication(), uri)
                .onSuccess { note ->
                    _assistantState.update {
                        it.copy(
                            attachedNote = note,
                            isLoadingNote = false,
                            statusNotice = "${note.kind.label} attached: ${note.displayName}",
                            errorMessage = null
                        )
                    }
                }
                .onFailure { err ->
                    _assistantState.update {
                        it.copy(
                            isLoadingNote = false,
                            errorMessage = err.localizedMessage ?: "Could not load notes file."
                        )
                    }
                }
        }
    }

    fun removeAssistantNote() {
        _assistantState.update { it.copy(attachedNote = null, statusNotice = null) }
    }

    private fun speakAssistantReply(reply: String) {
        _assistantState.update {
            it.copy(assistantReply = reply)
        }
        if (_assistantState.value.isVoiceEnabled) {
            voiceAssistantEngine.speak(reply)
        }
    }

    fun submitAssistantCommand(rawCommand: String) {
        val cleanCmd = rawCommand.trim()
        if (cleanCmd.isBlank() || _assistantState.value.isProcessingCommand) return

        val attachedNote = _assistantState.value.attachedNote
        val hasGalleryMedia = _selectedGalleryMedia.value != null

        _assistantState.update {
            it.copy(
                userTranscript = cleanCmd,
                partialTranscript = "",
                isProcessingCommand = true,
                avatarState = VoiceAvatarState.THINKING,
                errorMessage = null,
                statusNotice = "Understanding command…"
            )
        }

        viewModelScope.launch {
            try {
                val intent: AssistantParsedIntent = aiRepository.parseAssistantIntent(
                    userCommand = cleanCmd,
                    attachedNote = attachedNote,
                    hasSelectedGalleryMedia = hasGalleryMedia
                )
                executeAssistantIntent(intent, cleanCmd, attachedNote)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val safeMsg = GeminiConfig.redactSensitive(e.localizedMessage)
                    .ifBlank { "Unable to process your command right now. Check GEMINI_API_KEY and retry." }
                _assistantState.update {
                    it.copy(
                        isProcessingCommand = false,
                        avatarState = VoiceAvatarState.IDLE,
                        errorMessage = safeMsg,
                        statusNotice = null
                    )
                }
                speakAssistantReply("Maaf kijiye Piyush sir, abhi command process nahi ho paya. Kripya dobara try kijiye.")
            }
        }
    }

    private suspend fun executeAssistantIntent(
        intent: AssistantParsedIntent,
        rawCommand: String,
        attachedNote: AttachedAssistantNote?
    ) {
        val scheduleMs = AssistantDefaults.resolveIstScheduleEpochMs(intent)
        val chatId = TelegramConfig.normalizeAndValidateChatId(_formState.value.targetChatIdInput)
            .getOrNull()

        when (intent.action) {
            AssistantActionType.GENERATE_MCQ_QUIZ -> {
                _assistantState.update { it.copy(statusNotice = "Generating objective questions…") }
                val focus = intent.topic.ifBlank { rawCommand }
                val rawQuiz = if (attachedNote != null) {
                    aiRepository.generateQuizFromNotes(
                        note = attachedNote,
                        focusPrompt = focus,
                        questionCount = intent.questionCount,
                        numberWise = intent.numberWise,
                        difficulty = _formState.value.quizDifficulty
                    )
                } else {
                    val generated = aiRepository.generateQuiz(
                        topic = focus,
                        difficulty = _formState.value.quizDifficulty,
                        questionCount = intent.questionCount
                    )
                    if (intent.numberWise) {
                        generated.copy(items = AssistantDefaults.formatMcqItemsNumberWise(generated.items))
                    } else {
                        generated
                    }
                }

                // Always switch to Broadcast Studio & load generated quiz into RAM preview
                _activeTab.value = StudioTab.BROADCAST
                _formState.update { it.copy(contentType = ContentType.MCQ_QUIZ) }
                _workflowStage.value = WorkflowStage.TemporaryPreview(EphemeralDraft.Quiz(rawQuiz))

                if (scheduleMs != null && chatId != null) {
                    val payloads = rawQuiz.items.map {
                        ScheduledMcqItemPayload(
                            question = it.question,
                            options = it.options,
                            correctOptionIndex = it.correctOptionIndex,
                            explanation = it.explanation
                        )
                    }
                    enqueueAndNotify(
                        ScheduledJobRecord(
                            id = UUID.randomUUID().toString(),
                            type = ScheduledJobType.MCQ_QUIZ,
                            title = "${rawQuiz.topicTitle.take(40)} (${payloads.size} polls)",
                            targetChatId = chatId,
                            scheduledAtEpochMs = scheduleMs,
                            autoSendSkipApproval = true,
                            quizTopicTitle = rawQuiz.topicTitle.ifBlank { "Objective Quiz" },
                            quizItems = payloads
                        )
                    )
                    val timeLabel = AssistantDefaults.formatIstSpeechTime(scheduleMs)
                    val shortClock = AssistantDefaults.formatIstShortTime(scheduleMs)
                    val confirmReply =
                        "Ji Piyush sir, maine ${rawQuiz.items.size} important objective questions number-wise set kar diye hain aur $timeLabel baje Telegram par schedule kar diya hai."
                    _assistantState.update {
                        it.copy(
                            isProcessingCommand = false,
                            avatarState = VoiceAvatarState.IDLE,
                            statusNotice = "Scheduled ${rawQuiz.items.size} numbered MCQs for $shortClock IST (Auto-send ON)",
                            attachedNote = null
                        )
                    }
                    speakAssistantReply(confirmReply)
                } else {
                    val reply = if (scheduleMs != null && chatId == null) {
                        "Ji Piyush sir, maine ${rawQuiz.items.size} objective questions number-wise taiyar kar diye hain. Schedule karne ke liye kripya valid Telegram Chat ID set kijiye."
                    } else {
                        "Ji Piyush sir, maine ${rawQuiz.items.size} important objective questions number-wise preview me load kar diye hain."
                    }
                    _assistantState.update {
                        it.copy(
                            isProcessingCommand = false,
                            avatarState = VoiceAvatarState.IDLE,
                            statusNotice = "Loaded ${rawQuiz.items.size} numbered MCQs into Preview",
                            attachedNote = null
                        )
                    }
                    speakAssistantReply(reply)
                }
            }

            AssistantActionType.DRAFT_NOTICE -> {
                _assistantState.update { it.copy(statusNotice = "Drafting notice…") }
                val notice = aiRepository.generateNotice(
                    topic = intent.topic.ifBlank { rawCommand },
                    category = _formState.value.noticeCategory,
                    audience = _formState.value.audience
                )
                _activeTab.value = StudioTab.BROADCAST
                _formState.update { it.copy(contentType = ContentType.NOTICE) }
                _workflowStage.value = WorkflowStage.TemporaryPreview(EphemeralDraft.Notice(notice))

                if (scheduleMs != null && chatId != null) {
                    enqueueAndNotify(
                        ScheduledJobRecord(
                            id = UUID.randomUUID().toString(),
                            type = ScheduledJobType.NOTICE,
                            title = notice.title,
                            targetChatId = chatId,
                            scheduledAtEpochMs = scheduleMs,
                            autoSendSkipApproval = true,
                            noticeTitle = notice.title,
                            noticeCategory = notice.category,
                            noticeAudience = notice.audience,
                            noticeBody = notice.body,
                            noticeActionNote = notice.actionNote
                        )
                    )
                    val timeLabel = AssistantDefaults.formatIstSpeechTime(scheduleMs)
                    val shortClock = AssistantDefaults.formatIstShortTime(scheduleMs)
                    _assistantState.update {
                        it.copy(
                            isProcessingCommand = false,
                            avatarState = VoiceAvatarState.IDLE,
                            statusNotice = "Notice scheduled for $shortClock IST (Auto-send ON)"
                        )
                    }
                    speakAssistantReply(
                        "Ji Piyush sir, maine notice taiyar karke $timeLabel baje Telegram par schedule kar diya hai."
                    )
                } else {
                    _assistantState.update {
                        it.copy(
                            isProcessingCommand = false,
                            avatarState = VoiceAvatarState.IDLE,
                            statusNotice = "Notice loaded into Preview"
                        )
                    }
                    speakAssistantReply(
                        intent.spokenReply.ifBlank { "Ji Piyush sir, notice preview me ready hai." }
                    )
                }
            }

            AssistantActionType.GENERATE_POSTER -> {
                val posterPrompt = intent.topic.ifBlank { rawCommand }
                _activeTab.value = StudioTab.BROADCAST
                _formState.update {
                    it.copy(
                        contentType = ContentType.NOTICE,
                        posterPrompt = posterPrompt
                    )
                }
                _assistantState.update { it.copy(statusNotice = "Generating AI poster…") }
                val s = _studioSettings.value
                val poster = aiRepository.generatePoster(
                    prompt = posterPrompt,
                    selectedModel = _formState.value.selectedPosterModel,
                    noticeTitleHint = posterPrompt.take(70),
                    categoryHint = _formState.value.noticeCategory.label,
                    extraGeminiKeys = s.extraGeminiKeys,
                    enablePollinationsFallback = s.enablePollinationsFallback,
                    huggingFaceToken = s.huggingFaceToken
                )
                _composerPoster.value = poster
                studioSettingsStore.recordPosterGenerated(poster.providerLabel)
                if (scheduleMs != null && chatId != null) {
                    val encoded = encodePosterCompactly(poster)
                    enqueueAndNotify(
                        ScheduledJobRecord(
                            id = UUID.randomUUID().toString(),
                            type = ScheduledJobType.AI_POSTER,
                            title = posterPrompt.take(45).ifBlank { "AI Poster" },
                            targetChatId = chatId,
                            scheduledAtEpochMs = scheduleMs,
                            autoSendSkipApproval = true,
                            posterBase64 = encoded.first,
                            posterMimeType = encoded.second,
                            posterCaption = posterPrompt.take(NoticeDraft.TELEGRAM_PHOTO_CAPTION_LIMIT)
                        )
                    )
                    val timeLabel = AssistantDefaults.formatIstSpeechTime(scheduleMs)
                    val shortClock = AssistantDefaults.formatIstShortTime(scheduleMs)
                    _assistantState.update {
                        it.copy(
                            isProcessingCommand = false,
                            avatarState = VoiceAvatarState.IDLE,
                            statusNotice = "Poster scheduled for $shortClock IST (${poster.providerLabel})"
                        )
                    }
                    speakAssistantReply("Ji Piyush sir, AI poster bana kar $timeLabel baje Telegram par schedule kar diya hai.")
                } else {
                    _assistantState.update {
                        it.copy(
                            isProcessingCommand = false,
                            avatarState = VoiceAvatarState.IDLE,
                            statusNotice = "Poster ready via ${poster.providerLabel}"
                        )
                    }
                    speakAssistantReply("Ji Piyush sir, aapka AI poster taiyar hai.")
                }
            }

            AssistantActionType.SEND_GALLERY -> {
                _activeTab.value = StudioTab.BROADCAST
                _formState.update { it.copy(contentType = ContentType.GALLERY_MEDIA) }
                val media = _selectedGalleryMedia.value
                if (media == null) {
                    _assistantState.update {
                        it.copy(
                            isProcessingCommand = false,
                            avatarState = VoiceAvatarState.IDLE,
                            statusNotice = "Switched to Gallery tab — pick a photo or video first."
                        )
                    }
                    speakAssistantReply("Ji Piyush sir, Gallery tab open kar diya hai. Kripya photo ya video select kijiye.")
                } else if (scheduleMs != null && chatId != null) {
                    scheduleGalleryJob(scheduleMs, autoSendSkipApproval = true)
                    val timeLabel = AssistantDefaults.formatIstSpeechTime(scheduleMs)
                    _assistantState.update {
                        it.copy(
                            isProcessingCommand = false,
                            avatarState = VoiceAvatarState.IDLE,
                            statusNotice = "Gallery media scheduled for ${AssistantDefaults.formatIstShortTime(scheduleMs)} IST"
                        )
                    }
                    speakAssistantReply("Ji Piyush sir, selected gallery media $timeLabel baje Telegram par schedule kar diya hai.")
                } else {
                    proceedGalleryToPreview()
                    _assistantState.update {
                        it.copy(
                            isProcessingCommand = false,
                            avatarState = VoiceAvatarState.IDLE,
                            statusNotice = "Gallery media opened in Preview."
                        )
                    }
                    speakAssistantReply("Ji Piyush sir, selected media preview me open kar diya hai.")
                }
            }

            AssistantActionType.GENERAL_CHAT -> {
                val reply = intent.spokenReply.ifBlank {
                    "Ji Piyush sir, aap notes attach karke bol sakte hain ya koi notice/quiz banane ko keh sakte hain."
                }
                _assistantState.update {
                    it.copy(
                        isProcessingCommand = false,
                        avatarState = VoiceAvatarState.IDLE,
                        statusNotice = null
                    )
                }
                speakAssistantReply(reply)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceAssistantEngine.release()
    }
}
