package com.limelight;

import com.limelight.binding.PlatformBinding;
import com.limelight.binding.input.ControllerHandler;
import com.limelight.display.ImmersiveModeController;
import com.limelight.display.StreamDisplayController;
import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.binding.input.capture.AndroidNativePointerCaptureProvider;
import com.limelight.binding.input.capture.InputCaptureProvider;
import com.limelight.binding.input.driver.UsbDriverService;
import com.limelight.binding.input.touch.StylusHandler;
import com.limelight.binding.input.touch.TouchEventMapper;
import com.limelight.binding.input.virtual_keyboard.KeyboardInputSource;
import com.limelight.binding.input.virtual_keyboard.VirtualMouseBinding;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.binding.video.PerfOverlayListener;
import com.limelight.binding.video.PerformanceMetric;
import com.limelight.nvstream.ConnectionStage;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.NvConnectionListener;
import com.limelight.nvstream.StreamConfiguration;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.PreferenceConfiguration.BackgroundStreamBehavior;
import com.limelight.preferences.StreamDisplaySettings;
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode;
import com.limelight.streaming.StreamConfigFactory;
import com.limelight.streaming.StreamLaunchController;
import com.limelight.streaming.StreamStatisticsReporter;
import com.limelight.streaming.StreamConnectionErrorHandler;
import com.limelight.streaming.StreamNotificationController;
import com.limelight.streaming.StreamSession;
import com.limelight.streaming.StreamSessionSettings;
import com.limelight.streaming.StreamTouchDispatcher;
import com.limelight.streaming.StreamInputCaptureController;
import com.limelight.streaming.StreamReconnectController;
import com.limelight.streaming.BackgroundStreamController;
import com.limelight.streaming.StreamNetworkMonitor;
import com.limelight.streaming.StreamMouseHandler;
import com.limelight.streaming.StreamMouseButtons;
import com.limelight.streaming.StreamKeyboardHandler;
import com.limelight.streaming.StreamInputState;
import com.limelight.streaming.VirtualInputController;
import com.limelight.streaming.StreamMenuController;
import com.limelight.streaming.StreamPerformanceController;
import com.limelight.ui.StreamView;
import com.limelight.ui.StreamZoomGestureView;
import com.limelight.ui.components.StreamConnectionScreen;
import com.limelight.ui.state.StreamAction;
import com.limelight.utils.Dialog;
import com.limelight.utils.ShortcutHelper;
import com.limelight.utils.UiHelper;

import android.annotation.SuppressLint;
import com.limelight.utils.LocalizedActivity;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.hardware.input.InputManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.os.Build;
import android.os.Bundle;
import androidx.core.os.BundleCompat;
import android.os.IBinder;
import android.os.SystemClock;
import android.system.OsConstants;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.View.OnGenericMotionListener;
import android.view.View.OnSystemUiVisibilityChangeListener;
import android.view.View.OnTouchListener;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.Locale;

