package dev.globalphone.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Textures;
import dev.globalphone.client.Theme;
import java.util.function.IntConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** What the phone's games share: the top bar, the start card and the arrow pad. */
@Environment(EnvType.CLIENT)
abstract class GameView extends View {
   static final int UP = 0;
   static final int RIGHT = 1;
   static final int DOWN = 2;
   static final int LEFT = 3;

   GameView(PhoneOS os) {
      super(os);
   }

   @Override
   public boolean darkStatusBar() {
      return true;
   }

   /** The direction an arrow or WASD key stands for, or -1. */
   static int direction(int key) {
      if (key == InputConstants.KEY_UP || key == InputConstants.KEY_W) {
         return UP;
      } else if (key == InputConstants.KEY_RIGHT || key == InputConstants.KEY_D) {
         return RIGHT;
      } else if (key == InputConstants.KEY_DOWN || key == InputConstants.KEY_S) {
         return DOWN;
      } else {
         return key == InputConstants.KEY_LEFT || key == InputConstants.KEY_A ? LEFT : -1;
      }
   }

   static boolean confirm(int key) {
      return key == InputConstants.KEY_SPACE || key == InputConstants.KEY_RETURN;
   }

   void top(Gfx g, float w, String left, String right) {
      g.hit(0.0F, 24.0F, 34.0F, 26.0F, this.os::back);
      g.glyph(Textures.Glyph.BACK, 12.0F, 32.0F, 10.0F, -1);
      g.boldCentered(left, w / 2.0F, 33.0F, -1, 0.9F);
      g.textRight(right, w - 10.0F, 34.0F, 0xFFB9BCC4, 0.7F);
   }

   void card(Gfx g, float w, float y, String title, String how, String best, String button, Runnable action) {
      g.round(16.0F, y, w - 32.0F, 112.0F, 12.0F, 0xF0101216);
      g.boldCentered(title, w / 2.0F, y + 14.0F, -1, 1.3F);
      g.textCentered(how, w / 2.0F, y + 40.0F, 0xFFB9BCC4, 0.65F);
      g.textCentered(best, w / 2.0F, y + 55.0F, 0xFFB9BCC4, 0.75F);
      W.pill(g, button, 40.0F, y + 76.0F, w - 80.0F, 24.0F, Theme.ACCENT, -1, action);
   }

   /** Four arrow keys for the mouse, centred on (cx, cy). */
   static void pad(Gfx g, float cx, float cy, IntConsumer press) {
      int[][] at = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
      for (int d = 0; d < 4; d++) {
         float x = cx + at[d][0] * 32.0F;
         // Up and down sit in one column with left and right beside the lower of them.
         float y = cy + (d == UP ? -28.0F : 0.0F);
         float px = d == DOWN ? cx : d == UP ? cx : x;
         int direction = d;
         boolean over = g.hover(px - 15.0F, y - 13.0F, 30.0F, 26.0F);
         g.round(px - 15.0F, y - 13.0F, 30.0F, 26.0F, 6.0F, over ? 0x50FFFFFF : 0x28FFFFFF);
         arrow(g, px, y, d);
         g.hit(px - 15.0F, y - 13.0F, 30.0F, 26.0F, () -> press.accept(direction));
      }
   }

   private static void arrow(Gfx g, float cx, float cy, int direction) {
      for (int i = 0; i < 5; i++) {
         float half = i + 0.5F;
         float along = i * 1.5F - 3.0F;
         if (direction == UP) {
            g.rect(cx - half, cy + along, half * 2.0F, 1.5F, -1);
         } else if (direction == DOWN) {
            g.rect(cx - half, cy - along - 1.5F, half * 2.0F, 1.5F, -1);
         } else if (direction == LEFT) {
            g.rect(cx + along, cy - half, 1.5F, half * 2.0F, -1);
         } else {
            g.rect(cx - along - 1.5F, cy - half, 1.5F, half * 2.0F, -1);
         }
      }
   }
}
