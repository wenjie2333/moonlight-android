package com.limelight.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.GestureDetector;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

public final class StreamZoomGestureView extends View {
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector panDetector;
    private StreamView video;
    private boolean pinched;

    public StreamZoomGestureView(Context context, AttributeSet attrs) {
        super(context, attrs);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                video.setVideoZoom(video.getScaleX() * detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                return true;
            }
        });
        scaleDetector.setQuickScaleEnabled(false);
        scaleDetector.setStylusScaleEnabled(false);

        panDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent first, MotionEvent current, float distanceX, float distanceY) {
                if (!pinched) {
                    video.setVideoOffset(video.getX() - distanceX, video.getY() - distanceY);
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent event) {
                video.setVideoZoom(1f, event.getX(), event.getY());
                return true;
            }
        });
        panDetector.setIsLongpressEnabled(false);
    }

    public void bind(StreamView streamView) {
        video = streamView;
    }

    public boolean isZoomModeEnabled() {
        return getVisibility() == VISIBLE;
    }

    public void setZoomModeEnabled(boolean enabled) {
        setVisibility(enabled ? VISIBLE : GONE);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (video == null || !event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return false;
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (event.getToolType(0) != MotionEvent.TOOL_TYPE_FINGER) return false;
            pinched = false;
        }
        if (event.getPointerCount() > 1) pinched = true;
        scaleDetector.onTouchEvent(event);
        panDetector.onTouchEvent(event);
        return true;
    }
}
