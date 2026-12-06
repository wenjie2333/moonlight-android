package com.limelight.binding.video;

import java.util.List;

public interface PerfOverlayListener {
    void onPerfUpdate(List<PerformanceMetric> picture, List<PerformanceMetric> connection);
}
