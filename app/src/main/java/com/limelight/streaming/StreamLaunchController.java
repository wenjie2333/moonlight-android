package com.limelight.streaming;

import android.app.Activity;
import android.widget.Toast;
import com.limelight.R;
import com.limelight.binding.video.CrashListener;
import com.limelight.binding.video.DolbyVisionDecoder;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.binding.video.MediaCodecHelper;
import com.limelight.binding.video.PerfOverlayListener;
import com.limelight.preferences.GlPreferences;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.StreamHdrMode;

public final class StreamLaunchController {
    private final MediaCodecDecoderRenderer decoderRenderer;
    private final StreamConfigFactory configFactory;

    public StreamLaunchController(Activity activity, PreferenceConfiguration prefConfig, PerfOverlayListener listener,
                                  CrashListener crashListener, int crashCount, boolean metered) {
        // Initialize the MediaCodec helper before creating the decoder
        GlPreferences glPrefs = GlPreferences.readPreferences(activity);
        MediaCodecHelper.initialize(activity, glPrefs.glRenderer);

        // Check if the user has enabled HDR
        StreamHdrMode requestedHdrMode = prefConfig.hdrMode;
        boolean willStreamHdr = requestedHdrMode != StreamHdrMode.SDR && requestedHdrMode.isSupportedOn(activity.getDisplay());
        if (requestedHdrMode != StreamHdrMode.SDR && !willStreamHdr) {
            Toast.makeText(activity, R.string.miuix_stream_hdr_unavailable, Toast.LENGTH_LONG).show();
        }

        decoderRenderer = new MediaCodecDecoderRenderer(activity, prefConfig, crashListener, crashCount,
                metered, willStreamHdr, glPrefs.glRenderer, listener);

        // Don't stream HDR if the decoder can't support it
        if (willStreamHdr && requestedHdrMode.isDolbyVision() &&
                (prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_H264 ||
                 prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_AV1 ||
                 !decoderRenderer.isHevcSupported() ||
                 DolbyVisionDecoder.find(prefConfig.width, prefConfig.height, prefConfig.fps, requestedHdrMode.getHlgBase()) == null)) {
            Toast.makeText(activity, R.string.miuix_dolby_vision_decoder_unavailable, Toast.LENGTH_LONG).show();
            requestedHdrMode = requestedHdrMode.getHlgBase() ? StreamHdrMode.HLG : StreamHdrMode.HDR10;
            willStreamHdr = requestedHdrMode.isSupportedOn(activity.getDisplay());
        }
        boolean hevcHdr = willStreamHdr && (requestedHdrMode.isDolbyVision() || decoderRenderer.supportsHevcHdr(requestedHdrMode));
        boolean av1Hdr = willStreamHdr && !requestedHdrMode.isDolbyVision() && decoderRenderer.supportsAv1Hdr(requestedHdrMode);
        if (willStreamHdr && !hevcHdr && !av1Hdr) {
            willStreamHdr = false;
            Toast.makeText(activity, R.string.miuix_stream_hdr_unavailable, Toast.LENGTH_LONG).show();
        }

        // Display a message to the user if HEVC was forced on but we still didn't find a decoder
        if (prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_HEVC && !decoderRenderer.isHevcSupported()) {
            Toast.makeText(activity, "No HEVC decoder found", Toast.LENGTH_LONG).show();
        }

        // Display a message to the user if AV1 was forced on but we still didn't find a decoder
        if (prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_AV1 && !decoderRenderer.isAv1Supported()) {
            Toast.makeText(activity, "No AV1 decoder found", Toast.LENGTH_LONG).show();
        }

        configFactory = new StreamConfigFactory(activity, prefConfig, decoderRenderer,
                willStreamHdr ? requestedHdrMode : StreamHdrMode.SDR, hevcHdr, av1Hdr);
    }

    public MediaCodecDecoderRenderer decoder() { return decoderRenderer; }
    public StreamConfigFactory configFactory() { return configFactory; }
}
