package org.hdhmc.saki.presentation

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SakiAppSnackbarLayoutTest {
    @Test
    fun settingsAndSearchRemoveCapsuleAndItsSnackbarOffset() {
        val browse = ShellLayout(showSettings = false, isSearchActive = false, capsuleHeight = 72.dp)
        assertTrue(browse.showCapsule)
        assertEquals(72.dp, browse.capsuleOverlayPadding)
        val search = SakiAppUiState(isSearchActive = true).toRootUiState()
        for (layout in listOf(browse.copy(showSettings = true), browse.copy(isSearchActive = search.isSearchActive))) {
            assertFalse(layout.showCapsule)
            assertEquals(0.dp, layout.capsuleOverlayPadding)
            assertEquals(
                24.dp,
                calculateGlobalSnackbarBottomPadding(
                    showNowPlaying = false,
                    showServerManager = false,
                    navBarBottomDp = 24.dp,
                    imeBottomDp = 0.dp,
                    capsuleOverlayPadding = layout.capsuleOverlayPadding,
                ),
            )
        }
    }

    @Test
    fun browseSnackbarClearsMiniPlayerOrImeUsingMaxInsteadOfSum() {
        assertEquals(
            96.dp,
            calculateGlobalSnackbarBottomPadding(
                showNowPlaying = false,
                showServerManager = false,
                navBarBottomDp = 24.dp,
                imeBottomDp = 0.dp,
                capsuleOverlayPadding = 72.dp,
            ),
        )
        assertEquals(
            308.dp,
            calculateGlobalSnackbarBottomPadding(
                showNowPlaying = false,
                showServerManager = false,
                navBarBottomDp = 24.dp,
                imeBottomDp = 300.dp,
                capsuleOverlayPadding = 72.dp,
            ),
        )
    }

    @Test
    fun nowPlayingAndServerManagerUseSurfaceSpecificBottomOffsets() {
        assertEquals(
            32.dp,
            calculateGlobalSnackbarBottomPadding(
                showNowPlaying = true,
                showServerManager = false,
                navBarBottomDp = 24.dp,
                imeBottomDp = 0.dp,
                capsuleOverlayPadding = 72.dp,
            ),
        )
        assertEquals(
            112.dp,
            calculateGlobalSnackbarBottomPadding(
                showNowPlaying = false,
                showServerManager = true,
                navBarBottomDp = 24.dp,
                imeBottomDp = 0.dp,
                capsuleOverlayPadding = 72.dp,
            ),
        )
    }
}
