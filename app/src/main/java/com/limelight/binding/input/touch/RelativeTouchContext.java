package com.limelight.binding.input.touch;

import android.os.Handler;
import android.os.Looper;
import android.view.View;

import com.limelight.nvstream.NvConnection;
import com.limelight.streaming.StreamMouseButtons;
import com.limelight.nvstream.input.MouseButtonPacket;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode;

public class RelativeTouchContext implements TouchContext {
    private int lastTouchX = 0;
    private int lastTouchY = 0;
    private int originalTouchX = 0;
    private int originalTouchY = 0;
    private long originalTouchTime = 0;
    private boolean cancelled;
    private boolean confirmedMove;
    private boolean confirmedDrag;
    private boolean confirmedScroll;
    private double distanceMoved;
    private double xFactor, yFactor;
    private double xRemainder, yRemainder;
    private int pointerCount;
    private int maxPointerCountInGesture;

    private final Object mouseSource = new Object();
    private final StreamMouseButtons mouseButtons;
    private final NvConnection conn;
    private final int actionIndex;
    private final int referenceWidth;
    private final int referenceHeight;
    private final View targetView;
    private final PreferenceConfiguration prefConfig;
    private final TouchscreenMode mode;
    private final Handler handler;
    private byte pendingClickButton;

    private final Runnable dragTimerRunnable = new Runnable() {
        @Override
        public void run() {
            // Check if someone already set move
            if (confirmedMove) {
                return;
            }

            // The drag should only be processed for the primary finger
            if (actionIndex != maxPointerCountInGesture - 1) {
                return;
            }

            // We haven't been cancelled before the timer expired so begin dragging
            confirmedDrag = true;
            mouseButtons.send(mouseSource, getMouseButtonIndex(), true);
        }
    };

    private final Runnable releaseClick = this::releasePendingClick;

    private static final int TAP_MOVEMENT_THRESHOLD = 20;
    private static final int TAP_DISTANCE_THRESHOLD = 25;
    private static final int TAP_TIME_THRESHOLD = 250;
    private static final int DRAG_TIME_THRESHOLD = 650;

    private static final int SCROLL_SPEED_FACTOR = 5;

    public RelativeTouchContext(NvConnection conn, StreamMouseButtons mouseButtons, int actionIndex,
                                int referenceWidth, int referenceHeight,
                                View view, PreferenceConfiguration prefConfig, TouchscreenMode mode)
    {
        this.conn = conn;
        this.mouseButtons = mouseButtons;
        this.actionIndex = actionIndex;
        this.referenceWidth = referenceWidth;
        this.referenceHeight = referenceHeight;
        this.targetView = view;
        this.prefConfig = prefConfig;
        this.mode = mode;
        this.handler = new Handler(Looper.getMainLooper());
    }

    @Override
    public int getActionIndex()
    {
        return actionIndex;
    }

    private boolean isWithinTapBounds(int touchX, int touchY)
    {
        int xDelta = Math.abs(touchX - originalTouchX);
        int yDelta = Math.abs(touchY - originalTouchY);
        return xDelta <= TAP_MOVEMENT_THRESHOLD &&
                yDelta <= TAP_MOVEMENT_THRESHOLD;
    }

    private boolean isTap(long eventTime)
    {
        if (mode == TouchscreenMode.TRACKPAD_MOVE ||
                (mode == TouchscreenMode.TRACKPAD_LEFT_CLICK && maxPointerCountInGesture != 1)) {
            return false;
        }
        if (confirmedDrag || confirmedMove || confirmedScroll) {
            return false;
        }

        // If this input wasn't the last finger down, do not report
        // a tap. This ensures we don't report duplicate taps for each
        // finger on a multi-finger tap gesture
        if (actionIndex + 1 != maxPointerCountInGesture) {
            return false;
        }

        long timeDelta = eventTime - originalTouchTime;
        return isWithinTapBounds(lastTouchX, lastTouchY) && timeDelta <= TAP_TIME_THRESHOLD;
    }

    private byte getMouseButtonIndex()
    {
        if (actionIndex == 1) {
            return MouseButtonPacket.BUTTON_RIGHT;
        }
        else {
            return MouseButtonPacket.BUTTON_LEFT;
        }
    }

    @Override
    public boolean touchDownEvent(int eventX, int eventY, long eventTime, boolean isNewFinger)
    {
        // Get the view dimensions to scale inputs on this touch
        xFactor = referenceWidth / (double)Math.max(1, targetView.getWidth());
        yFactor = referenceHeight / (double)Math.max(1, targetView.getHeight());

        originalTouchX = lastTouchX = eventX;
        originalTouchY = lastTouchY = eventY;
        xRemainder = yRemainder = 0;

        if (isNewFinger) {
            maxPointerCountInGesture = pointerCount;
            originalTouchTime = eventTime;
            cancelled = confirmedDrag = confirmedMove = confirmedScroll = false;
            distanceMoved = 0;

            if (actionIndex == 0 && mode == TouchscreenMode.TRACKPAD) {
                // Start the timer for engaging a drag
                startDragTimer();
            }
        }

        return true;
    }

