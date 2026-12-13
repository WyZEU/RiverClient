package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Model;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
final class FindView extends View {
   private final FindView.Mode mode;
   private final TextInput query = new TextInput("Username or phone number");
   private List<Model.Profile> results = new ArrayList<>();
   private String searched = "";
   private long editedAt;
   private boolean searching;
   private String error;

   FindView(PhoneOS os, FindView.Mode mode) {
      super(os);
      this.mode = mode;
      this.query.focused = true;
      this.query.maxLength = 32;
      this.query.onChange = () -> this.editedAt = System.currentTimeMillis();
      this.query.onSubmit = this::searchNow;
   }

   @Override
   public void tick() {
      if (this.editedAt > 0L && System.currentTimeMillis() - this.editedAt > 350L) {
         this.searchNow();
      }
   }

   private void searchNow() {
      this.editedAt = 0L;
      String q = this.query.get().trim();
      if (!q.equals(this.searched)) {
         this.searched = q;
         this.error = null;
         if (q.length() < 2) {
            this.results = new ArrayList<>();
         } else {
            this.searching = true;
            this.phone.search(q).whenComplete((list, e) -> this.phone.clientThread.execute(() -> {
               if (q.equals(this.searched)) {
                  this.searching = false;
                  if (e != null) {
                     this.error = this.phone.online() ? "Search failed. Try again." : this.phone.statusMessage();
                     this.results = new ArrayList<>();
                  } else {
                     this.results = new ArrayList<>(list);
                     if (this.phone.me != null) {
                        this.results.removeIf(p -> p.uuid.equals(this.phone.me.uuid));
                     }
                  }
               }
            }));
         }
      }
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      g.rect(0.0F, 0.0F, w, h, t.bg);

      String title = switch (this.mode) {
         case MESSAGE -> "New Message";
         case CALL -> "New Video Call";
         case CONTACT -> "Add Contact";
      };
      float y = W.nav(g, this.os, w, title, "Back") + 8.0F;
      y += W.field(g, this.query, 12.0F, y, w - 24.0F, Textures.Glyph.SEARCH) + 4.0F;
      g.text("Your River friends.", 12.0F, y + 2.0F, t.text3, 0.6F);
      y += 14.0F;
      String q = this.query.get().trim().toLowerCase();
      List<Model.Profile> rows = new ArrayList<>();
      if (!q.isEmpty()) {
         for (Model.Profile p : this.phone.contactList()) {
            if (p.username.toLowerCase().contains(q)) {
               rows.add(p);
            }
         }
      } else if (this.mode != FindView.Mode.CONTACT) {
         rows.addAll(this.phone.contactList());
      }

      for (Model.Profile px : this.results) {
         if (rows.stream().noneMatch(r -> r.uuid.equals(px.uuid))) {
            rows.add(px);
         }
      }

      this.viewportHeight = h - y - 10.0F;
      this.contentHeight = rows.size() * 40;
      this.clampScroll();
      g.pushClip(0.0F, y, w, this.viewportHeight);
      float ry = y - this.scrollY;

      for (Model.Profile pxx : rows) {
         this.row(g, pxx, ry, w);
         ry += 40.0F;
      }

      g.popClip();
      if (rows.isEmpty()) {
         String msg;
         if (this.error != null) {
            msg = this.error;
         } else if (!this.searching && this.editedAt <= 0L) {
            if (q.length() >= 2) {
               msg = "No friend by that name.";
            } else if (q.isEmpty()) {
               msg = "No friends yet.\nAdd them in River's\nfriends screen.";
            } else {
               msg = "Keep typing…";
            }
         } else {
            msg = "Searching…";
         }

         W.empty(g, msg, w, y + 30.0F);
      }
   }

   private void row(Gfx g, Model.Profile p, float y, float w) {
      Theme t = g.t;
      boolean hov = g.hover(0.0F, y, w, 40.0F);
      if (hov) {
         g.rect(0.0F, y, w, 40.0F, t.cardPressed);
      }

      g.avatar(p.uuid, 12.0F, y + 6.0F, 28.0F, hov ? t.cardPressed : t.bg);
      W.presenceDot(g, p, 37.0F, y + 31.0F, hov ? t.cardPressed : t.bg);
      boolean contact = this.phone.contacts.contains(p.uuid);
      g.bold(g.ellipsize(p.username, w - 110.0F, 0.85F), 48.0F, y + 9.0F, t.text, 0.85F);
      String sub = p.statusLine();
      g.text(g.ellipsize(sub, w - 12.0F - 36.0F - 40.0F, 0.65F), 48.0F, y + 22.0F, t.text2, 0.65F);
      if (this.phone.blocks.contains(p.uuid)) {
         g.glyph(Textures.Glyph.BLOCK, w - 24.0F, y + 14.0F, 11.0F, -47814);
      } else if (this.mode == FindView.Mode.CALL) {
         W.iconButton(g, Textures.Glyph.VIDEO, w - 24.0F, y + 13.0F, 13.0F, -13577896, () -> this.os.call(p.uuid, true));
         W.iconButton(g, Textures.Glyph.PHONE, w - 46.0F, y + 13.0F, 12.0F, -13577896, () -> this.os.call(p.uuid, false));
      } else if (this.mode == FindView.Mode.CONTACT && !contact) {
         W.iconButton(g, Textures.Glyph.PLUS, w - 24.0F, y + 13.0F, 12.0F, -16087809, () -> this.phone.addContact(p.uuid));
      } else if (contact) {
         g.glyph(Textures.Glyph.CHECK, w - 24.0F, y + 14.0F, 11.0F, t.text3);
      }

      W.separator(g, 48.0F, y + 39.5F, w - 12.0F - 36.0F);
      g.hit(0.0F, y, w - (this.mode == FindView.Mode.CALL ? 56 : 30), 40.0F, () -> this.open(p));
   }

   private void open(Model.Profile p) {
      switch (this.mode) {
         case MESSAGE:
            this.os.back();
            this.os.push(new ConversationView(this.os, p.uuid));
            break;
         case CALL:
         case CONTACT:
            this.os.push(new ContactView(this.os, p.uuid));
      }
   }

   @Override
   public boolean key(int key, int sc, int mods) {
      return this.query.key(key, mods);
   }

   @Override
   public boolean chr(char c, int mods) {
      return this.query.chr(c, mods);
   }

   @Environment(EnvType.CLIENT)
   static enum Mode {
      MESSAGE,
      CALL,
      CONTACT;
   }
}
