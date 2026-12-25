package com.bedrockcraft.launcher.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun extractsDirectApkLinkFromMarkdownReleaseBody() {
        val body = """
            ### Download
            [Download](https://github.com/sdc77031-ship-it/BedrockCraftLauncher/raw/apk-releases/BedrockCraftLauncher-3.3.0.apk)
        """.trimIndent()
        assertEquals(
            "https://github.com/sdc77031-ship-it/BedrockCraftLauncher/raw/apk-releases/BedrockCraftLauncher-3.3.0.apk",
            UpdateChecker.extractApkUrlFromText(body)
        )
        assertNull(UpdateChecker.extractApkUrlFromText("No APK link here."))
    }
}
