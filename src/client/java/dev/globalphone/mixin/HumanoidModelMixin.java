package dev.globalphone.mixin;

//? if >=1.21.2 {
import dev.globalphone.client.PhoneHand;
import dev.globalphone.client.Selfie;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Raises your character's arm when it holds the phone, or holds it out for a selfie.
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
   @Shadow
   @Final
   public ModelPart rightArm;
   @Shadow
   @Final
   public ModelPart leftArm;

   @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
   private void globalphone$holdUpPhone(HumanoidRenderState state, CallbackInfo ci) {
      boolean selfie = Selfie.drawing();
      if (!(state instanceof AvatarRenderState) || !selfie && !PhoneHand.heldBy(state)) {
         return;
      }

      boolean right = state.mainArm == HumanoidArm.RIGHT;
      ModelPart arm = right ? this.rightArm : this.leftArm;
      float side = right ? 1.0F : -1.0F;
      if (selfie) {
         // Out and up towards the corner of the picture, where the camera would be.
         arm.xRot = -1.95F;
         arm.yRot = side * 0.75F;
         arm.zRot = 0.0F;
      } else {
         arm.xRot = PhoneHand.HOLD_PITCH;
         // In front of where you look, not of where your body happens to point.
         arm.yRot = side * -0.3F + Mth.clamp(state.yRot * Mth.DEG_TO_RAD, -1.0F, 1.0F);
         arm.zRot = 0.0F;
      }
   }
}
//?} else {
/*import dev.globalphone.client.PhoneHand;
import dev.globalphone.client.Selfie;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Raises your character's arm when it holds the phone, or holds it out for a selfie.
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
   @Shadow
   @Final
   public ModelPart rightArm;
   @Shadow
   @Final
   public ModelPart leftArm;

   @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
   private void globalphone$holdUpPhone(LivingEntity entity, float limbSwing, float limbSwingAmount, float age,
      float headYaw, float headPitch, CallbackInfo ci) {
      boolean selfie = Selfie.drawing();
      if (!(entity instanceof net.minecraft.client.player.AbstractClientPlayer) || !selfie && !PhoneHand.heldBy(entity)) {
         return;
      }

      boolean right = entity.getMainArm() == HumanoidArm.RIGHT;
      ModelPart arm = right ? this.rightArm : this.leftArm;
      float side = right ? 1.0F : -1.0F;
      if (selfie) {
         // Out and up towards the corner of the picture, where the camera would be.
         arm.xRot = -1.95F;
         arm.yRot = side * 0.75F;
         arm.zRot = 0.0F;
      } else {
         arm.xRot = PhoneHand.HOLD_PITCH;
         // In front of where you look, not of where your body happens to point.
         arm.yRot = side * -0.3F + Mth.clamp(headYaw * Mth.DEG_TO_RAD, -1.0F, 1.0F);
         arm.zRot = 0.0F;
      }
   }
}
*///?}
