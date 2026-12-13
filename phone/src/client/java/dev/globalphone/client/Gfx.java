package dev.globalphone.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fStack;

@Environment(EnvType.CLIENT)
public final class Gfx {
   public static final float LINE = 9.0F;
   public GuiGraphics ctx;
   public Font font;
   public Theme t = Theme.DARK;
   public float mx;
   public float my;
   public float originX;
   public float originY;
   public float scale = 1.0F;
   public long frameTime;
   private final List<Gfx.Hit> hits = new ArrayList<>();
   private final Deque<float[]> clips = new ArrayDeque<>();
   private final Deque<float[]> offsets = new ArrayDeque<>();
   public float ox;
   public float oy;
   public boolean interactive = true;

   public void begin(GuiGraphics ctx, float originX, float originY, float scale, double guiMouseX, double guiMouseY, Theme theme) {
      this.font = Minecraft.getInstance().font;
      this.ctx = ctx;
      this.originX = originX;
      this.originY = originY;
      this.scale = scale;
      this.mx = (float)((guiMouseX - originX) / scale);
      this.my = (float)((guiMouseY - originY) / scale);
      this.t = theme;
      this.frameTime = System.currentTimeMillis();
      this.hits.clear();
      this.clips.clear();
      this.offsets.clear();
      this.ox = this.oy = 0.0F;
      this.interactive = true;
      ctx.pose().pushMatrix();
      ctx.pose().translate(originX, originY);
      ctx.pose().scale(scale, scale);
   }

   public void end() {
      while (!this.clips.isEmpty()) {
         this.popClip();
      }

      while (!this.offsets.isEmpty()) {
         this.untranslate();
      }

      this.ctx.pose().popMatrix();
   }

   public Matrix3x2fStack m() {
      return this.ctx.pose();
   }

   public void translate(float dx, float dy) {
      this.ctx.pose().pushMatrix();
      this.ctx.pose().translate(dx, dy);
      this.offsets.push(new float[]{this.ox, this.oy});
      this.ox += dx;
      this.oy += dy;
   }

   public void untranslate() {
      this.ctx.pose().popMatrix();
      float[] o = this.offsets.pop();
      this.ox = o[0];
      this.oy = o[1];
   }

   public float lmx() {
      return this.mx - this.ox;
   }

   public float lmy() {
      return this.my - this.oy;
   }

   public void rect(float x, float y, float w, float h, int color) {
      if (!(w <= 0.0F) && !(h <= 0.0F) && color >>> 24 != 0) {
         Matrix3x2fStack ms = this.ctx.pose();
         ms.pushMatrix();
         ms.translate(x, y);
         ms.scale(w, h);
         this.ctx.fill(0, 0, 1, 1, color);
         ms.popMatrix();
      }
   }

   public void gradient(float x, float y, float w, float h, int top, int bottom) {
      Matrix3x2fStack ms = this.ctx.pose();
      ms.pushMatrix();
      ms.translate(x, y);
      ms.scale(w / 100.0F, h / 100.0F);
      this.ctx.fillGradient(0, 0, 100, 100, top, bottom);
      ms.popMatrix();
   }

