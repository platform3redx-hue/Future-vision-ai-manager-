package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.PollAnswerApplySummary
import com.example.model.PollRegradeSummary
import com.example.model.PollTrackingSnapshot
import com.example.model.PublishedPollRecord
import com.example.model.StudentAnswerRecord
import com.example.model.TOPIC_ALL_QUIZZES
import com.example.model.TOPIC_UNTRACKED_POLL
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pollResultsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fv_poll_results_store"
)

/**
 * On-device local store for:
 * 1) Persistent Poll Answer Key Registry (`tracked_polls_registry_json`) — survives normal
 *    "Clear Data" / "Delete Topic" so answer keys are never accidentally lost; only cleared
 *    via explicit [resetAnswerKeys].
 * 2) Synced student `poll_answer` records (`student_answers_json`).
 * 3) Telegram `getUpdates` offset (`last_poll_answer_offset`), advanced atomically only after
 *    parsing and saving responses.
 *
 * Works completely without Firebase. Never stores bot tokens, API keys, or unpublished RAM drafts.
 */
class PollResultsStore(private val context: Context) {

    private object Keys {
        // Dedicated persistent answer-key registry (not cleared by normal "Clear Data")
        val TRACKED_POLLS_REGISTRY_JSON = stringPreferencesKey("tracked_polls_registry_json")
        // Legacy key read only as migration fallback if registry key is empty
        val LEGACY_PUBLISHED_POLLS_JSON = stringPreferencesKey("published_polls_json")
        val STUDENT_ANSWERS_JSON = stringPreferencesKey("student_answers_json")
        val LAST_POLL_ANSWER_OFFSET = longPreferencesKey("last_poll_answer_offset")
    }

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val pollsAdapter = moshi.adapter<List<PublishedPollRecord>>(
        Types.newParameterizedType(List::class.java, PublishedPollRecord::class.java)
    )

    private val answersAdapter = moshi.adapter<List<StudentAnswerRecord>>(
        Types.newParameterizedType(List::class.java, StudentAnswerRecord::class.java)
    )

    val snapshot: Flow<PollTrackingSnapshot> = context.pollResultsDataStore.data.map { prefs ->
        val registryPolls = readTrackedPolls(prefs)
        PollTrackingSnapshot(
            publishedPolls = registryPolls,
            studentAnswers = decodeAnswers(prefs[Keys.STUDENT_ANSWERS_JSON]),
            lastPollAnswerOffset = prefs[Keys.LAST_POLL_ANSWER_OFFSET]
        )
    }

    suspend fun savePublishedPoll(record: PublishedPollRecord) {
        savePublishedPolls(listOf(record))
    }

    suspend fun savePublishedPolls(records: List<PublishedPollRecord>) {
        if (records.isEmpty()) return
        context.pollResultsDataStore.edit { prefs ->
            val currentPolls = readTrackedPolls(prefs).toMutableList()
            val recordsByPollId = linkedMapOf<String, PublishedPollRecord>()
            for (raw in records) {
                // Enforce non-anonymous tracking flag on every registered poll answer key
                val record = raw.copy(isAnonymous = false)
                recordsByPollId[record.pollId] = record
                val existingIdx = currentPolls.indexOfFirst { it.pollId == record.pollId }
                if (existingIdx >= 0) {
                    currentPolls[existingIdx] = record
                } else {
                    currentPolls.add(record)
                }
            }
            prefs[Keys.TRACKED_POLLS_REGISTRY_JSON] = pollsAdapter.toJson(currentPolls)
            // Keep legacy key cleaned up once migrated into dedicated registry
            prefs.remove(Keys.LEGACY_PUBLISHED_POLLS_JSON)

            // Re-grade any previously saved answers matching the newly registered answer keys
            val currentAnswers = decodeAnswers(prefs[Keys.STUDENT_ANSWERS_JSON])
            var updated = false
            val reconciled = currentAnswers.map { ans ->
                val matched = recordsByPollId[ans.pollId]
                if (matched != null && ans.optionIds.isNotEmpty()) {
                    updated = true
                    ans.copy(
                        topicName = matched.topicName,
                        isCorrect = matched.correctOptionId == ans.optionIds[0],
                        isMatched = true
                    )
                } else {
                    ans
                }
            }
            if (updated) {
                prefs[Keys.STUDENT_ANSWERS_JSON] = answersAdapter.toJson(reconciled)
            }
        }
    }

