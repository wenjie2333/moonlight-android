// Standalone NDK regression test. See docs/development/streaming.md.
#include "Limelight-internal.h"
#include "audio_protocol.h"
#include <opus_multistream.h>
#include <math.h>

// The production Platform.h disables assert in release builds.
#define CHECK(condition) do { \
    if (!(condition)) { \
        fprintf(stderr, "FAIL at line %d: %s\n", __LINE__, #condition); \
        exit(1); \
    } \
} while (0)

STREAM_CONFIGURATION StreamConfig;
bool AudioEncryptionEnabled, HighQualitySurroundSupported;
uint32_t EncryptionFeaturesEnabled;
int AudioPacketDuration;
OPUS_MULTISTREAM_CONFIGURATION NormalQualityOpusConfig;
CONNECTION_LISTENER_CALLBACKS ListenerCallbacks;

// Supply the session state needed by the real generated SdpGenerator.c.
int AppVersionQuad[4] = {7, 1, 500, -1};
int NegotiatedVideoFormat = VIDEO_FORMAT_H264;
uint16_t RtspPortNumber = 48010, VideoPortNumber = 47998;
struct sockaddr_storage RemoteAddr = {.ss_family = AF_INET};
AUDIO_RENDERER_CALLBACKS AudioCallbacks;
DECODER_RENDERER_CALLBACKS VideoCallbacks;
bool HighQualitySurroundEnabled;
uint32_t EncryptionFeaturesRequested, EncryptionFeaturesSupported = SS_ENC_AUDIO | SS_ENC_VIDEO;

bool isReferenceFrameInvalidationSupportedByDecoder(void) { return false; }
bool PltSafeStrcpy(char* dest, size_t size, const char* src) { return strlcpy(dest, src, size) < size; }
void addrToUrlSafeString(struct sockaddr_storage* addr, char* out, size_t size) {
    CHECK(PltSafeStrcpy(out, size, "127.0.0.1"));
}

static char* generateSdp(void) {
    int length;
    char* payload = getSdpPayloadForStreamConfig(14, &length);
    CHECK(payload && length > 0);
    CHECK(AudioEncryptionEnabled && StreamConfig.packetSize == 1392 - sizeof(ENC_VIDEO_HEADER));
    return payload;
}

static void checkField(const char* payload, const char* key, int value) {
    char field[128];
    snprintf(field, sizeof(field), "a=%s:%d \r\n", key, value);
    CHECK(strstr(payload, field));
}

static void checkAttributes(int codec, const char* name, int rate, int ms) {
    StreamConfig.audioCodec = codec;
    StreamConfig.packetSize = 1392;
    AudioEncryptionEnabled = false;
    EncryptionFeaturesEnabled = 0;
    char* sdp = generateSdp();
    if (name) {
        char field[80];
        snprintf(field, sizeof(field), "a=x-ml-audio.codec:%s \r\n", name);
        CHECK(strstr(sdp, field));
        checkField(sdp, "x-ml-audio.bitrate", rate);
    } else CHECK(!strstr(sdp, "x-ml-audio."));
    checkField(sdp, "x-nv-aqos.packetDuration", ms);
    checkField(sdp, "x-nv-audio.surround.numChannels", CHANNEL_COUNT_FROM_AUDIO_CONFIGURATION(StreamConfig.audioConfiguration));
    checkField(sdp, "x-nv-audio.surround.channelMask", CHANNEL_MASK_FROM_AUDIO_CONFIGURATION(StreamConfig.audioConfiguration));
    CHECK(AudioPacketDuration == ms);
    free(sdp);
}

