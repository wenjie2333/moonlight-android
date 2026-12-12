package com.limelight.ui.miuix

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.BlendMode as AndroidBlendMode
import android.graphics.Color as AndroidColor
import android.graphics.ColorSpace
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.icu.text.DateFormat as IcuDateFormat
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.limelight.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Calendar
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
internal fun StreamMenuStatusBar() {
    val context = LocalContext.current
    val preview = LocalInspectionMode.current
    val clockAndMobile by produceState(
        initialValue = if (preview) ClockAndMobile("16:08", mobileLevel = 3) else ClockAndMobile(""),
        context,
        preview,
    ) {
        if (preview) return@produceState
        while (true) {
            value = withContext(Dispatchers.IO) { readClockAndMobile(context) }
            delay(2_000 - System.currentTimeMillis().mod(2_000L))
        }
    }
    val mobileNetwork = if (preview) MobileNetworkBadge.Nr else rememberMobileNetwork(context, clockAndMobile.subscriptionId)
    val wifi = if (preview) WifiStatus(3, 7, null) else rememberWifiStatus(context.applicationContext)
    val battery = if (preview) BatteryStatus(76, false) else rememberBatteryStatus(context.applicationContext)
    val lightSurface = MiuixTheme.colorScheme.surface.luminance() > 0.5f
    // Black at 194/255 opacity composites to #3D3D3D on a pure white surface.
    val iconColor = if (lightSurface) Color(0xC2000000) else Color.White
    val numberTint = if (lightSurface) Color(0x1AFFFFFF) else Color(0x1A000000)
    val clockStyle = MiuixTheme.textStyles.title4.copy(lineHeight = TextUnit.Unspecified)
    val clockAutoSize = with(LocalDensity.current) {
        TextAutoSize.StepBased(minFontSize = 8.dp.toSp(), maxFontSize = 12.dp.toSp())
    }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).height(20.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                clockAndMobile.time,
                style = clockStyle,
                autoSize = clockAutoSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // The HyperOS drawables already carry the visual spacing inside their bounds.
        Row(verticalAlignment = Alignment.CenterVertically) {
            val mobileLevel = clockAndMobile.mobileLevel
            val traffic = rememberStreamMenuTraffic(wifi?.network, preview)
            traffic.bytesPerSecond?.let { NetworkSpeedIndicator(it, iconColor) }
            if (clockAndMobile.airplaneMode) {
                Icon(
                    painterResource(R.drawable.stream_status_airplane),
                    stringResource(R.string.miuix_stream_airplane_mode),
                    tint = iconColor,
                )
            } else if (mobileLevel != null) {
                MobileSignalIcon(mobileLevel, mobileNetwork, traffic.mobile, iconColor)
            }
            if (wifi != null) {
                WifiSignalIcon(wifi, traffic.wifi, iconColor)
            }
            if (battery != null) BatteryIcon(battery, iconColor, numberTint)
        }
    }
}


private data class ClockAndMobile(
    val time: String,
    val mobileLevel: Int? = null,
    val airplaneMode: Boolean = false,
    val subscriptionId: Int? = null,
)

private fun readClockAndMobile(context: Context): ClockAndMobile {
    val time = formatStreamClock(context)
    val airplaneMode = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
    if (airplaneMode) return ClockAndMobile(time, airplaneMode = true)

    val subscriptionId = SubscriptionManager.getActiveDataSubscriptionId()
        .takeIf(SubscriptionManager::isValidSubscriptionId)
        ?: SubscriptionManager.getDefaultSubscriptionId()
    val mobileLevel = if (SubscriptionManager.isValidSubscriptionId(subscriptionId)) {
        try {
            val phone = context.getSystemService(TelephonyManager::class.java)
                ?.createForSubscriptionId(subscriptionId)
            phone?.let { (it.signalStrength?.level ?: 0).coerceIn(mobileIcons.indices) }
        } catch (_: SecurityException) {
            null
        } catch (_: UnsupportedOperationException) {
            null
        }
    } else {
        null
    }
    return ClockAndMobile(time, mobileLevel, subscriptionId = subscriptionId.takeIf { mobileLevel != null })
}

