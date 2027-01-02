package com.bedrockcraft.launcher.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogStoreTest {
    @Test
    fun excludesPerfHintFromRingBufferAndCountsOccurrences() {
        val sample = listOf(
            "01-01 21:58:18.993 I/Minecraft(31364): NO LOG FILE! - Opening level",
            "01-01 21:58:19.002 E/perf_hint(31364): Cannot report work durations if the target duration is not positive.",
            "01-01 21:58:19.018 E/perf_hint(31364): Cannot report work durations if the target duration is not positive.",
            "01-01 21:58:27.938 W/BclXalAuth(31364): stage=PlayFab Auth http=401",
            "01-01 21:58:27.939 E/perf_hint(31364): Cannot report work durations if the target duration is not positive.",
            "01-01 21:59:09.166 I/Minecraft(31364): Player Spawned: Player",
            "01-01 21:59:09.200 I/Minecraft(31364): Player Spawned: Player",
            "01-01 21:59:11.436 E/libc++abi(31364): terminating due to uncaught exception"
        )

        val result = CrashLogStore.collapseLogcatContext(sample, maxLines = 80)

        assertEquals(3, result.suppressedPerfHintCount)
        assertTrue(result.lines.none { it.contains("perf_hint") })
        assertEquals(4, result.lines.size)
        assertTrue(result.lines[0].contains("Opening level"))
        assertTrue(result.lines[1].contains("PlayFab Auth http=401"))
        assertTrue(result.lines[2].endsWith("(×2)"))
        assertTrue(result.lines[3].contains("terminating due to uncaught exception"))
        assertFalse(result.lines.any { it.contains("F/DEBUG") })
    }

    @Test
    fun trimsSessionStreamKeepingHeaderAndLatestLines() {
        val header = "pid=19060 source=stream_pid status=running seen=120 perf_hint_dropped=45 lines=200 err=none"
        val body = buildList {
            for (i in 1..15) {
                add("01-01 00:04:${"%02d".format(i)}.100 I/AdrenoVK(19060): " + "X".repeat(260))
            }
            add("01-01 00:04:50.417 E/libc++abi(19060): terminating with bad_function_call")
        }
        val raw = (listOf(header) + body).joinToString("\n")
        val trimmed = CrashLogStore.trimSessionStreamPreserveHeader(raw, maxBodyChars = 700)

        val outLines = trimmed.lines()
        assertEquals(header, outLines.first())
        assertTrue(trimmed.contains("trimmed "))
        assertTrue(trimmed.contains("terminating with bad_function_call"))
        assertTrue(outLines.filter { it.contains("AdrenoVK") }.all { it.length <= 195 })
    }
}
