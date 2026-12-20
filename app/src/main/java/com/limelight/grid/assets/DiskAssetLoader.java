package com.limelight.grid.assets;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.ImageDecoder;

import com.limelight.LimeLog;
import com.limelight.utils.CacheHelper;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public class DiskAssetLoader {
    // 5 MB
    private static final long MAX_ASSET_SIZE = 5 * 1024 * 1024;

    // Standard box art is 300x400
    private static final int STANDARD_ASSET_WIDTH = 300;
    private static final int STANDARD_ASSET_HEIGHT = 400;

    private final boolean isLowRamDevice;
    private final File cacheDir;

    public DiskAssetLoader(Context context) {
        this.cacheDir = context.getCacheDir();
        this.isLowRamDevice =
                ((ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE)).isLowRamDevice();
    }

    public boolean checkCacheExists(CachedAppAssetLoader.LoaderTuple tuple) {
        return CacheHelper.cacheFileExists(cacheDir, "boxart", tuple.computer.uuid, tuple.app.getAppId() + ".png");
    }

    public ScaledBitmap loadBitmapFromCache(CachedAppAssetLoader.LoaderTuple tuple) {
        File file = getFile(tuple.computer.uuid, tuple.app.getAppId());

        // Don't bother with anything if it doesn't exist
        if (!file.exists()) {
            return null;
        }

        // Make sure the cached asset doesn't exceed the maximum size
        if (file.length() > MAX_ASSET_SIZE) {
            LimeLog.warning("Removing cached tuple exceeding size threshold: "+tuple);
            file.delete();
            return null;
        }

        return decode(file);
    }

    public ScaledBitmap loadConnectionCover(String computerUuid, int appId) {
        File file = getFile(computerUuid, appId);
        if (!file.isFile() || file.length() > MAX_ASSET_SIZE) return null;
        // Use the original cached artwork rather than enlarging the 300x400 grid thumbnail.
        int maxSide = isLowRamDevice ? 960 : 1920;
        return decode(file, maxSide, maxSide);
    }

    private ScaledBitmap decode(File file) {
        return decode(file, STANDARD_ASSET_WIDTH, STANDARD_ASSET_HEIGHT);
    }

    private ScaledBitmap decode(File file, int maxWidth, int maxHeight) {
        final ScaledBitmap scaledBitmap = new ScaledBitmap();
        try {
            scaledBitmap.bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file), new ImageDecoder.OnHeaderDecodedListener() {
                @Override
                public void onHeaderDecoded(ImageDecoder imageDecoder, ImageDecoder.ImageInfo imageInfo, ImageDecoder.Source source) {
                    scaledBitmap.originalWidth = imageInfo.getSize().getWidth();
                    scaledBitmap.originalHeight = imageInfo.getSize().getHeight();

                    float scale = Math.min((float) maxWidth / scaledBitmap.originalWidth,
                            (float) maxHeight / scaledBitmap.originalHeight);
                    if (scale < 1f) {
                        imageDecoder.setTargetSize(Math.max(1, Math.round(scaledBitmap.originalWidth * scale)),
                                Math.max(1, Math.round(scaledBitmap.originalHeight * scale)));
                    }
                    if (isLowRamDevice) {
                        imageDecoder.setMemorySizePolicy(ImageDecoder.MEMORY_POLICY_LOW_RAM);
                    }
                }
            });
            return scaledBitmap;
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    public File getFile(String computerUuid, int appId) {
        return CacheHelper.openPath(false, cacheDir, "boxart", computerUuid, appId + ".png");
    }

    public void deleteAssetsForComputer(String computerUuid) {
        File dir = CacheHelper.openPath(false, cacheDir, "boxart", computerUuid);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                f.delete();
            }
        }
    }

    public ScaledBitmap populateCacheWithStream(CachedAppAssetLoader.LoaderTuple tuple, InputStream input) throws IOException {
        File target = CacheHelper.openPath(true, cacheDir, "boxart", tuple.computer.uuid, tuple.app.getAppId() + ".png");
        File pending = File.createTempFile("cover-", ".tmp", target.getParentFile());
        try {
            try (OutputStream out = Files.newOutputStream(pending.toPath())) {
                CacheHelper.writeInputStreamToOutputStream(input, out, MAX_ASSET_SIZE);
            }
            if (pending.length() == 0) throw new IOException("Empty box art");
            ScaledBitmap decoded = decode(pending);
            if (decoded == null) throw new IOException("Invalid box art");
            Files.move(pending.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            return decoded;
        } finally {
            Files.deleteIfExists(pending.toPath());
        }
    }
}
