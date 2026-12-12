package com.limelight.preferences

import java.io.Serializable

data class StreamDisplaySettings(
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrateKbps: Int,
    val source: PreferenceConfiguration.ResolutionSource = PreferenceConfiguration.ResolutionSource.PRESET,
) : Serializable {
    constructor(config: PreferenceConfiguration, bitrateKbps: Int) :
        this(config.width, config.height, config.fps, bitrateKbps, config.resolutionSource)

    fun applyTo(config: PreferenceConfiguration) {
        config.setResolution(width, height, source)
        config.fps = fps
    }
}
