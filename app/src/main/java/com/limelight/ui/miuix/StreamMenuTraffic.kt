package com.limelight.ui.miuix

import android.graphics.Paint
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.Network
import android.net.TrafficStats
import android.os.SystemClock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.limelight.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon

internal enum class NetworkActivity { Idle, Receiving, Sending, Both }

internal data class StreamMenuTraffic(
    val bytesPerSecond: Double? = 0.0,
    val mobile: NetworkActivity = NetworkActivity.Idle,
    val wifi: NetworkActivity = NetworkActivity.Idle,
    val wifiNetwork: Network? = null,
)

@Composable
internal fun rememberStreamMenuTraffic(wifiNetwork: Network?, preview: Boolean): StreamMenuTraffic {
    if (preview) return StreamMenuTraffic(2.57 * 1024 * 1024, NetworkActivity.Sending, NetworkActivity.Both)

    val context = LocalContext.current
    val latestWifi by rememberUpdatedState(wifiNetwork)
    val traffic by produceState(StreamMenuTraffic(), context) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        var previous = withContext(Dispatchers.IO) { readTrafficSample(connectivity, latestWifi) }
        var speedBaseline = previous
        while (true) {
            delay(1_000)
            val sample = withContext(Dispatchers.IO) { readTrafficSample(connectivity, latestWifi) }
            val elapsed = sample.timeMillis - speedBaseline.timeMillis
            val bytesPerSecond = if (sample.total == null) {
                null
            } else if (speedBaseline.total == null || elapsed >= 4_000) {
                val delta = speedBaseline.total?.let { sample.total.deltaFrom(it) }
                speedBaseline = sample
                if (delta != null && elapsed > 0) delta.total * 1_000.0 / elapsed else 0.0
            } else {
                value.bytesPerSecond
            }
            value = StreamMenuTraffic(
                bytesPerSecond = bytesPerSecond,
                mobile = networkActivity(sample.mobile, previous.mobile),
                wifi = if (sample.wifiNetwork == previous.wifiNetwork && sample.wifiInterface == previous.wifiInterface) {
                    networkActivity(sample.wifi, previous.wifi)
                } else {
                    NetworkActivity.Idle
                },
                wifiNetwork = sample.wifiNetwork,
            )
            previous = sample
        }
    }
    return if (traffic.wifiNetwork == wifiNetwork) traffic else traffic.copy(wifi = NetworkActivity.Idle)
}

private data class TrafficCounters(val received: Long, val sent: Long) {
    val total get() = received + sent

    fun deltaFrom(previous: TrafficCounters): TrafficCounters? {
        if (received < previous.received || sent < previous.sent) return null
        return TrafficCounters(received - previous.received, sent - previous.sent)
    }
}

private data class TrafficSample(
    val timeMillis: Long,
    val total: TrafficCounters?,
    val mobile: TrafficCounters?,
    val wifi: TrafficCounters?,
    val wifiNetwork: Network?,
    val wifiInterface: String?,
)

private fun readTrafficSample(connectivity: ConnectivityManager?, wifi: Network?): TrafficSample {
    val total = trafficCounters(TrafficStats.getTotalRxBytes(), TrafficStats.getTotalTxBytes())
    val loopback = interfaceCounters("lo")
    val wifiInterface = wifi?.let { connectivity?.getLinkProperties(it)?.interfaceName }
    return TrafficSample(
        timeMillis = SystemClock.elapsedRealtime(),
        total = if (loopback != null) total?.deltaFrom(loopback) ?: total else total,
        mobile = trafficCounters(TrafficStats.getMobileRxBytes(), TrafficStats.getMobileTxBytes()),
        wifi = wifiInterface?.let(::interfaceCounters),
        wifiNetwork = wifi,
        wifiInterface = wifiInterface,
    )
}

private fun interfaceCounters(name: String): TrafficCounters? = try {
    trafficCounters(TrafficStats.getRxBytes(name), TrafficStats.getTxBytes(name))
} catch (_: SecurityException) {
    null
}

private fun trafficCounters(received: Long, sent: Long): TrafficCounters? =
    if (received >= 0 && sent >= 0) TrafficCounters(received, sent) else null

private fun networkActivity(current: TrafficCounters?, previous: TrafficCounters?): NetworkActivity {
    val delta = previous?.let { current?.deltaFrom(it) } ?: return NetworkActivity.Idle
    return when {
        delta.received > 0 && delta.sent > 0 -> NetworkActivity.Both
        delta.received > 0 -> NetworkActivity.Receiving
        delta.sent > 0 -> NetworkActivity.Sending
        else -> NetworkActivity.Idle
    }
}

@Composable
internal fun NetworkActivityIcon(activity: NetworkActivity, tint: Color, modifier: Modifier = Modifier) {
    val (icon, description) = when (activity) {
        NetworkActivity.Idle -> return
        NetworkActivity.Receiving -> R.drawable.stream_status_traffic_in to R.string.miuix_stream_traffic_receiving
        NetworkActivity.Sending -> R.drawable.stream_status_traffic_out to R.string.miuix_stream_traffic_sending
        NetworkActivity.Both -> R.drawable.stream_status_traffic_inout to R.string.miuix_stream_traffic_both
    }
    Icon(painterResource(icon), stringResource(description), modifier, tint = tint)
}

@Composable
internal fun NetworkSpeedIndicator(bytesPerSecond: Double, tint: Color) {
    val kilobytes = bytesPerSecond / 1024
    val showMegabytes = kilobytes >= 999
    val speed = if (showMegabytes) kilobytes / 1024 else kilobytes
    val number = when {
        speed < 10 -> "%.2f".format(speed)
        speed < 100 -> "%.1f".format(speed)
        else -> "%.0f".format(speed)
    }
    val unit = stringResource(
        if (showMegabytes) R.string.miuix_stream_speed_megabytes else R.string.miuix_stream_speed_kilobytes,
    )
    val description = stringResource(R.string.miuix_stream_network_speed, number, unit)

    Spacer(
        Modifier.size(width = 24.dp, height = 20.dp)
            .semantics { contentDescription = description }
            .drawWithCache {
                val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = speedTypeface
                    textSize = 7.dp.toPx()
                    textAlign = Paint.Align.CENTER
                    color = tint.toArgb()
                }
                val unitPaint = Paint(numberPaint).apply { textSize = 6.4.dp.toPx() }
                val numberMetrics = numberPaint.fontMetrics
                val unitMetrics = unitPaint.fontMetrics
                val numberBaseline = (size.height - numberMetrics.top - numberMetrics.bottom) / 2f -
                    4.6.dp.roundToPx()
                val unitBaseline = (size.height - unitMetrics.top - unitMetrics.bottom) / 2f +
                    3.8.dp.roundToPx()
                onDrawBehind {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawText(number, size.width / 2f, numberBaseline, numberPaint)
                        canvas.nativeCanvas.drawText(unit, size.width / 2f, unitBaseline, unitPaint)
                    }
                }
            },
    )
}

private val speedTypeface by lazy { Typeface.create("mipro-bold", Typeface.BOLD) }
