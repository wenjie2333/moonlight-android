package com.limelight.preferences

import androidx.core.content.edit

import android.content.Context
import androidx.annotation.StringRes
import com.limelight.R

data class StreamPerformanceBarOptions(
    val enabled: Boolean = false,
    val metrics: Set<Metric> = defaultMetrics,
) {
    val isVisible: Boolean get() = enabled && metrics.isNotEmpty()

    enum class Metric(@StringRes val label: Int) {
        RENDERED_FPS(R.string.miuix_perf_rendered_fps),
        RTT(R.string.miuix_perf_rtt),
        VIDEO_BITRATE(R.string.miuix_perf_received_bitrate),
        RESOLUTION(R.string.miuix_perf_resolution),
        CODEC(R.string.miuix_perf_codec),
        TARGET_FPS(R.string.miuix_perf_target_fps),
        RECEIVED_FPS(R.string.miuix_perf_received_fps),
        DECODED_FPS(R.string.miuix_perf_decoded_fps),
        LOW_FPS(R.string.miuix_perf_low_fps),
        VIDEO_TOTAL(R.string.miuix_perf_video_bytes),
        AUDIO_BITRATE(R.string.miuix_perf_audio_bitrate),
        AUDIO_TOTAL(R.string.miuix_perf_audio_bytes),
        NETWORK_DROPS(R.string.miuix_perf_loss_rate),
        CLIENT_DROPS(R.string.miuix_perf_client_drops),
        JITTER(R.string.miuix_perf_jitter),
        FRAME_ASSEMBLY(R.string.miuix_perf_assembly),
        HOST_LATENCY(R.string.miuix_perf_host_latency),
        DECODE_TIME(R.string.miuix_perf_decode_time),
        RENDER_QUEUE(R.string.miuix_perf_render_queue),
        AUDIO_QUEUE(R.string.miuix_perf_audio_queue),
        REFRESH_RATE(R.string.miuix_perf_screen_refresh),
        BATTERY(R.string.miuix_perf_battery),
        DURATION(R.string.miuix_perf_duration),
    }

    fun save(context: Context) {
        context.getSharedPreferences("stream_menu", Context.MODE_PRIVATE).edit {
            putBoolean(ENABLED_KEY, enabled)
            putStringSet(METRICS_KEY, metrics.mapTo(mutableSetOf()) { it.name })
        }
    }

    companion object {
        private const val ENABLED_KEY = "performance_bar_enabled"
        private const val METRICS_KEY = "performance_bar_metrics"
        private val defaultMetrics = setOf(Metric.RENDERED_FPS, Metric.RTT, Metric.VIDEO_BITRATE)

        @JvmStatic
        fun read(context: Context): StreamPerformanceBarOptions {
            val preferences = context.getSharedPreferences("stream_menu", Context.MODE_PRIVATE)
            val savedMetrics = preferences.getStringSet(METRICS_KEY, null)
            return StreamPerformanceBarOptions(
                enabled = preferences.getBoolean(ENABLED_KEY, false),
                metrics = savedMetrics?.let { saved ->
                    Metric.entries.filterTo(mutableSetOf()) { it.name in saved }
                } ?: defaultMetrics,
            )
        }
    }
}
