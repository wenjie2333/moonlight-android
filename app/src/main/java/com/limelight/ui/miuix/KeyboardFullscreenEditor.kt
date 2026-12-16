package com.limelight.ui.miuix

import com.limelight.ui.expressive.LocalExpressive
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.limelight.R
import com.limelight.binding.input.virtual_keyboard.KeyboardLayer
import com.limelight.binding.input.virtual_keyboard.KeyboardLayout
import com.limelight.binding.input.virtual_keyboard.VirtualKey
import com.limelight.binding.input.virtual_keyboard.VirtualKeyboardOverlay
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

internal enum class KeyboardEditorPanel { Layers, Control, Manager, Attributes }

@Composable
internal fun KeyboardFullscreenEditor(
    layout: KeyboardLayout,
    layer: KeyboardLayer,
    selected: VirtualKey?,
    panel: KeyboardEditorPanel?,
    editorLayers: Set<String>,
    snap: Boolean,
    guides: Boolean,
    onSelect: (String, String?) -> Unit,
    onEdit: (VirtualKey) -> Unit,
    onPanel: (KeyboardEditorPanel?) -> Unit,
    onSave: () -> Unit,
    liveKeys: VirtualKeyboardOverlay?,
    modal: @Composable () -> Unit,
    panelContent: @Composable (KeyboardEditorPanel) -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = if (liveKeys != null) Color.Transparent else if (LocalExpressive.current) MaterialTheme.colorScheme.surface else MiuixTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (liveKeys != null) SideEffect { liveKeys.showEditLayers(editorLayers) }
            KeyboardLayoutCanvas(
                layout = layout,
                selectedLayer = layer.id,
                editorLayers = editorLayers,
                selectedKey = selected?.id,
                snap = snap,
                showGuides = guides,
                onSelect = onSelect,
                onChange = onEdit,
                liveKeys = liveKeys,
                modifier = Modifier.matchParentSize(),
            )
            val compact = maxWidth < 600.dp
            val sidebarWidth = if (compact) .64f else .4f
            FloatingEditorActions(
                hasSelection = selected != null,
                panel = panel,
                onPanel = onPanel,
                onSave = onSave,
                modifier = Modifier.align(Alignment.CenterStart)
                    .zIndex(1f)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .displayCutoutPadding()
                    .padding(12.dp),
            )
            // Keep the last panel composed until the sidebar has faded out.
            var lastPanel by remember { mutableStateOf(panel) }
            if (panel != null) SideEffect { lastPanel = panel }
            val endDirection = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
            val motion = rememberSidebarMotion(visible = panel != null, exitDirection = endDirection) {
                lastPanel = null
            }
            val visiblePanel = panel ?: lastPanel
            if (visiblePanel != null) {
                AnimatedContent(
                    targetState = visiblePanel,
                    modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(sidebarWidth).fillMaxHeight().then(motion),
                    transitionSpec = { (fadeIn(tween(180)) togetherWith fadeOut(tween(120))) using null },
                    label = "Layout editor panel",
                ) { displayedPanel ->
                    StreamSidebar(Modifier.fillMaxWidth(), backgroundColor = streamMenuBackground()) {
                        if (displayedPanel == KeyboardEditorPanel.Manager) {
                            if (compact) androidx.compose.foundation.layout.Spacer(Modifier.size(60.dp))
                            panelContent(displayedPanel)
                            return@StreamSidebar
                        }
                        Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = if (compact) 60.dp else 8.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            val title = if (displayedPanel == KeyboardEditorPanel.Control && selected != null) selected.controlTitle()
                                else if (displayedPanel == KeyboardEditorPanel.Attributes) layer.name
                                else stringResource(R.string.miuix_keys_editor_tools)
                            if (LocalExpressive.current) androidx.compose.material3.Text(
                                title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            ) else Text(
                                text = title,
                                modifier = Modifier.weight(1f),
                                style = MiuixTheme.textStyles.title3,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            MenuIconButton(MiuixIcons.Symbol.Close1, R.drawable.ms_close, stringResource(android.R.string.cancel)) { onPanel(if (displayedPanel == KeyboardEditorPanel.Attributes) KeyboardEditorPanel.Manager else null) }
                        }
                        key(selected?.id.takeIf { displayedPanel == KeyboardEditorPanel.Control }) {
                            Column(
                                Modifier.weight(1f).fillMaxWidth().imePadding()
                                    .verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) { panelContent(displayedPanel) }
                        }
                    }
                }
            }
        }
        modal()
    }
}

