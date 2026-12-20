package com.limelight.ui.state

import android.view.KeyEvent
import com.limelight.binding.input.virtual_keyboard.MaxKeysPerBinding

internal object StreamCombos {
    const val KEY = "key_combos"

    private val defaults = listOf(
        listOf(KeyEvent.KEYCODE_META_LEFT, KeyEvent.KEYCODE_D),
        listOf(KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_TAB),
        listOf(KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_ESCAPE),
    )

    fun decode(value: String?): List<List<Int>> {
        if (value == null) return defaults
        if (value.isEmpty()) return emptyList()
        // Virtual keys are translated by the client even on systems predating the key constants.
        return value.split(';').mapNotNull(::parse).distinct().ifEmpty { defaults }
    }

    @Suppress("InlinedApi") // Numeric constants consumed by KeyboardTranslator, not platform key injection.
    private fun parse(entry: String): List<Int>? {
        val codes = entry.split(',').map { it.toIntOrNull() ?: return null }
        return codes.takeIf { it.size in 1..MaxKeysPerBinding && it.distinct() == it &&
            it.all { code -> code in 1..KeyEvent.KEYCODE_F24 } }
    }
}
