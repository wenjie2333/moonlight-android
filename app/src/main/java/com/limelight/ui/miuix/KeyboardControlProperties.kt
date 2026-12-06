package com.limelight.ui.miuix

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.limelight.R
import com.limelight.binding.input.virtual_keyboard.KeyboardLayer
import com.limelight.binding.input.virtual_keyboard.KeyShape
import com.limelight.binding.input.virtual_keyboard.KeyTrigger
import com.limelight.binding.input.virtual_keyboard.LayerAction
import com.limelight.binding.input.virtual_keyboard.LayerBinding
import com.limelight.binding.input.virtual_keyboard.SizeReference
import com.limelight.binding.input.virtual_keyboard.StickDiagonal
import com.limelight.binding.input.virtual_keyboard.VirtualKey
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

@Composable
internal fun KeyboardControlProperties(
    key: VirtualKey,
    layers: List<KeyboardLayer>,
    onChange: (VirtualKey) -> Unit,
    onDelete: () -> Unit,
    onMove: (String) -> Unit,
) {
    val size = key.size
    val style = key.style
    val stick = key.stick
    val owningLayer = layers.indexOfFirst { layer -> layer.keys.any { it.id == key.id } }
    Card(colors = streamSidebarCardColors()) {
        if (stick == null) {
            KeyboardTextPreference(R.string.miuix_keys_label, key.label, maxLength = 42, allowBlank = true) {
                onChange(key.copy(label = it))
            }
            KeyboardBindingPreference(R.string.miuix_keys_binding, key.keys) { onChange(key.copy(keys = it)) }
            GlassDropdownPreference(
                backdrop = LocalPageBackdrop.current,
                title = stringResource(R.string.miuix_keys_trigger),
                summary = if (key.trigger == KeyTrigger.Swipe) stringResource(R.string.miuix_keys_swipe_hint) else null,
                items = stringArrayResource(R.array.miuix_keys_trigger).toList(),
                selectedIndex = key.trigger.ordinal,
                onSelectedIndexChange = { onChange(key.copy(trigger = KeyTrigger.entries[it])) },
            )
        } else {
            KeyboardChoice(R.string.miuix_keys_trigger, R.array.miuix_keys_stick_trigger, stick.trigger) {
                onChange(key.copy(stick = stick.copy(trigger = it)))
            }
            KeyboardBindingPreference(R.string.miuix_keys_up, stick.up) { onChange(key.copy(stick = stick.copy(up = it))) }
            KeyboardBindingPreference(R.string.miuix_keys_down, stick.down) { onChange(key.copy(stick = stick.copy(down = it))) }
            KeyboardBindingPreference(R.string.miuix_keys_left, stick.left) { onChange(key.copy(stick = stick.copy(left = it))) }
            KeyboardBindingPreference(R.string.miuix_keys_right, stick.right) { onChange(key.copy(stick = stick.copy(right = it))) }
            KeyboardNumber(R.string.miuix_keys_dead_zone, 100 * stick.deadZone, 0f..90f, "%") {
                onChange(key.copy(stick = stick.copy(deadZone = it / 100)))
            }
            KeyboardNumber(R.string.miuix_keys_knob_size, 100 * stick.knobSize, 10f..90f, "%") {
                onChange(key.copy(stick = stick.copy(knobSize = it / 100)))
            }
            val knobRadius = when (stick.knobShape) {
                KeyShape.Rectangle -> 0f
                KeyShape.Oval -> 50f
                KeyShape.Rounded -> stick.knobRadiusPercent ?: 16f
            }
            KeyboardNumber(R.string.miuix_keys_knob_radius, knobRadius, 0f..50f, "%") {
                onChange(key.copy(stick = stick.copy(knobShape = KeyShape.Rounded, knobRadiusPercent = it)))
            }
            KeyboardEditorOptions(R.string.miuix_keys_diagonals) {
                val titles = stringArrayResource(R.array.miuix_keys_diagonal_names)
                StickDiagonal.entries.forEachIndexed { index, direction ->
                    KeyboardBindingPreference(titles[index], stick.diagonals[direction].orEmpty(),
                        stringResource(R.string.miuix_keys_diagonal_hint)) { codes ->
                        val next = if (codes.isEmpty()) stick.diagonals - direction else stick.diagonals + (direction to codes)
                        onChange(key.copy(stick = stick.copy(diagonals = next)))
                    }
                }
            }
        }
        KeyboardChoice(R.string.miuix_keys_visibility, R.array.miuix_keys_visibility, key.visibility) {
            onChange(key.copy(visibility = it))
        }
        if (layers.size > 1) {
            GlassDropdownPreference(
                backdrop = LocalPageBackdrop.current,
                title = stringResource(R.string.miuix_keys_layer),
                items = layers.map { it.name },
                selectedIndex = owningLayer.coerceAtLeast(0),
                onSelectedIndexChange = { if (it != owningLayer) onMove(layers[it].id) },
            )
        }
        KeyboardDeletePreference(R.string.miuix_keys_delete_control, onDelete)
    }
    KeyboardEditorOptions(R.string.miuix_keys_position_and_size) {
        KeyboardExtent(R.string.miuix_keys_width, R.string.miuix_keys_width_unit, size.width, size.widthReference) { value, unit ->
            onChange(key.copy(size = size.copy(width = value, widthReference = unit)))
        }
        KeyboardExtent(R.string.miuix_keys_height, R.string.miuix_keys_height_unit, size.height, size.heightReference) { value, unit ->
            onChange(key.copy(size = size.copy(height = value, heightReference = unit)))
        }
        KeyboardNumber(R.string.miuix_keys_x, key.x * 100, 0f..100f, "%") { onChange(key.copy(x = it / 100)) }
        KeyboardNumber(R.string.miuix_keys_y, key.y * 100, 0f..100f, "%") { onChange(key.copy(y = it / 100)) }
    }
    KeyboardEditorOptions(R.string.miuix_keys_appearance) {
        val corners = when (style.shape) {
            KeyShape.Rounded -> style.corners
            KeyShape.Rectangle -> List(4) { 0f }
            KeyShape.Oval -> List(4) { 50f }
        }
        val relative = style.relativeCorners || style.shape == KeyShape.Oval
        SwitchPreference(title = stringResource(R.string.miuix_keys_relative_corners), checked = relative,
            onCheckedChange = {
                onChange(key.copy(style = style.copy(shape = KeyShape.Rounded, corners = corners, relativeCorners = it)))
            })
        val unit = if (relative) "%" else "dp"
        val titles = stringArrayResource(R.array.miuix_keys_corners)
        corners.forEachIndexed { index, radius ->
            KeyboardNumber(titles[index], radius, 0f..100f, unit) { value ->
                onChange(key.copy(style = style.copy(
                    shape = KeyShape.Rounded,
                    relativeCorners = relative,
                    corners = corners.toMutableList().apply { set(index, value) },
                )))
            }
        }
        KeyboardColor(R.string.miuix_keys_background, style.background) {
            onChange(key.copy(style = style.copy(background = it)))
        }
        KeyboardColor(if (stick == null) R.string.miuix_keys_pressed else R.string.miuix_keys_knob_color, style.pressed) {
            onChange(key.copy(style = style.copy(pressed = it)))
        }
        KeyboardColor(R.string.miuix_keys_border, style.border) { onChange(key.copy(style = style.copy(border = it))) }
        KeyboardNumber(R.string.miuix_keys_border_width, style.borderWidth, 0f..12f, "dp") {
            onChange(key.copy(style = style.copy(borderWidth = it)))
        }
        if (stick == null) {
            KeyboardChoice(R.string.miuix_keys_alignment, R.array.miuix_keys_alignment, style.alignment) {
                onChange(key.copy(style = style.copy(alignment = it)))
            }
            KeyboardNumber(R.string.miuix_keys_text_size, style.textSize, 5f..40f, "dp") {
                onChange(key.copy(style = style.copy(textSize = it)))
            }
            KeyboardColor(R.string.miuix_keys_text_color, style.text) { onChange(key.copy(style = style.copy(text = it))) }
            SwitchPreference(title = stringResource(R.string.miuix_keys_bold), checked = style.bold,
                onCheckedChange = { onChange(key.copy(style = style.copy(bold = it))) })
        }
    }
    if (stick == null) KeyboardEditorOptions(R.string.miuix_keys_layer_actions) {
        val actions = stringArrayResource(R.array.miuix_keys_layer_actions).toList()
        layers.forEach { layer ->
            val current = key.layerBindings.firstOrNull { it.layerId == layer.id }
            GlassDropdownPreference(
                backdrop = LocalPageBackdrop.current,
                title = layer.name, items = actions, selectedIndex = (current?.action?.ordinal ?: -1) + 1,
                onSelectedIndexChange = { index ->
                    val remaining = key.layerBindings.filter { it.layerId != layer.id }
                    val binding = LayerAction.entries.getOrNull(index - 1)?.let { LayerBinding(layer.id, it) }
                    onChange(key.copy(layerBindings = remaining + listOfNotNull(binding)))
                })
        }
    }
}