private fun formatStreamClock(context: Context): String {
    val now = Calendar.getInstance()
    if (DateFormat.is24HourFormat(context)) {
        return DateFormat.getTimeFormat(context).format(now.time)
    }
    val locale = context.resources.configuration.locales[0]
    if (locale.language != "zh") {
        return IcuDateFormat.getInstanceForSkeleton("Bhm", locale).format(now.time)
    }

    val period = when (now.get(Calendar.HOUR_OF_DAY)) {
        0 -> 0
        in 1..5 -> 1
        in 6..11 -> 2
        12 -> 3
        in 13..17 -> 4
        18 -> 5
        else -> 6
    }
    val label = context.resources.getStringArray(R.array.miuix_stream_clock_periods)[period]
    return label + DateFormat.format("h:mm", now)
}

@Composable
private fun rememberMobileNetwork(context: Context, subscriptionId: Int?): MobileNetworkBadge? {
    var badge by remember(context, subscriptionId) { mutableStateOf<MobileNetworkBadge?>(null) }
    DisposableEffect(context, subscriptionId) {
        val phone = subscriptionId?.let {
            context.getSystemService(TelephonyManager::class.java)?.createForSubscriptionId(it)
        }
        if (phone == null) return@DisposableEffect onDispose {}

        val callback = object : TelephonyCallback(), TelephonyCallback.DisplayInfoListener {
            override fun onDisplayInfoChanged(info: TelephonyDisplayInfo) {
                badge = info.toNetworkBadge()
            }
        }
        try {
            phone.registerTelephonyCallback(context.mainExecutor, callback)
        } catch (_: SecurityException) {
            return@DisposableEffect onDispose {}
        } catch (_: IllegalStateException) {
            return@DisposableEffect onDispose {}
        } catch (_: UnsupportedOperationException) {
            return@DisposableEffect onDispose {}
        }
        onDispose { phone.unregisterTelephonyCallback(callback) }
    }
    return badge
}

private enum class MobileNetworkBadge(val label: String) {
    Gprs("G"),
    Edge("E"),
    Cdma("1X"),
    Umts("3G"),
    Hspa("H"),
    HspaPlus("H+"),
    Lte("4G"),
    LtePlus("4G+"),
    Nr("5G"),
    NrAdvanced("5G+"),
}

@Suppress("DEPRECATION") // Older modem stacks can still report these network types.
private fun TelephonyDisplayInfo.toNetworkBadge(): MobileNetworkBadge? {
    when (overrideNetworkType) {
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED,
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA_MMWAVE -> return MobileNetworkBadge.NrAdvanced
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> return MobileNetworkBadge.Nr
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA,
        TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> return MobileNetworkBadge.LtePlus
    }
    return when (networkType) {
        TelephonyManager.NETWORK_TYPE_NR -> MobileNetworkBadge.Nr
        TelephonyManager.NETWORK_TYPE_LTE -> MobileNetworkBadge.Lte
        TelephonyManager.NETWORK_TYPE_HSPAP -> MobileNetworkBadge.HspaPlus
        TelephonyManager.NETWORK_TYPE_HSDPA,
        TelephonyManager.NETWORK_TYPE_HSUPA,
        TelephonyManager.NETWORK_TYPE_HSPA -> MobileNetworkBadge.Hspa
        TelephonyManager.NETWORK_TYPE_UMTS,
        TelephonyManager.NETWORK_TYPE_TD_SCDMA,
        TelephonyManager.NETWORK_TYPE_EVDO_0,
        TelephonyManager.NETWORK_TYPE_EVDO_A,
        TelephonyManager.NETWORK_TYPE_EVDO_B,
        TelephonyManager.NETWORK_TYPE_EHRPD -> MobileNetworkBadge.Umts
        TelephonyManager.NETWORK_TYPE_EDGE -> MobileNetworkBadge.Edge
        TelephonyManager.NETWORK_TYPE_CDMA,
        TelephonyManager.NETWORK_TYPE_1xRTT -> MobileNetworkBadge.Cdma
        TelephonyManager.NETWORK_TYPE_GPRS,
        TelephonyManager.NETWORK_TYPE_GSM,
        TelephonyManager.NETWORK_TYPE_IDEN -> MobileNetworkBadge.Gprs
        else -> null
    }
}

