package com.limelight.streaming;

import com.limelight.binding.audio.AndroidAudioRenderer;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.preferences.PreferenceConfiguration.BackgroundStreamBehavior;
import android.content.Context;
import android.content.Intent;
import com.limelight.LimeLog;
import com.limelight.StreamNotificationService;
import java.util.function.Consumer;

public final class BackgroundStreamController {
    private final Context context;
    private boolean streamInBackground;
    private boolean restoreInputAfterBackground;
    private boolean backgroundServiceStarted;

    public BackgroundStreamController(Context context) {
        this.context = context;
    }

    public boolean isInBackground() {
        return streamInBackground;
    }

    public void enter(boolean restoreInput, BackgroundStreamBehavior behavior, AndroidAudioRenderer audioRenderer,
                      MediaCodecDecoderRenderer decoderRenderer) {
        restoreInputAfterBackground = restoreInput;
        streamInBackground = true;
        decoderRenderer.setVideoOutputHidden(true);
        decoderRenderer.notifyVideoBackground();
        audioRenderer.setMuted(behavior != BackgroundStreamBehavior.KEEP_AUDIO);
    }

    public void resume(boolean connected, boolean surfaceCreated, AndroidAudioRenderer audioRenderer,
                       MediaCodecDecoderRenderer decoderRenderer, Consumer<Boolean> restoreInput) {
        if (!streamInBackground) return;
        streamInBackground = false;
        if (!connected) return;
        audioRenderer.setMuted(false);
        decoderRenderer.setVideoOutputHidden(!surfaceCreated);
        decoderRenderer.notifyVideoForeground();
        restoreInput.accept(restoreInputAfterBackground);
    }

    public void startService() {
        try {
            context.startService(new Intent(context, StreamNotificationService.class));
            backgroundServiceStarted = true;
        } catch (IllegalStateException | SecurityException e) {
            LimeLog.warning("Could not start the background stream service: " + e);
        }
    }

    public void stopService() {
        if (backgroundServiceStarted) {
            context.stopService(new Intent(context, StreamNotificationService.class));
            backgroundServiceStarted = false;
        }
    }
}