@Composable
private fun KeyboardEditorOptions(title: Int, content: @Composable () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = streamSidebarCardColors(),
    ) {
        ArrowPreference(title = stringResource(title), onClick = { expanded = !expanded })
        if (expanded) content()
    }
}

@Composable
internal inline fun <reified T : Enum<T>> KeyboardChoice(
    title: Int, choices: Int, current: T, crossinline onPick: (T) -> Unit,
) {
    GlassDropdownPreference(
        backdrop = LocalPageBackdrop.current,
        title = stringResource(title), items = stringArrayResource(choices).toList(),
        selectedIndex = current.ordinal, onSelectedIndexChange = { onPick(enumValues<T>()[it]) },
    )
}

@Composable
internal fun KeyboardTextPreference(
    title: Int, value: String, maxLength: Int, allowBlank: Boolean = false, onChange: (String) -> Unit,
) = KeyboardTextPreference(stringResource(title), value, maxLength, allowBlank, onChange = onChange)

@Composable
internal fun KeyboardTextPreference(
    title: String, value: String, maxLength: Int, allowBlank: Boolean = false,
    inputLabel: String = title, confirmLabel: String = stringResource(android.R.string.ok),
    enabled: Boolean = true,
    onChange: (String) -> Unit,
) = KeyboardEditField(title, value, inputLabel = inputLabel, confirmLabel = confirmLabel,
    enabled = enabled,
    parse = { it.trim().takeIf { result -> result.length <= maxLength && (allowBlank || result.isNotEmpty()) } },
    onChange = onChange)

