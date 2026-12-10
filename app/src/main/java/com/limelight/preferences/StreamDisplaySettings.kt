package com.limelight.preferences

import java.io.Serializable

data class StreamDisplaySettings(
    val width: Int,
    val height: Int,
    val fps: Int,
    val bitrateKbps: Int,
) : Serializable {
    constructor(config: PreferenceConfiguration, bitrateKbps: Int) :
        this(config.width, config.height, config.fps, bitrateKbps)

    fun applyTo(config: PreferenceConfiguration) {
        config.width = width
        config.height = height
        config.fps = fps
    }
}
