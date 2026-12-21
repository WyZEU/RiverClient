package dev.globalphone.mixin;

import dev.globalphone.client.PhoneHand;
import dev.globalphone.client.Selfie;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
//? if >=26.2 {
/**///?} else {
import net.minecraft.client.renderer.RenderBuffers;
//? if >=1.21.9 {
import net.minecraft.client.renderer.SubmitNodeStorage;
//?}
//?}
//? if >=1.21.9 {
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
//?}
//? if >=1.21.6 {
import net.minecraft.client.renderer.fog.FogRenderer;
//?}
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the held phone's picture, and the selfie, before each frame. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
//? if >=26.2 {
/*   @Shadow
   @Final
   private FogRenderer fogRenderer;
   @Shadow
   @Final
   private FeatureRenderDispatcher featureRenderDispatcher;

   @Inject(method = "render", at = @At("HEAD"))
   private void globalphone$drawHeldPhone(DeltaTracker delta, boolean tick, CallbackInfo ci) {
      PhoneHand.prepare(this.fogRenderer.getBuffer(FogRenderer.FogMode.NONE), this.featureRenderDispatcher);
      Selfie.prepare(this.fogRenderer.getBuffer(FogRenderer.FogMode.NONE), this.featureRenderDispatcher);
   }
*///?} elif >=1.21.9 {
   @Shadow
   @Final
   private FogRenderer fogRenderer;
   @Shadow
   @Final
   private SubmitNodeStorage submitNodeStorage;
   @Shadow
   @Final
   private FeatureRenderDispatcher featureRenderDispatcher;
   @Shadow
   @Final
   private RenderBuffers renderBuffers;

   @Inject(method = "render", at = @At("HEAD"))
   private void globalphone$drawHeldPhone(DeltaTracker delta, boolean tick, CallbackInfo ci) {
      PhoneHand.prepare(this.fogRenderer.getBuffer(FogRenderer.FogMode.NONE), this.renderBuffers.bufferSource(),
         this.submitNodeStorage, this.featureRenderDispatcher);
      Selfie.prepare(this.fogRenderer.getBuffer(FogRenderer.FogMode.NONE), this.renderBuffers.bufferSource(),
         this.submitNodeStorage, this.featureRenderDispatcher);
   }
//?} elif >=1.21.6 {
/*   @Shadow
   @Final
   private FogRenderer fogRenderer;
   @Shadow
   @Final
   private RenderBuffers renderBuffers;
//? if <1.21.8 {
/^   @Shadow
   @Final
   private net.minecraft.client.gui.render.GuiRenderer guiRenderer;
^///?}

   @Inject(method = "render", at = @At("HEAD"))
   private void globalphone$drawHeldPhone(DeltaTracker delta, boolean tick, CallbackInfo ci) {
//? if <1.21.8 {
/^      PhoneHand.borrow(this.guiRenderer);
^///?}
      PhoneHand.prepare(this.fogRenderer.getBuffer(FogRenderer.FogMode.NONE), this.renderBuffers.bufferSource());
      Selfie.prepare(this.fogRenderer.getBuffer(FogRenderer.FogMode.NONE), this.renderBuffers.bufferSource());
   }
*///?} else {
/*   @Shadow
   @Final
   private RenderBuffers renderBuffers;

   @Inject(method = "render", at = @At("HEAD"))
   private void globalphone$drawHeldPhone(DeltaTracker delta, boolean tick, CallbackInfo ci) {
      PhoneHand.prepare(this.renderBuffers.bufferSource());
      Selfie.prepare(this.renderBuffers.bufferSource());
   }
*///?}
}
