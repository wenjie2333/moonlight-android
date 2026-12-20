package com.limelight.preferences

import androidx.core.content.edit

import android.content.SharedPreferences
import com.limelight.binding.video.DolbyVisionDecoder
import android.view.Display

enum class StreamHdrMode(
    val label: String,
    val displayType: Int,
    val foundationRequest: Int = 0,
    val hlgBase: Boolean = false,
) {
    SDR("SDR", 0),
    HDR10("HDR10", Display.HdrCapabilities.HDR_TYPE_HDR10),
    HDR10_PLUS("HDR10+", Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS, foundationRequest = 1),
    HLG("HLG", Display.HdrCapabilities.HDR_TYPE_HLG, foundationRequest = 2, hlgBase = true),
    DOLBY_VISION_81("Dolby Vision 8.1", Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION, foundationRequest = 4),
    DOLBY_VISION_84("Dolby Vision 8.4", Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION, foundationRequest = 5, hlgBase = true);

    val isDolbyVision: Boolean get() = displayType == Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION

    fun isSupportedOn(display: Display?): Boolean =
        this == SDR || display?.hdrCapabilities?.supportedHdrTypes?.contains(displayType) == true

    fun isSelectableOn(display: Display?): Boolean =
        isSupportedOn(display) && (!isDolbyVision || DolbyVisionDecoder.find() != null)

    companion object {
        const val KEY = "list_hdr_mode"
        const val LEGACY_KEY = "checkbox_enable_hdr"

        @JvmStatic
        fun read(prefs: SharedPreferences): StreamHdrMode {
            val saved = prefs.getString(KEY, null)
            return entries.firstOrNull { it.name == saved }
                ?: if (prefs.getBoolean(LEGACY_KEY, false)) HDR10 else SDR
        }
    }
}

@ConsistentCopyVisibility
data class HdrLuminance private constructor(
    val peak: Float,
    val fullScreen: Float,
    val blackLevel: Float,
) : java.io.Serializable {
    companion object {
        const val PEAK_KEY = "hdr_peak_nits"
        const val FULL_SCREEN_KEY = "hdr_full_screen_nits"
        const val BLACK_LEVEL_KEY = "hdr_black_level_nits"

        @JvmStatic
        fun read(prefs: SharedPreferences): HdrLuminance? =
            create(prefs.getFloat(PEAK_KEY, Float.NaN), prefs.getFloat(FULL_SCREEN_KEY, Float.NaN),
                prefs.getFloat(BLACK_LEVEL_KEY, Float.NaN))

        fun write(prefs: SharedPreferences, luminance: HdrLuminance?) {
            prefs.edit {
                if (luminance == null) {
                    remove(PEAK_KEY).remove(FULL_SCREEN_KEY).remove(BLACK_LEVEL_KEY)
                } else {
                    putFloat(PEAK_KEY, luminance.peak)
                        .putFloat(FULL_SCREEN_KEY, luminance.fullScreen)
                        .putFloat(BLACK_LEVEL_KEY, luminance.blackLevel)
                }
            }
        }

        @JvmStatic
        fun fromDisplay(display: Display?): HdrLuminance? {
            val caps = display?.hdrCapabilities ?: return null
            if (caps.supportedHdrTypes.isEmpty()) return null
            return create(caps.desiredMaxLuminance, caps.desiredMaxAverageLuminance, caps.desiredMinLuminance)
        }

        fun create(peak: Float, fullScreen: Float, blackLevel: Float): HdrLuminance? =
            if (peak in 1f..10_000f && fullScreen in 1f..peak && blackLevel in 0f..minOf(100f, fullScreen)) {
                HdrLuminance(peak, fullScreen, blackLevel)
            } else null
    }
}
