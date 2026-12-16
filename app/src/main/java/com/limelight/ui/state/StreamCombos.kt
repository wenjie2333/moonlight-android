package com.limelight.ui.state

import android.view.KeyEvent
import com.limelight.binding.input.virtual_keyboard.MaxKeysPerBinding

internal object StreamCombos {
    private val defaults = listOf(
        listOf(KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_D),
        listOf(KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_TAB),
        listOf(KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_ESCAPE),
    )

    fun decode(value: String?): List<List<Int>> {
        if (value == null) return defaults
        if (value.isEmpty()) return emptyList()
        return value.split(';').map { entry ->
            val codes = entry.split(',').map { it.toIntOrNull() ?: return defaults }
            if (codes.size !in 1..MaxKeysPerBinding || codes.distinct() != codes ||
                codes.any { it !in 1..KeyEvent.getMaxKeyCode() }) return defaults
            codes
        }.distinct()
    }
}
