package com.limelight.binding.audio;

import android.content.Context;
import android.content.Intent;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.audiofx.AudioEffect;
import android.media.AudioRouting;
import android.media.AudioDeviceInfo;
import android.os.Handler;

import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.nvstream.av.audio.AudioRenderer;
import com.limelight.nvstream.jni.MoonBridge;

import java.util.function.Consumer;

public class AndroidAudioRenderer implements AudioRenderer {

    private final Context context;
    private final boolean enableAudioFx;
    private final AudioSettings settings;
    private final Consumer<String> notify;
    public static final int OUTPUT_UNAVAILABLE = -41012;
    private final boolean safeMode;
    private final Runnable fallback;
    private final AudioRecovery recovery = new AudioRecovery();
    private boolean spatial;
    private MoonBridge.AudioConfiguration layout;
    private AudioCodec activeCodec;
    private int frameSamples;
    private volatile boolean stopped;
    private volatile boolean routeChanged;
    private AudioTrack monitored;
    private int deviceId;
    private final AudioRouting.OnRoutingChangedListener routing = this::routeChanged;

    private AudioTrack track;
    private PassthroughOutput passthrough;
    private int requestedChannels;
    private boolean muted;

    public AndroidAudioRenderer(Context context, boolean enableAudioFx, AudioSettings settings,
                                boolean safeMode, Runnable fallback, Consumer<String> notify) {
        this.context = context;
        this.enableAudioFx = enableAudioFx;
        this.settings = settings != null ? settings : new AudioSettings();
        this.notify = notify;
        this.safeMode = safeMode;
        this.fallback = fallback;
    }

    @Override
    public AudioPlan prepare(MoonBridge.AudioConfiguration requested, boolean foundation) {
        requestedChannels = requested.channelCount;
        return safeMode ? new AudioPlan(2, AudioCodec.OPUS) :
                AudioOutput.prepare(context, settings, requestedChannels, foundation);
    }

    private AudioTrack createAudioTrack(int channelConfig, int sampleRate, int bufferSize, boolean lowLatency) {
        AudioFormat format = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(channelConfig)
                .build();

        AudioTrack.Builder trackBuilder = new AudioTrack.Builder()
                .setAudioFormat(format)
                .setAudioAttributes(AudioOutput.attributes(false, spatial))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(bufferSize);

        // Use PERFORMANCE_MODE_LOW_LATENCY on O and later
        if (lowLatency) {
            trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY);
        }

