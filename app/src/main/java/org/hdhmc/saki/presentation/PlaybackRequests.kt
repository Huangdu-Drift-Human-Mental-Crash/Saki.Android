package org.hdhmc.saki.presentation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshot
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshotSource
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshotSourceType
import org.hdhmc.saki.domain.model.Song

internal data class LocalPlayQueueRestorePlan(
    val songs: List<Song>,
    val startIndex: Int,
    val positionMs: Long,
    val librarySource: LocalPlayQueueSnapshotSource? = null,
)

internal fun List<Song>.currentSongIndex(songId: String?, snapshot: LocalPlayQueueSnapshot?): Int {
    val hint = snapshot?.currentIndex
    if (hint != null && songId != null && songId == snapshot.currentSongId && getOrNull(hint)?.id == songId &&
        size == snapshot.songs.size && (this === snapshot.songs || indices.all { this[it].id == snapshot.songs[it].id })
    ) return hint
    return indexOfFirst { it.id == songId }
}

internal fun LocalPlayQueueSnapshot.restorePlan(): LocalPlayQueueRestorePlan {
    val library = source?.takeIf {
        it.type == LocalPlayQueueSnapshotSourceType.LIBRARY_SONGS && it.windowOffset >= 0 &&
            it.currentIndex >= it.windowOffset && currentSongId != null &&
            songs.getOrNull(it.currentIndex - it.windowOffset)?.id == currentSongId
    }
    val index = library?.let { it.currentIndex - it.windowOffset } ?: songs.currentSongIndex(currentSongId, this)
    return LocalPlayQueueRestorePlan(songs, index.coerceAtLeast(0), if (index >= 0) positionMs else 0L, library)
}

/** Main-thread owner of queue starts. Already playing media and deferred expansion live in the service/manager. */
internal class PlaybackRequests(private val scope: CoroutineScope) {
    private var pending: Job? = null

    fun start(block: suspend CoroutineScope.() -> Unit) {
        cancel()
        val job = scope.launch(start = CoroutineStart.LAZY, block = block)
        pending = job
        job.start()
    }

    fun restore(block: suspend CoroutineScope.() -> Unit) {
        if (pending?.isActive != true) start(block)
    }

    fun cancel() {
        pending?.cancel()
        pending = null
    }
}