@Composable
internal fun KeyboardDeletePreference(title: Int, onDelete: () -> Unit) {
    var show by remember { mutableStateOf(false) }
    val label = stringResource(title)
    ArrowPreference(title = label, onClick = { show = true })
    if (show) OverlayDialog(show = true, title = label, onDismissRequest = { show = false }) {
        DialogButtons(stringResource(R.string.miuix_keys_delete), { show = false; onDelete() },
            stringResource(android.R.string.cancel), { show = false })
    }
}

@Composable
private fun KeyboardExtent(
    title: Int, unit: Int, value: Float, reference: SizeReference, onChange: (Float, SizeReference) -> Unit,
) {
    val dp = reference == SizeReference.Dp
    KeyboardChoice(unit, R.array.miuix_keys_size_units, reference) { next ->
        val defaultExtent = when {
            next == SizeReference.Dp -> 52f
            dp -> .12f
            else -> value
        }
        onChange(defaultExtent, next)
    }
    KeyboardNumber(title, if (dp) value else value * 100, if (dp) 5f..600f else 1f..100f, if (dp) "dp" else "%") {
        onChange(if (dp) it else it / 100, reference)
    }
}

@Composable
private fun KeyboardColor(title: Int, color: Int, onChange: (Int) -> Unit) {
    KeyboardEditField(stringResource(title), String.format(Locale.ROOT, "#%08X", color),
        hint = stringResource(R.string.miuix_keys_color_hint), parse = {
            val hex = it.trim().removePrefix("#")
            hex.takeIf { value -> value.length == 6 || value.length == 8 }?.toLongOrNull(16)?.toInt()
                ?.let { colorValue -> if (hex.length == 6) colorValue or 0xFF000000.toInt() else colorValue }
        }, onChange = onChange)
}

@Composable
private fun KeyboardNumber(title: Int, value: Float, range: ClosedFloatingPointRange<Float>, unit: String,
    onChange: (Float) -> Unit) = KeyboardNumber(stringResource(title), value, range, unit, onChange)

@Composable
private fun KeyboardNumber(title: String, value: Float, range: ClosedFloatingPointRange<Float>, unit: String,
    onChange: (Float) -> Unit) {
    val formatted = String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')
    KeyboardEditField(title, formatted, valueLabel = "$formatted $unit", keyboardType = KeyboardType.Decimal,
        parse = { it.trim().replace(',', '.').toFloatOrNull()?.takeIf(range::contains) }, onChange = onChange)
}

@Composable
private fun <T : Any> KeyboardEditField(
    title: String, value: String, valueLabel: String = value, hint: String? = null,
    inputLabel: String = title, confirmLabel: String = stringResource(android.R.string.ok),
    keyboardType: KeyboardType = KeyboardType.Text, enabled: Boolean = true, parse: (String) -> T?, onChange: (T) -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    ArrowPreference(title = title, summary = valueLabel.ifBlank { null }, enabled = enabled, onClick = { show = true })
    if (show) {
        val input = rememberTextFieldState(value)
        val parsed = parse(input.text.toString())
        val keyboard = LocalSoftwareKeyboardController.current
        val submit = {
            val result = parse(input.text.toString())
            if (result != null) {
                keyboard?.hide()
                show = false
                onChange(result)
            }
        }
        OverlayDialog(show = true, title = title, onDismissRequest = { show = false }) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextField(input, modifier = Modifier.fillMaxWidth(), label = inputLabel,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
                    onKeyboardAction = { submit() })
                if (hint != null) Text(hint, style = MiuixTheme.textStyles.body2)
                DialogButtons(confirmLabel, submit, stringResource(android.R.string.cancel),
                    onNegative = { keyboard?.hide(); show = false }, enabled = parsed != null)
            }
        }
    }
}
