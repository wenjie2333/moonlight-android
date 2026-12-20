package com.limelight.preferences

data class StreamDisplaySettings(
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrateKbps: Int,
    val source: PreferenceConfiguration.ResolutionSource = PreferenceConfiguration.ResolutionSource.PRESET,
) {
    constructor(config: PreferenceConfiguration, bitrateKbps: Int) :
        this(config.width, config.height, config.fps, bitrateKbps, config.resolutionSource)

    fun applyTo(config: PreferenceConfiguration, mobile: Boolean) {
        config.setResolution(width, height, source)
        config.fps = fps
        if (mobile) config.mobileBitrate = bitrateKbps else config.bitrate = bitrateKbps
    }
}
