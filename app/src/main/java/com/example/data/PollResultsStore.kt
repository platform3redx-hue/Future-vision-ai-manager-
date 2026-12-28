package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
 * On-device local store for published Telegram Quiz Poll metadata, synced student poll_answer
 * records, and the Telegram getUpdates offset.
 *
 * Works completely without Firebase. Never stores bot tokens, API keys, or unpublished RAM drafts.
 */
class PollResultsStore(private val context: Context) {

    private object Keys {
        val PUBLISHED_POLLS_JSON = stringPreferencesKey("published_polls_json")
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
        PollTrackingSnapshot(
            publishedPolls = decodePolls(prefs[Keys.PUBLISHED_POLLS_JSON]),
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
            val currentPolls = decodePolls(prefs[Keys.PUBLISHED_POLLS_JSON]).toMutableList()
            val recordsByPollId = linkedMapOf<String, PublishedPollRecord>()
            for (record in records) {
                recordsByPollId[record.pollId] = record
                val existingIdx = currentPolls.indexOfFirst { it.pollId == record.pollId }
                if (existingIdx >= 0) {
                    currentPolls[existingIdx] = record
                } else {
                    currentPolls.add(record)
                }
            }
            prefs[Keys.PUBLISHED_POLLS_JSON] = pollsAdapter.toJson(currentPolls)

            // Reconcile any previously synced answers for all newly saved poll IDs in one pass
            val currentAnswers = decodeAnswers(prefs[Keys.STUDENT_ANSWERS_JSON])
            var updated = false
            val reconciled = currentAnswers.map { ans ->
                val matched = recordsByPollId[ans.pollId]
                if (matched != null) {
                    updated = true
                    ans.copy(
                        topicName = matched.topicName,
                        isCorrect = ans.optionIds.firstOrNull() == matched.correctOptionId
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

    suspend fun applyPollAnswerBatch(
        answers: List<TelegramPollAnswer>,
        nextOffset: Long?
    ): Int {
        var appliedCount = 0
        context.pollResultsDataStore.edit { prefs ->
            val pollsById = decodePolls(prefs[Keys.PUBLISHED_POLLS_JSON]).associateBy { it.pollId }
            val currentMap = linkedMapOf<String, StudentAnswerRecord>()
            decodeAnswers(prefs[Keys.STUDENT_ANSWERS_JSON]).forEach { rec ->
                currentMap[rec.compositeKey] = rec
            }

            val now = System.currentTimeMillis()
            for (answer in answers) {
                val user = answer.user ?: continue
                val key = "${answer.pollId}_${user.id}"
                if (answer.optionIds.isEmpty()) {
                    if (currentMap.remove(key) != null) {
                        appliedCount++
                    }
                    continue
                }
                val linkedPoll = pollsById[answer.pollId]
                val fullName = listOfNotNull(
                    user.firstName?.trim()?.takeIf { it.isNotEmpty() },
                    user.lastName?.trim()?.takeIf { it.isNotEmpty() }
                ).joinToString(" ").ifBlank { "Student ${user.id}" }

                val record = StudentAnswerRecord(
                    pollId = answer.pollId,
                    topicName = linkedPoll?.topicName ?: TOPIC_UNTRACKED_POLL,
                    userId = user.id,
                    name = fullName,
                    username = user.username?.trim().orEmpty(),
                    optionIds = answer.optionIds,
                    isCorrect = linkedPoll != null && answer.optionIds.firstOrNull() == linkedPoll.correctOptionId,
                    answeredAtEpochMs = now
                )
                currentMap[key] = record
                appliedCount++
            }

            prefs[Keys.STUDENT_ANSWERS_JSON] = answersAdapter.toJson(currentMap.values.toList())
            if (nextOffset != null) {
                prefs[Keys.LAST_POLL_ANSWER_OFFSET] = nextOffset
            }
        }
        return appliedCount
    }

    suspend fun deleteTopicData(topicName: String) {
        val clearAll = topicName.isBlank() || topicName == TOPIC_ALL_QUIZZES
        context.pollResultsDataStore.edit { prefs ->
            if (clearAll) {
                prefs.remove(Keys.PUBLISHED_POLLS_JSON)
                prefs.remove(Keys.STUDENT_ANSWERS_JSON)
                // Keep LAST_POLL_ANSWER_OFFSET so cleared old updates aren't re-imported unexpectedly
            } else {
                val remainingPolls = decodePolls(prefs[Keys.PUBLISHED_POLLS_JSON])
                    .filterNot { it.topicName.equals(topicName, ignoreCase = true) }
                val remainingPollIds = remainingPolls.map { it.pollId }.toSet()
                val remainingAnswers = decodeAnswers(prefs[Keys.STUDENT_ANSWERS_JSON])
                    .filterNot { ans ->
                        ans.topicName.equals(topicName, ignoreCase = true) &&
                            ans.pollId !in remainingPollIds
                    }
                prefs[Keys.PUBLISHED_POLLS_JSON] = pollsAdapter.toJson(remainingPolls)
                prefs[Keys.STUDENT_ANSWERS_JSON] = answersAdapter.toJson(remainingAnswers)
            }
        }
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
