package com.limelight.ui.miuix

import androidx.annotation.DrawableRes
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.res.painterResource
import com.limelight.R
import com.limelight.ui.state.StreamAction
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.limelight.ui.expressive.*
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun StreamMenuTheme(content: @Composable () -> Unit) {
    val options = LocalInterfaceOptions.current
    InterfaceTheme(options, options.mode.fixedDark ?: isSystemInDarkTheme()) {
        if (LocalExpressive.current) {
            CompositionLocalProvider(
                LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content,
            )
        } else content()
    }
}

@Composable
internal fun streamMenuBackground() = when {
    !LocalExpressive.current -> MiuixTheme.colorScheme.surface
    LocalDark.current -> MaterialTheme.colorScheme.surface
    else -> MaterialTheme.colorScheme.surfaceContainer
}

@Composable
internal fun MenuHint(text: String, modifier: Modifier = Modifier) {
    if (LocalExpressive.current) {
        Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    } else {
        MiuixText(text, modifier, color = MiuixTheme.colorScheme.onSurfaceSecondary, style = MiuixTheme.textStyles.footnote1)
    }
}

@Composable
internal fun MenuIconButton(
    symbol: VariableSymbol, @DrawableRes materialIcon: Int, label: String, enabled: Boolean = true, size: Dp = 42.dp, action: () -> Unit,
) {
    val painter = if (LocalExpressive.current) painterResource(materialIcon) else rememberSymbolPainter(symbol)
    val icon = Modifier.size(if (size < 42.dp) 20.dp else 24.dp)
    if (LocalExpressive.current) {
        IconButton(onClick = action, enabled = enabled, modifier = Modifier.size(size)) {
            Icon(painter, label, icon)
        }
    } else {
        MiuixIconButton(onClick = action, enabled = enabled, modifier = Modifier.size(size)) {
            MiuixIcon(painter, label, icon)
        }
    }
}

@Composable
internal fun MenuAppearanceSliders(width: @Composable () -> Unit, transparency: @Composable () -> Unit, blur: @Composable () -> Unit) {
    if (LocalExpressive.current) {
        ExpressiveCard(Modifier) {
            listOf(width, transparency, blur).forEachIndexed { index, slider ->
                Surface(
                    shape = ListItemDefaults.segmentedShapes(index = index, count = 3).shape,
                    color = expressiveMenuColor(),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) { slider() }
                }
            }
        }
    } else {
        MenuSliderCard {
            width()
            Spacer(Modifier.height(16.dp))
            transparency()
            Spacer(Modifier.height(16.dp))
            blur()
        }
    }
}

@Composable
internal fun MenuSliderCard(content: @Composable ColumnScope.() -> Unit) {
    val padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    if (LocalExpressive.current) {
        Surface(shape = RoundedCornerShape(20.dp), color = expressiveMenuColor(),
            contentColor = MaterialTheme.colorScheme.onSurface) {
            Column(Modifier.fillMaxWidth().padding(padding), content = content)
        }
    } else {
        MiuixCard(modifier = Modifier.fillMaxWidth(), insideMargin = padding, colors = streamSidebarCardColors()) {
            Column(content = content)
        }
    }
}

