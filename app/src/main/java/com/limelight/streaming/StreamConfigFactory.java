package com.limelight.streaming;

import android.content.Context;
import android.view.Display;
import com.limelight.LimeLog;
import com.limelight.binding.input.ControllerHandler;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.nvstream.StreamConfiguration;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.preferences.HdrLuminance;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.StreamDisplaySettings;
import com.limelight.preferences.StreamHdrMode;

public final class StreamConfigFactory {
    private final PreferenceConfiguration prefConfig;
    private final MediaCodecDecoderRenderer decoderRenderer;
    private final Display display;
    private final StreamHdrMode hdrMode;
    private final int supportedVideoFormats;
    private final int gamepadMask;

    public StreamConfigFactory(Context context, PreferenceConfiguration prefConfig,
                               MediaCodecDecoderRenderer decoderRenderer, StreamHdrMode hdrMode,
                               boolean hevcHdr, boolean av1Hdr) {
        this.prefConfig = prefConfig;
        this.decoderRenderer = decoderRenderer;
        this.display = context.getDisplay();
        this.hdrMode = hdrMode;
        supportedVideoFormats = selectVideoFormats(decoderRenderer.isHevcSupported(), decoderRenderer.isAv1Supported(),
                hdrMode != StreamHdrMode.SDR, hevcHdr, av1Hdr);
        gamepadMask = attachedGamepads(context);
    }

    static int selectVideoFormats(boolean hevcSupported, boolean av1Supported,
                                  boolean willStreamHdr, boolean hevcHdr, boolean av1Hdr) {
        // H.264 is always supported
        int supportedVideoFormats = MoonBridge.VIDEO_FORMAT_H264;
        if (hevcSupported && (!willStreamHdr || hevcHdr || !av1Hdr)) {
            supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_H265;
            if (hevcHdr) {
                supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_H265_MAIN10;
            }
        }
        if (av1Supported && (!willStreamHdr || av1Hdr || !hevcHdr)) {
            supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_AV1_MAIN8;
            if (av1Hdr) {
                supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_AV1_MAIN10;
            }
        }
        return supportedVideoFormats;
    }

    private int attachedGamepads(Context context) {
        int gamepadMask = ControllerHandler.getAttachedControllerMask(context);
        if (!prefConfig.multiController) {
            // Always set gamepad 1 present for when multi-controller is
            // disabled for games that don't properly support detection
            // of gamepads removed and replugged at runtime.
            gamepadMask = 1;
        }
        if (prefConfig.onscreenController) {
            // If we're using OSC, always set at least gamepad 1.
            gamepadMask |= 1;
        }
        return gamepadMask;
    }

    static int selectFrameRate(PreferenceConfiguration prefConfig, float displayRefreshRate) {
        // If the user requested frame pacing using a capped FPS, we will need to change our
        // desired FPS setting here in accordance with the active display refresh rate.
        int roundedRefreshRate = Math.round(displayRefreshRate);
        int chosenFrameRate = prefConfig.fps;
        if (prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_CAP_FPS) {
            if (prefConfig.fps >= roundedRefreshRate) {
                if (prefConfig.fps > roundedRefreshRate + 3) {
                    // Use frame drops when rendering above the screen frame rate
                    prefConfig.framePacing = PreferenceConfiguration.FRAME_PACING_BALANCED;
                    LimeLog.info("Using drop mode for FPS > Hz");
                } else if (roundedRefreshRate <= 49) {
                    // Let's avoid clearly bogus refresh rates and fall back to legacy rendering
                    prefConfig.framePacing = PreferenceConfiguration.FRAME_PACING_BALANCED;
                    LimeLog.info("Bogus refresh rate: " + roundedRefreshRate);
                }
                else {
                    chosenFrameRate = roundedRefreshRate - 1;
                    LimeLog.info("Adjusting FPS target for screen to " + chosenFrameRate);
                }
            }
        }
        return chosenFrameRate;
    }

    static int selectBitrate(PreferenceConfiguration config, boolean mobile, StreamDisplaySettings override) {
        if (override != null) return override.getBitrateKbps();
        return mobile ? config.mobileBitrate : config.bitrate;
    }

    public StreamConfiguration create(NvApp app, float displayRefreshRate, boolean usingMobileBitrate,
                                      StreamDisplaySettings displayOverride) {
        int chosenFrameRate = selectFrameRate(prefConfig, displayRefreshRate);
        return new StreamConfiguration.Builder()
                .setResolution(prefConfig.width, prefConfig.height)
                .setLaunchRefreshRate(prefConfig.fps)
                .setRefreshRate(chosenFrameRate)
                .setApp(app)
                .setBitrate(selectBitrate(prefConfig, usingMobileBitrate, displayOverride))
                .setAdaptiveBitrate(prefConfig.adaptiveBitrate)
                .setHdr(hdrMode,
                        prefConfig.hdrLuminance != null
                                ? prefConfig.hdrLuminance : HdrLuminance.fromDisplay(display))
                .setEnableSops(prefConfig.enableSops)
                .enableLocalAudioPlayback(prefConfig.playHostAudio)
                .setMaxPacketSize(1392)
                .setRemoteConfiguration(StreamConfiguration.STREAM_CFG_AUTO) // NvConnection will perform LAN and VPN detection
                .setSupportedVideoFormats(supportedVideoFormats)
                .setAttachedGamepadMask(gamepadMask)
                .setClientRefreshRateX100((int)(displayRefreshRate * 100))
                .setAudioConfiguration(prefConfig.audioConfiguration)
                .setColorSpace(decoderRenderer.getPreferredColorSpace())
                .setColorRange(decoderRenderer.getPreferredColorRange())
                .setPersistGamepadsAfterDisconnect(!prefConfig.multiController)
                .build();
    }
}
