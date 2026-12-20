#pragma once

#include "Limelight.h"
#include "Rtsp.h"

// Keep in sync with AudioCodec in AudioSettings.kt.
enum { AURA_OPUS = 0, AURA_AC3 = 1, AURA_EAC3 = 2, AURA_PCM = 3 };
// A 5 ms, six-channel PCM packet needs 2880 bytes plus transport overhead.
#define AURA_AUDIO_PACKET_SIZE 4096

bool auraConfigureAudio(const char* sdp);
bool auraAnnounce(PRTSP_MESSAGE response, int* error, bool (*send)(PRTSP_MESSAGE, int*));
