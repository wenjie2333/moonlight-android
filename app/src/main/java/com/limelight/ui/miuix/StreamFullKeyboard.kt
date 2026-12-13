package com.limelight.ui.miuix

import com.limelight.ui.components.AppSlider

import androidx.core.content.edit

import android.app.Activity
import android.view.KeyEvent
import android.view.WindowInsets.Type.systemBars
import android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.limelight.R
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

class StreamFullKeyboard(
    activity: Activity,
    sendKey: (Int, Boolean) -> Unit,
    onClosed: Runnable,
) {
    private val input = FullKeyboardInput(sendKey)
    private val dialog = MiuixPopups.show(
        activity = activity,
        onDismiss = {
            input.releaseAll()
            onClosed.run()
        },
        prepareWindow = { window ->
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            if (!activity.isInMultiWindowMode) {
                window.insetsController?.apply {
                    systemBarsBehavior = BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(systemBars())
                }
            }
        },
    ) { close ->
        val focused = LocalWindowInfo.current.isWindowFocused
        LaunchedEffect(focused) {
            if (!focused) input.releaseAll()
        }
        FullKeyboardPanel(input) {
            input.releaseAll()
            close()
        }
    }

    fun dismiss() {
        releaseKeys()
        dialog.dismiss()
    }

    fun releaseKeys() = input.releaseAll()
}

private class FullKeyboardInput(private val sendKey: (Int, Boolean) -> Unit) {
    private val keys = mutableStateListOf<Int>()
    private val modifiers = mutableStateListOf<Int>()

    val shift: Boolean get() = KeyEvent.KEYCODE_SHIFT_LEFT in modifiers || KeyEvent.KEYCODE_SHIFT_RIGHT in modifiers

    fun isPressed(code: Int) = code in keys || code in modifiers

    fun toggleModifier(code: Int) {
        if (modifiers.remove(code)) {
            sendKey(code, false)
        } else {
            modifiers.add(code)
            sendKey(code, true)
        }
    }

    fun press(code: Int) {
        if (code in keys) return
        keys.add(code)
        sendKey(code, true)
    }

    fun release(code: Int) {
        if (!keys.remove(code)) return
        sendKey(code, false)
        if (keys.isEmpty()) releaseModifiers()
    }

    fun releaseAll() {
        for (code in keys.asReversed()) sendKey(code, false)
        keys.clear()
        releaseModifiers()
    }

    private fun releaseModifiers() {
        for (code in modifiers.asReversed()) sendKey(code, false)
        modifiers.clear()
    }
}

private val navigationRows = listOf(
    extraKeyboardRows[2].dropLast(1),
    extraKeyboardRows[3].dropLast(1),
    listOf(
        null,
        PickerKey(KeyEvent.KEYCODE_DPAD_UP, "↑"),
        null,
        PickerKey(KeyEvent.KEYCODE_NUMPAD_1, "1"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_2, "2"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_3, "3"),
    ),
    listOf(
        PickerKey(KeyEvent.KEYCODE_DPAD_LEFT, "←"),
        PickerKey(KeyEvent.KEYCODE_DPAD_DOWN, "↓"),
        PickerKey(KeyEvent.KEYCODE_DPAD_RIGHT, "→"),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_0, "0", 2f),
        PickerKey(KeyEvent.KEYCODE_NUMPAD_DOT, "Num ."),
    ),
)
private val navigationSideKeys = listOf(
    extraKeyboardRows[2].last(),
    PickerKey(KeyEvent.KEYCODE_NUMPAD_ENTER, "Num Enter"),
)

private val KeyboardKeySpacing = 3.dp
private const val KeyboardHeightKey = "stream_full_keyboard_height"
private const val KeyboardTransparencyKey = "stream_full_keyboard_transparency"
private const val DefaultKeyboardHeight = 156
private val KeyboardHeightRange = 120..216
private val KeyboardTransparencyRange = 0..60

