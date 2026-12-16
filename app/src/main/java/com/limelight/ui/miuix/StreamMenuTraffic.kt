package com.limelight.ui.miuix

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.TrafficStats
import android.os.SystemClock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.limelight.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun rememberNetworkSpeed(preview: Boolean): Double {
    if (preview) return 2.57 * 1024 * 1024
    val speed by produceState(0.0) {
        var previous = withContext(Dispatchers.IO) { readTrafficCounters() }
        var lastTime = SystemClock.elapsedRealtime()
        while (true) {
            delay(1_000)
            val current = withContext(Dispatchers.IO) { readTrafficCounters() }
            val now = SystemClock.elapsedRealtime()
            val delta = previous?.let { current?.deltaFrom(it) }
            value = if (delta == null || now <= lastTime) 0.0 else delta.total * 1_000.0 / (now - lastTime)
            previous = current
            lastTime = now
        }
    }
    return speed
}

private data class TrafficCounters(val received: Long, val sent: Long) {
    val total get() = received + sent

    fun deltaFrom(previous: TrafficCounters): TrafficCounters? {
        if (received < previous.received || sent < previous.sent) return null
        return TrafficCounters(received - previous.received, sent - previous.sent)
    }
}

private fun readTrafficCounters(): TrafficCounters? {
    val total = trafficCounters(TrafficStats.getTotalRxBytes(), TrafficStats.getTotalTxBytes()) ?: return null
    return interfaceCounters("lo")?.let { total.deltaFrom(it) } ?: total
}

private fun interfaceCounters(name: String): TrafficCounters? = try {
    trafficCounters(TrafficStats.getRxBytes(name), TrafficStats.getTxBytes(name))
} catch (_: SecurityException) {
    null
}

private fun trafficCounters(received: Long, sent: Long): TrafficCounters? =
    if (received >= 0 && sent >= 0) TrafficCounters(received, sent) else null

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
        Modifier.size(width = 20.dp, height = 12.dp)
            .semantics { contentDescription = description }
            .drawWithCache {
                val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = speedTypeface
                    textSize = 7.dp.toPx()
                    textAlign = Paint.Align.CENTER
                    color = tint.toArgb()
                }
                val unitPaint = Paint(numberPaint).apply { textSize = 6.4.dp.toPx() }
                // Align the visible glyphs with the top and bottom of the 12 dp signal bars.
                val bounds = Rect()
                if (numberPaint.measureText(number) > size.width) {
                    numberPaint.textSize *= size.width / numberPaint.measureText(number)
                }
                numberPaint.getTextBounds(number, 0, number.length, bounds)
                val numberBaseline = -bounds.top.toFloat()
                unitPaint.getTextBounds(unit, 0, unit.length, bounds)
                val unitBaseline = size.height - bounds.bottom
                onDrawBehind {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.drawText(number, size.width / 2f, numberBaseline, numberPaint)
                        canvas.nativeCanvas.drawText(unit, size.width / 2f, unitBaseline, unitPaint)
                    }
                }
            },
    )
}

private val speedTypeface by lazy { Typeface.DEFAULT_BOLD }
