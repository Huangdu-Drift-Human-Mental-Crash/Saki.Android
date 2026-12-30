package org.hdhmc.saki.data.repository

import android.content.ContextWrapper
import java.io.File
import java.lang.reflect.Proxy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.hdhmc.saki.data.download.CancellableBinaryDownloader
import org.hdhmc.saki.data.local.dao.CachedSongDao
import org.hdhmc.saki.data.local.dao.ServerConfigDao
import org.hdhmc.saki.data.local.entity.CachedSongEntity
import org.hdhmc.saki.domain.model.AuthenticatedUrlCandidate
import org.hdhmc.saki.domain.model.DownloadRemovalTarget
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.model.SubsonicDownloadRequest
import org.hdhmc.saki.domain.repository.SubsonicRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadRemovalTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `confirmation waiting behind a quality upgrade cannot delete the replacement`() = runBlocking {
        val file = folder.newFile().apply { writeText("old") }
        val original = CachedSongEntity(
            cacheId = "legacy-id", serverId = 1, songId = "song", title = "Track", album = null,
            albumId = null, artist = null, artistId = null, coverArtId = null, coverArtPath = null,
            localPath = file.path, durationSeconds = null, track = null, discNumber = null, suffix = "mp3",
            contentType = null, bitRate = 320, sampleRate = null, qualityKey = "320", fileSizeBytes = file.length(),
            downloadedAt = System.currentTimeMillis() + 60_000,
        )
        var row: CachedSongEntity? = original
        val songs = object : CachedSongDao by stub<CachedSongDao>() {
            override suspend fun getCachedSong(serverId: Long, songId: String) = row
            override suspend fun getCachedSongsForServer(serverId: Long) = listOfNotNull(row?.takeIf { it.serverId == serverId })
            override suspend fun getCachedSongById(cacheId: String) = row?.takeIf { it.cacheId == cacheId }
            override suspend fun upsertCachedSong(song: CachedSongEntity) { row = song }
            override suspend fun deleteCachedSong(cacheId: String) {
                assertEquals(cacheId, row?.cacheId)
                row = null
            }
        }
        val servers = object : ServerConfigDao by stub<ServerConfigDao>() {
            override suspend fun serverExists(serverId: Long) = true
        }
        val context = object : ContextWrapper(null) {
            override fun getFilesDir(): File = folder.root
        }
        val request = CompletableDeferred<SubsonicDownloadRequest>()
        val remote = object : SubsonicRepository by stub<SubsonicRepository>() {
            override suspend fun buildDownloadRequest(serverId: Long, songId: String) = request.await()
        }
        val repository = DefaultCachedSongRepository(
            context, songs, stub(), servers, CancellableBinaryDownloader(OkHttpClient()), stub(), remote,
            Dispatchers.Unconfined,
        )
        val track = Song(
            id = "song", parentId = null, title = "Track", album = null, albumId = null, artist = null,
            artistId = null, coverArtId = null, durationSeconds = null, track = null, discNumber = null,
            year = null, genre = null, bitRate = null, sampleRate = null, suffix = "mp3", contentType = null,
            sizeBytes = null, path = null, created = null,
        )
        val target = DownloadRemovalTarget(original.cacheId, original.downloadedAt)
        MockWebServer().use { backend ->
            backend.enqueue(MockResponse().setBody("replacement"))
            val upgrade = async(start = CoroutineStart.UNDISPATCHED) {
                repository.cacheSong(1, track, StreamQuality.ORIGINAL)
            }
            val deletion = async(start = CoroutineStart.UNDISPATCHED) { repository.deleteCachedSong(target) }
            val clearAll = async(start = CoroutineStart.UNDISPATCHED) { repository.clearCachedSongs(1, setOf(target)) }
            assertFalse(deletion.isCompleted)
            assertFalse(clearAll.isCompleted)
            val url = backend.url("/download").toString()
            val candidate = AuthenticatedUrlCandidate(ServerEndpoint(label = "", baseUrl = url), url)
            request.complete(SubsonicDownloadRequest(track.id, listOf(candidate)))
            val replacement = upgrade.await()
            assertFalse(deletion.await())
            assertEquals(0, clearAll.await())
            assertEquals(original.cacheId, replacement.cacheId)
            assertTrue(replacement.downloadedAt > original.downloadedAt)
            assertFalse(target.matches(replacement))
            assertEquals(replacement.downloadedAt, row?.downloadedAt)
            assertTrue(File(replacement.localPath).exists())
            val current = DownloadRemovalTarget(replacement)
            assertFalse(current.matches(replacement.copy(cacheId = "other")))
            assertTrue(repository.deleteCachedSong(current))
            assertFalse(File(replacement.localPath).exists())
            assertFalse(repository.deleteCachedSong(current))
        }
    }

    private inline fun <reified Value> stub(): Value =
        Proxy.newProxyInstance(Value::class.java.classLoader, arrayOf(Value::class.java)) { _, method, _ ->
            throw AssertionError(method.name)
        } as Value
}
