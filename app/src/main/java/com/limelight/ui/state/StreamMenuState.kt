package com.limelight.ui.state

import android.content.Context
import androidx.compose.runtime.*
import androidx.core.content.edit
import com.limelight.binding.input.virtual_controller.VirtualController.ControllerMode
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode
import com.limelight.preferences.StreamDisplaySettings
import com.limelight.preferences.StreamPerformanceBarOptions
import java.util.function.Consumer
import java.util.function.Predicate

enum class StreamAction(val touchscreenMode: TouchscreenMode? = null) {
    Dismiss, Keyboard, VirtualKeyboard, EditVirtualKeyboard, Statistics, Controls, Disconnect,
    ControlLayout, MoveControls, ResizeControls, SaveControls,
    MouseMode, Display, ApplyDisplay, FullKeyboard, ComboKeys, Zoom, Appearance,
    NativeTouch(TouchscreenMode.NATIVE_TOUCH),
    TouchDirectMouse(TouchscreenMode.DIRECT_MOUSE),
    TouchTrackpad(TouchscreenMode.TRACKPAD),
    DisableMouseAndTouch(TouchscreenMode.DISABLED),
    TouchSwappedMouse(TouchscreenMode.SWAPPED_MOUSE),
    TrackpadMove(TouchscreenMode.TRACKPAD_MOVE),
    TrackpadLeftClick(TouchscreenMode.TRACKPAD_LEFT_CLICK),
    TrackpadGestures(TouchscreenMode.TRACKPAD_GESTURES),
    RelativeMouse, AbsoluteMouse,
}

internal enum class StreamMenuPage(val depth: Int) {
    Main(0), ControlLayout(1), MouseMode(1), ComboKeys(1), EditCombos(2), VirtualMouseSensitivity(2),
    Display(1), Statistics(1), Appearance(1), EditOrder(1);

    val parent get() = when (this) {
        VirtualMouseSensitivity -> MouseMode
        EditCombos -> ComboKeys
        else -> Main
    }
}

internal const val MENU_ORDER_KEY = "action_order"
internal const val MENU_HIDDEN_KEY = "hidden_actions"
internal const val MENU_LEFT_KEY = "sidebar_left"
internal const val MENU_WIDTH_KEY = "sidebar_width_percent"
internal const val DEFAULT_MENU_WIDTH = 40
internal val menuWidthRange = 25..60
internal const val MENU_TRANSPARENCY_KEY = "transparency"
internal const val MENU_BLUR_AMOUNT_KEY = "blur_amount"
internal val menuTransparencyRange = 0..80
internal val menuBlurRange = 0..100

// One popup owns one session. Display changes only apply after the exit animation completes.
internal class StreamMenuSession(
    statistics: Boolean, controls: Boolean, mode: ControllerMode, keyboard: Boolean,
    touch: TouchscreenMode, absolute: Boolean, performance: StreamPerformanceBarOptions,
    private val closeForAction: Predicate<StreamAction>,
) {
    var showStatistics by mutableStateOf(statistics)
        private set
    var showControls by mutableStateOf(controls)
        private set
    var layoutMode by mutableStateOf(if (controls) mode else ControllerMode.Active)
        private set
    var showVirtualKeyboard by mutableStateOf(keyboard)
        private set
    var touchMode by mutableStateOf(touch)
        private set
    var absoluteMouse by mutableStateOf(absolute)
        private set
    var barOptions by mutableStateOf(performance)
        private set
    var closingAction by mutableStateOf<StreamAction?>(null)
        private set
    private var pendingDisplay: StreamDisplaySettings? = null
    private var completed = false

    fun applyDisplay(settings: StreamDisplaySettings) {
        if (closingAction != null) return
        pendingDisplay = settings
        closingAction = StreamAction.ApplyDisplay
    }

    fun finish(onClosed: Consumer<StreamAction>, apply: Consumer<StreamDisplaySettings>) {
        val action = if (completed) closingAction ?: StreamAction.Dismiss else StreamAction.Dismiss
        onClosed.accept(action)
        if (action == StreamAction.ApplyDisplay) pendingDisplay?.let(apply::accept)
    }

    fun completeAnimation() { completed = true }

    fun changePerformance(context: Context, options: StreamPerformanceBarOptions) {
        barOptions = options
        options.save(context)
    }

    fun dispatch(selected: StreamAction) {
        if (closingAction != null) return
        if (selected == StreamAction.Dismiss || closeForAction.test(selected)) {
            closingAction = selected
            return
        }
        selected.touchscreenMode?.let { touchMode = it }
        when (selected) {
            StreamAction.Statistics -> showStatistics = !showStatistics
            StreamAction.VirtualKeyboard -> showVirtualKeyboard = !showVirtualKeyboard
            StreamAction.Controls -> {
                showControls = !showControls
                if (!showControls) layoutMode = ControllerMode.Active
            }
            StreamAction.MoveControls -> layoutMode = ControllerMode.MoveButtons
            StreamAction.ResizeControls -> layoutMode = ControllerMode.ResizeButtons
            StreamAction.SaveControls -> layoutMode = ControllerMode.Active
            StreamAction.RelativeMouse -> absoluteMouse = false
            StreamAction.AbsoluteMouse -> absoluteMouse = true
            else -> Unit
        }
    }
}

