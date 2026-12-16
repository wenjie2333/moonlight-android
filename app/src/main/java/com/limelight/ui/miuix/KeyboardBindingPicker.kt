package com.limelight.ui.miuix

import com.limelight.ui.expressive.LocalExpressive
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton

import com.limelight.ui.components.AppSetting
import com.limelight.ui.components.DialogButtons

import android.view.KeyEvent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.limelight.R
import com.limelight.binding.input.virtual_keyboard.MaxKeysPerBinding
import com.limelight.binding.input.virtual_keyboard.VirtualMouseBinding
import com.limelight.binding.input.virtual_keyboard.keyboardCodeName
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun KeyboardBindingPreference(title: Int, codes: List<Int>, onChange: (List<Int>) -> Unit) =
    KeyboardBindingPreference(stringResource(title), codes, onChange = onChange)

@Composable
internal fun KeyboardBindingPreference(
    title: String,
    codes: List<Int>,
    hint: String? = null,
    onChange: (List<Int>) -> Unit,
) {
    var show by remember { mutableStateOf(false) }
    AppSetting(title = title, summary = bindingText(codes).ifEmpty { null }, onClick = { show = true })
    if (show) {
        KeyboardBindingDialog(title, codes, hint, onDismiss = { show = false }) {
            show = false
            onChange(it)
        }
    }
}

@Composable
internal fun KeyboardBindingDialog(
    title: String,
    codes: List<Int>,
    hint: String?,
    onDismiss: () -> Unit,
    keyboardOnly: Boolean = false,
    onConfirm: (List<Int>) -> Unit,
) {
    var selected by remember(codes) { mutableStateOf(codes) }
    var tab by remember { mutableIntStateOf(if (codes.isNotEmpty() && codes.all { it < 0 }) 2 else 0) }
    val atLimit = selected.size >= MaxKeysPerBinding
    val toggle: (Int) -> Unit = { code ->
        selected = when {
            code in selected -> selected - code
            atLimit -> selected
            // A chord should press modifiers before sending the other inputs.
            else -> (selected + code).sortedBy { !KeyEvent.isModifierKey(it) }
        }
    }
    BindingDialogFrame(onDismiss) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (LocalExpressive.current) androidx.compose.material3.Text(title, style = MaterialTheme.typography.titleMedium)
                else Text(title, style = MiuixTheme.textStyles.title4, maxLines = 1)
                val summary = if (atLimit) stringResource(R.string.miuix_keys_binding_limit, MaxKeysPerBinding)
                        else bindingText(selected).ifEmpty { hint ?: stringResource(R.string.miuix_keys_no_selection) }
                if (LocalExpressive.current) androidx.compose.material3.Text(
                    summary, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                ) else Text(
                    text = summary,
                    modifier = Modifier.weight(1f),
                    style = MiuixTheme.textStyles.footnote1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (LocalExpressive.current) androidx.compose.material3.TextButton(
                    onClick = { selected = emptyList() }, enabled = selected.isNotEmpty(),
                ) { androidx.compose.material3.Text(stringResource(R.string.miuix_keys_clear_binding)) }
                else TextButton(
                    text = stringResource(R.string.miuix_keys_clear_binding),
                    onClick = { selected = emptyList() },
                    enabled = selected.isNotEmpty(),
                    minHeight = 32.dp,
                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    textStyle = MiuixTheme.textStyles.footnote1,
                )
            }
            if (LocalExpressive.current) {
                androidx.compose.material3.SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    listOf(R.string.miuix_keys_keyboard_main, R.string.miuix_keys_keyboard_extra,
                        R.string.miuix_keys_mouse).take(if (keyboardOnly) 2 else 3).forEachIndexed { index, name ->
                        SegmentedButton(
                            selected = tab == index, onClick = { tab = index },
                            shape = androidx.compose.material3.SegmentedButtonDefaults.itemShape(index, if (keyboardOnly) 2 else 3),
                        ) { androidx.compose.material3.Text(stringResource(name)) }
                    }
                }
            } else KeyboardTabs(
                tabs = listOfNotNull(
                    stringResource(R.string.miuix_keys_keyboard_main),
                    stringResource(R.string.miuix_keys_keyboard_extra),
                    if (!keyboardOnly) stringResource(R.string.miuix_keys_mouse) else null,
                ),
                selectedIndex = tab,
                onSelect = { tab = it },
            )
            key(tab) {
                BoxWithConstraints(
                    Modifier.fillMaxWidth().weight(1f, fill = false).height(224.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (tab == 2) {
                        val mouseKeys = VirtualMouseBinding.entries.map { PickerKey(it.code, stringResource(it.label)) }
                        Column(
                            Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            KeyPickerRow(mouseKeys.take(3), selected, atLimit, toggle, keyHeight = 46.dp)
                            KeyPickerRow(mouseKeys.drop(3), selected, atLimit, toggle, keyHeight = 46.dp)
                        }
                    } else {
                        val boardWidth = maxOf(560.dp, maxWidth)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column(
                                Modifier.horizontalScroll(rememberScrollState()).width(boardWidth)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val rows = if (tab == 0) mainKeyboardRows else extraKeyboardRows
                                val height = if (LocalExpressive.current)
                                    ((this@BoxWithConstraints.maxHeight - 4.dp * (rows.size - 1)) / rows.size).coerceIn(28.dp, 34.dp)
                                else 34.dp
                                rows.forEach { KeyPickerRow(it, selected, atLimit, toggle, height) }
                            }
                        }
                    }
                }
            }
            DialogButtons(
                positive = stringResource(android.R.string.ok),
                onPositive = { onConfirm(selected) },
                negative = stringResource(android.R.string.cancel),
                onNegative = onDismiss,
            )
        }
    }
}

