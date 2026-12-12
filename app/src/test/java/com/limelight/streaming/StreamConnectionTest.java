package com.limelight.streaming;

import android.view.View;
import com.limelight.binding.input.capture.InputCaptureProvider;
import com.limelight.nvstream.NvConnection;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class StreamConnectionTest {
    private final InputCaptureProvider provider = mock(InputCaptureProvider.class);
    private final View view = mock(View.class);
    private boolean focused = true;
    private final StreamInputCaptureController capture = new StreamInputCaptureController(
            null, view, provider, mock(VirtualInputController.class), () -> {}, () -> focused);

    @Test public void lostFocusDefersCaptureUntilReady() {
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        capture.onConnected();
        verify(view).postDelayed(task.capture(), eq(500L));
        focused = false;
        task.getValue().run();
        verifyNoInteractions(provider);
        focused = true;
        capture.scheduleInitialCapture();
        verify(view, times(2)).postDelayed(task.capture(), eq(500L));
        task.getValue().run();
        verify(provider).enableCapture();
    }

    @Test public void openingMenuOverridesPendingCapture() {
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        capture.onConnected();
        verify(view).postDelayed(task.capture(), anyLong());
        capture.setGrabbed(false);
        task.getValue().run();
        verify(provider, never()).enableCapture();
    }

    @Test public void initialRetryOnlyForNetworkFailureDuringRtsp() {
        assertTrue(StreamReconnectController.canRetryStage(0, "RTSP handshake", 1, -1));
        assertFalse(StreamReconnectController.canRetryStage(0, "RTSP handshake", 0, -1));
        assertFalse(StreamReconnectController.canRetryStage(0, "RTSP handshake", 1, 403));
        assertFalse(StreamReconnectController.canRetryStage(0, "video", 1, -1));
        assertTrue(StreamReconnectController.canRetryStage(1, "video", 1, -1));
        assertTrue(StreamReconnectController.canRetryStage(1, "Desktop", 0, NvConnection.RESUME_NETWORK_ERROR));
        assertFalse(StreamReconnectController.canRetryStage(1, "Desktop", 0, NvConnection.RESUME_SESSION_ENDED));
    }
}
