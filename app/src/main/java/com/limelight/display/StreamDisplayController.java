package com.limelight.display;

import android.app.Activity;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.view.Display;
import android.view.Surface;
import android.view.WindowManager;
import com.limelight.LimeLog;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.ui.StreamView;

public final class StreamDisplayController {
    private final Activity activity;
    private final PreferenceConfiguration prefConfig;
    private final DisplayModeSelector selector;
    private float desiredRefreshRate;

    public StreamDisplayController(Activity activity, PreferenceConfiguration prefs) {
        this.activity = activity;
        prefConfig = prefs;
        selector = new DisplayModeSelector(prefs);
    }

    public void configureWindow() {
        // Enter landscape unless we're on a square screen
        setPreferredOrientationForCurrentDisplay();

        if (prefConfig.stretchVideo || shouldIgnoreInsetsForResolution(prefConfig.width, prefConfig.height)) {
            // Allow the activity to layout under notches if the fill-screen option
            // was turned on by the user or it's a full-screen native resolution
            activity.getWindow().getAttributes().layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        }
    }

    public void setPreferredOrientationForCurrentDisplay() {
        Display display = activity.getWindowManager().getDefaultDisplay();

        // For semi-square displays, we use more complex logic to determine which orientation to use (if any)
        if (PreferenceConfiguration.isSquarishScreen(display)) {
            int desiredOrientation = Configuration.ORIENTATION_UNDEFINED;

            // OSC doesn't properly support portrait displays, so don't use it in portrait mode by default
            if (prefConfig.onscreenController) {
                desiredOrientation = Configuration.ORIENTATION_LANDSCAPE;
            }

            // For native resolution, we will lock the orientation to the one that matches the specified resolution
            if (prefConfig.isNativeResolution()) {
                if (prefConfig.width > prefConfig.height) {
                    desiredOrientation = Configuration.ORIENTATION_LANDSCAPE;
                }
                else {
                    desiredOrientation = Configuration.ORIENTATION_PORTRAIT;
                }
            }

            if (desiredOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
            }
            else if (desiredOrientation == Configuration.ORIENTATION_PORTRAIT) {
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT);
            }
            else {
                // If we don't have a reason to lock to portrait or landscape, allow any orientation
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_USER);
            }
        }
        else {
            // For regular displays, we always request landscape
            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
        }
    }

    private boolean shouldIgnoreInsetsForResolution(int width, int height) {
        // Never ignore insets for non-native resolutions
        if (!prefConfig.isNativeResolution()) {
            return false;
        }

        Display display = activity.getWindowManager().getDefaultDisplay();
        for (Display.Mode candidate : display.getSupportedModes()) {
            // Ignore insets if this is an exact match for the display resolution
            if ((width == candidate.getPhysicalWidth() && height == candidate.getPhysicalHeight()) ||
                    (height == candidate.getPhysicalWidth() && width == candidate.getPhysicalHeight())) {
                return true;
            }
        }

        return false;
    }

    public float prepareDisplayForRendering(StreamView streamView) {
        Display display = activity.getWindowManager().getDefaultDisplay();
        WindowManager.LayoutParams windowLayoutParams = activity.getWindow().getAttributes();
        Display.Mode bestMode = selector.select(display);
        // Only apply new window layout parameters if we've actually changed the display mode
        if (display.getMode().getModeId() != bestMode.getModeId()) {
            // If we only changed refresh rate and we're on an OS that supports Surface.setFrameRate()
            // use that instead of using preferredDisplayModeId to avoid the possibility of triggering
            // bugs that can cause the system to switch from 4K60 to 4K24 on Chromecast 4K.
            if (display.getMode().getPhysicalWidth() != bestMode.getPhysicalWidth() ||
                    display.getMode().getPhysicalHeight() != bestMode.getPhysicalHeight()) {
                // Apply the display mode change
                windowLayoutParams.preferredDisplayModeId = bestMode.getModeId();
                activity.getWindow().setAttributes(windowLayoutParams);
            }
            else {
                LimeLog.info("Using setFrameRate() instead of preferredDisplayModeId due to matching resolution");
            }
        }
        else {
            LimeLog.info("Current display mode is already the best display mode");
        }

        float displayRefreshRate = bestMode.getRefreshRate();
        if (prefConfig.stretchVideo) {
            // Set the surface to the size of the video
            streamView.getHolder().setFixedSize(prefConfig.width, prefConfig.height);
        }
        else {
            // Set the surface to scale based on the aspect ratio of the stream
            streamView.setDesiredAspectRatio((double)prefConfig.width / (double)prefConfig.height);
        }

        // Set the desired refresh rate that will get passed into setFrameRate() later
        desiredRefreshRate = displayRefreshRate;

        if (activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
                activity.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK)) {
            // TVs may take a few moments to switch refresh rates, and we can probably assume
            // it will be eventually activated.
            // TODO: Improve this
            return displayRefreshRate;
        }
        else {
            // Use the lower of the current refresh rate and the selected refresh rate.
            // The preferred refresh rate may not actually be applied (ex: Battery Saver mode).
            return Math.min(activity.getWindowManager().getDefaultDisplay().getRefreshRate(), displayRefreshRate);
        }
    }

    public void applyFrameRate(Surface surface) {
        float desiredFrameRate;
        // Android will pick the lowest matching refresh rate for a given frame rate value, so we want
        // to report the true FPS value if refresh rate reduction is enabled. We also report the true
        // FPS value if there's no suitable matching refresh rate. In that case, Android could try to
        // select a lower refresh rate that avoids uneven pull-down (ex: 30 Hz for a 60 FPS stream on
        // a display that maxes out at 50 Hz).
        if (selector.mayReduceRefreshRate() || desiredRefreshRate < prefConfig.fps) {
            desiredFrameRate = prefConfig.fps;
        }
        else {
            // Otherwise, we will pretend that our frame rate matches the refresh rate we picked in
            // prepareDisplayForRendering(). This will usually be the highest refresh rate that our
            // frame rate evenly divides into, which ensures the lowest possible display latency.
            desiredFrameRate = desiredRefreshRate;
        }

        // Tell the OS about our frame rate to allow it to adapt the display refresh rate appropriately
        // We want to change frame rate even if it's not seamless, since prepareDisplayForRendering()
        // will not set the display mode on S+ if it only differs by the refresh rate. It depends
        // on us to trigger the frame rate switch here.
        surface.setFrameRate(desiredFrameRate,
                Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                Surface.CHANGE_FRAME_RATE_ALWAYS);
    }
}
