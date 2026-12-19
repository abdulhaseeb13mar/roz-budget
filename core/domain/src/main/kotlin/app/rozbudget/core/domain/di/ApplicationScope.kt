package app.rozbudget.core.domain.di

import javax.inject.Qualifier

/**
 * Application-lifetime CoroutineScope for work that must outlive a screen, such as a save that
 * was started just before the screen closed.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/**
 * Dispatcher for CPU work off the main thread (screen state building). Production: Default;
 * tests pass their test dispatcher so nothing outlives the test.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ComputeDispatcher
