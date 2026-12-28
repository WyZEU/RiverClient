package dev.globalphone.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** Textures for the photos in chats. A friend made them, so they are checked before decoding. */
@Environment(EnvType.CLIENT)
public final class Photos {
   private static final int KEPT = 24;
   private static final int MAX_SIDE = 2048;
   private static final Map<String, Photo> cache = new LinkedHashMap<>(32, 0.75F, true);
   private static int made;

   private Photos() {
   }

   /** {@code id} is null when the bytes turned out not to be a picture. */
   public record Photo(Identifier id, int width, int height, byte[] data) {
      public void draw(Gfx g, float x, float y, float w, float h) {
         if (this.id != null) {
            // Fills the box, cutting off what does not fit.
            float scale = Math.max(w / this.width, h / this.height);
            float cw = w / scale;
            float ch = h / scale;
            g.tex(this.id, x, y, w, h, (this.width - cw) / 2.0F, (this.height - ch) / 2.0F, Math.round(cw), Math.round(ch),
               this.width, this.height, -1);
         }
      }
   }

   public static Photo of(String key, byte[] jpeg) {
      Photo photo = cache.get(key);
      if (photo != null) {
         return photo;
      }

      photo = load(jpeg);
      cache.put(key, photo);
      if (cache.size() > KEPT) {
         Iterator<Photo> oldest = cache.values().iterator();
         Photo gone = oldest.next();
         oldest.remove();
         if (gone.id() != null) {
            Minecraft.getInstance().getTextureManager().release(gone.id());
         }
      }

      return photo;
   }

   private static Photo load(byte[] bytes) {
      try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
         Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
         if (readers.hasNext()) {
            ImageReader reader = readers.next();
            try {
               reader.setInput(in);
               int w = reader.getWidth(0);
               int h = reader.getHeight(0);
               if (w > 0 && h > 0 && w <= MAX_SIDE && h <= MAX_SIDE) {
                  BufferedImage picture = reader.read(0);
                  NativeImage image = new NativeImage(w, h, false);
                  for (int y = 0; y < h; y++) {
                     for (int x = 0; x < w; x++) {
                        int rgb = picture.getRGB(x, y);
                        image.setPixelABGR(x, y, 0xFF000000 | (rgb & 0xFF) << 16 | rgb & 0xFF00 | rgb >> 16 & 0xFF);
                     }
                  }

                  Identifier id = Identifier.fromNamespaceAndPath("globalphone", "photo/" + ++made);
                  Minecraft.getInstance().getTextureManager().register(id, new LinearTexture("globalphone_photo_" + made, image));
                  return new Photo(id, w, h, bytes);
               }
            } finally {
               reader.dispose();
            }
         }
      } catch (Exception error) {
         System.err.println("[GlobalPhone] Could not open a picture: " + error);
      }

      return new Photo(null, 1, 1, bytes);
   }
}
