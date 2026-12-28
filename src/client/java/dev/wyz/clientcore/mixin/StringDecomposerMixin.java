package dev.wyz.clientcore.mixin;

import dev.wyz.clientcore.module.impl.NickHiderModule;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Nick Hider: every name on screen (chat, tab list, name tags, scoreboard) is turned into
 * letters here, so this one place covers all of them and nothing that is sent anywhere.
 */
@Mixin(StringDecomposer.class)
public abstract class StringDecomposerMixin {
    @ModifyVariable(
        method = "iterateFormatted(Ljava/lang/String;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
        at = @At("HEAD"), argsOnly = true, ordinal = 0
    )
    private static String river$hideName(String text) {
        return NickHiderModule.apply(text);
    }
}
