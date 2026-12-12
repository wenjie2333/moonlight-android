#include "Limelight-internal.h"
#include "Rtsp.h"
#include "hdr_sdp.h"

enum {
    HDR10_PLUS = 1,
    HLG = 2,
    DOLBY_VISION_81 = 4,
    DOLBY_VISION_84 = 5,
};

// RTSP negotiation and decoder setup run on the LiStartConnection() thread.
static _Thread_local bool foundationHdr;
static _Thread_local int request;
static _Thread_local int negotiatedFormat;

void setStreamHdrRequest(bool foundation, int mode) {
    foundationHdr = foundation;
    request = mode;
    negotiatedFormat = 0;
}

int getNegotiatedDynamicHdrFormat(void) {
    return negotiatedFormat;
}

char* __real_getSdpPayloadForStreamConfig(int version, int* length);

char* __wrap_getSdpPayloadForStreamConfig(int version, int* length) {
    char* payload = __real_getSdpPayloadForStreamConfig(version, length);
    if (payload == NULL || !foundationHdr || !IS_SUNSHINE() || !(NegotiatedVideoFormat & VIDEO_FORMAT_MASK_10BIT)) {
        return payload;
    }

    static const char range[] = "\r\na=x-nv-video[0].dynamicRangeMode:1 \r\n";
    static const size_t rangeValueOffset = sizeof(range) - sizeof("1 \r\n");
    static const char tail[] = "\r\nt=0 0\r\nm=video ";
    // The SDP generator can include binary attributes.
    char* rangePosition = memmem(payload, *length, range, sizeof(range) - 1);
    char* tailPosition = memmem(payload, *length, tail, sizeof(tail) - 1);
    if (rangePosition == NULL || tailPosition == NULL || tailPosition <= rangePosition) {
        Limelog("HDR SDP extension skipped: unexpected SDP layout\n");
        return payload;
    }

    // Foundation Sunshine's dynamic HDR capability bits and preferences.
    unsigned caps = 0;
    unsigned preference = 3;
    bool dolbyVision = (NegotiatedVideoFormat & VIDEO_FORMAT_MASK_H265) &&
        (request == DOLBY_VISION_81 || request == DOLBY_VISION_84);
    if (dolbyVision) {
        caps = request == DOLBY_VISION_84 ? 1u << 4 : 1u << 3;
        preference = 1;
    }
    else if (request == HDR10_PLUS) {
        caps = 1;
        preference = 2;
    }

    char extension[160];
    int extensionLength = snprintf(extension, sizeof(extension),
        "a=x-ss-video[0].dynamicHdrCaps:%u \r\n"
        "a=x-ss-video[0].dynamicHdrPreference:%u \r\n"
        "a=x-ss-video[0].dolbyVisionDirectSurface:%d \r\n",
        caps, preference, dolbyVision ? 1 : 0);
    if (extensionLength < 0 || (size_t)extensionLength >= sizeof(extension)) {
        return payload;
    }

    const size_t insertion = tailPosition - payload + 2;
    const size_t rangeValue = (rangePosition - payload) + rangeValueOffset;
    char* expanded = realloc(payload, *length + extensionLength + 1);
    if (expanded == NULL) {
        return payload;
    }
    if (request == HLG || request == DOLBY_VISION_84) {
        expanded[rangeValue] = '2';
    }
    // The caller uses the new length in ANNOUNCE, including for encrypted RTSP.
    memmove(expanded + insertion + extensionLength, expanded + insertion, *length - insertion + 1);
    memcpy(expanded + insertion, extension, extensionLength);
    *length += extensionLength;
    Limelog("HDR request: mode=%d, dynamicHdrCaps=%u\n", request, caps);
    return expanded;
}

int __real_parseRtspMessage(PRTSP_MESSAGE message, char* bytes, int length);

int __wrap_parseRtspMessage(PRTSP_MESSAGE message, char* bytes, int length) {
    int ret = __real_parseRtspMessage(message, bytes, length);
    if (ret == RTSP_ERROR_SUCCESS && foundationHdr && message->type == TYPE_RESPONSE &&
        message->message.response.statusCode == 200) {
        const char* format = getOptionContent(message->options, "X-SS-Dynamic-HDR");
        if (format != NULL) {
            negotiatedFormat = atoi(format);
            if (request == HDR10_PLUS && negotiatedFormat == HDR10_PLUS &&
                (NegotiatedVideoFormat & VIDEO_FORMAT_H265_MAIN10) != 0) {
                VideoCallbacks.capabilities |= CAPABILITY_PRESERVE_HEVC_SEI;
            }
            Limelog("Dynamic HDR negotiation: requested=%d, host=%d\n", request, negotiatedFormat);
        }
    }
    return ret;
}
