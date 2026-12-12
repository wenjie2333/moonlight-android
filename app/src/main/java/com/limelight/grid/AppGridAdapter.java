package com.limelight.grid;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.limelight.AppView;
import com.limelight.R;
import com.limelight.grid.assets.CachedAppAssetLoader;
import com.limelight.grid.assets.DiskAssetLoader;
import com.limelight.grid.assets.MemoryAssetLoader;
import com.limelight.grid.assets.NetworkAssetLoader;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.utils.ShortcutHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@SuppressWarnings("unchecked")
public class AppGridAdapter extends GenericGridAdapter<AppView.AppObject> {

    private final ComputerDetails computer;
    private final boolean showHiddenApps;

    private final CachedAppAssetLoader loader;
    private final Set<Integer> hiddenAppIds = new HashSet<>();
    private final Map<Integer, AppView.AppObject> allApps = new HashMap<>();

    public AppGridAdapter(Context context, PreferenceConfiguration prefs, ComputerDetails computer, String uniqueId, boolean showHiddenApps) {
        super(context, getLayoutIdForPreferences(prefs));

        this.computer = computer;
        this.showHiddenApps = showHiddenApps;

        loader = new CachedAppAssetLoader(computer,
                new NetworkAssetLoader(context, uniqueId),
                new MemoryAssetLoader(),
                new DiskAssetLoader(context),
                BitmapFactory.decodeResource(context.getResources(), R.drawable.no_app_image));
    }

    public void updateHiddenApps(Set<Integer> newHiddenAppIds, boolean hideImmediately) {
        this.hiddenAppIds.clear();
        this.hiddenAppIds.addAll(newHiddenAppIds);

        for (AppView.AppObject app : allApps.values()) {
            app.isHidden = hiddenAppIds.contains(app.app.getAppId());
        }
        if (hideImmediately) rebuildVisibleApps();
        notifyDataSetChanged();
    }

    private static int getLayoutIdForPreferences(PreferenceConfiguration prefs) {
        if (prefs.smallIconMode) {
            return R.layout.app_grid_item_small;
        }
        else {
            return R.layout.app_grid_item;
        }
    }

    public void updateLayoutWithPreferences(PreferenceConfiguration prefs) {
        setLayoutId(getLayoutIdForPreferences(prefs));
    }

    public void cancelBackgroundLoads() {
        loader.cancelBackgroundLoads();
    }

    public void close() {
        loader.close();
    }

    private void rebuildVisibleApps() {
        itemList.clear();
        for (AppView.AppObject entry : allApps.values()) {
            if (showHiddenApps || !entry.isHidden) itemList.add(entry);
        }
        itemList.sort(Comparator.comparing((AppView.AppObject entry) -> entry.app.getAppName(),
                String.CASE_INSENSITIVE_ORDER).thenComparingInt(entry -> entry.app.getAppId()));
    }

    public void replaceApps(List<NvApp> apps, int runningId, ShortcutHelper shortcuts) {
        Map<Integer, NvApp> incoming = new HashMap<>();
        for (NvApp app : apps) incoming.put(app.getAppId(), app);
        List<NvApp> removed = new ArrayList<>();
        List<NvApp> added = new ArrayList<>();
        allApps.entrySet().removeIf(entry -> {
            if (incoming.containsKey(entry.getKey())) return false;
            removed.add(entry.getValue().app);
            return true;
        });
        boolean changed = !removed.isEmpty();
        for (NvApp app : incoming.values()) {
            int id = app.getAppId();
            AppView.AppObject previous = allApps.get(id);
            if (previous != null && previous.app.getAppName().equals(app.getAppName()) &&
                    previous.app.isHdrSupported() == app.isHdrSupported()) continue;
            AppView.AppObject entry = new AppView.AppObject(app);
            entry.isHidden = hiddenAppIds.contains(id);
            allApps.put(id, entry);
            changed = true;
            if (previous == null) {
                added.add(app);
                if (showHiddenApps || !entry.isHidden) loader.queueCacheLoad(app);
            }
        }
        if (changed) rebuildVisibleApps();
        updateRunningApp(runningId, changed);
        shortcuts.syncAppShortcuts(computer, added, removed);
    }

    public void updateRunningApp(int runningId, boolean changed) {
        for (AppView.AppObject entry : allApps.values()) {
            boolean running = runningId != 0 && entry.app.getAppId() == runningId;
            if (entry.isRunning != running) {
                entry.isRunning = running;
                changed = true;
            }
        }
        if (changed) notifyDataSetChanged();
    }

    @Override
    public void clear() {
        super.clear();
        allApps.clear();
    }

    @Override
    public void populateView(View parentView, ImageView imgView, ProgressBar prgView, TextView txtView, ImageView overlayView, AppView.AppObject obj) {
        // Let the cached asset loader handle it
        bindBoxArt(obj, imgView, txtView);

        if (obj.isRunning) {
            // Show the play button overlay
            overlayView.setImageResource(R.drawable.ic_play);
            overlayView.setVisibility(View.VISIBLE);
        }
        else {
            overlayView.setVisibility(View.GONE);
        }

        if (obj.isHidden) {
            parentView.setAlpha(0.40f);
        }
        else {
            parentView.setAlpha(1.0f);
        }
    }

    public void bindBoxArt(AppView.AppObject app, ImageView art, TextView placeholder) {
        loader.populateImageView(app.app, art, placeholder);
    }
}
