package dev.wyz.clientcore.mixin;

import dev.wyz.clientcore.module.ModuleRegistry;
import dev.wyz.clientcore.module.impl.NameTagModule;
import net.minecraft.client.Minecraft;
//? if >=1.21.10 {
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
//?} else {
/*import net.minecraft.client.renderer.entity.LivingEntityRenderer;
*///?}
import net.minecraft.client.player.LocalPlayer;
//? if >=1.21.10 {
import net.minecraft.world.entity.Avatar;
//?} else {
/*import net.minecraft.world.entity.LivingEntity;
*///?}
import net.minecraft.world.scores.Team;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

//? if >=1.21.10 {
@Mixin(AvatarRenderer.class)
//?} else {
/* // Shows your own nametag in third person while the Name Tag module is on.
 // 1.21.4's PlayerRenderer does not declare shouldShowName at all - it inherits it from
 // LivingEntityRenderer, and Mixin can only inject into a method the target class actually
 // declares, so this targets LivingEntityRenderer instead. The self-check below already
 // limits any effect to the local player, so targeting the broader class does not change
 // behaviour for other entities.
@Mixin(LivingEntityRenderer.class)
*///?}
public abstract class AvatarRendererMixin {

//? if >=1.21.10 {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/Avatar;D)Z", at = @At("RETURN"), cancellable = true)
    private void clientcore$showOwnNameTagInThirdPerson(Avatar avatar, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
//?} elif >=1.21.2 {
/*    // LivingEntityRenderer<T extends LivingEntity, ...>, so T erases to LivingEntity here.
    // The (Entity, double) overload on this class is the synthetic bridge, hence the
    // explicit descriptor.
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"), cancellable = true)
    private void clientcore$showOwnNameTagInThirdPerson(LivingEntity avatar, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
*///?} else {
/*    // Same as above, minus the distance argument that 1.21.2 added.
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("RETURN"), cancellable = true)
    private void clientcore$showOwnNameTagInThirdPerson(LivingEntity avatar, CallbackInfoReturnable<Boolean> cir) {
*///?}
        Minecraft client = Minecraft.getInstance();
        LocalPlayer self = client.player;
        if (self == null || avatar != self) return;
        // No name floating over your head in a selfie.
        if (dev.globalphone.client.Camera.liveSelfie()) {
            cir.setReturnValue(false);
            return;
        }

        NameTagModule module = ModuleRegistry.INSTANCE.get("nametag");
        if (module == null || !module.getActive()) return;
        if (client.options.getCameraType().isFirstPerson()) return;

        // A server that draws its own tag hides the normal one, by team rule or by riding
        // an entity on the player. Forcing it back would draw one tag over the other.
        if (self.isVehicle()) return;
        Team team = self.getTeam();
        if (team != null) {
            Team.Visibility visibility = team.getNameTagVisibility();
            if (visibility == Team.Visibility.NEVER || visibility == Team.Visibility.HIDE_FOR_OWN_TEAM) return;
        }

        cir.setReturnValue(true);
    }
}
