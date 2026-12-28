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

/** Shows the arm holding the phone in place of whatever that hand has. */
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
      // With the camera app up you are looking through the phone, not at your own hand.
      if (dev.globalphone.client.Camera.live()) {
         ci.cancel();
      } else if (PhoneHand.showing()) {
//? if >=26.3 {
/*         HumanoidArm main = net.minecraft.client.Minecraft.getInstance().player.getMainArm();
*///?} else {
         HumanoidArm main = player.getMainArm();
//?}
         HumanoidArm arm = PhoneHand.arm(main);
         if (hand != (arm == main ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND)) {
            return;
         }

         PhoneHand.draw(pose, nodes, light, arm == HumanoidArm.RIGHT ? 1 : -1, equip, swing);
         ci.cancel();
      }
   }
}
