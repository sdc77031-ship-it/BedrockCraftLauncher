package com.bedrockcraft.launcher.core.model

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ElfDynamicInfo(
    val soname: String? = null,
    val needed: List<String> = emptyList(),
    val runpath: String? = null,
    val error: String? = null
)

/**
 * Memory-efficient ELF64/ELF32 `PT_DYNAMIC` parser that reads `DT_NEEDED`, `DT_SONAME`,
 * and `DT_RUNPATH` using `RandomAccessFile` seeks without loading `.dynstr` (which can
 * exceed 10-30 MB in modern `libminecraftpe.so`) into the JVM heap.
 */
object ElfDependencyGraph {
    private const val PT_LOAD = 1
    private const val PT_DYNAMIC = 2

    private const val DT_NULL = 0L
    private const val DT_NEEDED = 1L
    private const val DT_STRTAB = 5L
    private const val DT_STRSZ = 10L
    private const val DT_SONAME = 14L
    private const val DT_RPATH = 15L
    private const val DT_RUNPATH = 29L

    private const val MAX_CSTR_BYTES = 512

    private data class LoadSegment(val vaddr: Long, val offset: Long, val filesz: Long)

    fun parseDynamic(file: File): ElfDynamicInfo {
        if (!file.exists()) return ElfDynamicInfo(error = "File does not exist")
        val fileLen = file.length()
        if (fileLen < 64) return ElfDynamicInfo(error = "File too short ($fileLen bytes)")
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val ehdr = ByteArray(64)
                raf.readFully(ehdr)
                if (ehdr[0] != 0x7F.toByte() || ehdr[1] != 'E'.code.toByte() ||
                    ehdr[2] != 'L'.code.toByte() || ehdr[3] != 'F'.code.toByte()
                ) {
                    return@use ElfDynamicInfo(error = "Invalid ELF magic")
                }
                val is64 = (ehdr[4].toInt() and 0xFF) == 2
                val order = if ((ehdr[5].toInt() and 0xFF) == 2) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
                val eb = ByteBuffer.wrap(ehdr).order(order)

                val phOff = if (is64) eb.getLong(32) else eb.getInt(28).toLong() and 0xFFFFFFFFL
                val phEntSize = if (is64) eb.getShort(54).toInt() and 0xFFFF else eb.getShort(42).toInt() and 0xFFFF
                val phNum = if (is64) eb.getShort(56).toInt() and 0xFFFF else eb.getShort(44).toInt() and 0xFFFF
                if (phOff <= 0 || phEntSize <= 0 || phNum <= 0 || phNum > 512) {
                    return@use ElfDynamicInfo(error = "Invalid program headers (phOff=$phOff phEnt=$phEntSize phNum=$phNum)")
                }

                val phBytes = ByteArray(phEntSize * phNum)
                raf.seek(phOff)
                raf.readFully(phBytes)
                val pb = ByteBuffer.wrap(phBytes).order(order)

                val loads = mutableListOf<LoadSegment>()
                var dynOff = 0L
                var dynSize = 0L
                for (i in 0 until phNum) {
                    val base = i * phEntSize
                    val pType = pb.getInt(base)
                    val offset: Long
                    val vaddr: Long
                    val filesz: Long
                    if (is64 && phEntSize >= 56) {
                        offset = pb.getLong(base + 8)
                        vaddr = pb.getLong(base + 16)
                        filesz = pb.getLong(base + 32)
                    } else if (!is64 && phEntSize >= 32) {
                        offset = pb.getInt(base + 4).toLong() and 0xFFFFFFFFL
                        vaddr = pb.getInt(base + 8).toLong() and 0xFFFFFFFFL
                        filesz = pb.getInt(base + 16).toLong() and 0xFFFFFFFFL
                    } else {
                        continue
                    }
                    if (pType == PT_LOAD && filesz > 0) {
                        loads.add(LoadSegment(vaddr, offset, filesz))
                    } else if (pType == PT_DYNAMIC && filesz > 0) {
                        dynOff = offset
                        dynSize = filesz
                    }
                }
                if (dynOff <= 0 || dynSize <= 0 || dynSize > 4 * 1024 * 1024) {
                    return@use ElfDynamicInfo(error = "No valid PT_DYNAMIC (off=$dynOff size=$dynSize)")
                }

                val dynBytes = ByteArray(dynSize.toInt())
                raf.seek(dynOff)
                raf.readFully(dynBytes)
                val db = ByteBuffer.wrap(dynBytes).order(order)

                val entrySize = if (is64) 16 else 8
                val neededOffs = mutableListOf<Long>()
                var sonameOff = -1L
                var runpathOff = -1L
                var rpathOff = -1L
                var strTabVaddr = 0L
                var strTabSize = 0L

                var pos = 0
                while (pos + entrySize <= dynBytes.size) {
                    val tag = if (is64) db.getLong(pos) else db.getInt(pos).toLong() and 0xFFFFFFFFL
                    val value = if (is64) db.getLong(pos + 8) else db.getInt(pos + 4).toLong() and 0xFFFFFFFFL
                    if (tag == DT_NULL) break
                    when (tag) {
                        DT_NEEDED -> neededOffs.add(value)
                        DT_STRTAB -> strTabVaddr = value
                        DT_STRSZ -> strTabSize = value
                        DT_SONAME -> sonameOff = value
                        DT_RUNPATH -> runpathOff = value
                        DT_RPATH -> rpathOff = value
                    }
                    pos += entrySize
                }

                if (strTabVaddr == 0L) {
                    return@use ElfDynamicInfo(error = "Missing DT_STRTAB")
                }
                val strTabOff = vaddrToFileOffset(strTabVaddr, loads)
                    ?: return@use ElfDynamicInfo(error = "Unmapped DT_STRTAB vaddr=0x${strTabVaddr.toString(16)}")
                if (strTabOff < 0 || strTabOff >= fileLen) {
                    return@use ElfDynamicInfo(error = "DT_STRTAB out of range (off=$strTabOff len=$fileLen)")
                }

                val strBuf = ByteArray(MAX_CSTR_BYTES)
                fun readAt(offset: Long): String? {
                    if (offset < 0) return null
                    if (strTabSize > 0 && offset >= strTabSize) return null
                    val absOff = strTabOff + offset
                    if (absOff < 0 || absOff >= fileLen) return null
                    val toRead = minOf(MAX_CSTR_BYTES.toLong(), fileLen - absOff).toInt()
                    if (toRead <= 0) return null
                    raf.seek(absOff)
                    val read = raf.read(strBuf, 0, toRead)
                    if (read <= 0) return null
                    var end = 0
                    while (end < read && strBuf[end] != 0.toByte()) end++
                    return if (end > 0) String(strBuf, 0, end, Charsets.UTF_8) else null
                }

                ElfDynamicInfo(
                    soname = if (sonameOff >= 0) readAt(sonameOff) else null,
                    needed = neededOffs.mapNotNull { readAt(it) },
                    runpath = when {
                        runpathOff >= 0 -> readAt(runpathOff)
                        rpathOff >= 0 -> readAt(rpathOff)
                        else -> null
                    }
                )
            }
        } catch (t: Throwable) {
            ElfDynamicInfo(error = "${t.javaClass.simpleName}: ${t.message}")
        }
    }

    /**
     * Computes a post-order topological load sequence for [rootFileName] over [graph]
     * (only libraries actually present in [availableLibs]), preserving `DT_NEEDED` order
     * and keeping [rootFileName] last.
     */
    fun resolveLoadOrder(
        rootFileName: String,
        availableLibs: Set<String>,
        graph: Map<String, List<String>>
    ): List<String> {
        val visited = mutableSetOf<String>()
        val visiting = mutableSetOf<String>()
        val ordered = mutableListOf<String>()

        fun dfs(name: String) {
            if (name !in availableLibs || name in visited || name in visiting) return
            visiting.add(name)
            val deps = graph[name].orEmpty()
            for (dep in deps) {
                val base = dep.substringAfterLast('/')
                dfs(base)
            }
            visiting.remove(name)
            visited.add(name)
            ordered.add(name)
        }

        dfs(rootFileName)
        return ordered
    }

    private fun vaddrToFileOffset(vaddr: Long, loads: List<LoadSegment>): Long? {
        for (seg in loads) {
            if (vaddr >= seg.vaddr && vaddr < seg.vaddr + seg.filesz) {
                return seg.offset + (vaddr - seg.vaddr)
            }
        }
        return null
    }
}
