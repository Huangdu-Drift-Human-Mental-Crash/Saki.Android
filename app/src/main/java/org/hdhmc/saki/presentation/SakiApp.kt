package org.hdhmc.saki.presentation

import android.content.Intent
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.background
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.PlaybackProgressState
import org.hdhmc.saki.domain.model.PlaybackSessionState
import org.hdhmc.saki.domain.model.QueueOccurrence
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.SongLyrics
import org.hdhmc.saki.domain.model.ThemeMode
import org.hdhmc.saki.presentation.library.BrowseScreen
import org.hdhmc.saki.presentation.library.NowPlayingCapsule
import org.hdhmc.saki.presentation.library.NowPlayingOverlay
import org.hdhmc.saki.presentation.serverconfig.ServerConfigRoute
import org.hdhmc.saki.presentation.settings.SettingsScreen
import org.hdhmc.saki.ui.theme.seedColorForKey
import org.hdhmc.saki.ui.theme.isSystemDynamicSeed
import org.hdhmc.saki.ui.theme.SakiAndroidTheme

@Composable
internal fun Modifier.obscuredByOverlay(obscured: Boolean, focusOnShow: Boolean = false): Modifier {
    val requester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val inputMode = LocalInputModeManager.current
    var restore by remember { mutableStateOf(false) }
    LaunchedEffect(obscured) {
        if (obscured) {
            restore = requester.saveFocusedChild()
            if (restore) {
                withFrameNanos { }
                if (requester.saveFocusedChild()) focusManager.clearFocus(force = true)
            }
        } else if (restore || focusOnShow) {
            withFrameNanos { }
            if (inputMode.inputMode == InputMode.Keyboard && !(restore && requester.restoreFocusedChild())) {
                requester.requestFocus()
            }
            restore = false
        }
    }
    val group = focusRequester(requester)
        .focusProperties {
            onExit = { requester.saveFocusedChild() }
            if (obscured) onEnter = { cancelFocusChange() }
        }
        .focusGroup()
    return if (obscured) group.clearAndSetSemantics { hideFromAccessibility() } else group
}

internal fun ThemeMode.resolveDarkTheme(systemDark: Boolean): Boolean = when (this) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
}

internal fun legacyNavigationBarScrim(apiLevel: Int, darkTheme: Boolean): Int? = when {
    apiLevel !in 26..28 -> null
    darkTheme -> 0xCC1B1B1B.toInt()
    else -> 0xE6FFFFFF.toInt()
}

@Composable
internal fun SystemBarAppearance(darkTheme: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    LaunchedEffect(window, view, darkTheme) {
        legacyNavigationBarScrim(Build.VERSION.SDK_INT, darkTheme)?.let { scrim ->
            @Suppress("DEPRECATION")
            window.navigationBarColor = scrim
        }
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !darkTheme
        controller.isAppearanceLightNavigationBars = !darkTheme
    }
}

