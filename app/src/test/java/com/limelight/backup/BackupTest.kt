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

    @Test fun shortcutsRejectWrongTypesAndPreserveEmptyAndCustomLists() {
        fun backup(value: Any) = SettingsBackup.encode(data + ("stream_menu" to mapOf("key_combos" to value)))
        for (bad in listOf(setOf("Ctrl+Z"), false, 123)) {
            assertThrows(IllegalArgumentException::class.java) { SettingsBackup.readImport(backup(bad)) }
        }
        for (valid in listOf("", "113,54;57,61")) {
            assertEquals(valid, SettingsBackup.decode(backup(valid)).getValue("stream_menu")["key_combos"])
        }
    }

    @Test fun importedResolutionRespectsEditorBounds() {
        for (key in listOf("list_resolution", "saved_custom_resolution", "custom_resolution")) {
            val bad = data + ("settings" to mapOf(key to "10000x10000"))
            assertThrows(IllegalArgumentException::class.java) { SettingsBackup.decode(SettingsBackup.encode(bad)) }
        }
    }

    @Test fun fullSettingsIncludeMenuAndRecognizeLegacyLayouts() {
        val layout = mapOf("action_order" to "MouseMode,Keyboard", "hidden_actions" to setOf("Keyboard"),
            "transparency" to 55, "blur_amount" to 24)
        val full = data + ("stream_menu" to layout)
        val settings = SettingsBackup.readImport(SettingsBackup.encode(full)) as SettingsBackup.Import.Settings
        assertEquals(full, settings.values)

        val legacy = JSONObject("""{"format":"moonlight-miuix-menu","version":1,"order":["MouseMode","Keyboard"],
            "hidden":["Keyboard"],"transparency":55,"blur":24}""")
        val imported = SettingsBackup.readImport(legacy.toString().toByteArray()) as SettingsBackup.Import.LegacyMenu
        assertEquals(MenuLayout(listOf("MouseMode", "Keyboard"), setOf("Keyboard"), 55, 24), imported.layout)
        legacy.put("blur", 101)
        assertThrows(Exception::class.java) { SettingsBackup.readImport(legacy.toString().toByteArray()) }
    }

    @Test fun sidebarWidthRoundTripsOnlyWithinSupportedRange() {
        fun menu(width: Any) = data + ("stream_menu" to mapOf("sidebar_width_percent" to width))
        for (width in listOf(25, 40, 60)) {
            assertEquals(menu(width), SettingsBackup.decode(SettingsBackup.encode(menu(width))))
        }
        for (invalid in listOf(24, 61, "40")) {
            assertThrows(IllegalArgumentException::class.java) { SettingsBackup.decode(SettingsBackup.encode(menu(invalid))) }
        }
    }

    @Test fun customRatesSurviveSettingsBackupAndRejectInvalidEntries() {
        fun rates(input: Set<String>) = data + ("settings" to mapOf("custom_frame_rates" to input))
        val settings = rates(setOf("48", "144", "165"))
        assertEquals(settings, SettingsBackup.decode(SettingsBackup.encode(settings)))
        for (invalid in listOf("0", "-1", "1001", "59.9", "abc")) {
            assertThrows(Exception::class.java) { SettingsBackup.decode(SettingsBackup.encode(rates(setOf(invalid)))) }
        }
    }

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
