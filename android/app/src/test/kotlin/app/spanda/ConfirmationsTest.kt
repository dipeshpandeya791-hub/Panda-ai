package app.spanda

import app.spanda.assistant.Confirmations
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmationsTest {
    private val confirmations = Confirmations()

    @Test fun onlyTheShownQuestionCanBeApproved() = runBlocking {
        val answer = async(start = CoroutineStart.UNDISPATCHED) { confirmations.ask("Delete?", "All notes") }
        val shown = confirmations.pending.value!!

        confirmations.respond(shown.id + 1, true)
        assertFalse(answer.isCompleted)
        assertEquals(shown, confirmations.pending.value)

        confirmations.respond(shown.id, true)
        assertTrue(answer.await())
        assertNull(confirmations.pending.value)
    }

    @Test fun cancelAndStopMeanNo() = runBlocking {
        val refused = async(start = CoroutineStart.UNDISPATCHED) { confirmations.ask("Call?", "Alex") }
        confirmations.respond(confirmations.pending.value!!.id, false)
        assertFalse(refused.await())

        val stopped = async(start = CoroutineStart.UNDISPATCHED) { confirmations.ask("Call?", "Alex") }
        confirmations.cancel()
        assertFalse(stopped.await())
        assertNull(confirmations.pending.value)
    }

    @Test fun anOldTapCannotApproveANewQuestion() = runBlocking {
        val first = async(start = CoroutineStart.UNDISPATCHED) { confirmations.ask("Send?", "First") }
        val firstId = confirmations.pending.value!!.id
        val second = async(start = CoroutineStart.UNDISPATCHED) { confirmations.ask("Send?", "Second") }
        assertFalse(first.await())

        confirmations.respond(firstId, true)
        assertFalse(second.isCompleted)
        confirmations.cancel()
        assertFalse(second.await())
    }
}
