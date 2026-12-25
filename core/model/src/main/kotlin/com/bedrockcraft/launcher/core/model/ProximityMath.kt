package com.bedrockcraft.launcher.core.model

import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Spatial attenuation math matching `voice-server/lib/proximity.js`.
 * Used for offline preview/verification and local clamping.
 */
object ProximityMath {
    fun distance3D(a: PlayerPosition, b: PlayerPosition): Double {
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    fun computeGain(
        listener: PlayerPosition?,
        speaker: PlayerPosition?,
        maxRadius: Float,
        curve: ProximityCurve,
        teamChannelOnly: Boolean = false,
        listenerTeam: String? = null,
        speakerTeam: String? = null
    ): PeerProximityInfo {
        if (teamChannelOnly) {
            val lTeam = listenerTeam ?: listener?.team
            val sTeam = speakerTeam ?: speaker?.team
            val same = !lTeam.isNullOrBlank() && lTeam == sTeam
            return PeerProximityInfo(
                gain = if (same) 1f else 0f,
                distanceBlocks = null,
                audible = same,
                reason = if (same) "same_team_channel" else "different_team"
            )
        }
        if (listener == null || speaker == null) {
            return PeerProximityInfo(gain = 1f, distanceBlocks = null, audible = true, reason = "awaiting_coordinates")
        }
        if (listener.dimension != speaker.dimension) {
            return PeerProximityInfo(gain = 0f, distanceBlocks = null, audible = false, reason = "different_dimension")
        }
        val radius = maxRadius.coerceAtLeast(1f).toDouble()
        val refDist = (radius * 0.15).coerceIn(0.5, 4.0)
        val dist = distance3D(listener, speaker)
        if (dist >= radius) {
            return PeerProximityInfo(gain = 0f, distanceBlocks = dist.round2(), audible = false, reason = "out_of_range")
        }
        if (dist <= refDist) {
            return PeerProximityInfo(gain = 1f, distanceBlocks = dist.round2(), audible = true, reason = "within_reference")
        }
        val normalized = ((dist - refDist) / (radius - refDist)).coerceIn(0.0, 1.0)
        val gain = when (curve) {
            ProximityCurve.LINEAR -> 1.0 - normalized
            ProximityCurve.INVERSE -> (1.0 - normalized) / (1.0 + 2.5 * normalized)
            ProximityCurve.EXPONENTIAL -> (1.0 - normalized).pow(2.2)
        }.toFloat().coerceIn(0f, 1f)
        return PeerProximityInfo(gain = gain, distanceBlocks = dist.round2(), audible = gain > 0.005f, reason = "in_range")
    }

    private fun Double.round2(): Double = (this * 100.0).roundToLong() / 100.0
}

/**
 * Compares Minecraft Bedrock semantic versions (e.g. "1.21.40" vs "1.21.50").
 */
object VersionCompatibility {
    fun parseTuple(version: String?): List<Int>? {
        if (version.isNullOrBlank()) return null
        val cleaned = version.trim().split(Regex("[^0-9]+")).filter { it.isNotBlank() }
        if (cleaned.isEmpty()) return null
        return cleaned.take(4).mapNotNull { it.toIntOrNull() }
    }

    fun compare(a: List<Int>, b: List<Int>): Int {
        val len = maxOf(a.size, b.size)
        for (i in 0 until len) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun check(minEngineVersion: String?, installedVersion: String?): CompatibilityStatus {
        val minT = parseTuple(minEngineVersion) ?: return CompatibilityStatus.UNKNOWN
        val instT = parseTuple(installedVersion) ?: return CompatibilityStatus.UNKNOWN
        return if (compare(instT, minT) >= 0) {
            CompatibilityStatus.COMPATIBLE
        } else {
            CompatibilityStatus.MAY_NEED_UPDATE
        }
    }
}
