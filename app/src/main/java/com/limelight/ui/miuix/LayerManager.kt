package com.limelight.ui.miuix

import androidx.compose.foundation.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.limelight.R
import com.limelight.binding.input.virtual_keyboard.KeyboardLayer
import com.limelight.binding.input.virtual_keyboard.MaxKeyboardLayers
import com.limelight.ui.components.AppButton
import com.limelight.ui.expressive.LocalExpressive
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
internal fun LayerManager(
    layers: List<KeyboardLayer>, selected: String, hidden: Set<String>, focused: Boolean,
    onFocus: () -> Unit, onBack: () -> Unit, onHide: (String) -> Unit,
    onSelect: (String) -> Unit, onAttributes: (String) -> Unit,
    onMove: (Int, Int) -> Unit, onCreate: (String) -> Unit,
) {
    val md = LocalExpressive.current
    val ink = if (md) MaterialTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurface
    val accent = if (md) MaterialTheme.colorScheme.primary else MiuixTheme.colorScheme.primary
    val fill = if (md) expressiveMenuColor() else streamSidebarCardColors().color
    val scroll = rememberScrollState()
    val stride = with(LocalDensity.current) { (64.dp.roundToPx() + 8.dp.roundToPx()).toFloat() }
    val ordered = layers.asReversed()
    val current by rememberUpdatedState(ordered)
    var dragged by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val shape = RoundedCornerShape(16.dp)
    val earlier = stringResource(R.string.miuix_keys_layer_forward)
    val later = stringResource(R.string.miuix_keys_layer_backward)
    val handle = stringResource(R.string.editor_drag)
    LaunchedEffect(selected) {
        val index = ordered.indexOfFirst { it.id == selected }
        if (index >= 0) scroll.scrollTo((index * stride).roundToInt())
    }
    Column(Modifier.fillMaxSize().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.align(Alignment.CenterStart)) {
                MenuIconButton(MiuixIcons.Symbol.Close1, R.drawable.ms_close, stringResource(android.R.string.cancel), action = onBack)
            }
            androidx.compose.material3.Text(stringResource(R.string.editor_layers), color = ink,
                style = MaterialTheme.typography.titleMedium)
            val focusLabel = stringResource(R.string.editor_focus)
            Box(Modifier.align(Alignment.CenterEnd).size(44.dp).clip(shape)
                .clickable(onClick = onFocus).semantics { contentDescription = focusLabel; this.selected = focused },
                contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(22.dp)) {
                    val color = if (focused) accent else ink
                    val stroke = 2.dp.toPx()
                    drawCircle(color, size.width * .21f, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                    repeat(4) { i ->
                        rotate(90f * i) {
                            val corner = androidx.compose.ui.geometry.Offset(stroke, stroke)
                            drawLine(color, corner, corner.copy(x = size.width * .37f), stroke)
                            drawLine(color, corner, corner.copy(y = size.height * .37f), stroke)
                        }
                    }
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ordered.forEachIndexed { index, layer ->
                key(layer.id) {
                    val id = layer.id
                    val active = id == selected
                    val off = id in hidden
                    val from = ordered.lastIndex - index
                    Row(Modifier.fillMaxWidth().height(64.dp).zIndex(if (dragged == id) 1f else 0f)
                        .graphicsLayer { translationY = if (dragged == id) offset else 0f }
                        .clip(shape).background(fill)
                        .then(if (active) Modifier.border(2.dp, accent, shape) else Modifier)
                        .clickable { onSelect(id) }.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        MenuIconButton(if (off) MiuixIcons.Symbol.Hide else MiuixIcons.Symbol.Show,
                            if (off) R.drawable.ms_visibility_off else R.drawable.ms_visibility,
                            stringResource(if (off) R.string.miuix_stream_show_item else R.string.miuix_stream_hide_item, layer.name),
                            size = 44.dp) { onHide(id) }
                        androidx.compose.material3.Text(layer.name, Modifier.weight(1f).padding(horizontal = 6.dp),
                            color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val more = stringResource(R.string.miuix_more)
                        Box(Modifier.size(44.dp).clip(shape).clickable { onAttributes(id) }
                            .semantics { contentDescription = more }, contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size(24.dp)) {
                                for (x in -1..1) drawCircle(ink, 2.dp.toPx(), center.copy(x = center.x + x * 6.dp.toPx()))
                            }
                        }
                        Box(Modifier.width(40.dp).fillMaxHeight().semantics {
                            contentDescription = handle
                            customActions = buildList {
                                if (from < layers.lastIndex) add(CustomAccessibilityAction(earlier) { onMove(from, from + 1); true })
                                if (from > 0) add(CustomAccessibilityAction(later) { onMove(from, from - 1); true })
                            }
                        }.pointerInput(id, stride) {
                            detectVerticalDragGestures(
                                onDragStart = { dragged = id; offset = 0f },
                                onDragCancel = { dragged = null }, onDragEnd = { dragged = null },
                            ) { change, delta ->
                                change.consume()
                                val pos = current.indexOfFirst { it.id == id }
                                if (pos < 0) return@detectVerticalDragGestures
                                offset = (offset + delta).coerceIn(-pos * stride, (current.lastIndex - pos) * stride)
                                val shift = (offset / stride).roundToInt()
                                if (shift != 0) {
                                    onMove(current.lastIndex - pos, current.lastIndex - pos - shift)
                                    offset -= shift * stride
                                }
                            }
                        }, contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size(16.dp)) {
                                for (y in listOf(.35f, .65f)) drawLine(ink, center.copy(x = 0f, y = size.height * y),
                                    center.copy(x = size.width, y = size.height * y), 2.dp.toPx())
                            }
                        }
                    }
                }
            }
        }
        val canCreate = layers.size < MaxKeyboardLayers
        KeyboardTextPreference(title = stringResource(R.string.miuix_keys_add_layer), value = "", maxLength = 64,
            inputLabel = stringResource(R.string.miuix_keys_name), confirmLabel = stringResource(R.string.miuix_keys_create),
            enabled = canCreate, trigger = { open ->
                AppButton(stringResource(R.string.editor_new), open, Modifier.fillMaxWidth(), enabled = canCreate, primary = true)
            }, onChange = onCreate)
    }
}
