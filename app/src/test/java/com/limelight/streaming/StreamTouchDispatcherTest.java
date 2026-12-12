package com.limelight.streaming;

import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import com.limelight.binding.input.touch.TouchEventMapper;
import com.limelight.nvstream.NvConnection;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode;
import com.limelight.ui.StreamView;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import java.util.ArrayList;
import java.util.List;

import static android.view.MotionEvent.*;
import static com.limelight.nvstream.input.MouseButtonPacket.BUTTON_LEFT;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class StreamTouchDispatcherTest {
    private final NvConnection connection = mock(NvConnection.class);
    private final StreamView view = mock(StreamView.class);
    private final Runnable keyboard = mock(Runnable.class);
    private MockedStatic<Looper> looper;
    private MockedConstruction<Handler> handlers;
    private final StreamMouseButtons buttons = new StreamMouseButtons(connection);
    private StreamTouchDispatcher touch;

    @Before public void setup() {
        looper = mockStatic(Looper.class);
        handlers = mockConstruction(Handler.class);
        when(view.getWidth()).thenReturn(1920);
        when(view.getHeight()).thenReturn(1080);
        when(view.getScaleX()).thenReturn(1f);
        when(view.getScaleY()).thenReturn(1f);
        PreferenceConfiguration config = new PreferenceConfiguration();
        config.touchscreenMode = TouchscreenMode.TRACKPAD;
        touch = new StreamTouchDispatcher(connection, buttons, view, config, new TouchEventMapper(view), keyboard);
    }

    @After public void close() {
        handlers.close();
        looper.close();
    }

    private void event(int action, int count, int index, long time) {
        MotionEvent event = mock(MotionEvent.class);
        when(event.getActionMasked()).thenReturn(action);
        when(event.getActionIndex()).thenReturn(index);
        when(event.getEventTime()).thenReturn(time);
        when(event.getPointerCount()).thenReturn(count);
        when(event.getPointerId(0)).thenReturn(4);
        when(event.getPointerId(1)).thenReturn(9);
        touch.handle(view, event);
    }

    @Test public void trackpadTapCannotReleaseHeldPhysicalMouse() {
        buttons.send(4, BUTTON_LEFT, true);
        event(ACTION_DOWN, 1, 0, 1000);
        event(ACTION_UP, 1, 0, 1060);
        ArgumentCaptor<Runnable> release = ArgumentCaptor.forClass(Runnable.class);
        verify(handlers.constructed().get(0)).postDelayed(release.capture(), eq(100L));
        release.getValue().run();
        verify(connection).sendMouseButtonDown(BUTTON_LEFT);
        verify(connection, never()).sendMouseButtonUp(BUTTON_LEFT);
        buttons.send(4, BUTTON_LEFT, false);
        verify(connection).sendMouseButtonUp(BUTTON_LEFT);
    }

    @Test public void losingFocusReleasesDragExactlyOnce() {
        event(ACTION_DOWN, 1, 0, 1000);
        ArgumentCaptor<Runnable> drag = ArgumentCaptor.forClass(Runnable.class);
        verify(handlers.constructed().get(0)).postDelayed(drag.capture(), anyLong());
        drag.getValue().run();
        verify(connection).sendMouseButtonDown(BUTTON_LEFT);
        touch.cancelAll();
        verify(connection).sendMouseButtonUp(BUTTON_LEFT);
        event(ACTION_UP, 1, 0, 1900);
        touch.cancelAll();
        verify(connection).sendMouseButtonUp(BUTTON_LEFT);
    }

    @Test public void singleTapAfterThreeFingersDoesNotToggleAgain() {
        event(ACTION_DOWN, 1, 0, 1000);
        event(ACTION_POINTER_DOWN, 2, 1, 1010);
        event(ACTION_POINTER_DOWN, 3, 2, 1020);
        event(ACTION_POINTER_UP, 3, 2, 1040);
        event(ACTION_POINTER_UP, 2, 1, 1060);
        event(ACTION_UP, 1, 0, 1080);
        verify(keyboard).run();
        event(ACTION_DOWN, 1, 0, 1130);
        event(ACTION_UP, 1, 0, 1180);
        verify(keyboard).run();
        verify(connection).sendMouseButtonDown(BUTTON_LEFT);
    }

    @Test public void nativePointersCancelTogetherAndIgnoreOldGestureTail() {
        List<String> sent = new ArrayList<>();
        doAnswer(call -> {
            sent.add(call.getArgument(0) + "/" + call.getArgument(1));
            return 0;
        }).when(connection).sendTouchEvent(anyByte(), anyInt(), anyFloat(), anyFloat(), anyFloat(),
                anyFloat(), anyFloat(), anyShort());
        touch.configure(TouchscreenMode.NATIVE_TOUCH);
        touch.setNativeSupported(true);
        event(ACTION_DOWN, 1, 0, 1000);
        event(ACTION_POINTER_DOWN, 2, 1, 1010);
        event(ACTION_MOVE, 2, 0, 1020);
        touch.cancelAll();
        event(ACTION_MOVE, 2, 0, 1040);
        event(ACTION_UP, 1, 0, 1050);
        event(ACTION_DOWN, 1, 0, 1080);
        event(ACTION_UP, 1, 0, 1100);
        // Wire event / pointer ID. 7/0 cancels all active pointers.
        assertEquals(List.of("1/4", "1/9", "3/4", "3/9", "7/0", "1/4", "2/4"), sent);
    }
}
