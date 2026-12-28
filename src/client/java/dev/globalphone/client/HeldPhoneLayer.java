package dev.globalphone.client;

//? if >=1.21.2 {
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;

// The phone in your character's hand, as seen from outside.
@Environment(EnvType.CLIENT)
public final class HeldPhoneLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
   public HeldPhoneLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
      super(parent);
   }

   @Override
   public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, AvatarRenderState state, float yRot, float xRot) {
      // In a selfie the phone is the camera, so it is not in the picture.
      if (Selfie.drawing() || PhoneHand.own(state) && Camera.liveSelfie() || !PhoneHand.heldBy(state)) {
         return;
      }

      HumanoidArm arm = PhoneHand.armOf(state);
      int side = arm == HumanoidArm.RIGHT ? 1 : -1;
      pose.pushPose();
      this.getParentModel().translateToHand(state, arm, pose);
      pose.translate(side * -0.0625F, 0.62F, 0.0F);
      // Upright again after the raised arm, then y up with the screen towards the face.
      pose.mulPose(Axis.XP.rotation(-PhoneHand.HOLD_PITCH));
      pose.translate(0.0F, -0.13F, -0.07F);
      pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
      if (PhoneHand.own(state)) {
         PhoneHand.drawSmall(pose, nodes, light);
      } else {
         PhoneHand.drawOther(pose, nodes, light);
      }
      pose.popPose();
   }
}
//?} else {
/*import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.HumanoidArm;

// The phone in your character's hand, as seen from outside.
@Environment(EnvType.CLIENT)
public final class HeldPhoneLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
   public HeldPhoneLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
      super(parent);
   }

   @Override
   public void render(PoseStack pose, MultiBufferSource nodes, int light, AbstractClientPlayer player, float limbSwing,
      float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
      // In a selfie the phone is the camera, so it is not in the picture.
      if (Selfie.drawing() || PhoneHand.own(player) && Camera.liveSelfie() || !PhoneHand.heldBy(player)) {
         return;
      }

      HumanoidArm arm = PhoneHand.armOf(player);
      int side = arm == HumanoidArm.RIGHT ? 1 : -1;
      pose.pushPose();
      this.getParentModel().translateToHand(arm, pose);
      pose.translate(side * -0.0625F, 0.62F, 0.0F);
      // Upright again after the raised arm, then y up with the screen towards the face.
      pose.mulPose(Axis.XP.rotation(-PhoneHand.HOLD_PITCH));
      pose.translate(0.0F, -0.13F, -0.07F);
      pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
      if (PhoneHand.own(player)) {
         PhoneHand.drawSmall(pose, nodes, light);
      } else {
         PhoneHand.drawOther(pose, nodes, light);
      }
      pose.popPose();
   }
}
*///?}
