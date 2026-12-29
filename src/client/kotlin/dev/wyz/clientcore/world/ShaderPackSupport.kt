package dev.wyz.clientcore.world

//? if >=1.21.5 {
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.renderer.RenderPipelines
//?}

/**
 * Iris only draws the kinds of shape it has a shader program for, and the plain coloured quads
 * behind the aurora and the waypoint beams are not among them: with a shader pack on, both were
 * invisible. This has Iris draw them the way it draws lightning, which is the same vertex format,
 * unlit and smoothly shaded.
 *
 * By reflection, since River does not depend on Iris. Before 1.21.5 there are no pipelines to
 * assign.
 */
object ShaderPackSupport {
    fun initialize() {
//? if >=1.21.5 {
        if (!FabricLoader.getInstance().isModLoaded("iris")) return
//? if >=26.4 {
/*        val lightning = RenderPipelines.additiveVisualEffect(
            RenderPipelines.AdditiveVisualEffectParameters(com.mojang.renderpearl.api.pipeline.PrimitiveTopology.QUADS, null))
        val quads = RenderPipelines.debugPrimitive(
            RenderPipelines.DebugPrimitiveParameters(net.minecraft.client.renderer.pipeline.variant.DebugPrimitiveRenderPipelineVariant.QUADS, null))
*///?} else {
        val lightning = RenderPipelines.LIGHTNING
        val quads = RenderPipelines.DEBUG_QUADS
//?}
        // Found by name: the class of a pipeline moved between versions.
        Class.forName("net.irisshaders.iris.pipeline.IrisPipelines").methods.first { it.name == "copyPipeline" }
            .invoke(null, lightning, quads)
//?}
    }
}
