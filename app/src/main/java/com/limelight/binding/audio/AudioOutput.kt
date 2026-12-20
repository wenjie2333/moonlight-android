package com.limelight.binding.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import com.limelight.LimeLog

internal object AudioOutput {
    private const val RATE = 48000

    // Android speaker bits differ from the Windows mask sent to the host.
    @JvmStatic
    fun mask(channels: Int): Int = when (channels) {
        2 -> AudioFormat.CHANNEL_OUT_STEREO
        4 -> AudioFormat.CHANNEL_OUT_QUAD
        6 -> AudioFormat.CHANNEL_OUT_5POINT1
        8 -> AudioFormat.CHANNEL_OUT_7POINT1_SURROUND
        12 -> if (Build.VERSION.SDK_INT >= 32) AudioFormat.CHANNEL_OUT_7POINT1POINT4 else 0xB58FC
        else -> 0
    }

    private fun encoding(codec: AudioCodec, iec: Boolean) = when (codec) {
        AudioCodec.PCM -> AudioFormat.ENCODING_PCM_16BIT
        AudioCodec.AC3 -> if (iec) AudioFormat.ENCODING_IEC61937 else AudioFormat.ENCODING_AC3
        AudioCodec.EAC3 -> AudioFormat.ENCODING_E_AC3
        AudioCodec.OPUS -> error("Opus uses the decoded audio path")
    }

    private fun format(encoding: Int, channels: Int) = AudioFormat.Builder()
        .setEncoding(encoding).setSampleRate(RATE).setChannelMask(mask(channels)).build()

    @JvmStatic
    fun attributes(dolby: Boolean, spatial: Boolean): AudioAttributes = AudioAttributes.Builder()
        .setUsage(if (dolby) AudioAttributes.USAGE_MEDIA else AudioAttributes.USAGE_GAME)
        .setContentType(if (dolby) AudioAttributes.CONTENT_TYPE_MUSIC else AudioAttributes.CONTENT_TYPE_MOVIE)
        .apply {
            if (Build.VERSION.SDK_INT >= 33) {
                setSpatializationBehavior(if (spatial) AudioAttributes.SPATIALIZATION_BEHAVIOR_AUTO
                    else AudioAttributes.SPATIALIZATION_BEHAVIOR_NEVER)
            }
        }.build()

    @Suppress("DEPRECATION")
    private fun supportsDolby(codec: AudioCodec, iec: Boolean): Boolean = runCatching {
        val encoding = encoding(codec, iec)
        val format = format(encoding, 2)
        val attributes = attributes(dolby = true, spatial = false)
        val direct = if (Build.VERSION.SDK_INT >= 33) {
            AudioManager.getDirectPlaybackSupport(format, attributes) and
                AudioManager.DIRECT_PLAYBACK_BITSTREAM_SUPPORTED != 0
        } else AudioTrack.isDirectPlaybackSupported(format, attributes)
        direct && AudioTrack.getMinBufferSize(RATE, format.channelMask, encoding) > 0
    }.getOrDefault(false)

    @JvmStatic
    fun spatialAvailable(context: Context, channels: Int): Boolean =
        Build.VERSION.SDK_INT >= 33 && runCatching {
            val processor = context.getSystemService(AudioManager::class.java).spatializer
            processor.isAvailable && processor.isEnabled && processor.canBeSpatialized(
                attributes(false, true), format(AudioFormat.ENCODING_PCM_16BIT, channels))
        }.getOrDefault(false)

    @JvmStatic
    @Suppress("DEPRECATION")
    fun supportsLayout(context: Context, channels: Int, spatial: Boolean): Boolean {
        if (channels != 12) return true
        if (spatial && spatialAvailable(context, channels)) return true
        // getMinBufferSize also succeeds when the system would downmix to stereo.
        return runCatching {
            val pcm = format(AudioFormat.ENCODING_PCM_16BIT, channels)
            val attrs = attributes(false, false)
            if (Build.VERSION.SDK_INT >= 33)
                AudioManager.getDirectPlaybackSupport(pcm, attrs) != AudioManager.DIRECT_PLAYBACK_NOT_SUPPORTED
            else AudioTrack.isDirectPlaybackSupported(pcm, attrs)
        }.getOrDefault(false)
    }

    @JvmStatic
    fun prepare(context: Context, settings: AudioSettings, channels: Int, foundation: Boolean): AudioPlan =
        settings.resolve(channels, foundation, { count ->
            runCatching {
                supportsLayout(context, count, settings.spatial) &&
                    AudioTrack.getMinBufferSize(RATE, mask(count), AudioFormat.ENCODING_PCM_16BIT) > 0
            }.getOrDefault(false)
        }, ::supportsDolby)

