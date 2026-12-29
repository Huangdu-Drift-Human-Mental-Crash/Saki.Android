package org.hdhmc.saki.data.repository

import android.content.ContextWrapper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSourceInputStream
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.squareup.moshi.Moshi
import dagger.Lazy
import java.io.File
import java.io.IOException
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.hdhmc.saki.SakiApplication
import org.hdhmc.saki.data.download.CancellableBinaryDownloader
import org.hdhmc.saki.data.download.PLAYLIST_DOWNLOAD_WORK_NAME
import org.hdhmc.saki.data.download.PlaylistDownloadCoordinator
import org.hdhmc.saki.data.download.PlaylistDownloadPlanStore
import org.hdhmc.saki.data.download.PlaylistDownloadWorkInput
import org.hdhmc.saki.data.download.PlaylistDownloadWorker
import org.hdhmc.saki.data.local.database.SakiDatabase
import org.hdhmc.saki.data.local.entity.CachedSongEntity
import org.hdhmc.saki.data.remote.EndpointSelector
import org.hdhmc.saki.data.remote.NetworkTypeProvider
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshot
import org.hdhmc.saki.domain.model.PlaylistSummary
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.repository.PlaybackManager
import org.hdhmc.saki.domain.repository.SubsonicRepository
import org.hdhmc.saki.playback.ConfigurableLeastRecentlyUsedCacheEvictor
import org.hdhmc.saki.playback.PlayQueueSaver
import org.hdhmc.saki.playback.StreamCacheWriteCoordinator
import org.hdhmc.saki.playback.buildStreamCacheKey
import org.hdhmc.saki.playback.playbackDataSourceFactory
import org.hdhmc.saki.playback.silence
import org.hdhmc.saki.playback.toCachedMediaItem
import org.hdhmc.saki.playback.toPlaybackRequestOrNull
import org.hdhmc.saki.playback.toSong
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@UnstableApi
@RunWith(AndroidJUnit4::class)
class ServerLifecycleInstrumentedTest {
    private val app = ApplicationProvider.getApplicationContext<SakiApplication>()
    @get:Rule val folder = TemporaryFolder(app.cacheDir)
    private val context = object : ContextWrapper(app) {
        override fun getFilesDir(): File = folder.root
    }
    private val moshi = Moshi.Builder().build()
    private val database = Room.inMemoryDatabaseBuilder(app, SakiDatabase::class.java).build()
    private val dao = database.serverConfigDao()
    private val library = DefaultLibraryCacheRepository(database.libraryCacheDao(), moshi, Dispatchers.IO)
    private val selector = EndpointSelector(app, app.okHttpClient, Dispatchers.IO)
    private val remote = stub<SubsonicRepository>()
    private val downloads = DefaultCachedSongRepository(
        context, database.cachedSongDao(), database.libraryCacheDao(), dao, CancellableBinaryDownloader(app.okHttpClient),
        app.playbackPreferencesRepository, remote, Dispatchers.IO,
    )
    private val queue by lazy { FileLocalPlayQueueRepository(context, moshi, Dispatchers.IO) }
    private val saver by lazy { PlayQueueSaver(Dispatchers.IO, queue, Lazy { remote }) }
    private lateinit var streams: DefaultStreamCacheRepository
    private val config = ServerConfig(name = "Home", username = "user", password = "pass",
        endpoints = listOf(ServerEndpoint(label = "", baseUrl = "https://example.invalid")))

    private fun repository() = DefaultServerConfigRepository(
        database, library, selector,
        Lazy { object : PlaybackManager by stub<PlaybackManager>() {
            override suspend fun removeServer(serverId: Long) = Unit
        } },
        Lazy {
            PlaylistDownloadCoordinator(context, downloads, PlaylistDownloadPlanStore(context, moshi, Dispatchers.IO),
                app.playbackPreferencesRepository, dao, Dispatchers.IO)
        },
        Lazy { downloads }, Lazy { streams }, saver, queue, Dispatchers.IO,
    )

    @After
    fun close() = database.close()

