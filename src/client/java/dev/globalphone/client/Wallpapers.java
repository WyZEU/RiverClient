package dev.globalphone.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.globalphone.core.Phone;
import dev.globalphone.core.PhoneConfig;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** The phone's wallpaper, built in or one of the player's own pictures. It never leaves this PC. */
@Environment(EnvType.CLIENT)
public final class Wallpapers {
   /* Twice the screen's shape and then some, so it stays sharp on a large window. */
   private static final int HIGH = 1080;
   private static final int NARROW = 540;
   private static final int WIDE = 2048;
   private static final Identifier ID = Identifier.fromNamespaceAndPath("globalphone", "wallpaper/own");
   private static final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
      Thread thread = new Thread(task, "Phone pictures");
      thread.setDaemon(true);
      return thread;
   });
   private static int width;
   private static int height;
   private static boolean asked;

   private Wallpapers() {
   }

   private static Path saved() {
      return FabricLoader.getInstance().getConfigDir().resolve("globalphone").resolve("wallpaper.png");
   }

   public static boolean isPicture(Path path) {
      String name = String.valueOf(path.getFileName()).toLowerCase(Locale.ROOT);
      return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
   }

   public static void set(Phone phone, Path source) {
      keep(phone, () -> {
         try (InputStream in = Files.newInputStream(source)) {
            return read(in);
         }
      });
   }

   public static void set(Phone phone, Photos.Photo photo) {
      keep(phone, () -> read(new ByteArrayInputStream(photo.data())));
   }

   /** A screenshot or camera shot made small enough to post: at most 1280 across. */
   public static void forPost(Phone phone, Path source, Consumer<byte[]> done) {
      shrinkForPost(phone, () -> {
         try (InputStream in = Files.newInputStream(source)) {
            return read(in);
         }
      }, done);
   }

   public static void forPost(Phone phone, byte[] shot, Consumer<byte[]> done) {
      shrinkForPost(phone, () -> read(new ByteArrayInputStream(shot)), done);
   }

   private static void shrinkForPost(Phone phone, Source source, Consumer<byte[]> done) {
      worker.execute(() -> {
         try {
            BufferedImage in = source.open();
            // The server takes 384 KB; a busy picture is made smaller until it fits.
            for (int side = 1280; side >= 320; side = side * 3 / 4) {
               double scale = Math.min(1.0, (double)side / Math.max(in.getWidth(), in.getHeight()));
               int w = Math.max(1, (int)Math.round(in.getWidth() * scale));
               int h = Math.max(1, (int)Math.round(in.getHeight() * scale));
               BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
               Graphics2D g = out.createGraphics();
               g.drawImage(in.getScaledInstance(w, h, Image.SCALE_AREA_AVERAGING), 0, 0, null);
               g.dispose();
               byte[] jpeg = Camera.jpeg(out, 0.82F);
               if (jpeg.length <= 384 * 1024) {
                  phone.clientThread.execute(() -> done.accept(jpeg));
                  return;
               }
            }
         } catch (IOException | RuntimeException error) {
            System.err.println("[GlobalPhone] Could not prepare that photo: " + error);
         }
      });
   }

   /** Small versions of the newest screenshots, made one by one off the game's thread. */
   public static final class Gallery {
      private static final int KEPT = 24;
      private static final int TW = 108;
      private static final int TH = 234;
      private static int made;
      public final List<Path> files;
      private final Identifier[] small;
      private boolean closed;

      public Gallery(Phone phone) {
         Path folder = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots");
         List<Path> found = new ArrayList<>();
         try (Stream<Path> listed = Files.list(folder)) {
            listed.filter(Wallpapers::isPicture)
               .sorted(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed())
               .limit(KEPT)
               .forEach(found::add);
         } catch (IOException ignored) {
            // No screenshots yet.
         }

         this.files = found;
         this.small = new Identifier[found.size()];
         for (int i = 0; i < found.size(); i++) {
            int index = i;
            worker.execute(() -> this.shrink(phone, index));
         }
      }

      private void shrink(Phone phone, int index) {
         try (InputStream in = Files.newInputStream(this.files.get(index))) {
            BufferedImage picture = read(in);
            double scale = Math.max((double)TW / picture.getWidth(), (double)TH / picture.getHeight());
            int w = (int)Math.round(picture.getWidth() * scale);
            int h = (int)Math.round(picture.getHeight() * scale);
            BufferedImage out = new BufferedImage(TW, TH, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = out.createGraphics();
            g.drawImage(picture.getScaledInstance(w, h, Image.SCALE_AREA_AVERAGING), (TW - w) / 2, (TH - h) / 2, null);
            g.dispose();
            phone.clientThread.execute(() -> this.put(index, out));
         } catch (IOException | RuntimeException error) {
            System.err.println("[GlobalPhone] Could not open a screenshot: " + error);
         }
      }

      private void put(int index, BufferedImage picture) {
         if (this.closed) {
            return;
         }

         NativeImage image = new NativeImage(TW, TH, false);
         for (int y = 0; y < TH; y++) {
            for (int x = 0; x < TW; x++) {
               int rgb = picture.getRGB(x, y);
               image.setPixelABGR(x, y, 0xFF000000 | (rgb & 0xFF) << 16 | rgb & 0xFF00 | rgb >> 16 & 0xFF);
            }
         }

         Identifier id = Identifier.fromNamespaceAndPath("globalphone", "wallpaper/small_" + ++made);
         Minecraft.getInstance().getTextureManager().register(id, new LinearTexture("globalphone_small_" + made, image));
         this.small[index] = id;
      }

      public void draw(Gfx g, int index, float x, float y, float w, float h) {
         if (this.small[index] != null) {
            g.tex(this.small[index], x, y, w, h, TW, TH, -1);
         } else {
            g.rect(x, y, w, h, 0x33808080);
         }
      }

      public void close() {
         this.closed = true;
         for (Identifier id : this.small) {
            if (id != null) {
               Minecraft.getInstance().getTextureManager().release(id);
            }
         }
      }
   }

   private interface Source {
      BufferedImage open() throws IOException;
   }

   private static void keep(Phone phone, Source source) {
      CompletableFuture.runAsync(() -> {
         try {
            BufferedImage picture = fit(source.open());
            Files.createDirectories(saved().getParent());
            ImageIO.write(picture, "png", saved().toFile());
            phone.clientThread.execute(() -> {
               upload(picture);
               asked = true;
               phone.config.ownWallpaper = true;
               phone.config.save();
            });
         } catch (IOException | RuntimeException error) {
            System.err.println("[GlobalPhone] Could not use that picture: " + error);
         }
      }, worker);
   }

   /** Reads a picture, refusing sizes that would not fit in memory. */
   static BufferedImage read(InputStream stream) throws IOException {
      try (ImageInputStream in = ImageIO.createImageInputStream(stream)) {
         Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
         if (!readers.hasNext()) {
            throw new IOException("Not a picture");
         }

         ImageReader reader = readers.next();
         try {
            reader.setInput(in);
            if ((long)reader.getWidth(0) * reader.getHeight(0) > 40_000_000L) {
               throw new IOException("The picture is too large");
            }

            return reader.read(0);
         } finally {
            reader.dispose();
         }
      }
   }

   /** Covers at least the screen; a wide picture keeps its sides, so the player can choose the part. */
   private static BufferedImage fit(BufferedImage in) {
      double scale = Math.max((double)NARROW / in.getWidth(), (double)HIGH / in.getHeight());
      int w = (int)Math.round(in.getWidth() * scale);
      int h = (int)Math.round(in.getHeight() * scale);
      BufferedImage out = new BufferedImage(Math.min(w, WIDE), Math.min(h, HIGH), BufferedImage.TYPE_INT_RGB);
      Graphics2D g = out.createGraphics();
      try {
         g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
         g.drawImage(in, (out.getWidth() - w) / 2, (out.getHeight() - h) / 2, w, h, null);
      } finally {
         g.dispose();
      }

      return out;
   }

   private static void upload(BufferedImage picture) {
      int w = picture.getWidth();
      int h = picture.getHeight();
      NativeImage image = new NativeImage(w, h, false);
      for (int y = 0; y < h; y++) {
         for (int x = 0; x < w; x++) {
            int rgb = picture.getRGB(x, y);
            image.setPixelABGR(x, y, 0xFF000000 | (rgb & 0xFF) << 16 | rgb & 0xFF00 | rgb >> 16 & 0xFF);
         }
      }

      Minecraft.getInstance().getTextureManager().register(ID, new LinearTexture("globalphone_wallpaper", image));
      width = w;
      height = h;
   }

   private static boolean ready(Phone phone) {
      if (width > 0) {
         return true;
      }

      if (!asked) {
         // First use since the game started: read the saved picture back.
         asked = true;
         if (Files.exists(saved())) {
            keep(phone, () -> {
               try (InputStream in = Files.newInputStream(saved())) {
                  return read(in);
               }
            });
         }
      }

      return false;
   }

   public static void draw(Gfx g, Phone phone, boolean dark, float x, float y, float w, float h) {
      PhoneConfig cfg = phone.config;
      if (cfg.ownWallpaper && ready(phone)) {
         float shown = Math.min(width, height * w / h);
         g.tex(ID, x, y, w, h, (width - shown) * cfg.wallpaperShift, 0.0F, Math.round(shown), height, width, height, -1);
         g.rect(x, y, w, h, (int)(cfg.wallpaperDim * 255.0F) << 24);
      } else {
         g.tex(Textures.wallpaper(cfg.wallpaper, dark), x, y, w, h, 270, 540, -1);
      }
   }
}
