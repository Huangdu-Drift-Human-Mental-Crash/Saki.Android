package org.hdhmc.saki.data.repository

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import org.hdhmc.saki.data.local.dao.LibraryCacheDao
import org.hdhmc.saki.data.local.entity.CachedAlbumDetailEntity
import org.hdhmc.saki.data.local.entity.CachedAlbumDetailSongEntity
import org.hdhmc.saki.data.local.entity.CachedAlbumEntity
import org.hdhmc.saki.data.local.entity.CachedArtistDetailAlbumEntity
import org.hdhmc.saki.data.local.entity.CachedArtistDetailEntity
import org.hdhmc.saki.data.local.entity.CachedArtistDetailSongEntity
import org.hdhmc.saki.data.local.entity.CachedArtistEntity
import org.hdhmc.saki.data.local.entity.CachedArtistIndexEntity
import org.hdhmc.saki.data.local.entity.CachedArtistShortcutEntity
import org.hdhmc.saki.data.local.entity.CachedLibrarySongEntity
import org.hdhmc.saki.data.local.entity.CachedPlaylistDetailEntity
import org.hdhmc.saki.data.local.entity.CachedPlaylistDetailSongEntity
import org.hdhmc.saki.data.local.entity.CachedPlaylistEntity
import org.hdhmc.saki.data.local.entity.CachedSongMetadataEntity
import org.hdhmc.saki.data.local.entity.CachedSongArtistEntity
import org.hdhmc.saki.data.local.entity.CachedSongArtistSummary
import org.hdhmc.saki.di.IoDispatcher
import org.hdhmc.saki.domain.model.Album
import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.AlbumSummary
import org.hdhmc.saki.domain.model.Artist
import org.hdhmc.saki.domain.model.ArtistRef
import org.hdhmc.saki.domain.model.ArtistSection
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.belongsToArtist
import org.hdhmc.saki.domain.model.belongsToArtistInAlbum
import org.hdhmc.saki.domain.model.CachedArtistDetail
import org.hdhmc.saki.domain.model.LibraryIndexes
import org.hdhmc.saki.domain.model.Playlist
import org.hdhmc.saki.domain.model.PlaylistSummary
import org.hdhmc.saki.domain.model.SearchResults
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.visibleDetailAlbums
import org.hdhmc.saki.domain.model.withVisibleDetailAlbums
import org.hdhmc.saki.domain.model.withoutUnknownAlbumPlaceholders
import org.hdhmc.saki.domain.repository.LibraryCacheRepository
import org.hdhmc.saki.domain.repository.nextLibraryRefreshTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultLibraryCacheRepository @Inject constructor(
    private val dao: LibraryCacheDao,
    moshi: Moshi,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : LibraryCacheRepository {
    private val orderWrites = LibraryOrderWrites()

    override suspend fun clearServer(serverId: Long): Unit = withContext(ioDispatcher) {
        orderWrites.write(serverId, nextLibraryRefreshTime()) { dao.clearServer(serverId) }
    }

    private val artistRefsAdapter: JsonAdapter<List<CachedArtistRefJsonDto>> =
        moshi.adapter(Types.newParameterizedType(List::class.java, CachedArtistRefJsonDto::class.java))

    override suspend fun getArtists(serverId: Long, hideMergedArtists: Boolean): LibraryIndexes? = withContext(ioDispatcher) {
        val entities = dao.getArtists(serverId)
        val shortcutEntities = dao.getArtistShortcuts(serverId)
        val songArtistSummaries = dao.getSongArtistSummaries(serverId)
        val ignoredArticles = dao.getIgnoredArticles(serverId)
        if (entities.isEmpty() && shortcutEntities.isEmpty() && songArtistSummaries.isEmpty() && ignoredArticles == null) {
            return@withContext null
        }
        val detailAlbumsByArtistId = dao.getAllArtistDetailAlbums(serverId)
            .groupBy { it.artistId }
            .mapValues { (_, albums) -> albums.map { it.toDomain() } }
        val derivedAlbumIdsByArtistId = dao.getArtistAlbumRefsFromSongs(serverId)
            .groupBy({ it.artistId }, { it.albumId })
            .mapValues { (_, albumIds) -> albumIds.toSet() }
        val claimedArtistIds = songArtistSummaries.map { it.artistId }.toSet()
        // A server-index artist that no track credits, yet that still claims albums, is a
        // server-side composite/variant "album artist" (e.g. "A/B", or a spelling variant like
        // "安田 レイ" vs "安田レイ"). Its albums stay reachable through the artists the tracks
        // actually credit (see the relationship-based album derivation above), so hiding it only
        // removes the duplicate. Relationship-only: no name parsing, so it is agnostic to whatever
        // separators the server is configured with. Decided purely from list-level data so the
        // result is identical before and after opening the artist. Disabled when there are no song
        // relationships at all, since composites are then indistinguishable from real artists.
        val isMergedArtist: (String, Int?) -> Boolean = { artistId, albumCount ->
            hideMergedArtists &&
                claimedArtistIds.isNotEmpty() &&
                artistId !in claimedArtistIds &&
                (albumCount ?: 0) > 0
        }
        val artists = mergeArtistSummaries(
            serverArtists = entities.map { it.toDomain() },
            songArtists = songArtistSummaries.map { it.toDomain() },
        ).map { artist ->
            artist.withDetailAlbumCount(
                albums = detailAlbumsByArtistId[artist.id].orEmpty(),
                derivedAlbumIds = derivedAlbumIdsByArtistId[artist.id].orEmpty(),
            )
        }.filterNot { artist -> isMergedArtist(artist.id, artist.albumCount) }
        // Apply the same predicate to the shortcuts row so hidden artists can't reappear there.
        val shortcuts = shortcutEntities.map { it.toDomain() }
            .filterNot { artist -> isMergedArtist(artist.id, artist.albumCount) }
        LibraryIndexes(
            lastModified = null,
            ignoredArticles = ignoredArticles,
            shortcuts = shortcuts,
            sections = listOf(ArtistSection(name = "#", artists = artists)),
        )
    }

    override suspend fun saveArtists(serverId: Long, indexes: LibraryIndexes) = withContext(ioDispatcher) {
        val cachedAt = System.currentTimeMillis()
        val entities = indexes.sections.flatMap { section ->
            section.artists.map { artist ->
                CachedArtistEntity(
                    serverId = serverId,
                    artistId = artist.id,
                    name = artist.name,
                    sectionName = section.name,
                    albumCount = artist.albumCount,
                    coverArtId = artist.coverArtId,
                    artistImageUrl = artist.artistImageUrl,
                    cachedAt = cachedAt,
                )
            }
        }
        val shortcuts = indexes.shortcuts.mapIndexed { index, artist ->
            CachedArtistShortcutEntity(
                serverId = serverId,
                artistId = artist.id,
                name = artist.name,
                albumCount = artist.albumCount,
                coverArtId = artist.coverArtId,
                artistImageUrl = artist.artistImageUrl,
                sortOrder = index,
                cachedAt = cachedAt,
            )
        }
        dao.replaceArtists(CachedArtistIndexEntity(serverId, indexes.ignoredArticles), entities, shortcuts)
    }

    override suspend fun getAlbums(serverId: Long, type: AlbumListType): List<AlbumSummary> = withContext(ioDispatcher) {
        dao.getAlbums(serverId, type.apiValue)
            .map { it.toDomain() }
            .withoutUnknownAlbumPlaceholders()
    }

    override suspend fun saveAlbums(serverId: Long, type: AlbumListType, albums: List<AlbumSummary>) = withContext(ioDispatcher) {
        val cachedAt = System.currentTimeMillis()
        val entities = albums.withoutUnknownAlbumPlaceholders().mapIndexed { index, album ->
            CachedAlbumEntity(
                serverId = serverId,
                albumId = album.id,
                listType = type.apiValue,
                name = album.name,
                artist = album.artist,
                artistId = album.artistId,
                artistsJson = album.artists.toArtistRefsJson(),
                coverArtId = album.coverArtId,
                songCount = album.songCount,
                durationSeconds = album.durationSeconds,
                year = album.year,
                genre = album.genre,
                created = album.created,
                sortOrder = index,
                cachedAt = cachedAt,
            )
        }
        dao.replaceAlbums(serverId, type.apiValue, entities)
    }

    override suspend fun getPlaylists(serverId: Long): List<PlaylistSummary> = withContext(ioDispatcher) {
        dao.getPlaylists(serverId).map { it.toDomain() }
    }

    override suspend fun savePlaylists(serverId: Long, playlists: List<PlaylistSummary>) = withContext(ioDispatcher) {
        val cachedAt = System.currentTimeMillis()
        val entities = playlists.map { playlist ->
            CachedPlaylistEntity(
                serverId = serverId,
                playlistId = playlist.id,
                name = playlist.name,
                owner = playlist.owner,
                isPublic = playlist.isPublic,
                songCount = playlist.songCount,
                durationSeconds = playlist.durationSeconds,
                coverArtId = playlist.coverArtId,
                created = playlist.created,
                changed = playlist.changed,
                cachedAt = cachedAt,
            )
        }
        dao.replacePlaylists(serverId, entities)
    }

    override suspend fun getCachedPlaylistDetailIds(
        serverId: Long,
        playlistIds: List<String>,
    ): Set<String> = withContext(ioDispatcher) {
        if (playlistIds.isEmpty()) return@withContext emptySet()
        playlistIds.distinct()
            .chunked(IN_CLAUSE_QUERY_CHUNK_SIZE)
            .flatMap { chunk -> dao.getCachedPlaylistDetailIds(serverId, chunk) }
            .toSet()
    }

    override suspend fun getSongs(serverId: Long): List<Song> = withContext(ioDispatcher) {
        dao.getSongs(serverId).map { it.toDomain() }
    }

    override suspend fun getSongsPage(
        serverId: Long,
        limit: Int,
        offset: Int,
        requireContiguous: Boolean,
    ): List<Song> = withContext(ioDispatcher) {
        val safeLimit = limit.coerceAtLeast(0)
        val safeOffset = offset.coerceAtLeast(0)
        if (safeLimit == 0) return@withContext emptyList()
        val safeEnd = safeOffset.toLong()
            .plus(safeLimit)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()

        val orderedPage = dao.getSongMetadataPageByLibraryOrder(
            serverId = serverId,
            startOrder = safeOffset,
            endOrder = safeEnd,
        )
        if (requireContiguous) {
            // Playback assigns absolute indices to adjacent items. Stop at the first
            // gap or duplicate rather than shifting the rest of the window.
            val prefix = ArrayList<Song>(orderedPage.size)
            for ((index, row) in orderedPage.withIndex()) {
                if (row.libraryOrder != safeOffset + index ||
                    orderedPage.getOrNull(index + 1)?.libraryOrder == row.libraryOrder
                ) break
                prefix += row.toDomain()
            }
            return@withContext prefix
        }
        if (orderedPage.isNotEmpty() || dao.hasOrderedSongMetadata(serverId, LIBRARY_ORDER_UNSET)) {
            return@withContext orderedPage.map { it.toDomain() }
        }

        dao.getSongMetadataPage(
            serverId = serverId,
            limit = safeLimit,
            offset = safeOffset,
        ).map { it.toDomain() }
    }

    override suspend fun saveSongs(serverId: Long, songs: List<Song>) = withContext(ioDispatcher) {
        val cachedAt = nextLibraryRefreshTime()
        orderWrites.write(serverId, cachedAt) {
            replaceLibrarySongs(serverId, songs, cachedAt)
            dao.pruneUnreferencedSongMetadata(serverId)
            dao.pruneOrphanedSongArtists(serverId)
            saveSongMetadataPageInternal(serverId, songs, cachedAt, startOrder = 0, endReached = true)
        }
    }

    override suspend fun saveSongsWindow(
        serverId: Long,
        songs: List<Song>,
        cachedAt: Long,
        startOrder: Int?,
    ): Unit = withContext(ioDispatcher) {
        orderWrites.write(serverId, cachedAt, startOrder ?: 0, (startOrder ?: 0) + songs.size) {
            replaceLibrarySongs(serverId, songs, cachedAt)
            saveSongMetadataPageInternal(serverId, songs, cachedAt, startOrder)
        }
    }

    override suspend fun saveSongMetadataPage(
        serverId: Long,
        songs: List<Song>,
        cachedAt: Long,
        startOrder: Int?,
        endReached: Boolean,
    ): Unit = withContext(ioDispatcher) {
        if (startOrder == null) {
            saveSongMetadataPageInternal(serverId, songs, cachedAt, null)
        } else if (songs.isNotEmpty() || endReached) {
            val end = if (endReached) Int.MAX_VALUE else startOrder + songs.size
            orderWrites.write(serverId, cachedAt, startOrder, end) {
                saveSongMetadataPageInternal(serverId, songs, cachedAt, startOrder, endReached)
            }
        }
    }

    override suspend fun pruneSongMetadataBefore(
        serverId: Long,
        cachedAt: Long,
    ): Unit = withContext(ioDispatcher) {
        orderWrites.write(serverId, cachedAt) {
            dao.pruneSongMetadataBefore(serverId, cachedAt)
            dao.pruneOrphanedSongArtists(serverId)
        }
    }

    override suspend fun searchCached(
        serverId: Long,
        query: String,
        artistCount: Int,
        albumCount: Int,
        songCount: Int,
    ): SearchResults = withContext(ioDispatcher) {
        val queryPattern = "%${query.trim()}%"
        SearchResults(
            artists = if (artistCount > 0) {
                dao.searchArtists(serverId, queryPattern, artistCount).map { it.toDomain() }
            } else {
                emptyList()
            },
            albums = if (albumCount > 0) {
                dao.searchAlbums(serverId, queryPattern, albumCount * SEARCH_DUPLICATE_BUFFER_MULTIPLIER)
                    .map { it.toDomain() }
                    .distinctBy(AlbumSummary::id)
                    .take(albumCount)
            } else {
                emptyList()
            },
            songs = if (songCount > 0) {
                dao.searchSongMetadata(serverId, queryPattern, songCount).map { it.toDomain() }
            } else {
                emptyList()
            },
        )
    }

    override suspend fun getArtistDetail(
        serverId: Long,
        artistId: String,
    ): CachedArtistDetail? = withContext(ioDispatcher) {
        val detail = dao.getArtistDetail(serverId, artistId)
        if (detail != null) {
            val rawAlbums = dao.getArtistDetailAlbums(serverId, artistId).map { it.toDomain() }
            val topSongRefs = dao.getArtistDetailSongs(serverId, artistId)
            val topSongs = resolveSongs(serverId, topSongRefs.map { it.songId })
            val relationshipSongs = resolveSongsByArtistId(serverId, artistId)
            // Albums attributed to this artist via the server's artist detail (rawAlbums) are
            // unioned with albums derived from the artist's related songs. This surfaces albums
            // the server credits to a combined/composite artist while crediting tracks to the
            // split artists — without parsing any names.
            val cachedAlbumsByArtist = dao.getAlbumSummariesByArtistId(serverId, artistId).map { it.toDomain() }
            val derivedAlbums = inferAlbumSummariesFromSongs(relationshipSongs)
            val allAlbums = (rawAlbums + cachedAlbumsByArtist + derivedAlbums).distinctBy(AlbumSummary::id)
            val songArtistSummary = dao.getSongArtistSummaries(serverId)
                .firstOrNull { it.artistId == artistId }
            val artist = detail.toDomain(allAlbums).let { cachedArtist ->
                songArtistSummary?.let { summary ->
                    cachedArtist.copy(
                        name = summary.name,
                        coverArtId = cachedArtist.coverArtId ?: summary.coverArtId,
                        albumCount = cachedArtist.albumCount ?: summary.albumCount.takeIf { it > 0 },
                    )
                } ?: cachedArtist
            }.withVisibleDetailAlbums()
            val albumsById = allAlbums.associateBy(AlbumSummary::id)
            val filteredTopSongs = topSongs.filter { song ->
                val album = song.albumId?.let(albumsById::get)
                if (album != null) {
                    song.belongsToArtistInAlbum(artist, album)
                } else {
                    song.belongsToArtist(artist)
                }
            }
            return@withContext CachedArtistDetail(
                artist = artist,
                songs = mergeSongs(filteredTopSongs, relationshipSongs),
                songsAreTopSongs = relationshipSongs.isEmpty(),
            )
        }
        getInferredArtistDetail(serverId, artistId)
    }

    override suspend fun saveArtistDetail(
        serverId: Long,
        detail: CachedArtistDetail,
    ): Unit = withContext(ioDispatcher) {
        val cachedAt = System.currentTimeMillis()
        dao.replaceArtistDetail(
            detail = detail.artist.toEntity(serverId, cachedAt),
            albums = detail.artist.albums.mapIndexed { index, album ->
                album.toArtistDetailAlbumEntity(serverId, detail.artist.id, index)
            },
            topSongs = detail.songs.mapIndexed { index, song ->
                CachedArtistDetailSongEntity(
                    serverId = serverId,
                    artistId = detail.artist.id,
                    songId = song.id,
                    sortOrder = index,
                )
            },
            songMetadata = detail.songs.map { song -> song.toMetadataEntity(serverId, cachedAt) },
        )
        replaceSongArtists(serverId, detail.songs)
    }

    override suspend fun getAlbumDetail(
        serverId: Long,
        albumId: String,
    ): Album? = withContext(ioDispatcher) {
        val detail = dao.getAlbumDetail(serverId, albumId)
        if (detail != null) {
            val songRefs = dao.getAlbumDetailSongs(serverId, albumId)
            return@withContext detail.toDomain(resolveSongs(serverId, songRefs.map { it.songId }))
        }
        getInferredAlbumDetail(serverId, albumId)
    }

    override suspend fun saveAlbumDetail(
        serverId: Long,
        album: Album,
    ): Unit = withContext(ioDispatcher) {
        val cachedAt = System.currentTimeMillis()
        dao.replaceAlbumDetail(
            detail = album.toEntity(serverId, cachedAt),
            songs = album.songs.mapIndexed { index, song ->
                CachedAlbumDetailSongEntity(
                    serverId = serverId,
                    albumId = album.id,
                    songId = song.id,
                    sortOrder = index,
                )
            },
            songMetadata = album.songs.map { song -> song.toMetadataEntity(serverId, cachedAt) },
        )
        replaceSongArtists(serverId, album.songs)
    }

    override suspend fun getPlaylistDetail(
        serverId: Long,
        playlistId: String,
    ): Playlist? = withContext(ioDispatcher) {
        val detail = dao.getPlaylistDetail(serverId, playlistId) ?: return@withContext null
        val songRefs = dao.getPlaylistDetailSongs(serverId, playlistId)
        detail.toDomain(resolveSongs(serverId, songRefs.map { it.songId }))
    }

    override suspend fun savePlaylistDetail(
        serverId: Long,
        playlist: Playlist,
    ): Unit = withContext(ioDispatcher) {
        val cachedAt = System.currentTimeMillis()
        dao.replacePlaylistDetail(
            detail = playlist.toEntity(serverId, cachedAt),
            songs = playlist.songs.mapIndexed { index, song ->
                CachedPlaylistDetailSongEntity(
                    serverId = serverId,
                    playlistId = playlist.id,
                    songId = song.id,
                    sortOrder = index,
                )
            },
            songMetadata = playlist.songs.map { song -> song.toMetadataEntity(serverId, cachedAt) },
        )
        replaceSongArtists(serverId, playlist.songs)
    }

    private fun CachedArtistEntity.toDomain() = ArtistSummary(
        id = artistId,
        name = name,
        albumCount = albumCount,
        coverArtId = coverArtId,
        artistImageUrl = artistImageUrl,
    )

    private fun CachedArtistShortcutEntity.toDomain() = ArtistSummary(
        id = artistId,
        name = name,
        albumCount = albumCount,
        coverArtId = coverArtId,
        artistImageUrl = artistImageUrl,
    )

    private fun CachedSongArtistSummary.toDomain() = ArtistSummary(
        id = artistId,
        name = name,
        albumCount = albumCount,
        coverArtId = coverArtId,
        artistImageUrl = null,
    )

    private fun mergeArtistSummaries(
        serverArtists: List<ArtistSummary>,
        songArtists: List<ArtistSummary>,
    ): List<ArtistSummary> {
        // Keep the server artist index as authoritative; song-derived summaries only fill artists
        // that are absent from getArtists/getIndexes.
        return (serverArtists + songArtists)
            .distinctBy(ArtistSummary::id)
            .sortedBy { it.name.lowercase() }
    }

    private fun ArtistSummary.withDetailAlbumCount(
        albums: List<AlbumSummary>,
        derivedAlbumIds: Set<String>,
    ): ArtistSummary {
        val artistWithDetailAlbums = Artist(
            id = id,
            name = name,
            coverArtId = coverArtId,
            artistImageUrl = artistImageUrl,
            albumCount = albumCount,
            albums = albums,
        )
        val allDetailAlbumIds = albums.map(AlbumSummary::id).toSet()
        val visibleDetailAlbumIds = if (albums.isEmpty()) {
            emptySet()
        } else {
            artistWithDetailAlbums.visibleDetailAlbums().map(AlbumSummary::id).toSet()
        }
        // Mirror what the detail page shows: visible detail albums, plus relationship-derived
        // albums that are entirely absent from the detail set. Derived ids are NOT allowed to
        // re-introduce albums the detail already filtered out (e.g. "unknown album" placeholders),
        // which is what previously made the list count exceed the detail count.
        val knownAlbumIds = visibleDetailAlbumIds + (derivedAlbumIds - allDetailAlbumIds)
        return if (knownAlbumIds.isNotEmpty()) copy(albumCount = knownAlbumIds.size) else this
    }

    private fun CachedAlbumEntity.toDomain() = AlbumSummary(
        id = albumId,
        name = name,
        artist = artist,
        artistId = artistId,
        artists = artistsJson.toArtistRefs(),
        coverArtId = coverArtId,
        songCount = songCount,
        durationSeconds = durationSeconds,
        year = year,
        genre = genre,
        created = created,
    )

    private fun CachedPlaylistEntity.toDomain() = PlaylistSummary(
        id = playlistId,
        name = name,
        owner = owner,
        isPublic = isPublic,
        songCount = songCount,
        durationSeconds = durationSeconds,
        coverArtId = coverArtId,
        created = created,
        changed = changed,
    )

    private fun CachedLibrarySongEntity.toDomain() = Song(
        id = songId,
        parentId = parentId,
        title = title,
        album = album,
        albumId = albumId,
        artist = artist,
        artistId = artistId,
        artists = artistsJson.toArtistRefs(),
        coverArtId = coverArtId,
        durationSeconds = durationSeconds,
        track = track,
        discNumber = discNumber,
        year = year,
        genre = genre,
        bitRate = bitRate,
        sampleRate = sampleRate,
        suffix = suffix,
        contentType = contentType,
        sizeBytes = sizeBytes,
        path = path,
        created = created,
    )

    private suspend fun replaceLibrarySongs(serverId: Long, songs: List<Song>, cachedAt: Long) {
        dao.replaceSongs(serverId, songs.map { song -> song.toLibraryEntity(serverId, cachedAt) })
    }

    private suspend fun saveSongMetadataPageInternal(
        serverId: Long,
        songs: List<Song>,
        cachedAt: Long,
        startOrder: Int?,
        endReached: Boolean = false,
    ) {
        val rows = songs.mapIndexed { index, song ->
            song.toMetadataEntity(serverId, cachedAt, startOrder?.plus(index) ?: LIBRARY_ORDER_UNSET)
        }
        if (startOrder == null) {
            dao.saveUnorderedSongMetadata(serverId, rows)
        } else {
            val confirmedEnd = (startOrder + songs.size).takeIf { endReached }
            dao.replaceOrderedSongMetadata(serverId, rows, LIBRARY_ORDER_UNSET, confirmedEnd)
        }
        replaceSongArtists(serverId, songs)
    }

    private suspend fun replaceSongArtists(serverId: Long, songs: List<Song>) {
        val songIds = songs.map(Song::id).distinct()
        if (songIds.isEmpty()) return
        dao.replaceSongArtists(
            serverId = serverId,
            songIds = songIds,
            artists = songs.flatMap { song -> song.toSongArtistEntities(serverId) },
        )
    }

    private fun Song.toLibraryEntity(serverId: Long, cachedAt: Long) = CachedLibrarySongEntity(
        serverId = serverId,
        songId = id,
        parentId = parentId,
        title = title,
        album = album,
        albumId = albumId,
        artist = artist,
        artistId = artistId,
        artistsJson = artists.toArtistRefsJson(),
        coverArtId = coverArtId,
        durationSeconds = durationSeconds,
        track = track,
        discNumber = discNumber,
        year = year,
        genre = genre,
        bitRate = bitRate,
        sampleRate = sampleRate,
        suffix = suffix,
        contentType = contentType,
        sizeBytes = sizeBytes,
        path = path,
        created = created,
        cachedAt = cachedAt,
    )

    private fun Song.toSongArtistEntities(serverId: Long): List<CachedSongArtistEntity> {
        return artists.mapIndexedNotNull { index, artist ->
            val artistId = artist.id.takeIf(String::isNotBlank) ?: return@mapIndexedNotNull null
            val name = artist.name.takeIf(String::isNotBlank) ?: return@mapIndexedNotNull null
            CachedSongArtistEntity(
                serverId = serverId,
                songId = id,
                artistId = artistId,
                name = name,
                sortOrder = index,
            )
        }
    }

    private suspend fun resolveSongs(serverId: Long, songIds: List<String>): List<Song> {
        if (songIds.isEmpty()) return emptyList()
        val distinctSongIds = songIds.distinct()
        val metadataSongs = distinctSongIds
            .chunked(IN_CLAUSE_QUERY_CHUNK_SIZE)
            .flatMap { chunk -> dao.getSongMetadata(serverId, chunk).map { it.toDomain() } }
        val librarySongs = distinctSongIds
            .chunked(IN_CLAUSE_QUERY_CHUNK_SIZE)
            .flatMap { chunk -> dao.getLibrarySongs(serverId, chunk).map { it.toDomain() } }
        val songsById = (librarySongs + metadataSongs).associateBy(Song::id)
        return songIds.mapNotNull { songId -> songsById[songId] }
    }

    private suspend fun getInferredArtistDetail(
        serverId: Long,
        artistId: String,
    ): CachedArtistDetail? {
        val songs = resolveSongsByArtistId(serverId, artistId)
        val cachedAlbums = dao.getAlbumSummariesByArtistId(serverId, artistId)
            .map { it.toDomain() }
            .distinctBy(AlbumSummary::id)
        val albums = (cachedAlbums + inferAlbumSummariesFromSongs(songs)).distinctBy(AlbumSummary::id)
        if (albums.isEmpty() && songs.isEmpty()) return null

        val summary = dao.getArtistSummary(serverId, artistId)
        val songArtistSummary = dao.getSongArtistSummaries(serverId)
            .firstOrNull { it.artistId == artistId }
        val artist = (summary?.toDomain(albums) ?: Artist(
            id = artistId,
            name = songArtistSummary?.name ?: songs.firstOrNull()?.artist ?: albums.firstOrNull()?.artist ?: artistId,
            coverArtId = songArtistSummary?.coverArtId
                ?: songs.asSequence().mapNotNull(Song::coverArtId).firstOrNull()
                ?: albums.asSequence().mapNotNull(AlbumSummary::coverArtId).firstOrNull(),
            artistImageUrl = null,
            albumCount = songArtistSummary?.albumCount?.takeIf { it > 0 } ?: albums.size.takeIf { it > 0 },
            albums = albums,
        )).withVisibleDetailAlbums()
        return CachedArtistDetail(
            artist = artist,
            songs = songs,
            songsAreTopSongs = false,
        )
    }

    private suspend fun getInferredAlbumDetail(
        serverId: Long,
        albumId: String,
    ): Album? {
        val songs = resolveSongsByAlbumId(serverId, albumId)
        if (songs.isEmpty()) return null
        val summary = dao.getAlbumSummary(serverId, albumId)?.toDomain()
        return summary?.toDomain(songs) ?: songs.first().toInferredAlbum(albumId, songs)
    }

    private suspend fun resolveSongsByAlbumId(serverId: Long, albumId: String): List<Song> {
        val librarySongs = dao.getLibrarySongsByAlbumId(serverId, albumId).map { it.toDomain() }
        val metadataSongs = dao.getSongMetadataByAlbumId(serverId, albumId).map { it.toDomain() }
        return mergeSongs(librarySongs, metadataSongs)
    }

    private suspend fun resolveSongsByArtistId(serverId: Long, artistId: String): List<Song> {
        val librarySongs = dao.getLibrarySongsByArtistId(serverId, artistId).map { it.toDomain() }
        val metadataSongs = dao.getSongMetadataByArtistId(serverId, artistId).map { it.toDomain() }
        return mergeSongs(librarySongs, metadataSongs)
    }

    private fun mergeSongs(primary: List<Song>, secondary: List<Song>): List<Song> {
        return (primary + secondary).distinctBy(Song::id)
    }

    private fun inferAlbumSummariesFromSongs(songs: List<Song>): List<AlbumSummary> {
        return songs.asSequence()
            .filter { song -> song.albumId != null }
            .groupBy { song -> song.albumId.orEmpty() }
            .map { (albumId, albumSongs) -> albumSongs.first().toInferredAlbumSummary(albumId, albumSongs) }
            .sortedWith(compareBy<AlbumSummary>({ it.year ?: Int.MAX_VALUE }, { it.name.lowercase() }))
    }

    private fun Song.toInferredAlbumSummary(albumId: String, songs: List<Song>) = AlbumSummary(
        id = albumId,
        name = album ?: albumId,
        artist = artist,
        artistId = artistId,
        artists = artists,
        coverArtId = coverArtId,
        songCount = songs.size,
        durationSeconds = songs.totalDurationSeconds(),
        year = year,
        genre = genre,
        created = null,
    )

    private fun AlbumSummary.toDomain(songs: List<Song>) = Album(
        id = id,
        name = name,
        artist = artist,
        artistId = artistId,
        artists = artists,
        coverArtId = coverArtId,
        songCount = songCount ?: songs.size,
        durationSeconds = durationSeconds ?: songs.totalDurationSeconds(),
        year = year,
        genre = genre,
        created = created,
        songs = songs,
    )

    private fun Song.toInferredAlbum(albumId: String, songs: List<Song>) = Album(
        id = albumId,
        name = album ?: albumId,
        artist = artist,
        artistId = artistId,
        artists = artists,
        coverArtId = coverArtId,
        songCount = songs.size,
        durationSeconds = songs.totalDurationSeconds(),
        year = year,
        genre = genre,
        created = null,
        songs = songs,
    )

    private fun List<Song>.totalDurationSeconds(): Int? {
        val durations = mapNotNull(Song::durationSeconds)
        return durations.takeIf { it.isNotEmpty() }?.sum()
    }

    private fun CachedArtistDetailEntity.toDomain(albums: List<AlbumSummary>) = Artist(
        id = artistId,
        name = name,
        coverArtId = coverArtId,
        artistImageUrl = artistImageUrl,
        albumCount = albumCount,
        albums = albums,
    )

    private fun CachedArtistEntity.toDomain(albums: List<AlbumSummary>) = Artist(
        id = artistId,
        name = name,
        coverArtId = coverArtId,
        artistImageUrl = artistImageUrl,
        albumCount = albumCount,
        albums = albums,
    )

    private fun Artist.toEntity(serverId: Long, cachedAt: Long) = CachedArtistDetailEntity(
        serverId = serverId,
        artistId = id,
        name = name,
        coverArtId = coverArtId,
        artistImageUrl = artistImageUrl,
        albumCount = albumCount,
        cachedAt = cachedAt,
        isComplete = true,
    )

    private fun AlbumSummary.toArtistDetailAlbumEntity(
        serverId: Long,
        detailArtistId: String,
        sortOrder: Int,
    ) = CachedArtistDetailAlbumEntity(
        serverId = serverId,
        artistId = detailArtistId,
        albumId = id,
        name = name,
        artist = artist,
        albumArtistId = artistId,
        artistsJson = artists.toArtistRefsJson(),
        coverArtId = coverArtId,
        songCount = songCount,
        durationSeconds = durationSeconds,
        year = year,
        genre = genre,
        created = created,
        sortOrder = sortOrder,
    )

    private fun CachedArtistDetailAlbumEntity.toDomain() = AlbumSummary(
        id = albumId,
        name = name,
        artist = artist,
        artistId = albumArtistId,
        artists = artistsJson.toArtistRefs(),
        coverArtId = coverArtId,
        songCount = songCount,
        durationSeconds = durationSeconds,
        year = year,
        genre = genre,
        created = created,
    )

    private fun Album.toEntity(serverId: Long, cachedAt: Long) = CachedAlbumDetailEntity(
        serverId = serverId,
        albumId = id,
        name = name,
        artist = artist,
        artistId = artistId,
        artistsJson = artists.toArtistRefsJson(),
        coverArtId = coverArtId,
        songCount = songCount,
        durationSeconds = durationSeconds,
        year = year,
        genre = genre,
        created = created,
        cachedAt = cachedAt,
        isComplete = true,
    )

    private fun CachedAlbumDetailEntity.toDomain(songs: List<Song>) = Album(
        id = albumId,
        name = name,
        artist = artist,
        artistId = artistId,
        artists = artistsJson.toArtistRefs(),
        coverArtId = coverArtId,
        songCount = songCount,
        durationSeconds = durationSeconds,
        year = year,
        genre = genre,
        created = created,
        songs = songs,
    )

    private fun Playlist.toEntity(serverId: Long, cachedAt: Long) = CachedPlaylistDetailEntity(
        serverId = serverId,
        playlistId = id,
        name = name,
        owner = owner,
        isPublic = isPublic,
        songCount = songCount,
        durationSeconds = durationSeconds,
        coverArtId = coverArtId,
        created = created,
        changed = changed,
        cachedAt = cachedAt,
        isComplete = true,
    )

    private fun CachedPlaylistDetailEntity.toDomain(songs: List<Song>) = Playlist(
        id = playlistId,
        name = name,
        owner = owner,
        isPublic = isPublic,
        songCount = songCount,
        durationSeconds = durationSeconds,
        coverArtId = coverArtId,
        created = created,
        changed = changed,
        songs = songs,
    )

    private fun Song.toMetadataEntity(
        serverId: Long,
        cachedAt: Long,
        libraryOrder: Int = LIBRARY_ORDER_UNSET,
    ) = CachedSongMetadataEntity(
        serverId = serverId,
        songId = id,
        parentId = parentId,
        title = title,
        album = album,
        albumId = albumId,
        artist = artist,
        artistId = artistId,
        artistsJson = artists.toArtistRefsJson(),
        coverArtId = coverArtId,
        durationSeconds = durationSeconds,
        track = track,
        discNumber = discNumber,
        year = year,
        genre = genre,
        bitRate = bitRate,
        sampleRate = sampleRate,
        suffix = suffix,
        contentType = contentType,
        sizeBytes = sizeBytes,
        path = path,
        created = created,
        cachedAt = cachedAt,
        libraryOrder = libraryOrder,
    )

    private fun CachedSongMetadataEntity.toDomain() = Song(
        id = songId,
        parentId = parentId,
        title = title,
        album = album,
        albumId = albumId,
        artist = artist,
        artistId = artistId,
        artists = artistsJson.toArtistRefs(),
        coverArtId = coverArtId,
        durationSeconds = durationSeconds,
        track = track,
        discNumber = discNumber,
        year = year,
        genre = genre,
        bitRate = bitRate,
        sampleRate = sampleRate,
        suffix = suffix,
        contentType = contentType,
        sizeBytes = sizeBytes,
        path = path,
        created = created,
    )

    private fun List<ArtistRef>.toArtistRefsJson(): String? {
        if (isEmpty()) return null
        val payload = map { artist ->
            CachedArtistRefJsonDto(
                id = artist.id,
                name = artist.name,
            )
        }
        return artistRefsAdapter.toJson(payload)
    }

    private fun String?.toArtistRefs(): List<ArtistRef> {
        if (isNullOrBlank()) return emptyList()
        return runCatching {
            artistRefsAdapter.fromJson(this).orEmpty().mapNotNull { artist ->
                val id = artist.id.takeIf(String::isNotBlank) ?: return@mapNotNull null
                val name = artist.name.takeIf(String::isNotBlank) ?: return@mapNotNull null
                ArtistRef(id = id, name = name)
            }
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val IN_CLAUSE_QUERY_CHUNK_SIZE = 500
        const val SEARCH_DUPLICATE_BUFFER_MULTIPLIER = 4
        const val LIBRARY_ORDER_UNSET = Int.MAX_VALUE
    }
}

@JsonClass(generateAdapter = true)
internal data class CachedArtistRefJsonDto(
    val id: String,
    val name: String,
)
