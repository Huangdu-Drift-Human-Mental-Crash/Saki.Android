package org.hdhmc.saki.presentation.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.AlacDecoderMode
import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.AppLanguage
import org.hdhmc.saki.domain.model.BufferStrategy
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.DefaultBrowseTab
import org.hdhmc.saki.domain.model.DownloadRemovalTarget
import org.hdhmc.saki.domain.model.OriginalPlaybackFailureAction
import org.hdhmc.saki.domain.model.SakiPaletteStyle
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.SoundBalancingMode
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.model.TextScale
import org.hdhmc.saki.domain.model.ThemeMode
import org.hdhmc.saki.presentation.SakiSettingsUiState
import org.hdhmc.saki.presentation.labelRes
import org.hdhmc.saki.presentation.obscuredByOverlay
import org.hdhmc.saki.presentation.pageEnterMotion
import org.hdhmc.saki.presentation.rememberBackupImport
import org.hdhmc.saki.presentation.rememberBrowseBackgroundBrush
import org.hdhmc.saki.presentation.rememberPredictiveBackMotion
import org.hdhmc.saki.ui.theme.SakiChromeIconButton

private enum class SettingsCategory(@param:StringRes val title: Int, val icon: ImageVector) {
    APPEARANCE(R.string.settings_section_appearance, Icons.Rounded.Palette),
    PLAYBACK(R.string.settings_section_playback, Icons.Rounded.Equalizer),
    LIBRARY(R.string.settings_section_library, Icons.Rounded.LibraryMusic),
    STORAGE(R.string.settings_section_storage, Icons.Rounded.Storage),
    BACKUP(R.string.settings_section_backup, Icons.Rounded.Backup),
}

