package dev.globalphone.client;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.platform.NativeImage;
import dev.globalphone.core.rtc.FrameStore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

@Environment(EnvType.CLIENT)
public final class VideoTexture {
   private final Identifier id;
   private LinearTexture tex;
   private NativeImage img;
   private int w;
   private int h;
   private long seq = -1L;

   public VideoTexture(String name) {
      this.id = Identifier.fromNamespaceAndPath("globalphone", "video/" + name);
   }

   public boolean update(FrameStore store) {
      if (store == null) {
         return false;
      } else {
         this.seq = store.readIfNewer(this.seq, (px, fw, fh) -> {
            if (this.img == null || fw != this.w || fh != this.h) {
               this.img = new NativeImage(fw, fh, false);
               this.tex = new LinearTexture("globalphone_" + this.id.getPath(), this.img);
               Minecraft.getInstance().getTextureManager().register(this.id, this.tex);
               this.w = fw;
               this.h = fh;
            }

            // The buffer may be larger than this frame, so only the frame's part is touched.
            for (int i = 0; i < fw * fh; i++) {
               px[i] |= 0xFF000000;
            }

//? if >=1.21.5 {
            MemoryUtil.memIntBuffer(this.img.getPointer(), fw * fh).put(px, 0, fw * fh);
//?} else {
/*            for (int i = 0; i < fw * fh; i++) {
               this.img.setPixelABGR(i % fw, i / fw, px[i]);
            }
*///?}

            this.tex.upload();
         });
         return this.img != null && store.width() > 0;
      }
   }

   public void drawCover(Gfx g, float x, float y, float rw, float rh, boolean mirror) {
      if (this.img != null) {
         float a = (float)this.w / this.h;
         float ra = rw / rh;
         int u = 0;
         int v = 0;
         int cw = this.w;
         int ch = this.h;
         if (a > ra) {
            cw = Math.max(1, Math.round(this.h * ra));
            u = (this.w - cw) / 2;
         } else {
            ch = Math.max(1, Math.round(this.w / ra));
            v = (this.h - ch) / 2;
         }

         if (mirror) {
            g.tex(this.id, x, y, rw, rh, u + cw, v, -cw, ch, this.w, this.h, -1);
         } else {
            g.tex(this.id, x, y, rw, rh, u, v, cw, ch, this.w, this.h, -1);
         }
      }
   }

   /** The whole picture inside the area, with bars where the shapes differ. */
   public void drawFit(Gfx g, float x, float y, float rw, float rh) {
      if (this.img != null) {
         float k = Math.min(rw / this.w, rh / this.h);
         g.tex(this.id, x + (rw - this.w * k) / 2.0F, y + (rh - this.h * k) / 2.0F, this.w * k, this.h * k, 0.0F, 0.0F, this.w, this.h,
            this.w, this.h, -1);
      }
   }

   public Identifier id() {
      return this.id;
   }

   public int width() {
      return this.w;
   }

   public int height() {
      return this.h;
   }
}
