package com.limelight.streaming;

import android.app.Activity;
import android.view.SurfaceView;
import android.widget.Toast;
import com.limelight.LimeLog;
import com.limelight.R;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.utils.Dialog;
import com.limelight.utils.ServerHelper;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

public final class StreamConnectionErrorHandler {
    private final Activity activity;
    private final SurfaceView streamView;
    private final BooleanSupplier replacingStream;

    public StreamConnectionErrorHandler(Activity activity, SurfaceView streamView, BooleanSupplier replacingStream) {
        this.activity = activity;
        this.streamView = streamView;
        this.replacingStream = replacingStream;
    }

    private void checkConnectionPorts(int portFlags, IntConsumer onResult) {
        if (portFlags == 0) {
            onResult.accept(MoonBridge.ML_TEST_RESULT_INCONCLUSIVE);
            return;
        }
        new Thread(() -> {
            int result = MoonBridge.testClientConnectivity(ServerHelper.CONNECTION_TEST_SERVER, 443, portFlags);
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && !activity.isDestroyed() && !replacingStream.getAsBoolean()) {
                    onResult.accept(result);
                }
            });
        }, "MoonlightConnectionTest").start();
    }

    public void stageFailed(String stage, int portFlags, int errorCode) {
        if (errorCode == NvConnection.RESUME_SESSION_ENDED) {
            Dialog.displayDialog(activity, activity.getString(R.string.conn_terminated_title),
                    activity.getString(R.string.miuix_reconnect_session_ended), true);
            return;
        }
        checkConnectionPorts(portFlags, portTestResult -> {
            LimeLog.severe(stage + " failed: " + errorCode);

            // If video initialization failed and the surface is still valid, display extra information for the user
            if (stage.contains("video") && streamView.getHolder().getSurface().isValid()) {
                Toast.makeText(activity, activity.getText(R.string.video_decoder_init_failed), Toast.LENGTH_LONG).show();
            }

            String dialogText = activity.getString(R.string.conn_error_msg) + " " + stage +" (error "+errorCode+")";

            if (portFlags != 0) {
                dialogText += "\n\n" + activity.getString(R.string.check_ports_msg) + "\n" +
                        MoonBridge.stringifyPortFlags(portFlags, "\n");
            }

            if (portTestResult != MoonBridge.ML_TEST_RESULT_INCONCLUSIVE && portTestResult != 0)  {
                dialogText += "\n\n" + activity.getString(R.string.nettest_text_blocked);
            }

            Dialog.displayDialog(activity, activity.getString(R.string.conn_error_title), dialogText, true);
        });
    }

    public void terminated(int errorCode) {
        int portFlags = MoonBridge.getPortFlagsFromTerminationErrorCode(errorCode);
        checkConnectionPorts(portFlags, portTestResult -> {
            String message;

            if (portTestResult != MoonBridge.ML_TEST_RESULT_INCONCLUSIVE && portTestResult != 0) {
                // If we got a blocked result, that supersedes any other error message
                message = activity.getString(R.string.nettest_text_blocked);
            }
            else {
                switch (errorCode) {
                    case MoonBridge.ML_ERROR_NO_VIDEO_TRAFFIC:
                        message = activity.getString(R.string.no_video_received_error);
                        break;

                    case MoonBridge.ML_ERROR_NO_VIDEO_FRAME:
                        message = activity.getString(R.string.no_frame_received_error);
                        break;

                    case MoonBridge.ML_ERROR_UNEXPECTED_EARLY_TERMINATION:
                    case MoonBridge.ML_ERROR_PROTECTED_CONTENT:
                        message = activity.getString(R.string.early_termination_error);
                        break;

                    case MoonBridge.ML_ERROR_FRAME_CONVERSION:
                        message = activity.getString(R.string.frame_conversion_error);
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
                        message = activity.getString(R.string.conn_terminated_msg) + "\n\n" +
                                activity.getString(R.string.error_code_prefix) + " " + errorCodeString;
                        break;
                }
            }

            if (portFlags != 0) {
                message += "\n\n" + activity.getString(R.string.check_ports_msg) + "\n" +
                        MoonBridge.stringifyPortFlags(portFlags, "\n");
            }

            Dialog.displayDialog(activity, activity.getString(R.string.conn_terminated_title),
                    message, true);
        });
    }
}
