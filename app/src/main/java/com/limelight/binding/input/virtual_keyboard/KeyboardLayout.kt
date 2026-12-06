package com.limelight.binding.input.virtual_keyboard

import android.content.Context
import android.view.KeyEvent
import com.limelight.R
import com.limelight.nvstream.input.MouseButtonPacket
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal enum class KeyShape { Rounded, Rectangle, Oval }
internal enum class KeyAlignment { Left, Center, Right }
internal enum class KeyTrigger { Hold, Tap, Toggle, Swipe }
internal enum class StickTrigger { Drag, Touch }
internal enum class StickDiagonal { UpLeft, UpRight, DownLeft, DownRight }
internal enum class KeyVisibility { Always, TouchOnly, MouseOnly, GamepadOnly, CursorCaptured, CursorFree }
internal enum class LayerAction { Toggle, Show, Hide }

// Layouts reserve negative codes for mouse actions. Keyboard codes are Android KeyEvent values.
enum class VirtualMouseBinding(val code: Int, val label: Int, val button: Byte = 0, val scroll: Byte = 0) {
    Left(-1, R.string.miuix_keys_mouse_left, button = MouseButtonPacket.BUTTON_LEFT),
    Right(-2, R.string.miuix_keys_mouse_right, button = MouseButtonPacket.BUTTON_RIGHT),
    Middle(-3, R.string.miuix_keys_mouse_middle, button = MouseButtonPacket.BUTTON_MIDDLE),
    WheelUp(-4, R.string.miuix_keys_mouse_wheel_up, scroll = 1),
    WheelDown(-5, R.string.miuix_keys_mouse_wheel_down, scroll = -1);

    companion object {
        @JvmStatic
        fun fromCode(code: Int): VirtualMouseBinding? = if (code < 0) entries.firstOrNull { it.code == code } else null
    }
}

internal data class LayerBinding(val layerId: String, val action: LayerAction = LayerAction.Toggle)

internal data class KeySize(
    val width: Float = 52f,
    val height: Float = 44f,
    val widthReference: SizeReference = SizeReference.Dp,
    val heightReference: SizeReference = SizeReference.Dp,
)

internal enum class SizeReference { Dp, ScreenWidth, ScreenHeight }

internal data class KeyStyle(
    val shape: KeyShape = KeyShape.Rounded,
    val corners: List<Float> = listOf(8f, 8f, 8f, 8f),
    val background: Int = 0x80000000.toInt(),
    val pressed: Int = 0xB3888888.toInt(),
    val text: Int = 0xFFFFFFFF.toInt(),
    val border: Int = 0x66FFFFFF,
    val borderWidth: Float = 1f,
    val relativeCorners: Boolean = false,
    val textSize: Float = 14f,
    val alignment: KeyAlignment = KeyAlignment.Center,
    val bold: Boolean = true,
)

internal data class KeyStick(
    val up: List<Int> = listOf(KeyEvent.KEYCODE_W),
    val down: List<Int> = listOf(KeyEvent.KEYCODE_S),
    val left: List<Int> = listOf(KeyEvent.KEYCODE_A),
    val right: List<Int> = listOf(KeyEvent.KEYCODE_D),
    val deadZone: Float = .24f,
    val knobSize: Float = .42f,
    val knobShape: KeyShape = KeyShape.Oval,
    val knobRadiusPercent: Float? = null,
    val trigger: StickTrigger = StickTrigger.Drag,
    val diagonals: Map<StickDiagonal, List<Int>> = emptyMap(),
)

internal data class VirtualKey(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "",
    val x: Float = .5f,
    val y: Float = .5f,
    val size: KeySize = KeySize(),
    val style: KeyStyle = KeyStyle(),
    val keys: List<Int> = emptyList(),
    val layerBindings: List<LayerBinding> = emptyList(),
    val trigger: KeyTrigger = KeyTrigger.Hold,
    val visibility: KeyVisibility = KeyVisibility.Always,
    val stick: KeyStick? = null,
)

internal data class KeyboardLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val visible: Boolean = true,
    val visibility: KeyVisibility = KeyVisibility.Always,
    val hideWithMouse: Boolean = false,
    val hideWithGamepad: Boolean = false,
    val keys: List<VirtualKey> = emptyList(),
)

internal data class KeyboardLayout(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val layers: List<KeyboardLayer>,
) {
    fun editLayer(id: String, change: (KeyboardLayer) -> KeyboardLayer) =
        copy(layers = layers.map { if (it.id == id) change(it) else it })

    fun editKey(id: String, change: (VirtualKey) -> VirtualKey) =
        copy(layers = layers.map { layer -> layer.copy(keys = layer.keys.map { if (it.id == id) change(it) else it }) })
}

