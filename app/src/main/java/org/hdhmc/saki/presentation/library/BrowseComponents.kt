package org.hdhmc.saki.presentation.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hdhmc.saki.R
import org.hdhmc.saki.presentation.bottomContentPadding
import org.hdhmc.saki.presentation.labelRes
import org.hdhmc.saki.domain.model.Album
import org.hdhmc.saki.domain.model.AlbumSummary
import org.hdhmc.saki.domain.model.Artist
import org.hdhmc.saki.domain.model.ArtistRef
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.CollectionStreamCacheEstimate
import org.hdhmc.saki.domain.model.CollectionStreamCacheTask
import org.hdhmc.saki.domain.model.CollectionStreamCacheTaskStatus
import org.hdhmc.saki.domain.model.Playlist
import org.hdhmc.saki.domain.model.PlaylistDownloadEstimate
import org.hdhmc.saki.domain.model.PlaylistDownloadTask
import org.hdhmc.saki.domain.model.PlaylistDownloadTaskStatus
import org.hdhmc.saki.domain.model.PlaylistSummary
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.visibleDetailAlbums
import org.hdhmc.saki.ui.theme.sakiCardContainerColor
import org.hdhmc.saki.ui.theme.sakiSubtleCardContainerColor
import org.hdhmc.saki.ui.theme.sakiTonalContainerColor
import org.hdhmc.saki.ui.theme.SakiAndroidTheme
import org.hdhmc.saki.ui.theme.SakiTheme
import kotlinx.coroutines.launch

private val LibraryDetailWideHeroMinWidth = 720.dp
private val LibraryDetailWideHeroArtworkWidth = 320.dp
private val LibraryDetailWideHeroCompactArtworkWidth = 220.dp
private val LibraryDetailWideHeroCompactMaxHeight = 520.dp
private val LibraryDetailTwoPaneMinWidth = 720.dp
private val LibraryDetailTwoPaneMinHeight = 320.dp
private val LibraryDetailTwoPaneInfoMinWidth = 264.dp
private val LibraryDetailTwoPaneInfoMaxWidth = 320.dp
private val LibraryDetailTwoPaneContentMaxWidth = 640.dp
private val LibraryDetailTwoPaneGap = 20.dp
private val ArtistDetailAlbumGridMinCellWidth = 128.dp
private val LibraryDetailHeroOuterVerticalPadding = 26.dp
private const val ArtistTrackPreviewCount = 5

private data class LibraryDetailArtworkVisuals(
    val artworkModel: Any?,
    val accentColor: Color,
    val trackAccentColor: Color,
)

private data class PendingPlaylistDownloadConfirmation(
    val playlist: Playlist,
    val estimate: PlaylistDownloadEstimate,
)

internal data class LibraryDetailTwoPaneMetrics(
    val infoPaneWidth: Dp,
    val contentPaneWidth: Dp,
) {
    val stageWidth: Dp
        get() = infoPaneWidth + LibraryDetailTwoPaneGap + contentPaneWidth
}

internal fun supportsLibraryDetailTwoPane(width: Dp, height: Dp): Boolean =
    width > height &&
        width >= LibraryDetailTwoPaneMinWidth &&
        height >= LibraryDetailTwoPaneMinHeight

internal fun calculateLibraryDetailTwoPaneMetrics(width: Dp): LibraryDetailTwoPaneMetrics {
    val infoPaneWidth = (width * 0.34f).coerceIn(
        LibraryDetailTwoPaneInfoMinWidth,
        LibraryDetailTwoPaneInfoMaxWidth,
    )
    val contentPaneWidth = minOf(
        LibraryDetailTwoPaneContentMaxWidth,
        (width - infoPaneWidth - LibraryDetailTwoPaneGap).coerceAtLeast(0.dp),
    )
    return LibraryDetailTwoPaneMetrics(
        infoPaneWidth = infoPaneWidth,
        contentPaneWidth = contentPaneWidth,
    )
}

internal fun calculateLibraryDetailHeroWidth(paneWidth: Dp, usableHeight: Dp): Dp = minOf(
    paneWidth,
    (usableHeight - LibraryDetailHeroOuterVerticalPadding).coerceAtLeast(0.dp),
)

internal fun shouldUseCompactArtistDetailHeader(availableHeight: Dp): Boolean =
    availableHeight < LibraryDetailWideHeroCompactMaxHeight

