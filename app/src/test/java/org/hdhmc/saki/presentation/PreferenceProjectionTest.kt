package org.hdhmc.saki.presentation

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.hdhmc.saki.domain.model.AlbumViewMode
import org.hdhmc.saki.domain.model.AppLanguage
import org.hdhmc.saki.domain.model.ArtistSection
import org.hdhmc.saki.domain.model.ArtistSummary
import org.hdhmc.saki.domain.model.LibraryIndexes
import org.hdhmc.saki.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
    fun themeAndLanguageAloneDoNotEmitBrowse() = runBlocking {
        val dark = initial.copy(appPreferences = initial.appPreferences.copy(themeMode = ThemeMode.DARK))
        val chinese = dark.copy(appPreferences = dark.appPreferences.copy(language = AppLanguage.CHINESE))
        val states = flowOf(initial, dark, chinese)
        assertEquals(1, states.map { it.toBrowseUiState() }.distinctUntilChanged().toList().size)
        assertEquals(3, states.map { it.toSettingsUiState(null) }.distinctUntilChanged().toList().size)
        assertNotEquals(initial.toRootUiState(), dark.toRootUiState())
    }

    @Test
    fun showArtistListImagesAndArtistImageCountsProjectCorrectly() {
        val withCover = ArtistSummary("a1", "Alpha", 1, coverArtId = "ar-1", artistImageUrl = null)
        val withUrl = ArtistSummary("a2", "Beta", 1, coverArtId = null, artistImageUrl = "https://example.invalid/b.jpg")
        val duplicateWithBoth = ArtistSummary("a1", "Alpha", 1, coverArtId = "ar-1", artistImageUrl = "https://example.invalid/a.jpg")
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
        assertEquals(3, settings.artistTotalCount)
        assertEquals(2, settings.artistWithImageCount)
    }
}
