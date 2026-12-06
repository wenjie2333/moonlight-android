package com.limelight.binding.video;

import android.content.Context;
import android.text.format.Formatter;

import com.limelight.R;

public record PerformanceMetric(int label, String value) {
    public static PerformanceMetric formatted(Context context, int label, int format, Object... values) {
        return new PerformanceMetric(label, context.getString(format, values));
    }

    public static PerformanceMetric bitrate(Context context, int label, double mbps) {
        return mbps >= 1
                ? formatted(context, label, R.string.miuix_perf_mbps, mbps)
                : formatted(context, label, R.string.miuix_perf_kbps, mbps * 1000);
    }

    public static PerformanceMetric bytes(Context context, int label, long bytes) {
        return new PerformanceMetric(label, Formatter.formatShortFileSize(context, bytes));
    }
}
