package dev.wyz.clientcore.mixin;

import dev.wyz.clientcore.net.PartnerServerView;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ServerSelectionList.class)
public abstract class ServerSelectionListMixin {
    @Shadow @Final private JoinMultiplayerScreen screen;

    @ModifyVariable(method = "updateOnlineServers", at = @At("HEAD"), argsOnly = true)
    private ServerList clientcore$pinPartner(ServerList saved) {
        PartnerServerView view = new PartnerServerView(saved);
        ((PartnerServerView.Host) screen).clientcore$setPartnerView(view);
        return view;
    }
}
