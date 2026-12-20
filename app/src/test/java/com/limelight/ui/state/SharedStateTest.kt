package com.limelight.ui.state

import com.limelight.binding.input.virtual_controller.VirtualController.ControllerMode
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode
import com.limelight.preferences.StreamDisplaySettings
import com.limelight.preferences.StreamPerformanceBarOptions
import org.junit.Assert.*
import org.junit.Test

class SharedStateTest {
    private fun session() = StreamMenuSession(
        false, false, ControllerMode.Active, false, TouchscreenMode.TRACKPAD, false,
        StreamPerformanceBarOptions(),
    ) { it == StreamAction.Zoom }

    @Test fun hidingControllerClearsTheMenuEditorSelection() {
        for (action in listOf(StreamAction.MoveControls, StreamAction.ResizeControls)) {
            val session = session()
            session.dispatch(StreamAction.Controls)
            session.dispatch(action)
            assertNotEquals(ControllerMode.Active, session.layoutMode)
            session.dispatch(StreamAction.Controls)
            assertFalse(session.showControls)
            session.dispatch(StreamAction.Controls)
            assertEquals(ControllerMode.Active, session.layoutMode)
        }
    }

    @Test fun displayIsAppliedAfterCloseAndFirstRequestWins() {
        val session = session()
        val display = StreamDisplaySettings(1920, 1080, 60, 20000)
        session.applyDisplay(display)
        session.applyDisplay(display.copy(fps = 120))
        session.dispatch(StreamAction.Dismiss)
        session.completeAnimation()
        val events = mutableListOf<Any>()
        session.finish({ events.add(it) }, { events.add(it) })
        assertEquals(listOf(StreamAction.ApplyDisplay, display), events)
    }

    @Test fun interruptedExitDiscardsPendingDisplay() {
        val session = session()
        session.applyDisplay(StreamDisplaySettings(1920, 1080, 60, 20000))
        session.finish({ assertEquals(StreamAction.Dismiss, it) }, { fail() })
    }

    @Test fun liveActionsStopWhenClosing() {
        val session = session()
        session.dispatch(StreamAction.TouchDirectMouse)
        session.dispatch(StreamAction.Controls)
        assertNull(session.closingAction)
        session.dispatch(StreamAction.Zoom)
        session.dispatch(StreamAction.Controls)
        assertEquals(TouchscreenMode.DIRECT_MOUSE, session.touchMode)
        assertTrue(session.showControls)
        assertEquals(StreamAction.Zoom, session.closingAction)
    }

    @Test fun oldOrderMigratesAndAppendsNewActions() {
        val available = listOf(StreamAction.Keyboard, StreamAction.Display, StreamAction.Zoom)
        assertEquals(listOf(StreamAction.Display, StreamAction.Keyboard, StreamAction.Zoom),
            orderedActions(listOf("Removed", "Reconnect", "Bitrate", "Display", "Keyboard"), available))
    }

    @Test fun rejectInvalidResolutionAndBitrateBeforeSaving() {
        assertEquals(8192, resolutionDimension("8192"))
        for (text in listOf("", "0", "8193", "10000000000")) assertNull(resolutionDimension(text))
        fun bitrate(text: String) = parseSlider(text, 1000.0, 500, 1000000)
        assertEquals(500, bitrate("0,5"))
        assertEquals(1000000, bitrate("1000"))
        for (text in listOf("0.499", "1000.1", "NaN", "Infinity")) assertNull(bitrate(text))
    }
}