@Composable
private fun MobileSignalIcon(level: Int, network: MobileNetworkBadge?, activity: NetworkActivity, tint: Color) {
    val bars = painterResource(mobileIcons[level])
    if (network == null) {
        Box {
            NetworkActivityIcon(activity, tint)
            Icon(bars, stringResource(R.string.miuix_stream_mobile_signal, level),
                Modifier.absolutePadding(left = 4.dp), tint = tint)
        }
        return
    }

    val label = network.label
    val description = stringResource(R.string.miuix_stream_mobile_signal_with_type, label, level)
    val density = LocalDensity.current
    val paint = remember(density, tint) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = networkTypeface
            textSize = with(density) { 7.16.dp.roundToPx().toFloat() }
            color = tint.toArgb()
        }
    }
    val bounds = remember(label, paint) {
        Rect().also { paint.getTextBounds(label, 0, label.length, it) }
    }
    val labelWidth = ceil(paint.measureText(label)).toInt()
    val leftInset = with(density) {
        // SystemUI anchors the badge over the first bar and bounds overlap for wider labels.
        val endMargin = maxOf(-labelWidth / 2 - 1.8.dp.roundToPx(), -10.7.dp.roundToPx())
        (labelWidth + endMargin).toDp().coerceAtLeast(4.dp)
    }
    Box(
        Modifier.semantics {
            role = Role.Image
            contentDescription = description
        },
    ) {
        Icon(bars, null, Modifier.absolutePadding(left = leftInset), tint = tint)
        NetworkActivityIcon(activity, tint, Modifier.absoluteOffset(x = leftInset - 4.dp))
        Spacer(Modifier.matchParentSize().drawWithCache {
            val baseline = 4.8.dp.roundToPx() + (-bounds.top + 1) / 2f
            onDrawBehind {
                drawIntoCanvas { it.nativeCanvas.drawText(label, 0f, baseline, paint) }
            }
        })
    }
}

private data class WifiStatus(val level: Int, val generation: Int?, val network: Network?)

@Composable
private fun rememberWifiStatus(context: Context): WifiStatus? {
    var status by remember(context) { mutableStateOf<WifiStatus?>(null) }
    DisposableEffect(context) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val wifi = context.getSystemService(WifiManager::class.java)
        if (connectivity == null || wifi == null) return@DisposableEffect onDispose {}

        val maxLevel = wifi.maxSignalLevel.coerceAtLeast(1)
        val networks = mutableMapOf<Network, WifiStatus>()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val info = capabilities.transportInfo as? WifiInfo
                if (info == null) {
                    networks.remove(network)
                } else {
                    val fraction = wifi.calculateSignalLevel(info.rssi).toFloat() / maxLevel
                    val level = (fraction * wifiIcons.lastIndex).roundToInt().coerceIn(wifiIcons.indices)
                    val generation = when (info.wifiStandard) {
                        ScanResult.WIFI_STANDARD_11N -> 4
                        ScanResult.WIFI_STANDARD_11AC -> 5
                        ScanResult.WIFI_STANDARD_11AX -> 6
                        ScanResult.WIFI_STANDARD_11BE -> 7
                        else -> null
                    }
                    networks[network] = WifiStatus(level, generation, network)
                }
                status = networks.values.maxByOrNull { it.level }
            }

            override fun onLost(network: Network) {
                networks.remove(network)
                status = networks.values.maxByOrNull { it.level }
            }
        }
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        connectivity.registerNetworkCallback(request, callback, Handler(Looper.getMainLooper()))
        onDispose { connectivity.unregisterNetworkCallback(callback) }
    }
    return status
}

@Composable
private fun WifiSignalIcon(wifi: WifiStatus, activity: NetworkActivity, tint: Color) {
    val generation = wifi.generation
    val description = if (generation == null) {
        stringResource(R.string.miuix_stream_wifi_signal, wifi.level)
    } else {
        stringResource(R.string.miuix_stream_wifi_signal_with_generation, generation, wifi.level)
    }
    Box(
        Modifier.size(20.dp)
            .semantics {
                role = Role.Image
                contentDescription = description
            },
    ) {
        Icon(painterResource(wifiIcons[wifi.level]), null, tint = tint)
        NetworkActivityIcon(activity, tint, Modifier.align(AbsoluteAlignment.CenterLeft))
        if (generation != null) {
            Spacer(Modifier.matchParentSize().drawWithCache {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = networkTypeface
                    textSize = 5.818.dp.roundToPx().toFloat()
                    textAlign = Paint.Align.CENTER
                    color = tint.toArgb()
                }
                val metrics = paint.fontMetrics
                val centerX = size.width - 7.364.dp.roundToPx() / 2f
                val baseline = size.height - (11.273.dp.roundToPx() + metrics.top + metrics.bottom) / 2f
                val label = generation.toString()
                onDrawBehind {
                    drawIntoCanvas { it.nativeCanvas.drawText(label, centerX, baseline, paint) }
                }
            })
        }
    }
}

