package com.bedrockcraft.launcher.feature.versions

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BedrockNbtTest {

    @Test
    fun roundTripPreservesKnownAndUnknownTags() {
        val root = BedrockNbt.NbtTag.CompoundTag()
        root.putString("LevelName", "My Survival 世界")
        root.putInt("GameType", 0)
        root.putInt("Difficulty", 3)
        root.putBool("cheatsEnabled", true)
        root.putBool("IsHardcore", false)
        root.putInt("Generator", 1)
        root.putLong("RandomSeed", -1234567890123456789L)
        root.putInt("SpawnX", 12)
        root.putInt("SpawnY", 70)
        root.putInt("SpawnZ", -44)
        root.putFloat("CustomFloat", 1.5f)
        // Nested unknown compound & list & byte array
        val nested = BedrockNbt.NbtTag.CompoundTag()
        nested.putString("futureKey", "keepMe")
        nested.entries["rawBytes"] = BedrockNbt.NbtTag.ByteArrayTag(byteArrayOf(1, 2, 3, -5))
        nested.entries["ints"] = BedrockNbt.NbtTag.IntArrayTag(intArrayOf(10, -20, 30))
        nested.entries["longs"] = BedrockNbt.NbtTag.LongArrayTag(longArrayOf(100L, -200L))
        root.entries["experiments"] = nested
        root.entries["tagList"] = BedrockNbt.NbtTag.ListTag(
            BedrockNbt.TAG_STRING,
            mutableListOf(BedrockNbt.NbtTag.StringTag("alpha"), BedrockNbt.NbtTag.StringTag("beta"))
        )

        val original = BedrockNbt.LevelDat(storageVersion = 10, rootName = "", root = root)
        val encoded = BedrockNbt.encodeLevelDat(original)
        val decoded = BedrockNbt.decodeLevelDat(encoded)

        assertEquals(10, decoded.storageVersion)
        assertEquals("", decoded.rootName)
        assertEquals("My Survival 世界", decoded.root.getString("LevelName"))
        assertEquals(0, decoded.root.getInt("GameType"))
        assertEquals(3, decoded.root.getInt("Difficulty"))
        assertEquals(true, decoded.root.getBool("cheatsEnabled"))
        assertEquals(false, decoded.root.getBool("IsHardcore"))
        assertEquals(-1234567890123456789L, decoded.root.getLong("RandomSeed"))
        assertEquals(12, decoded.root.getInt("SpawnX"))
        assertEquals(70, decoded.root.getInt("SpawnY"))
        assertEquals(-44, decoded.root.getInt("SpawnZ"))

        // Verify unknown nested tags survive intact after mutating LevelName
        decoded.root.putString("LevelName", "Renamed World")
        val reEncoded = BedrockNbt.encodeLevelDat(decoded)
        val reDecoded = BedrockNbt.decodeLevelDat(reEncoded)

        assertEquals("Renamed World", reDecoded.root.getString("LevelName"))
        val exp = reDecoded.root.getCompound("experiments")!!
        assertEquals("keepMe", exp.getString("futureKey"))
        assertArrayEquals(
            byteArrayOf(1, 2, 3, -5),
            (exp.entries["rawBytes"] as BedrockNbt.NbtTag.ByteArrayTag).value
        )
        assertArrayEquals(
            intArrayOf(10, -20, 30),
            (exp.entries["ints"] as BedrockNbt.NbtTag.IntArrayTag).value
        )
        assertArrayEquals(
            longArrayOf(100L, -200L),
            (exp.entries["longs"] as BedrockNbt.NbtTag.LongArrayTag).value
        )
        val list = reDecoded.root.entries["tagList"] as BedrockNbt.NbtTag.ListTag
        assertEquals(2, list.items.size)
        assertEquals("beta", (list.items[1] as BedrockNbt.NbtTag.StringTag).value)
    }

    @Test
    fun rejectsTruncatedAndCorruptedHeaders() {
        val shortRes = runCatching { BedrockNbt.decodeLevelDat(byteArrayOf(1, 2, 3)) }
        assertTrue(shortRes.isFailure)

        val badLen = ByteArray(16)
        // Payload length = 999999
        badLen[4] = 0x3F
        badLen[5] = 0x42
        badLen[6] = 0x0F
        val badRes = runCatching { BedrockNbt.decodeLevelDat(badLen) }
        assertTrue(badRes.isFailure)
    }
}
