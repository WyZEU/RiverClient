package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Model;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
final class ContactsView extends View {
   private final TextInput filter = new TextInput("Search");

   ContactsView(PhoneOS os) {
      super(os);
   }

   @Override
   public void onShow() {
      this.phone.refreshContacts();
      this.phone.refreshWatches();
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      g.rect(0.0F, 0.0F, w, h, t.bg);
      float top = 28.0F;
      float y = W.largeTitle(g, "Contacts", top + 18.0F) + 6.0F;
      y += W.field(g, this.filter, 12.0F, y, w - 24.0F, Textures.Glyph.SEARCH) + 6.0F;
      String f = this.filter.get().trim().toLowerCase();
      List<Model.Profile> list = this.phone.contactList();
      if (!f.isEmpty()) {
         list.removeIf(px -> !px.username.toLowerCase().contains(f));
      }

      this.viewportHeight = h - y - 10.0F;
      this.contentHeight = 50 + list.size() * 38 + 20;
      this.clampScroll();
      g.pushClip(0.0F, y, w, this.viewportHeight);
      float ry = y - this.scrollY;
      if (this.phone.me != null && f.isEmpty()) {
         g.avatar(this.phone.me.uuid, 12.0F, ry + 6.0F, 36.0F, t.bg);
         g.bold(this.phone.me.username, 56.0F, ry + 11.0F, t.text, 0.95F);
         g.text("You", 56.0F, ry + 25.0F, t.text2, 0.7F);
         W.separator(g, 12.0F, ry + 49.5F, w - 12.0F);
         g.hit(0.0F, ry, w, 50.0F, () -> this.os.push(new SettingsView.GeneralPage(this.os)));
      }

      ry += f.isEmpty() ? 50.0F : 0.0F;
      int online = 0;

      for (Model.Profile p : list) {
         if (p.online) {
            online++;
         }
      }

      if (!list.isEmpty()) {
         g.text(online + " of " + list.size() + " online", 12.0F, ry + 6.0F, t.text2, 0.65F);
         ry += 18.0F;
      }

      for (Model.Profile px : list) {
         boolean hov = g.hover(0.0F, ry, w, 38.0F);
         if (hov) {
            g.rect(0.0F, ry, w, 38.0F, t.cardPressed);
         }

         g.avatar(px.uuid, 12.0F, ry + 5.0F, 28.0F, hov ? t.cardPressed : t.bg);
         W.presenceDot(g, px, 37.0F, ry + 30.0F, hov ? t.cardPressed : t.bg);
         g.bold(g.ellipsize(px.username, w - 70.0F, 0.85F), 48.0F, ry + 8.0F, t.text, 0.85F);
         g.text(g.ellipsize(px.statusLine(), w - 70.0F, 0.65F), 48.0F, ry + 21.0F, px.online ? -13577896 : t.text2, 0.65F);
         W.separator(g, 48.0F, ry + 37.5F, w - 12.0F - 36.0F);
         String uuid = px.uuid;
         g.hit(0.0F, ry, w, 38.0F, () -> this.os.push(new ContactView(this.os, uuid)));
         ry += 38.0F;
      }

      g.popClip();
      if (list.isEmpty()) {
         String none = !this.phone.online() && this.phone.contacts.isEmpty()
            ? this.phone.statusMessage()
            : (f.isEmpty() ? "No friends yet.\nAdd them in River's\nfriends screen." : "No matches.");
         W.empty(g, none, w, y + (f.isEmpty() ? 80 : 30));
      }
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
