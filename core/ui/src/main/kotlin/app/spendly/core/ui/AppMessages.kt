package app.spendly.core.ui

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/** A snackbar message, optionally with one action (e.g. Undo). */
data class UserMessage(
    val text: String,
    val actionLabel: String? = null,
    val onAction: (suspend () -> Unit)? = null,
)

/**
 * App-wide snackbar queue, so a message survives navigation (e.g. "Deleted · Undo" posted by the
 * edit screen and shown on Home after it closes).
 */
@Singleton
class AppMessages @Inject constructor() {
    private val flow = MutableSharedFlow<UserMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<UserMessage> = flow.asSharedFlow()

    fun post(message: UserMessage) {
        flow.tryEmit(message)
    }
}
