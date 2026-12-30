package org.hdhmc.saki.presentation

import org.hdhmc.saki.domain.model.LyricLine
import org.hdhmc.saki.domain.model.SongLyrics
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingLyricsStateTest {
    @Test
    fun matchesRequiresNonNullServerAndExactTrackIdentity() {
        val lyrics = SongLyrics(synced = true, lines = listOf(LyricLine(0L, "line")))
        val state = NowPlayingLyricsState(serverId = 1L, songId = "song-a", lyrics = lyrics, isLoading = false)

        assertTrue(state.matches(1L, "song-a"))
        assertFalse(state.matches(2L, "song-a"))
        assertFalse(state.matches(1L, "song-b"))
        assertFalse(state.matches(null, "song-a"))
        assertFalse(NowPlayingLyricsState().matches(null, "song-a"))
    }
}
