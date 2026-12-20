package com.limelight.nvstream

/** Ordered milestones for one launch or resume attempt. */
enum class ConnectionStage {
    WAITING,
    CLIENT_READY,
    HOST_VERIFIED,
    APP_READY,

    // The remaining entries follow the 1-based STAGE_* IDs in Limelight.h.
    PLATFORM_INIT,
    NAME_RESOLUTION,
    AUDIO_STREAM_INIT,
    RTSP_HANDSHAKE,
    CONTROL_STREAM_INIT,
    VIDEO_STREAM_INIT,
    INPUT_STREAM_INIT,
    CONTROL_STREAM_START,
    VIDEO_STREAM_START,
    AUDIO_STREAM_START,
    INPUT_STREAM_START;

    val progress: Float get() = ordinal.toFloat() / entries.lastIndex

    companion object {
        @JvmStatic
        fun fromNative(id: Int): ConnectionStage? =
            if (id > 0) entries.getOrNull(APP_READY.ordinal + id) else null
    }
}
