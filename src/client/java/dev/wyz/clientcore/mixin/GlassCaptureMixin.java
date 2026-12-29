package dev.wyz.clientcore.mixin;

import dev.wyz.clientcore.ui.Glass;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hands the finished world image to {@link Glass} once a frame, just before the GUI is
 * drawn over it. The GUI renderer's draw call is that moment in every version that has
 * one, including 26.x, where the GUI is gathered before the world renders and only drawn
 * here. No descriptor, so both of its shapes match (26.2 dropped the parameter). require =
 * 0: before 1.21.6 there is no such call and glass falls back to River's solid surfaces.
 */
@Mixin(GameRenderer.class)
public abstract class GlassCaptureMixin {
    @Inject(
        method = "render",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/render/GuiRenderer;render"),
        require = 0
    )
    private void clientcore$captureForGlass(CallbackInfo ci) {
        // The lyric glow first, so glass panels blur the world with the glow already in it.
        dev.wyz.clientcore.world.LyricGlow.composite();
        dev.wyz.clientcore.world.MotionBlur.apply();
        Glass.capture();
    }

//? if >=26.3 {
/*    // From 26.3 the game starts its list of screen effects over every frame, so saturation has to join every frame too.
    @Inject(method = "update", at = @At("RETURN"))
    private void clientcore$addSaturation(CallbackInfo ci) {
        dev.wyz.clientcore.module.impl.FogModule fog = dev.wyz.clientcore.module.ModuleRegistry.INSTANCE.get("fog");
        if (fog != null) fog.addSaturation(((GameRenderer) (Object) this).getRequestedPostEffects());
    }
*///?}
}
