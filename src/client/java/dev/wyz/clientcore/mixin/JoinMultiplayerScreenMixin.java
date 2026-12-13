package dev.wyz.clientcore.mixin;

import dev.wyz.clientcore.net.PartnerServerView;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import dev.wyz.clientcore.ui.screen.RiverServerBrowserScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Browse servers" in the top right of the multiplayer screen, opening River's server browser. */
@Mixin(JoinMultiplayerScreen.class)
public abstract class JoinMultiplayerScreenMixin extends Screen implements PartnerServerView.Host {
    @Shadow protected ServerSelectionList serverSelectionList;
    @Shadow private Button editButton;
    @Shadow private Button deleteButton;
    @Unique private PartnerServerView clientcore$view;

    @Override public PartnerServerView clientcore$partnerView() { return clientcore$view; }
    @Override public void clientcore$setPartnerView(PartnerServerView view) { clientcore$view = view; }

    @Inject(method = "onSelectedChange", at = @At("TAIL"))
    private void clientcore$protectPin(CallbackInfo ci) {
        if (clientcore$view != null && serverSelectionList.getSelected() instanceof ServerSelectionList.OnlineServerEntry row
            && row.getServerData() == clientcore$view.get(0)) {
            editButton.active = false;
            deleteButton.active = false;
        }
    }

    protected JoinMultiplayerScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void clientcore$addBrowseServers(CallbackInfo ci) {
        Component label = Component.literal("Browse servers");
        int w = this.font.width(label) + 20;
        Screen self = this;
        addRenderableWidget(Button.builder(label, b -> RiverServerBrowserScreen.open(self))
            .bounds(this.width - w - 6, 6, w, 20)
            .build());
    }
}
