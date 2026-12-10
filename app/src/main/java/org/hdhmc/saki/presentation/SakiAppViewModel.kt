package org.hdhmc.saki.presentation

import android.util.Log
import androidx.compose.material3.SnackbarDuration
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import org.hdhmc.saki.R
import org.hdhmc.saki.data.remote.EndpointSelector
import org.hdhmc.saki.data.repository.ConfigBackupManager
import org.hdhmc.saki.data.repository.ImportResult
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
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.belongsToArtistInAlbum
import org.hdhmc.saki.domain.model.CacheStorageSummary
import org.hdhmc.saki.domain.model.CachedArtistDetail
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.CollectionStreamCacheEstimate
import org.hdhmc.saki.domain.model.CollectionStreamCacheTask
import org.hdhmc.saki.domain.model.DEFAULT_SONGS_PAGE_SIZE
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
import org.hdhmc.saki.domain.model.Playlist
import org.hdhmc.saki.domain.model.PlaylistDownloadEstimate
import org.hdhmc.saki.domain.model.PlaylistDownloadTask
import org.hdhmc.saki.domain.model.PlaylistSummary
import org.hdhmc.saki.domain.model.SearchResults
import org.hdhmc.saki.domain.model.ServerConfig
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
import org.hdhmc.saki.domain.repository.LocalPlayQueueRepository
import org.hdhmc.saki.domain.repository.PlaybackManager
import org.hdhmc.saki.playback.LyricsHolder
import org.hdhmc.saki.playback.AlacSystemDecoderSupport
import org.hdhmc.saki.domain.repository.PlaybackPreferencesRepository
import org.hdhmc.saki.domain.repository.ServerConfigRepository
import org.hdhmc.saki.domain.repository.SubsonicRepository
import org.hdhmc.saki.domain.repository.StreamCacheRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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
    private val openNowPlayingRequestsFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val systemAlacDecoderSupported = MutableStateFlow<Boolean?>(null)
    private var lastLoadedServerId: Long? = null
    private var appliedDefaultBrowsePreference = false
    private var deferredStreamCacheSummaryJob: Job? = null
    private var lastReportedPlaybackFailureEventId = 0L
    private val sortedAlbumPrefetchJobs = mutableMapOf<AlbumListType, Job>()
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
                if (shouldApplyDefaultBrowse) {
                    uiState.value.selectedServerId?.let { serverId ->
                        loadBrowseSectionIfNeeded(serverId, preferences.defaultBrowseTab.toBrowseSection())
                    }
                }
                // Apply saved locale when preference changes (no-ops if already matching)
                if (preferences.language != AppLanguage.SYSTEM) {
                    val locales = androidx.core.os.LocaleListCompat.forLanguageTags(preferences.language.tag)
                    val current = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()
                    if (current != locales) {
                        androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(locales)
                    }
                }
                // Apply saved theme mode
                val nightMode = preferences.themeMode.toNightMode()
                if (androidx.appcompat.app.AppCompatDelegate.getDefaultNightMode() != nightMode) {
                    androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(nightMode)
                }
            }
        }

        viewModelScope.launch {
            serverConfigRepository.observeServerConfigs().collectLatest { servers ->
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
                    state.currentItem?.let {
                        val sid = it.serverId ?: return@let null
                        sid to it.songId
                    }
                }
                .distinctUntilChanged()
                .collectLatest { pair ->
                    if (pair == null) {
                        mutableUiState.update { it.copy(currentLyrics = null) }
                        lyricsHolder.update(null)
                        return@collectLatest
                    }
                    val (serverId, songId) = pair
                    mutableUiState.update { it.copy(currentLyrics = null) }
                    lyricsHolder.update(null)
                    try {
                        val lyrics = subsonicRepository.getLyrics(serverId, songId).data
                        mutableUiState.update { it.copy(currentLyrics = lyrics) }
                        lyricsHolder.update(lyrics)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // Lyrics not available — silently ignore
                    }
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
            }.onSuccess {
                val locales = when (language) {
                    AppLanguage.SYSTEM -> androidx.core.os.LocaleListCompat.getEmptyLocaleList()
                    else -> androidx.core.os.LocaleListCompat.forLanguageTags(language.tag)
                }
                androidx.appcompat.app.AppCompatDelegate.setApplicationLocales(locales)
            }
        }
    }

    private fun ThemeMode.toNightMode(): Int = when (this) {
        ThemeMode.SYSTEM -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        ThemeMode.LIGHT -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        ThemeMode.DARK -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
    }

    private fun currentIndexingLocale(): Locale =
        uiState.value.appPreferences.language.indexingLocale()

    fun updateThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            runCatching {
                appPreferencesRepository.updateThemeMode(themeMode)
            }.onSuccess {
                val nightMode = themeMode.toNightMode()
                if (androidx.appcompat.app.AppCompatDelegate.getDefaultNightMode() != nightMode) {
                    androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(nightMode)
                }
            }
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
            val serverId = uiState.value.selectedServerId ?: return@launch
            val artists = runCatching {
                libraryCacheRepository.getArtists(serverId, hideMergedArtists = enabled)
            }.getOrNull()
            if (artists != null && uiState.value.selectedServerId == serverId) {
                mutableUiState.update {
                    it.copy(libraryIndexes = artists.regroupByLocale(currentIndexingLocale()))
                }
            }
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

        sortedAlbumPrefetchJobs.values.forEach { it.cancel() }
        sortedAlbumPrefetchJobs.clear()
        cancelAllDetailLoadJobs()
        clearSearchState()
        mutableUiState.update { state ->
            state.copy(
                selectedServerId = serverId,
                browseStack = listOf(BrowseNavRoute.Root),
                artistDetails = emptyMap(),
                albumFeeds = emptyAlbumFeedStates(),
                albumDetails = emptyMap(),
                playlistDetails = emptyMap(),
                songs = emptyList(),
                songsOffset = 0,
                hasPreviousSongs = false,
                hasMoreSongs = true,
                hasLoadedSongsFromNetwork = false,
                isSongsLoading = false,
                isSongsLoadingPrevious = false,
                isSongsLoadingMore = false,
                songsError = null,
                songsLoadPreviousError = null,
                failedSongsLoadPreviousOffset = null,
                songsLoadMoreError = null,
                failedSongsLoadMoreOffset = null,
                cacheStorageSummary = state.cacheStorageSummary.copy(
                    streamCachedSongCount = 0,
                    streamCacheBytes = 0,
                    hasStreamingCache = false,
                ),
                streamCachedSongIds = emptySet(),
                streamCachedSongIdsServerId = null,
            )
        }
        endpointSelector.registerServer(server)
        refreshEndpointStatus()
        viewModelScope.launch {
            endpointSelector.probe(serverId, server)
            refreshEndpointStatus()
        }
        viewModelScope.launch {
            appPreferencesRepository.updateLastSelectedServerId(serverId)
            refreshCacheStorageSummary(serverId)
        }
        scheduleStreamCacheStorageSummaryRefresh(serverId)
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

        viewModelScope.launch {
            mutableUiState.update { current ->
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
                if (uiState.value.selectedServerId == serverId) {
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
                    mutableUiState.update { latest ->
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
                    if (type.supportsAlbumFastScroll() && page.size >= pageSize) {
                        startSortedAlbumPrefetch(serverId, type, pageSize)
                    }
                }
            }.onFailure { throwable ->
                if (uiState.value.selectedServerId == serverId) {
                    val errorText = throwable.localizedOr(R.string.error_load_albums)
                    val hasExisting = uiState.value.albumFeedState(type).albums.isNotEmpty()
                    mutableUiState.update { current ->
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
                    if (hasExisting && !endpointStatus.value.isOfflineDegraded) {
                        snackbarMessages.emit(SnackbarMessage(errorText))
                    }
                }
            }
        }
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

        viewModelScope.launch {
            mutableUiState.update {
                it.copy(
                    isSongsLoadingMore = true,
                    songsError = null,
                    songsLoadMoreError = null,
                    failedSongsLoadMoreOffset = null,
                )
            }

            val cachedAt = System.currentTimeMillis()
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
                if (uiState.value.selectedServerId == serverId) {
                    mutableUiState.update { current ->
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
                if (loadedFromNetwork) {
                    refreshCachedArtistIndex(serverId)
                }
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                if (uiState.value.selectedServerId == serverId) {
                    val errorText = throwable.localizedOr(R.string.error_load_songs)
                    val hasExisting = uiState.value.songs.isNotEmpty()
                    mutableUiState.update {
                        it.copy(
                            isSongsLoadingMore = false,
                            songsError = if (hasExisting) null else errorText,
                            songsLoadMoreError = if (hasExisting) errorText else null,
                            failedSongsLoadMoreOffset = if (hasExisting) offset else null,
                        )
                    }
                    if (hasExisting && !endpointStatus.value.isOfflineDegraded) {
                        snackbarMessages.emit(SnackbarMessage(errorText))
                    }
                }
            }
        }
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

        viewModelScope.launch {
            mutableUiState.update {
                it.copy(
                    isSongsLoadingPrevious = true,
                    songsError = null,
                    songsLoadPreviousError = null,
                    failedSongsLoadPreviousOffset = null,
                )
            }

            val cachedAt = System.currentTimeMillis()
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
                if (uiState.value.selectedServerId == serverId) {
                    mutableUiState.update { current ->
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
                if (loadedFromNetwork) {
                    refreshCachedArtistIndex(serverId)
                }
            } catch (throwable: Throwable) {
                if (throwable is CancellationException) throw throwable
                if (uiState.value.selectedServerId == serverId) {
                    val errorText = throwable.localizedOr(R.string.error_load_songs)
                    val hasExisting = uiState.value.songs.isNotEmpty()
                    mutableUiState.update {
                        it.copy(
                            isSongsLoadingPrevious = false,
                            songsError = if (hasExisting) null else errorText,
                            songsLoadPreviousError = if (hasExisting) errorText else null,
                            failedSongsLoadPreviousOffset = if (hasExisting) offset else null,
                        )
                    }
                    if (hasExisting && !endpointStatus.value.isOfflineDegraded) {
                        snackbarMessages.emit(SnackbarMessage(errorText))
                    }
                }
            }
        }
    }

    fun updateAllSongMetadata() {
        val serverId = uiState.value.selectedServerId ?: return
        if (uiState.value.isSongMetadataSyncing) return
        if (endpointStatus.value.isOfflineDegraded) {
            snackbarMessages.tryEmit(SnackbarMessage(UiText.resource(R.string.error_update_song_metadata)))
            return
        }

        viewModelScope.launch {
            mutableUiState.update {
                it.copy(
                    isSongMetadataSyncing = true,
                    songMetadataSyncCount = 0,
                )
            }
            try {
                val syncedCount = syncAllSongMetadata(serverId)
                refreshCachedArtistIndex(serverId)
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

    fun openArtist(artistId: String) {
        val serverId = uiState.value.selectedServerId ?: return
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
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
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
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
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
                mutableUiState.update { state ->
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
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
                    refreshCachedArtistIndex(serverId)
                }.onFailure { Log.w("SakiApp", "Failed to cache artist detail", it) }
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                val errorText = throwable.localizedOr(R.string.error_load_artist_details)
                var emitNonBlockingSnackbar = false
                mutableUiState.update { state ->
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
                        return@update state
                    }
                    val (updatedDetail, showSnackbar) = state.artistDetailState(artistId)
                        .onLoadFailure(hasCachedDetail = cached != null, errorText = errorText)
                    emitNonBlockingSnackbar = showSnackbar
                    state.copy(
                        artistDetails = state.artistDetails + (artistId to updatedDetail),
                    )
                }
                if (emitNonBlockingSnackbar && !endpointStatus.value.isOfflineDegraded) {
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
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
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
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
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
                mutableUiState.update { state ->
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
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
                refreshCachedArtistIndex(serverId)
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                val errorText = throwable.localizedOr(R.string.error_load_album_details)
                var emitNonBlockingSnackbar = false
                mutableUiState.update { state ->
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
                        return@update state
                    }
                    val (updatedDetail, showSnackbar) = state.albumDetailState(albumId)
                        .onLoadFailure(hasCachedDetail = cached != null, errorText = errorText)
                    emitNonBlockingSnackbar = showSnackbar
                    state.copy(
                        albumDetails = state.albumDetails + (albumId to updatedDetail),
                    )
                }
                if (emitNonBlockingSnackbar && !endpointStatus.value.isOfflineDegraded) {
                    snackbarMessages.emit(SnackbarMessage(errorText))
                }
            }
        }
        detailLoadJobs[route] = job
    }

    fun openPlaylist(playlistId: String) {
        val serverId = uiState.value.selectedServerId ?: return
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
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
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
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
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
                mutableUiState.update { state ->
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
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
                refreshCachedArtistIndex(serverId)
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                val errorText = throwable.localizedOr(R.string.error_load_playlist)
                var emitNonBlockingSnackbar = false
                mutableUiState.update { state ->
                    if (state.selectedServerId != serverId || route !in state.browseStack) {
                        return@update state
                    }
                    val (updatedDetail, showSnackbar) = state.playlistDetailState(playlistId)
                        .onLoadFailure(hasCachedDetail = cached != null, errorText = errorText)
                    emitNonBlockingSnackbar = showSnackbar
                    state.copy(
                        playlistDetails = state.playlistDetails + (playlistId to updatedDetail),
                    )
                }
                if (emitNonBlockingSnackbar && !endpointStatus.value.isOfflineDegraded) {
                    snackbarMessages.emit(SnackbarMessage(errorText))
                }
            }
        }
        detailLoadJobs[route] = job
    }

    fun playSong(song: Song) {
        val serverId = uiState.value.selectedServerId ?: return
        viewModelScope.launch {
            runCatching {
                playbackManager.playSong(serverId, song)
            }.onSuccess {
                openNowPlayingRequestsFlow.emit(Unit)
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_start_playback)))
            }
        }
    }

    fun playSongs(
        songs: List<Song>,
        startIndex: Int = 0,
    ) {
        val serverId = uiState.value.selectedServerId ?: return
        if (songs.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                playbackManager.playQueue(serverId, songs, startIndex)
            }.onSuccess {
                openNowPlayingRequestsFlow.emit(Unit)
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_start_playback)))
            }
        }
    }

    fun playLibrarySongs(startIndex: Int = 0) {
        val state = uiState.value
        val serverId = state.selectedServerId ?: return
        val songs = state.songs
        if (songs.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                playbackManager.playLibraryQueue(
                    serverId = serverId,
                    songs = songs,
                    startIndex = startIndex,
                    libraryOffset = state.songsOffset,
                )
            }.onSuccess {
                openNowPlayingRequestsFlow.emit(Unit)
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_start_playback)))
            }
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
        viewModelScope.launch {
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
        viewModelScope.launch {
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
        playbackManager.playQueue(serverId, plan.songs, plan.startIndex)
        openNowPlayingRequestsFlow.emit(Unit)
    }

    fun refreshRandomSongs() {
        val serverId = uiState.value.selectedServerId ?: return
        if (uiState.value.isRandomSongsLoading) return
        loadRandomSongs(serverId)
    }

    private fun loadRandomSongs(serverId: Long) {
        mutableUiState.update { it.copy(isRandomSongsLoading = true, randomSongsError = null) }
        viewModelScope.launch {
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
            if (uiState.value.selectedServerId != serverId) return@launch
            val displaySongs = songs.ifEmpty { uiState.value.randomSongs }
            val errorText = networkFailure?.localizedOr(R.string.error_load_songs)
                ?: UiText.resource(R.string.browse_no_songs)
            mutableUiState.update {
                it.copy(
                    randomSongs = displaySongs,
                    isRandomSongsLoading = false,
                    randomSongsError = if (displaySongs.isEmpty()) errorText else null,
                )
            }
            val failure = networkFailure
            if (failure != null && displaySongs.isNotEmpty() && !endpointStatus.value.isOfflineDegraded) {
                snackbarMessages.emit(SnackbarMessage(failure.localizedOr(R.string.error_load_songs)))
            }
        }
    }

    fun queueSong(song: Song) {
        val serverId = uiState.value.selectedServerId ?: return
        viewModelScope.launch {
            runCatching {
                playbackManager.addToQueue(serverId, listOf(song))
            }.onSuccess {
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
            }.onSuccess {
                snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.message_play_next, song.title)))
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_reorder_queue)))
            }
        }
    }

    fun toggleSongDownload(song: Song) {
        val selectedServerId = uiState.value.selectedServerId ?: return
        val cachedSong = uiState.value.cachedSongs.firstOrNull { cached ->
            cached.serverId == selectedServerId && cached.songId == song.id
        }
        if (cachedSong != null) {
            deleteCachedSong(cachedSong.cacheId)
            return
        }
        downloadSong(song)
    }

    fun downloadSong(song: Song) {
        val serverId = uiState.value.selectedServerId ?: return
        mutableUiState.update { state ->
            state.copy(downloadingSongIds = state.downloadingSongIds + song.id)
        }

        viewModelScope.launch {
            runCatching {
                cachedSongRepository.cacheSong(serverId, song)
            }.onSuccess { cachedSong ->
                snackbarMessages.emit(
                    SnackbarMessage(UiText.resource(
                        R.string.message_saved_offline,
                        cachedSong.title,
                        UiText.resource(cachedSong.quality.labelRes()),
                    )),
                )
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_cache_song)))
            }
            mutableUiState.update { state ->
                state.copy(downloadingSongIds = state.downloadingSongIds - song.id)
            }
        }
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
        viewModelScope.launch {
            runCatching {
                playbackManager.playCachedSong(song)
            }.onSuccess {
                openNowPlayingRequestsFlow.emit(Unit)
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_play_cached_song)))
            }
        }
    }

    fun playCachedQueue(
        songs: List<CachedSong>,
        startIndex: Int = 0,
    ) {
        if (songs.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                playbackManager.playCachedQueue(songs, startIndex)
            }.onSuccess {
                openNowPlayingRequestsFlow.emit(Unit)
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_start_offline_playback)))
            }
        }
    }

    fun showOfflineSongUnavailable() {
        snackbarMessages.tryEmit(SnackbarMessage(UiText.resource(R.string.message_song_unavailable_offline)))
    }

    fun deleteCachedSong(cacheId: String) {
        viewModelScope.launch {
            runCatching {
                cachedSongRepository.deleteCachedSong(cacheId)
            }.onSuccess {
                snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.message_removed_cached_file)))
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_remove_cached_file)))
            }
        }
    }

    fun clearCachedSongs() {
        val targetServerId = uiState.value.selectedServerId
        viewModelScope.launch {
            runCatching {
                playlistDownloadCoordinator.cancelActiveForServer(targetServerId)
                cachedSongRepository.clearCachedSongs(targetServerId)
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

    fun clearStreamCache() {
        val targetServerId = uiState.value.selectedServerId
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
                withContext(Dispatchers.IO) {
                    val dir = appContext.cacheDir.resolve("image_cache")
                    dir.deleteRecursively()
                    dir.mkdirs()
                }
            }.onSuccess {
                snackbarMessages.emit(SnackbarMessage(UiText.resource(R.string.message_cover_art_cache_cleared)))
                refreshCacheStorageSummary(uiState.value.selectedServerId, includeImageCacheBytes = true)
            }.onFailure { throwable ->
                snackbarMessages.emit(SnackbarMessage(throwable.localizedOr(R.string.error_clear_cover_art_cache)))
            }
        }
    }

    fun refreshSettingsCacheStorageSummary() {
        viewModelScope.launch {
            refreshCacheStorageSummary(
                serverId = uiState.value.selectedServerId,
                includeStreamCacheSummary = true,
                includeImageCacheBytes = true,
            )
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
                        action = SnackbarAction.RESTART,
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
                    action = SnackbarAction.RESTART,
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
                    action = SnackbarAction.RESTART,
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
        viewModelScope.launch {
            playbackManager.skipToQueueItem(index)
        }
    }

    fun removeQueueItem(index: Int) {
        viewModelScope.launch {
            playbackManager.removeQueueItem(index)
        }
    }

    private fun handleServerConfigsChanged(servers: List<ServerConfig>) {
        val previousServerId = uiState.value.selectedServerId
            ?: uiState.value.appPreferences.lastSelectedServerId
        val selectedServerId = when {
            servers.isEmpty() -> null
            previousServerId != null && servers.any { it.id == previousServerId } -> previousServerId
            else -> servers.first().id
        }
        val serverChanged = previousServerId != selectedServerId

        if (serverChanged) {
            sortedAlbumPrefetchJobs.values.forEach { it.cancel() }
            sortedAlbumPrefetchJobs.clear()
            cancelAllDetailLoadJobs()
            clearSearchState()
        }
        mutableUiState.update { state ->
            state.copy(
                servers = servers,
                selectedServerId = selectedServerId,
                browseStack = if (serverChanged) listOf(BrowseNavRoute.Root) else state.browseStack,
                artistDetails = if (serverChanged) emptyMap() else state.artistDetails,
                hasLoadedArtistsFromNetwork = if (serverChanged) false else state.hasLoadedArtistsFromNetwork,
                albumFeeds = if (serverChanged) emptyAlbumFeedStates() else state.albumFeeds,
                albumDetails = if (serverChanged) emptyMap() else state.albumDetails,
                playlistDetails = if (serverChanged) emptyMap() else state.playlistDetails,
                songs = if (serverChanged) emptyList() else state.songs,
                songsOffset = if (serverChanged) 0 else state.songsOffset,
                hasPreviousSongs = if (serverChanged) false else state.hasPreviousSongs,
                hasMoreSongs = if (serverChanged) true else state.hasMoreSongs,
                hasLoadedSongsFromNetwork = if (serverChanged) false else state.hasLoadedSongsFromNetwork,
                isSongsLoadingPrevious = if (serverChanged) false else state.isSongsLoadingPrevious,
                isSongsLoadingMore = if (serverChanged) false else state.isSongsLoadingMore,
                songsLoadPreviousError = if (serverChanged) null else state.songsLoadPreviousError,
                failedSongsLoadPreviousOffset = if (serverChanged) null else state.failedSongsLoadPreviousOffset,
                songsLoadMoreError = if (serverChanged) null else state.songsLoadMoreError,
                failedSongsLoadMoreOffset = if (serverChanged) null else state.failedSongsLoadMoreOffset,
                selectedSongFeed = if (serverChanged) SongFeedType.DEFAULT else state.selectedSongFeed,
                randomSongs = if (serverChanged) emptyList() else state.randomSongs,
                isRandomSongsLoading = if (serverChanged) false else state.isRandomSongsLoading,
                randomSongsError = if (serverChanged) null else state.randomSongsError,
                cacheStorageSummary = if (serverChanged) {
                    state.cacheStorageSummary.copy(
                        streamCachedSongCount = 0,
                        streamCacheBytes = 0,
                        hasStreamingCache = false,
                    )
                } else {
                    state.cacheStorageSummary
                },
                streamCachedSongIds = if (serverChanged) emptySet() else state.streamCachedSongIds,
                streamCachedSongIdsServerId = if (serverChanged) null else state.streamCachedSongIdsServerId,
            )
        }
        if (serverChanged) {
            refreshEndpointStatus()
        }

        viewModelScope.launch {
            refreshCacheStorageSummary(selectedServerId)
        }
        scheduleStreamCacheStorageSummaryRefresh(selectedServerId)

        if (selectedServerId != null && (serverChanged || lastLoadedServerId != selectedServerId)) {
            // Show cached content immediately, then probe + network refresh
            loadCachedContent(selectedServerId)
            viewModelScope.launch {
                val probedEndpoint = servers.find { it.id == selectedServerId }?.let { server ->
                    endpointSelector.probe(selectedServerId, server)
                }
                refreshEndpointStatus()
                val hasReachableEndpoint = (probedEndpoint != null || endpointSelector.getActiveEndpointId(selectedServerId) != null) &&
                    !endpointStatus.value.isOfflineDegraded
                if (uiState.value.playbackState.currentItem == null) {
                    if (hasReachableEndpoint) {
                        restorePlayQueue(selectedServerId)
                    } else {
                        restoreLocalPlayQueue(selectedServerId, offlineOnly = true)
                    }
                }
                if (hasReachableEndpoint) {
                    refreshServerContent(selectedServerId, forceRefresh = serverChanged)
                }
            }
        } else if (selectedServerId != null) {
            // Server didn't change but config may have (e.g. endpoints added/removed) — re-probe
            viewModelScope.launch {
                servers.find { it.id == selectedServerId }?.let { server ->
                    endpointSelector.registerServer(server)
                    endpointSelector.probe(selectedServerId, server)
                }
            }
        }
    }

    private suspend fun refreshCacheStorageSummary(
        serverId: Long?,
        includeStreamCacheSummary: Boolean = false,
        includeImageCacheBytes: Boolean = false,
    ) {
        val downloadSummary = cachedSongRepository.getCacheStorageSummary(serverId)
        val fullStreamSummary = if (includeStreamCacheSummary) {
            streamCacheRepository.getStreamCacheSummary(serverId)
        } else {
            null
        }
        val imageCacheBytes = if (includeImageCacheBytes) {
            withContext(Dispatchers.IO) {
                val imageCacheDir = appContext.cacheDir.resolve("image_cache")
                imageCacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            }
        } else {
            null
        }
        mutableUiState.update { state ->
            if (state.selectedServerId == serverId) {
                val currentSummary = state.cacheStorageSummary
                val currentImageCacheBytes = imageCacheBytes ?: state.cacheStorageSummary.imageCacheBytes
                state.copy(
                    cacheStorageSummary = downloadSummary.copy(
                        streamCachedSongCount = fullStreamSummary?.cachedSongIds?.size
                            ?: currentSummary.streamCachedSongCount,
                        streamCacheBytes = fullStreamSummary?.bytes
                            ?: currentSummary.streamCacheBytes,
                        hasStreamingCache = fullStreamSummary != null || currentSummary.hasStreamingCache,
                        imageCacheBytes = currentImageCacheBytes,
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
        if (serverId == null) return
        deferredStreamCacheSummaryJob = viewModelScope.launch {
            delay(delayMs)
            if (uiState.value.selectedServerId == serverId) {
                refreshCacheStorageSummary(serverId, includeStreamCacheSummary = true)
            }
        }
    }

    private fun restorePlayQueue(serverId: Long) {
        viewModelScope.launch {
            val offlineOnly = endpointStatus.value.isOfflineDegraded
            val localSnapshot = runCatching { localPlayQueueRepository.get(serverId) }.getOrNull()
            if (!offlineOnly && localSnapshot?.hasLibrarySongsSource() == true) {
                restoreLocalPlayQueueSnapshot(serverId, offlineOnly = false)
                return@launch
            }
            runCatching {
                subsonicRepository.getPlayQueue(serverId).data
            }.onSuccess { savedQueue ->
                if (savedQueue.songs.isEmpty()) return@onSuccess
                if (uiState.value.playbackState.queue.isNotEmpty()) return@onSuccess
                val startIndex = if (savedQueue.currentSongId != null) {
                    savedQueue.songs.indexOfFirst { it.id == savedQueue.currentSongId }.coerceAtLeast(0)
                } else {
                    0
                }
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
        viewModelScope.launch {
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

        val source = snapshot.source
        if (!offlineOnly && source?.type == LocalPlayQueueSnapshotSourceType.LIBRARY_SONGS) {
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
            val rawStartIndex = snapshot.songs.indexOfFirst { song -> song.id == snapshot.currentSongId }
            LocalPlayQueueRestorePlan(
                songs = snapshot.songs,
                startIndex = rawStartIndex.coerceAtLeast(0),
                positionMs = if (rawStartIndex >= 0) snapshot.positionMs else 0L,
            )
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
        val downloadedSongIds = cachedSongRepository.getPlayableCachedSongs(serverId, localCacheQuality).keys
        val streamCachedSongIds = songs.asSequence()
            .map(Song::id)
            .filter { songId ->
                streamCacheRepository.findCachedQualityKey(serverId, songId, localCacheQuality) != null ||
                    streamCacheRepository.findCachedPlaybackVariantKey(
                        serverId = serverId,
                        songId = songId,
                        preferredQuality = localCacheQuality,
                    ) != null
            }
            .toSet()
        val playableSongIds = downloadedSongIds + streamCachedSongIds
        val originalStartIndex = songs.indexOfFirst { song -> song.id == currentSongId }
            .coerceAtLeast(0)
        val playableSongs = songs.withIndex()
            .filter { (_, song) -> song.id in playableSongIds }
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
        viewModelScope.launch {
            suspend fun <T> loadCachedOrNull(block: suspend () -> T): T? = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }

            val artists = loadCachedOrNull { libraryCacheRepository.getArtists(serverId, hideMergedArtists = uiState.value.appPreferences.hideMergedArtists) }
            if (artists != null && uiState.value.selectedServerId == serverId) {
                mutableUiState.update { it.copy(libraryIndexes = artists.regroupByLocale(currentIndexingLocale())) }
            }
            AlbumListType.entries.forEach { albumFeed ->
                val albums = loadCachedOrNull { libraryCacheRepository.getAlbums(serverId, albumFeed) }
                if (!albums.isNullOrEmpty() && uiState.value.selectedServerId == serverId) {
                    val current = uiState.value
                    val displayAlbums = albums
                        .withoutUnknownAlbumPlaceholders()
                        .sortedForAlbumFeedOnDefault(
                            type = albumFeed,
                            locale = current.appPreferences.language.indexingLocale(),
                            ignoredArticles = current.libraryIndexes?.ignoredArticles,
                        )
                    mutableUiState.update { state ->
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
            if (!playlists.isNullOrEmpty() && uiState.value.selectedServerId == serverId) {
                mutableUiState.update { it.copy(playlists = playlists) }
            }
            val songsPageSize = uiState.value.appPreferences.songsPageSize
            val songs = loadCachedOrNull { libraryCacheRepository.getSongsPage(serverId, songsPageSize, 0) }
            if (!songs.isNullOrEmpty() && uiState.value.selectedServerId == serverId) {
                mutableUiState.update {
                    it.copy(
                        songs = songs,
                        songsOffset = 0,
                        hasPreviousSongs = false,
                        hasMoreSongs = songs.size >= songsPageSize,
                    )
                }
            }
        }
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
            uiState.value.libraryIndexes != null &&
            (uiState.value.hasLoadedArtistsFromNetwork || endpointStatus.value.isOfflineDegraded)
        ) {
            return
        }

        viewModelScope.launch {
            mutableUiState.update { it.copy(isArtistsLoading = true, artistsError = null) }

            if (!forceRefresh) {
                val cached = runCatching { libraryCacheRepository.getArtists(serverId, hideMergedArtists = uiState.value.appPreferences.hideMergedArtists) }.getOrNull()
                if (cached != null && uiState.value.selectedServerId == serverId) {
                    mutableUiState.update { it.copy(libraryIndexes = cached.regroupByLocale(currentIndexingLocale())) }
                }
            }

            runCatching {
                subsonicRepository.getIndexes(serverId).data
            }.onSuccess { indexes ->
                runCatching { libraryCacheRepository.saveArtists(serverId, indexes) }
                    .onFailure { Log.w("SakiApp", "Failed to cache artists", it) }
                val mergedIndexes = runCatching {
                    libraryCacheRepository.getArtists(serverId, hideMergedArtists = uiState.value.appPreferences.hideMergedArtists)
                }.getOrNull() ?: indexes
                if (uiState.value.selectedServerId == serverId) {
                    mutableUiState.update {
                        it.copy(
                            libraryIndexes = mergedIndexes.regroupByLocale(currentIndexingLocale()),
                            hasLoadedArtistsFromNetwork = true,
                            isArtistsLoading = false,
                            artistsError = null,
                        )
                    }
                }
            }.onFailure { throwable ->
                if (uiState.value.selectedServerId == serverId) {
                    val hasExisting = uiState.value.libraryIndexes != null
                    val errorText = throwable.localizedOr(R.string.error_load_artists)
                    mutableUiState.update {
                        it.copy(
                            isArtistsLoading = false,
                            artistsError = if (hasExisting) null else errorText,
                        )
                    }
                    if (hasExisting && !endpointStatus.value.isOfflineDegraded) {
                        snackbarMessages.emit(SnackbarMessage(errorText))
                    }
                }
            }
        }
    }

    private fun loadAlbums(
        serverId: Long,
        type: AlbumListType,
        forceRefresh: Boolean = false,
    ) {
        if (forceRefresh && type.supportsAlbumFastScroll()) {
            sortedAlbumPrefetchJobs.remove(type)?.cancel()
        }
        val currentFeed = uiState.value.albumFeedState(type)
        val pageSize = type.albumFeedPageSize()
        if (!forceRefresh && (currentFeed.isLoading || currentFeed.hasLoadedFromNetwork)) {
            return
        }

        viewModelScope.launch {
            if (!forceRefresh) {
                val cached = runCatching { libraryCacheRepository.getAlbums(serverId, type) }.getOrNull()
                val visibleCached = cached?.withoutUnknownAlbumPlaceholders().orEmpty()
                if (visibleCached.isNotEmpty() && uiState.value.selectedServerId == serverId) {
                    val current = uiState.value
                    val displayCached = visibleCached.sortedForAlbumFeedOnDefault(
                        type = type,
                        locale = current.appPreferences.language.indexingLocale(),
                        ignoredArticles = current.libraryIndexes?.ignoredArticles,
                    )
                    mutableUiState.update { state ->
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
                val uniqueAlbums = albums
                    .withoutUnknownAlbumPlaceholders()
                    .distinctBy(AlbumSummary::id)
                val current = uiState.value
                val displayAlbums = uniqueAlbums.sortedForAlbumFeedOnDefault(
                    type = type,
                    locale = current.appPreferences.language.indexingLocale(),
                    ignoredArticles = current.libraryIndexes?.ignoredArticles,
                )
                if (uiState.value.selectedServerId == serverId) {
                    mutableUiState.update { state ->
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
                }
                runCatching { libraryCacheRepository.saveAlbums(serverId, type, displayAlbums) }
                    .onFailure { Log.w("SakiApp", "Failed to cache albums", it) }
                if (type.supportsAlbumFastScroll() && albums.size >= pageSize) {
                    startSortedAlbumPrefetch(serverId, type, pageSize)
                }
            }.onFailure { throwable ->
                if (uiState.value.selectedServerId == serverId) {
                    val hasExisting = uiState.value.albumFeedState(type).albums.isNotEmpty()
                    val errorText = throwable.localizedOr(R.string.error_load_albums)
                    mutableUiState.update { state ->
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
                    if (hasExisting && !endpointStatus.value.isOfflineDegraded) {
                        snackbarMessages.emit(SnackbarMessage(errorText))
                    }
                }
            }
        }
    }

    private fun startSortedAlbumPrefetch(
        serverId: Long,
        type: AlbumListType,
        pageSize: Int,
    ) {
        if (!type.supportsAlbumFastScroll()) return
        if (sortedAlbumPrefetchJobs[type]?.isActive == true) return

        val job = viewModelScope.launch {
            loadRemainingSortedAlbumPages(serverId, type, pageSize)
        }
        sortedAlbumPrefetchJobs[type] = job
        job.invokeOnCompletion {
            viewModelScope.launch {
                if (sortedAlbumPrefetchJobs[type] === job) {
                    sortedAlbumPrefetchJobs.remove(type)
                }
            }
        }
    }

    private suspend fun loadRemainingSortedAlbumPages(
        serverId: Long,
        type: AlbumListType,
        pageSize: Int,
    ) {
        if (!type.supportsAlbumFastScroll()) return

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
            current.copy(
                albumFeeds = current.albumFeeds.updateFeed(type) {
                    it.copy(isLoadingMore = true, error = null)
                },
            )
        }

        while (uiState.value.selectedServerId == serverId && shouldContinue) {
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
                if (uiState.value.selectedServerId == serverId) {
                    mutableUiState.update { current ->
                        current.copy(
                            albumFeeds = current.albumFeeds.updateFeed(type) {
                                it.copy(isLoadingMore = false)
                            },
                        )
                    }
                    Log.w("SakiApp", "Failed to prefetch sorted album page", throwable)
                }
                val current = uiState.value
                val cachedPartialAlbums = mergedAlbums.sortedForAlbumFeedOnDefault(
                    type = type,
                    locale = current.appPreferences.language.indexingLocale(),
                    ignoredArticles = current.libraryIndexes?.ignoredArticles,
                )
                cacheSortedAlbumPrefetch(serverId, type, cachedPartialAlbums)
                return
            }

            if (uiState.value.selectedServerId != serverId) return

            val visiblePage = page.withoutUnknownAlbumPlaceholders()
            mergedAlbums = withContext(Dispatchers.Default) {
                (mergedAlbums + visiblePage).distinctBy(AlbumSummary::id)
            }
            rawOffset += page.size
            shouldContinue = page.size >= pageSize
        }

        if (uiState.value.selectedServerId != serverId) return

        val current = uiState.value
        val displayAlbums = mergedAlbums.sortedForAlbumFeedOnDefault(
            type = type,
            locale = current.appPreferences.language.indexingLocale(),
            ignoredArticles = current.libraryIndexes?.ignoredArticles,
        )
        mutableUiState.update { latest ->
            latest.copy(
                albumFeeds = latest.albumFeeds.updateFeed(type) {
                    it.copy(
                        albums = displayAlbums,
                        offset = rawOffset,
                        hasMore = shouldContinue,
                        isLoadingMore = false,
                        error = null,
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
        if (!forceRefresh && uiState.value.playlists.isNotEmpty()) return

        viewModelScope.launch {
            if (!forceRefresh) {
                val cached = runCatching { libraryCacheRepository.getPlaylists(serverId) }.getOrNull()
                if (!cached.isNullOrEmpty() && uiState.value.selectedServerId == serverId) {
                    mutableUiState.update { it.copy(playlists = cached) }
                }
            }

            mutableUiState.update { it.copy(isPlaylistsLoading = true, playlistsError = null) }

            runCatching {
                subsonicRepository.getPlaylists(serverId).data
            }.onSuccess { playlists ->
                if (uiState.value.selectedServerId == serverId) {
                    mutableUiState.update { it.copy(playlists = playlists, isPlaylistsLoading = false, playlistsError = null) }
                }
                runCatching { libraryCacheRepository.savePlaylists(serverId, playlists) }
                    .onFailure { Log.w("SakiApp", "Failed to cache playlists", it) }
                prefetchPlaylistDetails(serverId, playlists)
            }.onFailure { throwable ->
                if (uiState.value.selectedServerId == serverId) {
                    val hasExisting = uiState.value.playlists.isNotEmpty()
                    val errorText = throwable.localizedOr(R.string.error_load_playlists)
                    mutableUiState.update {
                        it.copy(
                            isPlaylistsLoading = false,
                            playlistsError = if (hasExisting) null else errorText,
                        )
                    }
                    if (hasExisting && !endpointStatus.value.isOfflineDegraded) {
                        snackbarMessages.emit(SnackbarMessage(errorText))
                    }
                }
            }
        }
    }

    private suspend fun prefetchPlaylistDetails(
        serverId: Long,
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
            if (uiState.value.selectedServerId != serverId || endpointStatus.value.isOfflineDegraded) return
            try {
                val playlist = subsonicRepository.getPlaylist(serverId, playlistSummary.id).data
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
            currentState.songs.isNotEmpty() &&
            (currentState.hasLoadedSongsFromNetwork || endpointStatus.value.isOfflineDegraded)
        ) {
            return
        }

        viewModelScope.launch {
            val songsPageSize = uiState.value.appPreferences.songsPageSize
            if (!forceRefresh || endpointStatus.value.isOfflineDegraded) {
                val cached = runCatching { libraryCacheRepository.getSongsPage(serverId, songsPageSize, 0) }.getOrNull()
                if (!cached.isNullOrEmpty() && uiState.value.selectedServerId == serverId) {
                    mutableUiState.update {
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
                if (uiState.value.selectedServerId == serverId) {
                    mutableUiState.update {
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

            if (uiState.value.selectedServerId == serverId) {
                mutableUiState.update {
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
                val cachedAt = System.currentTimeMillis()
                val result = fetchSongsPage(serverId, offset = 0, cachedAt = cachedAt, limit = songsPageSize)
                if (uiState.value.selectedServerId == serverId) {
                    mutableUiState.update {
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
                libraryCacheRepository.saveSongsWindow(
                    serverId = serverId,
                    songs = result.songs.take(SONGS_DISPLAY_WINDOW_SIZE),
                    cachedAt = cachedAt,
                    startOrder = 0,
                )
                if (!result.hasMore) {
                    libraryCacheRepository.pruneSongMetadataBefore(serverId, cachedAt)
                }
                refreshCachedArtistIndex(serverId)
            } catch (e: CancellationException) {
                throw e
            } catch (throwable: Throwable) {
                if (uiState.value.selectedServerId == serverId) {
                    val cached = runCatching { libraryCacheRepository.getSongsPage(serverId, songsPageSize, 0) }.getOrNull()
                    val errorText = throwable.localizedOr(R.string.error_load_songs)
                    val hasFallbackSongs = !cached.isNullOrEmpty() || uiState.value.songs.isNotEmpty()
                    mutableUiState.update {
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
                    if (hasFallbackSongs && !endpointStatus.value.isOfflineDegraded) {
                        snackbarMessages.emit(SnackbarMessage(errorText))
                    }
                }
            }
        }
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
        val artists = runCatching { libraryCacheRepository.getArtists(serverId, hideMergedArtists = uiState.value.appPreferences.hideMergedArtists) }.getOrNull() ?: return
        if (uiState.value.selectedServerId == serverId) {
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
        libraryCacheRepository.saveSongMetadataPage(serverId, songs, cachedAt, startOrder = offset)
        SongsPageResult(
            songs = songs,
            hasMore = songs.size >= limit,
        )
    }

    private suspend fun syncAllSongMetadata(
        serverId: Long,
    ): Int = withContext(Dispatchers.IO) {
        val cachedAt = System.currentTimeMillis()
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
            if (songs.isEmpty()) break
            libraryCacheRepository.saveSongMetadataPage(serverId, songs, cachedAt, startOrder = offset)
            syncedCount += songs.size
            if (displaySongs.size < SONGS_DISPLAY_WINDOW_SIZE) {
                displaySongs.addAll(songs.take(SONGS_DISPLAY_WINDOW_SIZE - displaySongs.size))
            }
            if (uiState.value.selectedServerId == serverId) {
                mutableUiState.update { it.copy(songMetadataSyncCount = syncedCount) }
            }
            if (songs.size < SONG_METADATA_SYNC_PAGE_SIZE) break
            offset += songs.size
        }
        if (syncedCount > 0) {
            libraryCacheRepository.saveSongsWindow(serverId, displaySongs, cachedAt, startOrder = 0)
            libraryCacheRepository.pruneSongMetadataBefore(serverId, cachedAt)
        }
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
        val serverId = uiState.value.selectedServerId
        if (serverId == null) {
            mutableEndpointStatus.value = EndpointStatus()
            return
        }
        val results = endpointSelector.getLastProbeResults(serverId)
        val activeEndpoint = endpointSelector.getActiveEndpoint(serverId)
        mutableEndpointStatus.update { current ->
            current.copy(
                activeEndpointLabel = activeEndpoint?.label,
                activeEndpointId = activeEndpoint?.id,
                isForced = endpointSelector.isForced(serverId),
                isProbeComplete = endpointSelector.hasCompletedProbe(serverId),
                isProbing = endpointSelector.isProbeInProgress(serverId),
                probeResults = results.map { r ->
                    EndpointProbeInfo(
                        id = r.endpoint.id,
                        label = r.endpoint.label,
                        baseUrl = r.endpoint.baseUrl,
                        latencyMs = r.latencyMs,
                        reachable = r.reachable,
                    )
                },
            )
        }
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
                appContext.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray()) }
                    ?: error("Cannot open output stream")
            }
                .onSuccess { snackbarMessages.tryEmit(SnackbarMessage(UiText.resource(R.string.message_backup_exported))) }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    snackbarMessages.tryEmit(
                        SnackbarMessage(UiText.resource(R.string.message_export_failed, e.message.orEmpty())),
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
                snackbarMessages.tryEmit(SnackbarMessage(UiText.resource(R.string.message_import_failed, e.message.orEmpty())))
            }
        }
    }
}

data class EndpointStatus(
    val activeEndpointLabel: String? = null,
    val activeEndpointId: Long? = null,
    val isForced: Boolean = false,
    val probeResults: List<EndpointProbeInfo> = emptyList(),
    val isProbing: Boolean = false,
    val isProbeComplete: Boolean = false,
) {
    val isOfflineDegraded: Boolean
        get() = activeEndpointId == null &&
            isProbeComplete &&
            probeResults.isNotEmpty() &&
            probeResults.none { it.reachable }
}

data class EndpointProbeInfo(
    val id: Long,
    val label: String,
    val baseUrl: String,
    val latencyMs: Long?,
    val reachable: Boolean,
)

private data class LocalPlayQueueRestorePlan(
    val songs: List<Song>,
    val startIndex: Int,
    val positionMs: Long,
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
    val currentLyrics: SongLyrics? = null,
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

data class SakiRootUiState(
    val isAppReady: Boolean = false,
    val textScale: TextScale = TextScale.DEFAULT,
    val appPreferences: AppPreferences = AppPreferences(),
)

data class SakiCapsuleUiState(
    val track: PlaybackQueueItem? = null,
    val isPlaying: Boolean = false,
    val currentServer: ServerConfig? = null,
)

data class SakiNowPlayingUiState(
    val playbackState: PlaybackSessionState = PlaybackSessionState(),
    val servers: List<ServerConfig> = emptyList(),
    val selectedServerId: Long? = null,
    val libraryIndexes: LibraryIndexes? = null,
    val currentLyrics: SongLyrics? = null,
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
    val appPreferences: AppPreferences = AppPreferences(),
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

data class SakiSettingsUiState(
    val appPreferences: AppPreferences = AppPreferences(),
    val textScale: TextScale = TextScale.DEFAULT,
    val servers: List<ServerConfig> = emptyList(),
    val selectedServerId: Long? = null,
    val cachedSongs: List<CachedSong> = emptyList(),
    val cacheStorageSummary: CacheStorageSummary = CacheStorageSummary(),
    val playbackPreferences: PlaybackPreferences = PlaybackPreferences(),
    val isSystemAlacDecoderSupported: Boolean? = null,
    val isSongMetadataSyncing: Boolean = false,
    val songMetadataSyncCount: Int = 0,
)

private fun SakiAppUiState.toRootUiState(): SakiRootUiState = SakiRootUiState(
    isAppReady = isAppReady,
    textScale = textScale,
    appPreferences = appPreferences,
)

private fun SakiAppUiState.toCapsuleUiState(): SakiCapsuleUiState {
    val track = playbackState.currentItem ?: playbackState.queue.firstOrNull()
    return SakiCapsuleUiState(
        track = track,
        isPlaying = playbackState.isPlaying,
        currentServer = track?.serverId?.let { sid -> servers.firstOrNull { it.id == sid } },
    )
}

private fun SakiAppUiState.toNowPlayingUiState(): SakiNowPlayingUiState = SakiNowPlayingUiState(
    playbackState = playbackState,
    servers = servers,
    selectedServerId = selectedServerId,
    libraryIndexes = libraryIndexes,
    currentLyrics = currentLyrics,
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

private fun SakiAppUiState.toBrowseUiState(): SakiBrowseUiState {
    return SakiBrowseUiState(
        appPreferences = appPreferences,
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

private fun SakiAppUiState.toSettingsUiState(
    isSystemAlacDecoderSupported: Boolean?,
): SakiSettingsUiState = SakiSettingsUiState(
    appPreferences = appPreferences,
    textScale = textScale,
    servers = servers,
    selectedServerId = selectedServerId,
    cachedSongs = cachedSongs,
    cacheStorageSummary = cacheStorageSummary,
    playbackPreferences = playbackState.preferences,
    isSystemAlacDecoderSupported = isSystemAlacDecoderSupported,
    isSongMetadataSyncing = isSongMetadataSyncing,
    songMetadataSyncCount = songMetadataSyncCount,
)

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
