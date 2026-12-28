package dev.wyz.river.v116

import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.PoseStack
import dev.wyz.river.core.DevShot
import dev.wyz.river.core.River
import net.fabricmc.api.ClientModInitializer
import net.minecraft.client.Minecraft

/** River Client on Minecraft 1.16.x. */
class River116 : ClientModInitializer {
    override fun onInitializeClient() = River.init(Platform116)
}

/** Called by the mixins. */
object Hooks {
    @JvmStatic
    fun tick() {
        River.tick()
        DevShot.tick(Harness116)
    }

    @JvmStatic
    fun hud(pose: PoseStack) {
        val mc = Minecraft.getInstance()
        if (mc.player == null) return
        // The vanilla HUD leaves blending in whatever state its last element needed.
        RenderSystem.enableBlend()
        RenderSystem.defaultBlendFunc()
        RenderSystem.color4f(1f, 1f, 1f, 1f)
        River.hud(Draw116(pose))
    }

    @JvmStatic
    fun fov(value: Double): Double = River.zoom(value.toFloat()).toDouble()
}
