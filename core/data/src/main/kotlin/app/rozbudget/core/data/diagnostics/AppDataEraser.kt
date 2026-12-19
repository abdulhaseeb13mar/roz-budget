package app.rozbudget.core.data.diagnostics

import android.app.ActivityManager
import android.content.Context
import app.rozbudget.core.domain.backup.cloud.CloudBackups
import app.rozbudget.core.domain.diagnostics.DataEraser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * "Delete all data": stops Drive backups, then has Android clear the app's storage, exactly like
 * Settings › Apps › Roz Budget › Clear storage: database, settings, files, caches and scheduled work.
 * Android then ends the app; it opens next time as a new install.
 */
class AppDataEraser @Inject constructor(@param:ApplicationContext private val context: Context, private val cloud: CloudBackups) : DataEraser {
    override suspend fun eraseEverything() {
        withTimeoutOrNull(DISCONNECT_TIMEOUT_MS) { runCatching { cloud.disconnect() } }
        withContext(Dispatchers.Main) {
            context.getSystemService(ActivityManager::class.java).clearApplicationUserData()
        }
    }

    private companion object {
        const val DISCONNECT_TIMEOUT_MS = 5_000L
    }
}