@Composable
fun SakiApp(
    modifier: Modifier = Modifier,
    viewModel: SakiAppViewModel = viewModel(),
) {
    val rootUiState by viewModel.rootUiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showServerManager by rememberSaveable { mutableStateOf(false) }
    var showNowPlaying by rememberSaveable { mutableStateOf(false) }
    val playerVisible = showNowPlaying && rootUiState.hasNowPlayingTrack
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current
    val defaultCapsuleHeightPx = with(density) { 72.dp.roundToPx() }
    var capsuleHeightPx by remember { mutableIntStateOf(defaultCapsuleHeightPx) }
    val appDensity = remember(density, rootUiState.textScale) {
        Density(
            density = density.density,
            fontScale = density.fontScale * rootUiState.textScale.multiplier,
        )
    }

    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(viewModel, accessibility) {
        var currentJob: Job? = null
        var showingRestart = false
        launch {
            viewModel.queueUndo.pending.collectLatest { action ->
                if (action == null) return@collectLatest
                if (showingRestart) currentJob?.join() else currentJob?.cancelAndJoin()
                snackbarHostState.currentSnackbarData?.dismiss()
                val timeout = accessibility?.calculateRecommendedTimeoutMillis(
                    10_000L, containsText = true, containsControls = true,
                ) ?: 10_000L
                viewModel.queueUndo.shown(action, timeout)
                val result = snackbarHostState.showSnackbar(
                    message = context.getString(R.string.message_removed_from_queue),
                    actionLabel = context.getString(action.labelRes),
                    duration = SnackbarDuration.Indefinite,
                )
                viewModel.queueUndo.finish(action, perform = result == SnackbarResult.ActionPerformed)
            }
        }
        viewModel.messages.collect { msg ->
            if (currentJob?.isActive == true) {
                if (showingRestart) {
                    currentJob?.join()
                } else {
                    currentJob?.cancelAndJoin()
                }
            }
            viewModel.queueUndo.awaitIdle()
            showingRestart = msg.action == SnackbarAction.Restart
            currentJob = launch {
                val result = snackbarHostState.showSnackbar(
                    message = msg.text.asString(context),
                    actionLabel = msg.action?.let { context.getString(it.labelRes) },
                    duration = msg.duration,
                )
                if (result == SnackbarResult.ActionPerformed && msg.action == SnackbarAction.Restart) {
                    val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                    if (intent != null) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        context.startActivity(intent)
                        Runtime.getRuntime().exit(0)
                    }
                }
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.openNowPlayingRequests.collectLatest {
            showNowPlaying = true
            viewModel.refreshEndpointStatus()
        }
    }

    LaunchedEffect(showSettings, rootUiState.isAppReady, rootUiState.selectedServerId) {
        if (showSettings && rootUiState.isAppReady) {
            viewModel.refreshSettingsCacheStorageSummary()
        }
    }

    val darkTheme = rootUiState.themeMode.resolveDarkTheme(isSystemInDarkTheme())
    SystemBarAppearance(darkTheme)
    SakiAndroidTheme(
        darkTheme = darkTheme,
        seedColor = seedColorForKey(rootUiState.themeSeedKey),
        paletteStyle = rootUiState.paletteStyle,
        useSystemColor = isSystemDynamicSeed(rootUiState.themeSeedKey),
    ) {
        CompositionLocalProvider(LocalDensity provides appDensity) {
            val layout = ShellLayout(
                showSettings = showSettings,
                isSearchActive = rootUiState.isSearchActive,
                capsuleHeight = with(appDensity) { capsuleHeightPx.toDp() },
            )
            SakiAppLayers(
                modifier = modifier,
                isAppReady = rootUiState.isAppReady,
                showNowPlaying = playerVisible,
                showServerManager = showServerManager,
                snackbarHostState = snackbarHostState,
                capsuleOverlayPadding = layout.capsuleOverlayPadding,
                shell = {
                    RootShell(
                        viewModel = viewModel,
                        layout = layout,
                        onCapsuleHeightPxChanged = { measuredHeight ->
                            if (capsuleHeightPx != measuredHeight) capsuleHeightPx = measuredHeight
                        },
                        showNowPlaying = playerVisible,
                        onShowSettingsChange = { showSettings = it },
                        onManageServers = { showServerManager = true },
                        onOpenNowPlaying = { showNowPlaying = true },
                    )
                },
                player = {
                    NowPlayingOverlayHostRoute(
                        visible = playerVisible,
                        viewModel = viewModel,
                        snackbarHostState = snackbarHostState,
                        onDismiss = { showNowPlaying = false },
                        onCloseSettings = { showSettings = false },
                    )
                },
                serverManager = {
                    ServerConfigRoute(
                        modifier = Modifier.fillMaxSize().pageEnterMotion(),
                        activeServerId = rootUiState.selectedServerId,
                        onSelectServer = viewModel::selectServer,
                        onCloseManager = { showServerManager = false },
                    )
                },
            )
        }
    }
}

@Composable
internal fun SakiAppLayers(
    isAppReady: Boolean,
    showNowPlaying: Boolean,
    showServerManager: Boolean,
    snackbarHostState: SnackbarHostState,
    capsuleOverlayPadding: Dp,
    modifier: Modifier = Modifier,
    shell: @Composable () -> Unit,
    player: @Composable () -> Unit,
    serverManager: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (isAppReady) {
            Box(Modifier.fillMaxSize().obscuredByOverlay(showServerManager)) {
                Box(Modifier.fillMaxSize().obscuredByOverlay(showNowPlaying)) { shell() }
                player()
            }
        } else {
            Surface(modifier = Modifier.fillMaxSize()) {}
        }
        if (showServerManager) {
            Box(Modifier.fillMaxSize().obscuredByOverlay(false, focusOnShow = true)) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                    serverManager()
                }
            }
        }

        val activeDensity = LocalDensity.current
        val navBarBottomDp = with(activeDensity) { WindowInsets.navigationBars.getBottom(this).toDp() }
        val imeBottomDp = with(activeDensity) { WindowInsets.ime.getBottom(this).toDp() }
        val pinSnackbarToTop = showServerManager && imeBottomDp > navBarBottomDp
        val snackbarBottomPadding = calculateGlobalSnackbarBottomPadding(
            showNowPlaying = showNowPlaying,
            showServerManager = showServerManager,
            navBarBottomDp = navBarBottomDp,
            imeBottomDp = imeBottomDp,
            capsuleOverlayPadding = capsuleOverlayPadding,
        )
        val useCompactNowPlayingSnackbar = showNowPlaying && !showServerManager
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = if (pinSnackbarToTop) {
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp)
            } else {
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = snackbarBottomPadding)
            },
        ) { data ->
            if (useCompactNowPlayingSnackbar) {
                Snackbar(
                    snackbarData = data,
                    shape = MaterialTheme.shapes.small,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = if (data.visuals.actionLabel == null) 48.dp else 8.dp),
                )
            } else {
                Snackbar(snackbarData = data)
            }
        }
    }
}

