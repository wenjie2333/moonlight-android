// Copyright 2026, compose-miuix-ui contributors
// SPDX-License-Identifier: Apache-2.0

// Adapted from the Miuix Demo's OS3 background for Moonlight's About page.
package com.limelight.ui.miuix

import android.os.Build
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.material.RuntimeShader
import top.yukonga.miuix.kmp.material.asBrush
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun rememberAboutBackgroundShader(): RuntimeShader? = remember {
    if (!isRuntimeShaderSupported()) {
        null
    } else {
        runCatching { RuntimeShader(ABOUT_BACKGROUND_SHADER) }
            .onFailure { Log.w("AboutBackground", "Unable to initialize the background shader", it) }
            .getOrNull()
    }
}

@Composable
internal fun AboutBackground(shader: RuntimeShader?, dark: Boolean, modifier: Modifier = Modifier) {
    val surface = MiuixTheme.colorScheme.surface
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || shader == null) {
        Spacer(modifier.drawWithCache { onDrawBehind { drawRect(surface) } })
        return
    }
    val window = LocalWindowInfo.current.containerSize
    val widthDp = with(LocalDensity.current) { window.width.toDp().value }
    val wide = widthDp >= 840f || (widthDp >= 600f && window.height < window.width * 1.2f)
    val palette = when {
        wide && dark -> tabletDark
        wide -> tabletLight
        dark -> phoneDark
        else -> phoneLight
    }
    val elapsedSeconds = remember { mutableFloatStateOf(0f) }
    val colorStage = remember(palette) { Animatable(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, palette) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch {
                val startTime = withFrameNanos { it }
                val offset = elapsedSeconds.floatValue
                var lastFrame = startTime
                while (isActive) {
                    val now = withFrameNanos { it }
                    if (now - lastFrame >= 1_000_000_000L / 60L) {
                        lastFrame = now
                        elapsedSeconds.floatValue = offset + (now - startTime) / 1_000_000_000f
                    }
                }
            }
            launch {
                var target = colorStage.value.toInt() + 1f
                while (isActive) {
                    delay(palette.colorDelayMillis)
                    colorStage.animateTo(target, spring(dampingRatio = 0.9f, stiffness = 35f))
                    target += 1f
                }
            }
        }
    }

    Spacer(modifier.drawWithCache {
        val animatedPoints = FloatArray(8)
        val colors = FloatArray(16)
        val bandHeight = if (size.width <= size.height) 0.8f else size.width / size.height.coerceAtLeast(1f)
        val bandOrigin = if (size.width <= size.height) 0.2f else 0.6f - bandHeight / 2f
        shader.setFloatUniform("uResolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
        shader.setFloatUniform("uBound", 0f, bandOrigin, 1f, bandHeight)
        shader.setFloatUniform("uPoints", pointPositions)
        shader.setFloatUniform("uLightOffset", palette.lightOffset)
        shader.setFloatUniform("uSaturateOffset", palette.saturationOffset)
        shader.setFloatUniform("uTranslateY", 0f)
        shader.setFloatUniform("uAlphaMulti", 1f)
        shader.setFloatUniform("uNoiseScale", 1.5f)
        shader.setFloatUniform("uPointRadiusMulti", 1f)
        val brush = shader.asBrush()

        onDrawBehind {
            val time = elapsedSeconds.floatValue
            for (index in 0 until 4) {
                val x = pointPositions[index * 3]
                val y = pointPositions[index * 3 + 1]
                val animatedX = x + sin(time + y) * palette.pointOffset
                animatedPoints[index * 2] = animatedX
                animatedPoints[index * 2 + 1] = y + cos(time + animatedX) * palette.pointOffset
            }

            val stage = colorStage.value
            val index = stage.toInt()
            val fraction = stage - index
            val from = palette.colorsAt(index)
            val to = palette.colorsAt(index + 1)
            for (channel in colors.indices) {
                colors[channel] = from[channel] + (to[channel] - from[channel]) * fraction
            }

            shader.setFloatUniform("uAnimTime", time)
            shader.setFloatUniform("uPointsAnim", animatedPoints)
            shader.setFloatUniform("uColors", colors)
            drawRect(surface)
            drawRect(brush)
        }
    })
}

