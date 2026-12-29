package org.hdhmc.saki.presentation

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.hdhmc.saki.domain.repository.QueueRemoval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QueueUndoSnackbarTest {
    @Test
    fun onlySuccessfulRemovalsSupersedeAndOnlyTheLatestActionCanRunOnce() = runTest {
        val restored = mutableListOf<String>()
        val snackbar = QueueUndoSnackbar(this) { removal -> launch { removal.undo() } }
        snackbar.offer(null)
        assertNull(snackbar.pending.value)
        snackbar.offer(QueueRemoval { restored.add("first") })
        val previous = requireNotNull(snackbar.pending.value)
        snackbar.shown(previous, 100L)
        val info = async(start = CoroutineStart.UNDISPATCHED) { snackbar.awaitIdle() }
        snackbar.offer(null)
        assertSame(previous, snackbar.pending.value)
        snackbar.offer(QueueRemoval { restored.add("second") })
        val latest = requireNotNull(snackbar.pending.value)
        snackbar.shown(latest, 1_000L)
        snackbar.finish(previous, perform = true)
        advanceTimeBy(200L)
        assertFalse(info.isCompleted)
        assertSame(latest, snackbar.pending.value)
        snackbar.finish(latest, perform = true)
        snackbar.finish(latest, perform = true)
        runCurrent()
        assertTrue(info.isCompleted)
        assertEquals(listOf("second"), restored)
        assertNull(snackbar.pending.value)
    }

    @Test
    fun recreatedHostResumesTheRemainingWindowWithoutRenewingIt() = runTest {
        val snackbar = QueueUndoSnackbar(this) { error("Expired action was invoked") }
        snackbar.offer(QueueRemoval { true })
        val oldHost = launch {
            snackbar.pending.collectLatest { action -> action?.let { snackbar.shown(it, 1_000L) } }
        }
        advanceTimeBy(700L)
        oldHost.cancelAndJoin()
        val action = requireNotNull(snackbar.pending.first())
        snackbar.shown(action, 1_000L)
        advanceTimeBy(299L)
        assertSame(action, snackbar.pending.value)
        advanceTimeBy(1L)
        runCurrent()
        assertNull(snackbar.pending.value)
        snackbar.finish(action, perform = true)
    }
}
