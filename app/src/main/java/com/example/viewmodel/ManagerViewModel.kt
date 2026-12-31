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
import com.example.data.GeminiKeyStatusInfo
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
import com.example.model.OfflineMcqParser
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
import com.example.data.McqJsonParser
import com.example.data.TelegramApiException
import com.example.data.TelegramMessageFormatter
import com.example.model.NotesBatchProgress
import com.example.model.NotesBatchRecord
import com.example.model.NotesBatchStatus
import com.example.model.QuizItemSendStatus
import com.example.model.QuizPublishMode
import org.json.JSONObject
import java.util.UUID

private const val TAG = "ManagerViewModel"
private const val POLL_PUBLISH_SPACING_MS = 250L
private const val MESSAGE_CHUNK_SPACING_MS = 150L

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
    val galleryPhotoSendMode: GalleryPhotoSendMode = GalleryPhotoSendMode.AUTO_COMPRESS_PHOTO,
    val quizPublishMode: QuizPublishMode = QuizPublishMode.NATIVE_POLLS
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

sealed interface GeminiSpeedCheckState {
    data object Idle : GeminiSpeedCheckState
    data object Checking : GeminiSpeedCheckState
    data class Verified(
        val modelUsed: String,
        val latencyMs: Long,
        val activeKeyCount: Int,
        val providerBadge: String = "Gemini #1"
    ) : GeminiSpeedCheckState
    data class Failed(val message: String) : GeminiSpeedCheckState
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
    val isRegrading: Boolean = false,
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

    private val _geminiSpeedCheckState = MutableStateFlow<GeminiSpeedCheckState>(GeminiSpeedCheckState.Idle)
    val geminiSpeedCheckState: StateFlow<GeminiSpeedCheckState> = _geminiSpeedCheckState.asStateFlow()

    private val _keyStatuses = MutableStateFlow<Map<String, GeminiKeyStatusInfo>>(emptyMap())
    val keyStatuses: StateFlow<Map<String, GeminiKeyStatusInfo>> = _keyStatuses.asStateFlow()

    private val _testingKeyFingerprints = MutableStateFlow<Set<String>>(emptySet())
    val testingKeyFingerprints: StateFlow<Set<String>> = _testingKeyFingerprints.asStateFlow()

    private val _lastAiProviderBadge = MutableStateFlow("")
    val lastAiProviderBadge: StateFlow<String> = _lastAiProviderBadge.asStateFlow()

    private val _scheduledJobs = MutableStateFlow<List<ScheduledJobRecord>>(emptyList())
    val scheduledJobs: StateFlow<List<ScheduledJobRecord>> = _scheduledJobs.asStateFlow()

    private var activePublishJob: Job? = null
    private var activeGenerationJob: Job? = null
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

    private val _quizSourceImages = MutableStateFlow<List<QuizSourceImage>>(emptyList())
    val quizSourceImages: StateFlow<List<QuizSourceImage>> = _quizSourceImages.asStateFlow()

    private val _isLoadingSourceImage = MutableStateFlow(false)
    val isLoadingSourceImage: StateFlow<Boolean> = _isLoadingSourceImage.asStateFlow()

    private val _sourceImageLoadProgress = MutableStateFlow<String?>(null)
    val sourceImageLoadProgress: StateFlow<String?> = _sourceImageLoadProgress.asStateFlow()

    private val _sourceImageError = MutableStateFlow<String?>(null)
    val sourceImageError: StateFlow<String?> = _sourceImageError.asStateFlow()

