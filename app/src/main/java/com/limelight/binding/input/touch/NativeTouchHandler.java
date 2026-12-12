package com.limelight.binding.input.touch;

import android.view.MotionEvent;
import android.view.View;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.jni.MoonBridge;

public final class NativeTouchHandler {
    private final NvConnection conn;
    private final TouchEventMapper mapper;
    private boolean nativeTouchGestureActive;
    private boolean nativeTouchCancelPending;

    public NativeTouchHandler(NvConnection conn, TouchEventMapper mapper) {
        this.conn = conn;
        this.mapper = mapper;
    }

    private int sendTouchEventForPointer(View view, MotionEvent event, byte eventType, int pointerIndex) {
        float[] normalizedCoords = mapper.getStreamViewRelativeNormalizedXY(view, event, pointerIndex);
        float[] normalizedContactArea = mapper.getStreamViewNormalizedContactArea(event, pointerIndex);
        return conn.sendTouchEvent(eventType, event.getPointerId(pointerIndex),
                normalizedCoords[0], normalizedCoords[1],
                Math.max(0.0f, Math.min(1.0f, event.getPressure(pointerIndex))),
                normalizedContactArea[0], normalizedContactArea[1],
                mapper.getRotationDegrees(event, pointerIndex));
    }

    public void cancelNativeTouch() {
        if (nativeTouchGestureActive || nativeTouchCancelPending) {
            nativeTouchGestureActive = false;
            nativeTouchCancelPending = conn.sendTouchEvent(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL, 0,
                    0, 0, 0, 0, 0, MoonBridge.LI_ROT_UNKNOWN) != 0;
        }
    }

    public void handleNativeTouch(View view, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL) {
            cancelNativeTouch();
            return;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            cancelNativeTouch();
            if (nativeTouchCancelPending) {
                return;
            }
        } else if (!nativeTouchGestureActive) {
            // Ignore the tail of a gesture interrupted by focus loss or by the stream menu.
            return;
        }
        if (view == null || !mapper.hasVideoArea()) {
            cancelNativeTouch();
            return;
        }

        byte eventType = mapper.getLiTouchTypeFromEvent(event);
        switch (action) {
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    sendTouchEventForPointer(view, event, eventType, i);
                }
                break;
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                if (sendTouchEventForPointer(view, event, eventType, event.getActionIndex()) == 0) {
                    nativeTouchGestureActive = action != MotionEvent.ACTION_UP;
                } else {
                    cancelNativeTouch();
                }
                break;
        }
    }
}
