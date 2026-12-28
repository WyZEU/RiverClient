package dev.wyz.river.legacy.mixin;

import dev.wyz.river.legacy.Hooks;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws River's HUD over the finished vanilla one. */
@Mixin(InGameHud.class)
public class InGameHudMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void river$hud(float tickDelta, CallbackInfo ci) {
        Hooks.hud();
    }
}
