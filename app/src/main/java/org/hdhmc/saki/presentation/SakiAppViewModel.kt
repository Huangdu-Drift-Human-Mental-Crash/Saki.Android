package org.hdhmc.saki.presentation

import android.util.Log
import androidx.compose.material3.SnackbarDuration
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import org.hdhmc.saki.R
import org.hdhmc.saki.data.remote.EndpointSelector
import org.hdhmc.saki.data.repository.ConfigBackupManager
import org.hdhmc.saki.data.repository.ImportResult
import org.hdhmc.saki.data.repository.writeBackup
import org.hdhmc.saki.data.download.PlaylistDownloadCoordinator
import org.hdhmc.saki.presentation.library.AlbumDetailState
import org.hdhmc.saki.presentation.library.ArtistDetailState
import org.hdhmc.saki.presentation.library.BrowseNavRoute
import org.hdhmc.saki.presentation.library.PlaylistDetailState
import org.hdhmc.saki.presentation.library.buildOfflineAwarePlaybackQueue
import org.hdhmc.saki.presentation.library.onLoadFailure
import org.hdhmc.saki.presentation.library.onOfflineDegraded
import org.hdhmc.saki.presentation.library.pushBrowseRoute
import org.hdhmc.saki.domain.model.Album
import org.hdhmc.saki.domain.model.AlacDecoderMode
import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.AlbumViewMode
import org.hdhmc.saki.domain.model.AppLanguage
import org.hdhmc.saki.domain.model.AppPreferences
import org.hdhmc.saki.domain.model.ThemeMode
import org.hdhmc.saki.domain.model.SakiPaletteStyle
import org.hdhmc.saki.domain.model.AlbumSummary
import org.hdhmc.saki.domain.model.Artist
import org.hdhmc.saki.domain.model.ArtistImageCoverage
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.computeArtistImageCoverage
import org.hdhmc.saki.domain.model.belongsToArtistInAlbum
import org.hdhmc.saki.domain.model.CacheStorageSummary
import org.hdhmc.saki.domain.model.CachedArtistDetail
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.DownloadRemovalTarget
import org.hdhmc.saki.domain.model.CollectionStreamCacheEstimate
import org.hdhmc.saki.domain.model.CollectionStreamCacheTask
import org.hdhmc.saki.domain.model.DEFAULT_SONGS_PAGE_SIZE
import org.hdhmc.saki.domain.model.DEFAULT_THEME_SEED_KEY
import org.hdhmc.saki.domain.model.DefaultBrowseTab
import org.hdhmc.saki.domain.model.indexingLocale
import org.hdhmc.saki.domain.model.LibraryIndexes
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshot
import org.hdhmc.saki.domain.model.LocalPlayQueueSnapshotSourceType
import org.hdhmc.saki.domain.model.regroupByLocale
import org.hdhmc.saki.domain.model.PlaybackProgressState
import org.hdhmc.saki.domain.model.PlaybackPreferences
import org.hdhmc.saki.domain.model.PlaybackQueueItem
import org.hdhmc.saki.domain.model.OriginalPlaybackFailureAction
import org.hdhmc.saki.domain.model.PlaybackSessionState
import org.hdhmc.saki.domain.model.QueueOccurrence
import org.hdhmc.saki.domain.model.Playlist
import org.hdhmc.saki.domain.model.PlaylistDownloadEstimate
import org.hdhmc.saki.domain.model.PlaylistDownloadTask
import org.hdhmc.saki.domain.model.PlaylistSummary
import org.hdhmc.saki.domain.model.SearchResults
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.sameConnectionAs
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.SongFeedType
import org.hdhmc.saki.domain.model.SongLyrics
import org.hdhmc.saki.domain.model.SoundBalancingMode
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.model.TextScale
import org.hdhmc.saki.domain.model.withoutUnknownAlbumPlaceholders
import org.hdhmc.saki.domain.model.withVisibleDetailAlbums
import org.hdhmc.saki.domain.repository.AppPreferencesRepository
import org.hdhmc.saki.domain.repository.CachedSongRepository
import org.hdhmc.saki.domain.repository.LibraryCacheRepository
import org.hdhmc.saki.domain.repository.nextLibraryRefreshTime
import org.hdhmc.saki.domain.repository.LocalPlayQueueRepository
import org.hdhmc.saki.domain.repository.PlaybackManager
import org.hdhmc.saki.domain.repository.QueueRemoval
import org.hdhmc.saki.playback.LyricsHolder
import org.hdhmc.saki.playback.AlacSystemDecoderSupport
import org.hdhmc.saki.domain.repository.PlaybackPreferencesRepository
import org.hdhmc.saki.domain.repository.ServerConfigRepository
import org.hdhmc.saki.domain.repository.SubsonicRepository
import org.hdhmc.saki.domain.repository.StreamCacheRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import android.icu.text.Collator
import java.util.Locale

private const val ALBUMS_PAGE_SIZE = 36
private const val SORTED_ALBUMS_PAGE_SIZE = 240
private const val RANDOM_SONGS_FEED_SIZE = 200
private const val PLAYLIST_DETAIL_PREFETCH_LIMIT = 12
private const val PLAYLIST_DETAIL_PREFETCH_MAX_SONGS = 500
private const val SONG_METADATA_SYNC_PAGE_SIZE = 500
private const val SONGS_DISPLAY_WINDOW_SIZE = 5_000
private const val DEFERRED_STREAM_CACHE_SUMMARY_REFRESH_MS = 5_000L

internal suspend fun <T> Flow<PlaybackPreferences>.withReadyImageCache(access: () -> T): T {
    first()
    return withContext(Dispatchers.IO) { access() }
}

internal suspend fun clearImageCaches(clearDisk: () -> Unit, clearMemory: () -> Unit) = withContext(Dispatchers.IO) {
    try {
        clearDisk()
    } finally {
        clearMemory()
    }
}

internal fun Flow<List<ServerConfig>>.afterInitialPreferences(state: StateFlow<SakiAppUiState>) =
    combine(state.filter { it.isAppReady }.take(1)) { servers, _ -> servers }

internal suspend fun EndpointSelector.runStartupProbe(
    server: ServerConfig,
    isCurrent: () -> Boolean,
    updateStatus: (settledProbeServerId: Long?) -> Unit,
    restore: (online: Boolean) -> Unit,
    refresh: () -> Unit,
) {
    fun isCurrentSession() = isCurrent() && isCurrentConnection(server)
    val completed = probeAll(server) { reached ->
        if (!isCurrentSession()) return@probeAll
        updateStatus(null)
        val online = (reached != null || getActiveEndpointId(server.id) != null) && !isOfflineDegraded(server.id)
        restore(online)
        if (online) refresh()
    }
    if (completed && isCurrentSession()) updateStatus(server.id)
}

internal fun SakiAppUiState.selectedServerFor(servers: List<ServerConfig>): Long? {
    val preferred = selectedServerId ?: appPreferences.lastSelectedServerId
    return servers.firstOrNull { it.id == preferred }?.id ?: servers.firstOrNull()?.id
}

