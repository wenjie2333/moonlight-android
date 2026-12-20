package com.limelight.streaming

import com.limelight.nvstream.ConnectionStage
import com.limelight.nvstream.jni.MoonBridge.*
import com.limelight.preferences.PreferenceConfiguration
import com.limelight.preferences.PreferenceConfiguration.*
import com.limelight.preferences.StreamDisplaySettings
import org.junit.Assert.*
import org.junit.Test

class StreamConfigTest {
    @Test fun connectionProgressIncludesLaunchAndAllNativeStages() {
        assertEquals(0f, ConnectionStage.WAITING.progress, 0f)
        assertNull(ConnectionStage.fromNative(0))
        assertEquals(ConnectionStage.PLATFORM_INIT, ConnectionStage.fromNative(1))
        assertEquals(ConnectionStage.RTSP_HANDSHAKE, ConnectionStage.fromNative(4))
        var previous = ConnectionStage.APP_READY.progress
        for (id in 1..11) {
            val next = requireNotNull(ConnectionStage.fromNative(id)).progress
            assertTrue(next > previous && next <= 1f)
            previous = next
        }
        assertEquals(1f, previous, 0f)
        assertNull(ConnectionStage.fromNative(12))
    }

    @Test fun changingResolutionSourceDoesNotDependOnDimensions() {
        for (before in ResolutionSource.values()) for (after in ResolutionSource.values()) {
            val config = PreferenceConfiguration()
            config.setResolution(1920, 1080, before)
            val settings = StreamDisplaySettings(1920, 1080, 90, 20000, after)
            settings.applyTo(config, mobile = false)
            assertEquals(after == ResolutionSource.NATIVE, config.isNativeResolution)
            assertEquals(settings, StreamDisplaySettings(config, 20000))
        }
    }

    @Test fun sessionBitrateOnlyChangesTheActiveNetwork() {
        val config = PreferenceConfiguration().apply { bitrate = 40000; mobileBitrate = 5000 }
        StreamDisplaySettings(config, 26000).applyTo(config, mobile = false)
        assertEquals(26000, config.bitrateForNetwork(false))
        assertEquals(5000, config.bitrateForNetwork(true))
        StreamDisplaySettings(config, 7000).applyTo(config, mobile = true)
        assertEquals(26000, config.bitrateForNetwork(false))
        assertEquals(7000, config.bitrateForNetwork(true))
    }

    @Test fun cappedFrameRateHandlesFractionalRefreshAndFallbacks() {
        fun check(request: Int, hz: Float, expected: Int, pacing: Int) {
            val config = PreferenceConfiguration().apply { fps = request; framePacing = FRAME_PACING_CAP_FPS }
            assertEquals(expected, StreamConfigFactory.selectFrameRate(config, hz))
            assertEquals(pacing, config.framePacing)
            assertEquals(request, config.fps)
        }
        check(60, 59.94f, 59, FRAME_PACING_CAP_FPS)
        check(63, 60f, 59, FRAME_PACING_CAP_FPS)
        check(64, 60f, 64, FRAME_PACING_BALANCED)
        check(48, 48f, 48, FRAME_PACING_BALANCED)
        check(60, 120f, 60, FRAME_PACING_CAP_FPS)
    }

    @Test fun hdrPrefersCodecWithTenBitDecoder() {
        assertEquals(VIDEO_FORMAT_H264 or VIDEO_FORMAT_H265 or VIDEO_FORMAT_H265_MAIN10,
            StreamConfigFactory.selectVideoFormats(true, true, true, true, false))
        assertEquals(VIDEO_FORMAT_H264 or VIDEO_FORMAT_AV1_MAIN8 or VIDEO_FORMAT_AV1_MAIN10,
            StreamConfigFactory.selectVideoFormats(true, true, true, false, true))
    }

    @Test fun unsupportedDecodersAreExcluded() {
        assertEquals(VIDEO_FORMAT_H264, StreamConfigFactory.selectVideoFormats(false, false, false, false, false))
    }

    @Test fun reconnectBudgetResetsOnlyAfterStableConnection() {
        assertEquals(1, StreamReconnectController.nextAttempt(0, false, 0))
        assertEquals(3, StreamReconnectController.nextAttempt(2, true, 29999))
        assertEquals(0, StreamReconnectController.nextAttempt(3, true, 29999))
        assertEquals(0, StreamReconnectController.nextAttempt(3, false, 60000))
        assertEquals(1, StreamReconnectController.nextAttempt(3, true, 30000))
    }
}
