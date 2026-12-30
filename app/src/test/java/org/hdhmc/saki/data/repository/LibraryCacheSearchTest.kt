package org.hdhmc.saki.data.repository

import com.squareup.moshi.Moshi
import java.lang.reflect.Proxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.hdhmc.saki.data.local.dao.LibraryCacheDao
import org.hdhmc.saki.data.local.entity.CachedAlbumEntity
import org.hdhmc.saki.data.local.entity.CachedArtistEntity
import org.hdhmc.saki.data.local.entity.CachedSongMetadataEntity
import org.hdhmc.saki.presentation.SearchScope
import org.hdhmc.saki.presentation.parseSearchQuery
import org.hdhmc.saki.presentation.searchCached
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryCacheSearchTest {
    @Test
    fun `cached search only queries selected tables and uses the scoped limits`() = runTest {
        val calls = mutableSetOf<String>()
        val dao = Proxy.newProxyInstance(
            LibraryCacheDao::class.java.classLoader,
            arrayOf(LibraryCacheDao::class.java),
        ) { _, method, args ->
            assertEquals(42L, args[0])
            assertEquals("%blue%", args[1])
            calls += method.name
            List(args[2] as Int) { index ->
                when (method.name) {
                    "searchArtists" -> CachedArtistEntity(42, "artist-$index", "blue", "B", null, null, null, 0)
                    "searchAlbums" -> CachedAlbumEntity(
                        serverId = 42, albumId = "album-$index", listType = "newest", name = "blue",
                        artist = null, artistId = null, artistsJson = null, coverArtId = null, songCount = null,
                        durationSeconds = null, year = null, genre = null, created = null, sortOrder = index, cachedAt = 0,
                    )
                    "searchSongMetadata" -> CachedSongMetadataEntity(
                        serverId = 42, songId = "song-$index", parentId = null, title = "blue", album = null,
                        albumId = null, artist = null, artistId = null, artistsJson = null, coverArtId = null,
                        durationSeconds = null, track = null, discNumber = null, year = null, genre = null,
                        bitRate = null, sampleRate = null, suffix = null, contentType = null, sizeBytes = null,
                        path = null, created = null, cachedAt = 0, libraryOrder = index,
                    )
                    else -> error("Unexpected DAO call: ${method.name}")
                }
            }
        } as LibraryCacheDao
        val repository = DefaultLibraryCacheRepository(dao, Moshi.Builder().build(), Dispatchers.Unconfined)

        suspend fun checkSearch(input: String, chip: SearchScope, artists: Int, albums: Int, songs: Int) {
            calls.clear()
            val result = repository.searchCached(42, parseSearchQuery(input, chip))
            assertEquals(artists, result.artists.size)
            assertEquals(albums, result.albums.size)
            assertEquals(songs, result.songs.size)
            assertEquals(artists > 0, "searchArtists" in calls)
            assertEquals(albums > 0, "searchAlbums" in calls)
            assertEquals(songs > 0, "searchSongMetadata" in calls)
        }

        checkSearch("blue", SearchScope.ALL, 8, 10, 20)
        checkSearch("blue", SearchScope.ARTISTS, 20, 0, 0)
        checkSearch("blue", SearchScope.ALBUMS, 0, 20, 0)
        checkSearch("blue", SearchScope.SONGS, 0, 0, 40)
        checkSearch(" SONG: blue ", SearchScope.ARTISTS, 0, 0, 40)
    }
}
