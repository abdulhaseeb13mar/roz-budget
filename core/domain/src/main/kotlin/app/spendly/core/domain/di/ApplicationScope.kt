package app.spendly.core.domain.di

import javax.inject.Qualifier

/**
 * Application-lifetime CoroutineScope for work that must outlive a screen, such as a save that
 * was started just before the screen closed.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
