package com.bedrockcraft.launcher.feature.versions

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Pure-Kotlin Little-Endian NBT codec for Minecraft Bedrock `level.dat`.
 *
 * Wire format:
 * - Bytes `0..3`: Little-Endian `Int32` storage version (typically `8`, `9`, or `10`).
 * - Bytes `4..7`: Little-Endian `Int32` byte length of the following NBT payload.
 * - Bytes `8..`:  Root `TAG_Compound` (usually empty name `""`).
 *
 * Every tag (including unknown future Mojang tags) is preserved verbatim on round-trip write.
 */
object BedrockNbt {
    const val TAG_END: Byte = 0
    const val TAG_BYTE: Byte = 1
    const val TAG_SHORT: Byte = 2
    const val TAG_INT: Byte = 3
    const val TAG_LONG: Byte = 4
    const val TAG_FLOAT: Byte = 5
    const val TAG_DOUBLE: Byte = 6
    const val TAG_BYTE_ARRAY: Byte = 7
    const val TAG_STRING: Byte = 8
    const val TAG_LIST: Byte = 9
    const val TAG_COMPOUND: Byte = 10
    const val TAG_INT_ARRAY: Byte = 11
    const val TAG_LONG_ARRAY: Byte = 12

    private const val MAX_FILE_BYTES = 16 * 1024 * 1024
    private const val MAX_DEPTH = 64
    private const val MAX_COLLECTION_ITEMS = 1_000_000

    sealed class NbtTag(val typeId: Byte) {
        data class ByteTag(val value: Byte) : NbtTag(TAG_BYTE)
        data class ShortTag(val value: Short) : NbtTag(TAG_SHORT)
        data class IntTag(val value: Int) : NbtTag(TAG_INT)
        data class LongTag(val value: Long) : NbtTag(TAG_LONG)
        data class FloatTag(val value: Float) : NbtTag(TAG_FLOAT)
        data class DoubleTag(val value: Double) : NbtTag(TAG_DOUBLE)
        data class ByteArrayTag(val value: ByteArray) : NbtTag(TAG_BYTE_ARRAY)
        data class StringTag(val value: String) : NbtTag(TAG_STRING)
        data class ListTag(val elementType: Byte, val items: MutableList<NbtTag>) : NbtTag(TAG_LIST)
        data class CompoundTag(val entries: LinkedHashMap<String, NbtTag> = linkedMapOf()) : NbtTag(TAG_COMPOUND) {
            fun getString(key: String): String? = (entries[key] as? StringTag)?.value
            fun getInt(key: String): Int? = when (val t = entries[key]) {
                is IntTag -> t.value
                is ShortTag -> t.value.toInt()
                is ByteTag -> t.value.toInt()
                else -> null
            }
            fun getLong(key: String): Long? = when (val t = entries[key]) {
                is LongTag -> t.value
                is IntTag -> t.value.toLong()
                else -> null
            }
            fun getBool(key: String): Boolean? = when (val t = entries[key]) {
                is ByteTag -> t.value.toInt() != 0
                is IntTag -> t.value != 0
                else -> null
            }
            fun getCompound(key: String): CompoundTag? = entries[key] as? CompoundTag
            fun putString(key: String, value: String) { entries[key] = StringTag(value) }
            fun putInt(key: String, value: Int) { entries[key] = IntTag(value) }
            fun putLong(key: String, value: Long) { entries[key] = LongTag(value) }
            fun putByte(key: String, value: Byte) { entries[key] = ByteTag(value) }
            fun putBool(key: String, value: Boolean) { entries[key] = ByteTag(if (value) 1 else 0) }
            fun putFloat(key: String, value: Float) { entries[key] = FloatTag(value) }
        }
        data class IntArrayTag(val value: IntArray) : NbtTag(TAG_INT_ARRAY)
        data class LongArrayTag(val value: LongArray) : NbtTag(TAG_LONG_ARRAY)
    }

