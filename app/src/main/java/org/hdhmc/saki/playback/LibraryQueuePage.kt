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
    isCurrent: () -> Boolean = { true },
): LibraryQueuePage {
    val cached = try {
        readCache()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }
    if (!isCurrent()) return LibraryQueuePage(emptyList())
    if (cached.size == limit || offline) return LibraryQueuePage(cached)
    val songs = try {
        fetch()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        return LibraryQueuePage(cached)
    }
    currentCoroutineContext().ensureActive()
    if (!isCurrent()) return LibraryQueuePage(emptyList())
    try {
        save(songs)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // A cache write failure does not invalidate a successful server response.
    }
    return LibraryQueuePage(songs, endReached = songs.size < limit)
}

internal data class LibraryQueueWindow(
    val songs: List<Song>,
    val selectedIndex: Int,
    val libraryStart: Int?,
    val hasMoreAfter: Boolean,
)

internal fun LibraryQueuePage.reconcileWindow(
    pageOffset: Int,
    focusIndex: Int,
    seedSongs: List<Song>,
    seedOffset: Int,
): LibraryQueueWindow {
    val seedIndex = (focusIndex - seedOffset).coerceIn(seedSongs.indices)
    val selectedId = seedSongs[seedIndex].id
    val expected = focusIndex - pageOffset
    val index = if (songs.getOrNull(expected)?.id == selectedId) expected else songs.indexOfFirst { it.id == selectedId }
    return if (index >= 0) {
        LibraryQueueWindow(songs, index, pageOffset, hasMoreAfter = !endReached)
    } else {
        LibraryQueueWindow(seedSongs, seedIndex, libraryStart = null, hasMoreAfter = false)
    }
}
