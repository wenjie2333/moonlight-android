@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.limelight.ui.expressive

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import android.os.SystemClock
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.limelight.R

import com.limelight.ui.miuix.AppearanceMode
import com.limelight.ui.miuix.InterfaceOptions
import com.limelight.ui.miuix.UiStyle

// Only enable this on pages that support both renderers.
internal val LocalDark = staticCompositionLocalOf { false }
internal val LocalExpressive = staticCompositionLocalOf { false }

@Composable
internal fun InterfaceTheme(options: InterfaceOptions, dark: Boolean, content: @Composable () -> Unit) {
    if (options.style == UiStyle.Miuix) return content()
    val context = LocalContext.current
    val colors = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    CompositionLocalProvider(LocalExpressive provides true, LocalDark provides dark) {
        MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.expressive(), content = content)
    }
}

@Composable
internal fun ExpressivePage(
    title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit,
    floatingActionButton: @Composable () -> Unit, content: @Composable (PaddingValues) -> Unit,
) {
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val colors = MaterialTheme.colorScheme
    val background = if (LocalDark.current) colors.surface else colors.surfaceContainer
    val expanded = LocalConfiguration.current.screenHeightDp >= 500
    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        containerColor = background,
        floatingActionButton = floatingActionButton,
        topBar = {
            LargeTopAppBar(
                expandedHeight = if (expanded) 176.dp else 112.dp,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = background, scrolledContainerColor = background),
                title = {
                    val fraction = behavior.state.collapsedFraction
                    Text(title, Modifier.padding(start = (8 * (1 - fraction)).dp),
                        style = androidx.compose.ui.text.lerp(MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp, lineHeight = 42.sp),
                            MaterialTheme.typography.titleLarge, fraction))
                }, scrollBehavior = behavior, actions = { actions() },
                navigationIcon = {
                    if (onBack != null) FilledIconButton(onClick = onBack, modifier = Modifier.padding(start = 16.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (LocalDark.current) colors.surfaceContainerHigh else colors.surfaceContainerHighest,
                            contentColor = colors.onSurfaceVariant,
                        )) {
                        val label = stringResource(R.string.miuix_back)
                        val color = LocalContentColor.current
                        Canvas(Modifier.size(20.dp).semantics { contentDescription = label }) {
                            val dx = if (layoutDirection == LayoutDirection.Rtl) -7.dp.toPx() else 7.dp.toPx()
                            val tip = center - Offset(dx, 0f)
                            for (end in listOf(center + Offset(dx, 0f), center + Offset(0f, dx), center - Offset(0f, dx))) {
                                drawLine(color, tip, end, 2.dp.toPx(), StrokeCap.Round)
                            }
                        }
                    }
                },
            )
        }, content = content,
    )
}

@Composable
internal fun ExpressiveCard(modifier: Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        content()
    }
}

@Composable
internal fun ExpressiveRow(
    title: String, summary: String?, modifier: Modifier, enabled: Boolean, trailing: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val background = if (LocalDark.current) colors.surfaceContainer else colors.surface
    Surface(shape = RoundedCornerShape(4.dp), color = background) {
        Row(modifier.fillMaxWidth().heightIn(min = if (summary == null) 72.dp else 76.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f))
                if (!summary.isNullOrBlank()) Text(summary, style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant)
            }
            trailing()
        }
    }
}

@Composable
internal fun ExpressiveSwitch(title: String, summary: String?, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    ExpressiveRow(title, summary, Modifier.toggleable(checked, enabled, Role.Switch, onValueChange = change), enabled) {
        Switch(checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun ExpressiveValue(value: String) {
    Text(
        value,
        modifier = Modifier.layout { measurable, constraints ->
            val label = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth / 2))
            layout(label.width, label.height) { label.placeRelative(0, 0) }
        },
        textAlign = TextAlign.End,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun ExpressiveChoice(
    title: String, summary: String?, items: List<String>, selected: Int, enabled: Boolean, select: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val value = items.getOrNull(selected).orEmpty()
    val hint = summary?.takeIf { it.isNotBlank() && it != value }
    ExpressiveRow(title, hint, Modifier.clickable(enabled) { open = true }, enabled) {
        Box {
            if (value.isNotBlank()) ExpressiveValue(value)
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.selectableGroup()) {
                items.forEachIndexed { index, label ->
                    Row(Modifier.fillMaxWidth().selectable(index == selected, role = Role.RadioButton) {
                        open = false
                        select(index)
                    }.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RadioButton(selected = index == selected, onClick = null)
                        Text(label)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExpressiveModeButtons(mode: AppearanceMode, select: (AppearanceMode) -> Unit) {
    val modes = listOf(AppearanceMode.System, AppearanceMode.Light, AppearanceMode.Dark)
    val sources = remember { List(modes.size) { MutableInteractionSource() } }
    // LazyColumn can deliver both ends of a tap within one frame. Keep only the
    // width interaction visible long enough. Selection and ripple remain immediate.
    val widths = remember { List(modes.size) { MutableInteractionSource() } }
    sources.forEachIndexed { index, source ->
        LaunchedEffect(source) {
            var started = 0L
            source.interactions.collect { event ->
                when (event) {
                    is PressInteraction.Press -> started = SystemClock.uptimeMillis()
                    is PressInteraction.Release -> delay(150L - (SystemClock.uptimeMillis() - started))
                    else -> Unit
                }
                widths[index].emit(event)
            }
        }
    }
    val labels = modes.map { option ->
        stringResource(when (option) {
            AppearanceMode.Light -> R.string.miuix_light_mode
            AppearanceMode.System -> R.string.miuix_follow_system
            AppearanceMode.Dark -> R.string.miuix_dark_mode
        })
    }
    ButtonGroup(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(menuState = it) },
        expandedRatio = 1f,
    ) {
        modes.forEachIndexed { index, option ->
            val source = sources[index]
            customItem(
                buttonGroupContent = {
                    ToggleButton(
                        checked = mode == option,
                        onCheckedChange = { if (it) select(option) },
                        interactionSource = source,
                        colors = ToggleButtonDefaults.colors(
                            containerColor = if (LocalDark.current) MaterialTheme.colorScheme.surfaceContainerHigh
                                else MaterialTheme.colorScheme.surface,
                        ),
                        modifier = Modifier.weight(1f).animateWidth(widths[index], compressionLimit = 20.dp)
                            .semantics { role = Role.RadioButton },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        shapes = when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            modes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                    ) { Text(labels[index], maxLines = 1, softWrap = false) }
                },
                menuContent = {
                    DropdownMenuItem(text = { Text(labels[index]) }, onClick = { select(option) })
                },
            )
        }
    }
}
