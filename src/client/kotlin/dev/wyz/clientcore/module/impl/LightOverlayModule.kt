package dev.wyz.clientcore.module.impl

import dev.wyz.clientcore.module.Module
import dev.wyz.clientcore.module.ModuleCategory
import dev.wyz.clientcore.module.ModuleEditorProfile
import dev.wyz.clientcore.module.settings.BoolSetting
import dev.wyz.clientcore.module.settings.IntSetting
import dev.wyz.clientcore.module.settings.SectionSetting
import dev.wyz.clientcore.module.settings.Setting
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
//? if >=26.2 {
/*import net.minecraft.world.entity.EntityTypes as Mobs
*///?} else {
import net.minecraft.world.entity.EntityType as Mobs
//?}
import net.minecraft.world.level.LightLayer

/**
 * A cross on every nearby block where hostile mobs can spawn: red for any time of day,
 * yellow for spots the sky lights, which are only dark at night.
 */
class LightOverlayModule : Module("light_overlay", "Light Overlay", "Mark blocks where mobs can spawn", ModuleCategory.VISUAL, "item:minecraft:torch", 0, 0, false) {
    override val editorProfile: ModuleEditorProfile = ModuleEditorProfile.MINIMAL
    override fun acceptsDraggablePosition(): Boolean = false
    override fun showPositionControlsInEditor(): Boolean = false

    class Spot(val x: Int, val y: Int, val z: Int, val nightOnly: Boolean)

    var spots: List<Spot> = emptyList()
        private set
    private var wait = 0

    override fun addModuleSettings(list: MutableList<Setting>) {
        list.add(SectionSetting("Light Overlay"))
        list.add(IntSetting("Range", 4, 16, { scalar("range", 8) }, { setScalar("range", it) }))
        list.add(BoolSetting("Show night-only spots", { flag("night", true) }, { setFlag("night", it) }))
    }

    /** Rescans twice a second; drawing reads the cached list every frame. */
    override fun tick(client: Minecraft) {
        if (--wait > 0) return
        wait = 10
        val level = client.level
        val player = client.player
        if (!active || level == null || player == null) {
            spots = emptyList()
            return
        }
        val range = scalar("range", 8)
        val night = flag("night", true)
        // The most block light a mob spawns in: none in the Overworld and the End, 7 in the Nether.
        val maxBlockLight = minOf(level.dimensionType().monsterSpawnBlockLightLimit(), 7)
        val centre = player.blockPosition()
        val pos = BlockPos.MutableBlockPos()
        val found = ArrayList<Spot>()
        for (dx in -range..range) for (dz in -range..range) for (dy in -4..3) {
            pos.set(centre.x + dx, centre.y + dy, centre.z + dz)
            val here = level.getBlockState(pos)
            if (!here.getCollisionShape(level, pos).isEmpty || !here.fluidState.isEmpty) continue
            if (level.getBrightness(LightLayer.BLOCK, pos) > maxBlockLight) continue
            val below = pos.below()
            // Vanilla's own rule, so glass, leaves and ice are left unmarked.
            if (!level.getBlockState(below).isValidSpawn(level, below, Mobs.ZOMBIE)) continue
            val above = pos.above()
            if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty) continue
            val sky = level.getBrightness(LightLayer.SKY, pos) > 7
            if (sky && !night) continue
            found.add(Spot(pos.x, pos.y, pos.z, sky))
        }
        spots = found
    }
}
