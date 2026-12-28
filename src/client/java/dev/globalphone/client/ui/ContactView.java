package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Model;
import dev.globalphone.core.TimeFmt;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
final class ContactView extends View {
   private final String uuid;
   private boolean busy;

   ContactView(PhoneOS os, String uuid) {
      super(os);
      this.uuid = uuid;
   }

   @Override
   public void onShow() {
      this.phone.refreshWatches();
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      Model.Profile p = this.phone.profile(this.uuid);
      g.rect(0.0F, 0.0F, w, h, t.grouped);
      float top = W.nav(g, this.os, w, null, "Back");
      boolean blocked = this.phone.blocks.contains(this.uuid);
      boolean contact = this.phone.contacts.contains(this.uuid);
      boolean self = this.phone.me != null && this.phone.me.uuid.equals(this.uuid);
      this.viewportHeight = h - top;
      this.clampScroll();
      g.pushClip(0.0F, top, w, this.viewportHeight);
      float y = top + 12.0F - this.scrollY;
      g.avatar(this.uuid, w / 2.0F - 30.0F, y, 60.0F, t.grouped);
      W.presenceDot(g, p, w / 2.0F + 22.0F, y + 52.0F, t.grouped);
      y += 68.0F;
      g.boldCentered(g.ellipsize(p.username, w - 20.0F, 1.2F), w / 2.0F, y, t.text, 1.2F);
      y += 15.0F;
      g.textCentered(p.statusLine(), w / 2.0F, y, p.online ? -13577896 : t.text2, 0.7F);
      y += 16.0F;
      if (!self) {
         float bw = (w - 24.0F - 12.0F) / 3.0F;
         this.action(g, 12.0F, y, bw, Textures.Glyph.BUBBLE, "message", !blocked, () -> this.os.push(new ConversationView(this.os, this.uuid)));
         this.action(g, 12.0F + bw + 6.0F, y, bw, Textures.Glyph.PHONE, "call", !blocked, () -> this.os.call(this.uuid, false));
         this.action(g, 12.0F + 2.0F * (bw + 6.0F), y, bw, Textures.Glyph.VIDEO, "Video", !blocked, () -> this.os.call(this.uuid, true));
         y += 44.0F;
      }

      y = this.card(
         g,
         w,
         y,
         new String[][]{
            {"server", p.online ? (p.server != null ? p.server : "Not shown") : "—"},
            {"status", p.online ? "Online" : "Offline"}
         }
      );
      y += 10.0F;
      if (!self) {
         float rh = 30.0F;
         g.round(12.0F, y, w - 24.0F, rh, 10.0F, t.card);
         this.row(g, w, y, rh, "Report Chat", -47814, this.busy ? null : () -> this.askReport(p.username));
         y += rh + 8.0F;
         g.round(12.0F, y, w - 24.0F, rh, 10.0F, t.card);
         this.row(
            g,
            w,
            y,
            rh,
            blocked ? "Unblock this Caller" : "Block this Caller",
            -47814,
            this.busy
               ? null
               : () -> {
                  if (blocked) {
                     this.busy = true;
                     this.phone.unblock(this.uuid).whenComplete((v, e) -> this.busy = false);
                  } else {
                     this.os
                        .showSheet(
                           new PhoneOS.Sheet(
                              Textures.Glyph.BLOCK,
                              "Block " + p.username + "?",
                              "They won't be able to call or message you, or see when you're online.",
                              "Block",
                              "Cancel",
                              () -> {
                                 this.busy = true;
                                 this.phone.block(this.uuid).whenComplete((v, e) -> this.busy = false);
                              },
                              null
                           )
                        );
                  }
               }
         );
         y += rh + 8.0F;
         if (blocked) {
            g.text("Blocked players can't contact you or see your", 16.0F, y, t.text2, 0.6F);
            g.text("presence. They aren't notified that you blocked them.", 16.0F, y + 8.0F, t.text2, 0.6F);
            y += 20.0F;
         }
      }

      g.popClip();
      this.contentHeight = y + this.scrollY - top + 10.0F;
   }

   private void askReport(String name) {
      this.os.showSheet(new PhoneOS.Sheet(
         Textures.Glyph.INFO,
         "Report " + name + "?",
         "River's team will be able to read this whole chat, including photos, voice messages and messages that were edited or deleted.",
         "Report",
         "Cancel",
         () -> {
            this.busy = true;
            this.phone.report(this.uuid, "Reported from Global Phone").whenComplete((v, e) -> {
               this.busy = false;
               Throwable cause = e instanceof java.util.concurrent.CompletionException && e.getCause() != null ? e.getCause() : e;
               this.os.showSheet(new PhoneOS.Sheet(Textures.Glyph.INFO, cause == null ? "Report Sent" : "Not Sent",
                  cause == null ? "River's team can now read this chat." : cause.getMessage(), "OK", null, null, null));
            });
         },
         null
      ));
   }

   private void action(Gfx g, float x, float y, float bw, Textures.Glyph glyph, String label, boolean enabled, Runnable r) {
      Theme t = g.t;
      boolean hov = enabled && g.hover(x, y, bw, 36.0F);
      g.round(x, y, bw, 36.0F, 9.0F, hov ? t.cardPressed : t.card);
      int c = enabled ? Theme.ACCENT : t.text3;
      g.glyph(glyph, x + bw / 2.0F - 6.5F, y + 6.0F, 13.0F, c);
      g.textCentered(label, x + bw / 2.0F, y + 23.0F, c, 0.62F);
      if (enabled) {
         g.hit(x, y, bw, 36.0F, r);
      }
   }

   private float card(Gfx g, float w, float y, String[][] rows) {
      Theme t = g.t;
      float rh = 30.0F;
      g.round(12.0F, y, w - 24.0F, rh * rows.length, 10.0F, t.card);

      for (int i = 0; i < rows.length; i++) {
         float ry = y + i * rh;
         g.text(rows[i][0], 22.0F, ry + 6.0F, t.text2, 0.62F);
         g.text(g.ellipsize(rows[i][1], w - 24.0F - 20.0F, 0.75F), 22.0F, ry + 16.0F, rows[i][0].equals("phone number") ? Theme.ACCENT : t.text, 0.75F);
         if (i < rows.length - 1) {
            W.separator(g, 22.0F, ry + rh, w - 24.0F - 10.0F);
         }
      }

      return y + rh * rows.length;
   }

   private void row(Gfx g, float w, float y, float rh, String label, int color, Runnable r) {
      Theme t = g.t;
      boolean hov = r != null && g.hover(12.0F, y, w - 24.0F, rh);
      if (hov) {
         g.rect(14.0F, y + 1.0F, w - 24.0F - 4.0F, rh - 2.0F, Theme.alpha(t.text, 0.05F));
      }

      g.text(label, 22.0F, y + 11.0F, r == null ? t.text3 : color, 0.8F);
      if (r != null) {
         g.hit(12.0F, y, w - 24.0F, rh, r);
      }
   }
}
