package com.limelight.ui.components

import android.app.Activity
import android.view.WindowInsets.Type.systemBars
import android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
import android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.limelight.grid.assets.DiskAssetLoader
import com.limelight.grid.assets.MemoryAssetLoader
import com.limelight.nvstream.ConnectionStage
import com.limelight.ui.expressive.LocalExpressive
import com.limelight.ui.miuix.MiuixPopups
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator as MiuixLinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal class StreamConnectionScreen(
    activity: Activity,
    hostId: String?,
    appId: Int,
    title: String,
    initialMessage: String,
    onCancel: Runnable,
) {
    var message by mutableStateOf(initialMessage)
    private var completed by mutableStateOf(ConnectionStage.WAITING)
    private var progressOverride by mutableStateOf<Float?>(null)

    fun advance(stage: ConnectionStage) {
        progressOverride = null
        if (stage > completed) completed = stage
    }

    fun setProgress(progress: Float) {
        progressOverride = progress.coerceIn(0f, 1f)
    }

    private val dialog = MiuixPopups.show(activity, prepareWindow = { window ->
        window.setWindowAnimations(0)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        }
        if (!activity.isInMultiWindowMode) {
            window.insetsController?.apply {
                systemBarsBehavior = BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(systemBars())
            }
        }
    }) {
        ConnectionContent(rememberConnectionArt(hostId, appId), title, message,
            progressOverride ?: completed.progress)
    }.apply {
        setOnCancelListener { onCancel.run() }
    }

    fun dismiss() = dialog.dismiss()
}

@Composable
private fun rememberConnectionArt(hostId: String?, appId: Int): ImageBitmap? {
    if (hostId.isNullOrBlank() || appId == 0) return null
    val context = LocalContext.current.applicationContext
    val thumbnail = remember(hostId, appId) { MemoryAssetLoader.peekCover(hostId, appId)?.bitmap?.asImageBitmap() }
    val art by produceState(thumbnail, hostId, appId) {
        withContext(Dispatchers.IO) {
            val loader = DiskAssetLoader(context)
            // A card can be tapped before the library finishes writing its first cover.
            val file = loader.getFile(hostId, appId)
            for (wait in listOf(0L, 100L, 250L, 500L, 1000L, 2000L)) {
                if (wait != 0L) delay(wait)
                if (file.isFile) {
                    loader.loadConnectionCover(hostId, appId)?.bitmap?.let {
                        value = it.asImageBitmap()
                        return@withContext
                    }
                }
            }
        }
    }
    return art
}

// Fade the sharp and lightly blurred layers at different distances from the edges.
private fun edgeStops(width: Float): Array<Pair<Float, Color>> = Array(18) { index ->
    val t = minOf(index, 17 - index) / 8f
    val alpha = t * t * (3f - 2f * t)
    val position = if (index <= 8) width * t else 1f - width * t
    position to Color.Black.copy(alpha = alpha)
}

private fun Modifier.feather(horizontal: Float, vertical: Float) =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val xMask = Brush.horizontalGradient(*edgeStops(horizontal))
            val yMask = Brush.verticalGradient(*edgeStops(vertical))
            onDrawWithContent {
                drawContent()
                drawRect(xMask, blendMode = BlendMode.DstIn)
                drawRect(yMask, blendMode = BlendMode.DstIn)
            }
        }

@Composable
private fun BoxScope.ConnectionArtwork(cover: ImageBitmap) {
    // Keep the same centered fit at every blur radius. Extend only the edge pixels
    // into the unused margins so landmarks don't move as the image softens.
    Spacer(Modifier.matchParentSize().graphicsLayer {
        val radius = (size.minDimension * 0.085f).coerceAtLeast(1f)
        renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
    }.drawWithCache {
        val scale = minOf(size.width / cover.width, size.height / cover.height)
        val shader = ImageShader(cover, TileMode.Clamp, TileMode.Clamp)
        shader.setLocalMatrix(android.graphics.Matrix().apply {
            setScale(scale, scale)
            postTranslate((size.width - cover.width * scale) / 2f, (size.height - cover.height * scale) / 2f)
        })
        val brush = ShaderBrush(shader)
        onDrawBehind { drawRect(brush) }
    })
    val fit = Modifier.aspectRatio(cover.width.toFloat() / cover.height)
    Image(cover, null, fit.feather(0.16f, 0.21f).graphicsLayer {
        val radius = (size.minDimension * 0.014f).coerceAtLeast(1f)
        renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
    })
    Image(cover, null, fit.feather(0.27f, 0.36f))
}

@Composable
private fun ConnectionContent(cover: ImageBitmap?, title: String, message: String, progress: Float) {
    Box(Modifier.fillMaxSize().background(Color(0xFF202326)), contentAlignment = Alignment.Center) {
        if (cover != null) ConnectionArtwork(cover)
        Spacer(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.32f),
            0.20f to Color.Black.copy(alpha = 0.37f),
            0.42f to Color.Black.copy(alpha = 0.51f),
            0.58f to Color.Black.copy(alpha = 0.53f),
            0.80f to Color.Black.copy(alpha = 0.45f),
            1f to Color.Black.copy(alpha = 0.42f),
        )))
        val expressive = LocalExpressive.current
        val headline = if (expressive) MaterialTheme.typography.titleLarge else MiuixTheme.textStyles.title2
        val detail = if (expressive) MaterialTheme.typography.bodyMedium else MiuixTheme.textStyles.body2
        val shadow = Shadow(Color.Black.copy(alpha = 0.65f), blurRadius = 8f)
        Column(
            modifier = Modifier.safeDrawingPadding().padding(horizontal = 24.dp).widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = headline.copy(shadow = shadow), fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center, color = Color.White)
            Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = detail.copy(shadow = shadow), textAlign = TextAlign.Center,
                color = Color.White.copy(alpha = 0.88f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            ConnectionProgressBar(progress)
        }
    }
}

@Composable
private fun ConnectionProgressBar(progress: Float) {
    // Interpolate only between reported stages. The last stage is followed immediately by video.
    val fill by animateFloatAsState(progress, animationSpec = tween(140), label = "connection progress")
    val fraction = { if (progress == 1f) 1f else fill }
    val bar = Modifier.padding(top = 8.dp).width(180.dp).height(4.dp)
    val track = Color.White.copy(alpha = 0.24f)
    if (LocalExpressive.current) {
        LinearProgressIndicator(
            progress = fraction, modifier = bar, color = Color.White, trackColor = track,
            gapSize = 0.dp, drawStopIndicator = {},
        )
    } else {
        MiuixLinearProgressIndicator(
            progress = fraction,
            modifier = bar,
            colors = ProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = Color.White, backgroundColor = track,
            ),
        )
    }
}
