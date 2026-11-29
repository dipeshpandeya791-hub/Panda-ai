package app.spanda.assistant

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull

data class ConfirmRequest(val id: Long, val title: String, val detail: String)

/** Holds the one question waiting for a tap. No answer within a minute means "no". */
@Singleton
class Confirmations @Inject constructor() {
    private val state = MutableStateFlow<ConfirmRequest?>(null)
    val pending: StateFlow<ConfirmRequest?> = state.asStateFlow()

    private var answer: CompletableDeferred<Boolean>? = null
    private var nextId = 0L

    suspend fun ask(title: String, detail: String): Boolean {
        cancel()
        val deferred = CompletableDeferred<Boolean>()
        val request = ConfirmRequest(++nextId, title, detail)
        answer = deferred
        state.value = request
        return try {
            withTimeoutOrNull(TIMEOUT_MS) { deferred.await() } ?: false
        } finally {
            if (state.value?.id == request.id) state.value = null
        }
    }

    /** Ignores answers for a question that is no longer showing. */
    fun respond(id: Long, approved: Boolean) {
        if (state.value?.id != id) return
        state.value = null
        answer?.complete(approved)
    }

    fun cancel() {
        state.value = null
        answer?.complete(false)
        answer = null
    }

    companion object {
        const val TIMEOUT_MS = 60_000L
    }
}