private enum class BatteryPowerMode { Normal, Saver, Performance }

private data class BatteryStatus(
    val percent: Int,
    val charging: Boolean,
    val powerMode: BatteryPowerMode = BatteryPowerMode.Normal,
)

@Composable
private fun rememberBatteryStatus(context: Context): BatteryStatus? {
    var battery by remember(context) { mutableStateOf<BatteryStatus?>(null) }
    DisposableEffect(context) {
        val powerManager = context.getSystemService(PowerManager::class.java)
        val resolver = context.contentResolver
        val xiaomiDevice = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)
        fun readPowerMode(): BatteryPowerMode {
            if (xiaomiDevice) {
                try {
                    val saver = Settings.System.getInt(resolver, HyperOsBatterySaver, -1)
                    if (saver == 1) return BatteryPowerMode.Saver
                    if (Settings.System.getInt(resolver, HyperOsPerformanceMode, 0) == 1) {
                        return BatteryPowerMode.Performance
                    }
                    if (saver == 0) return BatteryPowerMode.Normal
                } catch (_: SecurityException) {
                    // Some builds restrict access to OEM settings.
                }
            }
            return if (powerManager?.isPowerSaveMode == true) BatteryPowerMode.Saver else BatteryPowerMode.Normal
        }

        fun refreshPowerMode() {
            battery = battery?.copy(powerMode = readPowerMode())
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                    refreshPowerMode()
                    return
                }
                if (intent.action != Intent.ACTION_BATTERY_CHANGED) return
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0)
                battery = if (level >= 0 && scale > 0 && intent.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)) {
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
                    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        (status == BatteryManager.BATTERY_STATUS_FULL && intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
                    BatteryStatus((100f * level / scale).roundToInt().coerceIn(0, 100), charging, readPowerMode())
                } else {
                    null
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        val modeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                refreshPowerMode()
            }
        }
        val observingModes = if (xiaomiDevice) {
            try {
                resolver.registerContentObserver(Settings.System.getUriFor(HyperOsBatterySaver), false, modeObserver)
                resolver.registerContentObserver(Settings.System.getUriFor(HyperOsPerformanceMode), false, modeObserver)
                true
            } catch (_: SecurityException) {
                resolver.unregisterContentObserver(modeObserver)
                false
            }
        } else {
            false
        }
        onDispose {
            context.unregisterReceiver(receiver)
            if (observingModes) resolver.unregisterContentObserver(modeObserver)
        }
    }
    return battery
}

