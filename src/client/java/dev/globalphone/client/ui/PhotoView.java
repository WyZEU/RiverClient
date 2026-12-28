package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Photos;
import dev.globalphone.client.Textures;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** One photo from a chat, as large as the phone allows. */
@Environment(EnvType.CLIENT)
final class PhotoView extends View {
   private final Photos.Photo photo;
   private boolean done;

   PhotoView(PhoneOS os, Photos.Photo photo) {
      super(os);
      this.photo = photo;
   }

   @Override
   public boolean darkStatusBar() {
      return true;
   }

   @Override
   public void render(Gfx g, float w, float h) {
      g.rect(0.0F, 0.0F, w, h, -16777216);
      float ph = Math.min(h - 80.0F, w * this.photo.height() / this.photo.width());
      this.photo.draw(g, 0.0F, (h - ph) / 2.0F, w, ph);
      g.hit(0.0F, 0.0F, w, h, this.os::back);
      g.glyph(Textures.Glyph.CLOSE, 12.0F, 34.0F, 11.0F, -1);
      if (this.photo.id() != null) {
         W.pill(g, this.done ? "Wallpaper set" : "Set as Wallpaper", w / 2.0F - 46.0F, h - 34.0F, 92.0F, 20.0F, -13421773, -1, () -> {
            dev.globalphone.client.Wallpapers.set(this.phone, this.photo);
            this.done = true;
         });
      }
   }
}
