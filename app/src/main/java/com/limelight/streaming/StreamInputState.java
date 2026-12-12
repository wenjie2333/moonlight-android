package com.limelight.streaming;

import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.input.KeyboardPacket;
import com.limelight.nvstream.jni.MoonBridge;
import android.util.SparseBooleanArray;
import android.util.SparseIntArray;
import android.view.KeyEvent;

public final class StreamInputState {
    private final NvConnection conn;
    private final KeyboardTranslator keyboardTranslator;
    private final SparseBooleanArray virtualAndroidKeys = new SparseBooleanArray();
    private static final int OVERLAY = Integer.MIN_VALUE;
    private final PressedInputs keys = new PressedInputs();
    private final PressedInputs buttons = new PressedInputs();
    // Keep the extended-key bit above the 16-bit protocol key code.
    private static final int EXTENDED_STREAM_KEY = 1 << Short.SIZE;
    private final SparseIntArray forwardedKeys = new SparseIntArray();

    public StreamInputState(NvConnection conn, KeyboardTranslator keyboardTranslator) {
        this.conn = conn;
        this.keyboardTranslator = keyboardTranslator;
    }

    public void releaseAll() {
        keys.releaseAll(this::releaseKey);
        virtualAndroidKeys.clear();
        buttons.releaseAll(button -> conn.sendMouseButtonUp((byte) button));
    }

    public void removeDevice(int deviceId) {
        keys.removeDevice(deviceId, this::releaseKey);
        buttons.removeDevice(deviceId, button -> conn.sendMouseButtonUp((byte) button));
    }

    private void releaseKey(int keyId) {
        sendForwardedKey(keyId, KeyboardPacket.KEY_UP, (byte) 0, (byte) forwardedKeys.get(keyId));
        forwardedKeys.delete(keyId);
    }

    byte getVirtualKeyboardModifiers() {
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

    void sendVirtualKey(int code, boolean down, int modifierFlags) {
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
        sendStreamKey(OVERLAY, keyId, down ? KeyboardPacket.KEY_DOWN : KeyboardPacket.KEY_UP, modifiers, flags);
    }

    int streamKeyId(short key, int androidKeyCode) {
        int keyId = Short.toUnsignedInt(key);
        boolean extended = androidKeyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                androidKeyCode == KeyEvent.KEYCODE_SYSRQ || androidKeyCode == KeyEvent.KEYCODE_SCREENSHOT;
        if (extended && !conn.isNvidiaServerSoftware()) {
            keyId |= EXTENDED_STREAM_KEY;
        }
        return keyId;
    }

    void sendStreamKey(int deviceId, int keyId, byte type, byte modifiers, byte flags) {
        boolean down = type == KeyboardPacket.KEY_DOWN;
        if (!keys.change(deviceId, keyId, down)) return;
        if (down) {
            forwardedKeys.put(keyId, flags);
        } else {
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

    public void sendVirtualMouseButton(byte button, boolean down) {
        sendStreamMouseButton(OVERLAY, button, down);
    }

    void sendStreamMouseButton(int deviceId, byte button, boolean down) {
        if (!buttons.change(deviceId, button, down)) return;
        if (down) {
            conn.sendMouseButtonDown(button);
        } else {
            conn.sendMouseButtonUp(button);
        }
    }

    static byte applyKeySpecificModifiers(int keyCode, byte modifier) {
        if (keyCode == KeyEvent.KEYCODE_PLUS) {
            // The host protocol has a single US =/+ virtual key, so Android's semantic plus key needs Shift.
            modifier |= KeyboardPacket.MODIFIER_SHIFT;
        }
        return modifier;
    }
}
