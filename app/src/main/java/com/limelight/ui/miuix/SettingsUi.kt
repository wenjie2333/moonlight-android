@file:Suppress("DEPRECATION")

package com.limelight.ui.miuix

import com.limelight.ui.expressive.ExpressiveValue
import com.limelight.ui.expressive.GroupItem
import com.limelight.ui.expressive.LocalExpressive
import com.limelight.ui.components.AppButton
import com.limelight.ui.components.AppChoice
import com.limelight.ui.components.AppDialog
import com.limelight.ui.components.AppSearchList
import com.limelight.ui.components.AppSection
import com.limelight.ui.components.AppSetting
import com.limelight.ui.components.AppSlider
import com.limelight.ui.components.AppSwitch
import com.limelight.ui.components.DialogButtons

import com.limelight.ui.state.*
import com.limelight.binding.audio.AudioSettings

import android.content.Intent
import android.preference.ListPreference
import android.preference.Preference
import android.preference.PreferenceScreen
import android.preference.TwoStatePreference
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.limelight.R
import com.limelight.preferences.CustomFrameRates
import com.limelight.preferences.ConfirmDeleteOscPreference
import com.limelight.preferences.HdrLuminance
import com.limelight.preferences.SeekBarPreference
import com.limelight.preferences.StreamHdrMode
import com.limelight.preferences.StreamSettings
import top.yukonga.miuix.kmp.basic.SmallTitle
import com.limelight.ui.components.SettingText as Text
import com.limelight.ui.components.SettingField as TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

class SettingsUi(activity: ComponentActivity) {
    private var screen by mutableStateOf<PreferenceScreen?>(null)

    init {
        activity.showPage(onBackWithoutPreview = activity::finish, previewPreviousPage = true) {
            SettingsPage(
                screen = screen,
                inputQuery = activity.intent.getStringExtra(StreamSettings.EXTRA_INPUT_QUERY),
                onBack = activity::finish,
                openInputControls = { query ->
                    activity.startActivity(Intent(activity, StreamSettings::class.java)
                        .putExtra(StreamSettings.EXTRA_INPUT_QUERY, query))
                },
                openVirtualKeyboard = {
                    activity.startActivity(Intent(activity, KeyboardLayoutEditorActivity::class.java))
                },
                openCapabilityReport = {
                    activity.startActivity(Intent(activity, CapabilityReportActivity::class.java))
                },
                openInterfaceSettings = {
                    activity.startActivity(Intent(activity, InterfaceSettingsActivity::class.java))
                },
                openBackup = { activity.startActivity(Intent(activity, BackupActivity::class.java)) },
                openAbout = {
                    activity.startActivity(Intent(activity, AboutActivity::class.java))
                },
            )
        }
    }

    fun show(screen: PreferenceScreen) {
        this.screen = screen
    }
}

@Composable
private fun SettingsValueTheme(content: @Composable () -> Unit) {
    if (LocalExpressive.current) return content()
    val colors = MiuixTheme.colorScheme
    // Keep dropdown and slider values readable on dynamic cards without changing disabled colors.
    val palette = if (MiuixTheme.isDynamicColor) {
        colors.copy(onSurfaceVariantActions = colors.onSurfaceContainerVariant)
    } else colors
    MiuixTheme(colors = palette, content = content)
}

