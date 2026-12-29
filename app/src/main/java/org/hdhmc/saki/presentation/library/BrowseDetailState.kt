package org.hdhmc.saki.presentation.library

import org.hdhmc.saki.domain.model.Album
import org.hdhmc.saki.domain.model.Artist
import org.hdhmc.saki.domain.model.Playlist
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.presentation.UiText

data class ArtistDetailState(
    val artist: Artist? = null,
    val songs: List<Song> = emptyList(),
    val songsAreTopSongs: Boolean = true,
    val isLoading: Boolean = false,
    val error: UiText? = null,
    val hasLoadedDetail: Boolean = false,
)

data class AlbumDetailState(
    val album: Album? = null,
    val isLoading: Boolean = false,
    val error: UiText? = null,
    val hasLoadedDetail: Boolean = false,
)

data class PlaylistDetailState(
    val playlist: Playlist? = null,
    val isLoading: Boolean = false,
    val error: UiText? = null,
    val hasLoadedDetail: Boolean = false,
)

internal fun List<BrowseNavRoute>.pushBrowseRoute(route: BrowseNavRoute): List<BrowseNavRoute> =
    if (lastOrNull() == route) this else this + route

internal fun ArtistDetailState.onOfflineDegraded(
    hasCachedDetail: Boolean,
    unavailableError: UiText,
): ArtistDetailState {
    val keepLoaded = hasCachedDetail || hasLoadedDetail
    return copy(
        isLoading = false,
        error = if (keepLoaded) null else unavailableError,
    )
}

internal fun ArtistDetailState.onLoadFailure(
    hasCachedDetail: Boolean,
    errorText: UiText,
): Pair<ArtistDetailState, Boolean> {
    val keepLoaded = hasCachedDetail || hasLoadedDetail
    val updated = copy(
        isLoading = false,
        error = if (keepLoaded) null else errorText,
    )
    return updated to keepLoaded
}

internal fun AlbumDetailState.onOfflineDegraded(
    hasCachedDetail: Boolean,
    unavailableError: UiText,
): AlbumDetailState {
    val keepLoaded = hasCachedDetail || hasLoadedDetail
    return copy(
        isLoading = false,
        error = if (keepLoaded) null else unavailableError,
    )
}

internal fun AlbumDetailState.onLoadFailure(
    hasCachedDetail: Boolean,
    errorText: UiText,
): Pair<AlbumDetailState, Boolean> {
    val keepLoaded = hasCachedDetail || hasLoadedDetail
    val updated = copy(
        isLoading = false,
        error = if (keepLoaded) null else errorText,
    )
    return updated to keepLoaded
}

internal fun PlaylistDetailState.onOfflineDegraded(
    hasCachedDetail: Boolean,
    unavailableError: UiText,
): PlaylistDetailState {
    val keepLoaded = hasCachedDetail || hasLoadedDetail
    return copy(
        isLoading = false,
        error = if (keepLoaded) null else unavailableError,
    )
}

internal fun PlaylistDetailState.onLoadFailure(
    hasCachedDetail: Boolean,
    errorText: UiText,
): Pair<PlaylistDetailState, Boolean> {
    val keepLoaded = hasCachedDetail || hasLoadedDetail
    val updated = copy(
        isLoading = false,
        error = if (keepLoaded) null else errorText,
    )
    return updated to keepLoaded
}
