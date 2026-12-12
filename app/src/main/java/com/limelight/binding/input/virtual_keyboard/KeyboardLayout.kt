package com.limelight.binding.input.virtual_keyboard

import androidx.core.content.edit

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

    private fun decode(value: JSONObject): KeyboardLayout? =
        runCatching { KeyboardLayoutJson.decodeMoonlight(value) }.getOrNull()

    private fun records(): JSONArray? = runCatching { JSONArray(prefs.getString("layouts", "[]")) }.getOrNull()

    fun layouts(): List<KeyboardLayout> {
        val values = records() ?: return listOf(template)
        val saved = (0 until values.length()).mapNotNull { index ->
            values.optJSONObject(index)?.let(::decode)
        }
        return if (saved.any { it.id == template.id }) saved else listOf(template) + saved
    }

    fun active(): KeyboardLayout {
        val selected = prefs.getString("active", template.id)
        return layouts().firstOrNull { it.id == selected } ?: template
    }

    fun save(layout: KeyboardLayout) = update(layout.id, layout)

    fun remove(id: String) = id != template.id && update(id, null)

    // Keep unrecognized records intact, including layouts from newer versions.
    // If the container itself is unreadable, refuse to overwrite it.
    private fun update(id: String, layout: KeyboardLayout?): Boolean = synchronized(prefs) {
        val values = records() ?: return false
        val index = (0 until values.length()).firstOrNull { index ->
            val record = values.optJSONObject(index)
            record != null && record.optString("id") == id && decode(record) != null
        }
        prefs.edit {
            if (layout == null) {
                if (index == null) return false
                values.remove(index)
                if (prefs.getString("active", null) == id) putString("active", template.id)
            } else {
                values.put(index ?: values.length(), KeyboardLayoutJson.encode(layout))
                putString("active", id)
            }
            putString("layouts", values.toString())
        }
        true
    }
}

// Store drafts outside the Activity bundle so large layouts cannot overflow Binder.
internal class KeyboardDraftStore(context: Context, scope: String) {
    private val prefs = context.getSharedPreferences("virtual-keyboard-drafts-$scope", Context.MODE_PRIVATE)

    fun read(id: String): KeyboardLayout? = runCatching {
        val json = prefs.getString(id, null) ?: return null
        KeyboardLayoutJson.decodeMoonlight(JSONObject(json)).takeIf { it.id == id }
    }.getOrNull()

    fun readAll() = prefs.all.keys.mapNotNull(::read).associateBy { it.id }

    fun write(layout: KeyboardLayout) {
        prefs.edit { putString(layout.id, KeyboardLayoutJson.encode(layout).toString()) }
    }

    fun remove(id: String) {
        prefs.edit { remove(id) }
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
