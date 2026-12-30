package org.hdhmc.saki.presentation.library

import androidx.compose.ui.unit.dp
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.LyricLine
import org.hdhmc.saki.domain.model.PlaybackQueueItem
import org.hdhmc.saki.domain.model.RepeatModeSetting
import org.hdhmc.saki.domain.model.WordCue
import org.hdhmc.saki.presentation.labelRes
import org.hdhmc.saki.ui.theme.DefaultSakiVisualTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerChromeInteractionTest {
    @Test
    fun repeatCycleUsesDistinctLocalizedStateLabels() {
        val modes = generateSequence(RepeatModeSetting.OFF) { it.next() }.take(4)
        assertEquals(
            listOf(R.string.player_repeat_off, R.string.player_repeat_all, R.string.player_repeat_one, R.string.player_repeat_off),
            modes.map { it.labelRes() }.toList(),
        )
    }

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
    fun restingMiniPlayerTokensAreOpaque() {
        val visuals = DefaultSakiVisualTokens
        assertEquals(1f, visuals.miniPlayerRestingAlpha * visuals.nowPlayingCapsuleContainerAlpha, 0f)
        assertTrue(visuals.miniPlayerScrollingAlpha < visuals.miniPlayerRestingAlpha)
        assertTrue(visuals.miniPlayerFastScrollingAlpha < visuals.miniPlayerScrollingAlpha)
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
    fun lyricsStayOnArtworkInCompactLandscapeAndMoveBesideTransportOnResize() {
        assertEquals(NowPlayingLyricsPlacement.Artwork, nowPlayingLyricsPlacement(480.dp, 320.dp))
        assertEquals(NowPlayingLyricsPlacement.BesideTransport, nowPlayingLyricsPlacement(480.dp, 319.dp))
        assertEquals(NowPlayingLyricsPlacement.BesideTransport, nowPlayingLyricsPlacement(479.dp, 320.dp))
        assertEquals(NowPlayingLyricsPlacement.BesideTransport, nowPlayingLyricsPlacement(720.dp, 260.dp))
        assertEquals(NowPlayingLyricsPlacement.Artwork, nowPlayingLyricsPlacement(360.dp, 640.dp))
        assertEquals(NowPlayingLyricsPlacement.Artwork, nowPlayingLyricsPlacement(1152.dp, 720.dp))
    }

    @Test
    fun veryShortOrNarrowWindowsUseAnOverlayInsteadOfSqueezingTransport() {
        assertEquals(NowPlayingLyricsPlacement.BesideTransport, nowPlayingLyricsPlacement(424.dp, 144.dp))
        assertEquals(NowPlayingLyricsPlacement.Overlay, nowPlayingLyricsPlacement(423.dp, 144.dp))
        assertEquals(NowPlayingLyricsPlacement.Overlay, nowPlayingLyricsPlacement(720.dp, 143.dp))
        assertEquals(NowPlayingLyricsPlacement.Overlay, nowPlayingLyricsPlacement(200.dp, 180.dp))
        assertEquals(0.dp, lyricsActiveLineOffset(80.dp))
        assertEquals(20.dp, lyricsActiveLineOffset(128.dp))
        assertEquals(80.dp, lyricsActiveLineOffset(300.dp))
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

    @Test
    fun miniPlayerHidesPreviousButtonOnCompactPhoneWidths() {
        assertFalse(showMiniPlayerPreviousButton(332.dp))
        assertFalse(showMiniPlayerPreviousButton(359.dp))
        assertTrue(showMiniPlayerPreviousButton(360.dp))
        assertTrue(showMiniPlayerPreviousButton(384.dp))
        assertTrue(showMiniPlayerPreviousButton(520.dp))
    }

    @Test
    fun pendingSeekHoldsSliderUntilPlayerCatchesUp() {
        assertFalse(
            shouldAcceptPlaybackProgressPosition(
                isDragging = true,
                pendingSeekPositionMs = null,
                incomingPositionMs = 10_000L,
            ),
        )
        assertFalse(
            shouldAcceptPlaybackProgressPosition(
                isDragging = false,
                pendingSeekPositionMs = 60_000L,
                incomingPositionMs = 15_000L,
            ),
        )
        assertTrue(
            shouldAcceptPlaybackProgressPosition(
                isDragging = false,
                pendingSeekPositionMs = 60_000L,
                incomingPositionMs = 59_500L,
            ),
        )
        assertTrue(
            shouldAcceptPlaybackProgressPosition(
                isDragging = false,
                pendingSeekPositionMs = null,
                incomingPositionMs = 15_000L,
            ),
        )
    }

    @Test
    fun queueItemKeysAreUniqueForDuplicateSongsAndFallBackToSongId() {
        val queue = listOf(
            sampleQueueItem(mediaId = "s1", songId = "s1"),
            sampleQueueItem(mediaId = "s2", songId = "s2"),
            sampleQueueItem(mediaId = "s1", songId = "s1"),
            sampleQueueItem(mediaId = "", songId = "s3"),
        )

        assertEquals(listOf("s1#0", "s2#0", "s1#1", "s3#0"), buildQueueItemKeys(queue))
    }

    @Test
    fun activeLyricLineIndexReturnsMinusOneDuringIntroAndEmptyLyrics() {
        val lines = listOf(
            LyricLine(startMs = 5_000L, text = "First"),
            LyricLine(startMs = 10_000L, text = "Second"),
        )

        assertEquals(-1, emptyList<LyricLine>().activeLyricLineIndex(0L))
        assertEquals(-1, lines.activeLyricLineIndex(2_000L))
        assertEquals(0, lines.activeLyricLineIndex(5_000L))
        assertEquals(0, lines.activeLyricLineIndex(9_999L))
        assertEquals(1, lines.activeLyricLineIndex(10_000L))
        assertEquals(1, lines.activeLyricLineIndex(25_000L))
    }

    @Test
    fun karaokeHighlightCharProgressUsesWordCuesAndHandlesEmptyWordsSafely() {
        val lineText = "Hello world"
        val words = listOf(
            WordCue(startMs = 1_000L, text = "Hello"),
            WordCue(startMs = 1_600L, text = "world"),
        )
        val wordRanges = buildKaraokeWordRanges(lineText = lineText, words = words)

        // Halfway through "Hello" (5 chars) -> 2.5 chars.
        assertEquals(
            2.5f,
            calculateKaraokeHighlightCharProgress(
                lineLength = lineText.length,
                wordRanges = wordRanges,
                lineStartMs = 1_000L,
                lineDurationMs = 1_200L,
                positionMs = 1_300L,
            ),
            0.05f,
        )
        // Start of "world" at char index 6.
        assertEquals(
            6.0f,
            calculateKaraokeHighlightCharProgress(
                lineLength = lineText.length,
                wordRanges = wordRanges,
                lineStartMs = 1_000L,
                lineDurationMs = 1_200L,
                positionMs = 1_600L,
            ),
            0.05f,
        )
        // Empty word list falls back cleanly to linear progress without throwing.
        assertEquals(
            5.5f,
            calculateKaraokeHighlightCharProgress(
                lineLength = lineText.length,
                wordRanges = buildKaraokeWordRanges(lineText = lineText, words = emptyList()),
                lineStartMs = 1_000L,
                lineDurationMs = 1_000L,
                positionMs = 1_500L,
            ),
            0.05f,
        )
    }

    @Test
    fun previousVisualSkipRunsAtStartOrWithinRestartThresholdOnly() {
        assertTrue(
            shouldRequestVisualPreviousSkip(
                positionMs = 0L,
                isPlaying = true,
                hasPendingVisualSkip = false,
            ),
        )
        assertTrue(
            shouldRequestVisualPreviousSkip(
                positionMs = MAX_SEEK_TO_PREVIOUS_POSITION_MS - PREVIOUS_SKIP_PROGRESS_POLL_HEADROOM_MS,
                isPlaying = true,
                hasPendingVisualSkip = false,
            ),
        )
        assertFalse(
            shouldRequestVisualPreviousSkip(
                positionMs = MAX_SEEK_TO_PREVIOUS_POSITION_MS - PREVIOUS_SKIP_PROGRESS_POLL_HEADROOM_MS + 1L,
                isPlaying = true,
                hasPendingVisualSkip = false,
            ),
        )
        assertFalse(
            shouldRequestVisualPreviousSkip(
                positionMs = MAX_SEEK_TO_PREVIOUS_POSITION_MS,
                isPlaying = true,
                hasPendingVisualSkip = false,
            ),
        )
        assertFalse(
            shouldRequestVisualPreviousSkip(
                positionMs = 45_000L,
                isPlaying = true,
                hasPendingVisualSkip = false,
            ),
        )
        assertTrue(
            shouldRequestVisualPreviousSkip(
                positionMs = MAX_SEEK_TO_PREVIOUS_POSITION_MS,
                isPlaying = false,
                hasPendingVisualSkip = false,
            ),
        )
        assertFalse(
            shouldRequestVisualPreviousSkip(
                positionMs = MAX_SEEK_TO_PREVIOUS_POSITION_MS + 1L,
                isPlaying = false,
                hasPendingVisualSkip = false,
            ),
        )
    }

    @Test
    fun previousVisualSkipStillRunsWhenChainingPendingSkip() {
        assertTrue(
            shouldRequestVisualPreviousSkip(
                positionMs = 45_000L,
                isPlaying = true,
                hasPendingVisualSkip = true,
            ),
        )
    }

    private fun sampleQueueItem(mediaId: String, songId: String) = PlaybackQueueItem(
        mediaId = mediaId,
        songId = songId,
        title = "Title $songId",
        artist = "Artist",
        artistId = "a1",
        album = "Album",
        albumId = "al1",
        artworkUri = null,
        serverId = 1L,
        coverArtId = null,
        coverArtPath = null,
        localPath = null,
        qualityLabel = "Original",
        isCached = false,
    )
}
