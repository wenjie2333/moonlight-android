package com.limelight.ui.miuix

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.limelight.R
import com.limelight.nvstream.http.StreamBitrateControl
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
internal fun ColumnScope.StreamMenuBitrate(control: StreamBitrateControl?) {
    if (control == null) {
        Text(stringResource(R.string.miuix_stream_bitrate_unavailable),
            modifier = Modifier.weight(1f).padding(8.dp))
        return
    }

    var current by remember(control) { mutableStateOf(control.settingKbps) }
    val input = rememberTextFieldState((current / 1000.0).toString())
    val maximum = control.maximumKbps
    val kbps = input.text.toString().replace(',', '.').toDoubleOrNull()?.times(1000)
        ?.takeIf { it in 500.0..maximum.toDouble() }?.roundToInt()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var applying by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val label = if (control.automatic) R.string.miuix_stream_bitrate_auto_limit else R.string.miuix_stream_bitrate_current
        Text(stringResource(label, current / 1000.0), style = MiuixTheme.textStyles.body2)
        TextField(
            input, modifier = Modifier.fillMaxWidth(), label = "Mbps", enabled = !applying,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            lineLimits = TextFieldLineLimits.SingleLine,
        )
        Slider(
            value = (kbps ?: current).coerceIn(500, maximum).toFloat(),
            onValueChange = { value ->
                val snapped = ((value / 500).roundToInt() * 500).coerceIn(500, maximum)
                input.edit { replace(0, length, (snapped / 1000.0).toString()) }
                result = null
            },
            valueRange = 500f..maximum.toFloat(),
            enabled = !applying,
            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        )
        Text(stringResource(R.string.miuix_stream_bitrate_range, maximum / 1000),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceSecondary)
        when {
            applying -> Text(stringResource(R.string.miuix_stream_bitrate_applying))
            result == true && kbps == current -> Text(stringResource(R.string.miuix_stream_bitrate_accepted))
            result == false -> Text(stringResource(R.string.miuix_stream_bitrate_failed),
                color = MiuixTheme.colorScheme.error)
        }
    }
    DialogButtons(
        positive = stringResource(R.string.miuix_stream_apply),
        onPositive = {
            val requested = kbps ?: return@DialogButtons
            applying = true
            focus.clearFocus()
            scope.launch {
                result = control.apply(requested)
                current = control.settingKbps
                applying = false
            }
        },
        enabled = !applying && kbps != null && kbps != current,
    )
}