    /**
     * Parses, grades strictly against `trackedPolls`, persists student answers, and ONLY THEN
     * advances `LAST_POLL_ANSWER_OFFSET` inside the same atomic DataStore transaction.
     */
    suspend fun applyPollAnswerBatch(
        answers: List<TelegramPollAnswer>,
        nextOffset: Long?
    ): PollAnswerApplySummary {
        var appliedCount = 0
        var matchedCount = 0
        var unmatchedCount = 0
        var retractedCount = 0
        var trackedCount = 0

        context.pollResultsDataStore.edit { prefs ->
            val trackedPolls = readTrackedPolls(prefs)
            trackedCount = trackedPolls.size
            val pollsById = trackedPolls.associateBy { it.pollId }

            val currentMap = linkedMapOf<String, StudentAnswerRecord>()
            decodeAnswers(prefs[Keys.STUDENT_ANSWERS_JSON]).forEach { rec ->
                currentMap[rec.compositeKey] = rec
            }

            val now = System.currentTimeMillis()
            for (answer in answers) {
                val user = answer.user ?: continue
                val key = "${answer.pollId}_${user.id}"
                if (answer.optionIds.isEmpty()) {
                    // Safely treat empty option_ids as unvoted / retracted vote
                    currentMap.remove(key)
                    retractedCount++
                    continue
                }

                val linkedPoll = pollsById[answer.pollId]
                val fullName = listOfNotNull(
                    user.firstName?.trim()?.takeIf { it.isNotEmpty() },
                    user.lastName?.trim()?.takeIf { it.isNotEmpty() }
                ).joinToString(" ").ifBlank { "Student ${user.id}" }

                val isMatched = linkedPoll != null
                val isCorrect = if (linkedPoll != null) {
                    linkedPoll.correctOptionId == answer.optionIds[0]
                } else {
                    false
                }

                val record = StudentAnswerRecord(
                    pollId = answer.pollId,
                    topicName = linkedPoll?.topicName ?: TOPIC_UNTRACKED_POLL,
                    userId = user.id,
                    name = fullName,
                    username = user.username?.trim().orEmpty(),
                    optionIds = answer.optionIds,
                    isCorrect = isCorrect,
                    answeredAtEpochMs = now,
                    isMatched = isMatched
                )
                currentMap[key] = record
                appliedCount++
                if (isMatched) matchedCount++ else unmatchedCount++
            }

            // Write parsed responses first, then advance offset in the same atomic commit
            prefs[Keys.STUDENT_ANSWERS_JSON] = answersAdapter.toJson(currentMap.values.toList())
            if (nextOffset != null) {
                prefs[Keys.LAST_POLL_ANSWER_OFFSET] = nextOffset
            }
        }

        return PollAnswerApplySummary(
            appliedCount = appliedCount,
            matchedCount = matchedCount,
            unmatchedCount = unmatchedCount,
            retractedCount = retractedCount,
            trackedCount = trackedCount
        )
    }

