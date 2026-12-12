package com.limelight.binding.input.virtual_keyboard

import android.view.KeyEvent
import com.limelight.binding.input.KeyboardTranslator
import java.io.ByteArrayOutputStream
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream

internal object KeyboardLayoutJson {
    private const val Format = "moonlight-keyboard"
    private const val Version = 2
    private const val MaxBytes = 2 * 1024 * 1024

    fun read(input: InputStream, onSkipped: () -> Unit = {}): KeyboardLayout {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var count = input.read(buffer)
        while (count > 0) {
            require(bytes.size() + count <= MaxBytes)
            bytes.write(buffer, 0, count)
            count = input.read(buffer)
        }
        val json = JSONObject(bytes.toByteArray().toString(Charsets.UTF_8).removePrefix("\uFEFF"))
        if (json.optString("format") == Format) return decodeMoonlight(json)
        return decodeZalith(json, onSkipped).also { layout ->
            require(layout.layers.any { layer -> layer.keys.any(VirtualKey::hasInput) })
        }
    }

    fun encode(layout: KeyboardLayout) = JSONObject().apply {
        put("format", Format)
        put("version", Version)
        put("id", layout.id)
        put("name", layout.name)
        put("layers", JSONArray(layout.layers.map { layer ->
            JSONObject().put("id", layer.id).put("name", layer.name).put("visible", layer.visible)
                .put("visibility", layer.visibility.name).put("hideWithMouse", layer.hideWithMouse)
                .put("hideWithGamepad", layer.hideWithGamepad)
                .put("controls", JSONArray(layer.keys.map(::encodeKey)))
        }))
    }

    private fun encodeKey(key: VirtualKey) = JSONObject().apply {
        put("id", key.id)
        put("label", key.label)
        put("x", key.x.toDouble())
        put("y", key.y.toDouble())
        put("width", key.size.width.toDouble())
        put("height", key.size.height.toDouble())
        put("widthReference", key.size.widthReference.name)
        put("heightReference", key.size.heightReference.name)
        put("keys", JSONArray(key.keys))
        put("layers", JSONArray(key.layerBindings.map {
            JSONObject().put("id", it.layerId).put("action", it.action.name)
        }))
        put("trigger", key.trigger.name)
        put("visibility", key.visibility.name)
        put("shape", key.style.shape.name)
        put("corners", JSONArray(key.style.corners))
        put("relativeCorners", key.style.relativeCorners)
        put("background", key.style.background)
        put("pressed", key.style.pressed)
        put("text", key.style.text)
        put("border", key.style.border)
        put("borderWidth", key.style.borderWidth.toDouble())
        put("textSize", key.style.textSize.toDouble())
        put("alignment", key.style.alignment.name)
        put("bold", key.style.bold)
        key.stick?.let { stick ->
            put("stick", JSONObject().put("up", JSONArray(stick.up)).put("down", JSONArray(stick.down))
                .put("left", JSONArray(stick.left)).put("right", JSONArray(stick.right))
                .put("deadZone", stick.deadZone.toDouble()).put("knobSize", stick.knobSize.toDouble())
                .put("knobShape", stick.knobShape.name).put("knobRadiusPercent", stick.knobRadiusPercent?.toDouble())
                .put("trigger", stick.trigger.name).put("diagonals", JSONObject().apply {
                    stick.diagonals.forEach { (direction, keys) -> put(direction.name, JSONArray(keys)) }
                }))
        }
    }

    fun decodeMoonlight(json: JSONObject): KeyboardLayout {
        val version = json.optInt("version")
        require(json.optString("format") == Format && version in 1..Version)
        return validLayout(KeyboardLayout(
            id = json.getString("id"),
            name = json.getString("name").take(80),
            layers = json.getJSONArray("layers").objects().map { layer ->
                KeyboardLayer(
                    id = layer.getString("id"), name = layer.getString("name").take(64),
                    visible = layer.optBoolean("visible", true),
                    visibility = layer.enum("visibility", KeyVisibility.Always),
                    hideWithMouse = layer.optBoolean("hideWithMouse"),
                    hideWithGamepad = layer.optBoolean("hideWithGamepad"),
                    keys = layer.getJSONArray("controls").objects().map { decodeKey(it, legacyAlignment = version == 1) },
                )
            },
        ))
    }