    private val _sourceImageCompressionBadge = MutableStateFlow<String?>(null)
    val sourceImageCompressionBadge: StateFlow<String?> = _sourceImageCompressionBadge.asStateFlow()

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
        // Pre-warm DNS/TLS pools in the background so first tap skips handshake latency
        aiRepository.prewarmConnection()
        telegramRepository.prewarmConnection()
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
                if (settings.lastAiProviderBadge.isNotBlank() && _lastAiProviderBadge.value.isBlank()) {
                    _lastAiProviderBadge.value = settings.lastAiProviderBadge
                }
                refreshKeyStatusSnapshot(settings)
            }
        }
        viewModelScope.launch {
            aiRepository.lastProviderBadge.collect { badge ->
                if (badge.isNotBlank()) {
                    _lastAiProviderBadge.value = badge
                    studioSettingsStore.recordAiProviderUsed(badge)
                }
            }
        }
        viewModelScope.launch {
            aiRepository.keyStatusesVersion.collect {
                refreshKeyStatusSnapshot(_studioSettings.value)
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

    private fun refreshKeyStatusSnapshot(settings: StudioSettings) {
        val pool = AiContentRepository.mergeUniqueKeyPool(
            primaryKey = if (GeminiConfig.isConfigured()) GeminiConfig.apiKey() else null,
            extraKeys = settings.extraGeminiKeys
        )
        _keyStatuses.value = aiRepository.getKeyStatusSnapshot(pool)
    }

    fun getPrimaryGeminiKeyOrNull(): String? =
        if (GeminiConfig.isConfigured()) GeminiConfig.apiKey() else null

    fun addExtraGeminiKey(rawKey: String) {
        addExtraGeminiKeysBulk(rawKey)
    }

    fun addExtraGeminiKeysBulk(rawText: String) {
        viewModelScope.launch {
            studioSettingsStore.addExtraGeminiKeysBulk(rawText)
                .onSuccess { count ->
                    aiRepository.clearHealthCache()
                    _geminiSpeedCheckState.value = GeminiSpeedCheckState.Idle
                    _toastMessage.value = if (count > 0) {
                        "Added $count backup Gemini key(s) to pool."
                    } else {
                        "Key(s) already exist in your pool."
                    }
                }
                .onFailure { err ->
                    _toastMessage.value = err.localizedMessage ?: "Invalid Gemini API key(s)."
                }
        }
    }

    fun removeExtraGeminiKey(key: String) {
        viewModelScope.launch {
            studioSettingsStore.removeExtraGeminiKey(key)
            aiRepository.clearHealthCache()
            _geminiSpeedCheckState.value = GeminiSpeedCheckState.Idle
            _toastMessage.value = "Backup Gemini key removed."
        }
    }

    fun testSingleGeminiKey(apiKey: String) {
        val fp = AiContentRepository.keyFingerprint(apiKey)
        if (fp in _testingKeyFingerprints.value) return
        _testingKeyFingerprints.update { it + fp }
        viewModelScope.launch {
            try {
                val res = aiRepository.testSingleGeminiKey(
                    apiKey = apiKey,
                    modelId = _studioSettings.value.effectiveGeminiModelId()
                )
                refreshKeyStatusSnapshot(_studioSettings.value)
                _toastMessage.value = "Key ${StudioSettingsStore.maskKey(apiKey)} Active (${res.latencyMs} ms • ${res.modelUsed})"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                refreshKeyStatusSnapshot(_studioSettings.value)
                val safeMsg = GeminiConfig.redactSensitive(e.localizedMessage)
                    .ifBlank { "Key test failed." }
                _toastMessage.value = "Key ${StudioSettingsStore.maskKey(apiKey)}: $safeMsg"
            } finally {
                _testingKeyFingerprints.update { it - fp }
            }
        }
    }

    fun testGeminiKeySpeed() {
        if (_geminiSpeedCheckState.value is GeminiSpeedCheckState.Checking) return
        _geminiSpeedCheckState.value = GeminiSpeedCheckState.Checking
        viewModelScope.launch {
            try {
                val s = _studioSettings.value
                val res = aiRepository.verifyApiKeySpeed(
                    extraGeminiKeys = s.extraGeminiKeys,
                    preferredModelId = s.effectiveGeminiModelId()
                )
                refreshKeyStatusSnapshot(s)
                _geminiSpeedCheckState.value = GeminiSpeedCheckState.Verified(
                    modelUsed = res.modelUsed,
                    latencyMs = res.latencyMs,
                    activeKeyCount = res.activeKeyCount,
                    providerBadge = res.providerBadge
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val safeMsg = GeminiConfig.redactSensitive(e.localizedMessage)
                    .ifBlank { "Unable to verify Gemini API key. Check your key and internet." }
                _geminiSpeedCheckState.value = GeminiSpeedCheckState.Failed(safeMsg)
            }
        }
    }

    fun setQuotaSaverMode(enabled: Boolean) {
        viewModelScope.launch {
            studioSettingsStore.setQuotaSaverMode(enabled)
            _toastMessage.value = if (enabled) {
                "Quota Saver ON: packs 6 photos/call sequentially."
            } else {
                "Turbo Mode ON: 3 parallel Vision batches."
            }
        }
    }

    fun loadSampleMcqFormat() {
        _formState.update { it.copy(topicPrompt = OfflineMcqParser.SAMPLE_TEXT) }
        _generationError.value = null
        _toastMessage.value = "Sample Hindi + English format loaded. Tap 'Parse into Quiz Mode'!"
    }

    fun parsePastedMcqsOffline() {
        val rawText = _formState.value.topicPrompt
        val parsed = OfflineMcqParser.parse(
            rawText = rawText,
            fallbackTitle = "Pasted MCQ Quiz"
        ).getOrElse { err ->
            _generationError.value = err.localizedMessage
                ?: "Could not parse questions. Tap 'Load Sample Format' to see supported formats."
            return
        }
        _generationError.value = null
        _lastAiProviderBadge.value = "Offline Zero-API"
        _workflowStage.value = WorkflowStage.TemporaryPreview(
            EphemeralDraft.Quiz(
                draft = parsed.draft,
                publishMode = _formState.value.quizPublishMode
            )
        )
        _toastMessage.value = if (parsed.warningMessages.isNotEmpty()) {
            "Parsed ${parsed.draft.items.size} MCQ(s) in ${parsed.elapsedMs} ms (${parsed.warningMessages.size} length warning(s))."
        } else {
            "Parsed ${parsed.draft.items.size} MCQ(s) offline in ${parsed.elapsedMs} ms!"
        }
    }

    fun addBlankMcqItemInMemory() {
        val stage = _workflowStage.value as? WorkflowStage.TemporaryPreview ?: return
        val currentDraft = stage.draft as? EphemeralDraft.Quiz ?: return
        val nextNum = currentDraft.draft.items.size + 1
        val newItem = McqItem(
            question = "$nextNum. New question",
            options = listOf("Option A", "Option B", "Option C", "Option D"),
            correctOptionIndex = 0,
            explanation = ""
        )
        _workflowStage.value = WorkflowStage.TemporaryPreview(
            currentDraft.copy(
                draft = currentDraft.draft.copy(
                    items = currentDraft.draft.items + newItem
                )
            )
        )
    }

    fun startManualMcqEditor() {
        _generationError.value = null
        val topicHint = _formState.value.topicPrompt.trim().take(60).ifBlank { "Custom MCQ Quiz" }
        val starter = QuizDraft(
            topicTitle = topicHint,
            items = listOf(
                McqItem(
                    question = "1. Write your question here",
                    options = listOf("Option A", "Option B", "Option C", "Option D"),
                    correctOptionIndex = 0,
                    explanation = ""
                )
            )
        )
        _workflowStage.value = WorkflowStage.TemporaryPreview(
            EphemeralDraft.Quiz(
                draft = starter,
                publishMode = _formState.value.quizPublishMode
            )
        )
    }

    fun saveProviderSettings(
        enablePollinationsFallback: Boolean,
        huggingFaceToken: String,
        customTelegramBaseUrl: String,
        schedulerWebhookUrl: String,
        selectedGeminiModel: String = _studioSettings.value.selectedGeminiModel,
        customGeminiModelId: String = _studioSettings.value.customGeminiModelId,
        groqApiKey: String = _studioSettings.value.groqApiKey,
        openRouterApiKey: String = _studioSettings.value.openRouterApiKey,
        quotaSaverMode: Boolean = _studioSettings.value.quotaSaverMode
    ) {
        viewModelScope.launch {
            studioSettingsStore.saveProviderSettings(
                enablePollinationsFallback = enablePollinationsFallback,
                huggingFaceToken = huggingFaceToken,
                customTelegramBaseUrl = customTelegramBaseUrl,
                schedulerWebhookUrl = schedulerWebhookUrl,
                selectedGeminiModel = selectedGeminiModel,
                customGeminiModelId = customGeminiModelId,
                groqApiKey = groqApiKey,
                openRouterApiKey = openRouterApiKey,
                quotaSaverMode = quotaSaverMode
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
                        applied.appliedCount > 0 || applied.retractedCount > 0 -> buildString {
                            append("Synced ${applied.matchedCount} matched vote(s)")
                            if (applied.unmatchedCount > 0) {
                                append(" • ${applied.unmatchedCount} unmatched/legacy")
                            }
                            if (applied.retractedCount > 0) {
                                append(" • ${applied.retractedCount} unvoted/retracted")
                            }
                            append(" (Tracked: ${applied.trackedCount}).")
                        }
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

    fun regradeSavedPollResponses() {
        if (_pollResultsState.value.isRegrading) return
        viewModelScope.launch {
            _pollResultsState.update {
                it.copy(isRegrading = true, syncError = null, syncStatusMessage = null)
            }
            val res = pollResultsStore.regradeSavedResponses()
            val msg = buildString {
                append("Re-graded! Tracked: ${res.trackedCount} | Matched: ${res.matchedCount} | Unmatched: ${res.unmatchedCount}")
                if (res.retractedRemovedCount > 0) {
                    append(" (removed ${res.retractedRemovedCount} empty vote(s))")
                }
            }
            _pollResultsState.update {
                it.copy(
                    isRegrading = false,
                    syncStatusMessage = msg,
                    syncError = null
                )
            }
        }
    }

    fun deleteResultsData(selectedTopicOnly: Boolean) {
        viewModelScope.launch {
            val target = if (selectedTopicOnly) _pollResultsState.value.selectedTopic else TOPIC_ALL_QUIZZES
            pollResultsStore.deleteTopicData(target)
            val msg = if (target == TOPIC_ALL_QUIZZES) {
                "Cleared saved student responses. Persistent Answer Keys remain safely stored."
            } else {
                "Cleared saved responses for \"$target\". Answer Keys remain safely stored."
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

    fun resetTrackedAnswerKeys() {
        viewModelScope.launch {
            pollResultsStore.resetAnswerKeys()
            _pollResultsState.update {
                it.copy(
                    selectedTopic = TOPIC_ALL_QUIZZES,
                    syncStatusMessage = "Reset persistent Answer Keys registry. Remaining responses moved to Unmatched / Legacy.",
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

    fun selectQuizPublishMode(mode: QuizPublishMode) {
        _formState.update { it.copy(quizPublishMode = mode) }
        val stage = _workflowStage.value
        val quiz = when (stage) {
            is WorkflowStage.TemporaryPreview -> stage.draft as? EphemeralDraft.Quiz
            is WorkflowStage.AdminApproval -> stage.draft as? EphemeralDraft.Quiz
            is WorkflowStage.PublishFailed -> stage.draft as? EphemeralDraft.Quiz
            else -> null
        } ?: return
        val updated = quiz.copy(publishMode = mode)
        _workflowStage.value = when (stage) {
            is WorkflowStage.TemporaryPreview -> WorkflowStage.TemporaryPreview(updated)
            is WorkflowStage.AdminApproval -> stage.copy(draft = updated)
            is WorkflowStage.PublishFailed -> stage.copy(draft = updated)
            else -> stage
        }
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
                    categoryHint = existingNotice?.category ?: _formState.value.noticeCategory.label,
                    extraGeminiKeys = _studioSettings.value.extraGeminiKeys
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

    /**
     * Appends unlimited notes photos across multiple picks (gallery or files/folder)
     * with ultra-fast parallel client-side compression to max 1100px JPEG (q72).
     */
    fun attachQuizSourceImages(uris: List<Uri>) {
        if (uris.isEmpty() || _isLoadingSourceImage.value) return
        _isLoadingSourceImage.value = true
        _sourceImageError.value = null
        _generationError.value = null
        _sourceImageLoadProgress.value = "Fast-compressing ${uris.size} photo(s) in parallel…"

        viewModelScope.launch {
            val batch = ImageCompressionHelper.loadQuizSourceImagesParallel(
                context = getApplication(),
                uris = uris
            )
            if (batch.images.isNotEmpty()) {
                _quizSourceImages.update { existing -> existing + batch.images }
                _sourceImageCompressionBadge.value = batch.summaryBadge
            }
            _sourceImageError.value = when {
                batch.failedCount > 0 && batch.images.isNotEmpty() ->
                    "Added ${batch.images.size} photo(s). Skipped ${batch.failedCount} unreadable file(s)."
                batch.failedCount > 0 ->
                    "Could not load selected image(s). Choose valid JPEG, PNG, or WebP photos."
                else -> null
            }
            _sourceImageLoadProgress.value = null
            _isLoadingSourceImage.value = false
        }
    }

    fun attachQuizSourceImage(uri: Uri) = attachQuizSourceImages(listOf(uri))

    fun removeQuizSourceImageById(imageId: String) {
        _quizSourceImages.update { list -> list.filterNot { it.id == imageId } }
        if (_quizSourceImages.value.isEmpty()) {
            _sourceImageError.value = null
            _sourceImageCompressionBadge.value = null
        }
    }

    fun clearAllQuizSourceImages() {
        _quizSourceImages.value = emptyList()
        _sourceImageError.value = null
        _sourceImageCompressionBadge.value = null
    }

    fun removeQuizSourceImage() = clearAllQuizSourceImages()

    fun cancelActiveGeneration() {
        val job = activeGenerationJob
        activeGenerationJob = null
        job?.cancel()
        val stage = _workflowStage.value
        if (stage is WorkflowStage.TemporaryPreview && stage.draft is EphemeralDraft.Quiz && stage.draft.liveBatchProgress != null) {
            val keptCount = stage.draft.draft.items.size
            _workflowStage.value = stage.copy(
                draft = stage.draft.copy(liveBatchProgress = null)
            )
            _toastMessage.value = "Stopped remaining batches. Kept $keptCount ready question(s)."
        } else if (stage is WorkflowStage.Generating) {
            _workflowStage.value = WorkflowStage.Compose
            _generationError.value = "Generation cancelled. Tap Generate Draft to try again."
        }
    }

    fun retryActiveGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        generateDraft()
    }

    fun generateDraft() {
        val currentForm = _formState.value
        if (currentForm.contentType == ContentType.GALLERY_MEDIA) {
            proceedGalleryToPreview()
            return
        }
        val activeSourceImages = if (currentForm.contentType == ContentType.MCQ_QUIZ) {
            _quizSourceImages.value
        } else {
            emptyList()
        }

        if (currentForm.topicPrompt.isBlank() && activeSourceImages.isEmpty()) {
            _generationError.value = if (currentForm.contentType == ContentType.MCQ_QUIZ) {
                "Enter a quiz topic or upload one or more notes photos (JPEG/PNG/WebP) for AI Vision extraction."
            } else {
                "Please enter a topic or instructions for AI generation."
            }
            return
        }

        activeGenerationJob?.cancel()
        _generationError.value = null
        _posterError.value = null
        _sourceImageError.value = null
        _workflowStage.value = WorkflowStage.Generating(currentForm.contentType)

        activeGenerationJob = viewModelScope.launch {
            try {
                val s = _studioSettings.value
                val draft: EphemeralDraft = when (currentForm.contentType) {
                    ContentType.NOTICE -> {
                        val notice = aiRepository.generateNotice(
                            topic = currentForm.topicPrompt,
                            category = currentForm.noticeCategory,
                            audience = currentForm.audience,
                            extraGeminiKeys = s.extraGeminiKeys,
                            preferredModelId = s.effectiveGeminiModelId(),
                            groqApiKey = s.groqApiKey,
                            openRouterApiKey = s.openRouterApiKey
                        )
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
                        if (activeSourceImages.isNotEmpty()) {
                            val batched = aiRepository.generateQuizFromImagesBatched(
                                allImages = activeSourceImages,
                                optionalFocusPrompt = currentForm.topicPrompt,
                                difficulty = currentForm.quizDifficulty,
                                totalQuestionCount = currentForm.quizQuestionCount,
                                extraGeminiKeys = s.extraGeminiKeys,
                                preferredModelId = s.effectiveGeminiModelId(),
                                quotaSaverMode = s.quotaSaverMode,
                                onProgress = { progress ->
                                    val cur = _workflowStage.value
                                    if (cur is WorkflowStage.Generating) {
                                        _workflowStage.value = WorkflowStage.Generating(
                                            contentType = ContentType.MCQ_QUIZ,
                                            batchProgress = progress
                                        )
                                    } else if (cur is WorkflowStage.TemporaryPreview && cur.draft is EphemeralDraft.Quiz && progress.isStreaming) {
                                        _workflowStage.value = cur.copy(
                                            draft = cur.draft.copy(liveBatchProgress = progress)
                                        )
                                    }
                                },
                                onPartialResult = { partialDraft, progress ->
                                    val cur = _workflowStage.value
                                    val mode = (cur as? WorkflowStage.TemporaryPreview)
                                        ?.let { (it.draft as? EphemeralDraft.Quiz)?.publishMode }
                                        ?: currentForm.quizPublishMode
                                    _workflowStage.value = WorkflowStage.TemporaryPreview(
                                        EphemeralDraft.Quiz(
                                            draft = partialDraft,
                                            publishMode = mode,
                                            liveBatchProgress = if (progress.isStreaming) progress else null
                                        )
                                    )
                                }
                            )
                            if (batched.failedBatches.isNotEmpty()) {
                                _toastMessage.value = "Generated ${batched.draft.items.size} MCQs (${batched.failedBatches.size} batch(es) need retry)."
                            }
                            val finalMode = (_workflowStage.value as? WorkflowStage.TemporaryPreview)
                                ?.let { (it.draft as? EphemeralDraft.Quiz)?.publishMode }
                                ?: currentForm.quizPublishMode
                            EphemeralDraft.Quiz(
                                draft = batched.draft,
                                publishMode = finalMode,
                                failedBatches = batched.failedBatches,
                                liveBatchProgress = null
                            )
                        } else {
                            val quiz = aiRepository.generateQuiz(
                                topic = currentForm.topicPrompt,
                                difficulty = currentForm.quizDifficulty,
                                questionCount = currentForm.quizQuestionCount,
                                extraGeminiKeys = s.extraGeminiKeys,
                                preferredModelId = s.effectiveGeminiModelId(),
                                groqApiKey = s.groqApiKey,
                                openRouterApiKey = s.openRouterApiKey
                            )
                            val numbered = quiz.copy(items = McqJsonParser.renumberQuestions(quiz.items))
                            EphemeralDraft.Quiz(
                                draft = numbered,
                                publishMode = currentForm.quizPublishMode
                            )
                        }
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
                _generationError.value = "AI generation timed out (15s). Tap Generate Draft to retry."
                _workflowStage.value = WorkflowStage.Compose
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed: ${e.javaClass.simpleName}")
                _generationError.value = GeminiConfig.redactSensitive(e.localizedMessage)
                    .ifBlank { "Failed to generate content. Check GEMINI_API_KEY and internet connection." }
                _workflowStage.value = WorkflowStage.Compose
            } finally {
                activeGenerationJob = null
            }
        }
    }

    /**
     * Retries only a failed OCR batch and cleanly merges/deduplicates its new questions
     * into the existing Temporary Preview quiz without losing any prior edits.
     */
    fun retryFailedNotesBatch(batchIndex: Int) {
        val stage = _workflowStage.value
        val quizState = when (stage) {
            is WorkflowStage.TemporaryPreview -> stage.draft as? EphemeralDraft.Quiz
            else -> null
        } ?: return
        val targetBatch = quizState.failedBatches.firstOrNull { it.batchIndex == batchIndex } ?: return
        if (quizState.isRetryingBatch) return

        _workflowStage.value = WorkflowStage.TemporaryPreview(quizState.copy(isRetryingBatch = true))

        viewModelScope.launch {
            val form = _formState.value
            val s = _studioSettings.value
            try {
                val recovered = aiRepository.generateQuizFromImageBatch(
                    batchImages = targetBatch.images,
                    optionalFocusPrompt = form.topicPrompt,
                    difficulty = form.quizDifficulty,
                    questionCount = 3.coerceAtMost(AiContentRepository.MAX_QUIZ_QUESTIONS),
                    extraGeminiKeys = s.extraGeminiKeys,
                    preferredModelId = s.effectiveGeminiModelId()
                )
                val currentStage = _workflowStage.value as? WorkflowStage.TemporaryPreview
                val currentQuiz = currentStage?.draft as? EphemeralDraft.Quiz ?: return@launch
                val merged = McqJsonParser.mergeAndDeduplicate(
                    drafts = listOf(currentQuiz.draft, recovered),
                    fallbackTitle = currentQuiz.draft.topicTitle,
                    numberWise = true,
                    maxTotal = null
                )
                val remainingFailed = currentQuiz.failedBatches.filterNot { it.batchIndex == batchIndex }
                _workflowStage.value = WorkflowStage.TemporaryPreview(
                    currentQuiz.copy(
                        draft = merged,
                        failedBatches = remainingFailed,
                        isRetryingBatch = false
                    )
                )
                _toastMessage.value = "Batch ${batchIndex + 1} recovered! Quiz now has ${merged.items.size} question(s)."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val currentStage = _workflowStage.value as? WorkflowStage.TemporaryPreview
                val currentQuiz = currentStage?.draft as? EphemeralDraft.Quiz ?: return@launch
                val updatedError = GeminiConfig.redactSensitive(e.localizedMessage)
                    .ifBlank { "Retry failed. Check Gemini key or wait briefly." }
                val updatedFailed = currentQuiz.failedBatches.map {
                    if (it.batchIndex == batchIndex) it.copy(errorMessage = updatedError) else it
                }
                _workflowStage.value = WorkflowStage.TemporaryPreview(
                    currentQuiz.copy(failedBatches = updatedFailed, isRetryingBatch = false)
                )
                _toastMessage.value = "Batch ${batchIndex + 1} retry failed."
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

    fun retrySingleMcqItem(index: Int) {
        val stage = _workflowStage.value
        val quizState = when (stage) {
            is WorkflowStage.TemporaryPreview -> stage.draft as? EphemeralDraft.Quiz
            is WorkflowStage.PublishFailed -> stage.draft as? EphemeralDraft.Quiz
            else -> null
        } ?: return
        if (index !in quizState.draft.items.indices || index in quizState.publishedItemIndices) return
        val chatId = resolveNormalizedChatIdOrToast() ?: return

        viewModelScope.launch {
            val sendingStatuses = quizState.itemStatuses.toMutableMap().apply {
                put(index, QuizItemSendStatus.SENDING)
            }
            val sendingDraft = quizState.copy(itemStatuses = sendingStatuses)
            _workflowStage.value = if (stage is WorkflowStage.PublishFailed) {
                stage.copy(draft = sendingDraft)
            } else {
                WorkflowStage.TemporaryPreview(sendingDraft)
            }

            val item = quizState.draft.items[index]
            val result = if (quizState.publishMode == QuizPublishMode.FORMATTED_MESSAGES) {
                val chunk = TelegramMessageFormatter.formatQuizAsMessageChunks(
                    topicTitle = quizState.draft.topicTitle,
                    items = listOf(item)
                ).first()
                telegramRepository.publishFormattedMessageChunk(chatId, chunk).map { msgId ->
                    com.example.data.PublishedPollResult(msgId, "msg_$msgId")
                }
            } else {
                telegramRepository.publishMcqPoll(chatId, item)
            }

            val latestStage = _workflowStage.value
            val latestQuiz = when (latestStage) {
                is WorkflowStage.TemporaryPreview -> latestStage.draft as? EphemeralDraft.Quiz
                is WorkflowStage.PublishFailed -> latestStage.draft as? EphemeralDraft.Quiz
                else -> null
            } ?: return@launch

            val nextPublished = latestQuiz.publishedItemIndices.toMutableSet()
            val nextStatuses = latestQuiz.itemStatuses.toMutableMap()
            val nextErrors = latestQuiz.itemErrors.toMutableMap()

            result.onSuccess { published ->
                if (latestQuiz.publishMode != QuizPublishMode.FORMATTED_MESSAGES) {
                    pollResultsStore.savePublishedPoll(
                        PublishedPollRecord(
                            pollId = published.pollId,
                            messageId = published.messageId,
                            topicName = latestQuiz.draft.topicTitle.trim().ifBlank { "General Quiz" },
                            questionText = item.question.trim(),
                            options = item.options.map { it.trim() },
                            correctOptionId = item.correctOptionIndex,
                            targetChatId = chatId,
                            publishedAtEpochMs = System.currentTimeMillis(),
                            quizBatchId = "single_${System.currentTimeMillis()}",
                            isAnonymous = false
                        )
                    )
                }
                nextPublished.add(index)
                nextStatuses[index] = QuizItemSendStatus.SENT
                nextErrors.remove(index)
                _toastMessage.value = "Question ${index + 1} sent to Telegram!"
                val updated = latestQuiz.copy(
                    publishedItemIndices = nextPublished,
                    itemStatuses = nextStatuses,
                    itemErrors = nextErrors
                )
                if (nextPublished.size >= latestQuiz.draft.items.size) {
                    clearAfterSuccessfulPublish(
                        PublishReceipt(
                            contentType = ContentType.MCQ_QUIZ,
                            postedCount = latestQuiz.draft.items.size,
                            firstMessageId = published.messageId
                        )
                    )
                } else {
                    _workflowStage.value = if (latestStage is WorkflowStage.PublishFailed) {
                        latestStage.copy(draft = updated)
                    } else {
                        WorkflowStage.TemporaryPreview(updated)
                    }
                }
            }.onFailure { err ->
                val safeMsg = err.localizedMessage ?: "Retry failed."
                nextStatuses[index] = QuizItemSendStatus.FAILED
                nextErrors[index] = safeMsg
                val updated = latestQuiz.copy(
                    itemStatuses = nextStatuses,
                    itemErrors = nextErrors
                )
                _workflowStage.value = if (latestStage is WorkflowStage.PublishFailed) {
                    latestStage.copy(draft = updated, errorMessage = safeMsg)
                } else {
                    WorkflowStage.TemporaryPreview(updated)
                }
                _toastMessage.value = "Question ${index + 1} retry failed."
            }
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
        val remappedPublished = currentDraft.publishedItemIndices
            .filter { it != index }
            .map { if (it > index) it - 1 else it }
            .toSet()
        val remappedStatuses = currentDraft.itemStatuses
            .filterKeys { it != index }
            .mapKeys { (k, _) -> if (k > index) k - 1 else k }
        val remappedErrors = currentDraft.itemErrors
            .filterKeys { it != index }
            .mapKeys { (k, _) -> if (k > index) k - 1 else k }
        _workflowStage.value = WorkflowStage.TemporaryPreview(
            currentDraft.copy(
                draft = currentDraft.draft.copy(items = updatedItems),
                publishedItemIndices = remappedPublished,
                itemStatuses = remappedStatuses,
                itemErrors = remappedErrors
            )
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
        _sourceImageLoadProgress.value = null
        _sourceImageCompressionBadge.value = null
        _galleryMediaError.value = null
        _composerPoster.value = null
        _quizSourceImages.value = emptyList()
        _selectedGalleryMedia.value = null
        _formState.update { it.copy(topicPrompt = "", posterPrompt = "", galleryCaption = "") }
        Log.i(TAG, "Temporary draft rejected and cleared from memory.")
    }

    fun sendDirectNoticeTextToGroup() {
        val rawText = _formState.value.topicPrompt.trim()
        if (rawText.isBlank()) {
            _generationError.value = "Please enter the text message you want to send to the Telegram group."
            return
        }
        val rawChatId = _formState.value.targetChatIdInput
        val chatId = TelegramConfig.normalizeAndValidateChatId(rawChatId).getOrElse { err ->
            _generationError.value = err.localizedMessage ?: "Invalid target Telegram Chat ID."
            return
        }
        if (chatId != rawChatId.trim()) {
            _formState.update { it.copy(targetChatIdInput = chatId) }
        }
        _generationError.value = null

        val directNoticeDraft = EphemeralDraft.Notice(
            NoticeDraft(
                title = rawText.lineSequence().firstOrNull()?.trim()?.take(80).orEmpty().ifBlank { "Notice" },
                category = _formState.value.noticeCategory.label,
                audience = _formState.value.audience.trim(),
                body = rawText,
                actionNote = "",
                poster = null
            )
        )

        activePublishJob?.cancel()
        activePublishJob = viewModelScope.launch {
            var activeChatId = chatId
            val handleChatMigrated: (String) -> Unit = { newChatId ->
                activeChatId = newChatId
                _formState.update { it.copy(targetChatIdInput = newChatId) }
                viewModelScope.launch {
                    connectionStore.saveSelectedGroup(
                        chatId = newChatId,
                        groupName = _formState.value.savedGroupName
                    )
                }
            }

            _workflowStage.value = WorkflowStage.Publishing(
                draft = directNoticeDraft,
                currentStepIndex = 1,
                totalSteps = 1
            )

            telegramRepository.publishRawTextMessage(
                targetChatId = activeChatId,
                rawText = rawText,
                onChatMigrated = handleChatMigrated
            ).onSuccess { (firstMsgId, chunkCount) ->
                clearAfterSuccessfulPublish(
                    PublishReceipt(
                        contentType = ContentType.NOTICE,
                        postedCount = chunkCount,
                        firstMessageId = firstMsgId,
                        sentAsPhoto = false
                    )
                )
                _toastMessage.value = if (chunkCount > 1) {
                    "Message sent directly to group ($chunkCount parts)!"
                } else {
                    "Message sent directly to group!"
                }
            }.onFailure { err ->
                _workflowStage.value = WorkflowStage.PublishFailed(
                    draft = directNoticeDraft,
                    errorMessage = TelegramConfig.redactSensitive(err.localizedMessage)
                        .ifBlank { "Unable to send message to Telegram group." }
                )
            }
        }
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
            var activeChatId = chatId
            val handleChatMigrated: (String) -> Unit = { newChatId ->
                activeChatId = newChatId
                _formState.update { it.copy(targetChatIdInput = newChatId) }
                viewModelScope.launch {
                    connectionStore.saveSelectedGroup(
                        chatId = newChatId,
                        groupName = _formState.value.savedGroupName
                    )
                }
            }
            when (draftToPublish) {
                is EphemeralDraft.Notice -> {
                    _workflowStage.value = WorkflowStage.Publishing(
                        draft = draftToPublish,
                        currentStepIndex = 1,
                        totalSteps = 1
                    )
                    val poster = draftToPublish.draft.poster
                    if (poster != null) {
                        telegramRepository.publishNoticePhoto(activeChatId, draftToPublish.draft, poster)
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
                        telegramRepository.publishNotice(
                            targetChatId = activeChatId,
                            notice = draftToPublish.draft,
                            onChatMigrated = handleChatMigrated
                        )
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
                    val mode = draftToPublish.publishMode
                    val alreadyPublished = draftToPublish.publishedItemIndices.toMutableSet()
                    val statuses = draftToPublish.itemStatuses.toMutableMap()
                    val errors = draftToPublish.itemErrors.toMutableMap()
                    val pendingPollRecords = mutableListOf<PublishedPollRecord>()
                    val topicLabel = draftToPublish.draft.topicTitle.trim().ifBlank { "General Quiz" }
                    val quizBatchId = "batch_${System.currentTimeMillis()}"
                    var firstMessageId: Long? = null
                    var sentInThisAttempt = 0
                    var failureCount = 0
                    var lastErrorMessage = ""
                    var fatalAbortError: String? = null

                    items.indices.forEach { idx ->
                        if (idx in alreadyPublished) {
                            statuses[idx] = QuizItemSendStatus.SENT
                        } else if (statuses[idx] == null) {
                            statuses[idx] = QuizItemSendStatus.PENDING
                        }
                    }

                    if (mode == QuizPublishMode.FORMATTED_MESSAGES) {
                        val remainingItems = items.mapIndexedNotNull { idx, item ->
                            if (idx in alreadyPublished) null else idx to item
                        }
                        val chunks = TelegramMessageFormatter.formatQuizAsMessageChunks(
                            topicTitle = draftToPublish.draft.topicTitle,
                            items = remainingItems.map { it.second }
                        )
                        for ((chunkIdx, chunk) in chunks.withIndex()) {
                            val originalIndices = chunk.itemIndices.mapNotNull { remainingItems.getOrNull(it)?.first }
                            if (fatalAbortError != null) {
                                originalIndices.forEach {
                                    statuses[it] = QuizItemSendStatus.FAILED
                                    errors[it] = fatalAbortError!!
                                }
                                failureCount += originalIndices.size
                                continue
                            }
                            if (chunkIdx > 0) delay(MESSAGE_CHUNK_SPACING_MS)
                            originalIndices.forEach { statuses[it] = QuizItemSendStatus.SENDING }
                            _workflowStage.value = WorkflowStage.Publishing(
                                draft = draftToPublish.copy(
                                    publishedItemIndices = alreadyPublished.toSet(),
                                    itemStatuses = statuses.toMap(),
                                    itemErrors = errors.toMap()
                                ),
                                currentStepIndex = (chunkIdx + 1).coerceAtLeast(1),
                                totalSteps = chunks.size.coerceAtLeast(1)
                            )
                            val res = telegramRepository.publishFormattedMessageChunk(
                                targetChatId = activeChatId,
                                chunk = chunk,
                                onChatMigrated = handleChatMigrated
                            )
                            if (res.isSuccess) {
                                val msgId = res.getOrThrow()
                                if (firstMessageId == null) firstMessageId = msgId
                                originalIndices.forEach {
                                    alreadyPublished.add(it)
                                    statuses[it] = QuizItemSendStatus.SENT
                                    errors.remove(it)
                                }
                                sentInThisAttempt += originalIndices.size
                            } else {
                                val errObj = res.exceptionOrNull()
                                val errMsg = errObj?.localizedMessage
                                    ?: "Failed to send formatted MCQ message chunk ${chunkIdx + 1}."
                                originalIndices.forEach {
                                    statuses[it] = QuizItemSendStatus.FAILED
                                    errors[it] = errMsg
                                }
                                failureCount += originalIndices.size
                                lastErrorMessage = errMsg
                                if ((errObj as? TelegramApiException)?.isFatalChatOrAuthError == true) {
                                    fatalAbortError = errMsg
                                }
                            }
                        }
                    } else {
                        for (index in items.indices) {
                            if (index in alreadyPublished) continue
                            if (fatalAbortError != null) {
                                statuses[index] = QuizItemSendStatus.FAILED
                                errors[index] = fatalAbortError!!
                                failureCount++
                                continue
                            }

                            if (sentInThisAttempt > 0) {
                                delay(POLL_PUBLISH_SPACING_MS)
                            }
                            statuses[index] = QuizItemSendStatus.SENDING
                            _workflowStage.value = WorkflowStage.Publishing(
                                draft = draftToPublish.copy(
                                    publishedItemIndices = alreadyPublished.toSet(),
                                    itemStatuses = statuses.toMap(),
                                    itemErrors = errors.toMap()
                                ),
                                currentStepIndex = index + 1,
                                totalSteps = items.size
                            )

                            val result = telegramRepository.publishMcqPoll(
                                targetChatId = activeChatId,
                                mcq = items[index],
                                onChatMigrated = handleChatMigrated
                            )
                            if (result.isSuccess) {
                                val published = result.getOrThrow()
                                if (firstMessageId == null) {
                                    firstMessageId = published.messageId
                                }
                                pendingPollRecords.add(
                                    PublishedPollRecord(
                                        pollId = published.pollId,
                                        messageId = published.messageId,
                                        topicName = topicLabel,
                                        questionText = items[index].question.trim(),
                                        options = items[index].options.map { it.trim() },
                                        correctOptionId = items[index].correctOptionIndex,
                                        targetChatId = activeChatId,
                                        publishedAtEpochMs = System.currentTimeMillis(),
                                        quizBatchId = quizBatchId,
                                        isAnonymous = false
                                    )
                                )
                                alreadyPublished.add(index)
                                statuses[index] = QuizItemSendStatus.SENT
                                errors.remove(index)
                                sentInThisAttempt++
                            } else {
                                val errObj = result.exceptionOrNull()
                                val errMsg = errObj?.localizedMessage
                                    ?: "Failed while publishing question ${index + 1} of ${items.size}."
                                statuses[index] = QuizItemSendStatus.FAILED
                                errors[index] = errMsg
                                failureCount++
                                lastErrorMessage = errMsg
                                // Fail fast on chat/auth/permission errors instead of stalling on remaining items
                                if ((errObj as? TelegramApiException)?.isFatalChatOrAuthError == true) {
                                    fatalAbortError = errMsg
                                }
                            }
                        }

                        // Persist all published poll records in one atomic DataStore write
                        if (pendingPollRecords.isNotEmpty()) {
                            pollResultsStore.savePublishedPolls(pendingPollRecords)
                        }

                        if (failureCount == 0 && mode == QuizPublishMode.POLLS_AND_KEY) {
                            val keyChunks = TelegramMessageFormatter.formatAnswerKeyChunks(
                                topicTitle = draftToPublish.draft.topicTitle,
                                items = items
                            )
                            for (chunk in keyChunks) {
                                delay(MESSAGE_CHUNK_SPACING_MS)
                                val keyRes = telegramRepository.publishFormattedMessageChunk(
                                    targetChatId = activeChatId,
                                    chunk = chunk,
                                    onChatMigrated = handleChatMigrated
                                )
                                if (keyRes.isFailure) {
                                    Log.w(TAG, "Answer key chunk failed: ${keyRes.exceptionOrNull()?.localizedMessage}")
                                    break
                                }
                            }
                        }
                    }

                    if (failureCount > 0) {
                        _workflowStage.value = WorkflowStage.PublishFailed(
                            draft = draftToPublish.copy(
                                publishedItemIndices = alreadyPublished.toSet(),
                                itemStatuses = statuses.toMap(),
                                itemErrors = errors.toMap()
                            ),
                            errorMessage = "${alreadyPublished.size}/${items.size} sent. $failureCount failed: $lastErrorMessage"
                        )
                        return@launch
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
        val quizState = when (val stage = _workflowStage.value) {
            is WorkflowStage.TemporaryPreview -> stage.draft as? EphemeralDraft.Quiz
            is WorkflowStage.PublishFailed -> stage.draft as? EphemeralDraft.Quiz
            else -> null
        }
        val quizDraft = quizState?.draft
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
        val mode = quizState.publishMode
        val modeSuffix = if (mode == QuizPublishMode.FORMATTED_MESSAGES) "msgs" else "polls"
        enqueueAndNotify(
            ScheduledJobRecord(
                id = UUID.randomUUID().toString(),
                type = ScheduledJobType.MCQ_QUIZ,
                title = "${quizDraft.topicTitle.take(40)} (${payloads.size} $modeSuffix)",
                targetChatId = chatId,
                scheduledAtEpochMs = scheduledAtMs,
                autoSendSkipApproval = autoSendSkipApproval,
                quizTopicTitle = quizDraft.topicTitle.ifBlank { "Scheduled Quiz" },
                quizItems = payloads,
                quizPublishMode = mode.name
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
                        val mode = runCatching {
                            QuizPublishMode.valueOf(job.quizPublishMode)
                        }.getOrDefault(QuizPublishMode.NATIVE_POLLS)
                        val items = job.quizItems.map { payload ->
                            McqItem(
                                question = payload.question,
                                options = payload.options,
                                correctOptionIndex = payload.correctOptionIndex,
                                explanation = payload.explanation
                            )
                        }
                        var jobChatId = job.targetChatId
                        val onJobMigrated: (String) -> Unit = { migrated -> jobChatId = migrated }
                        var firstMsgId = 0L
                        var failure: Throwable? = null
                        val scheduledPollRecords = mutableListOf<PublishedPollRecord>()
                        val topicLabel = job.quizTopicTitle.ifBlank { "Scheduled Quiz" }
                        if (mode == QuizPublishMode.FORMATTED_MESSAGES) {
                            val chunks = TelegramMessageFormatter.formatQuizAsMessageChunks(
                                topicTitle = topicLabel,
                                items = items
                            )
                            chunks.forEachIndexed { idx, chunk ->
                                if (failure != null) return@forEachIndexed
                                if (idx > 0) delay(MESSAGE_CHUNK_SPACING_MS)
                                telegramRepository.publishFormattedMessageChunk(jobChatId, chunk, onJobMigrated)
                                    .onSuccess { msgId -> if (firstMsgId == 0L) firstMsgId = msgId }
                                    .onFailure { err -> failure = err }
                            }
                        } else {
                            items.forEachIndexed { idx, item ->
                                if (failure != null) return@forEachIndexed
                                if (idx > 0) delay(POLL_PUBLISH_SPACING_MS)
                                telegramRepository.publishMcqPoll(jobChatId, item, onJobMigrated)
                                    .onSuccess { published ->
                                        if (firstMsgId == 0L) firstMsgId = published.messageId
                                        scheduledPollRecords.add(
                                            PublishedPollRecord(
                                                pollId = published.pollId,
                                                messageId = published.messageId,
                                                topicName = topicLabel,
                                                questionText = item.question.trim(),
                                                options = item.options.map { it.trim() },
                                                correctOptionId = item.correctOptionIndex,
                                                targetChatId = jobChatId,
                                                publishedAtEpochMs = System.currentTimeMillis(),
                                                quizBatchId = "sched_${job.id}",
                                                isAnonymous = false
                                            )
                                        )
                                    }
                                    .onFailure { err -> failure = err }
                            }
                            if (scheduledPollRecords.isNotEmpty()) {
                                pollResultsStore.savePublishedPolls(scheduledPollRecords)
                            }
                            if (failure == null && mode == QuizPublishMode.POLLS_AND_KEY) {
                                val keyChunks = TelegramMessageFormatter.formatAnswerKeyChunks(
                                    topicTitle = topicLabel,
                                    items = items
                                )
                                keyChunks.forEach { chunk ->
                                    delay(MESSAGE_CHUNK_SPACING_MS)
                                    telegramRepository.publishFormattedMessageChunk(jobChatId, chunk, onJobMigrated)
                                }
                            }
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
        _quizSourceImages.value = emptyList()
        _selectedGalleryMedia.value = null
        _posterError.value = null
        _sourceImageError.value = null
        _sourceImageLoadProgress.value = null
        _sourceImageCompressionBadge.value = null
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
                    hasSelectedGalleryMedia = hasGalleryMedia,
                    extraGeminiKeys = _studioSettings.value.extraGeminiKeys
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
                    audience = _formState.value.audience,
                    extraGeminiKeys = _studioSettings.value.extraGeminiKeys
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
