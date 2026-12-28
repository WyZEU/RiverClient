package dev.globalphone.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** The cover of the song that is playing: the picture, and a few pixels of it for a soft backdrop. */
@Environment(EnvType.CLIENT)
public final class CoverArt {
   private static final int SIDE = 256;
   private static final int SOFT_W = 4;
   private static final int SOFT_H = 8;
   private static final Identifier ART = Identifier.fromNamespaceAndPath("globalphone", "cover/art");
   private static final Identifier SOFT = Identifier.fromNamespaceAndPath("globalphone", "cover/soft");
   private static String file = "";
   private static boolean ready;

   private CoverArt() {
   }

   private static boolean load(String path) {
      if (!path.equals(file)) {
         file = path;
         ready = false;
         if (!path.isEmpty()) {
            try (InputStream in = Files.newInputStream(Path.of(path))) {
               BufferedImage picture = Wallpapers.read(in);
               upload(ART, "globalphone_cover", scaled(picture, SIDE, SIDE));
               upload(SOFT, "globalphone_cover_soft", scaled(picture, SOFT_W, SOFT_H));
               ready = true;
            } catch (IOException | RuntimeException error) {
               // The file may still be being written; a new song asks again.
               System.err.println("[GlobalPhone] Could not open a cover: " + error);
            }
         }
      }

      return ready;
   }

   private static BufferedImage scaled(BufferedImage in, int w, int h) {
      BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = out.createGraphics();
      try {
         g.drawImage(in.getScaledInstance(w, h, Image.SCALE_AREA_AVERAGING), 0, 0, null);
      } finally {
         g.dispose();
      }

      return out;
   }

   private static void upload(Identifier id, String name, BufferedImage picture) {
      NativeImage image = new NativeImage(picture.getWidth(), picture.getHeight(), false);
      for (int y = 0; y < picture.getHeight(); y++) {
         for (int x = 0; x < picture.getWidth(); x++) {
            int rgb = picture.getRGB(x, y);
            image.setPixelABGR(x, y, 0xFF000000 | (rgb & 0xFF) << 16 | rgb & 0xFF00 | rgb >> 16 & 0xFF);
         }
      }

      Minecraft.getInstance().getTextureManager().register(id, new LinearTexture(name, image));
   }

   /** The cover in a rounded square; a note on a plain tile while there is none. */
   public static void draw(Gfx g, String path, float x, float y, float size, float radius, int behind) {
      if (load(path)) {
         g.tex(ART, x, y, size, size, SIDE, SIDE, -1);
         g.roundMask(x, y, size, size, radius, behind);
      } else {
         g.round(x, y, size, size, radius, 0x33FFFFFF);
         g.glyph(Textures.Glyph.NOTE, x + size * 0.25F, y + size * 0.25F, size * 0.5F, 0xCCFFFFFF);
      }
   }

   /** The cover's colours across the whole area, darkened so text reads on it. */
   public static void backdrop(Gfx g, String path, float w, float h) {
      if (load(path)) {
         g.tex(SOFT, 0.0F, 0.0F, w, h, SOFT_W, SOFT_H, -1);
         g.rect(0.0F, 0.0F, w, h, 0x99000000);
      } else {
         g.gradient(0.0F, 0.0F, w, h, 0xFF15313A, 0xFF07090C);
      }
   }
}
