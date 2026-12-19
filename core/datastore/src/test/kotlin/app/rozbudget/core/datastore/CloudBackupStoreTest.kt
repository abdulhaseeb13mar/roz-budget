package app.rozbudget.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import app.rozbudget.core.domain.backup.cloud.BackupFrequency
import app.rozbudget.core.domain.backup.cloud.BackupRun
import app.rozbudget.core.domain.backup.cloud.CloudBackupState
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant

class CloudBackupStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun TestScope.prefs() = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { tmp.root.resolve("c.preferences_pb") })

    @Test fun startsDisconnectedTwiceADay() = runTest {
        val s = PreferencesCloudBackupStore(prefs()).state.first()
        assertThat(s).isEqualTo(CloudBackupState())
        assertThat(s.connected).isFalse()
        assertThat(s.frequency).isEqualTo(BackupFrequency.TWICE_A_DAY)
    }

    @Test fun everyFieldSurvivesARestart() = runTest {
        val prefs = prefs()
        val at = Instant.parse("2026-12-18T04:00:00Z")
        val full = CloudBackupState(
            connected = true,
            frequency = BackupFrequency.WEEKLY,
            lastSuccessAt = at,
            lastUploadedSha = "abc",
            failingSince = at.plusSeconds(60),
            needsConsent = true,
            history = listOf(BackupRun(at, BackupRun.Result.FAILED, message = "No connection"), BackupRun(at, BackupRun.Result.UPLOADED, 1234)),
        )
        PreferencesCloudBackupStore(prefs).update { full }

        assertThat(PreferencesCloudBackupStore(prefs).state.first()).isEqualTo(full)
    }

    @Test fun historyIsCapped() = runTest {
        val store = PreferencesCloudBackupStore(prefs())
        val run = BackupRun(Instant.EPOCH, BackupRun.Result.UNCHANGED)
        store.update { it.copy(history = List(CloudBackupState.HISTORY + 5) { run }) }
        assertThat(store.state.first().history).hasSize(CloudBackupState.HISTORY)
    }

    @Test fun damagedOrNewerValuesFallBackSafely() = runTest {
        val prefs = prefs()
        prefs.edit { it[PreferencesCloudBackupStore.KEY] = "{not json" }
        assertThat(PreferencesCloudBackupStore(prefs).state.first()).isEqualTo(CloudBackupState())

        // A later version's frequency or run result this version doesn't know.
        prefs.edit {
            it[PreferencesCloudBackupStore.KEY] =
                """{"connected":true,"frequency":"HOURLY","history":[{"at":1,"result":"PAUSED"},{"at":2,"result":"UPLOADED"}],"extra":1}"""
        }
        val s = PreferencesCloudBackupStore(prefs).state.first()
        assertThat(s.connected).isTrue()
        assertThat(s.frequency).isEqualTo(BackupFrequency.DEFAULT)
        assertThat(s.history.map { it.result }).containsExactly(BackupRun.Result.UPLOADED)
    }
}