    fun open(codec: AudioCodec, channels: Int, iec: Boolean, preferred: Int): AudioTrack {
        require(channels == 2 || channels == 6)
        val dolby = codec != AudioCodec.PCM
        val encoding = encoding(codec, iec)
        // The Dolby payload describes its own layout. Use a stereo carrier on HDMI.
        val format = format(encoding, if (dolby) 2 else channels)
        val minimum = AudioTrack.getMinBufferSize(RATE, format.channelMask, encoding)
        require(minimum > 0)
        val quantum = when {
            iec -> Ac3Iec61937Packetizer.BURST_BYTES
            dolby -> 1
            else -> channels * 2
        }
        // Each 32 ms, 640 kbps AC-3 frame becomes one IEC burst.
        val target = if (iec) ((preferred + 2559) / 2560) * quantum else preferred
        val bytes = ((maxOf(minimum, target) + quantum - 1) / quantum) * quantum
        return AudioTrack.Builder().setAudioAttributes(attributes(dolby, spatial = false))
            .setAudioFormat(format).setBufferSizeInBytes(bytes).setTransferMode(AudioTrack.MODE_STREAM).build()
    }
}

/** One reusable sink per session. AudioTrack writes run only on the native decoder thread. */
internal class PassthroughOutput(
    private val codec: AudioCodec,
    private val channels: Int,
    settings: AudioSettings,
) : Ac3Iec61937Packetizer.Sink {
    private val iec = codec == AudioCodec.AC3 && settings.iec61937
    private val packetizer = if (iec) Ac3Iec61937Packetizer() else null
    val track = AudioOutput.open(codec, channels, iec, settings.bufferBytes)
    @Volatile private var paused = true
    private var warned = false

    fun setMuted(muted: Boolean) {
        if (paused == muted) return
        if (muted) {
            paused = true
            track.pause()
            track.flush()
        } else {
            track.play()
            paused = false
        }
    }

    fun play(data: ByteArray, length: Int): WriteResult {
        if (paused) return WriteResult.PAUSED
        // Foundation emits a complete frame per RTP packet. A server ignoring
        // the extension must never feed compressed audio to a PCM track.
        if (!validPacket(codec, channels, data, length)) {
            warnOnce("Unexpected $codec audio packet ($length bytes)")
            return WriteResult.INVALID
        }
        try {
            if (packetizer != null) packetizer.append(data, length, this)
            else writeFully(length) { offset, size -> track.write(data, offset, size, AudioTrack.WRITE_BLOCKING) }
            return if (paused) WriteResult.PAUSED else WriteResult.OK
        } catch (e: RuntimeException) {
            if (paused) return WriteResult.PAUSED
            warnOnce("Audio passthrough failed: ${e.message}")
            return if (e is DeadTrack) WriteResult.DEAD else WriteResult.FAILED
        }
    }

    override fun write(words: ShortArray) {
        writeFully(words.size) { offset, size -> track.write(words, offset, size, AudioTrack.WRITE_BLOCKING) }
    }

    private inline fun writeFully(length: Int, write: (Int, Int) -> Int) {
        var offset = 0
        while (!paused && offset < length) {
            val written = write(offset, length - offset)
            if (written == AudioTrack.ERROR_DEAD_OBJECT) throw DeadTrack()
            check(written > 0) { "AudioTrack write failed: $written" }
            offset += written
        }
    }

    private fun warnOnce(message: String) {
        if (!warned) LimeLog.warning(message)
        warned = true
    }

    fun release() {
        paused = true
        track.release()
    }

    companion object {
        fun validPacket(codec: AudioCodec, channels: Int, data: ByteArray, length: Int): Boolean {
            if (length !in 6..data.size) return false
            if (codec == AudioCodec.PCM) return length == 240 * channels * 2
            if (data[0].toInt() != 0x0b || data[1].toInt() != 0x77) return false
            val bsid = (data[5].toInt() and 255) ushr 3
            return when (codec) {
                AudioCodec.AC3 -> length == Ac3Iec61937Packetizer.frameSize(data)
                AudioCodec.EAC3 -> bsid in 11..16 &&
                    length == (((data[2].toInt() and 7) * 256 + (data[3].toInt() and 255)) + 1) * 2
                else -> false
            }
        }
    }
}

private class DeadTrack : IllegalStateException("AudioTrack disconnected")