internal data class ShellLayout(
    val showSettings: Boolean,
    val isSearchActive: Boolean,
    val capsuleHeight: Dp,
) {
    val showCapsule = !showSettings && !isSearchActive
    val capsuleOverlayPadding = if (showCapsule) capsuleHeight else 0.dp
}

@Composable
private fun RootShell(
    viewModel: SakiAppViewModel,
    layout: ShellLayout,
    onCapsuleHeightPxChanged: (Int) -> Unit,
    showNowPlaying: Boolean,
    onShowSettingsChange: (Boolean) -> Unit,
    onManageServers: () -> Unit,
    onOpenNowPlaying: () -> Unit,
) {
    val shellBackgroundBrush = rememberBrowseBackgroundBrush()
    val contentScrolling = remember { mutableStateOf(false) }
    val fastScrollActive = remember { mutableStateOf(false) }
    val onFastScrollActiveChange = remember { { active: Boolean -> fastScrollActive.value = active } }
    val scrollScope = rememberCoroutineScope()
    val contentScrollConnection = remember(scrollScope) {
        object : NestedScrollConnection {
            var idleWatcher: Job? = null
            var lastVerticalScrollNanos: Long = 0L

            fun recordVerticalScroll(offset: Offset) {
                if (offset.y == 0f) return

                lastVerticalScrollNanos = System.nanoTime()
                contentScrolling.value = true
                if (idleWatcher?.isActive == true) return
                idleWatcher = scrollScope.launch {
                    while (true) {
                        delay(MINI_PLAYER_SCROLL_IDLE_DELAY_MS)
                        val idleMillis = (System.nanoTime() - lastVerticalScrollNanos) / 1_000_000L
                        if (idleMillis >= MINI_PLAYER_SCROLL_IDLE_DELAY_MS) {
                            contentScrolling.value = false
                            idleWatcher = null
                            break
                        }
                    }
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                recordVerticalScroll(if (consumed.y != 0f) consumed else available)
                return Offset.Zero
            }

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity {
                idleWatcher?.cancel()
                idleWatcher = null
                contentScrolling.value = false
                return Velocity.Zero
            }
        }
    }

    val settingsBackMotion = rememberPredictiveBackMotion(
        enabled = layout.showSettings && !showNowPlaying,
        onBack = { onShowSettingsChange(false) },
        targetAlpha = 0.35f,
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(shellBackgroundBrush)
            .nestedScroll(contentScrollConnection),
    ) {
        CompositionLocalProvider(
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
            LocalFastScrollActiveChange provides onFastScrollActiveChange,
        ) {
            Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                ShellPages(
                    layout = layout,
                    settingsMotion = settingsBackMotion.modifier,
                    browse = { browseBottomPadding ->
                        BrowseRoute(
                            viewModel = viewModel,
                            contentPadding = PaddingValues(),
                            bottomOverlayPadding = browseBottomPadding,
                            backHandlersEnabled = !layout.showSettings && !showNowPlaying,
                            onManageServers = onManageServers,
                            onOpenSettings = { onShowSettingsChange(true) },
                        )
                    },
                    settings = {
                        SettingsRoute(
                            viewModel = viewModel,
                            contentPadding = PaddingValues(),
                            bottomOverlayPadding = layout.capsuleOverlayPadding,
                            onClose = { settingsBackMotion.dismiss() },
                            onManageServers = onManageServers,
                        )
                    },
                    capsule = {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .onGloballyPositioned { coordinates ->
                                    onCapsuleHeightPxChanged(coordinates.size.height)
                                },
                        ) {
                            NowPlayingCapsuleRoute(
                                viewModel = viewModel,
                                onOpenNowPlaying = onOpenNowPlaying,
                                isContentScrolling = contentScrolling.value,
                                isFastScrolling = fastScrollActive.value,
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun ShellPages(
    layout: ShellLayout,
    settingsMotion: Modifier = Modifier,
    browse: @Composable (bottomOverlayPadding: Dp) -> Unit,
    settings: @Composable () -> Unit,
    capsule: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().obscuredByOverlay(layout.showSettings)) { browse(layout.capsuleHeight) }
    if (layout.showSettings) {
        Box(Modifier.fillMaxSize().obscuredByOverlay(false, focusOnShow = true).pageEnterMotion().then(settingsMotion)) {
            settings()
        }
    }
    if (layout.showCapsule) capsule()
}

@Composable
private fun BrowseRoute(
    viewModel: SakiAppViewModel,
    contentPadding: PaddingValues,
    bottomOverlayPadding: Dp,
    backHandlersEnabled: Boolean,
    onManageServers: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val uiState by viewModel.browseUiState.collectAsStateWithLifecycle()
    val endpointStatus by viewModel.endpointStatus.collectAsStateWithLifecycle()
    BrowseScreen(
        uiState = uiState,
        playbackUiStateFlow = viewModel.browsePlaybackUiState,
        availabilityUiStateFlow = viewModel.browseAvailabilityUiState,
        isOfflineDegraded = endpointStatus.isOfflineDegraded,
        showOfflineBanner = endpointStatus.shouldShowOfflineBanner(uiState.selectedServerId),
        contentPadding = contentPadding,
        bottomOverlayPadding = bottomOverlayPadding,
        backHandlersEnabled = backHandlersEnabled,
        onManageServers = onManageServers,
        onSelectServer = viewModel::selectServer,
        onSelectBrowseSection = viewModel::selectBrowseSection,
        onSetSearchActive = viewModel.search::setActive,
        onUpdateSearchQuery = viewModel.search::updateQuery,
        onRunRecentSearch = viewModel.search::runRecent,
        onSelectSearchScope = viewModel.search::selectScope,
        onRetrySearch = viewModel.search::retry,
        onRemoveRecentSearchQuery = viewModel::removeRecentSearchQuery,
        onClearRecentSearchQueries = viewModel::clearRecentSearchQueries,
        onRefreshCurrentTab = viewModel::refreshCurrentTab,
        onSelectAlbumFeed = viewModel::selectAlbumFeed,
        onSelectSongFeed = viewModel::selectSongFeed,
        onLoadMoreAlbums = viewModel::loadMoreAlbums,
        onRetryLoadMoreAlbums = viewModel::retryLoadMoreAlbums,
        onLoadPreviousSongs = viewModel::loadPreviousSongs,
        onRetryLoadPreviousSongs = viewModel::retryLoadPreviousSongs,
        onLoadMoreSongs = viewModel::loadMoreSongs,
        onRetryLoadMoreSongs = viewModel::retryLoadMoreSongs,
        onUpdateAlbumViewMode = viewModel::updateAlbumViewMode,
        onOpenArtist = viewModel::openArtist,
        onOpenAlbum = viewModel::openAlbum,
        onOpenPlaylist = viewModel::openPlaylist,
        onPopDetail = viewModel::popBrowseRoute,
        onPlaySongs = viewModel::playSongs,
        onPlayLibrarySongs = viewModel::playLibrarySongs,
        onPlayAlbumById = viewModel::playAlbumById,
        onPlayPlaylistById = viewModel::playPlaylistById,
        onQueueSong = viewModel::queueSong,
        onPlaySongNext = viewModel::playSongNext,
        onOfflineSongUnavailable = viewModel::showOfflineSongUnavailable,
        onDownloadSong = viewModel::downloadSong,
        onDeleteCachedSong = viewModel::deleteCachedSong,
        onEstimateCollectionStreamCache = viewModel::estimateCollectionStreamCache,
        onStartCollectionStreamCache = viewModel::startCollectionStreamCache,
        onCancelCollectionStreamCache = viewModel::cancelCollectionStreamCache,
        onEstimatePlaylistDownload = viewModel::estimatePlaylistDownload,
        onStartPlaylistDownload = viewModel::startPlaylistDownload,
        onCancelPlaylistDownload = viewModel::cancelPlaylistDownload,
        onOpenSettings = onOpenSettings,
        onImportConfig = { uri -> viewModel.importConfig(uri) },
    )
}

@Composable
private fun SettingsRoute(
    viewModel: SakiAppViewModel,
    contentPadding: PaddingValues,
    bottomOverlayPadding: Dp,
    onClose: () -> Unit,
    onManageServers: () -> Unit,
) {
    val uiState by viewModel.settingsUiState.collectAsStateWithLifecycle()
    SettingsScreen(
        uiState = uiState,
        contentPadding = contentPadding,
        bottomOverlayPadding = bottomOverlayPadding,
        onClose = onClose,
        onManageServers = onManageServers,
        onSelectServer = viewModel::selectServer,
        onUpdateStreamQuality = viewModel::updateStreamQuality,
        onUpdateDownloadQuality = viewModel::updateDownloadQuality,
        onUpdateAdaptiveQuality = viewModel::updateAdaptiveQuality,
        onUpdateWifiStreamQuality = viewModel::updateWifiStreamQuality,
        onUpdateMobileStreamQuality = viewModel::updateMobileStreamQuality,
        onUpdateOriginalPlaybackFailureAction = viewModel::updateOriginalPlaybackFailureAction,
        onUpdateAlacDecoderMode = viewModel::updateAlacDecoderMode,
        onUpdateSoundBalancing = viewModel::updateSoundBalancing,
        onUpdateStreamCacheSizeMb = viewModel::updateStreamCacheSizeMb,
        onClearStreamCache = viewModel::clearStreamCache,
        onUpdateImageCacheSizeMb = viewModel::updateImageCacheSizeMb,
        onClearImageCache = viewModel::clearImageCache,
        onUpdateSongMetadata = viewModel::updateAllSongMetadata,
        onUpdateHideMergedArtists = viewModel::updateHideMergedArtists,
        onUpdateShowArtistListImages = viewModel::updateShowArtistListImages,
        onUpdateTextScale = viewModel::updateTextScale,
        onUpdateLanguage = viewModel::updateLanguage,
        onUpdateThemeMode = viewModel::updateThemeMode,
        onUpdateThemeSeed = viewModel::updateThemeSeed,
        onUpdatePaletteStyle = viewModel::updatePaletteStyle,
        onUpdateDefaultBrowseTab = viewModel::updateDefaultBrowseTab,
        onUpdateDefaultAlbumFeed = viewModel::updateDefaultAlbumFeed,
        onUpdateSongsPageSize = viewModel::updateSongsPageSize,
        onUpdateBluetoothLyrics = viewModel::updateBluetoothLyrics,
        onUpdateBluetoothLyricsOffsetMs = viewModel::updateBluetoothLyricsOffsetMs,
        onUpdateBufferStrategy = viewModel::updateBufferStrategy,
        onUpdateCustomBufferSeconds = viewModel::updateCustomBufferSeconds,
        onExportConfig = viewModel::exportConfig,
        onImportConfig = { uri -> viewModel.importConfig(uri) },
        onPlayCachedSong = viewModel::playCachedSong,
        onPlayCachedQueue = viewModel::playCachedQueue,
        onDeleteCachedSong = viewModel::deleteCachedSong,
        onClearCachedSongs = viewModel::clearCachedSongs,
    )
}

@Composable
private fun NowPlayingCapsuleRoute(
    viewModel: SakiAppViewModel,
    onOpenNowPlaying: () -> Unit,
    isContentScrolling: Boolean,
    isFastScrolling: Boolean,
) {
    val uiState by viewModel.capsuleUiState.collectAsStateWithLifecycle()
    NowPlayingCapsule(
        track = uiState.track,
        showPauseButton = uiState.showPauseButton,
        currentServer = uiState.currentServer,
        playbackProgressFlow = viewModel.playbackProgress,
        onExpand = {
            if (uiState.track != null) onOpenNowPlaying()
        },
        onPlayPause = {
            if (uiState.showPauseButton) viewModel.pausePlayback() else viewModel.resumePlayback()
        },
        onSkipToPrevious = viewModel::skipToPrevious,
        onSkipToNext = viewModel::skipToNext,
        prewarmDynamicColors = rememberVisualEffectsPolicy().useNowPlayingDynamicArtworkColors,
        isContentScrolling = isContentScrolling,
        isFastScrolling = isFastScrolling,
    )
}

private const val MINI_PLAYER_SCROLL_IDLE_DELAY_MS = 220L

@Composable
private fun NowPlayingOverlayHostRoute(
    visible: Boolean,
    viewModel: SakiAppViewModel,
    snackbarHostState: SnackbarHostState,
    onDismiss: () -> Unit,
    onCloseSettings: () -> Unit,
) {
    val uiState by viewModel.nowPlayingUiState.collectAsStateWithLifecycle()
    val endpointStatus by viewModel.endpointStatus.collectAsStateWithLifecycle()
    NowPlayingOverlayHost(
        visible = visible,
        playbackState = uiState.playbackState,
        playbackProgressFlow = viewModel.playbackProgress,
        snackbarHostState = snackbarHostState,
        servers = uiState.servers,
        selectedServerId = uiState.selectedServerId,
        libraryIndexes = uiState.libraryIndexes,
        endpointStatus = endpointStatus,
        lyricsState = uiState.currentLyricsState,
        onDismiss = onDismiss,
        onCloseSettings = onCloseSettings,
        onOpenArtistFromPlayback = viewModel::openArtistFromPlayback,
        onOpenAlbumFromPlayback = viewModel::openAlbumFromPlayback,
        onPausePlayback = viewModel::pausePlayback,
        onResumePlayback = viewModel::resumePlayback,
        onSkipToNext = viewModel::skipToNext,
        onSkipToPrevious = viewModel::skipToPrevious,
        onSeekTo = viewModel::seekTo,
        onCycleRepeatMode = viewModel::cycleRepeatMode,
        onToggleShuffle = viewModel::toggleShuffle,
        onSkipToQueueItem = viewModel::skipToQueueItem,
        onRemoveQueueItem = viewModel::removeQueueItem,
        onReprobeEndpoints = viewModel::reprobeEndpoints,
        onForceEndpoint = viewModel::forceEndpoint,
    )
}

/**
 * Isolates [playbackProgressFlow] collection so progress ticks only recompose
 * the overlay subtree, not [RootShell].
 */
@Composable
private fun NowPlayingOverlayHost(
    visible: Boolean,
    playbackState: PlaybackSessionState,
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    snackbarHostState: SnackbarHostState,
    servers: List<ServerConfig>,
    selectedServerId: Long?,
    libraryIndexes: org.hdhmc.saki.domain.model.LibraryIndexes?,
    endpointStatus: EndpointStatus,
    lyricsState: NowPlayingLyricsState,
    onDismiss: () -> Unit,
    onCloseSettings: () -> Unit,
    onOpenArtistFromPlayback: (Long?, String?) -> Unit,
    onOpenAlbumFromPlayback: (Long?, String?) -> Unit,
    onPausePlayback: () -> Unit,
    onResumePlayback: () -> Unit,
    onSkipToNext: () -> Unit,
    onSkipToPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleShuffle: () -> Unit,
    onSkipToQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (QueueOccurrence) -> Unit,
    onReprobeEndpoints: () -> Unit,
    onForceEndpoint: (Long) -> Unit,
) {
    val hasValidQueuedTrack = playbackState.currentIndex in playbackState.queue.indices
    val activeTrack = playbackState.currentItem
        ?: playbackState.queue.getOrNull(playbackState.currentIndex)
    var stableTrack by remember { mutableStateOf(activeTrack) }
    LaunchedEffect(visible, activeTrack, hasValidQueuedTrack) {
        if (activeTrack != null) {
            stableTrack = activeTrack
        } else if (!visible || !hasValidQueuedTrack) {
            stableTrack = null
        }
    }
    val track = activeTrack ?: stableTrack ?: return
    val lyricsMatchesTrack = lyricsState.matches(track.serverId, track.songId)
    val isLyricsLoading = track.serverId != null && (!lyricsMatchesTrack || lyricsState.isLoading)
    val resolvedLyrics = if (lyricsMatchesTrack && !lyricsState.isLoading) {
        lyricsState.lyrics
    } else {
        null
    }
    val visualEffectsPolicy = rememberVisualEffectsPolicy()
    val availableArtistIds = remember(libraryIndexes) {
        libraryIndexes
            ?.let { indexes ->
                (
                    indexes.shortcuts.map { it.id } +
                        indexes.sections.flatMap { section -> section.artists.map { artist -> artist.id } }
                    ).toSet()
            }
            .orEmpty()
    }
    fun canOpenArtist(artistId: String?): Boolean {
        return artistId != null && (
            libraryIndexes == null ||
                track.serverId == null ||
                track.serverId != selectedServerId ||
                artistId in availableArtistIds
            )
    }
    NowPlayingOverlay(
        visible = visible,
        playbackState = playbackState,
        playbackProgressFlow = playbackProgressFlow,
        track = track,
        snackbarHostState = snackbarHostState,
        onDismiss = onDismiss,
        canOpenArtist = ::canOpenArtist,
        onOpenArtist = { artistId ->
            onCloseSettings()
            onOpenArtistFromPlayback(track.serverId, artistId)
            onDismiss()
        },
        onOpenAlbum = {
            onCloseSettings()
            onOpenAlbumFromPlayback(track.serverId, track.albumId)
            onDismiss()
        },
        onPlayPause = {
            if (playbackState.showPauseButton) onPausePlayback() else onResumePlayback()
        },
        onSkipToNext = onSkipToNext,
        onSkipToPrevious = onSkipToPrevious,
        onSeekTo = onSeekTo,
        onCycleRepeatMode = onCycleRepeatMode,
        onToggleShuffle = onToggleShuffle,
        onSkipToQueueItem = onSkipToQueueItem,
        onRemoveQueueItem = onRemoveQueueItem,
        currentServer = servers.firstOrNull { it.id == track.serverId },
        servers = servers,
        activeEndpointLabel = endpointStatus.activeEndpointLabel?.asString(),
        activeEndpointId = endpointStatus.activeEndpointId,
        isEndpointForced = endpointStatus.isForced,
        endpointProbeResults = endpointStatus.probeResults,
        isProbing = endpointStatus.isProbing,
        onReprobeEndpoints = onReprobeEndpoints,
        onForceEndpoint = onForceEndpoint,
        lyrics = resolvedLyrics,
        isLyricsLoading = isLyricsLoading,
        useDynamicArtworkColors = visualEffectsPolicy.useNowPlayingDynamicArtworkColors,
        useGradientBackground = visualEffectsPolicy.useNowPlayingGradientBackground,
        useArtworkMotion = visualEffectsPolicy.useNowPlayingArtworkMotion,
        useArtworkBackdrop = visualEffectsPolicy.useNowPlayingArtworkBackdrop,
        artworkPrewarmRadius = visualEffectsPolicy.nowPlayingArtworkPrewarmRadius,
    )
}

internal fun calculateGlobalSnackbarBottomPadding(
    showNowPlaying: Boolean,
    showServerManager: Boolean,
    navBarBottomDp: Dp,
    imeBottomDp: Dp,
    capsuleOverlayPadding: Dp,
): Dp {
    val baseBottom = when {
        showServerManager -> navBarBottomDp + 88.dp
        showNowPlaying -> navBarBottomDp + 8.dp
        else -> navBarBottomDp + capsuleOverlayPadding
    }
    return maxOf(baseBottom, imeBottomDp + 8.dp)
}
