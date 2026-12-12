package com.limelight.streaming;

import android.view.Surface;
import android.view.SurfaceHolder;
import com.limelight.Game;
import com.limelight.binding.audio.AndroidAudioRenderer;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.display.StreamDisplayController;
import com.limelight.nvstream.NvConnection;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.PreferenceConfiguration.BackgroundStreamBehavior;
import com.limelight.utils.UiHelper;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static com.limelight.preferences.PreferenceConfiguration.BackgroundStreamBehavior.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class StreamSessionTest {
    private static class Fixture {
        final Game game = mock(Game.class);
        final SurfaceHolder holder = mock(SurfaceHolder.class);
        final MediaCodecDecoderRenderer video = mock(MediaCodecDecoderRenderer.class);
        final NvConnection conn = mock(NvConnection.class);
        final List<Boolean> lost = new ArrayList<>();
        final List<Boolean> restored = new ArrayList<>();
        final StreamSession session;
        final AndroidAudioRenderer audio;

        Fixture(BackgroundStreamBehavior mode) {
            PreferenceConfiguration config = new PreferenceConfiguration();
            config.backgroundStreamBehavior = mode;
            session = new StreamSession(game, new BackgroundStreamController(game), null,
                    () -> false, () -> true, mode::keepsConnection, lost::add);
            session.attach(holder, mock(StreamDisplayController.class), conn, video, config);
            try (var ui = mockStatic(UiHelper.class); var renderers = mockConstruction(AndroidAudioRenderer.class)) {
                attachSurface();
                audio = renderers.constructed().get(0);
            }
            session.onConnected();
        }

        void attachSurface() {
            when(holder.getSurface()).thenReturn(mock(Surface.class));
            session.surfaceCreated(holder);
            session.surfaceChanged(holder, 1, 1920, 1080);
        }
    }

    @Test public void resumeBeforeOrAfterSurfaceRestoresInputOnce() {
        for (var mode : List.of(KEEP_AUDIO, KEEP_CONNECTED)) {
            for (boolean resumeFirst : new boolean[]{true, false}) {
                Fixture f = new Fixture(mode);
                when(f.video.switchRenderTarget(any())).thenReturn(true);
                f.session.enterBackground(true);
                verify(f.audio).setMuted(mode != KEEP_AUDIO);
                verify(f.video).notifyVideoBackground();
                f.session.surfaceDestroyed(f.holder);
                verify(f.video).switchRenderTarget(null);
                if (resumeFirst) f.session.resume(f.restored::add);
                verify(f.video, never()).setVideoOutputHidden(false);
                f.attachSurface();
                verify(f.video).switchRenderTarget(f.holder.getSurface());
                if (!resumeFirst) verify(f.video, never()).setVideoOutputHidden(false);
                f.session.resume(f.restored::add);
                f.session.resume(f.restored::add);
                verify(f.video).setVideoOutputHidden(false);
                verify(f.audio, times(mode == KEEP_AUDIO ? 2 : 1)).setMuted(false);
                verify(f.video).notifyVideoForeground();
                assertEquals(List.of(true), f.restored);
                assertTrue(f.lost.isEmpty());
                verify(f.conn).start(f.audio, f.video, f.game);
            }
        }
    }

    @Test public void lostSurfaceHonorsDisconnectPreference() {
        for (var mode : BackgroundStreamBehavior.values()) {
            Fixture f = new Fixture(mode);
            f.session.surfaceDestroyed(f.holder);
            verify(f.video).prepareForStop();
            assertEquals(List.of(mode == DISCONNECT), f.lost);
        }
    }

    @Test public void failedReattachRequestsRecovery() {
        Fixture f = new Fixture(KEEP_CONNECTED);
        when(f.video.switchRenderTarget(null)).thenReturn(true);
        f.session.surfaceDestroyed(f.holder);
        assertTrue(f.lost.isEmpty());
        f.attachSurface();
        assertEquals(List.of(false), f.lost);
    }
}
