package com.limelight.ui.miuix

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.icu.text.DateFormat as IcuDateFormat
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color


import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.limelight.R
import androidx.compose.foundation.layout.wrapContentWidth
import com.limelight.ui.miuix.battery.BatteryColors
import com.limelight.ui.miuix.battery.BatteryGlyph
import com.limelight.ui.miuix.battery.BatteryLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Calendar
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
    val wifi = if (preview) WifiStatus(3) else rememberWifiStatus(context.applicationContext)
    val battery = if (preview) BatteryStatus(76, false) else rememberBatteryStatus(context.applicationContext)
    val lightSurface = streamMenuBackground().luminance() > 0.5f && (LocalStreamSidebarCardOpacity.current ?: 1f) >= 0.5f
    val iconColor = if (lightSurface) Color.Black else Color.White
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
                color = if (lightSurface) Color.Black else Color.White,
                style = clockStyle,
                autoSize = clockAutoSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val mobileLevel = clockAndMobile.mobileLevel
            val speed = rememberNetworkSpeed(preview)
            NetworkSpeedIndicator(speed, iconColor)
            if (clockAndMobile.airplaneMode) {
                Icon(
                    painterResource(R.drawable.stream_status_airplane),
                    stringResource(R.string.miuix_stream_airplane_mode),
                    tint = iconColor,
                )
            } else if (mobileLevel != null) {
                MobileSignalIcon(mobileLevel, mobileNetwork.takeIf { clockAndMobile.cellularDefault }, iconColor)
            }
            if (wifi != null) {
                WifiSignalIcon(wifi, iconColor)
            }
            if (battery != null) BatteryIcon(battery, iconColor)
        }
    }
}


private data class ClockAndMobile(
    val time: String,
    val mobileLevel: Int? = null,
    val airplaneMode: Boolean = false,
    val subscriptionId: Int? = null,
    val cellularDefault: Boolean = false,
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
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val cellularDefault = cm?.getNetworkCapabilities(cm.activeNetwork)
        ?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
    return ClockAndMobile(time, mobileLevel, subscriptionId = subscriptionId.takeIf { mobileLevel != null }, cellularDefault = cellularDefault)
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

private enum class MobileNetworkBadge(val label: String, @param:androidx.annotation.DrawableRes val icon: Int) {
    Gprs("G", R.drawable.stream_status_rat_g),
    Edge("E", R.drawable.stream_status_rat_e),
    Cdma("1X", R.drawable.stream_status_rat_1x),
    Umts("3G", R.drawable.stream_status_rat_3g),
    Hspa("H", R.drawable.stream_status_rat_h),
    HspaPlus("H+", R.drawable.stream_status_rat_h_plus),
    Lte("4G", R.drawable.stream_status_rat_4g),
    LtePlus("4G+", R.drawable.stream_status_rat_4g_plus),
    Nr("5G", R.drawable.stream_status_rat_5g),
    NrAdvanced("5G+", R.drawable.stream_status_rat_5g_plus),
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
private fun MobileSignalIcon(level: Int, network: MobileNetworkBadge?, tint: Color) {
    val label = network?.label
    val description = if (label == null) stringResource(R.string.miuix_stream_mobile_signal, level)
        else stringResource(R.string.miuix_stream_mobile_signal_with_type, label, level)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (network != null) Icon(painterResource(network.icon), null, Modifier.height(12.dp), tint = tint)
        Icon(painterResource(mobileIcons[level]), description, tint = tint)
    }
}

private data class WifiStatus(val level: Int)

@Composable
private fun rememberWifiStatus(context: Context): WifiStatus? {
    var status by remember(context) { mutableStateOf<WifiStatus?>(null) }
    DisposableEffect(context) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val wifi = context.getSystemService(WifiManager::class.java)
        if (connectivity == null || wifi == null) return@DisposableEffect onDispose {}

        val maxLevel = wifi.maxSignalLevel.coerceAtLeast(1)
        val networks = mutableMapOf<Network, WifiStatus>()
        var defaultWifi: Network? = null
        var vpnOverWifi = false
        fun updateWifi() {
            status = if (vpnOverWifi) networks.values.firstOrNull() else networks[defaultWifi]
        }
        val defaultCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val wifiTransport = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                vpnOverWifi = wifiTransport && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                defaultWifi = network.takeIf { wifiTransport }
                updateWifi()
            }

            override fun onLost(network: Network) {
                defaultWifi = null
                vpnOverWifi = false
                updateWifi()
            }
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                val info = capabilities.transportInfo as? WifiInfo
                if (info == null) {
                    networks.remove(network)
                } else {
                    val fraction = wifi.calculateSignalLevel(info.rssi).toFloat() / maxLevel
                    val level = (fraction * wifiIcons.lastIndex).roundToInt().coerceIn(wifiIcons.indices)
                    networks[network] = WifiStatus(level)
                }
                updateWifi()
            }

            override fun onLost(network: Network) {
                networks.remove(network)
                updateWifi()
            }
        }
        val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        connectivity.registerNetworkCallback(request, callback, Handler(Looper.getMainLooper()))
        connectivity.registerDefaultNetworkCallback(defaultCallback, Handler(Looper.getMainLooper()))
        onDispose {
            connectivity.unregisterNetworkCallback(defaultCallback)
            connectivity.unregisterNetworkCallback(callback)
        }
    }
    return status
}