        return trackBuilder.build();
    }

    @Override
    public int setup(MoonBridge.AudioConfiguration audioConfiguration, int sampleRate, int samplesPerFrame, int codecId) {
        int result = open(audioConfiguration, sampleRate, samplesPerFrame, codecId, true);
        if (result != 0 && !safeMode && (codecId != AudioCodec.OPUS.getId() || audioConfiguration.channelCount > 2)) {
            return OUTPUT_UNAVAILABLE;
        }
        return result;
    }

    private int open(MoonBridge.AudioConfiguration audioConfiguration, int sampleRate,
                     int samplesPerFrame, int codecId, boolean initial) {
        final int channels = audioConfiguration.channelCount;
        int channelConfig = AudioOutput.mask(channels);
        if (channelConfig == 0 || sampleRate != 48000) return -1;
        AudioCodec codec = null;
        for (AudioCodec candidate : AudioCodec.values()) {
            if (candidate.getId() == codecId) codec = candidate;
        }
        if (codec == null) return -1;
        LimeLog.info("Negotiated audio: " + codec + ", channels=" + channels + ", samples=" + samplesPerFrame);
        layout = audioConfiguration;
        activeCodec = codec;
        frameSamples = samplesPerFrame;
        if (initial && (safeMode || (requestedChannels != 0 && channels != requestedChannels) ||
                (settings.getWantsPassthrough() && codec == AudioCodec.OPUS))) {
            int layout = channels == 12 ? R.string.audioconf_714surround :
                    channels == 8 ? R.string.audioconf_71surround :
                    channels == 6 ? R.string.audioconf_51surround : R.string.audioconf_stereo;
            notify.accept(context.getString(R.string.audio_fallback, codec.getLabel(), context.getString(layout)));
        }
        if (codec != AudioCodec.OPUS) {
            if (samplesPerFrame != (codec == AudioCodec.PCM ? 240 : 1536)) return -1;
            synchronized (this) {
                try {
                    passthrough = new PassthroughOutput(codec, channels, settings);
                    passthrough.setMuted(muted);
                    return 0;
                } catch (RuntimeException e) {
                    LimeLog.warning("Unable to start " + codec + " output: " + e.getMessage());
                    cleanup();
                    return -2;
                }
            }
        }
        spatial = !safeMode && settings.getSpatial() && AudioOutput.spatialAvailable(context, channels);
        if (!safeMode && settings.getSpatial() && !spatial && initial) {
            notify.accept(context.getString(R.string.audio_spatial_unavailable));
        }
        int bytesPerFrame = channels * samplesPerFrame * 2;

        // We're not supposed to request less than the minimum
        // buffer size for our buffer, but it appears that we can
        // do this on many devices and it lowers audio latency.
        // We'll try the small buffer size first and if it fails,
        // use the recommended larger buffer size.

        for (int i = 0; i < 4; i++) {
            boolean lowLatency;
            int bufferSize;

            // We will try:
            // 1) Small buffer, low latency mode
            // 2) Large buffer, low latency mode
            // 3) Small buffer, standard mode
            // 4) Large buffer, standard mode

            switch (i) {
                case 0:
                case 1:
                    lowLatency = true;
                    break;
                case 2:
                case 3:
                    lowLatency = false;
                    break;
                default:
                    // Unreachable
                    throw new IllegalStateException();
            }

            switch (i) {
                case 0:
                case 2:
                    bufferSize = bytesPerFrame * 2;
                    break;

                case 1:
                case 3:
                    // Try the larger buffer size
                    bufferSize = Math.max(AudioTrack.getMinBufferSize(sampleRate,
                            channelConfig,
                            AudioFormat.ENCODING_PCM_16BIT),
                            bytesPerFrame * 2);

                    // Round to next frame
                    bufferSize = (((bufferSize + (bytesPerFrame - 1)) / bytesPerFrame) * bytesPerFrame);
                    break;
                default:
                    // Unreachable
                    throw new IllegalStateException();
            }

            // Skip low latency options if hardware sample rate doesn't match the content
            if (AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC) != sampleRate && lowLatency) {
                continue;
            }

            // Skip low latency options when using audio effects, since low latency mode
            // precludes the use of the audio effect pipeline (as of Android 13).
            if ((enableAudioFx || spatial) && lowLatency) {
                continue;
            }

            try {
                synchronized (this) {
                    track = createAudioTrack(channelConfig, sampleRate, bufferSize, lowLatency);
                    track.setVolume(muted ? 0f : 1f);
                    track.play();
                }

                // Successfully created working AudioTrack. We're done here.
                LimeLog.info("Audio track configuration: "+bufferSize+" "+lowLatency);
                break;
            } catch (Exception e) {
                // Try to release the AudioTrack if we got far enough
                e.printStackTrace();
                try {
                    synchronized (this) {
                        if (track != null) {
                            track.release();
                            track = null;
                        }
                    }
                } catch (Exception ignored) {}
            }
        }

        if (track == null) {
            // Couldn't create any audio track for playback
            return -2;
        }

        return 0;
    }

    private synchronized void routeChanged(AudioRouting source) {
        if (source != monitored || stopped) return;
        AudioDeviceInfo device = source.getRoutedDevice();
        if (muted && device == null) return;
        int next = device == null ? 0 : device.getId();
        if (deviceId != 0 && deviceId != next) routeChanged = true;
        deviceId = next;
    }

    // Rebuild only between decoder writes. The UI thread never releases a track in use.
    private synchronized void rebuild() {
        if (stopped) return;
        routeChanged = false;
        if (activeCodec != AudioCodec.OPUS) {
            AudioPlan plan = AudioOutput.prepare(context, settings, layout.channelCount, true);
            if (plan.getCodec() != activeCodec || plan.getChannels() != layout.channelCount) {
                requestFallback();
                return;
            }
        } else if (!AudioOutput.supportsLayout(context, layout.channelCount, settings.getSpatial())) {
            requestFallback();
            return;
        }
        stop();
        cleanup();
        if (open(layout, 48000, frameSamples, activeCodec.getId(), false) == 0) start();
        else requestFallback();
    }

    private void requestFallback() {
        stopped = true;
        fallback.run();
    }

    private void handleWrite(WriteResult result) {
        switch (recovery.record(result)) {
            case REBUILD: rebuild(); break;
            case FALLBACK: requestFallback(); break;
            default: break;
        }
    }

    @Override
    public void playEncodedAudio(byte[] audioData, int length) {
        if (routeChanged) rebuild();
        if (!stopped && passthrough != null && MoonBridge.getPendingAudioDuration() < 40)
            handleWrite(passthrough.play(audioData, length));
    }

    @Override
    public void playDecodedAudio(short[] audioData) {
        if (routeChanged) rebuild();
        if (stopped) return;
        // Only queue up to 40 ms of pending audio data in addition to what AudioTrack is buffering for us.
        if (MoonBridge.getPendingAudioDuration() < 40) {
            // This will block until the write is completed. That can cause a backlog
            // of pending audio data, so we do the above check to be able to bound
            // latency at 40 ms in that situation.
            int offset = 0;
            try {
                while (!stopped && offset < audioData.length) {
                    int count = track.write(audioData, offset, audioData.length - offset);
                    if (count <= 0) {
                        handleWrite(count == AudioTrack.ERROR_DEAD_OBJECT ? WriteResult.DEAD : WriteResult.FAILED);
                        return;
                    }
                    offset += count;
                }
            } catch (IllegalStateException e) {
                handleWrite(WriteResult.FAILED);
                return;
            }
            handleWrite(WriteResult.OK);
        }
        else {
            LimeLog.info("Too much pending audio data: " + MoonBridge.getPendingAudioDuration() +" ms");
        }
    }

    @Override
    public synchronized void start() {
        stopped = false;
        monitored = track != null ? track : passthrough.getTrack();
        monitored.addOnRoutingChangedListener(routing, new Handler(context.getMainLooper()));
        AudioDeviceInfo device = monitored.getRoutedDevice();
        deviceId = device == null ? 0 : device.getId();
        if (enableAudioFx && track != null) {
            // Open an audio effect control session to allow equalizers to apply audio effects
            Intent i = new Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
            i.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, track.getAudioSessionId());
            i.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.getPackageName());
            i.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_GAME);
            context.sendBroadcast(i);
        }
    }

    @Override
    public synchronized void stop() {
        stopped = true;
        if (monitored != null) {
            monitored.removeOnRoutingChangedListener(routing);
            monitored = null;
        }
        if (passthrough != null) {
            try {
                passthrough.setMuted(true);
            } catch (IllegalStateException e) {
                LimeLog.warning("Direct output already disconnected: " + e.getMessage());
            }
        }
        if (enableAudioFx && track != null) {
            // Close our audio effect control session when we're stopping
            Intent i = new Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
            i.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, track.getAudioSessionId());
            i.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.getPackageName());
            context.sendBroadcast(i);
        }
    }

    @Override
    public synchronized void cleanup() {
        if (monitored != null) stop();
        if (passthrough != null) {
            passthrough.release();
            passthrough = null;
        }
        if (track == null) return;
        // Immediately drop all pending data
        try {
            track.pause();
            track.flush();
        } catch (IllegalStateException e) {
            LimeLog.warning("PCM output already disconnected: " + e.getMessage());
        } finally {
            track.release();
            track = null;
        }
    }

    public synchronized void setMuted(boolean muted) {
        this.muted = muted;
        if (passthrough != null && !stopped) {
            try {
                passthrough.setMuted(muted);
            } catch (IllegalStateException e) {
                routeChanged = true;
            }
        }
        if (track != null) {
            track.setVolume(muted ? 0f : 1f);
        }
    }
}
