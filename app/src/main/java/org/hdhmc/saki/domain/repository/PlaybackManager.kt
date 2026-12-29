package org.hdhmc.saki.domain.repository

import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.PlaybackProgressState
import org.hdhmc.saki.domain.model.PlaybackSessionState
import org.hdhmc.saki.domain.model.QueueOccurrence
import org.hdhmc.saki.domain.model.Song
import kotlinx.coroutines.flow.StateFlow

fun interface QueueRemoval {
    suspend fun undo(): Boolean
}

interface PlaybackManager {
    val playbackState: StateFlow<PlaybackSessionState>
    val playbackProgress: StateFlow<PlaybackProgressState>

    suspend fun playSong(
        serverId: Long,
        song: Song,
    )

    suspend fun playCachedSong(
        song: CachedSong,
    )

    suspend fun playQueue(
        serverId: Long,
        songs: List<Song>,
        startIndex: Int = 0,
    )

    suspend fun playLibraryQueue(
        serverId: Long,
        songs: List<Song>,
        startIndex: Int = 0,
        libraryOffset: Int = 0,
    )

    suspend fun restoreLibraryQueue(
        serverId: Long,
        songs: List<Song>,
        currentLibraryIndex: Int,
        libraryOffset: Int = 0,
        positionMs: Long = 0,
    )

    suspend fun restoreQueue(
        serverId: Long,
        songs: List<Song>,
        startIndex: Int = 0,
        positionMs: Long = 0,
    )

    suspend fun playCachedQueue(
        songs: List<CachedSong>,
        startIndex: Int = 0,
    )

    suspend fun addToQueue(
        serverId: Long,
        songs: List<Song>,
    ): Boolean

    suspend fun playNext(
        serverId: Long,
        song: Song,
    ): Boolean

    suspend fun pause()

    suspend fun removeServer(serverId: Long)

    suspend fun resume()

    suspend fun skipToNext()

    suspend fun skipToPrevious()

    suspend fun seekTo(positionMs: Long)

    suspend fun cycleRepeatMode()

    suspend fun toggleShuffle()

    suspend fun skipToQueueItem(index: Int)

    suspend fun removeQueueItem(occurrence: QueueOccurrence): QueueRemoval?
}
