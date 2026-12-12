package com.limelight.streaming;

import com.limelight.nvstream.NvConnection;

// Physical devices use their Android IDs. Each emulated mouse owns a separate source.
public final class StreamMouseButtons {
    private final PressedInputs buttons = new PressedInputs();
    private final NvConnection connection;

    public StreamMouseButtons(NvConnection connection) {
        this.connection = connection;
    }

    public synchronized void send(Object source, byte button, boolean down) {
        if (!buttons.change(source, button, down)) return;
        if (down) connection.sendMouseButtonDown(button);
        else connection.sendMouseButtonUp(button);
    }

    public synchronized void release(Object source) {
        buttons.removeDevice(source, button -> connection.sendMouseButtonUp((byte) button));
    }

    synchronized void releaseAll() {
        buttons.releaseAll(button -> connection.sendMouseButtonUp((byte) button));
    }
}
