@file:Suppress("DEPRECATION")

package com.limelight.backup

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import android.content.Context
import android.content.SharedPreferences
import android.preference.PreferenceManager
import com.limelight.binding.input.virtual_keyboard.KeyboardLayoutJson
import com.limelight.ui.state.MENU_LEFT_KEY
import com.limelight.ui.state.MENU_WIDTH_KEY
import com.limelight.ui.state.StreamCombos
import com.limelight.ui.state.resolutionDimension
import com.limelight.ui.state.menuWidthRange
import org.json.JSONArray
import org.json.JSONObject

internal typealias PreferencesMap = Map<String, Map<String, *>>

internal object SettingsBackup {
    private const val FORMAT = "moonlight-miuix-settings"
    private val groups = listOf("settings", "stream_menu", "virtual-keyboard", "OSC", "HiddenApps")

    private fun stores(context: Context) = groups.associateWith { group ->
        if (group == "settings") PreferenceManager.getDefaultSharedPreferences(context)
        else context.getSharedPreferences(group, Context.MODE_PRIVATE)
    }

    fun snapshot(context: Context): PreferencesMap {
        val data = stores(context).mapValues { it.value.all }.toMutableMap()
        val menu = data.getValue("stream_menu")
        if (menu.containsKey(StreamCombos.KEY) && menu[StreamCombos.KEY] !is String) {
            data["stream_menu"] = menu - StreamCombos.KEY
        }
        if (Build.VERSION.SDK_INT >= 33) {
            val tags = context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
            data["settings"] = data.getValue("settings") + ("list_languages" to tags.ifEmpty { "default" })
        }
        return data
    }

    fun encode(data: PreferencesMap): ByteArray {
        val root = JSONObject().put("format", FORMAT).put("version", 1)
        for (group in groups) {
            val entries = JSONObject()
            for ((key, value) in data.getValue(group)) {
                val type = when (value) {
                    is Boolean -> "bool"
                    is Int -> "int"
                    is Long -> "long"
                    is Float -> "float"
                    is String -> "string"
                    is Set<*> -> "set"
                    else -> error("Unknown preference type")
                }
                entries.put(key, JSONObject().put("type", type).put("value", if (value is Set<*>) JSONArray(value) else value))
            }
            root.put(group, entries)
        }
        return root.toString(2).toByteArray()
    }

    sealed interface Import {
        data class Settings(val values: PreferencesMap) : Import
        data class LegacyMenu(val layout: MenuLayout) : Import
    }

    fun readImport(bytes: ByteArray): Import {
        val root = JSONObject(bytes.decodeToString(throwOnInvalidSequence = true))
        return if (root.get("format") == "moonlight-miuix-menu") Import.LegacyMenu(MenuLayout.decode(root))
        else Import.Settings(decode(root))
    }

    fun decode(bytes: ByteArray) = decode(JSONObject(bytes.decodeToString(throwOnInvalidSequence = true)))

    private fun decode(root: JSONObject): PreferencesMap {
        require(root.get("format") == FORMAT && root.get("version") == 1)
        return groups.associateWith { group ->
            val entries = root.getJSONObject(group)
            require(entries.length() <= 10000 && (group != "settings" || entries.length() > 0))
            entries.keys().asSequence().associateWith { key ->
                val entry = entries.getJSONObject(key)
                val raw = entry.get("value")
                val value: Any = when (entry.getString("type")) {
                    "bool" -> raw as Boolean
                    "int" -> raw as Int
                    "long" -> raw.toString().toLong()
                    "float" -> (raw as Number).toFloat().also { require(it.isFinite()) }
                    "string" -> raw as String
                    "set" -> (raw as JSONArray).let { array -> (0 until array.length()).map { array.get(it) as String }.toSet() }
                    else -> error("Unknown preference type")
                }
                checkValue(group, key, value)
                value
            }
        }
    }