@HiltViewModel
class SakiAppViewModel @Inject constructor(
    @param:dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val appPreferencesRepository: AppPreferencesRepository,
    private val serverConfigRepository: ServerConfigRepository,
    private val subsonicRepository: SubsonicRepository,
    private val cachedSongRepository: CachedSongRepository,
    private val playlistDownloadCoordinator: PlaylistDownloadCoordinator,
    private val streamCacheRepository: StreamCacheRepository,
    private val playbackPreferencesRepository: PlaybackPreferencesRepository,
    private val libraryCacheRepository: LibraryCacheRepository,
    private val localPlayQueueRepository: LocalPlayQueueRepository,
    private val playbackManager: PlaybackManager,
    private val lyricsHolder: LyricsHolder,
    private val endpointSelector: EndpointSelector,
    private val configBackupManager: ConfigBackupManager,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(SakiAppUiState())
    private val snackbarMessages = MutableSharedFlow<SnackbarMessage>(extraBufferCapacity = 64)
    internal val queueUndo = QueueUndoSnackbar(viewModelScope, ::undoQueueRemoval)
    private val openNowPlayingRequestsFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val systemAlacDecoderSupported = MutableStateFlow<Boolean?>(null)
    private var lastLoadedServerId: Long? = null
    private var appliedDefaultBrowsePreference = false
    private var deferredStreamCacheSummaryJob: Job? = null
    private var imageCacheSummaryJob: Job? = null
    private var songMetadataJob: Job? = null
    private var startupProbeJob: Job? = null
    private val downloads = mutableMapOf<Pair<Long, String>, Job>()
    private var lastReportedPlaybackFailureEventId = 0L
    private val requestLifecycle = BrowseRequestLifecycle()
    private val playbackRequests = PlaybackRequests(viewModelScope)
    private var cachedContentLoadJob: Job? = null
    private var artistsLoadJob: Job? = null
    private var playlistsLoadJob: Job? = null
    private var randomSongsLoadJob: Job? = null
    private val albumFeedRefreshJobs = mutableMapOf<AlbumListType, Job>()
    private val albumFeedLoadMoreJobs = mutableMapOf<AlbumListType, Job>()
    private val sortedAlbumPrefetchJobs = mutableMapOf<AlbumListType, Job>()
    private var songsRefreshJob: Job? = null
    private var songsLoadMoreJob: Job? = null
    private var songsLoadPreviousJob: Job? = null
    private val detailLoadJobs = mutableMapOf<BrowseNavRoute, Job>()
    private val searchCoordinator = BrowseSearchCoordinator(
        scope = viewModelScope,
        debounceMs = 350L,
    ) { request ->
        performSearch(requestId = request.requestId, query = request.query)
    }

    private val mutableEndpointStatus = MutableStateFlow(EndpointStatus())
    val endpointStatus: StateFlow<EndpointStatus> = mutableEndpointStatus.asStateFlow()

    val uiState = mutableUiState.asStateFlow()
    val rootUiState: StateFlow<SakiRootUiState> = mutableUiState
        .map(SakiAppUiState::toRootUiState)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, mutableUiState.value.toRootUiState())
    val browseUiState: StateFlow<SakiBrowseUiState> = mutableUiState
        .map(SakiAppUiState::toBrowseUiState)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, mutableUiState.value.toBrowseUiState())
    val browsePlaybackUiState: StateFlow<SakiBrowsePlaybackUiState> = mutableUiState
        .map(SakiAppUiState::toBrowsePlaybackUiState)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, mutableUiState.value.toBrowsePlaybackUiState())
    val browseAvailabilityUiState: StateFlow<SakiBrowseAvailabilityUiState> = mutableUiState
        .map(SakiAppUiState::toBrowseAvailabilityUiState)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, mutableUiState.value.toBrowseAvailabilityUiState())
    val settingsUiState: StateFlow<SakiSettingsUiState> = combine(
        mutableUiState,
        systemAlacDecoderSupported,
    ) { state, isSystemAlacDecoderSupported ->
        state.toSettingsUiState(isSystemAlacDecoderSupported)
    }
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            mutableUiState.value.toSettingsUiState(isSystemAlacDecoderSupported = null),
        )
    val capsuleUiState: StateFlow<SakiCapsuleUiState> = mutableUiState
        .map(SakiAppUiState::toCapsuleUiState)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, mutableUiState.value.toCapsuleUiState())
    val nowPlayingUiState: StateFlow<SakiNowPlayingUiState> = mutableUiState
        .map(SakiAppUiState::toNowPlayingUiState)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, mutableUiState.value.toNowPlayingUiState())
    val playbackProgress: StateFlow<PlaybackProgressState> = playbackManager.playbackProgress
    val messages = snackbarMessages.asSharedFlow()
    val openNowPlayingRequests = openNowPlayingRequestsFlow.asSharedFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            systemAlacDecoderSupported.value = AlacSystemDecoderSupport.isSupported
        }
        viewModelScope.launch {
            endpointSelector.probeVersion.collectLatest { refreshEndpointStatus() }
        }
        viewModelScope.launch {
            playbackPreferencesRepository.observePreferences().first()
            appPreferencesRepository.observePreferences().collectLatest { preferences ->
                val previousState = mutableUiState.value
                val shouldApplyDefaultBrowse = !appliedDefaultBrowsePreference
                val shouldRegroupIndexes = previousState.appPreferences.language != preferences.language
                val indexingLocale = preferences.language.indexingLocale()
                val regroupedLibraryIndexes = if (shouldRegroupIndexes) {
                    withContext(Dispatchers.Default) {
                        previousState.libraryIndexes?.regroupByLocale(indexingLocale)
                    }
                } else {
                    previousState.libraryIndexes
                }
                val sortedAlbumFeeds = if (shouldRegroupIndexes) {
                    previousState.albumFeeds.sortAlbumsForLocaleOnDefault(
                        locale = indexingLocale,
                        ignoredArticles = previousState.libraryIndexes?.ignoredArticles,
                    )
                } else {
                    previousState.albumFeeds
                }
                if (shouldApplyDefaultBrowse) {
                    appliedDefaultBrowsePreference = true
                }
                mutableUiState.update { state ->
                    val canApplyRegroupedContent = shouldRegroupIndexes &&
                        state.appPreferences.language == previousState.appPreferences.language &&
                        state.libraryIndexes === previousState.libraryIndexes &&
                        state.albumFeeds === previousState.albumFeeds
                    state.copy(
                        isAppReady = true,
                        textScale = preferences.textScale,
                        appPreferences = preferences,
                        libraryIndexes = if (canApplyRegroupedContent) {
                            regroupedLibraryIndexes
                        } else {
                            state.libraryIndexes
                        },
                        albumFeeds = if (canApplyRegroupedContent) {
                            sortedAlbumFeeds
                        } else {
                            state.albumFeeds
                        },
                        selectedBrowseSection = if (shouldApplyDefaultBrowse) {
                            preferences.defaultBrowseTab.toBrowseSection()
                        } else {
                            state.selectedBrowseSection
                        },
                        selectedAlbumFeed = if (shouldApplyDefaultBrowse) {
                            preferences.defaultAlbumFeed
                        } else {
                            state.selectedAlbumFeed
                        },
                    )
                }
                // Apply saved locale when preference changes (no-ops if already matching)
                val locales = if (preferences.language == AppLanguage.SYSTEM) {
                    androidx.core.os.LocaleListCompat.getEmptyLocaleList()
                } else {
                    androidx.core.os.LocaleListCompat.forLanguageTags(preferences.language.tag)
                }
                if (androidx.appcompat.app.AppCompatDelegate.getApplicationLocales() != locales) {
                    androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(locales)
                }
                if (previousState.appPreferences.hideMergedArtists != preferences.hideMergedArtists) {
                    uiState.value.selectedServerId?.let { refreshCachedArtistIndex(it) }
                }
            }
        }

        viewModelScope.launch {
            serverConfigRepository.observeServerConfigs().afterInitialPreferences(uiState).collect { servers ->
                handleServerConfigsChanged(servers)
            }
        }

        viewModelScope.launch {
            cachedSongRepository.observeCachedSongs().collectLatest { songs ->
                mutableUiState.update { state ->
                    state.copy(cachedSongs = songs)
                }
                refreshCacheStorageSummary(uiState.value.selectedServerId)
            }
        }

        viewModelScope.launch {
            streamCacheRepository.observeCacheVersion().collectLatest {
                if (it > 0L) {
                    scheduleStreamCacheStorageSummaryRefresh(uiState.value.selectedServerId, delayMs = 500L)
                }
            }
        }

        viewModelScope.launch {
            streamCacheRepository.observeCollectionCacheTask().collectLatest { task ->
                mutableUiState.update { state ->
                    state.copy(collectionStreamCacheTask = task)
                }
            }
        }

        viewModelScope.launch {
            playlistDownloadCoordinator.observeTasks().collectLatest { tasks ->
                mutableUiState.update { state ->
                    state.copy(
                        playlistDownloadTasksBySourceKey = tasks.tasksBySourceKey,
                        activePlaylistDownloadTask = tasks.activeTask,
                    )
                }
            }
        }

        viewModelScope.launch {
            playbackManager.playbackState.collectLatest { playbackState ->
                mutableUiState.update { state ->
                    state.copy(playbackState = playbackState)
                }
                playbackState.failure
                    ?.takeIf { failure -> failure.eventId > lastReportedPlaybackFailureEventId }
                    ?.let { failure ->
                        lastReportedPlaybackFailureEventId = failure.eventId
                        snackbarMessages.emit(
                            SnackbarMessage(
                                text = failure.toUiText(),
                                duration = SnackbarDuration.Long,
                            ),
                        )
                    }
            }
        }

        // Fetch lyrics when current track changes
        viewModelScope.launch {
            playbackManager.playbackState
                .map { state ->
                    val activeItem = state.currentItem
                        ?: state.queue.getOrNull(state.currentIndex)
                    activeItem?.let {
                        val sid = it.serverId ?: return@let null
                        sid to it.songId
                    }
                }
                .distinctUntilChanged()
                .collectLatest { pair ->
                    if (pair == null) {
                        mutableUiState.update { it.copy(currentLyricsState = NowPlayingLyricsState()) }
                        lyricsHolder.update(null)
                        return@collectLatest
                    }
                    val (serverId, songId) = pair
                    // Clear Bluetooth AVRCP lyrics immediately so previous-track lines are never broadcast.
                    lyricsHolder.update(null)
                    mutableUiState.update {
                        it.copy(
                            currentLyricsState = NowPlayingLyricsState(
                                serverId = serverId,
                                songId = songId,
                                lyrics = null,
                                isLoading = true,
                            ),
                        )
                    }
                    val lyrics = try {
                        subsonicRepository.getLyrics(serverId, songId).data
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Lyrics not available — resolve cleanly as empty/null.
                        null
                    }
                    mutableUiState.update {
                        it.copy(
                            currentLyricsState = NowPlayingLyricsState(
                                serverId = serverId,
                                songId = songId,
                                lyrics = lyrics,
                                isLoading = false,
                            ),
                        )
                    }
                    lyricsHolder.update(lyrics)
                }
        }

        viewModelScope.launch {
            playbackPreferencesRepository.observePreferences()
                .map { preferences -> preferences.streamQuality }
                .distinctUntilChanged()
                .collectLatest {
                    refreshCacheStorageSummary(uiState.value.selectedServerId)
                }
        }
    }

    fun selectBrowseSection(section: BrowseSection) {
        mutableUiState.update { state ->
            state.copy(selectedBrowseSection = section)
        }
        val serverId = uiState.value.selectedServerId ?: return
        loadBrowseSectionIfNeeded(serverId, section)
    }

    private fun loadBrowseSectionIfNeeded(serverId: Long, section: BrowseSection) {
        when (section) {
            BrowseSection.ARTISTS -> if (
                uiState.value.libraryIndexes == null ||
                (!uiState.value.hasLoadedArtistsFromNetwork && !endpointStatus.value.isOfflineDegraded)
            ) {
                loadArtists(serverId)
            }
            BrowseSection.ALBUMS -> if (uiState.value.albums.isEmpty()) loadAlbums(serverId, uiState.value.selectedAlbumFeed)
            BrowseSection.PLAYLISTS -> if (uiState.value.playlists.isEmpty()) loadPlaylists(serverId)
            BrowseSection.SONGS -> if (
                uiState.value.songs.isEmpty() ||
                (!uiState.value.hasLoadedSongsFromNetwork && !endpointStatus.value.isOfflineDegraded)
            ) {
                loadSongs(serverId)
            }
        }
    }

    fun setSearchActive(active: Boolean) {
        if (active) {
            mutableUiState.update { state ->
                state.copy(isSearchActive = true)
            }
            return
        }

        searchCoordinator.clear()
        mutableUiState.update { state ->
            state.copy(
                isSearchActive = false,
                searchQuery = "",
                searchResults = SearchResults(),
                isSearchLoading = false,
                searchError = null,
            )
        }
    }

    fun updateSearchQuery(query: String) {
        val trimmed = query.trim()
        mutableUiState.update { state ->
            if (trimmed.isEmpty()) {
                state.copy(
                    isSearchActive = true,
                    searchQuery = query,
                    searchResults = SearchResults(),
                    isSearchLoading = false,
                    searchError = null,
                )
            } else {
                state.copy(
                    isSearchActive = true,
                    searchQuery = query,
                )
            }
        }
        if (trimmed.isEmpty()) {
            searchCoordinator.clear()
        } else {
            searchCoordinator.submitTyping(query)
        }
    }

    fun removeRecentSearchQuery(query: String) {
        viewModelScope.launch {
            runCatching { appPreferencesRepository.removeRecentSearchQuery(query) }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w("SakiApp", "Failed to remove recent search query", throwable)
                }
        }
    }

    fun clearRecentSearchQueries() {
        viewModelScope.launch {
            runCatching { appPreferencesRepository.clearRecentSearchQueries() }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w("SakiApp", "Failed to clear recent search queries", throwable)
                }
        }
    }

    fun updateTextScale(textScale: TextScale) {
        viewModelScope.launch {
            runCatching {
                appPreferencesRepository.updateTextScale(textScale)
            }.onSuccess {
                snackbarMessages.emit(
                    SnackbarMessage(UiText.resource(R.string.message_text_size_set, UiText.resource(textScale.labelRes()))),
                )
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_update_text_size)))
            }
        }
    }

    fun updateLanguage(language: AppLanguage) {
        viewModelScope.launch {
            runCatching {
                appPreferencesRepository.updateLanguage(language)
            }
        }
    }

    private fun currentIndexingLocale(): Locale =
        uiState.value.appPreferences.language.indexingLocale()

    fun updateThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            runCatching { appPreferencesRepository.updateThemeMode(themeMode) }
        }
    }

    fun updateThemeSeed(seedKey: String) {
        viewModelScope.launch {
            appPreferencesRepository.updateThemeSeed(seedKey)
        }
    }

    fun updatePaletteStyle(style: SakiPaletteStyle) {
        viewModelScope.launch {
            appPreferencesRepository.updatePaletteStyle(style)
        }
    }

    fun updateAlbumViewMode(mode: AlbumViewMode) {
        viewModelScope.launch {
            appPreferencesRepository.updateAlbumViewMode(mode)
        }
    }

    fun updateDefaultBrowseTab(tab: DefaultBrowseTab) {
        viewModelScope.launch {
            appPreferencesRepository.updateDefaultBrowseTab(tab)
        }
    }

    fun updateDefaultAlbumFeed(feed: AlbumListType) {
        viewModelScope.launch {
            appPreferencesRepository.updateDefaultAlbumFeed(feed)
        }
    }

    fun updateSongsPageSize(pageSize: Int) {
        viewModelScope.launch {
            appPreferencesRepository.updateSongsPageSize(pageSize)
        }
    }

    fun updateHideMergedArtists(enabled: Boolean) {
        viewModelScope.launch {
            appPreferencesRepository.updateHideMergedArtists(enabled)
        }
    }

    fun updateShowArtistListImages(enabled: Boolean) {
        viewModelScope.launch {
            appPreferencesRepository.updateShowArtistListImages(enabled)
        }
    }

    fun openArtistFromPlayback(
        serverId: Long?,
        artistId: String?,
    ) {
        if (serverId == null || artistId.isNullOrBlank()) return

        if (uiState.value.selectedServerId != serverId) {
            selectServer(serverId)
        }
        cancelAllDetailLoadJobs()
        mutableUiState.update {
            it.copy(
                browseStack = listOf(BrowseNavRoute.Root),
                artistDetails = emptyMap(),
                albumDetails = emptyMap(),
                playlistDetails = emptyMap(),
            )
        }
        openArtist(artistId)
    }

    fun openAlbumFromPlayback(
        serverId: Long?,
        albumId: String?,
    ) {
        if (serverId == null || albumId.isNullOrBlank()) return

        if (uiState.value.selectedServerId != serverId) {
            selectServer(serverId)
        }
        cancelAllDetailLoadJobs()
        mutableUiState.update {
            it.copy(
                browseStack = listOf(BrowseNavRoute.Root),
                artistDetails = emptyMap(),
                albumDetails = emptyMap(),
                playlistDetails = emptyMap(),
            )
        }
        openAlbum(albumId)
    }

    fun selectServer(serverId: Long) {
        val previousServerId = uiState.value.selectedServerId
        if (previousServerId == serverId) return
        val server = uiState.value.servers.find { it.id == serverId } ?: return

        requestLifecycle.advanceServerSession()
        cancelAllBrowseLoadJobs()
        clearSearchState()
        mutableUiState.update { state ->
            state.resetBrowseStateForServer(serverId = serverId, downloadingSongIds = downloadsFor(serverId))
        }
        endpointSelector.registerServer(server)
        refreshEndpointStatus(settledProbeServerId = null)
        startInitialProbe(server)
        viewModelScope.launch {
            persistServerSelection(serverId)
            refreshCacheStorageSummary(serverId)
        }
        scheduleStreamCacheStorageSummaryRefresh(serverId)
        loadCachedContent(serverId)
        loadServerContent(serverId, forceRefresh = true)
    }

    fun selectAlbumFeed(type: AlbumListType) {
        val serverId = uiState.value.selectedServerId ?: return
        mutableUiState.update { state ->
            state.copy(
                selectedAlbumFeed = type,
                albumFeeds = state.albumFeeds.updateFeed(type) { feedState ->
                    feedState.copy(
                        isLoadingMore = false,
                        error = null,
                        loadMoreError = null,
                        failedLoadMoreOffset = null,
                    )
                },
            )
        }
        loadAlbums(serverId, type)
    }

    fun retryLoadMoreAlbums() {
        loadMoreAlbums(isRetry = true)
    }

    fun loadMoreAlbums(isRetry: Boolean = false) {
        val state = uiState.value
        val serverId = state.selectedServerId ?: return
        val type = state.selectedAlbumFeed
        val feedState = state.albumFeedState(type)
        val pageSize = type.albumFeedPageSize()
        if (
            !feedState.canLoadMoreAlbums(
                type = type,
                isPrefetchActive = sortedAlbumPrefetchJobs[type]?.isActive == true,
                isRetry = isRetry,
            )
        ) {
            return
        }
        val offset = feedState.offset
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        val feedGeneration = requestLifecycle.albumFeedGeneration(type)
        albumFeedLoadMoreJobs.remove(type)?.cancel()

        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                mutableUiState.update { current ->
                    if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                        return@update current
                    }
                    current.copy(
                        albumFeeds = current.albumFeeds.updateFeed(type) {
                            it.copy(
                                isLoadingMore = true,
                                error = null,
                                loadMoreError = null,
                                failedLoadMoreOffset = null,
                            )
                        },
                    )
                }

                runCatching {
                    subsonicRepository.getAlbumList(
                        serverId = serverId,
                        type = type,
                        size = pageSize,
                        offset = offset,
                    ).data
                }.onSuccess { page ->
                    if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                        return@onSuccess
                    }
                    val current = uiState.value
                    val currentFeed = current.albumFeedState(type)
                    val visiblePage = page.withoutUnknownAlbumPlaceholders()
                    val mergedAlbums = (currentFeed.albums + visiblePage)
                        .distinctBy(AlbumSummary::id)
                        .sortedForAlbumFeedOnDefault(
                            type = type,
                            locale = current.appPreferences.language.indexingLocale(),
                            ignoredArticles = current.libraryIndexes?.ignoredArticles,
                        )
                    if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                        return@onSuccess
                    }
                    mutableUiState.update { latest ->
                        if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                            return@update latest
                        }
                        latest.copy(
                            albumFeeds = latest.albumFeeds.updateFeed(type) {
                                it.copy(
                                    albums = mergedAlbums,
                                    offset = offset + page.size,
                                    hasMore = page.size >= pageSize,
                                    isLoadingMore = false,
                                    error = null,
                                    loadMoreError = null,
                                    failedLoadMoreOffset = null,
                                )
                            },
                        )
                    }
                    runCatching { libraryCacheRepository.saveAlbums(serverId, type, mergedAlbums) }
                        .onFailure { Log.w("SakiApp", "Failed to cache albums", it) }
                    if (
                        isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration) &&
                        type.supportsAlbumFastScroll() &&
                        page.size >= pageSize
                    ) {
                        startSortedAlbumPrefetch(
                            serverId = serverId,
                            sessionGeneration = sessionGeneration,
                            type = type,
                            feedGeneration = feedGeneration,
                            pageSize = pageSize,
                        )
                    }
                }.onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    if (isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                        val errorText = throwable.localizedOr(R.string.error_load_albums)
                        var hasExisting = false
                        mutableUiState.update { current ->
                            if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                                return@update current
                            }
                            hasExisting = current.albumFeedState(type).albums.isNotEmpty()
                            current.copy(
                                albumFeeds = current.albumFeeds.updateFeed(type) {
                                    it.copy(
                                        isLoadingMore = false,
                                        error = if (hasExisting) null else errorText,
                                        loadMoreError = if (hasExisting) errorText else null,
                                        failedLoadMoreOffset = if (hasExisting) offset else null,
                                    )
                                },
                            )
                        }
                        if (hasExisting && !endpointStatus.value.isOfflineDegraded && isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                            snackbarMessages.emit(SnackbarMessage(errorText))
                        }
                    }
                }
            } finally {
                if (albumFeedLoadMoreJobs[type] === currentJob) {
                    albumFeedLoadMoreJobs.remove(type)
                }
            }
        }
        albumFeedLoadMoreJobs[type] = job
    }

    fun retryLoadMoreSongs() {
        loadMoreSongs(isRetry = true)
    }

    fun loadMoreSongs(isRetry: Boolean = false) {
        val state = uiState.value
        val serverId = state.selectedServerId ?: return
        if (!state.canLoadMoreSongs(isRetry = isRetry)) {
            return
        }
        val pageSize = state.appPreferences.songsPageSize
        val offset = state.songsOffset + state.songs.size
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        val songsGeneration = requestLifecycle.songsFeedGeneration
        songsLoadMoreJob?.cancel()

        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                mutableUiState.update {
                    if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                        return@update it
                    }
                    it.copy(
                        isSongsLoadingMore = true,
                        songsError = null,
                        songsLoadMoreError = null,
                        failedSongsLoadMoreOffset = null,
                    )
                }

                val cachedAt = nextLibraryRefreshTime()
                try {
                    var loadedFromNetwork = false
                    val page = if (endpointStatus.value.isOfflineDegraded) {
                        loadCachedSongsPage(serverId, offset, pageSize)
                    } else {
                        try {
                            fetchSongsPage(serverId, offset, cachedAt, pageSize).also {
                                loadedFromNetwork = true
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (networkError: Throwable) {
                            val cachedPage = loadCachedSongsPage(serverId, offset, pageSize)
                            if (cachedPage.songs.isEmpty()) throw networkError
                            cachedPage
                        }
                    }
                    if (isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                        mutableUiState.update { current ->
                            if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                                return@update current
                            }
                            val existingSongIds = current.songs.mapTo(HashSet(current.songs.size)) { it.id }
                            val newSongs = page.songs.excludingKnownSongIds(existingSongIds)
                            val mergedSongs = if (newSongs.isEmpty()) current.songs else current.songs + newSongs
                            val trimCount = (mergedSongs.size - SONGS_DISPLAY_WINDOW_SIZE).coerceAtLeast(0)
                            val windowSongs = if (trimCount > 0) mergedSongs.drop(trimCount) else mergedSongs
                            val windowOffset = current.songsOffset + trimCount
                            current.copy(
                                songs = windowSongs,
                                songsOffset = windowOffset,
                                hasPreviousSongs = windowOffset > 0,
                                hasMoreSongs = page.hasMore && newSongs.isNotEmpty(),
                                hasLoadedSongsFromNetwork = current.hasLoadedSongsFromNetwork || loadedFromNetwork,
                                isSongsLoadingMore = false,
                                songsError = null,
                                songsLoadMoreError = null,
                                failedSongsLoadMoreOffset = null,
                            )
                        }
                    }
                    if (loadedFromNetwork && isServerSessionCurrent(serverId, sessionGeneration)) {
                        refreshCachedArtistIndex(serverId)
                    }
                } catch (throwable: Throwable) {
                    if (throwable is CancellationException) throw throwable
                    if (isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                        val errorText = throwable.localizedOr(R.string.error_load_songs)
                        var hasExisting = false
                        mutableUiState.update {
                            if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                                return@update it
                            }
                            hasExisting = it.songs.isNotEmpty()
                            it.copy(
                                isSongsLoadingMore = false,
                                songsError = if (hasExisting) null else errorText,
                                songsLoadMoreError = if (hasExisting) errorText else null,
                                failedSongsLoadMoreOffset = if (hasExisting) offset else null,
                            )
                        }
                        if (hasExisting && !endpointStatus.value.isOfflineDegraded && isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                            snackbarMessages.emit(SnackbarMessage(errorText))
                        }
                    }
                }
            } finally {
                if (songsLoadMoreJob === currentJob) {
                    songsLoadMoreJob = null
                }
            }
        }
        songsLoadMoreJob = job
    }

    fun retryLoadPreviousSongs() {
        loadPreviousSongs(isRetry = true)
    }

    fun loadPreviousSongs(isRetry: Boolean = false) {
        val state = uiState.value
        val serverId = state.selectedServerId ?: return
        if (!state.canLoadPreviousSongs(isRetry = isRetry)) {
            return
        }
        val pageSize = state.appPreferences.songsPageSize
        val loadSize = minOf(pageSize, state.songsOffset)
        if (loadSize <= 0) return
        val offset = state.songsOffset - loadSize
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        val songsGeneration = requestLifecycle.songsFeedGeneration
        songsLoadPreviousJob?.cancel()

        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                mutableUiState.update {
                    if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                        return@update it
                    }
                    it.copy(
                        isSongsLoadingPrevious = true,
                        songsError = null,
                        songsLoadPreviousError = null,
                        failedSongsLoadPreviousOffset = null,
                    )
                }

                val cachedAt = nextLibraryRefreshTime()
                try {
                    var loadedFromNetwork = false
                    val page = if (endpointStatus.value.isOfflineDegraded) {
                        loadCachedSongsPage(serverId, offset, loadSize)
                    } else {
                        try {
                            fetchSongsPage(serverId, offset, cachedAt, loadSize).also {
                                loadedFromNetwork = true
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (networkError: Throwable) {
                            val cachedPage = loadCachedSongsPage(serverId, offset, loadSize)
                            if (cachedPage.songs.isEmpty()) throw networkError
                            cachedPage
                        }
                    }
                    if (isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                        mutableUiState.update { current ->
                            if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                                return@update current
                            }
                            if (page.songs.isEmpty()) {
                                return@update current.copy(
                                    hasPreviousSongs = false,
                                    isSongsLoadingPrevious = false,
                                    songsError = null,
                                    songsLoadPreviousError = null,
                                    failedSongsLoadPreviousOffset = null,
                                )
                            }
                            val existingSongIds = current.songs.mapTo(HashSet(current.songs.size)) { it.id }
                            val previousSongs = page.songs.excludingKnownSongIds(existingSongIds)
                            if (previousSongs.isEmpty()) {
                                return@update current.copy(
                                    hasPreviousSongs = false,
                                    isSongsLoadingPrevious = false,
                                    songsError = null,
                                    songsLoadPreviousError = null,
                                    failedSongsLoadPreviousOffset = null,
                                )
                            }
                            val mergedSongs = previousSongs + current.songs
                            val trimCount = (mergedSongs.size - SONGS_DISPLAY_WINDOW_SIZE).coerceAtLeast(0)
                            val windowSongs = if (trimCount > 0) mergedSongs.dropLast(trimCount) else mergedSongs
                            val windowOffset = (current.songsOffset - previousSongs.size).coerceAtLeast(0)
                            current.copy(
                                songs = windowSongs,
                                songsOffset = windowOffset,
                                hasPreviousSongs = windowOffset > 0,
                                hasMoreSongs = current.hasMoreSongs || trimCount > 0,
                                hasLoadedSongsFromNetwork = current.hasLoadedSongsFromNetwork || loadedFromNetwork,
                                isSongsLoadingPrevious = false,
                                songsError = null,
                                songsLoadPreviousError = null,
                                failedSongsLoadPreviousOffset = null,
                            )
                        }
                    }
                    if (loadedFromNetwork && isServerSessionCurrent(serverId, sessionGeneration)) {
                        refreshCachedArtistIndex(serverId)
                    }
                } catch (throwable: Throwable) {
                    if (throwable is CancellationException) throw throwable
                    if (isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                        val errorText = throwable.localizedOr(R.string.error_load_songs)
                        var hasExisting = false
                        mutableUiState.update {
                            if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                                return@update it
                            }
                            hasExisting = it.songs.isNotEmpty()
                            it.copy(
                                isSongsLoadingPrevious = false,
                                songsError = if (hasExisting) null else errorText,
                                songsLoadPreviousError = if (hasExisting) errorText else null,
                                failedSongsLoadPreviousOffset = if (hasExisting) offset else null,
                            )
                        }
                        if (hasExisting && !endpointStatus.value.isOfflineDegraded && isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                            snackbarMessages.emit(SnackbarMessage(errorText))
                        }
                    }
                }
            } finally {
                if (songsLoadPreviousJob === currentJob) {
                    songsLoadPreviousJob = null
                }
            }
        }
        songsLoadPreviousJob = job
    }

    fun updateAllSongMetadata() {
        val serverId = uiState.value.selectedServerId ?: return
        if (uiState.value.isSongMetadataSyncing) return
        if (endpointStatus.value.isOfflineDegraded) {
            snackbarMessages.tryEmit(SnackbarMessage(UiText.resource(R.string.error_update_song_metadata)))
            return
        }

        songMetadataJob = viewModelScope.launch {
            mutableUiState.update {
                it.copy(
                    isSongMetadataSyncing = true,
                    songMetadataSyncCount = 0,
                )
            }
            try {
                val syncedCount = syncAllSongMetadata(serverId)
                refreshCachedArtistIndex(serverId)
                coroutineContext.ensureActive()
                mutableUiState.update {
                    it.copy(
                        isSongMetadataSyncing = false,
                        songMetadataSyncCount = syncedCount,
                    )
                }
                snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.message_song_metadata_updated, syncedCount)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                coroutineContext.ensureActive()
                Log.w("SakiApp", "Failed to update song metadata", e)
                mutableUiState.update {
                    it.copy(isSongMetadataSyncing = false)
                }
                snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.error_update_song_metadata)))
            }
        }
    }

    fun refreshCurrentTab() {
        val serverId = uiState.value.selectedServerId ?: return
        when (uiState.value.selectedBrowseSection) {
            BrowseSection.ARTISTS -> loadArtists(serverId, forceRefresh = true)
            BrowseSection.ALBUMS -> loadAlbums(serverId, uiState.value.selectedAlbumFeed, forceRefresh = true)
            BrowseSection.PLAYLISTS -> loadPlaylists(serverId, forceRefresh = true)
            BrowseSection.SONGS -> if (uiState.value.selectedSongFeed == SongFeedType.RANDOM) {
                refreshRandomSongs()
            } else {
                loadSongs(serverId, forceRefresh = true)
            }
        }
    }

    private fun cancelAllDetailLoadJobs() {
        detailLoadJobs.values.forEach { it.cancel() }
        detailLoadJobs.clear()
    }

    private fun cancelAlbumFeedPaginationJobs(type: AlbumListType) {
        albumFeedLoadMoreJobs.remove(type)?.cancel()
        sortedAlbumPrefetchJobs.remove(type)?.cancel()
    }

    private fun cancelSongsPaginationJobs() {
        songsLoadMoreJob?.cancel()
        songsLoadMoreJob = null
        songsLoadPreviousJob?.cancel()
        songsLoadPreviousJob = null
    }

    private fun cancelAllBrowseLoadJobs() {
        playbackRequests.cancel()
        startupProbeJob?.cancel()
        songMetadataJob?.cancel()
        cachedContentLoadJob?.cancel()
        cachedContentLoadJob = null
        artistsLoadJob?.cancel()
        artistsLoadJob = null
        playlistsLoadJob?.cancel()
        playlistsLoadJob = null
        randomSongsLoadJob?.cancel()
        randomSongsLoadJob = null
        albumFeedRefreshJobs.values.forEach { it.cancel() }
        albumFeedRefreshJobs.clear()
        albumFeedLoadMoreJobs.values.forEach { it.cancel() }
        albumFeedLoadMoreJobs.clear()
        sortedAlbumPrefetchJobs.values.forEach { it.cancel() }
        sortedAlbumPrefetchJobs.clear()
        songsRefreshJob?.cancel()
        songsRefreshJob = null
        cancelSongsPaginationJobs()
        cancelAllDetailLoadJobs()
    }

    private fun isServerSessionCurrent(
        serverId: Long,
        sessionGeneration: Long,
    ): Boolean = requestLifecycle.isServerSessionCurrent(sessionGeneration) &&
        uiState.value.selectedServerId == serverId

    private fun isAlbumFeedRequestCurrent(
        serverId: Long,
        sessionGeneration: Long,
        type: AlbumListType,
        feedGeneration: Long,
    ): Boolean = isServerSessionCurrent(serverId, sessionGeneration) &&
        requestLifecycle.isAlbumFeedCurrent(sessionGeneration, type, feedGeneration)

    private fun isSongsRequestCurrent(
        serverId: Long,
        sessionGeneration: Long,
        songsGeneration: Long,
    ): Boolean = isServerSessionCurrent(serverId, sessionGeneration) &&
        requestLifecycle.isSongsFeedCurrent(sessionGeneration, songsGeneration)

    fun openArtist(artistId: String) {
        val serverId = uiState.value.selectedServerId ?: return
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        val route = BrowseNavRoute.ArtistDetail(artistId)
        val fallbackArtist = uiState.value.findArtistSummary(artistId)?.toArtist()
        detailLoadJobs.remove(route)?.cancel()
        mutableUiState.update { state ->
            val currentDetail = state.artistDetailState(artistId)
            val seededDetail = currentDetail.copy(
                artist = currentDetail.artist ?: fallbackArtist,
                isLoading = true,
                error = null,
            )
            state.copy(
                artistDetails = state.artistDetails + (artistId to seededDetail),
                browseStack = state.browseStack.pushBrowseRoute(route),
            )
        }

        val job = viewModelScope.launch {
            val cached = runCatching { libraryCacheRepository.getArtistDetail(serverId, artistId) }.getOrNull()
            if (cached != null) {
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    state.copy(
                        artistDetails = state.artistDetails.updateArtistDetail(artistId) { detail ->
                            detail.copy(
                                artist = cached.artist,
                                songs = cached.songs,
                                songsAreTopSongs = cached.songsAreTopSongs,
                                isLoading = !endpointStatus.value.isOfflineDegraded,
                                error = null,
                                hasLoadedDetail = true,
                            )
                        },
                    )
                }
            }
            if (endpointStatus.value.isOfflineDegraded) {
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    state.copy(
                        artistDetails = state.artistDetails.updateArtistDetail(artistId) { detail ->
                            detail.onOfflineDegraded(
                                hasCachedDetail = cached != null,
                                unavailableError = UiText.resource(R.string.error_cached_detail_unavailable),
                            )
                        },
                    )
                }
                return@launch
            }
            runCatching {
                val artist = subsonicRepository.getArtist(serverId, artistId).data
                val topSongs = buildArtistTopSongs(serverId, artist)
                val relationshipDetail = libraryCacheRepository.getArtistDetail(serverId, artistId)
                val relationshipSongs = relationshipDetail?.songs.orEmpty()
                val displayArtist = (relationshipDetail?.artist?.let { localArtist ->
                    artist.copy(
                        name = localArtist.name,
                        coverArtId = artist.coverArtId ?: localArtist.coverArtId,
                        artistImageUrl = artist.artistImageUrl ?: localArtist.artistImageUrl,
                        albumCount = artist.albumCount ?: localArtist.albumCount,
                        // Union the server's albums with relationship-derived albums (e.g. albums
                        // the server credits to a combined artist but whose tracks credit this
                        // split artist) so the network refresh does not drop them.
                        albums = (artist.albums + localArtist.albums).distinctBy(AlbumSummary::id),
                    )
                } ?: artist).withVisibleDetailAlbums()
                val songs = (topSongs + relationshipSongs).distinctBy(Song::id)
                Triple(displayArtist, songs, false)
            }.onSuccess { (artist, songs, songsAreTopSongs) ->
                if (!isServerSessionCurrent(serverId, sessionGeneration)) return@onSuccess
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    state.copy(
                        artistDetails = state.artistDetails.updateArtistDetail(artistId) { detail ->
                            detail.copy(
                                artist = artist,
                                songs = songs,
                                songsAreTopSongs = songsAreTopSongs,
                                isLoading = false,
                                error = null,
                                hasLoadedDetail = true,
                            )
                        },
                    )
                }
                runCatching {
                    libraryCacheRepository.saveArtistDetail(
                        serverId = serverId,
                        detail = CachedArtistDetail(artist = artist, songs = songs, songsAreTopSongs = songsAreTopSongs),
                    )
                    if (isServerSessionCurrent(serverId, sessionGeneration)) {
                        refreshCachedArtistIndex(serverId)
                    }
                }.onFailure { Log.w("SakiApp", "Failed to cache artist detail", it) }
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                val errorText = throwable.localizedOr(R.string.error_load_artist_details)
                var emitNonBlockingSnackbar = false
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    val (updatedDetail, showSnackbar) = state.artistDetailState(artistId)
                        .onLoadFailure(hasCachedDetail = cached != null, errorText = errorText)
                    emitNonBlockingSnackbar = showSnackbar
                    state.copy(
                        artistDetails = state.artistDetails + (artistId to updatedDetail),
                    )
                }
                if (emitNonBlockingSnackbar && !endpointStatus.value.isOfflineDegraded && isServerSessionCurrent(serverId, sessionGeneration)) {
                    snackbarMessages.emit(SnackbarMessage(errorText))
                }
            }
        }
        detailLoadJobs[route] = job
    }

    /** Pops the top Browse route and cleans up detail state when no longer on the stack. */
    fun popBrowseRoute() {
        var poppedRoute: BrowseNavRoute? = null
        var poppedStillOnStack = false
        mutableUiState.update { state ->
            val (nextState, removedRoute) = state.withPoppedBrowseRoute()
            poppedRoute = removedRoute
            poppedStillOnStack = removedRoute != null && removedRoute in nextState.browseStack
            nextState
        }
        val route = poppedRoute
        if (route != null && !poppedStillOnStack) {
            detailLoadJobs.remove(route)?.cancel()
        }
    }

    fun openAlbum(albumId: String) {
        val serverId = uiState.value.selectedServerId ?: return
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        val route = BrowseNavRoute.AlbumDetail(albumId)
        val fallbackAlbum = uiState.value.findAlbumSummary(albumId)?.toAlbum()
        detailLoadJobs.remove(route)?.cancel()
        mutableUiState.update { state ->
            val currentDetail = state.albumDetailState(albumId)
            val seededDetail = currentDetail.copy(
                album = currentDetail.album ?: fallbackAlbum,
                isLoading = true,
                error = null,
            )
            state.copy(
                albumDetails = state.albumDetails + (albumId to seededDetail),
                browseStack = state.browseStack.pushBrowseRoute(route),
            )
        }

        val job = viewModelScope.launch {
            val cached = runCatching { libraryCacheRepository.getAlbumDetail(serverId, albumId) }.getOrNull()
            if (cached != null) {
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    state.copy(
                        albumDetails = state.albumDetails.updateAlbumDetail(albumId) { detail ->
                            detail.copy(
                                album = cached,
                                isLoading = !endpointStatus.value.isOfflineDegraded,
                                error = null,
                                hasLoadedDetail = true,
                            )
                        },
                    )
                }
            }
            if (endpointStatus.value.isOfflineDegraded) {
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    state.copy(
                        albumDetails = state.albumDetails.updateAlbumDetail(albumId) { detail ->
                            detail.onOfflineDegraded(
                                hasCachedDetail = cached != null,
                                unavailableError = UiText.resource(R.string.error_cached_detail_unavailable),
                            )
                        },
                    )
                }
                return@launch
            }
            runCatching {
                subsonicRepository.getAlbum(serverId, albumId).data
            }.onSuccess { album ->
                if (!isServerSessionCurrent(serverId, sessionGeneration)) return@onSuccess
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    state.copy(
                        albumDetails = state.albumDetails.updateAlbumDetail(albumId) { detail ->
                            detail.copy(
                                album = album,
                                isLoading = false,
                                error = null,
                                hasLoadedDetail = true,
                            )
                        },
                    )
                }
                runCatching { libraryCacheRepository.saveAlbumDetail(serverId, album) }
                    .onFailure { Log.w("SakiApp", "Failed to cache album detail", it) }
                if (isServerSessionCurrent(serverId, sessionGeneration)) {
                    refreshCachedArtistIndex(serverId)
                }
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                val errorText = throwable.localizedOr(R.string.error_load_album_details)
                var emitNonBlockingSnackbar = false
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    val (updatedDetail, showSnackbar) = state.albumDetailState(albumId)
                        .onLoadFailure(hasCachedDetail = cached != null, errorText = errorText)
                    emitNonBlockingSnackbar = showSnackbar
                    state.copy(
                        albumDetails = state.albumDetails + (albumId to updatedDetail),
                    )
                }
                if (emitNonBlockingSnackbar && !endpointStatus.value.isOfflineDegraded && isServerSessionCurrent(serverId, sessionGeneration)) {
                    snackbarMessages.emit(SnackbarMessage(errorText))
                }
            }
        }
        detailLoadJobs[route] = job
    }

    fun openPlaylist(playlistId: String) {
        val serverId = uiState.value.selectedServerId ?: return
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        val route = BrowseNavRoute.PlaylistDetail(playlistId)
        val fallbackPlaylist = uiState.value.findPlaylistSummary(playlistId)?.toPlaylist()
        detailLoadJobs.remove(route)?.cancel()
        mutableUiState.update { state ->
            val currentDetail = state.playlistDetailState(playlistId)
            val seededDetail = currentDetail.copy(
                playlist = currentDetail.playlist ?: fallbackPlaylist,
                isLoading = true,
                error = null,
            )
            state.copy(
                playlistDetails = state.playlistDetails + (playlistId to seededDetail),
                browseStack = state.browseStack.pushBrowseRoute(route),
            )
        }

        val job = viewModelScope.launch {
            val cached = runCatching { libraryCacheRepository.getPlaylistDetail(serverId, playlistId) }.getOrNull()
            if (cached != null) {
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    state.copy(
                        playlistDetails = state.playlistDetails.updatePlaylistDetail(playlistId) { detail ->
                            detail.copy(
                                playlist = cached,
                                isLoading = !endpointStatus.value.isOfflineDegraded,
                                error = null,
                                hasLoadedDetail = true,
                            )
                        },
                    )
                }
            }
            if (endpointStatus.value.isOfflineDegraded) {
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    state.copy(
                        playlistDetails = state.playlistDetails.updatePlaylistDetail(playlistId) { detail ->
                            detail.onOfflineDegraded(
                                hasCachedDetail = cached != null,
                                unavailableError = UiText.resource(R.string.error_cached_detail_unavailable),
                            )
                        },
                    )
                }
                return@launch
            }
            runCatching {
                subsonicRepository.getPlaylist(serverId, playlistId).data
            }.onSuccess { playlist ->
                if (!isServerSessionCurrent(serverId, sessionGeneration)) return@onSuccess
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    state.copy(
                        playlistDetails = state.playlistDetails.updatePlaylistDetail(playlistId) { detail ->
                            detail.copy(
                                playlist = playlist,
                                isLoading = false,
                                error = null,
                                hasLoadedDetail = true,
                            )
                        },
                    )
                }
                runCatching { libraryCacheRepository.savePlaylistDetail(serverId, playlist) }
                    .onFailure { Log.w("SakiApp", "Failed to cache playlist detail", it) }
                if (isServerSessionCurrent(serverId, sessionGeneration)) {
                    refreshCachedArtistIndex(serverId)
                }
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                val errorText = throwable.localizedOr(R.string.error_load_playlist)
                var emitNonBlockingSnackbar = false
                mutableUiState.update { state ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration) || route !in state.browseStack) {
                        return@update state
                    }
                    val (updatedDetail, showSnackbar) = state.playlistDetailState(playlistId)
                        .onLoadFailure(hasCachedDetail = cached != null, errorText = errorText)
                    emitNonBlockingSnackbar = showSnackbar
                    state.copy(
                        playlistDetails = state.playlistDetails + (playlistId to updatedDetail),
                    )
                }
                if (emitNonBlockingSnackbar && !endpointStatus.value.isOfflineDegraded && isServerSessionCurrent(serverId, sessionGeneration)) {
                    snackbarMessages.emit(SnackbarMessage(errorText))
                }
            }
        }
        detailLoadJobs[route] = job
    }

    private fun startPlayback(
        errorMessage: Int = R.string.error_start_playback,
        play: suspend () -> Unit,
    ) {
        playbackRequests.start {
            try {
                play()
                coroutineContext.ensureActive()
                openNowPlayingRequestsFlow.emit(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                coroutineContext.ensureActive()
                snackbarMessages.emit(SnackbarMessage(e.localizedOr(errorMessage)))
            }
        }
    }

    fun playSong(song: Song) {
        val serverId = uiState.value.selectedServerId ?: return
        startPlayback { playbackManager.playSong(serverId, song) }
    }

    fun playSongs(
        songs: List<Song>,
        startIndex: Int = 0,
    ) {
        val serverId = uiState.value.selectedServerId ?: return
        if (songs.isEmpty()) return
        startPlayback { playbackManager.playQueue(serverId, songs, startIndex) }
    }

    fun playLibrarySongs(startIndex: Int, songId: String) {
        val state = uiState.value
        val serverId = state.selectedServerId ?: return
        val songs = state.songs
        val selectedIndex = startIndex.takeIf { songs.getOrNull(it)?.id == songId }
            ?: songs.indexOfFirst { it.id == songId }.takeIf { it >= 0 }
            ?: return
        startPlayback {
            playbackManager.playLibraryQueue(
                serverId = serverId,
                songs = songs,
                startIndex = selectedIndex,
                libraryOffset = state.songsOffset,
            )
        }
    }

    fun selectSongFeed(feed: SongFeedType) {
        val serverId = uiState.value.selectedServerId ?: return
        mutableUiState.update { it.copy(selectedSongFeed = feed) }
        if (
            feed == SongFeedType.RANDOM &&
            uiState.value.randomSongs.isEmpty() &&
            !uiState.value.isRandomSongsLoading
        ) {
            loadRandomSongs(serverId)
        }
    }

    fun retrySearch() {
        val query = uiState.value.searchQuery.trim()
        if (!uiState.value.isSearchActive || query.isBlank()) return
        searchCoordinator.submitImmediate(query)
    }

    fun playAlbumById(
        albumId: String,
        shuffle: Boolean = false,
    ) {
        val serverId = uiState.value.selectedServerId ?: return
        playbackRequests.start {
            runCatching {
                val songs = if (endpointStatus.value.isOfflineDegraded) {
                    libraryCacheRepository.getAlbumDetail(serverId, albumId)?.songs.orEmpty()
                } else {
                    runCatching { subsonicRepository.getAlbum(serverId, albumId).data }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrElse { libraryCacheRepository.getAlbumDetail(serverId, albumId) }
                        ?.songs
                        .orEmpty()
                }
                playCollectionSongs(serverId = serverId, songs = songs, shuffle = shuffle)
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                coroutineContext.ensureActive()
                if (uiState.value.selectedServerId == serverId) {
                    snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_load_album_details)))
                }
            }
        }
    }

    fun playPlaylistById(
        playlistId: String,
        shuffle: Boolean = false,
    ) {
        val serverId = uiState.value.selectedServerId ?: return
        playbackRequests.start {
            runCatching {
                val songs = if (endpointStatus.value.isOfflineDegraded) {
                    libraryCacheRepository.getPlaylistDetail(serverId, playlistId)?.songs.orEmpty()
                } else {
                    runCatching { subsonicRepository.getPlaylist(serverId, playlistId).data }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrElse { libraryCacheRepository.getPlaylistDetail(serverId, playlistId) }
                        ?.songs
                        .orEmpty()
                }
                playCollectionSongs(serverId = serverId, songs = songs, shuffle = shuffle)
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                coroutineContext.ensureActive()
                if (uiState.value.selectedServerId == serverId) {
                    snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_load_playlist)))
                }
            }
        }
    }

    private suspend fun playCollectionSongs(
        serverId: Long,
        songs: List<Song>,
        shuffle: Boolean,
    ) {
        coroutineContext.ensureActive()
        if (uiState.value.selectedServerId != serverId) return
        if (songs.isEmpty()) {
            snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.browse_no_songs)))
            return
        }
        val orderedSongs = if (shuffle) songs.shuffled() else songs
        val plan = if (endpointStatus.value.isOfflineDegraded) {
            val stateSnapshot = uiState.value
            val cachedIds = stateSnapshot.cachedSongs
                .asSequence()
                .filter { it.serverId == serverId }
                .map(CachedSong::songId)
                .toHashSet()
            val streamIds = if (stateSnapshot.streamCachedSongIdsServerId == serverId) {
                stateSnapshot.streamCachedSongIds
            } else {
                runCatching { streamCacheRepository.getStreamCacheSummary(serverId).cachedSongIds }
                    .getOrDefault(emptySet())
            }
            if (uiState.value.selectedServerId != serverId) return
            coroutineContext.ensureActive()
            buildOfflineAwarePlaybackQueue(
                songs = orderedSongs,
                requestedStartIndex = 0,
                isOfflineDegraded = true,
                cachedSongIds = cachedIds,
                streamCachedSongIds = streamIds,
                fallbackToFirstPlayable = true,
            ) ?: run {
                showOfflineSongUnavailable()
                return
            }
        } else {
            buildOfflineAwarePlaybackQueue(
                songs = orderedSongs,
                requestedStartIndex = 0,
                isOfflineDegraded = false,
                cachedSongIds = emptySet(),
                streamCachedSongIds = emptySet(),
            ) ?: return
        }
        coroutineContext.ensureActive()
        playbackManager.playQueue(serverId, plan.songs, plan.startIndex)
        coroutineContext.ensureActive()
        openNowPlayingRequestsFlow.emit(Unit)
    }

    fun refreshRandomSongs() {
        val serverId = uiState.value.selectedServerId ?: return
        if (uiState.value.isRandomSongsLoading) return
        loadRandomSongs(serverId)
    }

    private fun loadRandomSongs(serverId: Long) {
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        randomSongsLoadJob?.cancel()
        mutableUiState.update { it.copy(isRandomSongsLoading = true, randomSongsError = null) }
        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                var networkFailure: Throwable? = null
                val songs = runCatching {
                    subsonicRepository.getRandomSongs(serverId, size = RANDOM_SONGS_FEED_SIZE).data
                }.onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    networkFailure = throwable
                }.getOrElse { emptyList() }
                    .distinctBy(Song::id)
                    .ifEmpty {
                        runCatching { libraryCacheRepository.getSongs(serverId) }
                            .getOrDefault(emptyList())
                            .shuffled()
                            .take(RANDOM_SONGS_FEED_SIZE)
                    }
                if (!isServerSessionCurrent(serverId, sessionGeneration)) return@launch
                val displaySongs = songs.ifEmpty { uiState.value.randomSongs }
                val errorText = networkFailure?.localizedOr(R.string.error_load_songs)
                    ?: UiText.resource(R.string.browse_no_songs)
                mutableUiState.update {
                    if (!isServerSessionCurrent(serverId, sessionGeneration)) return@update it
                    it.copy(
                        randomSongs = displaySongs,
                        isRandomSongsLoading = false,
                        randomSongsError = if (displaySongs.isEmpty()) errorText else null,
                    )
                }
                val failure = networkFailure
                if (
                    failure != null &&
                    displaySongs.isNotEmpty() &&
                    !endpointStatus.value.isOfflineDegraded &&
                    isServerSessionCurrent(serverId, sessionGeneration)
                ) {
                    snackbarMessages.emit(SnackbarMessage(failure.localizedOr(R.string.error_load_songs)))
                }
            } finally {
                if (randomSongsLoadJob === currentJob) {
                    randomSongsLoadJob = null
                }
            }
        }
        randomSongsLoadJob = job
    }

    fun queueSong(song: Song) {
        val serverId = uiState.value.selectedServerId ?: return
        viewModelScope.launch {
            runCatching {
                playbackManager.addToQueue(serverId, listOf(song))
            }.onSuccess { applied ->
                if (!applied) return@onSuccess
                snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.message_added_to_queue, song.title)))
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_queue_song)))
            }
        }
    }

    fun playSongNext(song: Song) {
        val serverId = uiState.value.selectedServerId ?: return
        viewModelScope.launch {
            runCatching {
                playbackManager.playNext(serverId, song)
            }.onSuccess { applied ->
                if (!applied) return@onSuccess
                snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.message_play_next, song.title)))
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_reorder_queue)))
            }
        }
    }

    private fun downloadsFor(serverId: Long?) = downloads.keys
        .filter { it.first == serverId }.mapTo(mutableSetOf()) { it.second }

    fun downloadSong(song: Song) {
        val serverId = uiState.value.selectedServerId ?: return
        val key = serverId to song.id
        if (key in downloads) return
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            try {
                val cachedSong = cachedSongRepository.cacheSong(serverId, song)
                if (uiState.value.selectedServerId != serverId) return@launch
                snackbarMessages.emit(
                    SnackbarMessage(UiText.resource(
                        R.string.message_saved_offline,
                        cachedSong.title,
                        UiText.resource(cachedSong.quality.labelRes()),
                    )),
                )
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                if (uiState.value.selectedServerId == serverId) {
                    snackbarMessages.emit(SnackbarMessage(exception.localizedOr(R.string.error_cache_song)))
                }
            } finally {
                downloads.remove(key)
                mutableUiState.update { it.copy(downloadingSongIds = downloadsFor(it.selectedServerId)) }
            }
        }
        downloads[key] = job
        mutableUiState.update { it.copy(downloadingSongIds = downloadsFor(serverId)) }
        job.start()
    }

    suspend fun estimateCollectionStreamCache(
        songs: List<Song>,
    ): CollectionStreamCacheEstimate? {
        val serverId = uiState.value.selectedServerId ?: run {
            snackbarMessages.emit(
                SnackbarMessage(UiText.resource(R.string.error_estimate_stream_cache)),
            )
            return null
        }
        return try {
            streamCacheRepository.estimateCollectionCache(serverId, songs)
        } catch (e: CancellationException) {
            throw e
        } catch (throwable: Throwable) {
            snackbarMessages.emit(
                SnackbarMessage(throwable.localizedOr(R.string.error_estimate_stream_cache)),
            )
            null
        }
    }

    fun startCollectionStreamCache(
        sourceKey: String,
        title: String,
        songs: List<Song>,
        estimate: CollectionStreamCacheEstimate,
    ) {
        val serverId = uiState.value.selectedServerId ?: return
        streamCacheRepository.startCollectionCache(
            sourceKey = sourceKey,
            title = title,
            serverId = serverId,
            songs = songs,
            estimate = estimate,
        )
    }

    fun cancelCollectionStreamCache() {
        streamCacheRepository.cancelCollectionCache()
    }

    suspend fun estimatePlaylistDownload(
        songs: List<Song>,
    ): PlaylistDownloadEstimate? {
        val serverId = uiState.value.selectedServerId ?: return null
        return runCatching {
            playlistDownloadCoordinator.estimate(serverId, songs)
        }.onFailure { throwable ->
            snackbarMessages.emit(
                SnackbarMessage(throwable.localizedOr(R.string.error_estimate_playlist_download)),
            )
        }.getOrNull()
    }

    fun startPlaylistDownload(
        playlist: Playlist,
        estimate: PlaylistDownloadEstimate,
    ) {
        viewModelScope.launch {
            runCatching {
                playlistDownloadCoordinator.enqueue(estimate.serverId, playlist, estimate)
            }.onFailure { throwable ->
                snackbarMessages.emit(
                    SnackbarMessage(throwable.localizedOr(R.string.error_start_playlist_download)),
                )
            }
        }
    }

    fun cancelPlaylistDownload() {
        viewModelScope.launch {
            playlistDownloadCoordinator.cancel()
        }
    }

    fun playCachedSong(song: CachedSong) {
        startPlayback(R.string.error_play_cached_song) { playbackManager.playCachedSong(song) }
    }

    fun playCachedQueue(
        songs: List<CachedSong>,
        startIndex: Int = 0,
    ) {
        if (songs.isEmpty()) return
        startPlayback(R.string.error_start_offline_playback) {
            playbackManager.playCachedQueue(songs, startIndex)
        }
    }

    fun showOfflineSongUnavailable() {
        snackbarMessages.tryEmit(SnackbarMessage(UiText.resource(R.string.message_song_unavailable_offline)))
    }

    fun deleteCachedSong(target: DownloadRemovalTarget) {
        viewModelScope.launch {
            runCatching {
                cachedSongRepository.deleteCachedSong(target)
            }.onSuccess { removed ->
                if (removed) snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.message_removed_cached_file)))
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_remove_cached_file)))
            }
        }
    }

    fun clearCachedSongs(targetServerId: Long?, targets: Set<DownloadRemovalTarget>) {
        if (targetServerId != uiState.value.selectedServerId || targets.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                playlistDownloadCoordinator.cancelActiveForServer(targetServerId)
                cachedSongRepository.clearCachedSongs(targetServerId, targets)
            }.onSuccess { removed ->
                snackbarMessages.emit(
                    SnackbarMessage(if (removed > 0) {
                        UiText.plural(R.plurals.message_cleared_download_count, removed, removed)
                    } else {
                        UiText.resource(R.string.message_no_downloads_to_clear)
                    }),
                )
                refreshCacheStorageSummary(targetServerId)
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_clear_downloads)))
            }
        }
    }

    fun clearStreamCache(targetServerId: Long?) {
        if (targetServerId != uiState.value.selectedServerId) return
        viewModelScope.launch {
            runCatching {
                streamCacheRepository.clearStreamCache(targetServerId)
            }.onSuccess { removed ->
                snackbarMessages.emit(
                    SnackbarMessage(if (removed > 0) {
                        UiText.plural(R.plurals.message_cleared_stream_cache_entry_count, removed, removed)
                    } else {
                        UiText.resource(R.string.message_no_stream_cache_to_clear)
                    }),
                )
                refreshCacheStorageSummary(targetServerId, includeStreamCacheSummary = true)
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_clear_stream_cache)))
            }
        }
    }

    fun clearImageCache() {
        viewModelScope.launch {
            runCatching {
                val loader = playbackPreferencesRepository.observePreferences().withReadyImageCache {
                    SingletonImageLoader.get(appContext)
                }
                clearImageCaches(
                    clearDisk = { loader.diskCache?.clear() },
                    clearMemory = { loader.memoryCache?.clear() },
                )
            }.onSuccess {
                refreshImageCacheSize()
                snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.message_cover_art_cache_cleared)))
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_clear_cover_art_cache)))
            }
        }
    }

    fun refreshSettingsCacheStorageSummary() {
        deferredStreamCacheSummaryJob?.cancel()
        refreshImageCacheSize()
        viewModelScope.launch {
            refreshCacheStorageSummary(
                serverId = uiState.value.selectedServerId,
                includeStreamCacheSummary = true,
            )
        }
    }

    private fun refreshImageCacheSize() {
        imageCacheSummaryJob?.cancel()
        imageCacheSummaryJob = viewModelScope.launch {
            val bytes = playbackPreferencesRepository.observePreferences().withReadyImageCache {
                runCatching { SingletonImageLoader.get(appContext).diskCache?.size }.getOrNull() ?: 0L
            }
            mutableUiState.update { state ->
                state.copy(cacheStorageSummary = state.cacheStorageSummary.copy(imageCacheBytes = bytes))
            }
        }
    }

    fun updateStreamQuality(quality: StreamQuality) {
        viewModelScope.launch {
            runCatching {
                playbackPreferencesRepository.updateStreamQuality(quality)
            }.onSuccess {
                snackbarMessages.emit(
                    SnackbarMessage(UiText.resource(R.string.message_stream_quality_set, UiText.resource(quality.labelRes()))),
                )
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_update_stream_quality)))
            }
        }
    }

    fun updateDownloadQuality(quality: StreamQuality) {
        viewModelScope.launch {
            runCatching {
                playbackPreferencesRepository.updateDownloadQuality(quality)
            }.onSuccess {
                snackbarMessages.emit(
                    SnackbarMessage(UiText.resource(R.string.message_download_quality_set, UiText.resource(quality.labelRes()))),
                )
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_update_download_quality)))
            }
        }
    }

    fun updateAdaptiveQuality(enabled: Boolean) {
        viewModelScope.launch {
            playbackPreferencesRepository.updateAdaptiveQuality(enabled)
        }
    }

    fun updateWifiStreamQuality(quality: StreamQuality) {
        viewModelScope.launch {
            playbackPreferencesRepository.updateWifiStreamQuality(quality)
        }
    }

    fun updateMobileStreamQuality(quality: StreamQuality) {
        viewModelScope.launch {
            playbackPreferencesRepository.updateMobileStreamQuality(quality)
        }
    }

    fun updateOriginalPlaybackFailureAction(action: OriginalPlaybackFailureAction) {
        viewModelScope.launch {
            playbackPreferencesRepository.updateOriginalPlaybackFailureAction(action)
        }
    }

    fun updateAlacDecoderMode(mode: AlacDecoderMode) {
        viewModelScope.launch {
            playbackPreferencesRepository.updateAlacDecoderMode(mode)
        }
    }

    fun updateSoundBalancing(mode: SoundBalancingMode) {
        viewModelScope.launch {
            runCatching {
                playbackPreferencesRepository.updateSoundBalancing(mode)
            }.onSuccess {
                snackbarMessages.emit(
                    SnackbarMessage(UiText.resource(R.string.message_sound_balancing_set, UiText.resource(mode.labelRes()))),
                )
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_update_sound_balancing)))
            }
        }
    }

    fun updateStreamCacheSizeMb(sizeMb: Int) {
        viewModelScope.launch {
            runCatching {
                playbackPreferencesRepository.updateStreamCacheSizeMb(sizeMb)
            }.onSuccess {
                snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.message_stream_cache_limit_updated)))
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_update_stream_cache_size)))
            }
        }
    }

    fun updateBluetoothLyrics(enabled: Boolean) {
        viewModelScope.launch {
            runCatching {
                playbackPreferencesRepository.updateBluetoothLyrics(enabled)
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_update_bluetooth_lyrics)))
            }
        }
    }

    fun updateBluetoothLyricsOffsetMs(offsetMs: Int) {
        viewModelScope.launch {
            runCatching {
                playbackPreferencesRepository.updateBluetoothLyricsOffsetMs(offsetMs)
            }.onFailure { throwable ->
                snackbarMessages.emit(
                    SnackbarMessage(throwable.localizedOr(R.string.error_update_bluetooth_lyrics_offset)),
                )
            }
        }
    }

    fun updateBufferStrategy(strategy: org.hdhmc.saki.domain.model.BufferStrategy) {
        viewModelScope.launch {
            runCatching {
                playbackPreferencesRepository.updateBufferStrategy(strategy)
            }.onSuccess {
                snackbarMessages.emit(
                    SnackbarMessage(
                        text = UiText.resource(R.string.message_buffer_strategy_set, UiText.resource(strategy.labelRes())),
                        action = SnackbarAction.Restart,
                    ),
                )
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_update_buffer_strategy)))
            }
        }
    }

    fun updateCustomBufferSeconds(seconds: Int) {
        viewModelScope.launch {
            runCatching {
                playbackPreferencesRepository.updateCustomBufferSeconds(seconds)
            }.onSuccess {
                snackbarMessages.emit(SnackbarMessage(
                    text = UiText.resource(R.string.message_custom_buffer_set, seconds),
                    action = SnackbarAction.Restart,
                ))
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_update_custom_buffer)))
            }
        }
    }

    fun updateImageCacheSizeMb(sizeMb: Int) {
        viewModelScope.launch {
            runCatching {
                playbackPreferencesRepository.updateImageCacheSizeMb(sizeMb)
            }.onSuccess {
                snackbarMessages.emit(SnackbarMessage(
                    text = UiText.resource(R.string.message_cover_art_cache_limit_updated),
                    action = SnackbarAction.Restart,
                ))
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_update_cover_art_cache_size)))
            }
        }
    }

    fun pausePlayback() {
        viewModelScope.launch {
            playbackManager.pause()
        }
    }

    fun resumePlayback() {
        viewModelScope.launch {
            playbackManager.resume()
        }
    }

    fun skipToNext() {
        viewModelScope.launch {
            playbackManager.skipToNext()
        }
    }

    fun skipToPrevious() {
        viewModelScope.launch {
            playbackManager.skipToPrevious()
        }
    }

    fun seekTo(positionMs: Long) {
        viewModelScope.launch {
            playbackManager.seekTo(positionMs)
        }
    }

    fun cycleRepeatMode() {
        viewModelScope.launch {
            playbackManager.cycleRepeatMode()
        }
    }

    fun toggleShuffle() {
        viewModelScope.launch {
            playbackManager.toggleShuffle()
        }
    }

    fun skipToQueueItem(index: Int) {
        playbackRequests.start {
            playbackManager.skipToQueueItem(index)
        }
    }

    fun removeQueueItem(occurrence: QueueOccurrence) {
        viewModelScope.launch {
            queueUndo.offer(playbackManager.removeQueueItem(occurrence))
        }
    }

    private fun undoQueueRemoval(removal: QueueRemoval) {
        viewModelScope.launch {
            val restored = try {
                removal.undo()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (!restored) {
                snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.error_undo_queue_removal)))
            }
        }
    }

    private suspend fun persistServerSelection(serverId: Long?) {
        try {
            appPreferencesRepository.updateLastSelectedServerId(serverId)
        } catch (exception: java.io.IOException) {
            Log.w("SakiApp", "Failed to persist server selection", exception)
        }
    }

    private fun handleServerConfigsChanged(servers: List<ServerConfig>) {
        val previous = uiState.value
        cancelInvalidatedDownloads(downloads, previous.servers, servers)
        val selectedServerId = previous.selectedServerFor(servers)
        val selected = servers.firstOrNull { it.id == selectedServerId }
        val previousServer = previous.servers.firstOrNull { it.id == previous.selectedServerId }
        val serverChanged = requestLifecycle.updateConnection(previousServer, selected)
        val preferredId = previous.selectedServerId ?: previous.appPreferences.lastSelectedServerId
        if (preferredId != null && preferredId != selectedServerId) {
            viewModelScope.launch { persistServerSelection(selectedServerId) }
        }

        if (serverChanged) {
            cancelAllBrowseLoadJobs()
            clearSearchState()
            mutableUiState.update { state ->
                state.resetBrowseStateForServer(selectedServerId, servers, downloadsFor(selectedServerId))
            }
            refreshEndpointStatus(settledProbeServerId = null)
        } else {
            mutableUiState.update { state ->
                state.copy(
                    servers = servers,
                    selectedServerId = selectedServerId,
                )
            }
        }

        viewModelScope.launch {
            refreshCacheStorageSummary(selectedServerId)
        }
        scheduleStreamCacheStorageSummaryRefresh(selectedServerId)

        if (selected == null) return
        if (serverChanged || lastLoadedServerId != selected.id) {
            // Show cached content immediately, then probe + network refresh
            loadCachedContent(selected.id)
            startInitialProbe(
                selected,
                restore = { online ->
                    if (uiState.value.playbackState.currentItem == null) {
                        if (online) restorePlayQueue(selected.id) else restoreLocalPlayQueue(selected.id, offlineOnly = true)
                    }
                },
                refresh = { refreshServerContent(selected.id, forceRefresh = serverChanged) },
            )
        } else if (selected != previousServer) {
            endpointSelector.registerServer(selected)
            refreshEndpointStatus()
        }
    }

    private fun startInitialProbe(
        server: ServerConfig,
        restore: (Boolean) -> Unit = {},
        refresh: () -> Unit = {},
    ) {
        startupProbeJob?.cancel()
        val session = requestLifecycle.serverSessionGeneration
        startupProbeJob = viewModelScope.launch {
            endpointSelector.runStartupProbe(
                server,
                isCurrent = { isServerSessionCurrent(server.id, session) },
                updateStatus = ::refreshEndpointStatus,
                restore = restore,
                refresh = refresh,
            )
        }
    }

    private suspend fun refreshCacheStorageSummary(
        serverId: Long?,
        includeStreamCacheSummary: Boolean = false,
    ) {
        val session = requestLifecycle.serverSessionGeneration
        val downloadSummary = cachedSongRepository.getCacheStorageSummary(serverId)
        val fullStreamSummary = if (includeStreamCacheSummary) {
            streamCacheRepository.getStreamCacheSummary(serverId)
        } else {
            null
        }
        mutableUiState.update { state ->
            if (state.selectedServerId == serverId && requestLifecycle.isServerSessionCurrent(session)) {
                val currentSummary = state.cacheStorageSummary
                state.copy(
                    cacheStorageSummary = downloadSummary.copy(
                        streamCachedSongCount = fullStreamSummary?.cachedSongIds?.size
                            ?: currentSummary.streamCachedSongCount,
                        streamCacheBytes = fullStreamSummary?.bytes
                            ?: currentSummary.streamCacheBytes,
                        totalStreamCacheBytes = fullStreamSummary?.totalBytes
                            ?: currentSummary.totalStreamCacheBytes,
                        hasStreamingCache = fullStreamSummary != null || currentSummary.hasStreamingCache,
                        imageCacheBytes = currentSummary.imageCacheBytes,
                    ),
                    streamCachedSongIds = fullStreamSummary?.cachedSongIds ?: state.streamCachedSongIds,
                    streamCachedSongIdsServerId = if (fullStreamSummary != null) {
                        serverId
                    } else {
                        state.streamCachedSongIdsServerId
                    },
                )
            } else {
                state
            }
        }
    }

    private fun scheduleStreamCacheStorageSummaryRefresh(
        serverId: Long?,
        delayMs: Long = DEFERRED_STREAM_CACHE_SUMMARY_REFRESH_MS,
    ) {
        deferredStreamCacheSummaryJob?.cancel()
        if (serverId == null && uiState.value.cacheStorageSummary.totalStreamCacheBytes == 0L) return
        deferredStreamCacheSummaryJob = viewModelScope.launch {
            delay(delayMs)
            if (uiState.value.selectedServerId == serverId) {
                refreshCacheStorageSummary(serverId, includeStreamCacheSummary = true)
            }
        }
    }

    private fun restorePlayQueue(serverId: Long) {
        playbackRequests.restore {
            val offlineOnly = endpointStatus.value.isOfflineDegraded
            val localSnapshot = runCatching { localPlayQueueRepository.get(serverId) }.getOrNull()
            coroutineContext.ensureActive()
            if (!offlineOnly && localSnapshot?.hasLibrarySongsSource() == true) {
                restoreLocalPlayQueueSnapshot(serverId, offlineOnly = false)
                return@restore
            }
            runCatching {
                subsonicRepository.getPlayQueue(serverId).data
            }.onSuccess { savedQueue ->
                coroutineContext.ensureActive()
                if (savedQueue.songs.isEmpty()) return@onSuccess
                if (uiState.value.playbackState.queue.isNotEmpty()) return@onSuccess
                val startIndex = savedQueue.songs.currentSongIndex(savedQueue.currentSongId, localSnapshot).coerceAtLeast(0)
                playbackManager.restoreQueue(
                    serverId = serverId,
                    songs = savedQueue.songs,
                    startIndex = startIndex,
                    positionMs = savedQueue.positionMs,
                )
            }.onFailure { e ->
                if (e is CancellationException) throw e
                restoreLocalPlayQueueSnapshot(
                    serverId = serverId,
                    offlineOnly = offlineOnly,
                )
            }
        }
    }

    private fun restoreLocalPlayQueue(
        serverId: Long,
        offlineOnly: Boolean,
    ) {
        playbackRequests.restore {
            restoreLocalPlayQueueSnapshot(serverId, offlineOnly)
        }
    }

    private suspend fun restoreLocalPlayQueueSnapshot(
        serverId: Long,
        offlineOnly: Boolean,
    ) {
        if (uiState.value.playbackState.currentItem != null || uiState.value.playbackState.queue.isNotEmpty()) {
            return
        }
        val snapshot = localPlayQueueRepository.get(serverId) ?: return
        if (snapshot.songs.isEmpty()) return

        val plan = snapshot.restorePlan()
        val source = plan.librarySource
        if (!offlineOnly && source != null) {
            playbackManager.restoreLibraryQueue(
                serverId = serverId,
                songs = snapshot.songs,
                currentLibraryIndex = source.currentIndex,
                libraryOffset = source.windowOffset,
                positionMs = snapshot.positionMs,
            )
            return
        }

        val restored = if (offlineOnly) {
            snapshot.offlinePlayableRestorePlan(serverId) ?: return
        } else {
            plan
        }
        playbackManager.restoreQueue(
            serverId = serverId,
            songs = restored.songs,
            startIndex = restored.startIndex,
            positionMs = restored.positionMs,
        )
    }

    private fun LocalPlayQueueSnapshot.hasLibrarySongsSource(): Boolean {
        return source?.type == LocalPlayQueueSnapshotSourceType.LIBRARY_SONGS
    }

    private suspend fun LocalPlayQueueSnapshot.offlinePlayableRestorePlan(
        serverId: Long,
    ): LocalPlayQueueRestorePlan? {
        val localCacheQuality = StreamQuality.entries.last()
        val downloadedSongIds = cachedSongRepository.getPlayableCachedSongs(
            serverId, songs.map(Song::id), localCacheQuality,
        ).keys
        val streamCachedSongIds = streamCacheRepository.getStreamCacheSummary(serverId).cachedSongIds
        val originalStartIndex = songs.currentSongIndex(currentSongId, this).coerceAtLeast(0)
        val playableSongs = songs.withIndex()
            .filter { (_, song) -> song.id in downloadedSongIds || song.id in streamCachedSongIds }
        if (playableSongs.isEmpty()) return null

        val startItem = playableSongs.firstOrNull { (index, _) -> index >= originalStartIndex }
            ?: playableSongs.first()
        val startIndex = playableSongs.indexOfFirst { (index, _) -> index == startItem.index }
        return LocalPlayQueueRestorePlan(
            songs = playableSongs.map { (_, song) -> song },
            startIndex = startIndex.coerceAtLeast(0),
            positionMs = if (startItem.value.id == currentSongId) positionMs else 0L,
        )
    }

    private fun loadCachedContent(serverId: Long) {
        lastLoadedServerId = serverId
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        cachedContentLoadJob?.cancel()
        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                suspend fun <T> loadCachedOrNull(block: suspend () -> T): T? = try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    null
                }

                val artists = loadCachedOrNull { libraryCacheRepository.getArtists(serverId, hideMergedArtists = uiState.value.appPreferences.hideMergedArtists) }
                if (artists != null && isServerSessionCurrent(serverId, sessionGeneration)) {
                    mutableUiState.update { state ->
                        if (
                            !isServerSessionCurrent(serverId, sessionGeneration) ||
                            state.libraryIndexes != null ||
                            state.hasLoadedArtistsFromNetwork
                        ) {
                            return@update state
                        }
                        state.copy(libraryIndexes = artists.regroupByLocale(currentIndexingLocale()))
                    }
                }
                AlbumListType.entries.forEach { albumFeed ->
                    val albums = loadCachedOrNull { libraryCacheRepository.getAlbums(serverId, albumFeed) }
                    if (!albums.isNullOrEmpty() && isServerSessionCurrent(serverId, sessionGeneration)) {
                        val current = uiState.value
                        val displayAlbums = albums
                            .withoutUnknownAlbumPlaceholders()
                            .sortedForAlbumFeedOnDefault(
                                type = albumFeed,
                                locale = current.appPreferences.language.indexingLocale(),
                                ignoredArticles = current.libraryIndexes?.ignoredArticles,
                            )
                        mutableUiState.update { state ->
                            val existingFeed = state.albumFeedState(albumFeed)
                            if (
                                !isServerSessionCurrent(serverId, sessionGeneration) ||
                                existingFeed.albums.isNotEmpty() ||
                                existingFeed.hasLoadedFromNetwork
                            ) {
                                return@update state
                            }
                            state.copy(
                                albumFeeds = state.albumFeeds.updateFeed(albumFeed) {
                                    it.copy(
                                        albums = displayAlbums,
                                        offset = displayAlbums.size,
                                        hasMore = albumFeed.supportsPagination(),
                                    )
                                },
                            )
                        }
                    }
                }
                val playlists = loadCachedOrNull { libraryCacheRepository.getPlaylists(serverId) }
                if (!playlists.isNullOrEmpty() && isServerSessionCurrent(serverId, sessionGeneration)) {
                    mutableUiState.update { state ->
                        if (
                            !isServerSessionCurrent(serverId, sessionGeneration) ||
                            state.playlists.isNotEmpty()
                        ) {
                            return@update state
                        }
                        state.copy(playlists = playlists)
                    }
                }
                val songsPageSize = uiState.value.appPreferences.songsPageSize
                val songs = loadCachedOrNull { libraryCacheRepository.getSongsPage(serverId, songsPageSize, 0) }
                if (!songs.isNullOrEmpty() && isServerSessionCurrent(serverId, sessionGeneration)) {
                    mutableUiState.update { state ->
                        if (
                            !isServerSessionCurrent(serverId, sessionGeneration) ||
                            state.songs.isNotEmpty() ||
                            state.hasLoadedSongsFromNetwork
                        ) {
                            return@update state
                        }
                        state.copy(
                            songs = songs,
                            songsOffset = 0,
                            hasPreviousSongs = false,
                            hasMoreSongs = songs.size >= songsPageSize,
                        )
                    }
                }
            } finally {
                if (cachedContentLoadJob === currentJob) {
                    cachedContentLoadJob = null
                }
            }
        }
        cachedContentLoadJob = job
    }

    private fun refreshServerContent(serverId: Long, forceRefresh: Boolean = false) {
        loadServerContent(serverId, forceRefresh)
    }

    private fun loadServerContent(
        serverId: Long,
        forceRefresh: Boolean = false,
    ) {
        lastLoadedServerId = serverId
        loadArtists(serverId, forceRefresh)
        loadAlbums(serverId, uiState.value.selectedAlbumFeed, forceRefresh)
        loadPlaylists(serverId, forceRefresh)
        if (uiState.value.selectedBrowseSection == BrowseSection.SONGS) {
            loadSongs(serverId, forceRefresh)
        }
    }

    private fun loadArtists(
        serverId: Long,
        forceRefresh: Boolean = false,
    ) {
        if (
            !forceRefresh &&
            (
                uiState.value.isArtistsLoading ||
                    artistsLoadJob?.isActive == true ||
                    (uiState.value.libraryIndexes != null && (uiState.value.hasLoadedArtistsFromNetwork || endpointStatus.value.isOfflineDegraded))
                )
        ) {
            return
        }
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        artistsLoadJob?.cancel()

        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                mutableUiState.update {
                    if (!isServerSessionCurrent(serverId, sessionGeneration)) return@update it
                    it.copy(isArtistsLoading = true, artistsError = null)
                }

                if (!forceRefresh) {
                    val cached = runCatching { libraryCacheRepository.getArtists(serverId, hideMergedArtists = uiState.value.appPreferences.hideMergedArtists) }.getOrNull()
                    if (cached != null && isServerSessionCurrent(serverId, sessionGeneration)) {
                        mutableUiState.update {
                            if (!isServerSessionCurrent(serverId, sessionGeneration)) return@update it
                            it.copy(libraryIndexes = cached.regroupByLocale(currentIndexingLocale()))
                        }
                    }
                }

                runCatching {
                    subsonicRepository.getIndexes(serverId).data
                }.onSuccess { indexes ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration)) return@onSuccess
                    runCatching { libraryCacheRepository.saveArtists(serverId, indexes) }
                        .onFailure { Log.w("SakiApp", "Failed to cache artists", it) }
                    val mergedIndexes = runCatching {
                        libraryCacheRepository.getArtists(serverId, hideMergedArtists = uiState.value.appPreferences.hideMergedArtists)
                    }.getOrNull() ?: indexes
                    if (isServerSessionCurrent(serverId, sessionGeneration)) {
                        mutableUiState.update {
                            if (!isServerSessionCurrent(serverId, sessionGeneration)) return@update it
                            it.copy(
                                libraryIndexes = mergedIndexes.regroupByLocale(currentIndexingLocale()),
                                hasLoadedArtistsFromNetwork = true,
                                isArtistsLoading = false,
                                artistsError = null,
                            )
                        }
                    }
                }.onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    if (isServerSessionCurrent(serverId, sessionGeneration)) {
                        var hasExisting = false
                        val errorText = throwable.localizedOr(R.string.error_load_artists)
                        mutableUiState.update {
                            if (!isServerSessionCurrent(serverId, sessionGeneration)) return@update it
                            hasExisting = it.libraryIndexes != null
                            it.copy(
                                isArtistsLoading = false,
                                artistsError = if (hasExisting) null else errorText,
                            )
                        }
                        if (hasExisting && !endpointStatus.value.isOfflineDegraded && isServerSessionCurrent(serverId, sessionGeneration)) {
                            snackbarMessages.emit(SnackbarMessage(errorText))
                        }
                    }
                }
            } finally {
                if (artistsLoadJob === currentJob) {
                    artistsLoadJob = null
                }
            }
        }
        artistsLoadJob = job
    }

    private fun loadAlbums(
        serverId: Long,
        type: AlbumListType,
        forceRefresh: Boolean = false,
    ) {
        val currentFeed = uiState.value.albumFeedState(type)
        val pageSize = type.albumFeedPageSize()
        if (!forceRefresh && (currentFeed.isLoading || currentFeed.hasLoadedFromNetwork || albumFeedRefreshJobs[type]?.isActive == true)) {
            return
        }
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        albumFeedRefreshJobs.remove(type)?.cancel()
        cancelAlbumFeedPaginationJobs(type)
        val feedGeneration = requestLifecycle.advanceAlbumFeed(type)

        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                if (!forceRefresh) {
                    val cached = runCatching { libraryCacheRepository.getAlbums(serverId, type) }.getOrNull()
                    val visibleCached = cached?.withoutUnknownAlbumPlaceholders().orEmpty()
                    if (visibleCached.isNotEmpty() && isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                        val current = uiState.value
                        val displayCached = visibleCached.sortedForAlbumFeedOnDefault(
                            type = type,
                            locale = current.appPreferences.language.indexingLocale(),
                            ignoredArticles = current.libraryIndexes?.ignoredArticles,
                        )
                        mutableUiState.update { state ->
                            if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                                return@update state
                            }
                            state.copy(
                                albumFeeds = state.albumFeeds.updateFeed(type) {
                                    it.copy(
                                        albums = displayCached,
                                        offset = displayCached.size,
                                        hasMore = type.supportsPagination(),
                                        error = null,
                                        loadMoreError = null,
                                        failedLoadMoreOffset = null,
                                    )
                                },
                            )
                        }
                    }
                }

                mutableUiState.update { state ->
                    if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                        return@update state
                    }
                    state.copy(
                        albumFeeds = state.albumFeeds.updateFeed(type) {
                            it.copy(
                                isLoading = true,
                                isLoadingMore = false,
                                hasMore = type.supportsPagination(),
                                error = null,
                                loadMoreError = null,
                                failedLoadMoreOffset = null,
                            )
                        },
                    )
                }

                runCatching {
                    subsonicRepository.getAlbumList(
                        serverId = serverId,
                        type = type,
                        size = pageSize,
                        offset = 0,
                    ).data
                }.onSuccess { albums ->
                    if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                        return@onSuccess
                    }
                    val uniqueAlbums = albums
                        .withoutUnknownAlbumPlaceholders()
                        .distinctBy(AlbumSummary::id)
                    val current = uiState.value
                    val displayAlbums = uniqueAlbums.sortedForAlbumFeedOnDefault(
                        type = type,
                        locale = current.appPreferences.language.indexingLocale(),
                        ignoredArticles = current.libraryIndexes?.ignoredArticles,
                    )
                    if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                        return@onSuccess
                    }
                    mutableUiState.update { state ->
                        if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                            return@update state
                        }
                        state.copy(
                            albumFeeds = state.albumFeeds.updateFeed(type) {
                                it.copy(
                                    albums = displayAlbums,
                                    offset = albums.size,
                                    hasMore = type.supportsPagination() && albums.size >= pageSize,
                                    isLoading = false,
                                    isLoadingMore = false,
                                    error = null,
                                    loadMoreError = null,
                                    failedLoadMoreOffset = null,
                                    hasLoadedFromNetwork = true,
                                )
                            },
                        )
                    }
                    runCatching { libraryCacheRepository.saveAlbums(serverId, type, displayAlbums) }
                        .onFailure { Log.w("SakiApp", "Failed to cache albums", it) }
                    if (
                        isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration) &&
                        type.supportsAlbumFastScroll() &&
                        albums.size >= pageSize
                    ) {
                        startSortedAlbumPrefetch(
                            serverId = serverId,
                            sessionGeneration = sessionGeneration,
                            type = type,
                            feedGeneration = feedGeneration,
                            pageSize = pageSize,
                        )
                    }
                }.onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    if (isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                        var hasExisting = false
                        val errorText = throwable.localizedOr(R.string.error_load_albums)
                        mutableUiState.update { state ->
                            if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                                return@update state
                            }
                            hasExisting = state.albumFeedState(type).albums.isNotEmpty()
                            state.copy(
                                albumFeeds = state.albumFeeds.updateFeed(type) {
                                    it.copy(
                                        isLoading = false,
                                        isLoadingMore = false,
                                        error = if (hasExisting) null else errorText,
                                        loadMoreError = null,
                                        failedLoadMoreOffset = null,
                                    )
                                },
                            )
                        }
                        if (hasExisting && !endpointStatus.value.isOfflineDegraded && isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                            snackbarMessages.emit(SnackbarMessage(errorText))
                        }
                    }
                }
            } finally {
                if (albumFeedRefreshJobs[type] === currentJob) {
                    albumFeedRefreshJobs.remove(type)
                }
            }
        }
        albumFeedRefreshJobs[type] = job
    }

    private fun startSortedAlbumPrefetch(
        serverId: Long,
        sessionGeneration: Long,
        type: AlbumListType,
        feedGeneration: Long,
        pageSize: Int,
    ) {
        if (!type.supportsAlbumFastScroll()) return
        if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) return
        sortedAlbumPrefetchJobs.remove(type)?.cancel()

        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                loadRemainingSortedAlbumPages(
                    serverId = serverId,
                    sessionGeneration = sessionGeneration,
                    type = type,
                    feedGeneration = feedGeneration,
                    pageSize = pageSize,
                    onReleasePrefetchJob = {
                        if (sortedAlbumPrefetchJobs[type] === currentJob) {
                            sortedAlbumPrefetchJobs.remove(type)
                        }
                    },
                )
            } finally {
                if (sortedAlbumPrefetchJobs[type] === currentJob) {
                    sortedAlbumPrefetchJobs.remove(type)
                }
            }
        }
        sortedAlbumPrefetchJobs[type] = job
    }

    private suspend fun loadRemainingSortedAlbumPages(
        serverId: Long,
        sessionGeneration: Long,
        type: AlbumListType,
        feedGeneration: Long,
        pageSize: Int,
        onReleasePrefetchJob: () -> Unit,
    ) {
        if (!type.supportsAlbumFastScroll()) return
        if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) return

        val initialState = uiState.value
        val initialFeed = initialState.albumFeedState(type)
        if (!initialFeed.hasMore || initialFeed.isLoadingMore) {
            cacheSortedAlbumPrefetch(serverId, type, initialFeed.albums)
            return
        }

        var rawOffset = initialFeed.offset
        var mergedAlbums = initialFeed.albums
        var shouldContinue = true

        mutableUiState.update { current ->
            if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                return@update current
            }
            current.copy(
                albumFeeds = current.albumFeeds.updateFeed(type) {
                    it.copy(
                        isLoadingMore = true,
                        error = null,
                        loadMoreError = null,
                        failedLoadMoreOffset = null,
                    )
                },
            )
        }

        while (shouldContinue && isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
            val page = try {
                subsonicRepository.getAlbumList(
                    serverId = serverId,
                    type = type,
                    size = pageSize,
                    offset = rawOffset,
                ).data
            } catch (exception: CancellationException) {
                throw exception
            } catch (throwable: Throwable) {
                if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                    return
                }
                Log.w("SakiApp", "Failed to prefetch sorted album page", throwable)
                val current = uiState.value
                val cachedPartialAlbums = mergedAlbums.sortedForAlbumFeedOnDefault(
                    type = type,
                    locale = current.appPreferences.language.indexingLocale(),
                    ignoredArticles = current.libraryIndexes?.ignoredArticles,
                )
                if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                    return
                }
                onReleasePrefetchJob()
                val errorText = throwable.localizedOr(R.string.error_load_albums)
                mutableUiState.update { latest ->
                    if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                        return@update latest
                    }
                    latest.copy(
                        albumFeeds = latest.albumFeeds.updateFeed(type) { feedState ->
                            feedState.withSortedPrefetchFailure(
                                partialAlbums = cachedPartialAlbums,
                                offset = rawOffset,
                                errorText = errorText,
                            )
                        },
                    )
                }
                if (
                    cachedPartialAlbums.isNotEmpty() &&
                    !endpointStatus.value.isOfflineDegraded &&
                    isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)
                ) {
                    snackbarMessages.emit(SnackbarMessage(errorText))
                }
                cacheSortedAlbumPrefetch(serverId, type, cachedPartialAlbums)
                return
            }

            if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) return

            val visiblePage = page.withoutUnknownAlbumPlaceholders()
            mergedAlbums = withContext(Dispatchers.Default) {
                (mergedAlbums + visiblePage).distinctBy(AlbumSummary::id)
            }
            rawOffset += page.size
            shouldContinue = page.size >= pageSize
        }

        if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) return

        val current = uiState.value
        val displayAlbums = mergedAlbums.sortedForAlbumFeedOnDefault(
            type = type,
            locale = current.appPreferences.language.indexingLocale(),
            ignoredArticles = current.libraryIndexes?.ignoredArticles,
        )
        if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) return
        onReleasePrefetchJob()
        mutableUiState.update { latest ->
            if (!isAlbumFeedRequestCurrent(serverId, sessionGeneration, type, feedGeneration)) {
                return@update latest
            }
            latest.copy(
                albumFeeds = latest.albumFeeds.updateFeed(type) {
                    it.copy(
                        albums = displayAlbums,
                        offset = rawOffset,
                        hasMore = shouldContinue,
                        isLoadingMore = false,
                        error = null,
                        loadMoreError = null,
                        failedLoadMoreOffset = null,
                    )
                },
            )
        }
        cacheSortedAlbumPrefetch(serverId, type, displayAlbums)
    }

    private suspend fun cacheSortedAlbumPrefetch(
        serverId: Long,
        type: AlbumListType,
        albums: List<AlbumSummary>?,
    ) {
        if (albums == null) return
        try {
            libraryCacheRepository.saveAlbums(serverId, type, albums)
        } catch (exception: CancellationException) {
            throw exception
        } catch (throwable: Throwable) {
            Log.w("SakiApp", "Failed to cache prefetched albums", throwable)
        }
    }

    private fun loadPlaylists(
        serverId: Long,
        forceRefresh: Boolean = false,
    ) {
        if (
            !forceRefresh &&
            (uiState.value.isPlaylistsLoading || uiState.value.playlists.isNotEmpty() || playlistsLoadJob?.isActive == true)
        ) {
            return
        }
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        playlistsLoadJob?.cancel()

        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                if (!forceRefresh) {
                    val cached = runCatching { libraryCacheRepository.getPlaylists(serverId) }.getOrNull()
                    if (!cached.isNullOrEmpty() && isServerSessionCurrent(serverId, sessionGeneration)) {
                        mutableUiState.update {
                            if (!isServerSessionCurrent(serverId, sessionGeneration)) return@update it
                            it.copy(playlists = cached)
                        }
                    }
                }

                mutableUiState.update {
                    if (!isServerSessionCurrent(serverId, sessionGeneration)) return@update it
                    it.copy(isPlaylistsLoading = true, playlistsError = null)
                }

                runCatching {
                    subsonicRepository.getPlaylists(serverId).data
                }.onSuccess { playlists ->
                    if (!isServerSessionCurrent(serverId, sessionGeneration)) return@onSuccess
                    if (isServerSessionCurrent(serverId, sessionGeneration)) {
                        mutableUiState.update {
                            if (!isServerSessionCurrent(serverId, sessionGeneration)) return@update it
                            it.copy(playlists = playlists, isPlaylistsLoading = false, playlistsError = null)
                        }
                    }
                    runCatching { libraryCacheRepository.savePlaylists(serverId, playlists) }
                        .onFailure { Log.w("SakiApp", "Failed to cache playlists", it) }
                    if (isServerSessionCurrent(serverId, sessionGeneration)) {
                        prefetchPlaylistDetails(serverId, sessionGeneration, playlists)
                    }
                }.onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    if (isServerSessionCurrent(serverId, sessionGeneration)) {
                        var hasExisting = false
                        val errorText = throwable.localizedOr(R.string.error_load_playlists)
                        mutableUiState.update {
                            if (!isServerSessionCurrent(serverId, sessionGeneration)) return@update it
                            hasExisting = it.playlists.isNotEmpty()
                            it.copy(
                                isPlaylistsLoading = false,
                                playlistsError = if (hasExisting) null else errorText,
                            )
                        }
                        if (hasExisting && !endpointStatus.value.isOfflineDegraded && isServerSessionCurrent(serverId, sessionGeneration)) {
                            snackbarMessages.emit(SnackbarMessage(errorText))
                        }
                    }
                }
            } finally {
                if (playlistsLoadJob === currentJob) {
                    playlistsLoadJob = null
                }
            }
        }
        playlistsLoadJob = job
    }

    private suspend fun prefetchPlaylistDetails(
        serverId: Long,
        sessionGeneration: Long,
        playlists: List<PlaylistSummary>,
    ) {
        val candidates = playlists.asSequence()
            .filter { playlist -> (playlist.songCount ?: Int.MAX_VALUE) <= PLAYLIST_DETAIL_PREFETCH_MAX_SONGS }
            .take(PLAYLIST_DETAIL_PREFETCH_LIMIT)
            .toList()
        if (candidates.isEmpty()) return

        val cachedIds = try {
            libraryCacheRepository.getCachedPlaylistDetailIds(serverId, candidates.map(PlaylistSummary::id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w("SakiApp", "Failed to read cached playlist detail ids", e)
            emptySet()
        }

        candidates.filterNot { playlist -> playlist.id in cachedIds }.forEach { playlistSummary ->
            if (!isServerSessionCurrent(serverId, sessionGeneration) || endpointStatus.value.isOfflineDegraded) return
            try {
                val playlist = subsonicRepository.getPlaylist(serverId, playlistSummary.id).data
                if (!isServerSessionCurrent(serverId, sessionGeneration)) return
                try {
                    libraryCacheRepository.savePlaylistDetail(serverId, playlist)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.w("SakiApp", "Failed to prefetch playlist detail", e)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w("SakiApp", "Failed to prefetch playlist detail", e)
            }
        }
    }

    private fun loadSongs(
        serverId: Long,
        forceRefresh: Boolean = false,
    ) {
        val currentState = uiState.value
        if (
            !forceRefresh &&
            (
                currentState.isSongsLoading ||
                    songsRefreshJob?.isActive == true ||
                    (currentState.songs.isNotEmpty() && (currentState.hasLoadedSongsFromNetwork || endpointStatus.value.isOfflineDegraded))
                )
        ) {
            return
        }
        val sessionGeneration = requestLifecycle.serverSessionGeneration
        songsRefreshJob?.cancel()
        cancelSongsPaginationJobs()
        val songsGeneration = requestLifecycle.advanceSongsFeed()

        val job = viewModelScope.launch {
            val currentJob = coroutineContext[Job]
            try {
                val songsPageSize = uiState.value.appPreferences.songsPageSize
                if (!forceRefresh || endpointStatus.value.isOfflineDegraded) {
                    val cached = runCatching { libraryCacheRepository.getSongsPage(serverId, songsPageSize, 0) }.getOrNull()
                    if (!cached.isNullOrEmpty() && isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                        mutableUiState.update {
                            if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) return@update it
                            it.copy(
                                songs = cached,
                                songsOffset = 0,
                                hasPreviousSongs = false,
                                hasMoreSongs = cached.size >= songsPageSize,
                            )
                        }
                    }
                }

                if (endpointStatus.value.isOfflineDegraded) {
                    if (isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                        mutableUiState.update {
                            if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) return@update it
                            it.copy(
                                isSongsLoading = false,
                                isSongsLoadingPrevious = false,
                                isSongsLoadingMore = false,
                                songsError = null,
                                songsLoadPreviousError = null,
                                failedSongsLoadPreviousOffset = null,
                                songsLoadMoreError = null,
                                failedSongsLoadMoreOffset = null,
                            )
                        }
                    }
                    return@launch
                }

                if (isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                    mutableUiState.update {
                        if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) return@update it
                        it.copy(
                            isSongsLoading = true,
                            isSongsLoadingPrevious = false,
                            isSongsLoadingMore = false,
                            songsError = null,
                            songsLoadPreviousError = null,
                            failedSongsLoadPreviousOffset = null,
                            songsLoadMoreError = null,
                            failedSongsLoadMoreOffset = null,
                        )
                    }
                }

                try {
                    val cachedAt = nextLibraryRefreshTime()
                    val result = fetchSongsPage(serverId, offset = 0, cachedAt = cachedAt, limit = songsPageSize)
                    if (isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                        mutableUiState.update {
                            if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) return@update it
                            it.copy(
                                songs = result.songs,
                                songsOffset = 0,
                                hasPreviousSongs = false,
                                hasMoreSongs = result.hasMore,
                                hasLoadedSongsFromNetwork = true,
                                isSongsLoading = false,
                                isSongsLoadingPrevious = false,
                                isSongsLoadingMore = false,
                                songsError = null,
                                songsLoadPreviousError = null,
                                failedSongsLoadPreviousOffset = null,
                                songsLoadMoreError = null,
                                failedSongsLoadMoreOffset = null,
                            )
                        }
                    }
                    if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) return@launch
                    libraryCacheRepository.saveSongsWindow(
                        serverId = serverId,
                        songs = result.songs.take(SONGS_DISPLAY_WINDOW_SIZE),
                        cachedAt = cachedAt,
                        startOrder = 0,
                    )
                    if (!result.hasMore) {
                        libraryCacheRepository.pruneSongMetadataBefore(serverId, cachedAt)
                    }
                    if (isServerSessionCurrent(serverId, sessionGeneration)) {
                        refreshCachedArtistIndex(serverId)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (throwable: Throwable) {
                    if (isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                        val cached = runCatching { libraryCacheRepository.getSongsPage(serverId, songsPageSize, 0) }.getOrNull()
                        if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) return@launch
                        val errorText = throwable.localizedOr(R.string.error_load_songs)
                        var hasFallbackSongs = false
                        mutableUiState.update {
                            if (!isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) return@update it
                            hasFallbackSongs = !cached.isNullOrEmpty() || it.songs.isNotEmpty()
                            if (!cached.isNullOrEmpty()) {
                                it.copy(
                                    songs = cached,
                                    songsOffset = 0,
                                    hasPreviousSongs = false,
                                    hasMoreSongs = cached.size >= songsPageSize,
                                    hasLoadedSongsFromNetwork = false,
                                    isSongsLoading = false,
                                    isSongsLoadingPrevious = false,
                                    isSongsLoadingMore = false,
                                    songsError = null,
                                    songsLoadPreviousError = null,
                                    failedSongsLoadPreviousOffset = null,
                                    songsLoadMoreError = null,
                                    failedSongsLoadMoreOffset = null,
                                )
                            } else if (it.songs.isNotEmpty()) {
                                it.copy(
                                    isSongsLoading = false,
                                    isSongsLoadingPrevious = false,
                                    isSongsLoadingMore = false,
                                    songsError = null,
                                    songsLoadPreviousError = null,
                                    failedSongsLoadPreviousOffset = null,
                                    songsLoadMoreError = null,
                                    failedSongsLoadMoreOffset = null,
                                )
                            } else {
                                it.copy(
                                    isSongsLoading = false,
                                    isSongsLoadingPrevious = false,
                                    isSongsLoadingMore = false,
                                    songsError = errorText,
                                    songsLoadPreviousError = null,
                                    failedSongsLoadPreviousOffset = null,
                                    songsLoadMoreError = null,
                                    failedSongsLoadMoreOffset = null,
                                )
                            }
                        }
                        if (hasFallbackSongs && !endpointStatus.value.isOfflineDegraded && isSongsRequestCurrent(serverId, sessionGeneration, songsGeneration)) {
                            snackbarMessages.emit(SnackbarMessage(errorText))
                        }
                    }
                }
            } finally {
                if (songsRefreshJob === currentJob) {
                    songsRefreshJob = null
                }
            }
        }
        songsRefreshJob = job
    }

    private suspend fun loadCachedSongsPage(
        serverId: Long,
        offset: Int,
        limit: Int = DEFAULT_SONGS_PAGE_SIZE,
    ): SongsPageResult {
        val songs = libraryCacheRepository.getSongsPage(serverId, limit, offset)
        return SongsPageResult(
            songs = songs,
            hasMore = songs.size >= limit,
        )
    }

    private suspend fun refreshCachedArtistIndex(serverId: Long) {
        val session = requestLifecycle.serverSessionGeneration
        val hideMerged = uiState.value.appPreferences.hideMergedArtists
        val artists = runCatching { libraryCacheRepository.getArtists(serverId, hideMergedArtists = hideMerged) }.getOrNull() ?: return
        coroutineContext.ensureActive()
        if (isServerSessionCurrent(serverId, session) && uiState.value.appPreferences.hideMergedArtists == hideMerged) {
            mutableUiState.update {
                it.copy(libraryIndexes = artists.regroupByLocale(currentIndexingLocale()))
            }
        }
    }

    // Navidrome supports empty query in search3 to return all songs.
    // This is not standard Subsonic behavior and may not work on other servers.
    private suspend fun fetchSongsPage(
        serverId: Long,
        offset: Int,
        cachedAt: Long,
        limit: Int = DEFAULT_SONGS_PAGE_SIZE,
    ): SongsPageResult = withContext(Dispatchers.IO) {
        val songs = subsonicRepository.search(
            serverId = serverId,
            query = "",
            artistCount = 0,
            albumCount = 0,
            songCount = limit,
            songOffset = offset,
        ).data.songs
        coroutineContext.ensureActive()
        libraryCacheRepository.saveSongMetadataPage(
            serverId, songs, cachedAt, startOrder = offset, endReached = songs.size < limit,
        )
        SongsPageResult(
            songs = songs,
            hasMore = songs.size >= limit,
        )
    }

    private suspend fun syncAllSongMetadata(
        serverId: Long,
    ): Int = withContext(Dispatchers.IO) {
        val cachedAt = nextLibraryRefreshTime()
        val displaySongs = mutableListOf<Song>()
        var syncedCount = 0
        var offset = 0
        while (true) {
            val songs = subsonicRepository.search(
                serverId = serverId,
                query = "",
                artistCount = 0,
                albumCount = 0,
                songCount = SONG_METADATA_SYNC_PAGE_SIZE,
                songOffset = offset,
            ).data.songs
            coroutineContext.ensureActive()
            libraryCacheRepository.saveSongMetadataPage(
                serverId, songs, cachedAt, startOrder = offset, endReached = songs.size < SONG_METADATA_SYNC_PAGE_SIZE,
            )
            syncedCount += songs.size
            if (displaySongs.size < SONGS_DISPLAY_WINDOW_SIZE) {
                displaySongs.addAll(songs.take(SONGS_DISPLAY_WINDOW_SIZE - displaySongs.size))
            }
            mutableUiState.update {
                if (it.selectedServerId == serverId && coroutineContext[Job]?.isActive == true) {
                    it.copy(songMetadataSyncCount = syncedCount)
                } else it
            }
            if (songs.size < SONG_METADATA_SYNC_PAGE_SIZE) break
            offset += songs.size
        }
        libraryCacheRepository.saveSongsWindow(serverId, displaySongs, cachedAt, startOrder = 0)
        libraryCacheRepository.pruneSongMetadataBefore(serverId, cachedAt)
        syncedCount
    }

    private suspend fun buildArtistTopSongs(
        serverId: Long,
        artist: Artist,
    ): List<Song> = coroutineScope {
        artist.albums
            .chunked(6)
            .flatMap { batch ->
                batch.map { album -> async { subsonicRepository.getAlbum(serverId, album.id).data } }
                    .map { it.await() }
            }
            .flatMap { album ->
                album.songs
                    .filter { song -> song.belongsToArtistInAlbum(artist, album) }
                    .map { song -> song.withFallbackAlbumMetadata(album) }
            }
            .distinctBy(Song::id)
    }

    private fun isSearchRequestCurrent(
        requestId: Long,
        serverId: Long?,
        query: String,
    ): Boolean {
        val state = uiState.value
        return searchCoordinator.isCurrent(requestId) &&
            state.selectedServerId == serverId &&
            state.isSearchActive &&
            state.searchQuery.trim() == query
    }

    private suspend fun performSearch(
        requestId: Long,
        query: String,
    ) {
        if (!searchCoordinator.isCurrent(requestId)) return
        val serverId = uiState.value.selectedServerId
        if (!uiState.value.isSearchActive || serverId == null || query.isBlank()) {
            mutableUiState.update { state ->
                if (!searchCoordinator.isCurrent(requestId)) {
                    return@update state
                }
                state.copy(
                    searchResults = SearchResults(),
                    isSearchLoading = false,
                    searchError = null,
                )
            }
            return
        }

        mutableUiState.update { state ->
            if (!searchCoordinator.isCurrent(requestId)) {
                return@update state
            }
            state.copy(
                isSearchLoading = true,
                searchError = null,
            )
        }

        try {
            val results = if (endpointStatus.value.isOfflineDegraded) {
                libraryCacheRepository.searchCached(
                    serverId = serverId,
                    query = query,
                    artistCount = 8,
                    albumCount = 10,
                    songCount = 20,
                )
            } else {
                subsonicRepository.search(
                    serverId = serverId,
                    query = query,
                    artistCount = 8,
                    albumCount = 10,
                    songCount = 20,
                ).data
            }
            if (isSearchRequestCurrent(requestId, serverId, query)) {
                mutableUiState.update { state ->
                    if (!isSearchRequestCurrent(requestId, serverId, query)) {
                        return@update state
                    }
                    state.copy(
                        searchResults = results,
                        isSearchLoading = false,
                        searchError = null,
                    )
                }
                if (isSearchRequestCurrent(requestId, serverId, query)) {
                    saveRecentSearchQuery(query)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (throwable: Throwable) {
            if (!isSearchRequestCurrent(requestId, serverId, query)) return
            val cachedResults = try {
                libraryCacheRepository.searchCached(
                    serverId = serverId,
                    query = query,
                    artistCount = 8,
                    albumCount = 10,
                    songCount = 20,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (!isSearchRequestCurrent(requestId, serverId, query)) return
            if (cachedResults != null && !cachedResults.isEmpty()) {
                mutableUiState.update { state ->
                    if (!isSearchRequestCurrent(requestId, serverId, query)) {
                        return@update state
                    }
                    state.copy(
                        searchResults = cachedResults,
                        isSearchLoading = false,
                        searchError = null,
                    )
                }
                if (isSearchRequestCurrent(requestId, serverId, query)) {
                    saveRecentSearchQuery(query)
                }
            } else {
                mutableUiState.update { state ->
                    if (!isSearchRequestCurrent(requestId, serverId, query)) {
                        return@update state
                    }
                    state.copy(
                        searchResults = SearchResults(),
                        isSearchLoading = false,
                        searchError = throwable.localizedOr(R.string.error_search_server),
                    )
                }
            }
        }
    }

    private suspend fun saveRecentSearchQuery(query: String) {
        runCatching { appPreferencesRepository.addRecentSearchQuery(query) }
            .onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w("SakiApp", "Failed to save recent search query", throwable)
            }
    }

    private fun clearSearchState() {
        searchCoordinator.clear()
        mutableUiState.update { state ->
            state.copy(
                isSearchActive = false,
                searchQuery = "",
                searchResults = SearchResults(),
                isSearchLoading = false,
                searchError = null,
            )
        }
    }

    fun refreshEndpointStatus() {
        refreshEndpointStatus(settledProbeServerId = endpointStatus.value.settledProbeServerId)
    }

    private fun refreshEndpointStatus(settledProbeServerId: Long?) {
        mutableEndpointStatus.value = endpointSelector.statusFor(uiState.value.selectedServerId, settledProbeServerId)
    }

    fun forceEndpoint(endpointId: Long) {
        val serverId = uiState.value.selectedServerId ?: return
        if (endpointSelector.getActiveEndpointId(serverId) == endpointId && endpointSelector.isForced(serverId)) {
            endpointSelector.clearForce(serverId)
        } else {
            endpointSelector.forceEndpoint(serverId, endpointId)
        }
    }

    fun reprobeEndpoints() {
        val serverId = uiState.value.selectedServerId ?: return
        val server = uiState.value.servers.find { it.id == serverId } ?: return
        mutableEndpointStatus.update { it.copy(isProbing = true) }
        viewModelScope.launch {
            try {
                endpointSelector.probe(serverId, server)
                refreshEndpointStatus()
            } finally {
                refreshEndpointStatus()
            }
        }
    }

    fun exportConfig(uri: android.net.Uri) {
        viewModelScope.launch {
            runCatching {
                val json = configBackupManager.exportToJson()
                writeBackup(json, Dispatchers.IO) { appContext.contentResolver.openOutputStream(uri, "wt") }
            }
                .onSuccess { written ->
                    val message = if (written) R.string.message_backup_exported else R.string.message_export_failed
                    snackbarMessages.tryEmit(SnackbarMessage(UiText.resource(message)))
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    snackbarMessages.tryEmit(
                        SnackbarMessage(e.localizedOr(R.string.message_export_failed)),
                    )
                }
        }
    }

    fun importConfig(uri: android.net.Uri, onSuccess: (() -> Unit)? = null) {
        viewModelScope.launch {
            try {
                val json = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
                } ?: run {
                    snackbarMessages.tryEmit(SnackbarMessage(UiText.resource(R.string.message_cannot_read_backup)))
                    return@launch
                }
                when (val result = configBackupManager.importFromJson(json)) {
                    is ImportResult.Success -> {
                        val settingsSuffix = if (result.settingsRestored) {
                            UiText.resource(R.string.message_import_settings_suffix)
                        } else {
                            ""
                        }
                        snackbarMessages.tryEmit(
                            SnackbarMessage(UiText.plural(
                                R.plurals.message_import_success,
                                result.serversImported,
                                result.serversImported,
                                settingsSuffix,
                            )),
                        )
                        onSuccess?.invoke()
                    }
                    is ImportResult.InvalidFormat -> snackbarMessages.tryEmit(SnackbarMessage(UiText.resource(R.string.message_invalid_backup)))
                    is ImportResult.UnsupportedVersion -> snackbarMessages.tryEmit(
                        SnackbarMessage(UiText.resource(R.string.message_unsupported_backup_version, result.version)),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbarMessages.tryEmit(SnackbarMessage(e.localizedOr(R.string.message_import_failed)))
            }
        }
    }
}

internal fun EndpointSelector.statusFor(serverId: Long?, settledProbeServerId: Long?): EndpointStatus {
    if (serverId == null) return EndpointStatus()
    val activeEndpoint = getActiveEndpoint(serverId)
    return EndpointStatus(
        activeEndpointLabel = activeEndpoint?.displayLabel(),
        activeEndpointId = activeEndpoint?.id,
        isForced = isForced(serverId),
        isProbeComplete = hasCompletedProbe(serverId),
        isProbing = isProbeInProgress(serverId),
        settledProbeServerId = settledProbeServerId,
        probeResults = getLastProbeResults(serverId).map { result ->
            EndpointProbeInfo(
                id = result.endpoint.id,
                label = result.endpoint.displayLabel(),
                baseUrl = result.endpoint.baseUrl,
                latencyMs = result.latencyMs,
                reachable = result.reachable,
            )
        },
    )
}

data class EndpointStatus(
    val activeEndpointLabel: UiText? = null,
    val activeEndpointId: Long? = null,
    val isForced: Boolean = false,
    val probeResults: List<EndpointProbeInfo> = emptyList(),
    val isProbing: Boolean = false,
    val isProbeComplete: Boolean = false,
    val settledProbeServerId: Long? = null,
) {
    val isOfflineDegraded: Boolean
        get() = activeEndpointId == null &&
            isProbeComplete &&
            probeResults.isNotEmpty() &&
            probeResults.none { it.reachable }

    fun shouldShowOfflineBanner(serverId: Long?): Boolean =
        serverId != null && serverId == settledProbeServerId && isOfflineDegraded
}

data class EndpointProbeInfo(
    val id: Long,
    val label: UiText,
    val baseUrl: String,
    val latencyMs: Long?,
    val reachable: Boolean,
)

private data class SongsPageResult(
    val songs: List<Song>,
    val hasMore: Boolean,
)

private fun List<Song>.excludingKnownSongIds(knownSongIds: Set<String>): List<Song> {
    val seenSongIds = knownSongIds.toHashSet()
    return filter { song -> seenSongIds.add(song.id) }
}

private fun SearchResults.isEmpty(): Boolean = artists.isEmpty() && albums.isEmpty() && songs.isEmpty()

enum class BrowseSection {
    ARTISTS,
    ALBUMS,
    PLAYLISTS,
    SONGS,
}

private fun DefaultBrowseTab.toBrowseSection(): BrowseSection = when (this) {
    DefaultBrowseTab.ARTISTS -> BrowseSection.ARTISTS
    DefaultBrowseTab.ALBUMS -> BrowseSection.ALBUMS
    DefaultBrowseTab.PLAYLISTS -> BrowseSection.PLAYLISTS
    DefaultBrowseTab.SONGS -> BrowseSection.SONGS
}

data class AlbumFeedState(
    val albums: List<AlbumSummary> = emptyList(),
    val isLoading: Boolean = false,
    val offset: Int = 0,
    val hasMore: Boolean = true,
    val isLoadingMore: Boolean = false,
    val error: UiText? = null,
    val loadMoreError: UiText? = null,
    val failedLoadMoreOffset: Int? = null,
    val hasLoadedFromNetwork: Boolean = false,
)

internal fun AlbumFeedState.withSortedPrefetchFailure(
    partialAlbums: List<AlbumSummary>,
    offset: Int,
    errorText: UiText,
): AlbumFeedState = copy(
    albums = partialAlbums,
    offset = offset,
    hasMore = true,
    isLoadingMore = false,
    error = if (partialAlbums.isEmpty()) errorText else null,
    loadMoreError = if (partialAlbums.isNotEmpty()) errorText else null,
    failedLoadMoreOffset = if (partialAlbums.isNotEmpty()) offset else null,
)

internal fun cancelInvalidatedDownloads(
    downloads: Map<Pair<Long, String>, Job>,
    previous: List<ServerConfig>,
    current: List<ServerConfig>,
) {
    downloads.filterKeys { (serverId, _) ->
        val old = previous.firstOrNull { it.id == serverId }
        current.none { it.id == serverId && (old == null || old.sameConnectionAs(it)) }
    }.values.forEach { it.cancel() }
}

internal class BrowseRequestLifecycle {
    var serverSessionGeneration: Long = 1L
        private set
    private val albumFeedGenerations = mutableMapOf<AlbumListType, Long>()
    var songsFeedGeneration: Long = 1L
        private set

    fun updateConnection(previous: ServerConfig?, selected: ServerConfig?): Boolean {
        if (previous == null && selected == null) return false
        if (previous != null && selected != null && previous.sameConnectionAs(selected)) return false
        advanceServerSession()
        return true
    }

    fun advanceServerSession(): Long {
        serverSessionGeneration += 1L
        albumFeedGenerations.clear()
        songsFeedGeneration += 1L
        return serverSessionGeneration
    }

    fun albumFeedGeneration(type: AlbumListType): Long =
        albumFeedGenerations[type] ?: 0L

    fun advanceAlbumFeed(type: AlbumListType): Long {
        val next = albumFeedGeneration(type) + 1L
        albumFeedGenerations[type] = next
        return next
    }

    fun advanceSongsFeed(): Long {
        songsFeedGeneration += 1L
        return songsFeedGeneration
    }

    fun isServerSessionCurrent(sessionGeneration: Long): Boolean =
        serverSessionGeneration == sessionGeneration

    fun isAlbumFeedCurrent(
        sessionGeneration: Long,
        type: AlbumListType,
        feedGeneration: Long,
    ): Boolean = isServerSessionCurrent(sessionGeneration) && albumFeedGeneration(type) == feedGeneration

    fun isSongsFeedCurrent(
        sessionGeneration: Long,
        songsGeneration: Long,
    ): Boolean = isServerSessionCurrent(sessionGeneration) && songsFeedGeneration == songsGeneration
}

internal fun AlbumFeedState.canLoadMoreAlbums(
    type: AlbumListType,
    isPrefetchActive: Boolean = false,
    isRetry: Boolean = false,
): Boolean {
    if (
        !type.supportsPagination() ||
        !hasMore ||
        isLoading ||
        isLoadingMore ||
        isPrefetchActive
    ) {
        return false
    }
    return isRetry || failedLoadMoreOffset != offset
}

data class SakiAppUiState(
    val isAppReady: Boolean = false,
    val textScale: TextScale = TextScale.DEFAULT,
    val appPreferences: AppPreferences = AppPreferences(),
    val selectedBrowseSection: BrowseSection = BrowseSection.ARTISTS,
    val browseStack: List<BrowseNavRoute> = listOf(BrowseNavRoute.Root),
    val servers: List<ServerConfig> = emptyList(),
    val selectedServerId: Long? = null,
    val selectedAlbumFeed: AlbumListType = AlbumListType.NEWEST,
    val libraryIndexes: LibraryIndexes? = null,
    val hasLoadedArtistsFromNetwork: Boolean = false,
    val isArtistsLoading: Boolean = false,
    val artistsError: UiText? = null,
    val artistDetails: Map<String, ArtistDetailState> = emptyMap(),
    val albumFeeds: Map<AlbumListType, AlbumFeedState> = emptyAlbumFeedStates(),
    val albumDetails: Map<String, AlbumDetailState> = emptyMap(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val isPlaylistsLoading: Boolean = false,
    val playlistsError: UiText? = null,
    val playlistDetails: Map<String, PlaylistDetailState> = emptyMap(),
    val songs: List<Song> = emptyList(),
    val songsOffset: Int = 0,
    val hasPreviousSongs: Boolean = false,
    val hasMoreSongs: Boolean = true,
    val hasLoadedSongsFromNetwork: Boolean = false,
    val isSongsLoading: Boolean = false,
    val isSongsLoadingPrevious: Boolean = false,
    val isSongsLoadingMore: Boolean = false,
    val songsError: UiText? = null,
    val songsLoadPreviousError: UiText? = null,
    val failedSongsLoadPreviousOffset: Int? = null,
    val songsLoadMoreError: UiText? = null,
    val failedSongsLoadMoreOffset: Int? = null,
    val selectedSongFeed: SongFeedType = SongFeedType.DEFAULT,
    val randomSongs: List<Song> = emptyList(),
    val isRandomSongsLoading: Boolean = false,
    val randomSongsError: UiText? = null,
    val isSongMetadataSyncing: Boolean = false,
    val songMetadataSyncCount: Int = 0,
    val isSearchActive: Boolean = false,
    val searchQuery: String = "",
    val searchResults: SearchResults = SearchResults(),
    val isSearchLoading: Boolean = false,
    val searchError: UiText? = null,
    val cachedSongs: List<CachedSong> = emptyList(),
    val cacheStorageSummary: CacheStorageSummary = CacheStorageSummary(),
    val streamCachedSongIds: Set<String> = emptySet(),
    val streamCachedSongIdsServerId: Long? = null,
    val downloadingSongIds: Set<String> = emptySet(),
    val collectionStreamCacheTask: CollectionStreamCacheTask? = null,
    val playlistDownloadTasksBySourceKey: Map<String, PlaylistDownloadTask> = emptyMap(),
    val activePlaylistDownloadTask: PlaylistDownloadTask? = null,
    val playbackState: PlaybackSessionState = PlaybackSessionState(),
    val currentLyricsState: NowPlayingLyricsState = NowPlayingLyricsState(),
) {
    fun albumFeedState(type: AlbumListType): AlbumFeedState {
        return albumFeeds[type] ?: AlbumFeedState(hasMore = type.supportsPagination())
    }

    fun artistDetailState(artistId: String): ArtistDetailState {
        return artistDetails[artistId] ?: ArtistDetailState()
    }

    fun albumDetailState(albumId: String): AlbumDetailState {
        return albumDetails[albumId] ?: AlbumDetailState()
    }

    fun playlistDetailState(playlistId: String): PlaylistDetailState {
        return playlistDetails[playlistId] ?: PlaylistDetailState()
    }

    val selectedAlbumFeedState: AlbumFeedState
        get() = albumFeedState(selectedAlbumFeed)
    val albums: List<AlbumSummary>
        get() = selectedAlbumFeedState.albums
    val isAlbumsLoading: Boolean
        get() = selectedAlbumFeedState.isLoading
    val hasMoreAlbums: Boolean
        get() = selectedAlbumFeedState.hasMore
    val isLoadingMoreAlbums: Boolean
        get() = selectedAlbumFeedState.isLoadingMore
    val albumsError: UiText?
        get() = selectedAlbumFeedState.error
}

internal fun SakiAppUiState.canLoadMoreSongs(isRetry: Boolean = false): Boolean {
    if (
        !hasMoreSongs ||
        isSongsLoading ||
        isSongsLoadingPrevious ||
        isSongsLoadingMore ||
        songs.isEmpty()
    ) {
        return false
    }
    val offset = songsOffset + songs.size
    return isRetry || failedSongsLoadMoreOffset != offset
}

internal fun SakiAppUiState.canLoadPreviousSongs(isRetry: Boolean = false): Boolean {
    if (
        !hasPreviousSongs ||
        isSongsLoading ||
        isSongsLoadingPrevious ||
        isSongsLoadingMore ||
        songs.isEmpty()
    ) {
        return false
    }
    val loadSize = minOf(appPreferences.songsPageSize, songsOffset)
    if (loadSize <= 0) return false
    val offset = songsOffset - loadSize
    return isRetry || failedSongsLoadPreviousOffset != offset
}

internal fun SakiAppUiState.withPoppedBrowseRoute(): Pair<SakiAppUiState, BrowseNavRoute?> {
    if (browseStack.size <= 1) return this to null
    val topRoute = browseStack.last()
    val newStack = browseStack.dropLast(1)
    val nextState = when (topRoute) {
        is BrowseNavRoute.AlbumDetail -> copy(
            browseStack = newStack,
            albumDetails = if (topRoute in newStack) albumDetails else albumDetails - topRoute.albumId,
        )
        is BrowseNavRoute.ArtistDetail -> copy(
            browseStack = newStack,
            artistDetails = if (topRoute in newStack) artistDetails else artistDetails - topRoute.artistId,
        )
        is BrowseNavRoute.PlaylistDetail -> copy(
            browseStack = newStack,
            playlistDetails = if (topRoute in newStack) playlistDetails else playlistDetails - topRoute.playlistId,
        )
        BrowseNavRoute.Root -> copy(browseStack = newStack)
    }
    return nextState to topRoute
}

internal fun SakiAppUiState.resetBrowseStateForServer(
    serverId: Long?,
    servers: List<ServerConfig> = this.servers,
    downloadingSongIds: Set<String> = emptySet(),
): SakiAppUiState = copy(
    servers = servers,
    downloadingSongIds = downloadingSongIds,
    selectedServerId = serverId,
    browseStack = listOf(BrowseNavRoute.Root),
    libraryIndexes = null,
    hasLoadedArtistsFromNetwork = false,
    isArtistsLoading = false,
    artistsError = null,
    artistDetails = emptyMap(),
    albumFeeds = emptyAlbumFeedStates(),
    albumDetails = emptyMap(),
    playlists = emptyList(),
    isPlaylistsLoading = false,
    playlistsError = null,
    playlistDetails = emptyMap(),
    songs = emptyList(),
    songsOffset = 0,
    hasPreviousSongs = false,
    hasMoreSongs = true,
    hasLoadedSongsFromNetwork = false,
    isSongsLoading = false,
    isSongMetadataSyncing = false,
    songMetadataSyncCount = 0,
    isSongsLoadingPrevious = false,
    isSongsLoadingMore = false,
    songsError = null,
    songsLoadPreviousError = null,
    failedSongsLoadPreviousOffset = null,
    songsLoadMoreError = null,
    failedSongsLoadMoreOffset = null,
    selectedSongFeed = SongFeedType.DEFAULT,
    randomSongs = emptyList(),
    isRandomSongsLoading = false,
    randomSongsError = null,
    cacheStorageSummary = CacheStorageSummary(
        totalStreamCacheBytes = cacheStorageSummary.totalStreamCacheBytes,
        imageCacheBytes = cacheStorageSummary.imageCacheBytes,
    ),
    streamCachedSongIds = emptySet(),
    streamCachedSongIdsServerId = null,
)

data class SakiRootUiState(
    val isAppReady: Boolean = false,
    val textScale: TextScale = TextScale.DEFAULT,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeSeedKey: String = DEFAULT_THEME_SEED_KEY,
    val paletteStyle: SakiPaletteStyle = SakiPaletteStyle.TONAL_SPOT,
    val hasNowPlayingTrack: Boolean = false,
    val isSearchActive: Boolean = false,
    val selectedServerId: Long? = null,
)

data class SakiCapsuleUiState(
    val track: PlaybackQueueItem? = null,
    val showPauseButton: Boolean = false,
    val currentServer: ServerConfig? = null,
)

data class NowPlayingLyricsState(
    val serverId: Long? = null,
    val songId: String? = null,
    val lyrics: SongLyrics? = null,
    val isLoading: Boolean = false,
) {
    fun matches(serverId: Long?, songId: String): Boolean =
        serverId != null && this.serverId == serverId && this.songId == songId
}

data class SakiNowPlayingUiState(
    val playbackState: PlaybackSessionState = PlaybackSessionState(),
    val servers: List<ServerConfig> = emptyList(),
    val selectedServerId: Long? = null,
    val libraryIndexes: LibraryIndexes? = null,
    val currentLyricsState: NowPlayingLyricsState = NowPlayingLyricsState(),
)

data class SakiBrowsePlaybackUiState(
    val currentPlaybackServerId: Long? = null,
    val currentPlaybackSongId: String? = null,
    val isPlaying: Boolean = false,
) {
    fun currentSongIdForServer(serverId: Long?): String? =
        if (serverId != null && currentPlaybackServerId == serverId) {
            currentPlaybackSongId
        } else {
            null
        }
}

data class SakiBrowseAvailabilityUiState(
    val selectedServerId: Long? = null,
    val cachedSongs: List<CachedSong> = emptyList(),
    val streamCachedSongIds: Set<String> = emptySet(),
    val downloadingSongIds: Set<String> = emptySet(),
    val collectionStreamCacheTask: CollectionStreamCacheTask? = null,
    val playlistDownloadTasksBySourceKey: Map<String, PlaylistDownloadTask> = emptyMap(),
    val activePlaylistDownloadTask: PlaylistDownloadTask? = null,
)

data class SakiBrowseUiState(
    val albumViewMode: AlbumViewMode = AlbumViewMode.GRID,
    val showArtistListImages: Boolean = true,
    val selectedBrowseSection: BrowseSection = BrowseSection.ARTISTS,
    val browseStack: List<BrowseNavRoute> = listOf(BrowseNavRoute.Root),
    val servers: List<ServerConfig> = emptyList(),
    val selectedServerId: Long? = null,
    val selectedAlbumFeed: AlbumListType = AlbumListType.NEWEST,
    val libraryIndexes: LibraryIndexes? = null,
    val isArtistsLoading: Boolean = false,
    val artistsError: UiText? = null,
    val artistDetails: Map<String, ArtistDetailState> = emptyMap(),
    val albumFeeds: Map<AlbumListType, AlbumFeedState> = emptyAlbumFeedStates(),
    val albumDetails: Map<String, AlbumDetailState> = emptyMap(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val isPlaylistsLoading: Boolean = false,
    val playlistsError: UiText? = null,
    val playlistDetails: Map<String, PlaylistDetailState> = emptyMap(),
    val songs: List<Song> = emptyList(),
    val songsOffset: Int = 0,
    val hasPreviousSongs: Boolean = false,
    val hasMoreSongs: Boolean = true,
    val isSongsLoading: Boolean = false,
    val isSongsLoadingPrevious: Boolean = false,
    val isSongsLoadingMore: Boolean = false,
    val songsError: UiText? = null,
    val songsLoadPreviousError: UiText? = null,
    val songsLoadMoreError: UiText? = null,
    val selectedSongFeed: SongFeedType = SongFeedType.DEFAULT,
    val randomSongs: List<Song> = emptyList(),
    val isRandomSongsLoading: Boolean = false,
    val randomSongsError: UiText? = null,
    val isSearchActive: Boolean = false,
    val searchQuery: String = "",
    val searchResults: SearchResults = SearchResults(),
    val isSearchLoading: Boolean = false,
    val searchError: UiText? = null,
    val recentSearchQueries: List<String> = emptyList(),
) {
    fun albumFeedState(type: AlbumListType): AlbumFeedState {
        return albumFeeds[type] ?: AlbumFeedState(hasMore = type.supportsPagination())
    }

    fun artistDetailState(artistId: String): ArtistDetailState {
        return artistDetails[artistId] ?: ArtistDetailState()
    }

    fun albumDetailState(albumId: String): AlbumDetailState {
        return albumDetails[albumId] ?: AlbumDetailState()
    }

    fun playlistDetailState(playlistId: String): PlaylistDetailState {
        return playlistDetails[playlistId] ?: PlaylistDetailState()
    }

    val selectedAlbumFeedState: AlbumFeedState
        get() = albumFeedState(selectedAlbumFeed)
    val albums: List<AlbumSummary>
        get() = selectedAlbumFeedState.albums
    val isAlbumsLoading: Boolean
        get() = selectedAlbumFeedState.isLoading
    val hasMoreAlbums: Boolean
        get() = selectedAlbumFeedState.hasMore
    val isLoadingMoreAlbums: Boolean
        get() = selectedAlbumFeedState.isLoadingMore
    val albumsError: UiText?
        get() = selectedAlbumFeedState.error
}

data class SettingsPreferences(
    val language: AppLanguage,
    val themeMode: ThemeMode,
    val themeSeedKey: String,
    val paletteStyle: SakiPaletteStyle,
    val defaultBrowseTab: DefaultBrowseTab,
    val defaultAlbumFeed: AlbumListType,
    val songsPageSize: Int,
    val hideMergedArtists: Boolean,
    val showArtistListImages: Boolean = true,
)

private fun AppPreferences.forSettings() = SettingsPreferences(
    language = language,
    themeMode = themeMode,
    themeSeedKey = themeSeedKey,
    paletteStyle = paletteStyle,
    defaultBrowseTab = defaultBrowseTab,
    defaultAlbumFeed = defaultAlbumFeed,
    songsPageSize = songsPageSize,
    hideMergedArtists = hideMergedArtists,
    showArtistListImages = showArtistListImages,
)

data class SakiSettingsUiState(
    val appPreferences: SettingsPreferences = AppPreferences().forSettings(),
    val textScale: TextScale = TextScale.DEFAULT,
    val servers: List<ServerConfig> = emptyList(),
    val selectedServerId: Long? = null,
    val cachedSongs: List<CachedSong> = emptyList(),
    val cacheStorageSummary: CacheStorageSummary? = null,
    val playbackPreferences: PlaybackPreferences = PlaybackPreferences(),
    val isSystemAlacDecoderSupported: Boolean? = null,
    val isSongMetadataSyncing: Boolean = false,
    val songMetadataSyncCount: Int = 0,
    val artistImageCoverage: ArtistImageCoverage? = null,
)

internal fun SakiAppUiState.toRootUiState(): SakiRootUiState = SakiRootUiState(
    isAppReady = isAppReady,
    textScale = textScale,
    themeMode = appPreferences.themeMode,
    themeSeedKey = appPreferences.themeSeedKey,
    paletteStyle = appPreferences.paletteStyle,
    hasNowPlayingTrack = playbackState.currentItem != null || playbackState.currentIndex in playbackState.queue.indices,
    isSearchActive = isSearchActive,
    selectedServerId = selectedServerId,
)

private fun SakiAppUiState.toCapsuleUiState(): SakiCapsuleUiState {
    val track = playbackState.currentItem ?: playbackState.queue.firstOrNull()
    return SakiCapsuleUiState(
        track = track,
        showPauseButton = playbackState.showPauseButton,
        currentServer = track?.serverId?.let { sid -> servers.firstOrNull { it.id == sid } },
    )
}

private fun SakiAppUiState.toNowPlayingUiState(): SakiNowPlayingUiState = SakiNowPlayingUiState(
    playbackState = playbackState,
    servers = servers,
    selectedServerId = selectedServerId,
    libraryIndexes = libraryIndexes,
    currentLyricsState = currentLyricsState,
)

internal fun SakiAppUiState.toBrowsePlaybackUiState(): SakiBrowsePlaybackUiState {
    val activeItem = playbackState.currentItem
        ?: playbackState.queue.getOrNull(playbackState.currentIndex)
    return SakiBrowsePlaybackUiState(
        currentPlaybackServerId = activeItem?.serverId,
        currentPlaybackSongId = activeItem?.songId,
        isPlaying = playbackState.isPlaying,
    )
}

private fun SakiAppUiState.toBrowseAvailabilityUiState(): SakiBrowseAvailabilityUiState =
    SakiBrowseAvailabilityUiState(
        selectedServerId = selectedServerId,
        cachedSongs = cachedSongs,
        streamCachedSongIds = streamCachedSongIds,
        downloadingSongIds = downloadingSongIds + activePlaylistDownloadTask
            .activeSongIdsForServer(selectedServerId),
        collectionStreamCacheTask = collectionStreamCacheTask,
        playlistDownloadTasksBySourceKey = playlistDownloadTasksBySourceKey,
        activePlaylistDownloadTask = activePlaylistDownloadTask,
    )

internal fun PlaylistDownloadTask?.activeSongIdsForServer(serverId: Long?): Set<String> {
    return this?.takeIf { task -> task.isActive && task.serverId == serverId }
        ?.activeSongIds
        .orEmpty()
}

internal fun SakiAppUiState.toBrowseUiState(): SakiBrowseUiState {
    return SakiBrowseUiState(
        albumViewMode = appPreferences.albumViewMode,
        showArtistListImages = appPreferences.showArtistListImages,
        selectedBrowseSection = selectedBrowseSection,
        browseStack = browseStack,
        servers = servers,
        selectedServerId = selectedServerId,
        selectedAlbumFeed = selectedAlbumFeed,
        libraryIndexes = libraryIndexes,
        isArtistsLoading = isArtistsLoading,
        artistsError = artistsError,
        artistDetails = artistDetails,
        albumFeeds = albumFeeds,
        albumDetails = albumDetails,
        playlists = playlists,
        isPlaylistsLoading = isPlaylistsLoading,
        playlistsError = playlistsError,
        playlistDetails = playlistDetails,
        songs = songs,
        songsOffset = songsOffset,
        hasPreviousSongs = hasPreviousSongs,
        hasMoreSongs = hasMoreSongs,
        isSongsLoading = isSongsLoading,
        isSongsLoadingPrevious = isSongsLoadingPrevious,
        isSongsLoadingMore = isSongsLoadingMore,
        songsError = songsError,
        songsLoadPreviousError = songsLoadPreviousError,
        songsLoadMoreError = songsLoadMoreError,
        selectedSongFeed = selectedSongFeed,
        randomSongs = randomSongs,
        isRandomSongsLoading = isRandomSongsLoading,
        randomSongsError = randomSongsError,
        isSearchActive = isSearchActive,
        searchQuery = searchQuery,
        searchResults = searchResults,
        isSearchLoading = isSearchLoading,
        searchError = searchError,
        recentSearchQueries = appPreferences.recentSearchQueries,
    )
}

internal fun SakiAppUiState.toSettingsUiState(
    isSystemAlacDecoderSupported: Boolean?,
): SakiSettingsUiState {
    val distinctArtists = libraryIndexes?.sections.orEmpty()
        .asSequence()
        .flatMap { it.artists.asSequence() }
        .distinctBy { it.id }
        .toList()
    return SakiSettingsUiState(
        appPreferences = appPreferences.forSettings(),
        textScale = textScale,
        servers = servers,
        selectedServerId = selectedServerId,
        cachedSongs = cachedSongs,
        cacheStorageSummary = cacheStorageSummary.takeIf {
            it.hasStreamingCache && streamCachedSongIdsServerId == selectedServerId
        },
        playbackPreferences = playbackState.preferences,
        isSystemAlacDecoderSupported = isSystemAlacDecoderSupported,
        isSongMetadataSyncing = isSongMetadataSyncing,
        songMetadataSyncCount = songMetadataSyncCount,
        artistImageCoverage = distinctArtists.computeArtistImageCoverage(),
    )
}

private fun SakiAppUiState.findArtistSummary(artistId: String): ArtistSummary? {
    val indexes = libraryIndexes
    return indexes?.shortcuts?.firstOrNull { it.id == artistId }
        ?: indexes?.sections?.asSequence()
            ?.flatMap { section -> section.artists.asSequence() }
            ?.firstOrNull { it.id == artistId }
        ?: searchResults.artists.firstOrNull { it.id == artistId }
}

private fun SakiAppUiState.findAlbumSummary(albumId: String): AlbumSummary? {
    return albumFeeds.values.asSequence()
        .flatMap { feed -> feed.albums.asSequence() }
        .firstOrNull { it.id == albumId }
        ?: artistDetails.values.asSequence()
            .mapNotNull { detail -> detail.artist }
            .flatMap { artist -> artist.albums.asSequence() }
            .firstOrNull { it.id == albumId }
        ?: searchResults.albums.firstOrNull { it.id == albumId }
}

private fun SakiAppUiState.findPlaylistSummary(playlistId: String): PlaylistSummary? {
    return playlists.firstOrNull { it.id == playlistId }
}

private fun ArtistSummary.toArtist() = Artist(
    id = id,
    name = name,
    coverArtId = coverArtId,
    artistImageUrl = artistImageUrl,
    albumCount = albumCount,
    albums = emptyList(),
)

private fun AlbumSummary.toAlbum() = Album(
    id = id,
    name = name,
    artist = artist,
    artistId = artistId,
    artists = artists,
    coverArtId = coverArtId,
    songCount = songCount,
    durationSeconds = durationSeconds,
    year = year,
    genre = genre,
    created = created,
    songs = emptyList(),
)

private fun PlaylistSummary.toPlaylist() = Playlist(
    id = id,
    name = name,
    owner = owner,
    isPublic = isPublic,
    songCount = songCount,
    durationSeconds = durationSeconds,
    coverArtId = coverArtId,
    created = created,
    changed = changed,
    songs = emptyList(),
)

private fun emptyAlbumFeedStates(): Map<AlbumListType, AlbumFeedState> {
    return AlbumListType.entries.associateWith { AlbumFeedState(hasMore = it.supportsPagination()) }
}

private fun Map<AlbumListType, AlbumFeedState>.updateFeed(
    type: AlbumListType,
    transform: (AlbumFeedState) -> AlbumFeedState,
): Map<AlbumListType, AlbumFeedState> {
    val current = this[type] ?: AlbumFeedState(hasMore = type.supportsPagination())
    return this + (type to transform(current))
}

private fun Map<String, ArtistDetailState>.updateArtistDetail(
    artistId: String,
    transform: (ArtistDetailState) -> ArtistDetailState,
): Map<String, ArtistDetailState> {
    val current = this[artistId] ?: ArtistDetailState()
    return this + (artistId to transform(current))
}

private fun Map<String, AlbumDetailState>.updateAlbumDetail(
    albumId: String,
    transform: (AlbumDetailState) -> AlbumDetailState,
): Map<String, AlbumDetailState> {
    val current = this[albumId] ?: AlbumDetailState()
    return this + (albumId to transform(current))
}

private fun Map<String, PlaylistDetailState>.updatePlaylistDetail(
    playlistId: String,
    transform: (PlaylistDetailState) -> PlaylistDetailState,
): Map<String, PlaylistDetailState> {
    val current = this[playlistId] ?: PlaylistDetailState()
    return this + (playlistId to transform(current))
}

private fun Map<AlbumListType, AlbumFeedState>.sortAlbumsForLocale(
    locale: Locale,
    ignoredArticles: String?,
): Map<AlbumListType, AlbumFeedState> {
    return mapValues { (type, feedState) ->
        if (feedState.albums.size < 2 || !type.supportsAlbumFastScroll()) {
            feedState
        } else {
            feedState.copy(
                albums = feedState.albums.sortedForAlbumFeed(
                    type = type,
                    locale = locale,
                    ignoredArticles = ignoredArticles,
                ),
            )
        }
    }
}

private suspend fun Map<AlbumListType, AlbumFeedState>.sortAlbumsForLocaleOnDefault(
    locale: Locale,
    ignoredArticles: String?,
): Map<AlbumListType, AlbumFeedState> {
    if (none { (type, feedState) -> type.supportsAlbumFastScroll() && feedState.albums.size >= 2 }) return this
    return withContext(Dispatchers.Default) {
        sortAlbumsForLocale(locale, ignoredArticles)
    }
}

private suspend fun List<AlbumSummary>.sortedForAlbumFeedOnDefault(
    type: AlbumListType,
    locale: Locale,
    ignoredArticles: String?,
): List<AlbumSummary> {
    if (size < 2 || !type.supportsAlbumFastScroll()) return this
    return withContext(Dispatchers.Default) {
        sortedForAlbumFeed(type, locale, ignoredArticles)
    }
}

private fun List<AlbumSummary>.sortedForAlbumFeed(
    type: AlbumListType,
    locale: Locale,
    ignoredArticles: String?,
): List<AlbumSummary> {
    if (size < 2 || !type.supportsAlbumFastScroll()) return this

    val articles = ignoredArticles.toIgnoredArticleList()
    val collator = Collator.getInstance(locale)
    val stringComparator = Comparator<String> { left, right -> collator.compare(left, right) }
    return sortedWith(
        compareBy<AlbumSummary, String>(stringComparator) {
            it.albumFeedSortValue(type).stripIgnoredArticles(articles)
        }
            .thenBy(stringComparator) { it.name.stripIgnoredArticles(articles) }
            .thenBy { it.id },
    )
}

private fun AlbumSummary.albumFeedSortValue(type: AlbumListType): String {
    return when (type) {
        AlbumListType.ALPHABETICAL_BY_ARTIST -> artist
            ?: artists.firstOrNull()?.name
            ?: name

        else -> name
    }.trim()
}

private fun String?.toIgnoredArticleList(): List<String> {
    return this?.split(' ')
        ?.map(String::trim)
        ?.filter(String::isNotEmpty)
        ?: emptyList()
}

private fun String.stripIgnoredArticles(articles: List<String>): String {
    val value = trim()
    for (article in articles) {
        if (value.startsWith(article, ignoreCase = true) &&
            value.length > article.length &&
            value[article.length].isWhitespace()
        ) {
            return value.substring(article.length + 1).trimStart()
        }
    }
    return value
}

private fun Song.withFallbackAlbumMetadata(album: Album): Song {
    return copy(
        album = this.album ?: album.name,
        albumId = albumId ?: album.id,
        coverArtId = coverArtId ?: album.coverArtId,
    )
}

internal fun AlbumListType.supportsPagination(): Boolean {
    return this != AlbumListType.RANDOM && this != AlbumListType.STARRED
}

private fun AlbumListType.supportsAlbumFastScroll(): Boolean {
    return this == AlbumListType.ALPHABETICAL_BY_NAME ||
        this == AlbumListType.ALPHABETICAL_BY_ARTIST
}

private fun AlbumListType.albumFeedPageSize(): Int {
    return if (supportsAlbumFastScroll()) SORTED_ALBUMS_PAGE_SIZE else ALBUMS_PAGE_SIZE
}
