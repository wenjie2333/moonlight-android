# Android.mk for moonlight-core and binding
MY_LOCAL_PATH := $(call my-dir)

include $(call all-subdir-makefiles)

LOCAL_PATH := $(MY_LOCAL_PATH)

include $(CLEAR_VARS)
LOCAL_MODULE    := moonlight-core

# Patched copies prepared by gradle/aura-core.gradle. All units must see the
# same STREAM_CONFIGURATION and OPUS_MULTISTREAM_CONFIGURATION layouts.
AURA_CORE := ../../../../build/generated/aura-core
LOCAL_SRC_FILES := $(addprefix $(AURA_CORE)/, AudioStream.c ByteBuffer.c Connection.c \
                   ConnectionTester.c ControlStream.c FakeCallbacks.c InputStream.c \
                   LinkedBlockingQueue.c Misc.c Platform.c PlatformCrypto.c PlatformSockets.c \
                   RtpAudioQueue.c RtpVideoQueue.c RtspConnection.c RtspParser.c \
                   SdpGenerator.c SimpleStun.c VideoStream.c) \
                   VideoDepacketizer.c \
                   audio_protocol.c \
                   moonlight-common-c/nanors/deps/obl/oblas_common.c \
                   moonlight-common-c/nanors/deps/obl/oblas_lite.c \
                   moonlight-common-c/nanors/rs.c \
                   moonlight-common-c/enet/callbacks.c \
                   moonlight-common-c/enet/compress.c \
                   moonlight-common-c/enet/host.c \
                   moonlight-common-c/enet/list.c \
                   moonlight-common-c/enet/packet.c \
                   moonlight-common-c/enet/peer.c \
                   moonlight-common-c/enet/protocol.c \
                   moonlight-common-c/enet/unix.c \
                   moonlight-common-c/enet/win32.c \
                   video_packet_stats.c \
                   simplejni.c \
                   callbacks.c \
                   hdr_sdp.c \
                   pyrowave_capabilities.cpp \
                   minisdl.c \


LOCAL_C_INCLUDES := $(LOCAL_PATH)/moonlight-common-c/enet/include \
                    $(LOCAL_PATH)/moonlight-common-c/nanors/deps/obl \
                    $(LOCAL_PATH)/moonlight-common-c/nanors \
                    $(LOCAL_PATH)/$(AURA_CORE) $(LOCAL_PATH)

LOCAL_CFLAGS := -DHAS_SOCKLEN_T=1 -DLC_ANDROID -DHAVE_CLOCK_GETTIME=1

ifeq ($(NDK_DEBUG),1)
LOCAL_CFLAGS += -DLC_DEBUG
endif

LOCAL_CPPFLAGS := -std=c++17 -fexceptions
LOCAL_LDLIBS := -llog -ldl

LOCAL_STATIC_LIBRARIES := libopus libcrypto cpufeatures
LOCAL_LDFLAGS += -Wl,--exclude-libs,ALL
LOCAL_LDFLAGS += -Wl,--wrap=getSdpPayloadForStreamConfig -Wl,--wrap=parseRtspMessage -Wl,--wrap=RtpvInitializeQueue -Wl,--wrap=RtpvAddPacket

LOCAL_BRANCH_PROTECTION := standard

include $(BUILD_SHARED_LIBRARY)

$(call import-module,android/cpufeatures)
