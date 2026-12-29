package org.hdhmc.saki.presentation

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.hdhmc.saki.domain.model.AlbumViewMode
import org.hdhmc.saki.domain.model.AppLanguage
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
}
