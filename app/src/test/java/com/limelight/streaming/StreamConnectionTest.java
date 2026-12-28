package com.limelight.streaming;

import android.view.View;
import com.limelight.binding.input.capture.InputCaptureProvider;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.ConnectionStage;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class StreamConnectionTest {
    private final InputCaptureProvider provider = mock(InputCaptureProvider.class);
    private final View view = mock(View.class);
    private final VirtualInputController virtual = mock(VirtualInputController.class);
    private boolean focused = true;
    private final StreamInputCaptureController capture = new StreamInputCaptureController(
            null, view, provider, virtual, () -> {}, () -> focused);

    @Test public void backgroundPreservesGrabFromBeforeOpeningKeyboardOrEditor() {
        capture.setGrabbed(false);
        assertTrue(capture.grabbedBeforeBackground(true, true));
        when(virtual.hasInputSurface()).thenReturn(true);
        assertTrue(capture.grabbedBeforeBackground(false, true));
        assertFalse(capture.grabbedBeforeBackground(false, false));
        when(virtual.hasInputSurface()).thenReturn(false);
        assertFalse(capture.grabbedBeforeBackground(false, true));
    }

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

    @Test public void retryOnlyForRecognizedNetworkFailures() {
        assertTrue(StreamReconnectController.canRetryStage(0, "Desktop", 1, NvConnection.QUERY_NETWORK_ERROR));
        assertFalse(StreamReconnectController.canRetryStage(0, "video stream establishment", 0, -1));
        assertFalse(StreamReconnectController.canRetryStage(0, "audio stream establishment", 0, -1));
        assertTrue(StreamReconnectController.canRetryStage(0, "RTSP handshake", 1, -1));
        assertFalse(StreamReconnectController.canRetryStage(0, "RTSP handshake", 0, -1));
        assertFalse(StreamReconnectController.canRetryStage(0, "RTSP handshake", 1, 403));
        assertFalse(StreamReconnectController.canRetryStage(0, "video", 1, -1));
        assertTrue(StreamReconnectController.canRetryStage(1, "video", 1, -1));
        assertTrue(StreamReconnectController.canRetryStage(1, "Desktop", 0, NvConnection.RESUME_NETWORK_ERROR));
        assertFalse(StreamReconnectController.canRetryStage(1, "Desktop", 0, NvConnection.RESUME_SESSION_ENDED));
    }

    @Test public void nativeConnectionStagesAreOrderedAndBounded() {
        float previous = ConnectionStage.APP_READY.getProgress();
        for (int id = 1; id <= 11; id++) {
            ConnectionStage stage = ConnectionStage.fromNative(id);
            assertNotNull(stage);
            assertTrue(stage.getProgress() > previous && stage.getProgress() <= 1f);
            previous = stage.getProgress();
        }
        assertEquals(1f, previous, 0f);
        assertNull(ConnectionStage.fromNative(12));
    }
}
