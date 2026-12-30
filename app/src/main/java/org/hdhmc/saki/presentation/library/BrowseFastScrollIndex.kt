package org.hdhmc.saki.presentation.library

import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.AlbumSummary
import org.hdhmc.saki.domain.model.ArtistSection
import org.hdhmc.saki.domain.model.LibraryAlphabet
import org.hdhmc.saki.domain.model.isUnknownAlbumPlaceholder
import org.hdhmc.saki.domain.model.toIgnoredArticleList
import org.hdhmc.saki.presentation.albumFeedSortValue
import org.hdhmc.saki.presentation.supportsAlbumFastScroll

internal class FastScrollIndex(targets: Map<String, Int>) {
    val labels = targets.keys.toList()
    val itemIndices = targets.values.toList()
}

internal fun LibraryAlphabet.buildIndex(firstItemByLabel: Map<String, Int>): FastScrollIndex? {
    val targets = linkedMapOf<String, Int>()
    for (label in labelOrder) {
        targets[label] = firstItemByLabel[label] ?: continue
    }
    val other = firstItemByLabel.filterKeys { it !in labelOrder }.values.minOrNull()
    if (other != null) targets["…"] = other
    return if (targets.size > 1) FastScrollIndex(targets) else null
}

internal fun buildArtistSectionItemIndices(
    hasShortcuts: Boolean,
    sectionArtistCounts: List<Int>,
): Map<Int, Int> {
    val indices = LinkedHashMap<Int, Int>(sectionArtistCounts.size)
    var itemIndex = if (hasShortcuts) 1 else 0
    sectionArtistCounts.forEachIndexed { sectionIndex, artistCount ->
        indices[sectionIndex] = itemIndex
        itemIndex += 1 + artistCount
    }
    return indices
}

internal fun List<ArtistSection>.artistFastScrollIndex(
    hasShortcuts: Boolean,
    alphabet: LibraryAlphabet,
): FastScrollIndex? {
    val itemIndices = buildArtistSectionItemIndices(hasShortcuts, map { it.artists.size })
    val targets = mutableMapOf<String, Int>()
    forEachIndexed { sectionIndex, section ->
        targets.putIfAbsent(section.name, itemIndices.getValue(sectionIndex))
    }
    return alphabet.buildIndex(targets)
}

internal fun List<AlbumSummary>.albumFastScrollIndex(
    feed: AlbumListType,
    ignoredArticles: String?,
    alphabet: LibraryAlphabet,
): FastScrollIndex? {
    if (!feed.supportsAlbumFastScroll() || size < 2) return null

    val articles = ignoredArticles.toIgnoredArticleList()
    val targets = mutableMapOf<String, Int>()
    forEachIndexed { albumIndex, album ->
        if (album.isUnknownAlbumPlaceholder()) return@forEachIndexed
        val sortValue = album.albumFeedSortValue(feed, articles)
        targets.putIfAbsent(alphabet.bucketLabel(sortValue), albumIndex)
    }
    return alphabet.buildIndex(targets)
}
