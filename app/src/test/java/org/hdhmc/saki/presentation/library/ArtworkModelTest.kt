package org.hdhmc.saki.presentation.library

import java.io.File
import kotlinx.coroutines.runBlocking
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.ServerEndpoint
import org.hdhmc.saki.domain.model.StreamQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkModelTest {
    private val server = ServerConfig(
        name = "Home", username = "user", password = "test",
        endpoints = listOf(ServerEndpoint(label = "Home", baseUrl = "https://example.invalid/")),
    )
    private val cached = CachedSong(
        cacheId = "1:track", serverId = 1, songId = "track", title = "Track", album = null, albumId = null,
        artist = null, artistId = null, coverArtId = "art", coverArtPath = "missing/cover.jpg", localPath = "track.mp3",
        durationSeconds = 20, track = 1, discNumber = 1, suffix = "mp3", contentType = null, bitRateKbps = 320,
        sampleRate = null, quality = StreamQuality.KBPS_320, fileSizeBytes = 1024, downloadedAt = 1,
    )

    @Test
    fun compositionSelectsEvenAMissingFileWithoutRequiringExistence() {
        assertEquals(File("missing/cover.jpg"), resolveArtworkModel(server, "art", cached))
        val remote = resolveArtworkModel(server, "art", cached.copy(coverArtPath = " "))
        assertTrue(remote is String && remote.contains("getCoverArt.view?id=art"))
        assertEquals(remote, resolveArtworkModel(server, "art", null))
        assertNull(resolveArtworkModel(null, "art", null))
    }

    @Test
    fun existenceCheckRunsOffTheCallerAndFallsBackOnlyForMissingFiles() = runBlocking {
        val caller = Thread.currentThread()
        var present = true
        val file = object : File("cover.jpg") {
            override fun exists(): Boolean {
                assertNotSame(caller, Thread.currentThread())
                return present
            }
        }
        assertSame(file, verifyArtworkFile(file) { error("Unexpected remote request") })
        present = false
        assertEquals("remote", verifyArtworkFile(file) { "remote" })
        assertNull(verifyArtworkFile(file) { null })
    }

    @Test
    fun pendingArtworkStaysDistinctFromNullAndVerificationDetectsSamePathRestoration() = runBlocking {
        assertNotNull(PendingArtwork)
        assertNotSame(null, PendingArtwork)
        var present = false
        val file = object : File("reused/cover.jpg") {
            override fun exists(): Boolean = present
        }
        assertEquals("remote", verifyArtworkFile(file) { "remote" })
        present = true
        assertSame(file, verifyArtworkFile(file) { error("Unexpected remote request") })
    }
}
