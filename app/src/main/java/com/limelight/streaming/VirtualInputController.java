package com.limelight.streaming;

import android.app.Activity;
import android.widget.FrameLayout;
import com.limelight.binding.input.ControllerHandler;
import com.limelight.binding.input.virtual_controller.VirtualController;
import com.limelight.binding.input.virtual_controller.VirtualControllerConfigurationLoader;
import com.limelight.binding.input.virtual_keyboard.KeyboardInputSource;
import com.limelight.binding.input.virtual_keyboard.VirtualKeyboardOverlay;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.ui.miuix.StreamFullKeyboard;
import com.limelight.ui.miuix.StreamKeyboardEditor;
import com.limelight.ui.state.StreamAction;
import java.util.function.BooleanSupplier;

public final class VirtualInputController {
    private final Activity activity;
    private final VirtualKeyboardOverlay.KeySender bindings;
    private FrameLayout frame;
    private ControllerHandler controllerHandler;
    private boolean captured;
    private VirtualController virtualController;
    private VirtualKeyboardOverlay virtualKeyboard;
    private boolean virtualKeyboardVisible;
    private StreamFullKeyboard streamFullKeyboard;
    private volatile StreamKeyboardEditor streamKeyboardEditor;
    private PreferenceConfiguration preferences;

    public VirtualInputController(Activity activity, VirtualKeyboardOverlay.KeySender bindings) {
        this.activity = activity;
        this.bindings = bindings;
    }

    public void attach(FrameLayout frame, ControllerHandler controllerHandler,
                       PreferenceConfiguration preferences, boolean bindingsVisible) {
        this.frame = frame;
        this.controllerHandler = controllerHandler;
        this.preferences = preferences;
        setOnScreenControlsVisible(preferences.onscreenController);
        setVirtualKeyboardVisible(bindingsVisible);
    }

    public boolean isEditing() {
        return streamKeyboardEditor != null;
    }

    public boolean hasFullKeyboard() {
        return streamFullKeyboard != null;
    }

    public boolean hasInputSurface() {
        return isEditing() || hasFullKeyboard();
    }

    public void closeFullKeyboard() {
        if (streamFullKeyboard != null) streamFullKeyboard.dismiss();
    }

    public void releaseFullKeyboardKeys() {
        if (streamFullKeyboard != null) streamFullKeyboard.releaseKeys();
    }

    public void releaseBindings() {
        if (virtualKeyboard != null) virtualKeyboard.releaseAll();
    }

    public void hideBindings() {
        if (virtualKeyboard != null) virtualKeyboard.setShown(false);
    }

    public void hideControls() {
        if (virtualController != null) virtualController.hide();
    }

    boolean controlsVisible() {
        return preferences.onscreenController;
    }

    public boolean bindingsVisible() {
        return virtualKeyboardVisible;
    }

    VirtualController.ControllerMode controlsMode() {
        return virtualController != null ? virtualController.getControllerMode() : VirtualController.ControllerMode.Active;
    }

    public boolean isConfiguringControls() {
        if (virtualController == null || !controlsVisible()) return false;
        VirtualController.ControllerMode mode = controlsMode();
        return mode == VirtualController.ControllerMode.MoveButtons || mode == VirtualController.ControllerMode.ResizeButtons;
    }

    void handleAction(StreamAction action) {
        switch (action) {
            case VirtualKeyboard:
                setVirtualKeyboardVisible(!virtualKeyboardVisible);
                break;
            case Controls:
                setOnScreenControlsVisible(!controlsVisible());
                break;
            case MoveControls:
                virtualController.setControllerMode(VirtualController.ControllerMode.MoveButtons);
                break;
            case ResizeControls:
                virtualController.setControllerMode(VirtualController.ControllerMode.ResizeButtons);
                break;
            case SaveControls:
                virtualController.setControllerMode(VirtualController.ControllerMode.Active);
                VirtualControllerConfigurationLoader.saveProfile(virtualController, activity);
                break;
        }
    }

    public void editBindings(boolean cursorCaptured, BooleanSupplier active, Runnable restore) {
        ensureVirtualKeyboard();
        virtualKeyboard.setCursorCaptured(cursorCaptured);
        virtualKeyboard.setShown(true);
        streamKeyboardEditor = new StreamKeyboardEditor(frame, virtualKeyboard, saved -> {
            if (streamKeyboardEditor == null) return;
            streamKeyboardEditor = null;
            if (!active.getAsBoolean()) return;
            setVirtualKeyboardVisible(saved || virtualKeyboardVisible);
            restore.run();
        });
    }

    public void openFullKeyboard(VirtualKeyboardOverlay.KeySender sender, Runnable restore) {
        streamFullKeyboard = new StreamFullKeyboard(activity, (code, down) -> {
            sender.send(code, down);
            return kotlin.Unit.INSTANCE;
        }, () -> {
            if (streamFullKeyboard == null) return;
            streamFullKeyboard = null;
            restore.run();
        });
    }

    public void suspendInputSurfaces() {
        dismissFullKeyboard();
        if (streamKeyboardEditor != null) {
            StreamKeyboardEditor editor = streamKeyboardEditor;
            streamKeyboardEditor = null;
            editor.suspendEditing();
        }
    }

    private void dismissFullKeyboard() {
        if (streamFullKeyboard != null) {
            StreamFullKeyboard keyboard = streamFullKeyboard;
            streamFullKeyboard = null;
            keyboard.dismiss();
        }
    }

    private void setOnScreenControlsVisible(boolean visible) {
        preferences.onscreenController = visible;
        if (visible && virtualController == null) {
            virtualController = new VirtualController(controllerHandler, frame, activity);
            refreshOnScreenControlsLayout();
        } else if (virtualController != null) {
            if (visible) virtualController.show();
            else virtualController.hide();
        }
        if (controllerHandler != null) controllerHandler.setOnScreenControllerEnabled(visible);
    }

    public void refreshOnScreenControlsLayout() {
        if (virtualController == null) return;
        virtualController.refreshLayout(preferences);
        if (!controlsVisible()) virtualController.hide();
        if (virtualKeyboard != null) virtualKeyboard.bringToFront();
    }

    private void setVirtualKeyboardVisible(boolean visible) {
        virtualKeyboardVisible = visible;
        if (visible) ensureVirtualKeyboard();
        if (virtualKeyboard != null) virtualKeyboard.setShown(visible);
    }

    private void ensureVirtualKeyboard() {
        if (virtualKeyboard != null) return;
        frame.setMotionEventSplittingEnabled(true);
        virtualKeyboard = new VirtualKeyboardOverlay(activity, bindings);
        frame.addView(virtualKeyboard, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        virtualKeyboard.setCursorCaptured(captured);
    }

    public void setCaptured(boolean captured) {
        this.captured = captured;
        if (virtualKeyboard != null) virtualKeyboard.setCursorCaptured(captured);
    }

    public void setSource(KeyboardInputSource source) {
        if (virtualKeyboardVisible) virtualKeyboard.setInputSource(source);
    }
}