    @Test
    fun failedSettingsWriteRollsBackRealRoomBatch() = runBlocking<Unit> {
        val servers = repository()
        val store = object : DataStore<Preferences> {
            override val data = flowOf(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                throw IOException("write failed")
        }
        val manager = ConfigBackupManager(servers, store, moshi, Dispatchers.IO, database)
        val endpoint = BackupEndpoint("", "https://example.invalid")
        val profiles = listOf("first", "second").map { BackupServer(it, "user", "pass", endpoints = listOf(endpoint)) }
        val adapter = moshi.adapter(BackupData::class.java)
        val backup = BackupData(servers = profiles, settings = mapOf("theme_seed" to "jade"))
        assertTrue(runCatching { manager.importFromJson(adapter.toJson(backup)) }.exceptionOrNull() is IOException)
        assertTrue(dao.observeServers().first().isEmpty())
        assertEquals(ImportResult.Success(2, false), manager.importFromJson(adapter.toJson(backup.copy(settings = emptyMap()))))
        assertEquals(2, dao.observeServers().first().size)
    }

    @Test
    fun editingCredentialsInvalidatesCachedLibraryButRenamingDoesNot() = runBlocking<Unit> {
        val servers = repository()
        val id = servers.saveServerConfig(config)
        val original = checkNotNull(servers.getServerConfig(id))
        val playlist = PlaylistSummary("p", "Saved", null, null, 0, null, null, null, null)
        library.savePlaylists(id, listOf(playlist))
        servers.saveServerConfig(original.copy(name = "renamed"))
        assertEquals(listOf(playlist), library.getPlaylists(id))
        servers.saveServerConfig(original.copy(username = "other"))
        assertTrue(library.getPlaylists(id).isEmpty())
    }

    private fun downloadedTrack(id: Long, file: File) = CachedSongEntity(
        cacheId = "download", serverId = id, songId = "track", title = "Track", album = null,
        albumId = null, artist = null, artistId = null, coverArtId = null, coverArtPath = null,
        localPath = file.path, durationSeconds = 1, track = 1, discNumber = 1, suffix = "wav",
        contentType = "audio/wav", bitRate = 128, sampleRate = 8000, qualityKey = "original",
        fileSizeBytes = file.length(), downloadedAt = 1,
    )

    @Test
    fun reorderingPersistedEndpointsKeepsLibraryAndForcedSelection() = runBlocking<Unit> {
        val servers = repository()
        val wan = ServerEndpoint(label = "WAN", baseUrl = "https://wan.invalid")
        val id = servers.saveServerConfig(config.copy(endpoints = config.endpoints + wan))
        val original = checkNotNull(servers.getServerConfig(id))
        val lan = original.endpoints.first()
        selector.registerServer(original)
        selector.recordSuccess(id, lan, 32)
        selector.forceEndpoint(id, lan.id)
        val playlist = PlaylistSummary("p", "Saved", null, null, 1, null, null, null, null)
        library.savePlaylists(id, listOf(playlist))
        database.cachedSongDao().upsertCachedSong(downloadedTrack(id, folder.newFile("track.wav")))
        val item = checkNotNull(downloads.getCachedSong(id, "track")).toCachedMediaItem()
        val song = checkNotNull(item.toPlaybackRequestOrNull()).toSong()
        library.saveSongs(id, listOf(song))
        val metadata = database.libraryCacheDao().getSongMetadata(id, listOf(song.id)).single()

        servers.saveServerConfig(original.copy(endpoints = original.endpoints.reversed()))
        val saved = checkNotNull(servers.getServerConfig(id))
        assertEquals(original.endpoints.reversed().map { it.id }, saved.endpoints.map { it.id })
        assertEquals(listOf(0, 1), saved.endpoints.map { it.order })
        assertEquals(saved.endpoints.first(), selector.getCanonicalEndpoint(id))
        assertTrue(selector.isForced(id))
        assertEquals(lan.id, selector.getActiveEndpointId(id))
        assertEquals(32L, selector.getLastProbeResults(id).single().latencyMs)
        assertEquals(listOf(playlist), library.getPlaylists(id))
        assertEquals(listOf(song.id), library.getSongs(id).map { it.id })
        assertEquals(metadata, database.libraryCacheDao().getSongMetadata(id, listOf(song.id)).single())

        servers.saveServerConfig(saved.copy(endpoints = saved.endpoints.map { it.copy(baseUrl = it.baseUrl + "/new") }))
        assertTrue(database.libraryCacheDao().getSongMetadata(id, listOf(song.id)).isEmpty())
        assertFalse(selector.isForced(id))
    }

    @Test
    fun localPlaybackBypassesCacheAndRetryClearsRoomWorkFilesAndLegacyCache() = runBlocking<Unit> {
        val servers = repository()
        servers.deleteServerConfig(1L)
        val id = servers.saveServerConfig(config)
        assertEquals(1L, id)
        assertFalse(selector.isRemoved(id))
        val file = folder.newFolder("offline", "audio", "$id").resolve("track 1.wav")
        file.writeBytes(silence(1))
        database.cachedSongDao().upsertCachedSong(downloadedTrack(id, file))
        val item = checkNotNull(downloads.getCachedSong(id, "track")).toCachedMediaItem()
        val song = checkNotNull(item.toPlaybackRequestOrNull()).toSong()
        library.saveSongs(id, listOf(song))
        queue.save(LocalPlayQueueSnapshot(id, listOf(song), song.id, 300, 1))
        val provider = StandaloneDatabaseProvider(app)
        val evictor = ConfigurableLeastRecentlyUsedCacheEvictor(4_194_304L)
        val cacheDir = folder.newFolder("cache")
        val cache = SimpleCache(cacheDir, evictor, provider)
        streams = DefaultStreamCacheRepository(
            Lazy { cache }, evictor, app.playbackPreferencesRepository, remote, NetworkTypeProvider(app), selector,
            app.okHttpClient, StreamCacheWriteCoordinator(), Dispatchers.IO, context,
        )
        val work = WorkManager.getInstance(app)
        val input = PlaylistDownloadWorkInput(id, UUID.randomUUID().toString(), "mix", "Mix", StreamQuality.ORIGINAL, 1, 100, 1)
        val builder = OneTimeWorkRequestBuilder<PlaylistDownloadWorker>().setInitialDelay(1, TimeUnit.DAYS)
            .setInputData(input.toData())
        input.tags().forEach(builder::addTag)
        val request = builder.build()
        try {
            val cached = CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(DefaultDataSource.Factory(app))
            val factory = playbackDataSourceFactory(app, cached) { it }
            withContext(Dispatchers.Main) {
                val player = ExoPlayer.Builder(app).setMediaSourceFactory(DefaultMediaSourceFactory(factory)).build()
                try {
                    player.setMediaItem(item)
                    player.prepare()
                    player.play()
                    withTimeout(10_000) {
                        while (player.playbackState != Player.STATE_ENDED) {
                            player.playerError?.let { throw it }
                            delay(20)
                        }
                    }
                } finally {
                    player.release()
                }
            }
            assertTrue(cache.keys.isEmpty())
            val uri = checkNotNull(item.localConfiguration).uri
            val key = buildStreamCacheKey(id, song.id, StreamQuality.ORIGINAL)
            for (cacheKey in listOf(null, key)) {
                val spec = DataSpec.Builder().setUri(uri).setKey(cacheKey).build()
                DataSourceInputStream(cached.createDataSource(), spec).use { assertEquals(file.length(), it.readBytes().size.toLong()) }
            }
            assertEquals(setOf(uri.toString(), key), cache.keys)
            work.enqueueUniqueWork(PLAYLIST_DOWNLOAD_WORK_NAME, ExistingWorkPolicy.KEEP, request).result.get(5, TimeUnit.SECONDS)
            assertEquals(WorkInfo.State.ENQUEUED, work.getWorkInfoById(request.id).get()?.state)
            val blocker = folder.newFolder("offline", "cover", "$id", "busy").resolve("blocker").apply { writeText("busy") }
            assertTrue(runCatching { servers.deleteServerConfig(id) }.exceptionOrNull() is IOException)
            assertNull(servers.getServerConfig(id))
            assertEquals(listOf(id), dao.pendingDeletions())
            assertEquals(WorkInfo.State.CANCELLED, work.getWorkInfoById(request.id).get()?.state)
            assertFalse(file.exists())
            assertTrue(cache.keys.isEmpty())
            assertEquals(0L, cache.cacheSpace)
            assertNull(queue.get(id))
            assertNull(downloads.getCachedSong(id, song.id))
            assertTrue(library.getSongs(id).isEmpty())
            assertTrue(blocker.delete())
            repository().retryPendingDeletions()
            assertTrue(dao.pendingDeletions().isEmpty())
            assertFalse(blocker.parentFile!!.exists())
        } finally {
            work.cancelWorkById(request.id).result.get(5, TimeUnit.SECONDS)
            streams.release()
            cache.release()
            SimpleCache.delete(cacheDir, provider)
            provider.close()
        }
    }

    private inline fun <reified T> stub(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            throw AssertionError(method.name)
        } as T
}
