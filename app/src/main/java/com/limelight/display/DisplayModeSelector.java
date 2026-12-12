package com.limelight.display;

import android.view.Display;
import com.limelight.LimeLog;
import com.limelight.preferences.PreferenceConfiguration;

final class DisplayModeSelector {
    private final PreferenceConfiguration prefConfig;

    DisplayModeSelector(PreferenceConfiguration prefConfig) {
        this.prefConfig = prefConfig;
    }

    private boolean isRefreshRateEqualMatch(float refreshRate) {
        return refreshRate >= prefConfig.fps &&
                refreshRate <= prefConfig.fps + 3;
    }

    private boolean isRefreshRateGoodMatch(float refreshRate) {
        return refreshRate >= prefConfig.fps &&
                Math.round(refreshRate) % prefConfig.fps <= 3;
    }

    boolean mayReduceRefreshRate() {
        return prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_CAP_FPS ||
                prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_MAX_SMOOTHNESS ||
                (prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_BALANCED && prefConfig.reduceRefreshRate);
    }

    Display.Mode select(Display display) {
        Display.Mode bestMode = display.getMode();
        boolean isNativeResolutionStream = prefConfig.isNativeResolution();
        boolean refreshRateIsGood = isRefreshRateGoodMatch(bestMode.getRefreshRate());
        boolean refreshRateIsEqual = isRefreshRateEqualMatch(bestMode.getRefreshRate());

        LimeLog.info("Current display mode: "+bestMode.getPhysicalWidth()+"x"+
                bestMode.getPhysicalHeight()+"x"+bestMode.getRefreshRate());

        for (Display.Mode candidate : display.getSupportedModes()) {
            boolean refreshRateReduced = candidate.getRefreshRate() < bestMode.getRefreshRate();
            boolean resolutionReduced = candidate.getPhysicalWidth() < bestMode.getPhysicalWidth() ||
                    candidate.getPhysicalHeight() < bestMode.getPhysicalHeight();
            boolean resolutionFitsStream = candidate.getPhysicalWidth() >= prefConfig.width &&
                    candidate.getPhysicalHeight() >= prefConfig.height;

            LimeLog.info("Examining display mode: "+candidate.getPhysicalWidth()+"x"+
                    candidate.getPhysicalHeight()+"x"+candidate.getRefreshRate());

            if (candidate.getPhysicalWidth() > 4096 && prefConfig.width <= 4096) {
                // Avoid resolutions options above 4K to be safe
                continue;
            }

            // On non-4K streams, we force the resolution to never change unless it's above
            // 60 FPS, which may require a resolution reduction due to HDMI bandwidth limitations,
            // or it's a native resolution stream.
            if (prefConfig.width < 3840 && prefConfig.fps <= 60 && !isNativeResolutionStream) {
                if (display.getMode().getPhysicalWidth() != candidate.getPhysicalWidth() ||
                        display.getMode().getPhysicalHeight() != candidate.getPhysicalHeight()) {
                    continue;
                }
            }

            // Make sure the resolution doesn't regress unless if it's over 60 FPS
            // where we may need to reduce resolution to achieve the desired refresh rate.
            if (resolutionReduced && !(prefConfig.fps > 60 && resolutionFitsStream)) {
                continue;
            }

            if (mayReduceRefreshRate() && refreshRateIsEqual && !isRefreshRateEqualMatch(candidate.getRefreshRate())) {
                // If we had an equal refresh rate and this one is not, skip it. In min latency
                // mode, we want to always prefer the highest frame rate even though it may cause
                // microstuttering.
                continue;
            }
            else if (refreshRateIsGood) {
                // We've already got a good match, so if this one isn't also good, it's not
                // worth considering at all.
                if (!isRefreshRateGoodMatch(candidate.getRefreshRate())) {
                    continue;
                }

                if (mayReduceRefreshRate()) {
                    // User asked for the lowest possible refresh rate, so don't raise it if we
                    // have a good match already
                    if (candidate.getRefreshRate() > bestMode.getRefreshRate()) {
                        continue;
                    }
                }
                else {
                    // User asked for the highest possible refresh rate, so don't reduce it if we
                    // have a good match already
                    if (refreshRateReduced) {
                        continue;
                    }
                }
            }
            else if (!isRefreshRateGoodMatch(candidate.getRefreshRate())) {
                // We didn't have a good match and this match isn't good either, so just don't
                // reduce the refresh rate.
                if (refreshRateReduced) {
                    continue;
                }
            } else {
                // We didn't have a good match and this match is good. Prefer this refresh rate
                // even if it reduces the refresh rate. Lowering the refresh rate can be beneficial
                // when streaming a 60 FPS stream on a 90 Hz device. We want to select 60 Hz to
                // match the frame rate even if the active display mode is 90 Hz.
            }

            bestMode = candidate;
            refreshRateIsGood = isRefreshRateGoodMatch(candidate.getRefreshRate());
            refreshRateIsEqual = isRefreshRateEqualMatch(candidate.getRefreshRate());
        }

        LimeLog.info("Best display mode: "+bestMode.getPhysicalWidth()+"x"+
                bestMode.getPhysicalHeight()+"x"+bestMode.getRefreshRate());
        return bestMode;
    }
}