@Composable
private fun SettingsPage(
    screen: PreferenceScreen?,
    inputQuery: String?,
    onBack: () -> Unit,
    openInputControls: (String) -> Unit,
    openInterfaceSettings: () -> Unit,
    openVirtualKeyboard: () -> Unit,
    openCapabilityReport: () -> Unit,
    openBackup: () -> Unit,
    openAbout: () -> Unit,
) = SettingsValueTheme {
    val search = rememberTextFieldState(inputQuery.orEmpty())
    val query = search.text.toString().trim()
    var picker by remember(screen) { mutableStateOf<Preference?>(null) }
    var customChoice by remember(screen) { mutableStateOf<ListPreference?>(null) }
    var calibratingHdr by remember(screen) { mutableStateOf(false) }
    val prefs = rememberDefaultPreferences()
    val display = LocalView.current.display
    val state = rememberSettingsState(prefs, display)
    val revision = state.revision
    val hdrModes = state.hdrModes
    val hdrMode = remember(state, revision) { state.hdrMode }
    val hdrLuminance = remember(state, revision) { state.hdrLuminance }
    val groups = settingsSections(screen, revision, query)
    val pageTitle = if (inputQuery == null) R.string.miuix_settings else R.string.settings_input_controls
    AppSearchList(
        title = stringResource(pageTitle),
        onBack = onBack,
        label = stringResource(R.string.miuix_search_settings),
        search = search,
        itemSpacing = 8.dp,
        content = {
            if (query.isNotEmpty() && groups.isEmpty()) item {
                if (LocalExpressive.current) androidx.compose.material3.Text(stringResource(R.string.miuix_no_matches), Modifier.padding(16.dp))
                else SmallTitle(stringResource(R.string.miuix_no_matches))
            }
            itemsIndexed(groups) { _, (title, entries) ->
                AppSection(title) {
                    entries.forEachIndexed { index, preference ->
                        GroupItem(index, entries.size) {
                            when (preference.key) {
                                StreamHdrMode.KEY -> AppChoice(
                                    title = preference.title.toString(),
                                    summary = when {
                                        hdrMode.foundationRequest != 0 -> stringResource(R.string.miuix_hdr_requires_foundation)
                                        hdrModes.size == 1 -> stringResource(R.string.miuix_stream_hdr_unavailable)
                                        else -> null
                                    },
                                    items = hdrModes.map { it.label },
                                    selectedIndex = hdrModes.indexOf(hdrMode),
                                    enabled = hdrModes.size > 1,
                                    onSelectedIndexChange = { index ->
                                        state.selectHdr(index)
                                    },
                                )
                                HDR_CALIBRATION_KEY -> AppSetting(
                                    title = preference.title.toString(),
                                    summary = preference.summary?.toString(),
                                    enabled = hdrMode != StreamHdrMode.SDR,
                                    endActions = {
                                        PreferenceValue(
                                            stringResource(if (hdrLuminance == null) R.string.option_automatic else R.string.miuix_hdr_manual),
                                            enabled = hdrMode != StreamHdrMode.SDR,
                                        )
                                    },
                                    onClick = { calibratingHdr = true },
                                )
                                INTERFACE_SETTINGS_KEY ->
                                    AppSetting(title = preference.title.toString().trim(), onClick = openInterfaceSettings)
                                StreamSettings.INPUT_CONTROLS_KEY -> AppSetting(
                                    title = preference.title.toString(),
                                    summary = preference.summary?.toString(),
                                    onClick = {
                                        val input = preference as PreferenceScreen
                                        openInputControls(query.takeIf { input.hasMatchingControls(it) }.orEmpty())
                                    },
                                )
                                "miuix_backup" -> AppSetting(title = preference.title.toString(), onClick = openBackup)
                                ABOUT_KEY ->
                                    AppSetting(title = preference.title.toString(), onClick = openAbout)
                                CAPABILITY_REPORT_KEY -> AppSetting(
                                    title = preference.title.toString(),
                                    summary = preference.summary?.toString(),
                                    onClick = openCapabilityReport,
                                )
                                VIRTUAL_KEYBOARD_KEY -> AppSetting(
                                    title = preference.title.toString(), summary = preference.summary?.toString(),
                                    onClick = openVirtualKeyboard,
                                )
                                else -> SettingsRow(
                                    preference, revision,
                                    onOpen = { picker = preference },
                                    onCustomChoice = { customChoice = it },
                                )
                            }
                        }
                    }
                }
            }
        },
    ) {
        when (val preference = picker) {
            is SeekBarPreference -> SliderDialog(preference) { picker = null }
            is ConfirmDeleteOscPreference -> AppDialog(
                show = true,
                title = preference.dialogTitle?.toString() ?: preference.title.toString(),
                summary = preference.dialogMessage?.toString(),
                onDismissRequest = { picker = null },
            ) {
                DialogButtons(
                    positive = preference.positiveButtonText?.toString() ?: stringResource(android.R.string.ok),
                    onPositive = { preference.confirmReset(); picker = null },
                    negative = stringResource(android.R.string.cancel),
                    onNegative = { picker = null }
                )
            }
        }
        if (calibratingHdr) {
            HdrCalibrationDialog(hdrLuminance, HdrLuminance.fromDisplay(display), onDismiss = { calibratingHdr = false }) {
                state.calibrate(it)
                calibratingHdr = false
            }
        }
        customChoice?.let { preference ->
            if (preference.isFps) FrameRateDialog(preference) { customChoice = null }
            else CustomResolutionDialog(preference) { customChoice = null }
        }
    }
}

