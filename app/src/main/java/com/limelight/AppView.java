package com.limelight;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import com.limelight.computers.ComputerManagerListener;
import com.limelight.computers.ComputerManagerService;
import com.limelight.grid.AppGridAdapter;
import com.limelight.ui.miuix.GamesUi;
import com.limelight.ui.miuix.MenuAction;
import com.limelight.ui.miuix.MiuixPopups;
import kotlin.Unit;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.utils.CacheHelper;
import com.limelight.utils.Dialog;
import com.limelight.utils.ServerHelper;
import com.limelight.utils.ShortcutHelper;
import com.limelight.utils.SpinnerDialog;
import com.limelight.utils.UiHelper;

import com.limelight.utils.LocalizedActivity;
import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.IBinder;
import android.widget.Toast;

import org.xmlpull.v1.XmlPullParserException;

public class AppView extends LocalizedActivity {
    private AppGridAdapter appGridAdapter;
    private GamesUi gamesUi;
    private String uuidString;
    private ShortcutHelper shortcutHelper;

    private ComputerDetails computer;
    private ComputerManagerService.ApplistPoller poller;
    private volatile String lastRawApplist;
    private int lastRunningAppId;
    private volatile boolean suspendGridUpdates;
    private boolean inForeground;
    private boolean showHiddenApps;
    private HashSet<Integer> hiddenAppIds = new HashSet<>();

    private final static int START_OR_RESUME_ID = 1;
    private final static int QUIT_ID = 2;
    private final static int START_WITH_QUIT = 4;
    private final static int VIEW_DETAILS_ID = 5;
    private final static int CREATE_SHORTCUT_ID = 6;
    private final static int HIDE_APP_ID = 7;

    public final static String HIDDEN_APPS_PREF_FILENAME = "HiddenApps";

    public final static String NAME_EXTRA = "Name";
    public final static String UUID_EXTRA = "UUID";
    public final static String NEW_PAIR_EXTRA = "NewPair";
    public final static String SHOW_HIDDEN_APPS_EXTRA = "ShowHiddenApps";

    private ComputerManagerService.ComputerManagerBinder managerBinder;
    private boolean serviceBound;
    private Thread initializer;
    private volatile int pollGeneration;

