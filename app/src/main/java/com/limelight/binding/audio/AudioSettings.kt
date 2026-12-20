package com.limelight.binding.audio

import android.content.SharedPreferences
import com.limelight.nvstream.jni.MoonBridge
import java.io.Serializable

// Values crossing the JNI boundary are shared with audio_protocol.h.
enum class AudioCodec(val id: Int, val label: String) {
    OPUS(0, "Opus"), AC3(1, "AC-3"), EAC3(2, "E-AC-3"), PCM(3, "PCM")
}

data class AudioPlan(val channels: Int, val codec: AudioCodec) {
    val configuration: MoonBridge.AudioConfiguration
        get() = when (channels) {
            12 -> MoonBridge.AUDIO_CONFIGURATION_714_SURROUND
            8 -> MoonBridge.AUDIO_CONFIGURATION_71_SURROUND
            6 -> MoonBridge.AUDIO_CONFIGURATION_51_SURROUND
            else -> MoonBridge.AUDIO_CONFIGURATION_STEREO
        }
}

/** Preferences belong to the host session. Re-check the output route for each connection. */
data class AudioSettings(
    val passthrough: Boolean = false,
    val format: String = "auto",
    val bufferBytes: Int = 16384,
    val iec61937: Boolean = false,
    val spatial: Boolean = false,
) : Serializable {
    val wantsPassthrough get() = passthrough && format != "opus"
    val canUseAc3 get() = format == "ac3" || format == "auto"

    fun resolve(
        requested: Int,
        foundation: Boolean,
        supportsPcm: (Int) -> Boolean,
        supportsDolby: (AudioCodec, Boolean) -> Boolean,
    ): AudioPlan {
        val limit = if (foundation) requested else minOf(requested, 8)
        val opusChannels = listOf(12, 8, 6).firstOrNull { it <= limit && supportsPcm(it) } ?: 2
        val opus = AudioPlan(opusChannels, AudioCodec.OPUS)
        if (!foundation || !wantsPassthrough) return opus
        val channels = minOf(requested, 6)
        val codec = when (format) {
            "pcm" -> AudioCodec.PCM
            "ac3" -> AudioCodec.AC3
            "eac3" -> AudioCodec.EAC3
            "auto" -> if (channels == 2) AudioCodec.PCM else AudioCodec.AC3
            else -> return opus
        }
        // A Dolby carrier is stereo, independent of the number of encoded channels.
        if (codec != AudioCodec.PCM) {
            if (supportsDolby(codec, codec == AudioCodec.AC3 && iec61937)) return AudioPlan(channels, codec)
            if (format != "auto") return opus
        }
        return AudioPlan(if (channels == 6 && supportsPcm(6)) 6 else 2, AudioCodec.PCM)
    }

    companion object {
        const val PASSTHROUGH = "checkbox_enable_audio_passthrough"
        const val FORMAT = "list_audio_codec"
        const val BUFFER = "list_audio_passthrough_buffer"
        const val IEC = "checkbox_ac3_iec61937"
        const val SPATIAL = "checkbox_enable_spatializer"

        @JvmStatic
        fun read(prefs: SharedPreferences) = AudioSettings(
            prefs.getBoolean(PASSTHROUGH, false),
            prefs.getString(FORMAT, "auto") ?: "auto",
            when (prefs.getString(BUFFER, "normal")) {
                "low" -> 8192
                "high" -> 32768
                else -> 16384
            },
            prefs.getBoolean(IEC, false),
            prefs.getBoolean(SPATIAL, false),
        )
    }
}