    /**
     * Re-grades all already-saved student responses against the persistent `trackedPolls`
     * answer key registry, dropping empty/retracted entries and cleanly separating unmatched polls.
     */
    suspend fun regradeSavedResponses(): PollRegradeSummary {
        var trackedCount = 0
        var matchedCount = 0
        var unmatchedCount = 0
        var retractedRemovedCount = 0

        context.pollResultsDataStore.edit { prefs ->
            val trackedPolls = readTrackedPolls(prefs)
            trackedCount = trackedPolls.size
            val pollsById = trackedPolls.associateBy { it.pollId }

            val currentAnswers = decodeAnswers(prefs[Keys.STUDENT_ANSWERS_JSON])
            val regraded = mutableListOf<StudentAnswerRecord>()
            for (ans in currentAnswers) {
                if (ans.optionIds.isEmpty()) {
                    retractedRemovedCount++
                    continue
                }
                val matchedPoll = pollsById[ans.pollId]
                if (matchedPoll != null) {
                    matchedCount++
                    regraded.add(
                        ans.copy(
                            topicName = matchedPoll.topicName,
                            isCorrect = matchedPoll.correctOptionId == ans.optionIds[0],
                            isMatched = true
                        )
                    )
                } else {
                    unmatchedCount++
                    regraded.add(
                        ans.copy(
                            topicName = TOPIC_UNTRACKED_POLL,
                            isCorrect = false,
                            isMatched = false
                        )
                    )
                }
            }
            prefs[Keys.STUDENT_ANSWERS_JSON] = answersAdapter.toJson(regraded)
        }

        return PollRegradeSummary(
            trackedCount = trackedCount,
            matchedCount = matchedCount,
            unmatchedCount = unmatchedCount,
            retractedRemovedCount = retractedRemovedCount
        )
    }

    /**
     * Clears saved student responses for a topic or all topics.
     * Deliberately PRESERVES the persistent `trackedPolls` answer key registry so keys
     * survive normal "Clear Data" actions. Use [resetAnswerKeys] to explicitly clear answer keys.
     */
    suspend fun deleteTopicData(topicName: String) {
        val clearAll = topicName.isBlank() || topicName == TOPIC_ALL_QUIZZES
        context.pollResultsDataStore.edit { prefs ->
            if (clearAll) {
                prefs.remove(Keys.STUDENT_ANSWERS_JSON)
            } else {
                val trackedPollsById = readTrackedPolls(prefs).associateBy { it.pollId }
                val remainingAnswers = decodeAnswers(prefs[Keys.STUDENT_ANSWERS_JSON])
                    .filterNot { ans ->
                        val effectiveTopic = trackedPollsById[ans.pollId]?.topicName ?: ans.topicName
                        effectiveTopic.equals(topicName, ignoreCase = true)
                    }
                prefs[Keys.STUDENT_ANSWERS_JSON] = answersAdapter.toJson(remainingAnswers)
            }
        }
    }

    /**
     * Explicit destructive action: clears the persistent `trackedPolls` answer key registry.
     * Marks any remaining saved student answers as unmatched so they are never misgraded as Wrong.
     */
    suspend fun resetAnswerKeys() {
        context.pollResultsDataStore.edit { prefs ->
            prefs.remove(Keys.TRACKED_POLLS_REGISTRY_JSON)
            prefs.remove(Keys.LEGACY_PUBLISHED_POLLS_JSON)
            val answers = decodeAnswers(prefs[Keys.STUDENT_ANSWERS_JSON])
            if (answers.isNotEmpty()) {
                val unmatched = answers.map {
                    it.copy(
                        topicName = TOPIC_UNTRACKED_POLL,
                        isCorrect = false,
                        isMatched = false
                    )
                }
                prefs[Keys.STUDENT_ANSWERS_JSON] = answersAdapter.toJson(unmatched)
            }
        }
    }

    private fun readTrackedPolls(prefs: Preferences): List<PublishedPollRecord> {
        val registryJson = prefs[Keys.TRACKED_POLLS_REGISTRY_JSON]
        if (!registryJson.isNullOrBlank()) {
            return decodePolls(registryJson)
        }
        // Seamless one-time fallback read from legacy key
        val legacyJson = prefs[Keys.LEGACY_PUBLISHED_POLLS_JSON]
        return decodePolls(legacyJson)
    }

    private fun decodePolls(json: String?): List<PublishedPollRecord> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            pollsAdapter.fromJson(json).orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun decodeAnswers(json: String?): List<StudentAnswerRecord> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            answersAdapter.fromJson(json).orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
