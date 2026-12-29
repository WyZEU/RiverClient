package dev.wyz.clientcore.world

import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.LightOverlayModule
import dev.wyz.clientcore.module.impl.TntCountdownModule
import net.minecraft.client.Minecraft
import net.minecraft.world.entity.item.PrimedTnt
import net.minecraft.world.phys.Vec3

/** The other in-world overlays, drawn inside the waypoint renderer's two passes. */
object WorldExtras {
    private const val HALF = 0.025f

    fun interface Label {
        fun draw(x: Double, y: Double, z: Double, text: String, color: Int)
    }

    private fun light() = ModuleRegistry.get<LightOverlayModule>("light_overlay")?.takeIf { it.active }
    private fun tnt() = ModuleRegistry.get<TntCountdownModule>("tnt_countdown")?.takeIf { it.active }

    fun active(): Boolean = light() != null || tnt() != null

    fun quads(pose: PoseStack.Pose, out: VertexConsumer, camera: Vec3) {
        val spots = light()?.spots ?: return
        for (spot in spots) {
            val x = (spot.x - camera.x).toFloat()
            val y = (spot.y + 0.01 - camera.y).toFloat()
            val z = (spot.z - camera.z).toFloat()
            val green = if (spot.nightOnly) 0xD0 else 0x40
            fun vertex(vx: Float, vz: Float) {
                out.addVertex(pose, x + vx, y, z + vz).setColor(0xFF, green, 0x40, 0xC0)
            }
            // One thin strip along each diagonal of the block's top face.
            vertex(0.2f - HALF, 0.2f + HALF); vertex(0.8f - HALF, 0.8f + HALF)
            vertex(0.8f + HALF, 0.8f - HALF); vertex(0.2f + HALF, 0.2f - HALF)
            vertex(0.2f - HALF, 0.8f - HALF); vertex(0.2f + HALF, 0.8f + HALF)
            vertex(0.8f + HALF, 0.2f + HALF); vertex(0.8f - HALF, 0.2f - HALF)
        }
    }

    fun labels(client: Minecraft, camera: Vec3, label: Label) {
        tnt() ?: return
        val level = client.level ?: return
        for (entity in level.entitiesForRendering()) {
            if (entity !is PrimedTnt || entity.distanceToSqr(camera) > 64.0 * 64.0) continue
            val seconds = entity.fuse / 20f
            val color = if (seconds <= 1f) 0xFFFF5555.toInt() else 0xFFFFFFFF.toInt()
            label.draw(entity.x, entity.y + 1.4, entity.z, "%.1fs".format(java.util.Locale.ROOT, seconds), color)
        }
    }
}