    private fun decodeKey(json: JSONObject, legacyAlignment: Boolean): VirtualKey {
        val widthRef = json.enum("widthReference", SizeReference.Dp)
        val heightRef = json.enum("heightReference", SizeReference.Dp)
        val defaults = KeyStyle()
        val alignment = json.enum("alignment", KeyAlignment.Center)
        return VirtualKey(
            id = json.getString("id"), label = json.optString("label").take(42),
            x = json.number("x", .5f, 0f..1f), y = json.number("y", .5f, 0f..1f),
            size = KeySize(json.extent("width", widthRef, 52f), json.extent("height", heightRef, 44f), widthRef, heightRef),
            keys = json.optJSONArray("keys").codes(),
            layerBindings = json.optJSONArray("layers").objects().take(32).map {
                LayerBinding(it.getString("id"), it.enum("action", LayerAction.Toggle))
            },
            trigger = json.enum("trigger", KeyTrigger.Hold),
            visibility = json.enum("visibility", KeyVisibility.Always),
            style = KeyStyle(
                shape = json.enum("shape", KeyShape.Rounded),
                corners = json.optJSONArray("corners")?.let { a ->
                    List(4) { a.optDouble(it, 8.0).toFloat().takeIf(Float::isFinite)?.coerceIn(0f, 100f) ?: 8f }
                } ?: defaults.corners,
                relativeCorners = json.optBoolean("relativeCorners"),
                background = json.optInt("background", defaults.background),
                pressed = json.optInt("pressed", defaults.pressed),
                text = json.optInt("text", defaults.text), border = json.optInt("border", defaults.border),
                borderWidth = json.number("borderWidth", 1f, 0f..12f),
                textSize = json.number("textSize", 14f, 5f..40f),
                // Version 1 stored Zalith's missing alignment as Left, indistinguishable from an explicit choice.
                alignment = if (legacyAlignment && alignment == KeyAlignment.Left) KeyAlignment.Center else alignment,
                bold = json.optBoolean("bold", true),
            ),
            stick = json.optJSONObject("stick")?.let {
                KeyStick(
                    it.optJSONArray("up").codes(), it.optJSONArray("down").codes(),
                    it.optJSONArray("left").codes(), it.optJSONArray("right").codes(),
                    it.number("deadZone", .24f, 0f..0.9f), it.number("knobSize", .42f, .1f..0.9f),
                    knobShape = it.enum("knobShape", KeyShape.Oval),
                    knobRadiusPercent = if (it.has("knobRadiusPercent")) it.number("knobRadiusPercent", 0f, 0f..50f) else null,
                    trigger = it.enum("trigger", StickTrigger.Drag),
                    diagonals = StickDiagonal.entries.mapNotNull { direction ->
                        it.optJSONObject("diagonals")?.optJSONArray(direction.name)?.codes()
                            ?.let { codes -> direction to codes }
                    }.toMap(),
                )
            },
        )
    }

