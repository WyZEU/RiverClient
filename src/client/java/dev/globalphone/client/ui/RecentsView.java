package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Model;
import dev.globalphone.core.TimeFmt;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
class RecentsView extends View {
   private boolean missedOnly;
   private final boolean videoOnly;
   private long askedAt;

   RecentsView(PhoneOS os) {
      this(os, false);
   }

   RecentsView(PhoneOS os, boolean videoOnly) {
      super(os);
      this.videoOnly = videoOnly;
   }

   @Override
   public void onShow() {
      this.askedAt = System.currentTimeMillis();
      this.phone.loadCallHistory();
      this.phone.markCallsSeen();
      this.phone.refreshWatches();
   }

   @Override
   public void tick() {
      if (!this.phone.callHistoryLoaded && System.currentTimeMillis() - this.askedAt > 3000L) {
         this.askedAt = System.currentTimeMillis();
         this.phone.loadCallHistory();
      }
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      g.rect(0.0F, 0.0F, w, h, t.bg);
      float top = 28.0F;
      float y;
      if (this.videoOnly) {
         y = W.largeTitle(g, "Video", top + 18.0F) + 8.0F;
         float bw = (w - 24.0F - 8.0F) / 2.0F;
         W.pill(g, "New Video Call", 12.0F, y, bw + 20.0F, 24.0F, -13577896, -1, () -> this.os.push(new FindView(this.os, FindView.Mode.CALL)));
         W.pill(g, "Contacts", 12.0F + bw + 28.0F, y, bw - 20.0F, 24.0F, t.card, t.text, () -> this.os.push(new ContactsView(this.os)));
         y += 32.0F;
         g.bold("Recent", 12.0F, y, t.text, 0.85F);
         y += 14.0F;
      } else {
         y = W.largeTitle(g, "Recents", top + 18.0F) + 8.0F;
         float sw = 110.0F;
         float sx = w / 2.0F - sw / 2.0F;
         g.round(sx, top, sw, 16.0F, 5.0F, t.dark ? -13882322 : -1842200);
         float kx = this.missedOnly ? sx + sw / 2.0F : sx;
         g.round(kx + 1.5F, top + 1.5F, sw / 2.0F - 3.0F, 13.0F, 4.0F, t.dark ? -10263706 : -1);
         g.boldCentered("All", sx + sw / 4.0F, top + 4.5F, t.text, 0.65F);
         g.boldCentered("Missed", sx + sw * 3.0F / 4.0F, top + 4.5F, t.text, 0.65F);
         g.hit(sx, top, sw / 2.0F, 16.0F, () -> this.missedOnly = false);
         g.hit(sx + sw / 2.0F, top, sw / 2.0F, 16.0F, () -> this.missedOnly = true);
         W.iconButton(g, Textures.Glyph.PLUS, w - 26.0F, top + 1.0F, 14.0F, Theme.ACCENT, () -> this.os.push(new FindView(this.os, FindView.Mode.CALL)));
      }

      List<Model.CallRecord> list = new ArrayList<>();

      for (Model.CallRecord r : this.phone.callHistory) {
         if ((!this.videoOnly || r.video) && (!this.missedOnly || r.missed())) {
            list.add(r);
         }
      }

      float listTop = y;
      this.viewportHeight = h - y - 10.0F;
      this.contentHeight = list.size() * 38;
      this.clampScroll();
      g.pushClip(0.0F, y, w, this.viewportHeight);
      float ry = y - this.scrollY;

      for (Model.CallRecord rx : list) {
         if (ry + 38.0F > listTop && ry < h) {
            this.row(g, rx, ry, w);
         }

         ry += 38.0F;
      }

      g.popClip();
      if (list.isEmpty()) {
         String msg;
         if (!this.phone.callHistoryLoaded) {
            msg = this.phone.online() ? "Loading…" : this.phone.statusMessage();
         } else if (this.missedOnly) {
            msg = "No missed calls.";
         } else if (this.videoOnly) {
            msg = "No video calls yet.";
         } else {
            msg = "No recent calls.";
         }

         W.empty(g, msg, w, listTop + 40.0F);
      }
   }

   private void row(Gfx g, Model.CallRecord r, float y, float w) {
      Theme t = g.t;
      Model.Profile p = this.phone.profile(r.peer);
      boolean hov = g.hover(0.0F, y, w - 30.0F, 38.0F);
      if (hov) {
         g.rect(0.0F, y, w, 38.0F, t.cardPressed);
      }

      g.avatar(p.uuid, 12.0F, y + 6.0F, 26.0F, hov ? t.cardPressed : t.bg);
      g.bold(g.ellipsize(p.username, w - 120.0F, 0.85F), 46.0F, y + 8.0F, r.missed() ? -47814 : t.text, 0.85F);
      g.glyph(r.video ? Textures.Glyph.VIDEO : Textures.Glyph.PHONE, 46.0F, y + 21.0F, 7.0F, t.text2);
      String sub = (r.outgoing ? "↗ " : "↙ ") + r.label();
      g.text(g.ellipsize(sub, w - 130.0F, 0.62F), 56.0F, y + 21.5F, t.text2, 0.62F);
      g.textRight(TimeFmt.shortStamp(r.createdAt), w - 30.0F, y + 14.0F, t.text2, 0.62F);
      W.iconButton(g, Textures.Glyph.INFO, w - 22.0F, y + 13.0F, 11.0F, Theme.ACCENT, () -> this.os.push(new ContactView(this.os, r.peer)));
      W.separator(g, 46.0F, y + 37.5F, w - 12.0F - 34.0F);
      boolean blocked = this.phone.blocks.contains(r.peer);
      if (!blocked) {
         g.hit(0.0F, y, w - 30.0F, 38.0F, () -> this.os.call(r.peer, r.video));
      }
   }
}
