package dev.wyz.clientcore.compat

//? if >=26.4 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

/**
 * 26.4 takes the mouse and frame time out of the screen drawing methods and keeps them on the
 * graphics object. River's screens keep the older four-argument form; this hands it to them.
 * The build script puts it under every River screen on this version.
 */
abstract class RiverBaseScreen(title: Component) : Screen(title) {
    final override fun extractRenderState(graphics: GuiGraphicsExtractor) =
        extractRenderState(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks())

    open fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) =
        super.extractRenderState(graphics)

    final override fun extractBackground(graphics: GuiGraphicsExtractor) =
        extractBackground(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks())

    open fun extractBackground(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, partialTick: Float) =
        super.extractBackground(graphics)

    @Suppress("UNUSED_PARAMETER")
    fun extractPanorama(graphics: GuiGraphicsExtractor, partialTick: Float) = extractPanorama(graphics)
}
*///?}
