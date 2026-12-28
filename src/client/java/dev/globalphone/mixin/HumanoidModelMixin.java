package dev.globalphone.mixin;

//? if >=1.21.2 {
import dev.globalphone.client.Camera;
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
   @Shadow
   @Final
   public ModelPart head;

   @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
   private void globalphone$holdUpPhone(HumanoidRenderState state, CallbackInfo ci) {
      if (!(state instanceof AvatarRenderState avatar)) {
         return;
      }

      boolean selfie = Selfie.drawing();
      // Your own character while the camera app is up, drawn in the real world.
      boolean filming = !selfie && PhoneHand.own(avatar) && Camera.live();
      if (!selfie && !filming && !PhoneHand.heldBy(state)) {
         return;
      }

      boolean right = PhoneHand.armOf(avatar) == HumanoidArm.RIGHT;
      ModelPart arm = right ? this.rightArm : this.leftArm;
      float side = right ? 1.0F : -1.0F;
      if (filming && Camera.liveSelfie()) {
         // Held out to the side and a little up, the phone being where the camera is.
         arm.xRot = -1.95F - Camera.tilt(state.xRot);
         arm.yRot = side * 0.75F;
         arm.zRot = 0.0F;
         // Looking into the lens, head a little tilted.
         this.head.yRot = side * 0.6F;
         this.head.xRot = -0.14F - Camera.tilt(state.xRot) * 0.6F;
         this.head.zRot = side * 0.09F;
      } else if (filming) {
         // Up in front of the face, to take a picture of what is ahead.
         arm.xRot = -1.5F + Camera.tilt(state.xRot);
         arm.yRot = side * -0.3F;
         arm.zRot = 0.0F;
      } else if (selfie) {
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
/*import dev.globalphone.client.Camera;
import dev.globalphone.client.PhoneHand;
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
   @Shadow
   @Final
   public ModelPart head;
   @Shadow
   @Final
   public ModelPart hat;

   @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
   private void globalphone$holdUpPhone(LivingEntity entity, float limbSwing, float limbSwingAmount, float age,
      float headYaw, float headPitch, CallbackInfo ci) {
      if (!(entity instanceof net.minecraft.client.player.AbstractClientPlayer player)) {
         return;
      }

      boolean selfie = Selfie.drawing();
      // Your own character while the camera app is up, drawn in the real world.
      boolean filming = !selfie && PhoneHand.own(player) && Camera.live();
      if (!selfie && !filming && !PhoneHand.heldBy(entity)) {
         return;
      }

      boolean right = PhoneHand.armOf(player) == HumanoidArm.RIGHT;
      ModelPart arm = right ? this.rightArm : this.leftArm;
      float side = right ? 1.0F : -1.0F;
      if (filming && Camera.liveSelfie()) {
         // Held out to the side and a little up, the phone being where the camera is.
         arm.xRot = -1.95F - Camera.tilt(entity.getXRot());
         arm.yRot = side * 0.75F;
         arm.zRot = 0.0F;
         // Looking into the lens, head a little tilted.
         this.head.yRot = side * 0.6F;
         this.head.xRot = -0.14F - Camera.tilt(entity.getXRot()) * 0.6F;
         this.head.zRot = side * 0.09F;
         this.hat.copyFrom(this.head);
      } else if (filming) {
         // Up in front of the face, to take a picture of what is ahead.
         arm.xRot = -1.5F + Camera.tilt(entity.getXRot());
         arm.yRot = side * -0.3F;
         arm.zRot = 0.0F;
      } else if (selfie) {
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
