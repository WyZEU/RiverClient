package dev.wyz.clientcore.cosmetic

import dev.wyz.clientcore.compat.McId
//? if >=26.2 {
/*import dev.wyz.clientcore.compat.screen
*///?}
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.CapeModule
import dev.wyz.clientcore.nametag.EffectRoster
import dev.wyz.clientcore.ui.screen.RiverCosmeticsScreen
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
//? if >=1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.client.renderer.rendertype.RenderTypes
//?} else {
/*import net.minecraft.client.renderer.RenderType
*///?}
import net.minecraft.world.entity.player.Player

object WingCosmetics {
    /**
     * [storePage] is its page on riverclient.xyz/store, or null for a pair that comes with River
     * Plus. Every pair has a small version, which belongs to whoever has the big one.
     */
    data class Style(val slot: Int, val pair: String, val small: Boolean, val name: String, val storePage: String?) {
        val id = if (small) pair + "small" else pair
        val texture = McId.fromNamespaceAndPath("clientcore", "${WingMesh.DIRECTORY}/$id.png")
        val glow = McId.fromNamespaceAndPath("clientcore", "${WingMesh.DIRECTORY}/${id}_glow.png")
        val preview = McId.fromNamespaceAndPath("clientcore", "${WingMesh.DIRECTORY}/$id-preview.png")
        val mesh by lazy { WingMesh.load(id) }
    }

    // Slots are saved in the config, so a number is never used again: 2, 3 and 5 were older pairs.
    val styles = listOf(
        Style(1, "wingemberdragon", false, "Ember Dragon Wings", "ember-dragon"),
        Style(8, "wingemberdragon", true, "Small Dragon Wings", "ember-dragon"),
        Style(4, "wingvampirelord", false, "Vampire Lord Wings", "vampire-lord"),
        Style(9, "wingvampirelord", true, "Small Vampire Wings", "vampire-lord"),
        Style(6, "wingaurora", false, "Aurora Wings", null),
        Style(10, "wingaurora", true, "Small Aurora Wings", null),
        Style(7, "wingsoulbound", false, "Soulbound Wings", null),
        Style(11, "wingsoulbound", true, "Small Soul Wings", null)
    )

    private val byId = styles.associateBy { it.id }

    fun style(id: String): Style? = byId[id]
    private val bySlot = styles.associateBy { it.slot }
    private val devWing = System.getProperty("river.dev.wing")
        ?.takeIf { FabricLoader.getInstance().isDevelopmentEnvironment }
        ?.let(byId::get)

    fun defaultSlot(): Int = devWing?.slot ?: 0

    fun owns(style: Style): Boolean =
        style == devWing || CapeEntitlements.bought(style.pair) || (style.storePage == null && RiverPlus.active())

    fun owned(): List<Style> = styles.filter(::owns)

    fun refreshEquipped() {
        if ((ModuleRegistry.get<CapeModule>("cape")?.wingSlot() ?: 0) != 0) {
            CapeEntitlements.refreshBoughtIfStale()
        }
    }

    fun equipped(): Style? =
        ModuleRegistry.get<CapeModule>("cape")?.wingSlot()?.let(bySlot::get)?.takeIf(::owns)

    /** Wings being tried on in the Cosmetics screen: only on your own screen, never saved or sent. */
    var tryOn: Style? = null

    /** What you see on yourself: the pair being tried on, or the one you wear. */
    fun shownOnSelf(): Style? = tryOn ?: equipped()

    @JvmStatic
    fun forPlayer(player: Player): Style? =
        if (player == Minecraft.getInstance().player) shownOnSelf()
        else EffectRoster.remoteWingStyle(player.uuid)?.let(byId::get)

    /** How one player's wings are moving. Everything eases, so they open and fold instead of jumping. */
    private class Motion(var beat: Float, var at: Long) {
        var spread = 0f
        var opening = 0f
        var strength = 0.3f
        var rate = 0.4f
        var push = 0f
        var lean = 0f
        var leap = 0f
        var grounded = true
    }

    private val motions = HashMap<Int, Motion>()