    private fun checkValue(group: String, key: String, value: Any) {
        require(key.isNotBlank() && key.length <= 512)
        when (group) {
            "HiddenApps" -> require(value is Set<*> && value.all { it.toString().toIntOrNull() != null })
            "OSC" -> JSONObject(value as String)
            "virtual-keyboard" -> {
                require(value is String)
                if (key == "layouts") {
                    val layouts = JSONArray(value)
                    repeat(layouts.length()) { KeyboardLayoutJson.decodeMoonlight(layouts.getJSONObject(it)) }
                }
            }
            "stream_menu" -> require(when (key) {
                "performance_bar_metrics", "hidden_actions" -> value is Set<*>
                "performance_bar_enabled", "blur_enabled" -> value is Boolean
                MENU_LEFT_KEY -> value is Boolean
                MENU_WIDTH_KEY -> value is Int && value in menuWidthRange
                "blur_amount", "blur_strength", "transparency" -> value is Int
                "action_order", StreamCombos.KEY -> value is String
                else -> true
            })
            "settings" -> require(when {
                key in listOf("list_resolution", "custom_resolution", "saved_custom_resolution") ->
                    value is String && value.matches(Regex("[0-9]{1,5}x[0-9]{1,5}")) &&
                        value.split('x').all { resolutionDimension(it) != null }
                key == com.limelight.preferences.CustomFrameRates.KEY -> value is Set<*> && value.all {
                    val rate = it as String
                    com.limelight.preferences.CustomFrameRates.parse(rate)?.toString() == rate
                }
                key == "list_fps" -> value is String && value.toIntOrNull() in 1..1000
                key.startsWith("checkbox_") -> value is Boolean
                key.startsWith("seekbar_") || key.startsWith("stream_full_keyboard_") -> value is Int
                key.startsWith("hdr_") && key.endsWith("_nits") -> value is Float
                key.startsWith("list_") || key in listOf("video_format", "frame_pacing", "analog_scrolling", "ui_style",
                    "miuix_theme_mode", "miuix_theme_color", "miuix_back_style") -> value is String
                key.startsWith("miuix_") -> value is Boolean
                else -> true
            })
        }
    }

    @Synchronized fun restore(context: Context, data: PreferencesMap) {
        data.getValue("stream_menu")[StreamCombos.KEY]?.let { checkValue("stream_menu", StreamCombos.KEY, it) }
        val targets = stores(context)
        val before = targets.mapValues { it.value.all }
        val layouts = data.getValue("virtual-keyboard")["layouts"] as? String ?: "[]"
        val imported = JSONArray(layouts)
        val ids = (0 until imported.length()).mapTo(mutableSetOf("default")) { imported.getJSONObject(it).getString("id") }
        val drafts = listOf("settings", "stream").map {
            context.getSharedPreferences("virtual-keyboard-drafts-$it", Context.MODE_PRIVATE)
        }
        val priorDrafts = drafts.associateWith { it.all }
        val settingsDrafts = priorDrafts.getValue(drafts[0]).toMutableMap()
        val streamDrafts = priorDrafts.getValue(drafts[1]).toMutableMap()
        // Keep the user's work, but detach it from any restored layout with the same ID.
        for (store in listOf(settingsDrafts, streamDrafts)) {
            for (id in ids) {
                val raw = store[id] as? String ?: continue
                val original = KeyboardLayoutJson.decodeMoonlight(JSONObject(raw))
                val copy = original.copy(id = "recovered-" + java.util.UUID.randomUUID(),
                    name = context.getString(com.limelight.R.string.recovered_draft) + " " + original.name)
                store.remove(id)
                settingsDrafts[copy.id] = KeyboardLayoutJson.encode(copy).toString()
            }
        }
        val changed = mutableListOf<String>()
        try {
            for ((group, store) in targets) {
                changed += group
                val values = data.getValue(group)
                if (group == "settings" && Build.VERSION.SDK_INT >= 33) {
                    replace(store, values + ("list_languages" to "default"))
                } else replace(store, values)
            }
            if (settingsDrafts != priorDrafts[drafts[0]]) replace(drafts[0], settingsDrafts)
            if (streamDrafts != priorDrafts[drafts[1]]) replace(drafts[1], streamDrafts)
            if (Build.VERSION.SDK_INT >= 33) {
                val language = data.getValue("settings")["list_languages"] as? String ?: "default"
                context.getSystemService(LocaleManager::class.java).applicationLocales =
                    LocaleList.forLanguageTags(if (language == "default") "" else language)
            }
        } catch (error: Exception) {
            priorDrafts.forEach { (store, records) ->
                runCatching { replace(store, records) }.onFailure(error::addSuppressed)
            }
            changed.asReversed().forEach { group ->
                runCatching { replace(targets.getValue(group), before.getValue(group)) }.onFailure(error::addSuppressed)
            }
            throw error
        }
    }

    private fun replace(store: SharedPreferences, values: Map<String, *>) {
        val editor = store.edit().clear()
        for ((key, value) in values) when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is String -> editor.putString(key, value)
            is Set<*> -> editor.putStringSet(key, value.map { it as String }.toSet())
            else -> error("Unsupported preference")
        }
        check(editor.commit())
    }
}
