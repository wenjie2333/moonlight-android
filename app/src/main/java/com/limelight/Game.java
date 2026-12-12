package com.limelight;


import com.limelight.binding.PlatformBinding;
import com.limelight.binding.audio.AndroidAudioRenderer;
import com.limelight.binding.input.ControllerHandler;
import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.binding.input.capture.InputCaptureManager;
import com.limelight.binding.input.capture.InputCaptureProvider;
import com.limelight.binding.input.touch.AbsoluteTouchContext;
import com.limelight.binding.input.touch.MultiGestureTouchpad;
import com.limelight.binding.input.touch.RelativeTouchContext;
import com.limelight.binding.input.driver.UsbDriverService;
import com.limelight.binding.input.evdev.EvdevListener;
import com.limelight.binding.input.touch.TouchContext;
import com.limelight.binding.input.virtual_controller.VirtualController;
import com.limelight.binding.input.virtual_controller.VirtualControllerConfigurationLoader;
import com.limelight.binding.input.virtual_keyboard.KeyboardInputSource;
import com.limelight.binding.input.virtual_keyboard.VirtualKeyboardOverlay;
import com.limelight.binding.input.virtual_keyboard.VirtualMouseBinding;
import com.limelight.binding.video.CrashListener;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.binding.video.DolbyVisionDecoder;
import com.limelight.binding.video.MediaCodecHelper;
import com.limelight.binding.video.PerfOverlayListener;
import com.limelight.binding.video.PerformanceMetric;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.NvConnectionListener;
import com.limelight.nvstream.StreamConfiguration;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.input.ControllerPacket;
import com.limelight.nvstream.input.KeyboardPacket;
import com.limelight.nvstream.input.MouseButtonPacket;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.preferences.GlPreferences;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.PreferenceConfiguration.BackgroundStreamBehavior;
import com.limelight.preferences.StreamPerformanceBarOptions;
import com.limelight.preferences.StreamDisplaySettings;
import com.limelight.preferences.StreamHdrMode;
import com.limelight.preferences.HdrLuminance;
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode;
import com.limelight.ui.GameGestures;
import com.limelight.ui.StreamPerformanceOverlay;
import com.limelight.ui.StreamView;
import com.limelight.ui.StreamZoomGestureView;
import com.limelight.ui.miuix.StreamMenu;
import com.limelight.ui.miuix.StreamKeyboardEditor;
import com.limelight.ui.miuix.StreamFullKeyboard;
import com.limelight.utils.Dialog;
import com.limelight.utils.ServerHelper;
import com.limelight.utils.ShortcutHelper;
import com.limelight.utils.SpinnerDialog;
import com.limelight.utils.UiHelper;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import androidx.activity.ComponentActivity;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Point;
import android.hardware.input.InputManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.BatteryManager;
import android.os.Looper;
import android.os.SystemClock;
import android.system.OsConstants;
import android.util.SparseBooleanArray;
import android.util.SparseIntArray;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.View.OnGenericMotionListener;
import android.view.View.OnSystemUiVisibilityChangeListener;
import android.view.View.OnTouchListener;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayInputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;


