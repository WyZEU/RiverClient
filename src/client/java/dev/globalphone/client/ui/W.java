package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import dev.globalphone.core.Model;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
final class W {
   static final float PAD = 12.0F;
   static final float ROW = 40.0F;

   private W() {
   }

   static float nav(Gfx g, PhoneOS os, float w, String title, String backLabel) {
      Theme t = g.t;
      float y = 24.0F;
      float h = 30.0F;
      g.rect(0.0F, 0.0F, w, y + h, t.dark ? -234157300 : -134612485);
      g.rect(0.0F, y + h - 0.5F, w, 0.5F, t.separator);
      if (title != null) {
         // Centred, but moved right when a long title would run into the back button.
         String text = g.ellipsize(title, w - 90.0F, 0.95F);
         float left = backLabel == null ? 0.0F : 19.0F + g.width(g.ellipsize(backLabel, 50.0F, 0.85F), 0.85F) + 6.0F;
         g.boldCentered(text, Math.max(w / 2.0F, left + g.width(text, 0.95F) / 2.0F), y + 11.0F, t.text, 0.95F);
      }

      if (backLabel != null) {
         boolean hov = g.hover(0.0F, y, 70.0F, h);
         int c = hov ? Theme.alpha(Theme.ACCENT, 0.7F) : Theme.ACCENT;
         g.glyph(Textures.Glyph.BACK, 6.0F, y + 8.0F, 14.0F, c);
         g.text(g.ellipsize(backLabel, 50.0F, 0.85F), 19.0F, y + 11.0F, c, 0.85F);
         g.hit(0.0F, y, 70.0F, h, os::back);
      }

      return y + h;
   }

   static float largeTitle(Gfx g, String title, float y) {
      g.bold(title, 12.0F, y, g.t.text, 1.8F);
      return y + 22.0F;
   }

   static void iconButton(Gfx g, Textures.Glyph glyph, float x, float y, float size, int color, Runnable action) {
      boolean hov = g.hover(x - 3.0F, y - 3.0F, size + 6.0F, size + 6.0F);
      g.glyph(glyph, x, y, size, hov ? Theme.alpha(color, 0.65F) : color);
      g.hit(x - 3.0F, y - 3.0F, size + 6.0F, size + 6.0F, action);
   }

   static void roundButton(Gfx g, Textures.Glyph glyph, float cx, float cy, float r, int bg, int fg, String caption, Runnable action) {
      boolean hov = g.hover(cx - r, cy - r, 2.0F * r, 2.0F * r);
      g.circle(cx, cy, r, hov ? Theme.mix(bg, -1, 0.15F) : bg);
      float s = r * 1.05F;
      g.glyph(glyph, cx - s / 2.0F, cy - s / 2.0F, s, fg);
      if (caption != null) {
         g.textCentered(caption, cx, cy + r + 4.0F, -1, 0.7F);
      }

      g.hit(cx - r, cy - r, 2.0F * r, 2.0F * r, action);
   }

   static void pill(Gfx g, String label, float x, float y, float w, float h, int bg, int fg, Runnable action) {
      boolean hov = action != null && g.hover(x, y, w, h);
      g.round(x, y, w, h, h / 2.0F, hov ? Theme.mix(bg, g.t.dark ? -1 : -16777216, 0.12F) : bg);
      g.boldCentered(label, x + w / 2.0F, y + (h - 7.65F) / 2.0F + 0.5F, fg, 0.85F);
      if (action != null) {
         g.hit(x, y, w, h, action);
      }
   }

   static void toggle(Gfx g, float x, float y, boolean on) {
      float w = 28.0F;
      float h = 17.0F;
      g.round(x, y, w, h, h / 2.0F, on ? -13577896 : (g.t.dark ? -13027011 : -1842200));
      float kx = on ? x + w - h + 1.5F : x + 1.5F;
      g.circle(kx + (h - 3.0F) / 2.0F, y + h / 2.0F, (h - 3.0F) / 2.0F, -1);
   }

   static void badge(Gfx g, float cx, float cy, int count) {
      if (count > 0) {
         String s = count > 99 ? "99+" : String.valueOf(count);
         float w = Math.max(13.0F, g.width(s, 0.7F) + 7.0F);
         g.round(cx - w / 2.0F, cy - 6.5F, w, 13.0F, 6.5F, -50384);
         g.textCentered(s, cx + 0.3F, cy - 3.0F, -1, 0.7F);
      }
   }

   static float field(Gfx g, TextInput in, float x, float y, float w, Textures.Glyph icon) {
      float h = 22.0F;
      g.round(x, y, w, h, 8.0F, g.t.dark ? -14935010 : -1447442);
      float tx = x + 7.0F;
      if (icon != null) {
         g.glyph(icon, x + 6.0F, y + 6.0F, 10.0F, g.t.text2);
         tx = x + 20.0F;
      }

      in.render(g, tx, y + 7.0F, w - (tx - x) - 6.0F, 0.85F, g.t.text, g.t.text2, 1);
      g.hit(x, y, w, h, () -> in.focused = true);
      return h;
   }

   static void separator(Gfx g, float x, float y, float w) {
      g.rect(x, y, w, 0.5F, g.t.separator);
   }

   static void empty(Gfx g, String msg, float w, float y) {
      for (String line : msg.split("\n")) {
         for (net.minecraft.util.FormattedCharSequence part : g.wrap(line, w - 24.0F, 0.85F)) {
            g.text(part, w / 2.0F - g.width(part, 0.85F) / 2.0F, y, g.t.text2, 0.85F);
            y += 12.0F;
         }
      }
   }

   static void presenceDot(Gfx g, Model.Profile p, float x, float y, int ring) {
      if (p != null && p.online) {
         g.circle(x, y, 4.0F, ring);
         g.circle(x, y, 2.8F, p.busy ? -24822 : -13577896);
      }
   }

   static void quality(Gfx g, float x, float y, int q, int color) {
      for (int i = 0; i < 3; i++) {
         float bh = 3.0F + i * 2.5F;
         int c = i < q ? color : Theme.alpha(color, 0.3F);
         g.rect(x + i * 3.5F, y + 8.0F - bh, 2.4F, bh, c);
      }
   }

   static void spinner(Gfx g, float cx, float cy, float r, int color) {
      long t = System.currentTimeMillis() / 90L;

      for (int i = 0; i < 8; i++) {
         double a = (Math.PI * 2) * i / 8.0;
         float alpha = (float)((i + t) % 8L) / 8.0F;
         g.circle(cx + (float)Math.cos(a) * r, cy + (float)Math.sin(a) * r, r * 0.22F, Theme.alpha(color, 0.25F + alpha * 0.75F));
      }
   }
}
