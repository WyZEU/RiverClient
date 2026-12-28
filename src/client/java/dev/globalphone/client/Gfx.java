package dev.globalphone.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
   private float roundW;
   private float roundH;
   private float roundR;

   /** Cuts fills and pictures to a rounded screen of this size until {@link #endRoundClip}. */
   public void roundClip(float w, float h, float r) {
      this.roundW = w;
      this.roundH = h;
      this.roundR = r;
   }

   public void endRoundClip() {
      this.roundR = 0.0F;
   }

   private interface Part {
      void draw(float x, float y, float w, float h);
   }

   /** Splits a quad into the parts that are inside the rounded screen: one row per unit in the corners. */
   private void clipped(float x, float y, float w, float h, Part part) {
      if (this.roundR <= 0.0F) {
         part.draw(x, y, w, h);
         return;
      }
      float left = Math.max(x + this.ox, 0.0F);
      float right = Math.min(x + this.ox + w, this.roundW);
      float top = Math.max(y + this.oy, 0.0F);
      float bottom = Math.min(y + this.oy + h, this.roundH);
      if (right <= left || bottom <= top) {
         return;
      }
      float r = this.roundR;
      if (!((left < r || right > this.roundW - r) && (top < r || bottom > this.roundH - r))) {
         part.draw(left - this.ox, top - this.oy, right - left, bottom - top);
         return;
      }
      float next;
      for (float row = top; row < bottom; row = next) {
         boolean straight = row >= r && row < this.roundH - r;
         next = Math.min(bottom, straight ? this.roundH - r : (float)Math.floor(row) + 1.0F);
         float mid = (row + next) / 2.0F;
         float dy = mid < r ? r - mid : Math.max(0.0F, mid - (this.roundH - r));
         float inset = r - (float)Math.sqrt(Math.max(0.0F, r * r - dy * dy));
         float l = Math.max(left, inset);
         float rr = Math.min(right, this.roundW - inset);
         if (rr > l) {
            part.draw(l - this.ox, row - this.oy, rr - l, next - row);
         }
      }
   }

   /** The smooth edge around the screen's corners, inside the phone's black border. */
   public void screenRim(float w, float h, float r) {
      Identifier c = Textures.rim();
      float o = r + 2.5F;
      this.tex(c, r - o, r - o, o, o, 0.0F, 0.0F, 64, 64, 128, 128, -16448250);
      this.tex(c, w - r, r - o, o, o, 64.0F, 0.0F, 64, 64, 128, 128, -16448250);
      this.tex(c, r - o, h - r, o, o, 0.0F, 64.0F, 64, 64, 128, 128, -16448250);
      this.tex(c, w - r, h - r, o, o, 64.0F, 64.0F, 64, 64, 128, 128, -16448250);
   }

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
      this.roundR = 0.0F;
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
         this.clipped(x, y, w, h, (px, py, pw, ph) -> {
            Matrix3x2fStack ms = this.ctx.pose();
            ms.pushMatrix();
            ms.translate(px, py);
            ms.scale(pw, ph);
            this.ctx.fill(0, 0, 1, 1, color);
            ms.popMatrix();
         });
      }
   }

   public void gradient(float x, float y, float w, float h, int top, int bottom) {
      this.clipped(x, y, w, h, (px, py, pw, ph) -> {
         Matrix3x2fStack ms = this.ctx.pose();
         ms.pushMatrix();
         ms.translate(px, py);
         ms.scale(pw / 100.0F, ph / 100.0F);
         this.ctx.fillGradient(0, 0, 100, 100, mix(top, bottom, (py - y) / h), mix(top, bottom, (py + ph - y) / h));
         ms.popMatrix();
      });
   }

   private static int mix(int a, int b, float k) {
      int out = 0;
      for (int shift = 0; shift < 32; shift += 8) {
         int from = a >>> shift & 0xFF;
         out |= Math.round(from + ((b >>> shift & 0xFF) - from) * Math.max(0.0F, Math.min(1.0F, k))) << shift;
      }
      return out;
   }

   public void tex(Identifier id, float x, float y, float w, float h, float u, float v, int rw, int rh, int tw, int th, int color) {
      if (!(w <= 0.0F) && !(h <= 0.0F)) {
         this.clipped(x, y, w, h, (px, py, pw, ph) -> {
            // Texture sizes are multiplied up so a part can start between two texture pixels.
            final int fine = 256;
            Matrix3x2fStack ms = this.ctx.pose();
            ms.pushMatrix();
            ms.translate(px, py);
            ms.scale(pw, ph);
//? if >=1.21.2 {
            this.ctx.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, (u + (px - x) / w * rw) * fine, (v + (py - y) / h * rh) * fine, 1, 1,
               Math.round(pw / w * rw * fine), Math.round(ph / h * rh * fine), tw * fine, th * fine, color);
//?} else {
/*            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            this.ctx.setColor((color >> 16 & 0xFF) / 255.0F, (color >> 8 & 0xFF) / 255.0F, (color & 0xFF) / 255.0F, (color >>> 24) / 255.0F);
            this.ctx.blit(id, 0, 0, 1, 1, (u + (px - x) / w * rw) * fine, (v + (py - y) / h * rh) * fine,
               Math.round(pw / w * rw * fine), Math.round(ph / h * rh * fine), tw * fine, th * fine);
            this.ctx.setColor(1.0F, 1.0F, 1.0F, 1.0F);
*///?}
            ms.popMatrix();
         });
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

   /** A rounded box with its own radius for each corner, so stacked bubbles can join up. */
   public void round4(float x, float y, float w, float h, float tl, float tr, float br, float bl, int color) {
      if (color >>> 24 == 0 || w <= 0.0F || h <= 0.0F) {
         return;
      }

      float most = Math.min(w, h) / 2.0F;
      tl = Math.min(tl, most);
      tr = Math.min(tr, most);
      br = Math.min(br, most);
      bl = Math.min(bl, most);
      this.corners(Textures.circle(), x, y, w, h, tl, tr, br, bl, color);
      float top = Math.max(tl, tr);
      float bottom = Math.max(bl, br);
      this.rect(x + tl, y, w - tl - tr, top, color);
      this.rect(x, y + tl, tl, top - tl, color);
      this.rect(x + w - tr, y + tr, tr, top - tr, color);
      this.rect(x, y + top, w, h - top - bottom, color);
      this.rect(x + bl, y + h - bottom, w - bl - br, bottom, color);
      this.rect(x, y + h - bottom, bl, bottom - bl, color);
      this.rect(x + w - br, y + h - bottom, br, bottom - br, color);
   }

   /** Paints over everything outside those corners, to round off a picture. */
   public void roundMask4(float x, float y, float w, float h, float tl, float tr, float br, float bl, int color) {
      this.corners(Textures.circleMask(), x, y, w, h, tl, tr, br, bl, color);
   }

   private void corners(Identifier c, float x, float y, float w, float h, float tl, float tr, float br, float bl, int color) {
      this.tex(c, x, y, tl, tl, 0.0F, 0.0F, 64, 64, 128, 128, color);
      this.tex(c, x + w - tr, y, tr, tr, 64.0F, 0.0F, 64, 64, 128, 128, color);
      this.tex(c, x + w - br, y + h - br, br, br, 64.0F, 64.0F, 64, 64, 128, 128, color);
      this.tex(c, x, y + h - bl, bl, bl, 0.0F, 64.0F, 64, 64, 128, 128, color);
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

   /** Text already measured and cut up: it is the same from one frame to the next. */
   private static final Map<Fit, String> SHORTENED = recent(512);
   private static final Map<Wrap, List<FormattedCharSequence>> WRAPPED = recent(1024);

   private record Fit(String s, float maxW, float size) {
   }

   private record Wrap(String s, int px) {
   }

   private static <K, V> Map<K, V> recent(int limit) {
      return new LinkedHashMap<>(64, 0.75F, true) {
         @Override
         protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
            return this.size() > limit;
         }
      };
   }

   /** A resource pack may have brought another font since the text was measured. */
   public static void forgetText() {
      SHORTENED.clear();
      WRAPPED.clear();
   }

   public String ellipsize(String s, float maxW, float size) {
      return s == null ? "" : SHORTENED.computeIfAbsent(new Fit(s, maxW, size), this::shorten);
   }

   private String shorten(Fit fit) {
      String s = fit.s().replace('\n', ' ');
      float maxW = fit.maxW();
      float size = fit.size();
      if (this.width(s, size) <= maxW) {
         return s;
      }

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

   public List<FormattedCharSequence> wrap(String s, float maxW, float size) {
      return WRAPPED.computeIfAbsent(new Wrap(s, Math.max(10, (int)(maxW / size))), this::split);
   }

   private List<FormattedCharSequence> split(Wrap wrap) {
      List<FormattedCharSequence> out = new ArrayList<>();

      for (String para : wrap.s().split("\n", -1)) {
         if (para.isEmpty()) {
            out.add(FormattedCharSequence.EMPTY);
         } else {
            out.addAll(this.font.split(FormattedText.of(para), wrap.px()));
         }
      }

      return List.copyOf(out);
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

   /** The mouse across the screen being drawn. */
   public float mouseX() {
      return this.mx - this.ox;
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