internal class KeyboardLayoutStore(context: Context) {
    private val prefs = context.getSharedPreferences("virtual-keyboard", Context.MODE_PRIVATE)
    private val template = defaultKeyboardLayout(context)

    fun layouts(): List<KeyboardLayout> {
        val values = runCatching { JSONArray(prefs.getString("layouts", "[]")) }.getOrElse { JSONArray() }
        val imported = (0 until values.length()).mapNotNull { index ->
            runCatching { KeyboardLayoutJson.decodeMoonlight(values.getJSONObject(index)) }.getOrNull()
        }
        return if (imported.any { it.id == template.id }) imported else listOf(template) + imported
    }

    fun active(): KeyboardLayout {
        val selected = prefs.getString("active", template.id)
        val layouts = layouts()
        return layouts.firstOrNull { it.id == selected } ?: layouts.first()
    }

    fun save(layout: KeyboardLayout, activate: Boolean = true) {
        val current = layouts()
        val updated = if (current.any { it.id == layout.id }) current.map { if (it.id == layout.id) layout else it }
        else current + layout
        write(updated, if (activate) layout.id else active().id)
    }

    fun remove(id: String) {
        if (id == template.id) return
        val activeId = active().id
        write(layouts().filterNot { it.id == id }, if (activeId == id) template.id else activeId)
    }

    private fun write(layouts: List<KeyboardLayout>, activeId: String) {
        val json = JSONArray()
        layouts.forEach { json.put(KeyboardLayoutJson.encode(it)) }
        prefs.edit().putString("layouts", json.toString()).putString("active", activeId).apply()
    }
}

internal const val MaxKeyboardLayers = 32
internal const val MaxKeyboardControls = 256
internal const val MaxKeysPerBinding = 12

private fun defaultKeyboardLayout(context: Context): KeyboardLayout {
    val mainId = "main"
    val extraId = "extra"
    fun key(label: String, keyCode: Int, x: Float, y: Float, width: Float = 48f) =
        VirtualKey(id = label, label = label, keys = listOf(keyCode), x = x, y = y, size = KeySize(width, 42f))
    return KeyboardLayout(
        id = "default",
        name = context.getString(R.string.miuix_keys_default),
        layers = listOf(
            KeyboardLayer(id = mainId, name = context.getString(R.string.miuix_keys_main_layer), keys = listOf(
                VirtualKey(
                    id = "wasd", label = "WASD", x = .06f, y = .86f,
                    size = KeySize(.31f, .31f, SizeReference.ScreenHeight, SizeReference.ScreenHeight),
                    style = KeyStyle(shape = KeyShape.Oval), stick = KeyStick(),
                ),
                key("Shift", KeyEvent.KEYCODE_SHIFT_LEFT, .19f, .84f, 60f),
                key("Ctrl", KeyEvent.KEYCODE_CTRL_LEFT, .19f, .98f, 60f),
                key("Esc", KeyEvent.KEYCODE_ESCAPE, .02f, .05f),
                key("Tab", KeyEvent.KEYCODE_TAB, .11f, .05f),
                key("R", KeyEvent.KEYCODE_R, .78f, .86f),
                key("E", KeyEvent.KEYCODE_E, .89f, .72f),
                key("Space", KeyEvent.KEYCODE_SPACE, .94f, .92f, 80f),
                VirtualKey(
                    id = "more", label = "⋯", x = .98f, y = .05f, size = KeySize(44f, 34f),
                    layerBindings = listOf(LayerBinding(extraId)), trigger = KeyTrigger.Tap,
                ),
            )),
            KeyboardLayer(id = extraId, name = context.getString(R.string.miuix_keys_extra_layer), visible = false,
                keys = (0..9).map { index ->
                    val number = (index + 1) % 10
                    key(number.toString(), KeyEvent.KEYCODE_0 + number, .27f + index * .053f, .08f, 34f)
                }),
        ),
    )
}

internal fun VirtualKey.hasInput() = keys.isNotEmpty() || layerBindings.isNotEmpty() ||
    stick?.let { it.up.isNotEmpty() || it.down.isNotEmpty() || it.left.isNotEmpty() ||
        it.right.isNotEmpty() || it.diagonals.values.any(List<Int>::isNotEmpty) } == true

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else List(length()) { getJSONObject(it) }

internal fun JSONArray?.codes(): List<Int> =
    if (this == null) emptyList() else List(length()) { getInt(it) }
        .filter { VirtualMouseBinding.fromCode(it) != null || isVirtualKeyboardCode(it) }.distinct().take(MaxKeysPerBinding)