    // File format reference: https://github.com/ZalithLauncher/ZalithLauncher2/tree/main/LayerController
    private fun decodeZalith(json: JSONObject, onSkipped: () -> Unit): KeyboardLayout {
        require(json.optInt("editorVersion") in 10..12)
        val buttonStyles = json.optJSONArray("styles").objects().associateBy { it.getString("uuid") }
        val stickStyles = json.optJSONArray("joystickStyles").objects().associateBy { it.getString("uuid") }
        return validLayout(KeyboardLayout(
            name = json.getJSONObject("info").getJSONObject("name").getString("default").take(80),
            layers = json.getJSONArray("layers").objects().map { layer ->
                KeyboardLayer(
                    id = layer.getString("uuid"), name = layer.getString("name").take(64),
                    visible = !layer.optBoolean("hide"), visibility = layer.zalithVisibility(),
                    hideWithMouse = layer.optBoolean("hideWhenMouse", true),
                    hideWithGamepad = layer.optBoolean("hideWhenGamepad", true),
                    keys = (layer.optJSONArray("normalButtons").objects().map { button ->
                            val style = buttonStyles[button.optString("buttonStyle")]?.optJSONObject("lightStyle")
                            val events = button.optJSONArray("clickEvents").objects()
                            zalithKey(button).copy(
                                label = button.optJSONObject("text")?.optString("default").orEmpty().take(42),
                                size = zalithSize(button.getJSONObject("buttonSize")),
                                keys = events.toKeyCodes(onSkipped),
                                layerBindings = events.mapNotNull { event ->
                                    val action = when (event.optString("type")) {
                                        "switch_layer" -> LayerAction.Toggle
                                        "show_layer" -> LayerAction.Show
                                        "hide_layer" -> LayerAction.Hide
                                        else -> return@mapNotNull null
                                    }
                                    LayerBinding(event.getString("key"), action)
                                },
                                trigger = when {
                                    button.optBoolean("isToggleable") -> KeyTrigger.Toggle
                                    button.optBoolean("isSwipple") -> KeyTrigger.Swipe
                                    else -> KeyTrigger.Hold
                                },
                                style = zalithStyle(style).copy(
                                    alignment = button.enum("textAlignment", KeyAlignment.Center),
                                    bold = button.optBoolean("textBold"),
                                ),
                            )
                        } + layer.optJSONArray("joystickButtons").objects().map { stick ->
                            val style = stickStyles[stick.optString("joystickStyleId")]?.optJSONObject("lightStyle")
                            val distance = if (stick.optString("sizeType") == "dp") {
                                stick.number("sizeDp", 120f, 20f..600f)
                            } else stick.number("sizePercentage", 2500f, 100f..10000f) / 10000
                            val reference = if (stick.optString("sizeType") == "dp") SizeReference.Dp else SizeReference.ScreenHeight
                            val directions = stick.optJSONObject("directionEvents")
                            val defaults = KeyStick()
                            zalithKey(stick).copy(
                                size = KeySize(distance, distance, reference, reference),
                                style = zalithStyle(style).copy(
                                    shape = zalithStickShape(style, "backgroundShape"),
                                    relativeCorners = true,
                                    corners = List(4) { style?.number("backgroundShape", 50f, 0f..50f) ?: 50f },
                                ),
                                stick = KeyStick(
                                    directions?.optJSONArray("north")?.objects()?.toKeyCodes(onSkipped) ?: defaults.up,
                                    directions?.optJSONArray("south")?.objects()?.toKeyCodes(onSkipped) ?: defaults.down,
                                    directions?.optJSONArray("west")?.objects()?.toKeyCodes(onSkipped) ?: defaults.left,
                                    directions?.optJSONArray("east")?.objects()?.toKeyCodes(onSkipped) ?: defaults.right,
                                    stick.number("deadZoneRatio", .24f, 0f..0.9f),
                                    style?.number("joystickSize", .42f, .1f..0.9f) ?: .42f,
                                    knobShape = zalithStickShape(style, "joystickShape"),
                                    knobRadiusPercent = style?.number("joystickShape", 50f, 0f..50f),
                                    trigger = if (stick.optString("triggerMode") == "touch") StickTrigger.Touch else StickTrigger.Drag,
                                    diagonals = mapOf(
                                        StickDiagonal.UpLeft to "north_west", StickDiagonal.UpRight to "north_east",
                                        StickDiagonal.DownLeft to "south_west", StickDiagonal.DownRight to "south_east",
                                    ).mapNotNull { (direction, name) ->
                                        directions?.optJSONArray(name)?.objects()?.toKeyCodes(onSkipped)?.let { direction to it }
                                    }.toMap(),
                                ),
                            )
                        }).filter(VirtualKey::hasInput),
                )
            },
        ))
    }

