package com.limelight.ui.miuix

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

private val footerBlurColorFilter = ColorFilter.colorMatrix(ColorMatrix().apply {
    setToSaturation(1.25f)
    this *= ColorMatrix().apply { setToScale(0.74f, 0.74f, 0.74f, 1f) }
})

@Composable
internal fun GameCover(
    cover: ImageBitmap,
    accent: Color?,
    footerHeight: Int,
    modifier: Modifier = Modifier,
) {
    val titleColor = accent?.coverTitleColor() ?: Color.DarkGray
    Box(modifier) {
        Image(
            cover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().blur(20.dp),
        )
        Image(
            cover,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.matchParentSize().featherCoverEdges(cover),
        )
        Image(
            cover,
            contentDescription = null,
            alignment = Alignment.BottomCenter,
            contentScale = ContentScale.Crop,
            colorFilter = footerBlurColorFilter,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.54f)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val blendEnd = (1f - footerHeight / size.height).coerceIn(0.40f, 0.78f)
                    val mask = Brush.verticalGradient(
                        0f to Color.Transparent,
                        blendEnd * 0.45f to Color.Black.copy(alpha = 0.26f),
                        blendEnd to Color.Black,
                        1f to Color.Black,
                    )
                    onDrawWithContent {
                        drawContent()
                        drawRect(mask, blendMode = BlendMode.DstIn)
                    }
                }
                .graphicsLayer {
                    val radius = size.width * 0.10f
                    renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                },
        )
        Box(Modifier.matchParentSize().drawWithCache {
            val titleStart = (size.height - footerHeight).coerceIn(size.height * 0.45f, size.height)
            val titleMask = Brush.verticalGradient(
                0f to titleColor.copy(alpha = 0f),
                1f to titleColor.copy(alpha = 0.40f),
                startY = titleStart - 24.dp.toPx(),
                endY = size.height,
            )
            onDrawBehind { drawRect(titleMask) }
        })
    }
}

private fun Color.coverTitleColor(): Color {
    val lifted = Color(red * 0.92f + 0.08f, green * 0.92f + 0.08f, blue * 0.92f + 0.08f)
    // Leave headroom for the blurred artwork beneath the white title.
    val luminance = lifted.luminance()
    if (luminance <= 0.13f) return lifted
    val linear = lifted.convert(ColorSpaces.LinearSrgb)
    val scale = 0.13f / luminance
    return Color(linear.red * scale, linear.green * scale, linear.blue * scale,
        colorSpace = ColorSpaces.LinearSrgb).convert(ColorSpaces.Srgb)
}

private fun Modifier.featherCoverEdges(cover: ImageBitmap): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val source = Size(cover.width.toFloat(), cover.height.toFloat())
            val fit = ContentScale.Fit.computeScaleFactor(source, size)
            val width = source.width * fit.scaleX
            val height = source.height * fit.scaleY
            val horizontalPadding = (size.width - width) / 2f
            val verticalPadding = (size.height - height) / 2f
            val mask = when {
                horizontalPadding > 2.dp.toPx() -> {
                    val feather = (12.dp.toPx() / width).coerceAtMost(0.25f)
                    Brush.horizontalGradient(
                        0f to Color.Transparent, feather to Color.Black,
                        (1f - feather) to Color.Black, 1f to Color.Transparent,
                        startX = horizontalPadding,
                        endX = size.width - horizontalPadding,
                    )
                }
                verticalPadding > 2.dp.toPx() -> {
                    val feather = (12.dp.toPx() / height).coerceAtMost(0.25f)
                    Brush.verticalGradient(
                        0f to Color.Transparent, feather to Color.Black,
                        (1f - feather) to Color.Black, 1f to Color.Transparent,
                        startY = verticalPadding,
                        endY = size.height - verticalPadding,
                    )
                }
                else -> null
            }
            onDrawWithContent {
                drawContent()
                mask?.let { drawRect(it, blendMode = BlendMode.DstIn) }
            }
        }
