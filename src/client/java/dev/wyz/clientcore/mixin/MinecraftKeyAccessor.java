package dev.wyz.clientcore.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Reads the game's key manager field. No Chat Reports makes the getter return an empty
 * manager, which stopped River signing in; River only signs its own sign-in with the key,
 * so chat stays exactly as that mod leaves it.
 */
@Mixin(Minecraft.class)
public interface MinecraftKeyAccessor {
    @Accessor("profileKeyPairManager")
    ProfileKeyPairManager clientcore$profileKeyPairManager();
}
