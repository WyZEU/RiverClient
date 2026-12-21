package dev.globalphone.mixin;

//? if >=1.21.6 {
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.globalphone.client.PhoneHand;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets the held phone's picture go off screen instead of onto the game's frame. */
@Mixin(GuiRenderer.class)
public class GuiRendererMixin
//? if <1.21.8 {
/*      implements dev.globalphone.client.BorrowedGui
*///?}
{
//? if <1.21.8 {
/*   @org.spongepowered.asm.mixin.Shadow
   @org.spongepowered.asm.mixin.Final
   @org.spongepowered.asm.mixin.Mutable
   net.minecraft.client.gui.render.state.GuiRenderState renderState;

   @Override
   public net.minecraft.client.gui.render.state.GuiRenderState globalphone$swapState(net.minecraft.client.gui.render.state.GuiRenderState state) {
      net.minecraft.client.gui.render.state.GuiRenderState usual = this.renderState;
      this.renderState = state;
      return usual;
   }

*///?}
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
//?} else {
/*
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.globalphone.client.PhoneHand;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// Lets the held phone's picture go off screen: before 1.21.6 everything asks the game for its target.
@Mixin(Minecraft.class)
public class GuiRendererMixin {
   @ModifyReturnValue(method = "getMainRenderTarget", at = @At("RETURN"))
   private RenderTarget globalphone$phonePicture(RenderTarget usual) {
      return PhoneHand.target(usual);
   }
}
*///?}
