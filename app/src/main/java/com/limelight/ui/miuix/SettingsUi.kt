@file:Suppress("DEPRECATION")

package com.limelight.ui.miuix

import androidx.core.content.edit

import android.content.DialogInterface
import android.content.Intent
import android.content.SharedPreferences
import android.preference.ListPreference
import android.preference.Preference
import android.preference.PreferenceGroup
import android.preference.PreferenceScreen
import android.preference.TwoStatePreference
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.DisposableEffect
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
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.preferences.SeekBarPreference
import com.limelight.preferences.StreamHdrMode
import com.limelight.preferences.WebLauncherPreference
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

private const val VIRTUAL_KEYBOARD_KEY = "miuix_virtual_keyboard"
private const val INTERFACE_SETTINGS_KEY = "miuix_interface_settings"
private const val CAPABILITY_REPORT_KEY = "miuix_capability_report"
private const val ABOUT_KEY = "miuix_about"
private const val HDR_CALIBRATION_KEY = "hdr_calibration"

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
    openAbout: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    val query = search.trim()
    var revision by remember { mutableIntStateOf(0) }
    var picker by remember(screen) { mutableStateOf<Preference?>(null) }
    var customResolution by remember(screen) { mutableStateOf<ListPreference?>(null) }
    var calibratingHdr by remember(screen) { mutableStateOf(false) }
    val prefs = rememberDefaultPreferences()
    val display = LocalView.current.display
    val hdrModes = remember(display) {
        if (PreferenceConfiguration.isShieldAtvFirmwareWithBrokenHdr()) listOf(StreamHdrMode.SDR)
        else StreamHdrMode.entries.filter { it.isSelectableOn(display) }
    }
    val hdrMode = remember(prefs, revision, hdrModes) {
        StreamHdrMode.read(prefs).takeIf { it in hdrModes } ?: StreamHdrMode.SDR
    }
    val hdrLuminance = remember(prefs, revision) { HdrLuminance.read(prefs) }

    DisposableEffect(screen) {
        val prefs = screen?.sharedPreferences
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        prefs?.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs?.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val interfaceKeywords = listOf(
        stringResource(R.string.miuix_light_mode),
        stringResource(R.string.miuix_dark_mode),
        stringResource(R.string.miuix_follow_system),
        stringResource(R.string.miuix_dynamic_colors),
        stringResource(R.string.miuix_theme_color),
        stringResource(R.string.miuix_enable_blur),
        stringResource(R.string.miuix_predictive_back),
        stringResource(R.string.miuix_back_style),
        stringResource(R.string.title_language_list),
        stringResource(R.string.title_checkbox_small_icon_mode),
    )
    val sections = remember(screen, revision, query, interfaceKeywords) {
        screen?.children()?.mapNotNull { section ->
            val group = section as? PreferenceGroup
            val matches = if (group != null) {
                group.children().filter {
                    it.matches(query) || group.title.toString().contains(query, ignoreCase = true) ||
                        (it.key == INTERFACE_SETTINGS_KEY && interfaceKeywords.any { keyword ->
                            keyword.contains(query, ignoreCase = true)
                        })
                }
            } else listOf(section).filter { it.matches(query) }
            matches.takeIf { it.isNotEmpty() }?.let { (if (group != null) group.title?.toString() else null) to it }
        }.orEmpty()
    }
    MoonlightPage(title = stringResource(R.string.miuix_settings), onBack = onBack, scrollHaptics = true) { insets ->
        SearchableList(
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
                Column {
                    if (title != null) SmallTitle(
                        title,
                        insideMargin = PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 8.dp),
                    )
                    Card {
                        entries.forEach { preference ->
                            when (preference.key) {
                                StreamHdrMode.KEY -> GlassDropdownPreference(
                                    title = preference.title.toString(),
                                    summary = when {
                                        hdrMode.foundationRequest != 0 -> stringResource(R.string.miuix_hdr_requires_foundation)
                                        hdrModes.size == 1 -> stringResource(R.string.miuix_stream_hdr_unavailable)
                                        else -> null
                                    },
                                    backdrop = LocalPageBackdrop.current,
                                    items = hdrModes.map { it.label },
                                    selectedIndex = hdrModes.indexOf(hdrMode),
                                    enabled = hdrModes.size > 1,
                                    onSelectedIndexChange = { index ->
                                        prefs.edit { putString(StreamHdrMode.KEY, hdrModes[index].name) }
                                    },
                                )
                                HDR_CALIBRATION_KEY -> ArrowPreference(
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
                                    ArrowPreference(title = preference.title.toString().trim(), onClick = openInterfaceSettings)
                                ABOUT_KEY ->
                                    ArrowPreference(title = preference.title.toString(), onClick = openAbout)
                                CAPABILITY_REPORT_KEY -> ArrowPreference(
                                    title = preference.title.toString(),
                                    summary = preference.summary?.toString(),
                                    onClick = openCapabilityReport,
                                )
                                VIRTUAL_KEYBOARD_KEY -> ArrowPreference(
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
        }
        when (val preference = picker) {
            is SeekBarPreference -> SliderDialog(preference) { picker = null }
            is ConfirmDeleteOscPreference -> OverlayDialog(
                show = true,
                title = preference.dialogTitle?.toString() ?: preference.title.toString(),
                summary = preference.dialogMessage?.toString(),
                onDismissRequest = { picker = null },
            ) {
                DialogButtons(
                    positive = preference.positiveButtonText?.toString() ?: stringResource(android.R.string.ok),
                    onPositive = { preference.onClick(null, DialogInterface.BUTTON_POSITIVE); picker = null },
                    negative = stringResource(android.R.string.cancel),
                    onNegative = { picker = null }
                )
            }
        }
        if (calibratingHdr) {
            HdrCalibrationDialog(hdrLuminance, HdrLuminance.fromDisplay(display), onDismiss = { calibratingHdr = false }) {
                HdrLuminance.write(prefs, it)
                calibratingHdr = false
            }
        }
        customResolution?.let { preference ->
            CustomResolutionDialog(preference) { customResolution = null }
        }
    }
}

private fun PreferenceGroup.children() = List(preferenceCount) { getPreference(it) }
private fun Preference.matches(query: String) = query.isEmpty() ||
    title.toString().contains(query, ignoreCase = true) || summary?.contains(query, ignoreCase = true) == true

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
        is TwoStatePreference -> SwitchPreference(
            title = title,
            summary = summary,
            checked = checked == true,
            enabled = preference.isEnabled,
            onCheckedChange = { next ->
                if (preference.onPreferenceChangeListener?.onPreferenceChange(preference, next) != false) {
                    preference.isChecked = next
                }
            },
        )
        is ListPreference -> ListChoice(preference, revision, onCustomResolution)
        is SeekBarPreference, is ConfirmDeleteOscPreference -> ArrowPreference(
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
        is WebLauncherPreference -> ArrowPreference(title = title, summary = summary, onClick = preference::onClick)
    }
}

@Composable
private fun ListChoice(
    preference: ListPreference,
    revision: Int,
    onCustomResolution: (ListPreference) -> Unit,
) {
    val isResolution = preference.key == PreferenceConfiguration.RESOLUTION_PREF_STRING
    val customLabel = stringResource(R.string.miuix_custom_resolution)
    val (entries, selectedIndex) = remember(preference, revision, customLabel) {
        val current = preference.value
        val saved = if (isResolution) preference.savedCustomResolution() else null
        val options = preference.entries.zip(preference.entryValues) { label, value ->
            label.toString() to value.toString()
        }
        val all = buildList {
            addAll(options)
            if (isResolution) {
                for (value in listOfNotNull(current, saved).distinct()) {
                    if (preference.findIndexOfValue(value) < 0) add(value.replace("x", " × ") to value)
                }
                add(customLabel to null)
            }
        }
        all to all.indexOfFirst { (_, value) -> value != null && value == current }
    }
    GlassDropdownPreference(
        title = preference.title.toString(),
        backdrop = LocalPageBackdrop.current,
        items = entries.map { it.first },
        selectedIndex = selectedIndex,
        enabled = preference.isEnabled,
        sizing = if (isResolution) GlassPopupSizing(maxHeight = 460.dp) else GlassPopupSizing(),
        onSelectedIndexChange = { index ->
            val value = entries[index].second
            if (value == null) onCustomResolution(preference) else preference.selectValue(value)
        },
    )
}

private fun ListPreference.selectValue(next: String) {
    if (value != next && onPreferenceChangeListener?.onPreferenceChange(this, next) != false) value = next
}

private fun ListPreference.savedCustomResolution(): String? =
    sharedPreferences.getString(PreferenceConfiguration.SAVED_CUSTOM_RESOLUTION_PREF_STRING, null)
        ?: sharedPreferences.getString(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING, null)

@Composable
private fun CustomResolutionDialog(preference: ListPreference, close: () -> Unit) {
    val saved = remember(preference) { preference.savedCustomResolution() }
    val current = (saved ?: preference.value.orEmpty()).split('x', limit = 2)
    val widthInput = rememberTextFieldState(current.first())
    val heightInput = rememberTextFieldState(current.getOrElse(1) { "" })
    val width = widthInput.text.toString().toIntOrNull()?.takeIf { it in 1..8192 }
    val height = heightInput.text.toString().toIntOrNull()?.takeIf { it in 1..8192 }
    OverlayDialog(show = true, title = stringResource(R.string.miuix_custom_resolution), onDismissRequest = close) {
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
                TextButton(
                    text = stringResource(R.string.miuix_remove_custom_resolution),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (preference.value == saved && preference.findIndexOfValue(saved) < 0) {
                            val fallback = PreferenceConfiguration.DEFAULT_RESOLUTION.takeIf {
                                preference.findIndexOfValue(it) >= 0
                            } ?: PreferenceConfiguration.RES_720P
                            preference.selectValue(fallback)
                        }
                        preference.sharedPreferences.edit {
                            remove(PreferenceConfiguration.SAVED_CUSTOM_RESOLUTION_PREF_STRING)
                            remove(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING)
                        }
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
    val directEntry = preference.key == PreferenceConfiguration.BITRATE_PREF_STRING ||
        preference.key == PreferenceConfiguration.MOBILE_BITRATE_PREF_STRING
    val input = rememberTextFieldState((value.toDouble() / preference.valueDivisor).toString())
    val parsed = input.text.toString().replace(',', '.').toDoubleOrNull()?.times(preference.valueDivisor)
        ?.takeIf { it.isFinite() && it >= preference.minimum && it <= preference.maximum }?.roundToInt()
    OverlayDialog(show = true, title = preference.title.toString(), onDismissRequest = close) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (directEntry) {
                TextField(
                    input, modifier = Modifier.fillMaxWidth(), label = preference.valueSuffix.orEmpty(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
            } else Text(preference.formatValue(value), style = MiuixTheme.textStyles.title2)
            Slider(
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
                onPositive = { preference.commitSetting(snapValue(preference, parsed.takeIf { directEntry } ?: value)); close() },
                negative = stringResource(android.R.string.cancel),
                onNegative = close,
                enabled = !directEntry || parsed != null,
            )
        }
    }
}

private fun snapValue(preference: SeekBarPreference, value: Int): Int =
    ((value / preference.step.toFloat()).roundToInt() * preference.step).coerceIn(preference.minimum, preference.maximum)
