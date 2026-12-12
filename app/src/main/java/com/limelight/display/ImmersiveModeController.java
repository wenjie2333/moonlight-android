package com.limelight.display;

import android.app.Activity;
import android.os.Handler;
import android.view.View;
import android.view.WindowManager;

public final class ImmersiveModeController {
    private final Activity activity;
    private final Runnable hideSystemUi = this::applyVisibility;

    public ImmersiveModeController(Activity activity) {
        this.activity = activity;
    }

    public void install(View.OnSystemUiVisibilityChangeListener listener) {
        // Full-screen
        activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        // If we're going to use immersive mode, we want to have
        // the entire screen
        activity.getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);

        activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);

        // Listen for UI visibility events
        activity.getWindow().getDecorView().setOnSystemUiVisibilityChangeListener(listener);
    }

    private void applyVisibility() {
        // In multi-window mode on N+, we need to drop our layout flags or we'll
        // be drawing underneath the system UI.
        if (activity.isInMultiWindowMode()) {
            activity.getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
        else {
            // Use immersive mode
            activity.getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                    View.SYSTEM_UI_FLAG_FULLSCREEN |
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    public void hideSystemUi(int delay) {
        Handler h = activity.getWindow().getDecorView().getHandler();
        if (h != null) {
            h.removeCallbacks(hideSystemUi);
            h.postDelayed(hideSystemUi, delay);
        }
    }

    public void onVisibilityChanged(int visibility) {
        int flags = View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION;
        if ((visibility & flags) != flags) hideSystemUi(2000);
    }

    public void setMultiWindow(boolean multiWindow) {
        if (multiWindow) activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        else activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        hideSystemUi(50);
    }

    public void dispose() {
        View decor = activity.getWindow().getDecorView();
        decor.setOnSystemUiVisibilityChangeListener(null);
        decor.removeCallbacks(hideSystemUi);
    }
}
