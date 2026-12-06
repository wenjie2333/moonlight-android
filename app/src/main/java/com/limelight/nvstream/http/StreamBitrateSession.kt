package com.limelight.nvstream.http

import android.os.SystemClock
import com.limelight.LimeLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONException
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.util.function.Supplier

interface StreamBitrateControl {
    val settingKbps: Int
    val maximumKbps: Int
    val automatic: Boolean
    suspend fun apply(kbps: Int): Boolean
}

class StreamBitrateSession(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
    private val clientName: String,
    initialSetting: Int,
    override val automatic: Boolean,
) : StreamBitrateControl {
    data class Feedback(
        val sampledAtMs: Long,
        val frameLossPercent: Float,
        val roundTripMs: Int,
        val receivedFps: Float,
        val lostFrames: Int,
    )

    private var job: Job? = null
    private val requests = Mutex()
    @Volatile private var stopped = false
    @Volatile override var settingKbps = initialSetting
        private set
    override val maximumKbps = if (automatic) 1_000_000 else 800_000
    @Volatile private var currentKbps = initialSetting
    @Volatile private var configured = false

    val activeAutomaticBitrateKbps: Int
        get() = if (configured) currentKbps else 0

    fun isSupported(): Boolean =
        request("api/abr/capabilities")?.optBoolean("supported") == true

    fun start(initialKbps: Int, feedbackSource: Supplier<Feedback?>, onUnavailable: Runnable) {
        if (!automatic || stopped) return
        job = CoroutineScope(Dispatchers.IO).launch {
            var enabled = false
            for (attempt in 1..4) {
                delay(1000)
                enabled = requests.withLock { configured || configure(settingKbps, initialKbps) }
                if (enabled) break
            }
            if (!isActive) return@launch
            if (!enabled) {
                LimeLog.warning("Adaptive bitrate could not be enabled for the current stream")
                onUnavailable.run()
            }

            var lastSampleMs = 0L
            var failures = 0
            while (isActive) {
                delay(1000)
                val sample = feedbackSource.get() ?: continue
                if (sample.sampledAtMs <= lastSampleMs ||
                    SystemClock.uptimeMillis() - sample.sampledAtMs > 2500
                ) continue
                lastSampleMs = sample.sampledAtMs
                val accepted = requests.withLock {
                    // An adjustment from the menu can enable ABR after the startup retries expire.
                    if (!configured) return@withLock true
                    sendFeedback(sample)
                }
                if (!isActive) return@launch
                if (!accepted) {
                    if (++failures == 3) onUnavailable.run()
                } else {
                    failures = 0
                }
            }
        }
    }

    override suspend fun apply(kbps: Int): Boolean = withContext(Dispatchers.IO) {
        requests.withLock {
            if (stopped || kbps !in 500..maximumKbps) return@withLock false
            val accepted = if (automatic) configure(kbps, currentKbps) else setFixedBitrate(kbps)
            if (accepted) settingKbps = kbps
            accepted
        }
    }

    private fun configure(maxKbps: Int, fallbackKbps: Int): Boolean {
        val configuration = JSONObject()
            .put("enabled", true)
            .put("minBitrate", 500)
            .put("maxBitrate", maxKbps)
            .put("mode", "balanced")
        val result = request("api/abr", configuration)
        if (result?.optBoolean("success") != true || !result.optBoolean("bitrateApplied", true)) return false
        currentKbps = result.optInt("initialBitrate", fallbackKbps.coerceAtMost(maxKbps))
        configured = true
        LimeLog.info("Adaptive bitrate configured: ${currentKbps} Kbps, ceiling ${result.optInt("maxBitrate", maxKbps)} Kbps")
        return true
    }

    private fun sendFeedback(sample: Feedback): Boolean {
        // Use loss of complete video frames as the signal available in Moonlight's decoder.
        val feedback = JSONObject()
            .put("packetLoss", sample.frameLossPercent.toDouble())
            .put("rttMs", sample.roundTripMs)
            .put("decodeFps", sample.receivedFps.toDouble())
            .put("droppedFrames", sample.lostFrames)
            .put("currentBitrate", currentKbps)
        val result = request("api/abr/feedback", feedback)
        if (result == null || !result.optBoolean("bitrateApplied", true)) return false
        // Foundation applies the new bitrate itself before returning the response.
        val next = result.optInt("newBitrate", currentKbps)
        if (next > 0 && next != currentKbps) {
            currentKbps = next
            LimeLog.info("Adaptive bitrate set to ${currentKbps} Kbps")
        }
        return true
    }

    private fun setFixedBitrate(kbps: Int): Boolean {
        val url = baseUrl.newBuilder().addPathSegment("bitrate")
            .addQueryParameter("clientname", clientName)
            .addQueryParameter("bitrate", kbps.toString())
            .build()
        val xml = execute(Request.Builder().url(url).build()) ?: return false
        return try {
            NvHTTP.getXmlString(xml, "bitrate", true) == "1"
        } catch (_: IOException) {
            false
        } catch (_: XmlPullParserException) {
            false
        }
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