@Composable
private fun FloatingEditorActions(
    hasSelection: Boolean,
    panel: KeyboardEditorPanel?,
    onPanel: (KeyboardEditorPanel?) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier,
) {
    val buttonSize = 44.dp
    val colors = streamSidebarCardColors()
    var x by rememberSaveable { mutableFloatStateOf(.5f) }
    var y by rememberSaveable { mutableFloatStateOf(0f) }
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val horizontalTravel = with(density) { (maxWidth - buttonSize * 3).roundToPx().coerceAtLeast(0) }
        val verticalTravel = with(density) { (maxHeight - buttonSize).roundToPx().coerceAtLeast(0) }
        Row(
            Modifier.offset { IntOffset((x * horizontalTravel).roundToInt(), (y * verticalTravel).roundToInt()) }
                .then(if (LocalExpressive.current) Modifier.clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    else Modifier.squircleSurface(colors.color, buttonSize / 2))
                .pointerInput(horizontalTravel, verticalTravel, direction) {
                    detectDragGesturesAfterLongPress { change, delta ->
                        change.consume()
                        if (horizontalTravel > 0) x = (x + direction * delta.x / horizontalTravel).coerceIn(0f, 1f)
                        if (verticalTravel > 0) y = (y + delta.y / verticalTravel).coerceIn(0f, 1f)
                    }
                },
        ) {
            val button = Modifier.size(buttonSize)
            FloatingEditorButton(MiuixIcons.Symbol.Layers, R.string.miuix_keys_editor_tools, button,
                active = panel == KeyboardEditorPanel.Layers) {
                onPanel(if (panel == KeyboardEditorPanel.Layers) null else KeyboardEditorPanel.Layers)
            }
            FloatingEditorButton(MiuixIcons.Symbol.Edit, R.string.miuix_keys_edit_control, button,
                enabled = hasSelection, active = panel == KeyboardEditorPanel.Control) {
                onPanel(if (panel == KeyboardEditorPanel.Control) null else KeyboardEditorPanel.Control)
            }
            FloatingEditorButton(MiuixIcons.Symbol.Save, R.string.miuix_keys_save, button, onClick = onSave)
        }
    }
}

@Composable
private fun FloatingEditorButton(
    icon: VariableSymbol,
    label: Int,
    modifier: Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    if (LocalExpressive.current) {
        val drawable = when (label) {
            R.string.miuix_keys_editor_tools -> R.drawable.ms_dashboard
            R.string.miuix_keys_edit_control -> R.drawable.ms_edit
            else -> R.drawable.ms_check
        }
        val scheme = MaterialTheme.colorScheme
        androidx.compose.material3.IconButton(
            onClick = onClick, modifier = modifier, enabled = enabled,
            colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(
                containerColor = if (active) scheme.primaryContainer else Color.Transparent,
                contentColor = if (active) scheme.onPrimaryContainer else scheme.onSurface,
            ),
        ) {
            androidx.compose.material3.Icon(painterResource(drawable), stringResource(label))
        }
        return
    }
    val colors = streamSidebarCardColors(active)
    IconButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        backgroundColor = if (active) colors.color else Color.Transparent,
        cornerRadius = 0.dp,
    ) {
        Icon(
            rememberSymbolPainter(icon), stringResource(label),
            modifier = Modifier.size(22.dp),
            tint = if (enabled) colors.contentColor else MiuixTheme.colorScheme.disabledOnSurface,
        )
    }
}
