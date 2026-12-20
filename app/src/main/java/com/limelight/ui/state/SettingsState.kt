@file:Suppress("DEPRECATION")

package com.limelight.ui.state

import android.content.DialogInterface
import android.content.SharedPreferences
import android.preference.ListPreference
import android.preference.Preference
import android.preference.PreferenceCategory
import android.preference.PreferenceGroup
import android.preference.PreferenceScreen
import android.preference.TwoStatePreference
import android.view.Display
import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import com.limelight.R
import com.limelight.binding.audio.AudioSettings
import com.limelight.preferences.*
import kotlin.math.roundToInt

internal const val VIRTUAL_KEYBOARD_KEY = "miuix_virtual_keyboard"
internal const val INTERFACE_SETTINGS_KEY = "miuix_interface_settings"
internal const val CAPABILITY_REPORT_KEY = "miuix_capability_report"
internal const val ABOUT_KEY = "miuix_about"
internal const val HDR_CALIBRATION_KEY = "hdr_calibration"

internal class SettingsState(private val prefs: SharedPreferences, display: Display?) {
    val hdrModes = if (PreferenceConfiguration.isShieldAtvFirmwareWithBrokenHdr()) listOf(StreamHdrMode.SDR)
        else StreamHdrMode.entries.filter { it.isSelectableOn(display) }
    var revision by mutableIntStateOf(0)
        private set
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
    val hdrMode get() = StreamHdrMode.read(prefs).takeIf { it in hdrModes } ?: StreamHdrMode.SDR
    val hdrLuminance get() = HdrLuminance.read(prefs)

    fun selectHdr(index: Int) {
        val mode = hdrModes.getOrNull(index) ?: return
        prefs.edit { putString(StreamHdrMode.KEY, mode.name) }
    }

    fun calibrate(value: HdrLuminance?) = HdrLuminance.write(prefs, value)
}

@Composable
internal fun rememberSettingsState(prefs: SharedPreferences, display: Display?): SettingsState {
    val state = remember(prefs, display) { SettingsState(prefs, display) }
    DisposableEffect(state) {
        prefs.registerOnSharedPreferenceChangeListener(state.listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(state.listener) }
    }
    return state
}

