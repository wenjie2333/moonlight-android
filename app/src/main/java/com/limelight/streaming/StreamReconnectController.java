package com.limelight.streaming;

import android.net.ConnectivityManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.function.IntConsumer;
import com.limelight.LimeLog;
import com.limelight.nvstream.NvConnection;
import android.app.Activity;
import java.util.function.BooleanSupplier;

public final class StreamReconnectController {
    public static final int MAX_RECONNECT_ATTEMPTS = 3;
    private static final long STABLE_STREAM_MS = 30_000;
    private static final long WAIT_FOR_NETWORK_MS = 30_000;
    private final Activity activity;
    private final BooleanSupplier canReconnect;
    private final Runnable recreate;
    private int reconnectAttempt;
    private int nextReconnectAttempt;
    private long reconnectAt;
    private long waitForNetworkUntil;

    private final Handler reconnectHandler = new Handler(Looper.getMainLooper());
    private final Runnable reconnect = this::reconnectWhenReady;

    public StreamReconnectController(Activity activity, BooleanSupplier canReconnect, Runnable recreate) {
        this.activity = activity;
        this.canReconnect = canReconnect;
        this.recreate = recreate;
    }

    public void restore(int attempt) {
        reconnectAttempt = attempt;
    }

    public int attempt() {
        return reconnectAttempt;
    }

    public boolean pending() {
        return nextReconnectAttempt != 0;
    }

    public int savedAttempt(boolean retainConnected) {
        if (pending()) return nextReconnectAttempt;
        return retainConnected ? 1 : reconnectAttempt;
    }

    public void pause() {
        reconnectHandler.removeCallbacks(reconnect);
    }

    public void cancel() {
        pause();
        nextReconnectAttempt = 0;
    }

    public boolean reconnectNow(Runnable prepare) {
        if (pending() || !canReconnect.getAsBoolean()) return false;
        nextReconnectAttempt = 1;
        prepare.run();
        recreate.run();
        return true;
    }

    public void retain(boolean connected) {
        if (pending()) return;
        nextReconnectAttempt = connected ? 1 : Math.max(1, reconnectAttempt);
        reconnectAt = SystemClock.uptimeMillis();
        waitForNetworkUntil = reconnectAt + WAIT_FOR_NETWORK_MS;
    }

    public static boolean canRetryStage(int attempt, String stage, int portFlags, int errorCode) {
        if (errorCode == NvConnection.QUERY_NETWORK_ERROR || errorCode == NvConnection.RESUME_NETWORK_ERROR) {
            return true;
        }
        if (errorCode == 0 || !StreamNetworkMonitor.isNetworkTermination(errorCode)) return false;
        // Native audio/video stages have no port flags. Generic -1 can also mean decoder failure.
        if ("video stream establishment".equals(stage) || "audio stream establishment".equals(stage) ||
                "audio stream initialization".equals(stage)) return errorCode != -1;
        return portFlags != 0 && (attempt > 0 || "RTSP handshake".equals(stage) ||
                "control stream establishment".equals(stage));
    }

    static int nextAttempt(int current, boolean connected, long elapsedMs) {
        if (connected && elapsedMs >= STABLE_STREAM_MS) return 1;
        return current >= MAX_RECONNECT_ATTEMPTS ? 0 : current + 1;
    }

    public boolean planRetry(boolean connected, long streamStartedAt) {
        int next = nextAttempt(reconnectAttempt, connected, SystemClock.elapsedRealtime() - streamStartedAt);
        if (next == 0) return false;
        nextReconnectAttempt = next;
        reconnectAt = SystemClock.uptimeMillis() + 1000L * nextReconnectAttempt;
        waitForNetworkUntil = reconnectAt + WAIT_FOR_NETWORK_MS;
        return true;
    }

    public void schedule(IntConsumer showProgress) {
        if (!pending() || !canReconnect.getAsBoolean()) return;
        showProgress.accept(nextReconnectAttempt);
        pause();
        reconnectHandler.postAtTime(reconnect, reconnectAt);
    }

    private void reconnectWhenReady() {
        if (!pending() || !canReconnect.getAsBoolean()) return;
        if (SystemClock.uptimeMillis() < waitForNetworkUntil &&
                activity.getSystemService(ConnectivityManager.class).getActiveNetwork() == null) {
            reconnectHandler.postDelayed(reconnect, 1000);
            return;
        }
        LimeLog.info("Reconnecting to the existing stream, attempt " + nextReconnectAttempt);
        recreate.run();
    }
}