   public void tex(Identifier id, float x, float y, float w, float h, float u, float v, int rw, int rh, int tw, int th, int color) {
      if (!(w <= 0.0F) && !(h <= 0.0F)) {
         Matrix3x2fStack ms = this.ctx.pose();
         ms.pushMatrix();
         ms.translate(x, y);
         ms.scale(w / rw, h / rh);
         this.ctx.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, u, v, rw, rh, rw, rh, tw, th, color);
         ms.popMatrix();
      }
   }

   public void tex(Identifier id, float x, float y, float w, float h, int texW, int texH, int color) {
      this.tex(id, x, y, w, h, 0.0F, 0.0F, texW, texH, texW, texH, color);
   }

   public void round(float x, float y, float w, float h, float r, int color) {
      if (color >>> 24 != 0 && !(w <= 0.0F) && !(h <= 0.0F)) {
         r = Math.min(r, Math.min(w, h) / 2.0F);
         if (r <= 0.5F) {
            this.rect(x, y, w, h, color);
         } else {
            Identifier c = Textures.circle();
            this.tex(c, x, y, r, r, 0.0F, 0.0F, 64, 64, 128, 128, color);
            this.tex(c, x + w - r, y, r, r, 64.0F, 0.0F, 64, 64, 128, 128, color);
            this.tex(c, x, y + h - r, r, r, 0.0F, 64.0F, 64, 64, 128, 128, color);
            this.tex(c, x + w - r, y + h - r, r, r, 64.0F, 64.0F, 64, 64, 128, 128, color);
            this.rect(x + r, y, w - 2.0F * r, r, color);
            this.rect(x, y + r, w, h - 2.0F * r, color);
            this.rect(x + r, y + h - r, w - 2.0F * r, r, color);
         }
      }
   }

   public void roundMask(float x, float y, float w, float h, float r, int color) {
      Identifier c = Textures.circleMask();
      this.tex(c, x, y, r, r, 0.0F, 0.0F, 64, 64, 128, 128, color);
      this.tex(c, x + w - r, y, r, r, 64.0F, 0.0F, 64, 64, 128, 128, color);
      this.tex(c, x, y + h - r, r, r, 0.0F, 64.0F, 64, 64, 128, 128, color);
      this.tex(c, x + w - r, y + h - r, r, r, 64.0F, 64.0F, 64, 64, 128, 128, color);
   }

   public void circle(float cx, float cy, float r, int color) {
      this.tex(Textures.circle(), cx - r, cy - r, 2.0F * r, 2.0F * r, 128, 128, color);
   }

   public void shadow(float x, float y, float w, float h, float spread, int color) {
      Identifier s = Textures.shadow();
      this.tex(s, x - spread, y - spread, spread * 2.0F, spread * 2.0F, 0.0F, 0.0F, 32, 32, 64, 64, color);
      this.tex(s, x + w - spread, y - spread, spread * 2.0F, spread * 2.0F, 32.0F, 0.0F, 32, 32, 64, 64, color);
      this.tex(s, x - spread, y + h - spread, spread * 2.0F, spread * 2.0F, 0.0F, 32.0F, 32, 32, 64, 64, color);
      this.tex(s, x + w - spread, y + h - spread, spread * 2.0F, spread * 2.0F, 32.0F, 32.0F, 32, 32, 64, 64, color);
      this.tex(s, x + spread, y - spread, w - 2.0F * spread, spread * 2.0F, 31.0F, 0.0F, 2, 32, 64, 64, color);
      this.tex(s, x + spread, y + h - spread, w - 2.0F * spread, spread * 2.0F, 31.0F, 32.0F, 2, 32, 64, 64, color);
      this.tex(s, x - spread, y + spread, spread * 2.0F, h - 2.0F * spread, 0.0F, 31.0F, 32, 2, 64, 64, color);
      this.tex(s, x + w - spread, y + spread, spread * 2.0F, h - 2.0F * spread, 32.0F, 31.0F, 32, 2, 64, 64, color);
      this.rect(x + spread, y + spread, w - 2.0F * spread, h - 2.0F * spread, color);
   }

   public void glyph(Textures.Glyph g, float x, float y, float size, int color) {
      this.tex(Textures.glyph(g), x, y, size, size, 64, 64, color);
   }

   public void avatar(String uuid, float x, float y, float size, int bg) {
      if (uuid == null) {
         this.circle(x + size / 2.0F, y + size / 2.0F, size / 2.0F, this.t.text3);
         this.glyph(Textures.Glyph.PERSON, x + size * 0.2F, y + size * 0.2F, size * 0.6F, -1);
      } else {
         Matrix3x2fStack ms = this.ctx.pose();
         ms.pushMatrix();
         ms.translate(x, y);
         ms.scale(size / 8.0F, size / 8.0F);
         PlayerFaceRenderer.draw(this.ctx, Skins.get(uuid), 0, 0, 8);
         ms.popMatrix();
         if (bg >>> 24 != 0) {
            Identifier c = Textures.circleMask();
            this.tex(c, x, y, size, size, 128, 128, bg);
         }
      }
   }

   public float width(String s, float size) {
      return this.font.width(s) * size;
   }

   public float text(String s, float x, float y, int color, float size) {
      if (s != null && !s.isEmpty()) {
         Matrix3x2fStack ms = this.ctx.pose();
         ms.pushMatrix();
         ms.translate(x, y);
         ms.scale(size, size);
         this.ctx.drawString(this.font, s, 0, 0, color, false);
         ms.popMatrix();
         return this.width(s, size);
      } else {
         return 0.0F;
      }
   }

   public void text(FormattedCharSequence s, float x, float y, int color, float size) {
      Matrix3x2fStack ms = this.ctx.pose();
      ms.pushMatrix();
      ms.translate(x, y);
      ms.scale(size, size);
      this.ctx.drawString(this.font, s, 0, 0, color, false);
      ms.popMatrix();
   }

   public void textCentered(String s, float cx, float y, int color, float size) {
      this.text(s, cx - this.width(s, size) / 2.0F, y, color, size);
   }

   public void textRight(String s, float right, float y, int color, float size) {
      this.text(s, right - this.width(s, size), y, color, size);
   }

   public float bold(String s, float x, float y, int color, float size) {
      this.text(s, x + 0.35F * size, y, color, size);
      return this.text(s, x, y, color, size) + 0.35F * size;
   }

   public void boldCentered(String s, float cx, float y, int color, float size) {
      this.bold(s, cx - (this.width(s, size) + 0.35F * size) / 2.0F, y, color, size);
   }

   public String ellipsize(String s, float maxW, float size) {
      if (s == null) {
         return "";
      } else {
         s = s.replace('\n', ' ');
         if (this.width(s, size) <= maxW) {
            return s;
         } else {
            String dots = "…";
            int lo = 0;
            int hi = s.length();

            while (lo < hi) {
               int mid = (lo + hi + 1) / 2;
               if (this.width(s.substring(0, mid) + dots, size) <= maxW) {
                  lo = mid;
               } else {
                  hi = mid - 1;
               }
            }

            return s.substring(0, lo) + dots;
         }
      }
   }

   public List<FormattedCharSequence> wrap(String s, float maxW, float size) {
      List<FormattedCharSequence> out = new ArrayList<>();
      int px = Math.max(10, (int)(maxW / size));

      for (String para : s.split("\n", -1)) {
         if (para.isEmpty()) {
            out.add(FormattedCharSequence.EMPTY);
         } else {
            out.addAll(this.font.split(FormattedText.of(para), px));
         }
      }

      return out;
   }

   public float width(FormattedCharSequence t, float size) {
      return this.font.width(t) * size;
   }

   public boolean inClip(float x, float y) {
      for (float[] c : this.clips) {
         if (x < c[0] || y < c[1] || x >= c[0] + c[2] || y >= c[1] + c[3]) {
            return false;
         }
      }

      return true;
   }

   public boolean hover(float x, float y, float w, float h) {
      x += this.ox;
      y += this.oy;
      return this.interactive && this.mx >= x && this.my >= y && this.mx < x + w && this.my < y + h && this.inClip(this.mx, this.my);
   }

   public void hit(float x, float y, float w, float h, Runnable action) {
      this.hit(x, y, w, h, action, null);
   }

   public void hit(float x, float y, float w, float h, Runnable action, Runnable secondary) {
      if (this.interactive) {
         x += this.ox;
         y += this.oy;
         float[] c = this.clips.peek();
         if (c != null) {
            float x2 = Math.min(x + w, c[0] + c[2]);
            float y2 = Math.min(y + h, c[1] + c[3]);
            x = Math.max(x, c[0]);
            y = Math.max(y, c[1]);
            w = x2 - x;
            h = y2 - y;
            if (w <= 0.0F || h <= 0.0F) {
               return;
            }
         }

         this.hits.add(new Gfx.Hit(x, y, w, h, action, secondary));
      }
   }

   public boolean click(double guiX, double guiY, int button) {
      float x = (float)((guiX - this.originX) / this.scale);
      float y = (float)((guiY - this.originY) / this.scale);

      for (int i = this.hits.size() - 1; i >= 0; i--) {
         Gfx.Hit h = this.hits.get(i);
         if (x >= h.x && y >= h.y && x < h.x + h.w && y < h.y + h.h) {
            Runnable r = button == 1 && h.secondary != null ? h.secondary : h.action;
            if (r != null) {
               r.run();
               return true;
            }

            return button == 0;
         }
      }

      return false;
   }

   public void pushClip(float x, float y, float w, float h) {
      x += this.ox;
      y += this.oy;
      float[] parent = this.clips.peek();
      if (parent != null) {
         float x2 = Math.min(x + w, parent[0] + parent[2]);
         float y2 = Math.min(y + h, parent[1] + parent[3]);
         x = Math.max(x, parent[0]);
         y = Math.max(y, parent[1]);
         w = Math.max(0.0F, x2 - x);
         h = Math.max(0.0F, y2 - y);
      }

      this.clips.push(new float[]{x, y, w, h});
      this.applyScissor();
   }

   public void popClip() {
      this.clips.pop();
      this.ctx.disableScissor();
   }

   private void applyScissor() {
      float[] c = this.clips.peek();
      int x1 = (int)Math.floor(this.originX + c[0] * this.scale);
      int y1 = (int)Math.floor(this.originY + c[1] * this.scale);
      int x2 = (int)Math.ceil(this.originX + (c[0] + c[2]) * this.scale);
      int y2 = (int)Math.ceil(this.originY + (c[1] + c[3]) * this.scale);
      Matrix3x2fStack ms = this.ctx.pose();
      ms.pushMatrix();
      ms.identity();
      this.ctx.enableScissor(x1, y1, Math.max(x1, x2), Math.max(y1, y2));
      ms.popMatrix();
   }

   @Environment(EnvType.CLIENT)
   private record Hit(float x, float y, float w, float h, Runnable action, Runnable secondary) {
   }
}
