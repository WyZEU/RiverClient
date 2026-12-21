package dev.wyz.clientcore.world

//? if >=1.21.6 {
import com.mojang.blaze3d.resource.CrossFrameResourcePool
import dev.wyz.clientcore.compat.McId
import dev.wyz.clientcore.module.ModuleRegistry
import dev.wyz.clientcore.module.impl.MotionBlurModule
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.LevelTargetBundle
//?}

/**
 * Runs the post effect `clientcore:motion_blur_<strength>` over the finished world, before the
 * GUI, so the HUD stays sharp. The effect keeps the last blended frame in a target of its own.
 */
object MotionBlur {
//? if >=1.21.6 {
    private val pool = CrossFrameResourcePool(3)
    private var failed = false

    /** From GlassCaptureMixin. */
    @JvmStatic
    fun apply() {
        if (failed) return
        val module = ModuleRegistry.get<MotionBlurModule>("motion_blur") ?: return
        val client = Minecraft.getInstance()
        if (!module.active || client.level == null) return
        runCatching {
            val id = McId.fromNamespaceAndPath("clientcore", "motion_blur_${module.strength()}")
            val effect = client.shaderManager.getPostChain(id, LevelTargetBundle.MAIN_TARGETS)
            if (effect == null) {
                failed = true
                org.slf4j.LoggerFactory.getLogger("River").warn("Motion blur effect {} did not load", id)
                return
            }
//? if >=26.2 {
/*            effect.process(client.gameRenderer.mainRenderTarget(), pool)
*///?} else {
            effect.process(client.mainRenderTarget, pool)
//?}
            pool.endFrame()
        }.onFailure {
            failed = true
            org.slf4j.LoggerFactory.getLogger("River").warn("Motion blur stopped", it)
        }
    }
//?} else {
/*    @JvmStatic
    fun apply() = Unit
*///?}
}
