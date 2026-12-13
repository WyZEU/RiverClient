package dev.globalphone.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.globalphone.client.PhoneHand;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shows the arm holding the phone in place of whatever the main hand has. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
   @Shadow
   protected abstract void renderPlayerArm(PoseStack pose, SubmitNodeCollector nodes, int light, float equip, float swing,
      HumanoidArm arm);

   @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
   private void globalphone$holdPhone(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand,
      float swing, ItemStack stack, float equip, PoseStack pose, SubmitNodeCollector nodes, int light, CallbackInfo ci) {
      if (hand == InteractionHand.MAIN_HAND && PhoneHand.showing()) {
         HumanoidArm arm = player.getMainArm();
         pose.pushPose();
         this.renderPlayerArm(pose, nodes, light, equip, swing, arm);
         pose.popPose();
         PhoneHand.draw(pose, nodes, light, arm == HumanoidArm.RIGHT ? 1 : -1, equip, swing);
         ci.cancel();
      }
   }
}
