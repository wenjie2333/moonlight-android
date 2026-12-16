package com.limelight.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.limelight.ui.expressive.*
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.remember
import com.limelight.ui.miuix.LocalPageBackdrop
import com.limelight.ui.miuix.streamSidebarCardColors
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

private val compactPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)

@Composable
internal fun AppCard(
    modifier: Modifier = Modifier,
    sidebar: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (LocalExpressive.current) return ExpressiveCard(modifier, content)
    if (sidebar) Card(modifier, colors = streamSidebarCardColors()) { content() }
    else Card(modifier) { content() }
}

@Composable
internal fun AppSection(title: String?, content: @Composable () -> Unit) {
    Column {
        if (title != null && LocalExpressive.current) {
            androidx.compose.material3.Text(title, Modifier.padding(start = 8.dp, top = 16.dp, bottom = 10.dp),
                color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
        } else if (title != null) SmallTitle(
            title, insideMargin = PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 8.dp),
        )
        AppCard(content = content)
    }
}

@Composable
internal fun AppSwitch(
    title: String,
    checked: Boolean,
    summary: String? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
    onCheckedChange: (Boolean) -> Unit,
) {
    if (LocalExpressive.current) return ExpressiveSwitch(title, summary, checked, enabled, onCheckedChange)
    if (compact) SwitchPreference(
        title = title, summary = summary, checked = checked, enabled = enabled,
        insideMargin = compactPadding, onCheckedChange = onCheckedChange,
    ) else SwitchPreference(
        title = title, summary = summary, checked = checked, enabled = enabled, onCheckedChange = onCheckedChange,
    )
}

@Composable
internal fun AppSetting(
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
    endActions: @Composable () -> Unit = {},
    onClick: () -> Unit,
) {
    if (LocalExpressive.current) {
        return ExpressiveRow(title, summary, enabled, onClick = onClick, trailing = endActions)
    }
    if (compact) ArrowPreference(
        title = title, summary = summary, enabled = enabled, endActions = { endActions() },
        insideMargin = compactPadding, onClick = onClick,
    ) else ArrowPreference(
        title = title, summary = summary, enabled = enabled, endActions = { endActions() }, onClick = onClick,
    )
}

@Composable
internal fun AppChoice(
    title: String,
    items: List<String>,
    selectedIndex: Int,
    summary: String? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
    maxHeight: Dp? = null,
    onSelectedIndexChange: (Int) -> Unit,
) {
    if (LocalExpressive.current) return ExpressiveChoice(title, summary, items, selectedIndex, enabled, onSelectedIndexChange)
    val sizing = when {
        maxHeight != null -> GlassPopupSizing(maxHeight = maxHeight)
        compact -> GlassPopupSizing(maxHeight = 320.dp)
        else -> GlassPopupSizing()
    }
    if (compact) GlassDropdownPreference(
        title = title, summary = summary, items = items, selectedIndex = selectedIndex, enabled = enabled,
        backdrop = null, insideMargin = compactPadding, sizing = sizing, onSelectedIndexChange = onSelectedIndexChange,
    ) else GlassDropdownPreference(
        title = title, summary = summary, items = items, selectedIndex = selectedIndex, enabled = enabled,
        backdrop = LocalPageBackdrop.current, sizing = sizing, onSelectedIndexChange = onSelectedIndexChange,
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun AppSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) = if (LocalExpressive.current) androidx.compose.material3.Slider(
    state = remember(steps, valueRange) {
        SliderState(value = value, steps = steps, trackRange = valueRange)
    }.also { it.value = value },
    onValueChange = onValueChange, modifier = modifier,
    enabled = enabled, onValueChangeFinished = onValueChangeFinished,
    track = { state ->
        // Compose counts only interior steps. Keep snapping even when the ticks are hidden.
        if (steps + 2 <= 10) {
            SliderDefaults.Track(sliderState = state, enabled = enabled)
        } else {
            SliderDefaults.Track(sliderState = state, enabled = enabled, drawTick = { offset, color ->
                // Material draws the end stop separately. Keep the tick at the starting cap.
                val start = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr)
                    size.height / 2 else size.width - size.height / 2
                if (offset.x == start) drawCircle(color, SliderDefaults.TickSize.toPx() / 2, offset)
            })
        }
    },
) else Slider(
    value = value, valueRange = valueRange, onValueChange = onValueChange, modifier = modifier,
    steps = steps, enabled = enabled, onValueChangeFinished = onValueChangeFinished,
)
