#include "RtpAudioQueue.c"
#include <stdio.h>
int AudioPacketDuration;
CONNECTION_LISTENER_CALLBACKS ListenerCallbacks;
static uint64_t elapsed;
uint64_t PltGetMicroseconds(void) { return elapsed; }
int main(void) {
    int errors=0;
    int durations[] = {5,10,32};
    for (int i=0;i<3;i++) {
        AudioPacketDuration=durations[i];
        RTPA_FEC_BLOCK first={0}, next={0};
        next.fecHeader.baseSequenceNumber=RTPA_DATA_SHARDS;
        first.next=&next;
        first.dataShardsReceived=3;
        first.queueTimeUs=100000;
        RTP_AUDIO_QUEUE q={.blockHead=&first,.blockTail=&next,.receivedOosData=true,
            .nextRtpSequenceNumber=3};
        elapsed=first.queueTimeUs+1000*RTPA_DATA_SHARDS*AudioPacketDuration;
        handleMissingPackets(&q);
        printf("packet=%dms second block=%dms extra wait=%dms: discontinuity %d, failed %u\n",AudioPacketDuration, RTPA_DATA_SHARDS*AudioPacketDuration, RTPQ_OOS_WAIT_TIME_MS, first.allowDiscontinuity, (unsigned)q.stats.packetCountFecFailed);
        if(first.allowDiscontinuity) errors++;
        elapsed += RTPQ_OOS_WAIT_TIME_MS * 1000 + 1;
        handleMissingPackets(&q);
        if (!first.allowDiscontinuity) errors++;
    }
    return errors;
}
