package com.limelight.binding.video;

class VideoStats {

    long decoderTimeUs;
    long totalTimeMs;
    int totalFrames;
    int totalFramesReceived;
    int totalFramesDecoded;
    int totalFramesRendered;
    int renderingDrops;
    int decodeTimeSamples;
    long videoBytes;
    int renderQueueSamples;
    long renderQueueTimeUs;
    long assemblyTimeUs;
    long audioBytes;
    int frameLossEvents;
    int framesLost;
    char minHostProcessingLatency;
    char maxHostProcessingLatency;
    long totalHostProcessingLatency;
    int framesWithHostProcessingLatency;
    long measurementStartTimestamp;

    void add(VideoStats other) {
        this.decoderTimeUs += other.decoderTimeUs;
        this.totalTimeMs += other.totalTimeMs;
        this.totalFrames += other.totalFrames;
        this.totalFramesReceived += other.totalFramesReceived;
        this.totalFramesDecoded += other.totalFramesDecoded;
        this.totalFramesRendered += other.totalFramesRendered;
        this.renderingDrops += other.renderingDrops;
        this.decodeTimeSamples += other.decodeTimeSamples;
        this.videoBytes += other.videoBytes;
        this.renderQueueSamples += other.renderQueueSamples;
        this.renderQueueTimeUs += other.renderQueueTimeUs;
        this.assemblyTimeUs += other.assemblyTimeUs;
        this.audioBytes += other.audioBytes;
        this.frameLossEvents += other.frameLossEvents;
        this.framesLost += other.framesLost;

        if (this.minHostProcessingLatency == 0) {
            this.minHostProcessingLatency = other.minHostProcessingLatency;
        } else if (other.minHostProcessingLatency != 0) {
            this.minHostProcessingLatency = (char) Math.min(this.minHostProcessingLatency, other.minHostProcessingLatency);
        }
        this.maxHostProcessingLatency = (char) Math.max(this.maxHostProcessingLatency, other.maxHostProcessingLatency);
        this.totalHostProcessingLatency += other.totalHostProcessingLatency;
        this.framesWithHostProcessingLatency += other.framesWithHostProcessingLatency;

        if (this.measurementStartTimestamp == 0) {
            this.measurementStartTimestamp = other.measurementStartTimestamp;
        }

        assert other.measurementStartTimestamp >= this.measurementStartTimestamp;
    }

    void copy(VideoStats other) {
        this.decoderTimeUs = other.decoderTimeUs;
        this.totalTimeMs = other.totalTimeMs;
        this.totalFrames = other.totalFrames;
        this.totalFramesReceived = other.totalFramesReceived;
        this.totalFramesDecoded = other.totalFramesDecoded;
        this.totalFramesRendered = other.totalFramesRendered;
        this.renderingDrops = other.renderingDrops;
        this.decodeTimeSamples = other.decodeTimeSamples;
        this.videoBytes = other.videoBytes;
        this.renderQueueSamples = other.renderQueueSamples;
        this.renderQueueTimeUs = other.renderQueueTimeUs;
        this.assemblyTimeUs = other.assemblyTimeUs;
        this.audioBytes = other.audioBytes;
        this.frameLossEvents = other.frameLossEvents;
        this.framesLost = other.framesLost;
        this.minHostProcessingLatency = other.minHostProcessingLatency;
        this.maxHostProcessingLatency = other.maxHostProcessingLatency;
        this.totalHostProcessingLatency = other.totalHostProcessingLatency;
        this.framesWithHostProcessingLatency = other.framesWithHostProcessingLatency;
        this.measurementStartTimestamp = other.measurementStartTimestamp;
    }

    void clear() {
        this.decoderTimeUs = 0;
        this.totalTimeMs = 0;
        this.totalFrames = 0;
        this.totalFramesReceived = 0;
        this.totalFramesDecoded = 0;
        this.totalFramesRendered = 0;
        this.renderingDrops = 0;
        this.decodeTimeSamples = 0;
        this.videoBytes = 0;
        this.renderQueueSamples = 0;
        this.renderQueueTimeUs = 0;
        this.assemblyTimeUs = 0;
        this.audioBytes = 0;
        this.frameLossEvents = 0;
        this.framesLost = 0;
        this.minHostProcessingLatency = 0;
        this.maxHostProcessingLatency = 0;
        this.totalHostProcessingLatency = 0;
        this.framesWithHostProcessingLatency = 0;
        this.measurementStartTimestamp = 0;
    }

    float elapsedSeconds(long now) {
        return (now - measurementStartTimestamp) / 1000f;
    }
}