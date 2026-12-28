package com.limelight;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

import com.limelight.binding.PlatformBinding;
import com.limelight.binding.crypto.AndroidCryptoProvider;
import com.limelight.computers.ComputerManagerService;
import com.limelight.grid.PcGridAdapter;
import com.limelight.grid.assets.DiskAssetLoader;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.http.PairingManager;
import com.limelight.nvstream.http.PairingManager.PairState;
import com.limelight.nvstream.wol.WakeOnLanSender;
import com.limelight.preferences.AddComputerManually;
import com.limelight.preferences.GlPreferences;
import com.limelight.preferences.StreamSettings;
import com.limelight.streaming.StreamSessionSettings;
import com.limelight.ui.miuix.LibraryUi;
import com.limelight.ui.miuix.MenuAction;
import com.limelight.ui.miuix.MiuixPopups;
import com.limelight.utils.Dialog;
import com.limelight.utils.HelpLauncher;
import com.limelight.utils.ServerHelper;
import com.limelight.utils.ShortcutHelper;
import com.limelight.utils.UiHelper;

import com.limelight.utils.LocalizedActivity;
import android.app.ActivityManager;
import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.res.Configuration;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.widget.Toast;

import org.xmlpull.v1.XmlPullParserException;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class PcView extends LocalizedActivity {
    private android.app.Dialog hostActions;
    private PcGridAdapter pcGridAdapter;
    private ShortcutHelper shortcutHelper;
    private ComputerManagerService.ComputerManagerBinder managerBinder;
    private boolean serviceBound, runningPolling, inForeground, completeOnCreateCalled, pairing;
    private volatile int pollGeneration;
    private Thread initializer;
    private Runnable networkTestCancel;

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
            initializer = new Thread(() -> {
                Thread worker = Thread.currentThread();
                local.waitForReady();
                if (worker.isInterrupted()) return;
                runOnUiThread(() -> {
                    if (initializer != worker || !serviceBound || isFinishing() || isDestroyed()) return;
                    initializer = null;
                    managerBinder = local;
                    startComputerUpdates();
                });
                new AndroidCryptoProvider(getApplicationContext()).getClientCertificate();
            }, "PcViewInit");
            initializer.start();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            cancelInitialization();
            pollGeneration++;
            runningPolling = false;
            pairing = false;
            managerBinder = null;
        }
    };

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        if (completeOnCreateCalled) {
            pcGridAdapter.notifyChanged();
        }
    }

    private final static int PAIR_ID = 2;
    private final static int WOL_ID = 4;
    private final static int DELETE_ID = 5;
    private final static int RESUME_ID = 6;
    private final static int QUIT_ID = 7;
    private final static int VIEW_DETAILS_ID = 8;
    private final static int FULL_APP_LIST_ID = 9;
    private final static int TEST_NETWORK_ID = 10;
    private final static int GAMESTREAM_EOL_ID = 11;

    private void initializeViews() {
        PreferenceManager.setDefaultValues(this, R.xml.preferences, false);
        LibraryUi.hosts(this, pcGridAdapter,
                () -> startActivity(new Intent(this, AddComputerManually.class)),
                () -> startActivity(new Intent(this, StreamSettings.class)),
                this::openHost, this::showHostActions);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Create a GLSurfaceView to fetch GLRenderer unless we have
        // a cached result already.
        final GlPreferences glPrefs = GlPreferences.readPreferences(this);
        if (!glPrefs.savedFingerprint.equals(Build.FINGERPRINT) || glPrefs.glRenderer.isEmpty()) {
            GLSurfaceView surfaceView = new GLSurfaceView(this);
            surfaceView.setRenderer(new GLSurfaceView.Renderer() {
                @Override
                public void onSurfaceCreated(GL10 gl10, EGLConfig eglConfig) {
                    // Save the GLRenderer string so we don't need to do this next time
                    glPrefs.glRenderer = gl10.glGetString(GL10.GL_RENDERER);
                    glPrefs.savedFingerprint = Build.FINGERPRINT;
                    glPrefs.writePreferences();

                    LimeLog.info("Fetched GL Renderer: " + glPrefs.glRenderer);

                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            completeOnCreate();
                        }
                    });
                }

                @Override
                public void onSurfaceChanged(GL10 gl10, int i, int i1) {
                }

                @Override
                public void onDrawFrame(GL10 gl10) {
                }
            });
            setContentView(surfaceView);
        }
        else {
            LimeLog.info("Cached GL Renderer: " + glPrefs.glRenderer);
            completeOnCreate();
        }
    }

    private void completeOnCreate() {
        if (completeOnCreateCalled || isFinishing() || isDestroyed()) return;
        completeOnCreateCalled = true;

        shortcutHelper = new ShortcutHelper(this);


        // Bind to the computer manager service
        serviceBound = bindService(new Intent(PcView.this, ComputerManagerService.class), serviceConnection,
                Service.BIND_AUTO_CREATE);

        pcGridAdapter = new PcGridAdapter();

        initializeViews();
    }

    private void startComputerUpdates() {
        if (managerBinder == null || runningPolling || pairing || !inForeground || isFinishing() || isDestroyed()) return;
        final int generation = ++pollGeneration;
        runningPolling = true;
        managerBinder.startPolling(details -> {
            if (generation != pollGeneration) return;
            runOnUiThread(() -> {
                if (generation == pollGeneration && !isFinishing() && !isDestroyed()) updateComputer(details);
            });
            if (details.pairState == PairState.PAIRED) {
                shortcutHelper.createAppViewShortcutForOnlineHost(details);
            }
        });
    }

    private void stopComputerUpdates() {
        if (!runningPolling) return;
        pollGeneration++;
        runningPolling = false;
        if (managerBinder != null) managerBinder.stopPolling();
    }

    @Override
    public void onDestroy() {
        if (networkTestCancel != null) {
            networkTestCancel.run();
            networkTestCancel = null;
        }
        cancelInitialization();
        stopComputerUpdates();
        if (serviceBound) {
            serviceBound = false;
            unbindService(serviceConnection);
        }
        managerBinder = null;
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        StreamSessionSettings.clear();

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

    @Override
    protected void onStop() {
        super.onStop();

        Dialog.closeDialogs();
        if (networkTestCancel != null) {
            networkTestCancel.run();
            networkTestCancel = null;
        }
    }

    private void openHost(ComputerDetails computer) {
        if (computer.state != ComputerDetails.State.ONLINE) {
            showHostActions(computer);
        } else if (computer.pairState != PairState.PAIRED) {
            doPair(computer);
        } else {
            doAppList(computer, false, false);
        }
    }

    private void showHostActions(ComputerDetails computer) {
        if (hostActions != null && hostActions.isShowing()) return;
        stopComputerUpdates();

        int status = switch (computer.state) {
            case ONLINE -> R.string.pcview_menu_header_online;
            case OFFLINE -> R.string.pcview_menu_header_offline;
            case UNKNOWN -> R.string.pcview_menu_header_unknown;
        };
        List<MenuAction> actions = new ArrayList<>();
        if (computer.state != ComputerDetails.State.ONLINE) {
            actions.add(new MenuAction(WOL_ID, getString(R.string.pcview_menu_send_wol)));
        } else if (computer.pairState != PairState.PAIRED) {
            actions.add(new MenuAction(PAIR_ID, getString(R.string.pcview_menu_pair_pc)));
        } else {
            if (computer.runningGameId != 0) {
                actions.add(new MenuAction(RESUME_ID, getString(R.string.applist_menu_resume)));
                actions.add(new MenuAction(QUIT_ID, getString(R.string.applist_menu_quit)));
            }
            actions.add(new MenuAction(FULL_APP_LIST_ID, getString(R.string.pcview_menu_app_list)));
        }
        actions.add(new MenuAction(TEST_NETWORK_ID, getString(R.string.pcview_menu_test_network)));
        actions.add(new MenuAction(VIEW_DETAILS_ID, getString(R.string.action_view_details)));
        actions.add(new MenuAction(DELETE_ID, getString(R.string.pcview_menu_delete_pc)));
        if (computer.state != ComputerDetails.State.ONLINE || computer.nvidiaServer) {
            actions.add(new MenuAction(GAMESTREAM_EOL_ID, getString(R.string.pcview_menu_eol)));
        }
        hostActions = MiuixPopups.menu(this, computer.name + " · " + getString(status),
                actions, action -> runHostAction(computer, action.getId()), this::startComputerUpdates);
    }

    private void doPair(final ComputerDetails computer) {
        if (computer.state == ComputerDetails.State.OFFLINE || computer.activeAddress == null) {
            Toast.makeText(PcView.this, getResources().getString(R.string.error_pc_offline), Toast.LENGTH_SHORT).show();
            return;
        }
        if (managerBinder == null) {
            Toast.makeText(PcView.this, getResources().getString(R.string.error_manager_not_running), Toast.LENGTH_LONG).show();
            return;
        }

        if (pairing) return;
        pairing = true;
        final ComputerManagerService.ComputerManagerBinder binder = managerBinder;
        stopComputerUpdates();
        Toast.makeText(PcView.this, getResources().getString(R.string.pairing), Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                NvHTTP httpConn;
                String message;
                boolean success = false;
                try {
                    // Stop updates and wait while pairing
                    binder.waitForPollingStopped();

                    httpConn = new NvHTTP(ServerHelper.getCurrentAddressFromComputer(computer),
                            computer.httpsPort, binder.getUniqueId(), computer.serverCert,
                            PlatformBinding.getCryptoProvider(PcView.this));
                    if (httpConn.getPairState() == PairState.PAIRED) {
                        // Don't display any toast, but open the app list
                        message = null;
                        success = true;
                    }
                    else {
                        final String pinStr = PairingManager.generatePinString();

                        // Spin the dialog off in a thread because it blocks
                        Dialog.displayDialog(PcView.this, getResources().getString(R.string.pair_pairing_title),
                                getResources().getString(R.string.pair_pairing_msg)+" "+pinStr+"\n\n"+
                                getResources().getString(R.string.pair_pairing_help), false);

                        PairingManager pm = httpConn.getPairingManager();
                        String deviceName = Settings.Global.getString(getContentResolver(), Settings.Global.DEVICE_NAME);
                        if (deviceName == null || deviceName.isBlank()) {
                            deviceName = Build.MODEL;
                        }
                        PairState pairState = pm.pair(httpConn.getServerInfo(true), pinStr, deviceName);
                        if (pairState == PairState.PIN_WRONG) {
                            message = getResources().getString(R.string.pair_incorrect_pin);
                        }
                        else if (pairState == PairState.FAILED) {
                            if (computer.runningGameId != 0) {
                                message = getResources().getString(R.string.pair_pc_ingame);
                            }
                            else {
                                message = getResources().getString(R.string.pair_fail);
                            }
                        }
                        else if (pairState == PairState.ALREADY_IN_PROGRESS) {
                            message = getResources().getString(R.string.pair_already_in_progress);
                        }
                        else if (pairState == PairState.PAIRED) {
                            // Just navigate to the app view without displaying a toast
                            message = null;
                            success = true;

                            // Pin this certificate for later HTTPS use
                            ComputerDetails paired = binder.getComputer(computer.uuid);
                            if (paired != null) paired.serverCert = pm.getPairedCert();

                            // Invalidate reachability information after pairing to force
                            // a refresh before reading pair state again
                            binder.invalidateStateForComputer(computer.uuid);
                        }
                        else {
                            // Should be no other values
                            message = null;
                        }
                    }
                } catch (UnknownHostException e) {
                    message = getResources().getString(R.string.error_unknown_host);
                } catch (FileNotFoundException e) {
                    message = getResources().getString(R.string.error_404);
                } catch (XmlPullParserException | IOException e) {
                    e.printStackTrace();
                    message = e.getMessage();
                }

                final String toastMessage = message;
                final boolean toastSuccess = success;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (managerBinder != binder || isFinishing() || isDestroyed()) return;
                        pairing = false;
                        Dialog.closeDialogs();
                        if (!inForeground) return;
                        if (toastMessage != null) {
                            Toast.makeText(PcView.this, toastMessage, Toast.LENGTH_LONG).show();
                        }

                        if (toastSuccess) {
                            // Open the app list after a successful pairing attempt
                            doAppList(computer, true, false);
                        }
                        else {
                            // Start polling again if we're still in the foreground
                            startComputerUpdates();
                        }
                    }
                });
            }
        }).start();
    }

    private void doWakeOnLan(final ComputerDetails computer) {
        if (computer.state == ComputerDetails.State.ONLINE) {
            Toast.makeText(PcView.this, getResources().getString(R.string.wol_pc_online), Toast.LENGTH_SHORT).show();
            return;
        }

        if (computer.macAddress == null) {
            Toast.makeText(PcView.this, getResources().getString(R.string.wol_no_mac), Toast.LENGTH_SHORT).show();
            return;
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                String message;
                try {
                    WakeOnLanSender.sendWolPacket(computer);
                    message = getResources().getString(R.string.wol_waking_msg);
                } catch (IOException e) {
                    message = getResources().getString(R.string.wol_fail);
                }

                final String toastMessage = message;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(PcView.this, toastMessage, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private void doAppList(ComputerDetails computer, boolean newlyPaired, boolean showHiddenGames) {
        if (computer.state == ComputerDetails.State.OFFLINE) {
            Toast.makeText(PcView.this, getResources().getString(R.string.error_pc_offline), Toast.LENGTH_SHORT).show();
            return;
        }
        if (managerBinder == null) {
            Toast.makeText(PcView.this, getResources().getString(R.string.error_manager_not_running), Toast.LENGTH_LONG).show();
            return;
        }

        Intent i = new Intent(this, AppView.class);
        i.putExtra(AppView.NAME_EXTRA, computer.name);
        i.putExtra(AppView.UUID_EXTRA, computer.uuid);
        i.putExtra(AppView.NEW_PAIR_EXTRA, newlyPaired);
        i.putExtra(AppView.SHOW_HIDDEN_APPS_EXTRA, showHiddenGames);
        startActivity(i);
    }

    private boolean runHostAction(ComputerDetails computer, int action) {
        switch (action) {
            case PAIR_ID:
                doPair(computer);
                return true;

            case WOL_ID:
                doWakeOnLan(computer);
                return true;

            case DELETE_ID:
                if (ActivityManager.isUserAMonkey()) {
                    LimeLog.info("Ignoring delete PC request from monkey");
                    return true;
                }
                UiHelper.displayDeletePcConfirmationDialog(this, computer, new Runnable() {
                    @Override
                    public void run() {
                        if (managerBinder == null) {
                            Toast.makeText(PcView.this, getResources().getString(R.string.error_manager_not_running), Toast.LENGTH_LONG).show();
                            return;
                        }
                        removeComputer(computer);
                    }
                }, null);
                return true;

            case FULL_APP_LIST_ID:
                doAppList(computer, false, true);
                return true;

            case RESUME_ID:
                if (managerBinder == null) {
                    Toast.makeText(PcView.this, getResources().getString(R.string.error_manager_not_running), Toast.LENGTH_LONG).show();
                    return true;
                }

                ServerHelper.doStart(this, new NvApp("app", computer.runningGameId, false), computer, managerBinder);
                return true;

            case QUIT_ID:
                if (managerBinder == null) {
                    Toast.makeText(PcView.this, getResources().getString(R.string.error_manager_not_running), Toast.LENGTH_LONG).show();
                    return true;
                }

                // Display a confirmation dialog first
                UiHelper.displayQuitConfirmationDialog(this, new Runnable() {
                    @Override
                    public void run() {
                        ServerHelper.doQuit(PcView.this, computer,
                                new NvApp("app", 0, false), managerBinder, null);
                    }
                }, null);
                return true;

            case VIEW_DETAILS_ID:
                Dialog.displayDialog(PcView.this, getResources().getString(R.string.title_details),
                        formatComputerDetails(computer), false);
                return true;

            case TEST_NETWORK_ID:
                if (networkTestCancel != null) networkTestCancel.run();
                networkTestCancel = ServerHelper.doNetworkTest(PcView.this);
                return true;

            case GAMESTREAM_EOL_ID:
                HelpLauncher.launchGameStreamEolFaq(PcView.this);
                return true;

            default:
                return false;
        }
    }

    private String formatComputerDetails(ComputerDetails computer) {
        StringBuilder details = new StringBuilder();
        appendSection(details, R.string.details_section_host);
        appendDetail(details, R.string.details_name, computer.name);
        appendDetail(details, R.string.details_status, getComputerStateLabel(computer.state));
        appendDetail(details, R.string.details_pair_state, getPairStateLabel(computer.pairState));
        appendDetail(details, R.string.details_server_type,
                computer.nvidiaServer ? getString(R.string.details_server_nvidia)
                        : getString(R.string.details_server_compatible));
        appendDetail(details, R.string.details_certificate,
                computer.serverCert != null ? getString(R.string.details_certificate_available)
                        : getString(R.string.details_certificate_missing));
        appendDetail(details, R.string.details_running_app,
                computer.runningGameId != 0 ? String.valueOf(computer.runningGameId) : null);
        appendDetail(details, R.string.details_client_id, computer.clientUniqueId);
        appendDetail(details, R.string.details_uuid, computer.uuid);
        appendSection(details, R.string.details_section_connection);
        appendDetail(details, R.string.details_active_address, computer.activeAddress);
        appendDetail(details, R.string.details_local_address, computer.localAddress);
        appendDetail(details, R.string.details_remote_address, computer.remoteAddress);
        appendDetail(details, R.string.details_ipv6_address, computer.ipv6Address);
        appendDetail(details, R.string.details_manual_address, computer.manualAddress);
        appendDetail(details, R.string.details_mac_address, computer.macAddress);
        appendDetail(details, R.string.details_https_port, computer.httpsPort > 0 ? String.valueOf(computer.httpsPort) : null);
        appendDetail(details, R.string.details_external_port, computer.externalPort > 0 ? String.valueOf(computer.externalPort) : null);
        return details.toString().trim();
    }

    private void appendSection(StringBuilder builder, int title) {
        if (builder.length() > 0) builder.append('\n');
        builder.append(getString(title)).append('\n');
    }

    private void appendDetail(StringBuilder builder, int label, Object value) {
        if (value == null || String.valueOf(value).isBlank()) return;
        builder.append(getString(label)).append("：").append(value).append('\n');
    }

    private String getComputerStateLabel(ComputerDetails.State state) {
        if (state == ComputerDetails.State.ONLINE) return getString(R.string.pcview_menu_header_online);
        if (state == ComputerDetails.State.OFFLINE) return getString(R.string.pcview_menu_header_offline);
        return getString(R.string.pcview_menu_header_unknown);
    }

    private String getPairStateLabel(PairState state) {
        if (state == PairState.PAIRED) return getString(R.string.details_paired);
        if (state == PairState.NOT_PAIRED) return getString(R.string.details_not_paired);
        return getString(R.string.details_pair_unknown);
    }
    
    private void removeComputer(ComputerDetails details) {
        managerBinder.removeComputer(details);

        new DiskAssetLoader(this).deleteAssetsForComputer(details.uuid);

        // Delete hidden games preference value
        getSharedPreferences(AppView.HIDDEN_APPS_PREF_FILENAME, MODE_PRIVATE)
                .edit()
                .remove(details.uuid)
                .apply();

        for (int i = 0; i < pcGridAdapter.getCount(); i++) {
            ComputerObject computer = pcGridAdapter.getItem(i);

            if (details.equals(computer.details)) {
                // Disable or delete shortcuts referencing this PC
                shortcutHelper.disableComputerShortcut(details,
                        getResources().getString(R.string.scut_deleted_pc));

                pcGridAdapter.removeComputer(computer);
                pcGridAdapter.notifyChanged();


                break;
            }
        }
    }
    
    private void updateComputer(ComputerDetails details) {
        if (managerBinder != null) details.clientUniqueId = managerBinder.getUniqueId();
        ComputerObject existingEntry = null;

        for (int i = 0; i < pcGridAdapter.getCount(); i++) {
            ComputerObject computer = pcGridAdapter.getItem(i);

            // Check if this is the same computer
            if (details.uuid.equals(computer.details.uuid)) {
                existingEntry = computer;
                break;
            }
        }

        if (existingEntry != null) {
            // Replace the information in the existing entry
            existingEntry.details = details;
        }
        else {
            // Add a new entry
            pcGridAdapter.addComputer(new ComputerObject(details));

        }

        // Notify the view that the data has changed
        pcGridAdapter.notifyChanged();
    }

    public static class ComputerObject {
        public ComputerDetails details;

        public ComputerObject(ComputerDetails details) {
            if (details == null) {
                throw new IllegalArgumentException("details must not be null");
            }
            this.details = details;
        }

        @Override
        public String toString() {
            return details.name;
        }
    }
}
