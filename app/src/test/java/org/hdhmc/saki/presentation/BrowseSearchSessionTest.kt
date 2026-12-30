package org.hdhmc.saki.presentation

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.hdhmc.saki.data.repository.withRecentSearchQuery
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.SearchResults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrowseSearchSessionTest {
    private val state = MutableStateFlow(SakiAppUiState(selectedServerId = 1L))
    private val browse get() = state.value.toBrowseUiState()
    private val saved = mutableListOf<String>()
    private val matches = SearchResults(artists = listOf(ArtistSummary("id", "Live", null, null, null)))

    private fun TestScope.startSearch(
        isOffline: () -> Boolean = { false },
        searchServer: suspend (Long, SearchQuery) -> SearchResults = { _, _ -> SearchResults() },
        searchCache: suspend (Long, SearchQuery) -> SearchResults = { _, _ -> SearchResults() },
    ): BrowseSearchSession {
        val session = BrowseSearchSession(backgroundScope, state, isOffline, searchServer, searchCache) { text ->
            saved += text
            state.update { current ->
                val preferences = current.appPreferences
                val recent = preferences.recentSearchQueries.withRecentSearchQuery(text)
                current.copy(appPreferences = preferences.copy(recentSearchQueries = recent))
            }
        }
        runCurrent()
        session.setActive(true)
        return session
    }

    @Test
    fun `prefix chip and replay send the same literal text and share a history entry`() = runTest {
        val requests = mutableListOf<SearchQuery>()
        val session = startSearch(searchServer = { _, query -> requests += query; SearchResults() })
        session.updateQuery("artist:album:live")
        advanceTimeBy(351)
        session.updateQuery(" ARTIST: album:live ")
        advanceTimeBy(351)
        assertEquals(listOf("album:live"), saved)
        session.selectScope(SearchScope.SONGS)
        runCurrent()
        session.setActive(false)
        session.setActive(true)
        session.runRecent(browse.recentSearchQueries.single())
        runCurrent()
        assertEquals(
            listOf(SearchScope.ARTISTS, SearchScope.SONGS, SearchScope.ALL).map { SearchQuery("album:live", it) },
            requests,
        )
        assertEquals(listOf("album:live"), browse.recentSearchQueries)
        session.updateQuery("album:live!")
        advanceTimeBy(351)
        assertEquals(SearchQuery("live!", SearchScope.ALBUMS), requests.last())
    }

    @Test
    fun `late cache fallback cannot publish results or save history after a scope change`() = runTest {
        val cached = CompletableDeferred<SearchResults>()
        val songs = CompletableDeferred<SearchResults>()
        var fallbackStarted = false
        val session = startSearch(
            searchServer = { _, query ->
                if (query.scope == SearchScope.ARTISTS) throw IOException()
                songs.await()
            },
            searchCache = { _, _ ->
                fallbackStarted = true
                withContext(NonCancellable) { cached.await() }
            },
        )
        session.updateQuery("artist:live")
        advanceTimeBy(351)
        assertTrue(fallbackStarted)
        session.selectScope(SearchScope.SONGS)
        runCurrent()
        cached.complete(matches)
        runCurrent()
        assertTrue(browse.isSearchLoading)
        assertEquals(SearchResults(), browse.searchResults)
        assertFalse(browse.searchResultsFromCache)
        assertNull(browse.searchError)
        assertTrue(saved.isEmpty())
        songs.complete(SearchResults())
        runCurrent()
        assertFalse(browse.isSearchLoading)
        assertEquals(listOf("live"), saved)
    }

    @Test
    fun `offline empty results and fallback keep their source until a successful server retry`() = runTest {
        var offline = true
        var failing = true
        val session = startSearch(
            isOffline = { offline },
            searchServer = { _, _ -> if (failing) throw IOException() else SearchResults() },
            searchCache = { _, _ -> if (offline) SearchResults() else matches },
        )
        session.updateQuery("artist:live")
        advanceTimeBy(351)
        offline = false
        assertTrue(browse.searchResultsFromCache)
        assertEquals(SearchResults(), browse.searchResults)
        assertNull(browse.searchError)
        session.retry()
        runCurrent()
        assertTrue(browse.searchResultsFromCache)
        assertEquals(matches, browse.searchResults)
        failing = false
        session.retry()
        runCurrent()
        assertFalse(browse.searchResultsFromCache)
        assertEquals(SearchResults(), browse.searchResults)
    }

    @Test
    fun `closing search clears the selected chip and cancels pending typing`() = runTest {
        val session = startSearch()
        session.selectScope(SearchScope.ALBUMS)
        session.updateQuery("live")
        advanceTimeBy(100)
        assertTrue(browse.isSearchLoading)
        session.setActive(false)
        assertFalse(browse.isSearchActive)
        assertEquals(SearchInput(), browse.searchInput)
        assertFalse(browse.isSearchLoading)
        session.setActive(true)
        advanceTimeBy(351)
        assertEquals(SearchScope.ALL, browse.searchInput.effective.scope)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `switching servers discards the outstanding request even when the same search reopens`() = runTest {
        val old = CompletableDeferred<SearchResults>()
        val servers = mutableListOf<Long>()
        val session = startSearch(searchServer = { serverId, _ ->
            servers += serverId
            if (serverId == 1L) withContext(NonCancellable) { old.await() } else SearchResults()
        })
        session.updateQuery("artist:live")
        advanceTimeBy(351)
        assertEquals(listOf(1L), servers)
        session.cancelPending()
        state.update { it.resetBrowseStateForServer(2L) }
        assertFalse(browse.isSearchActive)
        assertEquals(SearchInput(), browse.searchInput)
        assertFalse(browse.isSearchLoading)
        session.setActive(true)
        session.updateQuery("artist:live")
        old.complete(matches)
        runCurrent()
        assertTrue(saved.isEmpty())
        assertEquals(SearchResults(), browse.searchResults)
        advanceTimeBy(351)
        assertEquals(listOf(1L, 2L), servers)
        assertEquals(listOf("live"), saved)
    }
}
