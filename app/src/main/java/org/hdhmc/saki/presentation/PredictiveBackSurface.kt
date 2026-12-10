package org.hdhmc.saki.presentation

import android.view.animation.PathInterpolator
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val PredictiveBackInterpolator = PathInterpolator(0.1f, 0.1f, 0f, 1f)
private const val PREDICTIVE_BACK_COMMIT_DURATION_MS = 160
private const val PREDICTIVE_BACK_COMMIT_EXTRA_SCALE_RATIO = 0.6f
private const val PREDICTIVE_BACK_COMMIT_EXTRA_SHIFT_X_RATIO = 0.5f

internal data class PredictiveBackTransform(
    val scale: Float = 1f,
    val translationX: Float = 0f,
    val translationY: Float = 0f,
    val cornerRadiusDp: Float = 0f,
    val clip: Boolean = false,
    val alpha: Float = 1f,
)

internal fun calculatePredictiveBackTransform(
    easedGestureProgress: Float,
    commitProgress: Float,
    dismissProgress: Float,
    widthPx: Float,
    heightPx: Float,
    swipeEdge: Int,
    touchY: Float,
    maxScaleReduction: Float,
    maxHorizontalShiftFraction: Float,
    horizontalShiftInsetPx: Float,
    maxVerticalShiftFraction: Float,
    verticalShiftInsetPx: Float,
    maxCornerRadiusDp: Float,
    targetAlpha: Float,
    dismissOffsetFraction: Float,
): PredictiveBackTransform {
    val g = easedGestureProgress.coerceIn(0f, 1f)
    val c = commitProgress.coerceIn(0f, 1f)
    val exit = dismissProgress.coerceIn(0f, 1f)
    if (g <= 0f && c <= 0f && exit <= 0f) {
        return PredictiveBackTransform()
    }

    var scale = 1f
    var tx = 0f
    var ty = 0f
    var cornerRadiusDp = 0f
    var clip = false

    if (g > 0f || c > 0f) {
        val edgeSign = if (swipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
        val previewScale = 1f - (g * maxScaleReduction)
        scale = (previewScale - (c * maxScaleReduction * PREDICTIVE_BACK_COMMIT_EXTRA_SCALE_RATIO))
            .coerceAtLeast(0.01f)
        val maxShiftX = (widthPx * maxHorizontalShiftFraction - horizontalShiftInsetPx).coerceAtLeast(0f)
        tx = (g + c * PREDICTIVE_BACK_COMMIT_EXTRA_SHIFT_X_RATIO) * maxShiftX * edgeSign
        val centerY = heightPx / 2f
        val maxShiftY = (heightPx * maxVerticalShiftFraction - verticalShiftInsetPx).coerceAtLeast(0f)
        val yOffset = if (centerY > 0f) (touchY - centerY) / centerY else 0f
        ty = g * maxShiftY * yOffset
        cornerRadiusDp = (g + (1f - g) * c) * maxCornerRadiusDp
        clip = cornerRadiusDp > 0f
    }
    if (exit > 0f) {
        ty += exit * heightPx * dismissOffsetFraction
    }
    val previewAlpha = 1f - (g * (1f - targetAlpha))
    val alpha = (previewAlpha * (1f - c) * (1f - exit)).coerceIn(0f, 1f)
    return PredictiveBackTransform(
        scale = scale,
        translationX = tx,
        translationY = ty,
        cornerRadiusDp = cornerRadiusDp,
        clip = clip,
        alpha = alpha,
    )
}

/**
 * Predictive-back model by surface role (issue #317).
 *
 * Every animated back gesture must preview the same target the completed back will reach. Pick the
 * treatment by what the surface *is*, not ad-hoc per screen:
 *
 * - **Page / route** (Now Playing, Settings, Search overlay, Browse detail pages): use
 *   [predictiveBackMotion] — scale + rounded corners + slight translate, revealing the previous
 *   surface. Gate `enabled` so it is OFF whenever a higher-priority surface is consuming back
 *   (a sheet, dialog, menu, or an internal expanded state). See `NowPlayingOverlay`.
 * - **Anchored sheet** (queue sheet): do NOT use page motion. Map predictive progress to the sheet
 *   anchors (Expanded -> PartiallyExpanded -> Hidden) with a single offset source of truth and a
 *   critically-damped (non-bouncy) commit so the settle never rebounds. Reference implementation:
 *   `PlayerQueueSheet` in PlayerChrome.kt.
 * - **Dialog / menu** (AlertDialog, DropdownMenu, single-anchor ModalBottomSheet): rely on the
 *   Material/system default dismiss. These render in their own window / install their own back
 *   handling, so they already pre-empt the page motion underneath — just make sure the page's
 *   `predictiveBackMotion` is not *also* enabled for an inline (non-window) overlay.
 * - **Internal state** (lyrics panel, other in-page expanded/collapsed states): a plain
 *   `BackHandler` that undoes the state first, and keep the page motion disabled while it is shown.
 */
@Composable
fun Modifier.predictiveBackMotion(
    enabled: Boolean,
    onBack: () -> Unit,
    maxScaleReduction: Float = 0.1f,
    maxHorizontalShiftFraction: Float = 1f / 20f,
    horizontalShiftInset: Dp = 8.dp,
    maxVerticalShiftFraction: Float = 1f / 20f,
    verticalShiftInset: Dp = 8.dp,
    maxCornerRadius: Dp = 28.dp,
    targetAlpha: Float = 1f,
): Modifier {
    val state = rememberPredictiveBackMotion(
        enabled = enabled,
        onBack = onBack,
        maxScaleReduction = maxScaleReduction,
        maxHorizontalShiftFraction = maxHorizontalShiftFraction,
        horizontalShiftInset = horizontalShiftInset,
        maxVerticalShiftFraction = maxVerticalShiftFraction,
        verticalShiftInset = verticalShiftInset,
        maxCornerRadius = maxCornerRadius,
        targetAlpha = targetAlpha,
    )
    return this.then(state.modifier)
}

/**
 * Holds the motion state for a page/route surface and exposes both the [modifier] that renders it
 * and a programmatic [dismiss]. The predictive gesture — and the system back button, which
 * [PredictiveBackHandler] drives — animate the follow-the-finger preview + commit. An in-app
 * back/close button should instead go through [dismiss], which plays a quick reverse-of-open
 * (slide down + fade out) before invoking `onBack`.
 */
@Stable
class PredictiveBackMotionState internal constructor(
    private val scope: CoroutineScope,
    internal val progress: Animatable<Float, AnimationVector1D>,
    internal val commitProgress: Animatable<Float, AnimationVector1D>,
    internal val dismissProgress: Animatable<Float, AnimationVector1D>,
    private val onBack: () -> Unit,
    private val maxScaleReduction: Float,
    private val maxHorizontalShiftFraction: Float,
    private val horizontalShiftInset: Dp,
    private val maxVerticalShiftFraction: Float,
    private val verticalShiftInset: Dp,
    private val maxCornerRadius: Dp,
    private val targetAlpha: Float,
    private val dismissOffsetFraction: Float,
) {
    internal var swipeEdge by mutableIntStateOf(BackEventCompat.EDGE_LEFT)
    internal var touchY by mutableFloatStateOf(0f)
    private var isDismissing = false
    internal var isCommitting = false

    /**
     * Programmatic close for an in-app back/close button. This is NOT the predictive follow-finger
     * commit — a tap has no gesture to track. Instead it plays a quick reverse-of-open (slide down
     * + fade out), then invokes onBack. Ignores re-entrant calls so a double-tap can't invoke
     * onBack more than once.
     */
    fun dismiss() {
        if (isDismissing || isCommitting || commitProgress.value > 0f) return
        isDismissing = true
        scope.launch {
            try {
                if (dismissProgress.value < 1f) {
                    dismissProgress.animateTo(1f, animationSpec = spring(dampingRatio = 1f, stiffness = 900f))
                }
                onBack()
            } finally {
                isDismissing = false
            }
        }
    }

    val modifier: Modifier = Modifier.graphicsLayer {
        val transform = calculatePredictiveBackTransform(
            easedGestureProgress = progress.value,
            commitProgress = commitProgress.value,
            dismissProgress = dismissProgress.value,
            widthPx = size.width,
            heightPx = size.height,
            swipeEdge = swipeEdge,
            touchY = touchY,
            maxScaleReduction = maxScaleReduction,
            maxHorizontalShiftFraction = maxHorizontalShiftFraction,
            horizontalShiftInsetPx = horizontalShiftInset.toPx(),
            maxVerticalShiftFraction = maxVerticalShiftFraction,
            verticalShiftInsetPx = verticalShiftInset.toPx(),
            maxCornerRadiusDp = maxCornerRadius.value,
            targetAlpha = targetAlpha,
            dismissOffsetFraction = dismissOffsetFraction,
        )
        if (
            transform.scale == 1f &&
            transform.translationX == 0f &&
            transform.translationY == 0f &&
            !transform.clip &&
            transform.alpha == 1f
        ) {
            return@graphicsLayer
        }
        scaleX = transform.scale
        scaleY = transform.scale
        translationX = transform.translationX
        translationY = transform.translationY
        if (transform.clip) {
            shape = RoundedCornerShape(transform.cornerRadiusDp.dp)
            clip = true
        }
        alpha = transform.alpha
    }
}

@Composable
fun rememberPredictiveBackMotion(
    enabled: Boolean,
    onBack: () -> Unit,
    maxScaleReduction: Float = 0.1f,
    maxHorizontalShiftFraction: Float = 1f / 20f,
    horizontalShiftInset: Dp = 8.dp,
    maxVerticalShiftFraction: Float = 1f / 20f,
    verticalShiftInset: Dp = 8.dp,
    maxCornerRadius: Dp = 28.dp,
    targetAlpha: Float = 1f,
    dismissOffsetFraction: Float = 0.06f,
): PredictiveBackMotionState {
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    val commitProgress = remember { Animatable(0f) }
    val dismissProgress = remember { Animatable(0f) }
    val latestOnBack = rememberUpdatedState(onBack)
    val state = remember {
        PredictiveBackMotionState(
            scope = scope,
            progress = progress,
            commitProgress = commitProgress,
            dismissProgress = dismissProgress,
            onBack = { latestOnBack.value() },
            maxScaleReduction = maxScaleReduction,
            maxHorizontalShiftFraction = maxHorizontalShiftFraction,
            horizontalShiftInset = horizontalShiftInset,
            maxVerticalShiftFraction = maxVerticalShiftFraction,
            verticalShiftInset = verticalShiftInset,
            maxCornerRadius = maxCornerRadius,
            targetAlpha = targetAlpha,
            dismissOffsetFraction = dismissOffsetFraction,
        )
    }
    LaunchedEffect(enabled) {
        if (enabled) {
            progress.snapTo(0f)
            commitProgress.snapTo(0f)
            dismissProgress.snapTo(0f)
        }
    }
    PredictiveBackHandler(enabled = enabled) { backEvents ->
        var completed = false
        var hasGestureEvent = false
        try {
            backEvents.collect { event ->
                hasGestureEvent = true
                val eased = PredictiveBackInterpolator.getInterpolation(event.progress.coerceIn(0f, 1f))
                progress.snapTo(eased)
                state.swipeEdge = event.swipeEdge
                state.touchY = event.touchY
            }
            completed = true
            state.isCommitting = true
            try {
                if (hasGestureEvent && progress.value > 0f) {
                    commitProgress.snapTo(0f)
                    commitProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = PREDICTIVE_BACK_COMMIT_DURATION_MS,
                            easing = FastOutLinearInEasing,
                        ),
                    )
                } else {
                    dismissProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 1f, stiffness = 900f),
                    )
                }
            } finally {
                state.isCommitting = false
            }
            latestOnBack.value()
        } catch (_: CancellationException) {
            if (!completed) {
                // User cancelled — animate back smoothly from the exact gesture position.
                progress.animateTo(0f, animationSpec = spring(dampingRatio = 1f, stiffness = 500f))
            }
        }
    }
    return state
}

/**
 * Enter motion for a hierarchical child **page/route** (e.g. a Browse detail pushed onto the
 * stack). Open is a discrete action, not a gesture, so this is NOT the inverse of the back
 * preview — it is a crisp, confident forward "cover": the incoming page rises a short distance
 * and fades in over its parent, then settles. Pairs coherently with the shrink-away back without
 * trying to rewind it.
 *
 * The animation runs once per composition; wrap the page in a `key(route)` (as Browse does) so a
 * freshly pushed route re-triggers it. Independent of the back gesture's progress.
 */
@Composable
fun Modifier.pageEnterMotion(
    initialOffsetFraction: Float = 0.06f,
    enabled: Boolean = true,
): Modifier {
    // 1f = just entered (shifted down + transparent), 0f = settled at rest.
    val progress = remember { Animatable(if (enabled) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (progress.value > 0f) {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
            )
        }
    }
    val displayProgress = progress.value
    val interpolated = if (displayProgress <= 0f) 0f
    else PredictiveBackInterpolator.getInterpolation(displayProgress.coerceIn(0f, 1f))

    return if (interpolated <= 0f) this
    else this.graphicsLayer {
        alpha = 1f - interpolated
        translationY = interpolated * size.height * initialOffsetFraction
    }
}
