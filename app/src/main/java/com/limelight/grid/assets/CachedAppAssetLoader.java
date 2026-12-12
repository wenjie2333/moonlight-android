package com.limelight.grid.assets;

import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import com.limelight.R;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.Set;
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

    // Only attached cards enqueue foreground work. releaseImage removes pending work on disposal.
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
    private final Bitmap noAppImageBitmap;

    public CachedAppAssetLoader(ComputerDetails computer,
                                NetworkAssetLoader networkLoader, MemoryAssetLoader memoryLoader,
                                DiskAssetLoader diskLoader, Bitmap noAppImageBitmap) {
        this.computer = computer;
        this.networkLoader = networkLoader;
        this.memoryLoader = memoryLoader;
        this.diskLoader = diskLoader;
        this.noAppImageBitmap = noAppImageBitmap;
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

    public static void releaseImage(ImageView image) {
        LoaderTask task = getLoaderTask(image);
        if (task != null) task.cancel();
        image.setTag(R.id.grid_image, null);
        image.setImageDrawable(null);
    }

    private ScaledBitmap doNetworkAssetLoad(LoaderTuple tuple, LoaderTask task) {
        // Try 3 times
        for (int i = 0; i < 3; i++) {
            // Check again whether we've been cancelled or the image view is gone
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
        private final WeakReference<ImageView> imageViewRef;
        private final WeakReference<TextView> textViewRef;
        private final LoaderTuple tuple;
        private volatile boolean cancelled;
        private boolean network;
        private boolean hasCachedArt;

        LoaderTask(ImageView imageView, TextView textView, LoaderTuple tuple) {
            imageViewRef = new WeakReference<>(imageView);
            textViewRef = new WeakReference<>(textView);
            this.tuple = tuple;
        }

        CachedAppAssetLoader owner() { return CachedAppAssetLoader.this; }

        void cancel() {
            cancelled = true;
            foregroundExecutor.remove(this);
            networkExecutor.remove(this);
        }

        boolean isCancelled() {
            return closed || cancelled || imageViewRef.get() == null || textViewRef.get() == null;
        }

        @Override
        public void run() {
            if (isCancelled()) return;
            if (network) {
                ScaledBitmap fresh = doNetworkAssetLoad(tuple, this);
                if (!isCancelled()) main.post(() -> {
                    if (fresh != null) showBitmap(fresh);
                    else if (getLoaderTask(imageViewRef.get()) == this) cancel();
                });
                return;
            }
            ScaledBitmap cached = diskLoader.loadBitmapFromCache(tuple);
            if (isCancelled()) return;
            if (cached != null) memoryLoader.populateCache(tuple, cached);
            main.post(() -> displayAndRefresh(cached));
        }

        // The host does not expose an artwork revision. Check visible covers once per list visit.
        void displayAndRefresh(ScaledBitmap cached) {
            if (isCancelled() || getLoaderTask(imageViewRef.get()) != this) return;
            hasCachedArt = cached != null;
            if (hasCachedArt) {
                showBitmap(cached);
                if (checked.contains(tuple.app.getAppId())) return;
            }
            network = true;
            networkExecutor.execute(this);
        }

        private void showBitmap(ScaledBitmap bitmap) {
            ImageView image = imageViewRef.get();
            TextView text = textViewRef.get();
            if (isCancelled() || text == null || image == null || getLoaderTask(image) != this) return;
            text.setVisibility(isBitmapPlaceholder(bitmap) ? View.VISIBLE : View.GONE);
            image.setImageBitmap(bitmap.bitmap);
            image.setVisibility(View.VISIBLE);
        }
    }

    private static LoaderTask getLoaderTask(ImageView image) {
        return image == null ? null : (LoaderTask) image.getTag(R.id.grid_image);
    }

    private boolean cancelPendingLoad(LoaderTuple tuple, ImageView imageView) {
        final LoaderTask loaderTask = getLoaderTask(imageView);

        // Check if any task was pending for this image view
        if (loaderTask != null && !loaderTask.isCancelled()) {
            final LoaderTuple taskTuple = loaderTask.tuple;

            // Cancel the task if it's not already loading the same data
            if (loaderTask.owner() != this || !taskTuple.equals(tuple)) {
                loaderTask.cancel();
            } else {
                // It's already loading what we want
                return false;
            }
        }

        // Allow the load to proceed
        return true;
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

    private boolean isBitmapPlaceholder(ScaledBitmap bitmap) {
        return (bitmap == null) ||
                (bitmap.originalWidth == 130 && bitmap.originalHeight == 180) || // GFE 2.0
                (bitmap.originalWidth == 628 && bitmap.originalHeight == 888); // GFE 3.0
    }

    public boolean populateImageView(NvApp app, ImageView imgView, TextView textView) {
        if (closed) return false;
        LoaderTuple tuple = new LoaderTuple(computer, app);

        textView.setText(app.getAppName());

        // If there's already a task in progress for this view,
        // cancel it. If the task is already loading the same image,
        // we return and let that load finish.
        if (!cancelPendingLoad(tuple, imgView)) {
            return true;
        }

        LoaderTask task = new LoaderTask(imgView, textView, tuple);
        imgView.setTag(R.id.grid_image, task);
        ScaledBitmap cached = memoryLoader.loadBitmapFromCache(tuple);
        if (cached != null) {
            task.displayAndRefresh(cached);
            return true;
        }
        textView.setVisibility(View.VISIBLE);
        imgView.setImageDrawable(new BitmapDrawable(imgView.getResources(), noAppImageBitmap));
        foregroundExecutor.execute(task);
        return false;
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
