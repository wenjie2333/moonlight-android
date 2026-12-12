package com.limelight.ui.miuix

import android.app.Activity
import androidx.core.graphics.drawable.toDrawable
import android.view.RoundedCorner
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private val AospBackEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)

@RequiresApi(34)
@Composable
internal fun PredictiveActivityBack(
    activity: Activity,
    enabled: Boolean,
    style: BackStyle,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val release = remember { Animatable(0f) }
    var committing by remember { mutableStateOf(false) }
    var swipeDirection by remember { mutableFloatStateOf(1f) }
    var touchOffset by remember { mutableFloatStateOf(0f) }
    var corners by remember { mutableStateOf(RectangleShape) }
    val useAosp = style == BackStyle.Aosp
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val window = activity.window
    DisposableEffect(activity, enabled) {
        val background = window.decorView.background
        if (enabled) window.setBackgroundDrawable(android.graphics.Color.TRANSPARENT.toDrawable())
        onDispose {
            if (enabled && !activity.isFinishing) {
                activity.setTranslucent(false)
                window.setBackgroundDrawable(background)
            }
        }
    }
    PredictiveBackHandler(enabled = enabled && !committing) { events ->
        var initialTouchY: Float? = null
        try {
            events.collect { event ->
                val start = initialTouchY ?: event.touchY.also {
                    swipeDirection = if (event.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                    corners = activity.predictiveBackShape(roundAllCorners = useAosp, slidesRight = direction > 0)
                    activity.setTranslucent(true)
                    initialTouchY = it
                }
                touchOffset = event.touchY - start
                progress.snapTo(event.progress.coerceIn(0f, 1f))
            }
            if (initialTouchY != null) {
                committing = true
                if (useAosp) {
                    release.animateTo(1f, tween(220, easing = LinearEasing))
                } else {
                    progress.animateTo(1f, tween(160))
                }
                activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0)
            }
            onBack()
        } catch (cancelled: CancellationException) {
            if (initialTouchY != null) {
                withContext(NonCancellable) {
                    progress.animateTo(0f, tween(180))
                    if (!activity.isFinishing && !activity.isDestroyed) activity.setTranslucent(false)
                }
            }
            throw cancelled
        }
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.matchParentSize()) {
            val value = progress.value
            if (value > 0f) {
                val dim = if (useAosp) 0.24f * (1f - release.value) * (value * 5f).coerceAtMost(1f)
                    else 0.36f * (1f - value)
                drawRect(Color.Black.copy(alpha = dim))
            }
        }
        Box(Modifier.fillMaxSize().graphicsLayer {
            val value = progress.value
            if (useAosp) {
                // Demo's AOSP-style card shrinks toward 90% while revealing the previous page.
                val drag = AospBackEasing.transform(value)
                val settle = FastOutSlowInEasing.transform(release.value)
                val scale = 1f - 0.10f * drag * (1f - settle)
                val margin = 8.dp.toPx()
                val sideTravel = (size.width * 0.05f - margin).coerceAtLeast(0f)
                val verticalTravel = (size.height * (1f - scale) / 2f - margin).coerceAtLeast(0f)
                val verticalFraction = (touchOffset / (size.height / 2f)).coerceIn(-1f, 1f)
                scaleX = scale
                scaleY = scale
                translationX = swipeDirection * (sideTravel * drag + 96.dp.toPx() * settle)
                translationY = verticalTravel * verticalFraction * (2f - abs(verticalFraction))
                alpha = (1f - release.value * 2.4f).coerceAtLeast(0f)
            } else {
                translationX = (direction * size.width * value).roundToInt().toFloat()
            }
            shape = corners
            clip = value > 0f || release.value > 0f
        }) {
            content()
        }
    }
}

private fun Activity.predictiveBackShape(roundAllCorners: Boolean, slidesRight: Boolean): Shape {
    if (isInMultiWindowMode) return RectangleShape

    val insets = window.decorView.rootWindowInsets ?: windowManager.currentWindowMetrics.windowInsets
    fun corner(position: Int, exposed: Boolean): CornerSize {
        val radiusPx = if (roundAllCorners || exposed) insets.getRoundedCorner(position)?.radius ?: 0 else 0
        return CornerSize(radiusPx.toFloat())
    }
    return AbsoluteRoundedCornerShape(
        topLeft = corner(RoundedCorner.POSITION_TOP_LEFT, slidesRight),
        topRight = corner(RoundedCorner.POSITION_TOP_RIGHT, !slidesRight),
        bottomRight = corner(RoundedCorner.POSITION_BOTTOM_RIGHT, !slidesRight),
        bottomLeft = corner(RoundedCorner.POSITION_BOTTOM_LEFT, slidesRight),
    )
}