@Composable
private fun WifiSignalIcon(wifi: WifiStatus, tint: Color) {
    Icon(painterResource(wifiIcons[wifi.level]), stringResource(R.string.miuix_stream_wifi_signal, wifi.level),
        Modifier.height(12.dp), tint = tint)
}

private enum class BatteryPowerMode { Normal, Saver, Performance }

private data class BatteryStatus(
    val percent: Int,
    val charging: Boolean,
    val powerMode: BatteryPowerMode = BatteryPowerMode.Normal,
    val showPercent: Boolean = false,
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

        fun showPercent(): Boolean {
            if (xiaomiDevice) {
                val style = try {
                    Settings.System.getInt(resolver, HyperOsBatteryStyle, -1)
                } catch (_: SecurityException) {
                    -1
                }
                when (style) {
                    1, 3 -> return true
                    0, 2 -> return false
                }
            }
            return Settings.System.getInt(resolver, "status_bar_show_battery_percent", 0) != 0
        }

        fun refreshPowerMode() {
            battery = battery?.copy(powerMode = readPowerMode(), showPercent = showPercent())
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
                    BatteryStatus((100f * level / scale).roundToInt().coerceIn(0, 100), charging, readPowerMode(), showPercent())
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
        try {
            resolver.registerContentObserver(Settings.System.getUriFor("status_bar_show_battery_percent"), false, modeObserver)
            if (xiaomiDevice) {
                resolver.registerContentObserver(Settings.System.getUriFor(HyperOsBatteryStyle), false, modeObserver)
                resolver.registerContentObserver(Settings.System.getUriFor(HyperOsBatterySaver), false, modeObserver)
                resolver.registerContentObserver(Settings.System.getUriFor(HyperOsPerformanceMode), false, modeObserver)
            }
        } catch (_: SecurityException) {
            // The battery receiver still refreshes the state on restricted devices.
        }
        onDispose {
            context.unregisterReceiver(receiver)
            resolver.unregisterContentObserver(modeObserver)
        }
    }
    return battery
}

@Composable
private fun BatteryIcon(battery: BatteryStatus, iconColor: Color) {
    val description = stringResource(
        if (battery.charging) R.string.miuix_stream_battery_charging else R.string.miuix_stream_battery,
        battery.percent,
    )
    val dark = iconColor == Color.White
    val saver = battery.powerMode == BatteryPowerMode.Saver
    val colors = when {
        battery.charging -> if (dark) BatteryColors.DarkTheme.Charging else BatteryColors.LightTheme.Charging
        saver -> if (dark) BatteryColors.DarkTheme.PowerSave else BatteryColors.LightTheme.PowerSave
        battery.percent <= 15 -> if (dark) BatteryColors.DarkTheme.Error else BatteryColors.LightTheme.Error
        dark -> BatteryColors.DarkTheme.Default
        else -> BatteryColors.LightTheme.Default
    }
    val digits = remember(battery.percent, battery.showPercent) {
        if (battery.showPercent) battery.percent.toString().map { batteryDigits[it.digitToInt()] }
        else emptyList()
    }
    BatteryLayout(
        attribution = when {
            battery.charging -> BatteryGlyph.Bolt
            saver -> BatteryGlyph.Plus
            else -> null
        },
        levelProvider = { battery.percent },
        isFullProvider = { battery.percent == 100 },
        glyphsProvider = { digits },
        colorsProvider = { colors },
        modifier = Modifier.height(15.dp).wrapContentWidth(),
        contentDescription = description,
    )
}

private val batteryDigits = listOf(
    BatteryGlyph.Zero, BatteryGlyph.One, BatteryGlyph.Two, BatteryGlyph.Three, BatteryGlyph.Four,
    BatteryGlyph.Five, BatteryGlyph.Six, BatteryGlyph.Seven, BatteryGlyph.Eight, BatteryGlyph.Nine,
)

private const val HyperOsBatteryStyle = "battery_indicator_style"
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
