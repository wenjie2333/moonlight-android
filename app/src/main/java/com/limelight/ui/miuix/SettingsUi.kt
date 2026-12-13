@file:Suppress("DEPRECATION")

package com.limelight.ui.miuix

import com.limelight.ui.components.AppButton
import com.limelight.ui.components.AppChoice
import com.limelight.ui.components.AppDialog
import com.limelight.ui.components.AppPage
import com.limelight.ui.components.AppSearchList
import com.limelight.ui.components.AppSection
import com.limelight.ui.components.AppSetting
import com.limelight.ui.components.AppSlider
import com.limelight.ui.components.AppSwitch
import com.limelight.ui.components.DialogButtons

import com.limelight.ui.state.*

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
import com.limelight.preferences.ConfirmDeleteOscPreference
import com.limelight.preferences.HdrLuminance
import com.limelight.preferences.SeekBarPreference
import com.limelight.preferences.StreamHdrMode
import com.limelight.preferences.WebLauncherPreference
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

class SettingsUi(activity: ComponentActivity) {
    private var screen by mutableStateOf<PreferenceScreen?>(null)

    init {
        activity.showPage(onBackWithoutPreview = activity::finish, previewPreviousPage = true) {
            SettingsPage(
                screen = screen,
                onBack = activity::finish,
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
private fun SettingsPage(
    screen: PreferenceScreen?,
    onBack: () -> Unit,
    openInterfaceSettings: () -> Unit,
    openVirtualKeyboard: () -> Unit,
    openCapabilityReport: () -> Unit,
    openBackup: () -> Unit,
    openAbout: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    val query = search.trim()
    var picker by remember(screen) { mutableStateOf<Preference?>(null) }
    var customResolution by remember(screen) { mutableStateOf<ListPreference?>(null) }
    var calibratingHdr by remember(screen) { mutableStateOf(false) }
    val prefs = rememberDefaultPreferences()
    val display = LocalView.current.display
    val state = rememberSettingsState(prefs, display)
    val revision = state.revision
    val hdrModes = state.hdrModes
    val hdrMode = remember(state, revision) { state.hdrMode }
    val hdrLuminance = remember(state, revision) { state.hdrLuminance }
    val sections = settingsSections(screen, revision, query)
    AppPage(title = stringResource(R.string.miuix_settings), onBack = onBack, scrollHaptics = true) { insets ->
        AppSearchList(
            insets = insets,
            label = stringResource(R.string.miuix_search_settings),
            query = search,
            onQueryChange = { search = it },
            itemSpacing = 8.dp,
        ) {
            if (query.isNotEmpty() && sections.isEmpty()) item {
                SmallTitle(stringResource(R.string.miuix_no_matches))
            }
            itemsIndexed(sections) { _, (title, entries) ->
                AppSection(title) {
                    entries.forEach { preference ->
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
                                    Text(
                                        stringResource(if (hdrLuminance == null) R.string.miuix_hdr_auto else R.string.miuix_hdr_manual),
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                    )
                                },
                                onClick = { calibratingHdr = true },
                            )
                            INTERFACE_SETTINGS_KEY ->
                                AppSetting(title = preference.title.toString().trim(), onClick = openInterfaceSettings)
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
                                onCustomResolution = { customResolution = it },
                            )
                        }
                    }
                }
            }
        }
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
        customResolution?.let { preference ->
            CustomResolutionDialog(preference) { customResolution = null }
        }
    }
}

@Composable
private fun SettingsRow(
    preference: Preference,
    revision: Int,
    onOpen: () -> Unit,
    onCustomResolution: (ListPreference) -> Unit,
) {
    val title = preference.title.toString()
    val summary = preference.summary?.toString()?.lineSequence()?.firstOrNull { it.isNotBlank() }
        ?.let { if (it.length > 43) it.take(42) + "…" else it }
    // The platform preference objects are mutable and their values are not Compose state.
    val checked = remember(preference, revision) { (preference as? TwoStatePreference)?.isChecked }
    when (preference) {
        is TwoStatePreference -> AppSwitch(
            title = title,
            summary = summary,
            checked = checked == true,
            enabled = preference.isEnabled,
            onCheckedChange = preference::updateChecked,
        )
        is ListPreference -> ListChoice(preference, revision, onCustomResolution)
        is SeekBarPreference, is ConfirmDeleteOscPreference -> AppSetting(
            title = title,
            summary = if (preference is SeekBarPreference) null else summary,
            endActions = {
                if (preference is SeekBarPreference) {
                    val value = remember(preference, revision) { preference.formatValue(preference.currentSetting) }
                    val colors = MiuixTheme.colorScheme
                    Text(
                        text = value,
                        style = MiuixTheme.textStyles.body2,
                        color = if (preference.isEnabled) colors.onSurfaceVariantActions else colors.disabledOnSecondaryVariant,
                    )
                }
            },
            enabled = preference.isEnabled,
            onClick = onOpen,
        )
        is WebLauncherPreference -> AppSetting(title = title, summary = summary, onClick = preference::onClick)
    }
}

@Composable
private fun ListChoice(
    preference: ListPreference,
    revision: Int,
    onCustomResolution: (ListPreference) -> Unit,
) {
    val isResolution = preference.isResolution
    val customLabel = stringResource(R.string.miuix_custom_resolution)
    val (entries, selectedIndex) = remember(preference, revision, customLabel) {
        preference.choices(customLabel)
    }
    AppChoice(
        title = preference.title.toString(),
        items = entries.map { it.first },
        selectedIndex = selectedIndex,
        enabled = preference.isEnabled,
        maxHeight = if (isResolution) 460.dp else null,
        onSelectedIndexChange = { index ->
            val value = entries[index].second
            if (value == null) onCustomResolution(preference) else preference.selectValue(value)
        },
    )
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
