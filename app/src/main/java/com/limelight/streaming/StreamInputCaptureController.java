package com.limelight.streaming;

import android.app.Activity;
import android.content.ComponentName;
import android.os.Build;
import android.view.View;
import android.view.WindowManager;
import com.limelight.LimeLog;
import com.limelight.binding.input.capture.InputCaptureProvider;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

public final class StreamInputCaptureController {
    private final Activity activity;
    private final View streamView;
    private final InputCaptureProvider inputCaptureProvider;
    private final VirtualInputController virtualInput;
    private final Runnable releaseInput;
    private final BooleanSupplier canToggle;
    private boolean grabbedInput = true;
    private boolean cursorVisible = false;
    private final Runnable toggleGrab = this::toggleIfReady;

    public StreamInputCaptureController(Activity activity, View streamView, InputCaptureProvider provider,
                                        VirtualInputController virtualInput, Runnable releaseInput, BooleanSupplier canToggle) {
        this.activity = activity;
        this.streamView = streamView;
        this.inputCaptureProvider = provider;
        this.virtualInput = virtualInput;
        this.releaseInput = releaseInput;
        this.canToggle = canToggle;
    }

    public boolean isCursorVisible() {
        return cursorVisible;
    }

    public boolean grabbedBeforeBackground(boolean menuOpen, boolean beforeMenu) {
        return menuOpen || virtualInput.hasInputSurface() ? beforeMenu : grabbedInput;
    }

    public boolean isGrabbed() {
        return grabbedInput;
    }

    private boolean initialCapturePending;
    private final Runnable initialCapture = this::captureIfReady;

    public void onConnected() {
        initialCapturePending = true;
        scheduleInitialCapture();
    }

    // Wait for the connection spinner to dismiss. Focus or resume can reschedule a missed capture.
    public void scheduleInitialCapture() {
        if (!initialCapturePending || !canToggle.getAsBoolean()) return;
        streamView.removeCallbacks(initialCapture);
        streamView.postDelayed(initialCapture, 500);
    }

    private void captureIfReady() {
        if (initialCapturePending && canToggle.getAsBoolean()) setGrabbed(true);
    }

    public void cancelPendingTasks() {
        streamView.removeCallbacks(initialCapture);
        streamView.removeCallbacks(toggleGrab);
    }

    public void scheduleToggle() {
        initialCapturePending = false;
        cancelPendingTasks();
        streamView.postDelayed(toggleGrab, 250);
    }

    private void toggleIfReady() {
        if (canToggle.getAsBoolean()) setGrabbed(!grabbedInput);
    }

    public void toggleCursor() {
        initialCapturePending = false;
        cancelPendingTasks();
        if (!grabbedInput) {
            inputCaptureProvider.enableCapture();
            grabbedInput = true;
        }
        cursorVisible = !cursorVisible;
        virtualInput.setCaptured(grabbedInput && !cursorVisible);
        if (cursorVisible) {
            inputCaptureProvider.showCursor();
        } else {
            inputCaptureProvider.hideCursor();
        }
    }

    public void setGrabbed(boolean grab) {
        initialCapturePending = false;
        cancelPendingTasks();
        // Grab/ungrab the mouse cursor
        if (grab) {
            inputCaptureProvider.enableCapture();

            // Enabling capture may hide the cursor again, so
            // we will need to show it again.
            if (cursorVisible) {
                inputCaptureProvider.showCursor();
            }
        }
        else {
            releaseInput.run();
            inputCaptureProvider.disableCapture();
        }

        // Grab/ungrab system keyboard shortcuts
        setMetaKeyCaptureState(grab);

        grabbedInput = grab;
        virtualInput.setCaptured(grabbedInput && !cursorVisible);
    }

    private void setMetaKeyCaptureState(boolean enabled) {
        // Android has native keyboard capture support starting in API 36.1
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) {
            WindowManager.LayoutParams windowLayoutParams = activity.getWindow().getAttributes();
            windowLayoutParams.setKeyboardCaptureEnabled(enabled);
            activity.getWindow().setAttributes(windowLayoutParams);
        }
        else {
            // This uses custom APIs present on some Samsung devices to allow capture of
            // meta key events while streaming.
            try {
                Class<?> semWindowManager = Class.forName("com.samsung.android.view.SemWindowManager");
                Method getInstanceMethod = semWindowManager.getMethod("getInstance");
                Object manager = getInstanceMethod.invoke(null);

                if (manager != null) {
                    Class<?>[] parameterTypes = new Class<?>[2];
                    parameterTypes[0] = ComponentName.class;
                    parameterTypes[1] = boolean.class;
                    Method requestMetaKeyEventMethod = semWindowManager.getDeclaredMethod("requestMetaKeyEvent", parameterTypes);
                    requestMetaKeyEventMethod.invoke(manager, activity.getComponentName(), enabled);
                }
                else {
                    LimeLog.warning("SemWindowManager.getInstance() returned null");
                }
            } catch (ClassNotFoundException ignored) {
            } catch (NoSuchMethodException e) {
                e.printStackTrace();
            } catch (InvocationTargetException e) {
                e.printStackTrace();
            } catch (IllegalAccessException e) {
                e.printStackTrace();
            }
        }
    }
}