    data class LevelDat(
        val storageVersion: Int,
        val rootName: String,
        val root: NbtTag.CompoundTag
    )

    fun readLevelDat(file: File): LevelDat {
        require(file.exists() && file.isFile) { "level.dat does not exist" }
        require(file.length() in 9..MAX_FILE_BYTES) { "Invalid level.dat size: ${file.length()}" }
        return decodeLevelDat(file.readBytes())
    }

    fun decodeLevelDat(bytes: ByteArray): LevelDat {
        require(bytes.size >= 9) { "Truncated level.dat header" }
        val hdr = ByteBuffer.wrap(bytes, 0, 8).order(ByteOrder.LITTLE_ENDIAN)
        val storageVersion = hdr.int
        val payloadLen = hdr.int
        require(payloadLen > 0 && payloadLen <= bytes.size - 8) {
            "Invalid level.dat payload length ($payloadLen vs ${bytes.size - 8} available)"
        }
        val buf = ByteBuffer.wrap(bytes, 8, payloadLen).order(ByteOrder.LITTLE_ENDIAN)
        val rootType = buf.get()
        require(rootType == TAG_COMPOUND) { "Expected TAG_Compound root, got $rootType" }
        val rootName = readString(buf)
        val root = readCompound(buf, 0)
        return LevelDat(storageVersion = storageVersion, rootName = rootName, root = root)
    }