@Composable
fun SettingsScreen(
    uiState: SakiSettingsUiState,
    contentPadding: PaddingValues,
    bottomOverlayPadding: Dp = 0.dp,
    onClose: () -> Unit,
    onManageServers: () -> Unit,
    onSelectServer: (Long) -> Unit,
    onUpdateStreamQuality: (StreamQuality) -> Unit,
    onUpdateAdaptiveQuality: (Boolean) -> Unit,
    onUpdateWifiStreamQuality: (StreamQuality) -> Unit,
    onUpdateMobileStreamQuality: (StreamQuality) -> Unit,
    onUpdateOriginalPlaybackFailureAction: (OriginalPlaybackFailureAction) -> Unit,
    onUpdateAlacDecoderMode: (AlacDecoderMode) -> Unit,
    onUpdateSoundBalancing: (SoundBalancingMode) -> Unit,
    onUpdateStreamCacheSizeMb: (Int) -> Unit,
    onClearStreamCache: (Long?) -> Unit,
    onUpdateImageCacheSizeMb: (Int) -> Unit,
    onClearImageCache: () -> Unit,
    onUpdateSongMetadata: () -> Unit,
    onUpdateHideMergedArtists: (Boolean) -> Unit,
    onUpdateShowArtistListImages: (Boolean) -> Unit = {},
    onUpdateTextScale: (TextScale) -> Unit,
    onUpdateLanguage: (AppLanguage) -> Unit,
    onUpdateThemeMode: (ThemeMode) -> Unit,
    onUpdateThemeSeed: (String) -> Unit,
    onUpdatePaletteStyle: (SakiPaletteStyle) -> Unit,
    onUpdateDefaultBrowseTab: (DefaultBrowseTab) -> Unit,
    onUpdateDefaultAlbumFeed: (AlbumListType) -> Unit,
    onUpdateSongsPageSize: (Int) -> Unit,
    onUpdateBluetoothLyrics: (Boolean) -> Unit,
    onUpdateBluetoothLyricsOffsetMs: (Int) -> Unit,
    onUpdateBufferStrategy: (BufferStrategy) -> Unit,
    onUpdateCustomBufferSeconds: (Int) -> Unit,
    onExportConfig: (android.net.Uri) -> Unit,
    onImportConfig: (android.net.Uri) -> Unit,
    onPlayCachedSong: (CachedSong) -> Unit,
    onPlayCachedQueue: (List<CachedSong>, Int) -> Unit,
    onDeleteCachedSong: (DownloadRemovalTarget) -> Unit,
    onClearCachedSongs: (Long?, Set<DownloadRemovalTarget>) -> Unit,
    onUpdateDownloadQuality: (StreamQuality) -> Unit,
) {
    var category by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    val hubState = rememberLazyListState()
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) onExportConfig(uri) }
    val importBackup = rememberBackupImport(onImportConfig)
    Box(Modifier.fillMaxSize()) {
        SettingsPage(
            category = null,
            modifier = Modifier.obscuredByOverlay(category != null),
            contentPadding = contentPadding,
            onBack = onClose,
        ) {
            SettingsHub(
                uiState = uiState,
                bottomOverlayPadding = bottomOverlayPadding,
                state = hubState,
                onManageServers = onManageServers,
                onSelectServer = onSelectServer,
                onNavigate = { category = it },
            )
        }
        val page = category ?: return@Box
        val backMotion = rememberPredictiveBackMotion(enabled = true, onBack = { category = null })
        SettingsPage(
            category = page,
            modifier = Modifier.obscuredByOverlay(false, focusOnShow = true).pageEnterMotion().then(backMotion.modifier),
            contentPadding = contentPadding,
            onBack = backMotion::dismiss,
        ) {
            when (page) {
                SettingsCategory.APPEARANCE -> AppearanceSettings(
                    uiState = uiState,
                    bottomOverlayPadding = bottomOverlayPadding,
                    onUpdateThemeMode = onUpdateThemeMode,
                    onUpdatePaletteStyle = onUpdatePaletteStyle,
                    onUpdateThemeSeed = onUpdateThemeSeed,
                    onUpdateTextScale = onUpdateTextScale,
                    onUpdateLanguage = onUpdateLanguage,
                )
                SettingsCategory.PLAYBACK -> PlaybackSettings(
                    uiState = uiState,
                    bottomOverlayPadding = bottomOverlayPadding,
                    onUpdateAdaptiveQuality = onUpdateAdaptiveQuality,
                    onUpdateStreamQuality = onUpdateStreamQuality,
                    onUpdateWifiStreamQuality = onUpdateWifiStreamQuality,
                    onUpdateMobileStreamQuality = onUpdateMobileStreamQuality,
                    onUpdateDownloadQuality = onUpdateDownloadQuality,
                    onUpdateSoundBalancing = onUpdateSoundBalancing,
                    onUpdateAlacDecoderMode = onUpdateAlacDecoderMode,
                    onUpdateOriginalPlaybackFailureAction = onUpdateOriginalPlaybackFailureAction,
                    onUpdateBufferStrategy = onUpdateBufferStrategy,
                    onUpdateCustomBufferSeconds = onUpdateCustomBufferSeconds,
                )
                SettingsCategory.LIBRARY -> LibrarySettings(
                    uiState = uiState,
                    bottomOverlayPadding = bottomOverlayPadding,
                    onUpdateDefaultBrowseTab = onUpdateDefaultBrowseTab,
                    onUpdateDefaultAlbumFeed = onUpdateDefaultAlbumFeed,
                    onUpdateSongMetadata = onUpdateSongMetadata,
                    onUpdateSongsPageSize = onUpdateSongsPageSize,
                    onUpdateHideMergedArtists = onUpdateHideMergedArtists,
                    onUpdateShowArtistListImages = onUpdateShowArtistListImages,
                )
                SettingsCategory.STORAGE -> StorageSettings(
                    uiState = uiState,
                    bottomOverlayPadding = bottomOverlayPadding,
                    onUpdateStreamCacheSizeMb = onUpdateStreamCacheSizeMb,
                    onClearStreamCache = onClearStreamCache,
                    onUpdateImageCacheSizeMb = onUpdateImageCacheSizeMb,
                    onClearImageCache = onClearImageCache,
                    onPlayCachedSong = onPlayCachedSong,
                    onPlayCachedQueue = onPlayCachedQueue,
                    onDeleteCachedSong = onDeleteCachedSong,
                    onClearCachedSongs = onClearCachedSongs,
                )
                SettingsCategory.BACKUP -> BackupSettings(
                    uiState = uiState,
                    bottomOverlayPadding = bottomOverlayPadding,
                    onExport = { exportLauncher.launch("saki-backup.json") },
                    onImport = importBackup,
                    onUpdateBluetoothLyrics = onUpdateBluetoothLyrics,
                    onUpdateBluetoothLyricsOffsetMs = onUpdateBluetoothLyricsOffsetMs,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsPage(
    category: SettingsCategory?,
    modifier: Modifier,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(rememberBrowseBackgroundBrush())
            .padding(contentPadding)
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(category?.title ?: R.string.settings_title),
                        modifier = Modifier.semantics { heading() },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    if (category != null) {
                        SakiChromeIconButton(
                            onClick = onBack,
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.library_back),
                        )
                    }
                },
                actions = {
                    if (category == null) {
                        SakiChromeIconButton(
                            onClick = onBack,
                            icon = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.common_close),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)) { content() }
    }
}

@Composable
private fun SettingsHub(
    uiState: SakiSettingsUiState,
    bottomOverlayPadding: Dp,
    state: LazyListState,
    onManageServers: () -> Unit,
    onSelectServer: (Long) -> Unit,
    onNavigate: (SettingsCategory) -> Unit,
) {
    SettingsList(bottomOverlayPadding, state) {
        item { ActiveServerCard(uiState.servers, uiState.selectedServerId, onManageServers, onSelectServer) }
        item {
            SettingsGroup {
                SettingsCategory.entries.forEachIndexed { index, category ->
                    if (index > 0) {
                        HorizontalDivider(Modifier.padding(start = 72.dp, end = 18.dp))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onNavigate(category) }
                            .heightIn(min = 80.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(category.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(category.title), style = MaterialTheme.typography.titleMedium)
                            SettingsNote(category.summary(uiState))
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCategory.summary(uiState: SakiSettingsUiState): String {
    val prefs = uiState.appPreferences
    val playback = uiState.playbackPreferences
    return when (this) {
        SettingsCategory.APPEARANCE -> appearanceSummary(prefs)
        SettingsCategory.PLAYBACK -> stringResource(
            R.string.settings_summary_playback,
            stringResource(if (playback.adaptiveQualityEnabled) R.string.settings_adaptive else playback.streamQuality.labelRes()),
            stringResource(playback.soundBalancingMode.labelRes()),
        )
        SettingsCategory.LIBRARY -> stringResource(
            R.string.settings_summary_library,
            stringResource(prefs.defaultBrowseTab.labelRes()),
            prefs.songsPageSize,
        )
        SettingsCategory.STORAGE -> uiState.cacheStorageSummary?.let { storage ->
            val count = storage.downloadedSongCount
            stringResource(
                R.string.settings_summary_storage,
                formatStorageSize(storage.totalStreamCacheBytes + storage.imageCacheBytes),
                pluralStringResource(R.plurals.settings_download_count, count, count),
            )
        } ?: stringResource(R.string.settings_storage_loading)
        SettingsCategory.BACKUP -> stringResource(
            R.string.settings_summary_backup,
            stringResource(if (playback.bluetoothLyricsEnabled) R.string.common_on else R.string.common_off),
        )
    }
}

@Composable
private fun ActiveServerCard(
    servers: List<ServerConfig>,
    selectedServerId: Long?,
    onManageServers: () -> Unit,
    onSelectServer: (Long) -> Unit,
) {
    val server = servers.firstOrNull { it.id == selectedServerId }
    val empty = servers.isEmpty()
    var choosing by rememberSaveable(empty) { mutableStateOf(false) }
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f).clickable(role = Role.Button) {
                    if (empty) onManageServers() else choosing = true
                }.heightIn(min = 88.dp).padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Rounded.Dns, contentDescription = null)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(if (empty) R.string.settings_no_servers else R.string.settings_active_server),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = when {
                            empty -> stringResource(R.string.settings_add_manage_servers)
                            server == null -> stringResource(R.string.settings_select_server)
                            else -> server.summary(server.name)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(if (empty) Icons.Rounded.ChevronRight else Icons.Rounded.ExpandMore, contentDescription = null)
            }
            if (!empty) {
                IconButton(onClick = onManageServers, modifier = Modifier.padding(end = 8.dp)) {
                    Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings_open_server_manager))
                }
            }
        }
    }
    if (choosing && !empty) {
        SettingsChoiceDialog(
            title = R.string.settings_select_server,
            selected = server,
            options = servers,
            label = { it.name },
            detail = { it.summary(it.username) },
            selectedState = R.string.settings_active_server,
            onSelect = {
                choosing = false
                onSelectServer(it.id)
            },
            onDismiss = { choosing = false },
        )
    }
}

@Composable
private fun ServerConfig.summary(label: String): String = stringResource(
    R.string.settings_server_summary,
    label,
    pluralStringResource(R.plurals.settings_endpoint_count, endpoints.size, endpoints.size),
)
