package dev.globalphone.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.globalphone.client.PhoneHand;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets the held phone's picture go off screen instead of onto the game's frame. */
@Mixin(GuiRenderer.class)
public class GuiRendererMixin {
   @ModifyExpressionValue(method = "draw", at = @At(value = "INVOKE",
//? if >=26.2 {
/*      target = "Lnet/minecraft/client/renderer/GameRenderer;mainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;"))
*///?} else {
      target = "Lnet/minecraft/client/Minecraft;getMainRenderTarget()Lcom/mojang/blaze3d/pipeline/RenderTarget;"))
//?}
   private RenderTarget globalphone$phonePicture(RenderTarget usual) {
      return PhoneHand.target(usual);
   }
}
