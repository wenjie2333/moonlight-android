package com.limelight.ui;

import android.annotation.TargetApi;
import android.content.Context;
import android.text.InputType;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

public class StreamView extends SurfaceView {
    private static final float MAX_VIDEO_SCALE = 10f;
    private double desiredAspectRatio;
    private InputCallbacks inputCallbacks;

    public void setDesiredAspectRatio(double aspectRatio) {
        this.desiredAspectRatio = aspectRatio;
    }

    public void setInputCallbacks(InputCallbacks callbacks) {
        this.inputCallbacks = callbacks;
    }

    public void setVideoZoom(float scale, float focusX, float focusY) {
        if (!Float.isFinite(scale) || scale <= 0f) return;
        scale = Math.max(1f, Math.min(MAX_VIDEO_SCALE, scale));
        float ratio = scale / getScaleX();
        float left = focusX + (getX() - focusX) * ratio;
        float top = focusY + (getY() - focusY) * ratio;
        setPivotX(0f);
        setPivotY(0f);
        setScaleX(scale);
        setScaleY(scale);
        setVideoOffset(left, top);
    }

    public void setVideoOffset(float left, float top) {
        if (getScaleX() == 1f) {
            setTranslationX(0f);
            setTranslationY(0f);
            return;
        }
        View viewport = (View) getParent();
        float spareWidth = viewport.getWidth() - getWidth() * getScaleX();
        float spareHeight = viewport.getHeight() - getHeight() * getScaleY();
        left = spareWidth >= 0f ? spareWidth / 2f : Math.max(spareWidth, Math.min(0f, left));
        top = spareHeight >= 0f ? spareHeight / 2f : Math.max(spareHeight, Math.min(0f, top));
        setTranslationX(left - getLeft());
        setTranslationY(top - getTop());
    }

    public float toVideoX(View source, float x) {
        return source == this ? x : (x - getX()) / getScaleX();
    }

    public float toVideoY(View source, float y) {
        return source == this ? y : (y - getY()) / getScaleY();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (changed && getScaleX() != 1f) {
            setVideoOffset(getX(), getY());
        }
    }

    public StreamView(Context context) {
        super(context);
    }

    public StreamView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public StreamView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public StreamView(Context context, AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // If no fixed aspect ratio has been provided, simply use the default onMeasure() behavior
        if (desiredAspectRatio == 0) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }

        // Based on code from: https://www.buzzingandroid.com/2012/11/easy-measuring-of-custom-views-with-specific-aspect-ratio/
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        int heightSize = MeasureSpec.getSize(heightMeasureSpec);

        int measuredHeight, measuredWidth;
        if (widthSize > heightSize * desiredAspectRatio) {
            measuredHeight = heightSize;
            measuredWidth = (int)(measuredHeight * desiredAspectRatio);
        } else {
            measuredWidth = widthSize;
            measuredHeight = (int)(measuredWidth / desiredAspectRatio);
        }

        setMeasuredDimension(measuredWidth, measuredHeight);
    }

    @Override
    public boolean onCheckIsTextEditor() {
        return inputCallbacks != null;
    }

    @Override
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        if (inputCallbacks == null) {
            return null;
        }

        // The remote host owns the text. Ask the IME to send keystrokes to this view.
        outAttrs.inputType = InputType.TYPE_NULL;
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN | EditorInfo.IME_FLAG_NO_EXTRACT_UI;
        return new BaseInputConnection(this, false);
    }

    @Override
    public boolean onKeyPreIme(int keyCode, KeyEvent event) {
        // This callbacks allows us to override dumb IME behavior like when
        // Samsung's default keyboard consumes Shift+Space.
        if (inputCallbacks != null) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (inputCallbacks.handleKeyDown(event)) {
                    return true;
                }
            }
            else if (event.getAction() == KeyEvent.ACTION_UP) {
                if (inputCallbacks.handleKeyUp(event)) {
                    return true;
                }
            }
        }

        return super.onKeyPreIme(keyCode, event);
    }

    public interface InputCallbacks {
        boolean handleKeyUp(KeyEvent event);
        boolean handleKeyDown(KeyEvent event);
    }
}
