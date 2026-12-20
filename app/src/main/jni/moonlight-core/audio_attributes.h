// Included in SdpGenerator.c to use its private attribute list and serializer.
static int auraAudioAttributes(PSDP_OPTION* head) {
    const char* name;
    int bitrate;
    switch (StreamConfig.audioCodec) {
        case AURA_AC3:
            name = "ac3";
            bitrate = 640000;
            AudioPacketDuration = 32;
            break;
        case AURA_EAC3:
            name = "eac3";
            bitrate = 384000;
            AudioPacketDuration = 32;
            break;
        case AURA_PCM:
            name = "pcm";
            bitrate = 48000 * 16 * CHANNEL_COUNT_FROM_AUDIO_CONFIGURATION(StreamConfig.audioConfiguration);
            AudioPacketDuration = 5;
            break;
        default:
            return 0;
    }
    char value[16];
    snprintf(value, sizeof(value), "%d", bitrate);
    int err = addAttributeString(head, "x-ml-audio.codec", name);
    return err | addAttributeString(head, "x-ml-audio.bitrate", value);
}
