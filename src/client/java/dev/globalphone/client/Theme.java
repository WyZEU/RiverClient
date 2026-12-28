package dev.globalphone.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class Theme {
   public final boolean dark;
   public final int bg;
   public final int grouped;
   public final int card;
   public final int cardPressed;
   public final int text;
   public final int text2;
   public final int text3;
   public final int separator;
   public final int field;
   public final int bar;
   public static final String[] ACCENT_NAMES = new String[]{"Blue", "Teal", "Violet", "Pink", "Orange", "Green"};
   public static final int[] ACCENTS = new int[]{-16087809, -16213076, -8362774, -2930574, -2790656, -13727400};
   /** The chosen colour of buttons, links and your own messages. */
   public static int ACCENT = -16087809;
   public int accent = -16087809;
   public final int green = -13577896;
   public final int red = -47814;
   public final int orange = -24822;
   public final int yellow = -10742;
   public int bubbleMe = -16087809;
   public final int bubbleMeText = -1;
   public final int bubbleThem;
   public final int bubbleThemText;
   public static final Theme DARK = new Theme(true);
   public static final Theme LIGHT = new Theme(false);

   private Theme(boolean dark) {
      this.dark = dark;
      if (dark) {
         this.bg = -16777216;
         this.grouped = -16777216;
         this.card = -14935010;
         this.cardPressed = -13882322;
         this.text = -1;
         this.text2 = -7434605;
         this.text3 = -12040118;
         this.separator = -13092806;
         this.field = -14935010;
         this.bar = -435023340;
         this.bubbleThem = -14277334;
         this.bubbleThemText = -1;
      } else {
         this.bg = -1;
         this.grouped = -855305;
         this.card = -1;
         this.cardPressed = -1710614;
         this.text = -16777216;
         this.text2 = -7697778;
         this.text3 = -3684404;
         this.separator = -2565924;
         this.field = -1447442;
         this.bar = -285607431;
         this.bubbleThem = -1447445;
         this.bubbleThemText = -16777216;
      }
   }

   public static void use(int index) {
      ACCENT = ACCENTS[Math.floorMod(index, ACCENTS.length)];
      DARK.accent = DARK.bubbleMe = ACCENT;
      LIGHT.accent = LIGHT.bubbleMe = ACCENT;
   }

   public static int alpha(int color, float a) {
      int base = color >>> 24;
      return (int)(base * Math.max(0.0F, Math.min(1.0F, a))) << 24 | color & 16777215;
   }

   public static int mix(int a, int b, float t) {
      t = Math.max(0.0F, Math.min(1.0F, t));
      int r = 0;

      for (int s = 0; s < 32; s += 8) {
         int ca = a >>> s & 0xFF;
         int cb = b >>> s & 0xFF;
         r |= ((int)(ca + (cb - ca) * t) & 0xFF) << s;
      }

      return r;
   }
}
