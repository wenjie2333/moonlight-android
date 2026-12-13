@file:Suppress("DEPRECATION")

package com.limelight.ui.miuix

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.preference.PreferenceManager
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.limelight.R
import com.limelight.preferences.PreferenceConfiguration

internal enum class UiStyle(val label: String) {
    Miuix("Miuix"), Expressive("Material 3 Expressive"),
}

internal enum class AppearanceMode(val fixedDark: Boolean?) {
    System(null), Light(false), Dark(true),
}

internal enum class BackStyle {
    Miuix, Aosp,
}

internal enum class ThemeColor(@StringRes val label: Int, val color: Color?) {
    System(R.string.miuix_system_colors, null),
    Blue(R.string.miuix_color_blue, Color(0xFF3482FF)),
    Green(R.string.miuix_color_green, Color(0xFF36D167)),
    Purple(R.string.miuix_color_purple, Color(0xFF7C4DFF)),
    Yellow(R.string.miuix_color_yellow, Color(0xFFFFB21D)),
    Orange(R.string.miuix_color_orange, Color(0xFFFF5722)),
    Pink(R.string.miuix_color_pink, Color(0xFFE91E63)),
    Teal(R.string.miuix_color_teal, Color(0xFF00BCD4)),
}

internal data class InterfaceOptions(
    val mode: AppearanceMode,
    val themeColor: ThemeColor,
    val dynamicColors: Boolean,
    val blur: Boolean,
    val predictiveBack: Boolean,
    val backStyle: BackStyle,
    val smallIcons: Boolean,
    val style: UiStyle = UiStyle.Miuix,
)

internal val LocalInterfaceOptions = staticCompositionLocalOf<InterfaceOptions> {
    error("MoonlightTheme must provide interface options")
}

internal object InterfaceOptionKeys {
    const val Style = "ui_style"
    const val Mode = "miuix_theme_mode"
    const val Color = "miuix_theme_color"
    const val DynamicColors = "miuix_dynamic_colors"
    const val Blur = "miuix_enable_blur"
    const val PredictiveBack = "miuix_predictive_back"
    const val BackStyle = "miuix_back_style"
    const val SmallIcons = PreferenceConfiguration.SMALL_ICONS_PREF_STRING
}

@Composable
internal fun rememberDefaultPreferences(): SharedPreferences {
    val context = LocalContext.current.applicationContext
    return remember(context) { PreferenceManager.getDefaultSharedPreferences(context) }
}

@Composable
internal fun rememberInterfaceOptions(): InterfaceOptions {
    val context = LocalContext.current.applicationContext
    val prefs = rememberDefaultPreferences()
    var options by remember(prefs) { mutableStateOf(readInterfaceOptions(context, prefs)) }
    DisposableEffect(context, prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            options = readInterfaceOptions(context, prefs)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        options = readInterfaceOptions(context, prefs)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return options
}

private fun readInterfaceOptions(context: Context, prefs: SharedPreferences): InterfaceOptions =
    InterfaceOptions(
        style = UiStyle.entries.firstOrNull { it.name == prefs.getString(InterfaceOptionKeys.Style, null) } ?: UiStyle.Miuix,
        mode = AppearanceMode.entries.firstOrNull { it.name == prefs.getString(InterfaceOptionKeys.Mode, null) }
            ?: AppearanceMode.System,
        themeColor = ThemeColor.entries.firstOrNull { it.name == prefs.getString(InterfaceOptionKeys.Color, null) }
            ?: ThemeColor.System,
        dynamicColors = prefs.getBoolean(InterfaceOptionKeys.DynamicColors, false),
        blur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && prefs.getBoolean(InterfaceOptionKeys.Blur, true),
        predictiveBack = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && prefs.getBoolean(InterfaceOptionKeys.PredictiveBack, true),
        backStyle = BackStyle.entries.firstOrNull { it.name == prefs.getString(InterfaceOptionKeys.BackStyle, null) }
            ?: BackStyle.Aosp,
        smallIcons = prefs.getBoolean(InterfaceOptionKeys.SmallIcons, PreferenceConfiguration.getDefaultSmallMode(context)),
    )
