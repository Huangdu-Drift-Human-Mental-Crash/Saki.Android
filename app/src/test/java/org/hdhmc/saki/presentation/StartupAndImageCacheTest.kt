package org.hdhmc.saki.presentation

import android.content.ContextWrapper
import coil3.disk.DiskCache
import coil3.disk.directory
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.buffer
import org.hdhmc.saki.data.remote.EndpointSelector
import org.hdhmc.saki.domain.model.AppPreferences
import org.hdhmc.saki.domain.model.PlaybackPreferences
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.imageDiskCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class StartupAndImageCacheTest {
    @get:Rule val folder = TemporaryFolder()

    private fun server(id: Long) = ServerConfig(id, "server", "user", "pass", endpoints = emptyList())

    @Test
    fun `replacement during cold start still restores the selected remote queue and refreshes once`() = runBlocking {
        MockWebServer().use { backend ->
            backend.enqueue(MockResponse().setHeadersDelay(2, TimeUnit.SECONDS))
            backend.enqueue(MockResponse().setResponseCode(200))
            val selector = EndpointSelector(ContextWrapper(null), OkHttpClient(), Dispatchers.IO)
            val selected = server(2).copy(endpoints = listOf(ServerEndpoint(1, "", backend.url("/").toString())))
            val state = MutableStateFlow(SakiAppUiState())
            val servers = MutableStateFlow(listOf(server(1), selected))
            val events = mutableListOf<String>()
            val startup = async(Dispatchers.IO) {
                val loaded = servers.afterInitialPreferences(state).first()
                val server = loaded.single { it.id == state.value.selectedServerFor(loaded) }
                selector.runStartupProbe(
                    server, isCurrent = { true }, updateStatus = { events += "status" },
                    restore = { online -> events += if (online) "remote:${server.id}" else "offline" },
                    refresh = { events += "refresh:${server.id}" },
                )
            }
            state.value = state.value.copy(isAppReady = true, appPreferences = AppPreferences(lastSelectedServerId = 2))
            try {
                assertNotNull(backend.takeRequest(5, TimeUnit.SECONDS))
                assertFalse(startup.isCompleted)
                withTimeout(5_000) {
                    assertEquals(1L, selector.probe(2, selected)?.id)
                    startup.await()
                }
                assertEquals(listOf("status", "remote:2", "refresh:2"), events)
            } finally {
                selector.unregisterServer(2)
            }
        }
    }

    @Test
    fun `same ID connection edits retire pending startup and browse generations but display edits do not`() = runBlocking {
        MockWebServer().use { backend ->
            backend.enqueue(MockResponse().setHeadersDelay(2, TimeUnit.SECONDS))
            val endpoint = ServerEndpoint(1L, "office", backend.url("/").toString())
            val previous = server(2).copy(endpoints = listOf(endpoint))
            val lifecycle = BrowseRequestLifecycle()
            val session = lifecycle.serverSessionGeneration
            val feed = lifecycle.songsFeedGeneration
            val selector = EndpointSelector(ContextWrapper(null), OkHttpClient(), Dispatchers.IO)
            val events = mutableListOf<String>()
            val pending = async(start = CoroutineStart.UNDISPATCHED) {
                selector.runStartupProbe(
                    previous, { lifecycle.isServerSessionCurrent(session) }, { events += "status" },
                    { events += "restore" }, { events += "refresh" },
                )
            }
            assertNotNull(backend.takeRequest(5, TimeUnit.SECONDS))
            assertFalse(lifecycle.updateConnection(previous, previous.copy(name = "New name")))
            assertFalse(lifecycle.updateConnection(previous, previous.copy(endpoints = listOf(endpoint.copy(label = "LAN")))))
            assertTrue(lifecycle.isSongsFeedCurrent(session, feed))
            val changed = previous.copy(password = "new", updatedAt = previous.updatedAt + 1)
            assertTrue(lifecycle.updateConnection(previous, changed))
            selector.registerServer(changed)
            withTimeout(5_000) { pending.await() }
            assertTrue(events.isEmpty())
            assertFalse(lifecycle.isSongsFeedCurrent(session, feed))
            assertFalse(selector.registerServer(previous))
            assertTrue(lifecycle.updateConnection(previous, previous.copy(username = "another")))
            assertTrue(lifecycle.updateConnection(previous, previous.copy(clientName = "new client")))
            assertTrue(lifecycle.updateConnection(previous, previous.copy(apiVersion = "2")))
            assertTrue(lifecycle.updateConnection(previous, previous.copy(endpoints = listOf(endpoint.copy(baseUrl = "https://new")))))
            selector.unregisterServer(2)
        }
    }

    @Test
    fun `restored settings cannot initialize the singleton disk cache before preferences arrive`() = runTest {
        val preferences = MutableStateFlow<PlaybackPreferences?>(null)
        val disk = lazy { imageDiskCache(folder.root, preferences.value?.imageCacheSizeMb ?: 128) }
        val read = async { preferences.filterNotNull().withReadyImageCache { disk.value.maxSize } }
        runCurrent()
        assertFalse(disk.isInitialized())
        preferences.value = PlaybackPreferences(imageCacheSizeMb = 512)
        assertEquals(512L * 1024 * 1024, read.await())
        disk.value.shutdown()
    }

    @Test
    fun `Room can emit before DataStore without choosing the wrong server`() = runTest {
        val state = MutableStateFlow(SakiAppUiState())
        val servers = MutableStateFlow(listOf(server(1), server(2)))
        val firstSelection = async {
            servers.afterInitialPreferences(state).map { state.value.selectedServerFor(it) }.first()
        }
        runCurrent()
        assertFalse(firstSelection.isCompleted)
        state.value = state.value.copy(isAppReady = true, appPreferences = AppPreferences(lastSelectedServerId = 2))
        assertEquals(2L, firstSelection.await())
    }

    @Test
    fun `selection prefers the live server then falls back for deleted single and empty lists`() {
        val state = SakiAppUiState(appPreferences = AppPreferences(lastSelectedServerId = 5L))
        val servers = listOf(server(2), server(5), server(3))
        assertEquals(5L, state.selectedServerFor(servers))
        assertEquals(3L, state.copy(selectedServerId = 3L).selectedServerFor(servers))
        assertEquals(2L, state.selectedServerFor(listOf(server(2), server(3))))
        assertEquals(3L, state.selectedServerFor(listOf(server(3))))
        assertNull(state.selectedServerFor(emptyList()))
        assertEquals(2L, SakiAppUiState().selectedServerFor(servers))
    }

    @Test
    fun `server switch resets pending metadata and download indicators`() {
        val state = SakiAppUiState(isSongMetadataSyncing = true, songMetadataSyncCount = 22, downloadingSongIds = setOf("1"))
        val next = state.resetBrowseStateForServer(3)
        assertFalse(next.isSongMetadataSyncing)
        assertEquals(0, next.songMetadataSyncCount)
        assertTrue(next.downloadingSongIds.isEmpty())
    }

    @Test
    fun `clearing on IO leaves the active Coil cache writable with a zero byte summary`() = runTest {
        val disk = DiskCache.Builder().directory(folder.newFolder()).maxSizeBytes(1024L * 1024).build()
        val caller = Thread.currentThread()
        var memoryCleared = false
        fun writeEntry() {
            val editor = checkNotNull(disk.openEditor("cover"))
            disk.fileSystem.sink(editor.data).buffer().use { it.writeUtf8("art") }
            editor.commit()
        }
        try {
            writeEntry()
            assertTrue(disk.size > 0)
            clearImageCaches(
                clearDisk = {
                    assertNotSame(caller, Thread.currentThread())
                    disk.clear()
                },
                clearMemory = {
                    assertNotSame(caller, Thread.currentThread())
                    memoryCleared = true
                },
            )
            assertTrue(memoryCleared)
            assertEquals(0L, disk.size)
            assertNull(disk.openSnapshot("cover"))
            writeEntry()
            assertTrue(disk.size > 0)
        } finally {
            disk.shutdown()
        }
    }
}
