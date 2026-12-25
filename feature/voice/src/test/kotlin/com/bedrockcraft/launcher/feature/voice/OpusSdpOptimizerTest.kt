package com.bedrockcraft.launcher.feature.voice

import org.junit.Assert.assertTrue
import org.junit.Test

class OpusSdpOptimizerTest {
    @Test
    fun `tuneOpus configures bitrate FEC DTX and mono voice`() {
        val sampleSdp = listOf(
            "v=0",
            "m=audio 9 UDP/TLS/RTP/SAVPF 111 0",
            "a=rtpmap:111 opus/48000/2",
            "a=fmtp:111 minptime=10;useinbandfec=1"
        ).joinToString("\r\n")

        val tuned = OpusSdpOptimizer.tuneOpus(sampleSdp, 32_000)
        assertTrue(tuned.contains("maxaveragebitrate=32000"))
        assertTrue(tuned.contains("useinbandfec=1"))
        assertTrue(tuned.contains("usedtx=1"))
        assertTrue(tuned.contains("stereo=0"))
    }
}
