package com.limelight.nvstream.http

import android.os.SystemClock
import com.limelight.LimeLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.function.Supplier

class StreamBitrateSession(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
    val settingKbps: Int,
    val automatic: Boolean,
) {
    data class Feedback(
        val sampledAtMs: Long,
        val packetLossPercent: Float,
        val roundTripMs: Int,
        val decodedFps: Float,
        val totalDrops: Long,
    )

    private var job: Job? = null
    @Volatile private var stopped = false
    @Volatile private var currentKbps = settingKbps
    @Volatile private var configured = false

    val activeAutomaticBitrateKbps: Int
        get() = if (configured && !stopped) currentKbps else 0

    fun isSupported(): Boolean =
        request("api/abr/capabilities")?.optBoolean("supported") == true

    fun start(initialKbps: Int, feedbackSource: Supplier<Feedback?>, onUnavailable: Runnable) {
        if (!automatic || stopped) return
        job = CoroutineScope(Dispatchers.IO).launch {
            var lastSampleMs = 0L
            var reportedDrops = 0L
            var failures = 0
            var interrupted = false
            var enabled = false
            while (isActive) {
                delay(if (interrupted) 3000L else 1000L)
                if (!enabled) {
                    enabled = configure(settingKbps, initialKbps)
                    if (!isActive) return@launch
                    if (!enabled) {
                        if (++failures >= 4 && !interrupted) {
                            interrupted = true
                            onUnavailable.run()
                        }
                        continue
                    }
                    failures = 0
                }

                val sample = feedbackSource.get() ?: continue
                if (SystemClock.uptimeMillis() - sample.sampledAtMs > 2500) {
                    configured = false
                    continue
                }
                if (sample.sampledAtMs <= lastSampleMs) continue
                lastSampleMs = sample.sampledAtMs
                val accepted = sendFeedback(sample, sample.totalDrops - reportedDrops)
                if (!isActive) return@launch
                if (accepted) {
                    if (interrupted) LimeLog.info("Adaptive bitrate feedback restored")
                    reportedDrops = sample.totalDrops
                    configured = true
                    interrupted = false
                    failures = 0
                } else if (++failures >= 3) {
                    configured = false
                    enabled = false
                    if (!interrupted) onUnavailable.run()
                    interrupted = true
                }
            }
        }
    }

    private fun configure(maxKbps: Int, fallbackKbps: Int): Boolean {
        val configuration = JSONObject()
            .put("enabled", true)
            .put("minBitrate", 500)
            .put("maxBitrate", maxKbps)
            .put("mode", "balanced")
        val result = request("api/abr", configuration)
        if (result?.optBoolean("success") != true || !result.optBoolean("enabled", true) ||
            !result.optBoolean("bitrateApplied", true)) return false
        currentKbps = result.optInt("initialBitrate", fallbackKbps.coerceAtMost(maxKbps))
        LimeLog.info("Adaptive bitrate configured: ${currentKbps} Kbps, ceiling ${result.optInt("maxBitrate", maxKbps)} Kbps")
        return true
    }

    private fun sendFeedback(sample: Feedback, droppedFrames: Long): Boolean {
        val feedback = JSONObject()
            .put("packetLoss", sample.packetLossPercent.toDouble())
            .put("rttMs", sample.roundTripMs)
            .put("decodeFps", sample.decodedFps.toDouble())
            .put("droppedFrames", droppedFrames.coerceIn(0L, Int.MAX_VALUE.toLong()))
            .put("currentBitrate", currentKbps)
        val result = request("api/abr/feedback", feedback)
        if (result == null || result.has("error") || !result.optBoolean("success", true) ||
            !result.optBoolean("bitrateApplied", result.has("newBitrate"))) return false
        // Foundation applies the new bitrate itself before returning the response.
        val next = result.optInt("newBitrate", currentKbps)
        if (next > 0 && next != currentKbps) {
            currentKbps = next
            LimeLog.info("Adaptive bitrate set to ${currentKbps} Kbps")
        }
        return true
    }

    fun stop() {
        stopped = true
        job?.cancel()
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
    }

    private fun request(path: String, payload: JSONObject? = null): JSONObject? {
        val url = baseUrl.newBuilder().addPathSegments(path).build()
        val request = Request.Builder().url(url).apply {
            if (payload != null) post(payload.toString().toRequestBody("application/json".toMediaType()))
        }.build()
        val body = execute(request) ?: return null
        return try {
            JSONObject(body)
        } catch (_: JSONException) {
            null
        }
    }

    private fun execute(request: Request): String? {
        if (stopped) return null
        return try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body.string() else null
            }
        } catch (_: IOException) {
            null
        }
    }
}