    @Override
    public void touchUpEvent(int eventX, int eventY, long eventTime)
    {
        if (cancelled) {
            return;
        }

        // Cancel the drag timer
        cancelDragTimer();

        byte buttonIndex = getMouseButtonIndex();

        if (confirmedDrag) {
            // Raise the button after a drag
            mouseButtons.send(mouseSource, buttonIndex, false);
            confirmedDrag = false;
        }
        else if (isTap(eventTime))
        {
            // Release the mouse button in 100ms to allow for apps that use polling
            // to detect mouse button presses.
            releasePendingClick();
            mouseButtons.send(mouseSource, buttonIndex, true);
            pendingClickButton = buttonIndex;
            handler.postDelayed(releaseClick, 100);
        }
    }

    private void startDragTimer() {
        cancelDragTimer();
        handler.postDelayed(dragTimerRunnable, DRAG_TIME_THRESHOLD);
    }

    private void releasePendingClick() {
        handler.removeCallbacks(releaseClick);
        if (pendingClickButton != 0) {
            mouseButtons.send(mouseSource, pendingClickButton, false);
            pendingClickButton = 0;
        }
    }

    private void cancelDragTimer() {
        handler.removeCallbacks(dragTimerRunnable);
    }

    private void checkForConfirmedMove(int eventX, int eventY) {
        // If we've already confirmed something, get out now
        if (confirmedMove || confirmedDrag) {
            return;
        }

        // If it leaves the tap bounds before the drag time expires, it's a move.
        if (!isWithinTapBounds(eventX, eventY)) {
            confirmedMove = true;
            cancelDragTimer();
            return;
        }

        // Check if we've exceeded the maximum distance moved
        distanceMoved += Math.sqrt(Math.pow(eventX - lastTouchX, 2) + Math.pow(eventY - lastTouchY, 2));
        if (distanceMoved >= TAP_DISTANCE_THRESHOLD) {
            confirmedMove = true;
            cancelDragTimer();
            return;
        }
    }

    private void checkForConfirmedScroll() {
        // Enter scrolling mode if we've already left the tap zone
        // and we have 2 fingers on screen. Leave scroll mode if
        // we no longer have 2 fingers on screen
        confirmedScroll = (actionIndex == 0 && pointerCount == 2 && confirmedMove);
    }

    @Override
    public boolean touchMoveEvent(int eventX, int eventY, long eventTime)
    {
        if (cancelled) {
            return true;
        }

        if (eventX != lastTouchX || eventY != lastTouchY)
        {
            checkForConfirmedMove(eventX, eventY);
            checkForConfirmedScroll();

            // We only send moves and drags for the primary touch point
            if (actionIndex == 0) {
                boolean scrolling = pointerCount == 2 && mode == TouchscreenMode.TRACKPAD;
                boolean adjustedX = !scrolling && prefConfig.trackpadSensitivityX != PreferenceConfiguration.DEFAULT_TRACKPAD_SENSITIVITY;
                boolean adjustedY = !scrolling && prefConfig.trackpadSensitivityY != PreferenceConfiguration.DEFAULT_TRACKPAD_SENSITIVITY;
                double moveX = (eventX - lastTouchX) * xFactor;
                double moveY = (eventY - lastTouchY) * yFactor;
                if (adjustedX) moveX = moveX * (prefConfig.trackpadSensitivityX / 100.0) + xRemainder;
                if (adjustedY) moveY = moveY * (prefConfig.trackpadSensitivityY / 100.0) + yRemainder;
                int deltaX = adjustedX ? (int) moveX : (int) Math.copySign(Math.round(Math.abs(moveX)), moveX);
                int deltaY = adjustedY ? (int) moveY : (int) Math.copySign(Math.round(Math.abs(moveY)), moveY);

                if (scrolling) {
                    if (confirmedScroll) {
                        conn.sendMouseHighResScroll((short)(deltaY * SCROLL_SPEED_FACTOR));
                    }
                } else {
                    if (prefConfig.absoluteMouseMode) {
                        conn.sendMouseMoveAsMousePosition(
                                (short) deltaX,
                                (short) deltaY,
                                (short) targetView.getWidth(),
                                (short) targetView.getHeight());
                    }
                    else {
                        conn.sendMouseMove((short) deltaX, (short) deltaY);
                    }
                }

                // Preserve fractional movement at custom speeds so small swipes still add up.
                xRemainder = adjustedX ? moveX - deltaX : 0;
                yRemainder = adjustedY ? moveY - deltaY : 0;
                if (adjustedX || deltaX != 0) {
                    lastTouchX = eventX;
                }
                if (adjustedY || deltaY != 0) {
                    lastTouchY = eventY;
                }
            }
            else {
                lastTouchX = eventX;
                lastTouchY = eventY;
            }
        }

        return true;
    }

    @Override
    public void cancelTouch() {
        cancelled = true;

        // Cancel the drag timer
        cancelDragTimer();
        releasePendingClick();

        // If it was a confirmed drag, we'll need to raise the button now
        if (confirmedDrag) {
            mouseButtons.send(mouseSource, getMouseButtonIndex(), false);
            confirmedDrag = false;
        }
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setPointerCount(int pointerCount) {
        this.pointerCount = pointerCount;

        if (pointerCount > maxPointerCountInGesture) {
            maxPointerCountInGesture = pointerCount;
        }
    }
}