// Window-size adaptation is structural and intentionally independent of visual theme style.
@Composable
private fun AdaptiveLibraryDetailLayout(
    modifier: Modifier = Modifier,
    singlePane: @Composable () -> Unit,
    twoPane: @Composable (infoModifier: Modifier, contentModifier: Modifier) -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        if (!supportsLibraryDetailTwoPane(maxWidth, maxHeight)) {
            singlePane()
            return@BoxWithConstraints
        }

        val metrics = calculateLibraryDetailTwoPaneMetrics(maxWidth)
        Row(
            modifier = Modifier
                .width(metrics.stageWidth)
                .fillMaxHeight()
                .align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(LibraryDetailTwoPaneGap),
        ) {
            twoPane(
                Modifier
                    .width(metrics.infoPaneWidth)
                    .fillMaxHeight(),
                Modifier
                    .width(metrics.contentPaneWidth)
                    .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun LibraryDetailCenteredInfoPane(
    modifier: Modifier,
    bottomOverlayPadding: Dp,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier.padding(bottom = 24.dp + bottomOverlayPadding),
        contentAlignment = Alignment.Center,
    ) {
        val heroWidth = calculateLibraryDetailHeroWidth(
            paneWidth = maxWidth,
            usableHeight = maxHeight,
        )
        Box(modifier = Modifier.width(heroWidth)) {
            content()
        }
    }
}

internal data class AlbumDiscSection(
    val discNumber: Int?,
    val tracks: List<IndexedValue<Song>>,
)

internal fun albumDiscHeaders(songs: List<Song>): Map<Int, Int> {
    val headers = linkedMapOf<Int, Int>()
    var currentDisc: Int? = null
    songs.forEachIndexed { index, song ->
        val disc = song.discNumber?.takeIf { it > 0 } ?: return@forEachIndexed
        if (disc != currentDisc) {
            headers[if (currentDisc == null) 0 else index] = disc
            currentDisc = disc
        }
    }
    return if (headers.size < 2) emptyMap() else headers
}

internal fun groupAlbumSongsByDisc(songs: List<Song>): List<AlbumDiscSection> {
    if (songs.isEmpty()) return emptyList()
    val headers = albumDiscHeaders(songs)
    if (headers.isEmpty()) {
        return listOf(AlbumDiscSection(discNumber = null, tracks = songs.withIndex().toList()))
    }
    return (headers.keys + songs.size).zipWithNext { start, end ->
        AlbumDiscSection(headers[start], (start until end).map { index -> IndexedValue(index, songs[index]) })
    }
}

@Composable
fun ArtistDetailScreen(
    server: ServerConfig,
    artist: Artist,
    songs: List<Song>,
    songsAreTopSongs: Boolean,
    cachedSongsBySongId: Map<String, CachedSong>,
    streamCachedSongIds: Set<String>,
    downloadingSongIds: Set<String>,
    isLoading: Boolean,
    error: String?,
    bottomOverlayPadding: Dp = 0.dp,
    isOfflineDegraded: Boolean = false,
    onOfflineSongUnavailable: () -> Unit = {},
    onOpenAlbum: (String) -> Unit,
    onLongClickAlbum: ((AlbumSummary) -> Unit)? = null,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShowActions: (Song) -> Unit,
    currentPlaybackSongId: String? = null,
    isPlaying: Boolean = false,
    onRetry: (() -> Unit)? = null,
    onBack: () -> Unit = {},
) {
    val visibleAlbums = artist.visibleDetailAlbums()
    val albumCount = when {
        artist.albumCount != null -> visibleAlbums.size
        visibleAlbums.isNotEmpty() -> visibleAlbums.size
        else -> null
    }
    val playArtist: () -> Unit = {
        if (songs.isNotEmpty()) {
            if (isOfflineDegraded) {
                val startIndex = songs.firstOfflinePlayableIndexOrNull(
                    cachedSongsBySongId,
                    streamCachedSongIds,
                )
                if (startIndex != null) {
                    onPlaySongs(songs, startIndex)
                } else {
                    onOfflineSongUnavailable()
                }
            } else {
                onPlaySongs(songs, 0)
            }
        }
    }
    val shuffleArtist: () -> Unit = {
        if (songs.isNotEmpty()) {
            val shuffled = songs.shuffled()
            if (isOfflineDegraded) {
                val startIndex = shuffled.firstOfflinePlayableIndexOrNull(
                    cachedSongsBySongId,
                    streamCachedSongIds,
                )
                if (startIndex != null) {
                    onPlaySongs(shuffled, startIndex)
                } else {
                    onOfflineSongUnavailable()
                }
            } else {
                onPlaySongs(shuffled, 0)
            }
        }
    }
    val tracksTitle = stringResource(
        if (songsAreTopSongs) R.string.library_artist_top_songs else R.string.library_artist_songs,
    )

    @Composable
    fun rememberDetailVisuals(): LibraryDetailArtworkVisuals {
        val artworkModel = visibleAlbums.firstOrNull()?.let {
            rememberArtworkModel(server, it.coverArtId, null)
        } ?: songs.firstOrNull()?.let {
            rememberArtworkModel(server, it.coverArtId, cachedSongsBySongId[it.id])
        }
        val accentColor = animateColorAsState(
            rememberArtworkAccentColor(
                artworkModel,
                fallback = MaterialTheme.colorScheme.secondaryContainer,
                harmonizeTarget = MaterialTheme.colorScheme.primary,
            ),
            label = "artistAccent",
        ).value
        return LibraryDetailArtworkVisuals(
            artworkModel = artworkModel,
            accentColor = accentColor,
            trackAccentColor = accentColor.ensureContrast(
                MaterialTheme.colorScheme.surfaceContainerHighest,
                MaterialTheme.colorScheme.primary,
            ),
        )
    }

    val artistMetaItems = listOfNotNull(
        albumCount?.let { albumCountText(it) },
        songs.size.takeIf { it > 0 }?.let { songCountText(it) },
    )
    AdaptiveLibraryDetailLayout(
        modifier = Modifier.fillMaxSize(),
        singlePane = {
            val visuals = rememberDetailVisuals()
            var expanded by rememberSaveable(artist.id, songs.size) { mutableStateOf(false) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = bottomContentPadding(bottomOverlayPadding),
            ) {
                item {
                    ArtistDetailHeader(
                        title = artist.name,
                        artwork = visuals.artworkModel,
                        accentColor = visuals.accentColor,
                        metaItems = artistMetaItems,
                        canPlay = songs.isNotEmpty(),
                        onPlay = playArtist,
                        onShuffle = shuffleArtist,
                        onBack = onBack,
                    )
                }
                when {
                    isLoading && songs.isEmpty() && visibleAlbums.isEmpty() -> item {
                        LoadingStateCard(stringResource(R.string.library_loading_artist))
                    }
                    error != null && songs.isEmpty() && visibleAlbums.isEmpty() -> item {
                        ErrorStateCard(error, onRetry = onRetry)
                    }
                    songs.isEmpty() && visibleAlbums.isEmpty() -> item {
                        EmptyStateCard(
                            title = stringResource(R.string.browse_no_songs),
                            body = stringResource(R.string.browse_no_songs_body),
                        )
                    }
                    else -> {
                        if (songs.isNotEmpty()) {
                            item {
                                SectionTitle(
                                    title = tracksTitle,
                                    subtitle = stringResource(R.string.library_artist_songs_subtitle, artist.name),
                                )
                            }
                            albumTrackListCard(
                                songs = songs,
                                cachedSongsBySongId = cachedSongsBySongId,
                                streamCachedSongIds = streamCachedSongIds,
                                downloadingSongIds = downloadingSongIds,
                                isOfflineDegraded = isOfflineDegraded,
                                currentPlaybackSongId = currentPlaybackSongId,
                                isPlaying = isPlaying,
                                accentColor = visuals.trackAccentColor,
                                albumArtistLabel = artist.name,
                                expanded = expanded,
                                onToggleExpanded = { expanded = !expanded },
                                onPlaySongs = onPlaySongs,
                                onShowActions = onShowActions,
                            )
                        } else if (error != null) {
                            item {
                                ErrorStateCard(error, onRetry = onRetry)
                            }
                        }
                        if (visibleAlbums.isNotEmpty()) {
                            item {
                                SectionTitle(
                                    stringResource(R.string.library_albums),
                                    stringResource(R.string.library_albums_subtitle_full_release),
                                )
                            }
                            item {
                                LazyRow {
                                    items(visibleAlbums, key = { it.id }) { album ->
                                        AlbumMiniCard(
                                            album = album,
                                            server = server,
                                            onOpenAlbum = onOpenAlbum,
                                            onLongClick = onLongClickAlbum?.let { callback ->
                                                { callback(album) }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

        },
        twoPane = { infoModifier, contentModifier ->
            val visuals = rememberDetailVisuals()
            BoxWithConstraints(modifier = infoModifier) {
                val useCompactHeader = shouldUseCompactArtistDetailHeader(maxHeight)
                LazyVerticalGrid(
                    modifier = Modifier.fillMaxSize(),
                    columns = GridCells.Adaptive(ArtistDetailAlbumGridMinCellWidth),
                    contentPadding = bottomContentPadding(bottomOverlayPadding),
                ) {
                    item(
                        key = "artist-detail-header",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        ArtistDetailHeader(
                            title = artist.name,
                            artwork = visuals.artworkModel,
                            accentColor = visuals.accentColor,
                            metaItems = artistMetaItems,
                            canPlay = songs.isNotEmpty(),
                            onPlay = playArtist,
                            onShuffle = shuffleArtist,
                            onBack = onBack,
                            useContainer = true,
                            compact = useCompactHeader,
                        )
                    }
                    if (visibleAlbums.isNotEmpty()) {
                        item(
                            key = "artist-detail-albums-heading",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            SectionTitle(
                                stringResource(R.string.library_albums),
                                stringResource(R.string.library_albums_subtitle_full_release),
                            )
                        }
                        items(visibleAlbums, key = { it.id }) { album ->
                            AlbumCard(
                                album = album,
                                server = server,
                                onOpenAlbum = onOpenAlbum,
                                onLongClick = onLongClickAlbum?.let { callback ->
                                    { callback(album) }
                                },
                            )
                        }
                    }
                }
            }
            LibraryDetailTrackPane(
                modifier = contentModifier,
                server = server,
                songs = songs,
                title = tracksTitle,
                subtitle = stringResource(R.string.library_artist_songs_subtitle, artist.name),
                loadingLabel = stringResource(R.string.library_loading_artist),
                isLoading = isLoading,
                error = error,
                cachedSongsBySongId = cachedSongsBySongId,
                streamCachedSongIds = streamCachedSongIds,
                downloadingSongIds = downloadingSongIds,
                isOfflineDegraded = isOfflineDegraded,
                currentPlaybackSongId = currentPlaybackSongId,
                isPlaying = isPlaying,
                accentColor = visuals.trackAccentColor,
                albumArtistLabel = artist.name,
                useSequentialNumbers = true,
                showArtwork = true,
                showAlbumLabel = true,
                bottomOverlayPadding = bottomOverlayPadding,
                onPlaySongs = onPlaySongs,
                onShowActions = onShowActions,
                onRetry = onRetry,
            )
        },
    )
}

@Composable
private fun ArtistDetailHeader(
    title: String,
    artwork: Any?,
    accentColor: Color,
    metaItems: List<String>,
    canPlay: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onBack: () -> Unit,
    useContainer: Boolean = false,
    compact: Boolean = false,
) {
    if (useContainer) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 12.dp),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            ArtistDetailHeaderContent(
                title = title,
                artwork = artwork,
                accentColor = accentColor,
                metaItems = metaItems,
                canPlay = canPlay,
                onPlay = onPlay,
                onShuffle = onShuffle,
                onBack = onBack,
                compact = compact,
                modifier = Modifier.padding(if (compact) 12.dp else 16.dp),
            )
        }
    } else {
        ArtistDetailHeaderContent(
            title = title,
            artwork = artwork,
            accentColor = accentColor,
            metaItems = metaItems,
            canPlay = canPlay,
            onPlay = onPlay,
            onShuffle = onShuffle,
            onBack = onBack,
            compact = false,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
        )
    }
}

@Composable
private fun ArtistDetailHeaderContent(
    title: String,
    artwork: Any?,
    accentColor: Color,
    metaItems: List<String>,
    canPlay: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onBack: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val onAccent = if (accentColor.contrastRatio(Color.White) >= accentColor.contrastRatio(Color.Black)) {
        Color.White
    } else {
        Color.Black
    }
    val metaLine = metaItems.joinToString(" • ")
    if (compact) {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(accentColor),
                contentAlignment = Alignment.Center,
            ) {
                if (artwork != null) {
                    ArtworkCard(
                        model = artwork,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadiusDp = 24,
                        requestSizePx = THUMBNAIL_COVER_ART_SIZE_PX,
                    )
                } else {
                    Text(
                        text = title.trim().firstOrNull()?.uppercase() ?: "?",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = onAccent,
                    )
                }
                Surface(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .minimumInteractiveComponentSize()
                        .size(40.dp),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    contentColor = Color.White,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.library_back),
                        modifier = Modifier.padding(9.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = metaLine,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FilledIconButton(
                        onClick = onShuffle,
                        enabled = canPlay,
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = stringResource(R.string.library_shuffle_play),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    FilledIconButton(
                        onClick = onPlay,
                        enabled = canPlay,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.library_play),
                        )
                    }
                }
            }
        }
        return
    }
    Column(
        modifier = modifier.fillMaxWidth(),
    ) {
        Surface(
            onClick = onBack,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.library_back),
                modifier = Modifier.padding(9.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(accentColor),
                contentAlignment = Alignment.Center,
            ) {
                if (artwork != null) {
                    ArtworkCard(
                        model = artwork,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        cornerRadiusDp = 24,
                        requestSizePx = THUMBNAIL_COVER_ART_SIZE_PX,
                    )
                } else {
                    Text(
                        text = title.trim().firstOrNull()?.uppercase() ?: "?",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = onAccent,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = onPlay,
                        enabled = canPlay,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.library_play))
                    }
                    OutlinedButton(
                        onClick = onShuffle,
                        enabled = canPlay,
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.library_shuffle_play))
                    }
                }
            }
        }
    }
}

