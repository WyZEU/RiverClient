package dev.wyz.river.legacy

import com.mojang.blaze3d.platform.GlStateManager
import dev.wyz.river.core.DevShot
import dev.wyz.river.core.River
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint
import net.minecraft.client.MinecraftClient
import org.lwjgl.opengl.Display

/**
 * River Client on Minecraft 1.8.9 (Legacy Fabric). Classes rather than objects: there is no
 * fabric-language-kotlin on 1.8.9, so the loader builds entrypoints with a plain constructor.
 */
class RiverLegacy : ClientModInitializer {
    override fun onInitializeClient() = River.init(LegacyPlatform)
}

/*
  Development screenshot runs: LWJGL 2 cannot create a hidden window, so it is placed far
  outside every monitor, which has to happen before the game creates it. Does nothing in a
  normal game.
*/
class RiverPreLaunch : PreLaunchEntrypoint {
    override fun onPreLaunch() {
        if (System.getProperty("river.devshot") != null) Display.setLocation(-32000, -32000)
    }
}

/** Called by the mixins. */
object Hooks {
    @JvmStatic
    fun tick() {
        River.tick()
        DevShot.tick(LegacyHarness)
    }

    @JvmStatic
    fun hud() {
        if (MinecraftClient.getInstance().player == null) return
        GlStateManager.color(1f, 1f, 1f, 1f)
        River.hud(LegacyDraw)
    }

    @JvmStatic
    fun fov(value: Float): Float = River.zoom(value)
}
