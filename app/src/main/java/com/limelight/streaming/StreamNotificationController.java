package com.limelight.streaming;

import android.app.Activity;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import com.limelight.R;
import com.limelight.nvstream.jni.MoonBridge;

public final class StreamNotificationController {
    private final Activity activity;
    private final TextView overlay;
    private final StreamSession session;
    private final boolean disableWarnings;

    public StreamNotificationController(Activity activity, StreamSession session, boolean disableWarnings) {
        this.activity = activity;
        this.session = session;
        this.disableWarnings = disableWarnings;
        overlay = activity.findViewById(R.id.notificationOverlay);
    }

    private boolean active() {
        return !session.isStopped() && !activity.isFinishing() && !activity.isDestroyed();
    }

    public void updateStatus(int status, int bitrateKbps) {
        if (disableWarnings) return;
        activity.runOnUiThread(() -> {
            if (!active()) return;
            if (status == MoonBridge.CONN_STATUS_POOR) {
                overlay.setText(bitrateKbps > 5000 ? R.string.slow_connection_msg : R.string.poor_connection_msg);
                overlay.setVisibility(View.VISIBLE);
            } else if (status == MoonBridge.CONN_STATUS_OKAY) {
                overlay.setVisibility(View.GONE);
            }
        });
    }

    public void show(String message, boolean transientWarning) {
        if (transientWarning && disableWarnings) return;
        activity.runOnUiThread(() -> {
            if (active()) Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        });
    }
}
