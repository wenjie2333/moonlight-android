#include "Limelight-internal.h"
#include <jni.h>
#include <stdatomic.h>

// Only the receive thread updates the window. Publish both counters in a single
// snapshot so the decoder can sample them without locking the RTP receive path.
static atomic_uint_fast64_t packetCounts;
static uint64_t receivedMask;
static uint16_t newest;
static uint32_t expected;
static uint32_t missing;

void __real_RtpvInitializeQueue(PRTP_VIDEO_QUEUE queue);
int __real_RtpvAddPacket(PRTP_VIDEO_QUEUE queue, PRTP_PACKET packet, int length, PRTPV_QUEUE_ENTRY entry);

void __wrap_RtpvInitializeQueue(PRTP_VIDEO_QUEUE queue) {
    receivedMask = 0;
    expected = missing = 0;
    atomic_store_explicit(&packetCounts, 0, memory_order_relaxed);
    __real_RtpvInitializeQueue(queue);
}

static void recordSequence(uint16_t sequence) {
    // Count video and parity packets before FEC recovery. Delay declaring a gap
    // lost until it leaves the 64-packet window, allowing for out-of-order UDP.
    if (!receivedMask) {
        newest = sequence;
        receivedMask = UINT64_MAX;
        return;
    }
    int delta = (int16_t)(sequence - newest);
    if (delta <= 0) {
        if (delta > -64) receivedMask |= UINT64_C(1) << -delta;
        return;
    }
    if (delta >= 64) {
        missing += delta - __builtin_popcountll(receivedMask);
        receivedMask = 1;
    } else {
        missing += delta - __builtin_popcountll(receivedMask >> (64 - delta));
        receivedMask = (receivedMask << delta) | 1;
    }
    newest = sequence;
    expected += delta;
    atomic_store_explicit(&packetCounts, ((uint64_t)expected << 32) | missing, memory_order_relaxed);
}

int __wrap_RtpvAddPacket(PRTP_VIDEO_QUEUE queue, PRTP_PACKET packet, int length, PRTPV_QUEUE_ENTRY entry) {
    recordSequence(packet->sequenceNumber);
    return __real_RtpvAddPacket(queue, packet, length, entry);
}

JNIEXPORT jlong JNICALL
Java_com_limelight_nvstream_jni_MoonBridge_getVideoPacketCounts(JNIEnv* env, jclass clazz) {
    return (jlong)atomic_load_explicit(&packetCounts, memory_order_relaxed);
}
