package dev.wyz.clientcore.mixin;

import dev.wyz.clientcore.dev.DevShot;
import dev.wyz.clientcore.module.BorrowedOption;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps River's own values out of options.txt: a brightness or damage tilt a module is holding
 * is swapped for the player's while the file is written (see {@link BorrowedOption}).
 *
 * A dev screenshot run (see {@link DevShot}) leaves the file as it found it. The run keeps its
 * window out of full screen (DevShotWindowMixin), and the game saves its options once loading
 * finishes, which would write that windowed state over the player's own full screen setting.
 */
@Mixin(Options.class)
public abstract class OptionsSaveMixin {

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void clientcore$beforeSave(CallbackInfo ci) {
        if (DevShot.INSTANCE.getActive()) ci.cancel();
        else BorrowedOption.beforeSave((Options) (Object) this);
    }

    @Inject(method = "save", at = @At("RETURN"))
    private void clientcore$afterSave(CallbackInfo ci) {
        if (!DevShot.INSTANCE.getActive()) BorrowedOption.afterSave((Options) (Object) this);
    }
}
