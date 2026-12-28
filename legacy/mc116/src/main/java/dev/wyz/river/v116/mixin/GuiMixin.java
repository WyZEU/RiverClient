package dev.wyz.river.v116.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.wyz.river.v116.Hooks;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws River's HUD over the finished vanilla one. */
@Mixin(Gui.class)
public class GuiMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void river$hud(PoseStack pose, float partialTick, CallbackInfo ci) {
        Hooks.hud(pose);
    }
}
