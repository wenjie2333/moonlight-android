package com.limelight.binding.video;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import com.limelight.LimeLog;

public final class DolbyVisionDecoder {
    static final String MIME_TYPE = MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION;
    static final int PROFILE = MediaCodecInfo.CodecProfileLevel.DolbyVisionProfileDvheSt;
    static final int FORMAT_PROFILE_81 = 4;
    static final int FORMAT_PROFILE_84 = 5;

    private DolbyVisionDecoder() {}

    public static MediaCodecInfo find() {
        return find(0, 0, 0, false);
    }

    public static MediaCodecInfo find(int width, int height, int fps, boolean hlg) {
        for (MediaCodecInfo decoder : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (decoder.isEncoder() || decoder.isAlias()) {
                continue;
            }
            for (String type : decoder.getSupportedTypes()) {
                if (!MIME_TYPE.equalsIgnoreCase(type)) {
                    continue;
                }
                try {
                    MediaCodecInfo.CodecCapabilities caps = decoder.getCapabilitiesForType(type);
                    if (supportsProfile(caps) && (width == 0 || caps.isFormatSupported(
                            streamFormat(width, height, fps, hlg)))) {
                        return decoder;
                    }
                } catch (RuntimeException e) {
                    LimeLog.warning("Could not query Dolby Vision decoder " + decoder.getName() + ": " + e.getMessage());
                }
            }
        }
        return null;
    }

    private static boolean supportsProfile(MediaCodecInfo.CodecCapabilities caps) {
        for (MediaCodecInfo.CodecProfileLevel profile : caps.profileLevels) {
            if (profile.profile == PROFILE) {
                return true;
            }
        }
        return false;
    }

    static ByteBuffer configurationRecord(boolean hlg) {
        // Use the same Profile 8 configuration record as Moonlight V+.
        // The compatibility ID describes the base layer: 1 for PQ, 4 for HLG.
        return ByteBuffer.wrap(new byte[]{1, 0, 0x10, (byte) 0xf5, (byte) (hlg ? 0x40 : 0x10)});
    }

    static void configureNativeOutput(MediaFormat format, MediaCodecInfo decoder, int width, int height) {
        // Initialize the native Dolby decoder with a PQ output request for either base layer.
        format.setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_ST2084);
        format.setInteger(MediaFormat.KEY_COLOR_TRANSFER_REQUEST, MediaFormat.COLOR_TRANSFER_ST2084);
        format.setInteger(MediaFormat.KEY_ALLOW_FRAME_DROP, 1);
        format.setInteger(MediaFormat.KEY_MAX_WIDTH, width);
        format.setInteger(MediaFormat.KEY_MAX_HEIGHT, height);
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, width * height * 3 / 4);
        format.setInteger("feature-oplus-dolby-vision-color-mode", 1);
        MediaCodecHelper.setDecoderLowLatencyOptions(format, decoder, 0);
        if (decoder.getName().startsWith("c2.qti.") || decoder.getName().startsWith("OMX.qcom.")) {
            format.setInteger("vendor.qti-ext-output-sw-fence-enable.value", 1);
            format.setInteger("vendor.qti-ext-output-fence.enable", 1);
            format.setInteger("vendor.qti-ext-output-fence.fence_type", 1);
            format.setInteger("vendor.qti-ext-dec-info-misr.disable", 1);
            format.setInteger("vendor.qti-ext-dec-instant-decode.enable", 1);
            format.setInteger("vendor.qti-ext-dec-error-correction.conceal", 1);
        }

        // CTA-861.3 defaults used at decoder startup until the stream's own metadata arrives.
        ByteBuffer hdrInfo = ByteBuffer.allocate(25).order(ByteOrder.LITTLE_ENDIAN);
        hdrInfo.put((byte) 0);
        for (int value : new int[]{35400, 14600, 8500, 39850, 6550, 2300, 15635, 16450, 1000, 10, 1000, 400}) {
            hdrInfo.putShort((short) value);
        }
        hdrInfo.flip();
        format.setByteBuffer(MediaFormat.KEY_HDR_STATIC_INFO, hdrInfo);
    }

    static MediaFormat streamFormat(int width, int height, int fps, boolean hlg) {
        MediaFormat format = MediaFormat.createVideoFormat(MIME_TYPE, width, height);
        format.setInteger(MediaFormat.KEY_PROFILE, PROFILE);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        format.setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT2020);
        format.setInteger(MediaFormat.KEY_COLOR_TRANSFER,
                hlg ? MediaFormat.COLOR_TRANSFER_HLG : MediaFormat.COLOR_TRANSFER_ST2084);
        return format;
    }
}