public class Game extends ComponentActivity implements SurfaceHolder.Callback,
        OnGenericMotionListener, OnTouchListener, NvConnectionListener, EvdevListener,
        OnSystemUiVisibilityChangeListener, GameGestures, StreamView.InputCallbacks,
        PerfOverlayListener, View.OnKeyListener {
    private int lastButtonState = 0;

    // Mouse emulation uses at most two fingers. Native touch forwards Android pointer IDs.
    private final TouchContext[] touchContextMap = new TouchContext[2];
    private MultiGestureTouchpad multiGestureTouchpad;
    private long threeFingerDownTime = 0;
    private boolean nativeTouchSupported;
    private boolean nativeTouchEnabled;
    private boolean nativeTouchGestureActive;
    private boolean nativeTouchCancelPending;

    private static final int REFERENCE_HORIZ_RES = 1280;
    private static final int REFERENCE_VERT_RES = 720;

    private static final int STYLUS_DOWN_DEAD_ZONE_DELAY = 100;
    private static final int STYLUS_DOWN_DEAD_ZONE_RADIUS = 20;

    private static final int STYLUS_UP_DEAD_ZONE_DELAY = 150;
    private static final int STYLUS_UP_DEAD_ZONE_RADIUS = 50;

    private static final int THREE_FINGER_TAP_THRESHOLD = 300;
    private static final String STATE_RECONNECT_ATTEMPT = "ReconnectAttempt";
    private static final String STATE_STREAM_INTENT = "StreamIntent";
    private static final String STATE_DISPLAY_SETTINGS = "StreamDisplaySettings";
    private static final String STATE_DISPLAY_MOBILE_BITRATE = "StreamDisplayMobileBitrate";
    private static final int MAX_RECONNECT_ATTEMPTS = 3;
    private static final long STABLE_STREAM_MS = 30_000;
    private static final long WAIT_FOR_NETWORK_MS = 30_000;

    private ControllerHandler controllerHandler;
    private KeyboardTranslator keyboardTranslator;
    private VirtualController virtualController;
    private VirtualKeyboardOverlay virtualKeyboard;
    private boolean virtualKeyboardVisible;
    private final SparseBooleanArray virtualAndroidKeys = new SparseBooleanArray();
    private final SparseBooleanArray physicalStreamKeys = new SparseBooleanArray();
    private final SparseBooleanArray virtualStreamKeys = new SparseBooleanArray();

    private PreferenceConfiguration prefConfig;
    private SharedPreferences tombstonePrefs;

    private NvConnection conn;
    private AndroidAudioRenderer audioRenderer;
    private SpinnerDialog spinner;
    private boolean displayedFailureDialog = false;
    private boolean connected = false;
    private boolean surfaceCreated = false;
    private boolean attemptedConnection = false;
    private boolean streamStopped;
    private boolean resumed;
    private boolean streamInBackground;
    private boolean restoreInputAfterBackground;
    private boolean backgroundServiceStarted;
    private boolean replacingStream;
    private boolean recreatingStream;
    private StreamDisplaySettings displayOverride;
    private int streamBitrateKbps;
    private boolean displayMobileBitrate;
    private boolean disconnectRequested;
    private int reconnectAttempt;
    private int nextReconnectAttempt;
    private long reconnectAt;
    private long waitForNetworkUntil;
    private ConnectivityManager.NetworkCallback streamNetworkCallback;
    private final Handler reconnectHandler = new Handler(Looper.getMainLooper());
    private final Runnable reconnect = this::reconnectWhenReady;

    private String pcName;
    private String appName;
    private NvApp app;
    private float desiredRefreshRate;

    private InputCaptureProvider inputCaptureProvider;
    private int modifierFlags = 0;
    private boolean grabbedInput = true;
    private boolean cursorVisible = false;
    // Keep the extended-key bit above the 16-bit protocol key code.
    private static final int EXTENDED_STREAM_KEY = 1 << Short.SIZE;
    private final SparseIntArray forwardedKeys = new SparseIntArray();
    private int forwardedMouseButtons;
    private int overlayMouseButtons;
    private android.app.Dialog streamMenuDialog;
    private StreamFullKeyboard streamFullKeyboard;
    private volatile StreamKeyboardEditor streamKeyboardEditor;
    private boolean restoreInputAfterStreamMenu;
    private boolean openKeyboardOnFocus;
    private boolean onScreenControlsVisible;
    private boolean waitingForAllModifiersUp = false;
    private int specialKeyCode = KeyEvent.KEYCODE_UNKNOWN;
    private StreamView streamView;
    private StreamZoomGestureView streamZoomGestures;
    private long lastAbsTouchUpTime = 0;
    private long lastAbsTouchDownTime = 0;
    private float lastAbsTouchUpX, lastAbsTouchUpY;
    private float lastAbsTouchDownX, lastAbsTouchDownY;

    private TextView notificationOverlayView;
    private StreamPerformanceOverlay performanceOverlayView;
    private StreamPerformanceBarOptions performanceBar;
    private long streamStartedAt;
    private boolean usingMobileBitrate;

    private MediaCodecDecoderRenderer decoderRenderer;
    private boolean reportedCrash;

    private WifiManager.WifiLock highPerfWifiLock;
    private WifiManager.WifiLock lowLatencyWifiLock;

    private boolean usbDriverBound;
    private ServiceConnection usbDriverServiceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
            UsbDriverService.UsbDriverBinder binder = (UsbDriverService.UsbDriverBinder) iBinder;
            binder.setListener(controllerHandler);
            binder.start();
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
            reconnectAttempt = savedInstanceState.getInt(STATE_RECONNECT_ATTEMPT);
            displayOverride = savedInstanceState.getSerializable(STATE_DISPLAY_SETTINGS, StreamDisplaySettings.class);
            displayMobileBitrate = savedInstanceState.getBoolean(STATE_DISPLAY_MOBILE_BITRATE);
            Intent streamIntent = savedInstanceState.getParcelable(STATE_STREAM_INTENT, Intent.class);
            if (streamIntent != null) {
                setIntent(streamIntent);
            }
        }

        UiHelper.setLocale(this);

        // We don't want a title bar
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        // Full-screen
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        // If we're going to use immersive mode, we want to have
        // the entire screen
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                        View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);

        // Listen for UI visibility events
        getWindow().getDecorView().setOnSystemUiVisibilityChangeListener(this);

        // Change volume button behavior
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        // Inflate the content
        setContentView(R.layout.activity_game);

        // Start the spinner
        if (reconnectAttempt != 0) {
            showReconnectSpinner(reconnectAttempt);
        } else {
            spinner = SpinnerDialog.displayDialog(this, getString(R.string.conn_establishing_title),
                    getString(R.string.conn_establishing_msg), this::cancelConnection);
        }

        // Read the stream preferences
        prefConfig = PreferenceConfiguration.readPreferences(this);
        if (displayOverride != null) {
            displayOverride.applyTo(prefConfig);
        }
        tombstonePrefs = Game.this.getSharedPreferences("DecoderTombstone", 0);

        // Enter landscape unless we're on a square screen
        setPreferredOrientationForCurrentDisplay();

        if (prefConfig.stretchVideo || shouldIgnoreInsetsForResolution(prefConfig.width, prefConfig.height)) {
            // Allow the activity to layout under notches if the fill-screen option
            // was turned on by the user or it's a full-screen native resolution
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                getWindow().getAttributes().layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            }
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                getWindow().getAttributes().layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
        }

        // Listen for non-touch events on the game surface
        streamView = findViewById(R.id.surfaceView);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                prefConfig.backgroundStreamBehavior.keepsConnection()) {
            streamView.setSurfaceLifecycle(SurfaceView.SURFACE_LIFECYCLE_FOLLOWS_ATTACHMENT);
        }
        streamZoomGestures = findViewById(R.id.streamZoomGestures);
        streamZoomGestures.bind(streamView);
        streamView.setOnGenericMotionListener(this);
        streamView.setOnKeyListener(this);
        streamView.setInputCallbacks(this);

        // Listen for touch events on the background touch view to enable trackpad mode
        // to work on areas outside of the StreamView itself. We use a separate View
        // for this rather than just handling it at the Activity level, because that
        // allows proper touch splitting, which the OSC relies upon.
        View backgroundTouchView = findViewById(R.id.backgroundTouchView);
        backgroundTouchView.setOnTouchListener(this);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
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
        }

        notificationOverlayView = findViewById(R.id.notificationOverlay);

        performanceOverlayView = findViewById(R.id.performanceOverlay);

        inputCaptureProvider = InputCaptureManager.getInputCaptureProvider(this, this);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            streamView.setOnCapturedPointerListener(new View.OnCapturedPointerListener() {
                @Override
                public boolean onCapturedPointer(View view, MotionEvent motionEvent) {
                    return handleMotionEvent(view, motionEvent);
                }
            });
        }

        // Warn the user if they're on a metered connection
        ConnectivityManager connMgr = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connMgr.isActiveNetworkMetered()) {
            displayTransientMessage(getResources().getString(R.string.conn_metered));
        }

        // Make sure Wi-Fi is fully powered up
        WifiManager wifiMgr = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        try {
            highPerfWifiLock = wifiMgr.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Moonlight High Perf Lock");
            highPerfWifiLock.setReferenceCounted(false);
            highPerfWifiLock.acquire();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                lowLatencyWifiLock = wifiMgr.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "Moonlight Low Latency Lock");
                lowLatencyWifiLock.setReferenceCounted(false);
                lowLatencyWifiLock.acquire();
            }
        } catch (SecurityException e) {
            // Some Samsung Galaxy S10+/S10e devices throw a SecurityException from
            // WifiLock.acquire() even though we have android.permission.WAKE_LOCK in our manifest.
            e.printStackTrace();
        }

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

        // Initialize the MediaCodec helper before creating the decoder
        GlPreferences glPrefs = GlPreferences.readPreferences(this);
        MediaCodecHelper.initialize(this, glPrefs.glRenderer);

        // Check if the user has enabled HDR
        StreamHdrMode requestedHdrMode = prefConfig.hdrMode;
        boolean willStreamHdr = requestedHdrMode != StreamHdrMode.SDR && requestedHdrMode.isSupportedOn(getDisplay());
        if (requestedHdrMode != StreamHdrMode.SDR && !willStreamHdr) {
            Toast.makeText(this, R.string.miuix_stream_hdr_unavailable, Toast.LENGTH_LONG).show();
        }

        performanceBar = StreamPerformanceBarOptions.read(this);
        performanceOverlayView.configure(prefConfig.enablePerfOverlay, performanceBar);

        decoderRenderer = new MediaCodecDecoderRenderer(
                this,
                prefConfig,
                new CrashListener() {
                    @Override
                    public void notifyCrash(Exception e) {
                        // The MediaCodec instance is going down due to a crash
                        // let's tell the user something when they open the app again

                        // We must use commit because the app will crash when we return from this function
                        tombstonePrefs.edit().putInt("CrashCount", tombstonePrefs.getInt("CrashCount", 0) + 1).commit();
                        reportedCrash = true;
                    }
                },
                tombstonePrefs.getInt("CrashCount", 0),
                connMgr.isActiveNetworkMetered(),
                willStreamHdr,
                glPrefs.glRenderer,
                this);
        decoderRenderer.setPerformanceOverlayEnabled(performanceOverlayView.getVisibility() == View.VISIBLE);

        // Don't stream HDR if the decoder can't support it
        if (willStreamHdr && requestedHdrMode.isDolbyVision() &&
                (prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_H264 ||
                 prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_AV1 ||
                 !decoderRenderer.isHevcSupported() ||
                 DolbyVisionDecoder.find(prefConfig.width, prefConfig.height, prefConfig.fps, requestedHdrMode.getHlgBase()) == null)) {
            Toast.makeText(this, R.string.miuix_dolby_vision_decoder_unavailable, Toast.LENGTH_LONG).show();
            requestedHdrMode = requestedHdrMode.getHlgBase() ? StreamHdrMode.HLG : StreamHdrMode.HDR10;
            willStreamHdr = requestedHdrMode.isSupportedOn(getDisplay());
        }
        boolean hevcHdr = willStreamHdr && (requestedHdrMode.isDolbyVision() || decoderRenderer.supportsHevcHdr(requestedHdrMode));
        boolean av1Hdr = willStreamHdr && !requestedHdrMode.isDolbyVision() && decoderRenderer.supportsAv1Hdr(requestedHdrMode);
        if (willStreamHdr && !hevcHdr && !av1Hdr) {
            willStreamHdr = false;
            Toast.makeText(this, R.string.miuix_stream_hdr_unavailable, Toast.LENGTH_LONG).show();
        }

        // Display a message to the user if HEVC was forced on but we still didn't find a decoder
        if (prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_HEVC && !decoderRenderer.isHevcSupported()) {
            Toast.makeText(this, "No HEVC decoder found", Toast.LENGTH_LONG).show();
        }

        // Display a message to the user if AV1 was forced on but we still didn't find a decoder
        if (prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_AV1 && !decoderRenderer.isAv1Supported()) {
            Toast.makeText(this, "No AV1 decoder found", Toast.LENGTH_LONG).show();
        }

        // H.264 is always supported
        int supportedVideoFormats = MoonBridge.VIDEO_FORMAT_H264;
        if (decoderRenderer.isHevcSupported() && (!willStreamHdr || hevcHdr || !av1Hdr)) {
            supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_H265;
            if (hevcHdr) {
                supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_H265_MAIN10;
            }
        }
        if (decoderRenderer.isAv1Supported() && (!willStreamHdr || av1Hdr || !hevcHdr)) {
            supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_AV1_MAIN8;
            if (av1Hdr) {
                supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_AV1_MAIN10;
            }
        }

        int gamepadMask = ControllerHandler.getAttachedControllerMask(this);
        if (!prefConfig.multiController) {
            // Always set gamepad 1 present for when multi-controller is
            // disabled for games that don't properly support detection
            // of gamepads removed and replugged at runtime.
            gamepadMask = 1;
        }
        if (prefConfig.onscreenController) {
            // If we're using OSC, always set at least gamepad 1.
            gamepadMask |= 1;
        }

        // Set to the optimal mode for streaming
        float displayRefreshRate = prepareDisplayForRendering();
        LimeLog.info("Display refresh rate: "+displayRefreshRate);

        // If the user requested frame pacing using a capped FPS, we will need to change our
        // desired FPS setting here in accordance with the active display refresh rate.
        int roundedRefreshRate = Math.round(displayRefreshRate);
        int chosenFrameRate = prefConfig.fps;
        if (prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_CAP_FPS) {
            if (prefConfig.fps >= roundedRefreshRate) {
                if (prefConfig.fps > roundedRefreshRate + 3) {
                    // Use frame drops when rendering above the screen frame rate
                    prefConfig.framePacing = PreferenceConfiguration.FRAME_PACING_BALANCED;
                    LimeLog.info("Using drop mode for FPS > Hz");
                } else if (roundedRefreshRate <= 49) {
                    // Let's avoid clearly bogus refresh rates and fall back to legacy rendering
                    prefConfig.framePacing = PreferenceConfiguration.FRAME_PACING_BALANCED;
                    LimeLog.info("Bogus refresh rate: " + roundedRefreshRate);
                }
                else {
                    chosenFrameRate = roundedRefreshRate - 1;
                    LimeLog.info("Adjusting FPS target for screen to " + chosenFrameRate);
                }
            }
        }

        usingMobileBitrate = prefConfig.usesMobileBitrate(this);
        streamBitrateKbps = displayOverride != null && displayMobileBitrate == usingMobileBitrate
                ? displayOverride.getBitrateKbps()
                : usingMobileBitrate ? prefConfig.mobileBitrate : prefConfig.bitrate;
        StreamConfiguration config = new StreamConfiguration.Builder()
                .setResolution(prefConfig.width, prefConfig.height)
                .setLaunchRefreshRate(prefConfig.fps)
                .setRefreshRate(chosenFrameRate)
                .setApp(app)
                .setBitrate(streamBitrateKbps)
                .setAdaptiveBitrate(prefConfig.adaptiveBitrate)
                .setHdr(willStreamHdr ? requestedHdrMode : StreamHdrMode.SDR,
                        prefConfig.hdrLuminance != null
                                ? prefConfig.hdrLuminance : HdrLuminance.fromDisplay(getDisplay()))
                .setEnableSops(prefConfig.enableSops)
                .enableLocalAudioPlayback(prefConfig.playHostAudio)
                .setMaxPacketSize(1392)
                .setRemoteConfiguration(StreamConfiguration.STREAM_CFG_AUTO) // NvConnection will perform LAN and VPN detection
                .setSupportedVideoFormats(supportedVideoFormats)
                .setAttachedGamepadMask(gamepadMask)
                .setClientRefreshRateX100((int)(displayRefreshRate * 100))
                .setAudioConfiguration(prefConfig.audioConfiguration)
                .setColorSpace(decoderRenderer.getPreferredColorSpace())
                .setColorRange(decoderRenderer.getPreferredColorRange())
                .setPersistGamepadsAfterDisconnect(!prefConfig.multiController)
                .build();

        // Initialize the connection
        conn = new NvConnection(getApplicationContext(),
                new ComputerDetails.AddressTuple(host, port),
                httpsPort, uniqueId, config,
                PlatformBinding.getCryptoProvider(this), serverCert, reconnectAttempt != 0);
        controllerHandler = new ControllerHandler(this, conn, this, prefConfig);
        keyboardTranslator = new KeyboardTranslator();

        InputManager inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
        inputManager.registerInputDeviceListener(keyboardTranslator, null);

        configureTouchscreenMode(prefConfig.touchscreenMode);

        setOnScreenControlsVisible(prefConfig.onscreenController);

        if (prefConfig.usbDriver) {
            // Start the USB driver
            usbDriverBound = bindService(new Intent(this, UsbDriverService.class),
                    usbDriverServiceConnection, Service.BIND_AUTO_CREATE);
        }

        if (!decoderRenderer.isAvcSupported()) {
            if (spinner != null) {
                spinner.dismiss();
                spinner = null;
            }

            // If we can't find an AVC decoder, we can't proceed
            Dialog.displayDialog(this, getResources().getString(R.string.conn_error_title),
                    "This device or ROM doesn't support hardware accelerated H.264 playback.", true);
            return;
        }

        // The connection will be started when the surface gets created
        streamView.getHolder().addCallback(this);
    }

    private void setPreferredOrientationForCurrentDisplay() {
        Display display = getWindowManager().getDefaultDisplay();

        // For semi-square displays, we use more complex logic to determine which orientation to use (if any)
        if (PreferenceConfiguration.isSquarishScreen(display)) {
            int desiredOrientation = Configuration.ORIENTATION_UNDEFINED;

            // OSC doesn't properly support portrait displays, so don't use it in portrait mode by default
            if (prefConfig.onscreenController) {
                desiredOrientation = Configuration.ORIENTATION_LANDSCAPE;
            }

            // For native resolution, we will lock the orientation to the one that matches the specified resolution
            if (prefConfig.isNativeResolution()) {
                if (prefConfig.width > prefConfig.height) {
                    desiredOrientation = Configuration.ORIENTATION_LANDSCAPE;
                }
                else {
                    desiredOrientation = Configuration.ORIENTATION_PORTRAIT;
                }
            }

            if (desiredOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
            }
            else if (desiredOrientation == Configuration.ORIENTATION_PORTRAIT) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT);
            }
            else {
                // If we don't have a reason to lock to portrait or landscape, allow any orientation
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_USER);
            }
        }
        else {
            // For regular displays, we always request landscape
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        // Set requested orientation for possible new screen size
        setPreferredOrientationForCurrentDisplay();

        if (virtualController != null) {
            // Refresh layout of OSC for possible new screen size
            refreshOnScreenControlsLayout();
        }
    }

    public void setMetaKeyCaptureState(boolean enabled) {
        // Android has native keyboard capture support starting in API 36.1
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) {
            WindowManager.LayoutParams windowLayoutParams = getWindow().getAttributes();
            windowLayoutParams.setKeyboardCaptureEnabled(enabled);
            getWindow().setAttributes(windowLayoutParams);
        }
        else {
            // This uses custom APIs present on some Samsung devices to allow capture of
            // meta key events while streaming.
            try {
                Class<?> semWindowManager = Class.forName("com.samsung.android.view.SemWindowManager");
                Method getInstanceMethod = semWindowManager.getMethod("getInstance");
                Object manager = getInstanceMethod.invoke(null);

                if (manager != null) {
                    Class<?>[] parameterTypes = new Class<?>[2];
                    parameterTypes[0] = ComponentName.class;
                    parameterTypes[1] = boolean.class;
                    Method requestMetaKeyEventMethod = semWindowManager.getDeclaredMethod("requestMetaKeyEvent", parameterTypes);
                    requestMetaKeyEventMethod.invoke(manager, this.getComponentName(), enabled);
                }
                else {
                    LimeLog.warning("SemWindowManager.getInstance() returned null");
                }
            } catch (ClassNotFoundException ignored) {
            } catch (NoSuchMethodException e) {
                e.printStackTrace();
            } catch (InvocationTargetException e) {
                e.printStackTrace();
            } catch (IllegalAccessException e) {
                e.printStackTrace();
            }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);

        // We can't guarantee the state of modifiers keys which may have
        // lifted while focus was not on us. Clear the modifier state.
        this.modifierFlags = 0;

        // With Android native pointer capture, capture is lost when focus is lost,
        // so it must be requested again when focus is regained.
        inputCaptureProvider.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            openStreamKeyboardIfFocused();
        } else {
            if (virtualKeyboard != null) virtualKeyboard.releaseAll();
            cancelNativeTouch();
            cancelMultiGestureTouchpad();
        }
    }

    private boolean isRefreshRateEqualMatch(float refreshRate) {
        return refreshRate >= prefConfig.fps &&
                refreshRate <= prefConfig.fps + 3;
    }

    private boolean isRefreshRateGoodMatch(float refreshRate) {
        return refreshRate >= prefConfig.fps &&
                Math.round(refreshRate) % prefConfig.fps <= 3;
    }

    private boolean shouldIgnoreInsetsForResolution(int width, int height) {
        // Never ignore insets for non-native resolutions
        if (!prefConfig.isNativeResolution()) {
            return false;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display display = getWindowManager().getDefaultDisplay();
            for (Display.Mode candidate : display.getSupportedModes()) {
                // Ignore insets if this is an exact match for the display resolution
                if ((width == candidate.getPhysicalWidth() && height == candidate.getPhysicalHeight()) ||
                        (height == candidate.getPhysicalWidth() && width == candidate.getPhysicalHeight())) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean mayReduceRefreshRate() {
        return prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_CAP_FPS ||
                prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_MAX_SMOOTHNESS ||
                (prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_BALANCED && prefConfig.reduceRefreshRate);
    }

    private float prepareDisplayForRendering() {
        Display display = getWindowManager().getDefaultDisplay();
        WindowManager.LayoutParams windowLayoutParams = getWindow().getAttributes();
        float displayRefreshRate;

        // On M, we can explicitly set the optimal display mode
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode bestMode = display.getMode();
            boolean isNativeResolutionStream = prefConfig.isNativeResolution();
            boolean refreshRateIsGood = isRefreshRateGoodMatch(bestMode.getRefreshRate());
            boolean refreshRateIsEqual = isRefreshRateEqualMatch(bestMode.getRefreshRate());

            LimeLog.info("Current display mode: "+bestMode.getPhysicalWidth()+"x"+
                    bestMode.getPhysicalHeight()+"x"+bestMode.getRefreshRate());

            for (Display.Mode candidate : display.getSupportedModes()) {
                boolean refreshRateReduced = candidate.getRefreshRate() < bestMode.getRefreshRate();
                boolean resolutionReduced = candidate.getPhysicalWidth() < bestMode.getPhysicalWidth() ||
                        candidate.getPhysicalHeight() < bestMode.getPhysicalHeight();
                boolean resolutionFitsStream = candidate.getPhysicalWidth() >= prefConfig.width &&
                        candidate.getPhysicalHeight() >= prefConfig.height;

                LimeLog.info("Examining display mode: "+candidate.getPhysicalWidth()+"x"+
                        candidate.getPhysicalHeight()+"x"+candidate.getRefreshRate());

                if (candidate.getPhysicalWidth() > 4096 && prefConfig.width <= 4096) {
                    // Avoid resolutions options above 4K to be safe
                    continue;
                }

                // On non-4K streams, we force the resolution to never change unless it's above
                // 60 FPS, which may require a resolution reduction due to HDMI bandwidth limitations,
                // or it's a native resolution stream.
                if (prefConfig.width < 3840 && prefConfig.fps <= 60 && !isNativeResolutionStream) {
                    if (display.getMode().getPhysicalWidth() != candidate.getPhysicalWidth() ||
                            display.getMode().getPhysicalHeight() != candidate.getPhysicalHeight()) {
                        continue;
                    }
                }

                // Make sure the resolution doesn't regress unless if it's over 60 FPS
                // where we may need to reduce resolution to achieve the desired refresh rate.
                if (resolutionReduced && !(prefConfig.fps > 60 && resolutionFitsStream)) {
                    continue;
                }

                if (mayReduceRefreshRate() && refreshRateIsEqual && !isRefreshRateEqualMatch(candidate.getRefreshRate())) {
                    // If we had an equal refresh rate and this one is not, skip it. In min latency
                    // mode, we want to always prefer the highest frame rate even though it may cause
                    // microstuttering.
                    continue;
                }
                else if (refreshRateIsGood) {
                    // We've already got a good match, so if this one isn't also good, it's not
                    // worth considering at all.
                    if (!isRefreshRateGoodMatch(candidate.getRefreshRate())) {
                        continue;
                    }

                    if (mayReduceRefreshRate()) {
                        // User asked for the lowest possible refresh rate, so don't raise it if we
                        // have a good match already
                        if (candidate.getRefreshRate() > bestMode.getRefreshRate()) {
                            continue;
                        }
                    }
                    else {
                        // User asked for the highest possible refresh rate, so don't reduce it if we
                        // have a good match already
                        if (refreshRateReduced) {
                            continue;
                        }
                    }
                }
                else if (!isRefreshRateGoodMatch(candidate.getRefreshRate())) {
                    // We didn't have a good match and this match isn't good either, so just don't
                    // reduce the refresh rate.
                    if (refreshRateReduced) {
                        continue;
                    }
                } else {
                    // We didn't have a good match and this match is good. Prefer this refresh rate
                    // even if it reduces the refresh rate. Lowering the refresh rate can be beneficial
                    // when streaming a 60 FPS stream on a 90 Hz device. We want to select 60 Hz to
                    // match the frame rate even if the active display mode is 90 Hz.
                }

                bestMode = candidate;
                refreshRateIsGood = isRefreshRateGoodMatch(candidate.getRefreshRate());
                refreshRateIsEqual = isRefreshRateEqualMatch(candidate.getRefreshRate());
            }

            LimeLog.info("Best display mode: "+bestMode.getPhysicalWidth()+"x"+
                    bestMode.getPhysicalHeight()+"x"+bestMode.getRefreshRate());

            // Only apply new window layout parameters if we've actually changed the display mode
            if (display.getMode().getModeId() != bestMode.getModeId()) {
                // If we only changed refresh rate and we're on an OS that supports Surface.setFrameRate()
                // use that instead of using preferredDisplayModeId to avoid the possibility of triggering
                // bugs that can cause the system to switch from 4K60 to 4K24 on Chromecast 4K.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                        display.getMode().getPhysicalWidth() != bestMode.getPhysicalWidth() ||
                        display.getMode().getPhysicalHeight() != bestMode.getPhysicalHeight()) {
                    // Apply the display mode change
                    windowLayoutParams.preferredDisplayModeId = bestMode.getModeId();
                    getWindow().setAttributes(windowLayoutParams);
                }
                else {
                    LimeLog.info("Using setFrameRate() instead of preferredDisplayModeId due to matching resolution");
                }
            }
            else {
                LimeLog.info("Current display mode is already the best display mode");
            }

            displayRefreshRate = bestMode.getRefreshRate();
        }
        // On L, we can at least tell the OS that we want a refresh rate
        else {
            float bestRefreshRate = display.getRefreshRate();
            for (float candidate : display.getSupportedRefreshRates()) {
                LimeLog.info("Examining refresh rate: "+candidate);

                if (candidate > bestRefreshRate) {
                    // Ensure the frame rate stays around 60 Hz for <= 60 FPS streams
                    if (prefConfig.fps <= 60) {
                        if (candidate >= 63) {
                            continue;
                        }
                    }

                    bestRefreshRate = candidate;
                }
            }

            LimeLog.info("Selected refresh rate: "+bestRefreshRate);
            windowLayoutParams.preferredRefreshRate = bestRefreshRate;
            displayRefreshRate = bestRefreshRate;

            // Apply the refresh rate change
            getWindow().setAttributes(windowLayoutParams);
        }

        // Until Marshmallow, we can't ask for a 4K display mode, so we'll
        // need to hint the OS to provide one.
        boolean aspectRatioMatch = false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            // We'll calculate whether we need to scale by aspect ratio. If not, we'll use
            // setFixedSize so we can handle 4K properly. The only known devices that have
            // >= 4K screens have exactly 4K screens, so we'll be able to hit this good path
            // on these devices. On Marshmallow, we can start changing to 4K manually but no
            // 4K devices run 6.0 at the moment.
            Point screenSize = new Point(0, 0);
            display.getSize(screenSize);

            double screenAspectRatio = ((double)screenSize.y) / screenSize.x;
            double streamAspectRatio = ((double)prefConfig.height) / prefConfig.width;
            if (Math.abs(screenAspectRatio - streamAspectRatio) < 0.001) {
                LimeLog.info("Stream has compatible aspect ratio with output display");
                aspectRatioMatch = true;
            }
        }

        if (prefConfig.stretchVideo || aspectRatioMatch) {
            // Set the surface to the size of the video
            streamView.getHolder().setFixedSize(prefConfig.width, prefConfig.height);
        }
        else {
            // Set the surface to scale based on the aspect ratio of the stream
            streamView.setDesiredAspectRatio((double)prefConfig.width / (double)prefConfig.height);
        }

        // Set the desired refresh rate that will get passed into setFrameRate() later
        desiredRefreshRate = displayRefreshRate;

        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
                getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK)) {
            // TVs may take a few moments to switch refresh rates, and we can probably assume
            // it will be eventually activated.
            // TODO: Improve this
            return displayRefreshRate;
        }
        else {
            // Use the lower of the current refresh rate and the selected refresh rate.
            // The preferred refresh rate may not actually be applied (ex: Battery Saver mode).
            return Math.min(getWindowManager().getDefaultDisplay().getRefreshRate(), displayRefreshRate);
        }
    }

    @SuppressLint("InlinedApi")
    private final Runnable hideSystemUi = new Runnable() {
            @Override
            public void run() {
                // TODO: Do we want to use WindowInsetsController here on R+ instead of
                // SYSTEM_UI_FLAG_IMMERSIVE_STICKY? They seem to do the same thing as of S...

                // In multi-window mode on N+, we need to drop our layout flags or we'll
                // be drawing underneath the system UI.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInMultiWindowMode()) {
                    Game.this.getWindow().getDecorView().setSystemUiVisibility(
                            View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
                }
                else {
                    // Use immersive mode
                    Game.this.getWindow().getDecorView().setSystemUiVisibility(
                            View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                            View.SYSTEM_UI_FLAG_FULLSCREEN |
                            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                }
            }
    };

    private void hideSystemUi(int delay) {
        Handler h = getWindow().getDecorView().getHandler();
        if (h != null) {
            h.removeCallbacks(hideSystemUi);
            h.postDelayed(hideSystemUi, delay);
        }
    }

    @Override
    @TargetApi(Build.VERSION_CODES.N)
    public void onMultiWindowModeChanged(boolean isInMultiWindowMode) {
        super.onMultiWindowModeChanged(isInMultiWindowMode);

        // In multi-window, we don't want to use the full-screen layout
        // flag. It will cause us to collide with the system UI.
        if (isInMultiWindowMode) {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            decoderRenderer.notifyVideoBackground();
        }
        else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            decoderRenderer.notifyVideoForeground();
        }

        // Correct the system UI visibility flags
        hideSystemUi(50);
    }

    @Override
    protected void onDestroy() {
        reconnectHandler.removeCallbacks(reconnect);
        stopConnection();
        super.onDestroy();

        if (controllerHandler != null) {
            controllerHandler.destroy();
        }
        if (keyboardTranslator != null) {
            InputManager inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
            inputManager.unregisterInputDeviceListener(keyboardTranslator);
        }

        releaseStreamWifiLocks();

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
        reconnectHandler.removeCallbacks(reconnect);
        setIntent(intent);
        stopConnection();
        recreate();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putParcelable(STATE_STREAM_INTENT, getIntent());
        if (!replacingStream && !disconnectRequested && !displayedFailureDialog) {
            state.putSerializable(STATE_DISPLAY_SETTINGS, displayOverride);
            state.putBoolean(STATE_DISPLAY_MOBILE_BITRATE, displayMobileBitrate);
            int attempt = reconnectAttempt;
            if (nextReconnectAttempt != 0) {
                attempt = nextReconnectAttempt;
            } else if (connected && prefConfig.backgroundStreamBehavior != BackgroundStreamBehavior.DISCONNECT) {
                attempt = 1;
            }
            state.putInt(STATE_RECONNECT_ATTEMPT, attempt);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (streamInBackground) {
            streamInBackground = false;
            if (connected) {
                audioRenderer.setMuted(false);
                decoderRenderer.setVideoOutputHidden(!surfaceCreated);
                decoderRenderer.notifyVideoForeground();
                controllerHandler.setStreamInputSuspended(false);
                controllerHandler.enableSensors();
                setInputGrabState(restoreInputAfterBackground);
                if (virtualController != null) {
                    refreshOnScreenControlsLayout();
                }
            }
        }
        scheduleReconnect();
    }

    @Override
    protected void onPause() {
        resumed = false;
        reconnectHandler.removeCallbacks(reconnect);
        if (streamFullKeyboard != null) streamFullKeyboard.releaseKeys();
        if (virtualKeyboard != null) virtualKeyboard.releaseAll();
        cancelNativeTouch();
        cancelMultiGestureTouchpad();
        if (isFinishing()) {
            // Stop any further input device notifications before we lose focus (and pointer capture)
            if (controllerHandler != null) {
                controllerHandler.stop();
            }

            // Ungrab input to prevent further input device notifications
            setInputGrabState(false);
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
            restoreInputAfterBackground = streamMenuDialog == null ? grabbedInput : restoreInputAfterStreamMenu;
            dismissStreamMenu();
            releaseStreamInput();
            controllerHandler.setStreamInputSuspended(true);
            controllerHandler.disableSensors();
            setInputGrabState(false);
            streamInBackground = true;
            decoderRenderer.setVideoOutputHidden(true);
            decoderRenderer.notifyVideoBackground();
            audioRenderer.setMuted(prefConfig.backgroundStreamBehavior != BackgroundStreamBehavior.KEEP_AUDIO);
            return;
        }
        if (prefConfig.backgroundStreamBehavior == BackgroundStreamBehavior.DISCONNECT && !replacingStream) {
            reconnectHandler.removeCallbacks(reconnect);
            nextReconnectAttempt = 0;
        }
        retainStreamForReturn();

        dismissStreamMenu();
        SpinnerDialog.closeDialogs(this);
        spinner = null;
        Dialog.closeDialogs();

        if (virtualController != null) {
            virtualController.hide();
        }

        if (nextReconnectAttempt != 0 || replacingStream) {
            stopConnection();
            return;
        }

        if (conn != null) {
            int videoFormat = decoderRenderer.getActiveVideoFormat();

            displayedFailureDialog = true;
            stopConnection();

            if (prefConfig.enableLatencyToast) {
                int averageEndToEndLat = decoderRenderer.getAverageEndToEndLatency();
                int averageDecoderLat = decoderRenderer.getAverageDecoderLatency();
                String message = null;
                if (averageEndToEndLat > 0) {
                    message = getResources().getString(R.string.conn_client_latency)+" "+averageEndToEndLat+" ms";
                    if (averageDecoderLat > 0) {
                        message += " ("+getResources().getString(R.string.conn_client_latency_hw)+" "+averageDecoderLat+" ms)";
                    }
                }
                else if (averageDecoderLat > 0) {
                    message = getResources().getString(R.string.conn_hardware_latency)+" "+averageDecoderLat+" ms";
                }

                // Add the video codec to the post-stream toast
                if (message != null) {
                    message += " [";

                    if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_H264) != 0) {
                        message += "H.264";
                    }
                    else if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_H265) != 0) {
                        message += "HEVC";
                    }
                    else if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_AV1) != 0) {
                        message += "AV1";
                    }
                    else {
                        message += "UNKNOWN";
                    }

                    if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_10BIT) != 0) {
                        message += " HDR";
                    }

                    message += "]";
                }

                if (message != null) {
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                }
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

    private void setInputGrabState(boolean grab) {
        // Grab/ungrab the mouse cursor
        if (grab) {
            inputCaptureProvider.enableCapture();

            // Enabling capture may hide the cursor again, so
            // we will need to show it again.
            if (cursorVisible) {
                inputCaptureProvider.showCursor();
            }
        }
        else {
            if (virtualKeyboard != null) virtualKeyboard.releaseAll();
            cancelNativeTouch();
            cancelMultiGestureTouchpad();
            inputCaptureProvider.disableCapture();
        }

        // Grab/ungrab system keyboard shortcuts
        setMetaKeyCaptureState(grab);

        grabbedInput = grab;
        updateVirtualKeyboardCapture();
    }

    private final Runnable toggleGrab = new Runnable() {
        @Override
        public void run() {
            if (streamMenuDialog == null && streamKeyboardEditor == null) {
                setInputGrabState(!grabbedInput);
            }
        }
    };

    // Returns true if the key stroke was consumed
    private boolean handleSpecialKeys(int androidKeyCode, boolean down) {
        int modifierMask = 0;
        int nonModifierKeyCode = KeyEvent.KEYCODE_UNKNOWN;

        if (androidKeyCode == KeyEvent.KEYCODE_CTRL_LEFT ||
            androidKeyCode == KeyEvent.KEYCODE_CTRL_RIGHT) {
            modifierMask = KeyboardPacket.MODIFIER_CTRL;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
                 androidKeyCode == KeyEvent.KEYCODE_SHIFT_RIGHT) {
            modifierMask = KeyboardPacket.MODIFIER_SHIFT;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_ALT_LEFT ||
                 androidKeyCode == KeyEvent.KEYCODE_ALT_RIGHT) {
            modifierMask = KeyboardPacket.MODIFIER_ALT;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_META_LEFT ||
                androidKeyCode == KeyEvent.KEYCODE_META_RIGHT) {
            modifierMask = KeyboardPacket.MODIFIER_META;
        }
        else {
            nonModifierKeyCode = androidKeyCode;
        }

        if (down) {
            this.modifierFlags |= modifierMask;
        }
        else {
            this.modifierFlags &= ~modifierMask;
        }

        // Handle the special combos on the key up
        if (waitingForAllModifiersUp || specialKeyCode != KeyEvent.KEYCODE_UNKNOWN) {
            if (specialKeyCode == androidKeyCode) {
                // If this is a key up for the special key itself, eat that because the host never saw the original key down
                return true;
            }
            else if (modifierFlags != 0) {
                // While we're waiting for modifiers to come up, eat all key downs and allow all key ups to pass
                return down;
            }
            else {
                // When all modifiers are up, perform the special action
                switch (specialKeyCode) {
                    // Toggle input grab
                    case KeyEvent.KEYCODE_Z:
                        Handler h = getWindow().getDecorView().getHandler();
                        if (h != null) {
                            h.postDelayed(toggleGrab, 250);
                        }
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
                        if (!grabbedInput) {
                            inputCaptureProvider.enableCapture();
                            grabbedInput = true;
                        }
                        cursorVisible = !cursorVisible;
                        updateVirtualKeyboardCapture();
                        if (cursorVisible) {
                            inputCaptureProvider.showCursor();
                        } else {
                            inputCaptureProvider.hideCursor();
                        }
                        break;

                    default:
                        break;
                }

                // Reset special key state
                specialKeyCode = KeyEvent.KEYCODE_UNKNOWN;
                waitingForAllModifiersUp = false;
            }
        }
        // Check if Ctrl+Alt+Shift is down when a non-modifier key is pressed
        else if ((modifierFlags & (KeyboardPacket.MODIFIER_CTRL | KeyboardPacket.MODIFIER_ALT | KeyboardPacket.MODIFIER_SHIFT)) ==
                (KeyboardPacket.MODIFIER_CTRL | KeyboardPacket.MODIFIER_ALT | KeyboardPacket.MODIFIER_SHIFT) &&
                (down && nonModifierKeyCode != KeyEvent.KEYCODE_UNKNOWN)) {
            switch (androidKeyCode) {
                case KeyEvent.KEYCODE_Z:
                case KeyEvent.KEYCODE_Q:
                case KeyEvent.KEYCODE_C:
                case KeyEvent.KEYCODE_M:
                    // Remember that a special key combo was activated, so we can consume all key
                    // events until the modifiers come up
                    specialKeyCode = androidKeyCode;
                    waitingForAllModifiersUp = true;
                    return true;

                default:
                    // This isn't a special combo that we consume on the client side
                    return false;
            }
        }

        // Not a special combo
        return false;
    }

    // We cannot simply use modifierFlags for all key event processing, because
    // some IMEs will not generate real key events for pressing Shift. Instead
    // they will simply send key events with isShiftPressed() returning true,
    // and we will need to send the modifier flag ourselves.
    private byte getModifierState(KeyEvent event) {
        // Start with the global modifier state to ensure we cover the case
        // detailed in https://github.com/moonlight-stream/moonlight-android/issues/840
        byte modifier = (byte) (getModifierState() | getVirtualKeyboardModifiers());
        if (event.isShiftPressed()) {
            modifier |= KeyboardPacket.MODIFIER_SHIFT;
        }
        if (event.isCtrlPressed()) {
            modifier |= KeyboardPacket.MODIFIER_CTRL;
        }
        if (event.isAltPressed()) {
            modifier |= KeyboardPacket.MODIFIER_ALT;
        }
        if (event.isMetaPressed()) {
            modifier |= KeyboardPacket.MODIFIER_META;
        }
        return applyKeySpecificModifiers(event.getKeyCode(), modifier);
    }

    private byte getModifierState(int keyCode) {
        return applyKeySpecificModifiers(keyCode, getModifierState());
    }

    private byte applyKeySpecificModifiers(int keyCode, byte modifier) {
        if (keyCode == KeyEvent.KEYCODE_PLUS) {
            // The host protocol has a single US =/+ virtual key, so Android's semantic plus key needs Shift.
            modifier |= KeyboardPacket.MODIFIER_SHIFT;
        }
        return modifier;
    }

    private byte getModifierState() {
        return (byte) modifierFlags;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return handleKeyDown(event) || super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean handleKeyDown(KeyEvent event) {
        if (streamKeyboardEditor != null) return false;
        // Pass-through virtual navigation keys
        if ((event.getFlags() & KeyEvent.FLAG_VIRTUAL_HARD_KEY) != 0) {
            return false;
        }

        // Handle a synthetic back button event that some Android OS versions
        // create as a result of a right-click. This event WILL repeat if
        // the right mouse button is held down, so we ignore those.
        int eventSource = event.getSource();
        if ((eventSource == InputDevice.SOURCE_MOUSE ||
                eventSource == InputDevice.SOURCE_MOUSE_RELATIVE) &&
                event.getKeyCode() == KeyEvent.KEYCODE_BACK) {

            // Send the right mouse button event if mouse back and forward
            // are disabled. If they are enabled, handleMotionEvent() will take
            // care of this.
            if (!prefConfig.mouseNavButtons && prefConfig.touchscreenMode != TouchscreenMode.DISABLED) {
                sendStreamMouseButton(MouseButtonPacket.BUTTON_RIGHT, true);
            }

            // Always return true, otherwise the back press will be propagated
            // up to the parent and finish the activity.
            return true;
        }

        boolean handled = false;

        if (ControllerHandler.isGameControllerDevice(event.getDevice())) {
            // Always try the controller handler first, unless it's an alphanumeric keyboard device.
            // Otherwise, controller handler will eat keyboard d-pad events.
            handled = controllerHandler.handleButtonDown(event);
            if (handled) setVirtualKeyboardSource(KeyboardInputSource.Gamepad);
        }

        // Try the keyboard handler if it wasn't handled as a game controller
        if (!handled) {
            // Let this method take duplicate key down events
            if (handleSpecialKeys(event.getKeyCode(), true)) {
                return true;
            }

            // Pass through keyboard input if we're not grabbing
            if (!grabbedInput) {
                return false;
            }

            // We'll send it as a raw key event if we have a key mapping, otherwise we'll send it
            // as UTF-8 text (if it's a printable character).
            short translated = keyboardTranslator.translate(event.getKeyCode(), event.getDeviceId());
            if (translated == 0) {
                // Make sure it has a valid Unicode representation and it's not a dead character
                // (which we don't support). If those are true, we can send it as UTF-8 text.
                //
                // NB: We need to be sure this happens before the getRepeatCount() check because
                // UTF-8 events don't auto-repeat on the host side.
                int unicodeChar = event.getUnicodeChar();
                if ((unicodeChar & KeyCharacterMap.COMBINING_ACCENT) == 0 && (unicodeChar & KeyCharacterMap.COMBINING_ACCENT_MASK) != 0) {
                    conn.sendUtf8Text(""+(char)unicodeChar);
                    return true;
                }

                return false;
            }

            // Eat repeat down events
            if (event.getRepeatCount() > 0) {
                return true;
            }

            sendStreamKey(streamKeyId(translated, event.getKeyCode()), KeyboardPacket.KEY_DOWN, getModifierState(event),
                    keyboardTranslator.hasNormalizedMapping(event.getKeyCode(), event.getDeviceId()) ? 0 : MoonBridge.SS_KBE_FLAG_NON_NORMALIZED);
        }

        return true;
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        return handleKeyUp(event) || super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean handleKeyUp(KeyEvent event) {
        if (streamKeyboardEditor != null) return false;
        // Pass-through virtual navigation keys
        if ((event.getFlags() & KeyEvent.FLAG_VIRTUAL_HARD_KEY) != 0) {
            return false;
        }

        // Handle a synthetic back button event that some Android OS versions
        // create as a result of a right-click.
        int eventSource = event.getSource();
        if ((eventSource == InputDevice.SOURCE_MOUSE ||
                eventSource == InputDevice.SOURCE_MOUSE_RELATIVE) &&
                event.getKeyCode() == KeyEvent.KEYCODE_BACK) {

            // Send the right mouse button event if mouse back and forward
            // are disabled. If they are enabled, handleMotionEvent() will take
            // care of this.
            if (!prefConfig.mouseNavButtons && prefConfig.touchscreenMode != TouchscreenMode.DISABLED) {
                sendStreamMouseButton(MouseButtonPacket.BUTTON_RIGHT, false);
            }

            // Always return true, otherwise the back press will be propagated
            // up to the parent and finish the activity.
            return true;
        }

        boolean handled = false;
        if (ControllerHandler.isGameControllerDevice(event.getDevice())) {
            // Always try the controller handler first, unless it's an alphanumeric keyboard device.
            // Otherwise, controller handler will eat keyboard d-pad events.
            handled = controllerHandler.handleButtonUp(event);
        }

        // Try the keyboard handler if it wasn't handled as a game controller
        if (!handled) {
            if (handleSpecialKeys(event.getKeyCode(), false)) {
                return true;
            }

            // Pass through keyboard input if we're not grabbing
            if (!grabbedInput) {
                return false;
            }

            short translated = keyboardTranslator.translate(event.getKeyCode(), event.getDeviceId());
            if (translated == 0) {
                // If we sent this event as UTF-8 on key down, also report that it was handled
                // when we get the key up event for it.
                int unicodeChar = event.getUnicodeChar();
                return (unicodeChar & KeyCharacterMap.COMBINING_ACCENT) == 0 && (unicodeChar & KeyCharacterMap.COMBINING_ACCENT_MASK) != 0;
            }

            sendStreamKey(streamKeyId(translated, event.getKeyCode()), KeyboardPacket.KEY_UP, getModifierState(event),
                    keyboardTranslator.hasNormalizedMapping(event.getKeyCode(), event.getDeviceId()) ? 0 : MoonBridge.SS_KBE_FLAG_NON_NORMALIZED);
        }

        return true;
    }

    @Override
    public boolean onKeyMultiple(int keyCode, int repeatCount, KeyEvent event) {
        return handleKeyMultiple(event) || super.onKeyMultiple(keyCode, repeatCount, event);
    }

    private boolean handleKeyMultiple(KeyEvent event) {
        if (streamKeyboardEditor != null) return false;
        // We can receive keys from a software keyboard that don't correspond to any existing
        // KEYCODE value. Android will give those to us as an ACTION_MULTIPLE KeyEvent.
        //
        // Despite the fact that the Android docs say this is unused since API level 29, these
        // events are still sent as of Android 13 for the above case.
        //
        // For other cases of ACTION_MULTIPLE, we will not report those as handled so hopefully
        // they will be passed to us again as regular singular key events.
        if (event.getKeyCode() != KeyEvent.KEYCODE_UNKNOWN || event.getCharacters() == null) {
            return false;
        }

        conn.sendUtf8Text(event.getCharacters());
        return true;
    }

    private TouchContext getTouchContext(int actionIndex)
    {
        if (actionIndex < touchContextMap.length) {
            return touchContextMap[actionIndex];
        }
        else {
            return null;
        }
    }

    private void configureTouchscreenMode(TouchscreenMode mode) {
        if (prefConfig.touchscreenMode == mode && touchContextMap[0] != null) {
            return;
        }
        cancelNativeTouch();
        if (multiGestureTouchpad != null) {
            multiGestureTouchpad.cancel();
            multiGestureTouchpad = null;
        }
        if (mode == TouchscreenMode.TRACKPAD_GESTURES) {
            multiGestureTouchpad = new MultiGestureTouchpad(conn, streamView, prefConfig);
        }
        threeFingerDownTime = 0;
        prefConfig.touchscreenMode = mode;
        nativeTouchEnabled = mode == TouchscreenMode.NATIVE_TOUCH && nativeTouchSupported;
        for (int i = 0; i < touchContextMap.length; i++) {
            if (touchContextMap[i] != null) {
                touchContextMap[i].cancelTouch();
            }
            touchContextMap[i] = mode.usesRelativeTouchContext()
                    ? new RelativeTouchContext(conn, i, REFERENCE_HORIZ_RES, REFERENCE_VERT_RES, streamView, prefConfig, mode)
                    : new AbsoluteTouchContext(conn, i, streamView, mode == TouchscreenMode.SWAPPED_MOUSE);
        }
    }

    private void cancelMultiGestureTouchpad() {
        if (multiGestureTouchpad != null) {
            multiGestureTouchpad.cancel();
        }
    }

    @Override
    public void toggleKeyboard() {
        LimeLog.info("Toggling keyboard overlay");
        InputMethodManager inputManager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        inputManager.toggleSoftInput(0, 0);
    }

    @Override
    public void onBackPressed() {
        if (streamKeyboardEditor != null) {
            super.onBackPressed();
        } else if (streamFullKeyboard != null) {
            streamFullKeyboard.dismiss();
        } else if (streamMenuDialog != null) {
            streamMenuDialog.onBackPressed();
        } else if (connected) {
            showStreamMenu();
        } else {
            super.onBackPressed();
        }
    }

    private void showStreamMenu() {
        if (!connected || isFinishing() || isDestroyed() ||
                streamMenuDialog != null || streamKeyboardEditor != null || streamFullKeyboard != null || !hasWindowFocus()) {
            return;
        }

        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(streamView.getWindowToken(), 0);
        releaseStreamInput();
        controllerHandler.setStreamInputSuspended(true);
        controllerHandler.disableSensors();
        restoreInputAfterStreamMenu = grabbedInput;
        setInputGrabState(false);

        VirtualController.ControllerMode controlsMode = virtualController != null
                ? virtualController.getControllerMode() : VirtualController.ControllerMode.Active;
        TouchscreenMode activeTouchMode = prefConfig.touchscreenMode == TouchscreenMode.NATIVE_TOUCH && !nativeTouchEnabled
                ? TouchscreenMode.DIRECT_MOUSE : prefConfig.touchscreenMode;
        StreamDisplaySettings displaySettings = new StreamDisplaySettings(prefConfig, streamBitrateKbps);
        streamMenuDialog = StreamMenu.show(this, streamZoomGestures.isZoomModeEnabled(), appName,
                prefConfig.enablePerfOverlay, onScreenControlsVisible,
                controlsMode, virtualKeyboardVisible, activeTouchMode, nativeTouchSupported,
                prefConfig.absoluteMouseMode, prefConfig,
                displaySettings, conn.isAdaptiveBitrateSupported(), this::applyStreamDisplaySettings,
                performanceBar, this::onPerformanceBarChanged,
                this::onStreamMenuAction, this::onStreamMenuClosed);
    }

    private void onPerformanceBarChanged(StreamPerformanceBarOptions options) {
        performanceBar = options;
        refreshPerformanceDisplay();
    }

    private void applyStreamDisplaySettings(StreamDisplaySettings settings) {
        if (!connected || ignoreConnectionFailure()) {
            return;
        }
        displayMobileBitrate = usingMobileBitrate;
        displayOverride = settings;
        nextReconnectAttempt = 1;
        recreateForReconnect();
    }

    private void refreshPerformanceDisplay() {
        performanceOverlayView.configure(prefConfig.enablePerfOverlay, performanceBar);
        decoderRenderer.setPerformanceOverlayEnabled(performanceOverlayView.getVisibility() == View.VISIBLE);
    }

    private boolean onStreamMenuAction(StreamMenu.Action action) {
        if (action.getTouchscreenMode() != null) {
            configureTouchscreenMode(action.getTouchscreenMode());
            return false;
        }
        switch (action) {
            case Disconnect:
                disconnectRequested = true;
                return true;
            case Statistics:
                prefConfig.enablePerfOverlay = !prefConfig.enablePerfOverlay;
                refreshPerformanceDisplay();
                return false;
            case VirtualKeyboard:
                setVirtualKeyboardVisible(!virtualKeyboardVisible);
                return false;
            case Controls:
                setOnScreenControlsVisible(!onScreenControlsVisible);
                return false;
            case MoveControls:
                virtualController.setControllerMode(VirtualController.ControllerMode.MoveButtons);
                return false;
            case ResizeControls:
                virtualController.setControllerMode(VirtualController.ControllerMode.ResizeButtons);
                return false;
            case SaveControls:
                virtualController.setControllerMode(VirtualController.ControllerMode.Active);
                VirtualControllerConfigurationLoader.saveProfile(virtualController, this);
                return false;
            case RelativeMouse:
                prefConfig.absoluteMouseMode = false;
                return false;
            case AbsoluteMouse:
                prefConfig.absoluteMouseMode = true;
                return false;
            default:
                // Close the menu before opening another input surface.
                return true;
        }
    }

    private void onStreamMenuClosed(StreamMenu.Action action) {
        if (streamMenuDialog == null) {
            return;
        }
        streamMenuDialog = null;
        if (!connected || isFinishing() || isDestroyed()) {
            return;
        }

        if (action == StreamMenu.Action.Disconnect) {
            stopConnection();
            finish();
            return;
        }
        if (action == StreamMenu.Action.ApplyDisplay) {
            return;
        }

        if (action == StreamMenu.Action.EditVirtualKeyboard) {
            FrameLayout frame = (FrameLayout) streamView.getParent();
            ensureVirtualKeyboard(frame);
            virtualKeyboard.setCursorCaptured(restoreInputAfterStreamMenu && !cursorVisible);
            virtualKeyboard.setShown(true);
            streamKeyboardEditor = new StreamKeyboardEditor(frame, virtualKeyboard, this::onStreamKeyboardEditorClosed);
            return;
        }
        if (action == StreamMenu.Action.FullKeyboard) {
            streamFullKeyboard = new StreamFullKeyboard(this, (code, down) -> {
                if (connected) sendVirtualKey(code, down);
                return kotlin.Unit.INSTANCE;
            }, () -> {
                if (streamFullKeyboard == null) return;
                streamFullKeyboard = null;
                if (connected && !isFinishing() && !isDestroyed()) restoreStreamInputAfterMenu();
            });
            return;
        }
        restoreStreamInputAfterMenu();
        if (action == StreamMenu.Action.Zoom) {
            boolean enabled = !streamZoomGestures.isZoomModeEnabled();
            streamZoomGestures.setZoomModeEnabled(enabled);
            if (enabled) Toast.makeText(this, R.string.miuix_stream_zoom_hint, Toast.LENGTH_SHORT).show();
        }
        if (action == StreamMenu.Action.Keyboard) {
            openKeyboardOnFocus = true;
            openStreamKeyboardIfFocused();
        }
    }

    private void onStreamKeyboardEditorClosed(boolean saved) {
        if (streamKeyboardEditor == null) return;
        streamKeyboardEditor = null;
        if (!connected || isFinishing() || isDestroyed()) return;
        if (saved) virtualKeyboardVisible = true;
        setVirtualKeyboardVisible(virtualKeyboardVisible);
        restoreStreamInputAfterMenu();
    }

    private void restoreStreamInputAfterMenu() {
        controllerHandler.setStreamInputSuspended(false);
        controllerHandler.enableSensors();
        setInputGrabState(restoreInputAfterStreamMenu);
    }

    private void openStreamKeyboardIfFocused() {
        if (openKeyboardOnFocus && hasWindowFocus() && connected && !isFinishing()) {
            openKeyboardOnFocus = false;
            streamView.requestFocus();
            streamView.post(() -> {
                if (connected && streamMenuDialog == null && streamKeyboardEditor == null &&
                        hasWindowFocus() && !isFinishing()) {
                    getWindow().getInsetsController().show(WindowInsets.Type.ime());
                }
            });
        }
    }

    private void dismissStreamMenu() {
        openKeyboardOnFocus = false;
        dismissFullKeyboard();
        if (streamKeyboardEditor != null) {
            StreamKeyboardEditor editor = streamKeyboardEditor;
            streamKeyboardEditor = null;
            editor.discard();
        }
        if (streamMenuDialog != null) {
            android.app.Dialog dialog = streamMenuDialog;
            streamMenuDialog = null;
            dialog.dismiss();
        }
    }

    private void dismissFullKeyboard() {
        if (streamFullKeyboard != null) {
            StreamFullKeyboard keyboard = streamFullKeyboard;
            streamFullKeyboard = null;
            keyboard.dismiss();
        }
    }

    private void releaseStreamInput() {
        if (virtualKeyboard != null) virtualKeyboard.releaseAll();
        cancelNativeTouch();
        cancelMultiGestureTouchpad();
        for (TouchContext touchContext : touchContextMap) {
            touchContext.cancelTouch();
        }
        // Cancel split touch targets such as the on-screen controls too.
        long now = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, -1, -1, 0);
        ((FrameLayout) streamView.getParent()).dispatchTouchEvent(cancel);
        cancel.recycle();
        for (int i = 0; i < forwardedKeys.size(); i++) {
            sendForwardedKey(forwardedKeys.keyAt(i), KeyboardPacket.KEY_UP,
                    (byte) 0, (byte) forwardedKeys.valueAt(i));
        }
        forwardedKeys.clear();
        physicalStreamKeys.clear();
        virtualStreamKeys.clear();
        virtualAndroidKeys.clear();
        for (int button = MouseButtonPacket.BUTTON_LEFT; button <= MouseButtonPacket.BUTTON_X2; button++) {
            if (((forwardedMouseButtons | overlayMouseButtons) & (1 << button)) != 0) {
                conn.sendMouseButtonUp((byte) button);
            }
        }
        forwardedMouseButtons = 0;
        overlayMouseButtons = 0;
        lastButtonState = 0;
    }

    private void setOnScreenControlsVisible(boolean visible) {
        onScreenControlsVisible = visible;
        if (visible && virtualController == null) {
            virtualController = new VirtualController(controllerHandler, (FrameLayout) streamView.getParent(), this);
            refreshOnScreenControlsLayout();
            controllerHandler.enableOnScreenController();
        } else if (virtualController != null) {
            if (visible) virtualController.show();
            else virtualController.hide();
        }
    }

    private void refreshOnScreenControlsLayout() {
        virtualController.refreshLayout();
        if (!onScreenControlsVisible) virtualController.hide();
        if (virtualKeyboard != null) virtualKeyboard.bringToFront();
    }

    private void setVirtualKeyboardVisible(boolean visible) {
        virtualKeyboardVisible = visible;
        if (visible) ensureVirtualKeyboard((FrameLayout) streamView.getParent());
        if (virtualKeyboard != null) virtualKeyboard.setShown(visible);
    }

    private void ensureVirtualKeyboard(FrameLayout frame) {
        if (virtualKeyboard != null) return;
        frame.setMotionEventSplittingEnabled(true);
        virtualKeyboard = new VirtualKeyboardOverlay(this, this::sendVirtualBinding);
        frame.addView(virtualKeyboard, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        updateVirtualKeyboardCapture();
    }

    private void updateVirtualKeyboardCapture() {
        if (virtualKeyboard != null) {
            virtualKeyboard.setCursorCaptured(grabbedInput && !cursorVisible);
        }
    }

    private void setVirtualKeyboardSource(KeyboardInputSource source) {
        if (virtualKeyboardVisible) virtualKeyboard.setInputSource(source);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) {
            setVirtualKeyboardSource(KeyboardInputSource.Touch);
        }
        return super.dispatchTouchEvent(event);
    }

    private byte getVirtualKeyboardModifiers() {
        byte modifiers = 0;
        if (virtualAndroidKeys.get(KeyEvent.KEYCODE_SHIFT_LEFT) || virtualAndroidKeys.get(KeyEvent.KEYCODE_SHIFT_RIGHT)) {
            modifiers |= KeyboardPacket.MODIFIER_SHIFT;
        }
        if (virtualAndroidKeys.get(KeyEvent.KEYCODE_CTRL_LEFT) || virtualAndroidKeys.get(KeyEvent.KEYCODE_CTRL_RIGHT)) {
            modifiers |= KeyboardPacket.MODIFIER_CTRL;
        }
        if (virtualAndroidKeys.get(KeyEvent.KEYCODE_ALT_LEFT) || virtualAndroidKeys.get(KeyEvent.KEYCODE_ALT_RIGHT)) {
            modifiers |= KeyboardPacket.MODIFIER_ALT;
        }
        if (virtualAndroidKeys.get(KeyEvent.KEYCODE_META_LEFT) || virtualAndroidKeys.get(KeyEvent.KEYCODE_META_RIGHT)) {
            modifiers |= KeyboardPacket.MODIFIER_META;
        }
        return modifiers;
    }

    private void sendVirtualBinding(int code, boolean down) {
        if (!connected || (down && (streamMenuDialog != null || streamKeyboardEditor != null || streamFullKeyboard != null ||
                !hasWindowFocus()))) return;
        VirtualMouseBinding mouse = VirtualMouseBinding.fromCode(code);
        if (mouse != null) {
            if (mouse.getButton() != 0) {
                sendStreamMouseButton(mouse.getButton(), down, true);
            } else if (down) {
                conn.sendMouseScroll((byte) (mouse.getScroll() * prefConfig.virtualWheelDistance));
            }
            return;
        }
        sendVirtualKey(code, down);
    }

    private void sendVirtualKey(int code, boolean down) {
        short key = keyboardTranslator.translate(code, -1);
        if (key == 0 || virtualAndroidKeys.get(code) == down) return;
        int keyId = streamKeyId(key, code);

        if (down) virtualAndroidKeys.put(code, true);
        else virtualAndroidKeys.delete(code);

        // Two Android key codes can map to the same host key.
        for (int i = 0; i < virtualAndroidKeys.size(); i++) {
            int other = virtualAndroidKeys.keyAt(i);
            if (other != code && streamKeyId(keyboardTranslator.translate(other, -1), other) == keyId) return;
        }
        byte modifiers = applyKeySpecificModifiers(code, (byte) (modifierFlags | getVirtualKeyboardModifiers()));
        // Let Sunshine inject VK_NUMLOCK directly when "Always send scancodes" is disabled.
        // Its fixed scan code omits the extended bit and can be interpreted as Pause.
        byte flags = code == KeyEvent.KEYCODE_NUM_LOCK ? MoonBridge.SS_KBE_FLAG_NON_NORMALIZED : 0;
        sendStreamKey(keyId, down ? KeyboardPacket.KEY_DOWN : KeyboardPacket.KEY_UP, modifiers, flags, true);
    }

    private int streamKeyId(short key, int androidKeyCode) {
        int keyId = Short.toUnsignedInt(key);
        boolean extended = androidKeyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                androidKeyCode == KeyEvent.KEYCODE_SYSRQ || androidKeyCode == KeyEvent.KEYCODE_SCREENSHOT;
        if (extended && !conn.isNvidiaServerSoftware()) {
            keyId |= EXTENDED_STREAM_KEY;
        }
        return keyId;
    }

    private void sendStreamKey(int keyId, byte type, byte modifiers, byte flags) {
        sendStreamKey(keyId, type, modifiers, flags, false);
    }

    private void sendStreamKey(int keyId, byte type, byte modifiers, byte flags, boolean fromOverlay) {
        SparseBooleanArray source = fromOverlay ? virtualStreamKeys : physicalStreamKeys;
        SparseBooleanArray other = fromOverlay ? physicalStreamKeys : virtualStreamKeys;
        if (type == KeyboardPacket.KEY_DOWN) {
            source.put(keyId, true);
            if (other.get(keyId)) return;
            forwardedKeys.put(keyId, flags);
        } else {
            source.delete(keyId);
            if (other.get(keyId)) return;
            flags = (byte) forwardedKeys.get(keyId, flags);
            forwardedKeys.delete(keyId);
        }
        sendForwardedKey(keyId, type, modifiers, flags);
    }

    private void sendForwardedKey(int keyId, byte type, byte modifiers, byte flags) {
        if ((keyId & EXTENDED_STREAM_KEY) != 0) {
            modifiers |= KeyboardPacket.MODIFIER_EXTENDED;
        }
        conn.sendKeyboardInput((short) keyId, type, modifiers, flags);
    }

    private void sendStreamMouseButton(byte button, boolean down) {
        sendStreamMouseButton(button, down, false);
    }

    private void sendStreamMouseButton(byte button, boolean down, boolean fromOverlay) {
        int mask = 1 << button;
        int other = fromOverlay ? forwardedMouseButtons : overlayMouseButtons;
        if (fromOverlay) {
            overlayMouseButtons = down ? overlayMouseButtons | mask : overlayMouseButtons & ~mask;
        } else {
            forwardedMouseButtons = down ? forwardedMouseButtons | mask : forwardedMouseButtons & ~mask;
        }
        if ((other & mask) != 0) return;
        if (down) {
            conn.sendMouseButtonDown(button);
        } else {
            conn.sendMouseButtonUp(button);
        }
    }

    private byte getLiTouchTypeFromEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                return MoonBridge.LI_TOUCH_EVENT_DOWN;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                if ((event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
                    return MoonBridge.LI_TOUCH_EVENT_CANCEL;
                }
                else {
                    return MoonBridge.LI_TOUCH_EVENT_UP;
                }

            case MotionEvent.ACTION_MOVE:
                return MoonBridge.LI_TOUCH_EVENT_MOVE;

            case MotionEvent.ACTION_CANCEL:
                // ACTION_CANCEL applies to *all* pointers in the gesture, so it maps to CANCEL_ALL
                // rather than CANCEL. For a single pointer cancellation, that's indicated via
                // FLAG_CANCELED on a ACTION_POINTER_UP.
                // https://developer.android.com/develop/ui/views/touch-and-input/gestures/multi
                return MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL;

            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
                return MoonBridge.LI_TOUCH_EVENT_HOVER;

            case MotionEvent.ACTION_HOVER_EXIT:
                return MoonBridge.LI_TOUCH_EVENT_HOVER_LEAVE;

            case MotionEvent.ACTION_BUTTON_PRESS:
            case MotionEvent.ACTION_BUTTON_RELEASE:
                return MoonBridge.LI_TOUCH_EVENT_BUTTON_ONLY;

            default:
               return -1;
        }
    }

    private float[] getStreamViewRelativeNormalizedXY(View view, MotionEvent event, int pointerIndex) {
        float normalizedX = streamView.toVideoX(view, event.getX(pointerIndex));
        float normalizedY = streamView.toVideoY(view, event.getY(pointerIndex));

        normalizedX = Math.max(normalizedX, 0.0f);
        normalizedY = Math.max(normalizedY, 0.0f);

        normalizedX = Math.min(normalizedX, streamView.getWidth());
        normalizedY = Math.min(normalizedY, streamView.getHeight());

        normalizedX /= streamView.getWidth();
        normalizedY /= streamView.getHeight();

        return new float[] { normalizedX, normalizedY };
    }

    private static float normalizeValueInRange(float value, InputDevice.MotionRange range) {
        return (value - range.getMin()) / range.getRange();
    }

    private static float getPressureOrDistance(MotionEvent event, int pointerIndex) {
        InputDevice dev = event.getDevice();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
            case MotionEvent.ACTION_HOVER_EXIT:
                // Hover events report distance
                if (dev != null) {
                    InputDevice.MotionRange distanceRange = dev.getMotionRange(MotionEvent.AXIS_DISTANCE, event.getSource());
                    if (distanceRange != null) {
                        return normalizeValueInRange(event.getAxisValue(MotionEvent.AXIS_DISTANCE, pointerIndex), distanceRange);
                    }
                }
                return 0.0f;

            default:
                // Other events report pressure
                return event.getPressure(pointerIndex);
        }
    }

    private static short getRotationDegrees(MotionEvent event, int pointerIndex) {
        InputDevice dev = event.getDevice();
        if (dev != null) {
            if (dev.getMotionRange(MotionEvent.AXIS_ORIENTATION, event.getSource()) != null) {
                short rotationDegrees = (short) Math.toDegrees(event.getOrientation(pointerIndex));
                if (rotationDegrees < 0) {
                    rotationDegrees += 360;
                }
                return rotationDegrees;
            }
        }
        return MoonBridge.LI_ROT_UNKNOWN;
    }

    private static float[] polarToCartesian(float r, float theta) {
        return new float[] { (float)(r * Math.cos(theta)), (float)(r * Math.sin(theta)) };
    }

    private static float cartesianToR(float[] point) {
        return (float)Math.sqrt(Math.pow(point[0], 2) + Math.pow(point[1], 2));
    }

    private float[] getStreamViewNormalizedContactArea(MotionEvent event, int pointerIndex) {
        float orientation;

        // If the orientation is unknown, we'll just assume it's at a 45 degree angle and scale it by
        // X and Y scaling factors evenly.
        if (event.getDevice() == null || event.getDevice().getMotionRange(MotionEvent.AXIS_ORIENTATION, event.getSource()) == null) {
            orientation = (float)(Math.PI / 4);
        }
        else {
            orientation = event.getOrientation(pointerIndex);
        }

        float contactAreaMajor, contactAreaMinor;
        switch (event.getActionMasked()) {
            // Hover events report the tool size
            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
            case MotionEvent.ACTION_HOVER_EXIT:
                contactAreaMajor = event.getToolMajor(pointerIndex);
                contactAreaMinor = event.getToolMinor(pointerIndex);
                break;

            // Other events report contact area
            default:
                contactAreaMajor = event.getTouchMajor(pointerIndex);
                contactAreaMinor = event.getTouchMinor(pointerIndex);
                break;
        }

        // The contact area major axis is parallel to the orientation, so we simply convert
        // polar to cartesian coordinates using the orientation as theta.
        float[] contactAreaMajorCartesian = polarToCartesian(contactAreaMajor, orientation);

        // The contact area minor axis is perpendicular to the contact area major axis (and thus
        // the orientation), so rotate the orientation angle by 90 degrees.
        float[] contactAreaMinorCartesian = polarToCartesian(contactAreaMinor, (float)(orientation + (Math.PI / 2)));

        // Normalize the contact area to the stream view size
        contactAreaMajorCartesian[0] = Math.min(Math.abs(contactAreaMajorCartesian[0]), streamView.getWidth()) / streamView.getWidth();
        contactAreaMinorCartesian[0] = Math.min(Math.abs(contactAreaMinorCartesian[0]), streamView.getWidth()) / streamView.getWidth();
        contactAreaMajorCartesian[1] = Math.min(Math.abs(contactAreaMajorCartesian[1]), streamView.getHeight()) / streamView.getHeight();
        contactAreaMinorCartesian[1] = Math.min(Math.abs(contactAreaMinorCartesian[1]), streamView.getHeight()) / streamView.getHeight();

        // Convert the normalized values back into polar coordinates
        return new float[] { cartesianToR(contactAreaMajorCartesian), cartesianToR(contactAreaMinorCartesian) };
    }

    private boolean sendPenEventForPointer(View view, MotionEvent event, byte eventType, byte toolType, int pointerIndex) {
        byte penButtons = 0;
        if ((event.getButtonState() & MotionEvent.BUTTON_STYLUS_PRIMARY) != 0) {
            penButtons |= MoonBridge.LI_PEN_BUTTON_PRIMARY;
        }
        if ((event.getButtonState() & MotionEvent.BUTTON_STYLUS_SECONDARY) != 0) {
            penButtons |= MoonBridge.LI_PEN_BUTTON_SECONDARY;
        }

        byte tiltDegrees = MoonBridge.LI_TILT_UNKNOWN;
        InputDevice dev = event.getDevice();
        if (dev != null) {
            if (dev.getMotionRange(MotionEvent.AXIS_TILT, event.getSource()) != null) {
                tiltDegrees = (byte)Math.toDegrees(event.getAxisValue(MotionEvent.AXIS_TILT, pointerIndex));
            }
        }

        float[] normalizedCoords = getStreamViewRelativeNormalizedXY(view, event, pointerIndex);
        float[] normalizedContactArea = getStreamViewNormalizedContactArea(event, pointerIndex);
        return conn.sendPenEvent(eventType, toolType, penButtons,
                normalizedCoords[0], normalizedCoords[1],
                getPressureOrDistance(event, pointerIndex),
                normalizedContactArea[0], normalizedContactArea[1],
                getRotationDegrees(event, pointerIndex), tiltDegrees) != MoonBridge.LI_ERR_UNSUPPORTED;
    }

    private static byte convertToolTypeToStylusToolType(MotionEvent event, int pointerIndex) {
        switch (event.getToolType(pointerIndex)) {
            case MotionEvent.TOOL_TYPE_ERASER:
                return MoonBridge.LI_TOOL_TYPE_ERASER;
            case MotionEvent.TOOL_TYPE_STYLUS:
                return MoonBridge.LI_TOOL_TYPE_PEN;
            default:
                return MoonBridge.LI_TOOL_TYPE_UNKNOWN;
        }
    }

    private boolean trySendPenEvent(View view, MotionEvent event) {
        byte eventType = getLiTouchTypeFromEvent(event);
        if (eventType < 0) {
            return false;
        }

        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            // Move events may impact all active pointers
            boolean handledStylusEvent = false;
            for (int i = 0; i < event.getPointerCount(); i++) {
                byte toolType = convertToolTypeToStylusToolType(event, i);
                if (toolType == MoonBridge.LI_TOOL_TYPE_UNKNOWN) {
                    // Not a stylus pointer, so skip it
                    continue;
                }
                else {
                    // This pointer is a stylus, so we'll report that we handled this event
                    handledStylusEvent = true;
                }

                if (!sendPenEventForPointer(view, event, eventType, toolType, i)) {
                    // Pen events aren't supported by the host
                    return false;
                }
            }
            return handledStylusEvent;
        }
        else if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            // Cancel impacts all active pointers
            return conn.sendPenEvent(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL, MoonBridge.LI_TOOL_TYPE_UNKNOWN, (byte)0,
                    0, 0, 0, 0, 0,
                    MoonBridge.LI_ROT_UNKNOWN, MoonBridge.LI_TILT_UNKNOWN) != MoonBridge.LI_ERR_UNSUPPORTED;
        }
        else {
            // Up, Down, and Hover events are specific to the action index
            byte toolType = convertToolTypeToStylusToolType(event, event.getActionIndex());
            if (toolType == MoonBridge.LI_TOOL_TYPE_UNKNOWN) {
                // Not a stylus event
                return false;
            }
            return sendPenEventForPointer(view, event, eventType, toolType, event.getActionIndex());
        }
    }

    private int sendTouchEventForPointer(View view, MotionEvent event, byte eventType, int pointerIndex) {
        float[] normalizedCoords = getStreamViewRelativeNormalizedXY(view, event, pointerIndex);
        float[] normalizedContactArea = getStreamViewNormalizedContactArea(event, pointerIndex);
        return conn.sendTouchEvent(eventType, event.getPointerId(pointerIndex),
                normalizedCoords[0], normalizedCoords[1],
                Math.max(0.0f, Math.min(1.0f, event.getPressure(pointerIndex))),
                normalizedContactArea[0], normalizedContactArea[1],
                getRotationDegrees(event, pointerIndex));
    }

    private void cancelNativeTouch() {
        if (nativeTouchGestureActive || nativeTouchCancelPending) {
            nativeTouchGestureActive = false;
            nativeTouchCancelPending = conn.sendTouchEvent(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL, 0,
                    0, 0, 0, 0, 0, MoonBridge.LI_ROT_UNKNOWN) != 0;
        }
    }

    private void handleNativeTouch(View view, MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL) {
            cancelNativeTouch();
            return;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            cancelNativeTouch();
            if (nativeTouchCancelPending) {
                return;
            }
        } else if (!nativeTouchGestureActive) {
            // Ignore the tail of a gesture interrupted by focus loss or by the stream menu.
            return;
        }
        if (view == null || streamView.getWidth() == 0 || streamView.getHeight() == 0) {
            cancelNativeTouch();
            return;
        }

        byte eventType = getLiTouchTypeFromEvent(event);
        switch (action) {
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < event.getPointerCount(); i++) {
                    sendTouchEventForPointer(view, event, eventType, i);
                }
                break;
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                if (sendTouchEventForPointer(view, event, eventType, event.getActionIndex()) == 0) {
                    nativeTouchGestureActive = action != MotionEvent.ACTION_UP;
                } else {
                    cancelNativeTouch();
                }
                break;
        }
    }

    // Returns true if the event was consumed
    // NB: View is only present if called from a view callback
    private boolean handleMotionEvent(View view, MotionEvent event) {
        // Pass through mouse/touch/joystick input if we're not grabbing
        if (!grabbedInput) {
            return false;
        }

        int eventSource = event.getSource();
        int deviceSources = event.getDevice() != null ? event.getDevice().getSources() : 0;
        if ((eventSource & InputDevice.SOURCE_CLASS_JOYSTICK) != 0) {
            if (controllerHandler.handleMotionEvent(event)) {
                setVirtualKeyboardSource(KeyboardInputSource.Gamepad);
                return true;
            }
        }
        else if ((deviceSources & InputDevice.SOURCE_CLASS_JOYSTICK) != 0 && controllerHandler.tryHandleTouchpadEvent(event)) {
            setVirtualKeyboardSource(KeyboardInputSource.Gamepad);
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
                setVirtualKeyboardSource(KeyboardInputSource.Mouse);
                int buttonState = event.getButtonState();
                int changedButtons = buttonState ^ lastButtonState;

                // The DeX touchpad on the Fold 4 sends proper right click events using BUTTON_SECONDARY,
                // but doesn't send BUTTON_PRIMARY for a regular click. Instead it sends ACTION_DOWN/UP,
                // so we need to fix that up to look like a sane input event to process it correctly.
                if (eventSource == 12290) {
                    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                        buttonState |= MotionEvent.BUTTON_PRIMARY;
                    }
                    else if (event.getAction() == MotionEvent.ACTION_UP) {
                        buttonState &= ~MotionEvent.BUTTON_PRIMARY;
                    }
                    else {
                        // We may be faking the primary button down from a previous event,
                        // so be sure to add that bit back into the button state.
                        buttonState |= (lastButtonState & MotionEvent.BUTTON_PRIMARY);
                    }

                    changedButtons = buttonState ^ lastButtonState;
                }

                // Ignore mouse input if we're not capturing from our input source
                if (!inputCaptureProvider.isCapturingActive()) {
                    // We return true here because otherwise the events may end up causing
                    // Android to synthesize d-pad events.
                    return true;
                }

                // Always update the position before sending any button events. If we're
                // dealing with a stylus without hover support, our position might be
                // significantly different than before.
                if (inputCaptureProvider.eventHasRelativeMouseAxes(event)) {
                    // Send the deltas straight from the motion event
                    short deltaX = (short)inputCaptureProvider.getRelativeAxisX(event);
                    short deltaY = (short)inputCaptureProvider.getRelativeAxisY(event);

                    if (deltaX != 0 || deltaY != 0) {
                        sendExternalMouseDelta(deltaX, deltaY);
                    }
                }
                else if ((eventSource & InputDevice.SOURCE_CLASS_POSITION) != 0) {
                    // If this input device is not associated with the view itself (like a trackpad),
                    // we'll convert the device-specific coordinates to use to send the cursor position.
                    // This really isn't ideal but it's probably better than nothing.
                    //
                    // Trackpad on newer versions of Android (Oreo and later) should be caught by the
                    // relative axes case above. If we get here, we're on an older version that doesn't
                    // support pointer capture.
                    InputDevice device = event.getDevice();
                    if (device != null) {
                        InputDevice.MotionRange xRange = device.getMotionRange(MotionEvent.AXIS_X, eventSource);
                        InputDevice.MotionRange yRange = device.getMotionRange(MotionEvent.AXIS_Y, eventSource);

                        // All touchpads coordinate planes should start at (0, 0)
                        if (xRange != null && yRange != null && xRange.getMin() == 0 && yRange.getMin() == 0) {
                            int xMax = (int)xRange.getMax();
                            int yMax = (int)yRange.getMax();

                            // Touchpads must be smaller than (65535, 65535)
                            if (xMax <= Short.MAX_VALUE && yMax <= Short.MAX_VALUE) {
                                conn.sendMousePosition((short)event.getX(), (short)event.getY(),
                                                       (short)xMax, (short)yMax);
                            }
                        }
                    }
                }
                else if (view != null && trySendPenEvent(view, event)) {
                    // If our host supports pen events, send it directly
                    return true;
                }
                else if (view != null) {
                    // Otherwise send absolute position based on the view for SOURCE_CLASS_POINTER
                    updateMousePosition(view, event);
                }

                if (event.getActionMasked() == MotionEvent.ACTION_SCROLL) {
                    // Send the vertical scroll packet
                    conn.sendMouseHighResScroll((short)(event.getAxisValue(MotionEvent.AXIS_VSCROLL) * 120));
                    conn.sendMouseHighResHScroll((short)(event.getAxisValue(MotionEvent.AXIS_HSCROLL) * 120));
                }

                if ((changedButtons & MotionEvent.BUTTON_PRIMARY) != 0) {
                    if ((buttonState & MotionEvent.BUTTON_PRIMARY) != 0) {
                        sendStreamMouseButton(MouseButtonPacket.BUTTON_LEFT, true);
                    }
                    else {
                        sendStreamMouseButton(MouseButtonPacket.BUTTON_LEFT, false);
                    }
                }

                // Mouse secondary or stylus primary is right click (stylus down is left click)
                if ((changedButtons & (MotionEvent.BUTTON_SECONDARY | MotionEvent.BUTTON_STYLUS_PRIMARY)) != 0) {
                    if ((buttonState & (MotionEvent.BUTTON_SECONDARY | MotionEvent.BUTTON_STYLUS_PRIMARY)) != 0) {
                        sendStreamMouseButton(MouseButtonPacket.BUTTON_RIGHT, true);
                    }
                    else {
                        sendStreamMouseButton(MouseButtonPacket.BUTTON_RIGHT, false);
                    }
                }

                // Mouse tertiary or stylus secondary is middle click
                if ((changedButtons & (MotionEvent.BUTTON_TERTIARY | MotionEvent.BUTTON_STYLUS_SECONDARY)) != 0) {
                    if ((buttonState & (MotionEvent.BUTTON_TERTIARY | MotionEvent.BUTTON_STYLUS_SECONDARY)) != 0) {
                        sendStreamMouseButton(MouseButtonPacket.BUTTON_MIDDLE, true);
                    }
                    else {
                        sendStreamMouseButton(MouseButtonPacket.BUTTON_MIDDLE, false);
                    }
                }

                if (prefConfig.mouseNavButtons) {
                    if ((changedButtons & MotionEvent.BUTTON_BACK) != 0) {
                        if ((buttonState & MotionEvent.BUTTON_BACK) != 0) {
                            sendStreamMouseButton(MouseButtonPacket.BUTTON_X1, true);
                        }
                        else {
                            sendStreamMouseButton(MouseButtonPacket.BUTTON_X1, false);
                        }
                    }

                    if ((changedButtons & MotionEvent.BUTTON_FORWARD) != 0) {
                        if ((buttonState & MotionEvent.BUTTON_FORWARD) != 0) {
                            sendStreamMouseButton(MouseButtonPacket.BUTTON_X2, true);
                        }
                        else {
                            sendStreamMouseButton(MouseButtonPacket.BUTTON_X2, false);
                        }
                    }
                }

                // Handle stylus presses
                if (event.getPointerCount() == 1 && event.getActionIndex() == 0) {
                    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                        if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) {
                            lastAbsTouchDownTime = event.getEventTime();
                            lastAbsTouchDownX = event.getX(0);
                            lastAbsTouchDownY = event.getY(0);

                            // Stylus is left click
                            sendStreamMouseButton(MouseButtonPacket.BUTTON_LEFT, true);
                        } else if (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER) {
                            lastAbsTouchDownTime = event.getEventTime();
                            lastAbsTouchDownX = event.getX(0);
                            lastAbsTouchDownY = event.getY(0);

                            // Eraser is right click
                            sendStreamMouseButton(MouseButtonPacket.BUTTON_RIGHT, true);
                        }
                    }
                    else if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                        if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) {
                            lastAbsTouchUpTime = event.getEventTime();
                            lastAbsTouchUpX = event.getX(0);
                            lastAbsTouchUpY = event.getY(0);

                            // Stylus is left click
                            sendStreamMouseButton(MouseButtonPacket.BUTTON_LEFT, false);
                        } else if (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER) {
                            lastAbsTouchUpTime = event.getEventTime();
                            lastAbsTouchUpX = event.getX(0);
                            lastAbsTouchUpY = event.getY(0);

                            // Eraser is right click
                            sendStreamMouseButton(MouseButtonPacket.BUTTON_RIGHT, false);
                        }
                    }
                }

                lastButtonState = buttonState;
            }
            // This case is for fingers
            else
            {
                if (virtualController != null &&
                        (virtualController.getControllerMode() == VirtualController.ControllerMode.MoveButtons ||
                         virtualController.getControllerMode() == VirtualController.ControllerMode.ResizeButtons)) {
                    // Ignore presses when the virtual controller is being configured
                    return true;
                }

                if (nativeTouchEnabled) {
                    handleNativeTouch(view, event);
                    return true;
                }
                if (multiGestureTouchpad != null) {
                    return multiGestureTouchpad.onTouchEvent(view, event);
                }

                boolean relativeTouch = prefConfig.touchscreenMode.usesRelativeTouchContext();
                // Relative input uses physical finger travel. Absolute input uses video pixels.
                boolean fromVideo = view == streamView;
                float xScale = relativeTouch ? (fromVideo ? streamView.getScaleX() : 1f)
                        : (fromVideo ? 1f : 1f / streamView.getScaleX());
                float yScale = relativeTouch ? (fromVideo ? streamView.getScaleY() : 1f)
                        : (fromVideo ? 1f : 1f / streamView.getScaleY());
                float xOffset = relativeTouch || fromVideo ? 0f : -streamView.getX() * xScale;
                float yOffset = relativeTouch || fromVideo ? 0f : -streamView.getY() * yScale;
                int actionIndex = event.getActionIndex();

                int eventX = (int)(event.getX(actionIndex) * xScale + xOffset);
                int eventY = (int)(event.getY(actionIndex) * yScale + yOffset);

                // Special handling for 3 finger gesture
                if (event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN &&
                        event.getPointerCount() == 3) {
                    // Three fingers down
                    threeFingerDownTime = event.getEventTime();

                    // Cancel the first and second touches to avoid
                    // erroneous events
                    for (TouchContext aTouchContext : touchContextMap) {
                        aTouchContext.cancelTouch();
                    }

                    return true;
                }

                TouchContext context = getTouchContext(actionIndex);
                if (context == null) {
                    return false;
                }

                switch (event.getActionMasked())
                {
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_DOWN:
                    for (TouchContext touchContext : touchContextMap) {
                        touchContext.setPointerCount(event.getPointerCount());
                    }
                    context.touchDownEvent(eventX, eventY, event.getEventTime(), true);
                    break;
                case MotionEvent.ACTION_POINTER_UP:
                case MotionEvent.ACTION_UP:
                    if (event.getPointerCount() == 1 &&
                            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || (event.getFlags() & MotionEvent.FLAG_CANCELED) == 0)) {
                        // All fingers up
                        if (event.getEventTime() - threeFingerDownTime < THREE_FINGER_TAP_THRESHOLD) {
                            // This is a 3 finger tap to bring up the keyboard
                            toggleKeyboard();
                            return true;
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
                        context.cancelTouch();
                    }
                    else {
                        context.touchUpEvent(eventX, eventY, event.getEventTime());
                    }

                    for (TouchContext touchContext : touchContextMap) {
                        touchContext.setPointerCount(event.getPointerCount() - 1);
                    }
                    if (actionIndex == 0 && event.getPointerCount() > 1 && !context.isCancelled()) {
                        // The original secondary touch now becomes primary
                        context.touchDownEvent(
                                (int)(event.getX(1) * xScale + xOffset),
                                (int)(event.getY(1) * yScale + yOffset),
                                event.getEventTime(), false);
                    }
                    break;
                case MotionEvent.ACTION_MOVE:
                    // ACTION_MOVE is special because it always has actionIndex == 0
                    // We'll call the move handlers for all indexes manually

                    // First process the historical events
                    for (int i = 0; i < event.getHistorySize(); i++) {
                        for (TouchContext aTouchContextMap : touchContextMap) {
                            if (aTouchContextMap.getActionIndex() < event.getPointerCount())
                            {
                                aTouchContextMap.touchMoveEvent(
                                        (int)(event.getHistoricalX(aTouchContextMap.getActionIndex(), i) * xScale + xOffset),
                                        (int)(event.getHistoricalY(aTouchContextMap.getActionIndex(), i) * yScale + yOffset),
                                        event.getHistoricalEventTime(i));
                            }
                        }
                    }

                    // Now process the current values
                    for (TouchContext aTouchContextMap : touchContextMap) {
                        if (aTouchContextMap.getActionIndex() < event.getPointerCount())
                        {
                            aTouchContextMap.touchMoveEvent(
                                    (int)(event.getX(aTouchContextMap.getActionIndex()) * xScale + xOffset),
                                    (int)(event.getY(aTouchContextMap.getActionIndex()) * yScale + yOffset),
                                    event.getEventTime());
                        }
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    for (TouchContext aTouchContext : touchContextMap) {
                        aTouchContext.cancelTouch();
                        aTouchContext.setPointerCount(0);
                    }
                    break;
                default:
                    return false;
                }
            }

            // Handled a known source
            return true;
        }

        // Unknown class
        return false;
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        return handleMotionEvent(null, event) || super.onGenericMotionEvent(event);

    }

    private void updateMousePosition(View touchedView, MotionEvent event) {
        float eventX = streamView.toVideoX(touchedView, event.getX(0));
        float eventY = streamView.toVideoY(touchedView, event.getY(0));

        if (event.getPointerCount() == 1 && event.getActionIndex() == 0 &&
                (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER ||
                event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS))
        {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_HOVER_ENTER:
                case MotionEvent.ACTION_HOVER_EXIT:
                case MotionEvent.ACTION_HOVER_MOVE:
                    if (event.getEventTime() - lastAbsTouchUpTime <= STYLUS_UP_DEAD_ZONE_DELAY &&
                            Math.sqrt(Math.pow(eventX - lastAbsTouchUpX, 2) + Math.pow(eventY - lastAbsTouchUpY, 2)) <= STYLUS_UP_DEAD_ZONE_RADIUS) {
                        // Enforce a small deadzone between touch up and hover or touch down to allow more precise double-clicking
                        return;
                    }
                    break;

                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    if (event.getEventTime() - lastAbsTouchDownTime <= STYLUS_DOWN_DEAD_ZONE_DELAY &&
                            Math.sqrt(Math.pow(eventX - lastAbsTouchDownX, 2) + Math.pow(eventY - lastAbsTouchDownY, 2)) <= STYLUS_DOWN_DEAD_ZONE_RADIUS) {
                        // Enforce a small deadzone between touch down and move or touch up to allow more precise double-clicking
                        return;
                    }
                    break;
            }
        }

        // We may get values slightly outside our view region on ACTION_HOVER_ENTER and ACTION_HOVER_EXIT.
        // Normalize these to the view size. We can't just drop them because we won't always get an event
        // right at the boundary of the view, so dropping them would result in our cursor never really
        // reaching the sides of the screen.
        eventX = Math.min(Math.max(eventX, 0), streamView.getWidth());
        eventY = Math.min(Math.max(eventY, 0), streamView.getHeight());

        conn.sendMousePosition((short)eventX, (short)eventY, (short)streamView.getWidth(), (short)streamView.getHeight());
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
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (spinner != null) {
                    spinner.setMessage(getResources().getString(R.string.conn_starting) + " " + stage);
                }
            }
        });
    }

    @Override
    public void stageComplete(String stage) {
    }

    private void stopConnection() {
        dismissStreamMenu();
        if (!attemptedConnection || streamStopped) {
            return;
        }
        streamStopped = true;
        if (backgroundServiceStarted) {
            stopService(new Intent(this, StreamNotificationService.class));
            backgroundServiceStarted = false;
        }
        if (streamNetworkCallback != null) {
            getSystemService(ConnectivityManager.class).unregisterNetworkCallback(streamNetworkCallback);
            streamNetworkCallback = null;
        }
        if (connected) {
            releaseStreamInput();
            setInputGrabState(false);
        }
        if (virtualKeyboard != null) virtualKeyboard.setShown(false);
        cancelNativeTouch();
        cancelMultiGestureTouchpad();
        nativeTouchEnabled = false;
        nativeTouchSupported = false;
        nativeTouchCancelPending = false;
        connected = false;
        conn.stop();
        controllerHandler.stop();
        releaseStreamWifiLocks();
        UiHelper.notifyStreamEnded(this);
    }

    private void releaseStreamWifiLocks() {
        if (lowLatencyWifiLock != null && lowLatencyWifiLock.isHeld()) {
            lowLatencyWifiLock.release();
        }
        if (highPerfWifiLock != null && highPerfWifiLock.isHeld()) {
            highPerfWifiLock.release();
        }
    }

    private void retainStreamForReturn() {
        if (prefConfig.backgroundStreamBehavior == BackgroundStreamBehavior.DISCONNECT ||
                replacingStream || disconnectRequested || displayedFailureDialog || isFinishing() ||
                nextReconnectAttempt != 0 || !(connected || reconnectAttempt != 0)) {
            return;
        }
        nextReconnectAttempt = connected ? 1 : reconnectAttempt;
        reconnectAt = SystemClock.uptimeMillis();
        waitForNetworkUntil = reconnectAt + WAIT_FOR_NETWORK_MS;
    }

    private void showReconnectSpinner(int attempt) {
        spinner = SpinnerDialog.displayDialog(this, getString(R.string.miuix_reconnecting_title),
                getString(R.string.miuix_reconnect_attempt, attempt, MAX_RECONNECT_ATTEMPTS), this::cancelConnection);
    }

    private void dismissConnectionSpinner() {
        if (spinner != null) {
            spinner.dismiss();
            spinner = null;
        }
    }

    private void scheduleReconnect() {
        if (!resumed || recreatingStream || nextReconnectAttempt == 0 || disconnectRequested || isFinishing() || isDestroyed()) {
            return;
        }
        if (spinner == null) {
            showReconnectSpinner(nextReconnectAttempt);
        }
        reconnectHandler.removeCallbacks(reconnect);
        reconnectHandler.postAtTime(reconnect, reconnectAt);
    }

    private void reconnectWhenReady() {
        if (!resumed || recreatingStream || nextReconnectAttempt == 0 || disconnectRequested || isFinishing() || isDestroyed()) {
            return;
        }
        if (SystemClock.uptimeMillis() < waitForNetworkUntil &&
                getSystemService(ConnectivityManager.class).getActiveNetwork() == null) {
            reconnectHandler.postDelayed(reconnect, 1000);
            return;
        }
        LimeLog.info("Reconnecting to the existing stream, attempt " + nextReconnectAttempt);
        recreateForReconnect();
    }

    private void recreateForReconnect() {
        // The old Activity loses its surface during recreation, even with background disconnect enabled.
        recreatingStream = true;
        reconnectHandler.removeCallbacks(reconnect);
        dismissConnectionSpinner();
        stopConnection();
        recreate();
    }

    private void cancelConnection() {
        disconnectRequested = true;
        nextReconnectAttempt = 0;
        reconnectHandler.removeCallbacks(reconnect);
        stopConnection();
        finish();
    }

    private boolean retryConnection() {
        if (!prefConfig.autoReconnect ||
                (!resumed && prefConfig.backgroundStreamBehavior == BackgroundStreamBehavior.DISCONNECT)) {
            return false;
        }
        int previousAttempts = connected && SystemClock.elapsedRealtime() - streamStartedAt >= STABLE_STREAM_MS
                ? 0 : reconnectAttempt;
        if (previousAttempts >= MAX_RECONNECT_ATTEMPTS) {
            return false;
        }
        nextReconnectAttempt = previousAttempts + 1;
        reconnectAt = SystemClock.uptimeMillis() + 1000L * nextReconnectAttempt;
        waitForNetworkUntil = reconnectAt + WAIT_FOR_NETWORK_MS;
        dismissConnectionSpinner();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        stopConnection();
        scheduleReconnect();
        return true;
    }

    private void watchStreamNetwork() {
        ConnectivityManager manager = getSystemService(ConnectivityManager.class);
        streamNetworkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onLost(Network network) {
                if (streamNetworkCallback == this && connected && !ignoreConnectionFailure()) {
                    connectionTerminated(OsConstants.ENETDOWN);
                }
            }
        };
        manager.registerDefaultNetworkCallback(streamNetworkCallback, reconnectHandler);
    }

    private boolean canKeepStreamConnected() {
        return connected && !ignoreConnectionFailure() &&
                prefConfig.backgroundStreamBehavior.keepsConnection();
    }

    private void startBackgroundStreamService() {
        try {
            startService(new Intent(this, StreamNotificationService.class));
            backgroundServiceStarted = true;
        } catch (IllegalStateException | SecurityException e) {
            LimeLog.warning("Could not start the background stream service: " + e);
        }
    }

    private boolean ignoreConnectionFailure() {
        return streamStopped || displayedFailureDialog || disconnectRequested || replacingStream ||
                isFinishing() || isDestroyed();
    }

    private static boolean isNetworkTermination(int errorCode) {
        return errorCode == MoonBridge.ML_ERROR_NO_VIDEO_TRAFFIC ||
                errorCode == MoonBridge.ML_ERROR_NO_VIDEO_FRAME ||
                errorCode == -1 || errorCode == OsConstants.ECONNRESET ||
                errorCode == OsConstants.ECONNABORTED || errorCode == OsConstants.ETIMEDOUT ||
                errorCode == OsConstants.ENETDOWN || errorCode == OsConstants.ENETUNREACH ||
                errorCode == OsConstants.EHOSTUNREACH || errorCode == OsConstants.EPIPE ||
                errorCode == OsConstants.ENOTCONN || errorCode == OsConstants.ECONNREFUSED;
    }

    private void checkConnectionPorts(int portFlags, IntConsumer onResult) {
        if (portFlags == 0) {
            onResult.accept(MoonBridge.ML_TEST_RESULT_INCONCLUSIVE);
            return;
        }
        new Thread(() -> {
            int result = MoonBridge.testClientConnectivity(ServerHelper.CONNECTION_TEST_SERVER, 443, portFlags);
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed() && !replacingStream) {
                    onResult.accept(result);
                }
            });
        }, "MoonlightConnectionTest").start();
    }

    @Override
    public void stageFailed(final String stage, final int portFlags, final int errorCode) {
        runOnUiThread(() -> {
            if (ignoreConnectionFailure()) {
                return;
            }
            if (reconnectAttempt != 0 && (errorCode == NvConnection.RESUME_NETWORK_ERROR ||
                    (portFlags != 0 && isNetworkTermination(errorCode))) && retryConnection()) {
                return;
            }
            displayedFailureDialog = true;
            dismissConnectionSpinner();
            if (errorCode == NvConnection.RESUME_SESSION_ENDED) {
                Dialog.displayDialog(this, getString(R.string.conn_terminated_title),
                        getString(R.string.miuix_reconnect_session_ended), true);
                return;
            }
            checkConnectionPorts(portFlags, portTestResult -> {
                LimeLog.severe(stage + " failed: " + errorCode);

                // If video initialization failed and the surface is still valid, display extra information for the user
                if (stage.contains("video") && streamView.getHolder().getSurface().isValid()) {
                    Toast.makeText(Game.this, getResources().getText(R.string.video_decoder_init_failed), Toast.LENGTH_LONG).show();
                }

                String dialogText = getResources().getString(R.string.conn_error_msg) + " " + stage +" (error "+errorCode+")";

                if (portFlags != 0) {
                    dialogText += "\n\n" + getResources().getString(R.string.check_ports_msg) + "\n" +
                            MoonBridge.stringifyPortFlags(portFlags, "\n");
                }

                if (portTestResult != MoonBridge.ML_TEST_RESULT_INCONCLUSIVE && portTestResult != 0)  {
                    dialogText += "\n\n" + getResources().getString(R.string.nettest_text_blocked);
                }

                Dialog.displayDialog(Game.this, getResources().getString(R.string.conn_error_title), dialogText, true);
            });
        });
    }

    @Override
    public void connectionTerminated(final int errorCode) {
        runOnUiThread(() -> {
            if (ignoreConnectionFailure()) {
                return;
            }
            if ((connected || reconnectAttempt != 0) && isNetworkTermination(errorCode) && retryConnection()) {
                return;
            }
            // Let the display go to sleep now
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            displayedFailureDialog = true;
            LimeLog.severe("Connection terminated: " + errorCode);
            stopConnection();
            dismissConnectionSpinner();
            if (errorCode == MoonBridge.ML_ERROR_GRACEFUL_TERMINATION) {
                finish();
                return;
            }
            int portFlags = MoonBridge.getPortFlagsFromTerminationErrorCode(errorCode);
            checkConnectionPorts(portFlags, portTestResult -> {
                String message;

                if (portTestResult != MoonBridge.ML_TEST_RESULT_INCONCLUSIVE && portTestResult != 0) {
                    // If we got a blocked result, that supersedes any other error message
                    message = getResources().getString(R.string.nettest_text_blocked);
                }
                else {
                    switch (errorCode) {
                        case MoonBridge.ML_ERROR_NO_VIDEO_TRAFFIC:
                            message = getResources().getString(R.string.no_video_received_error);
                            break;

                        case MoonBridge.ML_ERROR_NO_VIDEO_FRAME:
                            message = getResources().getString(R.string.no_frame_received_error);
                            break;

                        case MoonBridge.ML_ERROR_UNEXPECTED_EARLY_TERMINATION:
                        case MoonBridge.ML_ERROR_PROTECTED_CONTENT:
                            message = getResources().getString(R.string.early_termination_error);
                            break;

                        case MoonBridge.ML_ERROR_FRAME_CONVERSION:
                            message = getResources().getString(R.string.frame_conversion_error);
                            break;

                        default:
                            String errorCodeString;
                            // We'll assume large errors are hex values
                            if (Math.abs(errorCode) > 1000) {
                                errorCodeString = Integer.toHexString(errorCode);
                            }
                            else {
                                errorCodeString = Integer.toString(errorCode);
                            }
                            message = getResources().getString(R.string.conn_terminated_msg) + "\n\n" +
                                    getResources().getString(R.string.error_code_prefix) + " " + errorCodeString;
                            break;
                    }
                }

                if (portFlags != 0) {
                    message += "\n\n" + getResources().getString(R.string.check_ports_msg) + "\n" +
                            MoonBridge.stringifyPortFlags(portFlags, "\n");
                }

                Dialog.displayDialog(Game.this, getResources().getString(R.string.conn_terminated_title),
                        message, true);
            });
        });
    }

    @Override
    public void connectionStatusUpdate(final int connectionStatus) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (prefConfig.disableWarnings) {
                    return;
                }

                if (connectionStatus == MoonBridge.CONN_STATUS_POOR) {
                    if (prefConfig.bitrate > 5000) {
                        notificationOverlayView.setText(getResources().getString(R.string.slow_connection_msg));
                    }
                    else {
                        notificationOverlayView.setText(getResources().getString(R.string.poor_connection_msg));
                    }

                    notificationOverlayView.setVisibility(View.VISIBLE);
                }
                else if (connectionStatus == MoonBridge.CONN_STATUS_OKAY) {
                    notificationOverlayView.setVisibility(View.GONE);
                }
            }
        });
    }

    @Override
    public void connectionStarted() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (streamStopped || isFinishing() || isDestroyed()) {
                    return;
                }
                dismissConnectionSpinner();
                connected = true;
                streamStartedAt = SystemClock.elapsedRealtime();
                if (prefConfig.autoReconnect) {
                    watchStreamNetwork();
                }
                if (canKeepStreamConnected()) {
                    startBackgroundStreamService();
                }
                nativeTouchSupported = MoonBridge.isNativeTouchSupported();
                nativeTouchEnabled = prefConfig.touchscreenMode == TouchscreenMode.NATIVE_TOUCH && nativeTouchSupported;
                if (prefConfig.touchscreenMode == TouchscreenMode.NATIVE_TOUCH && !nativeTouchSupported) {
                    Toast.makeText(Game.this, R.string.miuix_touchscreen_native_unavailable, Toast.LENGTH_LONG).show();
                }
                conn.startAdaptiveBitrate(decoderRenderer::getAdaptiveBitrateFeedback);

                // Hide the mouse cursor now after a short delay.
                // Doing it before dismissing the spinner seems to be undone
                // when the spinner gets displayed. On Android Q, even now
                // is too early to capture. We will delay a second to allow
                // the spinner to dismiss before capturing.
                Handler h = new Handler();
                h.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (resumed && connected && streamMenuDialog == null && streamKeyboardEditor == null &&
                                streamFullKeyboard == null && !isFinishing()) {
                            setInputGrabState(true);
                        }
                    }
                }, 500);

                // Keep the display on
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

                // Update GameManager state to indicate we're in game
                UiHelper.notifyStreamConnected(Game.this);

                hideSystemUi(1000);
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
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (!streamStopped && !isFinishing() && !isDestroyed()) {
                    Toast.makeText(Game.this, message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    @Override
    public void displayTransientMessage(final String message) {
        if (!prefConfig.disableWarnings) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(Game.this, message, Toast.LENGTH_LONG).show();
                }
            });
        }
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

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (!surfaceCreated) {
            throw new IllegalStateException("Surface changed before creation!");
        }

        if (disconnectRequested || isFinishing() || recreatingStream || replacingStream) {
            return;
        }
        if (!attemptedConnection) {
            attemptedConnection = true;

            // Update GameManager state to indicate we're "loading" while connecting
            UiHelper.notifyStreamConnecting(Game.this);

            decoderRenderer.setRenderTarget(holder.getSurface());
            audioRenderer = new AndroidAudioRenderer(this, prefConfig.enableAudioFx);
            conn.start(audioRenderer, decoderRenderer, this);
        } else if (canKeepStreamConnected()) {
            if (decoderRenderer.switchRenderTarget(holder.getSurface())) {
                decoderRenderer.setVideoOutputHidden(streamInBackground);
            } else {
                retainStreamForReturn();
                stopConnection();
                scheduleReconnect();
            }
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        float desiredFrameRate;

        surfaceCreated = true;

        // Android will pick the lowest matching refresh rate for a given frame rate value, so we want
        // to report the true FPS value if refresh rate reduction is enabled. We also report the true
        // FPS value if there's no suitable matching refresh rate. In that case, Android could try to
        // select a lower refresh rate that avoids uneven pull-down (ex: 30 Hz for a 60 FPS stream on
        // a display that maxes out at 50 Hz).
        if (mayReduceRefreshRate() || desiredRefreshRate < prefConfig.fps) {
            desiredFrameRate = prefConfig.fps;
        }
        else {
            // Otherwise, we will pretend that our frame rate matches the refresh rate we picked in
            // prepareDisplayForRendering(). This will usually be the highest refresh rate that our
            // frame rate evenly divides into, which ensures the lowest possible display latency.
            desiredFrameRate = desiredRefreshRate;
        }

        // Tell the OS about our frame rate to allow it to adapt the display refresh rate appropriately
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // We want to change frame rate even if it's not seamless, since prepareDisplayForRendering()
            // will not set the display mode on S+ if it only differs by the refresh rate. It depends
            // on us to trigger the frame rate switch here.
            holder.getSurface().setFrameRate(desiredFrameRate,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                    Surface.CHANGE_FRAME_RATE_ALWAYS);
        }
        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            holder.getSurface().setFrameRate(desiredFrameRate,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE);
        }

        // Disable producer throttling on the underlying surface for reduced latency
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            holder.getSurface().setProducerThrottlingEnabled(false);
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        if (!surfaceCreated) {
            throw new IllegalStateException("Surface destroyed before creation!");
        }
        surfaceCreated = false;
        if (recreatingStream || replacingStream) {
            return;
        }

        if (attemptedConnection) {
            if (canKeepStreamConnected()) {
                decoderRenderer.setVideoOutputHidden(true);
                if (decoderRenderer.switchRenderTarget(null)) {
                    return;
                }
            }
            // Let the decoder know immediately that the surface is gone
            decoderRenderer.prepareForStop();
            retainStreamForReturn();
            stopConnection();
            if (prefConfig.backgroundStreamBehavior == BackgroundStreamBehavior.DISCONNECT) {
                // The Surface can be destroyed without onStop() when the task is reopened quickly.
                finish();
            } else {
                scheduleReconnect();
            }
        }
    }

    @Override
    public void mouseMove(int deltaX, int deltaY) {
        if (streamKeyboardEditor != null || prefConfig.touchscreenMode == TouchscreenMode.DISABLED) return;
        sendExternalMouseDelta((short) deltaX, (short) deltaY);
    }

    private void sendExternalMouseDelta(short deltaX, short deltaY) {
        if (prefConfig.absoluteMouseMode) {
            conn.sendMouseMoveAsMousePosition(deltaX, deltaY, (short) streamView.getWidth(), (short) streamView.getHeight());
        } else {
            conn.sendMouseMove(deltaX, deltaY);
        }
    }

    @Override
    public void mouseButtonEvent(int buttonId, boolean down) {
        if (streamKeyboardEditor != null || prefConfig.touchscreenMode == TouchscreenMode.DISABLED) return;
        byte buttonIndex;

        switch (buttonId)
        {
        case EvdevListener.BUTTON_LEFT:
            buttonIndex = MouseButtonPacket.BUTTON_LEFT;
            break;
        case EvdevListener.BUTTON_MIDDLE:
            buttonIndex = MouseButtonPacket.BUTTON_MIDDLE;
            break;
        case EvdevListener.BUTTON_RIGHT:
            buttonIndex = MouseButtonPacket.BUTTON_RIGHT;
            break;
        case EvdevListener.BUTTON_X1:
            buttonIndex = MouseButtonPacket.BUTTON_X1;
            break;
        case EvdevListener.BUTTON_X2:
            buttonIndex = MouseButtonPacket.BUTTON_X2;
            break;
        default:
            LimeLog.warning("Unhandled button: "+buttonId);
            return;
        }

        if (down) {
            conn.sendMouseButtonDown(buttonIndex);
        }
        else {
            conn.sendMouseButtonUp(buttonIndex);
        }
    }

    @Override
    public void mouseVScroll(byte amount) {
        if (streamKeyboardEditor != null || prefConfig.touchscreenMode == TouchscreenMode.DISABLED) return;
        conn.sendMouseScroll(amount);
    }

    @Override
    public void mouseHScroll(byte amount) {
        if (streamKeyboardEditor != null || prefConfig.touchscreenMode == TouchscreenMode.DISABLED) return;
        conn.sendMouseHScroll(amount);
    }

    @Override
    public void keyboardEvent(boolean buttonDown, short keyCode) {
        if (streamKeyboardEditor != null) return;
        short keyMap = keyboardTranslator.translate(keyCode, -1);
        if (keyMap != 0) {
            // handleSpecialKeys() takes the Android keycode
            if (handleSpecialKeys(keyCode, buttonDown)) {
                return;
            }

            sendForwardedKey(streamKeyId(keyMap, keyCode),
                    buttonDown ? KeyboardPacket.KEY_DOWN : KeyboardPacket.KEY_UP, getModifierState(keyCode), (byte) 0);
        }
    }

    @Override
    public void onSystemUiVisibilityChange(int visibility) {
        // Don't do anything if we're not connected
        if (!connected) {
            return;
        }

        // This flag is set for all devices
        if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
            hideSystemUi(2000);
        }
        else if ((visibility & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0) {
            hideSystemUi(2000);
        }
    }

    @Override
    public void onPerfUpdate(List<PerformanceMetric> picture, List<PerformanceMetric> connection) {
        runOnUiThread(() -> {
            if (performanceOverlayView.getVisibility() != View.VISIBLE || streamStopped || isFinishing()) {
                return;
            }

            int automaticKbps = conn.getActiveAutomaticBitrateKbps();
            int requestedLabel = automaticKbps > 0
                    ? R.string.miuix_stream_bitrate_limit_label : R.string.miuix_perf_requested_bitrate;
            int profile = usingMobileBitrate ? R.string.miuix_perf_mobile_profile : R.string.miuix_perf_default_profile;
            List<PerformanceMetric> connectionMetrics = new ArrayList<>();
            connectionMetrics.add(new PerformanceMetric(R.string.miuix_perf_profile, getString(profile)));
            connectionMetrics.add(PerformanceMetric.bitrate(this, requestedLabel, conn.getRequestedBitrateKbps() / 1000.0));
            if (automaticKbps > 0) {
                connectionMetrics.add(PerformanceMetric.bitrate(this, R.string.miuix_perf_automatic_bitrate, automaticKbps / 1000.0));
            }
            connectionMetrics.addAll(connection);
            if (streamStartedAt != 0) {
                long seconds = (SystemClock.elapsedRealtime() - streamStartedAt) / 1000;
                connectionMetrics.add(PerformanceMetric.formatted(this, R.string.miuix_perf_duration, R.string.miuix_perf_duration_value,
                        seconds / 3600, seconds / 60 % 60, seconds % 60));
            }

            float refreshRate = getWindowManager().getDefaultDisplay().getRefreshRate();
            picture.add(PerformanceMetric.formatted(this, R.string.miuix_perf_screen_refresh, R.string.miuix_perf_hz, refreshRate));
            BatteryManager battery = getSystemService(BatteryManager.class);
            if (battery != null) {
                int charge = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                if (charge >= 0 && charge <= 100) {
                    picture.add(PerformanceMetric.formatted(this, R.string.miuix_perf_battery, R.string.miuix_perf_percent, charge));
                }
            }
            performanceOverlayView.update(picture, connectionMetrics, false);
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
