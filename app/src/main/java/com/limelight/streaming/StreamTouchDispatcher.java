package com.limelight.streaming;

import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import com.limelight.binding.input.touch.AbsoluteTouchContext;
import com.limelight.binding.input.touch.MultiGestureTouchpad;
import com.limelight.binding.input.touch.RelativeTouchContext;
import com.limelight.binding.input.touch.TouchContext;
import com.limelight.binding.input.touch.NativeTouchHandler;
import com.limelight.binding.input.touch.TouchEventMapper;
import com.limelight.nvstream.NvConnection;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode;
import com.limelight.ui.StreamView;

public final class StreamTouchDispatcher {
    private final NvConnection conn;
    private final StreamMouseButtons mouseButtons;
    private final StreamView streamView;
    private final PreferenceConfiguration prefConfig;
    private final Runnable toggleKeyboard;
    // Mouse emulation uses at most two fingers. Native touch forwards Android pointer IDs.
    private final TouchContext[] touchContextMap = new TouchContext[2];
    private MultiGestureTouchpad multiGestureTouchpad;
    private long threeFingerDownTime = 0;
    private boolean nativeTouchSupported;
    private boolean nativeTouchEnabled;
    private final NativeTouchHandler nativeTouch;

    private static final int REFERENCE_HORIZ_RES = 1280;
    private static final int REFERENCE_VERT_RES = 720;

    private static final int THREE_FINGER_TAP_THRESHOLD = 300;

    public StreamTouchDispatcher(NvConnection conn, StreamMouseButtons mouseButtons, StreamView streamView, PreferenceConfiguration prefConfig,
                                 TouchEventMapper mapper, Runnable toggleKeyboard) {
        this.conn = conn;
        this.mouseButtons = mouseButtons;
        this.streamView = streamView;
        this.prefConfig = prefConfig;
        this.toggleKeyboard = toggleKeyboard;
        nativeTouch = new NativeTouchHandler(conn, mapper);
        configure(prefConfig.touchscreenMode);
    }

    public void setNativeSupported(boolean supported) {
        nativeTouchSupported = supported;
        nativeTouchEnabled = supported && prefConfig.touchscreenMode == TouchscreenMode.NATIVE_TOUCH;
    }

    public boolean isNativeSupported() {
        return nativeTouchSupported;
    }

    public TouchscreenMode activeMode() {
        return prefConfig.touchscreenMode == TouchscreenMode.NATIVE_TOUCH && !nativeTouchEnabled
                ? TouchscreenMode.DIRECT_MOUSE : prefConfig.touchscreenMode;
    }

    private TouchContext getTouchContext(int actionIndex)
    {
        if (actionIndex < touchContextMap.length) {
            return touchContextMap[actionIndex];
        }
        else {
            return null;
        }
    }

    public void configure(TouchscreenMode mode) {
        if (prefConfig.touchscreenMode == mode && touchContextMap[0] != null) {
            return;
        }
        nativeTouch.cancelNativeTouch();
        if (multiGestureTouchpad != null) {
            multiGestureTouchpad.cancel();
            multiGestureTouchpad = null;
        }
        if (mode == TouchscreenMode.TRACKPAD_GESTURES) {
            multiGestureTouchpad = new MultiGestureTouchpad(conn, mouseButtons, streamView, prefConfig);
        }
        threeFingerDownTime = 0;
        prefConfig.touchscreenMode = mode;
        nativeTouchEnabled = mode == TouchscreenMode.NATIVE_TOUCH && nativeTouchSupported;
        for (int i = 0; i < touchContextMap.length; i++) {
            if (touchContextMap[i] != null) {
                touchContextMap[i].cancelTouch();
            }
            touchContextMap[i] = mode.usesRelativeTouchContext()
                    ? new RelativeTouchContext(conn, mouseButtons, i, REFERENCE_HORIZ_RES, REFERENCE_VERT_RES, streamView, prefConfig, mode)
                    : new AbsoluteTouchContext(conn, mouseButtons, i, streamView, mode == TouchscreenMode.SWAPPED_MOUSE);
        }
    }

    private void cancelGestures() {
        threeFingerDownTime = 0;
        nativeTouch.cancelNativeTouch();
        if (multiGestureTouchpad != null) multiGestureTouchpad.cancel();
    }

    public void cancelAll() {
        cancelGestures();
        for (TouchContext context : touchContextMap) {
            context.cancelTouch();
            context.setPointerCount(0);
        }
    }

