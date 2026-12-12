package com.limelight.streaming;

import com.limelight.binding.input.capture.InputCaptureProvider;
import com.limelight.binding.input.evdev.EvdevListener;
import com.limelight.binding.input.touch.StylusHandler;
import com.limelight.binding.input.virtual_keyboard.KeyboardInputSource;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.input.MouseButtonPacket;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode;
import com.limelight.ui.StreamView;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import com.limelight.LimeLog;

public final class StreamMouseHandler {
    private final NvConnection conn;
    private final StreamInputState state;
    private final StreamView streamView;
    private final PreferenceConfiguration prefConfig;
    private final InputCaptureProvider inputCaptureProvider;
    private final StylusHandler stylus;
    private final VirtualInputController virtualInput;
    private int lastButtonState = 0;
    private static final int STYLUS_DOWN_DEAD_ZONE_DELAY = 100;
    private static final int STYLUS_DOWN_DEAD_ZONE_RADIUS = 20;

    private static final int STYLUS_UP_DEAD_ZONE_DELAY = 150;
    private static final int STYLUS_UP_DEAD_ZONE_RADIUS = 50;
    private long lastAbsTouchUpTime = 0;
    private long lastAbsTouchDownTime = 0;
    private float lastAbsTouchUpX, lastAbsTouchUpY;
    private float lastAbsTouchDownX, lastAbsTouchDownY;

    public StreamMouseHandler(NvConnection conn, StreamInputState state, StreamView streamView,
                              PreferenceConfiguration prefConfig, InputCaptureProvider inputCaptureProvider,
                              StylusHandler stylus, VirtualInputController virtualInput) {
        this.conn = conn;
        this.state = state;
        this.streamView = streamView;
        this.prefConfig = prefConfig;
        this.inputCaptureProvider = inputCaptureProvider;
        this.stylus = stylus;
        this.virtualInput = virtualInput;
    }

    public void resetButtons() {
        lastButtonState = 0;
    }

    public boolean handle(View view, MotionEvent event) {
        int eventSource = event.getSource();
        virtualInput.setSource(KeyboardInputSource.Mouse);
        int buttonState = event.getButtonState();
        int changedButtons = buttonState ^ lastButtonState;

        // The DeX touchpad on the Fold 4 sends proper right click events using BUTTON_SECONDARY,
        // but doesn't send BUTTON_PRIMARY for a regular click. Instead it sends ACTION_DOWN/UP,
        // so we need to fix that up to look like a sane input event to process it correctly.
        if (eventSource == 12290) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                buttonState |= MotionEvent.BUTTON_PRIMARY;
            }
            else if (event.getAction() == MotionEvent.ACTION_UP) {
                buttonState &= ~MotionEvent.BUTTON_PRIMARY;
            }
            else {
                // We may be faking the primary button down from a previous event,
                // so be sure to add that bit back into the button state.
                buttonState |= (lastButtonState & MotionEvent.BUTTON_PRIMARY);
            }

