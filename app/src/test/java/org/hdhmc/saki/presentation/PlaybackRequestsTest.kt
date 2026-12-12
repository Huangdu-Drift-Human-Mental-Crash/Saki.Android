package org.hdhmc.saki.presentation

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackRequestsTest {
    @Test
    fun userSelectionSupersedesSlowRestoreAndEarlierSelection() = runTest {
        val requests = PlaybackRequests(this)
        val gate = CompletableDeferred<Unit>()
        val played = mutableListOf<String>()
        requests.restore { gate.await(); played += "restore" }
        yield()
        requests.start { gate.await(); played += "slow" }
        yield()
        requests.start { played += "latest" }
        requests.restore { played += "late restore" }
        gate.complete(Unit)
        yield()
        assertEquals(listOf("latest"), played)
    }

    @Test
    fun changingServerCancelsPendingPlaybackAndAllowsNewRestore() = runTest {
        val requests = PlaybackRequests(this)
        val gate = CompletableDeferred<Unit>()
        val played = mutableListOf<String>()
        requests.start { gate.await(); played += "old" }
        yield()
        requests.cancel()
        requests.restore { played += "new" }
        gate.complete(Unit)
        yield()
        assertEquals(listOf("new"), played)
    }
}
