package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.compat.McId
import dev.wyz.clientcore.module.RowsHudModule
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import dev.wyz.clientcore.net.RemoteIconCache
import net.minecraft.client.Minecraft

/** The address of the server you're on, the way it was typed into the server list, with its icon. */
class ServerAddressModule : RowsHudModule("server_address", "Server Address", "The server you're playing on", "item:minecraft:ender_chest", 8, 476) {

    override fun addModuleSettings(list: MutableList<Setting>) {
        super.addModuleSettings(list)
        list.add(SectionSetting("Server"))
        list.add(BoolSetting("Server icon", { scalar("icon", 1) == 1 }, { setScalar("icon", if (it) 1 else 0) }))
    }

    override fun rows(client: Minecraft): List<Pair<String, String>> {
        if (client.level == null) return emptyList()
        val server = client.currentServer
        // A Realm's address is a number that changes, so its name is shown instead.
        val name = if (server?.isRealm == true) server.name else server?.ip
        return listOf("" to if (name.isNullOrBlank()) "Singleplayer" else name)
    }

    /** The icon the server sends in its status reply, the one the server list shows. */
    override fun leadingIcon(client: Minecraft): McId? {
        if (scalar("icon", 1) != 1 || client.level == null) return null
        val server = client.currentServer ?: return null
        val bytes = server.iconBytes ?: return null
        return RemoteIconCache.getData("server:${server.ip}:${bytes.contentHashCode()}", bytes)?.id
    }

    override fun previewRows() = listOf("" to "play.example.net")
}
