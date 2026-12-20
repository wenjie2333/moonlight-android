#include "Limelight-internal.h"
#include "audio_protocol.h"

// Foundation uses decimal, comma-separated fields for 12 channels. Legacy
// single-digit mappings and their GFE channel rotation stay in common-c.
static bool parse714(const char* p, POPUS_MULTISTREAM_CONFIGURATION config) {
    unsigned fields[14];
    for (unsigned i = 0; i < 14; i++) {
        if (*p++ != ',' || *p < '0' || *p > '9') return false;
        unsigned n = 0;
        do {
            n = n * 10 + (*p++ - '0');
            if (n > 12) return false;
        } while (*p >= '0' && *p <= '9');
        fields[i] = n;
    }
    if (*p && *p != '\r' && *p != '\n' && *p != ' ') return false;
    if (fields[0] + fields[1] != 12 || fields[1] > fields[0]) return false;

    OPUS_MULTISTREAM_CONFIGURATION parsed = {
        .sampleRate = 48000, .channelCount = 12,
        .streams = fields[0], .coupledStreams = fields[1],
    };
    unsigned seen = 0;
    for (unsigned i = 0; i < 12; i++) {
        unsigned index = fields[i + 2];
        if (index >= 12 || (seen & (1u << index))) return false;
        seen |= 1u << index;
        parsed.mapping[i] = index;
    }
    *config = parsed;
    return true;
}

bool auraConfigureAudio(const char* sdp) {
    if (CHANNEL_COUNT_FROM_AUDIO_CONFIGURATION(StreamConfig.audioConfiguration) != 12) return false;
    static const char prefix[] = "a=fmtp:97 surround-params=12";
    const char* line = strstr(sdp, prefix);
    if (line && parse714(line + sizeof(prefix) - 1, &NormalQualityOpusConfig)) {
        // Foundation forces its custom 8+4 layout even at high video bitrates.
        // Do not select the advertised 12+0 layout for that encoder.
        HighQualitySurroundSupported = false;
        return true;
    }
    Limelog("No valid 7.1.4 mapping, falling back to legacy surround\n");
    StreamConfig.audioConfiguration = strstr(sdp, "a=fmtp:97 surround-params=8")
        ? AUDIO_CONFIGURATION_71_SURROUND : AUDIO_CONFIGURATION_51_SURROUND;
    return false;
}

bool auraAnnounce(PRTSP_MESSAGE response, int* error, bool (*send)(PRTSP_MESSAGE, int*)) {
    // Generating SDP also adjusts the video packet budget. Restore its inputs
    // before retrying so that the second request has identical video settings.
    int packetSize = StreamConfig.packetSize;
    bool audioEncryption = AudioEncryptionEnabled;
    uint32_t features = EncryptionFeaturesEnabled;
    if (!send(response, error)) return false;
    if (response->message.response.statusCode != 415 || StreamConfig.audioCodec == AURA_OPUS) return true;
    freeMessage(response);
    Limelog("Host rejected passthrough, retrying ANNOUNCE with Opus\n");
    StreamConfig.audioCodec = AURA_OPUS;
    StreamConfig.packetSize = packetSize;
    AudioEncryptionEnabled = audioEncryption;
    EncryptionFeaturesEnabled = features;
    return send(response, error);
}
