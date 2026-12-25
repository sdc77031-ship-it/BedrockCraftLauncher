package com.bedrockcraft.launcher.core.model

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Real ELF header & PT_LOAD alignment parser used to validate imported `libminecraftpe.so`
 * binaries for ARM64 (`EM_AARCH64 = 183`) and Android 15/16 16KB page compatibility.
 */
object ElfHeaderParser {
    private const val EM_386 = 3
    private const val EM_ARM = 40
    private const val EM_X86_64 = 62
    private const val EM_AARCH64 = 183
    private const val PT_LOAD = 1

    fun parse(fileName: String, headerBytes: ByteArray): ElfBinaryInfo {
        if (headerBytes.size < 64) {
            return ElfBinaryInfo(fileName, false, false, 0, "unknown", 0, false, "Header too short (${headerBytes.size} bytes)")
        }
        val magicOk = headerBytes[0] == 0x7F.toByte() &&
            headerBytes[1] == 'E'.code.toByte() &&
            headerBytes[2] == 'L'.code.toByte() &&
            headerBytes[3] == 'F'.code.toByte()
        if (!magicOk) {
            return ElfBinaryInfo(fileName, false, false, 0, "invalid", 0, false, "Invalid ELF magic header")
        }

        val elfClass = headerBytes[4].toInt() and 0xFF // 1 = 32-bit, 2 = 64-bit
        val is64 = elfClass == 2
        val dataEnc = headerBytes[5].toInt() and 0xFF  // 1 = LE, 2 = BE
        val order = if (dataEnc == 2) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
        val bb = ByteBuffer.wrap(headerBytes).order(order)

        val machine = bb.getShort(18).toInt() and 0xFFFF
        val abiName = when (machine) {
            EM_AARCH64 -> "arm64-v8a"
            EM_ARM -> "armeabi-v7a"
            EM_X86_64 -> "x86_64"
            EM_386 -> "x86"
            else -> "machine-$machine"
        }

        // Inspect PT_LOAD segment p_align for Android 15/16 16KB page compatibility
        var minLoadAlign = Long.MAX_VALUE
        if (is64) {
            val phOff = bb.getLong(32)
            val phEntSize = bb.getShort(54).toInt() and 0xFFFF
            val phNum = bb.getShort(56).toInt() and 0xFFFF
            if (phOff > 0 && phEntSize >= 56 && phNum > 0) {
                for (i in 0 until phNum) {
                    val off = phOff + i.toLong() * phEntSize
                    if (off + 56 > headerBytes.size) break
                    val pType = bb.getInt(off.toInt())
                    if (pType == PT_LOAD) {
                        val pAlign = bb.getLong(off.toInt() + 48)
                        if (pAlign in 1 until minLoadAlign) minLoadAlign = pAlign
                    }
                }
            }
        }
        val resolvedAlign = if (minLoadAlign == Long.MAX_VALUE) 0L else minLoadAlign
        val is16Kb = resolvedAlign >= 16384L

        return ElfBinaryInfo(
            fileName = fileName,
            isValidElf = true,
            is64Bit = is64,
            machine = machine,
            abiName = abiName,
            pageAlignmentBytes = resolvedAlign,
            is16KbAligned = is16Kb
        )
    }
}