@Composable
private fun BindingDialogFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    if (LocalExpressive.current) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = onDismiss,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            androidx.compose.material3.Surface(
                modifier = Modifier.padding(12.dp).widthIn(max = 880.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { content() }
            }
        }
    } else OverlayDialog(
        show = true, onDismissRequest = onDismiss, maxWidth = 880.dp,
        insideMargin = DpSize(16.dp, 12.dp),
    ) { content() }
}

@Composable
private fun KeyPickerRow(
    keys: List<PickerKey>,
    selected: List<Int>,
    atLimit: Boolean,
    toggle: (Int) -> Unit,
    keyHeight: Dp = 34.dp,
) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        keys.forEach { key ->
            val checked = key.code in selected
            if (LocalExpressive.current) {
                val scheme = MaterialTheme.colorScheme
                androidx.compose.material3.Surface(
                    checked = checked, onCheckedChange = { toggle(key.code) },
                    enabled = !atLimit || checked, modifier = Modifier.weight(key.width).fillMaxSize(),
                    shape = MaterialTheme.shapes.small,
                    color = if (checked) scheme.primaryContainer else scheme.surfaceContainerHighest,
                    contentColor = if (checked) scheme.onPrimaryContainer else scheme.onSurface,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Text(key.label, style = MaterialTheme.typography.labelSmall,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else Card(
                Modifier.weight(key.width).fillMaxSize(),
                cornerRadius = 8.dp,
                colors = CardDefaults.defaultColors(
                    color = if (checked) colors.primaryContainer else colors.secondaryVariant,
                    contentColor = if (checked) colors.onPrimaryContainer else colors.onSecondaryVariant,
                ),
            ) {
                Box(
                    Modifier.fillMaxSize().toggleable(
                        value = checked,
                        enabled = !atLimit || checked,
                        role = Role.Checkbox,
                        onValueChange = { toggle(key.code) },
                    ).padding(horizontal = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(key.label, style = MiuixTheme.textStyles.footnote1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun bindingText(codes: List<Int>): String {
    val resources = LocalResources.current
    return codes.joinToString(" + ") { code ->
        VirtualMouseBinding.fromCode(code)?.let { resources.getString(it.label) }
            ?: if (code in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9) {
                "Num ${code - KeyEvent.KEYCODE_NUMPAD_0}"
            } else {
                keyboardLabels[code] ?: keyboardCodeName(code)
            }
    }
}

internal data class PickerKey(val code: Int, val label: String, val width: Float = 1f)

private fun letters(row: String) = row.map { PickerKey(KeyEvent.KEYCODE_A + (it - 'A'), it.toString()) }

internal val mainKeyboardRows = listOf(
    listOf(PickerKey(KeyEvent.KEYCODE_ESCAPE, "Esc", 1.3f)) +
        (1..12).map { PickerKey(KeyEvent.KEYCODE_F1 + it - 1, "F$it") },
    listOf(PickerKey(KeyEvent.KEYCODE_GRAVE, "`")) +
        "1234567890".map { PickerKey(KeyEvent.KEYCODE_0 + it.digitToInt(), it.toString()) } +
        listOf(
            PickerKey(KeyEvent.KEYCODE_MINUS, "-"),
            PickerKey(KeyEvent.KEYCODE_EQUALS, "="),
            PickerKey(KeyEvent.KEYCODE_DEL, "⌫", 1.6f),
        ),
    listOf(PickerKey(KeyEvent.KEYCODE_TAB, "Tab", 1.4f)) + letters("QWERTYUIOP") + listOf(
        PickerKey(KeyEvent.KEYCODE_LEFT_BRACKET, "["),
        PickerKey(KeyEvent.KEYCODE_RIGHT_BRACKET, "]"),
        PickerKey(KeyEvent.KEYCODE_BACKSLASH, "\\", 1.3f),
    ),
    listOf(PickerKey(KeyEvent.KEYCODE_CAPS_LOCK, "Caps", 1.7f)) + letters("ASDFGHJKL") + listOf(
        PickerKey(KeyEvent.KEYCODE_SEMICOLON, ";"),
        PickerKey(KeyEvent.KEYCODE_APOSTROPHE, "'"),
        PickerKey(KeyEvent.KEYCODE_ENTER, "Enter", 2f),
    ),
    listOf(PickerKey(KeyEvent.KEYCODE_SHIFT_LEFT, "L Shift", 2.2f)) + letters("ZXCVBNM") + listOf(
        PickerKey(KeyEvent.KEYCODE_COMMA, ","),
        PickerKey(KeyEvent.KEYCODE_PERIOD, "."),
        PickerKey(KeyEvent.KEYCODE_SLASH, "/"),
        PickerKey(KeyEvent.KEYCODE_SHIFT_RIGHT, "R Shift", 2.4f),
    ),
    listOf(
        PickerKey(KeyEvent.KEYCODE_CTRL_LEFT, "L Ctrl", 1.4f),
        PickerKey(KeyEvent.KEYCODE_META_LEFT, "L Win", 1.4f),
        PickerKey(KeyEvent.KEYCODE_ALT_LEFT, "L Alt", 1.4f),
        PickerKey(KeyEvent.KEYCODE_SPACE, "Space", 5f),
        PickerKey(KeyEvent.KEYCODE_ALT_RIGHT, "R Alt", 1.4f),
        PickerKey(KeyEvent.KEYCODE_META_RIGHT, "R Win", 1.4f),
        PickerKey(KeyEvent.KEYCODE_MENU, "Menu", 1.4f),
        PickerKey(KeyEvent.KEYCODE_CTRL_RIGHT, "R Ctrl", 1.4f),
    ),
)

internal val extraKeyboardRows = listOf(
    (13..24).map { PickerKey(KeyEvent.KEYCODE_F13 + it - 13, "F$it") },
    listOf(
        PickerKey(KeyEvent.KEYCODE_SYSRQ, "PrtSc"),
        PickerKey(KeyEvent.KEYCODE_SCROLL_LOCK, "Scroll Lock"),
        PickerKey(KeyEvent.KEYCODE_BREAK, "Pause"),
        PickerKey(KeyEvent.KEYCODE_NUM_LOCK, "Num Lock"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_DIVIDE, "Num /"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_MULTIPLY, "Num *"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_SUBTRACT, "Num -"),
    ),
    listOf(
        PickerKey(KeyEvent.KEYCODE_INSERT, "Insert"),
        PickerKey(KeyEvent.KEYCODE_MOVE_HOME, "Home"),
        PickerKey(KeyEvent.KEYCODE_PAGE_UP, "PgUp"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_7, "7"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_8, "8"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_9, "9"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_ADD, "Num +"),
    ),
    listOf(
        PickerKey(KeyEvent.KEYCODE_FORWARD_DEL, "Delete"),
        PickerKey(KeyEvent.KEYCODE_MOVE_END, "End"),
        PickerKey(KeyEvent.KEYCODE_PAGE_DOWN, "PgDn"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_4, "4"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_5, "5"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_6, "6"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_DOT, "Num ."),
    ),
    listOf(
        PickerKey(KeyEvent.KEYCODE_DPAD_LEFT, "←"),
        PickerKey(KeyEvent.KEYCODE_DPAD_UP, "↑"),
        PickerKey(KeyEvent.KEYCODE_DPAD_DOWN, "↓"),
        PickerKey(KeyEvent.KEYCODE_DPAD_RIGHT, "→"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_1, "1"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_2, "2"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_3, "3"),
    ),
    listOf(
        PickerKey(KeyEvent.KEYCODE_CLEAR, "Clear"),
        PickerKey(KeyEvent.KEYCODE_PRINT, "Print"),
        PickerKey(KeyEvent.KEYCODE_SCREENSHOT, "Screenshot"),
        PickerKey(KeyEvent.KEYCODE_PLUS, "+"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_0, "0", 3f),
    ),
)

internal fun comboLabel(codes: List<Int>) = codes.joinToString(" + ") { code ->
    keyboardLabels[code]?.removePrefix("L ") ?: keyboardCodeName(code)
}

private val keyboardLabels = (mainKeyboardRows + extraKeyboardRows).flatten().associate { it.code to it.label }