@Composable
fun AlbumDetailScreen(
    server: ServerConfig,
    album: Album,
    cachedSongsBySongId: Map<String, CachedSong>,
    streamCachedSongIds: Set<String>,
    downloadingSongIds: Set<String>,
    isLoading: Boolean,
    error: String?,
    bottomOverlayPadding: Dp = 0.dp,
    isOfflineDegraded: Boolean = false,
    onOfflineSongUnavailable: () -> Unit = {},
    currentPlaybackSongId: String? = null,
    isPlaying: Boolean = false,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShowActions: (Song) -> Unit,
    collectionStreamCacheTask: CollectionStreamCacheTask? = null,
    onEstimateCollectionStreamCache: suspend (List<Song>) -> CollectionStreamCacheEstimate? = { null },
    onStartCollectionStreamCache: (CollectionStreamCacheEstimate) -> Unit = {},
    onCancelCollectionStreamCache: () -> Unit = {},
    onRetry: (() -> Unit)? = null,
    onBack: () -> Unit = {},
) {
    val cacheSourceKey = "server:${server.id}:album:${album.id}"
    val cacheScope = rememberCoroutineScope()
    var pendingCacheEstimate by remember(server.id, album.id) {
        mutableStateOf<CollectionStreamCacheEstimate?>(null)
    }
    var isEstimatingCache by remember(server.id, album.id) { mutableStateOf(false) }
    val matchingCacheTask = collectionStreamCacheTask?.takeIf { task -> task.sourceKey == cacheSourceKey }
    val isMatchingCacheRunning = matchingCacheTask?.status == CollectionStreamCacheTaskStatus.RUNNING
    val isOtherCacheRunning = collectionStreamCacheTask?.status == CollectionStreamCacheTaskStatus.RUNNING &&
        matchingCacheTask == null
    val cacheActionEnabled = album.songs.isNotEmpty() &&
        (isMatchingCacheRunning || (!isOfflineDegraded && !isOtherCacheRunning))
    val requestCollectionCache: () -> Unit = {
        if (isMatchingCacheRunning) {
            onCancelCollectionStreamCache()
        } else if (!isOfflineDegraded && !isEstimatingCache && !isOtherCacheRunning) {
            isEstimatingCache = true
            cacheScope.launch {
                try {
                    val estimate = onEstimateCollectionStreamCache(album.songs)
                    if (estimate != null) {
                        pendingCacheEstimate = estimate
                    }
                } finally {
                    isEstimatingCache = false
                }
            }
        }
    }
    val songCount = album.songCount
    val artistYearSongCount = listOfNotNull(
        album.artistDisplayLabel(),
        album.year?.toString(),
        if (songCount != null) songCountText(songCount) else null,
    )
    val playAlbum: () -> Unit = {
        if (album.songs.isNotEmpty()) {
            if (isOfflineDegraded) {
                val startIndex = album.songs.firstOfflinePlayableIndexOrNull(
                    cachedSongsBySongId,
                    streamCachedSongIds,
                )
                if (startIndex != null) {
                    onPlaySongs(album.songs, startIndex)
                } else {
                    onOfflineSongUnavailable()
                }
            } else {
                onPlaySongs(album.songs, 0)
            }
        }
    }
    val shuffleAlbum: () -> Unit = {
        if (album.songs.isNotEmpty()) {
            val shuffled = album.songs.shuffled()
            if (isOfflineDegraded) {
                val startIndex = shuffled.firstOfflinePlayableIndexOrNull(
                    cachedSongsBySongId,
                    streamCachedSongIds,
                )
                if (startIndex != null) {
                    onPlaySongs(shuffled, startIndex)
                } else {
                    onOfflineSongUnavailable()
                }
            } else {
                onPlaySongs(shuffled, 0)
            }
        }
    }

    @Composable
    fun rememberDetailVisuals(): LibraryDetailArtworkVisuals {
        val artworkModel = rememberArtworkModel(server, album.coverArtId, null)
        val accentColor = rememberArtworkAccentColor(
            artworkModel,
            fallback = MaterialTheme.colorScheme.primary,
            harmonizeTarget = MaterialTheme.colorScheme.primary,
        )
        return LibraryDetailArtworkVisuals(
            artworkModel = artworkModel,
            accentColor = accentColor,
            trackAccentColor = accentColor.ensureContrast(
                MaterialTheme.colorScheme.surfaceContainerHighest,
                MaterialTheme.colorScheme.primary,
            ),
        )
    }

    AdaptiveLibraryDetailLayout(
        modifier = Modifier.fillMaxSize(),
        singlePane = {
            val visuals = rememberDetailVisuals()
            val discHeaders = remember(album.songs) { albumDiscHeaders(album.songs) }
            val useTrackNumbers = remember(album.songs) { album.songs.all { (it.track ?: 0) > 0 } }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = bottomContentPadding(bottomOverlayPadding),
            ) {
                item {
                    AlbumDetailHeroCard(
                        title = album.name,
                        artwork = visuals.artworkModel,
                        accentColor = visuals.accentColor,
                        metaItems = artistYearSongCount,
                        canPlay = album.songs.isNotEmpty(),
                        onPlay = playAlbum,
                        onShuffle = shuffleAlbum,
                        cacheTask = matchingCacheTask,
                        isEstimatingCache = isEstimatingCache,
                        cacheActionEnabled = cacheActionEnabled,
                        onCache = requestCollectionCache,
                        onBack = onBack,
                        playContentDescription = stringResource(R.string.library_play_album),
                    )
                }

                when {
                    isLoading && album.songs.isEmpty() -> item {
                        LoadingStateCard(stringResource(R.string.library_loading_album))
                    }
                    error != null && album.songs.isEmpty() -> item {
                        ErrorStateCard(error, onRetry = onRetry)
                    }
                    album.songs.isEmpty() -> item {
                        EmptyStateCard(
                            title = stringResource(R.string.browse_no_songs),
                            body = stringResource(R.string.browse_no_songs_body),
                        )
                    }
                    else -> albumTrackListCard(
                        songs = album.songs,
                        cachedSongsBySongId = cachedSongsBySongId,
                        streamCachedSongIds = streamCachedSongIds,
                        downloadingSongIds = downloadingSongIds,
                        isOfflineDegraded = isOfflineDegraded,
                        currentPlaybackSongId = currentPlaybackSongId,
                        isPlaying = isPlaying,
                        accentColor = visuals.trackAccentColor,
                        albumArtistLabel = album.artistDisplayLabel(),
                        discHeaders = discHeaders,
                        useTrackNumbers = useTrackNumbers,
                        onPlaySongs = onPlaySongs,
                        onShowActions = onShowActions,
                    )
                }
            }

        },
        twoPane = { infoModifier, contentModifier ->
            val visuals = rememberDetailVisuals()
            LibraryDetailCenteredInfoPane(
                modifier = infoModifier,
                bottomOverlayPadding = bottomOverlayPadding,
            ) {
                AlbumDetailHeroCard(
                    title = album.name,
                    artwork = visuals.artworkModel,
                    accentColor = visuals.accentColor,
                    metaItems = artistYearSongCount,
                    canPlay = album.songs.isNotEmpty(),
                    onPlay = playAlbum,
                    onShuffle = shuffleAlbum,
                    cacheTask = matchingCacheTask,
                    isEstimatingCache = isEstimatingCache,
                    cacheActionEnabled = cacheActionEnabled,
                    onCache = requestCollectionCache,
                    onBack = onBack,
                    playContentDescription = stringResource(R.string.library_play_album),
                )
            }
            LibraryDetailTrackPane(
                modifier = contentModifier,
                server = server,
                songs = album.songs,
                title = stringResource(R.string.library_track_list),
                subtitle = album.genre ?: stringResource(R.string.library_album_details),
                loadingLabel = stringResource(R.string.library_loading_album),
                isLoading = isLoading,
                error = error,
                cachedSongsBySongId = cachedSongsBySongId,
                streamCachedSongIds = streamCachedSongIds,
                downloadingSongIds = downloadingSongIds,
                isOfflineDegraded = isOfflineDegraded,
                currentPlaybackSongId = currentPlaybackSongId,
                isPlaying = isPlaying,
                accentColor = visuals.trackAccentColor,
                albumArtistLabel = album.artistDisplayLabel(),
                useSequentialNumbers = false,
                showArtwork = false,
                groupByDisc = true,
                bottomOverlayPadding = bottomOverlayPadding,
                onPlaySongs = onPlaySongs,
                onShowActions = onShowActions,
                onRetry = onRetry,
            )
        },
    )

    pendingCacheEstimate?.let { estimate ->
        CollectionStreamCacheConfirmationDialog(
            title = album.name,
            estimate = estimate,
            onDismiss = { pendingCacheEstimate = null },
            onConfirm = {
                pendingCacheEstimate = null
                onStartCollectionStreamCache(estimate)
            },
        )
    }
}

@Composable
private fun AlbumDetailHeroCard(
    title: String,
    artwork: Any?,
    metaItems: List<String>,
    canPlay: Boolean,
    onPlay: () -> Unit,
    onShuffle: (() -> Unit)? = null,
    cacheTask: CollectionStreamCacheTask?,
    isEstimatingCache: Boolean,
    cacheActionEnabled: Boolean,
    onCache: () -> Unit,
    downloadTask: PlaylistDownloadTask? = null,
    isEstimatingDownload: Boolean = false,
    downloadActionEnabled: Boolean = false,
    onDownload: (() -> Unit)? = null,
    onBack: () -> Unit,
    accentColor: Color,
    playContentDescription: String,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val useCompactLandscapeHero = maxWidth > maxHeight &&
            maxHeight < LibraryDetailWideHeroCompactMaxHeight
        val wideHeroArtworkWidth = if (useCompactLandscapeHero) {
            LibraryDetailWideHeroCompactArtworkWidth
        } else {
            LibraryDetailWideHeroArtworkWidth
        }

        if (maxWidth >= LibraryDetailWideHeroMinWidth) {
            WideAlbumDetailHeroCard(
                title = title,
                artwork = artwork,
                artworkWidth = wideHeroArtworkWidth,
                metaItems = metaItems,
                canPlay = canPlay,
                onPlay = onPlay,
                onShuffle = onShuffle,
                cacheTask = cacheTask,
                isEstimatingCache = isEstimatingCache,
                cacheActionEnabled = cacheActionEnabled,
                onCache = onCache,
                downloadTask = downloadTask,
                isEstimatingDownload = isEstimatingDownload,
                downloadActionEnabled = downloadActionEnabled,
                onDownload = onDownload,
                onBack = onBack,
                accentColor = accentColor,
            )
        } else {
            CompactAlbumDetailHeroCard(
                title = title,
                artwork = artwork,
                metaItems = metaItems,
                canPlay = canPlay,
                onPlay = onPlay,
                onShuffle = onShuffle,
                cacheTask = cacheTask,
                isEstimatingCache = isEstimatingCache,
                cacheActionEnabled = cacheActionEnabled,
                onCache = onCache,
                downloadTask = downloadTask,
                isEstimatingDownload = isEstimatingDownload,
                downloadActionEnabled = downloadActionEnabled,
                onDownload = onDownload,
                onBack = onBack,
                accentColor = accentColor,
                playContentDescription = playContentDescription,
            )
        }
    }
}

