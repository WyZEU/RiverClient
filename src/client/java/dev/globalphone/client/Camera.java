package dev.globalphone.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.FilterMode;
import dev.globalphone.core.Phone;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

/**
 * The phone's camera: your view of the world, without the HUD or the phone. For a selfie the
 * game's own camera moves to the phone in your character's hand (SelfieCamera), so what you
 * see is the real scene. It only reads the screen while the camera app is showing.
 */
@Environment(EnvType.CLIENT)
public final class Camera {
   /** A photo has to fit in one upload, with room for the encryption. */
   private static final int MAX_BYTES = 480 * 1024;
   private static final Identifier ID = Identifier.fromNamespaceAndPath("globalphone", "camera");
   private static final FrameGrab grab = new FrameGrab("globalphone camera");
   private static NativeImage image;
   private static LinearTexture texture;
   private static int[] pixels;
   private static int width;
   private static int height;
   private static long askedAt;
   private static long grabbedAt;
   private static boolean selfie;
   private static float zoom = 1.0F;
   private static int filter;
   public static final String[] FILTERS = {"Normal", "Warm", "Cool", "Mono"};

   private Camera() {
   }

   /** The camera app calls this every frame it shows the viewfinder. */
   public static void look(boolean towardsMe) {
      askedAt = System.currentTimeMillis();
      selfie = towardsMe;
   }

   /** The camera app was left: the view goes back at once rather than half a second later. */
   public static void close() {
      askedAt = 0L;
   }

   private static boolean open() {
      return System.currentTimeMillis() - askedAt < 500L;
   }

   /** Whether the viewfinder is on screen right now. */
   public static boolean live() {
      return open();
   }

   /** Whether it is turned towards you, so the world is filmed from your own hand. */
   public static boolean liveSelfie() {
      return selfie && open();
   }

   public static float zoom() {
      return zoom;
   }

   public static void zoom(float to) {
      zoom = to;
   }

   public static int filter() {
      return filter;
   }

   public static void nextFilter() {
      filter = (filter + 1) % FILTERS.length;
   }

   /** How far looking up or down raises or lowers the selfie arm, in radians. */
   public static float tilt(float pitchDegrees) {
      return Math.max(-0.45F, Math.min(0.55F, pitchDegrees * ((float)Math.PI / 180.0F)));
   }

   /** The size the screen is read at, as {width, height}, before it is cut to the phone's shape. */
   private static int[] size() {
      RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
      if (main.width <= 0 || main.height <= 0) {
         return null;
      }

      int h = Math.min(720, main.height) & -2;
      int w = Math.min(1600, Math.round((float)h * main.width / main.height)) & -2;
      return w < 16 || h < 16 ? null : new int[]{w, h};
   }

   static void onWorldRendered(Phone phone) {
      if (!open()) {
         if (!grab.pending()) {
            grab.close();
         }

         return;
      }

      long now = System.currentTimeMillis();
      int[] size = size();
      if (size == null || grab.pending() || now - grabbedAt < 50L) {
         return;
      }

      grabbedAt = now;
      grab.grab(Minecraft.getInstance().getMainRenderTarget().getColorTextureView(), size[0], size[1], FilterMode.LINEAR,
         frame -> keep(frame, size[0], size[1]));
   }

   private static void keep(ByteBuffer frame, int fullWidth, int h) {
      // A phone picture is upright: the middle of the screen, three wide to four high.
      int w = Math.min(fullWidth, h * 3 / 4) & -2;
      int left = (fullWidth - w) / 2;
      if (image == null || w != width || h != height) {
         image = new NativeImage(w, h, false);
         texture = new LinearTexture("globalphone_camera", image);
         Minecraft.getInstance().getTextureManager().register(ID, texture);
         pixels = new int[w * h];
         width = w;
         height = h;
      }

      java.nio.IntBuffer from = MemoryUtil.memIntBuffer(MemoryUtil.memAddress(frame), fullWidth * h);
      for (int y = 0; y < h; y++) {
         from.get(y * fullWidth + left, pixels, y * w, w);
      }

      for (int i = 0; i < pixels.length; i++) {
         pixels[i] = filtered(pixels[i]) | 0xFF000000;
      }

//? if >=1.21.5 {
      MemoryUtil.memIntBuffer(image.getPointer(), w * h).put(pixels);
//?} else {
/*      for (int i = 0; i < pixels.length; i++) {
         image.setPixelABGR(i % w, i / w, pixels[i]);
      }
*///?}
      texture.upload();
   }

   /* Red is in the lowest byte. */
   private static int filtered(int pixel) {
      if (filter == 0) {
         return pixel;
      }

      int r = pixel & 0xFF;
      int g = pixel >> 8 & 0xFF;
      int b = pixel >> 16 & 0xFF;
      if (filter == 1) {
         r = Math.min(255, r * 108 / 100 + 6);
         g = Math.min(255, g * 102 / 100);
         b = b * 86 / 100;
      } else if (filter == 2) {
         r = r * 88 / 100;
         b = Math.min(255, b * 110 / 100 + 8);
      } else {
         r = g = b = r * 54 + g * 183 + b * 19 >> 8;
      }

      return b << 16 | g << 8 | r;
   }

   /** Draws the viewfinder, whole, in the middle of the box. Nothing until the first frame. */
   public static boolean draw(Gfx g, float x, float y, float w, float h) {
      if (image == null) {
         return false;
      }

      float scale = Math.min(w / width, h / height);
      float dw = width * scale;
      float dh = height * scale;
      g.tex(ID, x + (w - dw) / 2.0F, y + (h - dh) / 2.0F, dw, dh, width, height, -1);
      return true;
   }

   /** What the viewfinder shows now, as a JPEG; null if there is no picture. */
   public static byte[] shoot() {
      if (pixels == null) {
         return null;
      }

      BufferedImage picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
      for (int y = 0, i = 0; y < height; y++) {
         for (int x = 0; x < width; x++, i++) {
            int abgr = pixels[i];
            picture.setRGB(x, y, (abgr & 0xFF) << 16 | abgr & 0xFF00 | abgr >> 16 & 0xFF);
         }
      }

      try {
         for (float quality : new float[]{0.86F, 0.7F, 0.5F}) {
            byte[] jpeg = jpeg(picture, quality);
            if (jpeg.length <= MAX_BYTES) {
               return jpeg;
            }
         }
      } catch (IOException error) {
         System.err.println("[GlobalPhone] Could not save the picture: " + error);
      }

      return null;
   }

   static byte[] jpeg(BufferedImage picture, float quality) throws IOException {
      Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
      ImageWriter writer = writers.next();
      ByteArrayOutputStream out = new ByteArrayOutputStream();

      try (ImageOutputStream stream = ImageIO.createImageOutputStream(out)) {
         ImageWriteParam param = writer.getDefaultWriteParam();
         param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
         param.setCompressionQuality(quality);
         writer.setOutput(stream);
         writer.write(null, new IIOImage(picture, null, null), param);
      } finally {
         writer.dispose();
      }

      return out.toByteArray();
   }
}
