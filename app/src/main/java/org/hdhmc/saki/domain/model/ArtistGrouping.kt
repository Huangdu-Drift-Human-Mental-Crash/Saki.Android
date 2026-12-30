package org.hdhmc.saki.domain.model

import android.icu.text.AlphabeticIndex
import java.text.Collator
import java.util.Locale

internal fun libraryAlphabet(locale: Locale): LibraryAlphabet {
    val primaryLabels = AlphabeticIndex<Nothing>(locale).bucketLabels
    val index = AlphabeticIndex<Nothing>(locale)
        .addLabels(Locale.ENGLISH)
        .addLabels(Locale.JAPANESE)
        .addLabels(Locale.CHINESE)
        .addLabels(Locale.KOREAN)
        .setUnderflowLabel("#")
        .buildImmutableIndex()
    return LibraryAlphabet(locale, primaryLabels) { name ->
        index.getBucket(index.getBucketIndex(name)).label
    }
}

class LibraryAlphabet internal constructor(
    val locale: Locale,
    primaryLabels: List<String>,
    internal val bucketLabel: (String) -> String,
) {
    internal val labelOrder = buildSet {
        add("#")
        if (locale.language != Locale.CHINESE.language) {
            primaryLabels.filterNotTo(this) { it == "…" }
        }
        ('A'..'Z').mapTo(this, Char::toString)
    }
    private val ranks = labelOrder.withIndex().associate { it.value to it.index }

    internal fun rank(label: String): Int = ranks[label] ?: ranks.size
}

private val articleSeparator = Regex("[\\s\\p{Z}]+")

internal fun String?.toIgnoredArticleList(): List<String> =
    this?.split(articleSeparator)?.filter(String::isNotEmpty).orEmpty()

internal fun String.stripIgnoredArticles(articles: List<String>): String {
    val value = trim()
    for (article in articles) {
        if (value.startsWith(article, ignoreCase = true) &&
            value.length > article.length && value[article.length].isWhitespace()
        ) {
            return value.substring(article.length).trimStart()
        }
    }
    return value
}

internal fun LibraryIndexes.regroupByLocale(alphabet: LibraryAlphabet): LibraryIndexes {
    val allArtists = sections.flatMap { it.artists }
    if (allArtists.isEmpty()) return this

    val articles = ignoredArticles.toIgnoredArticleList()
    val collator = Collator.getInstance(alphabet.locale)
    fun sortName(artist: ArtistSummary) = artist.name.stripIgnoredArticles(articles)

    val grouped = allArtists.groupBy { alphabet.bucketLabel(sortName(it)) }
        .map { (label, artists) -> ArtistSection(label, artists.sortedWith(compareBy(collator, ::sortName))) }
        .sortedWith(
            compareBy<ArtistSection> { alphabet.rank(it.name) }
                .thenBy(collator) { sortName(it.artists.first()) },
        )
    return copy(sections = grouped)
}
