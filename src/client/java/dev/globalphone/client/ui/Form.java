package dev.globalphone.client.ui;

import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.util.FormattedCharSequence;

@Environment(EnvType.CLIENT)
abstract class Form extends View {
   private static final float RH = 30.0F;
   private Gfx g;
   private float w;
   private float y;
   private float top;
   private float sectionStart;
   private int rowsInSection;
   private boolean inSection;

   Form(PhoneOS os) {
      super(os);
   }

   abstract String title();

   String backLabel() {
      return "Settings";
   }

   abstract void rows();

   @Override
   public final void render(Gfx g, float w, float h) {
      this.g = g;
      this.w = w;
      Theme t = g.t;
      g.rect(0.0F, 0.0F, w, h, t.grouped);
      this.top = this.topSpace();
      this.viewportHeight = h - this.top - this.bottomSpace();
      this.clampScroll();
      g.pushClip(0.0F, this.top, w, this.viewportHeight);
      this.y = this.top + 6.0F - this.scrollY;
      this.rows();
      this.closeSection();
      g.popClip();
      this.contentHeight = this.y + this.scrollY - this.top + 16.0F;
      this.chrome(g, w, h);
   }

   /** Where the rows start; what is above belongs to {@link #chrome}. */
   float topSpace() {
      return 54.0F;
   }

   /** Room kept free under the rows. */
   float bottomSpace() {
      return 0.0F;
   }

   /** What stays put around the rows: the title bar. */
   void chrome(Gfx g, float w, float h) {
      W.nav(g, this.os, w, this.title(), this.backLabel());
   }

   /** Something drawn straight on the page, with no card behind it. */
   void plain(float h, Consumer<Float> draw) {
      this.closeSection();
      draw.accept(this.y);
      this.y += h;
   }

   void header(String text) {
      this.closeSection();
      this.y += 8.0F;
      if (text != null) {
         this.g.text(text.toUpperCase(), 18.0F, this.y, this.g.t.text2, 0.6F);
         this.y += 9.0F;
      }
   }

   void footer(String text) {
      this.closeSection();

      for (FormattedCharSequence line : this.g.wrap(text, this.w - 24.0F - 12.0F, 0.6F)) {
         this.g.text(line, 18.0F, this.y + 3.0F, this.g.t.text2, 0.6F);
         this.y += 8.0F;
      }

      this.y += 4.0F;
   }

   private void openRow(float h) {
      Theme t = this.g.t;
      if (!this.inSection) {
         this.inSection = true;
         this.sectionStart = this.y;
         this.rowsInSection = 0;
      } else {
         this.g.rect(22.0F, this.y, this.w - 24.0F - 10.0F, 0.5F, t.separator);
      }

      this.rowsInSection++;
   }

   private void closeSection() {
      if (this.inSection) {
         this.inSection = false;
         this.g.roundMask(12.0F, this.sectionStart, this.w - 24.0F, this.y - this.sectionStart, 10.0F, this.g.t.grouped);
         this.y += 2.0F;
      }
   }

   private void bg(float h) {
      this.g.rect(12.0F, this.y + (this.rowsInSection == 1 ? 0.0F : 0.5F), this.w - 24.0F, h - (this.rowsInSection == 1 ? 0.0F : 0.5F), this.g.t.card);
   }

   void link(Textures.Glyph icon, int iconBg, String label, String value, Runnable action) {
      this.openRow(30.0F);
      this.bg(30.0F);
      Theme t = this.g.t;
      boolean hov = action != null && this.g.hover(12.0F, this.y, this.w - 24.0F, 30.0F);
      if (hov) {
         this.g.rect(13.0F, this.y + 1.0F, this.w - 24.0F - 2.0F, 28.0F, Theme.alpha(t.text, 0.05F));
      }

      float tx = 22.0F;
      if (icon != null) {
         this.g.round(tx, this.y + 7.0F, 16.0F, 16.0F, 4.0F, iconBg);
         this.g.glyph(icon, tx + 3.0F, this.y + 10.0F, 10.0F, -1);
         tx += 23.0F;
      }

      this.g.text(label, tx, this.y + 11.0F, t.text, 0.8F);
      float right = this.w - 12.0F - 10.0F;
      if (action != null) {
         this.g.glyph(Textures.Glyph.CHEVRON, right - 6.0F, this.y + 11.0F, 8.0F, t.text3);
         right -= 11.0F;
      }

      if (value != null) {
         this.g.textRight(this.g.ellipsize(value, this.w * 0.42F, 0.75F), right, this.y + 11.5F, t.text2, 0.75F);
      }

      if (action != null) {
         this.g.hit(12.0F, this.y, this.w - 24.0F, 30.0F, action);
      }

      this.y += 30.0F;
   }

