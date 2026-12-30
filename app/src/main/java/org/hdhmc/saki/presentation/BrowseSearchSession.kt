package org.hdhmc.saki.presentation

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.SearchResults

internal class BrowseSearchSession(
    scope: CoroutineScope,
    private val uiState: MutableStateFlow<SakiAppUiState>,
    private val isOffline: () -> Boolean,
    private val searchServer: suspend (Long, SearchQuery) -> SearchResults,
    private val searchCache: suspend (Long, SearchQuery) -> SearchResults,
    private val saveRecent: suspend (String) -> Unit,
) {
    private val coordinator = BrowseSearchCoordinator(scope, onExecute = ::performSearch)

    fun setActive(active: Boolean) {
        if (active) {
            uiState.update { it.copy(isSearchActive = true) }
        } else {
            cancelPending()
            uiState.update { it.resetSearch() }
        }
    }

    fun cancelPending() {
        coordinator.clear()
    }

    fun updateQuery(text: String) {
        updateInput(uiState.value.searchInput.edit(text), immediate = false)
    }

    fun runRecent(text: String) {
        val state = uiState.value
        if (!state.isSearchActive || state.searchInput.effective.text.isNotEmpty()) return
        updateInput(state.searchInput.replay(text), immediate = true)
    }

    fun selectScope(scope: SearchScope) {
        val state = uiState.value
        if (!state.isSearchActive || state.searchInput.effective.scope == scope) return
        updateInput(state.searchInput.selectScope(scope), immediate = true)
    }

    fun retry() {
        val state = uiState.value
        val query = state.searchInput.effective
        if (state.isSearchActive && query.text.isNotEmpty()) coordinator.submitImmediate(query)
    }

    private fun updateInput(input: SearchInput, immediate: Boolean) {
        val query = input.effective
        uiState.update { state ->
            if (query == state.searchInput.effective) {
                state.copy(isSearchActive = true, searchInput = input)
            } else {
                state.resetSearch(input, active = true)
            }
        }
        if (immediate) coordinator.submitImmediate(query) else coordinator.submitTyping(query)
    }

    private suspend fun performSearch(request: SearchRequest) {
        val query = request.query
        val serverId = uiState.value.selectedServerId ?: return
        fun isCurrent(state: SakiAppUiState = uiState.value) =
            coordinator.isCurrent(request.requestId) && state.selectedServerId == serverId &&
                state.isSearchActive && state.searchInput.effective == query

        if (query.text.isEmpty() || !isCurrent()) return
        uiState.update { state ->
            if (isCurrent(state)) state.copy(isSearchLoading = true, searchError = null) else state
        }

        var fromCache = isOffline()
        val results = try {
            if (fromCache) searchCache(serverId, query) else searchServer(serverId, query)
        } catch (exception: CancellationException) {
            throw exception
        } catch (failure: Throwable) {
            if (!isCurrent()) return
            val cached = try {
                if (fromCache) null else searchCache(serverId, query)
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Throwable) {
                null
            }
            if (cached == null || cached.isEmpty()) {
                uiState.update { state ->
                    if (!isCurrent(state)) return@update state
                    state.copy(
                        searchResults = SearchResults(),
                        searchResultsFromCache = false,
                        isSearchLoading = false,
                        searchError = failure.localizedOr(R.string.error_search_server),
                    )
                }
                return
            }
            fromCache = true
            cached
        }
        uiState.update { state ->
            if (!isCurrent(state)) return@update state
            state.copy(
                searchResults = results,
                searchResultsFromCache = fromCache,
                isSearchLoading = false,
                searchError = null,
            )
        }
        if (isCurrent()) saveRecent(query.text)
    }
}

internal fun SakiAppUiState.resetSearch(input: SearchInput = SearchInput(), active: Boolean = false) = copy(
    isSearchActive = active,
    searchInput = input,
    searchResults = SearchResults(),
    searchResultsFromCache = false,
    isSearchLoading = input.effective.text.isNotEmpty() && selectedServerId != null,
    searchError = null,
)

private fun SearchResults.isEmpty(): Boolean = artists.isEmpty() && albums.isEmpty() && songs.isEmpty()
