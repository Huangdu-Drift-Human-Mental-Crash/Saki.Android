package org.hdhmc.saki.playback

import com.squareup.moshi.Moshi
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.hdhmc.saki.data.repository.FileLocalPlayQueueRepository
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshot
import org.hdhmc.saki.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class PlayQueueSaverTest {
    @get:Rule val folder = TemporaryFolder()
    private val song = Song(
        id = "song", title = "Track", parentId = null, album = null, albumId = null, artist = null,
        artistId = null, coverArtId = null, durationSeconds = 180, track = 1, discNumber = 1,
        year = null, genre = null, bitRate = null, sampleRate = null, suffix = "mp3",
        contentType = "audio/mpeg", sizeBytes = null, path = null, created = null,
    )

    private fun snapshot(position: Long) = LocalPlayQueueSnapshot(1L, listOf(song), "song", position, 100L)

    @Test
    fun `shutdown waits for durable local writes independently of remote and service cancellation`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        fun openQueue() = FileLocalPlayQueueRepository(folder.root, Moshi.Builder().build(), dispatcher)
        val queue = openQueue()
        val disk = CompletableDeferred<Unit>()
        val network = CompletableDeferred<Unit>()
        val writes = mutableListOf<Long>()
        val remote = mutableListOf<Long>()
        val saver = PlayQueueSaver(this, { value ->
            disk.await()
            queue.save(value)
            writes += value.positionMs
        }, { value -> remote += value.positionMs; network.await() })
        val pause = checkNotNull(saver.save(snapshot(12), immediate = true))
        runCurrent()
        val removed = checkNotNull(saver.save(snapshot(34), immediate = true))
        val service = launch { removed.await() }
        runCurrent()
        assertFalse(pause.isCompleted)
        assertFalse(service.isCompleted)
        service.cancel()
        val destroy = checkNotNull(saver.save(snapshot(56), immediate = true))
        disk.complete(Unit)
        runCurrent()
        assertTrue(pause.await() && removed.await() && destroy.await())
        assertEquals(listOf(12L, 34L, 56L), writes)
        assertEquals(listOf(56L), remote)
        assertEquals(snapshot(56), openQueue().get(1L))
        assertFalse(network.isCompleted)
        network.complete(Unit)
    }

    @Test
    fun `discard drains an in flight write and skips queued writes before clearing the file`() = runTest {
        val queue = FileLocalPlayQueueRepository(folder.root, Moshi.Builder().build(), StandardTestDispatcher(testScheduler))
        val disk = CompletableDeferred<Unit>()
        val saver = PlayQueueSaver(this, { disk.await(); queue.save(it) }, { throw AssertionError("removed server") })
        val first = checkNotNull(saver.save(snapshot(12), immediate = true))
        runCurrent()
        val last = checkNotNull(saver.save(snapshot(34), immediate = true))
        val removal = launch {
            saver.discard(1L)
            queue.clear(1L)
        }
        runCurrent()
        assertFalse(removal.isCompleted)
        disk.complete(Unit)
        advanceUntilIdle()
        assertTrue(first.await())
        assertFalse(last.await())
        assertTrue(removal.isCompleted)
        assertNull(queue.get(1L))
    }

    @Test
    fun `immediate save returns before IO and persists the final position before remote sync`() = runTest {
        val writes = mutableListOf<String>()
        val release = CompletableDeferred<Unit>()
        val saver = PlayQueueSaver(
            scope = this,
            saveLocal = { release.await(); writes += "local:${it.positionMs}" },
            saveRemote = { writes += "remote:${it.positionMs}" },
        )
        saver.save(snapshot(10), immediate = false)
        advanceTimeBy(300)
        saver.save(snapshot(20), immediate = true)
        runCurrent()
        assertTrue(writes.isEmpty())
        release.complete(Unit)
        runCurrent()
        assertEquals(listOf("local:20", "remote:20"), writes)
        advanceUntilIdle()
        assertEquals(2, writes.size)
    }

    @Test
    fun `debounce coalesces changes and deletion cancels pending and future saves for that server only`() = runTest {
        val writes = mutableListOf<Long>()
        val saver = PlayQueueSaver(this, { writes += it.positionMs }, {})
        saver.save(snapshot(10), immediate = false)
        saver.save(snapshot(20), immediate = false)
        advanceTimeBy(499)
        assertTrue(writes.isEmpty())
        advanceUntilIdle()
        saver.save(snapshot(30), immediate = false)
        saver.save(snapshot(40).copy(serverId = 2), immediate = false)
        saver.discard(1L)
        saver.save(snapshot(50), immediate = true)
        advanceUntilIdle()
        assertEquals(listOf(20L, 40L), writes)
    }

    @Test
    fun `a later debounced event cannot cancel a shutdown flush before it runs`() = runTest {
        val writes = mutableListOf<Long>()
        val saver = PlayQueueSaver(this, { writes += it.positionMs }, {})
        saver.save(snapshot(25), immediate = true)
        saver.save(snapshot(26), immediate = false)
        runCurrent()
        assertEquals(listOf(25L), writes)
        advanceUntilIdle()
        assertEquals(listOf(25L, 26L), writes)
    }

    @Test
    fun `a disk error does not prevent saving to the server`() = runTest {
        val remote = mutableListOf<Long>()
        val saver = PlayQueueSaver(this, { throw IOException() }, { remote += it.positionMs })
        val saved = checkNotNull(saver.save(snapshot(12), immediate = true))
        runCurrent()
        assertFalse(saved.await())
        assertEquals(listOf(12L), remote)
    }
}
