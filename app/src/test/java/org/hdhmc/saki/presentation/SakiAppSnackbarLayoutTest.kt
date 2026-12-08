package org.hdhmc.saki.presentation

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class SakiAppSnackbarLayoutTest {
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
        // When search IME opens above the mini player, snackbar rests directly above the keyboard.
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
