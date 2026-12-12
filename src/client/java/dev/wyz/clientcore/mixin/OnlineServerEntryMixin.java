package dev.wyz.clientcore.mixin;

import dev.wyz.clientcore.net.PartnerServerView;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerSelectionList.OnlineServerEntry.class)
public abstract class OnlineServerEntryMixin {
    @Shadow @Final private JoinMultiplayerScreen screen;

    @Inject(method = "swap", at = @At("HEAD"), cancellable = true)
    private void clientcore$protectPin(int from, int to, CallbackInfo ci) {
        PartnerServerView view = ((PartnerServerView.Host) screen).clientcore$partnerView();
        if (view == null || !view.canSwap(from, to)) ci.cancel();
    }

    @Redirect(method = "swap", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ServerList;swap(II)V"))
    private void clientcore$swapSaved(ServerList saved, int from, int to) {
        ((PartnerServerView.Host) screen).clientcore$partnerView().swap(from, to);
    }

//? if >=26.1 {
/*    @Redirect(method = {"extractContent", "keyPressed", "mouseClicked"},
*///?} else if >=1.21.9 {
    @Redirect(method = {"renderContent", "keyPressed", "mouseClicked"},
//?} else {
/*    @Redirect(method = {"render", "keyPressed", "mouseClicked"},
*///?}
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ServerList;size()I"))
    private int clientcore$visibleCount(ServerList saved) {
        PartnerServerView view = ((PartnerServerView.Host) screen).clientcore$partnerView();
        return view == null ? saved.size() : view.size();
    }
}
