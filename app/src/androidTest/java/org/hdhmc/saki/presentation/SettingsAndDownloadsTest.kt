package org.hdhmc.saki.presentation

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.MutableStateFlow
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.BufferStrategy
import org.hdhmc.saki.domain.model.CacheStorageSummary
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.DownloadRemovalTarget
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.model.ThemeMode
import org.hdhmc.saki.presentation.library.SongActionsSheetRoute
import org.hdhmc.saki.presentation.settings.SettingsScreen
import org.hdhmc.saki.ui.theme.SakiAndroidTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsAndDownloadsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val cached = CachedSong(
        cacheId = "1:track", serverId = 1, songId = "track", title = "Track", album = null, albumId = null,
        artist = null, artistId = null, coverArtId = null, coverArtPath = null, localPath = "track.mp3",
        durationSeconds = 20, track = 1, discNumber = 1, suffix = "mp3", contentType = null, bitRateKbps = 320,
        sampleRate = null, quality = StreamQuality.KBPS_320, fileSizeBytes = 1024, downloadedAt = 1,
    )
    private val removed = mutableListOf<DownloadRemovalTarget>()
    private var state by mutableStateOf(SakiSettingsUiState(
        servers = listOf(ServerConfig(1, "Home", "user", "pass", endpoints = emptyList())),
        selectedServerId = 1,
        cachedSongs = listOf(cached),
    ))

    private fun text(resource: Int) = compose.activity.getString(resource)

    private fun openSettings(onClose: () -> Unit = {}) {
        compose.runOnUiThread { compose.activity.enableEdgeToEdge() }
        compose.setContent {
            val dark = state.appPreferences.themeMode.resolveDarkTheme(isSystemInDarkTheme())
            SystemBarAppearance(dark)
            SakiAndroidTheme(darkTheme = dark) {
                SettingsScreen(
                    uiState = state, contentPadding = PaddingValues(), onClose = onClose, onManageServers = {},
                    onSelectServer = {}, onUpdateStreamQuality = {},
                    onUpdateAdaptiveQuality = {
                        state = state.copy(playbackPreferences = state.playbackPreferences.copy(adaptiveQualityEnabled = it))
                    },
                    onUpdateWifiStreamQuality = {}, onUpdateMobileStreamQuality = {},
                    onUpdateOriginalPlaybackFailureAction = {}, onUpdateAlacDecoderMode = {},
                    onUpdateSoundBalancing = {}, onUpdateStreamCacheSizeMb = {}, onClearStreamCache = {},
                    onUpdateImageCacheSizeMb = {}, onClearImageCache = {}, onUpdateSongMetadata = {},
                    onUpdateHideMergedArtists = {
                        state = state.copy(appPreferences = state.appPreferences.copy(hideMergedArtists = it))
                    },
                    onUpdateTextScale = {}, onUpdateLanguage = {},
                    onUpdateThemeMode = { state = state.copy(appPreferences = state.appPreferences.copy(themeMode = it)) },
                    onUpdateThemeSeed = {}, onUpdatePaletteStyle = {}, onUpdateDefaultBrowseTab = {},
                    onUpdateDefaultAlbumFeed = {}, onUpdateSongsPageSize = {}, onUpdateBluetoothLyrics = {},
                    onUpdateBluetoothLyricsOffsetMs = {}, onUpdateBufferStrategy = {},
                    onUpdateCustomBufferSeconds = {
                        state = state.copy(playbackPreferences = state.playbackPreferences.copy(customBufferSeconds = it))
                    },
                    onExportConfig = {}, onImportConfig = {}, onPlayCachedSong = {}, onPlayCachedQueue = { _, _ -> },
                    onDeleteCachedSong = { removed += it }, onClearCachedSongs = {}, onUpdateDownloadQuality = {},
                )
            }
        }
    }

    @Test
    fun slidersAnnounceFormattedValuesAndKeepProgressActions() {
        state = state.copy(
            playbackPreferences = state.playbackPreferences.copy(
                bufferStrategy = BufferStrategy.CUSTOM,
                customBufferSeconds = 30,
                streamCacheSizeMb = 2048,
                imageCacheSizeMb = 512,
                bluetoothLyricsEnabled = true,
                bluetoothLyricsOffsetMs = 250,
            ),
        )
        openSettings()
        val values = listOf(
            R.string.settings_buffer_duration to compose.activity.getString(R.string.settings_seconds_short, 30),
            R.string.settings_songs_page_size_title to compose.activity.getString(
                R.string.settings_songs_page_size_value, state.appPreferences.songsPageSize,
            ),
            R.string.settings_streaming_cache_title to String.format("%.1f GB", 2.0),
            R.string.settings_cover_art_cache_title to "512 MB",
            R.string.settings_bluetooth_lyrics_offset_title to compose.activity.getString(
                R.string.settings_bluetooth_lyrics_offset_value, 0.25f,
            ),
        )
        for ((label, value) in values) {
            val target = hasContentDescription(text(label))
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(target)
            compose.onNode(target).performScrollTo()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value))
                .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        }
        val bufferSlider = hasContentDescription(text(R.string.settings_buffer_duration))
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(bufferSlider)
        compose.onNode(bufferSlider).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(60f) }
        compose.onNode(bufferSlider)
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    compose.activity.getString(R.string.settings_minutes_short, 1),
                ),
            )
    }

    @Test
    fun settingsExposeGroupHeadingsActiveServerAndSingleRowSwitches() {
        openSettings()
        compose.onNodeWithText(text(R.string.settings_section_server))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Home").assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.settings_active_server)))
        for (label in listOf(R.string.settings_adaptive_quality, R.string.settings_hide_merged_artists)) {
            val switch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
            val target = hasText(text(label)) and switch
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(target)
            compose.onNode(target).performScrollTo().assertIsOff().performClick().assertIsOn()
            compose.onNode(hasAnyAncestor(switch) and hasClickAction(), useUnmergedTree = true).assertDoesNotExist()
        }
    }

    @Test
    fun settingsHeadingAndCloseStayBetweenStatusBarAndScrolledList() {
        var closed = false
        openSettings { closed = true }
        val close = compose.onNode(hasContentDescription(text(R.string.common_close)) and hasClickAction())
        val bounds = close.assertIsDisplayed().fetchSemanticsNode().boundsInWindow
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText(text(R.string.settings_section_advanced)))
        val heading = compose.onNodeWithText(text(R.string.settings_title)).assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val statusBarBottomPx = compose.runOnIdle {
            val insets = checkNotNull(ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
            insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
        }
        assertEquals(bounds, close.assertIsDisplayed().fetchSemanticsNode().boundsInWindow)
        assertTrue(bounds.top >= statusBarBottomPx - 1f)
        assertTrue(heading.fetchSemanticsNode().boundsInWindow.top >= statusBarBottomPx - 1f)
        assertTrue(list.fetchSemanticsNode().boundsInWindow.top >= bounds.bottom)
        close.performClick()
        compose.runOnIdle { assertTrue(closed) }
    }

    @Suppress("DEPRECATION")
    @Test
    fun brightnessChangesUpdateSystemBarsWithoutMovingSettings() {
        openSettings()
        for ((label, dark) in listOf(R.string.settings_theme_dark to true, R.string.settings_theme_light to false)) {
            val target = hasText(text(label)) and hasClickAction()
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(target)
            val chip = compose.onNode(target).performScrollTo().assertIsDisplayed()
            val top = chip.getBoundsInRoot().top
            chip.performClick().assertIsSelected().assertIsDisplayed()
            assertEquals(top, chip.getBoundsInRoot().top)
            compose.runOnIdle {
                val window = compose.activity.window
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                assertEquals(!dark, controller.isAppearanceLightStatusBars)
                if (Build.VERSION.SDK_INT >= 26) assertEquals(!dark, controller.isAppearanceLightNavigationBars)
                if (Build.VERSION.SDK_INT in 26..28) {
                    assertEquals(legacyNavigationBarScrim(Build.VERSION.SDK_INT, dark), window.navigationBarColor)
                }
            }
        }
    }

    @Test
    fun streamingLimitUsesAllServersButClearRequiresLocalData() {
        state = state.copy(
            playbackPreferences = state.playbackPreferences.copy(streamCacheSizeMb = 512),
            cacheStorageSummary = CacheStorageSummary(totalStreamCacheBytes = 640L * 1024 * 1024),
        )
        openSettings()
        val warning = compose.activity.getString(R.string.settings_cache_over_limit, "128 MB")
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(warning))
        compose.onNodeWithText(warning).assertIsDisplayed()
        compose.onNodeWithText("640 MB").assertExists()
        compose.onNodeWithText(text(R.string.settings_clear_stream_cache)).assertIsNotEnabled()
    }

    @Test
    fun settingsDismissesRemovalIfDownloadIsReplacedOrDisappears() {
        openSettings()
        val remove = hasContentDescription(text(R.string.settings_remove_download))
        val message = compose.activity.getString(R.string.settings_confirm_remove_download, cached.title)
        for (songs in listOf(listOf(cached.copy(downloadedAt = 2)), emptyList())) {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(remove)
            compose.onNode(remove).performClick()
            compose.onNodeWithText(message).assertIsDisplayed()
            compose.runOnIdle { state = state.copy(cachedSongs = songs) }
            compose.onNode(isDialog()).assertDoesNotExist()
        }
        assertTrue(removed.isEmpty())
    }

    @Test
    fun browseConfirmsOnlyRemovalsAndRejectsReplacements() {
        val song = Song(
            id = cached.songId, parentId = null, title = cached.title, album = null, albumId = null, artist = null,
            artistId = null, coverArtId = null, durationSeconds = null, track = null, discNumber = null,
            year = null, genre = null, bitRate = null, sampleRate = null, suffix = null, contentType = null,
            sizeBytes = null, path = null, created = null,
        )
        val availability = MutableStateFlow(SakiBrowseAvailabilityUiState(selectedServerId = 1, cachedSongs = listOf(cached)))
        var open by mutableStateOf(true)
        var downloads = 0
        compose.setContent {
            SakiAndroidTheme {
                if (open) SongActionsSheetRoute(
                    song = song, availabilityUiStateFlow = availability, isOfflineDegraded = false,
                    onOfflineSongUnavailable = {}, onDismiss = { open = false }, onPlayNext = {},
                    onDownload = { downloads++; open = false }, onDeleteCachedSong = { removed += it },
                    onDetails = {}, onQueueSong = {},
                )
            }
        }
        val remove = hasText(text(R.string.settings_remove_download)) and hasClickAction()
        val confirm = remove and hasAnyAncestor(isDialog())
        val message = compose.activity.getString(R.string.settings_confirm_remove_download, song.title)
        compose.onNode(remove).performScrollTo().performClick()
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.common_cancel)).performClick()
        compose.runOnIdle {
            assertTrue(removed.isEmpty())
            open = true
        }
        compose.onNode(remove).performScrollTo().performClick()
        compose.onNodeWithText(message).assertIsDisplayed()
        assertTrue(removed.isEmpty())
        val upgraded = cached.copy(downloadedAt = 2, quality = StreamQuality.ORIGINAL)
        compose.runOnIdle { availability.value = availability.value.copy(cachedSongs = listOf(upgraded)) }
        compose.onNode(confirm).assertDoesNotExist()
        assertTrue(removed.isEmpty())
        compose.runOnIdle { open = true }
        compose.onNode(remove).performScrollTo().performClick()
        compose.onNode(confirm).performClick()
        compose.runOnIdle {
            assertEquals(listOf(DownloadRemovalTarget(upgraded)), removed)
            availability.value = availability.value.copy(cachedSongs = emptyList())
            open = true
        }
        compose.onNodeWithText(text(R.string.library_download)).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, downloads)
            assertEquals(1, removed.size)
        }
    }
}
