package com.bedrockcraft.launcher.core.network

import com.bedrockcraft.launcher.core.model.ServerPingStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.random.Random

/**
 * Real Minecraft Bedrock Edition RakNet Unconnected Ping (0x01 -> 0x1c) client.
 * Parses the official semicolon-delimited MCPE status response over UDP.
 */
object RakNetPinger {
    private const val ID_UNCONNECTED_PING: Byte = 0x01
    private const val ID_UNCONNECTED_PONG: Byte = 0x1C

    // Official RakNet offline message magic bytes
    private val MAGIC = byteArrayOf(
        0x00, 0xFF.toByte(), 0xFF.toByte(), 0x00,
        0xFE.toByte(), 0xFE.toByte(), 0xFE.toByte(), 0xFE.toByte(),
        0xFD.toByte(), 0xFD.toByte(), 0xFD.toByte(), 0xFD.toByte(),
        0x12, 0x34, 0x56, 0x78
    )

    fun buildPingPacket(clientGuid: Long = Random.nextLong(), timeMs: Long = System.currentTimeMillis()): ByteArray {
        val buf = ByteBuffer.allocate(33).order(ByteOrder.BIG_ENDIAN)
        buf.put(ID_UNCONNECTED_PING)
        buf.putLong(timeMs)
        buf.put(MAGIC)
        buf.putLong(clientGuid)
        return buf.array()
    }

    fun parsePongPayload(data: ByteArray, length: Int, latencyMs: Long): ServerPingStatus {
        if (length < 35 || data[0] != ID_UNCONNECTED_PONG) {
            return ServerPingStatus.Offline("Invalid RakNet response")
        }
        val buf = ByteBuffer.wrap(data, 0, length).order(ByteOrder.BIG_ENDIAN)
        buf.position(1 + 8 + 8 + 16) // packetId + time + serverGuid + magic
        if (buf.remaining() < 2) {
            return ServerPingStatus.Offline("Truncated server string length")
        }
        val strLen = buf.short.toInt() and 0xFFFF
        if (buf.remaining() < strLen) {
            return ServerPingStatus.Offline("Truncated server status payload")
        }
        val strBytes = ByteArray(strLen)
        buf.get(strBytes)
        val raw = String(strBytes, StandardCharsets.UTF_8)
        // Format: MCPE;MOTD;Protocol;Version;Players;MaxPlayers;ServerUID;SubMOTD;GameMode;...
        val parts = raw.split(";")
        if (parts.size < 6) {
            return ServerPingStatus.Offline("Unexpected MOTD format")
        }
        return ServerPingStatus.Online(
            motd = parts.getOrElse(1) { "" }.replace(Regex("§[0-9a-fk-orA-FK-OR]"), "").trim(),
            protocolVersion = parts.getOrElse(2) { "0" }.toIntOrNull() ?: 0,
            versionName = parts.getOrElse(3) { "Unknown" },
            playersOnline = parts.getOrElse(4) { "0" }.toIntOrNull() ?: 0,
            playersMax = parts.getOrElse(5) { "0" }.toIntOrNull() ?: 0,
            subMotd = parts.getOrElse(7) { "" }.replace(Regex("§[0-9a-fk-orA-FK-OR]"), "").trim(),
            gameMode = parts.getOrElse(8) { "Survival" },
            latencyMs = latencyMs
        )
    }

    suspend fun ping(host: String, port: Int, timeoutMs: Int = 2500): ServerPingStatus = withContext(Dispatchers.IO) {
        if (host.isBlank() || port !in 1..65535) {
            return@withContext ServerPingStatus.Offline("Invalid host or port")
        }
        val cleanHost = host.trim()
        var socket: DatagramSocket? = null
        try {
            val address = InetAddress.getByName(cleanHost)
            socket = DatagramSocket()
            socket.soTimeout = timeoutMs.coerceIn(500, 10_000)

            val payload = buildPingPacket()
            val sendPacket = DatagramPacket(payload, payload.size, address, port)
            val startNs = System.nanoTime()
            socket.send(sendPacket)

            val recvBuffer = ByteArray(2048)
            val recvPacket = DatagramPacket(recvBuffer, recvBuffer.size)
            socket.receive(recvPacket)
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)

            parsePongPayload(recvPacket.data, recvPacket.length, elapsedMs)
        } catch (_: SocketTimeoutException) {
            ServerPingStatus.Offline("Timeout (${timeoutMs} ms)")
        } catch (e: Exception) {
            ServerPingStatus.Offline(e.localizedMessage ?: e.javaClass.simpleName)
        } finally {
            socket?.close()
        }
    }
}
