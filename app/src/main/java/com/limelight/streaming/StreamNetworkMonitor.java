package com.limelight.streaming;

import com.limelight.nvstream.jni.MoonBridge;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;
import android.system.OsConstants;

public final class StreamNetworkMonitor {
    private final Context context;
    private WifiManager.WifiLock highPerfWifiLock;
    private WifiManager.WifiLock lowLatencyWifiLock;
    private ConnectivityManager.NetworkCallback streamNetworkCallback;

    public StreamNetworkMonitor(Context context) {
        this.context = context;
    }

    public void acquireWifiLocks() {
        WifiManager wifiMgr = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        try {
            highPerfWifiLock = wifiMgr.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Moonlight High Perf Lock");
            highPerfWifiLock.setReferenceCounted(false);
            highPerfWifiLock.acquire();

            lowLatencyWifiLock = wifiMgr.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "Moonlight Low Latency Lock");
            lowLatencyWifiLock.setReferenceCounted(false);
            lowLatencyWifiLock.acquire();
        } catch (SecurityException e) {
            // Some Samsung Galaxy S10+/S10e devices throw a SecurityException from
            // WifiLock.acquire() even though we have android.permission.WAKE_LOCK in our manifest.
            e.printStackTrace();
        }
    }

    public void releaseWifiLocks() {
        if (lowLatencyWifiLock != null && lowLatencyWifiLock.isHeld()) {
            lowLatencyWifiLock.release();
        }
        if (highPerfWifiLock != null && highPerfWifiLock.isHeld()) {
            highPerfWifiLock.release();
        }
    }

    public void watch(Runnable onLost) {
        if (streamNetworkCallback != null) return;
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        streamNetworkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onLost(Network network) {
                if (streamNetworkCallback == this) onLost.run();
            }
        };
        manager.registerDefaultNetworkCallback(streamNetworkCallback, new Handler(Looper.getMainLooper()));
    }

    public void stopWatching() {
        if (streamNetworkCallback != null) {
            context.getSystemService(ConnectivityManager.class).unregisterNetworkCallback(streamNetworkCallback);
            streamNetworkCallback = null;
        }
    }

    public static boolean isNetworkTermination(int errorCode) {
        return errorCode == MoonBridge.ML_ERROR_NO_VIDEO_TRAFFIC ||
                errorCode == MoonBridge.ML_ERROR_NO_VIDEO_FRAME ||
                errorCode == -1 || errorCode == OsConstants.ECONNRESET ||
                errorCode == OsConstants.ECONNABORTED || errorCode == OsConstants.ETIMEDOUT ||
                errorCode == OsConstants.ENETDOWN || errorCode == OsConstants.ENETUNREACH ||
                errorCode == OsConstants.EHOSTUNREACH || errorCode == OsConstants.EPIPE ||
                errorCode == OsConstants.ENOTCONN || errorCode == OsConstants.ECONNREFUSED;
    }
}
