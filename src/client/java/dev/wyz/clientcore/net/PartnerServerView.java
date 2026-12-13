package dev.wyz.clientcore.net;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;

/** Only the list widget sees this projection. Saving always uses the original list. */
public final class PartnerServerView extends ServerList {
    public interface Host {
        PartnerServerView clientcore$partnerView();
        void clientcore$setPartnerView(PartnerServerView view);
    }

    private final ServerList saved;
    private final int[] slots;

    public PartnerServerView(ServerList saved) {
        super(Minecraft.getInstance());
        this.saved = saved;
        slots = new int[saved.size() + 1];
        var partner = ServerDirectory.INSTANCE.getPartner();
        ServerData pin = new ServerData("★ " + partner.getName(), partner.getAddress(), ServerData.Type.OTHER);
        add(pin, false);
        for (int i = 0; i < saved.size(); i++) {
            ServerData row = saved.get(i);
            if (ServerDirectory.addressKey(row.ip).equals(partner.getAddress())) {
                pin.copyFrom(row);
                pin.name = "★ " + partner.getName();
            } else {
                slots[size()] = i;
                add(row, false);
            }
        }
    }

    // The backing list saves itself on swap. Never serialize this display-only copy.
    @Override public void save() {}

    public boolean canSwap(int a, int b) {
        return a > 0 && b > 0 && a < size() && b < size()
            && slots[a] < saved.size() && slots[b] < saved.size()
            && saved.get(slots[a]) == get(a) && saved.get(slots[b]) == get(b);
    }

    @Override public void swap(int a, int b) {
        if (!canSwap(a, b)) return;
        saved.swap(slots[a], slots[b]);
        super.swap(a, b);
    }
}
