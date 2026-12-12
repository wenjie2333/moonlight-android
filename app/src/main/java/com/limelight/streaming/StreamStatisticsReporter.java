package com.limelight.streaming;

import android.content.Context;
import android.widget.Toast;
import com.limelight.R;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.nvstream.jni.MoonBridge;

public final class StreamStatisticsReporter {
    private StreamStatisticsReporter() {}

    public static void showLatency(Context context, MediaCodecDecoderRenderer decoder, int videoFormat) {
        int total = decoder.getAverageEndToEndLatency();
        int hardware = decoder.getAverageDecoderLatency();
        String message;
        if (total > 0) {
            message = context.getString(R.string.conn_client_latency) + " " + total + " ms";
            if (hardware > 0) {
                message += " (" + context.getString(R.string.conn_client_latency_hw) + " " + hardware + " ms)";
            }
        } else if (hardware > 0) {
            message = context.getString(R.string.conn_hardware_latency) + " " + hardware + " ms";
        } else {
            return;
        }
        Toast.makeText(context, message + " [" + codecLabel(videoFormat) + "]", Toast.LENGTH_LONG).show();
    }

    static String codecLabel(int format) {
        String codec;
        if ((format & MoonBridge.VIDEO_FORMAT_MASK_H264) != 0) codec = "H.264";
        else if ((format & MoonBridge.VIDEO_FORMAT_MASK_H265) != 0) codec = "HEVC";
        else if ((format & MoonBridge.VIDEO_FORMAT_MASK_AV1) != 0) codec = "AV1";
        else codec = "UNKNOWN";
        return (format & MoonBridge.VIDEO_FORMAT_MASK_10BIT) != 0 ? codec + " HDR" : codec;
    }
}
