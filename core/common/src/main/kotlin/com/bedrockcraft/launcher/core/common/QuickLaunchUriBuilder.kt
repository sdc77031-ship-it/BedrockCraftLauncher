package com.bedrockcraft.launcher.core.common

import com.bedrockcraft.launcher.core.model.QuickLaunchActionType
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Builds validated `minecraft://` deep-link URIs matching Minecraft Bedrock and LeviLauncher Quick Launch specs.
 */
object QuickLaunchUriBuilder {

    fun build(
        action: QuickLaunchActionType,
        serverAddress: String = "",
        serverPort: Int = 19132,
        serverName: String = "",
        realmCode: String = "",
        worldName: String = "",
        slashCommand: String = "",
        passTab: String = "Home",
        customUri: String = ""
    ): Result<String> = runCatching {
        when (action) {
            QuickLaunchActionType.HOW_TO_PLAY -> "minecraft://?showHowToPlayScreen=1"
            QuickLaunchActionType.OPEN_SERVERS_TAB -> "minecraft://openServersTab"
            QuickLaunchActionType.OPEN_PROFILE -> "minecraft://showProfileScreen"
            QuickLaunchActionType.OPEN_STORE -> "minecraft://openStore"
            QuickLaunchActionType.OPEN_MINECOINS -> "minecraft://?showMineCoinOffers=1"
            QuickLaunchActionType.OPEN_MARKETPLACE_PASS -> {
                val safeTab = passTab.trim().takeIf { it in setOf("Home", "Content", "Faq", "Subscribe") } ?: "Home"
                "minecraft://?openCsbPDPScreen=$safeTab"
            }
            QuickLaunchActionType.CONNECT_SERVER -> {
                val host = serverAddress.trim()
                require(host.isNotBlank()) { "Server address is required" }
                val port = serverPort.coerceIn(1, 65535)
                "minecraft://connect/?serverUrl=${encode(host)}&serverPort=$port"
            }
            QuickLaunchActionType.ADD_EXTERNAL_SERVER -> {
                val host = serverAddress.trim()
                require(host.isNotBlank()) { "Server address is required" }
                val name = serverName.trim().ifBlank { host }
                val port = serverPort.coerceIn(1, 65535)
                "minecraft://?addExternalServer=${encode(name)}|${encode(host)}:$port"
            }
            QuickLaunchActionType.JOIN_REALM -> {
                val code = realmCode.trim()
                require(code.isNotBlank()) { "Realm invite code is required" }
                "minecraft://acceptRealmInvite?inviteID=${encode(code)}"
            }
            QuickLaunchActionType.LOAD_WORLD -> {
                val world = worldName.trim()
                require(world.isNotBlank()) { "World name is required" }
                "minecraft://connect/?localWorld=${encode(world)}"
            }
            QuickLaunchActionType.EXECUTE_COMMAND -> {
                val cmd = slashCommand.trim().removePrefix("/")
                require(cmd.isNotBlank()) { "Command is required" }
                "minecraft://?slashcommand=${encode(cmd)}"
            }
            QuickLaunchActionType.CUSTOM_URI -> {
                val uri = customUri.trim()
                require(uri.startsWith("minecraft://", ignoreCase = true)) {
                    "Custom URI must start with minecraft://"
                }
                uri
            }
        }
    }

    fun isSupportedMinecraftUri(raw: String?): Boolean =
        !raw.isNullOrBlank() && raw.trim().startsWith("minecraft://", ignoreCase = true)

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
