package dev.globalphone.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.globalphone.client.PhoneHand;
import net.minecraft.client.player.AbstractClientPlayer;
//? if >=26.3 {
/*import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
*///?} else {
import net.minecraft.client.renderer.ItemInHandRenderer;
//?}
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows the arm holding the phone in place of whatever the main hand has. */
//? if >=26.3 {
/*@Mixin(FirstPersonHandsAndItemsRenderer.class)
*///?} else {
@Mixin(ItemInHandRenderer.class)
//?}
public abstract class ItemInHandRendererMixin {
//? if >=26.2 {
/*   @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
*///?} else {
   @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
//?}
//? if >=26.3 {
/*   private void globalphone$holdPhone(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState handsState, float partialTick, float pitch, InteractionHand hand,
*///?} else {
   private void globalphone$holdPhone(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand,
//?}
      float swing, ItemStack stack, float equip, PoseStack pose, SubmitNodeCollector nodes, int light, CallbackInfo ci) {
      if (hand == InteractionHand.MAIN_HAND && PhoneHand.showing()) {
//? if >=26.3 {
/*         HumanoidArm arm = net.minecraft.client.Minecraft.getInstance().player.getMainArm();
*///?} else {
         HumanoidArm arm = player.getMainArm();
//?}
         PhoneHand.draw(pose, nodes, light, arm == HumanoidArm.RIGHT ? 1 : -1, equip, swing);
         ci.cancel();
      }
   }
}
