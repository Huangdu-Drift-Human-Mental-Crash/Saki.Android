package org.hdhmc.saki.presentation.library

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerChromeInteractionTest {
    @Test
    fun accessibilityPagerScrollArmsAndSelectsPlaybackPage() {
        val armed = shouldArmArtworkPagerNavigation(
            isScrollInProgress = true,
            isProgrammaticSync = false,
        )

        assertTrue(armed)
        assertEquals(
            2,
            settledArtworkPagerSelection(
                page = 2,
                currentPlaybackIndex = 1,
                queueSize = 4,
                userNavigationArmed = armed,
            ),
        )
    }

    @Test
    fun resizePageChangeDoesNotSelectPlaybackPage() {
        val armed = shouldArmArtworkPagerNavigation(
            isScrollInProgress = false,
            isProgrammaticSync = false,
        )

        assertFalse(armed)
        assertNull(
            settledArtworkPagerSelection(
                page = 2,
                currentPlaybackIndex = 1,
                queueSize = 4,
                userNavigationArmed = armed,
            ),
        )
    }

    @Test
    fun programmaticPagerScrollDoesNotArmUserSelection() {
        assertFalse(
            shouldArmArtworkPagerNavigation(
                isScrollInProgress = true,
                isProgrammaticSync = true,
            ),
        )
    }

    @Test
    fun miniPlayerKeepsPhonePortraitWidthUnconstrained() {
        assertNull(calculateMiniPlayerMaxWidth(430.dp, 900.dp))
    }

    @Test
    fun miniPlayerUsesCompactWidthInShortLandscapeWindows() {
        assertEquals(500.dp, calculateMiniPlayerMaxWidth(500.dp, 400.dp))
        assertEquals(520.dp, calculateMiniPlayerMaxWidth(599.dp, 400.dp))
        assertEquals(520.dp, calculateMiniPlayerMaxWidth(600.dp, 400.dp))
        assertEquals(520.dp, calculateMiniPlayerMaxWidth(869.dp, 400.dp))
    }

    @Test
    fun miniPlayerScalesDownOnHdLandscapeWindows() {
        assertEquals(544.dp, calculateMiniPlayerMaxWidth(800.dp, 500.dp))
        assertEquals(680.dp, calculateMiniPlayerMaxWidth(1_280.dp, 800.dp))
    }

    @Test
    fun miniPlayerLeavesSideSpaceOnTabletPortraitWindows() {
        assertEquals(640.dp, calculateMiniPlayerMaxWidth(720.dp, 1_152.dp))
    }

    @Test
    fun compactLandscapeKeepsMinimumControlBoundsAtFiveHundredByFourHundred() {
        assertTrue(supportsCompactLandscapeNowPlayingLayout(500.dp, 400.dp))
        val metrics = calculateCompactLandscapeStageMetrics(500.dp, 400.dp)

        assertTrue(metrics.artworkSize > 0.dp)
        assertTrue(metrics.controlWidth >= 280.dp)
        assertTrue(metrics.controlHeight >= 280.dp)
    }

    @Test
    fun nearSquareWindowDoesNotEnterLargeScreenLayout() {
        assertFalse(supportsLargeScreenNowPlayingLayout(601.dp, 600.dp))
        assertTrue(supportsCompactLandscapeNowPlayingLayout(601.dp, 600.dp))
        val metrics = calculateCompactLandscapeStageMetrics(601.dp, 600.dp)

        assertTrue(metrics.controlWidth >= 280.dp)
        assertTrue(metrics.controlHeight >= 280.dp)
    }

    @Test
    fun tabletWindowUsesLargeScreenLayout() {
        assertTrue(supportsLargeScreenNowPlayingLayout(1152.dp, 720.dp))
    }

    @Test
    fun controlPriorityTransportAdaptsAtNarrowWindowBoundaries() {
        assertEquals(
            NowPlayingTransportLayout.Standard,
            controlPriorityNowPlayingTransportLayout(296.dp),
        )
        assertEquals(
            NowPlayingTransportLayout.CompactIconOnly,
            controlPriorityNowPlayingTransportLayout(280.dp),
        )
        assertEquals(
            NowPlayingTransportLayout.CompactIconOnly,
            controlPriorityNowPlayingTransportLayout(248.dp),
        )
        assertEquals(
            NowPlayingTransportLayout.Stacked,
            controlPriorityNowPlayingTransportLayout(200.dp),
        )
    }

    @Test
    fun resizingIntoControlPriorityLayoutDismissesLyrics() {
        assertTrue(
            shouldDismissLyricsForControlPriorityLayout(
                showLyrics = true,
                useControlPriorityLayout = true,
            ),
        )
        assertFalse(
            shouldDismissLyricsForControlPriorityLayout(
                showLyrics = true,
                useControlPriorityLayout = false,
            ),
        )
        assertFalse(
            shouldDismissLyricsForControlPriorityLayout(
                showLyrics = false,
                useControlPriorityLayout = true,
            ),
        )
    }

    @Test
    fun nowPlayingAutoScrollTracksRuntimeMotionScale() {
        assertTrue(nowPlayingAutoScrollEnabled(1f))
        assertTrue(nowPlayingAutoScrollEnabled(0.5f))
        assertFalse(nowPlayingAutoScrollEnabled(0f))
    }

    @Test
    fun nowPlayingAutoScrollUsesSharedVelocityAndMinimumDuration() {
        assertEquals(1_000, nowPlayingAutoScrollDurationMillis(distancePx = 32, speedPxPerMs = 0.032f))
        assertEquals(350, nowPlayingAutoScrollDurationMillis(distancePx = 1, speedPxPerMs = 0.032f))
        assertEquals(350, nowPlayingAutoScrollDurationMillis(distancePx = 32, speedPxPerMs = 0f))
    }

    @Test
    fun tooNarrowLandscapeFallsBackToControlPriorityLayout() {
        assertFalse(supportsLargeScreenNowPlayingLayout(450.dp, 400.dp))
        assertFalse(supportsCompactLandscapeNowPlayingLayout(450.dp, 400.dp))
    }

    @Test
    fun portraitQueueSheetAnchorsClampSafelyAcrossWindowHeights() {
        val normal = calculatePortraitQueueSheetAnchors(fullHeightPx = 1000f, minExpandedOffsetPx = 140f)
        assertEquals(140f, normal.expandedOffsetPx, 0.01f)
        assertEquals(500f, normal.partialOffsetPx, 0.01f)
        assertEquals(1000f, normal.hiddenOffsetPx, 0.01f)

        val tiny = calculatePortraitQueueSheetAnchors(fullHeightPx = 200f, minExpandedOffsetPx = 140f)
        assertEquals(50f, tiny.expandedOffsetPx, 0.01f)
        assertEquals(100f, tiny.partialOffsetPx, 0.01f)
        assertEquals(200f, tiny.hiddenOffsetPx, 0.01f)
    }

    @Test
    fun portraitQueueSheetSettleTargetHandlesOutOfBoundsOffsetAfterResize() {
        val anchors = calculatePortraitQueueSheetAnchors(fullHeightPx = 600f, minExpandedOffsetPx = 100f)

        assertEquals(
            QueueSheetAnchor.Expanded,
            resolveQueueSheetSettleTarget(
                offsetY = 20f,
                velocityY = 0f,
                velocityThresholdPx = 300f,
                anchors = anchors,
            ),
        )
        assertEquals(
            QueueSheetAnchor.Hidden,
            resolveQueueSheetSettleTarget(
                offsetY = 1200f,
                velocityY = 0f,
                velocityThresholdPx = 300f,
                anchors = anchors,
            ),
        )
        assertEquals(
            QueueSheetAnchor.Expanded,
            resolveQueueSheetSettleTarget(
                offsetY = 280f,
                velocityY = -400f,
                velocityThresholdPx = 300f,
                anchors = anchors,
            ),
        )
        assertEquals(
            QueueSheetAnchor.Hidden,
            resolveQueueSheetSettleTarget(
                offsetY = 350f,
                velocityY = 400f,
                velocityThresholdPx = 300f,
                anchors = anchors,
            ),
        )
    }

    @Test
    fun portraitQueueSheetMeasuredHeightTracksVisibleRegionFromPartialToExpanded() {
        val anchors = calculatePortraitQueueSheetAnchors(fullHeightPx = 800f, minExpandedOffsetPx = 100f)

        // At Partial (offset 400), sheet height matches the visible 400px bottom half.
        assertEquals(
            400,
            calculatePortraitQueueSheetMeasuredHeightPx(
                fullHeightPx = 800f,
                offsetY = anchors.partialOffsetPx,
                anchors = anchors,
                maxHeightPx = 800,
            ),
        )
        // Midway to Expanded (offset 250), sheet height grows to the visible 550px region.
        assertEquals(
            550,
            calculatePortraitQueueSheetMeasuredHeightPx(
                fullHeightPx = 800f,
                offsetY = 250f,
                anchors = anchors,
                maxHeightPx = 800,
            ),
        )
        // At Expanded (offset 100), sheet height fills the visible 700px region.
        assertEquals(
            700,
            calculatePortraitQueueSheetMeasuredHeightPx(
                fullHeightPx = 800f,
                offsetY = anchors.expandedOffsetPx,
                anchors = anchors,
                maxHeightPx = 800,
            ),
        )
        // Below Partial (during enter/dismiss), height stays at Partial (400px) so header never squishes.
        assertEquals(
            400,
            calculatePortraitQueueSheetMeasuredHeightPx(
                fullHeightPx = 800f,
                offsetY = 750f,
                anchors = anchors,
                maxHeightPx = 800,
            ),
        )
    }
}