@Composable
private fun FullKeyboardPanel(input: FullKeyboardInput, onClose: () -> Unit) {
    val preferences = rememberDefaultPreferences()
    var tab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var keyboardHeight by remember(preferences) {
        mutableIntStateOf(preferences.getInt(KeyboardHeightKey, DefaultKeyboardHeight).coerceIn(KeyboardHeightRange))
    }
    var transparency by remember(preferences) {
        mutableIntStateOf(preferences.getInt(KeyboardTransparencyKey, 0).coerceIn(KeyboardTransparencyRange))
    }
    val colors = MiuixTheme.colorScheme
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Spacer(Modifier.fillMaxSize().clickable(
            interactionSource = null, indication = null,
            onClickLabel = stringResource(R.string.miuix_back), onClick = onClose,
        ))
        Card(
            modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = 960.dp).fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .graphicsLayer { alpha = 1f - transparency / 100f }
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
            colors = CardDefaults.defaultColors(colors.surfaceContainer, colors.onSurfaceContainer),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                KeyboardTabs(
                    listOf(stringResource(R.string.miuix_keys_keyboard_main), stringResource(R.string.miuix_keys_keyboard_extra)),
                    selectedIndex = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        input.releaseAll()
                        showSettings = !showSettings
                    },
                    minWidth = 36.dp,
                    minHeight = 36.dp,
                    holdDownState = showSettings,
                ) {
                    Icon(rememberSymbolPainter(MiuixIcons.Symbol.Settings), stringResource(R.string.miuix_stream_keyboard_settings), Modifier.size(20.dp))
                }
                IconButton(onClick = onClose, minWidth = 36.dp, minHeight = 36.dp) {
                    Icon(rememberSymbolPainter(MiuixIcons.Symbol.Close1), stringResource(R.string.miuix_back), Modifier.size(20.dp))
                }
            }
            if (showSettings) {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    KeyboardAppearanceSlider(
                        label = stringResource(R.string.miuix_stream_keyboard_height, keyboardHeight),
                        value = keyboardHeight,
                        range = KeyboardHeightRange,
                        step = 4,
                        onChange = { keyboardHeight = it },
                        onFinished = { preferences.edit { putInt(KeyboardHeightKey, keyboardHeight) } },
                        modifier = Modifier.weight(1f),
                    )
                    KeyboardAppearanceSlider(
                        label = stringResource(R.string.miuix_stream_keyboard_transparency, transparency),
                        value = transparency,
                        range = KeyboardTransparencyRange,
                        step = 5,
                        onChange = { transparency = it },
                        onFinished = { preferences.edit { putInt(KeyboardTransparencyKey, transparency) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val keyboardArea = Modifier.fillMaxWidth().height(keyboardHeight.dp).padding(top = 3.dp)
                if (tab == 0) {
                    Column(keyboardArea, verticalArrangement = Arrangement.spacedBy(KeyboardKeySpacing)) {
                        mainKeyboardRows.forEach { row ->
                            KeyboardRow(row, input, Modifier.weight(1f))
                        }
                    }
                } else {
                    Column(keyboardArea) {
                        KeyboardRow(extraKeyboardRows[0], input, Modifier.weight(1f), grid = true)
                        KeyboardRow(extraKeyboardRows[1], input, Modifier.weight(1f), grid = true)
                        Row(Modifier.fillMaxWidth().weight(navigationRows.size.toFloat())) {
                            Column(Modifier.weight(6f)) {
                                navigationRows.forEach { row ->
                                    KeyboardRow(row, input, Modifier.weight(1f), grid = true)
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                navigationSideKeys.forEach { key ->
                                    FullKeyboardKey(
                                        key, input,
                                        Modifier.weight(1f).fillMaxWidth().padding(KeyboardKeySpacing / 2),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardRow(
    keys: List<PickerKey?>,
    input: FullKeyboardInput,
    modifier: Modifier,
    grid: Boolean = false,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(if (grid) 0.dp else KeyboardKeySpacing),
    ) {
        keys.forEach { key ->
            val cell = Modifier.weight(key?.width ?: 1f).fillMaxSize()
            if (key == null) {
                Spacer(cell)
            } else {
                // Padding inside each cell keeps spanning keys aligned with the grid.
                FullKeyboardKey(key, input, if (grid) cell.padding(KeyboardKeySpacing / 2) else cell)
            }
        }
    }
}

@Composable
private fun KeyboardAppearanceSlider(
    label: String,
    value: Int,
    range: IntRange,
    step: Int,
    onChange: (Int) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier) {
        Text(label, style = MiuixTheme.textStyles.footnote1, maxLines = 1, overflow = TextOverflow.Ellipsis)
        AppSlider(
            value = value.toFloat(),
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / step - 1,
            onValueChange = { onChange(it.roundToInt()) },
            onValueChangeFinished = onFinished,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        )
    }
}

@Composable
private fun FullKeyboardKey(key: PickerKey, input: FullKeyboardInput, modifier: Modifier) {
    val colors = MiuixTheme.colorScheme
    val pressed = input.isPressed(key.code)
    val isModifier = KeyEvent.isModifierKey(key.code) && key.code != KeyEvent.KEYCODE_NUM_LOCK
    val keyModifier = if (isModifier) {
        Modifier.toggleable(
            value = pressed, interactionSource = null, indication = null, role = Role.Checkbox,
            onValueChange = { input.toggleModifier(key.code) },
        )
    } else {
        Modifier.semantics {
            role = Role.Button
            onClick {
                input.press(key.code)
                input.release(key.code)
                true
            }
        }.pointerInput(key.code, input) {
            detectTapGestures(onPress = {
                input.press(key.code)
                try {
                    tryAwaitRelease()
                } finally {
                    input.release(key.code)
                }
            })
        }
    }
    Card(
        modifier,
        cornerRadius = 8.dp,
        colors = CardDefaults.defaultColors(
            color = if (pressed) colors.primaryContainer else colors.secondaryVariant,
            contentColor = if (pressed) colors.onPrimaryContainer else colors.onSecondaryVariant,
        ),
    ) {
        val symbol = key.label.singleOrNull()
        val shifted = if (input.shift && symbol != null && key.code !in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9) {
            shiftedKeyLabels[symbol]
        } else {
            null
        }
        Box(Modifier.fillMaxSize().then(keyModifier).padding(horizontal = 1.dp), contentAlignment = Alignment.Center) {
            Text(
                shifted?.toString() ?: key.label,
                style = MiuixTheme.textStyles.footnote1,
                autoSize = keyTextSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val keyTextSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 13.sp)
private val shiftedKeyLabels = "`1234567890-=[]\\;',./".zip("~!@#$%^&*()_+{}|:\"<>?").toMap()