private class AboutPalette(
    private val first: FloatArray,
    private val second: FloatArray,
    private val third: FloatArray,
    val colorDelayMillis: Long,
    val lightOffset: Float,
    val saturationOffset: Float,
    val pointOffset: Float,
) {
    fun colorsAt(index: Int): FloatArray = when (index.mod(4)) {
        1 -> first
        3 -> third
        else -> second
    }
}

private val pointPositions = floatArrayOf(
    0.8f, 0.2f, 1f,
    0.8f, 0.9f, 1f,
    0.2f, 0.9f, 1f,
    0.2f, 0.2f, 1f,
)

private val phoneLight = AboutPalette(
    first = floatArrayOf(1f, 0.9f, 0.94f, 1f, 1f, 0.84f, 0.89f, 1f, 0.97f, 0.73f, 0.82f, 1f, 0.64f, 0.65f, 0.98f, 1f),
    second = floatArrayOf(0.58f, 0.74f, 1f, 1f, 1f, 0.9f, 0.93f, 1f, 0.74f, 0.76f, 1f, 1f, 0.97f, 0.77f, 0.84f, 1f),
    third = floatArrayOf(0.98f, 0.86f, 0.9f, 1f, 0.6f, 0.73f, 0.98f, 1f, 0.92f, 0.93f, 1f, 1f, 0.56f, 0.69f, 1f, 1f),
    colorDelayMillis = 2_500L,
    lightOffset = 0.1f,
    saturationOffset = 0.2f,
    pointOffset = 0.2f,
)

private val phoneDark = AboutPalette(
    first = floatArrayOf(0.2f, 0.06f, 0.88f, 0.4f, 0.3f, 0.14f, 0.55f, 0.5f, 0f, 0.64f, 0.96f, 0.5f, 0.11f, 0.16f, 0.83f, 0.4f),
    second = floatArrayOf(0.07f, 0.15f, 0.79f, 0.5f, 0.62f, 0.21f, 0.67f, 0.5f, 0.06f, 0.25f, 0.84f, 0.5f, 0f, 0.2f, 0.78f, 0.5f),
    third = floatArrayOf(0.58f, 0.3f, 0.74f, 0.4f, 0.27f, 0.18f, 0.6f, 0.5f, 0.66f, 0.26f, 0.62f, 0.5f, 0.12f, 0.16f, 0.7f, 0.6f),
    colorDelayMillis = 4_000L,
    lightOffset = 0f,
    saturationOffset = 0.17f,
    pointOffset = 0.4f,
)

private val tabletLight = AboutPalette(
    first = floatArrayOf(0.99f, 0.77f, 0.86f, 1f, 0.74f, 0.76f, 1f, 1f, 0.72f, 0.74f, 1f, 1f, 0.98f, 0.76f, 0.8f, 1f),
    second = floatArrayOf(0.66f, 0.75f, 1f, 1f, 1f, 0.86f, 0.91f, 1f, 0.74f, 0.76f, 1f, 1f, 0.97f, 0.77f, 0.84f, 1f),
    third = floatArrayOf(0.97f, 0.79f, 0.85f, 1f, 0.65f, 0.68f, 0.98f, 1f, 0.66f, 0.77f, 1f, 1f, 0.72f, 0.73f, 0.98f, 1f),
    colorDelayMillis = 3_500L,
    lightOffset = 0.1f,
    saturationOffset = 0.2f,
    pointOffset = 0.2f,
)

private val tabletDark = AboutPalette(
    first = floatArrayOf(0.66f, 0.26f, 0.62f, 0.4f, 0.06f, 0.25f, 0.84f, 0.5f, 0f, 0.64f, 0.96f, 0.5f, 0.14f, 0.18f, 0.55f, 0.5f),
    second = floatArrayOf(0.07f, 0.15f, 0.79f, 0.5f, 0.11f, 0.16f, 0.83f, 0.5f, 0.06f, 0.25f, 0.84f, 0.5f, 0.66f, 0.26f, 0.62f, 0.5f),
    third = floatArrayOf(0.58f, 0.3f, 0.74f, 0.5f, 0.11f, 0.16f, 0.83f, 0.5f, 0.66f, 0.26f, 0.62f, 0.5f, 0.27f, 0.18f, 0.6f, 0.6f),
    colorDelayMillis = 3_500L,
    lightOffset = 0f,
    saturationOffset = 0f,
    pointOffset = 0.2f,
)