@Composable
private fun BatteryIcon(battery: BatteryStatus, iconColor: Color, numberTint: Color) {
    val useWideColor = useHyperOsWideColor(LocalContext.current)
    val performance = battery.powerMode == BatteryPowerMode.Performance
    val fillColor = when {
        battery.charging -> Color(ChargingGreen)
        battery.powerMode == BatteryPowerMode.Saver -> Color(0xFFFF9F05)
        performance -> Color(0xFF3482FF)
        battery.percent <= 19 -> Color(0xFFFA382E)
        else -> null
    }
    val numberColor = if (fillColor != null) Color.White else numberTint
    val painter = painterResource(
        if (performance) R.drawable.stream_status_battery_performance else R.drawable.stream_status_battery,
    )
    val performanceMark = if (performance) painterResource(R.drawable.stream_status_battery_performance_mark) else null
    val description = stringResource(
        if (battery.charging) R.string.miuix_stream_battery_charging else R.string.miuix_stream_battery,
        battery.percent,
    )

    Row(
        Modifier.semantics {
            role = Role.Image
            contentDescription = description
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            Modifier.size(width = 28.dp, height = 20.dp)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithCache {
                    val trackTint = ColorFilter.tint(iconColor)
                    val fillTint = ColorFilter.tint(fillColor ?: iconColor)
                    val chargingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        if (useWideColor) {
                            // SystemUI uses these channel values in the display's P3 gamut.
                            val green = Color(ChargingGreen)
                            setColor(AndroidColor.pack(green.red, green.green, green.blue, 1f,
                                ColorSpace.get(ColorSpace.Named.DISPLAY_P3)))
                        } else {
                            color = ChargingGreen
                        }
                    }
                    val batteryMask = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
                    val number = battery.percent.toString()
                    val numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        typeface = batteryTypeface
                        textSize = 9.6.dp.toPx()
                        textAlign = Paint.Align.CENTER
                        color = numberColor.toArgb()
                    }
                    val clearPaint = Paint(numberPaint).apply {
                        color = AndroidColor.WHITE
                        blendMode = AndroidBlendMode.CLEAR
                    }
                    // The vector spans x=2.6 to x=25.594. The body center excludes the terminal.
                    val fillRight = size.width * (2.6f + (25.594f - 2.6f) * battery.percent / 100f) / 28f
                    val centerX = (size.width - 1.34.dp.roundToPx()) / 2f
                    val metrics = numberPaint.fontMetrics
                    val baseline = (size.height - metrics.ascent - metrics.descent) / 2f
                    onDrawBehind {
                        clipRect(right = fillRight) {
                            if (battery.charging) {
                                // ColorFilter's packed ARGB tint is interpreted as sRGB.
                                drawIntoCanvas { canvas ->
                                    val native = canvas.nativeCanvas
                                    val save = native.saveLayer(0f, 0f, fillRight, size.height, null)
                                    with(painter) { draw(size = size) }
                                    chargingPaint.xfermode = batteryMask
                                    native.drawRect(0f, 0f, fillRight, size.height, chargingPaint)
                                    chargingPaint.xfermode = null
                                    native.restoreToCount(save)
                                }
                            } else {
                                with(painter) { draw(size = size, colorFilter = fillTint) }
                            }
                        }
                        clipRect(left = fillRight) {
                            with(painter) { draw(size = size, alpha = 0.4f, colorFilter = trackTint) }
                        }
                        performanceMark?.let { with(it) { draw(size = size, colorFilter = trackTint) } }
                        drawIntoCanvas {
                            if (fillColor == null) {
                                // The normal SystemUI meter punches the whole number out of both layers.
                                it.nativeCanvas.drawText(number, centerX, baseline, clearPaint)
                            }
                            it.nativeCanvas.drawText(number, centerX, baseline, numberPaint)
                        }
                    }
                },
        )
        if (battery.charging) {
            Icon(
                painterResource(R.drawable.stream_status_battery_charging),
                contentDescription = null,
                tint = iconColor,
            )
        }
    }
}

internal fun useHyperOsWideColor(context: Context): Boolean =
    Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) && context.resources.configuration.isScreenWideColorGamut

private const val ChargingGreen = 0xFF1DCD3A.toInt()

private val networkTypeface by lazy { statusBarTypeface(weight = 660) }
private val batteryTypeface by lazy { statusBarTypeface(weight = 620) }

private fun statusBarTypeface(weight: Int): Typeface =
    Typeface.Builder("/system/fonts/MiSansVF.ttf")
        .setFontVariationSettings("'wght' $weight")
        .build()
        ?: Typeface.create(Typeface.DEFAULT, weight, false)

private const val HyperOsBatterySaver = "POWER_SAVE_MODE_OPEN"
private const val HyperOsPerformanceMode = "POWER_PERFORMANCE_MODE_OPEN"

private val mobileIcons = intArrayOf(
    R.drawable.stream_status_mobile_0,
    R.drawable.stream_status_mobile_1,
    R.drawable.stream_status_mobile_2,
    R.drawable.stream_status_mobile_3,
    R.drawable.stream_status_mobile_4,
)

private val wifiIcons = intArrayOf(
    R.drawable.stream_status_wifi_0,
    R.drawable.stream_status_wifi_1,
    R.drawable.stream_status_wifi_2,
    R.drawable.stream_status_wifi_3,
)
