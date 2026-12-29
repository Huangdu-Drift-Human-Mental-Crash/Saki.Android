package org.hdhmc.saki.data.repository

import android.content.ContextWrapper
import com.squareup.moshi.Moshi
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.hdhmc.saki.data.remote.EndpointSelector
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.playback.buildStreamCacheKey
import org.hdhmc.saki.playback.planServerPlaybackRemoval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ServerDeletionTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `deletion retires in flight probe and cleans only the target after stopping writers`() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setHeadersDelay(2, TimeUnit.SECONDS))
            val endpoint = ServerEndpoint(1L, "test", server.url("/").toString())
            val config = ServerConfig(7L, "test", "user", "password", endpoints = listOf(endpoint))
            val selector = EndpointSelector(ContextWrapper(null), OkHttpClient(), Dispatchers.IO)
            val probe = async(start = CoroutineStart.UNDISPATCHED) { selector.probe(7L, config) }
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
            selector.forceEndpoint(7L, 1L)
            val audio = folder.newFolder("offline", "audio", "7").resolve("track.mp3").apply { writeText("audio") }
            val cover = folder.newFolder("offline", "cover", "7").resolve("art.previous").apply { writeText("art") }
            val other = folder.newFolder("offline", "audio", "17").resolve("track.mp3").apply { writeText("keep") }
            val events = mutableListOf<String>()
            removeServerData(
                serverId = 7L,
                beginDeletion = { events += "profile:$it"; true },
                completeDeletion = { events += "complete:$it" },
                unregister = selector::unregisterServer,
                removePlayback = { events += "playback:$it" },
                cancelDownloads = { events += "cancel:$it" },
                clearDownloads = {
                    events += "downloads:$it"
                    clearOfflineFiles(folder.root, it)
                },
                clearStreams = { events += "streams:$it" },
                clearQueue = { events += "queue:$it" },
                clearLibrary = { events += "library:$it" },
            )
            assertNull(probe.await())
            selector.registerServer(config)
            selector.recordSuccess(7L, endpoint)
            assertNull(selector.probe(7L, config))
            assertNull(selector.getActiveEndpointId(7L))
            assertNull(selector.getCanonicalEndpoint(7L))
            assertTrue(selector.getLastProbeResults(7L).isEmpty())
            assertFalse(selector.isProbeInProgress(7L))
            assertFalse(selector.isForced(7L))
            assertFalse(audio.exists())
            assertFalse(cover.exists())
            assertTrue(other.exists())
            assertEquals(
                listOf("profile:7", "playback:7", "cancel:7", "downloads:7", "streams:7", "queue:7", "library:7", "complete:7"),
                events,
            )
        }
    }

    @Test
    fun `failed cleanup keeps the retry marker until the queue and remaining artifacts are gone`() = runTest {
        val cleared = mutableListOf<String>()
        val blocked = folder.newFolder("server_3.json")
        val child = blocked.resolve("blocker").apply { writeText("busy") }
        val backup = folder.newFile("server_3.json.bak")
        val temp = folder.newFile("server_3.json.123.tmp")
        val other = folder.newFile("server_30.json")
        var pending = true
        suspend fun attempt() {
            val queue = FileLocalPlayQueueRepository(folder.root, Moshi.Builder().build(), Dispatchers.IO)
            removeServerData(
                serverId = 3L,
                beginDeletion = { pending }, completeDeletion = { pending = false },
                unregister = { cleared += "unregister" }, removePlayback = {}, cancelDownloads = {},
                clearDownloads = { if (child.exists()) throw IOException("download") },
                clearStreams = { cleared += "streams" },
                clearQueue = { queue.clear(it); cleared += "queue" },
                clearLibrary = { cleared += "library" },
            )
        }
        val failure = runCatching { attempt() }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertTrue(failure!!.suppressed.single() is IOException)
        assertTrue(pending)
        assertEquals(listOf("unregister", "streams", "library"), cleared)
        assertTrue(child.delete())
        cleared.clear()
        attempt()
        assertFalse(pending)
        assertFalse(backup.exists())
        assertFalse(temp.exists())
        assertTrue(other.exists())
        assertEquals(listOf("unregister", "streams", "queue", "library"), cleared)
        cleared.clear()
        attempt()
        assertTrue(cleared.isEmpty())
    }

    @Test
    fun `legacy file keys belong only to the exact offline audio directory`() {
        val root = folder.newFolder("files with spaces")
        fun owner(path: String) = streamCacheOwner(root.resolve(path).toURI().toASCIIString(), root)
        assertEquals(7L, owner("offline/audio/7/track #1.mp3"))
        assertEquals(70L, owner("offline/audio/70/track.mp3"))
        assertEquals(7L, streamCacheOwner(buildStreamCacheKey(7L, "song", StreamQuality.ORIGINAL), root))
        assertNull(owner("other/offline/audio/7/track.mp3"))
        assertNull(owner("offline/cover/7/image"))
        assertNull(owner("offline/audio/7/../track.mp3"))
        assertNull(streamCacheOwner("file://remote/offline/audio/7/track", root))
        assertNull(streamCacheOwner("file:///broken%", root))
        assertNull(streamCacheOwner("https://example.org/offline/audio/7/song", root))
    }

    @Test
    fun `only deleting the active server pauses playback and mixed queues keep unrelated entries`() {
        val queue = listOf(1L, 2L, 2L, 1L, 2L)
        val active = planServerPlaybackRemoval(2L, 1, queue)
        assertTrue(active.pause)
        assertEquals(listOf(4..4, 1..2), active.ranges)
        val remaining = queue.toMutableList()
        active.ranges.forEach { remaining.subList(it.first, it.last + 1).clear() }
        assertEquals(listOf(1L, 1L), remaining)
        assertFalse(planServerPlaybackRemoval(2L, 0, queue).pause)
        assertTrue(planServerPlaybackRemoval(3L, 1, queue).ranges.isEmpty())
        assertEquals(listOf(0..1), planServerPlaybackRemoval(1L, 1, remaining).ranges)
    }
}
