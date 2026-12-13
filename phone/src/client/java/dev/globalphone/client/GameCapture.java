package dev.globalphone.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import dev.globalphone.core.Phone;
import dev.globalphone.core.rtc.RtcSession;
import java.nio.ByteBuffer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.lwjgl.system.MemoryUtil;

@Environment(EnvType.CLIENT)
public final class GameCapture {
   private final Phone phone;
   private ByteBuffer out;
   private int w;
   private int h;
   private long lastCapture;
   private boolean pending;

   public GameCapture(Phone phone) {
      this.phone = phone;
   }

   public void onWorldRendered() {
      RtcSession s = this.phone.calls.session();
      if (s != null && !s.closed() && s.video && s.videoMode() == RtcSession.VideoMode.MINECRAFT) {
         if (this.pending) {
            return;
         }

         long now = System.nanoTime();
         long interval = 1000000000L / Math.max(5, this.phone.config.videoFps);
         if (now - this.lastCapture < interval) {
            return;
         }

         this.lastCapture = now;
         RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
         int srcW = main.width;
         int srcH = main.height;
         if (srcW <= 0 || srcH <= 0) {
            return;
         }

         int th = Math.min(this.phone.config.videoHeight, srcH) & -2;
         int tw = Math.min(1280, Math.round((float)th * srcW / srcH)) & -2;
         if (tw < 16 || th < 16) {
            return;
         }

         this.ensure(tw, th);
         // takeScreenshot throws unless the factor divides both sides of the framebuffer.
         int factor = Math.max(1, Math.min(srcW / tw, srcH / th));
         while (factor > 1 && (srcW % factor != 0 || srcH % factor != 0)) {
            factor--;
         }

         this.pending = true;
         Screenshot.takeScreenshot(main, factor, img -> {
            try {
               this.convert(img, s);
            } finally {
               img.close();
               this.pending = false;
            }
         });
      } else if (this.out != null && (s == null || s.closed())) {
         this.release();
      }
   }

   private void convert(NativeImage img, RtcSession s) {
      if (this.out != null && !s.closed()) {
         int iw = img.getWidth();
         int ih = img.getHeight();
         long dst = MemoryUtil.memAddress(this.out);
         NativeImage me = this.phone.calls.selfie() ? Selfie.image() : null;

         for (int y = 0; y < this.h; y++) {
            int sy = Math.min(ih - 1, y * ih / this.h);

            for (int x = 0; x < this.w; x++) {
               int sx = Math.min(iw - 1, x * iw / this.w);
               int argb = img.getPixel(sx, sy);
               if (me != null) {
                  int own = me.getPixel(x * me.getWidth() / this.w, y * me.getHeight() / this.h);
                  // The view behind is dimmed a little, so the character stands out from it.
                  argb = own != Selfie.KEY ? own : (argb >> 1 & 0x7F7F7F) + (argb >> 2 & 0x3F3F3F);
               }

               long p = dst + ((long)y * this.w + x) * 4L;
               MemoryUtil.memPutByte(p, (byte)(argb >> 16));
               MemoryUtil.memPutByte(p + 1L, (byte)(argb >> 8));
               MemoryUtil.memPutByte(p + 2L, (byte)argb);
               MemoryUtil.memPutByte(p + 3L, (byte)-1);
            }
         }

         this.out.clear();
         s.pushGameFrame(this.out, this.w, this.h);
      }
   }

   private void ensure(int tw, int th) {
      if (this.out == null || tw != this.w || th != this.h) {
         this.release();
         this.w = tw;
         this.h = th;
         this.out = MemoryUtil.memAlloc(tw * th * 4);
      }
   }

   public void release() {
      if (this.out != null) {
         MemoryUtil.memFree(this.out);
         this.out = null;
      }

      this.w = this.h = 0;
   }
}
