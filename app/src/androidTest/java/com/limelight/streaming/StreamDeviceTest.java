package com.limelight.streaming;

import android.system.OsConstants;
import android.view.KeyEvent;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class StreamDeviceTest {
    @Test public void deviceNetworkErrorsAndDecoderErrorsStayDistinct() {
        for (String stage : List.of("audio stream establishment", "video stream establishment")) {
            assertTrue(StreamReconnectController.canRetryStage(0, stage, 0, OsConstants.ETIMEDOUT));
            assertTrue(StreamReconnectController.canRetryStage(0, stage, 0, OsConstants.ENETUNREACH));
            assertFalse(StreamReconnectController.canRetryStage(0, stage, 0, -1));
            assertFalse(StreamReconnectController.canRetryStage(0, stage, 0, 0));
        }
    }

    @Test public void shortcutSurvivesUnrelatedDisconnect() {
        var calls = new ArrayList<Integer>();
        var handler = new StreamKeyboardHandler(null, null, null, null, null, null, () -> true, calls::add);
        int[] keys = {KeyEvent.KEYCODE_CTRL_LEFT, KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_M};
        for (int key : keys) handler.handleSpecialKeys(1, key, true);
        handler.removeDevice(42);
        for (int i = keys.length - 1; i >= 0; i--) handler.handleSpecialKeys(1, keys[i], false);
        assertEquals(List.of(KeyEvent.KEYCODE_M), calls);
    }
}
