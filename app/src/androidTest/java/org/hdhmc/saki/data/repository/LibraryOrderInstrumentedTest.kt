package org.hdhmc.saki.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.hdhmc.saki.data.local.database.SakiDatabase
import org.hdhmc.saki.data.local.entity.CachedSongEntity
import org.hdhmc.saki.domain.model.Album
import org.hdhmc.saki.domain.model.Artist
import org.hdhmc.saki.domain.model.ArtistRef
import org.hdhmc.saki.domain.model.ArtistSection
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.CachedArtistDetail
import org.hdhmc.saki.domain.model.LibraryIndexes
import org.hdhmc.saki.domain.model.Playlist
import org.hdhmc.saki.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryOrderInstrumentedTest {
    @Test
    fun ignoredArticlesSurviveSongArtistMergesAndClearPerServer() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), SakiDatabase::class.java,
        ).build()
        try {
            val dao = database.libraryCacheDao()
            val repository = DefaultLibraryCacheRepository(dao, Moshi.Builder().build(), Dispatchers.IO)
            val artist = ArtistSummary("server", "The Band", null, null, null)
            val indexes = LibraryIndexes(null, "The An", emptyList(), listOf(ArtistSection("B", listOf(artist))))
            repository.saveArtists(1L, indexes)
            repository.saveArtists(2L, indexes.copy(ignoredArticles = "Le La"))
            val track = song(1).copy(artists = listOf(ArtistRef("track", "An Artist")))
            repository.saveSongMetadataPage(1L, listOf(track), cachedAt = 1, startOrder = 0)
            val merged = requireNotNull(repository.getArtists(1L))
            assertEquals("The An", merged.ignoredArticles)
            assertEquals(setOf("server", "track"), merged.sections.flatMap { it.artists }.map { it.id }.toSet())
            repository.clearServer(1L)
            assertNull(dao.getIgnoredArticles(1L))
            assertEquals("Le La", repository.getArtists(2L)?.ignoredArticles)
        } finally {
            database.close()
        }
    }

    @Test
    fun confirmedShrinkDropsOrderNotPlaylistOrDownloadAndRejectsLateSync() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), SakiDatabase::class.java,
        ).build()
        try {
            val dao = database.libraryCacheDao()
            val repository = DefaultLibraryCacheRepository(dao, Moshi.Builder().build(), Dispatchers.IO)
            val songs = List(121) { song(it) }
            repository.saveSongMetadataPage(1L, songs, 1, 0)
            repository.saveSongMetadataPage(2L, songs, 1, 0)
            val refs = songs.subList(100, 120) + songs[101]
            val playlist = Playlist(
                id = "tail", name = "Tail", owner = null, isPublic = null, songCount = refs.size,
                durationSeconds = null, coverArtId = null, created = null, changed = null, songs = refs,
            )
            repository.savePlaylistDetail(1L, playlist)
            val download = songs.last()
            database.cachedSongDao().upsertCachedSong(
                CachedSongEntity(
                    cacheId = "download", serverId = 1, songId = download.id, title = download.title,
                    album = null, albumId = null, artist = null, artistId = null, coverArtId = null,
                    coverArtPath = null, localPath = "local", durationSeconds = null, track = null,
                    discNumber = null, suffix = null, contentType = null, bitRate = null, sampleRate = null,
                    qualityKey = "original", fileSizeBytes = 1, downloadedAt = 1,
                ),
            )
            val refresh = System.currentTimeMillis() + 100L
            repository.saveSongMetadataPage(1L, songs.take(100), refresh, 0, endReached = true)
            repository.pruneSongMetadataBefore(1L, refresh)
            repository.saveSongMetadataPage(1L, songs, refresh - 1, 0)
            repository.saveSongMetadataPage(1L, emptyList(), refresh - 1, 0, endReached = true)
            assertEquals(songs.take(100), repository.getSongsPage(1L, 121, 0, requireContiguous = true))
            assertEquals(refs, repository.getPlaylistDetail(1L, "tail")?.songs)
            assertEquals(Int.MAX_VALUE, dao.getSongMetadata(1L, listOf(download.id)).single().libraryOrder)
            repository.saveSongMetadataPage(1L, emptyList(), refresh + 1, 0, endReached = true)
            repository.saveSongsWindow(1L, emptyList(), refresh + 1, 0)
            repository.pruneSongMetadataBefore(1L, refresh + 1)
            assertTrue(repository.getSongsPage(1L, 121, 0, requireContiguous = true).isEmpty())
            assertEquals(refs, repository.getPlaylistDetail(1L, "tail")?.songs)
            assertEquals(songs, repository.getSongsPage(2L, 121, 0, requireContiguous = true))
        } finally {
            database.close()
        }
    }

    @Test
    fun concurrentDetailRefreshAndFailedMultiBatchPagePreserveCommittedOrder() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(), SakiDatabase::class.java,
        ).build()
        try {
            val repository = DefaultLibraryCacheRepository(
                database.libraryCacheDao(), Moshi.Builder().build(), Dispatchers.IO,
            )
            val songs = List(520) { song(it) }
            repository.saveSongMetadataPage(1L, songs, 1L, 0)
            coroutineScope {
                launch { repository.saveSongMetadataPage(1L, songs.reversed(), 3L, 0) }
                launch { repository.saveSongMetadataPage(1L, songs, 2L, 0) }
                launch {
                    repository.savePlaylistDetail(1L, Playlist(
                        id = "concurrent", name = "Detail", owner = null, isPublic = null,
                        songCount = songs.size, durationSeconds = null, coverArtId = null,
                        created = null, changed = null, songs = songs,
                    ))
                }
            }
            assertEquals(songs.reversed(), repository.getSongsPage(1L, 520, 0, true))
            database.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER fail_page BEFORE INSERT ON cached_song_metadata " +
                    "WHEN NEW.songId = 'song-1501' BEGIN SELECT RAISE(ABORT, 'page rollback'); END",
            )
            val failed = runCatching {
                repository.saveSongMetadataPage(1L, List(510) { song(it + 1_000) }, 4L, 0, endReached = true)
            }
            assertTrue(failed.exceptionOrNull()?.message?.contains("page rollback") == true)
            assertEquals(songs.reversed(), repository.getSongsPage(1L, 520, 0, true))
        } finally {
            database.close()
        }
    }

    @Test
    fun detailUpdatesPreserveLibraryPagesAndStillRefreshMetadata() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            SakiDatabase::class.java,
        ).build()
        try {
            val repository = DefaultLibraryCacheRepository(
                database.libraryCacheDao(), Moshi.Builder().build(), Dispatchers.IO,
            )
            val songs = List(1_000) { song(it) }
            repository.saveSongMetadataPage(1L, songs, cachedAt = 1, startOrder = 0)
            repository.saveSongMetadataPage(2L, songs.reversed(), cachedAt = 1, startOrder = 0)
            repository.saveAlbumDetail(
                1L, Album(
                    id = "album", name = "Album", artist = null, artistId = null, coverArtId = null,
                    songCount = 1, durationSeconds = null, year = null, genre = null, created = null,
                    songs = listOf(songs[1].copy(title = "Updated album track")),
                ),
            )
            repository.saveArtistDetail(
                1L, CachedArtistDetail(
                    artist = Artist("artist", "Artist", null, null, null, emptyList()),
                    songs = listOf(songs[499].copy(title = "Updated artist track")),
                ),
            )
            val playlistSongs = songs.drop(500) + songs[500] + song(1_000)
            repository.savePlaylistDetail(
                1L, Playlist(
                    id = "playlist", name = "Playlist", owner = null, isPublic = null,
                    songCount = playlistSongs.size, durationSeconds = null, coverArtId = null,
                    created = null, changed = null, songs = playlistSongs,
                ),
            )
            repository.saveSongMetadataPage(1L, listOf(songs[0]), cachedAt = 2)
            assertEquals(playlistSongs, repository.getPlaylistDetail(1L, "playlist")?.songs)
            val first = repository.getSongsPage(1L, 500, 0)
            assertEquals(songs.take(500).map { it.id }, first.map { it.id })
            assertEquals("Updated album track", first[1].title)
            assertEquals("Updated artist track", first.last().title)
            assertEquals(songs.drop(500), repository.getSongsPage(1L, 500, 500))
            assertEquals(emptyList<Song>(), repository.getSongsPage(1L, 500, 1_000))
            assertEquals(songs.reversed(), repository.getSongsPage(2L, 1_000, 0))
            repository.saveSongMetadataPage(1L, songs.take(2).reversed(), cachedAt = 3, startOrder = 0)
            assertEquals(songs.take(2).reversed(), repository.getSongsPage(1L, 2, 0))

            // Replace an occupied range and move one song from a later page, leaving a hole.
            val refreshed = listOf(song(1_001), songs[5])
            repository.saveSongMetadataPage(1L, refreshed, cachedAt = 4, startOrder = 2)
            assertEquals(
                refreshed + songs[4],
                repository.getSongsPage(1L, 6, 2, requireContiguous = true),
            )
            assertEquals(emptyList<Song>(), repository.getSongsPage(1L, 2, 5, requireContiguous = true))
            val tail = repository.getSongsPage(1L, 994, 6, requireContiguous = true)
            assertEquals(songs.drop(6).map { it.id }, tail.map { it.id })
            assertEquals("Updated artist track", tail[499 - 6].title)
            assertEquals(songs.reversed(), repository.getSongsPage(2L, 1_000, 0, requireContiguous = true))
        } finally {
            database.close()
        }
    }

    private fun song(index: Int) = Song(
        id = "song-$index", parentId = null, title = "Title $index", album = null, albumId = null,
        artist = null, artistId = null, coverArtId = null, durationSeconds = null, track = null,
        discNumber = null, year = null, genre = null, bitRate = null, sampleRate = null,
        suffix = null, contentType = null, sizeBytes = null, path = null, created = null,
    )
}
