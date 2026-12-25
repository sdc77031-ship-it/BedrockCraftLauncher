package com.bedrockcraft.launcher.core.network

import com.bedrockcraft.launcher.core.model.ServerPingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class RakNetPingerTest {
    @Test
    fun `buildPingPacket produces valid 33-byte unconnected ping`() {
        val pkt = RakNetPinger.buildPingPacket(clientGuid = 123456L, timeMs = 999L)
        assertEquals(33, pkt.size)
        assertEquals(0x01.toByte(), pkt[0])
    }

    @Test
    fun `parsePongPayload extracts MOTD, version, and players`() {
        val status = "MCPE;§aEmerald SMP;748;1.21.50;14;100;12345;Survival World;Survival;1;19132;19133;"
        val strBytes = status.toByteArray(StandardCharsets.UTF_8)
        val buf = ByteBuffer.allocate(35 + strBytes.size).order(ByteOrder.BIG_ENDIAN)
        buf.put(0x1C.toByte())
        buf.putLong(111L)
        buf.putLong(222L)
        buf.put(ByteArray(16))
        buf.putShort(strBytes.size.toShort())
        buf.put(strBytes)

        val result = RakNetPinger.parsePongPayload(buf.array(), buf.capacity(), 27L)
        assertTrue(result is ServerPingStatus.Online)
        val online = result as ServerPingStatus.Online
        assertEquals("Emerald SMP", online.motd)
        assertEquals("1.21.50", online.versionName)
        assertEquals(748, online.protocolVersion)
        assertEquals(14, online.playersOnline)
        assertEquals(100, online.playersMax)
        assertEquals("Survival", online.gameMode)
        assertEquals(27L, online.latencyMs)
    }
}
