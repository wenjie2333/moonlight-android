package com.limelight.streaming;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.IntUnaryOperator;

// Only the first press and last release of a host key should reach the stream.
final class PressedInputs {
    private final Map<Integer, Set<Object>> owners = new HashMap<>();

    boolean change(Object deviceId, int key, boolean down) {
        if (down) {
            Set<Object> devices = owners.computeIfAbsent(key, ignored -> new HashSet<>());
            return devices.add(deviceId) && devices.size() == 1;
        }
        Set<Object> devices = owners.get(key);
        if (devices == null || !devices.remove(deviceId) || !devices.isEmpty()) return false;
        owners.remove(key);
        return true;
    }

    boolean hasDevice(int deviceId) {
        for (Set<Object> devices : owners.values()) {
            if (devices.contains(deviceId)) return true;
        }
        return false;
    }

    void removeDevice(Object deviceId, IntConsumer release) {
        owners.entrySet().removeIf(entry -> {
            Set<Object> devices = entry.getValue();
            if (!devices.remove(deviceId) || !devices.isEmpty()) return false;
            release.accept(entry.getKey());
            return true;
        });
    }

    int combinedMask(IntUnaryOperator mask) {
        int result = 0;
        for (int key : owners.keySet()) result |= mask.applyAsInt(key);
        return result;
    }

    void releaseAll(IntConsumer release) {
        for (int key : owners.keySet()) release.accept(key);
        clear();
    }

    void clear() {
        owners.clear();
    }
}