    private fun zalithKey(json: JSONObject): VirtualKey {
        val position = json.getJSONObject("position")
        return VirtualKey(
            id = json.getString("uuid"),
            x = position.number("x", 5000f, 0f..10000f) / 10000,
            y = position.number("y", 5000f, 0f..10000f) / 10000,
            visibility = json.zalithVisibility(),
        )
    }

    private fun zalithSize(json: JSONObject): KeySize {
        if (json.optString("type") != "percentage") return KeySize(
            json.number("widthDp", 52f, 5f..600f), json.number("heightDp", 44f, 5f..600f),
        )
        fun reference(field: String) =
            if (json.optString(field) == "screen_width") SizeReference.ScreenWidth else SizeReference.ScreenHeight
        return KeySize(
            json.number("widthPercentage", 1200f, 100f..10000f) / 10000,
            json.number("heightPercentage", 1000f, 100f..10000f) / 10000,
            reference("widthReference"), reference("heightReference"),
        )
    }

    private fun zalithStyle(style: JSONObject?): KeyStyle {
        val defaults = KeyStyle()
        if (style == null) return defaults
        val radius = style.optJSONObject("borderRadius")
        val alpha = style.number("alpha", 1f, 0f..1f)
        val pressedAlpha = style.number("pressedAlpha", alpha, 0f..1f)
        fun color(name: String, fallback: Int, opacity: Float): Int {
            val raw = style.optLong(name, fallback.toLong()).toInt()
            return (raw and 0xFFFFFF) or (((raw ushr 24) * opacity).toInt() shl 24)
        }
        return defaults.copy(
            relativeCorners = radius != null,
            corners = if (radius == null) defaults.corners else
                listOf("topStart", "topEnd", "bottomEnd", "bottomStart").map { radius.number(it, 8f, 0f..100f) },
            background = color("backgroundColor", defaults.background, alpha),
            pressed = color("pressedBackgroundColor", style.optLong("joystickColor", defaults.pressed.toLong()).toInt(), pressedAlpha),
            text = color("contentColor", defaults.text, alpha), border = color("borderColor", defaults.border, alpha),
            textSize = style.number("fontSize", 14f, 5f..40f),
            borderWidth = style.number("borderWidth", 1f, 0f..12f),
        )
    }

    private fun zalithStickShape(style: JSONObject?, field: String) = when (style?.optInt(field, 50) ?: 50) {
        0 -> KeyShape.Rectangle
        50 -> KeyShape.Oval
        else -> KeyShape.Rounded
    }

    private fun JSONObject.zalithVisibility() = when (optString("visibilityType")) {
        "in_game" -> KeyVisibility.CursorCaptured
        "in_menu" -> KeyVisibility.CursorFree
        else -> KeyVisibility.Always
    }

    private fun List<JSONObject>.toKeyCodes(onSkipped: () -> Unit): List<Int> = mapNotNull { event ->
        val id = event.optString("key")
        val code = when (event.optString("type")) {
            "key" -> parseKeyboardCode(id.removePrefix("GLFW_KEY_"))
            "launcher_event" -> when (id) {
                "GLFW_MOUSE_BUTTON_LEFT" -> VirtualMouseBinding.Left.code
                "GLFW_MOUSE_BUTTON_RIGHT" -> VirtualMouseBinding.Right.code
                "GLFW_MOUSE_BUTTON_MIDDLE" -> VirtualMouseBinding.Middle.code
                "launcher.event.scroll_up.single" -> VirtualMouseBinding.WheelUp.code
                "launcher.event.scroll_down.single" -> VirtualMouseBinding.WheelDown.code
                else -> null
            }
            else -> null
        }
        if (code == null && event.optString("type") !in listOf("switch_layer", "show_layer", "hide_layer")) onSkipped()
        code
    }.distinct().also { if (it.size > MaxKeysPerBinding) onSkipped() }.take(MaxKeysPerBinding)

