#pragma once

#include <stdbool.h>

// Local renderer capability. Enabled only when the host selects HDR10+ over HEVC.
#define CAPABILITY_PRESERVE_HEVC_SEI 0x80

void setStreamHdrRequest(bool foundation, int mode);
int getNegotiatedDynamicHdrFormat(void);
