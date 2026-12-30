package org.hdhmc.saki.presentation.library

import androidx.compose.ui.unit.dp
import java.util.Locale
import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.AlbumSummary
import org.hdhmc.saki.domain.model.ArtistRef
import org.hdhmc.saki.domain.model.ArtistSection
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.LibraryAlphabet
import org.hdhmc.saki.domain.model.LibraryIndexes
import org.hdhmc.saki.domain.model.regroupByLocale
import org.hdhmc.saki.presentation.sortedForAlbumFeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseFastScrollIndexTest {
    private val latin = ('A'..'Z').map(Char::toString)
    private val kana = "あかさたなはまやらわ".map(Char::toString)
    private val jamo = "ㄱㄴㄷㄹㅁㅂㅅㅇㅈㅊㅋㅌㅍㅎ".map(Char::toString)
    private val cyrillic = "АБВГДЕЖЗИЙКЛМНОПРСТУФХЦЧШЩЫЭЮЯ".map(Char::toString)

    @Test
    fun englishOnlyShowsActiveLatinLettersAndOneEarliestOtherTarget() {
        val alphabet = alphabet(Locale.ENGLISH, latin)
        val buckets = mapOf("わ" to 9, "Z" to 5, "…" to 6, "#" to 0, "A" to 3, "ㄱ" to 8, "Я" to 11)

        assertTargets(alphabet.buildIndex(buckets), "#" to 0, "A" to 3, "Z" to 5, "…" to 6)
        assertTargets(alphabet.buildIndex(mapOf("Z" to 4, "A" to 0)), "A" to 0, "Z" to 4)
    }

    @Test
    fun pinyinSharesLatinTargetsWithoutDuplicateLetters() {
        for (locale in listOf(Locale.CHINESE, Locale.SIMPLIFIED_CHINESE)) {
            val alphabet = alphabet(locale, latin) { name ->
                when (name) {
                    "李" -> "L"
                    "王" -> "W"
                    else -> name.first().toString()
                }
            }
            val albums = listOf("#1", "李", "Lemon", "王", "あ").map { album(it) }
            assertTargets(
                albums.albumFastScrollIndex(AlbumListType.ALPHABETICAL_BY_NAME, null, alphabet),
                "#" to 0, "L" to 1, "W" to 3, "…" to 4,
            )
        }
    }

    @Test
    fun traditionalChineseStrokeBucketsStayReachableWithoutCrowdingTheBar() {
        val alphabet = alphabet(Locale.TRADITIONAL_CHINESE, listOf("1劃", "7劃", "13劃"))
        val buckets = mapOf("7劃" to 2, "13劃" to 4, "#" to 0, "B" to 1, "え" to 5)

        assertTargets(alphabet.buildIndex(buckets), "#" to 0, "B" to 1, "…" to 2)
    }

    @Test
    fun japaneseKoreanAndRussianUsePrimaryBucketOrderBeforeLatinRegardlessOfInputOrder() {
        for ((locale, primary) in listOf(
            Locale.JAPANESE to kana,
            Locale.KOREAN to jamo,
            Locale.forLanguageTag("ru-RU") to cyrillic,
        )) {
            val expected = listOf("#") + primary + latin + "…"
            val buckets = expected.mapIndexed { index, label -> label to index }.reversed().toMap()
            val result = requireNotNull(alphabet(locale, primary).buildIndex(buckets))

            assertEquals(locale.toString(), expected, result.labels)
            assertEquals(expected.indices.toList(), result.itemIndices)
        }
    }

    @Test
    fun sparseNonLatinBucketsFollowIcuOrderNotUnicodeOrServerOrder() {
        val alphabet = alphabet(Locale.forLanguageTag("uk-UA"), "АБВГҐДЕЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЮЯ".map(Char::toString))
        val buckets = mapOf("Д" to 8, "A" to 12, "Ґ" to 6, "Г" to 2, "Ω" to 14)

        assertTargets(alphabet.buildIndex(buckets), "Г" to 2, "Ґ" to 6, "Д" to 8, "A" to 12, "…" to 14)
    }

    @Test
    fun mixedArtistLabelsPointToIncreasingSectionHeadersIncludingShortcuts() {
        val alphabet = alphabet(Locale.JAPANESE, kana)
        val serverSections = listOf(
            section("#", 2), section("か", 1), section("わ", 3), section("…", 2),
            section("A", 1), section("Y", 1), section("ㄱ", 1),
        )
        val sections = LibraryIndexes(null, null, emptyList(), serverSections.reversed())
            .regroupByLocale(alphabet).sections
        val index = sections.artistFastScrollIndex(hasShortcuts = true, alphabet = alphabet)

        assertTargets(index, "#" to 1, "か" to 4, "わ" to 6, "A" to 10, "Y" to 12, "…" to 14)
    }

    @Test
    fun artistsAndSortedFeedsShareArticleWhitespaceBucketRankAndWithinBucketCollation() {
        val alphabet = alphabet(Locale.JAPANESE, kana)
        val names = listOf("  THE\t  Azure ", "ㄱ", "Another", "An\u00a0かぜ", "わ", "the   Alpha", "#1")
        val articles = "  The\tAn  "
        val artists = names.map { ArtistSummary(it, it, null, null, null) }
        val library = LibraryIndexes(null, articles, emptyList(), listOf(ArtistSection("server", artists)))
        val sections = library.regroupByLocale(alphabet).sections
        val expected = listOf("#1", "An\u00a0かぜ", "わ", "the   Alpha", "Another", "  THE\t  Azure ", "ㄱ")
        assertEquals(expected, sections.flatMap { it.artists }.map { it.name })
        assertTargets(
            sections.artistFastScrollIndex(false, alphabet),
            "#" to 0, "か" to 2, "わ" to 4, "A" to 6, "…" to 10,
        )

        val albums = names.zip(names.reversed()) { title, artist -> album(title, artist) }
        for (feed in listOf(AlbumListType.ALPHABETICAL_BY_NAME, AlbumListType.ALPHABETICAL_BY_ARTIST)) {
            val sorted = albums.sortedForAlbumFeed(feed, alphabet, articles)
            assertEquals(expected, sorted.map { if (feed == AlbumListType.ALPHABETICAL_BY_NAME) it.name else it.artist })
            assertTargets(
                sorted.albumFastScrollIndex(feed, articles, alphabet),
                "#" to 0, "か" to 1, "わ" to 2, "A" to 3, "…" to 6,
            )
        }
    }

    @Test
    fun albumGridAndListUseFirstUnfilteredItemOffsetsForBothSortedFeeds() {
        val alphabet = alphabet(Locale.forLanguageTag("ru-RU"), cyrillic)
        val albums = listOf(
            album("[Unknown Album]", "Ghost"),
            album("The Бета", "The Яна"),
            album("Бор", "Яна"),
            album("Яблоко", artistRef = "An Артист"),
            album("A  Morning"),
            album("あ", "か"),
            album("ㄱ", "ㄴ"),
        )

        assertTargets(
            albums.albumFastScrollIndex(AlbumListType.ALPHABETICAL_BY_NAME, "the An A", alphabet),
            "Б" to 1, "Я" to 3, "M" to 4, "…" to 5,
        )
        assertTargets(
            albums.sortedForAlbumFeed(AlbumListType.ALPHABETICAL_BY_ARTIST, alphabet, "the An A")
                .albumFastScrollIndex(AlbumListType.ALPHABETICAL_BY_ARTIST, "the An A", alphabet),
            "А" to 0, "Я" to 1, "M" to 4, "…" to 5,
        )
    }

    @Test
    fun noBarForEmptySingleCollapsedOrUnsortedFeeds() {
        val alphabet = alphabet(Locale.ENGLISH, latin)
        assertNull(alphabet.buildIndex(emptyMap()))
        assertNull(alphabet.buildIndex(mapOf("あ" to 0, "Я" to 1)))
        assertNull(listOf(album("A"), album("B")).albumFastScrollIndex(AlbumListType.NEWEST, null, alphabet))
        assertNull(
            listOf(album("A"), album("Unknown Album"), album("Another"))
                .albumFastScrollIndex(AlbumListType.ALPHABETICAL_BY_NAME, null, alphabet),
        )
    }

    @Test
    fun compactBarsFitBothScriptsAndDragThroughEverySourceLabel() {
        for (primary in listOf(kana, jamo, cyrillic, listOf("か"))) {
            val labels = listOf("#") + primary + latin + "…"
            for (height in listOf(36, 48, 72, 96, 180, 240, 360, 800)) {
                val display = fastScrollDisplayLabels(labels, height.dp, 12.dp)
                assertTrue(display.size * 12 <= height)
                if (height >= 48) {
                    assertEquals("#", display.first().text)
                    assertEquals("…", display.last().text)
                }
                assertTrue(display.any { it.text in primary })
                assertTrue(display.any { it.text in latin })
                display.forEachIndexed { slot, label ->
                    if (!label.isGapMarker) {
                        val center = (slot + 0.5f) * height / display.size
                        assertEquals(labels[label.sourceIndex], label.text)
                        assertEquals(label.sourceIndex, fastScrollSourceIndexAtPosition(center, height.toFloat(), display))
                    }
                }
                val heightPx = height * 2
                val dragged = (0 until heightPx).map { pixel ->
                    fastScrollDisplayIndexAtPosition(pixel.toFloat(), heightPx.toFloat(), labels.size)
                }
                assertTrue(dragged.zipWithNext().all { (from, to) -> to >= from })
                assertEquals(labels.indices.toList(), dragged.distinct())
            }
        }
    }

    @Test
    fun onePixelPerTargetStillReachesEveryLabel() {
        val labels = listOf("#") + cyrillic + latin + "…"
        val dragged = labels.indices.map { pixel ->
            fastScrollDisplayIndexAtPosition(pixel.toFloat(), labels.size.toFloat(), labels.size)
        }
        assertEquals(labels.indices.toList(), dragged)
    }

    @Test
    fun artistSectionIndicesAccountForSingleShortcutsRow() {
        val indices = buildArtistSectionItemIndices(
            hasShortcuts = true,
            sectionArtistCounts = listOf(3, 1, 4),
        )

        assertEquals(mapOf(0 to 1, 1 to 5, 2 to 7), indices)
    }

    @Test
    fun artistSectionIndicesStartAtZeroWithoutShortcuts() {
        val indices = buildArtistSectionItemIndices(
            hasShortcuts = false,
            sectionArtistCounts = listOf(2, 5),
        )

        assertEquals(mapOf(0 to 0, 1 to 3), indices)
    }

    private fun alphabet(
        locale: Locale,
        primary: List<String>,
        bucketLabel: (String) -> String = { it.first().toString() },
    ) = LibraryAlphabet(locale, listOf("…") + primary + "…", bucketLabel)

    private fun assertTargets(index: FastScrollIndex?, vararg expected: Pair<String, Int>) {
        requireNotNull(index)
        assertEquals(expected.toList(), index.labels.zip(index.itemIndices))
        assertTrue(index.itemIndices.zipWithNext().all { (from, to) -> to > from })
    }

    private fun section(label: String, count: Int) = ArtistSection(
        name = label,
        artists = List(count) { ArtistSummary("$label$it", label, null, null, null) },
    )

    private fun album(name: String, artist: String? = null, artistRef: String? = null) = AlbumSummary(
        id = name,
        name = name,
        artist = artist,
        artistId = null,
        artists = listOfNotNull(artistRef?.let { ArtistRef(it, it) }),
        coverArtId = null,
        songCount = null,
        durationSeconds = null,
        year = null,
        genre = null,
        created = null,
    )
}
