package com.limelight.grid.assets;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;

import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.function.Consumer;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class CachedAppAssetLoader {
    private static final int MAX_CONCURRENT_DISK_LOADS = 3;
    private static final int MAX_CONCURRENT_NETWORK_LOADS = 3;
    private static final int MAX_CONCURRENT_CACHE_LOADS = 1;

    private static final int MAX_PENDING_CACHE_LOADS = 100;
    // Coordinate prefetch and visible cards, including across activity recreation.
    private static final Object[] coverLocks = new Object[64];
    static {
        for (int i = 0; i < coverLocks.length; i++) coverLocks[i] = new Object();
    }

    private final ThreadPoolExecutor cacheExecutor = new ThreadPoolExecutor(
            MAX_CONCURRENT_CACHE_LOADS, MAX_CONCURRENT_CACHE_LOADS,
            Long.MAX_VALUE, TimeUnit.DAYS,
            new LinkedBlockingQueue<Runnable>(MAX_PENDING_CACHE_LOADS),
            new ThreadPoolExecutor.DiscardOldestPolicy());

    private final ThreadPoolExecutor foregroundExecutor = new ThreadPoolExecutor(
            MAX_CONCURRENT_DISK_LOADS, MAX_CONCURRENT_DISK_LOADS,
            Long.MAX_VALUE, TimeUnit.DAYS,
            new LinkedBlockingQueue<>(),
            new ThreadPoolExecutor.DiscardPolicy());

    private final ThreadPoolExecutor networkExecutor = new ThreadPoolExecutor(
            MAX_CONCURRENT_NETWORK_LOADS, MAX_CONCURRENT_NETWORK_LOADS,
            Long.MAX_VALUE, TimeUnit.DAYS,
            new LinkedBlockingQueue<>(),
            new ThreadPoolExecutor.DiscardPolicy());

    private final ComputerDetails computer;
    private final NetworkAssetLoader networkLoader;
    private final MemoryAssetLoader memoryLoader;
    private final DiskAssetLoader diskLoader;
    private final Set<Integer> checked = ConcurrentHashMap.newKeySet();

    public CachedAppAssetLoader(ComputerDetails computer,
                                NetworkAssetLoader networkLoader, MemoryAssetLoader memoryLoader,
                                DiskAssetLoader diskLoader) {
        this.computer = computer;
        this.networkLoader = networkLoader;
        this.memoryLoader = memoryLoader;
        this.diskLoader = diskLoader;
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean closed;

    public void cancelBackgroundLoads() {
        cacheExecutor.getQueue().clear();
    }

    public void close() {
        closed = true;
        cacheExecutor.shutdownNow();
        foregroundExecutor.shutdownNow();
        networkExecutor.shutdownNow();
        main.removeCallbacksAndMessages(null);
        memoryLoader.clearCache();
    }

    private ScaledBitmap doNetworkAssetLoad(LoaderTuple tuple, LoaderTask task) {
        // Try 3 times
        for (int i = 0; i < 3; i++) {
            // Check again whether we've been cancelled or the card is gone
            if (closed || (task != null && task.isCancelled())) {
                return null;
            }

            int hash = 31 * tuple.computer.uuid.hashCode() + tuple.app.getAppId();
            synchronized (coverLocks[Math.floorMod(hash, coverLocks.length)]) {
                if (closed || (task != null && task.isCancelled())) return null;
                if (diskLoader.checkCacheExists(tuple) && (task == null || checked.contains(tuple.app.getAppId()))) {
                    if (task == null) return null;
                    ScaledBitmap cached = diskLoader.loadBitmapFromCache(tuple);
                    if (cached != null) return cached;
                }
                try (InputStream in = networkLoader.getBitmapStream(tuple)) {
                    if (closed || (task != null && task.isCancelled())) return null;
                    if (in != null) {
                        ScaledBitmap downloaded = diskLoader.populateCacheWithStream(tuple, in);
                        checked.add(tuple.app.getAppId());
                        memoryLoader.populateCache(tuple, downloaded);
                        return downloaded;
                    }
                } catch (IOException ignored) {}
            }
            if ((task != null && task.hasCachedArt) || i == 2 || closed || (task != null && task.isCancelled())) return null;

            // Wait 1 second with a bit of fuzz
            try {
                Thread.sleep((int) (1000 + (Math.random() * 500)));
            } catch (InterruptedException e) {
                // InterruptedException clears the thread's interrupt status. Since we can't
                // handle that here, we will re-interrupt the thread to set the interrupt
                // status back to true.
                Thread.currentThread().interrupt();

                return null;
            }
        }

        return null;
    }

    private class LoaderTask implements Runnable {
        private final Consumer<Bitmap> onLoaded;
        private final LoaderTuple tuple;
        private volatile boolean cancelled;
        private boolean network;
        private boolean hasCachedArt;

        LoaderTask(Consumer<Bitmap> onLoaded, LoaderTuple tuple) {
            this.onLoaded = onLoaded;
            this.tuple = tuple;
        }

        void cancel() {
            cancelled = true;
            foregroundExecutor.remove(this);
            networkExecutor.remove(this);
        }

        boolean isCancelled() {
            return closed || cancelled;
        }

        @Override
        public void run() {
            if (isCancelled()) return;
            if (network) {
                ScaledBitmap fresh = doNetworkAssetLoad(tuple, this);
                if (fresh != null && !isCancelled()) main.post(() -> showBitmap(fresh));
                return;
            }
            ScaledBitmap cached = diskLoader.loadBitmapFromCache(tuple);
            if (isCancelled()) return;
            if (cached != null) memoryLoader.populateCache(tuple, cached);
            main.post(() -> displayAndRefresh(cached));
        }

        // The host does not expose an artwork revision. Check visible covers once per list visit.
        void displayAndRefresh(ScaledBitmap cached) {
            if (isCancelled()) return;
            hasCachedArt = cached != null;
            if (hasCachedArt) {
                showBitmap(cached);
                if (checked.contains(tuple.app.getAppId())) return;
            }
            network = true;
            networkExecutor.execute(this);
        }

        private void showBitmap(ScaledBitmap bitmap) {
            if (!isCancelled()) onLoaded.accept(bitmap.bitmap);
        }
    }

    public void queueCacheLoad(NvApp app) {
        final LoaderTuple tuple = new LoaderTuple(computer, app);

        if (memoryLoader.loadBitmapFromCache(tuple) != null) {
            // It's in memory which means it must also be on disk
            return;
        }

        // Queue a fetch in the cache executor
        cacheExecutor.execute(() -> doNetworkAssetLoad(tuple, null));
    }

    // Each visible card owns one request and cancels it when it leaves composition.
    public Runnable loadCover(NvApp app, Consumer<Bitmap> onLoaded) {
        if (closed) return () -> {};
        LoaderTuple tuple = new LoaderTuple(computer, app);
        LoaderTask task = new LoaderTask(onLoaded, tuple);
        ScaledBitmap cached = memoryLoader.loadBitmapFromCache(tuple);
        if (cached != null) task.displayAndRefresh(cached);
        else foregroundExecutor.execute(task);
        return task::cancel;
    }

    public static class LoaderTuple {
        public final ComputerDetails computer;
        public final NvApp app;

        public LoaderTuple(ComputerDetails computer, NvApp app) {
            this.computer = computer;
            this.app = app;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof LoaderTuple)) {
                return false;
            }

            LoaderTuple other = (LoaderTuple) o;
            return computer.uuid.equals(other.computer.uuid) && app.getAppId() == other.app.getAppId();
        }

        @Override
        public String toString() {
            return "("+computer.uuid+", "+app.getAppId()+")";
        }
    }
}