            changedButtons = buttonState ^ lastButtonState;
        }

        // Ignore mouse input if we're not capturing from our input source
        if (!inputCaptureProvider.isCapturingActive()) {
            // We return true here because otherwise the events may end up causing
            // Android to synthesize d-pad events.
            return true;
        }

        // Always update the position before sending any button events. If we're
        // dealing with a stylus without hover support, our position might be
        // significantly different than before.
        if (inputCaptureProvider.eventHasRelativeMouseAxes(event)) {
            // Send the deltas straight from the motion event
            short deltaX = (short)inputCaptureProvider.getRelativeAxisX(event);
            short deltaY = (short)inputCaptureProvider.getRelativeAxisY(event);

            if (deltaX != 0 || deltaY != 0) {
                sendExternalMouseDelta(deltaX, deltaY);
            }
        }
        else if ((eventSource & InputDevice.SOURCE_CLASS_POSITION) != 0) {
            // If this input device is not associated with the view itself (like a trackpad),
            // we'll convert the device-specific coordinates to use to send the cursor position.
            // This really isn't ideal but it's probably better than nothing.
            //
            // Trackpad on newer versions of Android (Oreo and later) should be caught by the
            // relative axes case above. If we get here, we're on an older version that doesn't
            // support pointer capture.
            InputDevice device = event.getDevice();
            if (device != null) {
                InputDevice.MotionRange xRange = device.getMotionRange(MotionEvent.AXIS_X, eventSource);
                InputDevice.MotionRange yRange = device.getMotionRange(MotionEvent.AXIS_Y, eventSource);

                // All touchpads coordinate planes should start at (0, 0)
                if (xRange != null && yRange != null && xRange.getMin() == 0 && yRange.getMin() == 0) {
                    int xMax = (int)xRange.getMax();
                    int yMax = (int)yRange.getMax();

                    // Touchpads must be smaller than (65535, 65535)
                    if (xMax <= Short.MAX_VALUE && yMax <= Short.MAX_VALUE) {
                        conn.sendMousePosition((short)event.getX(), (short)event.getY(),
                                               (short)xMax, (short)yMax);
                    }
                }
            }
        }
        else if (view != null && stylus.trySendPenEvent(view, event)) {
            // If our host supports pen events, send it directly
            return true;
        }
        else if (view != null) {
            // Otherwise send absolute position based on the view for SOURCE_CLASS_POINTER
            updateMousePosition(view, event);
        }

        if (event.getActionMasked() == MotionEvent.ACTION_SCROLL) {
            // Send the vertical scroll packet
            conn.sendMouseHighResScroll((short)(event.getAxisValue(MotionEvent.AXIS_VSCROLL) * 120));
            conn.sendMouseHighResHScroll((short)(event.getAxisValue(MotionEvent.AXIS_HSCROLL) * 120));
        }

        if ((changedButtons & MotionEvent.BUTTON_PRIMARY) != 0) {
            if ((buttonState & MotionEvent.BUTTON_PRIMARY) != 0) {
                state.sendStreamMouseButton(MouseButtonPacket.BUTTON_LEFT, true);
            }
            else {
                state.sendStreamMouseButton(MouseButtonPacket.BUTTON_LEFT, false);
            }
        }

        // Mouse secondary or stylus primary is right click (stylus down is left click)
        if ((changedButtons & (MotionEvent.BUTTON_SECONDARY | MotionEvent.BUTTON_STYLUS_PRIMARY)) != 0) {
            if ((buttonState & (MotionEvent.BUTTON_SECONDARY | MotionEvent.BUTTON_STYLUS_PRIMARY)) != 0) {
                state.sendStreamMouseButton(MouseButtonPacket.BUTTON_RIGHT, true);
            }
            else {
                state.sendStreamMouseButton(MouseButtonPacket.BUTTON_RIGHT, false);
            }
        }

        // Mouse tertiary or stylus secondary is middle click
        if ((changedButtons & (MotionEvent.BUTTON_TERTIARY | MotionEvent.BUTTON_STYLUS_SECONDARY)) != 0) {
            if ((buttonState & (MotionEvent.BUTTON_TERTIARY | MotionEvent.BUTTON_STYLUS_SECONDARY)) != 0) {
                state.sendStreamMouseButton(MouseButtonPacket.BUTTON_MIDDLE, true);
            }
            else {
                state.sendStreamMouseButton(MouseButtonPacket.BUTTON_MIDDLE, false);
            }
        }

        if (prefConfig.mouseNavButtons) {
            if ((changedButtons & MotionEvent.BUTTON_BACK) != 0) {
                if ((buttonState & MotionEvent.BUTTON_BACK) != 0) {
                    state.sendStreamMouseButton(MouseButtonPacket.BUTTON_X1, true);
                }
                else {
                    state.sendStreamMouseButton(MouseButtonPacket.BUTTON_X1, false);
                }
            }

            if ((changedButtons & MotionEvent.BUTTON_FORWARD) != 0) {
                if ((buttonState & MotionEvent.BUTTON_FORWARD) != 0) {
                    state.sendStreamMouseButton(MouseButtonPacket.BUTTON_X2, true);
                }
                else {
                    state.sendStreamMouseButton(MouseButtonPacket.BUTTON_X2, false);
                }
            }
        }

        // Handle stylus presses
        if (event.getPointerCount() == 1 && event.getActionIndex() == 0) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) {
                    lastAbsTouchDownTime = event.getEventTime();
                    lastAbsTouchDownX = event.getX(0);
                    lastAbsTouchDownY = event.getY(0);

                    // Stylus is left click
                    state.sendStreamMouseButton(MouseButtonPacket.BUTTON_LEFT, true);
                } else if (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER) {
                    lastAbsTouchDownTime = event.getEventTime();
                    lastAbsTouchDownX = event.getX(0);
                    lastAbsTouchDownY = event.getY(0);

                    // Eraser is right click
                    state.sendStreamMouseButton(MouseButtonPacket.BUTTON_RIGHT, true);
                }
            }
            else if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) {
                    lastAbsTouchUpTime = event.getEventTime();
                    lastAbsTouchUpX = event.getX(0);
                    lastAbsTouchUpY = event.getY(0);

                    // Stylus is left click
                    state.sendStreamMouseButton(MouseButtonPacket.BUTTON_LEFT, false);
                } else if (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER) {
                    lastAbsTouchUpTime = event.getEventTime();
                    lastAbsTouchUpX = event.getX(0);
                    lastAbsTouchUpY = event.getY(0);

                    // Eraser is right click
                    state.sendStreamMouseButton(MouseButtonPacket.BUTTON_RIGHT, false);
                }
            }
        }

        lastButtonState = buttonState;
        return true;
    }

    private void updateMousePosition(View touchedView, MotionEvent event) {
        float eventX = streamView.toVideoX(touchedView, event.getX(0));
        float eventY = streamView.toVideoY(touchedView, event.getY(0));

        if (event.getPointerCount() == 1 && event.getActionIndex() == 0 &&
                (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER ||
                event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS))
        {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_HOVER_ENTER:
                case MotionEvent.ACTION_HOVER_EXIT:
                case MotionEvent.ACTION_HOVER_MOVE:
                    if (event.getEventTime() - lastAbsTouchUpTime <= STYLUS_UP_DEAD_ZONE_DELAY &&
                            Math.sqrt(Math.pow(eventX - lastAbsTouchUpX, 2) + Math.pow(eventY - lastAbsTouchUpY, 2)) <= STYLUS_UP_DEAD_ZONE_RADIUS) {
                        // Enforce a small deadzone between touch up and hover or touch down to allow more precise double-clicking
                        return;
                    }
                    break;

                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    if (event.getEventTime() - lastAbsTouchDownTime <= STYLUS_DOWN_DEAD_ZONE_DELAY &&
                            Math.sqrt(Math.pow(eventX - lastAbsTouchDownX, 2) + Math.pow(eventY - lastAbsTouchDownY, 2)) <= STYLUS_DOWN_DEAD_ZONE_RADIUS) {
                        // Enforce a small deadzone between touch down and move or touch up to allow more precise double-clicking
                        return;
                    }
                    break;
            }
        }

        // We may get values slightly outside our view region on ACTION_HOVER_ENTER and ACTION_HOVER_EXIT.
        // Normalize these to the view size. We can't just drop them because we won't always get an event
        // right at the boundary of the view, so dropping them would result in our cursor never really
        // reaching the sides of the screen.
        eventX = Math.min(Math.max(eventX, 0), streamView.getWidth());
        eventY = Math.min(Math.max(eventY, 0), streamView.getHeight());

        conn.sendMousePosition((short)eventX, (short)eventY, (short)streamView.getWidth(), (short)streamView.getHeight());
    }

    public void mouseMove(int deltaX, int deltaY) {
        if (virtualInput.isEditing() || prefConfig.touchscreenMode == TouchscreenMode.DISABLED) return;
        sendExternalMouseDelta((short) deltaX, (short) deltaY);
    }

    private void sendExternalMouseDelta(short deltaX, short deltaY) {
        if (prefConfig.absoluteMouseMode) {
            conn.sendMouseMoveAsMousePosition(deltaX, deltaY, (short) streamView.getWidth(), (short) streamView.getHeight());
        } else {
            conn.sendMouseMove(deltaX, deltaY);
        }
    }

    public void mouseButtonEvent(int buttonId, boolean down) {
        if (virtualInput.isEditing() || prefConfig.touchscreenMode == TouchscreenMode.DISABLED) return;
        byte buttonIndex;

        switch (buttonId)
        {
        case EvdevListener.BUTTON_LEFT:
            buttonIndex = MouseButtonPacket.BUTTON_LEFT;
            break;
        case EvdevListener.BUTTON_MIDDLE:
            buttonIndex = MouseButtonPacket.BUTTON_MIDDLE;
            break;
        case EvdevListener.BUTTON_RIGHT:
            buttonIndex = MouseButtonPacket.BUTTON_RIGHT;
            break;
        case EvdevListener.BUTTON_X1:
            buttonIndex = MouseButtonPacket.BUTTON_X1;
            break;
        case EvdevListener.BUTTON_X2:
            buttonIndex = MouseButtonPacket.BUTTON_X2;
            break;
        default:
            LimeLog.warning("Unhandled button: "+buttonId);
            return;
        }

        if (down) {
            conn.sendMouseButtonDown(buttonIndex);
        }
        else {
            conn.sendMouseButtonUp(buttonIndex);
        }
    }

    public void mouseVScroll(byte amount) {
        if (virtualInput.isEditing() || prefConfig.touchscreenMode == TouchscreenMode.DISABLED) return;
        conn.sendMouseScroll(amount);
    }

    public void mouseHScroll(byte amount) {
        if (virtualInput.isEditing() || prefConfig.touchscreenMode == TouchscreenMode.DISABLED) return;
        conn.sendMouseHScroll(amount);
    }
}
