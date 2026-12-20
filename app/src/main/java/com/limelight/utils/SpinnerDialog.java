package com.limelight.utils;

import android.app.Dialog;

import androidx.activity.ComponentActivity;
import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;

import com.limelight.ui.miuix.MiuixPopups;

public final class SpinnerDialog implements DefaultLifecycleObserver {
    private final ComponentActivity activity;
    private Dialog dialog;

    private SpinnerDialog(ComponentActivity activity) {
        this.activity = activity;
    }

    public static SpinnerDialog displayDialog(ComponentActivity activity, String title, String message) {
        SpinnerDialog spinner = new SpinnerDialog(activity);
        activity.runOnUiThread(() -> {
            Lifecycle lifecycle = activity.getLifecycle();
            if (activity.isFinishing() || !lifecycle.getCurrentState().isAtLeast(Lifecycle.State.STARTED)) return;
            spinner.dialog = MiuixPopups.progress(activity, title, message);
            lifecycle.addObserver(spinner);
        });
        return spinner;
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        dismiss();
    }

    public void dismiss() {
        activity.runOnUiThread(() -> {
            if (dialog == null) return;
            activity.getLifecycle().removeObserver(this);
            dialog.dismiss();
            dialog = null;
        });
    }
}
