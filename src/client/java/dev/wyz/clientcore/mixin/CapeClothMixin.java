package dev.wyz.clientcore.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.wyz.clientcore.cosmetic.ClothCape;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >=1.21.10 {
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
//?} else {
/*import net.minecraft.client.renderer.MultiBufferSource;
*///?}
//? if >=1.21.11 {
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//?} else {
/*import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.RenderType;
*///?}
//? if >=1.21.2 {
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Shadow;
//?} else {
/*import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.Items;
*///?}
//? if >=1.21.4 {
import net.minecraft.client.resources.model.EquipmentClientInfo;
//?} elif >=1.21.2 {
/*import net.minecraft.world.item.equipment.EquipmentModel;
*///?}
//? if <1.21.10 && >=1.21.2 {
/*import net.minecraft.client.renderer.entity.state.PlayerRenderState;
*///?}

/**
 * Cloth capes (River Plus): for a Plus player, the cape is drawn as the simulated sheet from
 * ClothCape instead of vanilla's rigid plate. Same texture, same anchor on the back, same
 * elytra and chestplate rules as vanilla; everyone else keeps the vanilla cape.
 *
 * Only how a layer is handed its player and its output changes between versions.
 */
@Mixin(CapeLayer.class)
public abstract class CapeClothMixin {
//? if >=1.21.4 {
    @Shadow
    private boolean hasLayer(ItemStack stack, EquipmentClientInfo.LayerType type) {
        throw new AssertionError();
    }
//?} elif >=1.21.2 {
/*    @Shadow
    private boolean hasLayer(ItemStack stack, EquipmentModel.LayerType type) {
        throw new AssertionError();
    }
*///?}

//? if >=1.21.10 {
    @Inject(
        method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void clientcore$cloth(PoseStack pose, SubmitNodeCollector output, int light, AvatarRenderState state, float limbSwing, float limbSwingAmount, CallbackInfo ci) {
        if (state.isInvisible || !state.showCape || state.skin.cape() == null) return;
        if (hasLayer(state.chestEquipment, EquipmentClientInfo.LayerType.WINGS)) return;
        if (!ClothCape.isCloth(state.id)) return;
        ci.cancel();

        ClothCape.Sheet sheet = ClothCape.update(state.id, state.x, state.y, state.z, state.bodyRot, state.isCrouching, light);
        pose.pushPose();
        clientcore$toBack(pose, hasLayer(state.chestEquipment, EquipmentClientInfo.LayerType.HUMANOID));
//? if >=26.1 {
/*        output.submitCustomGeometry(pose, RenderTypes.entityCutout(state.skin.cape().texturePath()), (entry, vertices) -> sheet.draw(entry, vertices, light));
*///?} elif >=1.21.11 {
        output.submitCustomGeometry(pose, RenderTypes.entityCutoutNoCull(state.skin.cape().texturePath()), (entry, vertices) -> sheet.draw(entry, vertices, light));
//?} else {
/*        output.submitCustomGeometry(pose, RenderType.entityCutoutNoCull(state.skin.cape().texturePath()), (entry, vertices) -> sheet.draw(entry, vertices, light));
*///?}
        pose.popPose();
    }
//?} elif >=1.21.2 {
/*    @Inject(
        method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/renderer/entity/state/PlayerRenderState;FF)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void clientcore$cloth(PoseStack pose, MultiBufferSource output, int light, PlayerRenderState state, float limbSwing, float limbSwingAmount, CallbackInfo ci) {
        if (state.isInvisible || !state.showCape || state.skin.capeTexture() == null) return;
//? if >=1.21.4 {
        boolean wings = hasLayer(state.chestEquipment, EquipmentClientInfo.LayerType.WINGS);
        boolean armour = hasLayer(state.chestEquipment, EquipmentClientInfo.LayerType.HUMANOID);
//?} else {
        boolean wings = hasLayer(state.chestItem, EquipmentModel.LayerType.WINGS);
        boolean armour = hasLayer(state.chestItem, EquipmentModel.LayerType.HUMANOID);
//?}
        if (wings || !ClothCape.isCloth(state.id)) return;
        ci.cancel();

        ClothCape.Sheet sheet = ClothCape.update(state.id, state.x, state.y, state.z, state.bodyRot, state.isCrouching, light);
        pose.pushPose();
        clientcore$toBack(pose, armour);
        sheet.draw(pose.last(), output.getBuffer(RenderType.entityCutoutNoCull(state.skin.capeTexture())), light);
        pose.popPose();
    }
*///?} else {
/*    @Inject(
        method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void clientcore$cloth(PoseStack pose, MultiBufferSource output, int light, AbstractClientPlayer player,
                                  float limbSwing, float limbSwingAmount, float partialTick, float age, float yaw, float pitch, CallbackInfo ci) {
        if (player.isInvisible() || !player.isModelPartShown(PlayerModelPart.CAPE) || player.getSkin().capeTexture() == null) return;
        var chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.is(Items.ELYTRA) || !ClothCape.isCloth(player.getId())) return;
        ci.cancel();

        ClothCape.Sheet sheet = ClothCape.update(player.getId(),
            Mth.lerp(partialTick, player.xo, player.getX()), Mth.lerp(partialTick, player.yo, player.getY()), Mth.lerp(partialTick, player.zo, player.getZ()),
            Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot), player.isCrouching(), light);
        pose.pushPose();
        clientcore$toBack(pose, !chest.isEmpty());
        sheet.draw(pose.last(), output.getBuffer(RenderType.entityCutoutNoCull(player.getSkin().capeTexture())), light);
        pose.popPose();
    }
*///?}

    /** Vanilla's place for a cape: on the body, pushed out a little over a chestplate. */
    @org.spongepowered.asm.mixin.Unique
    private void clientcore$toBack(PoseStack pose, boolean armour) {
        if (armour) pose.translate(0.0F, -0.053125F, 0.06875F);
        ((PlayerModel) ((RenderLayer<?, ?>) (Object) this).getParentModel()).body.translateAndRotate(pose);
    }
}