@Composable
private fun WideAlbumDetailHeroCard(
    title: String,
    artwork: Any?,
    artworkWidth: Dp,
    metaItems: List<String>,
    canPlay: Boolean,
    onPlay: () -> Unit,
    onShuffle: (() -> Unit)?,
    cacheTask: CollectionStreamCacheTask?,
    isEstimatingCache: Boolean,
    cacheActionEnabled: Boolean,
    onCache: () -> Unit,
    downloadTask: PlaylistDownloadTask?,
    isEstimatingDownload: Boolean,
    downloadActionEnabled: Boolean,
    onDownload: (() -> Unit)?,
    onBack: () -> Unit,
    accentColor: Color,
) {
    val playContainer = accentColor.ensureContrast(
        MaterialTheme.colorScheme.surfaceContainerHighest,
        MaterialTheme.colorScheme.primary,
        minRatio = 3f,
    )
    val onPlayAccent = if (playContainer.contrastRatio(Color.White) >= playContainer.contrastRatio(Color.Black)) {
        Color.White
    } else {
        Color.Black
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 18.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = artworkWidth)
                .padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.width(artworkWidth),
            ) {
                AdaptiveBlurArtwork(
                    model = artwork,
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadiusDp = 28,
                )
                Surface(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .minimumInteractiveComponentSize()
                        .size(40.dp),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    contentColor = Color.White,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.library_back),
                        modifier = Modifier.padding(9.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                val metaLine = metaItems.joinToString(" • ")
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .basicMarquee(iterations = Int.MAX_VALUE, velocity = 20.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                FlowRow(
                    modifier = Modifier.padding(top = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onPlay,
                        enabled = canPlay,
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = playContainer,
                            contentColor = onPlayAccent,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.library_play))
                    }
                    if (onShuffle != null) {
                        OutlinedButton(
                            onClick = onShuffle,
                            enabled = canPlay,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.library_shuffle_play))
                        }
                    }
                    if (onDownload != null) {
                        PlaylistDownloadButton(
                            task = downloadTask,
                            isEstimating = isEstimatingDownload,
                            enabled = downloadActionEnabled,
                            onClick = onDownload,
                        )
                    }
                    CollectionStreamCacheButton(
                        task = cacheTask,
                        isEstimating = isEstimatingCache,
                        enabled = cacheActionEnabled,
                        onClick = onCache,
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactAlbumDetailHeroCard(
    title: String,
    artwork: Any?,
    metaItems: List<String>,
    canPlay: Boolean,
    onPlay: () -> Unit,
    onShuffle: (() -> Unit)?,
    cacheTask: CollectionStreamCacheTask?,
    isEstimatingCache: Boolean,
    cacheActionEnabled: Boolean,
    onCache: () -> Unit,
    downloadTask: PlaylistDownloadTask?,
    isEstimatingDownload: Boolean,
    downloadActionEnabled: Boolean,
    onDownload: (() -> Unit)?,
    onBack: () -> Unit,
    accentColor: Color,
    playContentDescription: String,
) {
    val playContainer = accentColor.ensureContrast(Color.Black, MaterialTheme.colorScheme.primary, minRatio = 3f)
    val onPlayAccent = if (playContainer.contrastRatio(Color.White) >= playContainer.contrastRatio(Color.Black)) {
        Color.White
    } else {
        Color.Black
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 18.dp)
            .clip(MaterialTheme.shapes.extraLarge),
    ) {
        AdaptiveBlurArtwork(
            model = artwork,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth(),
            cornerRadiusDp = 28,
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.25f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.80f),
                        ),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val metaLine = metaItems.joinToString(" • ")
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .basicMarquee(iterations = Int.MAX_VALUE, velocity = 20.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledIconButton(
                    onClick = onPlay,
                    enabled = canPlay,
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = playContainer,
                        contentColor = onPlayAccent,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = playContentDescription,
                    )
                }
                if (onShuffle != null) {
                    FilledIconButton(
                        onClick = onShuffle,
                        enabled = canPlay,
                        modifier = Modifier.size(44.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.56f),
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = stringResource(R.string.library_shuffle_play),
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (onDownload != null) {
                    PlaylistDownloadIconButton(
                        task = downloadTask,
                        isEstimating = isEstimatingDownload,
                        enabled = downloadActionEnabled,
                        onClick = onDownload,
                    )
                }
                CollectionStreamCacheIconButton(
                    task = cacheTask,
                    isEstimating = isEstimatingCache,
                    enabled = cacheActionEnabled,
                    onClick = onCache,
                )
            }
        }
        Surface(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .minimumInteractiveComponentSize()
                .size(40.dp),
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.56f),
            contentColor = Color.White,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(R.string.library_back),
                modifier = Modifier.padding(9.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlaylistDownloadButton(
    task: PlaylistDownloadTask?,
    isEstimating: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val running = task?.isActive == true
    val animatedProgress by animateFloatAsState(
        targetValue = task?.progress ?: 0f,
        animationSpec = tween(durationMillis = 320),
        label = "playlistDownloadProgress",
    )
    val contentColor = when (task?.status) {
        PlaylistDownloadTaskStatus.FAILED -> MaterialTheme.colorScheme.error
        PlaylistDownloadTaskStatus.COMPLETED -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !isEstimating,
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
    ) {
        when {
            isEstimating -> CircularWavyProgressIndicator(modifier = Modifier.size(18.dp))
            running -> Box(contentAlignment = Alignment.Center) {
                CircularWavyProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.size(20.dp),
                )
                Icon(
                    imageVector = Icons.Rounded.StopCircle,
                    contentDescription = null,
                    modifier = Modifier.size(10.dp),
                )
            }
            else -> Icon(
                imageVector = when (task?.status) {
                    PlaylistDownloadTaskStatus.COMPLETED -> Icons.Rounded.OfflinePin
                    PlaylistDownloadTaskStatus.FAILED -> Icons.Rounded.ErrorOutline
                    PlaylistDownloadTaskStatus.CANCELLED -> Icons.Rounded.Replay
                    else -> Icons.Rounded.DownloadForOffline
                },
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            when {
                isEstimating -> stringResource(R.string.library_playlist_download_estimating)
                running -> stringResource(
                    R.string.library_playlist_download_compact_progress,
                    task.processedSongCount,
                    task.totalSongCount,
                )
                task?.status == PlaylistDownloadTaskStatus.FAILED -> {
                    stringResource(
                        R.string.library_playlist_download_retry_failed,
                        task.failedSongCount,
                    )
                }
                task?.status == PlaylistDownloadTaskStatus.CANCELLED -> {
                    stringResource(R.string.library_playlist_download_continue)
                }
                task?.status == PlaylistDownloadTaskStatus.COMPLETED -> {
                    stringResource(R.string.library_playlist_download_downloaded)
                }
                else -> stringResource(R.string.library_playlist_download_action)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlaylistDownloadIconButton(
    task: PlaylistDownloadTask?,
    isEstimating: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val running = task?.isActive == true
    val animatedProgress by animateFloatAsState(
        targetValue = task?.progress ?: 0f,
        animationSpec = tween(durationMillis = 320),
        label = "compactPlaylistDownloadProgress",
    )
    val (containerColor, iconTint) = when {
        running || isEstimating -> Color.Black.copy(alpha = 0.56f) to Color.White
        task?.status == PlaylistDownloadTaskStatus.COMPLETED ->
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        task?.status == PlaylistDownloadTaskStatus.FAILED ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else -> Color.Black.copy(alpha = 0.56f) to Color.White
    }
    FilledIconButton(
        onClick = onClick,
        enabled = enabled && !isEstimating,
        modifier = Modifier.size(44.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = containerColor,
            contentColor = iconTint,
        ),
    ) {
        when {
            isEstimating -> CircularWavyProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = iconTint,
                trackColor = iconTint.copy(alpha = 0.24f),
            )
            running -> Box(contentAlignment = Alignment.Center) {
                CircularWavyProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.size(28.dp),
                    color = iconTint,
                    trackColor = iconTint.copy(alpha = 0.24f),
                )
                Icon(
                    imageVector = Icons.Rounded.StopCircle,
                    contentDescription = stringResource(R.string.library_playlist_download_cancel),
                    modifier = Modifier.size(12.dp),
                    tint = iconTint,
                )
            }
            else -> Icon(
                imageVector = when (task?.status) {
                    PlaylistDownloadTaskStatus.COMPLETED -> Icons.Rounded.OfflinePin
                    PlaylistDownloadTaskStatus.FAILED -> Icons.Rounded.ErrorOutline
                    PlaylistDownloadTaskStatus.CANCELLED -> Icons.Rounded.Replay
                    else -> Icons.Rounded.DownloadForOffline
                },
                contentDescription = when (task?.status) {
                    PlaylistDownloadTaskStatus.FAILED -> stringResource(
                        R.string.library_playlist_download_retry_failed,
                        task.failedSongCount,
                    )
                    PlaylistDownloadTaskStatus.CANCELLED -> {
                        stringResource(R.string.library_playlist_download_continue)
                    }
                    PlaylistDownloadTaskStatus.COMPLETED -> {
                        stringResource(R.string.library_playlist_download_downloaded)
                    }
                    else -> stringResource(R.string.library_playlist_download_action)
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CollectionStreamCacheButton(
    task: CollectionStreamCacheTask?,
    isEstimating: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val running = task?.status == CollectionStreamCacheTaskStatus.RUNNING
    val animatedProgress by animateFloatAsState(
        targetValue = task?.progress ?: 0f,
        animationSpec = tween(durationMillis = 320),
        label = "collectionStreamCacheProgress",
    )
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !isEstimating,
        shape = MaterialTheme.shapes.small,
    ) {
        when {
            isEstimating -> CircularWavyProgressIndicator(
                modifier = Modifier.size(18.dp),
            )
            running -> CircularWavyProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.size(20.dp),
            )
            else -> Icon(
                imageVector = Icons.Rounded.CloudSync,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = when {
                isEstimating -> stringResource(R.string.library_stream_cache_estimating)
                running -> "${task.processedSongCount}/${task.totalSongCount}"
                else -> stringResource(R.string.library_stream_cache_action)
            },
        )
        if (running) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.StopCircle,
                contentDescription = stringResource(R.string.library_stream_cache_cancel),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CollectionStreamCacheIconButton(
    task: CollectionStreamCacheTask?,
    isEstimating: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val running = task?.status == CollectionStreamCacheTaskStatus.RUNNING
    val animatedProgress by animateFloatAsState(
        targetValue = task?.progress ?: 0f,
        animationSpec = tween(durationMillis = 320),
        label = "compactCollectionStreamCacheProgress",
    )
    FilledIconButton(
        onClick = onClick,
        enabled = enabled && !isEstimating,
        modifier = Modifier.size(44.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = Color.Black.copy(alpha = 0.56f),
            contentColor = Color.White,
        ),
    ) {
        when {
            isEstimating -> CircularWavyProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.24f),
            )
            running -> Box(contentAlignment = Alignment.Center) {
                CircularWavyProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.size(28.dp),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.24f),
                )
                Icon(
                    imageVector = Icons.Rounded.StopCircle,
                    contentDescription = stringResource(R.string.library_stream_cache_cancel),
                    modifier = Modifier.size(12.dp),
                    tint = Color.White,
                )
            }
            else -> Icon(
                imageVector = Icons.Rounded.CloudSync,
                contentDescription = stringResource(R.string.library_stream_cache_action),
            )
        }
    }
}

@Composable
private fun CollectionStreamCacheConfirmationDialog(
    title: String,
    estimate: CollectionStreamCacheEstimate,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val context = LocalContext.current
    val allCached = estimate.songCount > 0 &&
        estimate.alreadyCachedSongCount == estimate.songCount
    val formatBytes: (Long) -> String = { bytes ->
        android.text.format.Formatter.formatShortFileSize(context, bytes.coerceAtLeast(0L))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.library_stream_cache_dialog_title, title))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(
                        R.string.library_stream_cache_estimate_summary,
                        estimate.songCount,
                        formatBytes(estimate.estimatedAdditionalBytes),
                    ),
                )
                Text(
                    stringResource(
                        R.string.library_stream_cache_quality,
                        stringResource(estimate.quality.labelRes()),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(
                        R.string.library_stream_cache_capacity,
                        formatBytes(estimate.currentCacheBytes),
                        formatBytes(estimate.cacheLimitBytes),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (estimate.alreadyCachedSongCount > 0) {
                    Text(
                        stringResource(
                            R.string.library_stream_cache_already_cached,
                            estimate.alreadyCachedSongCount,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (estimate.unknownSizeSongCount > 0) {
                    CollectionStreamCacheWarning(
                        stringResource(
                            R.string.library_stream_cache_unknown_sizes,
                            estimate.unknownSizeSongCount,
                        ),
                    )
                }
                if (estimate.exceedsCacheLimit) {
                    CollectionStreamCacheWarning(
                        stringResource(
                            R.string.library_stream_cache_exceeds_limit,
                            formatBytes(estimate.estimatedCollectionBytes),
                            formatBytes(estimate.cacheLimitBytes),
                        ),
                    )
                } else if (estimate.estimatedEvictionBytes > 0L) {
                    CollectionStreamCacheWarning(
                        stringResource(
                            R.string.library_stream_cache_will_evict,
                            formatBytes(estimate.estimatedEvictionBytes),
                        ),
                    )
                }
                Text(
                    if (allCached) {
                        stringResource(R.string.library_stream_cache_all_cached)
                    } else {
                        stringResource(R.string.library_stream_cache_disclaimer)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = if (allCached) onDismiss else onConfirm,
            ) {
                Text(
                    if (allCached) {
                        stringResource(R.string.common_close)
                    } else {
                        stringResource(R.string.library_stream_cache_confirm)
                    },
                )
            }
        },
        dismissButton = if (allCached) {
            null
        } else {
            {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        },
    )
}

@Composable
private fun PlaylistDownloadConfirmationDialog(
    title: String,
    estimate: PlaylistDownloadEstimate,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val context = LocalContext.current
    val textMaxHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.55f)
        .coerceIn(120.dp, 420.dp)
    val allDownloaded = estimate.totalSongCount > 0 && estimate.pendingSongCount == 0
    val formatBytes: (Long) -> String = { bytes ->
        android.text.format.Formatter.formatShortFileSize(context, bytes.coerceAtLeast(0L))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_playlist_download_dialog_title, title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = textMaxHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(
                        R.string.library_playlist_download_estimate_summary,
                        estimate.pendingSongCount,
                        estimate.totalSongCount,
                        formatBytes(estimate.estimatedAdditionalBytes),
                    ),
                )
                Text(
                    stringResource(
                        R.string.library_playlist_download_quality,
                        stringResource(estimate.quality.labelRes()),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(
                        R.string.library_playlist_download_available_space,
                        formatBytes(estimate.availableBytes),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (estimate.alreadyDownloadedSongCount > 0) {
                    Text(
                        stringResource(
                            R.string.library_playlist_download_already_downloaded,
                            estimate.alreadyDownloadedSongCount,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (estimate.unknownSizeSongCount > 0) {
                    CollectionStreamCacheWarning(
                        stringResource(
                            R.string.library_playlist_download_unknown_sizes,
                            estimate.unknownSizeSongCount,
                        ),
                    )
                }
                if (!estimate.hasEnoughSpace) {
                    CollectionStreamCacheWarning(
                        stringResource(
                            R.string.library_playlist_download_insufficient_space,
                            formatBytes(estimate.estimatedAdditionalBytes),
                            formatBytes(estimate.availableBytes),
                        ),
                    )
                }
                Text(
                    if (allDownloaded) {
                        stringResource(R.string.library_playlist_download_all_downloaded)
                    } else {
                        stringResource(R.string.library_playlist_download_disclaimer)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = if (allDownloaded) onDismiss else onConfirm,
                enabled = allDownloaded || estimate.hasEnoughSpace,
            ) {
                Text(
                    if (allDownloaded) {
                        stringResource(R.string.common_close)
                    } else {
                        stringResource(R.string.library_playlist_download_confirm)
                    },
                )
            }
        },
        dismissButton = if (allDownloaded) {
            null
        } else {
            {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        },
    )
}

@Composable
private fun CollectionStreamCacheWarning(text: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
internal fun PlaylistDownloadCancelConfirmationDialog(
    task: PlaylistDownloadTask,
    onDismiss: () -> Unit,
    onConfirmCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_playlist_download_cancel_title)) },
        text = {
            Text(
                stringResource(
                    R.string.library_playlist_download_cancel_body,
                    task.title,
                    task.processedSongCount,
                    task.totalSongCount,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirmCancel) {
                Text(stringResource(R.string.library_playlist_download_cancel_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.library_playlist_download_keep_going))
            }
        },
    )
}

@Composable
private fun LibraryDetailTrackPane(
    modifier: Modifier,
    server: ServerConfig,
    songs: List<Song>,
    title: String,
    subtitle: String,
    loadingLabel: String,
    isLoading: Boolean,
    error: String?,
    cachedSongsBySongId: Map<String, CachedSong>,
    streamCachedSongIds: Set<String>,
    downloadingSongIds: Set<String>,
    isOfflineDegraded: Boolean,
    currentPlaybackSongId: String?,
    isPlaying: Boolean,
    accentColor: Color,
    albumArtistLabel: String?,
    useSequentialNumbers: Boolean,
    showArtwork: Boolean,
    showAlbumLabel: Boolean = false,
    allowDuplicateSongs: Boolean = false,
    groupByDisc: Boolean = false,
    bottomOverlayPadding: Dp,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShowActions: (Song) -> Unit,
    onRetry: (() -> Unit)? = null,
) {
    val useTrackNumbers = !useSequentialNumbers && songs.all { (it.track ?: 0) > 0 }
    val discSections = remember(songs, groupByDisc) {
        if (groupByDisc) {
            groupAlbumSongsByDisc(songs)
        } else {
            listOf(AlbumDiscSection(discNumber = null, tracks = songs.withIndex().toList()))
        }
    }
    Card(
        modifier = modifier.padding(top = 8.dp, bottom = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = 8.dp,
                end = 16.dp,
                bottom = 24.dp + bottomOverlayPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "detail-track-heading") {
                SectionTitle(title = title, subtitle = subtitle)
            }
            when {
                isLoading && songs.isEmpty() -> item(key = "detail-track-loading") {
                    LoadingStateCard(loadingLabel)
                }
                error != null && songs.isEmpty() -> item(key = "detail-track-error") {
                    ErrorStateCard(error, onRetry = onRetry)
                }
                songs.isEmpty() -> item(key = "detail-track-empty") {
                    EmptyStateCard(
                        title = stringResource(R.string.browse_no_songs),
                        body = stringResource(R.string.browse_no_songs_body),
                    )
                }
                else -> {
                    discSections.forEachIndexed { sectionIdx, section ->
                        section.discNumber?.let { discNumber ->
                            item(key = "disc-header-$discNumber-$sectionIdx") {
                                AlbumDiscHeader(
                                    discNumber = discNumber,
                                    accentColor = accentColor,
                                    modifier = Modifier.padding(
                                        top = if (sectionIdx == 0) 2.dp else 10.dp,
                                        bottom = 2.dp,
                                    ),
                                )
                            }
                        }
                        items(
                            items = section.tracks,
                            key = { indexed ->
                                if (allowDuplicateSongs) {
                                    "${indexed.value.id}_${indexed.index}"
                                } else {
                                    indexed.value.id
                                }
                            },
                        ) { indexed ->
                            val song = indexed.value
                            val index = indexed.index
                            val isOfflinePlayable = song.isOfflinePlayable(
                                cachedSongsBySongId,
                                streamCachedSongIds,
                            )
                            AlbumTrackRow(
                                song = song,
                                index = index,
                                useTrackNumbers = useTrackNumbers,
                                albumArtistLabel = albumArtistLabel,
                                cachedSong = cachedSongsBySongId[song.id],
                                isStreamCached = song.id in streamCachedSongIds,
                                isDownloading = song.id in downloadingSongIds,
                                isOfflineDegraded = isOfflineDegraded,
                                isOfflinePlayable = isOfflinePlayable,
                                isCurrent = currentPlaybackSongId == song.id,
                                isPlaying = isPlaying,
                                accentColor = accentColor,
                                rowBackground = MaterialTheme.colorScheme.surfaceContainerHighest,
                                artworkModel = if (showArtwork) {
                                    rememberArtworkModel(server, song.coverArtId, cachedSongsBySongId[song.id])
                                } else {
                                    null
                                },
                                secondaryLabel = if (showAlbumLabel) song.album?.takeIf { it.isNotBlank() } else null,
                                onClick = { onPlaySongs(songs, index) },
                                onMore = { onShowActions(song) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumDiscHeader(
    discNumber: Int,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Album,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = accentColor,
        )
        Text(
            text = stringResource(R.string.library_disc_header, discNumber),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
        )
    }
}

private fun LazyListScope.albumTrackListCard(
    songs: List<Song>,
    cachedSongsBySongId: Map<String, CachedSong>,
    streamCachedSongIds: Set<String>,
    downloadingSongIds: Set<String>,
    isOfflineDegraded: Boolean,
    currentPlaybackSongId: String?,
    isPlaying: Boolean,
    accentColor: Color,
    albumArtistLabel: String?,
    discHeaders: Map<Int, Int> = emptyMap(),
    useTrackNumbers: Boolean = false,
    expanded: Boolean = false,
    onToggleExpanded: (() -> Unit)? = null,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShowActions: (Song) -> Unit,
) {
    val hasFooter = onToggleExpanded != null && songs.size > ArtistTrackPreviewCount
    val visibleSongs = if (hasFooter && !expanded) songs.subList(0, ArtistTrackPreviewCount) else songs
    val lastIndex = if (hasFooter) visibleSongs.size else visibleSongs.lastIndex
    itemsIndexed(
        items = visibleSongs,
        key = { index, song -> "track-$index-${song.id}" },
        contentType = { _, _ -> "track" },
    ) { index, song ->
        TrackCardSegment(index, lastIndex) {
            discHeaders[index]?.let { discNumber ->
                AlbumDiscHeader(
                    discNumber = discNumber,
                    accentColor = accentColor,
                    modifier = Modifier.padding(top = if (index == 0) 0.dp else 8.dp, bottom = 8.dp),
                )
            }
            AlbumTrackRow(
                song = song,
                index = index,
                useTrackNumbers = useTrackNumbers,
                albumArtistLabel = albumArtistLabel,
                cachedSong = cachedSongsBySongId[song.id],
                isStreamCached = song.id in streamCachedSongIds,
                isDownloading = song.id in downloadingSongIds,
                isOfflineDegraded = isOfflineDegraded,
                isOfflinePlayable = song.isOfflinePlayable(cachedSongsBySongId, streamCachedSongIds),
                isCurrent = currentPlaybackSongId == song.id,
                isPlaying = isPlaying,
                accentColor = accentColor,
                rowBackground = MaterialTheme.colorScheme.surfaceContainerHighest,
                onClick = { onPlaySongs(songs, index) },
                onMore = { onShowActions(song) },
            )
        }
    }
    if (hasFooter) {
        item(key = "track-expansion") {
            TrackCardSegment(lastIndex, lastIndex) {
                TextButton(onClick = onToggleExpanded, modifier = Modifier.padding(top = 2.dp)) {
                    Text(
                        text = if (expanded) {
                            stringResource(R.string.library_show_less)
                        } else {
                            stringResource(R.string.library_show_all_songs, songs.size)
                        },
                    )
                }
            }
        }
    }
}

internal fun trackCardShape(index: Int, lastIndex: Int, corners: CornerBasedShape): CornerBasedShape {
    val square = CornerSize(0.dp)
    return corners.copy(
        topStart = if (index == 0) corners.topStart else square,
        topEnd = if (index == 0) corners.topEnd else square,
        bottomStart = if (index == lastIndex) corners.bottomStart else square,
        bottomEnd = if (index == lastIndex) corners.bottomEnd else square,
    )
}

@Composable
private fun TrackCardSegment(index: Int, lastIndex: Int, content: @Composable () -> Unit) {
    val shape = trackCardShape(index, lastIndex, MaterialTheme.shapes.extraLarge)
    val first = index == 0
    val last = index == lastIndex
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = if (last) 12.dp else 0.dp)
            .background(MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(start = 1.dp, end = 1.dp, top = if (first) 1.dp else 0.dp, bottom = if (last) 1.dp else 0.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, shape)
            .padding(start = 15.dp, end = 15.dp, top = if (first) 13.dp else 0.dp, bottom = if (last) 13.dp else 0.dp),
    ) {
        if (!first) HorizontalDivider(modifier = Modifier.padding(top = 2.dp, bottom = 3.dp))
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumTrackRow(
    song: Song,
    index: Int,
    useTrackNumbers: Boolean,
    albumArtistLabel: String?,
    cachedSong: CachedSong?,
    isStreamCached: Boolean,
    isDownloading: Boolean,
    isOfflineDegraded: Boolean = false,
    isOfflinePlayable: Boolean = true,
    isCurrent: Boolean,
    isPlaying: Boolean,
    accentColor: Color,
    rowBackground: Color = MaterialTheme.colorScheme.surface,
    artworkModel: Any? = null,
    secondaryLabel: String? = null,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val visuals = SakiTheme.visuals
    val haptic = LocalHapticFeedback.current
    val isUnavailableOffline = isOfflineDegraded && !isOfflinePlayable
    val trackLabel = (if (useTrackNumbers) song.track else index + 1).toString()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val titleColor = if (isCurrent) accentColor else onSurface
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant.ensureContrast(rowBackground, onSurface)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMore()
                },
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (artworkModel != null) {
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.Center,
            ) {
                ArtworkCard(
                    model = artworkModel,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadiusDp = 10,
                    requestSizePx = THUMBNAIL_COVER_ART_SIZE_PX,
                )
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(MaterialTheme.shapes.small)
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        NowPlayingIndicator(isPlaying = isPlaying, color = Color.White)
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier.width(42.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isCurrent) {
                    NowPlayingIndicator(isPlaying = isPlaying, color = accentColor)
                } else {
                    Text(
                        text = trackLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = secondaryColor,
                        maxLines = 1,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp),
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor.ensureContrast(rowBackground, onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val supportingLine = secondaryLabel ?: song.artistLabel()?.takeIf { it != albumArtistLabel }
            if (supportingLine != null) {
                Text(
                    text = supportingLine,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = secondaryColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        when {
            cachedSong != null -> Icon(
                Icons.Rounded.DownloadDone,
                contentDescription = stringResource(R.string.library_downloaded_offline),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(16.dp),
                tint = MaterialTheme.colorScheme.primary,
            )

            isStreamCached -> Icon(
                Icons.Rounded.CloudDone,
                contentDescription = stringResource(R.string.library_stream_cached_offline),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            isDownloading -> CircularProgressIndicator(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(14.dp),
                strokeWidth = 2.dp,
            )

            isUnavailableOffline -> Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = stringResource(R.string.library_unavailable_offline),
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        song.durationSeconds?.let { durationSeconds ->
            Text(
                text = formatDurationSeconds(durationSeconds),
                modifier = Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = secondaryColor,
                maxLines = 1,
            )
        }

        IconButton(onClick = onMore) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.library_more_actions),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = visuals.browseRowActionIconAlpha),
            )
        }
    }
}

internal fun Color.contrastRatio(other: Color): Float {
    val foreground = if (alpha == 1f) luminance() else compositeOver(other).luminance()
    val background = other.luminance()
    return (maxOf(foreground, background) + 0.05f) / (minOf(foreground, background) + 0.05f)
}

internal fun Color.ensureContrast(against: Color, fallback: Color, minRatio: Float = 4.5f): Color = when {
    contrastRatio(against) >= minRatio -> this
    fallback.contrastRatio(against) >= minRatio -> fallback
    Color.Black.contrastRatio(against) >= minRatio -> Color.Black
    else -> Color.White
}

@Composable
private fun NowPlayingIndicator(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val heights = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "nowPlayingEq")
        val bar1 = transition.animateFloat(
            initialValue = 0.3f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse),
            label = "bar1",
        )
        val bar2 = transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.4f,
            animationSpec = infiniteRepeatable(tween(440, easing = LinearEasing), RepeatMode.Reverse),
            label = "bar2",
        )
        val bar3 = transition.animateFloat(
            initialValue = 0.5f,
            targetValue = 0.9f,
            animationSpec = infiniteRepeatable(tween(600, easing = LinearEasing), RepeatMode.Reverse),
            label = "bar3",
        )
        listOf(bar1.value, bar2.value, bar3.value)
    } else {
        listOf(0.5f, 0.3f, 0.45f)
    }
    Row(
        modifier = modifier.height(16.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        heights.forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight(fraction)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

@Composable
fun PlaylistDetailScreen(
    server: ServerConfig,
    playlist: Playlist,
    cachedSongsBySongId: Map<String, CachedSong>,
    streamCachedSongIds: Set<String>,
    downloadingSongIds: Set<String>,
    isLoading: Boolean,
    error: String?,
    bottomOverlayPadding: Dp = 0.dp,
    isOfflineDegraded: Boolean = false,
    onOfflineSongUnavailable: () -> Unit = {},
    currentPlaybackSongId: String? = null,
    isPlaying: Boolean = false,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onShowActions: (Song) -> Unit,
    collectionStreamCacheTask: CollectionStreamCacheTask? = null,
    onEstimateCollectionStreamCache: suspend (List<Song>) -> CollectionStreamCacheEstimate? = { null },
    onStartCollectionStreamCache: (CollectionStreamCacheEstimate) -> Unit = {},
    onCancelCollectionStreamCache: () -> Unit = {},
    playlistDownloadTask: PlaylistDownloadTask? = null,
    activePlaylistDownloadTask: PlaylistDownloadTask? = null,
    onEstimatePlaylistDownload: suspend (List<Song>) -> PlaylistDownloadEstimate? = { null },
    onStartPlaylistDownload: (Playlist, PlaylistDownloadEstimate) -> Unit = { _, _ -> },
    onCancelPlaylistDownload: () -> Unit = {},
    onRetry: (() -> Unit)? = null,
    onBack: () -> Unit = {},
) {
    val cacheSourceKey = "server:${server.id}:playlist:${playlist.id}"
    val cacheScope = rememberCoroutineScope()
    var pendingCacheEstimate by remember(server.id, playlist.id) {
        mutableStateOf<CollectionStreamCacheEstimate?>(null)
    }
    var isEstimatingCache by remember(server.id, playlist.id) { mutableStateOf(false) }
    val matchingCacheTask = collectionStreamCacheTask?.takeIf { task -> task.sourceKey == cacheSourceKey }
    val isMatchingCacheRunning = matchingCacheTask?.status == CollectionStreamCacheTaskStatus.RUNNING
    val isOtherCacheRunning = collectionStreamCacheTask?.status == CollectionStreamCacheTaskStatus.RUNNING &&
        matchingCacheTask == null
    val cacheActionEnabled = playlist.songs.isNotEmpty() &&
        (isMatchingCacheRunning || (!isOfflineDegraded && !isOtherCacheRunning))
    val requestCollectionCache: () -> Unit = {
        if (isMatchingCacheRunning) {
            onCancelCollectionStreamCache()
        } else if (!isOfflineDegraded && !isEstimatingCache && !isOtherCacheRunning) {
            isEstimatingCache = true
            cacheScope.launch {
                try {
                    val estimate = onEstimateCollectionStreamCache(playlist.songs)
                    if (estimate != null) {
                        pendingCacheEstimate = estimate
                    }
                } finally {
                    isEstimatingCache = false
                }
            }
        }
    }
    var pendingDownloadConfirmation by remember(server.id, playlist.id) {
        mutableStateOf<PendingPlaylistDownloadConfirmation?>(null)
    }
    var showCancelDownloadConfirmation by remember(server.id, playlist.id) { mutableStateOf(false) }
    var isEstimatingDownload by remember(server.id, playlist.id) { mutableStateOf(false) }
    val matchingDownloadTask = playlistDownloadTask?.takeIf { task -> task.sourceKey == cacheSourceKey }
    val heroDownloadTask = remember(playlist.songs, matchingDownloadTask, cachedSongsBySongId) {
        matchingDownloadTask?.takeUnless { task ->
            task.status == PlaylistDownloadTaskStatus.COMPLETED &&
                playlist.songs.any { song ->
                    val cached = cachedSongsBySongId[song.id]
                    cached == null || cached.quality.ordinal > task.quality.ordinal
                }
        }
    }
    val isMatchingDownloadActive = matchingDownloadTask?.isActive == true
    val isOtherDownloadActive = activePlaylistDownloadTask?.isActive == true &&
        activePlaylistDownloadTask.sourceKey != cacheSourceKey
    val downloadActionEnabled = playlist.songs.isNotEmpty() &&
        (isMatchingDownloadActive || (!isOfflineDegraded && !isOtherDownloadActive))
    val requestPlaylistDownload: () -> Unit = {
        if (isMatchingDownloadActive) {
            if ((matchingDownloadTask?.totalSongCount ?: 0) > 1) {
                showCancelDownloadConfirmation = true
            } else {
                onCancelPlaylistDownload()
            }
        } else if (!isOfflineDegraded && !isEstimatingDownload && !isOtherDownloadActive) {
            val playlistSnapshot = playlist.copy(
                songs = playlist.songs.map { song ->
                    song.copy(artists = song.artists.toList())
                },
            )
            isEstimatingDownload = true
            cacheScope.launch {
                try {
                    val estimate = onEstimatePlaylistDownload(playlistSnapshot.songs)
                    if (estimate != null) {
                        pendingDownloadConfirmation = PendingPlaylistDownloadConfirmation(
                            playlist = playlistSnapshot,
                            estimate = estimate,
                        )
                    }
                } finally {
                    isEstimatingDownload = false
                }
            }
        }
    }
    val songCount = playlist.songCount
    val playPlaylist: () -> Unit = {
        if (playlist.songs.isNotEmpty()) {
            if (isOfflineDegraded) {
                val startIndex = playlist.songs.firstOfflinePlayableIndexOrNull(
                    cachedSongsBySongId,
                    streamCachedSongIds,
                )
                if (startIndex != null) {
                    onPlaySongs(playlist.songs, startIndex)
                } else {
                    onOfflineSongUnavailable()
                }
            } else {
                onPlaySongs(playlist.songs, 0)
            }
        }
    }
    val shufflePlaylist: () -> Unit = {
        if (playlist.songs.isNotEmpty()) {
            val shuffled = playlist.songs.shuffled()
            if (isOfflineDegraded) {
                val startIndex = shuffled.firstOfflinePlayableIndexOrNull(
                    cachedSongsBySongId,
                    streamCachedSongIds,
                )
                if (startIndex != null) {
                    onPlaySongs(shuffled, startIndex)
                } else {
                    onOfflineSongUnavailable()
                }
            } else {
                onPlaySongs(shuffled, 0)
            }
        }
    }

    @Composable
    fun rememberDetailVisuals(): LibraryDetailArtworkVisuals {
        val artworkModel = rememberArtworkModel(server, playlist.coverArtId, null)
        val accentColor = rememberArtworkAccentColor(
            artworkModel,
            fallback = MaterialTheme.colorScheme.primary,
            harmonizeTarget = MaterialTheme.colorScheme.primary,
        )
        return LibraryDetailArtworkVisuals(
            artworkModel = artworkModel,
            accentColor = accentColor,
            trackAccentColor = accentColor.ensureContrast(
                MaterialTheme.colorScheme.surfaceContainerHighest,
                MaterialTheme.colorScheme.primary,
            ),
        )
    }

    val playlistMetaItems = listOfNotNull(
        playlist.owner,
        songCount?.let { songCountText(it) },
    )
    AdaptiveLibraryDetailLayout(
        modifier = Modifier.fillMaxSize(),
        singlePane = {
            val visuals = rememberDetailVisuals()
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = bottomContentPadding(bottomOverlayPadding),
            ) {
                item {
                    AlbumDetailHeroCard(
                        title = playlist.name,
                        artwork = visuals.artworkModel,
                        accentColor = visuals.accentColor,
                        metaItems = playlistMetaItems,
                        canPlay = playlist.songs.isNotEmpty(),
                        onPlay = playPlaylist,
                        onShuffle = shufflePlaylist,
                        cacheTask = matchingCacheTask,
                        isEstimatingCache = isEstimatingCache,
                        cacheActionEnabled = cacheActionEnabled,
                        onCache = requestCollectionCache,
                        downloadTask = heroDownloadTask,
                        isEstimatingDownload = isEstimatingDownload,
                        downloadActionEnabled = downloadActionEnabled,
                        onDownload = requestPlaylistDownload,
                        onBack = onBack,
                        playContentDescription = stringResource(R.string.library_play_playlist),
                    )
                }
                when {
                    isLoading && playlist.songs.isEmpty() -> item {
                        LoadingStateCard(stringResource(R.string.library_loading_playlist))
                    }
                    error != null && playlist.songs.isEmpty() -> item {
                        ErrorStateCard(error, onRetry = onRetry)
                    }
                    playlist.songs.isEmpty() -> item {
                        EmptyStateCard(
                            title = stringResource(R.string.browse_no_songs),
                            body = stringResource(R.string.browse_no_songs_body),
                        )
                    }
                    else -> itemsIndexed(
                        playlist.songs,
                        key = { index, song -> "${song.id}_$index" },
                    ) { index, song ->
                        val isOfflinePlayable = song.isOfflinePlayable(
                            cachedSongsBySongId,
                            streamCachedSongIds,
                        )
                        AlbumTrackRow(
                            song = song,
                            index = index,
                            useTrackNumbers = false,
                            albumArtistLabel = null,
                            cachedSong = cachedSongsBySongId[song.id],
                            isStreamCached = song.id in streamCachedSongIds,
                            isDownloading = song.id in downloadingSongIds,
                            isOfflineDegraded = isOfflineDegraded,
                            isOfflinePlayable = isOfflinePlayable,
                            isCurrent = currentPlaybackSongId == song.id,
                            isPlaying = isPlaying,
                            accentColor = visuals.trackAccentColor,
                            artworkModel = rememberArtworkModel(
                                server,
                                song.coverArtId,
                                cachedSongsBySongId[song.id],
                            ),
                            onClick = { onPlaySongs(playlist.songs, index) },
                            onMore = { onShowActions(song) },
                        )
                    }
                }
            }

        },
        twoPane = { infoModifier, contentModifier ->
            val visuals = rememberDetailVisuals()
            LibraryDetailCenteredInfoPane(
                modifier = infoModifier,
                bottomOverlayPadding = bottomOverlayPadding,
            ) {
                AlbumDetailHeroCard(
                    title = playlist.name,
                    artwork = visuals.artworkModel,
                    accentColor = visuals.accentColor,
                    metaItems = playlistMetaItems,
                    canPlay = playlist.songs.isNotEmpty(),
                    onPlay = playPlaylist,
                    onShuffle = shufflePlaylist,
                    cacheTask = matchingCacheTask,
                    isEstimatingCache = isEstimatingCache,
                    cacheActionEnabled = cacheActionEnabled,
                    onCache = requestCollectionCache,
                    downloadTask = heroDownloadTask,
                    isEstimatingDownload = isEstimatingDownload,
                    downloadActionEnabled = downloadActionEnabled,
                    onDownload = requestPlaylistDownload,
                    onBack = onBack,
                    playContentDescription = stringResource(R.string.library_play_playlist),
                )
            }
            LibraryDetailTrackPane(
                modifier = contentModifier,
                server = server,
                songs = playlist.songs,
                title = stringResource(R.string.library_tracks),
                subtitle = stringResource(R.string.library_playlist_sequence),
                loadingLabel = stringResource(R.string.library_loading_playlist),
                isLoading = isLoading,
                error = error,
                cachedSongsBySongId = cachedSongsBySongId,
                streamCachedSongIds = streamCachedSongIds,
                downloadingSongIds = downloadingSongIds,
                isOfflineDegraded = isOfflineDegraded,
                currentPlaybackSongId = currentPlaybackSongId,
                isPlaying = isPlaying,
                accentColor = visuals.trackAccentColor,
                albumArtistLabel = null,
                useSequentialNumbers = true,
                showArtwork = true,
                allowDuplicateSongs = true,
                bottomOverlayPadding = bottomOverlayPadding,
                onPlaySongs = onPlaySongs,
                onShowActions = onShowActions,
                onRetry = onRetry,
            )
        },
    )

    pendingCacheEstimate?.let { estimate ->
        CollectionStreamCacheConfirmationDialog(
            title = playlist.name,
            estimate = estimate,
            onDismiss = { pendingCacheEstimate = null },
            onConfirm = {
                pendingCacheEstimate = null
                onStartCollectionStreamCache(estimate)
            },
        )
    }
    pendingDownloadConfirmation?.let { pending ->
        PlaylistDownloadConfirmationDialog(
            title = pending.playlist.name,
            estimate = pending.estimate,
            onDismiss = { pendingDownloadConfirmation = null },
            onConfirm = {
                pendingDownloadConfirmation = null
                onStartPlaylistDownload(pending.playlist, pending.estimate)
            },
        )
    }
    if (showCancelDownloadConfirmation && matchingDownloadTask != null) {
        PlaylistDownloadCancelConfirmationDialog(
            task = matchingDownloadTask,
            onDismiss = { showCancelDownloadConfirmation = false },
            onConfirmCancel = {
                showCancelDownloadConfirmation = false
                onCancelPlaylistDownload()
            },
        )
    }
}

@Composable
fun ArtistRow(artist: ArtistSummary, onOpenArtist: (String) -> Unit) {
    val albumCount = artist.albumCount
    RowCard(
        title = artist.name,
        subtitle = if (albumCount != null) albumCountText(albumCount) else null,
        artwork = null,
        onClick = { onOpenArtist(artist.id) },
    )
}

@Composable
fun PlaylistCard(
    playlist: PlaylistSummary,
    server: ServerConfig,
    onOpenPlaylist: (String) -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val songCount = playlist.songCount
    val subtitle = listOfNotNull(
        playlist.owner,
        if (songCount != null) songCountText(songCount) else null,
    ).joinToString(" • ")
    RowCard(
        title = playlist.name,
        subtitle = subtitle,
        artwork = rememberArtworkModel(server, playlist.coverArtId, null),
        artworkRequestSizePx = THUMBNAIL_COVER_ART_SIZE_PX,
        onClick = { onOpenPlaylist(playlist.id) },
        onLongClick = onLongClick,
    )
}

@Composable
fun AlbumRow(
    album: AlbumSummary,
    server: ServerConfig,
    onOpenAlbum: (String) -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val songCount = album.songCount
    val subtitle = listOfNotNull(
        album.artistDisplayLabel(),
        album.year?.toString(),
        if (songCount != null) songCountText(songCount) else null,
    ).joinToString(" • ")
    RowCard(
        title = album.name,
        subtitle = subtitle,
        artwork = rememberArtworkModel(server, album.coverArtId, null),
        artworkRequestSizePx = THUMBNAIL_COVER_ART_SIZE_PX,
        onClick = { onOpenAlbum(album.id) },
        onLongClick = onLongClick,
    )
}

@Composable
fun ArtistShortcutCard(artist: ArtistSummary, onOpenArtist: (String) -> Unit) {
    val albumCount = artist.albumCount
    Box(
        modifier = Modifier
            .width(190.dp)
            .padding(end = 12.dp),
    ) {
        Card(
            onClick = { onOpenArtist(artist.id) },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = sakiCardContainerColor()),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (albumCount != null) {
                    Text(
                        text = releaseCountText(albumCount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumCard(
    album: AlbumSummary,
    server: ServerConfig,
    onOpenAlbum: (String) -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val shape = MaterialTheme.shapes.large
    Surface(
        modifier = Modifier
            .padding(6.dp)
            .clip(shape)
            .combinedClickable(
                onClick = { onOpenAlbum(album.id) },
                onLongClick = onLongClick?.let { callback ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        callback()
                    }
                },
            ),
        shape = shape,
        color = sakiCardContainerColor(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            ArtworkCard(
                model = rememberArtworkModel(server, album.coverArtId, null),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                cornerRadiusDp = 10,
                requestSizePx = THUMBNAIL_COVER_ART_SIZE_PX,
            )
            Text(text = album.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 10.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                text = listOfNotNull(album.artistDisplayLabel(), album.year?.toString()).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumMiniCard(
    album: AlbumSummary,
    server: ServerConfig,
    onOpenAlbum: (String) -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val shape = MaterialTheme.shapes.large
    Box(
        modifier = Modifier
            .width(148.dp)
            .padding(end = 12.dp),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .combinedClickable(
                    onClick = { onOpenAlbum(album.id) },
                    onLongClick = onLongClick?.let { callback ->
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            callback()
                        }
                    },
                ),
            shape = shape,
            color = sakiCardContainerColor(),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                ArtworkCard(
                    model = rememberArtworkModel(server, album.coverArtId, null),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                    cornerRadiusDp = 10,
                    requestSizePx = THUMBNAIL_COVER_ART_SIZE_PX,
                )
                Text(text = album.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    text = album.year?.toString() ?: album.artistDisplayLabel().orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    server: ServerConfig,
    cachedSong: CachedSong?,
    isStreamCached: Boolean,
    isDownloading: Boolean,
    isOfflineDegraded: Boolean = false,
    isOfflinePlayable: Boolean = true,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val visuals = SakiTheme.visuals
    val haptic = LocalHapticFeedback.current
    val isUnavailableOffline = isOfflineDegraded && !isOfflinePlayable
    val onSurface = MaterialTheme.colorScheme.onSurface
    val titleColor = if (isCurrent) accentColor else onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMore()
                },
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(60.dp),
            contentAlignment = Alignment.Center,
        ) {
            ArtworkCard(
                model = rememberArtworkModel(server, song.coverArtId, cachedSong),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                cornerRadiusDp = 18,
                requestSizePx = THUMBNAIL_COVER_ART_SIZE_PX,
            )
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    NowPlayingIndicator(isPlaying = isPlaying, color = Color.White)
                }
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
        ) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor.ensureContrast(MaterialTheme.colorScheme.surface, onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when {
                    cachedSong != null -> Icon(
                        Icons.Rounded.DownloadDone,
                        contentDescription = stringResource(R.string.library_downloaded_offline),
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )

                    isStreamCached -> Icon(
                        Icons.Rounded.CloudDone,
                        contentDescription = stringResource(R.string.library_stream_cached_offline),
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    isDownloading -> CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 2.dp,
                    )

                    isUnavailableOffline -> Icon(
                        Icons.Rounded.ErrorOutline,
                        contentDescription = stringResource(R.string.library_unavailable_offline),
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SongArtistAlbumLine(
                    song = song,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        IconButton(onClick = onMore) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = stringResource(R.string.library_more_actions),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = visuals.browseRowActionIconAlpha),
            )
        }
    }
}

internal fun formatSongArtistAlbumLine(song: Song): String? {
    val artistLabel = song.artistLabel()?.takeIf(String::isNotBlank)
    val albumLabel = song.album?.takeIf(String::isNotBlank)
    return listOfNotNull(artistLabel, albumLabel)
        .joinToString(" • ")
        .ifBlank { null }
}

@Composable
private fun SongArtistAlbumLine(
    song: Song,
    modifier: Modifier = Modifier,
) {
    val displayText = formatSongArtistAlbumLine(song)
        ?: stringResource(R.string.library_unknown_artist_album)
    val colors = MaterialTheme.colorScheme
    Text(
        text = displayText,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant.ensureContrast(colors.surface, colors.onSurface),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun SongActionsSheet(
    song: Song,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleDownload: () -> Unit,
    onDetails: () -> Unit,
    onQueueSong: () -> Unit,
    onOpenArtist: (() -> Unit)? = null,
    onOpenAlbum: (() -> Unit)? = null,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, shape = MaterialTheme.shapes.extraLarge) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = song.title, style = MaterialTheme.typography.headlineSmall)
            Text(
                text = song.artistAlbumLabel(),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SheetActionRow(
                icon = Icons.Rounded.SkipNext,
                title = stringResource(R.string.library_play_next),
                subtitle = stringResource(R.string.library_play_next_subtitle),
                onClick = onPlayNext,
            )
            SheetActionRow(
                icon = if (isDownloaded) Icons.Rounded.DeleteOutline else Icons.Rounded.CloudDownload,
                title = when {
                    isDownloaded -> stringResource(R.string.settings_remove_download)
                    isDownloading -> stringResource(R.string.library_downloading)
                    else -> stringResource(R.string.library_download)
                },
                subtitle = if (isDownloaded) {
                    stringResource(R.string.library_delete_cached_copy)
                } else {
                    stringResource(R.string.library_save_offline)
                },
                enabled = !isDownloading,
                onClick = onToggleDownload,
            )
            SheetActionRow(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                title = stringResource(R.string.library_add_to_queue),
                subtitle = stringResource(R.string.library_add_to_queue_subtitle),
                onClick = onQueueSong,
            )
            onOpenArtist?.let { openArtist ->
                SheetActionRow(
                    icon = Icons.Rounded.Person,
                    title = stringResource(R.string.library_go_to_artist),
                    subtitle = song.artistLabel().orEmpty(),
                    onClick = openArtist,
                )
            }
            onOpenAlbum?.let { openAlbum ->
                SheetActionRow(
                    icon = Icons.Rounded.Album,
                    title = stringResource(R.string.library_go_to_album),
                    subtitle = song.album.orEmpty(),
                    onClick = openAlbum,
                )
            }
            SheetActionRow(
                icon = Icons.Rounded.Info,
                title = stringResource(R.string.library_details),
                subtitle = stringResource(R.string.library_show_metadata),
                onClick = onDetails,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun CollectionActionsSheet(
    title: String,
    subtitle: String?,
    openLabel: String,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onOpen: () -> Unit,
    onOpenArtist: (() -> Unit)? = null,
    artistSubtitle: String? = null,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, shape = MaterialTheme.shapes.extraLarge) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.headlineSmall)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SheetActionRow(
                icon = Icons.Rounded.PlayArrow,
                title = stringResource(R.string.library_play),
                subtitle = title,
                onClick = onPlay,
            )
            SheetActionRow(
                icon = Icons.Rounded.Shuffle,
                title = stringResource(R.string.library_shuffle_play),
                subtitle = title,
                onClick = onShuffle,
            )
            onOpenArtist?.let { openArtist ->
                SheetActionRow(
                    icon = Icons.Rounded.Person,
                    title = stringResource(R.string.library_go_to_artist),
                    subtitle = artistSubtitle.orEmpty(),
                    onClick = openArtist,
                )
            }
            SheetActionRow(
                icon = Icons.Rounded.Album,
                title = openLabel,
                subtitle = subtitle.orEmpty(),
                onClick = onOpen,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun SongDetailsDialog(song: Song, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss, shape = MaterialTheme.shapes.small) {
                Text(stringResource(R.string.common_close))
            }
        },
        title = { Text(song.title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DetailLine(stringResource(R.string.detail_artist), song.artistLabel())
                DetailLine(stringResource(R.string.detail_album), song.album)
                DetailLine(stringResource(R.string.detail_track), song.track?.toString())
                DetailLine(stringResource(R.string.detail_disc), song.discNumber?.toString())
                DetailLine(stringResource(R.string.detail_genre), song.genre)
                DetailLine(stringResource(R.string.detail_bitrate), song.bitRate?.let { "$it kbps" })
                DetailLine(stringResource(R.string.detail_duration), song.durationSeconds?.let(::formatDurationSeconds))
            }
        },
    )
}

@Composable
fun NoServerBrowseState(modifier: Modifier, onManageServers: () -> Unit, onImportBackup: () -> Unit) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Card(
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = sakiCardContainerColor()),
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text = stringResource(R.string.browse_needs_server), style = MaterialTheme.typography.displaySmall)
                Text(
                    text = stringResource(R.string.browse_needs_server_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onManageServers, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.browse_add_server)) }
                    OutlinedButton(onClick = onImportBackup, shape = MaterialTheme.shapes.small) { Text(stringResource(R.string.browse_import_backup)) }
                }
            }
        }
    }
}

@Composable
fun SectionTitle(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            if (actionLabel != null && onAction != null) {
                Button(onClick = onAction, shape = MaterialTheme.shapes.small) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Text(actionLabel, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoadingStateCard(label: String) {
    Card(shape = MaterialTheme.shapes.large, colors = CardDefaults.cardColors(containerColor = sakiCardContainerColor())) {
        Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            LoadingIndicator(modifier = Modifier.size(28.dp))
            Text(text = label, modifier = Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun ErrorStateCard(
    message: String,
    onRetry: (() -> Unit)? = null,
    retryLabel: String = stringResource(R.string.common_retry),
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                Text(
                    text = message,
                    modifier = Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            if (onRetry != null) {
                FilledTonalButton(
                    onClick = onRetry,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(retryLabel)
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(title: String, body: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = sakiSubtleCardContainerColor()),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Text(text = body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowCard(
    title: String,
    subtitle: String?,
    artwork: Any?,
    artworkRequestSizePx: Int? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val visuals = SakiTheme.visuals
    val haptic = LocalHapticFeedback.current
    val shape = MaterialTheme.shapes.large
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick?.let { callback ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        callback()
                    }
                },
            ),
        shape = shape,
        color = sakiSubtleCardContainerColor(),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (artwork != null) {
                ArtworkCard(
                    model = artwork,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    cornerRadiusDp = 10,
                    requestSizePx = artworkRequestSizePx,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (artwork != null) 12.dp else 0.dp),
            ) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = visuals.browseRowNavigationIconAlpha),
            )
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape),
        shape = shape,
        color = sakiTonalContainerColor(),
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
            Column(modifier = Modifier.padding(start = 14.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                if (subtitle.isNotBlank()) {
                    Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String?) {
    val unknown = stringResource(R.string.detail_unknown)
    Text(
        text = stringResource(
            R.string.detail_line_format,
            label,
            value.orEmpty().ifBlank { unknown },
        ),
        style = MaterialTheme.typography.bodyLarge,
    )
}

@Composable
private fun albumCountText(count: Int): String =
    pluralStringResource(R.plurals.library_album_count, count, count)

@Composable
private fun songCountText(count: Int): String =
    pluralStringResource(R.plurals.library_song_count, count, count)

@Composable
private fun releaseCountText(count: Int): String =
    pluralStringResource(R.plurals.library_release_count, count, count)

private fun formatDurationSeconds(durationSeconds: Int): String {
    val minutes = durationSeconds / 60
    val seconds = durationSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

private fun Song.artistRefsForDisplay(): List<ArtistRef> {
    if (artists.isNotEmpty()) return artists
    val fallbackName = artist?.takeIf(String::isNotBlank) ?: return emptyList()
    return listOf(ArtistRef(id = artistId.orEmpty(), name = fallbackName))
}

private fun Song.artistLabel(): String? {
    return artistRefsForDisplay().artistNamesLabel()
}

private fun Song.artistAlbumLabel(): String {
    return listOfNotNull(artistLabel(), album?.takeIf(String::isNotBlank))
        .joinToString(" • ")
}

private fun AlbumSummary.artistDisplayLabel(): String? {
    return artists.artistNamesLabel() ?: artist
}

private fun Album.artistDisplayLabel(): String? {
    return artists.artistNamesLabel() ?: artist
}

private fun List<ArtistRef>.artistNamesLabel(): String? {
    return joinToString(" / ") { it.name }
        .ifBlank { null }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun CompactPlaylistDetailHeroPreview() {
    SakiAndroidTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.padding(16.dp)) {
                CompactAlbumDetailHeroCard(
                    title = "Late Night City Pop & Synthwave Essentials Collection",
                    artwork = null,
                    metaItems = listOf("Nagisa", "48 songs"),
                    canPlay = true,
                    onPlay = {},
                    onShuffle = {},
                    cacheTask = null,
                    isEstimatingCache = false,
                    cacheActionEnabled = true,
                    onCache = {},
                    downloadTask = PlaylistDownloadTask(
                        workId = "preview-work",
                        createdAtMillis = 0L,
                        serverId = 1L,
                        sourceKey = "preview",
                        title = "Late Night City Pop",
                        quality = org.hdhmc.saki.domain.model.StreamQuality.ORIGINAL,
                        totalSongCount = 48,
                        processedSongCount = 48,
                        downloadedSongCount = 48,
                        status = PlaylistDownloadTaskStatus.COMPLETED,
                    ),
                    isEstimatingDownload = false,
                    downloadActionEnabled = true,
                    onDownload = {},
                    onBack = {},
                    accentColor = MaterialTheme.colorScheme.primary,
                    playContentDescription = "Play playlist",
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 760)
@Composable
private fun WideAlbumDetailHeroPreview() {
    SakiAndroidTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(modifier = Modifier.padding(16.dp)) {
                WideAlbumDetailHeroCard(
                    title = "Timeless Horizon (2024 Deluxe Edition)",
                    artwork = null,
                    artworkWidth = 220.dp,
                    metaItems = listOf("Haruka Nakamura", "2024", "18 songs"),
                    canPlay = true,
                    onPlay = {},
                    onShuffle = {},
                    cacheTask = null,
                    isEstimatingCache = false,
                    cacheActionEnabled = true,
                    onCache = {},
                    downloadTask = null,
                    isEstimatingDownload = false,
                    downloadActionEnabled = false,
                    onDownload = null,
                    onBack = {},
                    accentColor = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun BrowseCardsAndErrorStatesPreview() {
    val previewServer = ServerConfig(
        id = 1L,
        name = "Home Navidrome",
        username = "mewn",
        password = "",
        endpoints = emptyList(),
    )
    SakiAndroidTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ErrorStateCard(
                    message = "Unable to connect to the server while refreshing albums.",
                    onRetry = {},
                )
                RowCard(
                    title = "A Very Long Album Name That Should Stay Balanced With Dense Typography",
                    subtitle = "Artist Name • 2024 • 12 songs",
                    artwork = null,
                    onClick = {},
                )
                AlbumTrackRow(
                    song = Song(
                        id = "s1",
                        parentId = null,
                        title = "Midnight Rain (Remastered)",
                        album = "Nightscapes",
                        albumId = "al1",
                        artist = "Artist A",
                        artistId = "a1",
                        artists = listOf(
                            ArtistRef(id = "a1", name = "Artist A"),
                            ArtistRef(id = "a2", name = "Artist B"),
                        ),
                        coverArtId = null,
                        durationSeconds = 248,
                        track = 1,
                        discNumber = 1,
                        year = null,
                        genre = null,
                        bitRate = null,
                        sampleRate = null,
                        suffix = null,
                        contentType = null,
                        sizeBytes = null,
                        path = null,
                        created = null,
                    ),
                    index = 0,
                    useTrackNumbers = true,
                    albumArtistLabel = null,
                    cachedSong = null,
                    isStreamCached = true,
                    isDownloading = false,
                    isCurrent = false,
                    isPlaying = false,
                    accentColor = MaterialTheme.colorScheme.primary,
                    artworkModel = null,
                    onClick = {},
                    onMore = {},
                )
                AlbumCard(
                    album = AlbumSummary(
                        id = "al-1",
                        name = "City Reflections",
                        artist = "Kaze",
                        artistId = null,
                        coverArtId = null,
                        songCount = 10,
                        durationSeconds = null,
                        year = 2023,
                        genre = null,
                        created = null,
                    ),
                    server = previewServer,
                    onOpenAlbum = {},
                )
            }
        }
    }
}
