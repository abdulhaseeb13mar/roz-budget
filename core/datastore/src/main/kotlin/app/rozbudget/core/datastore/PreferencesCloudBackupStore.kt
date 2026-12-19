package app.rozbudget.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.rozbudget.core.domain.backup.cloud.BackupFrequency
import app.rozbudget.core.domain.backup.cloud.BackupRun
import app.rozbudget.core.domain.backup.cloud.CloudBackupState
import app.rozbudget.core.domain.backup.cloud.CloudBackupStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Drive backup status as one JSON value in the settings DataStore. Device-only: it isn't in
 * backups or Android's backup (a new phone connects Drive afresh).
 */
@Singleton
class PreferencesCloudBackupStore @Inject constructor(private val store: DataStore<Preferences>) : CloudBackupStore {

    override val state: Flow<CloudBackupState> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { decode(it[KEY]) }
        .distinctUntilChanged()

    override suspend fun update(transform: (CloudBackupState) -> CloudBackupState) {
        store.edit { prefs -> prefs[KEY] = encode(transform(decode(prefs[KEY]))) }
    }

    internal companion object {
        val KEY = stringPreferencesKey("cloud_backup")
        private val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

        fun encode(s: CloudBackupState): String = json.encodeToString(Dto.serializer(), s.toDto())

        fun decode(raw: String?): CloudBackupState =
            raw?.let { runCatching { json.decodeFromString(Dto.serializer(), it).toModel() }.getOrNull() } ?: CloudBackupState()
    }

    @Serializable
    internal data class Dto(
        val connected: Boolean = false,
        val frequency: String? = null,
        val lastSuccessAt: Long? = null,
        val lastUploadedSha: String? = null,
        val failingSince: Long? = null,
        val needsConsent: Boolean = false,
        val history: List<RunDto> = emptyList(),
    )

    @Serializable
    internal data class RunDto(val at: Long, val result: String, val size: Long? = null, val message: String? = null)
}

private fun CloudBackupState.toDto() = PreferencesCloudBackupStore.Dto(
    connected = connected,
    frequency = frequency.name,
    lastSuccessAt = lastSuccessAt?.toEpochMilli(),
    lastUploadedSha = lastUploadedSha,
    failingSince = failingSince?.toEpochMilli(),
    needsConsent = needsConsent,
    history = history.take(CloudBackupState.HISTORY).map { PreferencesCloudBackupStore.RunDto(it.at.toEpochMilli(), it.result.name, it.sizeBytes, it.message) },
)

private fun PreferencesCloudBackupStore.Dto.toModel() = CloudBackupState(
    connected = connected,
    frequency = BackupFrequency.entries.firstOrNull { it.name == frequency } ?: BackupFrequency.DEFAULT,
    lastSuccessAt = lastSuccessAt?.let(Instant::ofEpochMilli),
    lastUploadedSha = lastUploadedSha,
    failingSince = failingSince?.let(Instant::ofEpochMilli),
    needsConsent = needsConsent,
    history = history.mapNotNull { r ->
        val result = BackupRun.Result.entries.firstOrNull { it.name == r.result } ?: return@mapNotNull null
        BackupRun(Instant.ofEpochMilli(r.at), result, r.size, r.message)
    },
)