   void toggle(String label, boolean on, Consumer<Boolean> set) {
      this.openRow(30.0F);
      this.bg(30.0F);
      Theme t = this.g.t;
      this.g.text(this.g.ellipsize(label, this.w - 24.0F - 50.0F, 0.8F), 22.0F, this.y + 11.0F, t.text, 0.8F);
      W.toggle(this.g, this.w - 12.0F - 38.0F, this.y + 6.5F, on);
      this.g.hit(12.0F, this.y, this.w - 24.0F, 30.0F, () -> set.accept(!on));
      this.y += 30.0F;
   }

   void choice(String label, String[] options, int index, Consumer<Integer> set) {
      this.openRow(30.0F);
      this.bg(30.0F);
      Theme t = this.g.t;
      boolean hov = this.g.hover(12.0F, this.y, this.w - 24.0F, 30.0F);
      if (hov) {
         this.g.rect(13.0F, this.y + 1.0F, this.w - 24.0F - 2.0F, 28.0F, Theme.alpha(t.text, 0.05F));
      }

      this.g.text(label, 22.0F, this.y + 11.0F, t.text, 0.8F);
      String v = index >= 0 && index < options.length ? options[index] : "—";
      float right = this.w - 12.0F - 10.0F;
      this.g.glyph(Textures.Glyph.DOWN, right - 7.0F, this.y + 11.5F, 7.0F, t.text3);
      this.g.textRight(this.g.ellipsize(v, this.w * 0.45F, 0.75F), right - 10.0F, this.y + 11.5F, Theme.ACCENT, 0.75F);
      if (options.length > 0) {
         float rowTop = this.y;
         this.g.hit(12.0F, this.y, this.w - 24.0F, 30.0F, () -> this.os.showDropdown(rowTop, options, index, set::accept));
      }

      this.y += 30.0F;
   }

   void slider(String label, double value, DoubleConsumer set, String valueText) {
      this.openRow(42.0F);
      this.bg(42.0F);
      Theme t = this.g.t;
      this.g.text(label, 22.0F, this.y + 7.0F, t.text, 0.8F);
      this.g.textRight(valueText, this.w - 12.0F - 10.0F, this.y + 7.5F, t.text2, 0.7F);
      float sx = 24.0F;
      float sw = this.w - 24.0F - 24.0F;
      float sy = this.y + 26.0F;
      this.g.round(sx, sy - 1.5F, sw, 3.0F, 1.5F, t.dark ? -13027011 : -1842200);
      float k = (float)Math.max(0.0, Math.min(1.0, value));
      this.g.round(sx, sy - 1.5F, sw * k, 3.0F, 1.5F, Theme.ACCENT);
      this.g.circle(sx + sw * k, sy, 6.0F, -1);
      this.g.circle(sx + sw * k, sy, 6.0F, 268435456);
      float mx = this.g.lmx();
      this.g.hit(sx - 6.0F, sy - 10.0F, sw + 12.0F, 20.0F, () -> set.accept(Math.max(0.0F, Math.min(1.0F, (mx - sx) / sw))));
      this.y += 42.0F;
   }

   void button(String label, int color, Runnable action) {
      this.openRow(30.0F);
      this.bg(30.0F);
      Theme t = this.g.t;
      boolean hov = action != null && this.g.hover(12.0F, this.y, this.w - 24.0F, 30.0F);
      if (hov) {
         this.g.rect(13.0F, this.y + 1.0F, this.w - 24.0F - 2.0F, 28.0F, Theme.alpha(t.text, 0.05F));
      }

      this.g.text(label, 22.0F, this.y + 11.0F, action == null ? t.text3 : color, 0.8F);
      if (action != null) {
         this.g.hit(12.0F, this.y, this.w - 24.0F, 30.0F, action);
      }

      this.y += 30.0F;
   }

   void info(String label, String value) {
      this.openRow(30.0F);
      this.bg(30.0F);
      Theme t = this.g.t;
      this.g.text(label, 22.0F, this.y + 11.0F, t.text, 0.8F);
      this.g.textRight(this.g.ellipsize(value, this.w * 0.5F, 0.72F), this.w - 12.0F - 10.0F, this.y + 11.5F, t.text2, 0.72F);
      this.y += 30.0F;
   }

   void field(TextInput in) {
      this.openRow(30.0F);
      this.bg(30.0F);
      Theme t = this.g.t;
      in.render(this.g, 22.0F, this.y + 11.0F, this.w - 24.0F - 20.0F, 0.8F, t.text, t.text3, 1);
      this.g.hit(12.0F, this.y, this.w - 24.0F, 30.0F, () -> in.focused = true);
      this.y += 30.0F;
   }

   void custom(float h, Consumer<Float> draw) {
      this.openRow(h);
      this.bg(h);
      draw.accept(this.y);
      this.y += h;
   }

   Gfx g() {
      return this.g;
   }

   float width() {
      return this.w;
   }
}
