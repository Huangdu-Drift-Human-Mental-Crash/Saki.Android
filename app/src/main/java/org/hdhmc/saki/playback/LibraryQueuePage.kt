package org.hdhmc.saki.playback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.hdhmc.saki.domain.model.Song

/** Only a successful short server response establishes the end of a library. */
internal data class LibraryQueuePage(
    val songs: List<Song>,
    val endReached: Boolean = false,
)

internal suspend fun loadLibraryQueuePage(
    limit: Int,
    offline: Boolean,
    readCache: suspend () -> List<Song>,
    fetch: suspend () -> List<Song>,
    save: suspend (List<Song>) -> Unit,
): LibraryQueuePage {
    val cached = try {
        readCache()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
    if (cached.size == limit || offline) return LibraryQueuePage(cached)
    val songs = try {
        fetch()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        return LibraryQueuePage(cached)
    }
    currentCoroutineContext().ensureActive()
    if (songs.isNotEmpty()) {
        try {
            save(songs)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A cache write failure does not invalidate a successful server response.
        }
    }
    return LibraryQueuePage(songs, endReached = songs.size < limit)
}
