package com.limelight.streaming

import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Parcel
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.preferences.HdrLuminance
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.preferences.StreamDisplaySettings
import com.limelight.ui.StreamView
import com.limelight.ui.StreamZoomGestureView
import org.junit.Assert.*
import org.junit.Test

class StreamSessionSettingsDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun FrameLayout.layoutViewport(width: Int, height: Int) {
        measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        layout(0, 0, width, height)
    }

    private fun roundTrip(state: Bundle): Bundle {
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(state)
            parcel.setDataPosition(0)
            return checkNotNull(parcel.readBundle(StreamSessionSettings::class.java.classLoader))
        } finally {
            parcel.recycle()
        }
    }

    @Test fun reconnectRestoresSessionWithoutReadingGlobalPreferences() {
        val global = PreferenceConfiguration.readPreferences(context)
        val session = StreamSessionSettings.restore(context, null)
        val display = StreamDisplaySettings(1600, 900, 73, 29_500, PreferenceConfiguration.ResolutionSource.CUSTOM)
        val luminance = HdrLuminance.create(1200f, 500f, 0.01f)
        session.preferences.apply {
            display.applyTo(this, mobile = false)
            mobileBitrate = 8_000
            autoReconnect = false
            touchscreenMode = PreferenceConfiguration.TouchscreenMode.TRACKPAD_GESTURES
            enablePerfOverlay = true
            onscreenController = true
            hdrLuminance = luminance
            framePacing = PreferenceConfiguration.FRAME_PACING_BALANCED
        }
        val noReads = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                error("Unexpected preference read during reconnect: $name")
        }
        val state = Bundle()
        instrumentation.runOnMainSync {
            val view = StreamView(context)
            FrameLayout(context).apply { addView(view) }.layoutViewport(800, 450)
            view.setVideoZoom(2f, 400f, 225f)
            assertEquals(-400f, view.x, 0.01f)
            val zoom = StreamZoomGestureView(context, null).apply { bind(view); isZoomModeEnabled = true }
            session.capture(true, view, zoom)
            session.save(state)
        }
        val restored = StreamSessionSettings.restore(noReads, roundTrip(state))
        assertTrue(restored.bindingsVisible)
        restored.preferences.run {
            assertEquals(display, StreamDisplaySettings(this, bitrate))
            assertEquals(8_000, mobileBitrate)
            assertFalse(autoReconnect)
            assertEquals(PreferenceConfiguration.TouchscreenMode.TRACKPAD_GESTURES, touchscreenMode)
            assertTrue(enablePerfOverlay && onscreenController)
            assertEquals(luminance, hdrLuminance)
            assertEquals(global.audioConfiguration, audioConfiguration)
            assertEquals(global.framePacing, framePacing)
        }
        instrumentation.runOnMainSync {
            val view = StreamView(context)
            val frame = FrameLayout(context).apply { addView(view) }
            val zoom = StreamZoomGestureView(context, null).apply { bind(view) }
            restored.restoreZoom(view, zoom)
            frame.layoutViewport(1600, 900)
            assertTrue(zoom.isZoomModeEnabled)
            assertEquals(2f, view.scaleX, 0.01f)
            assertEquals(-800f, view.x, 0.01f)
            assertEquals(-450f, view.y, 0.01f)
        }
        val fresh = StreamSessionSettings.restore(context, Bundle())
        assertFalse(fresh.bindingsVisible)
        fresh.preferences.run {
            assertEquals(StreamDisplaySettings(global, global.bitrate), StreamDisplaySettings(this, bitrate))
            assertEquals(global.touchscreenMode, touchscreenMode)
            assertEquals(global.onscreenController, onscreenController)
            assertEquals(global.autoReconnect, autoReconnect)
        }
    }

    @Test fun appListSurvivesProcessRecreationWithoutOverwritingNewerSettingsOrLeakingToOtherHosts() {
        val global = PreferenceConfiguration.readPreferences(context)
        val noReads = object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                error("Unexpected preference read on the same host: $name")
        }
        instrumentation.runOnMainSync {
            try {
                val first = StreamSessionSettings.restore(context, null, "host-a")
                first.preferences.fps = 73
                val state = Bundle()
                StreamSessionSettings.saveAppList(state, "host-a")
                val savedList = roundTrip(state)
                StreamSessionSettings.clear()
                StreamSessionSettings.restoreAppList(savedList, "host-a")
                val next = StreamSessionSettings.restore(noReads, null, "host-a")
                assertEquals(73, next.preferences.fps)
                next.preferences.fps = 89
                StreamSessionSettings.restoreAppList(roundTrip(state), "host-a")
                assertEquals(89, StreamSessionSettings.restore(noReads, null, "host-a").preferences.fps)
                assertEquals(global.fps, StreamSessionSettings.restore(context, null).preferences.fps)
                assertEquals(global.fps, StreamSessionSettings.restore(context, savedList, "host-b").preferences.fps)
            } finally {
                StreamSessionSettings.clear()
            }
        }
    }

    @Test fun displayReconnectAppliesOnlyOnceWhileResumed() {
        var resumed = false
        val events = mutableListOf<String>()
        val retry = StreamReconnectController(null, { resumed }, { events.add("recreate") })
        assertFalse(retry.reconnectNow { events.add("paused") })
        assertFalse(retry.pending())
        resumed = true
        assertTrue(retry.reconnectNow { events.add("apply") })
        assertFalse(retry.reconnectNow { events.add("duplicate") })
        assertEquals(listOf("apply", "recreate"), events)
        assertEquals(1, retry.savedAttempt(false))
        retry.cancel()
        assertFalse(retry.pending())
    }
}