    /**
     * Where this player's wings are: folded while they stand, half open while they walk, open and
     * beating while they run or fly. A jump gives one strong beat and a fall holds the tips up.
     */
    @JvmStatic
    fun pose(player: Player, mesh: WingMesh): FloatArray {
        val now = dev.wyz.clientcore.dev.DevClock.millis()
        if (motions.size > 256) motions.clear()
        // Everyone starts at a different point, so a group does not flap in step.
        val m = motions.getOrPut(player.id) { Motion(player.id * 0.37f % 1f, now) }
        val seconds = (now - m.at).coerceIn(0L, 100L) / 1000f
        m.at = now

        val rise = (player.y - player.yo).toFloat()
        val flying = !player.onGround() && !player.isInWater && !player.isPassenger && !player.onClimbable() && !player.isSleeping
        if (flying && m.grounded && rise > 0.2f) m.leap = 1f
        m.grounded = !flying
        // Blocks moved in the last tick: walking is about 0.22 and sprinting about 0.28.
        val moved = Math.hypot(player.x - player.xo, player.z - player.zo).toFloat()
        val run = (moved / 0.28f).coerceAtMost(1f)
        val shown = player == Minecraft.getInstance().player && Minecraft.getInstance().screen is RiverCosmeticsScreen
        val open = when {
            shown || flying -> 1f
            player.isCrouching -> 0f
            else -> 0.72f * run * run
        }
        val effort = if (flying) 1f else if (shown) 0.6f else 0.3f + 0.35f * run
        val pace = if (flying) 1f else if (shown) 0.5f else 0.38f + 0.35f * run

        val ease = (seconds * 5f).coerceAtMost(1f)
        m.leap *= 1f - (seconds * 3f).coerceAtMost(1f)
        m.strength += (effort + 0.35f * m.leap - m.strength) * ease
        m.rate += (pace + 1.2f * m.leap - m.rate) * ease
        m.push += (((if (flying) rise else 0f) * 1.4f).coerceIn(-1f, 0.6f) - m.push) * ease
        // Flames burn up. Running blows them back, and lying in the air or in water turns "up" towards the back.
        val lying = player.isFallFlying || player.isVisuallySwimming
        m.lean += ((if (lying) -2f else -0.1f - 0.55f * run) - m.lean) * ease
        // A spring in short steps, so they swing a little past open and settle.
        repeat(4) {
            m.opening += ((open - m.spread) * 60f - m.opening * 12f) * seconds / 4f
            m.spread += m.opening * seconds / 4f
        }
        m.beat = (m.beat + seconds * m.rate / 1.5f) % 1f
        return mesh.pose(m.beat, m.spread, m.strength, m.push, m.lean)
    }

    /** Open wings beating slowly, for the preview on the main menu. */
    @JvmStatic
    fun showcase(mesh: WingMesh, time: Long): FloatArray = mesh.pose(time % 3000L / 3000f, 1f, 0.6f, 0f)

    /** Where the glow is in its slow breath, from 0 to 1. */
    @JvmStatic
    fun pulse(): Float = dev.wyz.clientcore.dev.DevClock.millis() % 2400L / 2400f

//? if >=26.1 {
/*    @JvmStatic
    fun solid(style: Style): RenderType = RenderTypes.entityCutout(style.texture)
*///?} elif >=1.21.11 {
    @JvmStatic
    fun solid(style: Style): RenderType = RenderTypes.entityCutoutNoCull(style.texture)
//?} else {
/*    @JvmStatic
    fun solid(style: Style): RenderType = RenderType.entityCutoutNoCull(style.texture)
*///?}

    /** Full brightness in the dark, see-through where the picture is. */
//? if >=1.21.11 {
    @JvmStatic
    fun shine(style: Style): RenderType = RenderTypes.eyes(style.glow)
//?} elif >=1.21.5 {
/*    @JvmStatic
    fun shine(style: Style): RenderType = RenderType.eyes(style.glow)
*///?} else {
/*    @JvmStatic
    fun shine(style: Style): RenderType = RenderType.entityTranslucentEmissive(style.glow)
*///?}
}
