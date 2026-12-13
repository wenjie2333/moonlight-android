package com.limelight.backup

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.security.GeneralSecurityException

class BackupTest {
    private val data: PreferencesMap = mapOf(
        "settings" to mapOf("list_resolution" to "3200x1440", "list_fps" to "120", "seekbar_bitrate_kbps" to 145000,
            "checkbox_adaptive_bitrate" to true, "ui_style" to "Expressive", "hdr_peak_nits" to 1234.5f),
        "stream_menu" to mapOf("hidden_actions" to setOf("a", "b"), "performance_bar_metrics" to emptySet<String>()),
        "OSC" to mapOf("1" to "{}"), "HiddenApps" to mapOf("example" to setOf("12")),
        "virtual-keyboard" to mapOf("layouts" to "[]"))

    @Test fun preferencesPreserveTypesAndGroups() {
        assertEquals(data, SettingsBackup.decode(SettingsBackup.encode(data)))
    }

    @Test fun corruptSettingsAreRejectedBeforeRestore() {
        val json = JSONObject(SettingsBackup.encode(data).decodeToString())
        fun rejected() = assertThrows(Exception::class.java) { SettingsBackup.decode(json.toString().toByteArray()) }
        json.put("version", 2)
        rejected()
        json.put("version", 1)
        val fps = json.getJSONObject("settings").getJSONObject("list_fps")
        fps.put("value", "bad")
        rejected()
        fps.put("type", "int").put("value", 60)
        rejected()
        fps.put("type", "string").put("value", "60")
        json.remove("OSC")
        rejected()
    }

    @Test fun pairingArchiveRequiresCorrectPasswordAndIntactData() {
        val password = "测试 password".toCharArray()
        val plain = "example data".toByteArray()
        val encrypted = PairingArchive.seal(plain, password)
        assertArrayEquals(plain, PairingArchive.open(encrypted, password))
        assertFalse(encrypted.contentEquals(PairingArchive.seal(plain, password)))
        assertThrows(GeneralSecurityException::class.java) { PairingArchive.open(encrypted, "incorrect".toCharArray()) }
        encrypted[encrypted.lastIndex]++
        assertThrows(GeneralSecurityException::class.java) { PairingArchive.open(encrypted, password) }
    }
}
