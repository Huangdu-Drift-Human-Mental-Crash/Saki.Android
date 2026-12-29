package org.hdhmc.saki.domain.repository

import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.Album
import org.hdhmc.saki.domain.model.AlbumSummary
import org.hdhmc.saki.domain.model.CachedArtistDetail
import org.hdhmc.saki.domain.model.LibraryIndexes
import org.hdhmc.saki.domain.model.Playlist
import org.hdhmc.saki.domain.model.PlaylistSummary
import org.hdhmc.saki.domain.model.SearchResults
import org.hdhmc.saki.domain.model.Song

private var lastLibraryRefresh = 0L

@Synchronized
internal fun nextLibraryRefreshTime(): Long {
    lastLibraryRefresh = maxOf(System.currentTimeMillis(), lastLibraryRefresh + 1)
    return lastLibraryRefresh
}

interface LibraryCacheRepository {
    suspend fun clearServer(serverId: Long)
    suspend fun getArtists(serverId: Long, hideMergedArtists: Boolean = false): LibraryIndexes?
    suspend fun saveArtists(serverId: Long, indexes: LibraryIndexes)
    suspend fun getAlbums(serverId: Long, type: AlbumListType): List<AlbumSummary>
    suspend fun saveAlbums(serverId: Long, type: AlbumListType, albums: List<AlbumSummary>)
    suspend fun getPlaylists(serverId: Long): List<PlaylistSummary>
    suspend fun savePlaylists(serverId: Long, playlists: List<PlaylistSummary>)
    suspend fun getCachedPlaylistDetailIds(serverId: Long, playlistIds: List<String>): Set<String>
    suspend fun getSongs(serverId: Long): List<Song>
    suspend fun getSongsPage(
        serverId: Long,
        limit: Int,
        offset: Int,
        requireContiguous: Boolean = false,
    ): List<Song>
    suspend fun saveSongs(serverId: Long, songs: List<Song>)
    suspend fun saveSongsWindow(serverId: Long, songs: List<Song>, cachedAt: Long, startOrder: Int? = null)
    suspend fun saveSongMetadataPage(
        serverId: Long,
        songs: List<Song>,
        cachedAt: Long,
        startOrder: Int? = null,
        endReached: Boolean = false,
    )
    suspend fun pruneSongMetadataBefore(serverId: Long, cachedAt: Long)
    suspend fun searchCached(
        serverId: Long,
        query: String,
        artistCount: Int,
        albumCount: Int,
        songCount: Int,
    ): SearchResults
    suspend fun getArtistDetail(serverId: Long, artistId: String): CachedArtistDetail?
    suspend fun saveArtistDetail(serverId: Long, detail: CachedArtistDetail)
    suspend fun getAlbumDetail(serverId: Long, albumId: String): Album?
    suspend fun saveAlbumDetail(serverId: Long, album: Album)
    suspend fun getPlaylistDetail(serverId: Long, playlistId: String): Playlist?
    suspend fun savePlaylistDetail(serverId: Long, playlist: Playlist)
}
