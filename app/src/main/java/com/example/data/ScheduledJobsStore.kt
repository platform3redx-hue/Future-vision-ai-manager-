package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ScheduledJobRecord
import com.example.model.ScheduledJobStatus
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.scheduledJobsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "fv_scheduled_jobs"
)

/**
 * Local persistent queue (DataStore + Moshi) backing the per-section Scheduled Auto-Upload engine.
 * Immediate unpublished drafts are NEVER placed here.
 */
class ScheduledJobsStore(private val context: Context) {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val listType = Types.newParameterizedType(List::class.java, ScheduledJobRecord::class.java)
    private val adapter = moshi.adapter<List<ScheduledJobRecord>>(listType)

    private object Keys {
        val JOBS_JSON = stringPreferencesKey("scheduled_jobs_json")
    }

    val jobs: Flow<List<ScheduledJobRecord>> = context.scheduledJobsDataStore.data.map { prefs ->
        decodeJobs(prefs[Keys.JOBS_JSON].orEmpty())
            .sortedWith(compareBy<ScheduledJobRecord> { it.status != ScheduledJobStatus.SCHEDULED && it.status != ScheduledJobStatus.SENDING }.thenBy { it.scheduledAtEpochMs })
    }

    suspend fun enqueueJob(job: ScheduledJobRecord) {
        context.scheduledJobsDataStore.edit { prefs ->
            val current = decodeJobs(prefs[Keys.JOBS_JSON].orEmpty()).toMutableList()
            current.add(0, job)
            prefs[Keys.JOBS_JSON] = adapter.toJson(current)
        }
    }

    suspend fun updateJob(jobId: String, transform: (ScheduledJobRecord) -> ScheduledJobRecord) {
        context.scheduledJobsDataStore.edit { prefs ->
            val updated = decodeJobs(prefs[Keys.JOBS_JSON].orEmpty()).map { job ->
                if (job.id == jobId) transform(job) else job
            }
            prefs[Keys.JOBS_JSON] = adapter.toJson(updated)
        }
    }

    suspend fun deleteJob(jobId: String) {
        context.scheduledJobsDataStore.edit { prefs ->
            val remaining = decodeJobs(prefs[Keys.JOBS_JSON].orEmpty()).filterNot { it.id == jobId }
            prefs[Keys.JOBS_JSON] = adapter.toJson(remaining)
        }
    }

    suspend fun clearFinished() {
        context.scheduledJobsDataStore.edit { prefs ->
            val active = decodeJobs(prefs[Keys.JOBS_JSON].orEmpty()).filter {
                it.status == ScheduledJobStatus.SCHEDULED ||
                    it.status == ScheduledJobStatus.SENDING ||
                    it.status == ScheduledJobStatus.FAILED
            }
            prefs[Keys.JOBS_JSON] = adapter.toJson(active)
        }
    }

    private fun decodeJobs(raw: String): List<ScheduledJobRecord> {
        if (raw.isBlank()) return emptyList()
        return try {
            adapter.fromJson(raw).orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
