package com.bedrockcraft.launcher.feature.voice

/**
 * Modifies WebRTC SDP to optimize the Opus audio codec for real-time gaming voice:
 * - Configures target `maxaveragebitrate` (16–96 kbps)
 * - Enables in-band FEC (`useinbandfec=1`) for packet-loss resilience on mobile 4G/5G
 * - Enables DTX (`usedtx=1`) to minimize bandwidth & battery when silent
 * - Forces mono voice (`stereo=0;sprop-stereo=0`) for low latency and low RAM
 */
object OpusSdpOptimizer {
    fun tuneOpus(sdp: String, bitrateBps: Int): String {
        val lines = sdp.split("\r\n").toMutableList()
        val opusPt = findOpusPayloadType(lines) ?: return sdp
        val fmtpPrefix = "a=fmtp:$opusPt "
        val clampedBitrate = bitrateBps.coerceIn(12_000, 128_000)

        var foundFmtp = false
        for (i in lines.indices) {
            if (lines[i].startsWith(fmtpPrefix)) {
                foundFmtp = true
                val base = lines[i].removePrefix(fmtpPrefix)
                val params = linkedMapOf<String, String>()
                base.split(";").map { it.trim() }.filter { it.isNotEmpty() }.forEach { kv ->
                    val eq = kv.indexOf('=')
                    if (eq > 0) params[kv.substring(0, eq)] = kv.substring(eq + 1)
                }
                params["minptime"] = "10"
                params["useinbandfec"] = "1"
                params["usedtx"] = "1"
                params["stereo"] = "0"
                params["sprop-stereo"] = "0"
                params["maxaveragebitrate"] = clampedBitrate.toString()
                lines[i] = fmtpPrefix + params.entries.joinToString(";") { "${it.key}=${it.value}" }
                break
            }
        }
        if (!foundFmtp) {
            val rtpmapIdx = lines.indexOfFirst { it.startsWith("a=rtpmap:$opusPt opus/", ignoreCase = true) }
            if (rtpmapIdx >= 0) {
                lines.add(
                    rtpmapIdx + 1,
                    "${fmtpPrefix}minptime=10;useinbandfec=1;usedtx=1;stereo=0;sprop-stereo=0;maxaveragebitrate=$clampedBitrate"
                )
            }
        }
        return lines.joinToString("\r\n")
    }

    private fun findOpusPayloadType(lines: List<String>): String? {
        val regex = Regex("^a=rtpmap:(\\d+)\\s+opus/48000", RegexOption.IGNORE_CASE)
        for (line in lines) {
            val m = regex.find(line)
            if (m != null) return m.groupValues[1]
        }
        return null
    }
}
