package com.limelight.ui.miuix

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.limelight.R
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Keyboard
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Show
import kotlin.math.roundToInt

@Composable
internal fun ColumnScope.StreamMenuOrderEditor(
    tiles: List<StreamMenuTile>,
    initiallyHidden: Set<String>,
    columns: Int,
    compact: Boolean,
    editingCombos: Boolean = false,
    onCancel: () -> Unit,
    onSave: (List<StreamMenuTile>, Set<String>) -> Unit,
) {
    var order by remember { mutableStateOf(tiles) }
    var hiddenActions by remember { mutableStateOf(initiallyHidden) }
    val grid = rememberLazyGridState()
    val density = LocalDensity.current
    val edge = with(density) { 32.dp.toPx() }
    var drag by remember { mutableStateOf<OrderDrag?>(null) }
    var pointerPosition by remember { mutableStateOf(Offset.Zero) }
    val hovered by remember(grid) {
        derivedStateOf {
            if (drag == null) null else grid.layoutInfo.visibleItemsInfo.firstOrNull { it.contains(pointerPosition) }?.key
        }
    }

    fun move(from: Int, to: Int) {
        if (from == to || from !in order.indices || to !in order.indices) return
        order = order.toMutableList().apply { add(to, removeAt(from)) }
    }

    val scrollDirection by remember(grid, edge) {
        derivedStateOf {
            when {
                drag == null -> 0
                pointerPosition.y < edge -> -1
                pointerPosition.y > grid.layoutInfo.viewportSize.height - edge -> 1
                else -> 0
            }
        }
    }
    LaunchedEffect(scrollDirection) {
        if (scrollDirection == 0) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            if (drag == null) break
            if (grid.scrollBy(scrollDirection * edge / 5f) == 0f) break
        }
    }

    StreamMenuSubpageHeader(
        title = stringResource(if (editingCombos) R.string.combo_edit else R.string.miuix_stream_edit_order),
        navigation = { MenuIconButton(MiuixIcons.Symbol.Close1, R.drawable.ms_close, stringResource(android.R.string.cancel), action = onCancel) },
        actions = {
            MenuIconButton(MiuixIcons.Symbol.Ok, R.drawable.ms_check, stringResource(R.string.miuix_stream_save_order),
                enabled = drag == null) { onSave(order, hiddenActions) }
        },
    )
    if (editingCombos) {
        var picking by remember { mutableStateOf(false) }
        val context = androidx.compose.ui.platform.LocalContext.current
        StreamActionCard(
            StreamMenuTile(com.limelight.ui.state.StreamAction.ComboKeys, R.string.combo_add, MiuixIcons.Symbol.Keyboard),
            Modifier.fillMaxWidth().padding(top = 8.dp),
        ) { picking = true }
        if (picking) KeyboardBindingDialog(
            stringResource(R.string.combo_add), emptyList(), null, onDismiss = { picking = false },
            keyboardOnly = true,
        ) { codes ->
            if (codes.isNotEmpty() && order.none { it.combo == codes }) {
                order = order + comboTile(codes)
                picking = false
            } else {
                android.widget.Toast.makeText(context, if (codes.isEmpty()) R.string.miuix_keys_no_selection
                    else R.string.combo_duplicate, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    MenuHint(stringResource(if (editingCombos) R.string.combo_hint else R.string.miuix_stream_reorder_hint),
        modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
    Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = grid,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.matchParentSize().pointerInput(grid) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pressed = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                    val item = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.contains(pressed.position) }
                        ?: return@awaitEachGesture
                    val tile = order.firstOrNull { it.orderKey == item.key } ?: return@awaitEachGesture
                    val topLeft = Offset(item.offset.x.toFloat(), item.offset.y.toFloat())
                    pointerPosition = pressed.position
                    drag = OrderDrag(tile, pressed.position - topLeft, item.size.width)
                    try {
                        while (true) {
                            // Once held, take the drag before LazyVerticalGrid handles it as scrolling.
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pointer = event.changes.firstOrNull { it.id == pressed.id } ?: break
                            if (pointer.changedToUpIgnoreConsumed()) {
                                val target = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.contains(pointer.position) }
                                if (target != null) {
                                    move(order.indexOfFirst { it.orderKey == tile.orderKey }, target.index)
                                }
                                pointer.consume()
                                break
                            }
                            pointer.consume()
                            if (!pointer.pressed) break
                            pointerPosition = pointer.position
                        }
                    } finally {
                        drag = null
                    }
                }
            },
        ) {
            itemsIndexed(order, key = { _, tile -> tile.orderKey }) { index, tile ->
                val earlier = stringResource(R.string.miuix_stream_move_earlier)
                val later = stringResource(R.string.miuix_stream_move_later)
                val name = tile.orderKey
                val hidden = name in hiddenActions
                val highlighted = hovered == name
                val visibilityLabel = stringResource(
                    if (hidden) R.string.miuix_stream_show_item else R.string.miuix_stream_hide_item,
                    stringResource(tile.label),
                )
                StreamActionCard(
                    tile.copy(active = highlighted),
                    Modifier.height(58.dp)
                        .alpha(when {
                            drag?.tile?.orderKey == tile.orderKey -> 0f
                            hidden -> 0.55f
                            else -> 1f
                        })
                        .semantics {
                            customActions = buildList {
                                if (index > 0) add(CustomAccessibilityAction(earlier) { move(index, index - 1); true })
                                if (index < order.lastIndex) add(CustomAccessibilityAction(later) { move(index, index + 1); true })
                            }
                        },
                    compact = compact,
                    trailing = {
                        if (editingCombos) {
                            MenuIconButton(MiuixIcons.Symbol.Close1, R.drawable.ms_close,
                                stringResource(R.string.combo_remove, comboLabel(requireNotNull(tile.combo))), size = 32.dp) {
                                order = order - tile
                            }
                        } else MenuIconButton(if (hidden) MiuixIcons.Symbol.Hide else MiuixIcons.Symbol.Show,
                            if (hidden) R.drawable.ms_visibility_off else R.drawable.ms_visibility,
                            visibilityLabel, size = 28.dp) {
                            hiddenActions = if (name in hiddenActions) hiddenActions - name else hiddenActions + name
                        }
                    },
                )
            }
        }
        drag?.let {
            StreamActionCard(it.tile.copy(active = true),
                Modifier.offset {
                    val topLeft = pointerPosition - it.grabOffset
                    IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt())
                }
                    .width(with(density) { it.width.toDp() }).height(58.dp), compact = compact)
        }
    }
}

private data class OrderDrag(val tile: StreamMenuTile, val grabOffset: Offset, val width: Int)

private fun LazyGridItemInfo.contains(point: Offset): Boolean =
    point.x >= offset.x && point.x < offset.x + size.width &&
        point.y >= offset.y && point.y < offset.y + size.height
