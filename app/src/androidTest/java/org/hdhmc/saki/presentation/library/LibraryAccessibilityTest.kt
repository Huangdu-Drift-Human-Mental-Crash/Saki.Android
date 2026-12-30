package org.hdhmc.saki.presentation.library

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.MutableStateFlow
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.Album
import org.hdhmc.saki.domain.model.Artist
import org.hdhmc.saki.domain.model.ArtistRef
import org.hdhmc.saki.domain.model.LyricLine
import org.hdhmc.saki.domain.model.PlaybackProgressState
import org.hdhmc.saki.domain.model.PlaybackQueueItem
import org.hdhmc.saki.domain.model.PlaybackSessionState
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.SongLyrics
import org.hdhmc.saki.presentation.SakiAppLayers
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

    private fun openPlayer() {
        val progress = MutableStateFlow(PlaybackProgressState())
        var visible by mutableStateOf(true)
        var playback by mutableStateOf(PlaybackSessionState(currentItem = track, currentIndex = 0, queue = listOf(track)))
        compose.setContent {
            SakiAndroidTheme {
                Box(Modifier.requiredSize(360.dp, 720.dp)) {
                    Box(Modifier.obscuredByOverlay(visible)) { Text("Browse content") }
                    NowPlayingOverlay(
                        visible = visible, playbackState = playback, playbackProgressFlow = progress, track = track,
                        onDismiss = { visible = false }, canOpenArtist = { true }, onOpenArtist = {}, onOpenAlbum = {},
                        onPlayPause = {}, onSkipToNext = {}, onSkipToPrevious = {}, onSeekTo = {},
                        onCycleRepeatMode = { playback = playback.copy(repeatMode = playback.repeatMode.next()) },
                        onToggleShuffle = {}, onSkipToQueueItem = {}, onRemoveQueueItem = {}, currentServer = null,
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
}