    private fun validLayout(layout: KeyboardLayout): KeyboardLayout {
        val keys = layout.layers.flatMap { it.keys }
        val ids = layout.layers.map { it.id }.toSet()
        require(layout.id.isNotBlank() && layout.name.isNotBlank() && layout.layers.size in 1..MaxKeyboardLayers && keys.size <= MaxKeyboardControls)
        require(ids.size == layout.layers.size && ids.none { it.isBlank() })
        require(keys.map { it.id }.distinct().size == keys.size && keys.none { it.id.isBlank() })
        return layout.copy(layers = layout.layers.map { layer ->
            layer.copy(keys = layer.keys.map { key -> key.copy(layerBindings = key.layerBindings.filter { it.layerId in ids }) })
        })
    }
}

internal fun parseKeyboardCode(raw: String): Int? {
    val label = raw.trim().uppercase(java.util.Locale.ROOT).removePrefix("KEYCODE_")
    // Older Android versions cannot resolve the extended function keys by name.
    if (label.startsWith("F")) {
        val number = label.drop(1).toIntOrNull()
        if (number != null && number in 13..24) return KeyEvent.KEYCODE_F13 + (number - 13)
    }
    val androidName = when (label) {
        "ESC" -> "ESCAPE"
        "UP", "DOWN", "LEFT", "RIGHT" -> "DPAD_$label"
        "BACKSPACE" -> "DEL"
        "DELETE", "DEL_FORWARD" -> "FORWARD_DEL"
        "LEFT_CONTROL", "CTRL" -> "CTRL_LEFT"
        "RIGHT_CONTROL" -> "CTRL_RIGHT"
        "LEFT_SHIFT", "SHIFT" -> "SHIFT_LEFT"
        "RIGHT_SHIFT" -> "SHIFT_RIGHT"
        "LEFT_ALT", "ALT" -> "ALT_LEFT"
        "RIGHT_ALT" -> "ALT_RIGHT"
        "LEFT_SUPER" -> "META_LEFT"
        "RIGHT_SUPER" -> "META_RIGHT"
        "HOME" -> "MOVE_HOME"
        "END" -> "MOVE_END"
        "KP_ENTER", "NUMPAD_ENTER" -> "NUMPAD_ENTER"
        "EQUAL", "KP_EQUAL", "NUMPAD_EQUAL" -> "EQUALS"
        "GRAVE_ACCENT", "BACKTICK" -> "GRAVE"
        "PRINT_SCREEN", "PRTSC", "PRINT" -> "SYSRQ"
        "PAUSE", "PAUSE_BREAK" -> "BREAK"
        else -> if (label.startsWith("KP_")) "NUMPAD_" + label.removePrefix("KP_").replace("DECIMAL", "DOT") else label
    }
    return KeyEvent.keyCodeFromString("KEYCODE_$androidName").takeIf(::isVirtualKeyboardCode)
}

private val virtualKeyTranslator by lazy { KeyboardTranslator() }
internal fun isVirtualKeyboardCode(code: Int) = virtualKeyTranslator.translate(code, -1).toInt() != 0

internal fun keyboardCodeName(code: Int) = when (code) {
    in KeyEvent.KEYCODE_F13..KeyEvent.KEYCODE_F24 -> "F${code - KeyEvent.KEYCODE_F13 + 13}"
    else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
}

private inline fun <reified T : Enum<T>> JSONObject.enum(name: String, default: T): T =
    enumValues<T>().find { it.name.equals(optString(name), ignoreCase = true) } ?: default

private fun JSONObject.number(name: String, fallback: Float, range: ClosedFloatingPointRange<Float>): Float =
    optDouble(name, fallback.toDouble()).toFloat().takeIf(Float::isFinite)?.coerceIn(range) ?: fallback

private fun JSONObject.extent(name: String, reference: SizeReference, fallback: Float) =
    if (reference == SizeReference.Dp) number(name, fallback, 5f..600f) else number(name, .12f, .01f..1f)
