package dev.wyz.clientcore.cosmetic;

import com.mojang.blaze3d.vertex.PoseStack;
//? if >=26.1 {
/*import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
*///?} else {
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
//?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
//? if >=1.21.11 {
import net.minecraft.client.model.player.PlayerModel;
//?} else {
/*import net.minecraft.client.model.PlayerModel;
*///?}
//? if >=1.21.10 {
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
//?} elif >=1.21.2 {
/*import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
*///?} else {
/*import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
*///?}

//? if >=1.21.10 {
public final class WingRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
//?} elif >=1.21.2 {
/*public final class WingRenderLayer extends RenderLayer<PlayerRenderState, PlayerModel> {
*///?} else {
/*public final class WingRenderLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
*///?}
    @SuppressWarnings({"rawtypes", "unchecked"})
    private WingRenderLayer(RenderLayerParent parent) { super(parent); }

    public static void register() {
//? if >=26.1 {
/*        LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
*///?} else {
        LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
//?}
//? if >=1.21.10 {
            if (renderer instanceof AvatarRenderer) helper.register(new WingRenderLayer(renderer));
//?} else {
/*            if (renderer instanceof PlayerRenderer) helper.register(new WingRenderLayer(renderer));
*///?}
        });
    }

    @Override
//? if >=1.21.10 {
    public void submit(PoseStack pose, SubmitNodeCollector output, int light, AvatarRenderState state, float yaw, float pitch) {
//?} elif >=1.21.2 {
/*    public void render(PoseStack pose, MultiBufferSource output, int light, PlayerRenderState state, float yaw, float pitch) {
*///?} else {
/*    public void render(PoseStack pose, MultiBufferSource output, int light, AbstractClientPlayer state,
                       float walk, float amount, float partialTick, float age, float yaw, float pitch) {
*///?}
//? if >=1.21.2 {
        if (state.isInvisible) return;
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(state.id) instanceof Player player)) return;
//?} else {
/*        if (state.isInvisible()) return;
        Player player = state;
*///?}
//? if >=1.21.4 {
        var chest = state.chestEquipment;
//?} elif >=1.21.2 {
/*        var chest = state.chestItem;
*///?} else {
/*        var chest = player.getItemBySlot(EquipmentSlot.CHEST);
*///?}
        // A worn elytra always shows. Servers also make their own from other items.
//? if >=1.21.2 {
        boolean elytra = chest.is(Items.ELYTRA) || chest.has(net.minecraft.core.component.DataComponents.GLIDER);
//?} else {
/*        boolean elytra = chest.is(Items.ELYTRA);
*///?}
        if (player.isSpectator() || elytra) return;
        var style = WingCosmetics.forPlayer(player);
        if (style == null) return;
        var mesh = style.getMesh();
        float[] points = WingCosmetics.pose(player, mesh);
        float pulse = WingCosmetics.pulse();

        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        if (!chest.isEmpty()) pose.translate(0, 0, 0.075F);
//? if >=1.21.10 {
        output.submitCustomGeometry(pose, WingCosmetics.solid(style),
            (entry, vertices) -> mesh.drawSolid(entry, vertices, light, points));
        output.order(1).submitCustomGeometry(pose, WingCosmetics.shine(style),
            (entry, vertices) -> mesh.drawGlow(entry, vertices, points, pulse));
//?} else {
/*        mesh.drawSolid(pose.last(), output.getBuffer(WingCosmetics.solid(style)), light, points);
        mesh.drawGlow(pose.last(), output.getBuffer(WingCosmetics.shine(style)), points, pulse);
*///?}
        pose.popPose();
    }
}
