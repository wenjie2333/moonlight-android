package com.limelight.streaming;

import com.limelight.binding.audio.AndroidAudioRenderer;
import com.limelight.display.StreamDisplayController;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.nvstream.NvConnection;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.PreferenceConfiguration.BackgroundStreamBehavior;
import com.limelight.utils.UiHelper;
import android.os.Build;
import android.view.Surface;
import android.view.SurfaceHolder;
import com.limelight.Game;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

public final class StreamSession implements SurfaceHolder.Callback {
    private final Game activity;
    private final BackgroundStreamController background;
    private final StreamNetworkMonitor network;
    private final BooleanSupplier replacing;
    private final BooleanSupplier allowStart;
    private final BooleanSupplier keepConnected;
    private final Consumer<Boolean> surfaceLost;
    private StreamDisplayController streamDisplay;
    private MediaCodecDecoderRenderer decoderRenderer;
    private AndroidAudioRenderer audioRenderer;
    private NvConnection conn;
    private PreferenceConfiguration prefConfig;
    private boolean connected = false;
    private boolean surfaceCreated = false;
    private boolean attemptedConnection = false;
    private boolean streamStopped;

    public StreamSession(Game activity, BackgroundStreamController background, StreamNetworkMonitor network,
                         BooleanSupplier replacing, BooleanSupplier allowStart, BooleanSupplier keepConnected,
                         Consumer<Boolean> surfaceLost) {
        this.activity = activity;
        this.background = background;
        this.network = network;
        this.replacing = replacing;
        this.allowStart = allowStart;
        this.keepConnected = keepConnected;
        this.surfaceLost = surfaceLost;
    }

    public void attach(SurfaceHolder holder, StreamDisplayController streamDisplay, NvConnection conn,
                       MediaCodecDecoderRenderer decoderRenderer, PreferenceConfiguration prefConfig) {
        this.streamDisplay = streamDisplay;
        this.conn = conn;
        this.decoderRenderer = decoderRenderer;
        this.prefConfig = prefConfig;
        holder.addCallback(this);
    }

    public boolean isConnected() {
        return connected;
    }

    public boolean isConnecting() {
        return attemptedConnection && !connected && !streamStopped;
    }

    public boolean isStopped() {
        return streamStopped;
    }

    public void onConnected() {
        connected = true;
    }

    public void resume(Consumer<Boolean> restoreInput) {
        background.resume(connected, surfaceCreated, audioRenderer, decoderRenderer, restoreInput);
    }

    public void enterBackground(boolean restoreInput) {
        background.enter(restoreInput, prefConfig.backgroundStreamBehavior, audioRenderer, decoderRenderer);
    }

    public void stop(Runnable releaseInput, Runnable stopController) {
        if (!attemptedConnection || streamStopped) return;
        streamStopped = true;
        background.stopService();
        network.stopWatching();
        releaseInput.run();
        connected = false;
        conn.stop();
        stopController.run();
        network.releaseWifiLocks();
        UiHelper.notifyStreamEnded(activity);
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (!surfaceCreated) {
            throw new IllegalStateException("Surface changed before creation!");
        }

        if (streamStopped || replacing.getAsBoolean() || !allowStart.getAsBoolean()) {
            return;
        }
        if (!attemptedConnection) {
            attemptedConnection = true;

            // Update GameManager state to indicate we're "loading" while connecting
            UiHelper.notifyStreamConnecting(activity);

            decoderRenderer.setRenderTarget(holder.getSurface());
            audioRenderer = new AndroidAudioRenderer(activity, prefConfig.enableAudioFx, prefConfig.audioSettings,
                    activity.useSafeAudio(), activity::recoverAudio, activity::displayTransientMessage);
            conn.start(audioRenderer, decoderRenderer, activity);
        } else if (keepConnected.getAsBoolean()) {
            if (decoderRenderer.switchRenderTarget(holder.getSurface())) {
                decoderRenderer.setVideoOutputHidden(background.isInBackground());
            } else {
                surfaceLost.accept(false);
            }
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        surfaceCreated = true;
        streamDisplay.applyFrameRate(holder.getSurface());

        // Disable producer throttling on the underlying surface for reduced latency
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            holder.getSurface().setProducerThrottlingEnabled(false);
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        if (!surfaceCreated) {
            throw new IllegalStateException("Surface destroyed before creation!");
        }
        surfaceCreated = false;
        if (streamStopped || replacing.getAsBoolean()) {
            return;
        }

        if (attemptedConnection) {
            if (keepConnected.getAsBoolean()) {
                decoderRenderer.setVideoOutputHidden(true);
                if (decoderRenderer.switchRenderTarget(null)) {
                    return;
                }
            }
            // Let the decoder know immediately that the surface is gone
            decoderRenderer.prepareForStop();
            // The surface may disappear without onStop when the task is reopened quickly.
            surfaceLost.accept(prefConfig.backgroundStreamBehavior == BackgroundStreamBehavior.DISCONNECT);
        }
    }
}
