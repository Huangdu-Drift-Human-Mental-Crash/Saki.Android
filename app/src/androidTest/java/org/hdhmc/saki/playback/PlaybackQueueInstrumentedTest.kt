package org.hdhmc.saki.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.squareup.moshi.Moshi
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hdhmc.saki.SakiApplication
import org.hdhmc.saki.data.remote.NetworkTypeProvider
import org.hdhmc.saki.data.repository.FileLocalPlayQueueRepository
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.RepeatModeSetting
import org.hdhmc.saki.domain.model.SearchResults
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.model.SubsonicCallResult
import org.hdhmc.saki.domain.repository.CachedSongRepository
import org.hdhmc.saki.domain.repository.LibraryCacheRepository
import org.hdhmc.saki.domain.repository.StreamCacheRepository
import org.hdhmc.saki.domain.repository.SubsonicRepository
import org.hdhmc.saki.presentation.restorePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class PlaybackQueueInstrumentedTest {
    @Test
    fun serverOffsetStaysOnTheSameExoPlayerWindowAcrossDuplicateEdits() = runBlocking<Unit> {
        val app = ApplicationProvider.getApplicationContext<SakiApplication>()
        withContext(Dispatchers.Main) {
            val player = ExoPlayer.Builder(app).build()
            val window = Timeline.Window()
            val uri = "saki://stream?songId=duplicate"
            val duplicate = MediaItem.fromUri(uri)
            try {
                player.setMediaItems(listOf(duplicate, duplicate, duplicate), 1, 0L)
                val seek = ActiveServerSeek(requireNotNull(player.currentStreamUid(window)), uri, 90_000L, StreamQuality.KBPS_320)
                for (index in listOf(0, 2)) {
                    player.removeMediaItem(index)
                    assertEquals(if (index == 0) 0 else 1, player.currentMediaItemIndex)
                    assertEquals(90_000L, seek.offsetFor(player.currentStreamUid(window)))
                    player.addMediaItem(index, duplicate)
                    assertEquals(1, player.currentMediaItemIndex)
                    assertEquals(90_000L, seek.offsetFor(player.currentStreamUid(window)))
                }
                player.seekToDefaultPosition(0)
                assertEquals(0L, seek.offsetFor(player.currentStreamUid(window)))
            } finally {
                player.release()
            }
        }
    }

    @Test
    fun deferredEditsAndLibraryRetryThroughMediaSession() = runBlocking<Unit> {
        val app = ApplicationProvider.getApplicationContext<SakiApplication>()
        assumeTrue(
            "Run :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.sakiCacheCheck=true",
            app.packageName == "org.hdhmc.saki.cachecheck",
        )
        val file = File.createTempFile("silence", ".wav", app.cacheDir)
        file.writeBytes(silence())
        val songs = List(123) { song(it) }
        val local = songs.associate { it.id to cached(it, file) }
        var releaseExpansion = CompletableDeferred<Unit>()
        var remoteNext = false
        val lookupStarted = CompletableDeferred<Unit>()
        val downloadReady = CompletableDeferred<Unit>()
        val cache = object : CachedSongRepository by stub<CachedSongRepository>() {
            override suspend fun getPlayableCachedSong(
                serverId: Long, songId: String, preferredQuality: StreamQuality,
            ): CachedSong? {
                if (remoteNext && songId == "7") {
                    lookupStarted.complete(Unit)
                    downloadReady.await()
                }
                return local[songId]
            }

            override suspend fun getPlayableCachedSongs(
                serverId: Long, preferredQuality: StreamQuality,
            ): Map<String, CachedSong> {
                releaseExpansion.await()
                return if (remoteNext) local - "7" else local
            }

            override suspend fun getPlayableCachedSongs(
                serverId: Long, songIds: List<String>, preferredQuality: StreamQuality,
            ) = local
        }
        val savedPages = mutableListOf<Int?>()
        val library = object : LibraryCacheRepository by stub<LibraryCacheRepository>() {
            override suspend fun getSongsPage(
                serverId: Long, limit: Int, offset: Int, requireContiguous: Boolean,
            ): List<Song> {
                assertTrue(requireContiguous)
                return emptyList()
            }

            override suspend fun saveSongMetadataPage(
                serverId: Long, songs: List<Song>, cachedAt: Long, startOrder: Int?, endReached: Boolean,
            ) {
                savedPages += startOrder
            }
        }
        val streams = object : StreamCacheRepository by stub<StreamCacheRepository>() {
            override fun observeCacheVersion() = flowOf(0L)
            override suspend fun ensureSnapshotReady() = Unit
            override fun findCachedQualityKey(serverId: Long, songId: String, preferredQuality: StreamQuality) = null
            override fun buildCacheKey(serverId: Long, songId: String, quality: StreamQuality) =
                buildStreamCacheKey(serverId, songId, quality)
            override fun getStreamCacheProgress(serverId: Long, songId: String, quality: StreamQuality) = null
        }
        val slowStart = CompletableDeferred<Unit>()
        val finishStart = CompletableDeferred<Unit>()
        var blocked = true
        var attempt = CompletableDeferred<Unit>()
        var pendingPage: CompletableDeferred<Unit>? = null
        val cancelledRetry = CompletableDeferred<Unit>()
        var ignoreCancellation = false
        val precedingPage = CompletableDeferred<Unit>()
        val server = object : SubsonicRepository by stub<SubsonicRepository>() {
            override suspend fun search(
                serverId: Long, query: String, artistCount: Int, artistOffset: Int, albumCount: Int,
                albumOffset: Int, songCount: Int, songOffset: Int, musicFolderId: String?,
            ): SubsonicCallResult<SearchResults> {
                when (songOffset) {
                    0, 82 -> assertEquals(121, songCount)
                    1 -> {
                        assertEquals(121, songCount)
                        slowStart.complete(Unit)
                        finishStart.await()
                    }
                    2 -> {
                        assertEquals(80, songCount)
                        precedingPage.complete(Unit)
                        throw IOException("previous page unavailable")
                    }
                    121 -> {
                        assertEquals(80, songCount)
                        attempt.complete(Unit)
                        if (blocked) throw IOException("transient page failure")
                        pendingPage?.let { gate ->
                            if (ignoreCancellation) {
                                withContext(NonCancellable) { gate.await() }
                            } else {
                                try {
                                    gate.await()
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    cancelledRetry.complete(Unit)
                                    throw cancelled
                                }
                            }
                        }
                    }
                    else -> throw AssertionError("unexpected page: $songOffset + $songCount")
                }
                return SubsonicCallResult(
                    ServerEndpoint(label = "test", baseUrl = "https://example.invalid"),
                    SearchResults(songs = songs.drop(songOffset).take(songCount)),
                )
            }
        }
        withContext(Dispatchers.Main) {
            val manager = DefaultPlaybackManager(
                app, Dispatchers.Main, Dispatchers.Default, app.playbackPreferencesRepository,
                library, cache, streams, server,
                NetworkTypeProvider(app), app.endpointSelector, PlaybackFailureReporter(),
            )
            val state = manager.playbackState
            fun ids() = state.value.queue.map { it.songId }
            suspend fun remove(index: Int) = manager.removeQueueItem(state.value.queueOccurrence(index))
            val snapshots = FileLocalPlayQueueRepository(app, Moshi.Builder().build(), Dispatchers.IO)
            var phase = "deferred edits"
            try {
                withTimeout(30_000) {
                    manager.playQueue(1L, listOf(songs[0], songs[1], songs[2], songs[0], songs[3]), 2)
                    state.first { it.showPauseButton }
                    manager.pause()
                    assertFalse(state.value.showPauseButton)
                    val deferredUndo = requireNotNull(remove(3))
                    assertEquals(listOf("0", "1", "2", "3"), ids())
                    assertTrue(deferredUndo.undo())
                    assertEquals(listOf("0", "1", "2", "0", "3"), ids())
                    assertFalse(deferredUndo.undo())
                    remove(0)
                    remove(3)
                    assertNull(remove(99))
                    assertEquals(listOf("1", "2", "0"), ids())
                    assertEquals(1, state.value.currentIndex)
                    val insert = async(start = CoroutineStart.UNDISPATCHED) { manager.playNext(1L, songs[4]) }
                    val append = async(start = CoroutineStart.UNDISPATCHED) { manager.addToQueue(1L, listOf(songs[5])) }
                    manager.skipToQueueItem(0)
                    manager.pause()
                    releaseExpansion.complete(Unit)
                    assertTrue(insert.await())
                    assertTrue(append.await())
                    assertEquals(listOf("1", "4", "2", "0", "5"), ids())
                    assertEquals("1", state.value.currentItem?.songId)
                    assertFalse(state.value.showPauseButton)
                    manager.resume()
                    state.first { it.isPlaying }
                    manager.skipToNext()
                    state.first { it.isPlaying && it.currentItem?.songId == "4" }
                }

                phase = "pending navigation across duplicate occurrences"
                withTimeout(30_000) {
                    releaseExpansion = CompletableDeferred()
                    manager.playQueue(1L, listOf(songs[0], songs[1], songs[2], songs[0], songs[3]), 1)
                    val undo = requireNotNull(remove(0))
                    manager.skipToQueueItem(2)
                    manager.pause()
                    assertTrue(undo.undo())
                    assertEquals(3, state.value.currentIndex)
                    releaseExpansion.complete(Unit)
                    state.first { it.queue.size == 5 && it.queue.all { item -> item.isCached } }
                    assertEquals(listOf("0", "1", "2", "0", "3"), ids())
                    assertEquals(3, state.value.currentIndex)
                    assertFalse(undo.undo())
                }

                phase = "shuffle acknowledgement"
                withTimeout(30_000) {
                    releaseExpansion = CompletableDeferred()
                    manager.playQueue(1L, songs.take(6), 3)
                    manager.toggleShuffle()
                    remove(0)
                    manager.skipToQueueItem(3)
                    assertEquals("4", state.value.currentItem?.songId)
                    assertFalse(state.value.shuffleEnabled)
                    val firstPhysical = state.value.queueOccurrence(0)
                    releaseExpansion.complete(Unit)
                    state.first { it.shuffleEnabled && it.currentIndex == 0 && it.queue.firstOrNull()?.songId == "4" }
                    assertEquals("4", state.value.currentItem?.songId)
                    assertEquals(listOf("1", "2", "3", "4", "5"), ids().sorted())
                    val order = ids()
                    val tappedBeforePublication = requireNotNull(manager.removeQueueItem(firstPhysical))
                    assertEquals(order - "1", ids())
                    assertTrue(tappedBeforePublication.undo())
                    val shuffledUndo = requireNotNull(remove(1))
                    assertEquals(order.filterIndexed { index, _ -> index != 1 }, ids())
                    assertTrue(shuffledUndo.undo())
                    assertEquals(order, ids())
                    assertTrue(state.value.shuffleEnabled)
                    assertEquals("4", state.value.currentItem?.songId)
                    manager.skipToNext()
                    state.first { it.isPlaying && it.currentItem?.songId == order[1] }
                    while (snapshots.get(1L)?.currentSongId != order[1]) delay(50)
                    manager.seekTo(0L)
                    manager.skipToPrevious()
                    state.first { it.isPlaying && it.currentItem?.songId == order.first() }
                    while (snapshots.get(1L)?.currentSongId != order.first()) delay(50)

                    phase = "restore edited shuffle"
                    requireNotNull(remove(2))
                    val edited = ids()
                    val physical = songs.slice(1..5).filter { it.id in edited }
                    val expectedTraversal = edited.map { id -> physical.indexOfFirst { it.id == id } }
                    while (app.playbackPreferencesRepository.getShuffleState()?.order != expectedTraversal) delay(50)
                    manager.restoreQueue(1L, physical, expectedTraversal.first())
                    assertEquals(edited, ids())
                    assertTrue(state.value.shuffleEnabled)
                    manager.resume()
                    manager.skipToNext()
                    state.first { it.isPlaying && it.currentItem?.songId == edited[1] }
                    manager.toggleShuffle()
                    assertEquals(physical.map { it.id }, ids())
                }

                phase = "restore the original shuffle anchor after shrinking to one"
                withTimeout(30_000) {
                    manager.playCachedQueue(songs.take(2).map { local.getValue(it.id) }, 1)
                    manager.toggleShuffle()
                    state.first { it.shuffleEnabled && it.queue.firstOrNull()?.songId == "1" }
                    manager.skipToNext()
                    state.first { it.isPlaying && it.currentItem?.songId == "0" }
                    val restoreAnchor = requireNotNull(remove(0))
                    assertEquals(listOf("0"), ids())
                    assertFalse(state.value.shuffleEnabled)
                    assertTrue(restoreAnchor.undo())
                    assertTrue(state.value.shuffleEnabled)
                    assertEquals(listOf("1", "0"), ids())
                    assertEquals(1, state.value.currentIndex)
                    manager.seekTo(0L)
                    manager.skipToPrevious()
                    state.first { it.isPlaying && it.currentItem?.songId == "1" }
                    manager.toggleShuffle()
                }

                phase = "undo after deferred expansion"
                withTimeout(30_000) {
                    releaseExpansion = CompletableDeferred()
                    manager.playQueue(1L, songs.take(4), 2)
                    manager.pause()
                    val removal = requireNotNull(remove(0))
                    manager.skipToQueueItem(2)
                    manager.pause()
                    releaseExpansion.complete(Unit)
                    state.first { it.queue.size == 3 && it.queue.all { item -> item.isCached } }
                    assertTrue(removal.undo())
                    assertEquals(listOf("0", "1", "2", "3"), ids())
                    assertEquals(3, state.value.currentIndex)
                    assertFalse(state.value.showPauseButton)
                    val stale = requireNotNull(remove(0))
                    val staleRow = state.value.queueOccurrence(0)
                    manager.playCachedQueue(songs.slice(1..3).map { local.getValue(it.id) }, 1)
                    assertNull(manager.removeQueueItem(staleRow))
                    assertFalse(stale.undo())
                    assertEquals(listOf("1", "2", "3"), ids())
                }

                phase = "edit rejected after replacement"
                withTimeout(30_000) {
                    releaseExpansion = CompletableDeferred()
                    manager.playQueue(1L, songs.take(6), 3)
                    val pendingRemoval = requireNotNull(remove(1))
                    val edit = async(start = CoroutineStart.UNDISPATCHED) { manager.playNext(1L, songs[7]) }
                    manager.playCachedSong(local.getValue("8"))
                    releaseExpansion.complete(Unit)
                    assertFalse(edit.await())
                    assertFalse(pendingRemoval.undo())
                    assertEquals(listOf("8"), ids())
                }

                phase = "streamed next"
                withTimeout(30_000) {
                    remoteNext = true
                    manager.playQueue(1L, songs.slice(6..7), 0)
                    manager.pause()
                    state.first {
                        it.queue.size == 2 && it.queue.first().songId == "6" && it.queue.first().isCached
                    }
                    assertFalse(state.value.queue.last().isCached)
                    val move = launch { manager.skipToNext() }
                    lookupStarted.await()
                    downloadReady.complete(Unit)
                    move.join()
                    phase = "downloaded next"
                    state.first { it.currentItem?.songId == "7" && it.currentItem?.isCached == true }
                    remoteNext = false
                }

                phase = "overlapping starts and manual retry"
                withTimeout(30_000) {
                    val obsolete = launch { manager.playLibraryQueue(1L, songs, 41, 0) }
                    slowStart.await()
                    manager.playLibraryQueue(1L, songs, 0, 0)
                    finishStart.complete(Unit)
                    obsolete.join()
                    assertEquals("0", state.value.currentItem?.songId)
                    manager.skipToQueueItem(120)
                    attempt.await()
                    manager.skipToNext()
                    assertEquals("120", state.value.currentItem?.songId)
                    blocked = false
                    state.first { it.queue.size == songs.size }
                    assertEquals(songs.map { it.id }, ids())
                    manager.skipToNext()
                    state.first { it.isPlaying && it.currentItem?.songId == "121" }
                }

                for (repeat in listOf(RepeatModeSetting.OFF, RepeatModeSetting.ALL)) {
                    phase = "natural continuation $repeat"
                    withTimeout(30_000) {
                        blocked = true
                        attempt = CompletableDeferred()
                        manager.playLibraryQueue(1L, songs, 0, 0)
                        if (state.value.repeatMode != repeat) manager.cycleRepeatMode()
                        state.first { it.repeatMode == repeat }
                        manager.skipToQueueItem(120)
                        attempt.await()
                        state.first { it.isPlaying && it.currentItem?.songId == "120" }
                        manager.seekTo(29_600L)
                        state.first { it.awaitingLibraryContinuation }
                        assertTrue(state.value.showPauseButton)
                        assertEquals("120", state.value.currentItem?.songId)
                        blocked = false
                        state.first { it.isPlaying && it.currentItem?.songId == "121" }
                        assertFalse(state.value.awaitingLibraryContinuation)
                    }
                }

                phase = "previous across offline boundary"
                withTimeout(30_000) {
                    manager.playLibraryQueue(1L, songs, 122, 0)
                    manager.skipToQueueItem(0)
                    precedingPage.await()
                    state.first { it.isPlaying && it.currentItem?.songId == "82" }
                    manager.seekTo(20_000L)
                    manager.skipToPrevious()
                    manager.playbackProgress.first { it.positionMs < 5_000L }
                    assertEquals("82", state.value.currentItem?.songId)
                    phase = "repeat wrap to zero"
                    manager.skipToQueueItem(40)
                    state.first { it.isPlaying && it.currentItem?.songId == "122" }
                    manager.seekTo(29_600L)
                    state.first { it.isPlaying && it.currentItem?.songId == "0" }
                }

                phase = "pause pending continuation"
                withTimeout(30_000) {
                    blocked = true
                    attempt = CompletableDeferred()
                    manager.skipToQueueItem(120)
                    attempt.await()
                    state.first { it.isPlaying && it.currentItem?.songId == "120" }
                    manager.seekTo(29_600L)
                    state.first { it.awaitingLibraryContinuation }
                    val recovery = CompletableDeferred<Unit>()
                    pendingPage = recovery
                    attempt = CompletableDeferred()
                    blocked = false
                    attempt.await()
                    manager.pause()
                    cancelledRetry.await()
                    recovery.complete(Unit)
                    pendingPage = null
                    assertEquals("120", state.value.currentItem?.songId)
                    assertFalse(state.value.showPauseButton)
                    assertFalse(state.value.awaitingLibraryContinuation)
                    manager.skipToNext()
                    state.first { it.queue.size == 123 && it.currentItem?.songId == "121" }
                    assertFalse(state.value.showPauseButton)
                    assertFalse(state.value.isPlaying)
                }

                phase = "restore edited queue"
                withTimeout(30_000) {
                    manager.playLibraryQueue(1L, songs, 3, 0)
                    manager.pause()
                    assertEquals(RepeatModeSetting.ALL, state.value.repeatMode)
                    val detachedUndo = requireNotNull(remove(1))
                    val expected = songs.take(121).filterNot { it.id == "1" }.map { it.id }
                    assertEquals(expected, ids())
                    var saved = snapshots.get(1L)
                    while (saved?.songs?.map { it.id } != expected) {
                        delay(50)
                        saved = snapshots.get(1L)
                    }
                    val snapshot = requireNotNull(saved)
                    assertNull(snapshot.source)
                    assertEquals(2, snapshot.currentIndex)
                    assertEquals("3", snapshot.currentSongId)
                    assertTrue(detachedUndo.undo())
                    val complete = songs.take(121).map { it.id }
                    assertEquals(complete, ids())
                    assertEquals(3, state.value.currentIndex)
                    while (saved?.songs?.map { it.id } != complete) {
                        delay(50)
                        saved = snapshots.get(1L)
                    }
                    val postUndo = requireNotNull(saved)
                    assertNull(postUndo.source)
                    assertEquals(3, postUndo.currentIndex)
                    assertEquals("3", postUndo.currentSongId)

                    phase = "detached physical repeat-all wraps without library continuation"
                    manager.skipToQueueItem(120)
                    state.first { it.isPlaying && it.currentItem?.songId == "120" }
                    manager.seekTo(29_600L)
                    state.first { it.isPlaying && it.currentItem?.songId == "0" }
                    assertEquals(complete, ids())
                    assertFalse(state.value.awaitingLibraryContinuation)

                    phase = "restore both detached snapshots"
                    for ((savedQueue, expectedIds) in listOf(snapshot to expected, postUndo to complete)) {
                        val plan = savedQueue.restorePlan()
                        assertNull(plan.librarySource)
                        manager.restoreQueue(1L, plan.songs, plan.startIndex, plan.positionMs)
                        assertEquals(expectedIds.indexOf("3"), state.value.currentIndex)
                        assertEquals("3", state.value.currentItem?.songId)
                        assertEquals(expectedIds, ids())
                    }
                }

                phase = "obsolete manual page"
                withTimeout(30_000) {
                    blocked = true
                    attempt = CompletableDeferred()
                    manager.playLibraryQueue(1L, songs, 0, 0)
                    manager.skipToQueueItem(120)
                    attempt.await()
                    attempt = CompletableDeferred()
                    val stale = CompletableDeferred<Unit>()
                    pendingPage = stale
                    ignoreCancellation = true
                    blocked = false
                    val manual = launch { manager.skipToNext() }
                    try {
                        attempt.await()
                        manager.playLibraryQueue(1L, songs, 122, 0)
                    } finally {
                        stale.complete(Unit)
                    }
                    manual.join()
                    assertEquals(82, savedPages.last())
                    assertEquals("122", state.value.currentItem?.songId)
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                throw AssertionError(
                    "$phase: size=${ids().size} current=${state.value.currentItem?.songId} playing=${state.value.isPlaying} " +
                        "shuffle=${state.value.shuffleEnabled} repeat=${state.value.repeatMode}", e,
                )
            } finally {
                releaseExpansion.complete(Unit)
                try {
                    if (state.value.isConnected) withTimeout(5_000) { manager.pause() }
                } finally {
                    manager.release()
                    file.delete()
                }
            }
        }
    }

    private inline fun <reified T> stub(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            throw AssertionError(method.name)
        } as T

    private fun song(i: Int) = Song(
        id = "$i", parentId = null, title = "Track $i", album = null, albumId = null,
        artist = null, artistId = null, coverArtId = null, durationSeconds = 30, track = null,
        discNumber = null, year = null, genre = null, bitRate = null, sampleRate = 8000,
        suffix = "wav", contentType = "audio/wav", sizeBytes = null, path = null, created = null,
    )

    private fun cached(song: Song, file: File) = CachedSong(
        cacheId = song.id, serverId = 1L, songId = song.id, title = song.title, album = null,
        albumId = null, artist = null, artistId = null, coverArtId = null, coverArtPath = null,
        localPath = file.path, durationSeconds = 30, track = null, discNumber = null, suffix = "wav",
        contentType = "audio/wav", bitRateKbps = 128, sampleRate = 8000, quality = StreamQuality.entries.last(),
        fileSizeBytes = file.length(), downloadedAt = 1L,
    )

    private fun silence(): ByteArray {
        val size = 8000 * 2 * 30
        return ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(size + 36).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(8000).putInt(16000).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(size).array()
    }
}
