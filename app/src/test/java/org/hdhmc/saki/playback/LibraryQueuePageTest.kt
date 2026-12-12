package org.hdhmc.saki.playback

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.hdhmc.saki.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val offline = loadLibraryQueuePage(2, true, { partial }, { error("offline") }, {})
        assertEquals(unavailable, offline)
        val recovered = loadLibraryQueuePage(2, false, { partial }, { partial }, { throw IOException() })
        assertEquals(partial, recovered.songs)
        assertTrue(recovered.endReached)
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
