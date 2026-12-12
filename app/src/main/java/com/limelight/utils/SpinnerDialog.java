package com.limelight.utils;

import java.util.ArrayList;
import java.util.Iterator;

import android.app.Activity;
import com.limelight.ui.miuix.MiuixProgress;

public class SpinnerDialog implements Runnable {
    private final String title;
    private final String message;
    private final Activity activity;
    private MiuixProgress progress;
    private final Runnable cancelAction;

    private static final ArrayList<SpinnerDialog> rundownDialogs = new ArrayList<>();

    private SpinnerDialog(Activity activity, String title, String message, Runnable cancelAction)
    {
        this.activity = activity;
        this.title = title;
        this.message = message;
        this.progress = null;
        this.cancelAction = cancelAction;
    }

    public static SpinnerDialog displayDialog(Activity activity, String title, String message, boolean finish)
    {
        return displayDialog(activity, title, message, finish ? activity::finish : null);
    }

    public static SpinnerDialog displayDialog(Activity activity, String title, String message, Runnable cancelAction) {
        SpinnerDialog spinner = new SpinnerDialog(activity, title, message, cancelAction);
        activity.runOnUiThread(spinner);
        return spinner;
    }

    public static void closeDialogs(Activity activity)
    {
        synchronized (rundownDialogs) {
            Iterator<SpinnerDialog> i = rundownDialogs.iterator();
            while (i.hasNext()) {
                SpinnerDialog dialog = i.next();
                if (dialog.activity == activity) {
                    i.remove();
                    if (dialog.progress.getDialog().isShowing()) {
                        dialog.progress.getDialog().dismiss();
                    }
                }
            }
        }
    }

    public void dismiss()
    {
        // Running again with progress != null will destroy it
        activity.runOnUiThread(this);
    }

    public void setMessage(final String message)
    {
        activity.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (progress != null) progress.update(message);
            }
        });
    }

    @Override
    public void run() {

        // If we're dying, don't bother doing anything
        if (activity.isFinishing()) {
            return;
        }

        if (progress == null)
        {
            progress = new MiuixProgress(activity, title, message, cancelAction != null ? this::onCancel : null);

            synchronized (rundownDialogs) {
                rundownDialogs.add(this);
            }
        }
        else
        {
            synchronized (rundownDialogs) {
                if (rundownDialogs.remove(this) && progress.getDialog().isShowing()) {
                    progress.getDialog().dismiss();
                }
            }
        }
    }

    private void onCancel() {
        synchronized (rundownDialogs) {
            rundownDialogs.remove(this);
        }

        cancelAction.run();
    }
}