@Composable
internal fun expressiveMenuColor(selected: Boolean = false): androidx.compose.ui.graphics.Color {
    val colors = MaterialTheme.colorScheme
    val base = when {
        selected -> colors.primaryContainer
        LocalDark.current -> colors.surfaceContainerHigh
        else -> colors.surface
    }
    return base.copy(alpha = LocalStreamSidebarCardOpacity.current ?: 1f)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressiveStreamTile(
    tile: StreamMenuTile, modifier: Modifier, focused: Boolean,
    trailing: (@Composable () -> Unit)?, onClick: (() -> Unit)?, compact: Boolean,
) {
    val defaults = ListItemDefaults.segmentedShapes(index = 0, count = 1)
    val scheme = MaterialTheme.colorScheme
    val highlighted = focused || (onClick == null && tile.active == true)
    val shapes = defaults.copy(
        shape = if (highlighted) defaults.hoveredShape else CircleShape,
        selectedShape = defaults.hoveredShape,
    )
    val colors = ListItemDefaults.segmentedColors(
        containerColor = expressiveMenuColor(highlighted),
        contentColor = if (highlighted) scheme.onPrimaryContainer else scheme.onSurface,
        selectedContainerColor = expressiveMenuColor(true),
        selectedContentColor = scheme.onPrimaryContainer,
    )
    val label: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (!compact) Icon(painterResource(tile.action.materialIcon()), null, Modifier.size(22.dp))
            Text(tile.combo?.let(::comboLabel) ?: stringResource(tile.label), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge,
                textAlign = if (compact) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            trailing?.invoke()
        }
    }
    val padding = PaddingValues(horizontal = if (compact) 6.dp else 14.dp, vertical = 6.dp)
    if (onClick == null) {
        SegmentedListItem(modifier = modifier, shapes = shapes, colors = colors, contentPadding = padding) { label() }
    } else if (tile.active != null) {
        // The selection transition already provides feedback. A press ripple briefly darkens it.
        val ripple = androidx.compose.runtime.remember {
            RippleConfiguration(rippleAlpha = RippleAlpha(
                draggedAlpha = 0.16f, focusedAlpha = 0.1f, hoveredAlpha = 0.08f, pressedAlpha = 0f,
            ))
        }
        CompositionLocalProvider(LocalRippleConfiguration provides ripple) {
            SegmentedListItem(selected = tile.active, onClick = onClick, modifier = modifier, shapes = shapes,
                colors = colors, contentPadding = padding) { label() }
        }
    } else {
        SegmentedListItem(onClick = onClick, modifier = modifier, shapes = shapes, colors = colors,
            contentPadding = padding) { label() }
    }
}

@DrawableRes
private fun StreamAction.materialIcon(): Int = when (this) {
    StreamAction.Keyboard -> R.drawable.ms_keyboard
    StreamAction.FullKeyboard -> R.drawable.ms_keyboard_alt
    StreamAction.ComboKeys -> R.drawable.ms_keyboard_alt
    StreamAction.VirtualKeyboard -> R.drawable.ms_keyboard_keys
    StreamAction.EditVirtualKeyboard -> R.drawable.ms_edit
    StreamAction.Statistics -> R.drawable.ms_bar_chart
    StreamAction.Controls -> R.drawable.ms_sports_esports
    StreamAction.Disconnect -> R.drawable.ms_power_settings_new
    StreamAction.ControlLayout -> R.drawable.ms_dashboard
    StreamAction.MoveControls, StreamAction.TrackpadMove, StreamAction.RelativeMouse -> R.drawable.ms_open_with
    StreamAction.ResizeControls -> R.drawable.ms_aspect_ratio
    StreamAction.SaveControls, StreamAction.ApplyDisplay -> R.drawable.ms_check
    StreamAction.MouseMode, StreamAction.TouchDirectMouse -> R.drawable.ms_mouse
    StreamAction.Display -> R.drawable.ms_monitor
    StreamAction.Zoom -> R.drawable.ms_zoom_in
    StreamAction.Appearance -> R.drawable.ms_tune
    StreamAction.NativeTouch, StreamAction.TouchTrackpad -> R.drawable.ms_touch_app
    StreamAction.DisableMouseAndTouch -> R.drawable.ms_block
    StreamAction.TouchSwappedMouse -> R.drawable.ms_swap_horiz
    StreamAction.TrackpadLeftClick, StreamAction.AbsoluteMouse -> R.drawable.ms_ads_click
    StreamAction.TrackpadGestures -> R.drawable.ms_gesture
    StreamAction.Dismiss -> R.drawable.ms_close
}