@Composable
private fun SettingsRow(
    preference: Preference,
    revision: Int,
    onOpen: () -> Unit,
    onCustomChoice: (ListPreference) -> Unit,
) {
    val title = preference.title.toString()
    val summary = preference.summary?.toString()?.lineSequence()?.firstOrNull { it.isNotBlank() }
        ?.let { if (it.length > 43) it.take(42) + "…" else it }
    // The platform preference objects are mutable and their values are not Compose state.
    val checked = remember(preference, revision) { (preference as? TwoStatePreference)?.isChecked }
    when (preference) {
        is TwoStatePreference -> {
            val disabledReason = remember(preference, revision) {
                val spatial = preference.key == AudioSettings.SPATIAL
                when {
                    spatial && android.os.Build.VERSION.SDK_INT < 33 -> R.string.audio_spatial_min_version
                    (spatial || preference.key == "checkbox_enable_audiofx") &&
                        AudioSettings.read(preference.sharedPreferences).wantsPassthrough -> R.string.audio_fx_bypassed
                    else -> null
                }
            }
            AppSwitch(
                title = title,
                summary = disabledReason?.let { stringResource(it) } ?: summary,
                checked = checked == true && disabledReason == null,
                enabled = preference.isEnabled && disabledReason == null,
                onCheckedChange = preference::updateChecked,
            )
        }
        is ListPreference -> ListChoice(preference, revision, onCustomChoice)
        is SeekBarPreference, is ConfirmDeleteOscPreference -> AppSetting(
            title = title,
            summary = if (preference is SeekBarPreference) null else summary,
            endActions = {
                if (preference is SeekBarPreference) {
                    val value = remember(preference, revision) { preference.formatValue(preference.currentSetting) }
                    PreferenceValue(value, preference.isEnabled)
                }
            },
            enabled = preference.isEnabled,
            onClick = onOpen,
        )
    }
}

@Composable
private fun PreferenceValue(value: String, enabled: Boolean = true) {
    if (LocalExpressive.current) return ExpressiveValue(value)
    val colors = MiuixTheme.colorScheme
    Text(
        text = value,
        style = MiuixTheme.textStyles.body2,
        color = if (enabled) colors.onSurfaceVariantActions else colors.disabledOnSecondaryVariant,
    )
}

@Composable
private fun ListChoice(
    preference: ListPreference,
    revision: Int,
    onCustomChoice: (ListPreference) -> Unit,
) {
    val isResolution = preference.isResolution
    val maxFps = if (preference.isFps) LocalView.current.display?.supportedModes?.maxOfOrNull { it.refreshRate }?.roundToInt() else null
    val customLabel = stringResource(if (preference.isFps) R.string.fps_custom else R.string.miuix_custom_resolution)
    val (entries, selectedIndex) = remember(preference, revision, customLabel) {
        preference.choices(customLabel)
    }
    AppChoice(
        title = preference.title.toString(),
        summary = if (preference.key == "list_audio_config" && preference.value == "714")
            stringResource(R.string.audio_714_summary) else null,
        items = entries.map { (label, value) ->
            if (maxFps != null && value != null) CustomFrameRates.label(label, value.toInt(), maxFps) else label
        },
        selectedIndex = selectedIndex,
        enabled = preference.isEnabled,
        maxHeight = if (isResolution || preference.isFps) 460.dp else null,
        onSelectedIndexChange = { index ->
            val value = entries[index].second
            if (value == null) onCustomChoice(preference) else preference.selectValue(value)
        },
    )
}

