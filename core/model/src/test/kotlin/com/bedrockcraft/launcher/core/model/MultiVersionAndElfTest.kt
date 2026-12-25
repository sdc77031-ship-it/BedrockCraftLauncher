package com.bedrockcraft.launcher.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MultiVersionAndElfTest {
    @Test
    fun `version parser orders 0_x, 1_x, 1_21_x and 26_x monotonically`() {
        assertTrue(MinecraftVersionParser.isLessThan("0.16.0", "1.16.40"))
        assertTrue(MinecraftVersionParser.isLessThan("1.20.81", "1.21.0"))
        assertTrue(MinecraftVersionParser.isLessThan("1.21.0", "1.21.50"))
        assertTrue(MinecraftVersionParser.isAtLeast("1.21.80.03", "1.21.80"))
        assertTrue(MinecraftVersionParser.isAtLeast("26.10.1", "1.21.130"))
        assertTrue(MinecraftVersionParser.isAtLeast("26.70.0", "1.26.70.00"))
        assertFalse(MinecraftVersionParser.requiresGxCoreClosedRuntime("1.20.81"))
        assertFalse(MinecraftVersionParser.requiresGxCoreClosedRuntime("1.21.80"))
        assertTrue(MinecraftVersionParser.requiresGxCoreClosedRuntime("26.70.0"))
    }

    @Test
    fun `required libraries reflect legacy and modern bedrock eras`() {
        assertEquals(listOf("libminecraftpe.so"), MinecraftVersionParser.requiredLibrariesFor("0.16.0"))
        assertEquals(listOf("libfmod.so", "libminecraftpe.so"), MinecraftVersionParser.requiredLibrariesFor("1.20.81"))
        assertTrue("libc++_shared.so" in MinecraftVersionParser.requiredLibrariesFor("1.21.50"))
        assertTrue("libHttpClient.Android.so" in MinecraftVersionParser.requiredLibrariesFor("1.21.130"))
        assertFalse("libHttpClient.Android.so" in MinecraftVersionParser.requiredLibrariesFor("1.21.80"))
        assertTrue("libMallocRedirect.so" in MinecraftVersionParser.requiredLibrariesFor("26.70.0"))
    }

    @Test
    fun `package matcher and filename version hint work across variants`() {
        assertTrue(MinecraftVersionParser.isOfficialMinecraftPackage("com.mojang.minecraftpe"))
        assertTrue(MinecraftVersionParser.isOfficialMinecraftPackage("com.mojang.minecraftpe.beta"))
        assertTrue(MinecraftVersionParser.isOfficialMinecraftPackage("com.mojang.minecraftpe.preview"))
        assertTrue(MinecraftVersionParser.isOfficialMinecraftPackage("com.mojang.minecraftedu"))
        assertTrue(MinecraftVersionParser.isOfficialMinecraftPackage("com.mojang.minecrafttrialpe"))
        assertFalse(MinecraftVersionParser.isOfficialMinecraftPackage("com.example.otherapp"))

        assertEquals("1.20.81", MinecraftVersionParser.extractVersionHint("Minecraft_1.20.81_mod.apk"))
        assertEquals("1.21.50.07", MinecraftVersionParser.extractVersionHint("mcpe-1.21.50.07-arm64.apks"))
        assertNull(MinecraftVersionParser.extractVersionHint("minecraft_latest.apk"))
    }

    @Test
    fun `elf parser detects arm64 16kb aligned binary`() {
        val buf = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(0, 0x7F.toByte())
        buf.put(1, 'E'.code.toByte())
        buf.put(2, 'L'.code.toByte())
        buf.put(3, 'F'.code.toByte())
        buf.put(4, 2.toByte())   // ELF64
        buf.put(5, 1.toByte())   // Little endian
        buf.putShort(18, 183.toShort()) // EM_AARCH64
        buf.putLong(32, 64L)     // e_phoff
        buf.putShort(54, 56.toShort()) // e_phentsize
        buf.putShort(56, 1.toShort())  // e_phnum
        buf.putInt(64, 1)        // PT_LOAD
        buf.putLong(64 + 48, 16384L)

        val info = ElfHeaderParser.parse("libminecraftpe.so", buf.array())
        assertTrue(info.isValidElf)
        assertTrue(info.is64Bit)
        assertEquals("arm64-v8a", info.abiName)
        assertTrue(info.is16KbAligned)
    }

    @Test
    fun `elf parser flags arm32 and invalid magic`() {
        val bad = ElfHeaderParser.parse("bad.so", ByteArray(64))
        assertFalse(bad.isValidElf)

        val arm32 = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN)
        arm32.put(0, 0x7F.toByte())
        arm32.put(1, 'E'.code.toByte())
        arm32.put(2, 'L'.code.toByte())
        arm32.put(3, 'F'.code.toByte())
        arm32.put(4, 1.toByte())   // ELF32
        arm32.put(5, 1.toByte())
        arm32.putShort(18, 40.toShort()) // EM_ARM
        val info = ElfHeaderParser.parse("libminecraftpe.so", arm32.array())
        assertTrue(info.isValidElf)
        assertFalse(info.is64Bit)
        assertEquals("armeabi-v7a", info.abiName)
    }
}
