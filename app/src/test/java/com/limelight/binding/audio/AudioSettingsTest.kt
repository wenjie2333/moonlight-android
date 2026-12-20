package com.limelight.binding.audio

import com.limelight.backup.SettingsBackup
import com.limelight.binding.audio.AudioCodec.*
import org.junit.Assert.*
import org.junit.Test

class AudioSettingsTest {
    @Test fun recoveryIsBoundedAndIgnoresTransientFailures() {
        val recovery = AudioRecovery()
        run {
            repeat(2) { assertEquals(AudioRecovery.Action.NONE, recovery.record(WriteResult.FAILED)) }
            assertEquals(AudioRecovery.Action.NONE, recovery.record(WriteResult.OK))
            repeat(2) { assertEquals(AudioRecovery.Action.NONE, recovery.record(WriteResult.FAILED)) }
            assertEquals(AudioRecovery.Action.REBUILD, recovery.record(WriteResult.FAILED))
            assertEquals(AudioRecovery.Action.NONE, recovery.record(WriteResult.PAUSED))
            assertEquals(AudioRecovery.Action.FALLBACK, recovery.record(WriteResult.DEAD))
            assertEquals(AudioRecovery.Action.NONE, recovery.record(WriteResult.OK))
            assertEquals(AudioRecovery.Action.REBUILD, recovery.record(WriteResult.DEAD))
            repeat(3) { assertEquals(AudioRecovery.Action.NONE, recovery.record(WriteResult.INVALID)) }
            assertEquals(AudioRecovery.Action.FALLBACK, recovery.record(WriteResult.INVALID))
        }
    }

    @Test fun ac3AcceptsNormalRateFramesAtDifferentBitrates() {
        for ((code, bytes) in listOf(0 to 128, 20 to 768, 28 to 1536, 37 to 2560)) {
            val frame = ByteArray(bytes)
            byteArrayOf(11, 119, 0, 0, code.toByte(), 64).copyInto(frame)
            assertTrue(PassthroughOutput.validPacket(AC3, 6, frame, bytes))
            assertFalse(PassthroughOutput.validPacket(AC3, 6, frame, bytes - 1))
            frame[4] = 64
            assertFalse(PassthroughOutput.validPacket(AC3, 6, frame, bytes))
        }
    }
    private fun AudioSettings.plan(count: Int, foundation: Boolean = true, max: Int = 12, dolby: Boolean = true) =
        resolve(count, foundation, { it <= max }, { _, _ -> dolby })

    @Test fun defaultAndLegacyHostsKeepOpus() {
        assertEquals(AudioPlan(2, OPUS), AudioSettings().plan(2))
        assertEquals(AudioPlan(12, OPUS), AudioSettings().plan(12))
        val settings = AudioSettings(true, "pcm")
        assertEquals(AudioPlan(8, OPUS), settings.plan(12, foundation = false))
        assertEquals(AudioPlan(2, OPUS), settings.plan(2, foundation = false))
        assertEquals(AudioPlan(12, OPUS), settings.copy(format = "opus").plan(12))
    }

    @Test fun fallbackIsPerConnection() {
        val settings = AudioSettings(spatial = true)
        for (limit in listOf(2, 6, 8, 12)) {
            assertEquals(AudioPlan(limit, OPUS), settings.plan(12, max = limit))
        }
        assertTrue(settings.spatial)
        assertEquals(AudioPlan(6, OPUS), settings.plan(6))
    }

    @Test fun formatsMatchRouteAndChannelLimits() {
        val auto = AudioSettings(passthrough = true)
        assertEquals(AudioPlan(2, PCM), auto.plan(2))
        assertEquals(AudioPlan(6, AC3), auto.plan(12))
        assertEquals(AudioPlan(6, PCM), auto.plan(8, dolby = false))
        assertEquals(AudioPlan(6, PCM), auto.copy(format = "pcm").plan(12))
        assertEquals(AudioPlan(6, EAC3), auto.copy(format = "eac3").plan(12, max = 2))
        assertEquals(AudioPlan(8, OPUS), auto.copy(format = "eac3").plan(8, dolby = false))
        assertEquals(AudioPlan(2, OPUS), auto.copy(format = "ac3").plan(2, dolby = false))
        assertEquals(AudioPlan(8, OPUS), auto.copy(format = "invalid").plan(8))
    }

    @Test fun iecIsOnlyRequestedForAc3() {
        for (format in listOf("ac3", "eac3", "auto")) {
            val plan = AudioSettings(true, format, iec61937 = true).resolve(6, true, { true }) { codec, iec ->
                assertEquals(codec == AC3, iec)
                true
            }
            assertEquals(if (format == "eac3") EAC3 else AC3, plan.codec)
        }
    }

    @Test fun rejectMismatchedPayloadBeforePlayback() {
        val packet = ByteArray(4096)
        assertTrue(PassthroughOutput.validPacket(PCM, 6, packet, 2880))
        assertTrue(PassthroughOutput.validPacket(PCM, 2, packet, 960))
        assertFalse(PassthroughOutput.validPacket(PCM, 6, packet, 960))
        assertFalse(PassthroughOutput.validPacket(AC3, 6, packet, 2560))
        packet[0] = 11
        packet[1] = 119
        packet[4] = 36
        packet[5] = 64
        assertTrue(PassthroughOutput.validPacket(AC3, 6, packet, 2560))
        assertFalse(PassthroughOutput.validPacket(EAC3, 6, packet, 2560))
        packet[2] = 2
        packet[3] = -1
        packet[5] = -128
        assertTrue(PassthroughOutput.validPacket(EAC3, 6, packet, 1536))
        assertFalse(PassthroughOutput.validPacket(EAC3, 6, packet, 1535))
        assertFalse(PassthroughOutput.validPacket(AC3, 6, packet, 0))
    }

    @Test fun iecPacksCompleteFramesWithCorrectWordOrderAndPadding() {
        val frame = ByteArray(2560)
        byteArrayOf(11, 119, 12, 34, 36, 64).copyInto(frame)
        val buffer = Ac3Iec61937Packetizer()
        val bursts = mutableListOf<ShortArray>()
        val sink = Ac3Iec61937Packetizer.Sink { bursts.add(it.copyOf()) }
        buffer.append(frame, 5, sink)
        assertTrue(bursts.isEmpty())
        val rest = frame.copyOfRange(5, frame.size) + frame
        buffer.append(rest, rest.size, sink)
        assertEquals(2, bursts.size)
        assertArrayEquals(bursts[0], bursts[1])
        val words = bursts.first()
        assertEquals(6144, words.size * 2)
        assertArrayEquals(shortArrayOf(0xf872.toShort(), 0x4e1f, 1, 20480, 0x0b77, 0x0c22), words.copyOf(6))
        assertTrue(words.drop(1284).all { it.toInt() == 0 })
        assertThrows(IllegalArgumentException::class.java) { buffer.append(ByteArray(6), 6, sink) }
        buffer.append(frame, frame.size, sink)
        assertEquals(3, bursts.size)
    }

    @Test fun settingsBackupRoundTrip() {
        val audio = mapOf("list_audio_config" to "714", AudioSettings.FORMAT to "ac3",
            AudioSettings.PASSTHROUGH to true, AudioSettings.BUFFER to "high",
            AudioSettings.IEC to true, AudioSettings.SPATIAL to false)
        val groups = listOf("settings", "stream_menu", "virtual-keyboard", "OSC", "HiddenApps")
            .associateWith { if (it == "settings") audio else emptyMap() }
        assertEquals(audio, SettingsBackup.decode(SettingsBackup.encode(groups))["settings"])
    }
}