    private void cancelInitialization() {
        if (initializer != null) {
            initializer.interrupt();
            initializer = null;
        }
    }

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            if (!serviceBound || isFinishing() || isDestroyed()) return;
            cancelInitialization();
            ComputerManagerService.ComputerManagerBinder local = (ComputerManagerService.ComputerManagerBinder) binder;
            initializer = new Thread(() -> initializeApps(local), "AppListInit");
            initializer.start();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            cancelInitialization();
            managerBinder = null;
            stopComputerUpdates();
        }
    };

    private void initializeApps(ComputerManagerService.ComputerManagerBinder local) {
        Thread worker = Thread.currentThread();
        local.waitForReady();
        if (worker.isInterrupted()) return;
        ComputerDetails host = local.getComputer(uuidString);
        if (host == null) {
            runOnUiThread(() -> { if (initializer == worker) finish(); });
            return;
        }
        AppGridAdapter adapter;
        try {
            adapter = new AppGridAdapter(this, PreferenceConfiguration.readPreferences(this),
                    host, local.getUniqueId(), showHiddenApps);
        } catch (Exception e) {
            LimeLog.warning("Could not initialize app list: " + e);
            runOnUiThread(() -> { if (initializer == worker) finish(); });
            return;
        }
        String raw = null;
        List<NvApp> cached = null;
        try {
            raw = CacheHelper.readInputStreamToString(CacheHelper.openCacheFileForInput(getCacheDir(), "applist", uuidString));
            cached = NvHTTP.getAppListByReader(new StringReader(raw));
        } catch (IOException | XmlPullParserException e) {
            LimeLog.info("App list cache unavailable, requesting from host");
        }
        final String cachedXml = cached == null ? null : raw;
        final List<NvApp> apps = cached;
        runOnUiThread(() -> {
            // Only the current connection may publish its adapter or start polling.
            if (initializer != worker || !serviceBound || isFinishing() || isDestroyed()) {
                adapter.close();
                return;
            }
            initializer = null;
            if (appGridAdapter != null) appGridAdapter.close();
            appGridAdapter = adapter;
            computer = host;
            managerBinder = local;
            shortcutHelper.createAppViewShortcut(host, true, getIntent().getBooleanExtra(NEW_PAIR_EXTRA, false));
            shortcutHelper.reportComputerShortcutUsed(host);
            adapter.updateHiddenApps(hiddenAppIds, true);
            lastRawApplist = cachedXml;
            lastRunningAppId = host.runningGameId;
            if (apps != null) adapter.replaceApps(apps, lastRunningAppId, shortcutHelper);
            gamesUi.showApps(apps == null ? null : adapter);
            startComputerUpdates();
        });
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        // If appGridAdapter is initialized, let it know about the configuration change.
        // If not, it will pick it up when it initializes.
        if (appGridAdapter != null) {
            // Update the app grid adapter to create grid items with the correct layout
            appGridAdapter.updateLayoutWithPreferences(PreferenceConfiguration.readPreferences(this));

        }
    }

    private void startComputerUpdates() {
        // Don't start polling if we're not bound or in the foreground
        if (managerBinder == null || !inForeground || poller != null || isFinishing() || isDestroyed()) {
            return;
        }

        final int generation = ++pollGeneration;
        managerBinder.startPolling(new ComputerManagerListener() {
            @Override
            public void notifyComputerUpdated(final ComputerDetails details) {
                // Do nothing if updates are suspended
                if (generation != pollGeneration || suspendGridUpdates) {
                    return;
                }

                // Don't care about other computers
                if (!details.uuid.equalsIgnoreCase(uuidString)) {
                    return;
                }

                if (details.state == ComputerDetails.State.OFFLINE) {
                    // The PC is unreachable now
                    AppView.this.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (generation != pollGeneration || isFinishing() || isDestroyed()) return;
                            // Display a toast to the user and quit the activity
                            Toast.makeText(AppView.this, getResources().getText(R.string.lost_connection), Toast.LENGTH_SHORT).show();
                            finish();
                        }
                    });

                    return;
                }

                // Close immediately if the PC is no longer paired
                if (details.state == ComputerDetails.State.ONLINE && details.pairState != PairingManager.PairState.PAIRED) {
                    AppView.this.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (generation != pollGeneration || isFinishing() || isDestroyed()) return;
                            // Disable shortcuts referencing this PC for now
                            shortcutHelper.disableComputerShortcut(details,
                                    getResources().getString(R.string.scut_not_paired));

                            // Display a toast to the user and quit the activity
                            Toast.makeText(AppView.this, getResources().getText(R.string.scut_not_paired), Toast.LENGTH_SHORT).show();
                            finish();
                        }
                    });

                    return;
                }

                String xml = details.rawAppList;
                List<NvApp> parsed = null;
                if (xml != null && !xml.equals(lastRawApplist)) {
                    try {
                        parsed = NvHTTP.getAppListByReader(new StringReader(xml));
                    } catch (XmlPullParserException | IOException e) {
                        LimeLog.warning("Invalid app list: " + e);
                        return;
                    }
                }
                List<NvApp> apps = parsed;
                runOnUiThread(() -> {
                    if (generation != pollGeneration || isFinishing() || isDestroyed()) return;
                    if (apps != null) {
                        lastRawApplist = xml;
                        lastRunningAppId = details.runningGameId;
                        appGridAdapter.replaceApps(apps, lastRunningAppId, shortcutHelper);
                        gamesUi.showApps(appGridAdapter);
                    } else if (details.runningGameId != lastRunningAppId) {
                        lastRunningAppId = details.runningGameId;
                        appGridAdapter.updateRunningApp(lastRunningAppId, false);
                    }
                });
            }
        });

        poller = managerBinder.createAppListPoller(computer);
        poller.start();
    }

    private void stopComputerUpdates() {
        pollGeneration++;
        if (poller != null) {
            poller.stop();
            poller = null;
        }

        if (managerBinder != null) {
            managerBinder.stopPolling();
        }

        if (appGridAdapter != null) {
            appGridAdapter.cancelBackgroundLoads();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        shortcutHelper = new ShortcutHelper(this);


        showHiddenApps = getIntent().getBooleanExtra(SHOW_HIDDEN_APPS_EXTRA, false);
        uuidString = getIntent().getStringExtra(UUID_EXTRA);

        SharedPreferences hiddenAppsPrefs = getSharedPreferences(HIDDEN_APPS_PREF_FILENAME, MODE_PRIVATE);
        for (String hiddenAppIdStr : hiddenAppsPrefs.getStringSet(uuidString, new HashSet<String>())) {
            hiddenAppIds.add(Integer.parseInt(hiddenAppIdStr));
        }

        String computerName = getIntent().getStringExtra(NAME_EXTRA);

        setTitle(computerName);
        gamesUi = new GamesUi(this, computerName == null ? getString(R.string.miuix_games) : computerName,
                (app, bitmap) -> { openApp(app, bitmap); return Unit.INSTANCE; });

        // Bind to the computer manager service
        serviceBound = bindService(new Intent(this, ComputerManagerService.class), serviceConnection,
                Service.BIND_AUTO_CREATE);
        if (!serviceBound) finish();
    }

    private void updateHiddenApps(boolean hideImmediately) {
        HashSet<String> hiddenAppIdStringSet = new HashSet<>();

        for (Integer hiddenAppId : hiddenAppIds) {
            hiddenAppIdStringSet.add(hiddenAppId.toString());
        }

        getSharedPreferences(HIDDEN_APPS_PREF_FILENAME, MODE_PRIVATE)
                .edit()
                .putStringSet(uuidString, hiddenAppIdStringSet)
                .apply();

        appGridAdapter.updateHiddenApps(hiddenAppIds, hideImmediately);
    }

    @Override
    protected void onDestroy() {
        cancelInitialization();
        if (poller != null) stopComputerUpdates();
        if (serviceBound) {
            serviceBound = false;
            unbindService(serviceConnection);
        }
        managerBinder = null;
        if (appGridAdapter != null) appGridAdapter.close();
        super.onDestroy();

        SpinnerDialog.closeDialogs(this);
        Dialog.closeDialogs();
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Display a decoder crash notification if we've returned after a crash
        UiHelper.showDecoderCrashDialog(this);

        inForeground = true;
        startComputerUpdates();
    }

    @Override
    protected void onPause() {
        super.onPause();

        inForeground = false;
        stopComputerUpdates();
    }

    private void openApp(AppObject app, Bitmap art) {
        if (managerBinder == null) return;
        if (lastRunningAppId != 0) showAppActions(app, art);
        else ServerHelper.doStart(this, app.app, computer, managerBinder);
    }

    private void showAppActions(AppObject app, Bitmap art) {
        List<MenuAction> actions = new ArrayList<>();
        if (lastRunningAppId == 0) {
            actions.add(new MenuAction(START_OR_RESUME_ID, getString(R.string.miuix_launch_app)));
        } else if (lastRunningAppId == app.app.getAppId()) {
            actions.add(new MenuAction(START_OR_RESUME_ID, getString(R.string.applist_menu_resume)));
            actions.add(new MenuAction(QUIT_ID, getString(R.string.applist_menu_quit)));
        } else {
            actions.add(new MenuAction(START_WITH_QUIT, getString(R.string.applist_menu_quit_and_start)));
        }
        if (lastRunningAppId != app.app.getAppId() || app.isHidden) {
            actions.add(new MenuAction(HIDE_APP_ID,
                    getString(app.isHidden ? R.string.miuix_show_app : R.string.applist_menu_hide_app)));
        }
        actions.add(new MenuAction(VIEW_DETAILS_ID, getString(R.string.applist_menu_details)));
        if (art != null) {
            actions.add(new MenuAction(CREATE_SHORTCUT_ID, getString(R.string.applist_menu_scut)));
        }
        MiuixPopups.menu(this, app.app.getAppName(), actions,
                action -> runAppAction(app, art, action.getId()), null);
    }

    private boolean runAppAction(AppObject app, Bitmap art, int action) {
        if (managerBinder == null) return false;
        switch (action) {
            case START_WITH_QUIT:
                // Display a confirmation dialog first
                UiHelper.displayQuitConfirmationDialog(this, new Runnable() {
                    @Override
                    public void run() {
                        ServerHelper.doStart(AppView.this, app.app, computer, managerBinder);
                    }
                }, null);
                return true;

            case START_OR_RESUME_ID:
                // Resume is the same as start for us
                ServerHelper.doStart(AppView.this, app.app, computer, managerBinder);
                return true;

            case QUIT_ID:
                // Display a confirmation dialog first
                UiHelper.displayQuitConfirmationDialog(this, new Runnable() {
                    @Override
                    public void run() {
                        suspendGridUpdates = true;
                        ServerHelper.doQuit(AppView.this, computer,
                                app.app, managerBinder, new Runnable() {
                            @Override
                            public void run() {
                                // Trigger a poll immediately
                                suspendGridUpdates = false;
                                if (poller != null) {
                                    poller.pollNow();
                                }
                            }
                        });
                    }
                }, null);
                return true;

            case VIEW_DETAILS_ID:
                Dialog.displayDialog(AppView.this, getResources().getString(R.string.title_details), app.app.toString(), false);
                return true;

            case HIDE_APP_ID:
                if (app.isHidden) {
                    // Transitioning hidden to shown
                    hiddenAppIds.remove(app.app.getAppId());
                }
                else {
                    // Transitioning shown to hidden
                    hiddenAppIds.add(app.app.getAppId());
                }
                updateHiddenApps(false);
                return true;

            case CREATE_SHORTCUT_ID:
                if (art != null && !shortcutHelper.createPinnedGameShortcut(computer, app.app, art)) {
                    Toast.makeText(AppView.this, getResources().getString(R.string.unable_to_pin_shortcut), Toast.LENGTH_LONG).show();
                }
                return true;

            default:
                return false;
        }
    }

    public static class AppObject {
        public final NvApp app;
        public boolean isRunning;
        public boolean isHidden;

        public AppObject(NvApp app) {
            if (app == null) {
                throw new IllegalArgumentException("app must not be null");
            }
            this.app = app;
        }

        @Override
        public String toString() {
            return app.getAppName();
        }
    }
}
