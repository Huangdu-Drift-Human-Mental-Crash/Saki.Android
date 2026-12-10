package org.hdhmc.saki.presentation.library

import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.Song

internal data class OfflinePlaybackQueuePlan(
    val songs: List<Song>,
    val startIndex: Int,
)

internal fun buildOfflineAwarePlaybackQueue(
    songs: List<Song>,
    requestedStartIndex: Int,
    isOfflineDegraded: Boolean,
    cachedSongIds: Set<String>,
    streamCachedSongIds: Set<String>,
    fallbackToFirstPlayable: Boolean = false,
): OfflinePlaybackQueuePlan? {
    if (songs.isEmpty()) return null
    if (!isOfflineDegraded) {
        if (requestedStartIndex !in songs.indices) return null
        return OfflinePlaybackQueuePlan(songs = songs, startIndex = requestedStartIndex)
    }

    fun isPlayable(song: Song): Boolean =
        song.id in cachedSongIds || song.id in streamCachedSongIds

    if (!fallbackToFirstPlayable) {
        val startSong = songs.getOrNull(requestedStartIndex) ?: return null
        if (!isPlayable(startSong)) return null
        val playableSongs = songs.filter(::isPlayable)
        if (playableSongs.isEmpty()) return null
        val playableStartIndex = songs.take(requestedStartIndex).count(::isPlayable)
        return OfflinePlaybackQueuePlan(songs = playableSongs, startIndex = playableStartIndex)
    }

    val playableSongs = songs.filter(::isPlayable)
    if (playableSongs.isEmpty()) return null
    return OfflinePlaybackQueuePlan(songs = playableSongs, startIndex = 0)
}

internal fun Song.isOfflinePlayable(
    cachedSongsBySongId: Map<String, CachedSong>,
    streamCachedSongIds: Set<String>,
): Boolean = id in cachedSongsBySongId || id in streamCachedSongIds

internal fun List<Song>.firstOfflinePlayableIndexOrNull(
    cachedSongsBySongId: Map<String, CachedSong>,
    streamCachedSongIds: Set<String>,
): Int? {
    val index = indexOfFirst { song ->
        song.isOfflinePlayable(cachedSongsBySongId, streamCachedSongIds)
    }
    return index.takeIf { it >= 0 }
}
