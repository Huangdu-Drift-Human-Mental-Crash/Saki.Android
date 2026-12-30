package org.hdhmc.saki.presentation

import org.hdhmc.saki.domain.model.SearchResults
import org.hdhmc.saki.domain.repository.LibraryCacheRepository
import org.hdhmc.saki.domain.repository.SubsonicRepository

enum class SearchScope(val artistCount: Int, val albumCount: Int, val songCount: Int) {
    ALL(8, 10, 20),
    ARTISTS(20, 0, 0),
    ALBUMS(0, 20, 0),
    SONGS(0, 0, 40),
}

internal data class SearchQuery(val text: String, val scope: SearchScope = SearchScope.ALL)

internal fun parseSearchQuery(input: String, selectedScope: SearchScope = SearchScope.ALL): SearchQuery {
    val trimmed = input.trim()
    val prefix = when {
        trimmed.startsWith("artist:", ignoreCase = true) -> SearchScope.ARTISTS
        trimmed.startsWith("album:", ignoreCase = true) -> SearchScope.ALBUMS
        trimmed.startsWith("song:", ignoreCase = true) -> SearchScope.SONGS
        else -> return SearchQuery(trimmed, selectedScope)
    }
    return SearchQuery(trimmed.substringAfter(':').trimStart(), prefix)
}

@ConsistentCopyVisibility
data class SearchInput private constructor(
    val query: String,
    val selectedScope: SearchScope,
    internal val effective: SearchQuery,
) {
    constructor(query: String = "", selectedScope: SearchScope = SearchScope.ALL) :
        this(query, selectedScope, parseSearchQuery(query, selectedScope))

    internal fun edit(text: String) = SearchInput(text, selectedScope)

    internal fun selectScope(scope: SearchScope): SearchInput {
        if (scope == effective.scope) return this
        val text = if (effective.text == query.trim()) query else effective.text
        return SearchInput(text, scope, effective.copy(scope = scope))
    }

    internal fun replay(recent: String): SearchInput {
        val prefix = if (effective.text.isEmpty() && query.isNotBlank()) query else ""
        return SearchInput(prefix + recent, selectedScope, effective.copy(text = recent))
    }
}

internal suspend fun SubsonicRepository.search(serverId: Long, query: SearchQuery): SearchResults =
    search(
        serverId = serverId,
        query = query.text,
        artistCount = query.scope.artistCount,
        albumCount = query.scope.albumCount,
        songCount = query.scope.songCount,
    ).data

internal suspend fun LibraryCacheRepository.searchCached(serverId: Long, query: SearchQuery): SearchResults =
    searchCached(
        serverId = serverId,
        query = query.text,
        artistCount = query.scope.artistCount,
        albumCount = query.scope.albumCount,
        songCount = query.scope.songCount,
    )
