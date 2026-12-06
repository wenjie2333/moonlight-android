package com.limelight.ui.miuix

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.limelight.R
import com.limelight.binding.input.virtual_keyboard.KeyboardKeyArtwork
import com.limelight.binding.input.virtual_keyboard.KeyboardLayout
import com.limelight.binding.input.virtual_keyboard.SizeReference
import com.limelight.binding.input.virtual_keyboard.VirtualKey
import com.limelight.binding.input.virtual_keyboard.VirtualKeyboardOverlay
import com.limelight.binding.input.virtual_keyboard.bounds
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.round

private const val GridDp = 8f

@Composable
internal fun KeyboardLayoutCanvas(
    layout: KeyboardLayout,
    selectedLayer: String,
    selectedKey: String?,
    snap: Boolean,
    showGuides: Boolean,
    onSelect: (String, String?) -> Unit,
    onChange: (VirtualKey) -> Unit,
    liveKeys: VirtualKeyboardOverlay?,
    modifier: Modifier = Modifier,
) {
    val controls = liveKeys?.editableKeys(selectedLayer) ?: layout.layers
        .filter { it.visible || it.id == selectedLayer }
        .flatMap { layer -> layer.keys.map { layer.id to it } }
    val currentControls by rememberUpdatedState(controls)
    val currentKey by rememberUpdatedState(selectedKey)
    val currentLayer by rememberUpdatedState(selectedLayer)
    val select by rememberUpdatedState(onSelect)
    val edit by rememberUpdatedState(onChange)
    val artwork = remember { KeyboardKeyArtwork() }
    val accent = MiuixTheme.colorScheme.primary
    val description = stringResource(R.string.miuix_keys_preview)
    var verticalGuide by remember { mutableStateOf<Float?>(null) }
    var horizontalGuide by remember { mutableStateOf<Float?>(null) }

    Canvas(
        modifier.semantics { contentDescription = description }
            .pointerInput(layout.id, snap, showGuides) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val scale = density
                    if (w <= 0f || h <= 0f) return@awaitEachGesture
                    val entries = currentControls.map { (layer, key) -> Triple(layer, key, key.bounds(w, h, scale)) }
                    val selected = entries.find { it.second.id == currentKey }
                    val handle = selected?.third?.let {
                        (down.position - Offset(it.right, it.bottom)).getDistance() <= 16.dp.toPx()
                    } == true
                    val hit = if (handle) selected else entries.lastOrNull { it.third.contains(down.position.x, down.position.y) }
                    if (hit == null) {
                        select(currentLayer, null)
                        return@awaitEachGesture
                    }
                    val (layer, original, bounds) = hit
                    select(layer, original.id)
                    down.consume()

                    val others = entries.filter { it.second.id != original.id }.map { it.third }
                    val xs = listOf(0f, w / 2f, w) + others.flatMap { listOf(it.left, it.centerX(), it.right) }
                    val ys = listOf(0f, h / 2f, h) + others.flatMap { listOf(it.top, it.centerY(), it.bottom) }
                    val grid = GridDp * scale
                    val tolerance = 5.dp.toPx()
                    try {
                        drag(down.id) { change ->
                            val delta = change.position - down.position
                            val moved = if (handle) {
                                val right = place(bounds.right + delta.x, 0f, w, xs, grid, tolerance, snap, showGuides)
                                val bottom = place(bounds.bottom + delta.y, 0f, h, ys, grid, tolerance, snap, showGuides)
                                verticalGuide = right.second
                                horizontalGuide = bottom.second
                                val newWidth = resizeExtent(right.first - bounds.left, original.size.widthReference, w, h, scale)
                                val newHeight = resizeExtent(bottom.first - bounds.top, original.size.heightReference, w, h, scale)
                                val resized = original.copy(size = original.size.copy(width = newWidth, height = newHeight))
                                val extent = resized.bounds(w, h, scale)
                                resized.copy(x = fraction(bounds.left, w - extent.width()), y = fraction(bounds.top, h - extent.height()))
                            } else {
                                val x = place(bounds.left + delta.x, bounds.width(), w, xs, grid, tolerance, snap, showGuides)
                                val y = place(bounds.top + delta.y, bounds.height(), h, ys, grid, tolerance, snap, showGuides)
                                verticalGuide = x.second
                                horizontalGuide = y.second
                                original.copy(x = fraction(x.first, w - bounds.width()), y = fraction(y.first, h - bounds.height()))
                            }
                            edit(moved)
                            change.consume()
                        }
                    } finally {
                        verticalGuide = null
                        horizontalGuide = null
                    }
                }
            },
    ) {
        val scale = density
        if (liveKeys == null) drawRect(Color(0xFF646464))
        if (snap && liveKeys == null) {
            val step = GridDp * scale
            val line = Color.White.copy(alpha = .13f)
            for (column in 1..(size.width / step).toInt()) {
                val x = column * step
                drawLine(line, Offset(x, 0f), Offset(x, size.height))
            }
            for (row in 1..(size.height / step).toInt()) {
                val y = row * step
                drawLine(line, Offset(0f, y), Offset(size.width, y))
            }
        }
        if (liveKeys == null) {
            controls.forEach { (_, key) ->
                val bounds = key.bounds(size.width, size.height, scale)
                drawIntoCanvas { artwork.draw(it.nativeCanvas, key, bounds, scale) }
            }
        }
        controls.firstOrNull { it.second.id == selectedKey }?.second?.let { key ->
            val bounds = key.bounds(size.width, size.height, scale)
            drawRect(accent, Offset(bounds.left, bounds.top), Size(bounds.width(), bounds.height()),
                style = Stroke(width = 2.dp.toPx()))
            drawCircle(accent, 5.dp.toPx(), Offset(bounds.right, bounds.bottom))
        }
        verticalGuide?.let { drawLine(accent, Offset(it, 0f), Offset(it, size.height), 1.dp.toPx()) }
        horizontalGuide?.let { drawLine(accent, Offset(0f, it), Offset(size.width, it), 1.dp.toPx()) }
    }
}

private fun resizeExtent(value: Float, reference: SizeReference, width: Float, height: Float, density: Float): Float =
    when (reference) {
        SizeReference.Dp -> (value / density).coerceIn(5f, 600f)
        SizeReference.ScreenWidth -> (value / width).coerceIn(.01f, 1f)
        SizeReference.ScreenHeight -> (value / height).coerceIn(.01f, 1f)
    }

private fun fraction(offset: Float, space: Float) = if (space <= 0f) 0f else (offset / space).coerceIn(0f, 1f)

private fun place(
    start: Float, extent: Float, space: Float, targets: List<Float>, grid: Float, tolerance: Float,
    snap: Boolean, showGuides: Boolean,
): Pair<Float, Float?> {
    val limit = (space - extent).coerceAtLeast(0f)
    if (showGuides) {
        val offsets = if (extent == 0f) listOf(0f) else listOf(0f, extent / 2f, extent)
        val nearest = offsets.flatMap { offset -> targets.map { target -> (target - offset) to target } }
            .filter { it.first in 0f..limit }.minByOrNull { abs(it.first - start) }
        if (nearest != null && abs(nearest.first - start) <= tolerance) return nearest
    }
    return (if (snap) round(start / grid) * grid else start).coerceIn(0f, limit) to null
}
