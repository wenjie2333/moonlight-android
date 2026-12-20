package com.limelight.nvstream.av.audio;

import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.binding.audio.AudioPlan;

public interface AudioRenderer {
    AudioPlan prepare(MoonBridge.AudioConfiguration requested, boolean foundation);

    int setup(MoonBridge.AudioConfiguration audioConfiguration, int sampleRate, int samplesPerFrame, int codec);

    void playEncodedAudio(byte[] audioData, int length);

    void start();

    void stop();
    
    void playDecodedAudio(short[] audioData);
    
    void cleanup();
}
