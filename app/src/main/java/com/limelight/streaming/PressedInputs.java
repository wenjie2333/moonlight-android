package com.limelight.streaming;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.IntUnaryOperator;

// Only the first press and last release of a host key should reach the stream.
final class PressedInputs {
    private final Map<Integer, Set<Integer>> owners = new HashMap<>();

    boolean change(int deviceId, int key, boolean down) {
        if (down) {
            Set<Integer> devices = owners.computeIfAbsent(key, ignored -> new HashSet<>());
            return devices.add(deviceId) && devices.size() == 1;
        }
        Set<Integer> devices = owners.get(key);
        if (devices == null || !devices.remove(deviceId) || !devices.isEmpty()) return false;
        owners.remove(key);
        return true;
    }

    void removeDevice(int deviceId, IntConsumer release) {
        owners.entrySet().removeIf(entry -> {
            Set<Integer> devices = entry.getValue();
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
