package com.bedrockcraft.launcher.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProximityAndVersionTest {
    @Test
    fun `distance attenuation matches linear curve`() {
        val a = PlayerPosition(0.0, 64.0, 0.0, "minecraft:overworld")
        val b = PlayerPosition(22.0, 64.0, 0.0, "minecraft:overworld")
        val res = ProximityMath.computeGain(a, b, maxRadius = 40f, curve = ProximityCurve.LINEAR)
        assertEquals(22.0, res.distanceBlocks!!, 0.01)
        assertEquals(0.5f, res.gain, 0.01f)
        assertTrue(res.audible)
    }

    @Test
    fun `different dimensions are completely silent`() {
        val a = PlayerPosition(0.0, 64.0, 0.0, "minecraft:overworld")
        val b = PlayerPosition(0.0, 64.0, 0.0, "minecraft:nether")
        val res = ProximityMath.computeGain(a, b, maxRadius = 40f, curve = ProximityCurve.LINEAR)
        assertEquals(0f, res.gain, 0.0001f)
        assertFalse(res.audible)
    }

    @Test
    fun `version compatibility compares semantic tuples`() {
        assertEquals(CompatibilityStatus.COMPATIBLE, VersionCompatibility.check("1.21.40", "1.21.50"))
        assertEquals(CompatibilityStatus.COMPATIBLE, VersionCompatibility.check("1.21.50", "1.21.50"))
        assertEquals(CompatibilityStatus.MAY_NEED_UPDATE, VersionCompatibility.check("1.21.60", "1.21.50"))
        assertEquals(CompatibilityStatus.UNKNOWN, VersionCompatibility.check(null, "1.21.50"))
    }
}
