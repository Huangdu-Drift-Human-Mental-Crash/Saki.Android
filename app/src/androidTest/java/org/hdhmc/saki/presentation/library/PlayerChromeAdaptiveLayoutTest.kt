package org.hdhmc.saki.presentation.library

import android.content.Context
import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import org.hdhmc.saki.R
import org.hdhmc.saki.domain.model.LyricLine
import org.hdhmc.saki.domain.model.PlaybackProgressState
import org.hdhmc.saki.domain.model.SongLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerChromeAdaptiveLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val lyrics = SongLyrics(true, List(60) { LyricLine(it * 1_000L, "Line $it") })
    private val progress = MutableStateFlow(PlaybackProgressState(positionMs = 30_000L))

    @Test
    fun narrowLyricsGiveLocalizedSyncAndCloseSeparateAccessibleTargets() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val chinese = app.createConfigurationContext(
            Configuration(app.resources.configuration).apply { setLocale(Locale.SIMPLIFIED_CHINESE) },
        )
        val sync = chinese.getString(R.string.player_lyrics_return_to_current)
        val close = chinese.getString(R.string.player_close_lyrics)
        val artwork = calculateCompactLandscapeStageMetrics(480.dp, 320.dp).artworkSize
        var overlay by mutableStateOf(false)
        var closed = false
        lateinit var interaction: LyricsInteraction
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            CompositionLocalProvider(
                LocalContext provides chinese,
                LocalResources provides chinese.resources,
                LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f),
            ) {
                interaction = rememberLyricsInteraction(lyrics)
                key(overlay) {
                    val height = if (overlay) 164.dp else artwork
                    SyncedLyricsView(
                        lyrics = lyrics,
                        interaction = interaction,
                        activeLineOffset = lyricsActiveLineOffset(height),
                        playbackProgressFlow = progress,
                        isPlaying = false,
                        onClose = { closed = true },
                        onSeekTo = { error("Unexpected seek") },
                        modifier = Modifier.size(if (overlay) 160.dp else artwork, height).testTag("lyrics"),
                    )
                }
            }
        }
        composeRule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }
        fun assertTargets() {
            val panel = composeRule.onNodeWithTag("lyrics").getBoundsInRoot()
            val targets = listOf(sync, close).map { label ->
                composeRule.onNodeWithContentDescription(label)
                    .assertIsDisplayed().assertHasClickAction()
                    .assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
                    .getBoundsInRoot().also { bounds ->
                        assertTrue(bounds.left >= panel.left && bounds.right <= panel.right)
                        assertTrue(bounds.top >= panel.top && bounds.bottom <= panel.bottom)
                    }
            }
            assertTrue(targets.first().right < targets.last().left)
        }
        assertTargets()
        val manualIndex = composeRule.runOnIdle { interaction.listState.firstVisibleItemIndex }
        composeRule.runOnIdle { overlay = true }
        assertTargets()
        restoration.emulateSavedInstanceStateRestore()
        assertTargets()
        composeRule.runOnIdle { assertEquals(manualIndex, interaction.listState.firstVisibleItemIndex) }
        composeRule.onNodeWithContentDescription(sync).performClick()
        composeRule.runOnIdle { assertFalse(interaction.manual) }
        composeRule.onNodeWithContentDescription(close).performClick()
        composeRule.runOnIdle { assertTrue(closed) }
    }

    @Test
    fun pausedActiveLineRepositionsWhenTheViewportShrinks() {
        var height by mutableStateOf(260.dp)
        composeRule.setContent {
            SyncedLyricsView(
                lyrics = lyrics,
                interaction = rememberLyricsInteraction(lyrics),
                activeLineOffset = lyricsActiveLineOffset(height),
                playbackProgressFlow = progress,
                isPlaying = false,
                onClose = {},
                onSeekTo = {},
                modifier = Modifier.size(200.dp, height),
            )
        }
        val line = composeRule.onNodeWithText("Line 30")
        line.assertHasClickAction().assertHeightIsAtLeast(48.dp)
        val before = line.assertIsDisplayed().getBoundsInRoot()
        composeRule.runOnIdle { height = 128.dp }
        val after = line.assertIsDisplayed().getBoundsInRoot()
        assertTrue(before.top - after.top >= 59.dp)
    }

    @Test
    fun stackedHeaderPreservesMoreTouchTargetAtOneHundredSixtyDp() {
        composeRule.setContent {
            Box(Modifier.width(160.dp)) {
                AdaptiveNowPlayingHeaderLayout(
                    stacked = true,
                    modifier = Modifier.fillMaxWidth(),
                    title = { modifier ->
                        Box(
                            modifier
                                .height(24.dp)
                                .testTag(TITLE_TAG),
                        )
                    },
                    status = { modifier ->
                        Box(
                            modifier
                                .size(width = 120.dp, height = 32.dp)
                                .testTag(STATUS_TAG),
                        )
                    },
                    more = { modifier ->
                        Box(
                            modifier
                                .size(48.dp)
                                .clickable {}
                                .testTag(MORE_TAG),
                        )
                    },
                )
            }
        }

        composeRule.onNodeWithTag(TITLE_TAG).assertWidthIsEqualTo(112.dp)
        composeRule.onNodeWithTag(MORE_TAG)
            .assertWidthIsEqualTo(48.dp)
            .assertHeightIsEqualTo(48.dp)
            .assertHasClickAction()
        composeRule.onNodeWithTag(STATUS_TAG).assertWidthIsEqualTo(120.dp)
    }

    @Test
    fun stackedIdentityControlsPreserveAllTouchTargetsAtOneHundredSixtyDp() {
        composeRule.setContent {
            Box(Modifier.width(160.dp)) {
                AdaptiveNowPlayingIdentityControlsLayout(
                    stacked = true,
                    modifier = Modifier.fillMaxWidth(),
                    identity = { modifier ->
                        Box(
                            modifier
                                .height(40.dp)
                                .testTag(IDENTITY_TAG),
                        )
                    },
                    controls = { modifier ->
                        Row(
                            modifier = modifier,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            repeat(3) { index ->
                                Box(
                                    Modifier
                                        .size(48.dp)
                                        .clickable {}
                                        .testTag("$CONTROL_TAG_PREFIX$index"),
                                )
                            }
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithTag(IDENTITY_TAG).assertWidthIsEqualTo(160.dp)
        repeat(3) { index ->
            composeRule.onNodeWithTag("$CONTROL_TAG_PREFIX$index")
                .assertWidthIsEqualTo(48.dp)
                .assertHeightIsEqualTo(48.dp)
                .assertHasClickAction()
        }
    }

    @Test
    fun artworkStageMatchesArtworkAndLyricsBoundsInNonSquareContainers() {
        var stageWidth by mutableStateOf(360.dp)
        var stageHeight by mutableStateOf(260.dp)

        composeRule.setContent {
            NowPlayingArtworkStage(
                modifier = Modifier
                    .size(width = stageWidth, height = stageHeight)
                    .testTag(STAGE_TAG),
                artwork = { modifier ->
                    Box(modifier.testTag(ARTWORK_TAG))
                },
                overlay = { modifier ->
                    Box(modifier.testTag(OVERLAY_TAG))
                },
            )
        }

        fun assertCenteredSquareBounds() {
            val stageBounds = composeRule.onNodeWithTag(STAGE_TAG).getBoundsInRoot()
            val artworkBounds = composeRule.onNodeWithTag(ARTWORK_TAG)
                .assertWidthIsEqualTo(260.dp)
                .assertHeightIsEqualTo(260.dp)
                .getBoundsInRoot()
            val overlayBounds = composeRule.onNodeWithTag(OVERLAY_TAG)
                .assertWidthIsEqualTo(260.dp)
                .assertHeightIsEqualTo(260.dp)
                .getBoundsInRoot()

            assertEquals(artworkBounds, overlayBounds)
            assertEquals(
                ((stageBounds.left + stageBounds.right) / 2f).value,
                ((artworkBounds.left + artworkBounds.right) / 2f).value,
                0.5f,
            )
            assertEquals(
                ((stageBounds.top + stageBounds.bottom) / 2f).value,
                ((artworkBounds.top + artworkBounds.bottom) / 2f).value,
                0.5f,
            )
        }

        // Wide-short container (portrait wide stage)
        assertCenteredSquareBounds()

        // Narrow-tall container
        composeRule.runOnIdle {
            stageWidth = 260.dp
            stageHeight = 360.dp
        }
        assertCenteredSquareBounds()
    }

    private companion object {
        const val STAGE_TAG = "artwork-stage"
        const val ARTWORK_TAG = "artwork-stage-artwork"
        const val OVERLAY_TAG = "artwork-stage-overlay"
        const val TITLE_TAG = "narrow-header-title"
        const val STATUS_TAG = "narrow-header-status"
        const val MORE_TAG = "narrow-header-more"
        const val IDENTITY_TAG = "narrow-track-identity"
        const val CONTROL_TAG_PREFIX = "narrow-secondary-control-"
    }
}
