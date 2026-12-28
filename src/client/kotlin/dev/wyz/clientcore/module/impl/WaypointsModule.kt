package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.ClientCore
import dev.wyz.clientcore.config.WaypointData
import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.ActionSetting
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.KeybindSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import dev.wyz.clientcore.safety.ServerSafety
import dev.wyz.clientcore.ui.screen.RiverWaypointsScreen
import com.google.gson.Gson
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.client.Minecraft
//? if >=26.1 {
/*import dev.wyz.clientcore.compat.*
*///?}

/**
 * Client-side position markers, saved per server/world in your profile.
 * Rendered as in-world beams with floating name + distance labels — no HUD
 * element. Only marks spots you (or your death) explicitly set.
 */
class WaypointsModule : Module("waypoints", "Waypoints", "In-world position markers", ModuleCategory.UTILITY, "item:minecraft:beacon", 8, 406, false) {

    companion object {
        private const val SHARE_PREFIX = "river-waypoints:"

        val COLORS = intArrayOf(
            0xFF6C8CFF.toInt(), // river blue
            0xFFB18CFF.toInt(), // purple
            0xFF72F1B8.toInt(), // green
            0xFFFFD46B.toInt(), // amber
            0xFFFF8FA3.toInt(), // pink
            0xFF7FE3FF.toInt()  // cyan
        )

        fun colorOf(waypoint: WaypointData): Int = COLORS[waypoint.color.mod(COLORS.size)]
    }

    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false
    override val keybindLabel: String = "Open manager"

    private var wasDead = false
    /** Set once you have been away from the death point, so it is not cleared as you fall on it. */
    private var deathArmed = false

    fun beam(): Boolean = flag("wp_beam", true)
    private fun clearDeath(): Boolean = flag("wp_clear_death", true)
    private fun otherDimension(): Boolean = flag("wp_other", true)
    /** Key that marks the block you are looking at; -1 for none. */
    fun markKey(): Int = scalar("wp_mark_key", -1)

    override fun onKeybindPressed(client: Minecraft): Boolean {
        client.setScreen(RiverWaypointsScreen(client.screen))
        return true
    }

    fun storageKey(client: Minecraft): String? {
        if (client.level == null) return null
        val singleplayer = client.singleplayerServer
        if (singleplayer != null) {
            return "sp:" + singleplayer.worldData.levelName.lowercase()
        }
        return ServerSafety.currentServerKey(client)
    }

    fun waypointsHere(client: Minecraft): MutableList<WaypointData> {
        val key = storageKey(client) ?: return mutableListOf()
        return ClientCore.config.waypointsMap().getOrPut(key) { mutableListOf() }
    }

    fun currentDimension(client: Minecraft): String =
//? if >=1.21.11 {
        client.level?.dimension()?.identifier()?.toString() ?: "minecraft:overworld"
//?} else {
/*        client.level?.dimension()?.location()?.toString() ?: "minecraft:overworld"
*///?}

    /**
     * What actually renders in the world: this dimension's waypoints, minus hidden ones.
     * The manager deliberately uses [waypointsHere] instead, so a hidden waypoint is still
     * listed there and can be switched back on.
     */
    fun visibleWaypoints(client: Minecraft): List<WaypointData> {
        val dimension = currentDimension(client)
        val all = waypointsHere(client)
        val here = all.filter { it.dimension == dimension && !it.hidden }
        if (!otherDimension()) return here
        // One block in the Nether is eight in the Overworld, so a point from one is shown in the
        // other where you would have to stand: the spot to build or look for the portal.
        val other = when (dimension) {
            "minecraft:overworld" -> "minecraft:the_nether"
            "minecraft:the_nether" -> "minecraft:overworld"
            else -> return here
        }
        val toNether = dimension == "minecraft:the_nether"
        return here + all.filter { it.dimension == other && !it.hidden && it.name != "Death" }.map {
            it.copy(
                name = it.name + if (toNether) " (Overworld)" else " (Nether)",
                x = if (toNether) Math.floorDiv(it.x, 8) else it.x * 8,
                z = if (toNether) Math.floorDiv(it.z, 8) else it.z * 8,
                dimension = dimension
            )
        }
    }

    /** Marks the block in front of you, or where you stand when you are looking at the sky. */
    fun markLookedAt(client: Minecraft) {
        val player = client.player ?: return
        val hit = player.pick(160.0, 1f, false)
        val pos = if (hit is net.minecraft.world.phys.BlockHitResult && hit.type == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            hit.blockPos.above()
        } else player.blockPosition()
        val list = waypointsHere(client)
        var n = 1
        while (list.any { it.name == "Point $n" }) n++
        list.add(WaypointData(name = "Point $n", x = pos.x, y = pos.y, z = pos.z, dimension = currentDimension(client), color = list.size))
        say(client, "Marked Point $n at ${pos.x} ${pos.y} ${pos.z}")
    }

