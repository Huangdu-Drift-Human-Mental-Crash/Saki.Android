package org.hdhmc.saki.playback

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.hdhmc.saki.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryQueuePageTest {
    private val item = Song(
        id = "a", parentId = null, title = "A", album = null, albumId = null,
        artist = null, artistId = null, coverArtId = null, durationSeconds = null, track = null,
        discNumber = null, year = null, genre = null, bitRate = null, sampleRate = null,
        suffix = null, contentType = null, sizeBytes = null, path = null, created = null,
    )

    @Test
    fun partialCacheOnFailureIsNotEndOfLibrary() = runTest {
        val partial = listOf(item)
        val unavailable = loadLibraryQueuePage(2, false, { partial }, { throw IOException() }, {})
        assertEquals(partial, unavailable.songs)
        assertFalse(unavailable.endReached)
        val offline = loadLibraryQueuePage(2, true, { partial }, { throw AssertionError("offline fetch") }, {})
        assertEquals(unavailable, offline)
        val recovered = loadLibraryQueuePage(2, false, { partial }, { partial }, { throw IOException() })
        assertEquals(partial, recovered.songs)
        assertTrue(recovered.endReached)
    }

    @Test
    fun fullCacheSkipsNetworkAndPersistence() = runTest {
        val cached = listOf(item, item.copy(id = "b"))
        val page = loadLibraryQueuePage(2, false, { cached }, { throw AssertionError("fetch") }, {
            throw AssertionError("save")
        })
        assertEquals(LibraryQueuePage(cached), page)
    }

    @Test
    fun onlySuccessfulEmptyPagePersistsAnEnd() = runTest {
        val writes = mutableListOf<List<Song>>()
        loadLibraryQueuePage(2, false, { emptyList() }, { throw IOException() }, { writes += it })
        loadLibraryQueuePage(2, false, { emptyList() }, { emptyList() }, { writes += it })
        assertEquals(listOf(emptyList<Song>()), writes)
    }

    @Test
    fun lateManualPageCannotOverwriteReplacement() = runTest {
        val entered = CompletableDeferred<Unit>()
        val response = CompletableDeferred<List<Song>>()
        var window = 1
        val writes = mutableListOf<List<Song>>()
        val manual = async {
            loadLibraryQueuePage(2, false, { emptyList() }, {
                entered.complete(Unit)
                response.await()
            }, { writes += it }, isCurrent = { window == 1 })
        }
        entered.await()
        window = 2
        val newer = listOf(item.copy(id = "replacement"))
        loadLibraryQueuePage(2, false, { emptyList() }, { newer }, { writes += it })
        response.complete(listOf(item))
        assertEquals(LibraryQueuePage(emptyList()), manual.await())
        assertEquals(listOf(newer), writes)
    }

    @Test
    fun changedOrderReanchorsOrKeepsAnUnmatchedSeedConcrete() {
        val seed = listOf(item, item.copy(id = "b"), item.copy(id = "c"))
        val refreshed = listOf(item.copy(id = "x")) + seed + item.copy(id = "d")
        val moved = LibraryQueuePage(refreshed).reconcileWindow(100, 102, seed, 100)
        assertEquals(3, moved.selectedIndex)
        assertEquals(105, moved.libraryStart!! + moved.songs.size)
        assertEquals(listOf("c", "d"), moved.songs.drop(moved.selectedIndex).map { it.id })
        assertTrue(moved.hasMoreAfter)
        val short = LibraryQueuePage(refreshed, endReached = true).reconcileWindow(100, 102, seed, 100)
        assertEquals(moved.copy(hasMoreAfter = false), short)
        for (ended in listOf(true, false)) {
            val missing = LibraryQueuePage(refreshed.take(2), ended).reconcileWindow(100, 102, seed, 100)
            assertNull(missing.libraryStart)
            assertEquals(seed, missing.songs)
            assertEquals(2, missing.selectedIndex)
            assertFalse(missing.hasMoreAfter)
        }
    }

    @Test
    fun emptyFailureAndConfirmedEndAreDistinct() = runTest {
        val failed = loadLibraryQueuePage(2, false, { emptyList() }, { throw IOException() }, {})
        assertFalse(failed.endReached)
        val end = loadLibraryQueuePage(2, false, { throw IOException() }, { emptyList() }, {})
        assertTrue(end.endReached)
    }

    @Test(expected = CancellationException::class)
    fun cancellationIsNotAnEmptyPage() = runTest {
        loadLibraryQueuePage(2, false, { listOf(item) }, { throw CancellationException() }, {})
        Unit
    }
}
