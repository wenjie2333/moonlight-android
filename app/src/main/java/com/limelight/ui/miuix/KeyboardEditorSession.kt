package com.limelight.ui.miuix
import com.limelight.ui.expressive.GroupItem

import com.limelight.ui.expressive.LocalExpressive
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.selection.toggleable

import com.limelight.ui.components.AppButton
import com.limelight.ui.components.AppCard
import com.limelight.ui.components.AppChoice
import com.limelight.ui.components.AppDialog
import com.limelight.ui.components.AppSetting
import com.limelight.ui.components.AppSwitch
import com.limelight.ui.components.DialogButtons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.limelight.R
import com.limelight.binding.input.virtual_keyboard.KeyboardLayer
import com.limelight.binding.input.virtual_keyboard.KeyboardLayout
import com.limelight.binding.input.virtual_keyboard.KeyShape
import com.limelight.binding.input.virtual_keyboard.KeySize
import com.limelight.binding.input.virtual_keyboard.KeyStick
import com.limelight.binding.input.virtual_keyboard.KeyStyle
import com.limelight.binding.input.virtual_keyboard.MaxKeyboardControls
import com.limelight.binding.input.virtual_keyboard.MaxKeyboardLayers
import com.limelight.binding.input.virtual_keyboard.VirtualKey
import com.limelight.binding.input.virtual_keyboard.VirtualKeyboardOverlay
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.CheckboxLocation
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EditorActionRow(miuixModifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val expressive = LocalExpressive.current
    Row(
        modifier = if (expressive) Modifier.fillMaxWidth() else miuixModifier,
        horizontalArrangement = Arrangement.spacedBy(if (expressive) ButtonGroupDefaults.ConnectedSpaceBetween else 8.dp),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EditorActionButton(text: String, leading: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    if (LocalExpressive.current) {
        androidx.compose.material3.FilledTonalButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = if (leading) ButtonGroupDefaults.connectedLeadingButtonShape
                else ButtonGroupDefaults.connectedTrailingButtonShape,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) { androidx.compose.material3.Text(text) }
    } else {
        AppButton(text = text, onClick = onClick, modifier = modifier, enabled = enabled)
    }
}

internal class KeyboardEditorSession(
    private val readLayout: () -> KeyboardLayout,
    private val writeLayout: (KeyboardLayout) -> Unit,
) {
    private val layout get() = readLayout()
    var layerId by mutableStateOf("")
        private set
    var keyId by mutableStateOf<String?>(null)
        private set
    var panel by mutableStateOf<KeyboardEditorPanel?>(null)
    private var snap by mutableStateOf(true)
    private var guides by mutableStateOf(true)

    private fun changeLayout(next: KeyboardLayout) = writeLayout(next)

    @Composable
    fun Content(
        liveKeys: VirtualKeyboardOverlay? = null,
        modal: @Composable () -> Unit = {},
        onSave: () -> Unit,
    ) {
        val current = layout
        val layer = current.layers.first { it.id == layerId }
        val key = layer.keys.firstOrNull { it.id == keyId }
        var hidden by remember(current.id) { mutableStateOf(emptySet<String>()) }
        var focused by remember(current.id) { mutableStateOf(false) }
        val visible = current.layers.map { it.id }.filter { it !in hidden && (!focused || it == layer.id) }.toSet()
        KeyboardFullscreenEditor(
            editorLayers = visible,
            layout = current,
            layer = layer,
            selected = key,
            panel = panel,
            snap = snap,
            guides = guides,
            onSelect = ::selectLayer,
            onEdit = ::editControl,
            onPanel = { panel = it },
            onSave = onSave,
            liveKeys = liveKeys,
            modal = modal,
        ) { displayedPanel ->
            if (displayedPanel == KeyboardEditorPanel.Control && key != null) {
                KeyboardControlProperties(
                    key, current.layers, onChange = ::editControl,
                    onDelete = {
                        changeLayer { it.copy(keys = it.keys.filterNot { control -> control.id == key.id }) }
                        keyId = null
                        panel = null
                    },
                    onMove = { target ->
                        changeLayout(layout.editLayer(layerId) { it.copy(keys = it.keys.filterNot { control -> control.id == key.id }) }
                            .editLayer(target) { it.copy(keys = it.keys + key) })
                        selectLayer(target, key.id)
                    },
                )
            } else if (displayedPanel == KeyboardEditorPanel.Manager) {
                LayerManager(
                    layers = current.layers, selected = layerId, hidden = hidden, focused = focused,
                    onFocus = { focused = !focused }, onBack = ::backPanel,
                    onHide = { id -> hidden = if (id in hidden) hidden - id else hidden + id },
                    onSelect = { selectLayer(it) },
                    onAttributes = { selectLayer(it); panel = KeyboardEditorPanel.Attributes },
                    onMove = ::moveLayer,
                    onCreate = { name ->
                        val next = KeyboardLayer(name = name)
                        changeLayout(layout.copy(layers = layout.layers + next))
                        selectLayer(next.id)
                    },
                )
            } else if (displayedPanel == KeyboardEditorPanel.Attributes) {
                LayerAttributes(current, layer)
            } else if (displayedPanel == KeyboardEditorPanel.Layers) {
                LayersAndControls(current, layer, key)
                AppCard(sidebar = true) {
                    GroupItem(0, 2) {
                        AppSwitch(title = stringResource(R.string.miuix_keys_snap), checked = snap,
                            onCheckedChange = { snap = it })
                    }
                    GroupItem(1, 2) {
                        AppSwitch(title = stringResource(R.string.miuix_keys_guides), checked = guides,
                            onCheckedChange = { guides = it })
                    }
                }
            }
        }
    }

    @Composable
    private fun LayersAndControls(current: KeyboardLayout, layer: KeyboardLayer, key: VirtualKey?) {
        AppCard(sidebar = true) {
            val canAdd = current.layers.sumOf { it.keys.size } < MaxKeyboardControls
            val newKeyLabel = stringResource(R.string.miuix_keys_button)
            EditorActionRow(Modifier.padding(12.dp)) {
                EditorActionButton(stringResource(R.string.miuix_keys_add_button), leading = true, enabled = canAdd,
                    modifier = Modifier.weight(1f), onClick = {
                        addControl(VirtualKey(label = newKeyLabel, style = KeyStyle(borderWidth = 0f)))
                    })
                EditorActionButton(stringResource(R.string.miuix_keys_add_stick), leading = false, enabled = canAdd,
                    modifier = Modifier.weight(1f), onClick = {
                        addControl(VirtualKey(size = KeySize(128f, 128f),
                            style = KeyStyle(shape = KeyShape.Oval), stick = KeyStick()))
                    })
            }
            if (layer.keys.isNotEmpty()) {
                val options = listOf(stringResource(R.string.miuix_keys_no_selection)) +
                    layer.keys.map { it.controlTitle() }
                AppChoice(
                    title = stringResource(R.string.miuix_keys_selected_control),
                    items = options,
                    selectedIndex = layer.keys.indexOf(key) + 1,
                    onSelectedIndexChange = { selectLayer(layer.id, layer.keys.getOrNull(it - 1)?.id) },
                )
            }
        }
        AppCard(sidebar = true) {
            AppSetting(title = stringResource(R.string.editor_layers), summary = layer.name) {
                panel = KeyboardEditorPanel.Manager
            }
        }
    }

    @Composable
    private fun LayerAttributes(current: KeyboardLayout, layer: KeyboardLayer) {
        AppCard(sidebar = true) {
            GroupItem(0, 3) {
                KeyboardTextPreference(R.string.miuix_keys_name, layer.name, maxLength = 64) { name ->
                    changeLayer { it.copy(name = name) }
                }
            }
            GroupItem(1, 3) {
                AppSwitch(title = stringResource(R.string.miuix_keys_layer_visible), checked = layer.visible,
                    onCheckedChange = { value -> changeLayer { it.copy(visible = value) } })
                KeyboardChoice(R.string.miuix_keys_visibility, R.array.miuix_keys_visibility, layer.visibility) { value ->
                    changeLayer { it.copy(visibility = value) }
                }
                AppSwitch(title = stringResource(R.string.miuix_keys_hide_mouse), checked = layer.hideWithMouse,
                    onCheckedChange = { value -> changeLayer { it.copy(hideWithMouse = value) } })
            }
            GroupItem(2, 3) {
                AppSwitch(title = stringResource(R.string.miuix_keys_hide_gamepad), checked = layer.hideWithGamepad,
                    onCheckedChange = { value -> changeLayer { it.copy(hideWithGamepad = value) } })
            }
        }
        if (current.layers.size > 1) AppCard(sidebar = true) {
            DeleteLayerPreference(current.layers)
        }
    }

    fun backPanel() {
        panel = when (panel) {
            KeyboardEditorPanel.Attributes -> KeyboardEditorPanel.Manager
            KeyboardEditorPanel.Manager -> KeyboardEditorPanel.Layers
            else -> null
        }
    }

    @Composable
    private fun DeleteLayerPreference(layers: List<KeyboardLayer>) {
        var show by remember { mutableStateOf(false) }
        val title = stringResource(R.string.miuix_keys_delete_layer)
        AppSetting(title = title, onClick = { show = true })
        if (show) {
            var selectedIds by remember { mutableStateOf(setOf(layerId)) }
            val selectionSize = layers.count { it.id in selectedIds }
            val allSelected = selectionSize == layers.size
            AppDialog(show = true, title = title, onDismissRequest = { show = false }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (LocalExpressive.current) {
                        Column(Modifier.heightIn(max = LocalWindowInfo.current.containerDpSize.height * .42f)
                            .verticalScroll(rememberScrollState())) {
                            layers.forEach { layer ->
                                val checked = layer.id in selectedIds
                                androidx.compose.material3.ListItem(
                                    headlineContent = { androidx.compose.material3.Text(layer.name) },
                                    trailingContent = { androidx.compose.material3.Checkbox(checked, null) },
                                    modifier = Modifier.toggleable(checked, role = androidx.compose.ui.semantics.Role.Checkbox) {
                                        selectedIds = if (it) selectedIds + layer.id else selectedIds - layer.id
                                    },
                                    colors = androidx.compose.material3.ListItemDefaults.colors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                                )
                            }
                        }
                    } else Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.defaultColors(
                            color = MiuixTheme.colorScheme.secondaryVariant,
                            contentColor = MiuixTheme.colorScheme.onSecondaryVariant,
                        ),
                    ) {
                        Column(
                            Modifier.heightIn(max = LocalWindowInfo.current.containerDpSize.height * .42f)
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 4.dp),
                        ) {
                            layers.forEach { layer ->
                                CheckboxPreference(
                                    title = layer.name,
                                    checked = layer.id in selectedIds,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) selectedIds + layer.id else selectedIds - layer.id
                                    },
                                    checkboxLocation = CheckboxLocation.End,
                                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                    if (allSelected) {
                        if (LocalExpressive.current) MenuHint(stringResource(R.string.miuix_keys_keep_one_layer))
                        else Text(
                            stringResource(R.string.miuix_keys_keep_one_layer),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    DialogButtons(
                        positive = if (selectionSize == 0) stringResource(R.string.miuix_keys_delete)
                            else pluralStringResource(R.plurals.miuix_keys_delete_selected_layers, selectionSize, selectionSize),
                        onPositive = {
                            show = false
                            deleteLayers(selectedIds)
                            panel = KeyboardEditorPanel.Manager
                        },
                        negative = stringResource(android.R.string.cancel),
                        onNegative = { show = false },
                        enabled = selectionSize > 0 && !allSelected,
                    )
                }
            }
        }
    }

    private fun deleteLayers(ids: Set<String>) {
        val current = layout
        val remaining = current.layers.filterNot { it.id in ids }
        if (remaining.isEmpty() || remaining.size == current.layers.size) return
        val updated = remaining.map { layer ->
            layer.copy(keys = layer.keys.map { control ->
                control.copy(layerBindings = control.layerBindings.filterNot { it.layerId in ids })
            })
        }
        changeLayout(current.copy(layers = updated))
        if (layerId in ids) selectLayer(updated.first().id)
    }

    private fun editControl(updated: VirtualKey) {
        changeLayout(layout.editKey(updated.id) { updated })
    }

    fun selectLayer(selected: String, key: String? = null) {
        layerId = selected
        keyId = key
        if (key == null && panel == KeyboardEditorPanel.Control) panel = null
    }

    private fun changeLayer(change: (KeyboardLayer) -> KeyboardLayer) =
        changeLayout(layout.editLayer(layerId, change))

    private fun moveLayer(from: Int, to: Int) {
        val ordered = layout.layers.toMutableList()
        ordered.add(to, ordered.removeAt(from))
        changeLayout(layout.copy(layers = ordered))
    }

    private fun addControl(key: VirtualKey) {
        changeLayer { it.copy(keys = it.keys + key) }
        keyId = key.id
        panel = KeyboardEditorPanel.Control
    }
}

@Composable
internal fun VirtualKey.controlTitle(): String = label.ifBlank {
    stringResource(if (stick != null) R.string.miuix_keys_stick else R.string.miuix_keys_button)
}
