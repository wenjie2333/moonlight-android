package com.limelight.streaming

import android.content.Context
import android.os.Bundle
import androidx.core.os.BundleCompat
import androidx.core.view.doOnLayout
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.ui.StreamView
import com.limelight.ui.StreamZoomGestureView
import java.io.Serializable

/** Shared by streams opened from the same host's app list. Holds no activity or view references. */
class StreamSessionSettings private constructor(
    val preferences: PreferenceConfiguration,
    private val hostId: String?,
) : Serializable {
    // The decoder may fall back to balanced pacing for a particular FPS and display.
    private val requestedFramePacing = preferences.framePacing
    var bindingsVisible = false
        private set
    private var zoomEnabled = false
    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f

    fun capture(bindingsVisible: Boolean, view: StreamView, zoom: StreamZoomGestureView) {
        this.bindingsVisible = bindingsVisible
        zoomEnabled = zoom.isZoomModeEnabled
        if (view.width > 0 && view.height > 0) {
            scale = view.scaleX
            offsetX = view.x / view.width
            offsetY = view.y / view.height
        }
    }

    fun save(state: Bundle) {
        state.putSerializable(KEY, this)
    }

    fun restoreZoom(view: StreamView, zoom: StreamZoomGestureView) {
        zoom.isZoomModeEnabled = zoomEnabled
        if (scale > 1f) view.doOnLayout {
            view.setVideoZoom(scale, 0f, 0f)
            view.setVideoOffset(offsetX * view.width, offsetY * view.height)
        }
    }

    companion object {
        private const val KEY = "StreamSessionSettings"

        // Main thread only. Game.finish() skips onSaveInstanceState when returning to AppView.
        private var current: StreamSessionSettings? = null

        private fun saved(state: Bundle?, hostId: String?) =
            state?.let { BundleCompat.getSerializable(it, KEY, StreamSessionSettings::class.java) }
                ?.takeIf { it.hostId == hostId }

        @JvmStatic
        fun restore(context: Context, state: Bundle?, hostId: String? = null): StreamSessionSettings {
            val session = saved(state, hostId)
                ?: current?.takeIf { it.hostId == hostId }
                ?: StreamSessionSettings(PreferenceConfiguration.readPreferences(context), hostId)
            session.preferences.framePacing = session.requestedFramePacing
            if (hostId != null) current = session
            return session
        }

        @JvmStatic
        fun saveAppList(state: Bundle, hostId: String) {
            current?.takeIf { it.hostId == hostId }?.save(state)
        }

        @JvmStatic
        fun restoreAppList(state: Bundle?, hostId: String) {
            // After process death the restored Game may already have newer settings than AppView.
            if (current == null) current = saved(state, hostId)
        }

        @JvmStatic
        fun clear() {
            current = null
        }
    }
}
