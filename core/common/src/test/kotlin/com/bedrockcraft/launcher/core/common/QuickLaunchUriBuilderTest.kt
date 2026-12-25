package com.bedrockcraft.launcher.core.common

import com.bedrockcraft.launcher.core.model.QuickLaunchActionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickLaunchUriBuilderTest {

    @Test
    fun buildsExpectedBedrockUris() {
        assertEquals(
            "minecraft://connect/?serverUrl=play.example.org&serverPort=19132",
            QuickLaunchUriBuilder.build(QuickLaunchActionType.CONNECT_SERVER, serverAddress = "play.example.org").getOrThrow()
        )
        assertEquals(
            "minecraft://?addExternalServer=My%20Server|play.example.org:19133",
            QuickLaunchUriBuilder.build(
                QuickLaunchActionType.ADD_EXTERNAL_SERVER,
                serverName = "My Server",
                serverAddress = "play.example.org",
                serverPort = 19133
            ).getOrThrow()
        )
        assertEquals(
            "minecraft://acceptRealmInvite?inviteID=ABC123",
            QuickLaunchUriBuilder.build(QuickLaunchActionType.JOIN_REALM, realmCode = "ABC123").getOrThrow()
        )
        assertEquals(
            "minecraft://connect/?localWorld=Test%20World",
            QuickLaunchUriBuilder.build(QuickLaunchActionType.LOAD_WORLD, worldName = "Test World").getOrThrow()
        )
        assertEquals(
            "minecraft://?slashcommand=gamemode%20creative",
            QuickLaunchUriBuilder.build(QuickLaunchActionType.EXECUTE_COMMAND, slashCommand = "/gamemode creative").getOrThrow()
        )
        assertEquals(
            "minecraft://openServersTab",
            QuickLaunchUriBuilder.build(QuickLaunchActionType.OPEN_SERVERS_TAB).getOrThrow()
        )
        assertEquals(
            "minecraft://showProfileScreen",
            QuickLaunchUriBuilder.build(QuickLaunchActionType.OPEN_PROFILE).getOrThrow()
        )
        assertEquals(
            "minecraft://?openCsbPDPScreen=Content",
            QuickLaunchUriBuilder.build(QuickLaunchActionType.OPEN_MARKETPLACE_PASS, passTab = "Content").getOrThrow()
        )
    }

    @Test
    fun validatesRequiredFieldsAndScheme() {
        assertTrue(QuickLaunchUriBuilder.build(QuickLaunchActionType.CONNECT_SERVER, serverAddress = " ").isFailure)
        assertTrue(QuickLaunchUriBuilder.build(QuickLaunchActionType.JOIN_REALM, realmCode = "").isFailure)
        assertTrue(QuickLaunchUriBuilder.build(QuickLaunchActionType.CUSTOM_URI, customUri = "https://example.com").isFailure)
        assertTrue(QuickLaunchUriBuilder.isSupportedMinecraftUri("minecraft://openStore"))
        assertFalse(QuickLaunchUriBuilder.isSupportedMinecraftUri("http://openStore"))
    }
}