@Composable
private fun FrameRateDialog(preference: ListPreference, close: () -> Unit) {
    val maxFps = LocalView.current.display?.supportedModes?.maxOfOrNull { it.refreshRate }?.roundToInt()
    val rates = remember(preference) { CustomFrameRates.read(preference.sharedPreferences) }
    var editing by remember { mutableStateOf<Int?>(null) }
    val input = rememberTextFieldState()
    val fps = CustomFrameRates.parse(input.text.toString())
    val duplicate = fps != null && fps != editing &&
        (fps in rates || preference.findIndexOfValue(fps.toString()) >= 0)
    AppDialog(stringResource(R.string.fps_custom), close) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rates.forEach { rate ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(CustomFrameRates.label(stringResource(R.string.miuix_perf_integer_fps, rate), rate, maxFps), Modifier.weight(1f))
                        AppButton(stringResource(R.string.fps_edit), {
                            editing = rate
                            input.edit { replace(0, length, rate.toString()) }
                        })
                        AppButton(stringResource(R.string.action_delete), {
                            if (preference.value == rate.toString()) preference.selectValue("60")
                            CustomFrameRates.write(preference.sharedPreferences, rates - rate)
                            close()
                        })
                    }
                }
                TextField(input, Modifier.fillMaxWidth(), label = stringResource(R.string.fps_range),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    lineLimits = TextFieldLineLimits.SingleLine)
                if (duplicate) Text(stringResource(R.string.fps_duplicate))
            }
            DialogButtons(
                positive = stringResource(if (editing == null) R.string.fps_add else R.string.fps_save),
                onPositive = {
                    if (fps != null && !duplicate) {
                        CustomFrameRates.write(preference.sharedPreferences, rates.filterNot { it == editing } + fps)
                        preference.selectValue(fps.toString())
                        close()
                    }
                },
                negative = stringResource(android.R.string.cancel), onNegative = close,
                enabled = fps != null && !duplicate && fps != editing,
            )
        }
    }
}

@Composable
private fun CustomResolutionDialog(preference: ListPreference, close: () -> Unit) {
    val saved = remember(preference) { preference.savedCustomResolution() }
    val current = (saved ?: preference.value.orEmpty()).split('x', limit = 2)
    val widthInput = rememberTextFieldState(current.first())
    val heightInput = rememberTextFieldState(current.getOrElse(1) { "" })
    val width = resolutionDimension(widthInput.text.toString())
    val height = resolutionDimension(heightInput.text.toString())
    AppDialog(show = true, title = stringResource(R.string.miuix_custom_resolution), onDismissRequest = close) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextField(
                    widthInput, Modifier.weight(1f), label = stringResource(R.string.miuix_keys_width),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
                TextField(
                    heightInput, Modifier.weight(1f), label = stringResource(R.string.miuix_keys_height),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
            }
            if (saved != null) {
                AppButton(
                    text = stringResource(R.string.miuix_remove_custom_resolution),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        preference.removeCustomResolution()
                        close()
                    },
                )
            }
            DialogButtons(
                positive = stringResource(android.R.string.ok),
                onPositive = {
                    if (width != null && height != null) {
                        preference.selectValue("${width}x${height}")
                        close()
                    }
                },
                negative = stringResource(android.R.string.cancel),
                onNegative = close,
                enabled = width != null && height != null,
            )
        }
    }
}

@Composable
private fun SliderDialog(preference: SeekBarPreference, close: () -> Unit) {
    var value by remember(preference) { mutableIntStateOf(preference.currentSetting.coerceIn(preference.minimum, preference.maximum)) }
    val directEntry = preference.directEntry
    val input = rememberTextFieldState((value.toDouble() / preference.valueDivisor).toString())
    val parsed = parseSlider(input.text.toString(), preference.valueDivisor.toDouble(), preference.minimum, preference.maximum)
    AppDialog(show = true, title = preference.title.toString(), onDismissRequest = close) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (directEntry) {
                TextField(
                    input, modifier = Modifier.fillMaxWidth(), label = preference.valueSuffix.orEmpty(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
            } else Text(preference.formatValue(value), style = MiuixTheme.textStyles.title2)
            AppSlider(
                value = (if (directEntry) parsed ?: value else value).toFloat(),
                onValueChange = { progress ->
                    value = snapValue(preference, progress.roundToInt())
                    if (directEntry) input.edit { replace(0, length, (value.toDouble() / preference.valueDivisor).toString()) }
                },
                valueRange = preference.minimum.toFloat()..preference.maximum.toFloat(),
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
            )
            DialogButtons(
                positive = stringResource(android.R.string.ok),
                onPositive = { preference.commitSlider(parsed.takeIf { directEntry } ?: value); close() },
                negative = stringResource(android.R.string.cancel),
                onNegative = close,
                enabled = !directEntry || parsed != null,
            )
        }
    }
}
