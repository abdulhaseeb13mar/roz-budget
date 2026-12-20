package app.rozbudget.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import app.rozbudget.core.domain.backup.cloud.CloudBackupStore
import app.rozbudget.core.domain.explore.SavedViewRepository
import app.rozbudget.core.domain.money.HomeRegion
import app.rozbudget.core.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataStoreModule {
    @Binds abstract fun settingsRepository(impl: PreferencesSettingsRepository): SettingsRepository

    @Binds abstract fun savedViewRepository(impl: PreferencesSavedViewRepository): SavedViewRepository

    @Binds abstract fun cloudBackupStore(impl: PreferencesCloudBackupStore): CloudBackupStore

    @Binds abstract fun homeRegion(impl: AndroidHomeRegion): HomeRegion

    companion object {
        const val SETTINGS_FILE = "settings"

        @Provides @Singleton
        fun preferences(@ApplicationContext context: Context): DataStore<Preferences> = PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
            produceFile = { context.preferencesDataStoreFile(SETTINGS_FILE) },
        )
    }
}
