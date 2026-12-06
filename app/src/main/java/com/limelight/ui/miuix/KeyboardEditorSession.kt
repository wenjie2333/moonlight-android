package com.limelight.ui.miuix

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
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.CheckboxLocation
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
        KeyboardFullscreenEditor(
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
            } else if (displayedPanel == KeyboardEditorPanel.Layers) {
                LayersAndControls(current, layer, key)
                Card(colors = streamSidebarCardColors()) {
                    SwitchPreference(title = stringResource(R.string.miuix_keys_snap), checked = snap,
                        onCheckedChange = { snap = it })
                    SwitchPreference(title = stringResource(R.string.miuix_keys_guides), checked = guides,
                        onCheckedChange = { guides = it })
                }
            }
        }
    }

    @Composable
    private fun LayersAndControls(current: KeyboardLayout, layer: KeyboardLayer, key: VirtualKey?) {
        Card(colors = streamSidebarCardColors()) {
            val canAdd = current.layers.sumOf { it.keys.size } < MaxKeyboardControls
            val newKeyLabel = stringResource(R.string.miuix_keys_button)
            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(stringResource(R.string.miuix_keys_add_button), enabled = canAdd,
                    modifier = Modifier.weight(1f), onClick = {
                        addControl(VirtualKey(label = newKeyLabel, style = KeyStyle(borderWidth = 0f)))
                    })
                TextButton(stringResource(R.string.miuix_keys_add_stick), enabled = canAdd,
                    modifier = Modifier.weight(1f), onClick = {
                        addControl(VirtualKey(size = KeySize(128f, 128f),
                            style = KeyStyle(shape = KeyShape.Oval), stick = KeyStick()))
                    })
            }
            if (layer.keys.isNotEmpty()) {
                val options = listOf(stringResource(R.string.miuix_keys_no_selection)) +
                    layer.keys.map { it.controlTitle() }
                GlassDropdownPreference(
                    backdrop = LocalPageBackdrop.current,
                    title = stringResource(R.string.miuix_keys_selected_control),
                    items = options,
                    selectedIndex = layer.keys.indexOf(key) + 1,
                    onSelectedIndexChange = { selectLayer(layer.id, layer.keys.getOrNull(it - 1)?.id) },
                )
            }
        }
        Card(colors = streamSidebarCardColors()) {
            GlassDropdownPreference(
                backdrop = LocalPageBackdrop.current,
                title = stringResource(R.string.miuix_keys_layer),
                items = current.layers.map { it.name },
                selectedIndex = current.layers.indexOf(layer),
                onSelectedIndexChange = { selectLayer(current.layers[it].id) },
            )
            KeyboardTextPreference(R.string.miuix_keys_name, layer.name, maxLength = 64) { name ->
                changeLayer { it.copy(name = name) }
            }
            SwitchPreference(title = stringResource(R.string.miuix_keys_layer_visible), checked = layer.visible,
                onCheckedChange = { value -> changeLayer { it.copy(visible = value) } })
            KeyboardChoice(R.string.miuix_keys_visibility, R.array.miuix_keys_visibility, layer.visibility) { value ->
                changeLayer { it.copy(visibility = value) }
            }
            SwitchPreference(title = stringResource(R.string.miuix_keys_hide_mouse), checked = layer.hideWithMouse,
                onCheckedChange = { value -> changeLayer { it.copy(hideWithMouse = value) } })
            SwitchPreference(title = stringResource(R.string.miuix_keys_hide_gamepad), checked = layer.hideWithGamepad,
                onCheckedChange = { value -> changeLayer { it.copy(hideWithGamepad = value) } })
            val index = current.layers.indexOf(layer)
            if (current.layers.size > 1) {
                Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(stringResource(R.string.miuix_keys_layer_backward), enabled = index > 0,
                        modifier = Modifier.weight(1f), onClick = { moveLayer(index, index - 1) })
                    TextButton(stringResource(R.string.miuix_keys_layer_forward), enabled = index < current.layers.lastIndex,
                        modifier = Modifier.weight(1f), onClick = { moveLayer(index, index + 1) })
                }
                DeleteLayerPreference(current.layers)
            }
            KeyboardTextPreference(
                title = stringResource(R.string.miuix_keys_add_layer),
                value = "",
                maxLength = 64,
                inputLabel = stringResource(R.string.miuix_keys_name),
                confirmLabel = stringResource(R.string.miuix_keys_create),
                enabled = current.layers.size < MaxKeyboardLayers,
            ) { name ->
                val newLayer = KeyboardLayer(name = name)
                changeLayout(layout.copy(layers = layout.layers + newLayer))
                selectLayer(newLayer.id)
            }
        }
    }

    @Composable
    private fun DeleteLayerPreference(layers: List<KeyboardLayer>) {
        var show by remember { mutableStateOf(false) }
        val title = stringResource(R.string.miuix_keys_delete_layer)
        ArrowPreference(title = title, onClick = { show = true })
        if (show) {
            var selectedIds by remember { mutableStateOf(emptySet<String>()) }
            val selectionSize = layers.count { it.id in selectedIds }
            val allSelected = selectionSize == layers.size
            OverlayDialog(show = true, title = title, onDismissRequest = { show = false }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Card(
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
                        Text(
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
