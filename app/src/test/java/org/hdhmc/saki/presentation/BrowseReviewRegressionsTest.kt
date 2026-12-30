package org.hdhmc.saki.presentation

import androidx.activity.BackEventCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.Album
import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.AppPreferences
import org.hdhmc.saki.domain.model.Artist
import org.hdhmc.saki.domain.model.ArtistSection
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.LibraryIndexes
import org.hdhmc.saki.domain.model.PlaybackQueueItem
import org.hdhmc.saki.domain.model.PlaybackSessionState
import org.hdhmc.saki.domain.model.Playlist
import org.hdhmc.saki.domain.model.PlaylistSummary
import org.hdhmc.saki.domain.model.Song
import org.hdhmc.saki.domain.model.SongFeedType
import org.hdhmc.saki.presentation.library.AlbumDetailState
import org.hdhmc.saki.presentation.library.ArtistDetailState
import org.hdhmc.saki.presentation.library.AutoPaginationAction
import org.hdhmc.saki.presentation.library.BrowseNavRoute
import org.hdhmc.saki.presentation.library.PlaylistDetailState
import org.hdhmc.saki.presentation.library.buildOfflineAwarePlaybackQueue
import org.hdhmc.saki.presentation.library.onLoadFailure
import org.hdhmc.saki.presentation.library.onOfflineDegraded
import org.hdhmc.saki.presentation.library.pushBrowseRoute
import org.hdhmc.saki.presentation.library.resolveAutoPaginationAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrowseReviewRegressionsTest {
    @Test
    fun `cross-detail navigation back preserves underlying album and stacked detail routes`() {
        val albumA = sampleAlbum(id = "album-a", name = "Album A", songs = listOf(sampleSong("s1")))
        val albumB = sampleAlbum(id = "album-b", name = "Album B", songs = listOf(sampleSong("s2")))
        val artistX = sampleArtist(id = "artist-x", name = "Artist X")

        val stateWithAlbumB = SakiAppUiState(
            browseStack = listOf(BrowseNavRoute.Root)
                .pushBrowseRoute(BrowseNavRoute.AlbumDetail("album-a"))
                .pushBrowseRoute(BrowseNavRoute.ArtistDetail("artist-x"))
                .pushBrowseRoute(BrowseNavRoute.AlbumDetail("album-b")),
            albumDetails = mapOf(
                "album-a" to AlbumDetailState(album = albumA, hasLoadedDetail = true),
                "album-b" to AlbumDetailState(album = albumB, hasLoadedDetail = true),
            ),
            artistDetails = mapOf(
                "artist-x" to ArtistDetailState(artist = artistX, hasLoadedDetail = true),
            ),
        )

        val (afterPopB, poppedB) = stateWithAlbumB.withPoppedBrowseRoute()
        assertEquals(BrowseNavRoute.AlbumDetail("album-b"), poppedB)
        assertEquals(BrowseNavRoute.ArtistDetail("artist-x"), afterPopB.browseStack.last())
        assertEquals(albumA, afterPopB.albumDetailState("album-a").album)
        assertEquals(artistX, afterPopB.artistDetailState("artist-x").artist)
        assertNull(afterPopB.albumDetailState("album-b").album)

        val (afterPopArtist, poppedArtist) = afterPopB.withPoppedBrowseRoute()
        assertEquals(BrowseNavRoute.ArtistDetail("artist-x"), poppedArtist)
        assertEquals(BrowseNavRoute.AlbumDetail("album-a"), afterPopArtist.browseStack.last())
        assertEquals(albumA, afterPopArtist.albumDetailState("album-a").album)
        assertNull(afterPopArtist.artistDetailState("artist-x").artist)
    }

    @Test
    fun `pop preserves detail state when duplicate route still exists lower on stack`() {
        val artistX = sampleArtist(id = "artist-x", name = "Artist X")
        val albumA = sampleAlbum(id = "album-a", name = "Album A")
        val state = SakiAppUiState(
            browseStack = listOf(
                BrowseNavRoute.Root,
                BrowseNavRoute.ArtistDetail("artist-x"),
                BrowseNavRoute.AlbumDetail("album-a"),
                BrowseNavRoute.ArtistDetail("artist-x"),
            ),
            artistDetails = mapOf("artist-x" to ArtistDetailState(artist = artistX, hasLoadedDetail = true)),
            albumDetails = mapOf("album-a" to AlbumDetailState(album = albumA, hasLoadedDetail = true)),
        )

        val (afterPopTopArtist, _) = state.withPoppedBrowseRoute()
        assertEquals(artistX, afterPopTopArtist.artistDetailState("artist-x").artist)
        assertEquals(albumA, afterPopTopArtist.albumDetailState("album-a").album)
    }

    @Test
    fun `summary-only detail failure exposes Retry error while cached detail failure keeps data and emits snackbar`() {
        val networkError = UiText.resource(R.string.error_load_album_details)
        val offlineError = UiText.resource(R.string.error_cached_detail_unavailable)

        val summaryOnlyAlbum = AlbumDetailState(
            album = sampleAlbum(id = "a1", name = "Summary Only", songs = emptyList()),
            isLoading = true,
            hasLoadedDetail = false,
        )
        val (summaryFailed, summarySnackbar) = summaryOnlyAlbum.onLoadFailure(
            hasCachedDetail = false,
            errorText = networkError,
        )
        assertFalse(summarySnackbar)
        assertFalse(summaryFailed.isLoading)
        assertEquals(networkError, summaryFailed.error)
        assertNotNull(summaryFailed.album)

        val noFallbackAlbum = AlbumDetailState(album = null, isLoading = true, hasLoadedDetail = false)
        val offlineNoCache = noFallbackAlbum.onOfflineDegraded(
            hasCachedDetail = false,
            unavailableError = offlineError,
        )
        assertFalse(offlineNoCache.isLoading)
        assertEquals(offlineError, offlineNoCache.error)

        val loadedAlbum = AlbumDetailState(
            album = sampleAlbum(id = "a1", name = "Loaded", songs = listOf(sampleSong("s1"))),
            isLoading = true,
            hasLoadedDetail = true,
        )
        val (refreshFailed, refreshSnackbar) = loadedAlbum.onLoadFailure(
            hasCachedDetail = true,
            errorText = networkError,
        )
        assertTrue(refreshSnackbar)
        assertFalse(refreshFailed.isLoading)
        assertNull(refreshFailed.error)

        val summaryArtist = ArtistDetailState(
            artist = sampleArtist(id = "ar1", name = "Artist Summary"),
            isLoading = true,
            hasLoadedDetail = false,
        )
        val (artistFailed, artistSnackbar) = summaryArtist.onLoadFailure(
            hasCachedDetail = false,
            errorText = UiText.resource(R.string.error_load_artist_details),
        )
        assertFalse(artistSnackbar)
        assertFalse(artistFailed.isLoading)
        assertNotNull(artistFailed.error)

        val summaryPlaylist = PlaylistDetailState(
            playlist = samplePlaylist(id = "p1", name = "Playlist Summary"),
            isLoading = true,
            hasLoadedDetail = false,
        )
        val (playlistFailed, playlistSnackbar) = summaryPlaylist.onLoadFailure(
            hasCachedDetail = false,
            errorText = UiText.resource(R.string.error_load_playlist),
        )
        assertFalse(playlistSnackbar)
        assertFalse(playlistFailed.isLoading)
        assertNotNull(playlistFailed.error)
    }

    @Test
    fun `search coordinator cancels debounced typing on immediate submit and clears in-flight requests`() = runTest {
        val gates = mutableListOf<CompletableDeferred<String>>()
        val started = mutableListOf<SearchRequest>()
        val cancelled = mutableListOf<Long>()
        var visibleResult: String? = null
        var visibleError: String? = null
        var coordinator: BrowseSearchCoordinator? = null

        coordinator = BrowseSearchCoordinator(scope = backgroundScope, debounceMs = 350L) { request ->
            val gate = CompletableDeferred<String>()
            gates += gate
            started += request
            try {
                val result = gate.await()
                if (coordinator!!.isCurrent(request.requestId)) {
                    visibleResult = result
                    visibleError = null
                }
            } catch (e: CancellationException) {
                cancelled += request.requestId
                throw e
            } catch (e: Throwable) {
                if (coordinator!!.isCurrent(request.requestId)) {
                    visibleError = e.message
                }
            }
        }
        // Ensure collector coroutine subscribes to MutableSharedFlow before emitting typing requests.
        runCurrent()

        // Baseline: typing alone executes once the 350ms debounce elapses.
        val typingOnlyId = coordinator.submitTyping(SearchQuery("bill"))!!
        advanceTimeBy(349L)
        runCurrent()
        assertEquals(0, started.size)
        advanceTimeBy(1L)
        runCurrent()
        assertEquals(1, started.size)
        assertEquals(typingOnlyId, started.single().requestId)
        gates.single().complete("bill-result")
        runCurrent()
        assertEquals("bill-result", visibleResult)

        // Typing followed within 350ms by IME Search cancels debounce and runs only submit.
        started.clear()
        gates.clear()
        coordinator.submitTyping(SearchQuery("miles"))
        advanceTimeBy(100L)
        val submitId = coordinator.submitImmediate(SearchQuery("miles"))
        runCurrent()
        advanceTimeBy(400L)
        runCurrent()
        assertEquals(1, started.size)
        assertEquals(submitId, started.single().requestId)
        gates.single().complete("miles-result")
        runCurrent()
        assertEquals("miles-result", visibleResult)
        assertNull(visibleError)

        // Immediate clear cancels and invalidates an active search.
        gates.clear()
        started.clear()
        cancelled.clear()
        val staleRetryId = coordinator.submitImmediate(SearchQuery("coltrane"))
        runCurrent()
        assertEquals(1, started.size)
        val clearId = coordinator.clear()
        runCurrent()
        assertFalse(coordinator.isCurrent(staleRetryId))
        assertTrue(coordinator.isCurrent(clearId))
        assertTrue(staleRetryId in cancelled)
        assertEquals(SearchQuery(""), started.last().query)
    }

    @Test
    fun `search coordinator generation check blocks late non-cancellable completion and error`() = runTest {
        val gates = mutableListOf<CompletableDeferred<String>>()
        val started = mutableListOf<SearchRequest>()
        val handlerInvocations = mutableListOf<Pair<Long, Boolean>>()
        var visibleResult: String? = null
        var visibleError: String? = null
        var coordinator: BrowseSearchCoordinator? = null

        coordinator = BrowseSearchCoordinator(scope = backgroundScope, debounceMs = 350L) { request ->
            val gate = CompletableDeferred<String>()
            gates += gate
            started += request
            // Simulate non-cancellable underlying work finishing out-of-band after collectLatest moved on.
            backgroundScope.launch {
                try {
                    val result = gate.await()
                    val isCurrent = coordinator!!.isCurrent(request.requestId)
                    handlerInvocations += request.requestId to isCurrent
                    if (isCurrent) {
                        visibleResult = result
                        visibleError = null
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    val isCurrent = coordinator!!.isCurrent(request.requestId)
                    handlerInvocations += request.requestId to isCurrent
                    if (isCurrent) {
                        visibleError = e.message
                    }
                }
            }
        }
        runCurrent()

        val slowId = coordinator.submitImmediate(SearchQuery("evans"))
        runCurrent()
        assertEquals(1, started.size)
        val slowGate = gates[0]

        val fastRetryId = coordinator.submitImmediate(SearchQuery("evans"))
        runCurrent()
        assertEquals(2, started.size)
        assertFalse(coordinator.isCurrent(slowId))
        assertTrue(coordinator.isCurrent(fastRetryId))

        gates[1].complete("fast-retry-result")
        runCurrent()
        assertEquals("fast-retry-result", visibleResult)
        assertNull(visibleError)

        // Late failure from non-cancellable slow request runs its catch path and is blocked by isCurrent().
        slowGate.completeExceptionally(IllegalStateException("slow-failure"))
        runCurrent()
        assertTrue(handlerInvocations.contains(slowId to false))
        assertEquals("fast-retry-result", visibleResult)
        assertNull(visibleError)

        // Late success after clear() is also blocked by isCurrent().
        gates.clear()
        started.clear()
        val staleRetryId = coordinator.submitImmediate(SearchQuery("coltrane"))
        runCurrent()
        val lateSuccessGate = gates.single()
        coordinator.clear()
        runCurrent()
        lateSuccessGate.complete("stale-coltrane-result")
        runCurrent()
        assertTrue(handlerInvocations.contains(staleRetryId to false))
        assertEquals("fast-retry-result", visibleResult)
    }

    @Test
    fun `server switch resets artists playlists random songs and song feed cleanly`() {
        val serverAIndexes = LibraryIndexes(
            lastModified = 100L,
            ignoredArticles = "The",
            shortcuts = listOf(
                ArtistSummary(
                    id = "ar-a",
                    name = "Artist A",
                    albumCount = 2,
                    coverArtId = null,
                    artistImageUrl = null,
                ),
            ),
            sections = listOf(
                ArtistSection(
                    name = "A",
                    artists = listOf(
                        ArtistSummary(
                            id = "ar-a",
                            name = "Artist A",
                            albumCount = 2,
                            coverArtId = null,
                            artistImageUrl = null,
                        ),
                    ),
                ),
            ),
        )
        val serverAState = SakiAppUiState(
            selectedServerId = 1L,
            browseStack = listOf(BrowseNavRoute.Root, BrowseNavRoute.AlbumDetail("al-a")),
            libraryIndexes = serverAIndexes,
            hasLoadedArtistsFromNetwork = true,
            isArtistsLoading = true,
            artistsError = UiText.dynamic("err-artists"),
            artistDetails = mapOf("ar-a" to ArtistDetailState(artist = sampleArtist("ar-a", "Artist A"))),
            albumFeeds = mapOf(
                AlbumListType.NEWEST to AlbumFeedState(albums = listOf(sampleAlbumSummary("al-a")), offset = 36),
            ),
            albumDetails = mapOf("al-a" to AlbumDetailState(album = sampleAlbum("al-a", "Album A"))),
            playlists = listOf(
                PlaylistSummary(
                    id = "pl-a",
                    name = "Playlist A",
                    owner = "user",
                    isPublic = true,
                    songCount = 5,
                    durationSeconds = 500,
                    coverArtId = null,
                    created = null,
                    changed = null,
                ),
            ),
            isPlaylistsLoading = true,
            playlistsError = UiText.dynamic("err-playlists"),
            playlistDetails = mapOf("pl-a" to PlaylistDetailState(playlist = samplePlaylist("pl-a", "Playlist A"))),
            songs = listOf(sampleSong("s-a")),
            songsOffset = 50,
            hasPreviousSongs = true,
            hasMoreSongs = false,
            hasLoadedSongsFromNetwork = true,
            isSongsLoading = true,
            isSongsLoadingPrevious = true,
            isSongsLoadingMore = true,
            songsError = UiText.dynamic("err-songs"),
            songsLoadPreviousError = UiText.dynamic("err-prev"),
            failedSongsLoadPreviousOffset = 0,
            songsLoadMoreError = UiText.dynamic("err-more"),
            failedSongsLoadMoreOffset = 51,
            selectedSongFeed = SongFeedType.RANDOM,
            randomSongs = listOf(sampleSong("rand-a")),
            isRandomSongsLoading = true,
            randomSongsError = UiText.dynamic("err-rand"),
            streamCachedSongIds = setOf("s-a"),
            streamCachedSongIdsServerId = 1L,
        )

        val resetForServerB = serverAState.resetBrowseStateForServer(serverId = 2L)
        assertEquals(2L, resetForServerB.selectedServerId)
        assertEquals(listOf(BrowseNavRoute.Root), resetForServerB.browseStack)
        assertNull(resetForServerB.libraryIndexes)
        assertFalse(resetForServerB.hasLoadedArtistsFromNetwork)
        assertFalse(resetForServerB.isArtistsLoading)
        assertNull(resetForServerB.artistsError)
        assertTrue(resetForServerB.artistDetails.isEmpty())
        assertTrue(resetForServerB.albums.isEmpty())
        assertTrue(resetForServerB.albumDetails.isEmpty())
        assertTrue(resetForServerB.playlists.isEmpty())
        assertFalse(resetForServerB.isPlaylistsLoading)
        assertNull(resetForServerB.playlistsError)
        assertTrue(resetForServerB.playlistDetails.isEmpty())
        assertTrue(resetForServerB.songs.isEmpty())
        assertEquals(0, resetForServerB.songsOffset)
        assertFalse(resetForServerB.hasPreviousSongs)
        assertTrue(resetForServerB.hasMoreSongs)
        assertFalse(resetForServerB.hasLoadedSongsFromNetwork)
        assertFalse(resetForServerB.isSongsLoading)
        assertFalse(resetForServerB.isSongsLoadingPrevious)
        assertFalse(resetForServerB.isSongsLoadingMore)
        assertNull(resetForServerB.songsError)
        assertNull(resetForServerB.songsLoadPreviousError)
        assertNull(resetForServerB.failedSongsLoadPreviousOffset)
        assertNull(resetForServerB.songsLoadMoreError)
        assertNull(resetForServerB.failedSongsLoadMoreOffset)
        assertEquals(SongFeedType.DEFAULT, resetForServerB.selectedSongFeed)
        assertTrue(resetForServerB.randomSongs.isEmpty())
        assertFalse(resetForServerB.isRandomSongsLoading)
        assertNull(resetForServerB.randomSongsError)
        assertTrue(resetForServerB.streamCachedSongIds.isEmpty())
        assertNull(resetForServerB.streamCachedSongIdsServerId)
    }

    @Test
    fun `sorted album prefetch failure commits partial pages sets failure gate and allows retry`() {
        val page1 = List(2) { sampleAlbumSummary("p1-$it") }
        val page1And2 = page1 + List(2) { sampleAlbumSummary("p2-$it") }
        val errorText = UiText.resource(R.string.error_load_albums)

        val failedPartial = AlbumFeedState(
            albums = page1,
            offset = 240,
            hasMore = true,
            isLoadingMore = true,
        ).withSortedPrefetchFailure(
            partialAlbums = page1And2,
            offset = 480,
            errorText = errorText,
        )

        assertEquals(page1And2, failedPartial.albums)
        assertEquals(480, failedPartial.offset)
        assertTrue(failedPartial.hasMore)
        assertFalse(failedPartial.isLoadingMore)
        assertNull(failedPartial.error)
        assertEquals(errorText, failedPartial.loadMoreError)
        assertEquals(480, failedPartial.failedLoadMoreOffset)
        assertFalse(
            failedPartial.canLoadMoreAlbums(
                type = AlbumListType.ALPHABETICAL_BY_NAME,
                isPrefetchActive = false,
                isRetry = false,
            ),
        )
        assertTrue(
            failedPartial.canLoadMoreAlbums(
                type = AlbumListType.ALPHABETICAL_BY_NAME,
                isPrefetchActive = false,
                isRetry = true,
            ),
        )

        val failedEmpty = AlbumFeedState(isLoadingMore = true).withSortedPrefetchFailure(
            partialAlbums = emptyList(),
            offset = 0,
            errorText = errorText,
        )
        assertEquals(errorText, failedEmpty.error)
        assertNull(failedEmpty.loadMoreError)
        assertNull(failedEmpty.failedLoadMoreOffset)
    }

    @Test
    fun `request lifecycle invalidates stale pagination on refresh and stale responses across server A to B to A`() {
        val lifecycle = BrowseRequestLifecycle()
        val sessionA1 = lifecycle.serverSessionGeneration
        val newestGen1 = lifecycle.advanceAlbumFeed(AlbumListType.NEWEST)
        val alphaGen1 = lifecycle.advanceAlbumFeed(AlbumListType.ALPHABETICAL_BY_NAME)
        val songsGen1 = lifecycle.songsFeedGeneration

        assertTrue(lifecycle.isAlbumFeedCurrent(sessionA1, AlbumListType.NEWEST, newestGen1))
        assertTrue(lifecycle.isSongsFeedCurrent(sessionA1, songsGen1))

        // Refresh NEWEST invalidates NEWEST pagination without breaking ALPHABETICAL_BY_NAME.
        val newestGen2 = lifecycle.advanceAlbumFeed(AlbumListType.NEWEST)
        assertFalse(lifecycle.isAlbumFeedCurrent(sessionA1, AlbumListType.NEWEST, newestGen1))
        assertTrue(lifecycle.isAlbumFeedCurrent(sessionA1, AlbumListType.NEWEST, newestGen2))
        assertTrue(lifecycle.isAlbumFeedCurrent(sessionA1, AlbumListType.ALPHABETICAL_BY_NAME, alphaGen1))

        // Refresh songs invalidates in-flight songs pagination.
        val songsGen2 = lifecycle.advanceSongsFeed()
        assertFalse(lifecycle.isSongsFeedCurrent(sessionA1, songsGen1))
        assertTrue(lifecycle.isSongsFeedCurrent(sessionA1, songsGen2))

        // Switching A -> B -> A must keep old A (sessionA1) requests invalid.
        val sessionB = lifecycle.advanceServerSession()
        assertFalse(lifecycle.isServerSessionCurrent(sessionA1))
        assertTrue(lifecycle.isServerSessionCurrent(sessionB))
        val sessionA2 = lifecycle.advanceServerSession()
        assertTrue(lifecycle.isServerSessionCurrent(sessionA2))
        assertFalse(lifecycle.isServerSessionCurrent(sessionA1))
        assertFalse(lifecycle.isAlbumFeedCurrent(sessionA1, AlbumListType.NEWEST, newestGen2))
        assertFalse(lifecycle.isSongsFeedCurrent(sessionA1, songsGen2))
    }

    @Test
    fun `pagination failure gate blocks repeated auto requests and allows explicit retry or re-entry`() {
        val failedFeed = AlbumFeedState(
            albums = List(36) { sampleAlbumSummary("al-$it") },
            offset = 36,
            hasMore = true,
            isLoading = false,
            isLoadingMore = false,
            loadMoreError = UiText.resource(R.string.error_load_albums),
            failedLoadMoreOffset = 36,
        )
        assertFalse(failedFeed.canLoadMoreAlbums(type = AlbumListType.NEWEST, isRetry = false))
        assertTrue(failedFeed.canLoadMoreAlbums(type = AlbumListType.NEWEST, isRetry = true))
        assertTrue(
            failedFeed.copy(offset = 72).canLoadMoreAlbums(type = AlbumListType.NEWEST, isRetry = false),
        )

        val failedMoreSongs = SakiAppUiState(
            songs = List(50) { sampleSong("s-$it") },
            songsOffset = 100,
            hasMoreSongs = true,
            failedSongsLoadMoreOffset = 150,
        )
        assertFalse(failedMoreSongs.canLoadMoreSongs(isRetry = false))
        assertTrue(failedMoreSongs.canLoadMoreSongs(isRetry = true))

        val failedPrevSongs = SakiAppUiState(
            appPreferences = AppPreferences(songsPageSize = 50),
            songs = List(50) { sampleSong("s-$it") },
            songsOffset = 100,
            hasPreviousSongs = true,
            failedSongsLoadPreviousOffset = 50,
        )
        assertFalse(failedPrevSongs.canLoadPreviousSongs(isRetry = false))
        assertTrue(failedPrevSongs.canLoadPreviousSongs(isRetry = true))

        assertEquals(
            AutoPaginationAction.NONE,
            resolveAutoPaginationAction(canLoad = true, inThreshold = true, wasInThreshold = true, hasError = true),
        )
        assertEquals(
            AutoPaginationAction.RETRY,
            resolveAutoPaginationAction(canLoad = true, inThreshold = true, wasInThreshold = false, hasError = true),
        )
        assertEquals(
            AutoPaginationAction.LOAD,
            resolveAutoPaginationAction(canLoad = true, inThreshold = true, wasInThreshold = true, hasError = false),
        )

        // Simulate full load -> loading -> failed lifecycle while user remains in threshold:
        // must not re-trigger retry after failure until user leaves threshold and re-enters.
        var wasInThreshold = false
        val step1Enter = resolveAutoPaginationAction(
            canLoad = true,
            inThreshold = true,
            wasInThreshold = wasInThreshold,
            hasError = false,
        )
        wasInThreshold = true
        assertEquals(AutoPaginationAction.LOAD, step1Enter)

        val step2Loading = resolveAutoPaginationAction(
            canLoad = false,
            inThreshold = true,
            wasInThreshold = wasInThreshold,
            hasError = false,
        )
        wasInThreshold = true
        assertEquals(AutoPaginationAction.NONE, step2Loading)

        val step3FailedStillInThreshold = resolveAutoPaginationAction(
            canLoad = true,
            inThreshold = true,
            wasInThreshold = wasInThreshold,
            hasError = true,
        )
        wasInThreshold = true
        assertEquals(AutoPaginationAction.NONE, step3FailedStillInThreshold)

        val step4LeaveThreshold = resolveAutoPaginationAction(
            canLoad = true,
            inThreshold = false,
            wasInThreshold = wasInThreshold,
            hasError = true,
        )
        wasInThreshold = false
        assertEquals(AutoPaginationAction.NONE, step4LeaveThreshold)

        val step5ReenterThreshold = resolveAutoPaginationAction(
            canLoad = true,
            inThreshold = true,
            wasInThreshold = wasInThreshold,
            hasError = true,
        )
        assertEquals(AutoPaginationAction.RETRY, step5ReenterThreshold)
    }

    @Test
    fun `shared offline queue filters uncached songs consistently for long-press collections and track taps`() {
        val songA = sampleSong("a")
        val songB = sampleSong("b")
        val songC = sampleSong("c")
        val tracks = listOf(songA, songB, songC)

        val collectionPlan = buildOfflineAwarePlaybackQueue(
            songs = tracks,
            requestedStartIndex = 0,
            isOfflineDegraded = true,
            cachedSongIds = setOf("a"),
            streamCachedSongIds = setOf("c"),
            fallbackToFirstPlayable = true,
        )
        assertEquals(listOf(songA, songC), collectionPlan?.songs)
        assertEquals(0, collectionPlan?.startIndex)

        val allUncachedPlan = buildOfflineAwarePlaybackQueue(
            songs = tracks,
            requestedStartIndex = 0,
            isOfflineDegraded = true,
            cachedSongIds = emptySet(),
            streamCachedSongIds = emptySet(),
            fallbackToFirstPlayable = true,
        )
        assertNull(allUncachedPlan)

        val tapUncachedPlan = buildOfflineAwarePlaybackQueue(
            songs = tracks,
            requestedStartIndex = 1,
            isOfflineDegraded = true,
            cachedSongIds = setOf("a"),
            streamCachedSongIds = setOf("c"),
            fallbackToFirstPlayable = false,
        )
        assertNull(tapUncachedPlan)

        val tapThirdPlayablePlan = buildOfflineAwarePlaybackQueue(
            songs = tracks,
            requestedStartIndex = 2,
            isOfflineDegraded = true,
            cachedSongIds = setOf("a"),
            streamCachedSongIds = setOf("c"),
            fallbackToFirstPlayable = false,
        )
        assertEquals(listOf(songA, songC), tapThirdPlayablePlan?.songs)
        assertEquals(1, tapThirdPlayablePlan?.startIndex)
    }

    @Test
    fun `browse playback indicator isolates active song id by server id`() {
        val activeItem = PlaybackQueueItem(
            mediaId = "1:123",
            songId = "123",
            title = "Song 123",
            artist = "Artist",
            artistId = "ar1",
            album = "Album",
            albumId = "al1",
            artworkUri = null,
            serverId = 1L,
            coverArtId = null,
            coverArtPath = null,
            localPath = null,
            qualityLabel = "FLAC",
            isCached = false,
        )
        val browsePlayback = SakiAppUiState(
            selectedServerId = 2L,
            playbackState = PlaybackSessionState(
                isPlaying = true,
                currentItem = activeItem,
                currentIndex = 0,
                queue = listOf(activeItem),
            ),
        ).toBrowsePlaybackUiState()

        assertEquals("123", browsePlayback.currentSongIdForServer(1L))
        assertNull(browsePlayback.currentSongIdForServer(2L))
        assertNull(browsePlayback.currentSongIdForServer(null))
    }

    @Test
    fun `predictive back commit continues smoothly from lifted gesture transform without jumping`() {
        fun sample(easedGesture: Float, commit: Float, dismiss: Float = 0f) = calculatePredictiveBackTransform(
            easedGestureProgress = easedGesture,
            commitProgress = commit,
            dismissProgress = dismiss,
            widthPx = 1000f,
            heightPx = 2000f,
            swipeEdge = BackEventCompat.EDGE_LEFT,
            touchY = 1000f,
            maxScaleReduction = 0.1f,
            maxHorizontalShiftFraction = 0.05f,
            horizontalShiftInsetPx = 0f,
            maxVerticalShiftFraction = 0.05f,
            verticalShiftInsetPx = 0f,
            maxCornerRadiusDp = 28f,
            targetAlpha = 1f,
            dismissOffsetFraction = 0.06f,
        )

        val idle = sample(0f, 0f, 0f)
        assertEquals(1f, idle.scale, 1e-4f)
        assertEquals(1f, idle.alpha, 1e-4f)
        assertFalse(idle.clip)

        for (eased in listOf(0.2f, 0.5f, 0.85f)) {
            val atLift = sample(easedGesture = eased, commit = 0f)
            val midCommit = sample(easedGesture = eased, commit = 0.5f)
            val endCommit = sample(easedGesture = eased, commit = 1f)

            assertEquals(1f - eased * 0.1f, atLift.scale, 1e-4f)
            assertEquals(1f, atLift.alpha, 1e-4f)
            assertTrue(midCommit.scale < atLift.scale)
            assertTrue(endCommit.scale < midCommit.scale)
            assertTrue(midCommit.translationX > atLift.translationX)
            assertTrue(endCommit.translationX > midCommit.translationX)
            assertTrue(midCommit.alpha < atLift.alpha && midCommit.alpha > 0f)
            assertEquals(0f, endCommit.alpha, 1e-4f)
        }

        val buttonDismiss = sample(easedGesture = 0f, commit = 0f, dismiss = 1f)
        assertEquals(0f, buttonDismiss.translationX, 1e-4f)
        assertEquals(120f, buttonDismiss.translationY, 1e-4f)
        assertFalse(buttonDismiss.clip)
        assertEquals(0f, buttonDismiss.alpha, 1e-4f)
    }

    private fun sampleSong(id: String) = Song(
        id = id,
        parentId = null,
        title = "Song $id",
        album = "Album",
        albumId = "album-1",
        artist = "Artist",
        artistId = "artist-1",
        coverArtId = null,
        durationSeconds = 180,
        track = 1,
        discNumber = 1,
        year = 2024,
        genre = null,
        bitRate = null,
        sampleRate = null,
        suffix = null,
        contentType = null,
        sizeBytes = null,
        path = null,
        created = null,
    )

    private fun sampleAlbumSummary(id: String) = org.hdhmc.saki.domain.model.AlbumSummary(
        id = id,
        name = "Album $id",
        artist = "Artist",
        artistId = "artist-1",
        coverArtId = null,
        songCount = 10,
        durationSeconds = 2000,
        year = 2024,
        genre = null,
        created = null,
    )

    private fun sampleAlbum(
        id: String,
        name: String,
        songs: List<Song> = emptyList(),
    ) = Album(
        id = id,
        name = name,
        artist = "Artist",
        artistId = "artist-1",
        coverArtId = null,
        songCount = songs.size,
        durationSeconds = 200,
        year = 2024,
        genre = null,
        created = null,
        songs = songs,
    )

    private fun sampleArtist(
        id: String,
        name: String,
    ) = Artist(
        id = id,
        name = name,
        coverArtId = null,
        artistImageUrl = null,
        albumCount = 0,
        albums = emptyList(),
    )

    private fun samplePlaylist(
        id: String,
        name: String,
        songs: List<Song> = emptyList(),
    ) = Playlist(
        id = id,
        name = name,
        owner = "mewn",
        isPublic = true,
        songCount = songs.size,
        durationSeconds = 200,
        coverArtId = null,
        created = null,
        changed = null,
        songs = songs,
    )
}
