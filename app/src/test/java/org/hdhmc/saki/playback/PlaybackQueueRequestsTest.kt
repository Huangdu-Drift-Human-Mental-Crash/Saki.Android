package org.hdhmc.saki.playback

import androidx.media3.common.Player
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshot
import org.hdhmc.saki.presentation.PlaybackRequests
import org.hdhmc.saki.presentation.restorePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackQueueRequestsTest {
    private fun request(id: String, index: Int) = PlaybackRequest(
        serverId = 1, songId = id, title = id, album = null, albumId = null, artist = null,
        artistId = null, artists = emptyList(), durationMs = null, track = null, discNumber = null,
        mimeType = null, coverArtId = null, coverArtPath = null, artworkUri = null, localPath = null,
        qualityLabel = "original", streamCacheKey = id, isCached = false, maxBitRate = null, format = null,
        suffix = null, bitRate = null, sourceBitRate = null, sampleRate = null,
        queueSource = PLAYBACK_QUEUE_SOURCE_LIBRARY_SONGS, libraryIndex = index,
    )

    @Test
    fun editedWindowAndLegacySnapshotRestoreCurrentSongNotOldPosition() {
        val library = listOf("A", "B", "C", "D", "E").mapIndexed { index, id -> request(id, index + 10) }
        val current = library[3]
        val source = requireNotNull(library.librarySnapshotSource(current))
        val edited = library - library[1]
        assertNull(edited.librarySnapshotSource(current))
        val saved = LocalPlayQueueSnapshot(1L, edited.map { it.toSong() }, "D", 12_345L, 1L, source)
        val plan = saved.restorePlan()
        assertNull(plan.librarySource)
        assertEquals(2, plan.startIndex)
        assertEquals("D", plan.songs[plan.startIndex].id)
        assertEquals(12_345L, plan.positionMs)
        assertEquals(plan, saved.copy(source = null).restorePlan())
        assertEquals(source, saved.copy(songs = library.map { it.toSong() }).restorePlan().librarySource)
        assertEquals(0L, saved.copy(currentSongId = "missing").restorePlan().positionMs)
    }

    @Test
    fun artworkResolvedDuringLookupPreservesNextButNotDifferentSourcesOrOccurrences() = runTest {
        val original = request("song", 42)
        val lookup = CompletableDeferred<Unit>()
        var next = original
        val seek = async(start = CoroutineStart.UNDISPATCHED) {
            val captured = next
            lookup.await()
            captured.samePlaybackTarget(next)
        }
        next = original.copy(artworkUri = "https://example.invalid/art", title = "updated")
        lookup.complete(Unit)
        assertTrue(seek.await())
        assertFalse(original.samePlaybackTarget(next.copy(serverId = 2)))
        assertFalse(original.samePlaybackTarget(next.copy(libraryIndex = 43)))
        assertFalse(original.samePlaybackTarget(next.copy(format = "mp3")))
        assertFalse(original.samePlaybackTarget(next.copy(songId = "other")))
    }

    @Test
    fun managerRejectsSlowStartFromAnotherOwnerButKeepsPlayingWhilePreparing() = runTest {
        val manager = PlaybackQueueRequests()
        val active = manager.begin()
        assertTrue(manager.commit(active))
        val response = CompletableDeferred<Unit>()
        val commits = mutableListOf<String>()
        PlaybackRequests(this).restore {
            val request = manager.begin()
            response.await()
            if (manager.commit(request)) commits += "restore"
        }
        yield()
        assertEquals(active, manager.queueId)
        PlaybackRequests(this).start {
            if (manager.commit(manager.begin())) commits += "selection"
        }
        yield()
        response.complete(Unit)
        yield()
        assertEquals(listOf("selection"), commits)
    }

    @Test
    fun deletingPlayingServerInvalidatesOldEditsButLeavesPendingReplacement() = runTest {
        val requests = PlaybackQueueRequests()
        val playing = requests.begin()
        assertTrue(requests.commit(playing))
        val replacement = requests.begin()
        val ready = CompletableDeferred<Unit>()
        val pending = async(start = CoroutineStart.UNDISPATCHED) {
            ready.await()
            requests.commit(replacement)
        }
        requests.invalidateCurrentQueue()
        assertFalse(requests.awaitExpansion(playing) { null })
        ready.complete(Unit)
        assertTrue(pending.await())
        assertEquals(replacement, requests.queueId)
    }

    @Test
    fun editsFollowReselectionButNotReplacement() = runTest {
        val requests = PlaybackQueueRequests()
        val queue = requests.begin()
        requests.commit(queue)
        val gate = CompletableDeferred<Unit>()
        var load = launch { gate.await() }
        val edits = List(2) { async(start = CoroutineStart.UNDISPATCHED) { requests.awaitExpansion(queue) { load } } }
        load.cancel()
        load = launch { gate.await() }
        yield()
        assertTrue(edits.none { it.isCompleted })
        gate.complete(Unit)
        assertTrue(edits.all { it.await() })
        val replacedGate = CompletableDeferred<Unit>()
        load = launch { replacedGate.await() }
        val waiting = async(start = CoroutineStart.UNDISPATCHED) { requests.awaitExpansion(queue) { load } }
        requests.commit(requests.begin())
        load.cancel()
        assertFalse(waiting.await())
        assertFalse(requests.awaitExpansion(queue) { null })
    }

    @Test
    fun pauseIsVisibleWhileBufferingOrWaitingButNotAtAnOrdinaryEnd() {
        assertTrue(LibraryContinuation.NONE.showPauseButton(false, true, Player.STATE_BUFFERING))
        assertFalse(LibraryContinuation.NONE.showPauseButton(false, false, Player.STATE_BUFFERING))
        assertFalse(LibraryContinuation.NONE.showPauseButton(false, true, Player.STATE_ENDED))
        assertTrue(LibraryContinuation.EXTEND.showPauseButton(false, true, Player.STATE_ENDED))
        assertTrue(LibraryContinuation.WRAP.showPauseButton(false, true, Player.STATE_ENDED))
        assertFalse(LibraryContinuation.WRAP.showPauseButton(false, false, Player.STATE_ENDED))
    }

    @Test
    fun repeatWaitsForConfirmedEndAndPauseRevokesContinuation() {
        for (mode in listOf(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL)) {
            assertEquals(Player.REPEAT_MODE_OFF, physicalRepeatMode(mode, libraryWindow = true))
            assertEquals(mode, physicalRepeatMode(mode, libraryWindow = false))
            assertEquals(LibraryContinuation.EXTEND, libraryContinuation(true, true, true, mode))
            assertEquals(LibraryContinuation.NONE, libraryContinuation(true, false, true, mode))
            assertEquals(LibraryContinuation.NONE, libraryContinuation(true, false, false, mode))
        }
        assertEquals(Player.REPEAT_MODE_ONE, physicalRepeatMode(Player.REPEAT_MODE_ONE, true))
        assertEquals(LibraryContinuation.WRAP, libraryContinuation(true, true, false, Player.REPEAT_MODE_ALL))
        assertEquals(LibraryContinuation.NONE, libraryContinuation(true, true, false, Player.REPEAT_MODE_OFF))
    }
}
