package org.hdhmc.saki.presentation

import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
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
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.AppLanguage
import org.hdhmc.saki.domain.model.ArtistImageCoverage
import org.hdhmc.saki.domain.model.BufferStrategy
import org.hdhmc.saki.domain.model.CacheStorageSummary
import org.hdhmc.saki.domain.model.CachedSong
import org.hdhmc.saki.domain.model.DefaultBrowseTab
import org.hdhmc.saki.domain.model.DownloadRemovalTarget
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.StreamQuality
import org.hdhmc.saki.domain.model.TextScale
import org.hdhmc.saki.domain.model.ThemeMode
import org.hdhmc.saki.presentation.library.SongActionsSheetRoute
import org.hdhmc.saki.presentation.settings.SettingsPicker
import org.hdhmc.saki.presentation.settings.SettingsScreen
import org.hdhmc.saki.ui.theme.SYSTEM_DYNAMIC_THEME_SEED_KEY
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
    private val streamSizes = mutableListOf<Int>()
    private val clearedStreams = mutableListOf<Long?>()
    private var clearedImageCache = false
    private var managedServers = false
    private var playedQueue = emptyList<CachedSong>()
    private val clearedDownloads = mutableListOf<Pair<Long?, Set<DownloadRemovalTarget>>>()
    private var requestedPageSize: Int? = null
    private var state by mutableStateOf(SakiSettingsUiState(
        servers = listOf(ServerConfig(1, "Home", "user", "pass", endpoints = emptyList())),
        selectedServerId = 1,
        cachedSongs = listOf(cached),
        cacheStorageSummary = CacheStorageSummary(downloadedSongCount = 1, downloadedBytes = cached.fileSizeBytes),
    ))

    private var restoredResources: Resources? = null

    private fun text(resource: Int, vararg args: Any) =
        (restoredResources ?: compose.activity.resources).getString(resource, *args)

    @Composable
    private fun SettingsHost(onClose: () -> Unit, content: @Composable (() -> Unit) -> Unit) {
        val dark = state.appPreferences.themeMode.resolveDarkTheme(isSystemInDarkTheme())
        SystemBarAppearance(dark)
        SakiAndroidTheme(darkTheme = dark) {
            var visible by rememberSaveable { mutableStateOf(true) }
            val motion = rememberPredictiveBackMotion(enabled = visible, onBack = {
                visible = false
                onClose()
            })
            ShellPages(
                layout = ShellLayout(showSettings = visible, isSearchActive = false, capsuleHeight = 0.dp),
                settingsMotion = motion.modifier,
                browse = {},
                settings = {
                    CompositionLocalProvider(LocalResources provides (restoredResources ?: LocalResources.current)) {
                        content(motion::dismiss)
                    }
                },
                capsule = {},
            )
        }
    }

    private fun openSettings(compact: Boolean = false, onClose: () -> Unit = {}): StateRestorationTester {
        compose.runOnUiThread { compose.activity.enableEdgeToEdge() }
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            SettingsHost(onClose) { dismiss ->
                val bottom = if (compact) (LocalConfiguration.current.screenHeightDp - 380).coerceAtLeast(0) else 0
                SettingsScreen(
                    uiState = state, contentPadding = PaddingValues(bottom = bottom.dp), onClose = dismiss,
                    onManageServers = { managedServers = true },
                    onSelectServer = { state = state.copy(selectedServerId = it, cacheStorageSummary = null) },
                    onUpdateStreamQuality = {
                        state = state.copy(playbackPreferences = state.playbackPreferences.copy(streamQuality = it))
                    },
                    onUpdateAdaptiveQuality = {
                        state = state.copy(playbackPreferences = state.playbackPreferences.copy(adaptiveQualityEnabled = it))
                    },
                    onUpdateWifiStreamQuality = {
                        state = state.copy(playbackPreferences = state.playbackPreferences.copy(wifiStreamQuality = it))
                    },
                    onUpdateMobileStreamQuality = {},
                    onUpdateOriginalPlaybackFailureAction = {}, onUpdateAlacDecoderMode = {},
                    onUpdateSoundBalancing = {},
                    onUpdateStreamCacheSizeMb = {
                        streamSizes += it
                        state = state.copy(playbackPreferences = state.playbackPreferences.copy(streamCacheSizeMb = it))
                    },
                    onClearStreamCache = { clearedStreams += it },
                    onUpdateImageCacheSizeMb = {}, onClearImageCache = { clearedImageCache = true }, onUpdateSongMetadata = {},
                    onUpdateHideMergedArtists = {
                        state = state.copy(appPreferences = state.appPreferences.copy(hideMergedArtists = it))
                    },
                    onUpdateShowArtistListImages = {
                        state = state.copy(appPreferences = state.appPreferences.copy(showArtistListImages = it))
                    },
                    onUpdateTextScale = { state = state.copy(textScale = it) },
                    onUpdateLanguage = { state = state.copy(appPreferences = state.appPreferences.copy(language = it)) },
                    onUpdateThemeMode = { state = state.copy(appPreferences = state.appPreferences.copy(themeMode = it)) },
                    onUpdateThemeSeed = {}, onUpdatePaletteStyle = {},
                    onUpdateDefaultBrowseTab = {
                        state = state.copy(appPreferences = state.appPreferences.copy(defaultBrowseTab = it))
                    },
                    onUpdateDefaultAlbumFeed = {
                        state = state.copy(appPreferences = state.appPreferences.copy(defaultAlbumFeed = it))
                    },
                    onUpdateSongsPageSize = { requestedPageSize = it },
                    onUpdateBluetoothLyrics = {
                        state = state.copy(playbackPreferences = state.playbackPreferences.copy(bluetoothLyricsEnabled = it))
                    },
                    onUpdateBluetoothLyricsOffsetMs = {},
                    onUpdateBufferStrategy = {
                        state = state.copy(playbackPreferences = state.playbackPreferences.copy(bufferStrategy = it))
                    },
                    onUpdateCustomBufferSeconds = {
                        state = state.copy(playbackPreferences = state.playbackPreferences.copy(customBufferSeconds = it))
                    },
                    onExportConfig = {}, onImportConfig = {}, onPlayCachedSong = {},
                    onPlayCachedQueue = { songs, index -> playedQueue = songs.drop(index) },
                    onDeleteCachedSong = { removed += it },
                    onClearCachedSongs = { serverId, targets -> clearedDownloads += serverId to targets },
                    onUpdateDownloadQuality = {},
                )
            }
        }
        return restoration
    }

    private fun show(target: SemanticsMatcher): SemanticsNodeInteraction {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(target)
        return compose.onNode(target).performScrollTo().assertIsDisplayed()
    }

    private fun row(label: Int) = show(hasText(text(label)) and hasClickAction())

    private fun heading(label: Int) = compose.onNode(
        hasText(text(label)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading),
    ).assertIsDisplayed()

    private fun navigate(category: Int) {
        row(category).performClick()
        heading(category)
        compose.onNode(hasContentDescription(text(R.string.common_close))).assertDoesNotExist()
    }

    private fun backToHub() {
        compose.onNode(hasContentDescription(text(R.string.library_back))).performClick()
        heading(R.string.settings_title)
    }

    private fun option(label: String) = compose.onNode(
        hasText(label) and hasAnyAncestor(isDialog()) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton),
    ).performScrollTo().assertIsDisplayed()

    private fun toggle(label: Int) {
        val switch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        row(label).assert(switch).assertIsOff().performClick().assertIsOn()
        compose.onNode(hasAnyAncestor(switch) and hasClickAction(), useUnmergedTree = true).assertDoesNotExist()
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
        fun slider(label: Int, value: String) =
            show(hasContentDescription(text(label)))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value))
                .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))

        navigate(R.string.settings_section_playback)
        row(R.string.settings_advanced_audio).performClick()
        slider(R.string.settings_buffer_duration, text(R.string.settings_seconds_short, 30))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(60f) }
        slider(R.string.settings_buffer_duration, text(R.string.settings_minutes_short, 1))
        backToHub()
        navigate(R.string.settings_section_library)
        row(R.string.settings_advanced).performClick()
        slider(R.string.settings_songs_page_size_title, text(R.string.settings_songs_page_size_value, 500))
        backToHub()
        navigate(R.string.settings_section_storage)
        slider(R.string.settings_streaming_cache_title, "2 GB")
        slider(R.string.settings_cover_art_cache_title, "512 MB")
        backToHub()
        navigate(R.string.settings_section_backup)
        slider(R.string.settings_bluetooth_lyrics_offset_title, text(R.string.settings_bluetooth_lyrics_offset_value, 0.25f))
    }

    @Test
    fun rejectedSliderUpdateReturnsToTheCommittedValue() {
        openSettings()
        navigate(R.string.settings_section_library)
        row(R.string.settings_advanced).performClick()
        val slider = show(hasContentDescription(text(R.string.settings_songs_page_size_title)))
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1000f) }
        compose.runOnIdle { assertEquals(1000, requestedPageSize) }
        val committed = state.appPreferences.songsPageSize
        val formatted = text(R.string.settings_songs_page_size_value, committed)
        slider.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, formatted))
        val progress = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(committed.toFloat(), progress.current, 0f)
    }

    @Test
    fun hubOffersActiveServerChoiceAndDirectManagement() {
        state = state.copy(servers = state.servers + state.servers.first().copy(id = 2, name = "Office"))
        openSettings()
        heading(R.string.settings_title)
        compose.onNodeWithText(text(R.string.settings_adaptive_quality)).assertDoesNotExist()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).assertDoesNotExist()
        row(R.string.settings_active_server).performClick()
        option("Home").assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.settings_active_server)))
        option("Office").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        val endpoints = compose.activity.resources.getQuantityString(R.plurals.settings_endpoint_count, 0, 0)
        row(R.string.settings_active_server).assert(hasText(text(R.string.settings_server_summary, "Office", endpoints)))
        compose.onNode(hasContentDescription(text(R.string.settings_open_server_manager))).performClick()
        compose.runOnIdle { assertTrue(managedServers) }
    }

    @Test
    fun emptyHubLinksToServerManagerWithoutAnEmptyPicker() {
        state = SakiSettingsUiState()
        openSettings()
        row(R.string.settings_add_manage_servers).performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.runOnIdle { assertTrue(managedServers) }
        navigate(R.string.settings_section_library)
        row(R.string.settings_update_song_metadata).assertIsNotEnabled()
    }

    @Test
    fun systemBackClosesTheDialogThenCategoryThenHub() {
        var closed = false
        openSettings { closed = true }
        navigate(R.string.settings_section_storage)
        row(R.string.settings_clear_all).performClick()
        compose.onNodeWithText(text(R.string.settings_confirm_clear_downloads, "Home")).assertIsDisplayed()
        pressBack()
        compose.onNode(isDialog()).assertDoesNotExist()
        heading(R.string.settings_section_storage)
        compose.runOnIdle {
            assertTrue(!closed)
            assertTrue(clearedDownloads.isEmpty())
        }
        pressBack()
        heading(R.string.settings_title)
        row(R.string.settings_active_server).performClick()
        option("Home").assertIsSelected()
        pressBack()
        compose.onNode(isDialog()).assertDoesNotExist()
        heading(R.string.settings_title)
        compose.runOnIdle { assertTrue(!closed) }
        pressBack()
        compose.onNodeWithText(text(R.string.settings_title)).assertDoesNotExist()
        compose.runOnIdle { assertTrue(closed) }
    }

    @Test
    fun settingsHeadingAndCloseStayBetweenStatusBarAndScrolledList() {
        var closed = false
        openSettings(compact = true) { closed = true }
        val close = compose.onNode(hasContentDescription(text(R.string.common_close)) and hasClickAction())
        val bounds = close.assertIsDisplayed().fetchSemanticsNode().boundsInWindow
        val list = compose.onNode(hasScrollToIndexAction())
        row(R.string.settings_section_backup)
        val title = heading(R.string.settings_title)
        val statusBarBottomPx = compose.runOnIdle {
            val insets = checkNotNull(ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
            insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
        }
        assertEquals(bounds, close.assertIsDisplayed().fetchSemanticsNode().boundsInWindow)
        assertTrue(bounds.top >= statusBarBottomPx - 1f)
        assertTrue(title.fetchSemanticsNode().boundsInWindow.top >= statusBarBottomPx - 1f)
        assertTrue(list.fetchSemanticsNode().boundsInWindow.top >= bounds.bottom)
        navigate(R.string.settings_section_backup)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        heading(R.string.settings_title)
        compose.onNodeWithText(text(R.string.settings_section_backup)).assertIsDisplayed()
        compose.runOnIdle { assertTrue(!closed) }
        close.performClick()
        compose.runOnIdle { assertTrue(closed) }
    }

    @Suppress("DEPRECATION")
    @Test
    fun brightnessChangesUpdateSystemBarsWithoutMovingSettings() {
        openSettings(compact = true)
        navigate(R.string.settings_section_appearance)
        val list = compose.onNode(hasScrollToIndexAction())
        fun scrollOffset(): Float {
            val range = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
            return compose.runOnIdle { range.value() }
        }
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 32f) }
        val scrolled = scrollOffset()
        assertTrue(scrolled > 0f)
        for ((label, dark) in listOf(R.string.settings_theme_dark to true, R.string.settings_theme_light to false)) {
            val target = hasText(text(label)) and hasClickAction()
            val segment = compose.onNode(target).assertIsDisplayed()
            val top = segment.getBoundsInRoot().top
            segment.performClick().assertIsSelected().assertIsDisplayed()
            assertEquals(top, segment.getBoundsInRoot().top)
            assertEquals(scrolled, scrollOffset(), 0f)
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
    fun narrowPickerPlacesTheSelectionBelowTheTitleAtLargeFontScale() {
        val title = R.string.settings_stream_quality_title
        val value = text(StreamQuality.ORIGINAL.labelRes())
        compose.setContent {
            SakiAndroidTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f)) {
                    Box(Modifier.width(320.dp)) {
                        SettingsPicker(title, value, listOf(value), label = { it }, onSelect = {})
                    }
                }
            }
        }
        val titleBounds = compose.onNodeWithText(text(title), useUnmergedTree = true).getBoundsInRoot()
        val valueBounds = compose.onNodeWithText(value, useUnmergedTree = true).getBoundsInRoot()
        assertTrue(valueBounds.top >= titleBounds.bottom)
        assertEquals(titleBounds.left, valueBounds.left)
    }

    @Test
    fun appearancePickersRestoreThePageAndReportSelections() {
        state = state.copy(appPreferences = state.appPreferences.copy(themeSeedKey = SYSTEM_DYNAMIC_THEME_SEED_KEY))
        val restoration = openSettings()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val summary = text(
                R.string.settings_summary_appearance,
                text(R.string.settings_summary_system_theme),
                text(R.string.settings_theme_seed_system),
                text(R.string.settings_language_system),
            )
            row(R.string.settings_section_appearance).assert(hasText(summary))
        }
        navigate(R.string.settings_section_appearance)
        row(R.string.settings_text_size_title).performClick()
        option(text(R.string.text_scale_default)).assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.settings_selected)))
        option(text(R.string.text_scale_large)).performClick()
        row(R.string.settings_text_size_title).assert(hasText(text(R.string.text_scale_large)))
        row(R.string.settings_language_title).performClick()
        val configuration = Configuration(compose.activity.resources.configuration)
        val (language, label) = if (configuration.locales[0].language == "zh") {
            AppLanguage.ENGLISH to R.string.settings_language_english
        } else {
            AppLanguage.CHINESE to R.string.settings_language_chinese
        }
        option(text(label)).performClick()
        compose.waitForIdle()
        configuration.setLocale(Locale.forLanguageTag(language.tag))
        restoredResources = compose.activity.createConfigurationContext(configuration).resources
        restoration.emulateSavedInstanceStateRestore()
        heading(R.string.settings_section_appearance)
        row(R.string.settings_language_title).assert(hasText(text(label)))
        compose.runOnIdle {
            assertEquals(TextScale.LARGE, state.textScale)
            assertEquals(language, state.appPreferences.language)
        }
        backToHub()
        row(R.string.settings_section_appearance).assert(hasText(text(label), substring = true))
    }

    @Test
    fun adaptiveQualitySwapsRowsAndAdvancedAudioIsOptIn() {
        openSettings()
        navigate(R.string.settings_section_playback)
        row(R.string.settings_stream_quality_title).performClick()
        option(text(StreamQuality.ORIGINAL.labelRes())).assertIsSelected()
        option(text(StreamQuality.KBPS_320.labelRes())).performClick()
        toggle(R.string.settings_adaptive_quality)
        compose.onNodeWithText(text(R.string.settings_stream_quality_title)).assertDoesNotExist()
        row(R.string.settings_wifi_quality).performClick()
        option(text(StreamQuality.KBPS_192.labelRes())).performClick()
        row(R.string.settings_wifi_quality).assert(hasText(text(StreamQuality.KBPS_192.labelRes())))
        row(R.string.settings_mobile_quality).assert(hasText(text(StreamQuality.KBPS_320.labelRes())))
        row(R.string.settings_download_quality).assert(hasText(text(StreamQuality.ORIGINAL.labelRes())))
        row(R.string.settings_advanced_audio)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text(R.string.settings_collapsed)))
        compose.onNodeWithText(text(R.string.settings_alac_decoder_title)).assertDoesNotExist()
        row(R.string.settings_advanced_audio).performClick()
        row(R.string.settings_alac_decoder_title).assert(hasText(text(R.string.settings_alac_decoder_system_checking)))
        row(R.string.settings_buffer_strategy_title).performClick()
        option(text(R.string.buffer_strategy_custom)).performClick()
        show(hasContentDescription(text(R.string.settings_buffer_duration)))
        row(R.string.settings_advanced_audio).performClick()
        compose.onNodeWithText(text(R.string.settings_alac_decoder_title)).assertDoesNotExist()
        compose.runOnIdle { assertEquals(StreamQuality.KBPS_320, state.playbackPreferences.streamQuality) }
        backToHub()
        row(R.string.settings_section_playback).assert(hasText(text(R.string.settings_adaptive), substring = true))
    }

    @Test
    fun libraryExposesAlbumFeedForAlbumsAndShowsMetadataProgress() {
        openSettings()
        navigate(R.string.settings_section_library)
        compose.onNodeWithText(text(R.string.settings_default_album_feed)).assertDoesNotExist()
        row(R.string.settings_default_browse_title).performClick()
        option(text(DefaultBrowseTab.ALBUMS.labelRes())).performClick()
        row(R.string.settings_default_album_feed).performClick()
        option(text(AlbumListType.RANDOM.labelRes())).performClick()
        row(R.string.settings_default_album_feed).assert(hasText(text(AlbumListType.RANDOM.labelRes())))
        row(R.string.settings_update_song_metadata).assertIsEnabled()
        compose.runOnIdle { state = state.copy(isSongMetadataSyncing = true, songMetadataSyncCount = 12) }
        show(hasText(text(R.string.settings_song_metadata_syncing, 12)))
        row(R.string.settings_update_song_metadata).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.settings_hide_merged_artists)).assertDoesNotExist()
        row(R.string.settings_advanced).performClick()
        toggle(R.string.settings_hide_merged_artists)
    }

    @Test
    fun experimentalLyricsSwitchRevealsOffsetAndUpdatesTheHub() {
        openSettings()
        navigate(R.string.settings_section_backup)
        show(hasText(text(R.string.settings_backup_restore_body)))
        val offset = hasContentDescription(text(R.string.settings_bluetooth_lyrics_offset_title))
        compose.onNode(offset).assertDoesNotExist()
        toggle(R.string.settings_bluetooth_lyrics_title)
        show(offset)
        backToHub()
        row(R.string.settings_section_backup).assert(hasText(text(R.string.settings_summary_backup, text(R.string.common_on))))
    }

    @Test
    fun switchingServersShowsLoadingInsteadOfOldUsageOrAnEmptyCache() {
        state = state.copy(servers = state.servers + state.servers.first().copy(id = 2, name = "Office"))
        openSettings()
        row(R.string.settings_active_server).performClick()
        option("Office").performClick()
        val loading = hasText(text(R.string.settings_storage_loading))
        row(R.string.settings_section_storage).assert(loading).performClick()
        heading(R.string.settings_section_storage)
        compose.onNode(loading).assertIsDisplayed()
        val clear = hasText(text(R.string.settings_clear_stream_cache_for, "Office")) and hasClickAction()
        compose.onNode(clear).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.settings_clear_all)).assertDoesNotExist()
        compose.runOnIdle {
            state = state.copy(
                cacheStorageSummary = CacheStorageSummary(streamCachedSongCount = 2, streamCacheBytes = 128L * 1024 * 1024),
            )
        }
        compose.onNode(loading).assertDoesNotExist()
        val tracks = compose.activity.resources.getQuantityString(R.plurals.settings_stream_cached_track_count, 2, 2)
        show(hasText(text(R.string.settings_cache_scope, "Office", tracks, "128 MB")))
        show(clear).assertIsEnabled().performClick()
        compose.onNode(hasText(text(R.string.settings_clear_stream_cache)) and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals(listOf(2L), clearedStreams) }
    }

    @Test
    fun streamingLimitUsesAllServersButClearRequiresLocalData() {
        state = state.copy(
            playbackPreferences = state.playbackPreferences.copy(streamCacheSizeMb = 512),
            cacheStorageSummary = CacheStorageSummary(totalStreamCacheBytes = 640L * 1024 * 1024),
        )
        openSettings()
        navigate(R.string.settings_section_storage)
        show(hasText(text(R.string.settings_overview_streams)) and hasText("640 MB"))
        show(hasText(text(R.string.settings_stream_cache_usage_scope)))
        show(hasText(text(R.string.settings_cache_over_limit, "128 MB")))
        val clear = hasText(text(R.string.settings_clear_stream_cache_for, "Home")) and hasClickAction()
        show(clear).assertIsNotEnabled()
        compose.runOnIdle {
            state = state.copy(
                cacheStorageSummary = checkNotNull(state.cacheStorageSummary).copy(
                    streamCachedSongCount = 1, streamCacheBytes = 128L * 1024 * 1024,
                ),
            )
        }
        val tracks = compose.activity.resources.getQuantityString(R.plurals.settings_stream_cached_track_count, 1, 1)
        show(hasText(text(R.string.settings_cache_scope, "Home", tracks, "128 MB")))
        show(clear).assertIsEnabled().performClick()
        compose.onNodeWithText(text(R.string.settings_confirm_stream_cache, "Home")).assertIsDisplayed()
        compose.onNode(hasText(text(R.string.settings_clear_stream_cache)) and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals(listOf(1L), clearedStreams) }
    }

    @Test
    fun legacyCacheSizeIsUnchangedUntilAPresetIsExplicitlyChosen() {
        state = state.copy(
            selectedServerId = null,
            playbackPreferences = state.playbackPreferences.copy(streamCacheSizeMb = 1792),
            cacheStorageSummary = CacheStorageSummary(totalStreamCacheBytes = 1920L * 1024 * 1024),
        )
        openSettings()
        navigate(R.string.settings_section_storage)
        show(hasText(text(R.string.settings_cache_limit, "1792 MB")))
        show(hasText(text(R.string.settings_cache_over_limit, "128 MB")))
        val scope = text(R.string.settings_all_servers)
        show(hasText(text(R.string.settings_clear_stream_cache_for, scope))).assertIsEnabled().performClick()
        compose.onNodeWithText(text(R.string.settings_confirm_stream_cache, scope)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.common_cancel)).performClick()
        compose.runOnIdle { assertTrue(streamSizes.isEmpty()) }
        val slider = hasContentDescription(text(R.string.settings_streaming_cache_title))
        show(slider).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "2 GB"))
        val apply = hasText(text(R.string.settings_apply_cache_preset, "1792 MB", "2 GB"))
        show(apply).performClick()
        compose.onNode(apply).assertDoesNotExist()
        show(slider).performSemanticsAction(SemanticsActions.SetProgress) { it(4f) }
        compose.runOnIdle { assertEquals(listOf(2048, 4096), streamSizes) }
    }

    @Test
    fun coverCacheClearsOnlyAfterConfirmingItsGlobalScope() {
        state = state.copy(cacheStorageSummary = CacheStorageSummary(imageCacheBytes = 64L * 1024 * 1024))
        openSettings()
        navigate(R.string.settings_section_storage)
        row(R.string.settings_clear_cover_art_cache).performClick()
        compose.onNodeWithText(text(R.string.settings_confirm_cover_cache)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.common_cancel)).performClick()
        compose.runOnIdle { assertTrue(!clearedImageCache) }
        row(R.string.settings_clear_cover_art_cache).performClick()
        val confirm = hasText(text(R.string.settings_clear_cover_art_cache)) and hasClickAction() and hasAnyAncestor(isDialog())
        compose.onNode(confirm).performClick()
        compose.runOnIdle {
            assertTrue(clearedImageCache)
            assertTrue(clearedStreams.isEmpty())
        }
    }

    @Test
    fun downloadPreviewExpandsAndActionsUseOnlyTheCurrentServer() {
        val home = List(6) { index -> cached.copy(cacheId = "1:$index", songId = "$index", title = "Home $index") }
        state = state.copy(
            cachedSongs = home + cached.copy(serverId = 2, cacheId = "2:track"),
            cacheStorageSummary = CacheStorageSummary(downloadedSongCount = home.size, downloadedBytes = 6144),
        )
        openSettings()
        navigate(R.string.settings_section_storage)
        val expand = hasText(text(R.string.library_show_all_songs, home.size))
        show(hasText(home[2].title))
        compose.onNodeWithText(home[3].title).assertDoesNotExist()
        row(R.string.settings_play_all).performClick()
        compose.runOnIdle { assertEquals(home, playedQueue) }
        show(expand).performClick()
        show(hasText(home.last().title))
        compose.onNodeWithText(cached.title).assertDoesNotExist()
        val collapse = hasText(text(R.string.library_show_less)) and hasClickAction()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(collapse)
        compose.onAllNodes(collapse)[0].performScrollTo().performClick()
        show(expand)
        row(R.string.settings_clear_all).performClick()
        compose.onNodeWithText(text(R.string.settings_confirm_clear_downloads, "Home")).assertIsDisplayed()
        val confirm = hasText(text(R.string.settings_clear_all)) and hasClickAction() and hasAnyAncestor(isDialog())
        compose.onNode(confirm).performClick()
        compose.runOnIdle { assertEquals(listOf(1L to home.map(::DownloadRemovalTarget).toSet()), clearedDownloads) }
    }

    @Test
    fun scopedConfirmationsDismissOnReplacementRemovalAdditionOrServerChange() {
        val other = cached.copy(serverId = 2, cacheId = "2:track")
        val added = cached.copy(songId = "second", cacheId = "1:second")
        val home = state.copy(
            servers = state.servers + state.servers.first().copy(id = 2, name = "Office"),
            cacheStorageSummary = checkNotNull(state.cacheStorageSummary).copy(streamCacheBytes = 1024),
        )
        state = home
        openSettings()
        navigate(R.string.settings_section_storage)
        val actions = listOf(text(R.string.settings_clear_all), text(R.string.settings_clear_stream_cache_for, "Home"))
        for (action in actions) {
            for (changed in listOf(
                home.copy(cachedSongs = listOf(cached.copy(downloadedAt = 2))),
                home.copy(cachedSongs = emptyList()),
                home.copy(cachedSongs = listOf(cached, added)),
                home.copy(selectedServerId = 2, cachedSongs = listOf(other)),
                home.copy(selectedServerId = null),
            )) {
                compose.runOnIdle { state = home }
                show(hasText(action) and hasClickAction()).performClick()
                compose.onNode(isDialog()).assertExists()
                compose.runOnIdle { state = home.copy(cachedSongs = listOf(cached, other)) }
                compose.onNode(isDialog()).assertExists()
                compose.runOnIdle { state = changed }
                compose.onNode(isDialog()).assertDoesNotExist()
            }
        }
        compose.runOnIdle {
            assertTrue(clearedDownloads.isEmpty())
            assertTrue(clearedStreams.isEmpty())
        }
    }

    @Test
    fun settingsDismissesRemovalIfDownloadIsReplacedOrDisappears() {
        openSettings()
        navigate(R.string.settings_section_storage)
        val remove = hasContentDescription(text(R.string.settings_remove_download))
        val message = compose.activity.getString(R.string.settings_confirm_remove_download, cached.title)
        for (songs in listOf(listOf(cached.copy(downloadedAt = 2)), emptyList())) {
            show(remove).performClick()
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

    @Test
    fun libraryArtistImagesSwitchShowsCoverageStatsAndFallbackBody() {
        state = state.copy(artistImageCoverage = null)
        openSettings()
        compose.onNodeWithText(text(R.string.settings_section_library)).performClick()
        val switchMatcher = hasText(text(R.string.settings_show_artist_list_images)) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        compose.onNodeWithText(text(R.string.settings_show_artist_list_images_body)).assertIsDisplayed()
        compose.onNode(switchMatcher).assertIsOn().performClick().assertIsOff()

        compose.runOnIdle {
            state = state.copy(artistImageCoverage = ArtistImageCoverage(withImageCount = 22, totalCount = 26))
        }
        compose.onNodeWithText(text(R.string.settings_show_artist_list_images_stats, 22, 26)).assertIsDisplayed()
    }
}
