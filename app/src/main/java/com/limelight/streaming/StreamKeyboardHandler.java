package com.limelight.streaming;

import com.limelight.binding.input.ControllerHandler;
import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.binding.input.virtual_keyboard.KeyboardInputSource;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.input.KeyboardPacket;
import com.limelight.nvstream.input.MouseButtonPacket;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.preferences.PreferenceConfiguration.TouchscreenMode;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import java.util.function.IntConsumer;
import java.util.function.BooleanSupplier;

public final class StreamKeyboardHandler {
    private final NvConnection conn;
    private final KeyboardTranslator keyboardTranslator;
    private final StreamInputState state;
    private final ControllerHandler controllerHandler;
    private final VirtualInputController virtualInput;
    private final PreferenceConfiguration prefConfig;
    private final BooleanSupplier grabbed;
    private final IntConsumer shortcut;
    private final PressedInputs modifierKeys = new PressedInputs();
    private int modifierFlags;
    private boolean waitingForAllModifiersUp = false;
    private int shortcutDevice;
    private int specialKeyCode = KeyEvent.KEYCODE_UNKNOWN;

    public StreamKeyboardHandler(NvConnection conn, KeyboardTranslator keyboardTranslator, StreamInputState state,
                                 ControllerHandler controllerHandler, VirtualInputController virtualInput,
                                 PreferenceConfiguration prefConfig, BooleanSupplier grabbed, IntConsumer shortcut) {
        this.conn = conn;
        this.keyboardTranslator = keyboardTranslator;
        this.state = state;
        this.controllerHandler = controllerHandler;
        this.virtualInput = virtualInput;
        this.prefConfig = prefConfig;
        this.grabbed = grabbed;
        this.shortcut = shortcut;
    }

    public void resetModifiers() {
        modifierKeys.clear();
        modifierFlags = 0;
        waitingForAllModifiersUp = false;
        specialKeyCode = KeyEvent.KEYCODE_UNKNOWN;
    }

    public void sendVirtualKey(int code, boolean down) {
        state.sendVirtualKey(code, down, modifierFlags);
    }

    /** Sends a short synthetic combination using the same virtual-key state as the full keyboard. */
    public void sendKeyCombination(int... keyCodes) {
        if (keyCodes == null || keyCodes.length == 0) return;
        for (int keyCode : keyCodes) sendVirtualKey(keyCode, true);
        for (int i = keyCodes.length - 1; i >= 0; i--) sendVirtualKey(keyCodes[i], false);
    }

    public void removeDevice(int deviceId) {
        if (deviceId != shortcutDevice && !modifierKeys.hasDevice(deviceId)) return;
        modifierKeys.removeDevice(deviceId, key -> {});
        modifierFlags = modifierKeys.combinedMask(StreamKeyboardHandler::modifierMask);
        waitingForAllModifiersUp = false;
        specialKeyCode = KeyEvent.KEYCODE_UNKNOWN;
    }

    private static int modifierMask(int androidKeyCode) {
        if (androidKeyCode == KeyEvent.KEYCODE_CTRL_LEFT ||
            androidKeyCode == KeyEvent.KEYCODE_CTRL_RIGHT) {
            return KeyboardPacket.MODIFIER_CTRL;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
                 androidKeyCode == KeyEvent.KEYCODE_SHIFT_RIGHT) {
            return KeyboardPacket.MODIFIER_SHIFT;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_ALT_LEFT ||
                 androidKeyCode == KeyEvent.KEYCODE_ALT_RIGHT) {
            return KeyboardPacket.MODIFIER_ALT;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_META_LEFT ||
                androidKeyCode == KeyEvent.KEYCODE_META_RIGHT) {
            return KeyboardPacket.MODIFIER_META;
        }
        return 0;
    }

