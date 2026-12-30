package org.hdhmc.saki.presentation.library

import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import kotlinx.coroutines.flow.MutableStateFlow
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.Album
import org.hdhmc.saki.domain.model.AlbumSummary
import org.hdhmc.saki.domain.model.Artist
import org.hdhmc.saki.domain.model.ArtistRef
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.LyricLine
import org.hdhmc.saki.domain.model.PlaybackProgressState
import org.hdhmc.saki.domain.model.PlaybackQueueItem
import org.hdhmc.saki.domain.model.PlaybackSessionState
import org.hdhmc.saki.domain.model.Playlist
import org.hdhmc.saki.domain.model.QueueOccurrence
import org.hdhmc.saki.domain.model.SearchResults
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.SongLyrics
import org.hdhmc.saki.presentation.BrowseSearchSession
import org.hdhmc.saki.presentation.SakiAppLayers
import org.hdhmc.saki.presentation.SakiAppUiState
import org.hdhmc.saki.presentation.SakiBrowseAvailabilityUiState
import org.hdhmc.saki.presentation.SakiBrowsePlaybackUiState
import org.hdhmc.saki.presentation.SearchInput
import org.hdhmc.saki.presentation.SearchScope
import org.hdhmc.saki.presentation.ShellLayout
import org.hdhmc.saki.presentation.ShellPages
import org.hdhmc.saki.presentation.bottomContentPadding
import org.hdhmc.saki.presentation.obscuredByOverlay
import org.hdhmc.saki.ui.theme.SakiAndroidTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryAccessibilityTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val server = ServerConfig(name = "Home", username = "user", password = "test", endpoints = emptyList())
    private val track = PlaybackQueueItem(
        mediaId = "track", songId = "track", title = "Current song", artist = "A", artistId = "a",
        album = "B", albumId = "b", artworkUri = null, serverId = null, coverArtId = null, coverArtPath = null,
        localPath = null, qualityLabel = "Original", isCached = false,
    )
    private val songs = List(100) { index ->
        Song(
            id = "song-${index % 50}", parentId = null, title = "Song $index", album = null, albumId = null,
            artist = null, artistId = null, coverArtId = null, durationSeconds = 30, track = index % 50 + 1,
            discNumber = index / 50 + 1, year = null, genre = null, bitRate = null, sampleRate = null,
            suffix = null, contentType = null, sizeBytes = null, path = null, created = null,
        )
    }

    private fun label(resource: Int) = compose.activity.getString(resource)

    private fun openSearch(
        initial: SearchInput,
        results: SearchResults,
        recent: List<String> = emptyList(),
        fromCache: Boolean = false,
    ) {
        val state = MutableStateFlow(
            SakiAppUiState(
                selectedServerId = server.id, isSearchActive = true, searchInput = initial,
                searchResults = results, searchResultsFromCache = fromCache,
            ),
        )
        compose.setContent {
            SakiAndroidTheme {
                val scope = rememberCoroutineScope()
                val search = remember {
                    BrowseSearchSession(
                        scope, state, isOffline = { fromCache }, searchServer = { _, _ -> results },
                        searchCache = { _, _ -> results }, saveRecent = {},
                    )
                }
                val uiState by state.collectAsState()
                Column(Modifier.requiredSize(360.dp, 600.dp)) {
                    SearchResultsRoute(
                        currentServer = server,
                        input = uiState.searchInput,
                        results = uiState.searchResults,
                        resultsFromCache = uiState.searchResultsFromCache,
                        isLoading = uiState.isSearchLoading,
                        error = null,
                        recentSearchQueries = recent,
                        playbackUiStateFlow = remember { MutableStateFlow(SakiBrowsePlaybackUiState()) },
                        availabilityUiStateFlow = remember { MutableStateFlow(SakiBrowseAvailabilityUiState()) },
                        isOfflineDegraded = false,
                        bottomOverlayPadding = 0.dp,
                        scrollState = remember { SearchScrollState() },
                        onRunRecentSearch = search::runRecent,
                        onSelectScope = search::selectScope,
                        onRetrySearch = {}, onRemoveRecentSearchQuery = {}, onClearRecentSearchQueries = {},
                        onOpenArtist = {}, onOpenAlbum = {}, onPlaySongs = { _, _ -> },
                        onOfflineSongUnavailable = {}, onShowSongActions = {}, onLongClickAlbum = {},
                    )
                }
            }
        }
    }

    private fun searchChip(resource: Int) = compose.onNode(
        hasText(label(resource)) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
    )

    @Test
    fun searchChipsShowFiveExpandableMatchesPerSectionOrAllMatchesInOneScope() {
        val ids = 1..6
        val results = SearchResults(
            artists = ids.map { ArtistSummary(it.toString(), "Blue artist $it", null, null, null) },
            albums = ids.map {
                AlbumSummary(
                    id = it.toString(), name = "Blue album $it", artist = null, artistId = null, coverArtId = null,
                    songCount = 1, durationSeconds = null, year = null, genre = null, created = null,
                )
            },
            songs = ids.map { songs[it].copy(id = it.toString(), title = "Blue song $it") },
        )
        openSearch(SearchInput("Blue"), results)
        val sections = mapOf(
            R.string.browse_artists to "artist",
            R.string.library_albums to "album",
            R.string.browse_songs to "song",
        )
        val list = compose.onNode(
            hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
        )
        fun indexOf(key: String) = list.fetchSemanticsNode().config[SemanticsProperties.IndexForKey](key)
        fun heading(resource: Int) = hasText(label(resource)) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        fun assertRow(kind: String, number: Int) {
            list.performScrollToKey("$kind-$number")
            compose.onNodeWithText("Blue $kind $number", useUnmergedTree = true).assertIsDisplayed()
        }

        val all = R.string.browse_search_all
        val chips = sections.keys + all
        for (resource in chips) {
            searchChip(resource).assertHasClickAction().assertIsEnabled()
                .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
        searchChip(all).assertIsSelected()
        for ((resource, kind) in sections) {
            assertRow(kind, 5)
            assertEquals(-1, indexOf("$kind-6"))
            list.performScrollToKey("${kind}s-header")
            compose.onNode(heading(resource), useUnmergedTree = true).assertIsDisplayed()
            val toggle = compose.onNode(hasClickAction() and hasAnyDescendant(heading(resource)), useUnmergedTree = true)
            toggle.performClick()
            assertRow(kind, 6)
            list.performScrollToKey("${kind}s-header")
            toggle.performClick()
            assertEquals(-1, indexOf("$kind-6"))
        }
        for ((selected, kind) in sections) {
            searchChip(selected).performClick().assertIsSelected()
            for (other in chips - selected) searchChip(other).assertIsNotSelected()
            list.performScrollToKey("${kind}s-header")
            compose.onNode(heading(selected), useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithText(label(R.string.browse_show_all_results)).assertDoesNotExist()
            assertRow(kind, 6)
            for (other in sections.values - kind) {
                assertEquals(-1, indexOf("${other}s-header"))
                assertEquals(-1, indexOf("$other-1"))
            }
        }
        searchChip(all).performClick().assertIsSelected()
        for (kind in sections.values) assertEquals(-1, indexOf("$kind-6"))
    }

    @Test
    fun changingChipsDoesNotParseAnotherPrefixFromTheStrippedText() {
        openSearch(SearchInput("artist:album:live"), SearchResults())
        searchChip(R.string.browse_artists).assertIsSelected()
        searchChip(R.string.browse_songs).performClick().assertIsSelected()
        val message = compose.activity.getString(R.string.browse_no_song_results_body, "album:live", server.name)
        compose.onNodeWithText(message).assertIsDisplayed()
    }

    @Test
    fun replayingRecentSearchDoesNotParseItsLiteralTextAsAPrefix() {
        openSearch(SearchInput(), SearchResults(), recent = listOf("album:live"))
        compose.onNodeWithText("album:live").performClick()
        searchChip(R.string.browse_search_all).assertIsSelected()
        val message = compose.activity.getString(R.string.browse_no_results_body, "album:live", server.name)
        compose.onNodeWithText(message).assertIsDisplayed()
    }

    @Test
    fun scopedEmptyMessagesDescribeTheCacheEvenWhenTheConnectionHasRecovered() {
        openSearch(SearchInput("Blue"), SearchResults(), fromCache = true)
        val messages = mapOf(
            R.string.browse_search_all to R.string.browse_no_cached_results_body,
            R.string.browse_artists to R.string.browse_no_cached_artist_results_body,
            R.string.library_albums to R.string.browse_no_cached_album_results_body,
            R.string.browse_songs to R.string.browse_no_cached_song_results_body,
        )
        for ((chip, resource) in messages) {
            searchChip(chip).performClick().assertIsSelected()
            compose.onNodeWithText(compose.activity.getString(resource, "Blue", server.name)).assertIsDisplayed()
        }
    }

    @Test
    fun blankSearchSpaceBlocksTapsAndScrollsWithoutBlockingSearchControls() {
        val scroll = ScrollState(0)
        var browseClicks = 0
        var searchClicks = 0
        compose.setContent {
            Box(Modifier.size(320.dp, 400.dp).testTag("search")) {
                Box(Modifier.fillMaxSize().obscuredByOverlay(true).verticalScroll(scroll)) {
                    Box(Modifier.size(320.dp, 800.dp).clickable { browseClicks++ })
                }
                SearchOverlay(Modifier.fillMaxSize()) {
                    Text("Search control", Modifier.clickable { searchClicks++ })
                }
            }
        }
        compose.onNodeWithText("Search control").performTouchInput { click() }
        compose.onNodeWithTag("search").performTouchInput {
            click()
            swipeUp()
        }
        compose.runOnIdle {
            assertEquals(1, searchClicks)
            assertEquals(0, browseClicks)
            assertEquals(0, scroll.value)
        }
    }

    @Test
    fun searchPrefixSelectsItsChipAndUnrelatedResultsDoNotHideTheScopedEmptyState() {
        openSearch(
            SearchInput(" ALBUM: blue ", SearchScope.ARTISTS),
            SearchResults(artists = listOf(ArtistSummary("artist", "Blue artist", null, null, null))),
        )
        searchChip(R.string.library_albums).assertIsSelected()
        val message = compose.activity.getString(R.string.browse_no_album_results_body, "blue", server.name)
        compose.onNodeWithText(message).assertIsDisplayed()
        compose.onNodeWithText("Blue artist").assertDoesNotExist()
        searchChip(R.string.browse_artists).performClick().assertIsSelected()
        compose.onNodeWithText(message).assertDoesNotExist()
        compose.onNodeWithText("Blue artist").assertIsDisplayed()
    }

    @Test
    fun barePrefixShowsHistoryAndAppliesToTheSelectedRecentSearch() {
        openSearch(SearchInput("SONG:  ", SearchScope.ARTISTS), SearchResults(), listOf("blue"))
        searchChip(R.string.browse_songs).assertIsSelected()
        compose.onNodeWithText(label(R.string.browse_recent_searches)).assertIsDisplayed()
        compose.onNodeWithText("blue").performClick()
        searchChip(R.string.browse_songs).assertIsSelected()
        val message = compose.activity.getString(R.string.browse_no_song_results_body, "blue", server.name)
        compose.onNodeWithText(message).assertIsDisplayed()
    }

    @Test
    fun compactScrollbarExposesOneLocalizedNodeAndNavigatesHiddenLabels() {
        val labels = listOf("#", "あ", "か") + ('A'..'Z').map(Char::toString) + "…"
        val targets = mutableListOf<Int>()
        compose.setContent {
            SakiAndroidTheme {
                Box(Modifier.height(96.dp)) {
                    AlphabetFastScrollOverlay(labels, onScrollTo = { targets.add(it) })
                }
            }
        }
        val bar = compose.onNodeWithContentDescription(label(R.string.browse_alphabet_scroll_bar))
        val previous = label(R.string.browse_fast_scroll_previous_section)
        val next = label(R.string.browse_fast_scroll_next_section)
        bar.assertIsDisplayed().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "#"))
        compose.onNodeWithText("あ").assertDoesNotExist()
        compose.onNodeWithText("·").assertDoesNotExist()
        compose.onNodeWithText("…").assertDoesNotExist()

        fun navigate(action: String, expected: Boolean, current: String) {
            val actions = bar.fetchSemanticsNode().config[SemanticsActions.CustomActions]
            assertEquals(listOf(previous, next), actions.map { it.label })
            compose.runOnIdle { assertEquals(expected, actions.single { it.label == action }.action()) }
            bar.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, current))
        }
        navigate(previous, false, "#")
        navigate(next, true, "あ")
        navigate(next, true, "か")
        navigate(previous, true, "あ")
        compose.runOnIdle { assertEquals(listOf(1, 2, 1), targets) }
    }

    private fun openPlayer(
        queue: List<PlaybackQueueItem> = listOf(track),
        onRemoveQueueItem: (QueueOccurrence) -> Unit = {},
    ) {
        val progress = MutableStateFlow(PlaybackProgressState())
        var visible by mutableStateOf(true)
        var playback by mutableStateOf(PlaybackSessionState(currentItem = track, currentIndex = 0, queue = queue))
        compose.setContent {
            SakiAndroidTheme {
                Box(Modifier.requiredSize(360.dp, 720.dp)) {
                    Box(Modifier.obscuredByOverlay(visible)) { Text("Browse content") }
                    NowPlayingOverlay(
                        visible = visible, playbackState = playback, playbackProgressFlow = progress, track = track,
                        onDismiss = { visible = false }, canOpenArtist = { true }, onOpenArtist = {}, onOpenAlbum = {},
                        onPlayPause = {}, onSkipToNext = {}, onSkipToPrevious = {}, onSeekTo = {},
                        onCycleRepeatMode = { playback = playback.copy(repeatMode = playback.repeatMode.next()) },
                        onToggleShuffle = {}, onSkipToQueueItem = {}, onRemoveQueueItem = onRemoveQueueItem, currentServer = null,
                        useDynamicArtworkColors = false,
                    )
                    Text("Undo action")
                }
            }
        }
    }

    @Test
    fun repeatAnnouncesThreeStatesAndPortraitControlsHaveFullTargets() {
        openPlayer()
        val repeat = compose.onNodeWithContentDescription(label(R.string.player_repeat))
        repeat.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        for (mode in listOf(R.string.player_repeat_off, R.string.player_repeat_all, R.string.player_repeat_one)) {
            repeat.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, label(mode))).performClick()
        }
        compose.onNodeWithContentDescription(label(R.string.player_show_queue))
            .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        compose.onNodeWithText("A").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription(label(R.string.player_lyrics)).assertDoesNotExist()
        compose.onNodeWithContentDescription(track.title).assertDoesNotExist()
    }

    @Test
    fun queueRemoveIconTargetsOnlyTheNonCurrentOccurrence() {
        val next = track.copy(mediaId = "next", songId = "next", title = "Next song")
        var removed: QueueOccurrence? = null
        openPlayer(queue = listOf(track, next)) { removed = it }
        compose.onNodeWithContentDescription(label(R.string.player_show_queue)).performClick()
        compose.onNodeWithContentDescription(label(R.string.common_remove))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
            .performClick()
        compose.runOnIdle { assertEquals(1, removed?.playerIndex) }
    }

    @Test
    fun queueAndPlayerHideOnlyCoveredLayersAndRestoreThemOnDismissal() {
        openPlayer()
        val player = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, label(R.string.player_now_playing))
        val queue = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, label(R.string.player_queue))
        val group = SemanticsMatcher.expectValue(SemanticsProperties.IsTraversalGroup, true)
        compose.onNode(player).assert(group)
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility)).assertExists()
        compose.onNodeWithText("Browse content").assertDoesNotExist()
        compose.onNodeWithContentDescription(label(R.string.player_show_queue)).performClick()
        compose.onNode(queue).assert(group)
        compose.onNodeWithContentDescription(label(R.string.player_repeat)).assertDoesNotExist()
        compose.onNodeWithText("Undo action").assertExists()
        compose.onNodeWithText(track.title).assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, label(R.string.player_now_playing)))
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).performSemanticsAction(SemanticsActions.Dismiss)
        compose.onNode(queue).assertDoesNotExist()
        compose.onNodeWithContentDescription(label(R.string.player_repeat)).assertExists()
        compose.onNode(player).performSemanticsAction(SemanticsActions.Dismiss)
        compose.onNodeWithText("Browse content").assertExists()
    }

    @Test
    fun sakiAppLayersKeepSnackbarAccessibleWhileHidingCoveredScreens() {
        val progress = MutableStateFlow(PlaybackProgressState())
        val playback = PlaybackSessionState(currentItem = track, currentIndex = 0, queue = listOf(track))
        var showSettings by mutableStateOf(false)
        var searchActive by mutableStateOf(false)
        var showPlayer by mutableStateOf(false)
        var showServerManager by mutableStateOf(false)
        compose.setContent {
            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                snackbarHostState.showSnackbar(
                    message = "Removed from queue",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Indefinite,
                )
            }
            SakiAndroidTheme {
                val layout = ShellLayout(showSettings, searchActive, capsuleHeight = 72.dp)
                SakiAppLayers(
                    isAppReady = true,
                    showNowPlaying = showPlayer,
                    showServerManager = showServerManager,
                    snackbarHostState = snackbarHostState,
                    capsuleOverlayPadding = layout.capsuleOverlayPadding,
                    modifier = Modifier.requiredSize(360.dp, 720.dp),
                    shell = {
                        ShellPages(
                            layout = layout,
                            browse = { Text(if (searchActive) "Search content" else "Browse content") },
                            settings = { Text("Settings content") },
                            capsule = { Text("Mini player") },
                        )
                    },
                    player = {
                        NowPlayingOverlay(
                            visible = showPlayer,
                            playbackState = playback,
                            playbackProgressFlow = progress,
                            track = track,
                            onDismiss = { showPlayer = false },
                            canOpenArtist = { true },
                            onOpenArtist = {},
                            onOpenAlbum = {},
                            onPlayPause = {},
                            onSkipToNext = {},
                            onSkipToPrevious = {},
                            onSeekTo = {},
                            onCycleRepeatMode = {},
                            onToggleShuffle = {},
                            onSkipToQueueItem = {},
                            onRemoveQueueItem = {},
                            currentServer = null,
                            useDynamicArtworkColors = false,
                        )
                    },
                    serverManager = { Text("Server manager content") },
                )
            }
        }
        compose.onNodeWithText("Browse content").assertExists()
        compose.onNodeWithText("Mini player").assertExists()
        compose.runOnIdle { searchActive = true }
        compose.onNodeWithText("Search content").assertExists()
        compose.onNodeWithText("Mini player").assertDoesNotExist()
        compose.onNodeWithText("Undo").assertExists()
        compose.runOnIdle { searchActive = false }
        compose.onNodeWithText("Mini player").assertExists()
        compose.runOnIdle { showSettings = true }
        compose.onNodeWithText("Browse content").assertDoesNotExist()
        compose.onNodeWithText("Mini player").assertDoesNotExist()
        compose.onNodeWithText("Settings content").assertExists()
        compose.onNodeWithText("Undo").assertExists()
        compose.runOnIdle { showPlayer = true }
        compose.onNodeWithText("Settings content").assertDoesNotExist()
        compose.onNodeWithText("Undo").assertExists()
        compose.runOnIdle { showServerManager = true }
        compose.onNodeWithContentDescription(label(R.string.player_repeat)).assertDoesNotExist()
        compose.onNodeWithText("Server manager content").assertExists()
        compose.onNodeWithText("Undo").assertExists()
        compose.runOnIdle {
            showServerManager = false
            showPlayer = false
            showSettings = false
        }
        compose.onNodeWithText("Browse content").assertExists()
        compose.onNodeWithText("Mini player").assertExists()
    }

    @Test
    fun lastBrowseRowStaysAboveRestoredCapsuleAfterSettingsAndSearch() {
        val browse = ShellLayout(showSettings = false, isSearchActive = false, capsuleHeight = 72.dp)
        var layout by mutableStateOf(browse)
        compose.setContent {
            SakiAndroidTheme {
                Box(Modifier.requiredSize(300.dp, 320.dp)) {
                    ShellPages(
                        layout = layout,
                        browse = { bottomPadding ->
                            LazyColumn(contentPadding = bottomContentPadding(bottomPadding)) {
                                items(100) { index -> Text("Row $index", Modifier.height(48.dp)) }
                            }
                            if (layout.isSearchActive) Text("Search")
                        },
                        settings = { Text("Settings") },
                        capsule = { Text("Mini player", Modifier.align(Alignment.BottomCenter).height(browse.capsuleHeight)) },
                    )
                }
            }
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(99)
        val lastRow = compose.onNodeWithText("Row 99")
        val original = lastRow.assertIsDisplayed().getBoundsInRoot()
        val capsule = compose.onNodeWithText("Mini player")
        for (overlay in listOf(browse.copy(showSettings = true), browse.copy(isSearchActive = true))) {
            compose.runOnIdle { layout = overlay }
            capsule.assertDoesNotExist()
            compose.runOnIdle { layout = browse }
            val restored = lastRow.assertIsDisplayed().getBoundsInRoot()
            assertEquals(original, restored)
            assertTrue(restored.bottom <= capsule.assertIsDisplayed().getBoundsInRoot().top)
        }
    }

    @Test
    fun albumRowsAreLazyAndDiscBreaksPreservePlaybackIndices() {
        val album = Album(
            id = "album", name = "Album", artist = null, artistId = null, coverArtId = null, songCount = songs.size,
            durationSeconds = null, year = null, genre = null, created = null, songs = songs,
        )
        var played = -1
        var actionSongId: String? = null
        compose.setContent {
            SakiAndroidTheme {
                Box(Modifier.width(360.dp)) {
                    AlbumDetailScreen(
                        server = server, album = album, cachedSongsBySongId = emptyMap(), streamCachedSongIds = emptySet(),
                        downloadingSongIds = emptySet(), isLoading = false, error = null,
                        onPlaySongs = { queue, index ->
                            assertSame(songs, queue)
                            played = index
                        },
                        onShowActions = { song -> actionSongId = song.id },
                    )
                }
            }
        }
        compose.onNodeWithText("Song 50").assertDoesNotExist()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(51)
        compose.onNodeWithText(compose.activity.getString(R.string.library_disc_header, 2)).assertExists()
        compose.onNodeWithText("Song 50").performClick()
        assertEquals(50, played)
        compose.onNodeWithText("Song 50").performTouchInput { longClick() }
        assertNotNull(actionSongId)
    }

    @Test
    fun compactLandscapeKeepsMetadataLinksAtLeast48dp() {
        val multiArtistTrack = track.copy(
            artists = listOf(ArtistRef("a1", "Alpha"), ArtistRef("a2", "Beta")),
            album = "Record",
            albumId = "al1",
        )
        val progress = MutableStateFlow(PlaybackProgressState())
        val playback = PlaybackSessionState(
            currentItem = multiArtistTrack,
            currentIndex = 0,
            queue = listOf(multiArtistTrack),
        )
        compose.setContent {
            SakiAndroidTheme {
                Box(Modifier.requiredSize(480.dp, 320.dp)) {
                    NowPlayingOverlay(
                        visible = true,
                        playbackState = playback,
                        playbackProgressFlow = progress,
                        track = multiArtistTrack,
                        onDismiss = {},
                        canOpenArtist = { true },
                        onOpenArtist = {},
                        onOpenAlbum = {},
                        onPlayPause = {},
                        onSkipToNext = {},
                        onSkipToPrevious = {},
                        onSeekTo = {},
                        onCycleRepeatMode = {},
                        onToggleShuffle = {},
                        onSkipToQueueItem = {},
                        onRemoveQueueItem = {},
                        currentServer = null,
                        useDynamicArtworkColors = false,
                    )
                }
            }
        }
        for (linkText in listOf("Alpha", "Beta", "Record")) {
            compose.onNodeWithText(linkText)
                .assertWidthIsAtLeast(48.dp)
                .assertHeightIsAtLeast(48.dp)
        }
    }

    @Test
    @SdkSuppress(minSdkVersion = 26)
    fun albumFeedFocusClearsBothFadesAndRestoresThemInLtrAndRtl() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        lateinit var focusManager: FocusManager
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                focusManager = LocalFocusManager.current
                val state = rememberLazyListState(initialFirstVisibleItemIndex = 1)
                LazyRow(
                    state = state,
                    modifier = Modifier.width(96.dp).background(Color.Black).albumFeedFadingEdge(state, 18.dp),
                ) {
                    items(3) { index ->
                        Box(Modifier.size(96.dp, 48.dp).background(Color.White).testTag("chip-$index").focusable())
                    }
                }
            }
        }
        fun assertEdges(faded: Boolean) {
            val pixels = compose.onNode(hasScrollToIndexAction()).captureToImage().toPixelMap()
            for (edge in listOf(1, pixels.width - 2)) {
                assertEquals("$direction edge $edge", faded, pixels[edge, pixels.height / 2].red < 0.5f)
            }
        }
        for (layout in listOf(LayoutDirection.Ltr, LayoutDirection.Rtl)) {
            compose.runOnIdle { direction = layout }
            assertEdges(faded = true)
            compose.onNodeWithTag("chip-1").performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()
            assertEdges(faded = false)
            compose.runOnIdle { focusManager.clearFocus() }
            assertEdges(faded = true)
        }
    }

    @Test
    fun blankArtistWithoutAlbumCountHasALocalizedClickableName() {
        val artist = ArtistSummary("artist", "  ", null, null, null)
        var opened: String? = null
        compose.setContent {
            SakiAndroidTheme { ArtistRow(artist) { opened = it } }
        }
        compose.onNodeWithText(label(R.string.library_unknown_artist)).assertHasClickAction().performClick()
        assertEquals(artist.id, opened)
        compose.onNodeWithText("?").assertDoesNotExist()
    }

    @Test
    fun narrowPlaylistKeepsHeroActionsReachableAndPlaysDuplicateOccurrencesByIndex() {
        val playlist = Playlist(
            id = "playlist", name = "Mix", owner = null, isPublic = null, songCount = 2, durationSeconds = 60,
            coverArtId = null, created = null, changed = null, songs = listOf(songs.first(), songs.first().copy(title = "Encore")),
        )
        var played = -1
        compose.setContent {
            SakiAndroidTheme {
                Box(Modifier.width(192.dp)) {
                    PlaylistDetailScreen(
                        server = server, playlist = playlist, cachedSongsBySongId = emptyMap(),
                        streamCachedSongIds = emptySet(), downloadingSongIds = emptySet(),
                        isLoading = false, error = null, onShowActions = {},
                        onPlaySongs = { queue, index ->
                            assertSame(playlist.songs, queue)
                            played = index
                        },
                    )
                }
            }
        }
        for (action in listOf(
            R.string.library_play_playlist, R.string.library_shuffle_play,
            R.string.library_playlist_download_action, R.string.library_stream_cache_action,
        )) {
            compose.onNodeWithContentDescription(label(action)).performScrollTo()
                .assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        compose.onNodeWithText("Encore").performClick()
        assertEquals(1, played)
    }

    @Test
    fun wideArtistHeaderLabelsBothPlaybackActions() {
        compose.setContent {
            SakiAndroidTheme {
                Box(Modifier.requiredSize(720.dp, 800.dp)) {
                    ArtistDetailScreen(
                        server = server, artist = Artist("artist", "Artist", null, null, null, emptyList()),
                        songs = songs, songsAreTopSongs = true, cachedSongsBySongId = emptyMap(),
                        streamCachedSongIds = emptySet(), downloadingSongIds = emptySet(),
                        isLoading = false, error = null, onOpenAlbum = {}, onPlaySongs = { _, _ -> }, onShowActions = {},
                    )
                }
            }
        }
        for (action in listOf(R.string.library_play, R.string.library_shuffle_play)) {
            compose.onNodeWithText(label(action)).assertHasClickAction().assertIsEnabled()
        }
    }

    @Test
    fun artistExpansionKeepsTheFooterLazyAndPlaysFromTheFullList() {
        val artist = Artist("artist", "Artist", null, null, null, emptyList())
        var played = -1
        compose.setContent {
            SakiAndroidTheme {
                Box(Modifier.width(360.dp)) {
                    ArtistDetailScreen(
                        server = server, artist = artist, songs = songs, songsAreTopSongs = true,
                        cachedSongsBySongId = emptyMap(), streamCachedSongIds = emptySet(), downloadingSongIds = emptySet(),
                        isLoading = false, error = null, onOpenAlbum = {},
                        onPlaySongs = { queue, index ->
                            assertSame(songs, queue)
                            played = index
                        },
                        onShowActions = {},
                    )
                }
            }
        }
        for (action in listOf(R.string.library_play, R.string.library_shuffle_play)) {
            compose.onNodeWithContentDescription(label(action))
                .assertIsEnabled().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        compose.onNodeWithContentDescription(label(R.string.library_play)).performClick()
        assertEquals(0, played)
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(7)
        compose.onNodeWithText("Song 4").performClick()
        assertEquals(4, played)
        compose.onNodeWithText("Song 5").assertDoesNotExist()
        compose.onNodeWithText(compose.activity.getString(R.string.library_show_all_songs, songs.size)).performClick()
        compose.onNodeWithText("Song 99").assertDoesNotExist()
        list.performScrollToIndex(102)
        compose.onNodeWithText("Song 99").performClick()
        assertEquals(99, played)
        compose.onNodeWithText(label(R.string.library_show_less)).performClick()
        compose.onNodeWithText("Song 99").assertDoesNotExist()
    }

    @Test
    fun lyricsToggleAndOverlayStayStableAcrossTrackLoadingTransitions() {
        val progress = MutableStateFlow(PlaybackProgressState(positionMs = 0L))
        val trackA = track.copy(mediaId = "track-a", songId = "track-a", title = "Track A", serverId = 1L)
        val trackB = track.copy(mediaId = "track-b", songId = "track-b", title = "Track B", serverId = 1L)
        val trackC = track.copy(mediaId = "track-c", songId = "track-c", title = "Track C", serverId = 1L)
        val trackD = track.copy(mediaId = "track-d", songId = "track-d", title = "Track D", serverId = 1L)
        val lyricsA = SongLyrics(synced = true, lines = listOf(LyricLine(0L, "Line from A")))
        val lyricsB = SongLyrics(synced = true, lines = listOf(LyricLine(0L, "Line from B")))
        val queue = listOf(trackA, trackB, trackC, trackD)

        var currentIndex by mutableStateOf(0)
        var currentLyrics by mutableStateOf<SongLyrics?>(lyricsA)
        var isLyricsLoading by mutableStateOf(false)

        compose.setContent {
            SakiAndroidTheme {
                Box(Modifier.requiredSize(360.dp, 720.dp)) {
                    val currentTrack = queue[currentIndex]
                    NowPlayingOverlay(
                        visible = true,
                        playbackState = PlaybackSessionState(
                            currentItem = currentTrack,
                            currentIndex = currentIndex,
                            queue = queue,
                        ),
                        playbackProgressFlow = progress,
                        track = currentTrack,
                        onDismiss = {},
                        canOpenArtist = { true },
                        onOpenArtist = {},
                        onOpenAlbum = {},
                        onPlayPause = {},
                        onSkipToNext = {},
                        onSkipToPrevious = {},
                        onSeekTo = {},
                        onCycleRepeatMode = {},
                        onToggleShuffle = {},
                        onSkipToQueueItem = {},
                        onRemoveQueueItem = {},
                        currentServer = null,
                        lyrics = currentLyrics,
                        isLyricsLoading = isLyricsLoading,
                        useDynamicArtworkColors = false,
                    )
                }
            }
        }

        val lyricsButton = label(R.string.player_lyrics)
        val unavailableButton = label(R.string.player_lyrics_unavailable)
        val closeButton = label(R.string.player_close_lyrics)
        val lyricsSwitch = hasContentDescription(lyricsButton) and
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)

        // Open lyrics on Track A
        compose.onNode(lyricsSwitch).assertIsEnabled().performClick()
        compose.onNodeWithText("Line from A").assertIsDisplayed()
        compose.onNodeWithContentDescription(closeButton).assertIsDisplayed()

        // Track A -> Track B (loading): toggle stays enabled, overlay stays open, stale A line is cleared
        compose.runOnIdle {
            currentIndex = 1
            currentLyrics = null
            isLyricsLoading = true
        }
        compose.onNode(lyricsSwitch).assertIsEnabled()
        compose.onNodeWithContentDescription(unavailableButton).assertDoesNotExist()
        compose.onNodeWithContentDescription(closeButton).assertIsDisplayed()
        compose.onNodeWithText("Line from A").assertDoesNotExist()

        // Track B resolves with lyrics
        compose.runOnIdle {
            currentLyrics = lyricsB
            isLyricsLoading = false
        }
        compose.onNode(lyricsSwitch).assertIsEnabled()
        compose.onNodeWithText("Line from B").assertIsDisplayed()

        // Track B -> Track C (loading): overlay stays open while fetching
        compose.runOnIdle {
            currentIndex = 2
            currentLyrics = null
            isLyricsLoading = true
        }
        compose.onNode(lyricsSwitch).assertIsEnabled()
        compose.onNodeWithContentDescription(closeButton).assertIsDisplayed()
        compose.onNodeWithText("Line from B").assertDoesNotExist()

        // Track C resolves without lyrics: button disables and overlay collapses
        compose.runOnIdle {
            currentLyrics = null
            isLyricsLoading = false
        }
        compose.onNodeWithContentDescription(unavailableButton).assertIsNotEnabled()
        compose.onNodeWithContentDescription(closeButton).assertDoesNotExist()

        // Track C -> Track D (loading after unavailable): button stays disabled (no flicker to enabled)
        compose.runOnIdle {
            currentIndex = 3
            currentLyrics = null
            isLyricsLoading = true
        }
        compose.onNodeWithContentDescription(unavailableButton).assertIsNotEnabled()
        compose.onNode(lyricsSwitch).assertDoesNotExist()
        compose.onNodeWithContentDescription(closeButton).assertDoesNotExist()
    }

    @Test
    fun artistRowHidesLeadingAvatarWhenShowImageIsDisabled() {
        val artist = org.hdhmc.saki.domain.model.ArtistSummary(
            id = "a1",
            name = "2 Mello",
            albumCount = 1,
            coverArtId = null,
            artistImageUrl = null,
        )
        var showImage by mutableStateOf(true)
        var openedId: String? = null
        compose.setContent {
            SakiAndroidTheme {
                Box(Modifier.width(360.dp)) {
                    ArtistRow(
                        artist = artist,
                        onOpenArtist = { openedId = it },
                        showImage = showImage,
                    )
                }
            }
        }
        val titleWithImage = compose.onNodeWithText("2 Mello", useUnmergedTree = true).getBoundsInRoot()
        compose.runOnIdle { showImage = false }
        val titleWithoutImage = compose.onNodeWithText("2 Mello", useUnmergedTree = true).getBoundsInRoot()
        assertTrue(titleWithoutImage.left < titleWithImage.left)
        compose.onNodeWithText("2 Mello").performClick()
        assertEquals("a1", openedId)
    }
}
