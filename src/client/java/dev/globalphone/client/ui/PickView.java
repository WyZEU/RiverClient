package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Theme;
import dev.globalphone.client.Wallpapers;
import java.nio.file.Path;
import java.util.function.Consumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** Your screenshots, to pick one: for the wallpaper or for a post. */
@Environment(EnvType.CLIENT)
final class PickView extends View {
   private static final float TW = 52.0F;
   private static final float TH = 112.0F;
   private final String title;
   private final String hint;
   private final Consumer<Path> pick;
   /** A button above the pictures that takes a new one. */
   private final boolean camera;
   private Wallpapers.Gallery gallery;

   PickView(PhoneOS os, String title, String hint, Consumer<Path> pick, boolean camera) {
      super(os);
      this.title = title;
      this.hint = hint;
      this.pick = pick;
      this.camera = camera;
   }

   @Override
   public void onShow() {
      if (this.gallery == null) {
         this.gallery = new Wallpapers.Gallery(this.phone);
      }
   }

   @Override
   public void onHide() {
      if (this.gallery != null) {
         this.gallery.close();
         this.gallery = null;
      }
   }

   @Override
   public void render(Gfx g, float w, float h) {
      g.rect(0.0F, 0.0F, w, h, g.t.grouped);
      float top = 54.0F;
      if (this.camera) {
         W.pill(g, "Take a Photo", 12.0F, 56.0F, w - 24.0F, 22.0F, Theme.ACCENT, -1,
            () -> this.os.push(new CameraView(this.os, null)));
         top = 84.0F;
      }

      this.viewportHeight = h - top - 34.0F;
      this.clampScroll();
      if (this.gallery != null) {
         int count = this.gallery.files.size();
         float gap = (w - 3.0F * TW) / 4.0F;
         this.contentHeight = (count + 2) / 3 * (TH + 6.0F) + 6.0F;
         g.pushClip(0.0F, top, w, this.viewportHeight);
         for (int i = 0; i < count; i++) {
            float x = gap + i % 3 * (TW + gap);
            float y = top + 6.0F - this.scrollY + i / 3 * (TH + 6.0F);
            int index = i;
            if (y + TH > top && y < top + this.viewportHeight) {
               this.gallery.draw(g, i, x, y, TW, TH);
               g.hit(x, y, TW, TH, () -> this.pick.accept(this.gallery.files.get(index)));
            }
         }

         g.popClip();
         if (count == 0) {
            W.empty(g, "No screenshots yet. Press F2 in game.", w, 150.0F);
         }
      }

      g.textCentered(this.hint, w / 2.0F, h - 26.0F, g.t.text2, 0.62F);
      W.nav(g, this.os, w, this.title, "Back");
   }
}
