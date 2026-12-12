package com.limelight.binding.input.touch;

import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.limelight.nvstream.NvConnection;
import com.limelight.streaming.StreamMouseButtons;
import com.limelight.nvstream.input.MouseButtonPacket;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.ui.StreamView;

public final class MultiGestureTouchpad implements MultiGestureTouchContext.Listener {
    private final Object mouseSource = new Object();
    private final StreamMouseButtons mouseButtons;
    private final NvConnection connection;
    private final StreamView video;
    private final View viewport;
    private final PreferenceConfiguration preferences;
    private final MultiGestureTouchContext gestures;
    private final float[] x = new float[2];
    private final float[] y = new float[2];
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable releaseClick = this::releasePendingClick;

    private float cursorX = 0.5f;
    private float cursorY = 0.5f;
    private float scrollRemainder;
    private byte pendingButton;

    public MultiGestureTouchpad(NvConnection connection, StreamMouseButtons mouseButtons, StreamView video, PreferenceConfiguration preferences) {
        this.connection = connection;
        this.mouseButtons = mouseButtons;
        this.video = video;
        this.preferences = preferences;
        viewport = (View) video.getParent();
        float slop = ViewConfiguration.get(video.getContext()).getScaledTouchSlop();
        float density = video.getResources().getDisplayMetrics().density;
        gestures = new MultiGestureTouchContext(this, slop, slop, 12 * density, 0.05f, 250);
    }

    public boolean onTouchEvent(View source, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL ||
                (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
            cancel();
            return true;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            releasePendingClick();
            scrollRemainder = 0;
        }
        for (int i = 0; i < Math.min(event.getPointerCount(), x.length); i++) {
            // Android inverse-transforms events sent to the scaled SurfaceView.
            x[i] = source == null ? event.getX(i) : source.getX() + event.getX(i) * source.getScaleX();
            y[i] = source == null ? event.getY(i) : source.getY() + event.getY(i) * source.getScaleY();
        }
        return gestures.onTouchEvent(action, event.getPointerCount(), x, y, event.getEventTime());
    }

    public void cancel() {
        gestures.cancel();
        releasePendingClick();
    }

    @Override
    public void onPointerMove(float deltaX, float deltaY) {
        float gainX = preferences.trackpadSensitivityX / 100f;
        float gainY = preferences.trackpadSensitivityY / 100f;
        cursorX = clamp(cursorX + deltaX * gainX / Math.max(1, video.getWidth()), 0f, 1f);
        cursorY = clamp(cursorY + deltaY * gainY / Math.max(1, video.getHeight()), 0f, 1f);
        sendCursorPosition();

        float scale = video.getScaleX();
        if (scale > 1f) {
            float width = video.getWidth() * scale;
            float height = video.getHeight() * scale;
            // Pan when the pointer reaches the edge of the visible part of the video.
            float visibleX = video.getX() + cursorX * width;
            float visibleY = video.getY() + cursorY * height;
            float inset = video.getResources().getDisplayMetrics().density;
            float edgeX = clamp(visibleX, inset, Math.max(inset, viewport.getWidth() - inset));
            float edgeY = clamp(visibleY, inset, Math.max(inset, viewport.getHeight() - inset));
            video.setVideoOffset(video.getX() + edgeX - visibleX, video.getY() + edgeY - visibleY);
        }
    }

    @Override
    public void onVerticalScroll(float deltaY) {
        float steps = deltaY * 3600f / Math.max(1, video.getHeight()) + scrollRemainder;
        int count = Math.round(steps);
        scrollRemainder = steps - count;
        if (count != 0) {
            connection.sendMouseHighResScroll((short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, count)));
        }
    }

    @Override
    public void onZoom(float scaleFactor, float focusX, float focusY) {
        video.setVideoZoom(video.getScaleX() * scaleFactor, focusX, focusY);
    }

    @Override
    public void onLeftClick() {
        click(MouseButtonPacket.BUTTON_LEFT);
    }

    @Override
    public void onRightClick() {
        click(MouseButtonPacket.BUTTON_RIGHT);
    }

    private void sendCursorPosition() {
        connection.sendMousePosition((short) Math.round(cursorX * 1280),
                (short) Math.round(cursorY * 720), (short) 1280, (short) 720);
    }

    private void click(byte button) {
        releasePendingClick();
        sendCursorPosition();
        mouseButtons.send(mouseSource, button, true);
        pendingButton = button;
        handler.postDelayed(releaseClick, 100);
    }

    private void releasePendingClick() {
        handler.removeCallbacks(releaseClick);
        if (pendingButton != 0) {
            mouseButtons.send(mouseSource, pendingButton, false);
            pendingButton = 0;
        }
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