    fun encodeLevelDat(dat: LevelDat): ByteArray {
        val payloadOut = ByteArrayOutputStream(4096)
        payloadOut.write(TAG_COMPOUND.toInt())
        writeString(payloadOut, dat.rootName)
        writeCompound(payloadOut, dat.root)
        val payload = payloadOut.toByteArray()

        val result = ByteBuffer.allocate(8 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        result.putInt(dat.storageVersion)
        result.putInt(payload.size)
        result.put(payload)
        return result.array()
    }

    fun writeLevelDatAtomic(file: File, dat: LevelDat) {
        file.parentFile?.mkdirs()
        val encoded = encodeLevelDat(dat)
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeBytes(encoded)
        if (!tmp.renameTo(file)) {
            file.writeBytes(encoded)
            tmp.delete()
        }
    }

    private fun readString(buf: ByteBuffer): String {
        val len = buf.short.toInt() and 0xFFFF
        require(len <= buf.remaining()) { "Truncated NBT string ($len bytes)" }
        val raw = ByteArray(len)
        buf.get(raw)
        return String(raw, StandardCharsets.UTF_8)
    }

    private fun writeString(out: ByteArrayOutputStream, value: String) {
        val raw = value.toByteArray(StandardCharsets.UTF_8)
        require(raw.size <= 0xFFFF) { "NBT string exceeds 65535 UTF-8 bytes" }
        out.write(raw.size and 0xFF)
        out.write((raw.size ushr 8) and 0xFF)
        out.write(raw)
    }

    private fun readCompound(buf: ByteBuffer, depth: Int): NbtTag.CompoundTag {
        require(depth < MAX_DEPTH) { "NBT nesting too deep" }
        val map = LinkedHashMap<String, NbtTag>()
        while (buf.hasRemaining()) {
            val type = buf.get()
            if (type == TAG_END) return NbtTag.CompoundTag(map)
            val name = readString(buf)
            map[name] = readPayload(buf, type, depth + 1)
        }
        return NbtTag.CompoundTag(map)
    }

    private fun readPayload(buf: ByteBuffer, type: Byte, depth: Int): NbtTag = when (type) {
        TAG_BYTE -> NbtTag.ByteTag(buf.get())
        TAG_SHORT -> NbtTag.ShortTag(buf.short)
        TAG_INT -> NbtTag.IntTag(buf.int)
        TAG_LONG -> NbtTag.LongTag(buf.long)
        TAG_FLOAT -> NbtTag.FloatTag(buf.float)
        TAG_DOUBLE -> NbtTag.DoubleTag(buf.double)
        TAG_BYTE_ARRAY -> {
            val count = buf.int
            require(count in 0..MAX_COLLECTION_ITEMS && count <= buf.remaining()) { "Invalid ByteArray length: $count" }
            val arr = ByteArray(count)
            buf.get(arr)
            NbtTag.ByteArrayTag(arr)
        }
        TAG_STRING -> NbtTag.StringTag(readString(buf))
        TAG_LIST -> {
            require(depth < MAX_DEPTH) { "NBT nesting too deep" }
            val elemType = buf.get()
            val count = buf.int
            require(count in 0..MAX_COLLECTION_ITEMS) { "Invalid List length: $count" }
            val list = ArrayList<NbtTag>(minOf(count, 1024))
            for (i in 0 until count) {
                list.add(readPayload(buf, elemType, depth + 1))
            }
            NbtTag.ListTag(elemType, list)
        }
        TAG_COMPOUND -> readCompound(buf, depth)
        TAG_INT_ARRAY -> {
            val count = buf.int
            require(count in 0..MAX_COLLECTION_ITEMS && count.toLong() * 4L <= buf.remaining()) {
                "Invalid IntArray length: $count"
            }
            val arr = IntArray(count) { buf.int }
            NbtTag.IntArrayTag(arr)
        }
        TAG_LONG_ARRAY -> {
            val count = buf.int
            require(count in 0..MAX_COLLECTION_ITEMS && count.toLong() * 8L <= buf.remaining()) {
                "Invalid LongArray length: $count"
            }
            val arr = LongArray(count) { buf.long }
            NbtTag.LongArrayTag(arr)
        }
        else -> throw IllegalArgumentException("Unsupported NBT tag type: $type")
    }

    private fun writeCompound(out: ByteArrayOutputStream, tag: NbtTag.CompoundTag) {
        for ((name, value) in tag.entries) {
            out.write(value.typeId.toInt())
            writeString(out, name)
            writePayload(out, value)
        }
        out.write(TAG_END.toInt())
    }

    private fun writePayload(out: ByteArrayOutputStream, tag: NbtTag) {
        when (tag) {
            is NbtTag.ByteTag -> out.write(tag.value.toInt() and 0xFF)
            is NbtTag.ShortTag -> writeLeShort(out, tag.value)
            is NbtTag.IntTag -> writeLeInt(out, tag.value)
            is NbtTag.LongTag -> writeLeLong(out, tag.value)
            is NbtTag.FloatTag -> writeLeInt(out, java.lang.Float.floatToRawIntBits(tag.value))
            is NbtTag.DoubleTag -> writeLeLong(out, java.lang.Double.doubleToRawLongBits(tag.value))
            is NbtTag.ByteArrayTag -> {
                writeLeInt(out, tag.value.size)
                out.write(tag.value)
            }
            is NbtTag.StringTag -> writeString(out, tag.value)
            is NbtTag.ListTag -> {
                out.write(tag.elementType.toInt())
                writeLeInt(out, tag.items.size)
                for (item in tag.items) {
                    writePayload(out, item)
                }
            }
            is NbtTag.CompoundTag -> writeCompound(out, tag)
            is NbtTag.IntArrayTag -> {
                writeLeInt(out, tag.value.size)
                for (v in tag.value) writeLeInt(out, v)
            }
            is NbtTag.LongArrayTag -> {
                writeLeInt(out, tag.value.size)
                for (v in tag.value) writeLeLong(out, v)
            }
        }
    }

    private fun writeLeShort(out: ByteArrayOutputStream, v: Short) {
        val iv = v.toInt()
        out.write(iv and 0xFF)
        out.write((iv ushr 8) and 0xFF)
    }

    private fun writeLeInt(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }

    private fun writeLeLong(out: ByteArrayOutputStream, v: Long) {
        for (shift in 0..56 step 8) {
            out.write(((v ushr shift) and 0xFFL).toInt())
        }
    }
}