@Composable
internal fun settingsSections(screen: PreferenceScreen?, revision: Int, query: String): List<Pair<String?, List<Preference>>> {
    val profile = stringResource(R.string.settings_stream_profile)
    val interfaceKeywords = listOf(
        stringResource(R.string.interface_style),
        "Material 3 Expressive",
        "Miuix",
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
    return remember(screen, revision, query, interfaceKeywords, profile) {
        val profileKeys = setOf(PreferenceConfiguration.RESOLUTION_PREF_STRING, "list_fps",
            PreferenceConfiguration.BITRATE_PREF_STRING, "checkbox_separate_mobile_bitrate",
            PreferenceConfiguration.MOBILE_BITRATE_PREF_STRING, "checkbox_adaptive_bitrate")
        val sections = screen?.children()?.mapNotNull { section ->
            val group = section as? PreferenceCategory
            val matches = if (group != null) {
                val audio = if (group.key == "category_audio_settings") AudioSettings.read(group.sharedPreferences) else null
                group.children().filter { pref ->
                    when (pref.key) {
                        AudioSettings.FORMAT -> audio?.passthrough == true
                        AudioSettings.BUFFER -> audio?.wantsPassthrough == true
                        AudioSettings.IEC -> audio?.wantsPassthrough == true && audio.canUseAc3 &&
                            (audio.format == "ac3" || group.sharedPreferences.getString("list_audio_config", "2") != "2")
                        else -> true
                    }
                }.filter {
                    (it.key in profileKeys && profile.contains(query, ignoreCase = true)) ||
                        it.matches(query) || group.title.toString().contains(query, ignoreCase = true) ||
                        (it.key == INTERFACE_SETTINGS_KEY && interfaceKeywords.any { keyword ->
                            keyword.contains(query, ignoreCase = true)
                        })
                }
            } else listOf(section).filter { it.matches(query) || (it is PreferenceScreen && it.hasMatchingControls(query)) }
            matches.takeIf { it.isNotEmpty() }?.let { (if (group != null) group.title?.toString() else null) to it }
        }.orEmpty()
        val controls = sections.flatMap { it.second }.filter { it.key in profileKeys }
        if (controls.isEmpty()) return@remember sections
        listOf(profile to controls) + sections.mapNotNull { (title, entries) ->
            entries.filterNot { it.key in profileKeys }.takeIf { it.isNotEmpty() }?.let { title to it }
        }
    }
}

private fun PreferenceGroup.children() = List(preferenceCount) { getPreference(it) }
internal fun PreferenceScreen.hasMatchingControls(query: String) = children().any { section ->
    section.matches(query) || (section is PreferenceCategory && section.children().any { it.matches(query) })
}

private fun Preference.matches(query: String) = query.isEmpty() ||
    title.toString().contains(query, ignoreCase = true) || summary?.contains(query, ignoreCase = true) == true

internal fun TwoStatePreference.updateChecked(next: Boolean) {
    if (onPreferenceChangeListener?.onPreferenceChange(this, next) != false) isChecked = next
}

internal fun ConfirmDeleteOscPreference.confirmReset() = onClick(null, DialogInterface.BUTTON_POSITIVE)

internal val ListPreference.isFps get() = key == "list_fps"

internal val ListPreference.isResolution get() = key == PreferenceConfiguration.RESOLUTION_PREF_STRING

internal fun ListPreference.choices(customLabel: String): Pair<List<Pair<String, String?>>, Int> {
    val preference = this
    val current = preference.value
    val saved = if (isResolution) preference.savedCustomResolution() else null
    val options = preference.entries.zip(preference.entryValues) { label, value ->
        label.toString() to value.toString()
    }
    val all = buildList {
        addAll(options)
        if (preference.isFps) {
            val rates = CustomFrameRates.read(preference.sharedPreferences) + listOfNotNull(current?.toIntOrNull())
            for (fps in rates.distinct().sorted()) {
                if (preference.findIndexOfValue(fps.toString()) < 0) {
                    add(preference.context.getString(R.string.miuix_perf_integer_fps, fps) to fps.toString())
                }
            }
            add(customLabel to null)
        }
        if (isResolution) {
            for (value in listOfNotNull(current, saved).distinct()) {
                if (preference.findIndexOfValue(value) < 0) add(value.replace("x", " × ") to value)
            }
            add(customLabel to null)
        }
    }
    return all to all.indexOfFirst { (_, value) -> value != null && value == current }
}

internal fun ListPreference.selectValue(next: String) {
    if (value != next && onPreferenceChangeListener?.onPreferenceChange(this, next) != false) value = next
}

internal fun ListPreference.savedCustomResolution(): String? =
    sharedPreferences.getString(PreferenceConfiguration.SAVED_CUSTOM_RESOLUTION_PREF_STRING, null)
        ?: sharedPreferences.getString(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING, null)

internal fun ListPreference.removeCustomResolution() {
    val saved = savedCustomResolution() ?: return
    if (value == saved && findIndexOfValue(saved) < 0) {
        val fallback = PreferenceConfiguration.DEFAULT_RESOLUTION.takeIf { findIndexOfValue(it) >= 0 }
            ?: PreferenceConfiguration.RES_720P
        selectValue(fallback)
        if (value == saved) return
    }
    sharedPreferences.edit {
        remove(PreferenceConfiguration.SAVED_CUSTOM_RESOLUTION_PREF_STRING)
        remove(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING)
    }
}

internal fun resolutionDimension(text: String) = text.toIntOrNull()?.takeIf { it in 1..8192 }

internal val SeekBarPreference.directEntry get() = key == PreferenceConfiguration.BITRATE_PREF_STRING ||
    key == PreferenceConfiguration.MOBILE_BITRATE_PREF_STRING

internal fun parseSlider(text: String, divisor: Double, min: Int, max: Int): Int? =
    text.replace(',', '.').toDoubleOrNull()?.times(divisor)
        ?.takeIf { it.isFinite() && it >= min && it <= max }?.roundToInt()

internal fun SeekBarPreference.commitSlider(value: Int) = commitSetting(snapValue(this, value))

internal fun snapValue(preference: SeekBarPreference, value: Int): Int =
    ((value / preference.step.toFloat()).roundToInt() * preference.step).coerceIn(preference.minimum, preference.maximum)
