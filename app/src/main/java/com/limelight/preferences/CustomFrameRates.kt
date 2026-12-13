package com.limelight.preferences

import android.content.SharedPreferences

internal object CustomFrameRates {
    const val KEY = "custom_frame_rates"

    fun label(text: String, fps: Int, maximum: Int?): String =
        if (maximum != null && maximum > 0 && fps > maximum) "$text ⚠︎" else text

    fun parse(value: String): Int? = value.toIntOrNull()?.takeIf { it in 1..1000 }

    fun read(prefs: SharedPreferences): List<Int> =
        prefs.getStringSet(KEY, null).orEmpty().mapNotNull(::parse).distinct().sorted()

    fun write(prefs: SharedPreferences, rates: List<Int>) {
        prefs.edit().putStringSet(KEY, rates.mapTo(mutableSetOf()) { it.toString() }).apply()
    }
}
