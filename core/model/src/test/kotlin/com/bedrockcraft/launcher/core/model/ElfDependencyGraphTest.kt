package com.bedrockcraft.launcher.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ElfDependencyGraphTest {
    @Test
    fun `resolveLoadOrder returns post-order dependencies preserving root last`() {
        val graph = mapOf(
            "libminecraftpe.so" to listOf("libMallocRedirect.so", "libc++_shared.so", "libfmod.so", "libc.so"),
            "libfmod.so" to listOf("libc++_shared.so", "liblog.so"),
            "libc++_shared.so" to listOf("libc.so"),
            "libMallocRedirect.so" to listOf("libc.so")
        )
        val available = setOf("libminecraftpe.so", "libMallocRedirect.so", "libc++_shared.so", "libfmod.so")
        val order = ElfDependencyGraph.resolveLoadOrder("libminecraftpe.so", available, graph)
        assertEquals(
            listOf("libMallocRedirect.so", "libc++_shared.so", "libfmod.so", "libminecraftpe.so"),
            order
        )
    }

    @Test
    fun `resolveLoadOrder handles cyclic dependencies safely`() {
        val graph = mapOf(
            "liba.so" to listOf("libb.so"),
            "libb.so" to listOf("liba.so")
        )
        val order = ElfDependencyGraph.resolveLoadOrder("liba.so", setOf("liba.so", "libb.so"), graph)
        assertEquals(listOf("libb.so", "liba.so"), order)
    }

    @Test
    fun `parseDynamic reads ELF64 DT_NEEDED and DT_SONAME entries`() {
        val strTab = "\u0000libsample.so\u0000libMallocRedirect.so\u0000libc++_shared.so\u0000".toByteArray(Charsets.UTF_8)
        val totalSize = 512
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)

        // ELF64 header
        buf.put(0, 0x7F.toByte())
        buf.put(1, 'E'.code.toByte())
        buf.put(2, 'L'.code.toByte())
        buf.put(3, 'F'.code.toByte())
        buf.put(4, 2.toByte()) // ELFCLASS64
        buf.put(5, 1.toByte()) // ELFDATA2LSB
        buf.putLong(32, 64L)   // e_phoff
        buf.putShort(54, 56.toShort()) // e_phentsize
        buf.putShort(56, 2.toShort())  // e_phnum

        // PHDR 0: PT_LOAD covering whole file at vaddr 0x1000
        val ph0 = 64
        buf.putInt(ph0, 1) // PT_LOAD
        buf.putLong(ph0 + 8, 0L)
        buf.putLong(ph0 + 16, 0x1000L)
        buf.putLong(ph0 + 32, totalSize.toLong())

        // PHDR 1: PT_DYNAMIC at file offset 200 (5 entries * 16 = 80 bytes)
        val ph1 = 64 + 56
        val dynOff = 200L
        val dynSize = 80L
        buf.putInt(ph1, 2) // PT_DYNAMIC
        buf.putLong(ph1 + 8, dynOff)
        buf.putLong(ph1 + 16, 0x1000L + dynOff)
        buf.putLong(ph1 + 32, dynSize)

        // Dynamic entries
        val strOff = 320L
        var dp = dynOff.toInt()
        buf.putLong(dp, 14L); buf.putLong(dp + 8, 1L); dp += 16 // DT_SONAME -> libsample.so
        buf.putLong(dp, 1L);  buf.putLong(dp + 8, 14L); dp += 16 // DT_NEEDED -> libMallocRedirect.so
        buf.putLong(dp, 1L);  buf.putLong(dp + 8, 35L); dp += 16 // DT_NEEDED -> libc++_shared.so
        buf.putLong(dp, 5L);  buf.putLong(dp + 8, 0x1000L + strOff); dp += 16 // DT_STRTAB
        buf.putLong(dp, 10L); buf.putLong(dp + 8, strTab.size.toLong()); dp += 16 // DT_STRSZ

        System.arraycopy(strTab, 0, buf.array(), strOff.toInt(), strTab.size)

        val tmp = File.createTempFile("elf_dep_test", ".so")
        try {
            tmp.writeBytes(buf.array())
            val info = ElfDependencyGraph.parseDynamic(tmp)
            assertEquals("libsample.so", info.soname)
            assertEquals(listOf("libMallocRedirect.so", "libc++_shared.so"), info.needed)
            assertTrue(info.runpath == null)
            assertTrue(info.error == null)
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `parseDynamic handles large dynstr over 8MB without allocating strtab`() {
        val strTab = "\u0000libminecraftpe.so\u0000libc++_shared.so\u0000libMallocRedirect.so\u0000".toByteArray(Charsets.UTF_8)
        val totalSize = 512
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)

        buf.put(0, 0x7F.toByte())
        buf.put(1, 'E'.code.toByte())
        buf.put(2, 'L'.code.toByte())
        buf.put(3, 'F'.code.toByte())
        buf.put(4, 2.toByte())
        buf.put(5, 1.toByte())
        buf.putLong(32, 64L)
        buf.putShort(54, 56.toShort())
        buf.putShort(56, 2.toShort())

        val ph0 = 64
        buf.putInt(ph0, 1)
        buf.putLong(ph0 + 8, 0L)
        buf.putLong(ph0 + 16, 0x0L)
        buf.putLong(ph0 + 32, totalSize.toLong())

        val ph1 = 64 + 56
        val dynOff = 200L
        buf.putInt(ph1, 2)
        buf.putLong(ph1 + 8, dynOff)
        buf.putLong(ph1 + 16, dynOff)
        buf.putLong(ph1 + 32, 80L)

        val strOff = 320L
        var dp = dynOff.toInt()
        buf.putLong(dp, 14L); buf.putLong(dp + 8, 1L); dp += 16
        buf.putLong(dp, 1L);  buf.putLong(dp + 8, 19L); dp += 16
        buf.putLong(dp, 1L);  buf.putLong(dp + 8, 36L); dp += 16
        buf.putLong(dp, 5L);  buf.putLong(dp + 8, strOff); dp += 16
        buf.putLong(dp, 10L); buf.putLong(dp + 8, 16L * 1024L * 1024L); dp += 16 // 16 MB DT_STRSZ

        System.arraycopy(strTab, 0, buf.array(), strOff.toInt(), strTab.size)

        val tmp = File.createTempFile("elf_large_dynstr", ".so")
        try {
            tmp.writeBytes(buf.array())
            val info = ElfDependencyGraph.parseDynamic(tmp)
            assertEquals("libminecraftpe.so", info.soname)
            assertEquals(listOf("libc++_shared.so", "libMallocRedirect.so"), info.needed)
            assertTrue(info.error == null)
        } finally {
            tmp.delete()
        }
    }
}