    boolean handleSpecialKeys(int deviceId, int androidKeyCode, boolean down) {
        int mask = modifierMask(androidKeyCode);
        if (mask != 0 && modifierKeys.change(deviceId, androidKeyCode, down)) {
            modifierFlags = modifierKeys.combinedMask(StreamKeyboardHandler::modifierMask);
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
                shortcut.accept(specialKeyCode);
                specialKeyCode = KeyEvent.KEYCODE_UNKNOWN;
                waitingForAllModifiersUp = false;
            }
        }
        // Check if Ctrl+Alt+Shift is down when a non-modifier key is pressed
        else if ((modifierFlags & (KeyboardPacket.MODIFIER_CTRL | KeyboardPacket.MODIFIER_ALT | KeyboardPacket.MODIFIER_SHIFT)) ==
                (KeyboardPacket.MODIFIER_CTRL | KeyboardPacket.MODIFIER_ALT | KeyboardPacket.MODIFIER_SHIFT) &&
                (down && mask == 0)) {
            switch (androidKeyCode) {
                case KeyEvent.KEYCODE_Z:
                case KeyEvent.KEYCODE_Q:
                case KeyEvent.KEYCODE_C:
                case KeyEvent.KEYCODE_M:
                    // Remember that a special key combo was activated, so we can consume all key
                    // events until the modifiers come up
                    shortcutDevice = deviceId;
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
        byte modifier = (byte) (getModifierState() | state.getVirtualKeyboardModifiers());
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
        return StreamInputState.applyKeySpecificModifiers(event.getKeyCode(), modifier);
    }

    private byte getModifierState() {
        return (byte) modifierFlags;
    }
    public boolean handleKeyDown(KeyEvent event) {
        if (virtualInput.isEditing()) return false;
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
                state.sendStreamMouseButton(event.getDeviceId(), MouseButtonPacket.BUTTON_RIGHT, true);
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
            if (handled) virtualInput.setSource(KeyboardInputSource.Gamepad);
        }

        // Try the keyboard handler if it wasn't handled as a game controller
        if (!handled) {
            // Let this method take duplicate key down events
            if (handleSpecialKeys(event.getDeviceId(), event.getKeyCode(), true)) {
                return true;
            }

            // Pass through keyboard input if we're not grabbing
            if (!grabbed.getAsBoolean()) {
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

            state.sendStreamKey(event.getDeviceId(), state.streamKeyId(translated, event.getKeyCode()), KeyboardPacket.KEY_DOWN, getModifierState(event),
                    keyboardTranslator.hasNormalizedMapping(event.getKeyCode(), event.getDeviceId()) ? 0 : MoonBridge.SS_KBE_FLAG_NON_NORMALIZED);
        }

        return true;
    }
    public boolean handleKeyUp(KeyEvent event) {
        if (virtualInput.isEditing()) return false;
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
                state.sendStreamMouseButton(event.getDeviceId(), MouseButtonPacket.BUTTON_RIGHT, false);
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
            if (handleSpecialKeys(event.getDeviceId(), event.getKeyCode(), false)) {
                return true;
            }

            // Pass through keyboard input if we're not grabbing
            if (!grabbed.getAsBoolean()) {
                return false;
            }

            short translated = keyboardTranslator.translate(event.getKeyCode(), event.getDeviceId());
            if (translated == 0) {
                // If we sent this event as UTF-8 on key down, also report that it was handled
                // when we get the key up event for it.
                int unicodeChar = event.getUnicodeChar();
                return (unicodeChar & KeyCharacterMap.COMBINING_ACCENT) == 0 && (unicodeChar & KeyCharacterMap.COMBINING_ACCENT_MASK) != 0;
            }

            state.sendStreamKey(event.getDeviceId(), state.streamKeyId(translated, event.getKeyCode()), KeyboardPacket.KEY_UP, getModifierState(event),
                    keyboardTranslator.hasNormalizedMapping(event.getKeyCode(), event.getDeviceId()) ? 0 : MoonBridge.SS_KBE_FLAG_NON_NORMALIZED);
        }

        return true;
    }
    public boolean handleKeyMultiple(KeyEvent event) {
        if (virtualInput.isEditing()) return false;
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
}
