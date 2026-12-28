package dev.globalphone.mixin;

import dev.globalphone.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// In a selfie the phone is in one hand, so whatever else is in it is not drawn. Only
// your own character on this computer, and only while the selfie camera is up.
@Mixin(LivingEntity.class)
public abstract class SelfieHandMixin {
//? if >=1.21.2 {
   @Inject(method = "getItemHeldByArm", at = @At("HEAD"), cancellable = true)
   private void globalphone$emptyForSelfie(net.minecraft.world.entity.HumanoidArm arm, CallbackInfoReturnable<ItemStack> cir) {
      LivingEntity self = (LivingEntity)(Object)this;
      if (Camera.liveSelfie() && self == Minecraft.getInstance().player && arm == dev.globalphone.client.PhoneHand.arm(self.getMainArm())) {
         cir.setReturnValue(ItemStack.EMPTY);
      }
   }
//?} else {
/*   @Inject(method = "getMainHandItem", at = @At("HEAD"), cancellable = true)
   private void globalphone$emptyForSelfie(CallbackInfoReturnable<ItemStack> cir) {
      if (globalphone$inSelfie(true)) {
         cir.setReturnValue(ItemStack.EMPTY);
      }
   }

   @Inject(method = "getOffhandItem", at = @At("HEAD"), cancellable = true)
   private void globalphone$emptyOtherForSelfie(CallbackInfoReturnable<ItemStack> cir) {
      if (globalphone$inSelfie(false)) {
         cir.setReturnValue(ItemStack.EMPTY);
      }
   }

   private boolean globalphone$inSelfie(boolean mainHand) {
      LivingEntity self = (LivingEntity)(Object)this;
      return Camera.liveSelfie() && self == Minecraft.getInstance().player
         && (dev.globalphone.client.PhoneHand.arm(self.getMainArm()) == self.getMainArm()) == mainHand;
   }
*///?}
}
