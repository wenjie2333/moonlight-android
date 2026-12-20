package com.limelight.binding.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.nvstream.jni.MoonBridge
import org.junit.Assert.*
import org.junit.Test

class AudioOutputDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun incompatibleDirectStreamRequestsOneSafeSession() {
        val settings = AudioSettings(true, "pcm")
        var retries = 0
        val renderer = AndroidAudioRenderer(context, false, settings, false, { retries++ }) {}
        val stereo = MoonBridge.AUDIO_CONFIGURATION_STEREO
        assertEquals(AudioPlan(2, AudioCodec.PCM), renderer.prepare(stereo, true))
        assertEquals(AndroidAudioRenderer.OUTPUT_UNAVAILABLE,
            renderer.setup(stereo, 48000, 1536, AudioCodec.PCM.id))
        try {
            assertEquals(0, renderer.setup(stereo, 48000, 240, AudioCodec.PCM.id))
            renderer.start()
            val data = ByteArray(960)
            repeat(3) { renderer.playEncodedAudio(data, 120) }
            assertEquals(0, retries)
            renderer.playEncodedAudio(data, 960)
            repeat(8) { renderer.playEncodedAudio(data, 120) }
            assertEquals(1, retries)
        } finally {
            renderer.cleanup()
        }
        val safe = AndroidAudioRenderer(context, false, settings, true, { fail() }) {}
        assertEquals(AudioPlan(2, AudioCodec.OPUS), safe.prepare(MoonBridge.AUDIO_CONFIGURATION_714_SURROUND, true))
        assertTrue(settings.wantsPassthrough)
    }

    @Test fun layoutFollowsCurrentOutput() {
        val settings = AudioSettings(spatial = true)
        val plan = AudioOutput.prepare(context, settings, 12, true)
        if (!AudioOutput.supportsLayout(context, 12, true)) assertTrue(plan.channels <= 8)
        assertTrue(plan.channels in listOf(2, 6, 8, 12))
    }

    @Test fun channelMasksAndSpatializationBehavior() {
        val config = MoonBridge.AUDIO_CONFIGURATION_714_SURROUND
        assertEquals(0xf63f0cca.toInt(), config.toInt())
        assertEquals(0xf63f000c.toInt(), config.surroundAudioInfo)
        assertEquals(12, Integer.bitCount(AudioOutput.mask(12)))
        if (Build.VERSION.SDK_INT >= 32) assertEquals(AudioFormat.CHANNEL_OUT_7POINT1POINT4, AudioOutput.mask(12))
        if (Build.VERSION.SDK_INT >= 33) {
            assertEquals(AudioAttributes.SPATIALIZATION_BEHAVIOR_AUTO, AudioOutput.attributes(false, true).spatializationBehavior)
            assertEquals(AudioAttributes.SPATIALIZATION_BEHAVIOR_NEVER, AudioOutput.attributes(false, false).spatializationBehavior)
        }
    }

    @Test fun nativeBridgeAndRealTracksSurvivePauseAndReconnect() {
        for (settings in listOf(AudioSettings(true, "pcm"), AudioSettings(spatial = true), AudioSettings())) {
            val renderer = AndroidAudioRenderer(context, false, settings, false, { fail("unexpected fallback") }) {}
            val requested = if (settings.spatial) MoonBridge.AUDIO_CONFIGURATION_714_SURROUND
                else MoonBridge.AUDIO_CONFIGURATION_STEREO
            val plan = renderer.prepare(requested, true)
            MoonBridge.setupBridge(null, renderer, null)
            try {
                renderer.setMuted(true)
                assertEquals(0, MoonBridge.bridgeArInit(plan.configuration.toInt(), 48000, 240, plan.codec.id))
                MoonBridge.bridgeArStart()
                repeat(4) { i ->
                    renderer.setMuted(i % 2 == 0)
                    if (plan.codec == AudioCodec.PCM) MoonBridge.bridgeArPlayEncoded(ByteArray(4096), 960)
                    else MoonBridge.bridgeArPlaySample(ShortArray(240 * plan.channels))
                }
                MoonBridge.bridgeArStop()
                MoonBridge.bridgeArCleanup()
            } finally {
                renderer.cleanup()
                MoonBridge.cleanupBridge()
            }
        }
    }
}
