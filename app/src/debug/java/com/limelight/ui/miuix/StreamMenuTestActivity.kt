package com.limelight.ui.miuix

import android.app.Dialog
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Bundle
import androidx.core.os.BundleCompat
import android.view.SurfaceHolder
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import com.limelight.utils.LocalizedActivity
import androidx.activity.addCallback
import androidx.core.view.isVisible
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.limelight.R
import com.limelight.binding.input.virtual_controller.VirtualController
import com.limelight.binding.input.virtual_keyboard.VirtualKeyboardOverlay
import com.limelight.binding.input.virtual_keyboard.VirtualMouseBinding
import com.limelight.binding.input.virtual_keyboard.keyboardCodeName
import com.limelight.binding.video.PerformanceMetric
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode
import com.limelight.ui.state.StreamAction
import com.limelight.preferences.StreamDisplaySettings
import com.limelight.preferences.StreamHdrMode
import com.limelight.preferences.StreamPerformanceBarOptions
import com.limelight.ui.StreamPerformanceOverlay
import com.limelight.ui.StreamView
import com.limelight.ui.StreamZoomGestureView
import top.yukonga.miuix.kmp.basic.TextButton

class StreamMenuTestActivity : LocalizedActivity() {
    private var dialog: Dialog? = null
    private var editor: StreamKeyboardEditor? = null
    private var fullKeyboard: StreamFullKeyboard? = null
    private lateinit var performanceOverlay: StreamPerformanceOverlay
    private lateinit var performanceBar: StreamPerformanceBarOptions
    private var statisticsVisible = false
    private var virtualController: VirtualController? = null
    private var controlsVisible = false
    private lateinit var virtualKeyboard: VirtualKeyboardOverlay
    private lateinit var openButton: ComposeView
    private lateinit var zoomGestures: StreamZoomGestureView
    private lateinit var preferences: PreferenceConfiguration
    private lateinit var streamView: StreamView
    private var usingMobileBitrate = false
    private lateinit var simulatedDisplay: StreamDisplaySettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preferences = PreferenceConfiguration.readPreferences(this)
        val displaySettings = savedInstanceState?.let {
            BundleCompat.getSerializable(it, "displaySettings", StreamDisplaySettings::class.java)
        }
        displaySettings?.applyTo(preferences)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        setContentView(R.layout.activity_game)
        streamView = findViewById(R.id.surfaceView)
        zoomGestures = findViewById<StreamZoomGestureView>(R.id.streamZoomGestures).apply { bind(streamView) }
        if (!preferences.stretchVideo) {
            streamView.setDesiredAspectRatio(preferences.width.toDouble() / preferences.height)
        }
        streamView.holder.setFormat(PixelFormat.RGBA_8888)
        streamView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) = Unit
            override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                val canvas = holder.lockCanvas() ?: return
                try {
                    canvas.drawColor(Color.rgb(100, 100, 100))
                } finally {
                    holder.unlockCanvasAndPost(canvas)
                }
            }
        })
        val streamFrame = streamView.parent as FrameLayout
        streamFrame.setBackgroundColor(Color.BLACK)
        openButton = ComposeView(this).apply {
            setContent {
                MoonlightTheme {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        TextButton(
                            text = stringResource(R.string.miuix_stream_menu_open),
                            onClick = ::showMenu,
                        )
                    }
                }
            }
        }
        streamFrame.addView(openButton, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        onBackPressedDispatcher.addCallback(this) { showMenu() }

        usingMobileBitrate = preferences.usesMobileBitrate(this)
        simulatedDisplay = displaySettings ?: StreamDisplaySettings(
            preferences, if (usingMobileBitrate) preferences.mobileBitrate else preferences.bitrate,
        )
        performanceOverlay = findViewById(R.id.performanceOverlay)
        performanceBar = StreamPerformanceBarOptions.read(this)
        statisticsVisible = savedInstanceState?.getBoolean("statisticsVisible") ?: preferences.enablePerfOverlay
        refreshPerformanceDisplay()
        touchscreenMode = preferences.touchscreenMode
        absoluteMouseMode = preferences.absoluteMouseMode
        streamFrame.isMotionEventSplittingEnabled = true
        virtualKeyboard = VirtualKeyboardOverlay(this) { code, down ->
            val name = VirtualMouseBinding.fromCode(code)?.let { "Mouse${it.name}" } ?: keyboardCodeName(code)
            android.util.Log.d("MoonlightKeys", (if (down) "DOWN " else "UP ") + name)
        }.apply { setShown(savedInstanceState?.getBoolean("virtualKeyboardVisible") ?: false) }
        streamFrame.addView(virtualKeyboard, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT,
        ))
        updateControlsVisibility(savedInstanceState?.getBoolean("controlsVisible") ?: preferences.onscreenController)
    }

    private fun updateControlsVisibility(visible: Boolean) {
        controlsVisible = visible
        if (visible && virtualController == null) {
            virtualController = VirtualController(null, virtualKeyboard.parent as FrameLayout, this).apply {
                refreshLayout()
            }
            virtualKeyboard.bringToFront()
        }
        if (visible) virtualController?.show() else virtualController?.hide()
    }

    private var touchscreenMode = TouchscreenMode.TRACKPAD
    private var absoluteMouseMode = false
    private fun refreshPerformanceDisplay() {
        performanceOverlay.configure(statisticsVisible, performanceBar)
        updateSimulatedPerformance()
    }

    private fun updateSimulatedPerformance() {
        fun metric(label: Int, format: Int, vararg values: Any) =
            PerformanceMetric.formatted(this, label, format, *values)

        val fps = preferences.fps.toDouble()
        val profile = if (usingMobileBitrate) R.string.miuix_perf_mobile_profile else R.string.miuix_perf_default_profile
        val requestedMbps = simulatedDisplay.bitrateKbps / 1000.0
        val picture = listOf(
            metric(R.string.miuix_perf_resolution, R.string.miuix_perf_dimensions, preferences.width, preferences.height),
            metric(R.string.miuix_perf_codec, R.string.miuix_perf_codec_value,
                "HEVC", if (preferences.hdrMode == StreamHdrMode.SDR) 8 else 10, preferences.hdrMode.label),
            PerformanceMetric(R.string.miuix_perf_decoder, "MediaCodec"),
            metric(R.string.miuix_perf_target_fps, R.string.miuix_perf_integer_fps, preferences.fps),
            metric(R.string.miuix_perf_received_fps, R.string.miuix_perf_fps, fps),
            metric(R.string.miuix_perf_decoded_fps, R.string.miuix_perf_fps, fps),
            metric(R.string.miuix_perf_rendered_fps, R.string.miuix_perf_fps, fps - 0.1),
            metric(R.string.miuix_perf_low_fps, R.string.miuix_perf_fps, fps * 0.92),
            metric(R.string.miuix_perf_client_drops, R.string.miuix_perf_count, 0),
            metric(R.string.miuix_perf_decode_time, R.string.miuix_perf_ms, 2.0),
            metric(R.string.miuix_perf_render_queue, R.string.miuix_perf_ms, 1.7),
            metric(R.string.miuix_perf_screen_refresh, R.string.miuix_perf_hz, 120.0),
            metric(R.string.miuix_perf_battery, R.string.miuix_perf_percent, 85),
        )
        val connection = buildList {
            add(PerformanceMetric(R.string.miuix_perf_profile, getString(profile)))
            val label = if (preferences.adaptiveBitrate) R.string.miuix_stream_bitrate_limit_label else R.string.miuix_perf_requested_bitrate
            add(PerformanceMetric.bitrate(this@StreamMenuTestActivity, label, requestedMbps))
            if (preferences.adaptiveBitrate) {
                add(PerformanceMetric.bitrate(this@StreamMenuTestActivity, R.string.miuix_perf_automatic_bitrate, requestedMbps * 0.95))
            }
            add(PerformanceMetric.bitrate(this@StreamMenuTestActivity, R.string.miuix_perf_received_bitrate, requestedMbps * 0.86))
            add(PerformanceMetric.bitrate(this@StreamMenuTestActivity, R.string.miuix_perf_audio_bitrate, 0.192))
            add(PerformanceMetric.bytes(this@StreamMenuTestActivity, R.string.miuix_perf_video_bytes, 150_000_000))
            add(PerformanceMetric.bytes(this@StreamMenuTestActivity, R.string.miuix_perf_audio_bytes, 1_300_000))
            add(metric(R.string.miuix_perf_loss_rate, R.string.miuix_perf_loss_value, 0, 0.0))
            add(metric(R.string.miuix_perf_rtt, R.string.miuix_perf_integer_ms, 4))
            add(metric(R.string.miuix_perf_jitter, R.string.miuix_perf_integer_ms, 1))
            add(metric(R.string.miuix_perf_assembly, R.string.miuix_perf_ms, 0.5))
            add(metric(R.string.miuix_perf_host_latency, R.string.miuix_perf_host_values, 3.7, 3.1, 8.5))
            add(metric(R.string.miuix_perf_audio_queue, R.string.miuix_perf_integer_ms, 15))
            add(metric(R.string.miuix_perf_duration, R.string.miuix_perf_duration_value, 0, 1, 30))
        }
        performanceOverlay.update(picture, connection, true)
    }

    private fun showMenu() {
        if (dialog != null || editor != null || fullKeyboard != null) return
        virtualKeyboard.releaseAll()
        openButton.isVisible = false
        dialog = StreamMenu.show(
            activity = this,
            zoomModeEnabled = zoomGestures.isZoomModeEnabled,
            appName = "Desktop",
            statisticsVisible = statisticsVisible,
            controlsVisible = controlsVisible,
            controlsMode = virtualController?.controllerMode ?: VirtualController.ControllerMode.Active,
            virtualKeyboardVisible = virtualKeyboard.isVisible,
            touchscreenMode = touchscreenMode,
            nativeTouchSupported = true,
            absoluteMouseMode = absoluteMouseMode,
            inputPreferences = preferences,
            displaySettings = simulatedDisplay,
            adaptiveBitrate = preferences.adaptiveBitrate,
            onDisplayApply = { settings ->
                settings.applyTo(preferences)
                simulatedDisplay = settings
                if (!preferences.stretchVideo) {
                    streamView.setDesiredAspectRatio(settings.width.toDouble() / settings.height)
                }
                updateSimulatedPerformance()
            },
            performanceBar = performanceBar,
            onPerformanceBarChange = {
                performanceBar = it
                refreshPerformanceDisplay()
            },
            onCombo = { _, label ->
                Toast.makeText(this, getString(R.string.miuix_stream_menu_simulated, label), Toast.LENGTH_SHORT).show()
            },
            closeForAction = ::simulateAction,
            onClosed = { action ->
                dialog = null
                if (action == StreamAction.Zoom && !isFinishing && !isDestroyed) {
                    zoomGestures.isZoomModeEnabled = !zoomGestures.isZoomModeEnabled
                    openButton.isVisible = true
                    if (zoomGestures.isZoomModeEnabled) {
                        Toast.makeText(this, R.string.miuix_stream_zoom_hint, Toast.LENGTH_SHORT).show()
                    }
                } else if (action == StreamAction.FullKeyboard && !isFinishing && !isDestroyed) {
                    fullKeyboard = StreamFullKeyboard(this, { code, down ->
                        android.util.Log.d("MoonlightKeys", (if (down) "DOWN " else "UP ") + keyboardCodeName(code))
                    }, {
                        fullKeyboard = null
                        openButton.isVisible = true
                    })
                } else if (action == StreamAction.EditVirtualKeyboard && !isFinishing && !isDestroyed) {
                    val wasVisible = virtualKeyboard.isVisible
                    virtualKeyboard.setShown(true)
                    editor = StreamKeyboardEditor(virtualKeyboard.parent as FrameLayout, virtualKeyboard) { saved ->
                        editor = null
                        virtualKeyboard.setShown(wasVisible || saved)
                        openButton.isVisible = true
                    }
                } else {
                    openButton.isVisible = true
                }
            },
        )
    }

    private fun simulateAction(action: StreamAction): Boolean {
        action.touchscreenMode?.let { touchscreenMode = it }
        when (action) {
            StreamAction.EditVirtualKeyboard, StreamAction.FullKeyboard, StreamAction.Zoom -> return true
            StreamAction.Statistics -> {
                statisticsVisible = !statisticsVisible
                refreshPerformanceDisplay()
            }
            StreamAction.VirtualKeyboard -> virtualKeyboard.setShown(!virtualKeyboard.isVisible)
            StreamAction.Controls -> updateControlsVisibility(!controlsVisible)
            StreamAction.MoveControls -> virtualController?.controllerMode = VirtualController.ControllerMode.MoveButtons
            StreamAction.ResizeControls -> virtualController?.controllerMode = VirtualController.ControllerMode.ResizeButtons
            StreamAction.SaveControls -> virtualController?.controllerMode = VirtualController.ControllerMode.Active
            StreamAction.RelativeMouse -> absoluteMouseMode = false
            StreamAction.AbsoluteMouse -> absoluteMouseMode = true
            StreamAction.Keyboard -> reportAction(R.string.miuix_stream_keyboard)
            StreamAction.Disconnect -> reportAction(R.string.miuix_stream_disconnect)
            else -> Unit
        }
        return false
    }

    private fun reportAction(label: Int) {
        Toast.makeText(this, getString(R.string.miuix_stream_menu_simulated, getString(label)), Toast.LENGTH_SHORT).show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("statisticsVisible", statisticsVisible)
        outState.putBoolean("controlsVisible", controlsVisible)
        outState.putBoolean("virtualKeyboardVisible", virtualKeyboard.isVisible)
        outState.putSerializable("displaySettings", simulatedDisplay)
    }

    override fun onStop() {
        dialog?.dismiss()
        editor?.suspendEditing()
        fullKeyboard?.dismiss()
        virtualKeyboard.releaseAll()
        super.onStop()
    }
}