public class Game extends LocalizedActivity implements
        OnGenericMotionListener, OnTouchListener, NvConnectionListener,
        OnSystemUiVisibilityChangeListener, StreamView.InputCallbacks,
        PerfOverlayListener, View.OnKeyListener {

    private StreamTouchDispatcher touchInput;
    private StreamInputCaptureController capture;
    private static final String STATE_RETRY_QUERY = "RetryQuery";
    private boolean retryQuery;
    private static final String STATE_RECONNECT_ATTEMPT = "ReconnectAttempt";
    private static final String STATE_SAFE_AUDIO = "SafeAudio";
    private boolean safeAudio;
    private static final String STATE_STREAM_INTENT = "StreamIntent";

    private ControllerHandler controllerHandler;
    private KeyboardTranslator keyboardTranslator;
    private StreamInputState inputState;
    private StreamMouseHandler mouseInput;
    private StreamKeyboardHandler keyboardInput;
    private final VirtualInputController virtualInput = new VirtualInputController(this, this::sendVirtualBinding);

    private PreferenceConfiguration prefConfig;
    private SharedPreferences tombstonePrefs;

    private NvConnection conn;

    private StreamConnectionScreen connectionScreen;
    private boolean displayedFailureDialog = false;

    private boolean resumed;
    private final BackgroundStreamController background = new BackgroundStreamController(this);
    private final StreamNetworkMonitor networkMonitor = new StreamNetworkMonitor(this);
    private boolean replacingStream;
    private boolean recreatingStream;
    private StreamSessionSettings sessionSettings;
    private int streamBitrateKbps;
    private boolean disconnectRequested;
    private final StreamReconnectController retry = new StreamReconnectController(this,
            () -> resumed && !recreatingStream && !disconnectRequested && !isFinishing() && !isDestroyed(),
            this::recreateForReconnect);
    private final StreamSession session = new StreamSession(this, background, networkMonitor,
            () -> recreatingStream || replacingStream, () -> !disconnectRequested && !isFinishing(),
            this::canKeepStreamConnected, this::onSurfaceLost);

    private String pcName;
    private String appName;
    private NvApp app;
    private StreamDisplayController streamDisplay;
    private final ImmersiveModeController immersiveMode = new ImmersiveModeController(this);

    private InputCaptureProvider inputCaptureProvider;

    private StreamMenuController menu;

    private boolean restoreInputAfterStreamMenu;

    private StreamView streamView;
    private StreamZoomGestureView streamZoomGestures;

    private StreamNotificationController notifications;
    private StreamConnectionErrorHandler connectionErrors;
    private StreamPerformanceController performance;
    private long streamStartedAt;
    private boolean usingMobileBitrate;

    private MediaCodecDecoderRenderer decoderRenderer;
    private boolean reportedCrash;

    private boolean usbDriverBound;
    private ServiceConnection usbDriverServiceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
            UsbDriverService.UsbDriverBinder binder = (UsbDriverService.UsbDriverBinder) iBinder;
            binder.setListener(controllerHandler);
            binder.start(prefConfig.bindAllUsb);
        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
        }
    };

    public static final String EXTRA_HOST = "Host";
    public static final String EXTRA_PORT = "Port";
    public static final String EXTRA_HTTPS_PORT = "HttpsPort";
    public static final String EXTRA_APP_NAME = "AppName";
    public static final String EXTRA_APP_ID = "AppId";
    public static final String EXTRA_UNIQUEID = "UniqueId";
    public static final String EXTRA_PC_UUID = "UUID";
    public static final String EXTRA_PC_NAME = "PcName";
    public static final String EXTRA_APP_HDR = "HDR";
    public static final String EXTRA_SERVER_CERT = "ServerCert";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            retryQuery = savedInstanceState.getBoolean(STATE_RETRY_QUERY);
            retry.restore(savedInstanceState.getInt(STATE_RECONNECT_ATTEMPT));
            safeAudio = savedInstanceState.getBoolean(STATE_SAFE_AUDIO);
            Intent streamIntent = BundleCompat.getParcelable(savedInstanceState, STATE_STREAM_INTENT, Intent.class);
            if (streamIntent != null) {
                setIntent(streamIntent);
            }
        }

        // We don't want a title bar
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        immersiveMode.install(this);

        // Change volume button behavior
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        // Inflate the content
        setContentView(R.layout.activity_game);

        showConnectionScreen(retry.attempt());

        sessionSettings = StreamSessionSettings.restore(this, savedInstanceState, getIntent().getStringExtra(EXTRA_PC_UUID));
        prefConfig = sessionSettings.getPreferences();
        tombstonePrefs = Game.this.getSharedPreferences("DecoderTombstone", 0);

        streamDisplay = new StreamDisplayController(this, prefConfig);
        streamDisplay.configureWindow();

        // Listen for non-touch events on the game surface
        streamView = findViewById(R.id.surfaceView);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                prefConfig.backgroundStreamBehavior.keepsConnection()) {
            streamView.setSurfaceLifecycle(SurfaceView.SURFACE_LIFECYCLE_FOLLOWS_ATTACHMENT);
        }
        streamZoomGestures = findViewById(R.id.streamZoomGestures);
        streamZoomGestures.bind(streamView);
        sessionSettings.restoreZoom(streamView, streamZoomGestures);
        menu = new StreamMenuController(this, streamView, streamZoomGestures,
                () -> session.isConnected() && !isFinishing() && !virtualInput.isEditing());
        streamView.setOnGenericMotionListener(this);
        streamView.setOnKeyListener(this);
        streamView.setInputCallbacks(this);

        // Listen for touch events on the background touch view to enable trackpad mode
        // to work on areas outside of the StreamView itself. We use a separate View
        // for this rather than just handling it at the Activity level, because that
        // allows proper touch splitting, which the OSC relies upon.
        View backgroundTouchView = findViewById(R.id.backgroundTouchView);
        backgroundTouchView.setOnTouchListener(this);

        // Request unbuffered input event dispatching for all input classes we handle here.
        // Without this, input events are buffered to be delivered in lock-step with VBlank,
        // artificially increasing input latency while streaming.
        streamView.requestUnbufferedDispatch(
                InputDevice.SOURCE_CLASS_BUTTON | // Keyboards
                InputDevice.SOURCE_CLASS_JOYSTICK | // Gamepads
                InputDevice.SOURCE_CLASS_POINTER | // Touchscreens and mice (w/o pointer capture)
                InputDevice.SOURCE_CLASS_POSITION | // Touchpads
                InputDevice.SOURCE_CLASS_TRACKBALL // Mice (pointer capture)
        );
        backgroundTouchView.requestUnbufferedDispatch(
                InputDevice.SOURCE_CLASS_BUTTON | // Keyboards
                InputDevice.SOURCE_CLASS_JOYSTICK | // Gamepads
                InputDevice.SOURCE_CLASS_POINTER | // Touchscreens and mice (w/o pointer capture)
                InputDevice.SOURCE_CLASS_POSITION | // Touchpads
                InputDevice.SOURCE_CLASS_TRACKBALL // Mice (pointer capture)
        );

        notifications = new StreamNotificationController(this, session, prefConfig.disableWarnings);
        connectionErrors = new StreamConnectionErrorHandler(this, streamView, () -> replacingStream);

        inputCaptureProvider = new AndroidNativePointerCaptureProvider(this, findViewById(R.id.surfaceView));
        capture = new StreamInputCaptureController(this, streamView, inputCaptureProvider, virtualInput,
                this::releaseCapturedInput, () -> resumed && session.isConnected() && !ignoreConnectionFailure()
                && hasWindowFocus() && !recreatingStream && !isMenuOpen() && !virtualInput.hasInputSurface());

        streamView.setOnCapturedPointerListener(new View.OnCapturedPointerListener() {
            @Override
            public boolean onCapturedPointer(View view, MotionEvent motionEvent) {
                return handleMotionEvent(view, motionEvent);
            }
        });

        // Warn the user if they're on a metered connection
        ConnectivityManager connMgr = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connMgr.isActiveNetworkMetered()) {
            displayTransientMessage(getResources().getString(R.string.conn_metered));
        }

        networkMonitor.acquireWifiLocks();

        appName = Game.this.getIntent().getStringExtra(EXTRA_APP_NAME);
        pcName = Game.this.getIntent().getStringExtra(EXTRA_PC_NAME);

        String host = Game.this.getIntent().getStringExtra(EXTRA_HOST);
        int port = Game.this.getIntent().getIntExtra(EXTRA_PORT, NvHTTP.DEFAULT_HTTP_PORT);
        int httpsPort = Game.this.getIntent().getIntExtra(EXTRA_HTTPS_PORT, 0); // 0 is treated as unknown
        int appId = Game.this.getIntent().getIntExtra(EXTRA_APP_ID, StreamConfiguration.INVALID_APP_ID);
        String uniqueId = Game.this.getIntent().getStringExtra(EXTRA_UNIQUEID);
        boolean appSupportsHdr = Game.this.getIntent().getBooleanExtra(EXTRA_APP_HDR, false);
        byte[] derCertData = Game.this.getIntent().getByteArrayExtra(EXTRA_SERVER_CERT);

        app = new NvApp(appName != null ? appName : "app", appId, appSupportsHdr);

        X509Certificate serverCert = null;
        try {
            if (derCertData != null) {
                serverCert = (X509Certificate) CertificateFactory.getInstance("X.509")
                        .generateCertificate(new ByteArrayInputStream(derCertData));
            }
        } catch (CertificateException e) {
            e.printStackTrace();
        }

        if (appId == StreamConfiguration.INVALID_APP_ID) {
            finish();
            return;
        }

        StreamLaunchController launch = new StreamLaunchController(this, prefConfig, this, error -> {
            // Persist before the decoder thread terminates the process.
            boolean saved = tombstonePrefs.edit().putInt("CrashCount", tombstonePrefs.getInt("CrashCount", 0) + 1).commit();
            if (!saved) LimeLog.warning("Failed to persist decoder crash count");
            reportedCrash = true;
        }, tombstonePrefs.getInt("CrashCount", 0), connMgr.isActiveNetworkMetered());
        decoderRenderer = launch.decoder();
        performance = new StreamPerformanceController(this, prefConfig, decoderRenderer);
        StreamConfigFactory configFactory = launch.configFactory();

        // Set to the optimal mode for streaming
        float displayRefreshRate = streamDisplay.prepareDisplayForRendering(streamView);
        LimeLog.info("Display refresh rate: "+displayRefreshRate);

        usingMobileBitrate = prefConfig.usesMobileBitrate(this);
        StreamConfiguration config = configFactory.create(app, displayRefreshRate, usingMobileBitrate);
        streamBitrateKbps = config.getBitrate();

        // Initialize the connection
        conn = new NvConnection(getApplicationContext(),
                new ComputerDetails.AddressTuple(host, port),
                httpsPort, uniqueId, config,
                PlatformBinding.getCryptoProvider(this), serverCert,
                retry.attempt() == 0 ? NvConnection.LaunchMode.INITIAL :
                        retryQuery ? NvConnection.LaunchMode.RETRY_QUERY : NvConnection.LaunchMode.RESUME);
        TouchEventMapper mapper = new TouchEventMapper(streamView);
        StreamMouseButtons mouseButtons = new StreamMouseButtons(conn);
        touchInput = new StreamTouchDispatcher(conn, mouseButtons, streamView, prefConfig, mapper, this::toggleKeyboard);

        controllerHandler = new ControllerHandler(this, conn, mouseButtons, prefConfig);
        keyboardTranslator = new KeyboardTranslator() {
            @Override
            public void onInputDeviceRemoved(int deviceId) {
                super.onInputDeviceRemoved(deviceId);
                keyboardInput.removeDevice(deviceId);
                mouseInput.removeDevice(deviceId);
                inputState.removeDevice(deviceId);
            }
        };
        inputState = new StreamInputState(conn, keyboardTranslator, mouseButtons);
        mouseInput = new StreamMouseHandler(conn, inputState, streamView, prefConfig, inputCaptureProvider,
                new StylusHandler(conn, mapper), virtualInput);
        keyboardInput = new StreamKeyboardHandler(conn, keyboardTranslator, inputState, controllerHandler,
                virtualInput, prefConfig, capture::isGrabbed, this::handleShortcut);

        InputManager inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
        inputManager.registerInputDeviceListener(keyboardTranslator, null);


        virtualInput.attach((FrameLayout) streamView.getParent(), controllerHandler, prefConfig,
                sessionSettings.getBindingsVisible());

        if (prefConfig.usbDriver) {
            // Start the USB driver
            usbDriverBound = bindService(new Intent(this, UsbDriverService.class),
                    usbDriverServiceConnection, Service.BIND_AUTO_CREATE);
        }

        if (!decoderRenderer.isAvcSupported()) {
            dismissConnectionScreen();

            // If we can't find an AVC decoder, we can't proceed
            Dialog.displayDialog(this, getResources().getString(R.string.conn_error_title),
                    "This device or ROM doesn't support hardware accelerated H.264 playback.", true);
            return;
        }

        // The connection will be started when the surface gets created
        session.attach(streamView.getHolder(), streamDisplay, conn, decoderRenderer, prefConfig);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        // Set requested orientation for possible new screen size
        if (streamDisplay != null) streamDisplay.setPreferredOrientationForCurrentDisplay();

        virtualInput.refreshOnScreenControlsLayout();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);

        // With Android native pointer capture, capture is lost when focus is lost,
        // so it must be requested again when focus is regained.
        inputCaptureProvider.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            if (capture != null) capture.scheduleInitialCapture();
            if (menu != null) menu.openStreamKeyboardIfFocused();
        } else {
            releaseCapturedInput();
        }
    }

    @Override
    public void onMultiWindowModeChanged(boolean isInMultiWindowMode) {
        super.onMultiWindowModeChanged(isInMultiWindowMode);

        immersiveMode.setMultiWindow(isInMultiWindowMode);
    }

    @Override
    protected void onDestroy() {
        dismissConnectionScreen();
        immersiveMode.dispose();
        retry.pause();
        stopConnection();
        super.onDestroy();

        if (controllerHandler != null) {
            controllerHandler.destroy();
        }
        if (keyboardTranslator != null) {
            InputManager inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
            inputManager.unregisterInputDeviceListener(keyboardTranslator);
        }

        networkMonitor.releaseWifiLocks();

        if (usbDriverBound) {
            // Unbind from the discovery service
            unbindService(usbDriverServiceConnection);
        }

        // Destroy the capture provider
        if (inputCaptureProvider != null) {
            inputCaptureProvider.destroy();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Game is singleTask. A new explicit launch replaces any retained stream.
        replacingStream = true;
        retry.pause();
        setIntent(intent);
        stopConnection();
        recreate();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putParcelable(STATE_STREAM_INTENT, getIntent());
        if (!replacingStream && !disconnectRequested && !displayedFailureDialog) {
            sessionSettings.save(state);
            state.putBoolean(STATE_RETRY_QUERY, retryQuery);
            state.putBoolean(STATE_SAFE_AUDIO, safeAudio);
            state.putInt(STATE_RECONNECT_ATTEMPT, retry.savedAttempt(session.isConnected() &&
                    prefConfig.backgroundStreamBehavior != BackgroundStreamBehavior.DISCONNECT));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        session.resume(restoreInput -> {
            controllerHandler.setStreamInputSuspended(false);
            controllerHandler.enableSensors();
            capture.setGrabbed(restoreInput);
            virtualInput.refreshOnScreenControlsLayout();
        });
        if (capture != null) capture.scheduleInitialCapture();
        scheduleReconnect();
    }

    @Override
    protected void onPause() {
        resumed = false;
        sessionSettings.capture(virtualInput.bindingsVisible(), streamView, streamZoomGestures);
        releaseCapturedInput();
        retry.pause();
        virtualInput.releaseFullKeyboardKeys();
        if (isFinishing()) {
            // Stop any further input device notifications before we lose focus (and pointer capture)
            if (controllerHandler != null) {
                controllerHandler.stop();
            }

            // Ungrab input to prevent further input device notifications
            capture.setGrabbed(false);
        }

        super.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (recreatingStream) {
            stopConnection();
            return;
        }
        if (canKeepStreamConnected()) {
            boolean restoreInput = capture.grabbedBeforeBackground(isMenuOpen(), restoreInputAfterStreamMenu);
            dismissStreamMenu();
            releaseStreamInput();
            controllerHandler.setStreamInputSuspended(true);
            controllerHandler.disableSensors();
            capture.setGrabbed(false);
            session.enterBackground(restoreInput);
            return;
        }
        if (prefConfig.backgroundStreamBehavior == BackgroundStreamBehavior.DISCONNECT && !replacingStream) {
            retry.cancel();
        }
        retainStreamForReturn();

        dismissStreamMenu();
        dismissConnectionScreen();
        Dialog.closeDialogs();

        virtualInput.hideControls();

        if (retry.pending() || replacingStream) {
            stopConnection();
            return;
        }

        if (conn != null) {
            int videoFormat = decoderRenderer.getActiveVideoFormat();

            displayedFailureDialog = true;
            stopConnection();

            if (prefConfig.enableLatencyToast) {
                StreamStatisticsReporter.showLatency(this, decoderRenderer, videoFormat);
            }

            // Clear the tombstone count if we terminated normally
            if (!reportedCrash && tombstonePrefs.getInt("CrashCount", 0) != 0) {
                tombstonePrefs.edit()
                        .putInt("CrashCount", 0)
                        .putInt("LastNotifiedCrashCount", 0)
                        .apply();
            }
        }

        finish();
    }

    private void handleShortcut(int specialKeyCode) {
        switch (specialKeyCode) {
            // Toggle input grab
            case KeyEvent.KEYCODE_Z:
                capture.scheduleToggle();
                break;

            // Quit
            case KeyEvent.KEYCODE_Q:
                finish();
                break;

            // Run after this key-up has been sent to the host.
            case KeyEvent.KEYCODE_M:
                streamView.post(Game.this::showStreamMenu);
                break;

            // Toggle cursor visibility
            case KeyEvent.KEYCODE_C:
                capture.toggleCursor();
                break;

            default:
                break;
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return handleKeyDown(event) || super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean handleKeyDown(KeyEvent event) {
        return keyboardInput != null && keyboardInput.handleKeyDown(event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        return handleKeyUp(event) || super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean handleKeyUp(KeyEvent event) {
        return keyboardInput != null && keyboardInput.handleKeyUp(event);
    }

    @Override
    public boolean onKeyMultiple(int keyCode, int repeatCount, KeyEvent event) {
        return handleKeyMultiple(event) || super.onKeyMultiple(keyCode, repeatCount, event);
    }

    private boolean handleKeyMultiple(KeyEvent event) {
        return keyboardInput != null && keyboardInput.handleKeyMultiple(event);
    }

    private void toggleKeyboard() {
        LimeLog.info("Toggling keyboard overlay");
        InputMethodManager inputManager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        inputManager.toggleSoftInput(0, 0);
    }

    @Override
    public void onBackPressed() {
        if (virtualInput.isEditing()) {
            super.onBackPressed();
        } else if (virtualInput.hasFullKeyboard()) {
            virtualInput.closeFullKeyboard();
        } else if (isMenuOpen()) {
            menu.onBackPressed();
        } else if (session.isConnected()) {
            showStreamMenu();
        } else {
            super.onBackPressed();
        }
    }

    private boolean isMenuOpen() {
        return menu != null && menu.isOpen();
    }

    private void showStreamMenu() {
        if (!session.isConnected() || isFinishing() || isDestroyed() ||
                isMenuOpen() || virtualInput.hasInputSurface() || !hasWindowFocus()) {
            return;
        }

        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(streamView.getWindowToken(), 0);
        releaseStreamInput();
        controllerHandler.setStreamInputSuspended(true);
        controllerHandler.disableSensors();
        restoreInputAfterStreamMenu = capture.isGrabbed();
        capture.setGrabbed(false);

        menu.show(appName, prefConfig, performance, virtualInput, touchInput.activeMode(), touchInput.isNativeSupported(),
                streamBitrateKbps, conn.isAdaptiveBitrateSupported(), this::applyStreamDisplaySettings,
                touchInput::configure, codes -> {
                    if (canRestoreStreamInput() && keyboardInput != null) keyboardInput.sendKeyCombination(codes);
                }, () -> disconnectRequested = true, this::onStreamMenuClosed);
    }

    private void applyStreamDisplaySettings(StreamDisplaySettings settings) {
        if (!session.isConnected() || ignoreConnectionFailure()) return;
        // The Activity can be paused while the sidebar is sliding out.
        if (!retry.reconnectNow(() -> settings.applyTo(prefConfig, usingMobileBitrate))) {
            restoreStreamInputAfterMenu();
        }
    }

    private boolean canRestoreStreamInput() {
        return session.isConnected() && !isFinishing() && !isDestroyed();
    }

    private void onStreamMenuClosed(StreamAction action) {
        if (!session.isConnected() || isFinishing() || isDestroyed()) {
            return;
        }

        if (action == StreamAction.Disconnect) {
            stopConnection();
            finish();
            return;
        }
        if (action == StreamAction.ApplyDisplay) {
            return;
        }

        if (action == StreamAction.EditVirtualKeyboard) {
            virtualInput.editBindings(restoreInputAfterStreamMenu && !capture.isCursorVisible(),
                    this::canRestoreStreamInput, this::restoreStreamInputAfterMenu);
            return;
        }
        if (action == StreamAction.FullKeyboard) {
            virtualInput.openFullKeyboard((code, down) -> {
                if (session.isConnected()) keyboardInput.sendVirtualKey(code, down);
            }, () -> {
                if (canRestoreStreamInput()) restoreStreamInputAfterMenu();
            });
            return;
        }
        restoreStreamInputAfterMenu();
        menu.afterInputRestored(action);
    }

    private void restoreStreamInputAfterMenu() {
        controllerHandler.setStreamInputSuspended(false);
        controllerHandler.enableSensors();
        capture.setGrabbed(restoreInputAfterStreamMenu);
    }

    private void dismissStreamMenu() {
        virtualInput.suspendInputSurfaces();
        if (menu != null) menu.dismiss();
    }

    private void resetForwardedInput() {
        if (capture != null) capture.cancelPendingTasks();
        if (keyboardInput != null) keyboardInput.resetModifiers();
        if (inputState != null) inputState.releaseAll();
        if (mouseInput != null) mouseInput.resetButtons();
    }

    private void releaseCapturedInput() {
        virtualInput.releaseBindings();
        resetForwardedInput();
        if (touchInput != null) touchInput.cancelAll();
    }

    private void releaseStreamInput() {
        virtualInput.releaseBindings();
        touchInput.cancelAll();
        // Cancel split touch targets such as the on-screen controls too.
        long now = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, -1, -1, 0);
        ((FrameLayout) streamView.getParent()).dispatchTouchEvent(cancel);
        cancel.recycle();
        resetForwardedInput();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) {
            virtualInput.setSource(KeyboardInputSource.Touch);
        }
        return super.dispatchTouchEvent(event);
    }

    private void sendVirtualBinding(int code, boolean down) {
        if (!session.isConnected() || (down && (isMenuOpen() || virtualInput.hasInputSurface() ||
                !hasWindowFocus()))) return;
        VirtualMouseBinding mouse = VirtualMouseBinding.fromCode(code);
        if (mouse != null) {
            if (mouse.getButton() != 0) {
                inputState.sendVirtualMouseButton(mouse.getButton(), down);
            } else if (down) {
                conn.sendMouseScroll((byte) (mouse.getScroll() * prefConfig.virtualWheelDistance));
            }
            return;
        }
        keyboardInput.sendVirtualKey(code, down);
    }

    // Returns true if the event was consumed
    // NB: View is only present if called from a view callback
    private boolean handleMotionEvent(View view, MotionEvent event) {
        // Pass through mouse/touch/joystick input if we're not grabbing
        if (!capture.isGrabbed()) {
            return false;
        }

        int eventSource = event.getSource();
        int deviceSources = event.getDevice() != null ? event.getDevice().getSources() : 0;
        if ((eventSource & InputDevice.SOURCE_CLASS_JOYSTICK) != 0) {
            if (controllerHandler.handleMotionEvent(event)) {
                virtualInput.setSource(KeyboardInputSource.Gamepad);
                return true;
            }
        }
        else if ((deviceSources & InputDevice.SOURCE_CLASS_JOYSTICK) != 0 && controllerHandler.tryHandleTouchpadEvent(event)) {
            virtualInput.setSource(KeyboardInputSource.Gamepad);
            return true;
        }
        else if ((eventSource & InputDevice.SOURCE_CLASS_POINTER) != 0 ||
                 (eventSource & InputDevice.SOURCE_CLASS_POSITION) != 0 ||
                 eventSource == InputDevice.SOURCE_MOUSE_RELATIVE)
        {
            if (prefConfig.touchscreenMode == TouchscreenMode.DISABLED) {
                return true;
            }
            // This case is for mice and non-finger touch devices
            if (eventSource == InputDevice.SOURCE_MOUSE ||
                    (eventSource & InputDevice.SOURCE_CLASS_POSITION) != 0 || // SOURCE_TOUCHPAD
                    eventSource == InputDevice.SOURCE_MOUSE_RELATIVE ||
                    (event.getPointerCount() >= 1 &&
                            (event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE ||
                                    event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS ||
                                    event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER)) ||
                    eventSource == 12290) // 12290 = Samsung DeX mode desktop mouse
            {
                return mouseInput.handle(view, event);
            }
            return virtualInput.isConfiguringControls() || touchInput.handle(view, event);
        }

        // Unknown class
        return false;
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        return handleMotionEvent(null, event) || super.onGenericMotionEvent(event);

    }

    @Override
    public boolean onGenericMotion(View view, MotionEvent event) {
        return handleMotionEvent(view, event);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouch(View view, MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            // Tell the OS not to buffer input events for us
            //
            // NB: This is still needed even when we call the newer requestUnbufferedDispatch()!
            view.requestUnbufferedDispatch(event);
        }

        return handleMotionEvent(view, event);
    }

    @Override
    public void stageStarting(final String stage) {
        runOnUiThread(() -> {
            if (connectionScreen != null && session.isConnecting() && !retry.pending()) {
                connectionScreen.setMessage(getString(R.string.conn_starting) + " " + stage);
            }
        });
    }

    @Override
    public void stageComplete(ConnectionStage stage) {
        runOnUiThread(() -> {
            if (connectionScreen != null && session.isConnecting() && !retry.pending()) {
                connectionScreen.advance(stage);
            }
        });
    }

    private void stopConnection() {
        dismissStreamMenu();
        if (capture != null) capture.cancelPendingTasks();
        session.stop(this::releaseConnectionInput, () -> controllerHandler.stop());
    }

    private void releaseConnectionInput() {
        if (session.isConnected()) {
            releaseStreamInput();
            capture.setGrabbed(false);
        }
        virtualInput.hideBindings();
        if (touchInput != null) {
            touchInput.cancelAll();
            touchInput.setNativeSupported(false);
        }
    }

    private void retainStreamForReturn() {
        if (prefConfig.backgroundStreamBehavior == BackgroundStreamBehavior.DISCONNECT ||
                ignoreConnectionFailure() || retry.pending()) return;
        if (!session.isConnected() && !session.isConnecting()) return;
        retry.retain(session.isConnected());
        if (session.isConnecting()) {
            // Stop first so that the worker cannot start a launch between checking and retrying.
            stopConnection();
            retryQuery = conn.canRetryQueryAfterStop();
        }
    }

    private void showConnectionScreen(int attempt) {
        connectionScreen = new StreamConnectionScreen(this, getIntent().getStringExtra(EXTRA_PC_UUID),
                getIntent().getIntExtra(EXTRA_APP_ID, StreamConfiguration.INVALID_APP_ID),
                getString(attempt == 0 ? R.string.conn_establishing_title : R.string.miuix_reconnecting_title),
                attempt == 0 ? getString(R.string.conn_establishing_msg) :
                        getString(R.string.miuix_reconnect_attempt, attempt, StreamReconnectController.MAX_RECONNECT_ATTEMPTS),
                this::cancelConnection);
    }

    private void dismissConnectionScreen() {
        if (connectionScreen != null) {
            connectionScreen.dismiss();
            connectionScreen = null;
        }
    }

    private void scheduleReconnect() {
        retry.schedule(attempt -> {
            if (connectionScreen == null) showConnectionScreen(attempt);
        });
    }

    private void recreateForReconnect() {
        // The old Activity loses its surface during recreation, even with background disconnect enabled.
        recreatingStream = true;
        retry.pause();
        dismissConnectionScreen();
        stopConnection();
        recreate();
    }

    private void cancelConnection() {
        disconnectRequested = true;
        retry.cancel();
        stopConnection();
        finish();
    }

    public boolean useSafeAudio() {
        return safeAudio;
    }

    public void recoverAudio() {
        runOnUiThread(() -> {
            if (ignoreConnectionFailure() || recreatingStream || retry.pending()) return;
            if (safeAudio) {
                stageFailed("audio stream establishment", 0, -2);
                stopConnection();
                return;
            }
            // Codec changes require a fresh ANNOUNCE. Keep this override local to this Game.
            safeAudio = true;
            retryQuery = false;
            retry.retain(true);
            dismissConnectionScreen();
            stopConnection();
            scheduleReconnect();
        });
    }

    private boolean retryConnection() {
        if (!prefConfig.autoReconnect ||
                (!resumed && prefConfig.backgroundStreamBehavior == BackgroundStreamBehavior.DISCONNECT)) {
            return false;
        }
        if (!retry.planRetry(session.isConnected(), streamStartedAt)) return false;
        dismissConnectionScreen();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        stopConnection();
        scheduleReconnect();
        return true;
    }

    private boolean canKeepStreamConnected() {
        return session.isConnected() && !ignoreConnectionFailure() &&
                prefConfig.backgroundStreamBehavior.keepsConnection();
    }

    private boolean ignoreConnectionFailure() {
        return session.isStopped() || displayedFailureDialog || disconnectRequested || replacingStream ||
                isFinishing() || isDestroyed();
    }

    @Override
    public void stageFailed(final String stage, final int portFlags, final int errorCode) {
        runOnUiThread(() -> {
            if (ignoreConnectionFailure()) {
                return;
            }
            if (errorCode == com.limelight.binding.audio.AndroidAudioRenderer.OUTPUT_UNAVAILABLE
                    && "audio stream establishment".equals(stage) && !safeAudio) {
                recoverAudio();
                return;
            }
            retryQuery = errorCode == NvConnection.QUERY_NETWORK_ERROR;
            if (StreamReconnectController.canRetryStage(retry.attempt(), stage, portFlags, errorCode)
                    && retryConnection()) {
                return;
            }
            displayedFailureDialog = true;
            dismissConnectionScreen();
            connectionErrors.stageFailed(stage, portFlags, errorCode);
        });
    }

    @Override
    public void connectionTerminated(final int errorCode) {
        runOnUiThread(() -> {
            if (ignoreConnectionFailure()) {
                return;
            }
            if ((session.isConnected() || retry.attempt() != 0) && StreamNetworkMonitor.isNetworkTermination(errorCode) && retryConnection()) {
                return;
            }
            // Let the display go to sleep now
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            displayedFailureDialog = true;
            LimeLog.severe("Connection terminated: " + errorCode);
            stopConnection();
            dismissConnectionScreen();
            if (errorCode == MoonBridge.ML_ERROR_GRACEFUL_TERMINATION) {
                finish();
                return;
            }
            connectionErrors.terminated(errorCode);
        });
    }

    @Override
    public void connectionStatusUpdate(final int connectionStatus) {
        notifications.updateStatus(connectionStatus, streamBitrateKbps);
    }

    @Override
    public void connectionStarted() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (session.isStopped() || isFinishing() || isDestroyed()) {
                    return;
                }
                dismissConnectionScreen();
                retryQuery = false;
                session.onConnected();
                streamStartedAt = SystemClock.elapsedRealtime();
                if (prefConfig.autoReconnect) {
                    networkMonitor.watch(() -> {
                        if (session.isConnected() && !ignoreConnectionFailure()) connectionTerminated(OsConstants.ENETDOWN);
                    });
                }
                if (canKeepStreamConnected()) {
                    background.startService();
                }
                touchInput.setNativeSupported(MoonBridge.isNativeTouchSupported());
                if (prefConfig.touchscreenMode == TouchscreenMode.NATIVE_TOUCH && !touchInput.isNativeSupported()) {
                    Toast.makeText(Game.this, R.string.miuix_touchscreen_native_unavailable, Toast.LENGTH_LONG).show();
                }
                conn.startAdaptiveBitrate(decoderRenderer::getAdaptiveBitrateFeedback);

                capture.onConnected();

                // Keep the display on
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

                // Update GameManager state to indicate we're in game
                UiHelper.notifyStreamConnected(Game.this);

                immersiveMode.hideSystemUi(1000);
            }
        });

        // Report this shortcut being used (off the main thread to prevent ANRs)
        ComputerDetails computer = new ComputerDetails();
        computer.name = pcName;
        computer.uuid = Game.this.getIntent().getStringExtra(EXTRA_PC_UUID);
        ShortcutHelper shortcutHelper = new ShortcutHelper(this);
        shortcutHelper.reportComputerShortcutUsed(computer);
        if (appName != null) {
            // This may be null if launched from the "Resume Session" PC context menu item
            shortcutHelper.reportGameLaunched(computer, app);
        }
    }

    @Override
    public void displayMessage(final String message) {
        notifications.show(message, false);
    }

    @Override
    public void displayTransientMessage(final String message) {
        notifications.show(message, true);
    }

    @Override
    public void rumble(short controllerNumber, short lowFreqMotor, short highFreqMotor) {
        LimeLog.info(String.format((Locale)null, "Rumble on gamepad %d: %04x %04x", controllerNumber, lowFreqMotor, highFreqMotor));

        controllerHandler.handleRumble(controllerNumber, lowFreqMotor, highFreqMotor);
    }

    @Override
    public void rumbleTriggers(short controllerNumber, short leftTrigger, short rightTrigger) {
        LimeLog.info(String.format((Locale)null, "Rumble on gamepad triggers %d: %04x %04x", controllerNumber, leftTrigger, rightTrigger));

        controllerHandler.handleRumbleTriggers(controllerNumber, leftTrigger, rightTrigger);
    }

    @Override
    public void setHdrMode(boolean enabled, byte[] hdrMetadata) {
        LimeLog.info("Display HDR mode: " + (enabled ? "enabled" : "disabled"));
        // HLG transfer characteristics come from the bitstream. Only PQ uses the HDR10 InfoFrame.
        decoderRenderer.setHdrMode(enabled, conn.isHlgStreaming() ? null : hdrMetadata);
    }

    @Override
    public void setMotionEventState(short controllerNumber, byte motionType, short reportRateHz) {
        controllerHandler.handleSetMotionEventState(controllerNumber, motionType, reportRateHz);
    }

    @Override
    public void setControllerLED(short controllerNumber, byte r, byte g, byte b) {
        controllerHandler.handleSetControllerLED(controllerNumber, r, g, b);
    }

    private void onSurfaceLost(boolean finishOnLoss) {
        retainStreamForReturn();
        stopConnection();
        if (finishOnLoss) finish();
        else scheduleReconnect();
    }

    @Override
    public void onSystemUiVisibilityChange(int visibility) {
        if (session.isConnected()) immersiveMode.onVisibilityChanged(visibility);
    }

    @Override
    public void onPerfUpdate(List<PerformanceMetric> picture, List<PerformanceMetric> connection) {
        runOnUiThread(() -> {
            if (!session.isStopped() && !isFinishing()) {
                performance.update(picture, connection, conn, usingMobileBitrate, streamStartedAt);
            }
        });
    }

    @Override
    public boolean onKey(View view, int keyCode, KeyEvent keyEvent) {
        switch (keyEvent.getAction()) {
            case KeyEvent.ACTION_DOWN:
                return handleKeyDown(keyEvent);
            case KeyEvent.ACTION_UP:
                return handleKeyUp(keyEvent);
            case KeyEvent.ACTION_MULTIPLE:
                return handleKeyMultiple(keyEvent);
            default:
                return false;
        }
    }
}
