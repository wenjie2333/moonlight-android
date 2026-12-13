package com.limelight.backup

import android.content.Context
import com.limelight.ui.state.*
import org.json.JSONObject

internal data class MenuLayout(
    val order: List<String>, val hidden: Set<String>, val transparency: Int, val blur: Int,
) {
    fun applyTo(context: Context) {
        check(context.getSharedPreferences("stream_menu", Context.MODE_PRIVATE).edit()
            .putString(MENU_ORDER_KEY, order.joinToString(","))
            .putStringSet(MENU_HIDDEN_KEY, hidden)
            .putInt(MENU_TRANSPARENCY_KEY, transparency)
            .putInt(MENU_BLUR_AMOUNT_KEY, blur).commit())
    }

    companion object {
        fun decode(json: JSONObject): MenuLayout {
            require(json.get("format") == "moonlight-miuix-menu" && json.get("version") == 1)
            fun actions(key: String): List<String> {
                val values = json.getJSONArray(key)
                require(values.length() <= StreamAction.entries.size)
                val names = List(values.length()) { index ->
                    val name = values.get(index) as String
                    StreamAction.valueOf(if (name == "Bitrate") "Display" else name).name
                }
                require(names.distinct().size == names.size)
                return names
            }
            val transparency = json.get("transparency") as Int
            val blur = json.get("blur") as Int
            require(transparency in menuTransparencyRange && blur in menuBlurRange)
            return MenuLayout(actions("order"), actions("hidden").toSet(), transparency, blur)
        }
    }
}
