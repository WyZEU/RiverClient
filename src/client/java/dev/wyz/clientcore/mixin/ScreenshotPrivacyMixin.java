package dev.wyz.clientcore.mixin;

import dev.wyz.clientcore.privacy.PrivacyGuard;
import net.minecraft.client.Screenshot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stops F2 while a friend's video is on screen. Only {@code grab}, which saves a file:
 * the game view shared in a video call reads the frame through another method.
 */
@Mixin(Screenshot.class)
public class ScreenshotPrivacyMixin {
    @Inject(method = "grab", at = @At("HEAD"), cancellable = true)
    private static void river$keepFacesPrivate(CallbackInfo ci) {
        if (PrivacyGuard.getFaceOnScreen()) {
            PrivacyGuard.refuseScreenshot();
            ci.cancel();
        }
    }
}