    fun addHere(client: Minecraft, name: String) {
        val player = client.player ?: return
        val list = waypointsHere(client)
        list.add(WaypointData(
            name = name,
            x = player.blockX,
            y = player.blockY,
            z = player.blockZ,
            dimension = currentDimension(client),
            color = list.size
        ))
    }

    override fun addModuleSettings(list: MutableList<Setting>) {
        val client = Minecraft.getInstance()
        list.add(SectionSetting("Waypoints"))
        list.add(BoolSetting("World markers", { mutableWaypoints().showWorldMarkers }, { mutableWaypoints().showWorldMarkers = it }))
        list.add(BoolSetting("Beams", { beam() }, { setFlag("wp_beam", it) }))
        list.add(BoolSetting("Show Nether and Overworld points", { otherDimension() }, { setFlag("wp_other", it) }))
        list.add(KeybindSetting("Mark block key", { markKey() }, { setScalar("wp_mark_key", it) }))
        list.add(SectionSetting("Death"))
        list.add(BoolSetting("Death waypoints", { mutableWaypoints().deathWaypoints }, { mutableWaypoints().deathWaypoints = it }))
        list.add(BoolSetting("Clear when you get back", { clearDeath() }, { setFlag("wp_clear_death", it) }))
        if (client.level != null) {
            list.add(ActionSetting("Manage waypoints", "Open") {
                client.setScreen(RiverWaypointsScreen(client.screen))
            })
            list.add(ActionSetting("Share waypoints", "Copy") { copyWaypoints(client) })
            list.add(ActionSetting("Add shared waypoints", "Paste") { pasteWaypoints(client) })
        }
    }

    /** Every waypoint saved for this world, as one line of text a friend can paste. */
    fun copyWaypoints(client: Minecraft) {
        val here = waypointsHere(client)
        if (here.isEmpty()) return say(client, "No waypoints here to copy")
        client.keyboardHandler.clipboard = SHARE_PREFIX + Gson().toJson(here)
        say(client, "Copied ${count(here.size)}")
    }

    /** Adds the pasted waypoints to this world's, skipping any that are already there. */
    fun pasteWaypoints(client: Minecraft) {
        val text = client.keyboardHandler.clipboard.trim()
        val incoming = if (!text.startsWith(SHARE_PREFIX) || text.length > 100_000) null else runCatching {
            Gson().fromJson(text.removePrefix(SHARE_PREFIX), Array<WaypointData>::class.java)
        }.getOrNull()
        if (incoming == null) return say(client, "No waypoints on the clipboard")
        val here = waypointsHere(client)
        var added = 0
        for (wp in incoming) {
            // Gson leaves a missing or null field null whatever Kotlin says, so rebuild each one.
            @Suppress("USELESS_ELVIS")
            val name = (wp?.name ?: continue).take(32).ifBlank { "Waypoint" }
            @Suppress("USELESS_ELVIS")
            val dimension = wp.dimension ?: continue
            if (here.size >= 200) break
            if (here.any { it.x == wp.x && it.y == wp.y && it.z == wp.z && it.dimension == dimension }) continue
            here.add(WaypointData(name = name, x = wp.x, y = wp.y, z = wp.z, dimension = dimension, color = wp.color))
            added++
        }
        say(client, "Added ${count(added)}")
    }

    private fun count(n: Int): String = if (n == 1) "1 waypoint" else "$n waypoints"

    private fun say(client: Minecraft, message: String) {
        client.gui.chat.addMessage(
            Component.literal("[River] ").withStyle(ChatFormatting.AQUA)
                .append(Component.literal(message).withStyle(ChatFormatting.GRAY))
        )
    }

    override fun tick(client: Minecraft) {
        val player = client.player ?: run { wasDead = false; return }
        val dead = player.isDeadOrDying
        if (dead && !wasDead && effectiveWaypointsCfg().deathWaypoints) {
            val list = waypointsHere(client)
            list.removeAll { it.name == "Death" }
            list.add(WaypointData(
                name = "Death",
                x = player.blockX,
                y = player.blockY,
                z = player.blockZ,
                dimension = currentDimension(client),
                color = 4
            ))
        }
        wasDead = dead
        if (!dead && clearDeath()) {
            val dimension = currentDimension(client)
            val death = waypointsHere(client).firstOrNull { it.name == "Death" && it.dimension == dimension }
            if (death == null) {
                deathArmed = false
            } else {
                val distance = player.distanceToSqr(death.x + 0.5, death.y.toDouble(), death.z + 0.5)
                if (distance > 100.0) deathArmed = true
                if (deathArmed && distance <= 9.0) {
                    deathArmed = false
                    waypointsHere(client).remove(death)
                    say(client, "Back at your death point")
                }
            }
        }
        // The labels are measured and drawn while the world is: 26.3 crashes if the font has to
        // make a letter there, so every letter a label can show is measured here first.
        client.font.width("0123456789mk.-\u25C6")
        for (wp in visibleWaypoints(client)) client.font.width(wp.name)
    }
}
