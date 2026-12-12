package com.limelight.streaming

import android.view.KeyEvent.*
import org.junit.Assert.*
import org.junit.Test

class StreamInputTest {
    private val inputs = PressedInputs()
    private val actions = mutableListOf<Int>()
    private val keyboard = StreamKeyboardHandler(null, null, null, null, null, null, { true }) { actions.add(it) }

    @Test fun sharedKeyWaitsForLastRelease() {
        assertTrue(inputs.change(1, KEYCODE_A, true))
        assertFalse(inputs.change(1, KEYCODE_A, true))
        assertFalse(inputs.change(2, KEYCODE_A, true))
        assertFalse(inputs.change(1, KEYCODE_A, false))
        assertFalse(inputs.change(1, KEYCODE_A, false))
        assertTrue(inputs.change(2, KEYCODE_A, false))
    }

    @Test fun unplugReleasesOnlyExclusiveButtons() {
        val released = mutableListOf<Int>()
        inputs.change(4, 1, true)
        inputs.change(4, 2, true)
        inputs.change(Int.MIN_VALUE, 1, true)
        inputs.removeDevice(4) { released.add(it) }
        assertEquals(listOf(2), released)
        assertTrue(inputs.change(Int.MIN_VALUE, 1, false))
    }

    @Test fun focusLossReleasesSharedKeyOnceAndAcceptsFreshPress() {
        val released = mutableListOf<Int>()
        inputs.change(1, KEYCODE_A, true)
        inputs.change(2, KEYCODE_A, true)
        repeat(2) { inputs.releaseAll { released.add(it) } }
        assertEquals(listOf(KEYCODE_A), released)
        assertFalse(inputs.change(2, KEYCODE_A, false))
        assertTrue(inputs.change(1, KEYCODE_A, true))
    }

    private fun modifiers(down: Boolean) {
        for (key in listOf(KEYCODE_SHIFT_LEFT, KEYCODE_ALT_LEFT, KEYCODE_CTRL_LEFT)) {
            keyboard.handleSpecialKeys(1, key, down)
        }
    }

    @Test fun shortcutWaitsForBothKeyboards() {
        for (key in listOf(KEYCODE_Q, KEYCODE_Z, KEYCODE_C, KEYCODE_M)) {
            modifiers(true)
            keyboard.handleSpecialKeys(2, KEYCODE_SHIFT_LEFT, true)
            assertTrue(keyboard.handleSpecialKeys(1, key, true))
            assertTrue(keyboard.handleSpecialKeys(1, key, false))
            modifiers(false)
            assertTrue(actions.isEmpty())
            keyboard.handleSpecialKeys(2, KEYCODE_SHIFT_LEFT, false)
            assertEquals(listOf(key), actions)
            actions.clear()
        }
    }

    @Test fun focusLossCancelsPendingQuit() {
        modifiers(true)
        assertTrue(keyboard.handleSpecialKeys(1, KEYCODE_Q, true))
        keyboard.resetModifiers()
        assertFalse(keyboard.handleSpecialKeys(1, KEYCODE_A, true))
        assertTrue(actions.isEmpty())
    }

    @Test fun unrelatedDeviceRemovalDoesNotCancelShortcut() {
        modifiers(true)
        keyboard.handleSpecialKeys(1, KEYCODE_M, true)
        keyboard.removeDevice(42)
        keyboard.handleSpecialKeys(1, KEYCODE_M, false)
        modifiers(false)
        assertEquals(listOf(KEYCODE_M), actions)
    }

    @Test fun unplugPreservesOtherKeyboardModifiers() {
        modifiers(true)
        keyboard.handleSpecialKeys(2, KEYCODE_SHIFT_LEFT, true)
        keyboard.removeDevice(2)
        assertTrue(keyboard.handleSpecialKeys(1, KEYCODE_Z, true))
        keyboard.removeDevice(1)
        assertFalse(keyboard.handleSpecialKeys(1, KEYCODE_Q, true))
        assertTrue(actions.isEmpty())
    }
}
