package com.limelight.ui.miuix

import com.limelight.ui.components.AppDialog
import com.limelight.ui.components.AppSwitch
import com.limelight.ui.components.DialogButtons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.limelight.R
import com.limelight.preferences.HdrLuminance
import com.limelight.ui.components.SettingText as Text
import com.limelight.ui.components.SettingField as TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme


@Composable
internal fun HdrCalibrationDialog(
    saved: HdrLuminance?,
    display: HdrLuminance?,
    onDismiss: () -> Unit,
    onSave: (HdrLuminance?) -> Unit,
) {
    var manual by remember { mutableStateOf(saved != null) }
    val initial = saved ?: display
    val peak = rememberTextFieldState(initial?.peak?.toString().orEmpty())
    val fullScreen = rememberTextFieldState(initial?.fullScreen?.toString().orEmpty())
    val black = rememberTextFieldState(initial?.blackLevel?.toString().orEmpty())
    val calibrated = HdrLuminance.create(
        peak.text.toString().replace(',', '.').toFloatOrNull() ?: Float.NaN,
        fullScreen.text.toString().replace(',', '.').toFloatOrNull() ?: Float.NaN,
        black.text.toString().replace(',', '.').toFloatOrNull() ?: Float.NaN,
    )
    AppDialog(show = true, title = stringResource(R.string.miuix_stream_hdr_calibration), onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppSwitch(
                title = stringResource(R.string.miuix_hdr_manual),
                checked = manual,
                onCheckedChange = { manual = it },
            )
            if (manual) {
                listOf(peak to R.string.miuix_hdr_peak_nits, fullScreen to R.string.miuix_hdr_full_nits,
                    black to R.string.miuix_hdr_black_nits).forEach { (input, label) ->
                    TextField(
                        input,
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(label),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        lineLimits = TextFieldLineLimits.SingleLine,
                    )
                }
                if (calibrated == null) {
                    Text(stringResource(R.string.miuix_hdr_luminance_invalid), style = MiuixTheme.textStyles.footnote1)
                }
            } else {
                Text(
                    if (display == null) stringResource(R.string.miuix_hdr_luminance_host_default)
                    else stringResource(R.string.miuix_hdr_luminance_system, display.peak, display.fullScreen, display.blackLevel),
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
            DialogButtons(
                positive = stringResource(android.R.string.ok),
                onPositive = { onSave(if (manual) calibrated else null) },
                negative = stringResource(android.R.string.cancel),
                onNegative = onDismiss,
                enabled = !manual || calibrated != null,
            )
        }
    }
}
