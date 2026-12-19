package app.rozbudget.feature.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.rozbudget.core.designsystem.theme.RozBudgetTheme
import app.rozbudget.core.domain.backup.cloud.BackupFrequency
import app.rozbudget.core.domain.backup.cloud.BackupRun
import app.rozbudget.core.domain.backup.cloud.CloudBackupFile
import app.rozbudget.core.domain.backup.cloud.CloudBackupState
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class BackupScreenshotTest {
    private val zone = ZoneId.of("Asia/Karachi")
    private val now = LocalDateTime.of(2026, 12, 18, 21, 0).atZone(zone).toInstant()

    private fun state(s: CloudBackupState) = BackupViewModel.describe(s, now, zone)

    private val connected = CloudBackupState(
        connected = true,
        frequency = BackupFrequency.TWICE_A_DAY,
        lastSuccessAt = now - Duration.ofHours(2),
        history = listOf(
            BackupRun(now - Duration.ofHours(2), BackupRun.Result.UPLOADED, 48_200),
            BackupRun(now - Duration.ofHours(14), BackupRun.Result.UNCHANGED),
            BackupRun(now - Duration.ofHours(26), BackupRun.Result.UPLOADED, 47_900),
            BackupRun(now - Duration.ofHours(27), BackupRun.Result.FAILED, message = "No connection to Google Drive"),
        ),
    )

    private fun shot(name: String, dark: Boolean, ui: BackupUiState, restore: RestoreList? = null) = captureRoboImage("src/test/screenshots/$name.png") {
        RozBudgetTheme(darkTheme = dark) { BackupScreen(ui, BackupActions(), restore = restore) }
    }

    @Test fun connected() {
        val ui = state(connected).copy(safetyCopy = "Kept today, 8:55 pm · 1,206 records")
        shot("backup_connected_light", dark = false, ui)
        shot("backup_connected_dark", dark = true, ui)
    }

    @Test fun off() = shot("backup_off_light", dark = false, state(CloudBackupState()))

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
    fun largeFont() = shot("backup_font200_light", dark = false, state(connected))

    @Test fun failing() = shot(
        "backup_failing_dark",
        dark = true,
        state(
            connected.copy(
                lastSuccessAt = now - Duration.ofHours(30),
                failingSince = now - Duration.ofHours(27),
                history = listOf(
                    BackupRun(now - Duration.ofHours(3), BackupRun.Result.FAILED, message = "No connection to Google Drive"),
                    BackupRun(now - Duration.ofHours(15), BackupRun.Result.FAILED, message = "No connection to Google Drive"),
                    BackupRun(now - Duration.ofHours(27), BackupRun.Result.FAILED, message = "Google Drive is busy; trying again later"),
                    BackupRun(now - Duration.ofHours(30), BackupRun.Result.UPLOADED, 47_900),
                ),
            ),
        ),
    )

    @Test fun restoreList() {
        val files = listOf(
            CloudBackupFile("a", "rozbudget-backup-a.rozbudget", now - Duration.ofHours(2), 48_200, 1_206),
            CloudBackupFile("b", "rozbudget-backup-b.rozbudget", now - Duration.ofDays(1), 47_900, 1_203),
            CloudBackupFile("c", "rozbudget-backup-c.rozbudget", now - Duration.ofDays(40), 41_300, 1_011),
        )
        val rows = persistentListOf(*files.map { BackupViewModel.fileRow(it, now, zone) }.toTypedArray())
        shot("backup_restore_list_light", dark = false, state(connected), RestoreList.Loaded(rows))
    }
}

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class DeleteDataScreenshotTest {
    private fun shot(name: String, dark: Boolean, state: DeleteDataUiState) = captureRoboImage("src/test/screenshots/$name.png") {
        RozBudgetTheme(darkTheme = dark) { DeleteDataScreen(state, onBack = {}, onBackUpToDrive = {}, onSaveFile = {}, onDelete = {}) }
    }

    @Test fun beforeABackup() = shot("delete_data_light", dark = false, DeleteDataUiState(driveConnected = true))

    @Test fun afterABackup() = shot("delete_data_ready_dark", dark = true, DeleteDataUiState(driveConnected = true, backedUp = "Backed up to Google Drive"))

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi", fontScale = 2.0f)
    fun largeFont() = shot("delete_data_font200_light", dark = false, DeleteDataUiState(driveConnected = true))
}
