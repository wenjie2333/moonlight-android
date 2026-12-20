package com.limelight.streaming;

import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import android.view.SurfaceHolder;
import com.limelight.Game;
import com.limelight.binding.audio.AndroidAudioRenderer;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.display.StreamDisplayController;
import com.limelight.nvstream.NvConnection;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.utils.UiHelper;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ReviewSessionTest {
 @Test public void transientSurfaceLossDuringFirstConnection() {
    Game game=mock(Game.class);
    SurfaceHolder holder=mock(SurfaceHolder.class);
    StreamNetworkMonitor network=mock(StreamNetworkMonitor.class);
    MediaCodecDecoderRenderer video=mock(MediaCodecDecoderRenderer.class);
    NvConnection conn=mock(NvConnection.class);
    PreferenceConfiguration prefs=new PreferenceConfiguration();
    prefs.backgroundStreamBehavior=PreferenceConfiguration.BackgroundStreamBehavior.KEEP_CONNECTED;
    try(var clock=mockStatic(android.os.SystemClock.class); var main=mockStatic(Looper.class);var handler=mockConstruction(Handler.class);
        var ui=mockStatic(UiHelper.class); var renderer=mockConstruction(AndroidAudioRenderer.class)){
        var retry=new StreamReconnectController(game,()->true,()->{});
        StreamSession[] s=new StreamSession[1];
        boolean[] ended={false};
        s[0]=new StreamSession(game,new BackgroundStreamController(game),network,
           ()->false, ()->true, ()->s[0].isConnected(), finish->{
             retry.retain(s[0].isConnected());
             s[0].stop(()->{},()->{});
             ended[0]=finish;
           });
        s[0].attach(holder,mock(StreamDisplayController.class),conn,video,prefs);
        when(holder.getSurface()).thenReturn(mock(Surface.class));
        s[0].surfaceCreated(holder);
        s[0].surfaceChanged(holder,1,1920,1080);
        verify(conn).start(any(),eq(video),eq(game));
        s[0].surfaceDestroyed(holder);
        verify(conn).stop();
        when(holder.getSurface()).thenReturn(mock(Surface.class));
        s[0].surfaceCreated(holder);
        s[0].surfaceChanged(holder,1,1920,1080);
        long starts=mockingDetails(conn).getInvocations().stream().filter(it->it.getMethod().getName().equals("start")).count();
        assertTrue("No finish or retry, start calls="+starts+", stopped="+s[0].isStopped(),ended[0]||retry.pending()||starts>1);
    }
 }
}
