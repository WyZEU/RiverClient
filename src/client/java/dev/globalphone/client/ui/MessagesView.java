package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Model;
import dev.globalphone.core.TimeFmt;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
final class MessagesView extends View {
   private final TextInput filter = new TextInput("Search");

   MessagesView(PhoneOS os) {
      super(os);
   }

   @Override
   public void onShow() {
      this.phone.refreshWatches();
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      g.rect(0.0F, 0.0F, w, h, t.bg);
      float top = 28.0F;
      W.iconButton(g, Textures.Glyph.PLUS, w - 26.0F, top + 2.0F, 14.0F, Theme.ACCENT, () -> this.os.push(new FindView(this.os, FindView.Mode.MESSAGE)));
      float y = W.largeTitle(g, "Messages", top + 18.0F);
      y += 6.0F;
      y += W.field(g, this.filter, 12.0F, y, w - 24.0F, Textures.Glyph.SEARCH) + 6.0F;
      String f = this.filter.get().trim().toLowerCase();
      List<Model.Conversation> list = this.phone.conversationList();
      if (!f.isEmpty()) {
         list.removeIf(cx -> !this.phone.profile(cx.partner).username.toLowerCase().contains(f));
      }

      float listTop = y;
      this.viewportHeight = h - y - 12.0F;
      this.contentHeight = list.size() * 46;
      this.clampScroll();
      g.pushClip(0.0F, y, w, this.viewportHeight);
      float ry = y - this.scrollY;

      for (Model.Conversation c : list) {
         if (ry + 46.0F > listTop && ry < h) {
            this.row(g, c, ry, w);
         }

         ry += 46.0F;
      }

      g.popClip();
      if (list.isEmpty()) {
         W.empty(
            g,
            this.phone.online()
               ? "No conversations yet.\nTap + to message a friend."
               : this.phone.statusMessage(),
            w,
            listTop + 60.0F
         );
      }
   }

   private void row(Gfx g, Model.Conversation c, float y, float w) {
      Theme t = g.t;
      Model.Profile p = this.phone.profile(c.partner);
      boolean hov = g.hover(0.0F, y, w, 46.0F);
      if (hov) {
         g.rect(0.0F, y, w, 46.0F, t.cardPressed);
      }

      if (c.unread > 0) {
         g.circle(6.0F, y + 23.0F, 2.8F, Theme.ACCENT);
      }

      g.avatar(p.uuid, 12.0F, y + 8.0F, 30.0F, hov ? t.cardPressed : t.bg);
      W.presenceDot(g, p, 38.0F, y + 34.0F, hov ? t.cardPressed : t.bg);
      float tx = 50.0F;
      Model.ChatMessage last = c.lastMessage();
      String stamp = last == null ? "" : TimeFmt.shortStamp(last.createdAt);
      float sw = g.width(stamp, 0.7F);
      g.bold(g.ellipsize(p.username, w - tx - sw - 22.0F, 0.85F), tx, y + 9.0F, t.text, 0.85F);
      g.textRight(stamp, w - 22.0F, y + 10.0F, t.text2, 0.7F);
      g.glyph(Textures.Glyph.CHEVRON, w - 18.0F, y + 9.0F, 8.0F, t.text3);
      int pc = t.text2;
      String preview;
      if (System.currentTimeMillis() < c.typingUntil) {
         preview = "typing…";
         pc = Theme.ACCENT;
      } else if (last == null) {
         preview = "";
      } else {
         boolean mine = this.phone.me != null && last.from.equals(this.phone.me.uuid);
         preview = (mine ? "You: " : "") + last.body;
      }

      g.text(g.ellipsize(preview, w - tx - 14.0F, 0.75F), tx, y + 23.0F, pc, 0.75F);
      W.separator(g, tx, y + 45.5F, w - tx);
      g.hit(0.0F, y, w, 46.0F, () -> this.os.push(new ConversationView(this.os, c.partner)));
   }

   @Override
   public boolean key(int key, int sc, int mods) {
      return this.filter.key(key, mods);
   }

   @Override
   public boolean chr(char c, int mods) {
      return this.filter.chr(c, mods);
   }
}
