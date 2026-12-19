package app.rozbudget.di

import android.content.Context
import app.rozbudget.BuildConfig
import app.rozbudget.R
import app.rozbudget.core.data.diagnostics.LicenceList
import app.rozbudget.core.domain.AppInfo
import app.rozbudget.core.domain.diagnostics.OpenSourceLicences
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    fun appInfo(): AppInfo = AppInfo(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE.toLong(),
        isDebug = BuildConfig.DEBUG,
        applicationId = BuildConfig.APPLICATION_ID,
    )

    /** The list the AboutLibraries plugin generates for this build variant. */
    @Provides
    fun licences(@ApplicationContext context: Context): OpenSourceLicences = object : OpenSourceLicences {
        override suspend fun libraries() = withContext(Dispatchers.IO) {
            LicenceList.parse(context.resources.openRawResource(R.raw.aboutlibraries).bufferedReader().use { it.readText() })
        }
    }
}
