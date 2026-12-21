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
 * The phone's camera: your view of the world, without the HUD or the phone, or with your
 * character turned towards it. It only reads the screen while the camera app is showing.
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

   private Camera() {
   }

   /** The camera app calls this every frame it shows the viewfinder. */
   public static void look(boolean towardsMe) {
      askedAt = System.currentTimeMillis();
      selfie = towardsMe;
   }

   private static boolean open() {
      return System.currentTimeMillis() - askedAt < 500L;
   }

   static boolean selfieWanted() {
      return selfie && open();
   }

   /** The size of a picture, as {width, height}. A selfie in a video call shares the call's. */
   static int[] size(Phone phone) {
      if (phone != null && phone.calls.selfie()) {
         return GameCapture.size(phone);
      }

      RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
      if (main.width <= 0 || main.height <= 0) {
         return null;
      }

      int h = Math.min(540, main.height) & -2;
      int w = Math.min(1280, Math.round((float)h * main.width / main.height)) & -2;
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
      int[] size = size(phone);
      if (size == null || grab.pending() || now - grabbedAt < 50L) {
         return;
      }

      grabbedAt = now;
      grab.grab(Minecraft.getInstance().getMainRenderTarget().getColorTextureView(), size[0], size[1], FilterMode.LINEAR,
         frame -> keep(frame, size[0], size[1]));
   }

   private static void keep(ByteBuffer frame, int w, int h) {
      if (selfie) {
         Selfie.over(frame, w, h);
      }

      if (image == null || w != width || h != height) {
         image = new NativeImage(w, h, false);
         texture = new LinearTexture("globalphone_camera", image);
         Minecraft.getInstance().getTextureManager().register(ID, texture);
         pixels = new int[w * h];
         width = w;
         height = h;
      }

      MemoryUtil.memIntBuffer(MemoryUtil.memAddress(frame), w * h).get(pixels);
      for (int i = 0; i < pixels.length; i++) {
         pixels[i] |= 0xFF000000;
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

   private static byte[] jpeg(BufferedImage picture, float quality) throws IOException {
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