internal fun orderedActions(saved: List<String>, available: List<StreamAction>): List<StreamAction> {
    val byName = available.associateBy { it.name }
    return (saved.mapNotNull { byName[if (it == "Bitrate") "Display" else it] } + available).distinct()
}

internal class StreamMenuPreferences(private val context: Context, private val input: PreferenceConfiguration?) {
    private val preferences = context.getSharedPreferences("stream_menu", Context.MODE_PRIVATE)
    private fun readCombos(): List<List<Int>> {
        val raw = try {
            preferences.getString(StreamCombos.KEY, null)
        } catch (_: ClassCastException) {
            // A previous import could store a non-string. Keep the rest of the menu intact.
            preferences.edit { remove(StreamCombos.KEY) }
            null
        }
        return StreamCombos.decode(raw)
    }

    var combos by mutableStateOf(readCombos())
        private set

    fun saveCombos(updated: List<List<Int>>) {
        preferences.edit { putString(StreamCombos.KEY, updated.joinToString(";") { it.joinToString(",") }) }
        combos = updated
    }

    private val legacyBlur = if (preferences.getBoolean("blur_enabled", false)) preferences.getInt("blur_strength", 40) else 0
    var onLeft by mutableStateOf(preferences.getBoolean(MENU_LEFT_KEY, false))
        private set

    fun saveSide(left: Boolean) {
        onLeft = left
        preferences.edit { putBoolean(MENU_LEFT_KEY, left) }
    }


    var widthPercent by mutableIntStateOf(preferences.getInt(MENU_WIDTH_KEY, DEFAULT_MENU_WIDTH).coerceIn(menuWidthRange))
        private set

    fun saveWidth(percent: Int) {
        widthPercent = percent.coerceIn(menuWidthRange)
        preferences.edit { putInt(MENU_WIDTH_KEY, widthPercent) }
    }

    var transparency by mutableIntStateOf(preferences.getInt(MENU_TRANSPARENCY_KEY, 0).coerceIn(menuTransparencyRange))
    var blurAmount by mutableIntStateOf(preferences.getInt(MENU_BLUR_AMOUNT_KEY, legacyBlur).coerceIn(menuBlurRange))
    var sensitivityX by mutableIntStateOf(input?.trackpadSensitivityX ?: PreferenceConfiguration.DEFAULT_TRACKPAD_SENSITIVITY)
    var sensitivityY by mutableIntStateOf(input?.trackpadSensitivityY ?: PreferenceConfiguration.DEFAULT_TRACKPAD_SENSITIVITY)
    var wheelDistance by mutableIntStateOf(input?.virtualWheelDistance ?: PreferenceConfiguration.DEFAULT_VIRTUAL_WHEEL_DISTANCE)
    var savedOrder by mutableStateOf(preferences.getString(MENU_ORDER_KEY, null).orEmpty().split(','))
        private set
    var hiddenActions by mutableStateOf(preferences.getStringSet(MENU_HIDDEN_KEY, null).orEmpty().toSet())
        private set

    fun saveOrder(order: List<String>, hidden: Set<String>) {
        savedOrder = order
        hiddenActions = hidden.toSet()
        preferences.edit {
            putString(MENU_ORDER_KEY, order.joinToString(","))
            putStringSet(MENU_HIDDEN_KEY, hiddenActions)
        }
    }

    fun saveTransparency() = preferences.edit { putInt(MENU_TRANSPARENCY_KEY, transparency) }
    fun saveBlur() = preferences.edit { putInt(MENU_BLUR_AMOUNT_KEY, blurAmount) }
    fun saveX() { input?.saveTrackpadSensitivityX(context, sensitivityX) }
    fun saveY() { input?.saveTrackpadSensitivityY(context, sensitivityY) }
    fun saveWheel() { input?.saveVirtualWheelDistance(context, wheelDistance) }
}
