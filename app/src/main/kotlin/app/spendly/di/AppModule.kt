package app.spendly.di

import app.spendly.BuildConfig
import app.spendly.core.domain.AppInfo
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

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
}