    public boolean handle(View view, MotionEvent event) {
        if (nativeTouchEnabled) {
            nativeTouch.handleNativeTouch(view, event);
            return true;
        }
        if (multiGestureTouchpad != null) {
            return multiGestureTouchpad.onTouchEvent(view, event);
        }

        boolean relativeTouch = prefConfig.touchscreenMode.usesRelativeTouchContext();
        // Relative input uses physical finger travel. Absolute input uses video pixels.
        boolean fromVideo = view == streamView;
        float xScale = relativeTouch ? (fromVideo ? streamView.getScaleX() : 1f)
                : (fromVideo ? 1f : 1f / streamView.getScaleX());
        float yScale = relativeTouch ? (fromVideo ? streamView.getScaleY() : 1f)
                : (fromVideo ? 1f : 1f / streamView.getScaleY());
        float xOffset = relativeTouch || fromVideo ? 0f : -streamView.getX() * xScale;
        float yOffset = relativeTouch || fromVideo ? 0f : -streamView.getY() * yScale;
        int actionIndex = event.getActionIndex();
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN || event.getPointerCount() > 3 ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0)) {
            threeFingerDownTime = 0;
        }

        int eventX = (int)(event.getX(actionIndex) * xScale + xOffset);
        int eventY = (int)(event.getY(actionIndex) * yScale + yOffset);

        // Special handling for 3 finger gesture
        if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN &&
                event.getPointerCount() == 3) {
            // Three fingers down
            threeFingerDownTime = event.getEventTime();

            // Cancel the first and second touches to avoid
            // erroneous events
            for (TouchContext aTouchContext : touchContextMap) {
                aTouchContext.cancelTouch();
            }

            return true;
        }

        TouchContext context = getTouchContext(actionIndex);
        if (context == null) {
            return false;
        }

        switch (event.getActionMasked())
        {
        case MotionEvent.ACTION_POINTER_DOWN:
        case MotionEvent.ACTION_DOWN:
            for (TouchContext touchContext : touchContextMap) {
                touchContext.setPointerCount(event.getPointerCount());
            }
            context.touchDownEvent(eventX, eventY, event.getEventTime(), true);
            break;
        case MotionEvent.ACTION_POINTER_UP:
        case MotionEvent.ACTION_UP:
            if (event.getPointerCount() == 1 && threeFingerDownTime != 0) {
                long elapsed = event.getEventTime() - threeFingerDownTime;
                threeFingerDownTime = 0;
                if (elapsed >= 0 && elapsed < THREE_FINGER_TAP_THRESHOLD) {
                    for (TouchContext touch : touchContextMap) touch.setPointerCount(0);
                    toggleKeyboard.run();
                    return true;
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
                context.cancelTouch();
            }
            else {
                context.touchUpEvent(eventX, eventY, event.getEventTime());
            }

            for (TouchContext touchContext : touchContextMap) {
                touchContext.setPointerCount(event.getPointerCount() - 1);
            }
            if (actionIndex == 0 && event.getPointerCount() > 1 && !context.isCancelled()) {
                // The original secondary touch now becomes primary
                context.touchDownEvent(
                        (int)(event.getX(1) * xScale + xOffset),
                        (int)(event.getY(1) * yScale + yOffset),
                        event.getEventTime(), false);
            }
            break;
        case MotionEvent.ACTION_MOVE:
            // ACTION_MOVE is special because it always has actionIndex == 0
            // We'll call the move handlers for all indexes manually

            // First process the historical events
            for (int i = 0; i < event.getHistorySize(); i++) {
                for (TouchContext aTouchContextMap : touchContextMap) {
                    if (aTouchContextMap.getActionIndex() < event.getPointerCount())
                    {
                        aTouchContextMap.touchMoveEvent(
                                (int)(event.getHistoricalX(aTouchContextMap.getActionIndex(), i) * xScale + xOffset),
                                (int)(event.getHistoricalY(aTouchContextMap.getActionIndex(), i) * yScale + yOffset),
                                event.getHistoricalEventTime(i));
                    }
                }
            }

            // Now process the current values
            for (TouchContext aTouchContextMap : touchContextMap) {
                if (aTouchContextMap.getActionIndex() < event.getPointerCount())
                {
                    aTouchContextMap.touchMoveEvent(
                            (int)(event.getX(aTouchContextMap.getActionIndex()) * xScale + xOffset),
                            (int)(event.getY(aTouchContextMap.getActionIndex()) * yScale + yOffset),
                            event.getEventTime());
                }
            }
            break;
        case MotionEvent.ACTION_CANCEL:
            threeFingerDownTime = 0;
            for (TouchContext aTouchContext : touchContextMap) {
                aTouchContext.cancelTouch();
                aTouchContext.setPointerCount(0);
            }
            break;
        default:
            return false;
        }
        return true;
    }
}
