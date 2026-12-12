package com.limelight.ui.miuix

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.limelight.R
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.preferences.PreferenceConfiguration.ResolutionSource
import com.limelight.preferences.StreamDisplaySettings
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

private const val MIN_BITRATE_KBPS = 500
private const val MAX_BITRATE_KBPS = 1_000_000
private const val BITRATE_STEP_KBPS = 500

@Composable
internal fun ColumnScope.StreamMenuDisplay(
    current: StreamDisplaySettings,
    adaptiveBitrate: Boolean,
    closing: Boolean,
    onApply: (StreamDisplaySettings) -> Unit,
) {
    var draft by remember(current) { mutableStateOf(current) }
    val bitrateInput = rememberTextFieldState((current.bitrateKbps / 1000.0).toString())
    val bitrate = bitrateInput.text.toString().replace(',', '.').toDoubleOrNull()?.times(1000)
        ?.takeIf { it in MIN_BITRATE_KBPS.toDouble()..MAX_BITRATE_KBPS.toDouble() }?.roundToInt()
    val pending = bitrate?.let { draft.copy(bitrateKbps = it) }
    val focus = LocalFocusManager.current
    val prefs = rememberDefaultPreferences()
    val display = LocalView.current.display
    val mode = display?.mode
    val nativeSize = mode?.let {
        val shortSide = minOf(it.physicalWidth, it.physicalHeight)
        val longSide = maxOf(it.physicalWidth, it.physicalHeight)
        if (current.width < current.height) shortSide to longSide else longSide to shortSide
    }
    val currentSize = current.width to current.height
    val draftSize = draft.width to draft.height
    val presets = stringArrayResource(R.array.resolution_values).mapNotNull(::parseStreamResolution)
    val resolutions = buildList {
        addAll(presets)
        add(currentSize)
        val saved = prefs.getString(PreferenceConfiguration.SAVED_CUSTOM_RESOLUTION_PREF_STRING, null)
            ?: prefs.getString(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING, null)
        saved?.let(::parseStreamResolution)?.let(::add)
        nativeSize?.let(::add)
    }.distinct()
    val refreshRate = display?.supportedModes?.maxOfOrNull { it.refreshRate }?.roundToInt()
    val frameRates = (stringArrayResource(R.array.fps_values).mapNotNull(String::toIntOrNull) +
        listOfNotNull(refreshRate, current.fps)).distinct().sorted()
    val rowPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Card(Modifier.fillMaxWidth(), colors = streamSidebarCardColors()) {
            GlassDropdownPreference(
                title = stringResource(R.string.title_resolution_list),
                backdrop = null,
                items = resolutions.map { (width, height) ->
                    if ((width to height) == nativeSize) stringResource(R.string.miuix_stream_native_size, width, height)
                    else stringResource(R.string.miuix_perf_dimensions, width, height)
                },
                selectedIndex = resolutions.indexOf(draftSize),
                insideMargin = rowPadding,
                sizing = GlassPopupSizing(maxHeight = 320.dp),
                onSelectedIndexChange = { index ->
                    val (width, height) = resolutions[index]
                    val source = when (resolutions[index]) {
                        nativeSize -> ResolutionSource.NATIVE
                        in presets -> ResolutionSource.PRESET
                        currentSize -> current.source
                        else -> ResolutionSource.CUSTOM
                    }
                    draft = draft.copy(width = width, height = height, source = source)
                },
            )
            GlassDropdownPreference(
                title = stringResource(R.string.title_fps_list),
                backdrop = null,
                items = frameRates.map { stringResource(R.string.miuix_perf_integer_fps, it) },
                selectedIndex = frameRates.indexOf(draft.fps),
                insideMargin = rowPadding,
                sizing = GlassPopupSizing(maxHeight = 320.dp),
                onSelectedIndexChange = { index -> draft = draft.copy(fps = frameRates[index]) },
            )
        }
        Card(Modifier.fillMaxWidth(), colors = streamSidebarCardColors()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val label = if (adaptiveBitrate) R.string.miuix_stream_bitrate_limit_label else R.string.miuix_perf_requested_bitrate
                Text(stringResource(label), style = MiuixTheme.textStyles.body2)
                TextField(
                    bitrateInput,
                    modifier = Modifier.fillMaxWidth(),
                    label = "Mbps",
                    enabled = !closing,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
                Slider(
                    value = (bitrate ?: current.bitrateKbps).coerceIn(MIN_BITRATE_KBPS, MAX_BITRATE_KBPS).toFloat(),
                    onValueChange = { value ->
                        val kbps = (value / BITRATE_STEP_KBPS).roundToInt() * BITRATE_STEP_KBPS
                        bitrateInput.edit { replace(0, length, (kbps / 1000.0).toString()) }
                    },
                    valueRange = MIN_BITRATE_KBPS.toFloat()..MAX_BITRATE_KBPS.toFloat(),
                    enabled = !closing,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                )
                Text(
                    stringResource(R.string.miuix_stream_bitrate_range, MAX_BITRATE_KBPS / 1000),
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceSecondary,
                )
            }
        }
        Text(
            stringResource(R.string.miuix_stream_display_reconnect),
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceSecondary,
        )
    }
    DialogButtons(
        positive = stringResource(R.string.miuix_stream_display_apply),
        onPositive = {
            if (pending != null && pending != current && !closing) {
                focus.clearFocus()
                onApply(pending)
            }
        },
        enabled = pending != null && pending != current && !closing,
    )
}

private fun parseStreamResolution(value: String): Pair<Int, Int>? {
    val parts = value.split('x', limit = 2)
    val width = parts.firstOrNull()?.toIntOrNull() ?: return null
    val height = parts.getOrNull(1)?.toIntOrNull() ?: return null
    return (width to height).takeIf { width > 0 && height > 0 }
}
