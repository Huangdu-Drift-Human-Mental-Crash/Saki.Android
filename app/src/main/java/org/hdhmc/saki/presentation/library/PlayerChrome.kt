package org.hdhmc.saki.presentation.library

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.util.lerp
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.score.Score
import org.hdhmc.saki.R
import org.hdhmc.saki.presentation.EndpointProbeInfo
import org.hdhmc.saki.presentation.asString
import org.hdhmc.saki.presentation.labelRes
import org.hdhmc.saki.presentation.obscuredByOverlay
import org.hdhmc.saki.presentation.predictiveBackMotion
import org.hdhmc.saki.domain.model.ArtistRef
import org.hdhmc.saki.domain.model.LyricLine
import org.hdhmc.saki.domain.model.PlaybackQueueItem
import org.hdhmc.saki.domain.model.PlaybackProgressState
import org.hdhmc.saki.domain.model.PlaybackRuntimeInfo
import org.hdhmc.saki.domain.model.PlaybackSessionState
import org.hdhmc.saki.domain.model.QueueOccurrence
import org.hdhmc.saki.domain.model.RepeatModeSetting
import org.hdhmc.saki.domain.model.ServerConfig
import org.hdhmc.saki.domain.model.SongLyrics
import org.hdhmc.saki.domain.model.WordCue
import org.hdhmc.saki.ui.theme.LocalSakiPaletteStyle
import org.hdhmc.saki.ui.theme.SakiTheme
import org.hdhmc.saki.ui.theme.rememberSakiExpressiveColorScheme
import java.io.File
import coil3.imageLoader
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun NowPlayingCapsule(
    track: PlaybackQueueItem?,
    showPauseButton: Boolean,
    currentServer: ServerConfig?,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipToPrevious: () -> Unit,
    onSkipToNext: () -> Unit,
    playbackProgressFlow: StateFlow<PlaybackProgressState>? = null,
    prewarmDynamicColors: Boolean = false,
    isContentScrolling: Boolean = false,
    isFastScrolling: Boolean = false,
) {
    val visuals = SakiTheme.visuals
    val haptic = LocalHapticFeedback.current
    var lastTrack by remember { mutableStateOf(track) }
    LaunchedEffect(track) {
        if (track != null) lastTrack = track
    }
    // Warm the current track's artwork color into the cache while the mini player is
    // shown, so opening Now Playing finds it ready instead of animating from the theme
    // fallback to the artwork accent on first view.
    if (prewarmDynamicColors) {
        val prewarmContext = LocalContext.current.applicationContext
        LaunchedEffect(track?.songId) {
            val model = track?.queueArtworkModel(currentServer) ?: return@LaunchedEffect
            prewarmArtworkPresentation(prewarmContext, model)
        }
    }
    val capsuleContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = visuals.nowPlayingCapsuleContainerAlpha,
    )
    val capsuleAlpha by animateFloatAsState(
        targetValue = when {
            isFastScrolling -> visuals.miniPlayerFastScrollingAlpha
            isContentScrolling -> visuals.miniPlayerScrollingAlpha
            else -> visuals.miniPlayerRestingAlpha
        },
        animationSpec = tween(
            durationMillis = if (isFastScrolling || isContentScrolling) {
                MINI_PLAYER_FADE_OUT_DURATION_MS
            } else {
                MINI_PLAYER_FADE_IN_DURATION_MS
            },
            easing = if (isFastScrolling || isContentScrolling) {
                FastOutLinearInEasing
            } else {
                LinearOutSlowInEasing
            },
        ),
        label = "miniPlayerAlpha",
    )
    val elevation by animateDpAsState(
        targetValue = if (showPauseButton) 4.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "capsuleElevation",
    )
    val onExpandState = rememberUpdatedState(onExpand)
    val onSkipToPreviousState = rememberUpdatedState(onSkipToPrevious)
    val onSkipToNextState = rememberUpdatedState(onSkipToNext)
    val hapticState = rememberUpdatedState(haptic)
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val animatedDragX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "miniPlayerDragX",
    )
    val animatedDragY by animateFloatAsState(
        targetValue = dragOffsetY,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "miniPlayerDragY",
    )

    AnimatedVisibility(
        visible = track != null,
        enter = fadeIn(tween(180)) + slideInVertically(
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            initialOffsetY = { it / 2 },
        ),
        exit = fadeOut(tween(160)) + slideOutVertically(
            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
            targetOffsetY = { it / 2 },
        ),
    ) {
        val displayedTrack = track ?: lastTrack ?: return@AnimatedVisibility
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val capsuleMaxWidth = calculateMiniPlayerMaxWidth(maxWidth, maxHeight)
            val showPreviousButton = showMiniPlayerPreviousButton(maxWidth)
            val compactCapsule = !showPreviousButton
            val previousActionLabel = stringResource(R.string.player_previous)
            val nextActionLabel = stringResource(R.string.player_next)

            Card(
                onClick = onExpand,
                enabled = track != null && !isFastScrolling,
                modifier = Modifier
                    .then(
                        capsuleMaxWidth?.let { Modifier.widthIn(max = it) } ?: Modifier,
                    )
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = capsuleAlpha
                        translationX = animatedDragX
                        translationY = animatedDragY
                    }
                    .then(
                        if (track != null && !isFastScrolling) {
                            Modifier.semantics {
                                customActions = buildList {
                                    if (!showPreviousButton) {
                                        add(
                                            CustomAccessibilityAction(previousActionLabel) {
                                                onSkipToPreviousState.value()
                                                true
                                            },
                                        )
                                        add(
                                            CustomAccessibilityAction(nextActionLabel) {
                                                onSkipToNextState.value()
                                                true
                                            },
                                        )
                                    }
                                }
                            }
                        } else {
                            Modifier
                        },
                    )
                    .pointerInput(track != null, isFastScrolling) {
                        if (track == null || isFastScrolling) return@pointerInput
                        val expandThresholdPx = 64.dp.toPx()
                        val skipThresholdPx = 56.dp.toPx()
                        val maxDragUpPx = 20.dp.toPx()
                        val maxDragSidePx = 28.dp.toPx()
                        val velocityThresholdDpPerSecond = 300f
                        val slop = viewConfiguration.touchSlop

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var totalX = 0f
                            var totalY = 0f
                            var lockedAxis = 0 // 0 = undecided, 1 = horizontal, 2 = vertical
                            val dragStartedAtNanos = System.nanoTime()
                            var didTrigger = false

                            try {
                                drag(down.id) { change ->
                                    val delta = change.positionChange()
                                    totalX += delta.x
                                    totalY += delta.y
                                    if (lockedAxis == 0 && (abs(totalX) > slop || abs(totalY) > slop)) {
                                        lockedAxis = if (abs(totalX) > abs(totalY)) 1 else 2
                                    }
                                    if (lockedAxis == 2) {
                                        // Consume both upward and downward drags once locked to vertical
                                        // so releasing a downward drag doesn't fire Card.onClick.
                                        change.consume()
                                        if (totalY < 0f) {
                                            dragOffsetY = (totalY * 0.28f).coerceIn(-maxDragUpPx, 0f)
                                            if (!didTrigger && -totalY >= expandThresholdPx) {
                                                didTrigger = true
                                                dragOffsetY = 0f
                                                onExpandState.value()
                                            }
                                        } else {
                                            dragOffsetY = 0f
                                        }
                                    } else if (lockedAxis == 1) {
                                        change.consume()
                                        dragOffsetX = (totalX * 0.25f).coerceIn(-maxDragSidePx, maxDragSidePx)
                                    }
                                }
                                if (!didTrigger) {
                                    val elapsedSeconds = (System.nanoTime() - dragStartedAtNanos) / 1_000_000_000f
                                    if (lockedAxis == 2 && totalY < 0f && elapsedSeconds > 0f) {
                                        val upwardVelocityDp = ((-totalY) / elapsedSeconds).toDp().value
                                        if (upwardVelocityDp >= velocityThresholdDpPerSecond) {
                                            onExpandState.value()
                                        }
                                    } else if (lockedAxis == 1) {
                                        val horizontalVelocityDp = if (elapsedSeconds > 0f) {
                                            (abs(totalX) / elapsedSeconds).toDp().value
                                        } else {
                                            0f
                                        }
                                        if (abs(totalX) >= skipThresholdPx ||
                                            horizontalVelocityDp >= velocityThresholdDpPerSecond
                                        ) {
                                            hapticState.value.performHapticFeedback(
                                                HapticFeedbackType.GestureThresholdActivate,
                                            )
                                            if (totalX < 0f) {
                                                onSkipToNextState.value()
                                            } else {
                                                onSkipToPreviousState.value()
                                            }
                                        }
                                    }
                                }
                            } finally {
                                dragOffsetX = 0f
                                dragOffsetY = 0f
                            }
                        }
                    },
                shape = RoundedCornerShape(visuals.miniPlayerContainerCornerRadius),
                colors = CardDefaults.cardColors(
                    containerColor = capsuleContainerColor,
                    disabledContainerColor = capsuleContainerColor,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = elevation),
                border = BorderStroke(Dp.Hairline, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (compactCapsule) 10.dp else 12.dp)
                            .padding(top = 6.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = visuals.miniPlayerHandleWidth, height = 3.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                        alpha = visuals.miniPlayerHandleAlpha,
                                    ),
                                    shape = RoundedCornerShape(100),
                                ),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(if (compactCapsule) 8.dp else 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AnimatedContent(
                                targetState = displayedTrack.queueArtworkModel(currentServer),
                                transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) },
                                label = "capsule-artwork",
                            ) { model ->
                                ArtworkCard(
                                    model = model,
                                    contentDescription = null,
                                    modifier = Modifier.size(46.dp),
                                    cornerRadiusDp = visuals.miniPlayerArtworkCornerRadius.value.roundToInt(),
                                    requestSizePx = THUMBNAIL_COVER_ART_SIZE_PX,
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = displayedTrack.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = listOfNotNull(displayedTrack.artist, displayedTrack.album).joinToString(" • "),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (showPreviousButton) {
                                MiniPlayerIconButton(
                                    icon = Icons.Rounded.SkipPrevious,
                                    contentDescription = stringResource(R.string.player_previous),
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                        onSkipToPrevious()
                                    },
                                    enabled = track != null && !isFastScrolling,
                                )
                            }
                            MiniPlayerIconButton(
                                icon = if (showPauseButton) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (showPauseButton) {
                                    stringResource(R.string.player_pause)
                                } else {
                                    stringResource(R.string.player_play)
                                },
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    onPlayPause()
                                },
                                enabled = track != null && !isFastScrolling,
                                primary = true,
                            )
                            MiniPlayerIconButton(
                                icon = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.player_next),
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    onSkipToNext()
                                },
                                enabled = track != null && !isFastScrolling,
                            )
                        }
                    }
                    if (playbackProgressFlow != null) {
                        MiniPlayerProgressBar(
                            playbackProgressFlow = playbackProgressFlow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = visuals.miniPlayerContainerCornerRadius / 2)
                                .height(2.5.dp),
                        )
                    }
                }
            }
        }
    }
}

internal fun showMiniPlayerPreviousButton(availableWidth: Dp): Boolean = availableWidth >= 360.dp

@Composable
private fun MiniPlayerProgressBar(
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    modifier: Modifier = Modifier,
) {
    val progressState by playbackProgressFlow.collectAsStateWithLifecycle()
    val fraction = if (progressState.durationMs > 0L) {
        (progressState.positionMs.toFloat() / progressState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
    val activeColor = MaterialTheme.colorScheme.primary
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier = modifier.drawBehind {
            val radius = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(color = trackColor, cornerRadius = radius)
            if (fraction > 0f) {
                val activeWidth = size.width * fraction
                val topLeftX = if (isRtl) size.width - activeWidth else 0f
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(topLeftX, 0f),
                    size = Size(activeWidth, size.height),
                    cornerRadius = radius,
                )
            }
        },
    )
}

@Composable
private fun MiniPlayerIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean,
    primary: Boolean = false,
) {
    val visuals = SakiTheme.visuals
    if (visuals.miniPlayerControlContainerAlpha <= 0f && (!primary || visuals.miniPlayerPrimaryControlContainerAlpha <= 0f)) {
        IconButton(onClick = onClick, enabled = enabled) {
            Icon(imageVector = icon, contentDescription = contentDescription)
        }
    } else {
        val isPrimary = primary && visuals.miniPlayerPrimaryControlContainerAlpha > 0f
        PressScaleIconButton(
            icon = icon,
            contentDescription = contentDescription,
            onClick = onClick,
            compact = true,
            tint = if (isPrimary) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            containerColor = if (isPrimary) {
                MaterialTheme.colorScheme.primaryContainer.copy(
                    alpha = visuals.miniPlayerPrimaryControlContainerAlpha,
                )
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest.copy(
                    alpha = visuals.miniPlayerControlContainerAlpha,
                )
            },
            cornerRadius = if (isPrimary) {
                visuals.miniPlayerPrimaryControlSize / 2f
            } else {
                visuals.miniPlayerControlCornerRadius
            },
            iconSize = if (isPrimary) {
                visuals.miniPlayerPrimaryControlIconSize
            } else {
                visuals.miniPlayerControlIconSize
            },
            buttonSize = if (isPrimary) {
                visuals.miniPlayerPrimaryControlSize
            } else {
                48.dp
            },
            containerSize = if (isPrimary) {
                visuals.miniPlayerPrimaryControlSize
            } else {
                visuals.miniPlayerControlVisibleSize
            },
            enabled = enabled,
        )
    }
}

@Composable
internal fun AdaptiveNowPlayingHeaderLayout(
    stacked: Boolean,
    modifier: Modifier = Modifier,
    title: @Composable (Modifier) -> Unit,
    status: @Composable (Modifier) -> Unit,
    more: (@Composable (Modifier) -> Unit)? = null,
) {
    if (stacked) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                title(Modifier.weight(1f))
                more?.invoke(Modifier)
            }
            status(Modifier.align(Alignment.End))
        }
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            title(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                status(Modifier)
                more?.invoke(Modifier)
            }
        }
    }
}

