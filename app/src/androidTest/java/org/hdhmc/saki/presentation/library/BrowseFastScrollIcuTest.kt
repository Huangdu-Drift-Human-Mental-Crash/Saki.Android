package org.hdhmc.saki.presentation.library

import java.util.Locale
import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.AlbumSummary
import org.hdhmc.saki.domain.model.ArtistSection
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.LibraryIndexes
import org.hdhmc.saki.domain.model.libraryAlphabet
import org.hdhmc.saki.domain.model.regroupByLocale
import org.hdhmc.saki.presentation.sortedForAlbumFeed
import org.junit.Assert.assertEquals
import org.junit.Test

class BrowseFastScrollIcuTest {
    @Test
    fun artistGroupingAndBothAlbumFeedsAgreeOnPlatformBuckets() {
        checkBuckets(Locale.ENGLISH, "Alpha", "王", listOf("#", "A", "Z", "…"))
        checkBuckets(Locale.ENGLISH, "E\u0301clair", "王", listOf("#", "E", "Z", "…"))
        checkBuckets(Locale.CHINESE, "王", "가", listOf("#", "W", "Z", "…"))
        checkBuckets(Locale.SIMPLIFIED_CHINESE, "王", "가", listOf("#", "W", "Z", "…"))
        checkBuckets(Locale.TRADITIONAL_CHINESE, "王", "가", listOf("#", "Z", "…"))
        checkBuckets(Locale.forLanguageTag("zh-HK"), "王", "가", listOf("#", "Z", "…"))
        checkBuckets(Locale.forLanguageTag("tr-TR"), "İzmir", "か", listOf("#", "İ", "Z", "…"))
        checkBuckets(Locale.JAPANESE, "カネ", "가", listOf("#", "か", "Z", "…"))
        checkBuckets(Locale.KOREAN, "가", "か", listOf("#", "ㄱ", "Z", "…"))
        checkBuckets(Locale.forLanguageTag("ru-RU"), "Яна", "か", listOf("#", "Я", "Z", "…"))
    }

    private fun checkBuckets(locale: Locale, primary: String, other: String, expected: List<String>) {
        val names = listOf("123", "The\t  $primary", "Zulu", other)
        val artists = names.map { ArtistSummary(it, it, null, null, null) }
        val library = LibraryIndexes(null, "The", artists.take(1), listOf(ArtistSection("server", artists.reversed())))
        val alphabet = libraryAlphabet(locale)
        val sections = library.regroupByLocale(alphabet).sections
        val artistIndex = sections.artistFastScrollIndex(hasShortcuts = true, alphabet = alphabet)
        assertEquals(locale.toString(), expected, artistIndex?.labels)
        assertEquals(locale.toString(), expected.indices.map { 1 + 2 * it }, artistIndex?.itemIndices)

        val titles = listOf("Zulu record", "$other record", "101", "The  $primary record", "Zenith")
        val albums = titles.zip(names + "456") { title, artist ->
            AlbumSummary(
                id = title, name = title, artist = artist, artistId = null, coverArtId = null,
                songCount = null, durationSeconds = null, year = null, genre = null, created = null,
            )
        }
        for (feed in listOf(AlbumListType.ALPHABETICAL_BY_NAME, AlbumListType.ALPHABETICAL_BY_ARTIST)) {
            val sorted = albums.sortedForAlbumFeed(feed, alphabet, library.ignoredArticles)
            val index = sorted.albumFastScrollIndex(feed, library.ignoredArticles, alphabet)
            assertEquals("$locale $feed", expected, index?.labels)
            val duplicate = if (feed == AlbumListType.ALPHABETICAL_BY_NAME) "Z" else "#"
            val targets = expected.indices.map { if (it > expected.indexOf(duplicate)) it + 1 else it }
            assertEquals("$locale $feed", targets, index?.itemIndices)
        }
    }
}
