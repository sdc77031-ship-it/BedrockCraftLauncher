package com.bedrockcraft.launcher.core.model

/**
 * Parses and compares Minecraft Bedrock versions, including legacy 0.x/1.x builds
 * and Mojang's 26.x numbering (e.g., "26.10.0" is mapped to "1.26.10.0").
 */
object MinecraftVersionParser {
    private val VERSION_REGEX = Regex("\\d+(?:\\.\\d+)*")

    fun parseNormalized(raw: String?): IntArray? {
        if (raw.isNullOrBlank()) return null
        val match = VERSION_REGEX.find(raw) ?: return null
        val parts = match.value.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.isEmpty()) return null
        return if (parts[0] >= 26) {
            IntArray(parts.size + 1) { idx -> if (idx == 0) 1 else parts[idx - 1] }
        } else {
            parts.toIntArray()
        }
    }

    fun compare(a: String?, b: String?): Int? {
        val left = parseNormalized(a) ?: return null
        val right = parseNormalized(b) ?: return null
        val maxLen = maxOf(left.size, right.size)
        for (i in 0 until maxLen) {
            val av = if (i < left.size) left[i] else 0
            val bv = if (i < right.size) right[i] else 0
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun isAtLeast(version: String?, minimum: String): Boolean {
        val cmp = compare(version, minimum) ?: return false
        return cmp >= 0
    }

    fun isLessThan(version: String?, target: String): Boolean {
        val cmp = compare(version, target) ?: return false
        return cmp < 0
    }

    fun isOfficialMinecraftPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return packageName.startsWith("com.mojang.minecraft", ignoreCase = true)
    }

    fun extractVersionHint(fileName: String?): String? {
        if (fileName.isNullOrBlank()) return null
        return Regex("(\\d+\\.\\d+(?:\\.\\d+){0,2})").find(fileName)?.groupValues?.getOrNull(1)
    }

    /**
     * Returns the expected native library layout across Bedrock generations (0.x through 26.x+).
     * Used for informational compatibility reporting — never blocks importing a Minecraft APK.
     */
    fun requiredLibrariesFor(versionName: String?): List<String> = buildList {
        val parsed = parseNormalized(versionName)
        if (parsed == null || isLessThan(versionName, "1.16.0")) {
            // Very old MCPE / early Bedrock builds may use static libc++ or libgnustl_shared.so
            add("libminecraftpe.so")
            return@buildList
        }
        add("libfmod.so")
        if (isAtLeast(versionName, "1.21.0")) {
            add("libc++_shared.so")
        }
        if (isAtLeast(versionName, "1.21.0") && !isAtLeast(versionName, "1.27.0")) {
            add("libMediaDecoders_Android.so")
        }
        if (isAtLeast(versionName, "1.21.130")) {
            add("libHttpClient.Android.so")
        }
        if (isAtLeast(versionName, "1.26.70.00")) {
            add("libMallocRedirect.so")
        }
        add("libminecraftpe.so")
    }

    /**
     * Flags versions that depend on closed-source runtime hooks (e.g., `libgxcore.so`
     * / `libMallocRedirect.so` introduced around 1.26.70+).
     */
    fun requiresGxCoreClosedRuntime(versionName: String?): Boolean =
        isAtLeast(versionName, "1.26.70.00")
}