@Composable
internal fun AdaptiveNowPlayingIdentityControlsLayout(
    stacked: Boolean,
    modifier: Modifier = Modifier,
    identity: @Composable (Modifier) -> Unit,
    controls: @Composable (Modifier) -> Unit,
) {
    if (stacked) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            identity(Modifier.fillMaxWidth())
            controls(Modifier.align(Alignment.End))
        }
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            identity(Modifier.weight(1f))
            controls(Modifier)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingOverlay(
    visible: Boolean,
    playbackState: PlaybackSessionState,
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    track: PlaybackQueueItem,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onDismiss: () -> Unit,
    canOpenArtist: (String?) -> Boolean,
    onOpenArtist: (String?) -> Unit,
    onOpenAlbum: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipToNext: () -> Unit,
    onSkipToPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleShuffle: () -> Unit,
    onSkipToQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (QueueOccurrence) -> Unit,
    currentServer: ServerConfig?,
    servers: List<ServerConfig> = emptyList(),
    activeEndpointLabel: String? = null,
    activeEndpointId: Long? = null,
    isEndpointForced: Boolean = false,
    endpointProbeResults: List<EndpointProbeInfo> = emptyList(),
    isProbing: Boolean = false,
    onReprobeEndpoints: () -> Unit = {},
    onForceEndpoint: (Long) -> Unit = {},
    lyrics: SongLyrics? = null,
    isLyricsLoading: Boolean = false,
    useDynamicArtworkColors: Boolean = true,
    useGradientBackground: Boolean = true,
    useArtworkMotion: Boolean = true,
    useArtworkBackdrop: Boolean = false,
    artworkPrewarmRadius: Int = ARTWORK_PREWARM_RADIUS_PAGES,
) {
    val visuals = SakiTheme.visuals
    val serversById = remember(servers, currentServer) {
        servers.associateByTo(mutableMapOf()) { it.id }.apply {
            if (currentServer != null) putIfAbsent(currentServer.id, currentServer)
        }
    }
    var showDetails by remember(track.songId) { mutableStateOf(false) }
    var showMenu by remember(track.songId) { mutableStateOf(false) }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    val lyricsAvailabilityMemory = remember { LyricsAvailabilityMemory() }
    val currentTrackHasLyrics = lyrics != null && lyrics.lines.isNotEmpty()
    val hasLyrics = if (isLyricsLoading) {
        lyricsAvailabilityMemory.lastResolvedHasLyrics
    } else {
        currentTrackHasLyrics
    }
    SideEffect {
        if (!visible) {
            lyricsAvailabilityMemory.lastResolvedHasLyrics = false
        } else if (!isLyricsLoading) {
            lyricsAvailabilityMemory.lastResolvedHasLyrics = currentTrackHasLyrics
        }
    }
    val lyricsVisible = showLyrics && hasLyrics
    val lyricsInteraction = if (visible && lyrics != null && currentTrackHasLyrics) {
        key(track.serverId, track.songId) { rememberLyricsInteraction(lyrics) }
    } else null
    var showEndpointStatus by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    val visualSnapshot = rememberNowPlayingVisualSnapshot(
        queue = playbackState.queue,
        currentIndex = playbackState.currentIndex,
        currentTrack = track,
    )
    val artworkMotionState = rememberNowPlayingArtworkMotionState(visualSnapshot.currentIndex, visible)
    var visualSkipRequest by remember { mutableStateOf<ArtworkPageRequest?>(null) }
    fun requestVisualSkip(delta: Int) {
        val queue = visualSnapshot.queue
        val basePage = visualSkipRequest
            ?.page
            ?.takeIf { it in queue.indices }
            ?: visualSnapshot.currentIndex
        val targetPage = basePage + delta
        if (targetPage in queue.indices) {
            visualSkipRequest = ArtworkPageRequest(
                page = targetPage,
                sequence = (visualSkipRequest?.sequence ?: 0) + 1,
            ).takeUnless { targetPage == visualSnapshot.currentIndex }
        }
    }
    LaunchedEffect(visualSkipRequest, visualSnapshot.currentIndex) {
        val request = visualSkipRequest ?: return@LaunchedEffect
        if (visualSnapshot.currentIndex == request.page) {
            visualSkipRequest = null
            return@LaunchedEffect
        }
        delay(ARTWORK_BUTTON_SKIP_CONFIRM_TIMEOUT_MS)
        if (visualSkipRequest == request && visualSnapshot.currentIndex != request.page) {
            visualSkipRequest = null
        }
    }
    val visualCurrentServer = visualSnapshot.currentTrack.serverId?.let { serversById[it] }

    // Preload adjacent artwork into Coil and palette caches.
    val context = LocalContext.current
    val queue = visualSnapshot.queue
    val currentIdx = visualSnapshot.currentIndex
    val prewarmRadius = artworkPrewarmRadius.coerceAtLeast(0)
    val prewarmArtworkKeys = remember(queue, currentIdx, prewarmRadius) {
        (currentIdx - prewarmRadius..currentIdx + prewarmRadius)
            .mapNotNull { index -> queue.getOrNull(index)?.artworkIdentityKey() }
    }
    LaunchedEffect(
        visible,
        visualSnapshot.currentTrack.artworkIdentityKey(),
        prewarmArtworkKeys,
        visualCurrentServer,
        useDynamicArtworkColors,
        prewarmRadius,
    ) {
        if (!visible) return@LaunchedEffect
        val adjacentIndices = (currentIdx - prewarmRadius..currentIdx + prewarmRadius)
            .filter { it in queue.indices && it != currentIdx }
        for (i in adjacentIndices) {
            val item = queue[i]
            val server = item.serverId?.let { serversById[it] }
            val model = item.queueArtworkModel(server) ?: continue
            val request = ImageRequest.Builder(context)
                .data(model)
                .size(FULL_COVER_ART_SIZE_PX)
                .build()
            context.imageLoader.enqueue(request)
            if (useDynamicArtworkColors) {
                prewarmArtworkPresentation(context.applicationContext, model)
            }
        }
    }

    val latestOnDismiss by rememberUpdatedState(onDismiss)
    var dismissedViaPredictiveBack by remember { mutableStateOf(false) }
    // Back is consumed by the topmost transient/anchored surface first; only run the
    // page-level predictive back (dismiss Now Playing) when none of them are showing.
    val backConsumedByOverlay =
        showQueueSheet || showDetails || showMenu || lyricsVisible || showEndpointStatus
    val predictiveBackModifier = Modifier.predictiveBackMotion(
        enabled = visible && !backConsumedByOverlay,
        onBack = {
            dismissedViaPredictiveBack = true
            latestOnDismiss()
        },
    )
    // Internal-state back: collapse the lyrics panel before exiting the page.
    BackHandler(enabled = visible && lyricsVisible) { showLyrics = false }

    // Reset transient Now Playing overlays when the player is dismissed.
    LaunchedEffect(visible) {
        if (visible) {
            dismissedViaPredictiveBack = false
        } else {
            showLyrics = false
            showQueueSheet = false
            showDetails = false
            showMenu = false
            showEndpointStatus = false
        }
    }

    val playerTitle = stringResource(R.string.player_now_playing)
    AnimatedVisibility(
        visible = visible,
        modifier = if (!visible || showQueueSheet) {
            Modifier
        } else {
            Modifier.semantics {
                isTraversalGroup = true
                paneTitle = playerTitle
                dismiss {
                    latestOnDismiss()
                    true
                }
            }
        },
        enter = fadeIn(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessLow,
            ),
        ) + slideInVertically(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessVeryLow,
            ),
            initialOffsetY = { fullHeight -> fullHeight / 4 },
        ),
        exit = if (dismissedViaPredictiveBack) {
            // Predictive back already faded out during commit; avoid playing a second exit transition.
            ExitTransition.None
        } else {
            fadeOut(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessLow,
                ),
            ) + slideOutVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                targetOffsetY = { fullHeight -> fullHeight / 3 },
            )
        },
    ) {
        val colorScheme = MaterialTheme.colorScheme
        val isDark = colorScheme.background.luminance() < 0.5f
        val paletteStyle = LocalSakiPaletteStyle.current
        // Build a scheme from the current track's seed using the same palette-style mapping
        // as the app theme, so the unplayed bar (and any future role use) tracks the selected
        // palette style automatically — new styles need no change here.
        val artworkScheme = if (useDynamicArtworkColors) {
            val model = remember(track, serversById) {
                track.queueArtworkModel(track.serverId?.let { serversById[it] })
            }
            rememberSakiExpressiveColorScheme(
                seedColor = rememberArtworkSeed(model) ?: colorScheme.primary,
                isDark = isDark,
                paletteStyle = paletteStyle,
            )
        } else {
            null
        }
        val artworkColors = remember(colorScheme, useDynamicArtworkColors) {
            val cached = if (useDynamicArtworkColors) {
                visualSnapshot.currentTrack.queueArtworkModel(visualCurrentServer)?.cachedArtworkPresentation()
            } else null
            mutableStateOf(cached.resolveColors(isDark, colorScheme.primary, colorScheme.tertiary))
        }
        if (useDynamicArtworkColors) {
            UpdateArtworkColors(
                displayedColors = artworkColors,
                queue = visualSnapshot.queue,
                serversById = serversById,
                motionState = artworkMotionState,
                currentIndex = visualSnapshot.currentIndex,
                skipPending = visualSkipRequest != null,
                visible = visible,
                isDark = isDark,
                fallbackDominant = colorScheme.primary,
                fallbackAccent = colorScheme.tertiary,
                prewarmRadius = prewarmRadius,
            )
        }
        val background = if (useGradientBackground) {
            Modifier.drawWithCache {
                val (dominant, accent) = artworkColors.value
                val gradient = Brush.verticalGradient(
                    listOf(
                        dominant.copy(alpha = visuals.nowPlayingBackgroundDominantOverlayAlpha)
                            .compositeOver(colorScheme.background),
                        accent.copy(alpha = visuals.nowPlayingBackgroundAccentOverlayAlpha)
                            .compositeOver(colorScheme.surface),
                        dominant.copy(alpha = visuals.nowPlayingBackgroundTailOverlayAlpha)
                            .compositeOver(colorScheme.background),
                    ),
                )
                onDrawBehind { drawRect(gradient) }
            }
        } else {
            Modifier.background(colorScheme.background)
        }
        val onPlayButtonColor = if (isDark) Color.White else Color.Black
        val onArtwork = onPlayButtonColor
        val onArtworkMuted = onArtwork.copy(alpha = 0.72f)
        val secondaryControlContainer = artworkScheme?.surfaceContainerHigh ?: colorScheme.surfaceVariant
        val transportContainer = if (isDark) {
            secondaryControlContainer.copy(alpha = visuals.nowPlayingSecondaryControlContainerAlpha)
        } else {
            val scheme = artworkScheme ?: colorScheme
            val surface = if (useGradientBackground) scheme.surfaceContainerLowest else scheme.surfaceContainerHighest
            surface.copy(alpha = visuals.nowPlayingLightTransportContainerAlpha)
        }
        val toggleSelectedContainer = artworkScheme?.secondaryContainer ?: colorScheme.secondaryContainer
        val onToggleSelectedContainer = artworkScheme?.onSecondaryContainer ?: colorScheme.onSecondaryContainer
        val sliderInactiveColor = if (artworkScheme != null) {
            // Take hue/chroma from the scheme's secondary (varies per palette style) but pin
            // the tone to a visible band, so the unplayed track stays legible in dark mode
            // instead of collapsing to the near-black secondaryContainer tone.
            remember(artworkScheme.secondary, isDark) {
                val sec = Hct.fromInt(artworkScheme.secondary.toArgb())
                Color(Hct.from(sec.hue, sec.chroma.coerceAtMost(28.0), if (isDark) 52.0 else 80.0).toInt())
            }
        } else {
            colorScheme.tertiary.copy(alpha = 0.25f)
        }
        val haptic = LocalHapticFeedback.current
        val scope = rememberCoroutineScope()
        val dismissDragOffsetY = remember { Animatable(0f) }
        LaunchedEffect(visible) {
            if (visible) {
                dismissDragOffsetY.snapTo(0f)
            }
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .obscuredByOverlay(!visible || showQueueSheet, focusOnShow = true)
                .then(predictiveBackModifier)
                .graphicsLayer { translationY = dismissDragOffsetY.value }
                .then(background)
                .safeDrawingPadding()
                .pointerInput(Unit) { detectTapGestures { /* consume all taps */ } },
        ) {
            var snackbarJob by remember { mutableStateOf<Job?>(null) }
            LaunchedEffect(visible) {
                if (!visible) {
                    snackbarJob?.cancel()
                    snackbarJob = null
                }
            }
            fun showPlayerSnackbar(message: String, visibleForMs: Long = 1_500L) {
                // Never interrupt an action snackbar (e.g. Restart) with a brief toggle prompt.
                if (snackbarHostState.currentSnackbarData?.visuals?.actionLabel != null) return
                snackbarJob?.cancel()
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarJob = scope.launch {
                    val timedOut = withTimeoutOrNull(visibleForMs) {
                        snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Indefinite)
                    } == null
                    if (timedOut && snackbarHostState.currentSnackbarData?.visuals?.message == message) {
                        snackbarHostState.currentSnackbarData?.dismiss()
                    }
                }
            }
            val overlayMaxWidth = maxWidth
            val overlayMaxHeight = maxHeight
            val safeDrawingInsets = WindowInsets.safeDrawing
            val safeInsetDensity = LocalDensity.current
            val safeTopInset = with(safeInsetDensity) { safeDrawingInsets.getTop(this).toDp() }
            val safeBottomInset = with(safeInsetDensity) { safeDrawingInsets.getBottom(this).toDp() }
            val combinedMetadata = listOfNotNull(track.artist, track.album).joinToString(" • ")
            val denseTitle = track.title.length >= 24
            val denseMetadata = combinedMetadata.length >= 42
            val compactControls = overlayMaxHeight < 640.dp
            val lyricsPlacement = nowPlayingLyricsPlacement(overlayMaxWidth, overlayMaxHeight)
            val useLargeScreenLandscapeLayout = supportsLargeScreenNowPlayingLayout(
                width = overlayMaxWidth,
                height = overlayMaxHeight,
            )
            val useCompactLandscapeLayout = !useLargeScreenLandscapeLayout &&
                supportsCompactLandscapeNowPlayingLayout(
                    width = overlayMaxWidth,
                    height = overlayMaxHeight,
                )
            val useControlPriorityLandscapeLayout = lyricsPlacement != NowPlayingLyricsPlacement.Artwork
            val shortScreen = overlayMaxHeight < 700.dp
            val titleStyle = when {
                track.title.length >= 34 -> MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    lineHeight = 28.sp,
                )
                denseTitle || shortScreen -> MaterialTheme.typography.titleLarge.copy(
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                )
                else -> MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                )
            }
            val metadataStyle = MaterialTheme.typography.bodyLarge.copy(
                fontSize = if (denseMetadata || shortScreen) 16.sp else 17.sp,
                lineHeight = 22.sp,
            )
            val horizontalPadding = if (shortScreen) 16.dp else 20.dp
            val verticalSpacing = if (shortScreen) 8.dp else 12.dp
            val showQueueAffordance = playbackState.queue.isNotEmpty()
            val latestOpenQueueSheet by rememberUpdatedState { showQueueSheet = true }
            val dismissSwipeModifier = Modifier.pointerInput(visible) {
                if (!visible) return@pointerInput
                val dismissThresholdPx = 72.dp.toPx()
                val maxLiveOffsetPx = 96.dp.toPx()
                val velocityThresholdDpPerSecond = 300f
                var downwardDistance = 0f
                var dragStartedAtNanos = 0L
                var didDismiss = false

                fun dismissFromSwipe() {
                    if (visible && !didDismiss) {
                        didDismiss = true
                        // Leave dismissDragOffsetY at the dragged position so exit slides smoothly downward.
                        latestOnDismiss()
                    }
                }

                detectVerticalDragGestures(
                    onDragStart = {
                        downwardDistance = 0f
                        scope.launch { dismissDragOffsetY.snapTo(0f) }
                        dragStartedAtNanos = System.nanoTime()
                        didDismiss = false
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (didDismiss) return@detectVerticalDragGestures
                        if (dragAmount > 0f) {
                            downwardDistance += dragAmount
                            scope.launch {
                                dismissDragOffsetY.snapTo(
                                    (downwardDistance * 0.55f).coerceIn(0f, maxLiveOffsetPx),
                                )
                            }
                            if (downwardDistance >= dismissThresholdPx) {
                                dismissFromSwipe()
                            }
                        } else {
                            downwardDistance = (downwardDistance + dragAmount).coerceAtLeast(0f)
                            scope.launch {
                                dismissDragOffsetY.snapTo(
                                    (downwardDistance * 0.55f).coerceIn(0f, maxLiveOffsetPx),
                                )
                            }
                        }
                    },
                    onDragEnd = {
                        val elapsedSeconds = (System.nanoTime() - dragStartedAtNanos) / 1_000_000_000f
                        if (!didDismiss && elapsedSeconds > 0f) {
                            val downwardVelocityDpPerSecond = (downwardDistance / elapsedSeconds).toDp().value
                            if (downwardVelocityDpPerSecond >= velocityThresholdDpPerSecond) {
                                dismissFromSwipe()
                            }
                        }
                        if (!didDismiss) {
                            scope.launch {
                                dismissDragOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        downwardDistance = 0f
                        if (!didDismiss) {
                            scope.launch {
                                dismissDragOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                        didDismiss = false
                    },
                )
            }
            val queueSwipeModifier = Modifier.pointerInput(showQueueAffordance) {
                if (!showQueueAffordance) return@pointerInput
                val thresholdPx = 80.dp.toPx()
                var accumulated = 0f
                detectVerticalDragGestures(
                    onDragStart = { accumulated = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount < 0f) {
                            accumulated -= dragAmount
                            if (accumulated >= thresholdPx) {
                                accumulated = 0f
                                latestOpenQueueSheet()
                            }
                        } else {
                            accumulated = 0f
                        }
                    },
                )
            }

            @Composable
            fun LyricsPanel(modifier: Modifier) {
                BoxWithConstraints(
                    modifier = modifier
                        .obscuredByOverlay(!lyricsVisible, focusOnShow = true)
                        .clip(RoundedCornerShape(34.dp))
                        .background(Color.Black.copy(alpha = visuals.nowPlayingLyricsOverlayAlpha))
                        .pointerInput(Unit) { detectTapGestures { } },
                ) {
                    if (lyrics != null && lyricsInteraction != null) {
                        SyncedLyricsView(
                            lyrics = lyrics,
                            interaction = lyricsInteraction,
                            activeLineOffset = lyricsActiveLineOffset(maxHeight),
                            playbackProgressFlow = playbackProgressFlow,
                            isPlaying = playbackState.isPlaying,
                            onClose = { showLyrics = false },
                            onSeekTo = { targetMs ->
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onSeekTo(targetMs)
                            },
                            modifier = Modifier.fillMaxSize(),
                            textColor = Color.White,
                        )
                    } else {
                        IconButton(
                            onClick = { showLyrics = false },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 10.dp, bottom = 10.dp)
                                .size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.player_close_lyrics),
                                tint = Color.White.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
            }

            @Composable
            fun ArtworkPanel(modifier: Modifier) {
                NowPlayingArtworkStage(
                    modifier = modifier,
                    artwork = { stageModifier ->
                        NowPlayingArtworkPagerHost(
                            queue = visualSnapshot.queue,
                            currentIndex = visualSnapshot.currentIndex,
                            currentTrack = visualSnapshot.currentTrack,
                            serversById = serversById,
                            motionState = artworkMotionState,
                            visualSkipRequest = visualSkipRequest,
                            useProgrammaticMotion = useArtworkMotion,
                            useArtworkBackdrop = useArtworkBackdrop,
                            userScrollEnabled = !lyricsVisible,
                            modifier = stageModifier.obscuredByOverlay(lyricsVisible),
                            onArtworkClick = if (hasLyrics && !lyricsVisible) {
                                { showLyrics = true }
                            } else {
                                null
                            },
                            onUserSelectQueueItem = onSkipToQueueItem,
                        )
                    },
                    overlay = { stageModifier ->
                        // Lyrics overlay on artwork
                        androidx.compose.animation.AnimatedVisibility(
                            visible = lyricsVisible,
                            modifier = stageModifier,
                            enter = fadeIn(tween(250)),
                            exit = fadeOut(tween(250)),
                        ) {
                            LyricsPanel(Modifier.fillMaxSize())
                        }
                    },
                )
            }

            @Composable
            fun MoreMenuButton(modifier: Modifier = Modifier) {
                Box(modifier = modifier) {
                    PressScaleIconButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.player_more),
                        onClick = { showMenu = true },
                        compact = true,
                        tint = LocalContentColor.current,
                        containerColor = secondaryControlContainer.copy(
                            alpha = visuals.nowPlayingMoreControlContainerAlpha,
                        ),
                        cornerRadius = visuals.nowPlayingSecondaryControlCornerRadius,
                        iconSize = visuals.nowPlayingSecondaryControlIconSize,
                    )
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.player_song_details)) },
                            onClick = {
                                showMenu = false
                                showDetails = true
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    activeEndpointLabel
                                        ?: if (isProbing) {
                                            stringResource(R.string.player_probing)
                                        } else {
                                            stringResource(R.string.player_no_endpoint)
                                        },
                                )
                            },
                            onClick = {
                                showMenu = false
                                showEndpointStatus = true
                            },
                        )
                    }
                }
            }

            @Composable
            fun RepeatToggleButton() {
                val mode = playbackState.repeatMode
                val nextMode = mode.next()
                val nextLabel = stringResource(nextMode.labelRes())
                ToggleIconButton(
                    icon = if (mode == RepeatModeSetting.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    active = mode != RepeatModeSetting.OFF,
                    contentDescription = stringResource(R.string.player_repeat),
                    role = Role.Button,
                    semanticStateDescription = stringResource(mode.labelRes()),
                    selectedContainerColor = toggleSelectedContainer,
                    selectedContentColor = onToggleSelectedContainer,
                    inactiveContainerColor = secondaryControlContainer,
                    onClick = {
                        haptic.performHapticFeedback(
                            if (nextMode == RepeatModeSetting.OFF) {
                                HapticFeedbackType.ToggleOff
                            } else {
                                HapticFeedbackType.ToggleOn
                            },
                        )
                        onCycleRepeatMode()
                        showPlayerSnackbar(nextLabel)
                    },
                    compact = true,
                )
            }

            @Composable
            fun ShuffleToggleButton() {
                val shuffleDescription = stringResource(R.string.player_shuffle)
                val shuffleOnLabel = stringResource(R.string.player_shuffle_on)
                val shuffleOffLabel = stringResource(R.string.player_shuffle_off)
                ToggleIconButton(
                    icon = Icons.Rounded.Shuffle,
                    active = playbackState.shuffleEnabled,
                    contentDescription = shuffleDescription,
                    selectedContainerColor = toggleSelectedContainer,
                    selectedContentColor = onToggleSelectedContainer,
                    inactiveContainerColor = secondaryControlContainer,
                    onClick = {
                        val willActivate = !playbackState.shuffleEnabled
                        haptic.performHapticFeedback(
                            if (willActivate) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                        )
                        onToggleShuffle()
                        val label = if (willActivate) shuffleOnLabel else shuffleOffLabel
                        showPlayerSnackbar(label)
                    },
                    compact = true,
                )
            }

            @Composable
            fun LyricsToggleButton() {
                val lyricsDescription = stringResource(
                    if (hasLyrics) R.string.player_lyrics else R.string.player_lyrics_unavailable,
                )
                ToggleIconButton(
                    icon = Icons.Rounded.Lyrics,
                    active = lyricsVisible,
                    enabled = hasLyrics,
                    contentDescription = lyricsDescription,
                    selectedContainerColor = toggleSelectedContainer,
                    selectedContentColor = onToggleSelectedContainer,
                    inactiveContainerColor = secondaryControlContainer,
                    onClick = {
                        if (hasLyrics) {
                            val willActivate = !showLyrics
                            haptic.performHapticFeedback(
                                if (willActivate) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff,
                            )
                            showLyrics = willActivate
                        }
                    },
                    compact = true,
                )
            }

            @Composable
            fun QueueButtonSlot() {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (showQueueAffordance) {
                        PressScaleIconButton(
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = stringResource(R.string.player_show_queue),
                            onClick = { showQueueSheet = true },
                            compact = true,
                            tint = LocalContentColor.current,
                            containerColor = secondaryControlContainer.copy(
                                alpha = visuals.nowPlayingSecondaryControlContainerAlpha,
                            ),
                            cornerRadius = visuals.nowPlayingSecondaryControlCornerRadius,
                            iconSize = visuals.nowPlayingSecondaryControlIconSize,
                        )
                    }
                }
            }

            @Composable
            fun PlayerHeader(
                includeMore: Boolean,
                compact: Boolean = false,
                stacked: Boolean = false,
                modifier: Modifier = Modifier,
            ) {
                @Composable
                fun StatusPill(modifier: Modifier) {
                    val automaticTranscode = playbackState.automaticTranscode
                    val statusText = if (automaticTranscode != null) {
                        automaticTranscode.maxBitRateKbps?.let { maxBitRate ->
                            stringResource(
                                R.string.player_auto_transcode_status,
                                automaticTranscode.formatLabel,
                                maxBitRate,
                            )
                        } ?: stringResource(
                            R.string.player_auto_transcode_format_status,
                            automaticTranscode.formatLabel,
                        )
                    } else {
                        when {
                            track.isCached -> stringResource(R.string.player_offline)
                            playbackState.isStreamCached -> stringResource(R.string.player_cached)
                            else -> stringResource(R.string.player_streaming)
                        } + " • ${localizeQualityLabel(track.qualityLabel)}"
                    }
                    Surface(
                        modifier = modifier,
                        shape = MaterialTheme.shapes.large,
                        color = if (automaticTranscode != null) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f)
                        } else if (isDark) {
                            Color.Black.copy(alpha = 0.28f)
                        } else {
                            Color.White.copy(alpha = 0.56f)
                        },
                    ) {
                        Text(
                            text = statusText,
                            modifier = Modifier.padding(
                                horizontal = if (compact) 10.dp else 12.dp,
                                vertical = if (compact) 6.dp else 8.dp,
                            ),
                            style = if (compact) {
                                MaterialTheme.typography.labelMedium
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                            color = if (automaticTranscode != null) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                onArtwork
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                AdaptiveNowPlayingHeaderLayout(
                    stacked = stacked,
                    modifier = modifier.then(dismissSwipeModifier),
                    title = { titleModifier ->
                        Row(
                            modifier = titleModifier,
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            IconButton(
                                onClick = { latestOnDismiss() },
                                modifier = Modifier
                                    .offset(x = (-10).dp)
                                    .size(if (compact) 40.dp else 44.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.player_collapse),
                                    tint = onArtwork,
                                )
                            }
                            Text(
                                text = stringResource(R.string.player_now_playing),
                                modifier = Modifier
                                    .offset(x = (-8).dp)
                                    .weight(1f, fill = false),
                                style = if (compact) {
                                    MaterialTheme.typography.titleMedium
                                } else {
                                    MaterialTheme.typography.titleLarge
                                },
                                color = onArtwork,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    status = { statusModifier ->
                        StatusPill(
                            statusModifier.widthIn(
                                max = if (playbackState.automaticTranscode != null) {
                                    if (compact) 176.dp else 208.dp
                                } else if (compact) {
                                    144.dp
                                } else {
                                    180.dp
                                },
                            ),
                        )
                    },
                    more = if (includeMore) {
                        { moreModifier ->
                            Row(modifier = moreModifier) {
                                if (compact) LyricsToggleButton()
                                MoreMenuButton()
                            }
                        }
                    } else {
                        null
                    },
                )
            }

            @Composable
            fun ControlDeck(
                largeScreen: Boolean,
                compactLandscape: Boolean = false,
                transportLayout: NowPlayingTransportLayout = NowPlayingTransportLayout.Standard,
                modifier: Modifier = Modifier,
            ) {
                @Composable
                fun TrackIdentity(
                    modifier: Modifier,
                    compact: Boolean,
                ) {
                    Column(
                        modifier = modifier.then(dismissSwipeModifier),
                        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else verticalSpacing),
                    ) {
                        val trackTitleStyle = when {
                            largeScreen -> MaterialTheme.typography.headlineMedium.copy(
                                fontSize = if (denseTitle) 26.sp else 28.sp,
                                lineHeight = if (denseTitle) 32.sp else 34.sp,
                            )
                            compact -> MaterialTheme.typography.titleLarge.copy(
                                fontSize = if (denseTitle) 22.sp else 24.sp,
                                lineHeight = 28.sp,
                            )
                            else -> titleStyle
                        }
                        if (largeScreen) {
                            Text(
                                text = track.title,
                                style = trackTitleStyle,
                                color = onArtwork,
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            NowPlayingAutoScrollingText(
                                text = track.title,
                                style = trackTitleStyle,
                                color = onArtwork,
                                scrollKey = "${track.mediaId}|${track.title}",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        MetadataLinkRow(
                            track = track,
                            textStyle = when {
                                largeScreen -> metadataStyle.copy(fontSize = 18.sp, lineHeight = 24.sp)
                                compact -> metadataStyle.copy(fontSize = 16.sp, lineHeight = 20.sp)
                                else -> metadataStyle
                            },
                            artworkColors = artworkColors,
                            mutedColor = onArtworkMuted,
                            canOpenArtist = canOpenArtist,
                            onOpenArtist = onOpenArtist,
                            onOpenAlbum = onOpenAlbum,
                        )
                    }
                }

                @Composable
                fun SecondaryControls(
                    modifier: Modifier,
                    spacing: Dp,
                    showLyricsToggle: Boolean = true,
                ) {
                    Row(
                        modifier = modifier,
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RepeatToggleButton()
                        ShuffleToggleButton()
                        if (showLyricsToggle) {
                            LyricsToggleButton()
                        }
                        QueueButtonSlot()
                    }
                }

                @Composable
                fun TransportControls(modifier: Modifier) {
                    val playPauseLabel = if (playbackState.showPauseButton) {
                        stringResource(R.string.player_pause)
                    } else {
                        stringResource(R.string.player_play)
                    }

                    @Composable
                    fun PreviousButton() {
                        PlayerActionButton(
                            icon = Icons.Rounded.SkipPrevious,
                            label = stringResource(R.string.player_previous),
                            containerColor = transportContainer,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                if (
                                    shouldRequestVisualPreviousSkip(
                                        positionMs = playbackProgressFlow.value.positionMs,
                                        isPlaying = playbackState.isPlaying,
                                        hasPendingVisualSkip = visualSkipRequest != null,
                                    )
                                ) {
                                    requestVisualSkip(-1)
                                }
                                onSkipToPrevious()
                            },
                            compact = compactControls,
                        )
                    }

                    @Composable
                    fun PrimaryPlayButton(showLabel: Boolean) {
                        val dominant = artworkColors.value.dominant
                        val hsv = remember { FloatArray(3) }
                        val playButtonColor = remember(dominant, isDark) {
                            android.graphics.Color.colorToHSV(dominant.toArgb(), hsv)
                            hsv[1] = hsv[1].coerceAtMost(0.35f)
                            hsv[2] = if (isDark) 0.30f else 0.88f
                            Color(android.graphics.Color.HSVToColor(hsv))
                        }
                        val interactionSource = remember { MutableInteractionSource() }
                        val pressed by interactionSource.collectIsPressedAsState()
                        val pressScale by animateFloatAsState(
                            targetValue = if (pressed) 0.93f else 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "PrimaryPlayButtonPressScale",
                        )
                        val cornerRadius by animateDpAsState(
                            targetValue = if (playbackState.showPauseButton) {
                                22.dp
                            } else {
                                visuals.nowPlayingPrimaryControlCornerRadius
                            },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            label = "PrimaryPlayButtonCornerRadius",
                        )
                        Surface(
                            modifier = Modifier
                                .graphicsLayer {
                                    scaleX = pressScale
                                    scaleY = pressScale
                                }
                                .then(
                                    if (showLabel) {
                                        Modifier
                                            .widthIn(min = if (compactControls) 132.dp else 148.dp, max = 188.dp)
                                            .height(if (compactControls) 64.dp else 72.dp)
                                    } else {
                                        Modifier.size(64.dp)
                                    },
                                ),
                            shape = RoundedCornerShape(cornerRadius),
                            color = playButtonColor,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = androidx.compose.material3.ripple(),
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                            onPlayPause()
                                        },
                                    )
                                    .then(
                                        if (showLabel) {
                                            Modifier.padding(
                                                horizontal = visuals.nowPlayingPrimaryControlHorizontalPadding,
                                            )
                                        } else {
                                            Modifier.width(64.dp)
                                        },
                                    ),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (playbackState.showPauseButton) {
                                        Icons.Rounded.Pause
                                    } else {
                                        Icons.Rounded.PlayArrow
                                    },
                                    contentDescription = playPauseLabel.takeUnless { showLabel },
                                    tint = onPlayButtonColor,
                                    modifier = Modifier.size(visuals.nowPlayingPrimaryControlIconSize),
                                )
                                if (showLabel) {
                                    Text(
                                        text = playPauseLabel,
                                        modifier = Modifier.padding(
                                            start = visuals.nowPlayingPrimaryControlLabelSpacing,
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = onPlayButtonColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    @Composable
                    fun NextButton() {
                        PlayerActionButton(
                            icon = Icons.Rounded.SkipNext,
                            label = stringResource(R.string.player_next),
                            containerColor = transportContainer,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                requestVisualSkip(1)
                                onSkipToNext()
                            },
                            compact = compactControls,
                        )
                    }

                    when (transportLayout) {
                        NowPlayingTransportLayout.Standard -> Row(
                            modifier = modifier,
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PreviousButton()
                            Spacer(Modifier.width(14.dp))
                            PrimaryPlayButton(showLabel = true)
                            Spacer(Modifier.width(14.dp))
                            NextButton()
                        }

                        NowPlayingTransportLayout.CompactIconOnly -> Row(
                            modifier = modifier,
                            horizontalArrangement = Arrangement.spacedBy(
                                space = 12.dp,
                                alignment = Alignment.CenterHorizontally,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PreviousButton()
                            PrimaryPlayButton(showLabel = false)
                            NextButton()
                        }

                        NowPlayingTransportLayout.Stacked -> Column(
                            modifier = modifier,
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PrimaryPlayButton(showLabel = false)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PreviousButton()
                                NextButton()
                            }
                        }
                    }
                }

                val isCachedTrack = track.isCached || playbackState.isStreamCached
                if (useControlPriorityLandscapeLayout && lyricsVisible) {
                    Row(
                        modifier = modifier,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LyricsPanel(Modifier.weight(1f).fillMaxHeight())
                        if (lyricsPlacement == NowPlayingLyricsPlacement.BesideTransport) {
                            TransportControls(Modifier.width(COMPACT_TRANSPORT_WIDTH))
                        }
                    }
                } else if (compactLandscape) {
                    val stackAuxiliaryControls = transportLayout != NowPlayingTransportLayout.Standard
                    Column(
                        modifier = modifier,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            PlayerHeader(
                                includeMore = true,
                                compact = true,
                                stacked = maxWidth < 360.dp,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        AdaptiveNowPlayingIdentityControlsLayout(
                            stacked = stackAuxiliaryControls,
                            modifier = Modifier.fillMaxWidth(),
                            identity = { identityModifier ->
                                TrackIdentity(
                                    modifier = identityModifier,
                                    compact = true,
                                )
                            },
                            controls = { controlsModifier ->
                                SecondaryControls(
                                    modifier = controlsModifier,
                                    spacing = 8.dp,
                                    showLyricsToggle = false,
                                )
                            },
                        )
                        TransportControls(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(queueSwipeModifier),
                        )
                        NowPlayingProgressSection(
                            playbackProgressFlow = playbackProgressFlow,
                            trackId = track.songId,
                            isCachedTrack = isCachedTrack,
                            artworkColors = artworkColors,
                            sliderInactiveColor = sliderInactiveColor,
                            onArtwork = onArtwork,
                            verticalSpacing = 0.dp,
                            onSeekTo = onSeekTo,
                        )
                    }
                } else {
                    Column(
                        modifier = modifier,
                        verticalArrangement = if (largeScreen) {
                            Arrangement.SpaceBetween
                        } else {
                            Arrangement.spacedBy(verticalSpacing)
                        },
                    ) {
                        if (largeScreen) {
                            PlayerHeader(
                                includeMore = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (!largeScreen) {
                            // Repeat / Shuffle / Lyrics / More row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.offset(x = -visuals.nowPlayingTopControlEdgeOffset),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    RepeatToggleButton()
                                    ShuffleToggleButton()
                                    LyricsToggleButton()
                                }
                                MoreMenuButton(
                                    modifier = Modifier.offset(x = visuals.nowPlayingTopControlEdgeOffset),
                                )
                            }
                        }
                        TrackIdentity(
                            modifier = Modifier.fillMaxWidth(),
                            compact = false,
                        )
                        NowPlayingProgressSection(
                            playbackProgressFlow = playbackProgressFlow,
                            trackId = track.songId,
                            isCachedTrack = isCachedTrack,
                            artworkColors = artworkColors,
                            sliderInactiveColor = sliderInactiveColor,
                            onArtwork = onArtwork,
                            verticalSpacing = verticalSpacing,
                            onSeekTo = onSeekTo,
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(queueSwipeModifier),
                            verticalArrangement = Arrangement.spacedBy(
                                if (largeScreen) {
                                    NOW_PLAYING_LARGE_SCREEN_CONTROL_GROUP_SPACING
                                } else {
                                    verticalSpacing
                                },
                            ),
                        ) {
                            TransportControls(modifier = Modifier.fillMaxWidth())
                            if (largeScreen) {
                                SecondaryControls(
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                    spacing = 12.dp,
                                )
                            }
                            NowPlayingTechnicalInfoLabel(
                                track = track,
                                runtimeInfo = playbackState.runtimeInfo,
                                textColor = onArtworkMuted,
                                modifier = Modifier.fillMaxWidth(),
                                alignment = TextAlign.Center,
                            )
                            if (!largeScreen) {
                                // Queue toggle — always reserves a constant-height slot so the transport
                                // deck does not reflow (shift down) when there is no queue to expand.
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (showQueueAffordance) {
                                        IconButton(
                                            onClick = { showQueueSheet = true },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.KeyboardArrowUp,
                                                contentDescription = stringResource(R.string.player_show_queue),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            CompositionLocalProvider(LocalContentColor provides onArtwork) {
                if (useLargeScreenLandscapeLayout) {
                    val availableStageWidth = (
                        overlayMaxWidth - NOW_PLAYING_LARGE_SCREEN_HORIZONTAL_PADDING * 2
                        ).coerceAtLeast(0.dp)
                    val balancedPaneWidth = (
                        (availableStageWidth - NOW_PLAYING_LARGE_SCREEN_PANE_GAP) / 2f
                        ).coerceAtLeast(0.dp)
                    val availableStageHeight = (overlayMaxHeight - 48.dp).coerceAtLeast(0.dp)
                    val artworkSize = minOf(
                        NOW_PLAYING_LARGE_SCREEN_ARTWORK_MAX_SIZE,
                        balancedPaneWidth,
                        availableStageHeight,
                    )
                    val controlWidth = minOf(
                        NOW_PLAYING_LARGE_SCREEN_CONTROL_MAX_WIDTH,
                        balancedPaneWidth,
                    )
                    val controlHeight = minOf(
                        availableStageHeight,
                        artworkSize + NOW_PLAYING_LARGE_SCREEN_CONTROL_HEIGHT_EXTENSION,
                    )
                    val stageWidth = artworkSize + NOW_PLAYING_LARGE_SCREEN_PANE_GAP + controlWidth
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                horizontal = NOW_PLAYING_LARGE_SCREEN_HORIZONTAL_PADDING,
                                vertical = 24.dp,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            modifier = Modifier.width(stageWidth),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArtworkPanel(modifier = Modifier.size(artworkSize))
                            Spacer(Modifier.width(NOW_PLAYING_LARGE_SCREEN_PANE_GAP))
                            ControlDeck(
                                largeScreen = true,
                                modifier = Modifier
                                    .width(controlWidth)
                                    .height(controlHeight),
                            )
                        }
                    }
                } else if (useCompactLandscapeLayout) {
                    val stageMetrics = calculateCompactLandscapeStageMetrics(
                        overlayWidth = overlayMaxWidth,
                        overlayHeight = overlayMaxHeight,
                    )
                    val artworkSize = stageMetrics.artworkSize
                    val controlWidth = stageMetrics.controlWidth
                    val controlHeight = stageMetrics.controlHeight
                    val stageWidth = artworkSize + NOW_PLAYING_COMPACT_LANDSCAPE_PANE_GAP + controlWidth
                    val systemBarCenteringOffset = (
                        (safeTopInset - safeBottomInset) / 2f
                        ).coerceAtLeast(0.dp)
                    val availableCenteringOffset = (
                        (overlayMaxHeight - artworkSize) / 2f
                        ).coerceAtLeast(0.dp)
                    val upwardCenteringOffset = minOf(
                        systemBarCenteringOffset,
                        availableCenteringOffset,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                horizontal = NOW_PLAYING_COMPACT_LANDSCAPE_HORIZONTAL_PADDING,
                                vertical = NOW_PLAYING_COMPACT_LANDSCAPE_VERTICAL_PADDING,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            modifier = Modifier
                                .width(stageWidth)
                                .offset(y = -upwardCenteringOffset),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.size(artworkSize),
                                contentAlignment = Alignment.Center,
                            ) {
                                ArtworkPanel(modifier = Modifier.fillMaxSize())
                                val bottomArtworkClearance = availableCenteringOffset + upwardCenteringOffset
                                if (
                                    bottomArtworkClearance >=
                                    NOW_PLAYING_COMPACT_LANDSCAPE_TECH_LABEL_REQUIRED_CLEARANCE
                                ) {
                                    NowPlayingTechnicalInfoLabel(
                                        track = track,
                                        runtimeInfo = playbackState.runtimeInfo,
                                        textColor = onArtworkMuted,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .offset(y = NOW_PLAYING_COMPACT_LANDSCAPE_TECH_LABEL_OFFSET),
                                        alignment = TextAlign.Center,
                                    )
                                }
                            }
                            Spacer(Modifier.width(NOW_PLAYING_COMPACT_LANDSCAPE_PANE_GAP))
                            ControlDeck(
                                largeScreen = false,
                                compactLandscape = true,
                                modifier = Modifier
                                    .width(controlWidth)
                                    .height(controlHeight)
                                    .offset(y = NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_VERTICAL_OFFSET)
                                    .verticalScroll(rememberScrollState())
                                    .padding(end = NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_END_INSET),
                            )
                        }
                    }
                } else if (useControlPriorityLandscapeLayout) {
                    val controlWidth = minOf(
                        NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_MAX_WIDTH,
                        (
                            overlayMaxWidth -
                                NOW_PLAYING_COMPACT_LANDSCAPE_HORIZONTAL_PADDING * 2
                            ).coerceAtLeast(0.dp),
                    )
                    val controlHeight = (
                        overlayMaxHeight - NOW_PLAYING_COMPACT_LANDSCAPE_VERTICAL_PADDING * 2
                        ).coerceAtLeast(0.dp)
                    val transportLayout = if (lyricsVisible) {
                        NowPlayingTransportLayout.CompactIconOnly
                    } else {
                        controlPriorityNowPlayingTransportLayout(overlayMaxWidth)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                horizontal = NOW_PLAYING_COMPACT_LANDSCAPE_HORIZONTAL_PADDING,
                                vertical = NOW_PLAYING_COMPACT_LANDSCAPE_VERTICAL_PADDING,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        ControlDeck(
                            largeScreen = false,
                            compactLandscape = true,
                            transportLayout = transportLayout,
                            modifier = Modifier
                                .width(controlWidth)
                                .height(controlHeight)
                                .then(if (lyricsVisible) Modifier else Modifier.verticalScroll(rememberScrollState()))
                                .padding(end = NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_END_INSET),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = horizontalPadding),
                        verticalArrangement = Arrangement.spacedBy(verticalSpacing),
                    ) {
                        Spacer(Modifier.heightIn(min = 4.dp))
                        PlayerHeader(
                            includeMore = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ArtworkPanel(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                        ControlDeck(
                            largeScreen = false,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    // Queue sheet renders at the overlay root (outside the status/nav-bar padding) so its scrim
    // covers the full window including the status bar. It owns its own predictive back.
    if (visible && showQueueSheet) {
        PlayerQueueSheet(
            queue = playbackState.queue,
            currentIndex = playbackState.currentIndex,
            serversById = serversById,
            onSkipToQueueItem = onSkipToQueueItem,
            onRemoveQueueItem = { index -> onRemoveQueueItem(playbackState.queueOccurrence(index)) },
            onDismissed = { showQueueSheet = false },
        )
    }

    if (visible && showDetails) {
        AlertDialog(
            onDismissRequest = { showDetails = false },
            confirmButton = {
                TextButton(onClick = { showDetails = false }) {
                    Text(stringResource(R.string.common_close))
                }
            },
            title = { Text(track.title) },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { DetailLine(stringResource(R.string.detail_artist), track.artist) }
                    item { DetailLine(stringResource(R.string.detail_album), track.album) }
                    item { DetailLine(stringResource(R.string.detail_quality), localizeQualityLabel(track.qualityLabel)) }
                    item { DetailLine(stringResource(R.string.detail_server), currentServer?.name) }
                    item {
                        DetailLine(
                            stringResource(R.string.detail_mode),
                            if (track.isCached) {
                                stringResource(R.string.player_offline)
                            } else {
                                stringResource(R.string.player_streaming)
                            },
                        )
                    }
                    item { DetailLine(stringResource(R.string.detail_source_media), track.sourceMediaInfoLabel()) }
                    if (!track.isCached) {
                        item {
                            DetailLine(
                                stringResource(R.string.detail_requested_quality),
                                track.requestedQualityInfoLabel(localizeQualityLabel(track.qualityLabel)),
                            )
                        }
                    }
                    item { DetailLine(stringResource(R.string.detail_playing_media), track.playingMediaInfoLabel(playbackState.runtimeInfo)) }
                    item { DetailLine(stringResource(R.string.detail_mime_type), playbackState.runtimeInfo?.sampleMimeType ?: track.contentType) }
                    item { DetailLine(stringResource(R.string.detail_container), playbackState.runtimeInfo?.containerMimeType) }
                    item { DetailLine(stringResource(R.string.detail_codec), playbackState.runtimeInfo?.codecs ?: track.suffix?.uppercase(java.util.Locale.ROOT)) }
                    playbackState.runtimeInfo?.averageBitrate?.let { averageBitrate ->
                        item { DetailLine(stringResource(R.string.detail_average_bitrate), formatBitrate(averageBitrate)) }
                    }
                    item { DetailLine(stringResource(R.string.detail_peak_bitrate), playbackState.runtimeInfo?.peakBitrate?.let(::formatBitrate)) }
                    item { DetailLine(stringResource(R.string.detail_sample_rate), (playbackState.runtimeInfo?.sampleRate ?: track.sampleRate)?.let(::formatSampleRate)) }
                    item { DetailLine(stringResource(R.string.detail_channels), playbackState.runtimeInfo?.channelCount?.toString()) }
                    item { DetailLine(stringResource(R.string.detail_language), playbackState.runtimeInfo?.language) }
                    item { DetailLine(stringResource(R.string.detail_cover_art_id), track.coverArtId) }
                    item { DetailLine(stringResource(R.string.detail_local_file), track.localPath) }
                }
            },
        )
    }

    if (visible && showEndpointStatus) {
        AlertDialog(
            onDismissRequest = { showEndpointStatus = false },
            confirmButton = {
                TextButton(onClick = { showEndpointStatus = false }) {
                    Text(stringResource(R.string.common_close))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onReprobeEndpoints,
                    enabled = !isProbing,
                ) {
                    Text(
                        if (isProbing) {
                            stringResource(R.string.player_probing)
                        } else {
                            stringResource(R.string.player_retest_endpoints)
                        },
                    )
                }
            },
            title = { Text(stringResource(R.string.player_endpoint_status)) },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (endpointProbeResults.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.player_no_probe_results),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    } else {
                        items(endpointProbeResults.size) { index ->
                            val result = endpointProbeResults[index]
                            val isActive = result.id == activeEndpointId
                            Surface(
                                onClick = { onForceEndpoint(result.id) },
                                enabled = result.reachable || (isActive && isEndpointForced),
                                shape = MaterialTheme.shapes.medium,
                                color = when {
                                    isActive -> MaterialTheme.colorScheme.primaryContainer
                                    !result.reachable -> MaterialTheme.colorScheme.surfaceVariant.copy(
                                        alpha = visuals.nowPlayingDisabledEndpointContainerAlpha,
                                    )
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                            ) {
                                val primaryTextColor = when {
                                    isActive -> MaterialTheme.colorScheme.onPrimaryContainer
                                    !result.reachable -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                val secondaryTextColor = when {
                                    isActive -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                    !result.reachable -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = result.label.asString(),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = primaryTextColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (isActive) {
                                                Icon(
                                                    imageVector = if (isEndpointForced) {
                                                        Icons.Rounded.PushPin
                                                    } else {
                                                        Icons.Rounded.Check
                                                    },
                                                    contentDescription = stringResource(
                                                        if (isEndpointForced) {
                                                            R.string.player_endpoint_pinned
                                                        } else {
                                                            R.string.player_endpoint_active
                                                        },
                                                    ),
                                                    tint = primaryTextColor,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                        Text(
                                            text = result.baseUrl,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = secondaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = if (result.reachable) {
                                            stringResource(R.string.server_config_latency_ms, result.latencyMs ?: 0)
                                        } else {
                                            stringResource(R.string.player_unreachable)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (result.reachable) {
                                            primaryTextColor
                                        } else {
                                            MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun NowPlayingTechnicalInfoLabel(
    track: PlaybackQueueItem,
    runtimeInfo: PlaybackRuntimeInfo?,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
    alignment: TextAlign = TextAlign.Center,
) {
    val techTextCandidate = track
        .compactTechnicalInfoParts(
            runtimeInfo?.takeIf { info -> info.hasCompactTechnicalInfo() },
        )
        .joinToString(" | ")
    var visibleTechText by remember { mutableStateOf("") }
    var visibleTechMediaId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(track.mediaId, techTextCandidate) {
        if (visibleTechMediaId != track.mediaId) {
            visibleTechMediaId = track.mediaId
            visibleTechText = ""
        }
        if (techTextCandidate.isBlank()) {
            visibleTechText = ""
        } else {
            delay(COMPACT_TECH_INFO_SETTLE_MS)
            visibleTechText = techTextCandidate
        }
    }

    AnimatedContent(
        targetState = visibleTechText,
        modifier = modifier,
        transitionSpec = {
            fadeIn(tween(COMPACT_TECH_INFO_FADE_MS)) togetherWith
                fadeOut(tween(COMPACT_TECH_INFO_FADE_MS))
        },
        label = "compact-tech-info",
    ) { text ->
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (text.isEmpty()) {
                        Modifier.clearAndSetSemantics {}
                    } else {
                        Modifier
                    },
                ),
            textAlign = alignment,
            minLines = 1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NowPlayingProgressSection(
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    trackId: String,
    isCachedTrack: Boolean,
    artworkColors: State<ArtworkColors>,
    sliderInactiveColor: Color,
    onArtwork: Color,
    verticalSpacing: Dp,
    onSeekTo: (Long) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val playbackProgress by playbackProgressFlow.collectAsStateWithLifecycle()
    val hasDuration = playbackProgress.durationMs > 0L
    val duration = playbackProgress.durationMs.coerceAtLeast(1L).toFloat()
    val bufferFraction = if (hasDuration) {
        (playbackProgress.bufferedPositionMs.toFloat() / duration).coerceIn(0f, 1f)
    } else {
        0f
    }
    // Once the buffer overlay reaches the end, switch to the solid "buffered" style
    // even if the disk cache isn't yet marked fully cached: the streaming overlay
    // (player + cache buffered position) and isStreamCached are different signals.
    val showCachedStyle = isCachedTrack ||
        (hasDuration && bufferFraction >= 0.999f)
    val sliderActiveColor = artworkColors.value.accent
    val sliderColors = SliderDefaults.colors(
        thumbColor = sliderActiveColor,
        activeTrackColor = sliderActiveColor,
        inactiveTrackColor = sliderInactiveColor,
    )
    val unbufferedTrackColor = onArtwork.copy(alpha = 0.14f)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var sliderValue by remember(trackId) {
        mutableFloatStateOf(playbackProgress.positionMs.toFloat())
    }
    var isDragging by remember(trackId) { mutableStateOf(false) }
    var pendingSeekPositionMs by remember(trackId) { mutableStateOf<Long?>(null) }

    LaunchedEffect(playbackProgress.positionMs, trackId) {
        val accept = shouldAcceptPlaybackProgressPosition(
            isDragging = isDragging,
            pendingSeekPositionMs = pendingSeekPositionMs,
            incomingPositionMs = playbackProgress.positionMs,
        )
        if (accept) {
            pendingSeekPositionMs = null
            sliderValue = playbackProgress.positionMs.toFloat()
        }
    }

    LaunchedEffect(pendingSeekPositionMs, trackId) {
        if (pendingSeekPositionMs != null) {
            delay(SEEK_PENDING_HOLD_TIMEOUT_MS)
            pendingSeekPositionMs = null
            if (!isDragging) {
                sliderValue = playbackProgress.positionMs.toFloat()
            }
        }
    }

    val timestampStyle = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    val thumbWidth = 4.dp
    val interactionSource = remember { MutableInteractionSource() }

    Column(verticalArrangement = Arrangement.spacedBy(minOf(verticalSpacing, 4.dp))) {
        Slider(
            modifier = Modifier.fillMaxWidth().padding(horizontal = thumbWidth / 2),
            value = sliderValue.coerceIn(0f, duration),
            enabled = hasDuration,
            onValueChange = {
                isDragging = true
                pendingSeekPositionMs = null
                sliderValue = it
            },
            onValueChangeFinished = {
                val targetMs = sliderValue.roundToLong()
                pendingSeekPositionMs = targetMs
                isDragging = false
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onSeekTo(targetMs)
            },
            valueRange = 0f..duration,
            colors = sliderColors,
            interactionSource = interactionSource,
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = interactionSource,
                    colors = sliderColors,
                    enabled = hasDuration,
                    thumbSize = DpSize(thumbWidth, 36.dp),
                )
            },
            track = { sliderState ->
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp),
                ) {
                    val range = sliderState.valueRange
                    val activeFraction = if (range.endInclusive > range.start) {
                        ((sliderState.value - range.start) / (range.endInclusive - range.start))
                            .coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val trackHeight = size.height
                    val outerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                    val innerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                    val thumbHalf = thumbWidth.roundToPx() / 2f
                    val gap = 4.dp.toPx()
                    // M3 Slider already lays out the track inset by half a thumb width on each end,
                    // so the thumb center in track-local coordinates sits linearly across size.width.
                    val thumbX = if (isRtl) {
                        size.width * (1f - activeFraction)
                    } else {
                        size.width * activeFraction
                    }
                    val clearance = thumbHalf + gap
                    val minVisibleSegmentWidth = 2.dp.toPx()

                    fun drawSegment(
                        left: Float,
                        right: Float,
                        startRadius: CornerRadius,
                        endRadius: CornerRadius,
                        color: Color,
                    ) {
                        if (right - left < minVisibleSegmentWidth) return
                        val path = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = left,
                                    top = 0f,
                                    right = right,
                                    bottom = trackHeight,
                                    topLeftCornerRadius = startRadius,
                                    bottomLeftCornerRadius = startRadius,
                                    topRightCornerRadius = endRadius,
                                    bottomRightCornerRadius = endRadius,
                                ),
                            )
                        }
                        drawPath(path = path, color = color)
                    }

                    if (!isRtl) {
                        // Played segment (strictly left of thumb clearance)
                        val activeEnd = (thumbX - clearance).coerceIn(0f, size.width)
                        drawSegment(
                            left = 0f,
                            right = activeEnd,
                            startRadius = outerRadius,
                            endRadius = innerRadius,
                            color = sliderActiveColor,
                        )
                        // Unplayed segment (strictly right of thumb clearance; never bleeds left)
                        val inactiveStart = (thumbX + clearance).coerceIn(0f, size.width)
                        val inactiveEnd = size.width
                        if (showCachedStyle) {
                            drawSegment(
                                left = inactiveStart,
                                right = inactiveEnd,
                                startRadius = innerRadius,
                                endRadius = outerRadius,
                                color = sliderInactiveColor,
                            )
                        } else {
                            drawSegment(
                                left = inactiveStart,
                                right = inactiveEnd,
                                startRadius = innerRadius,
                                endRadius = outerRadius,
                                color = unbufferedTrackColor,
                            )
                            val bufferX = (size.width * bufferFraction).coerceIn(0f, size.width)
                            val bufferedEnd = bufferX.coerceIn(inactiveStart, inactiveEnd)
                            if (bufferedEnd > inactiveStart) {
                                val bufferedEndRadius = if (bufferedEnd >= inactiveEnd - 1f) {
                                    outerRadius
                                } else {
                                    innerRadius
                                }
                                drawSegment(
                                    left = inactiveStart,
                                    right = bufferedEnd,
                                    startRadius = innerRadius,
                                    endRadius = bufferedEndRadius,
                                    color = sliderInactiveColor,
                                )
                            }
                        }
                        if (inactiveEnd - inactiveStart > trackHeight) {
                            drawCircle(
                                color = sliderActiveColor,
                                radius = 2.dp.toPx(),
                                center = Offset(size.width - trackHeight / 2f, trackHeight / 2f),
                            )
                        }
                    } else {
                        // RTL: Played segment is on the right
                        val activeStart = (thumbX + clearance).coerceIn(0f, size.width)
                        drawSegment(
                            left = activeStart,
                            right = size.width,
                            startRadius = innerRadius,
                            endRadius = outerRadius,
                            color = sliderActiveColor,
                        )
                        // RTL: Unplayed segment is strictly on the left
                        val inactiveStart = 0f
                        val inactiveEnd = (thumbX - clearance).coerceIn(0f, size.width)
                        if (showCachedStyle) {
                            drawSegment(
                                left = inactiveStart,
                                right = inactiveEnd,
                                startRadius = outerRadius,
                                endRadius = innerRadius,
                                color = sliderInactiveColor,
                            )
                        } else {
                            drawSegment(
                                left = inactiveStart,
                                right = inactiveEnd,
                                startRadius = outerRadius,
                                endRadius = innerRadius,
                                color = unbufferedTrackColor,
                            )
                            val bufferX = (size.width * (1f - bufferFraction))
                                .coerceIn(0f, size.width)
                            val bufferedStart = bufferX.coerceIn(inactiveStart, inactiveEnd)
                            if (inactiveEnd > bufferedStart) {
                                val bufferedStartRadius = if (bufferedStart <= inactiveStart + 1f) {
                                    outerRadius
                                } else {
                                    innerRadius
                                }
                                drawSegment(
                                    left = bufferedStart,
                                    right = inactiveEnd,
                                    startRadius = bufferedStartRadius,
                                    endRadius = innerRadius,
                                    color = sliderInactiveColor,
                                )
                            }
                        }
                        if (inactiveEnd - inactiveStart > trackHeight) {
                            drawCircle(
                                color = sliderActiveColor,
                                radius = 2.dp.toPx(),
                                center = Offset(trackHeight / 2f, trackHeight / 2f),
                            )
                        }
                    }
                }
            },
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDuration(sliderValue.roundToLong()),
                style = timestampStyle,
                color = onArtwork,
            )
            Text(
                text = formatDuration(playbackProgress.durationMs),
                style = timestampStyle,
                color = onArtwork,
            )
        }
    }
}

internal fun shouldAcceptPlaybackProgressPosition(
    isDragging: Boolean,
    pendingSeekPositionMs: Long?,
    incomingPositionMs: Long,
    toleranceMs: Long = SEEK_PENDING_TOLERANCE_MS,
): Boolean {
    if (isDragging) return false
    if (pendingSeekPositionMs == null) return true
    return abs(incomingPositionMs - pendingSeekPositionMs) <= toleranceMs
}

private const val SEEK_PENDING_TOLERANCE_MS = 1_200L
private const val SEEK_PENDING_HOLD_TIMEOUT_MS = 1_500L

@Composable
private fun PlayerActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    compact: Boolean,
    containerColor: Color,
) {
    val visuals = SakiTheme.visuals
    if (containerColor.alpha <= 0f) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(if (compact) 48.dp else 56.dp),
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        PressScaleIconButton(
            icon = icon,
            contentDescription = label,
            onClick = onClick,
            compact = compact,
            tint = LocalContentColor.current,
            containerColor = containerColor,
            cornerRadius = visuals.nowPlayingSecondaryControlCornerRadius,
            iconSize = visuals.nowPlayingSecondaryControlIconSize,
        )
    }
}

@Composable
private fun ToggleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    compact: Boolean = false,
    enabled: Boolean = true,
    role: Role = Role.Switch,
    semanticStateDescription: String? = null,
    selectedContainerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    selectedContentColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
    inactiveContainerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    val visuals = SakiTheme.visuals
    val hasSelectedContainer = visuals.nowPlayingToggleSelectedContainerAlpha > 0f
    val hasInactiveContainer = visuals.nowPlayingToggleContainerAlpha > 0f
    val onText = stringResource(R.string.common_on)
    val offText = stringResource(R.string.common_off)
    PressScaleIconButton(
        icon = icon,
        contentDescription = contentDescription,
        onClick = onClick,
        compact = compact,
        tint = if (active) {
            (if (hasSelectedContainer) {
                selectedContentColor
            } else {
                LocalContentColor.current
            }).copy(alpha = visuals.nowPlayingToggleSelectedIconAlpha)
        } else {
            LocalContentColor.current.copy(alpha = visuals.nowPlayingToggleIconAlpha)
        },
        containerColor = when {
            active -> selectedContainerColor.copy(
                alpha = visuals.nowPlayingToggleSelectedContainerAlpha,
            )
            hasInactiveContainer -> inactiveContainerColor.copy(
                alpha = visuals.nowPlayingToggleContainerAlpha,
            )
            else -> Color.Transparent
        },
        cornerRadius = visuals.nowPlayingSecondaryControlCornerRadius,
        iconSize = visuals.nowPlayingSecondaryControlIconSize,
        role = role,
        semanticStateDescription = semanticStateDescription ?: "$contentDescription: ${if (active) onText else offText}",
        enabled = enabled,
    )
}

@Composable
private fun PressScaleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    compact: Boolean = false,
    tint: Color? = null,
    containerColor: Color = Color.Transparent,
    cornerRadius: Dp = 28.dp,
    iconSize: Dp = 24.dp,
    buttonSize: Dp = if (compact) 48.dp else 56.dp,
    containerSize: Dp = buttonSize,
    role: Role = Role.Button,
    semanticStateDescription: String? = null,
    enabled: Boolean = true,
) {
    val baseTint = tint ?: MaterialTheme.colorScheme.onBackground
    val iconTint = if (enabled) {
        baseTint
    } else {
        baseTint.copy(alpha = baseTint.alpha * 0.38f)
    }
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (enabled && pressed) 0.85f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "PressScaleIconButtonPressScale",
    )

    Box(
        modifier = Modifier
            .size(buttonSize)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = role,
                onClick = onClick,
            )
            .then(
                if (semanticStateDescription != null) {
                    Modifier.semantics {
                        stateDescription = semanticStateDescription
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(containerSize)
                .clip(shape)
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}


@Composable
private fun currentMotionDurationScaleFactor(): Float {
    val compositionScope = rememberCoroutineScope()
    return compositionScope.coroutineContext[MotionDurationScale.Key]?.scaleFactor ?: 1f
}

@Composable
private fun rememberNowPlayingAutoScrollState(
    scrollKey: Any?,
    motionDurationScaleFactor: Float,
): ScrollState {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(scrollKey, scrollState.maxValue, density, motionDurationScaleFactor) {
        scrollState.scrollTo(0)
        if (scrollState.maxValue <= 0 || scrollState.maxValue == Int.MAX_VALUE) return@LaunchedEffect
        if (!nowPlayingAutoScrollEnabled(motionDurationScaleFactor)) return@LaunchedEffect

        delay(NOW_PLAYING_AUTO_SCROLL_EDGE_PAUSE_MS)
        val speedPxPerMs = with(density) {
            NOW_PLAYING_AUTO_SCROLL_SPEED_DP_PER_SECOND.dp.toPx()
        } / 1000f
        while (scrollState.maxValue > 0 && scrollState.maxValue != Int.MAX_VALUE) {
            val forwardDistance = (scrollState.maxValue - scrollState.value).coerceAtLeast(0)
            if (forwardDistance > 0) {
                scrollState.animateScrollTo(
                    scrollState.maxValue,
                    animationSpec = tween(
                        durationMillis = nowPlayingAutoScrollDurationMillis(forwardDistance, speedPxPerMs),
                        easing = LinearEasing,
                    ),
                )
            }
            delay(NOW_PLAYING_AUTO_SCROLL_EDGE_PAUSE_MS)

            val backwardDistance = scrollState.value.coerceAtLeast(0)
            if (backwardDistance > 0) {
                scrollState.animateScrollTo(
                    0,
                    animationSpec = tween(
                        durationMillis = nowPlayingAutoScrollDurationMillis(backwardDistance, speedPxPerMs),
                        easing = LinearEasing,
                    ),
                )
            }
            delay(NOW_PLAYING_AUTO_SCROLL_EDGE_PAUSE_MS)
        }
    }
    return scrollState
}

@Composable
private fun NowPlayingAutoScrollingText(
    text: String,
    style: TextStyle,
    color: Color,
    scrollKey: Any?,
    modifier: Modifier = Modifier,
) {
    val motionDurationScaleFactor = currentMotionDurationScaleFactor()
    if (!nowPlayingAutoScrollEnabled(motionDurationScaleFactor)) {
        Text(
            text = text,
            style = style,
            color = color,
            modifier = modifier,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }

    val scrollState = rememberNowPlayingAutoScrollState(
        scrollKey = scrollKey,
        motionDurationScaleFactor = motionDurationScaleFactor,
    )
    Box(modifier = modifier) {
        Row(
            modifier = Modifier.horizontalScroll(scrollState, enabled = false),
        ) {
            Text(
                text = text,
                style = style,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

@Composable
private fun MetadataLinkRow(
    track: PlaybackQueueItem,
    textStyle: TextStyle,
    artworkColors: State<ArtworkColors>,
    mutedColor: Color,
    canOpenArtist: (String?) -> Boolean,
    onOpenArtist: (String?) -> Unit,
    onOpenAlbum: () -> Unit,
) {
    val linkColor = artworkColors.value.accent
    val artistLinks = track.artists.ifEmpty {
        listOfNotNull(
            track.artist?.takeIf(String::isNotBlank)?.let { artist ->
                ArtistRef(
                    id = track.artistId.orEmpty(),
                    name = artist,
                )
            },
        )
    }
    val scrollKey = remember(track.mediaId, artistLinks, track.album, track.albumId) {
        buildString {
            append(track.mediaId)
            artistLinks.forEach { artist ->
                append('|')
                append(artist.id)
                append(':')
                append(artist.name)
            }
            append('|')
            append(track.album.orEmpty())
            append(':')
            append(track.albumId.orEmpty())
        }
    }
    val motionDurationScaleFactor = currentMotionDurationScaleFactor()
    val autoScrollEnabled = nowPlayingAutoScrollEnabled(motionDurationScaleFactor)
    val scrollState = rememberNowPlayingAutoScrollState(
        scrollKey = scrollKey,
        motionDurationScaleFactor = motionDurationScaleFactor,
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (autoScrollEnabled) {
                    Modifier.horizontalFadingEdge(scrollState)
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            modifier = Modifier.horizontalScroll(scrollState, enabled = !autoScrollEnabled),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            artistLinks.forEachIndexed { index, artist ->
                val artistId = artist.id.takeIf(String::isNotBlank)
                val canOpen = canOpenArtist(artistId)
                MetadataLinkText(
                    text = artist.name,
                    style = textStyle,
                    color = if (canOpen) linkColor else mutedColor,
                    enabled = canOpen,
                    onClick = { onOpenArtist(artistId) },
                )
                if (index != artistLinks.lastIndex) {
                    Text(
                        text = "/",
                        style = textStyle,
                        color = mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }

            if ((artistLinks.isNotEmpty() || !track.artist.isNullOrBlank()) && !track.album.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .background(
                            color = mutedColor,
                            shape = RoundedCornerShape(percent = 50),
                        ),
                )
            }
            track.album?.takeIf(String::isNotBlank)?.let { album ->
                MetadataLinkText(
                    text = album,
                    style = textStyle,
                    color = if (track.albumId != null) linkColor else mutedColor,
                    enabled = track.albumId != null,
                    onClick = onOpenAlbum,
                )
            }
        }
    }
}

internal fun Modifier.horizontalFadingEdge(
    scrollState: ScrollableState,
    fadeWidth: Dp = 14.dp,
): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fadeStart = scrollState.canScrollBackward
        val fadeEnd = scrollState.canScrollForward
        if (!fadeStart && !fadeEnd) return@drawWithContent
        val fadePx = fadeWidth.toPx().coerceAtMost(size.width / 3f)
        if (fadePx <= 0f) return@drawWithContent
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val fadeLeft = if (isRtl) fadeEnd else fadeStart
        val fadeRight = if (isRtl) fadeStart else fadeEnd
        if (fadeLeft) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startX = 0f,
                    endX = fadePx,
                ),
                topLeft = Offset.Zero,
                size = Size(fadePx, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
        if (fadeRight) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Black, Color.Transparent),
                    startX = size.width - fadePx,
                    endX = size.width,
                ),
                topLeft = Offset(size.width - fadePx, 0f),
                size = Size(fadePx, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
    }

@Composable
private fun MetadataLinkText(
    text: String,
    style: TextStyle,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "MetadataLinkTextPressScale",
    )

    Box(
        modifier = if (enabled) {
            Modifier.clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ).sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        } else {
            Modifier
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            style = style,
            color = color,
            modifier = Modifier.graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

internal fun nowPlayingAutoScrollEnabled(motionDurationScaleFactor: Float): Boolean =
    motionDurationScaleFactor > 0f

internal fun nowPlayingAutoScrollDurationMillis(distancePx: Int, speedPxPerMs: Float): Int {
    if (speedPxPerMs <= 0f) return NOW_PLAYING_AUTO_SCROLL_MIN_DURATION_MS
    return (distancePx / speedPxPerMs)
        .roundToInt()
        .coerceAtLeast(NOW_PLAYING_AUTO_SCROLL_MIN_DURATION_MS)
}

internal enum class QueueSheetAnchor { Hidden, Partial, Expanded }

internal data class QueueSheetAnchorOffsets(
    val expandedOffsetPx: Float,
    val partialOffsetPx: Float,
    val hiddenOffsetPx: Float,
)

internal fun calculatePortraitQueueSheetAnchors(
    fullHeightPx: Float,
    minExpandedOffsetPx: Float,
): QueueSheetAnchorOffsets {
    val safeHeight = fullHeightPx.coerceAtLeast(1f)
    val expanded = minExpandedOffsetPx.coerceIn(0f, safeHeight * 0.25f)
    val partial = (safeHeight * 0.5f).coerceIn(expanded, safeHeight)
    return QueueSheetAnchorOffsets(
        expandedOffsetPx = expanded,
        partialOffsetPx = partial,
        hiddenOffsetPx = safeHeight,
    )
}

internal fun resolveQueueSheetSettleTarget(
    offsetY: Float,
    velocityY: Float,
    velocityThresholdPx: Float,
    anchors: QueueSheetAnchorOffsets,
): QueueSheetAnchor {
    val clamped = offsetY.coerceIn(anchors.expandedOffsetPx, anchors.hiddenOffsetPx)
    val anchorOffsets = listOf(
        QueueSheetAnchor.Expanded to anchors.expandedOffsetPx,
        QueueSheetAnchor.Partial to anchors.partialOffsetPx,
        QueueSheetAnchor.Hidden to anchors.hiddenOffsetPx,
    )
    val expandSide = anchorOffsets.lastOrNull { it.second <= clamped } ?: anchorOffsets.first()
    val collapseSide = anchorOffsets.firstOrNull { it.second >= clamped } ?: anchorOffsets.last()
    return when {
        velocityY <= -velocityThresholdPx -> expandSide.first
        velocityY >= velocityThresholdPx -> collapseSide.first
        clamped - expandSide.second <= collapseSide.second - clamped -> expandSide.first
        else -> collapseSide.first
    }
}

/**
 * Measures the portrait queue sheet to match its visible on-screen height between Partial and
 * Expanded (so the LazyColumn viewport bottom stays aligned with the screen bottom in both states),
 * while holding at least the Partial height during Hidden <-> Partial transitions so the header and
 * list never squish as the sheet slides off-screen.
 */
internal fun calculatePortraitQueueSheetMeasuredHeightPx(
    fullHeightPx: Float,
    offsetY: Float,
    anchors: QueueSheetAnchorOffsets,
    maxHeightPx: Int,
): Int {
    val safeMaxHeight = maxHeightPx.coerceAtLeast(0)
    val maxExpandedHeight = (fullHeightPx - anchors.expandedOffsetPx)
        .roundToInt()
        .coerceIn(0, safeMaxHeight)
    val minPartialHeight = (fullHeightPx - anchors.partialOffsetPx)
        .roundToInt()
        .coerceIn(0, maxExpandedHeight)
    return (fullHeightPx - offsetY)
        .roundToInt()
        .coerceIn(minPartialHeight, maxExpandedHeight)
}

internal fun buildQueueItemKeys(queue: List<PlaybackQueueItem>): List<String> {
    val occurrenceCounts = HashMap<String, Int>(queue.size)
    return queue.map { item ->
        val base = item.mediaId.ifBlank { item.songId }
        val occurrence = occurrenceCounts.getOrDefault(base, 0)
        occurrenceCounts[base] = occurrence + 1
        "$base#$occurrence"
    }
}

@Composable
private fun LandscapeQueuePane(
    queue: List<PlaybackQueueItem>,
    currentIndex: Int,
    serversById: Map<Long, ServerConfig>,
    panelWidth: Dp,
    compactRows: Boolean,
    onSkipToQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onDismissed: () -> Unit,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val panelWidthPx = with(density) { panelWidth.toPx() }
    val hiddenTranslation = if (layoutDirection == LayoutDirection.Ltr) panelWidthPx else -panelWidthPx
    val settleSpec = remember {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    }
    var offsetX by remember(hiddenTranslation) { mutableFloatStateOf(hiddenTranslation) }
    val scope = rememberCoroutineScope()
    var motionJob by remember { mutableStateOf<Job?>(null) }

    fun dismissPane() {
        motionJob?.cancel()
        motionJob = scope.launch {
            animate(offsetX, hiddenTranslation, animationSpec = settleSpec) { value, _ -> offsetX = value }
            onDismissed()
        }
    }

    LaunchedEffect(hiddenTranslation) {
        animate(offsetX, 0f, animationSpec = settleSpec) { value, _ -> offsetX = value }
    }

    PredictiveBackHandler(enabled = true) { events ->
        motionJob?.cancel()
        val from = offsetX
        try {
            events.collect { event ->
                offsetX = lerp(from, hiddenTranslation, event.progress.coerceIn(0f, 1f))
            }
            animate(offsetX, hiddenTranslation, animationSpec = settleSpec) { value, _ -> offsetX = value }
            onDismissed()
        } catch (cancellation: CancellationException) {
            if (!scope.isActive) throw cancellation
            motionJob?.cancel()
            motionJob = scope.launch {
                animate(offsetX, 0f, animationSpec = settleSpec) { value, _ -> offsetX = value }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (1f - abs(offsetX / hiddenTranslation)).coerceIn(0f, 1f) * 0.38f
                }
                .background(Color.Black)
                .pointerInput(Unit) { detectTapGestures { dismissPane() } },
        )
        Surface(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(panelWidth)
                .fillMaxHeight()
                .semantics {
                    dismiss {
                        dismissPane()
                        true
                    }
                }
                .graphicsLayer { translationX = offsetX },
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
            tonalElevation = 2.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(
                            WindowInsetsSides.Top + WindowInsetsSides.End + WindowInsetsSides.Bottom,
                        ),
                    ),
            ) {
                val queueListState = rememberLazyListState(
                    initialFirstVisibleItemIndex = (currentIndex - 2).coerceAtLeast(0),
                )
                val queueKeys = remember(queue) { buildQueueItemKeys(queue) }
                val queuePositionText = if (currentIndex in queue.indices) {
                    stringResource(R.string.player_queue_position, currentIndex + 1, queue.size)
                } else {
                    queue.size.toString()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.player_queue),
                            style = if (compactRows) {
                                MaterialTheme.typography.headlineSmall
                            } else {
                                MaterialTheme.typography.headlineMedium
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = queuePositionText,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (currentIndex in queue.indices) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        queueListState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0))
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = stringResource(R.string.player_queue_jump_to_current),
                                )
                            }
                        }
                        IconButton(onClick = ::dismissPane) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.common_close),
                            )
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    state = queueListState,
                    contentPadding = PaddingValues(
                        start = if (compactRows) 12.dp else 16.dp,
                        end = if (compactRows) 12.dp else 16.dp,
                        bottom = if (compactRows) 12.dp else 16.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (compactRows) 6.dp else 8.dp),
                ) {
                    itemsIndexed(
                        items = queue,
                        key = { index, _ -> queueKeys[index] },
                    ) { index, item ->
                        QueueRow(
                            item = item,
                            isCurrent = index == currentIndex,
                            currentServer = item.serverId?.let { serversById[it] },
                            onClick = { onSkipToQueueItem(index) },
                            onRemove = { onRemoveQueueItem(index) },
                            compact = compactRows,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Custom anchored queue sheet (issue #317 phase 2).
 *
 * It owns a single [offsetY] (top inset of the sheet, in px) as the one source of truth for the
 * gesture, the drag, the nested scroll and the animations. Because there is no hand-off between a
 * "preview" value and a separate "commit" animation, the predictive back finishes by simply
 * *continuing* from the current offset into the target anchor with a critically-damped
 * (non-bouncy) spring — which is what removes the unnatural rebound on the Expanded -> Partial
 * back commit.
 */
@Composable
private fun PlayerQueueSheet(
    queue: List<PlaybackQueueItem>,
    currentIndex: Int,
    serversById: Map<Long, ServerConfig>,
    onSkipToQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onDismissed: () -> Unit,
) {
    // Critically damped: eases into the anchor, never overshoots -> never rebounds.
    val settleSpec = remember {
        spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    }
    val queueTitle = stringResource(R.string.player_queue)
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().obscuredByOverlay(false, focusOnShow = true).semantics {
            isTraversalGroup = true
            paneTitle = queueTitle
        },
    ) {
        val useLandscapePane = maxWidth > maxHeight
        if (useLandscapePane) {
            val compactRows = !supportsLargeScreenNowPlayingLayout(
                width = maxWidth,
                height = maxHeight,
            )
            LandscapeQueuePane(
                queue = queue,
                currentIndex = currentIndex,
                serversById = serversById,
                panelWidth = minOf(
                    NOW_PLAYING_LANDSCAPE_QUEUE_MAX_WIDTH,
                    maxWidth * NOW_PLAYING_LANDSCAPE_QUEUE_WIDTH_FRACTION,
                ),
                compactRows = compactRows,
                onSkipToQueueItem = onSkipToQueueItem,
                onRemoveQueueItem = onRemoveQueueItem,
                onDismissed = onDismissed,
            )
            return@BoxWithConstraints
        }

        val density = LocalDensity.current
        val fullHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat()
        val navBarBottomDp = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
        val verticalSpacing = if (maxHeight < 640.dp) 8.dp else 12.dp
        val anchors = calculatePortraitQueueSheetAnchors(
            fullHeightPx = fullHeightPx,
            minExpandedOffsetPx = maxOf(
                with(density) { 56.dp.toPx() },
                statusBarTopPx + with(density) { 12.dp.toPx() },
            ),
        )
        val expandedOffset = anchors.expandedOffsetPx
        val partialOffset = anchors.partialOffsetPx
        val hiddenOffset = anchors.hiddenOffsetPx

        fun offsetFor(anchor: QueueSheetAnchor): Float = when (anchor) {
            QueueSheetAnchor.Expanded -> expandedOffset
            QueueSheetAnchor.Partial -> partialOffset
            QueueSheetAnchor.Hidden -> hiddenOffset
        }

        // Mirror M3 ModalBottomSheet settling: a flick past the velocity threshold moves to the
        // next anchor in the fling direction; otherwise snap to the nearest anchor (positional).
        // The velocity rule is what makes a short one-handed swipe actually expand the sheet.
        val velocityThresholdPx = with(density) { 125.dp.toPx() }
        fun settleTarget(value: Float, velocityY: Float): QueueSheetAnchor =
            resolveQueueSheetSettleTarget(
                offsetY = value,
                velocityY = velocityY,
                velocityThresholdPx = velocityThresholdPx,
                anchors = anchors,
            )

        var offsetY by remember { mutableFloatStateOf(hiddenOffset) }
        var settledAnchor by remember { mutableStateOf(QueueSheetAnchor.Hidden) }
        val scope = rememberCoroutineScope()
        var motionJob by remember { mutableStateOf<Job?>(null) }

        fun settleTo(anchor: QueueSheetAnchor) {
            settledAnchor = anchor
            motionJob?.cancel()
            motionJob = scope.launch {
                animate(offsetY, offsetFor(anchor), animationSpec = settleSpec) { value, _ -> offsetY = value }
                if (anchor == QueueSheetAnchor.Hidden) onDismissed()
            }
        }

        // Animate in from the bottom to the half anchor on first show.
        LaunchedEffect(Unit) { settleTo(QueueSheetAnchor.Partial) }

        // Keep offsetY aligned when window height changes (e.g. split-screen / foldable resize).
        LaunchedEffect(anchors) {
            if (settledAnchor != QueueSheetAnchor.Hidden) {
                if (motionJob?.isActive != true) {
                    offsetY = offsetFor(settledAnchor)
                } else {
                    offsetY = offsetY.coerceIn(expandedOffset, hiddenOffset)
                    settleTo(settledAnchor)
                }
            }
        }

        // Predictive back: Expanded -> Partial -> Hidden, with a live preview that follows the
        // gesture and a non-bouncy commit so the half-screen settle does not rebound.
        PredictiveBackHandler(enabled = settledAnchor != QueueSheetAnchor.Hidden) { events ->
            motionJob?.cancel()
            val start = settledAnchor
            val target = if (start == QueueSheetAnchor.Expanded) QueueSheetAnchor.Partial else QueueSheetAnchor.Hidden
            val from = offsetY
            val to = offsetFor(target)
            try {
                events.collect { event -> offsetY = lerp(from, to, event.progress.coerceIn(0f, 1f)) }
                // Committed: keep going from the current offset into the target anchor.
                settledAnchor = target
                animate(offsetY, to, animationSpec = settleSpec) { value, _ -> offsetY = value }
                if (target == QueueSheetAnchor.Hidden) onDismissed()
            } catch (cancellation: CancellationException) {
                if (!scope.isActive) throw cancellation
                // Back cancellation also cancels the handler job. Use the sheet-owned scope so
                // the return animation survives, while disposal still cancels it with the sheet.
                motionJob?.cancel()
                motionJob = scope.launch {
                    animate(offsetY, from, animationSpec = settleSpec) { value, _ -> offsetY = value }
                }
            }
        }

        // Scrim — alpha read deferred into the graphics layer so dragging does not recompose.
        val scrimRangePx = (hiddenOffset - partialOffset).coerceAtLeast(1f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = ((hiddenOffset - offsetY) / scrimRangePx).coerceIn(0f, 1f) * 0.45f
                }
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures { settleTo(QueueSheetAnchor.Hidden) }
                },
        )

        val nestedScrollConnection = remember(anchors) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    // Only user drags move the sheet; ignore momentum/fling so a leftover list
                    // fling can't re-expand or dismiss the sheet during/after a back commit.
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    val delta = available.y
                    // Dragging up first expands the sheet until it reaches the top anchor.
                    if (delta < 0f && offsetY > expandedOffset) {
                        motionJob?.cancel()
                        val newOffset = (offsetY + delta).coerceAtLeast(expandedOffset)
                        val consumed = newOffset - offsetY
                        offsetY = newOffset
                        return Offset(0f, consumed)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    val delta = available.y
                    // Dragging down once the list is at the top collapses the sheet.
                    if (delta > 0f) {
                        motionJob?.cancel()
                        val newOffset = (offsetY + delta).coerceAtMost(hiddenOffset)
                        val used = newOffset - offsetY
                        offsetY = newOffset
                        return Offset(0f, used)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (offsetY > expandedOffset) {
                        settleTo(settleTarget(offsetY, available.y))
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    dismiss {
                        settleTo(QueueSheetAnchor.Hidden)
                        true
                    }
                }
                .offset { IntOffset(0, offsetY.roundToInt()) }
                .layout { measurable, constraints ->
                    val sheetHeightPx = calculatePortraitQueueSheetMeasuredHeightPx(
                        fullHeightPx = fullHeightPx,
                        offsetY = offsetY,
                        anchors = anchors,
                        maxHeightPx = constraints.maxHeight,
                    )
                    val placeable = measurable.measure(
                        constraints.copy(
                            minHeight = sheetHeightPx,
                            maxHeight = sheetHeightPx,
                        ),
                    )
                    layout(placeable.width, sheetHeightPx) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .nestedScroll(nestedScrollConnection),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            tonalElevation = 1.dp,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                val queueListState = rememberLazyListState(
                    initialFirstVisibleItemIndex = (currentIndex - 2).coerceAtLeast(0),
                )
                val queueKeys = remember(queue) { buildQueueItemKeys(queue) }
                val queuePositionText = if (currentIndex in queue.indices) {
                    stringResource(R.string.player_queue_position, currentIndex + 1, queue.size)
                } else {
                    queue.size.toString()
                }
                // The whole header (handle + title) is the drag grab area so the sheet can be
                // expanded/collapsed one-handed like the M3 ModalBottomSheet, not only via the pill.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .draggable(
                            state = rememberDraggableState { delta ->
                                offsetY = (offsetY + delta).coerceIn(expandedOffset, hiddenOffset)
                            },
                            orientation = Orientation.Vertical,
                            onDragStarted = { motionJob?.cancel() },
                            onDragStopped = { velocity -> settleTo(settleTarget(offsetY, velocity)) },
                        ),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(vertical = 12.dp)
                                .size(width = 32.dp, height = 4.dp)
                                .background(
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    RoundedCornerShape(2.dp),
                                ),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.player_queue),
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            Text(
                                text = queuePositionText,
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (currentIndex in queue.indices) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        queueListState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0))
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = stringResource(R.string.player_queue_jump_to_current),
                                )
                            }
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    state = queueListState,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = 28.dp + navBarBottomDp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(verticalSpacing),
                ) {
                    itemsIndexed(
                        items = queue,
                        key = { index, _ -> queueKeys[index] },
                    ) { index, item ->
                        QueueRow(
                            item = item,
                            isCurrent = index == currentIndex,
                            currentServer = item.serverId?.let { serversById[it] },
                            onClick = { onSkipToQueueItem(index) },
                            onRemove = { onRemoveQueueItem(index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueRow(
    item: PlaybackQueueItem,
    isCurrent: Boolean,
    currentServer: ServerConfig?,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    compact: Boolean = false,
) {
    val visuals = SakiTheme.visuals
    val haptic = LocalHapticFeedback.current
    val playingLabel = stringResource(R.string.player_now_playing)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .selectable(selected = isCurrent, role = Role.RadioButton, onClick = onClick)
            .semantics { if (isCurrent) stateDescription = playingLabel },
        shape = MaterialTheme.shapes.large,
        color = if (isCurrent) {
            MaterialTheme.colorScheme.primaryContainer.copy(
                alpha = visuals.nowPlayingQueueSelectedContainerAlpha,
            )
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = visuals.nowPlayingQueueContainerAlpha)
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compact) 10.dp else 14.dp,
                    vertical = if (compact) 8.dp else 12.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtworkCard(
                model = item.queueArtworkModel(currentServer),
                contentDescription = null,
                modifier = Modifier.size(if (compact) 40.dp else 48.dp),
                cornerRadiusDp = if (compact) 12 else 16,
                requestSizePx = THUMBNAIL_COVER_ART_SIZE_PX,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (compact) 10.dp else 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = item.title,
                    style = if (compact) {
                        MaterialTheme.typography.titleSmall
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(item.artist, item.album).joinToString(" • "),
                    style = if (compact) {
                        MaterialTheme.typography.bodySmall
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isCurrent) {
                Icon(Icons.Rounded.Check, contentDescription = null)
            } else {
                IconButton(
                    modifier = Modifier.size(48.dp),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onRemove()
                    },
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.common_remove))
                }
            }
        }
    }
}

@Composable
private fun localizeQualityLabel(label: String): String {
    val resId = when (label) {
        "Original" -> R.string.stream_quality_original
        "320 kbps" -> R.string.stream_quality_320_kbps
        "256 kbps" -> R.string.stream_quality_256_kbps
        "192 kbps" -> R.string.stream_quality_192_kbps
        "160 kbps" -> R.string.stream_quality_160_kbps
        "128 kbps" -> R.string.stream_quality_128_kbps
        "96 kbps" -> R.string.stream_quality_96_kbps
        else -> return label
    }
    return stringResource(resId)
}

@Composable
private fun DetailLine(label: String, value: String?) {
    val unknown = stringResource(R.string.detail_unknown)
    Text(
        text = stringResource(
            R.string.detail_line_format,
            label,
            value.orEmpty().ifBlank { unknown },
        ),
        style = MaterialTheme.typography.bodyLarge,
    )
}

private fun PlaybackQueueItem.queueArtworkModel(server: ServerConfig?): Any? {
    return when {
        !coverArtPath.isNullOrBlank() -> File(coverArtPath)
        server != null -> resolveArtworkModel(server, coverArtId, null)
        !artworkUri.isNullOrBlank() -> artworkUri
        else -> null
    }
}

private fun PlaybackQueueItem.artworkIdentityKey(): String {
    return listOf(
        mediaId,
        serverId?.toString().orEmpty(),
        coverArtId.orEmpty(),
        coverArtPath.orEmpty(),
        artworkUri.orEmpty(),
    ).joinToString("|")
}

private data class NowPlayingVisualSnapshot(
    val queue: List<PlaybackQueueItem>,
    val currentIndex: Int,
    val currentTrack: PlaybackQueueItem,
)

@Composable
private fun rememberNowPlayingVisualSnapshot(
    queue: List<PlaybackQueueItem>,
    currentIndex: Int,
    currentTrack: PlaybackQueueItem,
): NowPlayingVisualSnapshot {
    val candidate = remember(queue, currentIndex, currentTrack) {
        buildNowPlayingVisualSnapshot(queue, currentIndex, currentTrack)
    }
    var snapshot by remember {
        mutableStateOf(candidate ?: fallbackNowPlayingVisualSnapshot(queue, currentIndex, currentTrack))
    }

    LaunchedEffect(candidate) {
        if (candidate != null) {
            snapshot = candidate
        }
    }

    return candidate ?: snapshot
}

private fun buildNowPlayingVisualSnapshot(
    queue: List<PlaybackQueueItem>,
    currentIndex: Int,
    currentTrack: PlaybackQueueItem,
): NowPlayingVisualSnapshot? {
    if (currentIndex !in queue.indices) return null
    if (queue[currentIndex].songId != currentTrack.songId) return null
    return NowPlayingVisualSnapshot(
        queue = queue.withVisualCurrentItem(currentIndex, currentTrack),
        currentIndex = currentIndex,
        currentTrack = currentTrack,
    )
}

private fun fallbackNowPlayingVisualSnapshot(
    queue: List<PlaybackQueueItem>,
    currentIndex: Int,
    currentTrack: PlaybackQueueItem,
): NowPlayingVisualSnapshot {
    val safeIndex = currentIndex.takeIf { it in queue.indices }
    if (safeIndex != null && queue[safeIndex].songId == currentTrack.songId) {
        return NowPlayingVisualSnapshot(
            queue = queue.withVisualCurrentItem(safeIndex, currentTrack),
            currentIndex = safeIndex,
            currentTrack = currentTrack,
        )
    }
    return NowPlayingVisualSnapshot(
        queue = listOf(currentTrack),
        currentIndex = 0,
        currentTrack = currentTrack,
    )
}

private fun List<PlaybackQueueItem>.withVisualCurrentItem(
    currentIndex: Int,
    currentTrack: PlaybackQueueItem,
): List<PlaybackQueueItem> {
    val currentItem = getOrNull(currentIndex) ?: return this
    if (currentItem == currentTrack || currentItem.hasSameArtworkVisual(currentTrack)) return this
    return toMutableList().also { it[currentIndex] = currentTrack }
}

private fun PlaybackQueueItem.hasSameArtworkVisual(other: PlaybackQueueItem): Boolean {
    return title == other.title && artworkIdentityKey() == other.artworkIdentityKey()
}

private class NowPlayingArtworkMotionState(initialPosition: Float) {
    var position by mutableFloatStateOf(initialPosition)
    var velocity by mutableFloatStateOf(0f)
    var isScrollInProgress by mutableStateOf(false)
}

@Composable
private fun rememberNowPlayingArtworkMotionState(
    currentIndex: Int,
    visible: Boolean,
): NowPlayingArtworkMotionState {
    return remember(visible) { NowPlayingArtworkMotionState(currentIndex.coerceAtLeast(0).toFloat()) }
}

private data class ArtworkColors(
    val dominant: Color,
    val accent: Color,
)

private data class ArtworkPageRequest(
    val page: Int,
    val sequence: Int,
)

private data class ArtworkPresentationRequest(
    val key: String,
    val model: Any?,
)

@Composable
private fun UpdateArtworkColors(
    displayedColors: MutableState<ArtworkColors>,
    queue: List<PlaybackQueueItem>,
    serversById: Map<Long, ServerConfig>,
    motionState: NowPlayingArtworkMotionState,
    currentIndex: Int,
    skipPending: Boolean,
    visible: Boolean,
    isDark: Boolean,
    fallbackDominant: Color,
    fallbackAccent: Color,
    prewarmRadius: Int,
) {
    val scrolling = motionState.isScrollInProgress
    val freeze = scrolling || skipPending
    val targetColors = rememberMotionArtworkColors(
        queue = queue,
        serversById = serversById,
        position = if (freeze) currentIndex.toFloat() else motionState.position,
        currentIndex = currentIndex,
        freezePresentationUpdates = freeze,
        isDark = isDark,
        fallbackDominant = fallbackDominant,
        fallbackAccent = fallbackAccent,
        prewarmRadius = prewarmRadius,
    )
    val followImmediately = scrolling || !visible
    LaunchedEffect(displayedColors, targetColors, followImmediately) {
        if (followImmediately) {
            displayedColors.value = targetColors
            return@LaunchedEffect
        }
        val startColors = displayedColors.value
        if (startColors == targetColors) return@LaunchedEffect
        withFixedArtworkMotionDurationScale {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = tween(ARTWORK_BACKGROUND_SETTLE_MS),
            ) { fraction, _ ->
                displayedColors.value = ArtworkColors(
                    dominant = lerp(startColors.dominant, targetColors.dominant, fraction),
                    accent = lerp(startColors.accent, targetColors.accent, fraction),
                )
            }
        }
    }
}

@Composable
private fun rememberArtworkSeed(model: Any?): Color? {
    val context = LocalContext.current.applicationContext
    var seed by remember(model) { mutableStateOf(model?.cachedArtworkPresentation()?.seedColor) }
    LaunchedEffect(model) {
        val target = model ?: return@LaunchedEffect
        if (seed == null) seed = loadArtworkPresentation(context, target).seedColor
    }
    return seed
}

@Composable
private fun rememberMotionArtworkColors(
    queue: List<PlaybackQueueItem>,
    serversById: Map<Long, ServerConfig>,
    position: Float,
    currentIndex: Int,
    freezePresentationUpdates: Boolean,
    isDark: Boolean,
    fallbackDominant: Color,
    fallbackAccent: Color,
    prewarmRadius: Int,
): ArtworkColors {
    if (queue.isEmpty()) {
        return ArtworkColors(fallbackDominant, fallbackAccent)
    }

    val context = LocalContext.current.applicationContext
    var presentations by remember { mutableStateOf<Map<String, ArtworkPresentation>>(emptyMap()) }
    var appliedPresentations by remember { mutableStateOf<Map<String, ArtworkPresentation>>(emptyMap()) }
    // While the queue is reordered under us (e.g. toggling shuffle) the pager
    // position briefly indexes a different song in the new order, which flashes
    // the background gradient. During artwork motion, keep the background fixed
    // too, so the full player does not recompose on every pager offset tick.
    val orderKeys = remember(queue) { queue.map { it.mediaId } }
    val anchor = remember { ReorderColorAnchor() }
    if (anchor.orderKeys != orderKeys) {
        anchor.active = anchor.initialized
        anchor.orderKeys = orderKeys
        anchor.initialized = true
    }
    if (!freezePresentationUpdates && position.roundToInt() == currentIndex) anchor.active = false
    val effectivePosition = if (freezePresentationUpdates || anchor.active) {
        currentIndex.toFloat()
    } else {
        position
    }
    val clampedPosition = effectivePosition.coerceIn(0f, queue.lastIndex.toFloat())
    val fromPage = floor(clampedPosition).toInt().coerceIn(0, queue.lastIndex)
    val toPage = ceil(clampedPosition).toInt().coerceIn(0, queue.lastIndex)
    val fraction = (clampedPosition - fromPage).coerceIn(0f, 1f)
    val centerPage = clampedPosition.roundToInt().coerceIn(0, queue.lastIndex)
    val pageRequests = remember(queue, serversById, centerPage, prewarmRadius) {
        (centerPage - prewarmRadius..centerPage + prewarmRadius)
            .filter { it in queue.indices }
            .associateWith { page ->
                val item = queue[page]
                ArtworkPresentationRequest(
                    key = item.artworkIdentityKey(),
                    model = item.queueArtworkModel(item.serverId?.let { serversById[it] }),
                )
            }
    }

    LaunchedEffect(pageRequests) {
        var loadedPresentations = presentations
        for (request in pageRequests.values) {
            val model = request.model ?: continue
            if (loadedPresentations[request.key]?.hasColors != true) {
                val presentation = loadArtworkPresentation(context, model)
                if (!presentation.hasColors) continue
                loadedPresentations = loadedPresentations + (request.key to presentation)
                presentations = loadedPresentations
            }
        }
    }

    LaunchedEffect(freezePresentationUpdates, presentations) {
        if (!freezePresentationUpdates) {
            appliedPresentations = presentations
        }
    }

    @Composable
    fun colorsFor(page: Int): ArtworkColors {
        val item = queue.getOrNull(page)
        val key = item?.artworkIdentityKey()
        val cachedPresentation = item
            ?.queueArtworkModel(item.serverId?.let { serversById[it] })
            ?.cachedArtworkPresentation()
        val presentation = key
            ?.let { appliedPresentations[it]?.takeIf { presentation -> presentation.hasColors } }
            ?: cachedPresentation
        return remember(presentation, isDark, fallbackDominant, fallbackAccent) {
            presentation.resolveColors(isDark, fallbackDominant, fallbackAccent)
        }
    }

    val fromColors = colorsFor(fromPage)
    if (fromPage == toPage) return fromColors
    val toColors = colorsFor(toPage)
    return ArtworkColors(
        dominant = lerp(fromColors.dominant, toColors.dominant, fraction),
        accent = lerp(fromColors.accent, toColors.accent, fraction),
    )
}

private data class ArtworkPresentation(
    val dominantColor: Color? = null,
    val accentColor: Color? = null,
    val seedColor: Color? = null,
) {
    val hasColors: Boolean
        get() = dominantColor != null || accentColor != null || seedColor != null
}

private fun ArtworkPresentation?.resolveColors(
    isDark: Boolean,
    fallbackDominant: Color,
    fallbackAccent: Color,
): ArtworkColors = this?.seedColor?.let { expressiveArtworkColors(it, isDark) } ?: ArtworkColors(
    dominant = this?.dominantColor ?: fallbackDominant,
    accent = this?.accentColor ?: fallbackAccent,
)

// Material Expressive: map the artwork seed to tonal roles via HCT. Chroma is clamped
// (calmer than the raw swatch, vividness retained) and tones are fixed so contrast
// between the accent, the background tint and on-surface text holds for any hue.
private fun expressiveArtworkColors(seed: Color, isDark: Boolean): ArtworkColors {
    val hct = Hct.fromInt(seed.toArgb())
    val accent = Hct.from(hct.hue, hct.chroma.coerceIn(32.0, 64.0), if (isDark) 80.0 else 44.0)
    val base = Hct.from(hct.hue, hct.chroma.coerceIn(8.0, 20.0), if (isDark) 26.0 else 92.0)
    return ArtworkColors(dominant = Color(base.toInt()), accent = Color(accent.toInt()))
}

private class LyricsAvailabilityMemory(var lastResolvedHasLyrics: Boolean = false)

private class ReorderColorAnchor {
    var orderKeys: List<String> = emptyList()
    var active = false
    var initialized = false
}

@Composable
internal fun NowPlayingArtworkStage(
    modifier: Modifier = Modifier,
    artwork: @Composable (Modifier) -> Unit,
    overlay: @Composable (Modifier) -> Unit,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .clip(RoundedCornerShape(34.dp)),
            contentAlignment = Alignment.Center,
        ) {
            artwork(Modifier.fillMaxSize())
            overlay(Modifier.fillMaxSize())
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NowPlayingArtworkPagerHost(
    queue: List<PlaybackQueueItem>,
    currentIndex: Int,
    currentTrack: PlaybackQueueItem,
    serversById: Map<Long, ServerConfig>,
    motionState: NowPlayingArtworkMotionState,
    visualSkipRequest: ArtworkPageRequest?,
    useProgrammaticMotion: Boolean,
    useArtworkBackdrop: Boolean,
    userScrollEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    onArtworkClick: (() -> Unit)?,
    onUserSelectQueueItem: (Int) -> Unit,
) {
    val targetPage = currentIndex.coerceAtLeast(0)
    val requestedVisualPage = visualSkipRequest?.page?.takeIf { it in queue.indices }
    val visualTargetPage = requestedVisualPage ?: targetPage
    val visualSkipSequence = visualSkipRequest?.sequence
    val queueIdentity = remember(queue) { queue.map { it.artworkIdentityKey() } }
    val latestOnUserSelectQueueItem by rememberUpdatedState(onUserSelectQueueItem)
    var stableQueue by remember { mutableStateOf(queue) }
    val artworkPagerState = rememberPagerState(
        initialPage = targetPage,
        pageCount = { stableQueue.size.coerceAtLeast(1) },
    )
    var userPagerNavigationArmed by remember { mutableStateOf(false) }

    var lastTrackId by remember { mutableStateOf(currentTrack.songId) }
    // Programmatic sync keeps pager state aligned but never drives playback.
    // Any real pager scroll (touch, accessibility semantics, keyboard) arms selection; a pure
    // resize/remeasure changes pages without entering scroll progress and is restored instead.
    var programmaticPagerSync by remember { mutableStateOf(false) }
    var lastProgrammaticSettledPage by remember { mutableStateOf<Int?>(null) }
    var lastPlaybackTargetPage by remember { mutableStateOf(targetPage) }

    // Stabilize artwork during deferred queue expansion:
    // update the page count first, then move after any insertion before the
    // current item. Track changes use the pager's own animation so there is
    // only one artwork render path and no overlay handoff frame.
    LaunchedEffect(
        visualTargetPage,
        visualSkipSequence,
        currentTrack.songId,
        queueIdentity,
        useProgrammaticMotion,
    ) {
        val isLocalVisualSkip = requestedVisualPage != null && requestedVisualPage != targetPage
        if (isLocalVisualSkip && artworkPagerState.currentPage != visualTargetPage) {
            stableQueue = queue
            programmaticPagerSync = true
            try {
                val distancePages = abs(
                    visualTargetPage - (artworkPagerState.currentPage + artworkPagerState.currentPageOffsetFraction),
                )
                artworkPagerState.moveArtworkMotionToPage(
                    page = visualTargetPage,
                    motionState = motionState,
                    distancePages = distancePages,
                    useProgrammaticMotion = useProgrammaticMotion,
                    velocityBoostPagesPerSecond = if (visualTargetPage > artworkPagerState.currentArtworkPosition()) {
                        ARTWORK_BUTTON_SKIP_INITIAL_VELOCITY_PAGES
                    } else {
                        -ARTWORK_BUTTON_SKIP_INITIAL_VELOCITY_PAGES
                    },
                )
            } finally {
                lastProgrammaticSettledPage = artworkPagerState.settledPage
                programmaticPagerSync = false
            }
        }
        if (!isLocalVisualSkip && currentTrack.songId == lastTrackId && artworkPagerState.currentPage != targetPage) {
            stableQueue = queue
            withFrameNanos { }
            while (artworkPagerState.isScrollInProgress) {
                withFrameNanos { }
            }
            // A size/orientation remeasure can temporarily move currentPage without starting a
            // pager scroll. Touch, accessibility and keyboard navigation all enter scroll progress;
            // only a page move armed by that progress may drive playback.
            val userMovedPager = userPagerNavigationArmed
            if (!userMovedPager && artworkPagerState.currentPage != targetPage) {
                programmaticPagerSync = true
                try {
                    artworkPagerState.scrollToPage(targetPage)
                    motionState.position = targetPage.toFloat()
                    withFrameNanos { }
                } finally {
                    lastProgrammaticSettledPage = artworkPagerState.settledPage
                    programmaticPagerSync = false
                }
            }
        } else {
            stableQueue = queue
        }
        if (!isLocalVisualSkip && currentTrack.songId != lastTrackId && artworkPagerState.currentPage != targetPage) {
            stableQueue = queue
            withFrameNanos { }
            programmaticPagerSync = true
            try {
                val distancePages = abs(
                    targetPage - (artworkPagerState.currentPage + artworkPagerState.currentPageOffsetFraction),
                )
                artworkPagerState.moveArtworkMotionToPage(
                    page = targetPage,
                    motionState = motionState,
                    distancePages = distancePages,
                    useProgrammaticMotion = useProgrammaticMotion,
                )
            } finally {
                lastProgrammaticSettledPage = artworkPagerState.settledPage
                programmaticPagerSync = false
            }
        }
        lastTrackId = currentTrack.songId
        lastPlaybackTargetPage = targetPage
    }

    LaunchedEffect(artworkPagerState, motionState) {
        snapshotFlow {
            val maxPage = (artworkPagerState.pageCount - 1).coerceAtLeast(0)
            val position = (
                artworkPagerState.currentPage +
                    artworkPagerState.currentPageOffsetFraction
                ).coerceIn(0f, maxPage.toFloat())
            position to artworkPagerState.isScrollInProgress
        }
            .distinctUntilChanged()
            .collect { (position, isScrollInProgress) ->
                motionState.position = position
                motionState.isScrollInProgress = isScrollInProgress
            }
    }

    val currentPlaybackIndex by rememberUpdatedState(currentIndex)
    val currentQueueSize by rememberUpdatedState(queue.size)
    LaunchedEffect(artworkPagerState) {
        snapshotFlow {
            Triple(
                artworkPagerState.settledPage,
                artworkPagerState.isScrollInProgress,
                programmaticPagerSync,
            )
        }
            .distinctUntilChanged()
            .collect { (page, isScrolling, isProgrammatic) ->
                if (shouldArmArtworkPagerNavigation(isScrolling, isProgrammatic)) {
                    userPagerNavigationArmed = true
                    return@collect
                }
                if (isScrolling) return@collect
                if (isProgrammatic) {
                    lastProgrammaticSettledPage = page
                    return@collect
                }
                if (lastProgrammaticSettledPage == page) {
                    lastProgrammaticSettledPage = null
                    userPagerNavigationArmed = false
                    return@collect
                }

                val selectedPage = settledArtworkPagerSelection(
                    page = page,
                    currentPlaybackIndex = currentPlaybackIndex,
                    queueSize = currentQueueSize,
                    userNavigationArmed = userPagerNavigationArmed,
                )
                if (userPagerNavigationArmed) userPagerNavigationArmed = false
                selectedPage?.let { latestOnUserSelectQueueItem(it) }
            }
    }

    // Content-stable, unique key per slot: keep the page index OUT of the key so
    // reordering (e.g. shuffle) moves the existing artwork composable instead of
    // recreating it (which would reload the image and flash). The occurrence count
    // disambiguates duplicate mediaIds.
    val queueKeyOccurrence = remember(stableQueue) {
        val seen = HashMap<String, Int>()
        IntArray(stableQueue.size) { i ->
            val id = stableQueue[i].mediaId
            (seen[id] ?: 0).also { seen[id] = it + 1 }
        }
    }

    val effectiveUserScrollEnabled by remember(userScrollEnabled, artworkPagerState) {
        derivedStateOf {
            userScrollEnabled || (artworkPagerState.isScrollInProgress && !programmaticPagerSync)
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        HorizontalPager(
            state = artworkPagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = effectiveUserScrollEnabled,
            pageSpacing = 16.dp,
            beyondViewportPageCount = 1,
            key = { page ->
                stableQueue.getOrNull(page)?.let { "queue-${it.mediaId}-${queueKeyOccurrence.getOrElse(page) { 0 }}" } ?: "empty-$page"
            },
        ) { page ->
            NowPlayingArtworkFrame(
                item = stableQueue.getOrNull(page),
                serversById = serversById,
                showBackdrop = useArtworkBackdrop && !motionState.isScrollInProgress,
                modifier = Modifier.fillMaxSize(),
                onClick = onArtworkClick.takeIf { page == targetPage },
            )
        }
    }
}

@Composable
private fun NowPlayingArtworkFrame(
    item: PlaybackQueueItem?,
    serversById: Map<Long, ServerConfig>,
    showBackdrop: Boolean,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        val clickInteractionSource = remember { MutableInteractionSource() }
        val clickModifier = if (onClick != null) {
            val lyricsLabel = stringResource(R.string.player_lyrics)
            Modifier.clickable(
                interactionSource = clickInteractionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ).semantics { contentDescription = lyricsLabel }
        } else {
            Modifier
        }
        val artworkModel = item?.queueArtworkModel(item.serverId?.let { serversById[it] })
        val frameModifier = contentModifier
            .aspectRatio(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(34.dp))
            .then(clickModifier)
        if (artworkModel != null) {
            NowPlayingLayeredArtwork(
                model = artworkModel,
                showBackdrop = showBackdrop,
                modifier = frameModifier,
            )
        } else {
            ArtworkCard(
                model = null,
                contentDescription = null,
                modifier = frameModifier,
                cornerRadiusDp = 34,
                contentScale = ContentScale.Fit,
            )
        }
    }
}

@Composable
private fun NowPlayingLayeredArtwork(
    model: Any,
    showBackdrop: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val visuals = SakiTheme.visuals
    val imageRequest = remember(model, context) {
        ImageRequest.Builder(context)
            .data(model)
            .size(FULL_COVER_ART_SIZE_PX)
            .build()
    }
    val painter = rememberAsyncImagePainter(model = imageRequest)
    val backdropRenderEffect = remember(showBackdrop) {
        if (showBackdrop && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            RenderEffect.createBlurEffect(
                NOW_PLAYING_ARTWORK_BACKDROP_BLUR_RADIUS_PX,
                NOW_PLAYING_ARTWORK_BACKDROP_BLUR_RADIUS_PX,
                Shader.TileMode.CLAMP,
            ).asComposeRenderEffect()
        } else {
            null
        }
    }

    Box(
        modifier = modifier.background(
            MaterialTheme.colorScheme.surfaceVariant.copy(
                alpha = visuals.nowPlayingArtworkBackdropContainerAlpha,
            ),
        ),
    ) {
        if (showBackdrop && backdropRenderEffect != null) {
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = NOW_PLAYING_ARTWORK_BACKDROP_SCALE
                        scaleY = NOW_PLAYING_ARTWORK_BACKDROP_SCALE
                        renderEffect = backdropRenderEffect
                    },
                contentScale = ContentScale.Crop,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = visuals.nowPlayingArtworkBackdropOverlayAlpha)),
            )
        }
        Image(
            painter = painter,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
    }
}

private const val ARTWORK_PRESENTATION_CACHE_ENTRIES = 64
private const val ARTWORK_PREWARM_RADIUS_PAGES = 3
private const val ARTWORK_SCORE_SAMPLE_COUNT = 16384
private const val ARTWORK_BACKGROUND_SETTLE_MS = 180
private const val ARTWORK_BUTTON_SKIP_CONFIRM_TIMEOUT_MS = 900L
internal const val MAX_SEEK_TO_PREVIOUS_POSITION_MS = 3_000L
internal const val PREVIOUS_SKIP_PROGRESS_POLL_HEADROOM_MS = 500L

internal fun shouldRequestVisualPreviousSkip(
    positionMs: Long,
    isPlaying: Boolean,
    hasPendingVisualSkip: Boolean,
    maxSeekToPreviousPositionMs: Long = MAX_SEEK_TO_PREVIOUS_POSITION_MS,
    progressPollHeadroomMs: Long = PREVIOUS_SKIP_PROGRESS_POLL_HEADROOM_MS,
): Boolean {
    if (hasPendingVisualSkip) return true
    val effectivePositionMs = if (isPlaying) positionMs + progressPollHeadroomMs else positionMs
    return effectivePositionMs <= maxSeekToPreviousPositionMs
}
private const val ARTWORK_BUTTON_SKIP_INITIAL_VELOCITY_PAGES = 3.5f
private const val COMPACT_TECH_INFO_SETTLE_MS = 700L
private const val COMPACT_TECH_INFO_FADE_MS = 700
private const val KARAOKE_PROGRESS_CORRECTION_THRESHOLD_MS = 1_200L
private const val NOW_PLAYING_AUTO_SCROLL_EDGE_PAUSE_MS = 1_200L
private const val NOW_PLAYING_AUTO_SCROLL_MIN_DURATION_MS = 350
private const val NOW_PLAYING_AUTO_SCROLL_SPEED_DP_PER_SECOND = 32f
private const val NOW_PLAYING_ARTWORK_BACKDROP_SCALE = 1.1f
private const val NOW_PLAYING_ARTWORK_BACKDROP_BLUR_RADIUS_PX = 60f
private const val PROGRAMMATIC_ARTWORK_SPRING_BASE_STIFFNESS = 140f
private const val PROGRAMMATIC_ARTWORK_SPRING_DISTANCE_STIFFNESS = 60f
private const val PROGRAMMATIC_ARTWORK_MAX_INITIAL_VELOCITY_PAGES = 8f
private val NOW_PLAYING_LARGE_SCREEN_MIN_WIDTH = 900.dp
private val NOW_PLAYING_LARGE_SCREEN_MIN_HEIGHT = 600.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_MIN_WIDTH = 480.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_MIN_HEIGHT = 320.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_HORIZONTAL_PADDING = 16.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_VERTICAL_PADDING = 8.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_ARTWORK_MAX_SIZE = 300.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_TECH_LABEL_OFFSET = 24.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_TECH_LABEL_REQUIRED_CLEARANCE = 28.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_HEIGHT_EXTENSION = 24.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_MIN_HEIGHT = 280.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_VERTICAL_OFFSET = 8.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_END_INSET = 8.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_MIN_WIDTH = 280.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_PREFERRED_WIDTH = 360.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_MAX_WIDTH = 520.dp
private val NOW_PLAYING_COMPACT_LANDSCAPE_PANE_GAP = 20.dp
private const val NOW_PLAYING_LANDSCAPE_QUEUE_WIDTH_FRACTION = 0.52f
private val NOW_PLAYING_LANDSCAPE_QUEUE_MAX_WIDTH = 520.dp
private val NOW_PLAYING_LARGE_SCREEN_HORIZONTAL_PADDING = 32.dp
private val NOW_PLAYING_LARGE_SCREEN_ARTWORK_MAX_SIZE = 420.dp
private val NOW_PLAYING_LARGE_SCREEN_CONTROL_MAX_WIDTH = 440.dp
private val NOW_PLAYING_LARGE_SCREEN_CONTROL_HEIGHT_EXTENSION = 40.dp
private val NOW_PLAYING_LARGE_SCREEN_CONTROL_GROUP_SPACING = 20.dp
private val NOW_PLAYING_LARGE_SCREEN_PANE_GAP = 36.dp
private const val MINI_PLAYER_FADE_OUT_DURATION_MS = 160
private const val MINI_PLAYER_FADE_IN_DURATION_MS = 260
private val MINI_PLAYER_WIDE_LAYOUT_MIN_WIDTH = 600.dp
private val MINI_PLAYER_COMPACT_LANDSCAPE_MAX_WIDTH = 520.dp
private val MINI_PLAYER_COMPACT_LANDSCAPE_MAX_HEIGHT = 480.dp
private val MINI_PLAYER_WIDE_LANDSCAPE_MAX_WIDTH = 680.dp
private val MINI_PLAYER_PORTRAIT_MAX_WIDTH = 640.dp
private val MINI_PLAYER_PORTRAIT_HORIZONTAL_INSET = 48.dp
private const val MINI_PLAYER_WIDE_LANDSCAPE_WIDTH_FRACTION = 0.68f
private val artworkPresentationCache = LruCache<String, ArtworkPresentation>(ARTWORK_PRESENTATION_CACHE_ENTRIES)

internal fun calculateMiniPlayerMaxWidth(width: Dp, height: Dp): Dp? {
    if (width > height && height < MINI_PLAYER_COMPACT_LANDSCAPE_MAX_HEIGHT) {
        return minOf(width, MINI_PLAYER_COMPACT_LANDSCAPE_MAX_WIDTH)
    }
    if (width < MINI_PLAYER_WIDE_LAYOUT_MIN_WIDTH) return null

    return when {
        width > height ->
            (width * MINI_PLAYER_WIDE_LANDSCAPE_WIDTH_FRACTION).coerceIn(
                MINI_PLAYER_COMPACT_LANDSCAPE_MAX_WIDTH,
                minOf(width, MINI_PLAYER_WIDE_LANDSCAPE_MAX_WIDTH),
            )
        else -> minOf(
            width - MINI_PLAYER_PORTRAIT_HORIZONTAL_INSET,
            MINI_PLAYER_PORTRAIT_MAX_WIDTH,
        )
    }
}

internal fun shouldArmArtworkPagerNavigation(
    isScrollInProgress: Boolean,
    isProgrammaticSync: Boolean,
): Boolean = isScrollInProgress && !isProgrammaticSync

internal fun settledArtworkPagerSelection(
    page: Int,
    currentPlaybackIndex: Int,
    queueSize: Int,
    userNavigationArmed: Boolean,
): Int? = page.takeIf {
    userNavigationArmed && page != currentPlaybackIndex && page in 0 until queueSize
}

internal data class CompactLandscapeStageMetrics(
    val artworkSize: Dp,
    val controlWidth: Dp,
    val controlHeight: Dp,
)

internal enum class NowPlayingTransportLayout {
    Standard,
    CompactIconOnly,
    Stacked,
}

private val COMPACT_TRANSPORT_WIDTH = 184.dp

internal enum class NowPlayingLyricsPlacement { Artwork, BesideTransport, Overlay }

internal fun lyricsActiveLineOffset(panelHeight: Dp): Dp = (panelHeight / 2 - 44.dp).coerceIn(0.dp, 80.dp)

internal fun nowPlayingLyricsPlacement(width: Dp, height: Dp): NowPlayingLyricsPlacement {
    if (width <= height || supportsCompactLandscapeNowPlayingLayout(width, height)) {
        return NowPlayingLyricsPlacement.Artwork
    }
    val availableWidth = width - NOW_PLAYING_COMPACT_LANDSCAPE_HORIZONTAL_PADDING * 2 -
        NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_END_INSET
    return if (availableWidth >= 192.dp + 8.dp + COMPACT_TRANSPORT_WIDTH && height >= 144.dp) {
        NowPlayingLyricsPlacement.BesideTransport
    } else {
        NowPlayingLyricsPlacement.Overlay
    }
}

internal fun nowPlayingTransportLayoutForWidth(contentWidth: Dp): NowPlayingTransportLayout = when {
    contentWidth >= 256.dp -> NowPlayingTransportLayout.Standard
    contentWidth >= COMPACT_TRANSPORT_WIDTH -> NowPlayingTransportLayout.CompactIconOnly
    else -> NowPlayingTransportLayout.Stacked
}

internal fun controlPriorityNowPlayingTransportLayout(
    overlayWidth: Dp,
): NowPlayingTransportLayout {
    val controlWidth = minOf(
        NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_MAX_WIDTH,
        (
            overlayWidth - NOW_PLAYING_COMPACT_LANDSCAPE_HORIZONTAL_PADDING * 2
            ).coerceAtLeast(0.dp),
    )
    val contentWidth = (
        controlWidth - NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_END_INSET
        ).coerceAtLeast(0.dp)
    return nowPlayingTransportLayoutForWidth(contentWidth)
}

internal fun supportsLargeScreenNowPlayingLayout(width: Dp, height: Dp): Boolean =
    width > height &&
        width >= NOW_PLAYING_LARGE_SCREEN_MIN_WIDTH &&
        height >= NOW_PLAYING_LARGE_SCREEN_MIN_HEIGHT

internal fun supportsCompactLandscapeNowPlayingLayout(width: Dp, height: Dp): Boolean =
    width > height &&
        width >= NOW_PLAYING_COMPACT_LANDSCAPE_MIN_WIDTH &&
        height >= NOW_PLAYING_COMPACT_LANDSCAPE_MIN_HEIGHT

internal fun calculateCompactLandscapeStageMetrics(
    overlayWidth: Dp,
    overlayHeight: Dp,
): CompactLandscapeStageMetrics {
    val availableWidth = (
        overlayWidth - NOW_PLAYING_COMPACT_LANDSCAPE_HORIZONTAL_PADDING * 2
        ).coerceAtLeast(0.dp)
    val availableHeight = (
        overlayHeight - NOW_PLAYING_COMPACT_LANDSCAPE_VERTICAL_PADDING * 2
        ).coerceAtLeast(0.dp)
    val targetControlWidth = minOf(
        NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_PREFERRED_WIDTH,
        availableWidth * 0.60f,
    ).coerceAtLeast(NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_MIN_WIDTH)
    val artworkSize = minOf(
        NOW_PLAYING_COMPACT_LANDSCAPE_ARTWORK_MAX_SIZE,
        availableHeight,
        (
            availableWidth - NOW_PLAYING_COMPACT_LANDSCAPE_PANE_GAP - targetControlWidth
            ).coerceAtLeast(0.dp),
    )
    val controlWidth = minOf(
        NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_MAX_WIDTH,
        (
            availableWidth - NOW_PLAYING_COMPACT_LANDSCAPE_PANE_GAP - artworkSize
            ).coerceAtLeast(0.dp),
    )
    val controlHeight = minOf(
        availableHeight,
        maxOf(
            NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_MIN_HEIGHT,
            artworkSize + NOW_PLAYING_COMPACT_LANDSCAPE_CONTROL_HEIGHT_EXTENSION,
        ),
    )
    return CompactLandscapeStageMetrics(
        artworkSize = artworkSize,
        controlWidth = controlWidth,
        controlHeight = controlHeight,
    )
}

private object FixedArtworkMotionDurationScale : MotionDurationScale {
    override val key: CoroutineContext.Key<*> = MotionDurationScale.Key
    override val scaleFactor: Float = 1f
}

private suspend fun withFixedArtworkMotionDurationScale(block: suspend () -> Unit) {
    if (coroutineContext[MotionDurationScale.Key]?.scaleFactor == 0f) {
        block()
    } else {
        withContext(FixedArtworkMotionDurationScale) {
            block()
        }
    }
}

private suspend fun PagerState.moveArtworkMotionToPage(
    page: Int,
    motionState: NowPlayingArtworkMotionState,
    distancePages: Float,
    useProgrammaticMotion: Boolean,
    velocityBoostPagesPerSecond: Float = 0f,
) {
    if (useProgrammaticMotion) {
        withFixedArtworkMotionDurationScale {
            animateArtworkMotionToPage(
                page = page,
                motionState = motionState,
                distancePages = distancePages,
                velocityBoostPagesPerSecond = velocityBoostPagesPerSecond,
            )
        }
    } else {
        val safePageCount = pageCount.coerceAtLeast(1)
        val targetPage = page.coerceIn(0, safePageCount - 1)
        scrollToPage(targetPage)
        motionState.position = targetPage.toFloat()
        motionState.velocity = 0f
    }
}

private suspend fun PagerState.animateArtworkMotionToPage(
    page: Int,
    motionState: NowPlayingArtworkMotionState,
    distancePages: Float,
    velocityBoostPagesPerSecond: Float = 0f,
) {
    val safePageCount = pageCount.coerceAtLeast(1)
    val targetPage = page.coerceIn(0, safePageCount - 1)
    val targetPosition = targetPage.toFloat()
    val startPosition = currentArtworkPosition(safePageCount)
    val inheritedVelocity = motionState.velocity
        .takeUnless { it.isNaN() || it.isInfinite() }
        ?: 0f
    val boostedVelocity = when {
        velocityBoostPagesPerSecond == 0f -> inheritedVelocity
        inheritedVelocity * velocityBoostPagesPerSecond > 0f -> inheritedVelocity + velocityBoostPagesPerSecond
        else -> velocityBoostPagesPerSecond
    }
    val startVelocity = boostedVelocity
        .coerceIn(
            -PROGRAMMATIC_ARTWORK_MAX_INITIAL_VELOCITY_PAGES,
            PROGRAMMATIC_ARTWORK_MAX_INITIAL_VELOCITY_PAGES,
        )
    val pagerState = this
    var previousPosition = startPosition

    scroll {
        updateTargetPage(targetPage)
        animate(
            initialValue = startPosition,
            targetValue = targetPosition,
            initialVelocity = startVelocity,
            animationSpec = programmaticArtworkScrollSpec(distancePages),
        ) { value, velocity ->
            val position = value.coerceIn(0f, (safePageCount - 1).toFloat())
            val deltaPx = (position - previousPosition) * pagerState.artworkPageDistancePx()
            if (deltaPx != 0f) {
                scrollBy(deltaPx)
            }
            previousPosition = position
            motionState.position = pagerState.currentArtworkPosition(safePageCount)
            motionState.velocity = velocity
        }
        val remainingPx = (targetPosition - pagerState.currentArtworkPosition(safePageCount)) *
            pagerState.artworkPageDistancePx()
        if (abs(remainingPx) > 0.5f) {
            scrollBy(remainingPx)
        }
        motionState.position = targetPosition
        motionState.velocity = 0f
    }
}

private fun PagerState.currentArtworkPosition(pageCount: Int = this.pageCount.coerceAtLeast(1)): Float {
    return (currentPage + currentPageOffsetFraction)
        .coerceIn(0f, (pageCount - 1).coerceAtLeast(0).toFloat())
}

private fun PagerState.artworkPageDistancePx(): Float {
    val visiblePages = layoutInfo.visiblePagesInfo.sortedBy { page -> page.index }
    val adjacentPages = visiblePages
        .zipWithNext()
        .firstOrNull { (first, second) -> second.index == first.index + 1 }
    val measuredDistance = adjacentPages?.let { (first, second) ->
        abs(second.offset - first.offset).toFloat()
    }
    return (measuredDistance ?: layoutInfo.pageSize.toFloat()).coerceAtLeast(1f)
}

private fun programmaticArtworkScrollSpec(distancePages: Float) = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = (
        PROGRAMMATIC_ARTWORK_SPRING_BASE_STIFFNESS +
            distancePages.coerceIn(0f, 3f) * PROGRAMMATIC_ARTWORK_SPRING_DISTANCE_STIFFNESS
        ),
)

private suspend fun loadArtworkPresentation(
    context: android.content.Context,
    model: Any?,
): ArtworkPresentation {
    val key = model?.artworkPresentationCacheKey() ?: return ArtworkPresentation()
    artworkPresentationCache.get(key)?.let { return it }
    val presentation = decodeArtworkPresentation(context, model)
    if (presentation.hasColors) {
        artworkPresentationCache.put(key, presentation)
    }
    return presentation
}

private suspend fun prewarmArtworkPresentation(
    context: android.content.Context,
    model: Any?,
) {
    loadArtworkPresentation(context, model)
}

private fun Any.artworkPresentationCacheKey(): String {
    return when (this) {
        is File -> "file:$absolutePath"
        else -> "model:${this}"
    }
}

private fun Any.cachedArtworkPresentation(): ArtworkPresentation? {
    return artworkPresentationCache.get(artworkPresentationCacheKey())
}

private suspend fun decodeArtworkPresentation(
    context: android.content.Context,
    model: Any,
): ArtworkPresentation = withContext(Dispatchers.IO) {
    try {
        val request = ImageRequest.Builder(context)
            .data(model)
            .size(PALETTE_COVER_ART_SIZE_PX)
            .allowHardware(false)
            .build()
        val image = context.imageLoader.execute(request).image
            ?: return@withContext ArtworkPresentation()
        val bitmap = image.toBitmap()

        // Non-Expressive themes use the original Palette swatches (dominant + vibrant) at the
        // original decode size, so their colors stay unchanged. Expressive additionally derives
        // a seed via HCT quantize + Score (the Android 12 wallpaper-color algorithm): balances
        // pixel population with chroma and filters near-grey / disliked hues. Score runs on a
        // subsample (rather than a smaller decode) to keep quantize cost low; the fallback color
        // is disabled so a fully-filtered (neutral) cover yields no seed and falls back to theme.
        val palette = Palette.from(bitmap).clearFilters().generate()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val step = (pixels.size / ARTWORK_SCORE_SAMPLE_COUNT).coerceAtLeast(1)
        val sampled = if (step <= 1) pixels else IntArray(pixels.size / step) { pixels[it * step] }
        val seed = Score.score(QuantizerCelebi.quantize(sampled, 64), 4, null, true)
            .firstOrNull()?.let(::Color)
        ArtworkPresentation(
            dominantColor = palette.getDominantColor(0).takeIf { it != 0 }?.let(::Color),
            accentColor = palette.getVibrantColor(0).takeIf { it != 0 }?.let(::Color),
            seedColor = seed,
        )
    } catch (exception: CancellationException) {
        throw exception
    } catch (_: Exception) {
        ArtworkPresentation()
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1_000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val hours = minutes / 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes % 60L, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private fun formatBitrate(bitrate: Int): String {
    return if (bitrate >= 1_000_000) {
        "%.2f Mbps".format(bitrate / 1_000_000f)
    } else {
        "%.0f kbps".format(bitrate / 1_000f)
    }
}

private fun PlaybackQueueItem.compactTechnicalInfoParts(runtimeInfo: PlaybackRuntimeInfo?): List<String> {
    val showSourceTechnicalInfo = shouldShowSourceTechnicalInfo()
    val stableFormat = stableFormatLabel().takeIf { showSourceTechnicalInfo }
    val stableSampleRate = sampleRate?.let(::formatSampleRateShort).takeIf { showSourceTechnicalInfo }
    return listOfNotNull(
        runtimeInfo?.formatLabel() ?: stableFormat,
        runtimeInfo?.sampleRate?.let(::formatSampleRateShort) ?: stableSampleRate,
        runtimeInfo?.averageBitrate?.let(::formatBitrate) ?: stableBitrateDisplay()?.label(),
    )
}

private fun PlaybackQueueItem.sourceMediaInfoLabel(): String? {
    return listOfNotNull(
        stableFormatLabel(),
        sampleRate?.let(::formatSampleRateShort),
        sourceBitRateKbps?.takeIf { bitrate -> bitrate > 0 }?.let(::formatKbps),
    ).joinNonEmpty()
}

private fun PlaybackQueueItem.requestedQualityInfoLabel(localizedQualityLabel: String): String? {
    val requestedMaxBitRate = requestedMaxBitRateKbps?.takeIf { bitrate -> bitrate > 0 }
    return requestedMaxBitRate?.let { bitrate -> "<=${formatKbps(bitrate)}" } ?: localizedQualityLabel
}

private fun PlaybackQueueItem.playingMediaInfoLabel(runtimeInfo: PlaybackRuntimeInfo?): String? {
    val showSourceTechnicalInfo = shouldShowSourceTechnicalInfo()
    return listOfNotNull(
        runtimeInfo?.formatLabel() ?: stableFormatLabel().takeIf { showSourceTechnicalInfo },
        runtimeInfo?.sampleRate?.let(::formatSampleRateShort)
            ?: sampleRate?.let(::formatSampleRateShort).takeIf { showSourceTechnicalInfo },
        runtimeInfo?.averageBitrate?.let(::formatBitrate) ?: stableBitrateDisplay()?.label(),
    ).joinNonEmpty()
}

private fun PlaybackQueueItem.shouldShowSourceTechnicalInfo(): Boolean {
    if (isCached) return true
    val requestedMaxBitRate = requestedMaxBitRateKbps?.takeIf { bitrate -> bitrate > 0 }
        ?: return true
    val sourceBitRate = sourceBitRateKbps?.takeIf { bitrate -> bitrate > 0 } ?: return false
    return sourceBitRate <= requestedMaxBitRate
}

private fun PlaybackQueueItem.stableBitrateDisplay(): BitrateDisplay? {
    val requestedMaxBitRate = requestedMaxBitRateKbps?.takeIf { bitrate -> bitrate > 0 }
    val sourceBitRate = sourceBitRateKbps?.takeIf { bitrate -> bitrate > 0 }
    val displayBitRate = bitRateKbps?.takeIf { bitrate -> bitrate > 0 }
    if (isCached || requestedMaxBitRate == null) {
        return (displayBitRate ?: sourceBitRate)?.let { bitrate -> BitrateDisplay(bitrate) }
    }
    if (sourceBitRate != null && sourceBitRate <= requestedMaxBitRate) {
        return BitrateDisplay(sourceBitRate)
    }
    return BitrateDisplay(requestedMaxBitRate, isUpperBound = true)
}

private data class BitrateDisplay(
    val kbps: Int,
    val isUpperBound: Boolean = false,
) {
    fun label(): String = if (isUpperBound) "<=${formatKbps(kbps)}" else formatKbps(kbps)
}

private fun formatKbps(kbps: Int): String = "$kbps kbps"

private fun PlaybackRuntimeInfo.formatLabel(): String? {
    return sampleMimeType?.mediaFormatLabel()
        ?: containerMimeType?.mediaFormatLabel()
        ?: codecs?.takeIf(String::isNotBlank)
}

private fun PlaybackRuntimeInfo.hasCompactTechnicalInfo(): Boolean {
    return formatLabel() != null || sampleRate != null || averageBitrate != null
}

private fun List<String>.joinNonEmpty(): String? {
    return takeIf { parts -> parts.isNotEmpty() }?.joinToString(" | ")
}

private fun PlaybackQueueItem.stableFormatLabel(): String? {
    suffix?.trim()
        ?.takeIf(String::isNotEmpty)
        ?.let { return it.uppercase(java.util.Locale.ROOT) }

    return contentType?.mediaFormatLabel()
}

private fun String.mediaFormatLabel(): String? {
    return substringAfter("/")
        .substringBefore(";")
        .trim()
        .takeIf(String::isNotEmpty)
        ?.let { subtype ->
            when (subtype.lowercase(java.util.Locale.ROOT)) {
                "mpeg", "mp3" -> "MP3"
                "mp4", "x-m4a", "m4a" -> "M4A"
                "mp4a-latm", "aac" -> "AAC"
                "flac" -> "FLAC"
                "ogg", "oga" -> "OGG"
                "opus" -> "Opus"
                "vorbis" -> "Vorbis"
                "wav", "x-wav" -> "WAV"
                else -> subtype.uppercase(java.util.Locale.ROOT)
            }
        }
}

private fun formatSampleRateShort(sampleRate: Int): String {
    if (sampleRate < 1_000) return "$sampleRate Hz"
    val khz = sampleRate / 1_000.0
    return if (sampleRate % 1_000 == 0) {
        "${sampleRate / 1_000} kHz"
    } else {
        "%.1f kHz".format(khz)
    }
}

private fun formatSampleRate(sampleRate: Int): String = "$sampleRate Hz"

internal class LyricsInteraction(val listState: LazyListState, scrolling: MutableState<Boolean>) {
    var manual by scrolling
}

@Composable
internal fun rememberLyricsInteraction(lyrics: SongLyrics): LyricsInteraction {
    val listState = rememberSaveable(lyrics, saver = LazyListState.Saver) { LazyListState() }
    val scrolling = rememberSaveable(lyrics) { mutableStateOf(false) }
    val interaction = remember(listState) { LyricsInteraction(listState, scrolling) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { event ->
            if (event is DragInteraction.Start) interaction.manual = true
        }
    }
    val manualScrollStopped = interaction.manual && !listState.isScrollInProgress
    LaunchedEffect(interaction, manualScrollStopped) {
        if (manualScrollStopped) {
            delay(LYRICS_MANUAL_SCROLL_RESUME_DELAY_MS)
            interaction.manual = false
        }
    }
    return interaction
}

@Composable
internal fun SyncedLyricsView(
    lyrics: SongLyrics,
    interaction: LyricsInteraction,
    activeLineOffset: Dp,
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    isPlaying: Boolean,
    onClose: () -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onBackground,
) {
    val playbackProgress by playbackProgressFlow.collectAsStateWithLifecycle()
    val positionMs = playbackProgress.positionMs
    val lines = lyrics.lines
    val hasWordLevelTiming = remember(lines, lyrics.synced) {
        lyrics.synced && lines.any { !it.words.isNullOrEmpty() }
    }
    var lyricPositionMs by remember(lyrics) { mutableLongStateOf(positionMs) }

    LaunchedEffect(positionMs, isPlaying, lyrics) {
        val deltaFromLyricPosition = positionMs - lyricPositionMs
        lyricPositionMs = when {
            !isPlaying -> positionMs
            deltaFromLyricPosition > KARAOKE_PROGRESS_CORRECTION_THRESHOLD_MS -> positionMs
            deltaFromLyricPosition < -KARAOKE_PROGRESS_CORRECTION_THRESHOLD_MS -> positionMs
            else -> maxOf(lyricPositionMs, positionMs)
        }
    }

    val activeIndex = if (lyrics.synced) {
        lines.activeLyricLineIndex(lyricPositionMs)
    } else {
        -1
    }

    val lyricsListState = interaction.listState
    var hasPositionedInitialLine by remember(interaction) { mutableStateOf(false) }
    val offsetPx = with(LocalDensity.current) { activeLineOffset.roundToPx() }

    if (lyrics.synced) {
        LaunchedEffect(interaction, activeIndex, isPlaying, interaction.manual, offsetPx) {
            if (interaction.manual) return@LaunchedEffect
            val index = activeIndex.coerceAtLeast(0)
            val offset = if (activeIndex < 0) 0 else -offsetPx
            if (!hasPositionedInitialLine || !isPlaying) {
                lyricsListState.scrollToItem(index, offset)
            } else {
                lyricsListState.animateScrollToItem(index, offset)
            }
            hasPositionedInitialLine = true
        }
    }

    Box(modifier = modifier) {
        LazyColumn(
            state = lyricsListState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val topFadePx = 20.dp.toPx().coerceAtMost(size.height / 4f)
                    val bottomFadePx = 40.dp.toPx().coerceAtMost(size.height / 3f)
                    if (topFadePx > 0f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                startY = 0f,
                                endY = topFadePx,
                            ),
                            topLeft = Offset.Zero,
                            size = Size(size.width, topFadePx),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    if (bottomFadePx > 0f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startY = size.height - bottomFadePx,
                                endY = size.height,
                            ),
                            topLeft = Offset(0f, size.height - bottomFadePx),
                            size = Size(size.width, bottomFadePx),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                },
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 64.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(lines) { index, line ->
                val isActive = lyrics.synced && index == activeIndex
                val style = if (isActive) {
                    MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
                } else {
                    MaterialTheme.typography.bodyMedium
                }
                val activeColor = when {
                    !lyrics.synced -> textColor.copy(alpha = 0.90f)
                    isActive -> textColor
                    else -> textColor.copy(alpha = 0.45f)
                }
                val dimColor = textColor.copy(alpha = 0.45f)
                val lineWords = line.words?.takeIf { it.isNotEmpty() }

                val seekClick: (() -> Unit)? = if (lyrics.synced && line.startMs >= 0) {
                    {
                        interaction.manual = false
                        onSeekTo(line.startMs)
                    }
                } else {
                    null
                }

                if (isActive && lineWords != null) {
                    val lineEndMs = lines.getOrNull(index + 1)?.startMs
                        ?: ((lineWords.lastOrNull()?.startMs ?: line.startMs) + 1_000L)
                    val lineDurationMs = lineEndMs - line.startMs
                    if (lineDurationMs > 0) {
                        KaraokeLyricLine(
                            text = line.text,
                            words = lineWords,
                            lineStartMs = line.startMs,
                            lineDurationMs = lineDurationMs,
                            positionMs = positionMs,
                            isPlaying = isPlaying && hasWordLevelTiming,
                            style = style,
                            textColor = textColor,
                            dimColor = dimColor,
                            onClick = seekClick,
                        )
                    } else {
                        Text(
                            text = line.text.ifBlank { "♪" },
                            style = style,
                            color = activeColor,
                            modifier = Modifier.lyricLineTarget(seekClick),
                        )
                    }
                } else {
                    Text(
                        text = line.text.ifBlank { "♪" },
                        style = style,
                        color = activeColor,
                        modifier = Modifier.lyricLineTarget(seekClick),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = lyrics.synced && activeIndex >= 0 && interaction.manual,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(180)),
                ) {
                    LyricsSyncButton { interaction.manual = false }
                }
            }
            IconButton(onClick = onClose, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.player_close_lyrics),
                    tint = Color.White.copy(alpha = 0.8f),
                )
            }
        }
    }
}

private fun Modifier.lyricLineTarget(onClick: (() -> Unit)?): Modifier = fillMaxWidth()
    .clip(RoundedCornerShape(8.dp))
    .then(if (onClick != null) Modifier.clickable(onClick = onClick).heightIn(min = 48.dp) else Modifier)
    .wrapContentHeight()
    .padding(vertical = 6.dp)

@Composable
private fun LyricsSyncButton(onClick: () -> Unit) {
    BoxWithConstraints {
        val label = stringResource(R.string.player_lyrics_return_to_current)
        val style = MaterialTheme.typography.labelMedium
        val labelSize = rememberTextMeasurer().measure(label, style, maxLines = 1).size
        val showLabel = with(LocalDensity.current) {
            labelSize.width + 44.dp.roundToPx() <= constraints.maxWidth && labelSize.height <= 48.dp.roundToPx()
        }
        Surface(
            onClick = onClick,
            modifier = Modifier.height(48.dp).widthIn(min = 48.dp).semantics { role = Role.Button },
            shape = RoundedCornerShape(100),
            color = Color.White.copy(alpha = 0.22f),
            contentColor = Color.White,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = if (showLabel) null else label,
                    modifier = Modifier.size(if (showLabel) 16.dp else 24.dp),
                )
                if (showLabel) Text(text = label, style = style, maxLines = 1)
            }
        }
    }
}

private const val LYRICS_MANUAL_SCROLL_RESUME_DELAY_MS = 4_000L

@Composable
private fun KaraokeLyricLine(
    text: String,
    words: List<WordCue>?,
    lineStartMs: Long,
    lineDurationMs: Long,
    positionMs: Long,
    isPlaying: Boolean,
    style: TextStyle,
    textColor: Color,
    dimColor: Color,
    onClick: (() -> Unit)?,
) {
    // Keep per-frame karaoke interpolation scoped to the active row and read inside drawWithContent
    // so frame updates never force composition-phase recompositions of this row.
    val smoothPositionMsState = remember(lineStartMs) { mutableLongStateOf(positionMs) }
    val latestPositionMs = rememberUpdatedState(positionMs)
    val wordRanges = remember(text, words) { buildKaraokeWordRanges(text, words) }
    var textLayoutResult by remember(text, style) { mutableStateOf<TextLayoutResult?>(null) }

    LaunchedEffect(positionMs, isPlaying, lineStartMs) {
        val currentSmooth = smoothPositionMsState.longValue
        val deltaFromSmooth = positionMs - currentSmooth
        when {
            !isPlaying -> smoothPositionMsState.longValue = positionMs
            deltaFromSmooth > KARAOKE_PROGRESS_CORRECTION_THRESHOLD_MS -> smoothPositionMsState.longValue = positionMs
            deltaFromSmooth < -KARAOKE_PROGRESS_CORRECTION_THRESHOLD_MS -> smoothPositionMsState.longValue = positionMs
            positionMs > currentSmooth -> smoothPositionMsState.longValue = positionMs
        }
    }

    LaunchedEffect(isPlaying, lineStartMs) {
        if (!isPlaying) return@LaunchedEffect
        var lastFrame = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val delta = (now - lastFrame) / 1_000_000
            lastFrame = now
            val playerPositionMs = latestPositionMs.value
            val currentSmooth = smoothPositionMsState.longValue
            val predictedPositionMs = currentSmooth + delta
            smoothPositionMsState.longValue = when {
                playerPositionMs > predictedPositionMs + KARAOKE_PROGRESS_CORRECTION_THRESHOLD_MS -> playerPositionMs
                playerPositionMs < currentSmooth - KARAOKE_PROGRESS_CORRECTION_THRESHOLD_MS -> playerPositionMs
                else -> maxOf(predictedPositionMs, playerPositionMs)
            }
        }
    }

    Box(
        modifier = Modifier.lyricLineTarget(onClick),
    ) {
        Text(text = text, style = style, color = dimColor)
        Text(
            text = text,
            style = style,
            color = textColor,
            onTextLayout = { textLayoutResult = it },
            modifier = Modifier.drawWithContent {
                val charProgress = calculateKaraokeHighlightCharProgress(
                    lineLength = text.length,
                    wordRanges = wordRanges,
                    lineStartMs = lineStartMs,
                    lineDurationMs = lineDurationMs,
                    positionMs = smoothPositionMsState.longValue,
                )
                if (charProgress <= 0f) return@drawWithContent
                val layout = textLayoutResult
                if (layout == null) {
                    val fraction = (charProgress / text.length.coerceAtLeast(1)).coerceIn(0f, 1f)
                    clipRect(right = size.width * fraction) { this@drawWithContent.drawContent() }
                    return@drawWithContent
                }
                if (charProgress >= text.length.toFloat()) {
                    this@drawWithContent.drawContent()
                    return@drawWithContent
                }
                val wholeChar = charProgress.toInt().coerceIn(0, (text.length - 1).coerceAtLeast(0))
                val subCharFraction = (charProgress - wholeChar).coerceIn(0f, 1f)
                val activeVisualLine = layout.getLineForOffset(wholeChar)
                for (visualLine in 0..activeVisualLine) {
                    val top = layout.getLineTop(visualLine)
                    val bottom = layout.getLineBottom(visualLine)
                    if (visualLine < activeVisualLine) {
                        clipRect(left = 0f, top = top, right = size.width, bottom = bottom) {
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        val charBox = layout.getBoundingBox(wholeChar)
                        val isRtlChar = layout.getBidiRunDirection(wholeChar) == ResolvedTextDirection.Rtl
                        if (isRtlChar) {
                            val clipLeft = (charBox.right - charBox.width * subCharFraction).coerceIn(0f, size.width)
                            clipRect(left = clipLeft, top = top, right = size.width, bottom = bottom) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            val clipRight = (charBox.left + charBox.width * subCharFraction).coerceIn(0f, size.width)
                            clipRect(left = 0f, top = top, right = clipRight, bottom = bottom) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    }
                }
            },
        )
    }
}

internal data class KaraokeWordRange(
    val startChar: Int,
    val endChar: Int,
    val startMs: Long,
)

internal fun buildKaraokeWordRanges(
    lineText: String,
    words: List<WordCue>?,
): List<KaraokeWordRange> {
    if (lineText.isEmpty() || words.isNullOrEmpty()) return emptyList()
    val ranges = ArrayList<KaraokeWordRange>(words.size)
    var cursor = 0
    for (cue in words) {
        val wordText = cue.text
        if (wordText.isEmpty()) continue
        val startIdx = lineText.indexOf(wordText, startIndex = cursor)
        if (startIdx >= 0) {
            val endIdx = startIdx + wordText.length
            ranges.add(KaraokeWordRange(startChar = startIdx, endChar = endIdx, startMs = cue.startMs))
            cursor = endIdx
        }
    }
    return ranges
}

internal fun calculateKaraokeHighlightCharProgress(
    lineLength: Int,
    wordRanges: List<KaraokeWordRange>,
    lineStartMs: Long,
    lineDurationMs: Long,
    positionMs: Long,
): Float {
    if (lineLength == 0 || lineDurationMs <= 0L) return 0f
    if (positionMs <= lineStartMs) return 0f
    val lineEndMs = lineStartMs + lineDurationMs
    if (positionMs >= lineEndMs) return lineLength.toFloat()

    if (wordRanges.isNotEmpty()) {
        var activeIdx = -1
        for (i in wordRanges.indices) {
            if (wordRanges[i].startMs <= positionMs) activeIdx = i else break
        }
        if (activeIdx < 0) return 0f
        val activeWord = wordRanges[activeIdx]
        val nextStartMs = wordRanges.getOrNull(activeIdx + 1)?.startMs ?: lineEndMs
        val wordDuration = (nextStartMs - activeWord.startMs).coerceAtLeast(1L)
        val wordFraction = ((positionMs - activeWord.startMs).toFloat() / wordDuration.toFloat()).coerceIn(0f, 1f)
        return (activeWord.startChar + (activeWord.endChar - activeWord.startChar) * wordFraction)
            .coerceIn(0f, lineLength.toFloat())
    }

    val linearFraction = ((positionMs - lineStartMs).toFloat() / lineDurationMs.toFloat()).coerceIn(0f, 1f)
    return linearFraction * lineLength.toFloat()
}

internal fun List<LyricLine>.activeLyricLineIndex(positionMs: Long): Int {
    if (isEmpty()) return -1
    var low = 0
    var high = lastIndex
    var result = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (this[mid].startMs <= positionMs) {
            result = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    return result
}
