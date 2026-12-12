package com.limelight.streaming;

import android.app.Activity;
import android.app.Dialog;
import android.view.WindowInsets;
import android.widget.Toast;
import com.limelight.R;
import com.limelight.binding.input.virtual_controller.VirtualController.ControllerMode;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode;
import com.limelight.preferences.StreamDisplaySettings;
import com.limelight.ui.StreamView;
import com.limelight.ui.StreamZoomGestureView;
import com.limelight.ui.miuix.StreamMenu;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class StreamMenuController {
    private final Activity activity;
    private final StreamView view;
    private final StreamZoomGestureView zoom;
    private final BooleanSupplier canOpenKeyboard;
    private Dialog dialog;
    private boolean openKeyboardOnFocus;

    public StreamMenuController(Activity activity, StreamView view, StreamZoomGestureView zoom,
                                BooleanSupplier canOpenKeyboard) {
        this.activity = activity;
        this.view = view;
        this.zoom = zoom;
        this.canOpenKeyboard = canOpenKeyboard;
    }

    public boolean isOpen() {
        return dialog != null;
    }

    public void onBackPressed() {
        if (dialog != null) dialog.onBackPressed();
    }

    public void show(String appName, PreferenceConfiguration prefs, StreamPerformanceController performance,
                     boolean controlsVisible, ControllerMode controlsMode, boolean keyboardVisible,
                     TouchscreenMode touchMode, boolean nativeTouchSupported, int bitrate, boolean adaptive,
                     Consumer<StreamDisplaySettings> applyDisplay, Consumer<TouchscreenMode> changeTouchMode,
                     Consumer<StreamMenu.Action> handleAction, Consumer<StreamMenu.Action> onClosed) {
        dialog = StreamMenu.show(activity, zoom.isZoomModeEnabled(), appName, prefs.enablePerfOverlay,
                controlsVisible, controlsMode, keyboardVisible, touchMode, nativeTouchSupported,
                prefs.absoluteMouseMode, prefs, new StreamDisplaySettings(prefs, bitrate), adaptive,
                applyDisplay, performance.getOptions(), performance::setOptions, action -> {
                    if (action.getTouchscreenMode() != null) {
                        changeTouchMode.accept(action.getTouchscreenMode());
                        return false;
                    }
                    switch (action) {
                        case Statistics:
                            performance.toggleStatistics();
                            return false;
                        case RelativeMouse:
                        case AbsoluteMouse:
                            prefs.absoluteMouseMode = action == StreamMenu.Action.AbsoluteMouse;
                            return false;
                        case VirtualKeyboard:
                        case Controls:
                        case MoveControls:
                        case ResizeControls:
                        case SaveControls:
                            handleAction.accept(action);
                            return false;
                        case Disconnect:
                            handleAction.accept(action);
                            return true;
                        default:
                            return true;
                    }
                }, action -> {
                    if (dialog == null) return;
                    dialog = null;
                    onClosed.accept(action);
                });
    }

    public void afterInputRestored(StreamMenu.Action action) {
        if (action == StreamMenu.Action.Zoom) {
            boolean enabled = !zoom.isZoomModeEnabled();
            zoom.setZoomModeEnabled(enabled);
            if (enabled) Toast.makeText(activity, R.string.miuix_stream_zoom_hint, Toast.LENGTH_SHORT).show();
        }
        if (action == StreamMenu.Action.Keyboard) {
            openKeyboardOnFocus = true;
            openStreamKeyboardIfFocused();
        }
    }

    public void openStreamKeyboardIfFocused() {
        if (!openKeyboardOnFocus || !activity.hasWindowFocus() || !canOpenKeyboard.getAsBoolean()) return;
        openKeyboardOnFocus = false;
        view.requestFocus();
        view.post(() -> {
            if (!isOpen() && activity.hasWindowFocus() && canOpenKeyboard.getAsBoolean()) {
                activity.getWindow().getInsetsController().show(WindowInsets.Type.ime());
            }
        });
    }

    public void dismiss() {
        openKeyboardOnFocus = false;
        if (dialog != null) {
            Dialog closing = dialog;
            dialog = null;
            closing.dismiss();
        }
    }
}