static void checkSurround(void) {
    StreamConfig.audioConfiguration = (int)0xf63f0ccaU;
    HighQualitySurroundSupported = true;
    CHECK(auraConfigureAudio(
        "a=fmtp:97 surround-params=12,8,4,0,1,2,3,4,5,6,7,8,9,10,11\r\n"
        "a=fmtp:97 surround-params=12,12,0,0,1,2,3,4,5,6,7,8,9,10,11\r\n"));
    const OPUS_MULTISTREAM_CONFIGURATION* cfg = &NormalQualityOpusConfig;
    CHECK(!HighQualitySurroundSupported && cfg->channelCount == 12);
    CHECK(cfg->streams == 8 && cfg->coupledStreams == 4);
    checkAttributes(AURA_OPUS, NULL, 0, 5);
    CHECK(!HighQualitySurroundEnabled);
    for (int i = 0; i < 12; i++) CHECK(cfg->mapping[i] == i);

    int err;
    OpusMSEncoder* encoder = opus_multistream_encoder_create(48000, 12, 8, 4,
        cfg->mapping, OPUS_APPLICATION_RESTRICTED_LOWDELAY, &err);
    CHECK(encoder && err == OPUS_OK);
    OpusMSDecoder* decoder = opus_multistream_decoder_create(cfg->sampleRate, cfg->channelCount,
        cfg->streams, cfg->coupledStreams, cfg->mapping, &err);
    CHECK(decoder && err == OPUS_OK);
    opus_int16 input[240 * 12], output[240 * 12];
    unsigned char packet[AURA_AUDIO_PACKET_SIZE];
    unsigned audible = 0;
    for (int frame = 0; frame < 10; frame++) {
        for (int i = 0; i < 240 * 12; i++)
            input[i] = (opus_int16)(12000 * sin((240 * frame + i / 12) * (i % 12 + 1) * 0.04));
        int length = opus_multistream_encode(encoder, input, 240, packet, sizeof(packet));
        CHECK(length > 0);
        CHECK(opus_multistream_decode(decoder, packet, length, output, 240, 0) == 240);
        for (int i = 0; i < 240 * 12; i++) {
            if (abs(output[i]) > 100) audible |= 1u << (i % 12);
        }
    }
    CHECK(audible == 0xfff);
    opus_multistream_decoder_destroy(decoder);
    opus_multistream_encoder_destroy(encoder);
    CHECK(!auraConfigureAudio("a=fmtp:97 surround-params=12,8,4,0,1,2,3,4,5,6,7,8,9,10,10\n"
                               "a=fmtp:97 surround-params=85301245673\n"));
    CHECK(StreamConfig.audioConfiguration == AUDIO_CONFIGURATION_71_SURROUND);
    StreamConfig.audioConfiguration = (int)0xf63f0ccaU;
    CHECK(!auraConfigureAudio("a=fmtp:97 surround-params=12,8,4,0,1,2,3"));
    CHECK(StreamConfig.audioConfiguration == AUDIO_CONFIGURATION_51_SURROUND);
}

static int attempts, releases;
void freeMessage(PRTSP_MESSAGE msg) {
    CHECK(msg->message.response.statusCode == 415);
    releases++;
}

static bool mockAnnounce(PRTSP_MESSAGE response, int* error) {
    CHECK(StreamConfig.packetSize == 1392 && !AudioEncryptionEnabled && EncryptionFeaturesEnabled == 1);
    CHECK(attempts == 0 || StreamConfig.audioCodec == AURA_OPUS);
    char* sdp = generateSdp();
    CHECK((strstr(sdp, "x-ml-audio.codec") == NULL) == (StreamConfig.audioCodec == AURA_OPUS));
    free(sdp);
    response->message.response.statusCode = ++attempts == 1 ? 415 : 200;
    return true;
}

static void checkRetry(int codec) {
    RTSP_MESSAGE response = {0};
    int error = 0;
    attempts = releases = 0;
    StreamConfig.audioCodec = codec;
    StreamConfig.packetSize = 1392;
    AudioEncryptionEnabled = false;
    EncryptionFeaturesEnabled = 1;
    CHECK(auraAnnounce(&response, &error, mockAnnounce));
    CHECK(attempts == (codec == AURA_OPUS ? 1 : 2));
    CHECK(releases == attempts - 1 && StreamConfig.audioCodec == AURA_OPUS);
    CHECK(response.message.response.statusCode == (codec == AURA_OPUS ? 415 : 200));
}

int main(void) {
    StreamConfig.width = 1920;
    StreamConfig.height = 1080;
    StreamConfig.fps = 60;
    StreamConfig.bitrate = 20000;
    StreamConfig.encryptionFlags = ENCFLG_VIDEO | ENCFLG_AUDIO;
    checkSurround();
    checkAttributes(AURA_OPUS, NULL, 0, 5);
    checkAttributes(AURA_AC3, "ac3", 640000, 32);
    checkAttributes(AURA_EAC3, "eac3", 384000, 32);
    checkAttributes(AURA_PCM, "pcm", 4608000, 5);
    StreamConfig.audioConfiguration = AUDIO_CONFIGURATION_STEREO;
    checkAttributes(AURA_PCM, "pcm", 1536000, 5);
    checkRetry(AURA_AC3);
    checkRetry(AURA_EAC3);
    checkRetry(AURA_PCM);
    checkRetry(AURA_OPUS);
    puts("PASS: 12-channel Opus roundtrip, SDP, channel fallback and ANNOUNCE 415 retry");
    return 0;
}
