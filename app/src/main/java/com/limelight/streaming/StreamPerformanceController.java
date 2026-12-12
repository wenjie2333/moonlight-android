package com.limelight.streaming;

import android.app.Activity;
import android.os.BatteryManager;
import android.os.SystemClock;
import android.view.View;
import com.limelight.R;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.binding.video.PerformanceMetric;
import com.limelight.nvstream.NvConnection;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.StreamPerformanceBarOptions;
import com.limelight.ui.StreamPerformanceOverlay;
import java.util.ArrayList;
import java.util.List;

public final class StreamPerformanceController {
    private final Activity activity;
    private final PreferenceConfiguration preferences;
    private final StreamPerformanceOverlay overlay;
    private final MediaCodecDecoderRenderer decoder;
    private StreamPerformanceBarOptions options;

    public StreamPerformanceController(Activity activity, PreferenceConfiguration preferences,
                                       MediaCodecDecoderRenderer decoder) {
        this.activity = activity;
        this.preferences = preferences;
        this.decoder = decoder;
        overlay = activity.findViewById(R.id.performanceOverlay);
        setOptions(StreamPerformanceBarOptions.read(activity));
    }

    StreamPerformanceBarOptions getOptions() {
        return options;
    }

    void setOptions(StreamPerformanceBarOptions options) {
        this.options = options;
        refresh();
    }

    void toggleStatistics() {
        preferences.enablePerfOverlay = !preferences.enablePerfOverlay;
        refresh();
    }

    private void refresh() {
        overlay.configure(preferences.enablePerfOverlay, options);
        decoder.setPerformanceOverlayEnabled(overlay.getVisibility() == View.VISIBLE);
    }

    public void update(List<PerformanceMetric> picture, List<PerformanceMetric> connection,
                       NvConnection conn, boolean usingMobileBitrate, long streamStartedAt) {
        if (overlay.getVisibility() != View.VISIBLE) return;

        int automaticKbps = conn.getActiveAutomaticBitrateKbps();
        int requestedLabel = automaticKbps > 0
                ? R.string.miuix_stream_bitrate_limit_label : R.string.miuix_perf_requested_bitrate;
        int profile = usingMobileBitrate ? R.string.miuix_perf_mobile_profile : R.string.miuix_perf_default_profile;
        List<PerformanceMetric> connectionMetrics = new ArrayList<>();
        connectionMetrics.add(new PerformanceMetric(R.string.miuix_perf_profile, activity.getString(profile)));
        connectionMetrics.add(PerformanceMetric.bitrate(activity, requestedLabel, conn.getRequestedBitrateKbps() / 1000.0));
        if (automaticKbps > 0) {
            connectionMetrics.add(PerformanceMetric.bitrate(activity, R.string.miuix_perf_automatic_bitrate, automaticKbps / 1000.0));
        }
        connectionMetrics.addAll(connection);
        if (streamStartedAt != 0) {
            long seconds = (SystemClock.elapsedRealtime() - streamStartedAt) / 1000;
            connectionMetrics.add(PerformanceMetric.formatted(activity, R.string.miuix_perf_duration, R.string.miuix_perf_duration_value,
                    seconds / 3600, seconds / 60 % 60, seconds % 60));
        }

        float refreshRate = activity.getDisplay().getRefreshRate();
        picture.add(PerformanceMetric.formatted(activity, R.string.miuix_perf_screen_refresh, R.string.miuix_perf_hz, refreshRate));
        BatteryManager battery = activity.getSystemService(BatteryManager.class);
        if (battery != null) {
            int charge = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if (charge >= 0 && charge <= 100) {
                picture.add(PerformanceMetric.formatted(activity, R.string.miuix_perf_battery, R.string.miuix_perf_percent, charge));
            }
        }
        overlay.update(picture, connectionMetrics, false);
    }
}
