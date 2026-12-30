package org.hdhmc.saki.presentation

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrowseSearchTest {
    @Test
    fun `only a leading scope prefix is stripped regardless of case and outer whitespace`() {
        assertEquals(SearchQuery("beethoven", SearchScope.ARTISTS), parseSearchQuery("artist:beethoven"))
        assertEquals(SearchQuery("symphony", SearchScope.ALBUMS), parseSearchQuery("  AlBuM:  symphony  "))
        assertEquals(SearchQuery("nocturne", SearchScope.SONGS), parseSearchQuery("SONG:nocturne"))
        assertEquals(SearchQuery("12:00  remix", SearchScope.SONGS), parseSearchQuery("\tSong:\t12:00  remix\n"))
        assertEquals(SearchQuery("album:live", SearchScope.ARTISTS), parseSearchQuery("Artist:album:live"))
    }

    @Test
    fun `ordinary titles and unrecognized prefixes keep colons and the selected chip`() {
        for (text in listOf("12:00", "foo:bar", "remix:extended", "a song:title", "artists:a", "artist :x", "album")) {
            assertEquals(SearchQuery(text), parseSearchQuery(text))
            assertEquals(SearchQuery(text, SearchScope.ALBUMS), parseSearchQuery("  $text  ", SearchScope.ALBUMS))
        }
    }

    @Test
    fun `empty remainders keep their effective scope but have no search text`() {
        assertEquals(SearchQuery("", SearchScope.ARTISTS), parseSearchQuery("artist:"))
        assertEquals(SearchQuery("", SearchScope.ARTISTS), parseSearchQuery("artist:   ", SearchScope.SONGS))
        assertEquals(SearchQuery("", SearchScope.ALBUMS), parseSearchQuery(" ALBUM:\t"))
        assertEquals(SearchQuery("", SearchScope.SONGS), parseSearchQuery(" song:\n "))
        assertEquals(SearchQuery("", SearchScope.ALBUMS), parseSearchQuery("  ", SearchScope.ALBUMS))
    }

    @Test
    fun `prefix temporarily overrides the chip and switching chips removes only the prefix`() {
        val input = SearchInput("  SONG: 12:00 ", SearchScope.ARTISTS)
        assertEquals(SearchQuery("12:00", SearchScope.SONGS), input.effective)
        assertEquals(input, input.selectScope(SearchScope.SONGS))
        assertEquals(SearchQuery("12:00", SearchScope.ARTISTS), input.edit("12:00").effective)
        assertEquals(SearchInput("12:00", SearchScope.ALBUMS), input.selectScope(SearchScope.ALBUMS))
        assertEquals(SearchInput("12:00"), input.selectScope(SearchScope.ALL))
        assertEquals(SearchInput(), SearchInput("artist: ").selectScope(SearchScope.ALL))
        assertEquals(" remix:extended ", SearchInput(" remix:extended ").selectScope(SearchScope.SONGS).query)
    }

    @Test
    fun `switching chips preserves a second prefix as literal text until the next edit`() {
        val songs = SearchInput("artist:album:live").selectScope(SearchScope.SONGS)
        assertEquals("album:live", songs.query)
        assertEquals(SearchQuery("album:live", SearchScope.SONGS), songs.effective)
        assertEquals(SearchQuery("album:live"), songs.selectScope(SearchScope.ALL).effective)
        assertEquals(SearchQuery("live!", SearchScope.ALBUMS), songs.edit("album:live!").effective)
        assertEquals(SearchQuery("live", SearchScope.SONGS), songs.edit("live").effective)
    }

    @Test
    fun `recent text is literal under all a selected chip or a bare prefix`() {
        val recent = "album:live"
        assertEquals(SearchQuery(recent), SearchInput().replay(recent).effective)
        val artists = SearchInput("  ", SearchScope.ARTISTS).replay(recent)
        assertEquals(recent, artists.query)
        assertEquals(SearchQuery(recent, SearchScope.ARTISTS), artists.effective)
        val songs = SearchInput("SONG:  ", SearchScope.ARTISTS).replay(recent)
        assertEquals("SONG:  album:live", songs.query)
        assertEquals(SearchQuery(recent, SearchScope.SONGS), songs.effective)
        assertEquals(SearchQuery("new", SearchScope.ARTISTS), songs.edit("new").effective)
    }

    @Test
    fun `typing deduplicates equivalent queries but changing the prefix invalidates the old scope`() = runTest {
        val started = mutableListOf<SearchRequest>()
        val coordinator = BrowseSearchCoordinator(backgroundScope) { started += it }
        runCurrent()
        val artistId = coordinator.submitTyping(parseSearchQuery("artist:blue"))!!
        assertNull(coordinator.submitTyping(parseSearchQuery(" blue ", SearchScope.ARTISTS)))
        advanceTimeBy(351)
        assertEquals(artistId, started.single().requestId)

        val albumId = coordinator.submitTyping(parseSearchQuery("album:blue"))!!
        assertFalse(coordinator.isCurrent(artistId))
        advanceTimeBy(351)
        assertEquals(albumId, started.last().requestId)
        assertEquals(SearchQuery("blue", SearchScope.ALBUMS), started.last().query)
    }

    @Test
    fun `immediate scope changes supersede typing and a bare prefix clears without debounce`() = runTest {
        val started = mutableListOf<SearchRequest>()
        val coordinator = BrowseSearchCoordinator(backgroundScope) { started += it }
        runCurrent()
        val pending = coordinator.submitTyping(SearchQuery("blue"))!!
        advanceTimeBy(100)
        val albums = coordinator.submitImmediate(SearchQuery("blue", SearchScope.ALBUMS))
        runCurrent()
        assertFalse(coordinator.isCurrent(pending))
        assertEquals(albums, started.single().requestId)

        val songs = coordinator.submitImmediate(SearchQuery("blue", SearchScope.SONGS))
        assertFalse(coordinator.isCurrent(albums))
        runCurrent()
        assertEquals(songs, started.last().requestId)
        val cleared = coordinator.submitTyping(parseSearchQuery("song:  "))!!
        runCurrent()
        assertTrue(coordinator.isCurrent(cleared))
        assertFalse(coordinator.isCurrent(songs))
        assertEquals("", started.last().query.text)
        advanceTimeBy(400)
        assertEquals(listOf(albums, songs, cleared), started.map { it.requestId })
    }
}
