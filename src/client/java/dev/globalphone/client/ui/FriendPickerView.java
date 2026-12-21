package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Model;
import java.util.function.Consumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** A list of friends to choose one from. */
@Environment(EnvType.CLIENT)
final class FriendPickerView extends View {
   private final String title;
   private final Consumer<Model.Profile> picked;

   FriendPickerView(PhoneOS os, String title, Consumer<Model.Profile> picked) {
      super(os);
      this.title = title;
      this.picked = picked;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      Theme t = g.t;
      g.rect(0.0F, 0.0F, w, h, t.bg);
      float top = 54.0F;
      this.viewportHeight = h - top;
      this.clampScroll();
      g.pushClip(0.0F, top, w, this.viewportHeight);
      float y = top - this.scrollY;

      for (Model.Profile friend : this.phone.contactList()) {
         if (!this.phone.blocks.contains(friend.uuid)) {
            float rowY = y;
            if (g.hover(0.0F, rowY, w, 34.0F)) {
               g.rect(0.0F, rowY, w, 34.0F, Theme.alpha(t.text, 0.06F));
            }

            g.avatar(friend.uuid, 12.0F, rowY + 6.0F, 22.0F, t.bg);
            g.text(g.ellipsize(friend.username, w - 60.0F, 0.85F), 42.0F, rowY + 13.0F, t.text, 0.85F);
            W.separator(g, 42.0F, rowY + 33.5F, w - 42.0F);
            g.hit(0.0F, rowY, w, 34.0F, () -> this.picked.accept(friend));
            y += 34.0F;
         }
      }

      if (y == top - this.scrollY) {
         W.empty(g, "No friends yet.\nAdd them in River's friends screen.", w, top + 40.0F);
      }

      g.popClip();
      this.contentHeight = y + this.scrollY - top;
      W.nav(g, this.os, w, this.title, "Back");
   }
}
