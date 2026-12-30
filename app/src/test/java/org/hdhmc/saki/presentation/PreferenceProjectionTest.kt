package org.hdhmc.saki.presentation

import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.hdhmc.saki.domain.model.AlbumListType
import org.hdhmc.saki.domain.model.AlbumSummary
import org.hdhmc.saki.domain.model.AlbumViewMode
import org.hdhmc.saki.domain.model.AppLanguage
import org.hdhmc.saki.domain.model.ArtistImageCoverage
import org.hdhmc.saki.domain.model.ArtistSection
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.LibraryAlphabet
import org.hdhmc.saki.domain.model.LibraryIndexes
import org.hdhmc.saki.domain.model.ThemeMode
import org.hdhmc.saki.domain.model.indexingLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PreferenceProjectionTest {
    private val initial = SakiAppUiState()

    @Test
    fun searchHistoryAndAlbumLayoutOnlyUpdateBrowse() = runBlocking {
        val search = initial.copy(appPreferences = initial.appPreferences.copy(recentSearchQueries = listOf("Jazz")))
        val list = search.copy(appPreferences = search.appPreferences.copy(albumViewMode = AlbumViewMode.LIST))
        val states = flowOf(initial, search, list)
        assertEquals(1, states.map { it.toSettingsUiState(null) }.distinctUntilChanged().toList().size)
        assertEquals(1, states.map { it.toRootUiState() }.distinctUntilChanged().toList().size)
        val browse = states.map { it.toBrowseUiState() }.distinctUntilChanged().toList()
        assertEquals(3, browse.size)
        assertEquals(listOf("Jazz"), browse[1].recentSearchQueries)
        assertEquals(AlbumViewMode.LIST, browse.last().albumViewMode)
    }

    @Test
    fun languageUpdatesBrowseIndexingButThemeAloneDoesNot() = runBlocking {
        val dark = initial.copy(appPreferences = initial.appPreferences.copy(themeMode = ThemeMode.DARK))
        val chinese = dark.copy(
            appPreferences = dark.appPreferences.copy(language = AppLanguage.CHINESE),
            libraryAlphabet = LibraryAlphabet(Locale.CHINESE, emptyList()) { it },
        )
        val states = flowOf(initial, dark, chinese)
        val browse = states.map { it.toBrowseUiState() }.distinctUntilChanged().toList()
        assertEquals(listOf(null, Locale.CHINESE), browse.map { it.libraryAlphabet?.locale })
        assertEquals(3, states.map { it.toSettingsUiState(null) }.distinctUntilChanged().toList().size)
        assertNotEquals(initial.toRootUiState(), dark.toRootUiState())
    }

    @Test
    fun returningToSystemRetriesWhenEitherCollectionChangesDuringRegrouping() = runBlocking {
        val systemLocale = Locale.forLanguageTag("ja-JP")
        val feed = AlbumListType.ALPHABETICAL_BY_NAME
        val english = LibraryAlphabet(AppLanguage.ENGLISH.indexingLocale(systemLocale), emptyList()) { it.take(1) }
        for (refreshArtists in listOf(true, false)) {
            val state = MutableStateFlow(
                initial.copy(
                    appPreferences = initial.appPreferences.copy(language = AppLanguage.ENGLISH),
                    libraryAlphabet = english,
                    libraryIndexes = indexes("Alpha", "かぜ"),
                    albumFeeds = mapOf(feed to AlbumFeedState(albums = albums("Alpha", "かぜ"))),
                ),
            )
            var refreshed = false
            val system = LibraryAlphabet(AppLanguage.SYSTEM.indexingLocale(systemLocale), listOf("か")) { name ->
                if (!refreshed) {
                    refreshed = true
                    state.update { latest ->
                        assertEquals(AppLanguage.ENGLISH, latest.appPreferences.language)
                        if (refreshArtists) {
                            latest.copy(libraryIndexes = indexes("Beta", "かぜ"))
                        } else {
                            latest.copy(albumFeeds = mapOf(feed to AlbumFeedState(albums = albums("Beta", "かぜ"), offset = 17)))
                        }
                    }
                }
                name.take(1)
            }
            state.updateLibraryIndex(alphabet = system) { current ->
                current.copy(appPreferences = current.appPreferences.copy(language = AppLanguage.SYSTEM))
            }

            val browse = state.value.toBrowseUiState()
            assertEquals(AppLanguage.SYSTEM, state.value.appPreferences.language)
            assertSame(system, browse.libraryAlphabet)
            assertEquals(systemLocale, browse.libraryAlphabet?.locale)
            assertEquals(listOf("か", if (refreshArtists) "B" else "A"), browse.libraryIndexes?.sections?.map { it.name })
            val result = browse.albumFeeds.getValue(feed)
            assertEquals(listOf("かぜ", if (refreshArtists) "Alpha" else "Beta"), result.albums.map { it.name })
            assertEquals(if (refreshArtists) 0 else 17, result.offset)
        }
    }

    @Test
    fun arrivingArtistMetadataResortsAlreadyLoadedAlbums() = runBlocking {
        val feed = AlbumListType.ALPHABETICAL_BY_NAME
        val state = MutableStateFlow(
            initial.copy(
                libraryAlphabet = LibraryAlphabet(Locale.ENGLISH, emptyList()) { it.take(1) },
                albumFeeds = mapOf(feed to AlbumFeedState(albums = albums("Beta", "The Alpha"))),
            ),
        )
        state.updateLibraryIndex(indexes = indexes("Beta", "The Alpha").copy(ignoredArticles = "The")) { it }
        assertEquals(listOf("A", "B"), state.value.libraryIndexes?.sections?.map { it.name })
        assertEquals(listOf("The Alpha", "Beta"), state.value.albumFeeds.getValue(feed).albums.map { it.name })
    }

    private fun indexes(vararg names: String): LibraryIndexes {
        val artists = names.map { ArtistSummary(it, it, null, null, null) }
        return LibraryIndexes(null, null, emptyList(), listOf(ArtistSection("server", artists)))
    }

    private fun albums(vararg names: String) = names.map { name ->
        AlbumSummary(
            id = name, name = name, artist = null, artistId = null, coverArtId = null,
            songCount = null, durationSeconds = null, year = null, genre = null, created = null,
        )
    }

    @Test
    fun showArtistListImagesAndArtistImageCountsProjectCorrectly() {
        val withCover = ArtistSummary("a1", "Alpha", 1, coverArtId = "ar-a1_ff4f9b91900cbc98", artistImageUrl = null)
        val withUrl = ArtistSummary("a2", "Beta", 1, coverArtId = null, artistImageUrl = "https://example.invalid/b.jpg")
        val duplicateWithBoth = ArtistSummary("a1", "Alpha", 1, coverArtId = "ar-a1_ff4f9b91900cbc98", artistImageUrl = "https://example.invalid/a.jpg")
        val withoutImage = ArtistSummary("a3", "Gamma", 1, coverArtId = " ", artistImageUrl = "")
        val indexes = LibraryIndexes(
            lastModified = null,
            ignoredArticles = null,
            shortcuts = listOf(withCover),
            sections = listOf(
                ArtistSection("A", listOf(withCover, withUrl)),
                ArtistSection("G", listOf(duplicateWithBoth, withoutImage)),
            ),
        )
        val updated = initial.copy(
            appPreferences = initial.appPreferences.copy(showArtistListImages = false),
            libraryIndexes = indexes,
        )
        val settings = updated.toSettingsUiState(null)
        val browse = updated.toBrowseUiState()

        assertEquals(false, settings.appPreferences.showArtistListImages)
        assertEquals(false, browse.showArtistListImages)
        assertEquals(ArtistImageCoverage(withImageCount = 2, totalCount = 3), settings.artistImageCoverage)
    }

    @Test
    fun artistImageCoverageHandlesSyntheticAndVerifiedServerFormats() {
        fun project(vararg artists: ArtistSummary): ArtistImageCoverage? =
            initial.copy(
                libraryIndexes = LibraryIndexes(
                    lastModified = null,
                    ignoredArticles = null,
                    shortcuts = emptyList(),
                    sections = listOf(ArtistSection("A", artists.toList())),
                ),
            ).toSettingsUiState(null).artistImageCoverage

        // Navidrome <= v0.60 unconditionally stamps ar-<id>_0 with /share/img/
        assertNull(
            project(
                ArtistSummary("1", "One", 1, "ar-1_0", "https://navidrome.invalid/share/img/tok1?size=600"),
                ArtistSummary("2", "Two", 1, "ar-2_0", "https://navidrome.invalid/share/img/tok2?size=600"),
            ),
        )

        // Navidrome v0.66+ verified partial coverage
        assertEquals(
            ArtistImageCoverage(withImageCount = 1, totalCount = 2),
            project(
                ArtistSummary("1", "One", 1, "ar-1_ff4f9b91900cbc98", "https://demo.navidrome.org/share/img/tok1?size=600"),
                ArtistSummary("2", "Two", 1, null, null),
            ),
        )

        // Navidrome v0.66+ verified 100% hashed coverage
        assertEquals(
            ArtistImageCoverage(withImageCount = 2, totalCount = 2),
            project(
                ArtistSummary("1", "One", 1, "ar-1_ff4f9b91900cbc98", "https://demo.navidrome.org/share/img/tok1?size=600"),
                ArtistSummary("2", "Two", 1, "ar-2_1234567890abcdef", "https://demo.navidrome.org/share/img/tok2?size=600"),
            ),
        )

        // Navidrome v0.66+ unprobed /share/img/ with bare ar-<id>
        assertNull(
            project(
                ArtistSummary("1", "One", 1, "ar-1", "https://demo.navidrome.org/share/img/tok1?size=600"),
                ArtistSummary("2", "Two", 1, null, null),
            ),
        )

        // 100% bare synthetic ar-<id> without hash
        assertNull(
            project(
                ArtistSummary("1", "One", 1, "ar-1", null),
                ArtistSummary("2", "Two", 1, "ar-2", null),
            ),
        )

        // Last.fm placeholder URL excluded; 0/N still reports verified coverage
        assertEquals(
            ArtistImageCoverage(withImageCount = 0, totalCount = 2),
            project(
                ArtistSummary("1", "One", 1, null, "https://lastfm.freetls.fastly.net/i/u/300x300/2a96cbd8b46e442fc41c2b86b821562f.png"),
                ArtistSummary("2", "Two", 1, null, null),
            ),
        )
    }
}
