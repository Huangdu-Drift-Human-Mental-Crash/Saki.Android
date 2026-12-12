package org.hdhmc.saki.playback

import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hdhmc.saki.SakiApplication
import org.hdhmc.saki.data.remote.NetworkTypeProvider
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.SearchResults
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.model.SubsonicCallResult
import org.hdhmc.saki.domain.repository.CachedSongRepository
import org.hdhmc.saki.domain.repository.LibraryCacheRepository
import org.hdhmc.saki.domain.repository.StreamCacheRepository
import org.hdhmc.saki.domain.repository.SubsonicRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class PlaybackQueueInstrumentedTest {
    @Test
    fun deferredEditsAndLibraryRetryThroughMediaSession() = runBlocking<Unit> {
        val app = ApplicationProvider.getApplicationContext<SakiApplication>()
        // Uses the real service and its persisted state. Only run with an isolated applicationIdSuffix.
        assumeTrue(app.packageName.endsWith(".cachecheck"))
        val file = File(app.cacheDir, "silence.wav")
        file.writeBytes(silence())
        val songs = List(130) { song(it) }
        val local = songs.associate { it.id to cached(it, file) }
        var releaseExpansion = CompletableDeferred<Unit>()
        val attempts = AtomicInteger()
        val cache = object : CachedSongRepository by stub<CachedSongRepository>() {
            override suspend fun getPlayableCachedSong(
                serverId: Long, songId: String, preferredQuality: StreamQuality,
            ) = local[songId]

            override suspend fun getPlayableCachedSongs(
                serverId: Long, preferredQuality: StreamQuality,
            ): Map<String, CachedSong> {
                releaseExpansion.await()
                return local
            }

            override suspend fun getPlayableCachedSongs(
                serverId: Long, songIds: List<String>, preferredQuality: StreamQuality,
            ) = local
        }
        val library = stub<LibraryCacheRepository> { method ->
            when (method) {
                "getSongsPage" -> emptyList<Song>()
                "saveSongMetadataPage" -> Unit
                else -> error(method)
            }
        }
        val server = stub<SubsonicRepository> { method ->
            check(method == "search")
            val page = when (attempts.incrementAndGet()) {
                1 -> songs.take(121).reversed()
                2, 3 -> throw IOException("transient page failure")
                else -> songs.drop(3).take(10)
            }
            SubsonicCallResult(ServerEndpoint(label = "test", baseUrl = "https://example.invalid"), SearchResults(songs = page))
        }
        withContext(Dispatchers.Main.immediate) {
            val manager = DefaultPlaybackManager(
                app, Dispatchers.Main.immediate, Dispatchers.Default, app.playbackPreferencesRepository,
                library, cache, stub<StreamCacheRepository> { flowOf(0L) }, server,
                NetworkTypeProvider(app), app.endpointSelector, PlaybackFailureReporter(),
            )
            val state = manager.playbackState
            fun ids() = state.value.queue.map { it.songId }
            try {
                withTimeout(10_000) {
                    manager.playQueue(1L, listOf(songs[0], songs[1], songs[2], songs[0], songs[3]), 2)
                    assertFalse(state.value.isPlaying)
                    assertTrue(state.value.showPauseButton)
                    manager.pause()
                    assertFalse(state.value.showPauseButton)
                    manager.removeQueueItem(0)
                    manager.removeQueueItem(3)
                    manager.removeQueueItem(99)
                    assertEquals(listOf("1", "2", "0"), ids())
                    assertEquals(1, state.value.currentIndex)
                    val insert = launch { manager.playNext(1L, songs[4]) }
                    val append = launch { manager.addToQueue(1L, listOf(songs[5])) }
                    kotlinx.coroutines.yield()
                    releaseExpansion.complete(Unit)
                    insert.join()
                    append.join()
                    assertEquals(listOf("1", "2", "4", "0", "5"), ids())
                    assertEquals("2", state.value.currentItem?.songId)
                    assertFalse(state.value.showPauseButton)
                    manager.resume()
                    state.first { it.isPlaying }
                    manager.skipToNext()
                    state.first { it.isPlaying && it.currentItem?.songId == "4" }

                    releaseExpansion = CompletableDeferred()
                    manager.playQueue(1L, songs.take(6), 3)
                    manager.toggleShuffle()
                    manager.removeQueueItem(0)
                    manager.skipToQueueItem(3)
                    assertEquals("4", state.value.currentItem?.songId)
                    assertFalse(state.value.shuffleEnabled)
                    releaseExpansion.complete(Unit)
                    state.first { it.shuffleEnabled }
                    assertEquals("4", state.value.currentItem?.songId)
                    assertEquals(listOf("1", "2", "3", "4", "5"), ids().sorted())
                    manager.toggleShuffle()
                    assertEquals(listOf("1", "2", "3", "4", "5"), ids())

                    manager.playLibraryQueue(1L, songs.take(3), 2, 0)
                    assertEquals("2", state.value.currentItem?.songId)
                    // Both the initial prefetch and a manual next at the boundary fail.
                    while (attempts.get() < 2) kotlinx.coroutines.delay(10)
                    manager.skipToNext()
                    assertEquals("2", state.value.currentItem?.songId)
                    state.first { it.queue.size > 3 }
                    assertEquals(4, attempts.get())
                    assertEquals(songs.take(5).map { it.id }, ids().take(5))
                    assertEquals("2", state.value.currentItem?.songId)
                    manager.skipToNext()
                    state.first { it.isPlaying && it.currentItem?.songId == "3" }
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                throw AssertionError(
                    "queue=${ids()} current=${state.value.currentIndex} playing=${state.value.isPlaying} " +
                        "shuffle=${state.value.shuffleEnabled} attempts=${attempts.get()}", e,
                )
            } finally {
                releaseExpansion.complete(Unit)
                manager.pause()
            }
        }
    }

    private inline fun <reified T> stub(crossinline call: (String) -> Any = { error(it) }): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            call(method.name)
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
