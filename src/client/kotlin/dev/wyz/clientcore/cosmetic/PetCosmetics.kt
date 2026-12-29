package dev.wyz.clientcore.cosmetic

import dev.wyz.clientcore.compat.McId
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.CapeModule
import dev.wyz.clientcore.nametag.EffectRoster
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
//? if >=1.21.11 {
import net.minecraft.client.renderer.rendertype.RenderType
import net.minecraft.client.renderer.rendertype.RenderTypes
//?} else {
/*import net.minecraft.client.renderer.RenderType
*///?}
import net.minecraft.world.entity.player.Player

/** The pets there are, and who has which one out. How they move is in [Pets]. */
object PetCosmetics {
    /** What a pet does when there is water near the place its owner stays at. */
    enum class Water { IGNORES, SWIMS, WATCHES }

    /**
     * [free] pets are for everybody. [storePage] is a pet's page on riverclient.xyz/store, and the
     * ones without either come with River Plus. The server checks what others get to see.
     */
    data class Style(val slot: Int, val id: String, val name: String, val free: Boolean, val water: Water = Water.IGNORES, val storePage: String? = null) {
        val texture = McId.fromNamespaceAndPath("clientcore", "${PetMesh.DIRECTORY}/$id.png")
        val glow = McId.fromNamespaceAndPath("clientcore", "${PetMesh.DIRECTORY}/${id}_glow.png")
        val preview = McId.fromNamespaceAndPath("clientcore", "${PetMesh.DIRECTORY}/$id-preview.png")
        val mesh by lazy { PetMesh.load(id) }
    }

    // Slots are saved in the config, so a number is never used again.
    val styles = listOf(
        Style(1, "petduckling", "Duckling", true, Water.SWIMS),
        Style(2, "petotter", "Otter", false, Water.SWIMS),
        Style(3, "petpanda", "Red Panda", false, Water.WATCHES, "red-panda"),
        Style(4, "petwhelp", "Baby Dragon", false, storePage = "baby-dragon"),
        Style(5, "petkoi", "Koi", false, Water.SWIMS),
        Style(6, "petlantern", "Soul Lantern", false)
    )
    private val byId = styles.associateBy { it.id }
    private val bySlot = styles.associateBy { it.slot }
    /** A store pet to have in a dev run: -Driver.dev.plus only gives what River Plus gives. */
    private val devPet = System.getProperty("river.dev.pet")
        ?.takeIf { FabricLoader.getInstance().isDevelopmentEnvironment }
        ?.let(byId::get)

    fun style(id: String): Style? = byId[id]
    fun owns(style: Style): Boolean =
        style.free || style == devPet || CapeEntitlements.bought(style.id) || (style.storePage == null && RiverPlus.active())

    private fun settings(): CapeModule? = ModuleRegistry.get("cape")

    /** Only the server knows whether a store pet is yours, so it is asked while you have one out. */
    fun refreshEquipped() {
        if (settings()?.petSlot()?.let(bySlot::get)?.storePage != null) CapeEntitlements.refreshBoughtIfStale()
    }

    fun equipped(): Style? = settings()?.petSlot()?.let(bySlot::get)?.takeIf(::owns)

    /** A pet being tried out in the Cosmetics screen: only on your own screen, never saved or sent. */
    var tryOn: Style? = null

    fun shownOnSelf(): Style? = tryOn ?: equipped()

    fun forPlayer(player: Player): Style? = when {
        player == Minecraft.getInstance().player -> shownOnSelf()
        settings()?.othersPets() == false -> null
        else -> EffectRoster.remotePet(player.uuid)?.let(byId::get)
    }

    private val shadowPicture = McId.withDefaultNamespace("textures/misc/shadow.png")
//? if >=1.21.11 {
    val shadow: RenderType = RenderTypes.entityShadow(shadowPicture)
//?} else {
/*    val shadow: RenderType = RenderType.entityShadow(shadowPicture)
*///?}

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
