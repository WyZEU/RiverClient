package dev.globalphone.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.globalphone.client.Gfx;
import dev.globalphone.client.Theme;
import java.util.ArrayDeque;
import java.util.Random;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;

/** Dig out the ground without setting off the TNT. A number counts the TNT touching that block. */
@Environment(EnvType.CLIENT)
final class SweeperView extends GameView {
   private static final int COLS = 9;
   private static final int ROWS = 11;
   private static final int TNT = 14;
   private static final float TOP = 58.0F;
   private static final Identifier STONE = block("stone");
   private static final Identifier CHARGE = block("tnt_side");
   private static final Identifier FLAG = block("redstone_torch");
   private static final int[] NUMBERS = {0, 0xFF5AA9FF, 0xFF6BD66B, 0xFFFF6B6B, 0xFFB98CFF, 0xFFFFB454, 0xFF4FD8D0, -1, 0xFFB9BCC4};

   private final Random random = new Random();
   private final boolean[] bomb = new boolean[COLS * ROWS];
   private final boolean[] open = new boolean[COLS * ROWS];
   private final boolean[] flag = new boolean[COLS * ROWS];
   /* 0 waiting, 1 playing, 2 blown up, 3 cleared. */
   private int state;
   private boolean laid;
   private boolean flagging;
   private float seconds;
   private long last;

   SweeperView(PhoneOS os) {
      super(os);
   }

   private static Identifier block(String name) {
      return Identifier.fromNamespaceAndPath("minecraft", "textures/block/" + name + ".png");
   }

   private void start() {
      for (int i = 0; i < this.bomb.length; i++) {
         this.bomb[i] = false;
         this.open[i] = false;
         this.flag[i] = false;
      }

      this.laid = false;
      this.flagging = false;
      this.seconds = 0.0F;
      this.state = 1;
   }

   /** The TNT goes in after the first dig, never on it or next to it. */
   private void lay(int first) {
      for (int placed = 0; placed < TNT; ) {
         int cell = this.random.nextInt(COLS * ROWS);
         if (!this.bomb[cell] && (Math.abs(cell % COLS - first % COLS) > 1 || Math.abs(cell / COLS - first / COLS) > 1)) {
            this.bomb[cell] = true;
            placed++;
         }
      }

      this.laid = true;
   }

   private int around(int cell) {
      int count = 0;
      for (int dy = -1; dy <= 1; dy++) {
         for (int dx = -1; dx <= 1; dx++) {
            int x = cell % COLS + dx;
            int y = cell / COLS + dy;
            if (x >= 0 && y >= 0 && x < COLS && y < ROWS && this.bomb[y * COLS + x]) {
               count++;
            }
         }
      }

      return count;
   }

   private void press(int cell) {
      if (this.flagging) {
         this.mark(cell);
      } else {
         this.dig(cell);
      }
   }

   private void mark(int cell) {
      if (this.state == 1 && !this.open[cell]) {
         this.flag[cell] = !this.flag[cell];
      }
   }

   private void dig(int cell) {
      if (this.state != 1 || this.open[cell] || this.flag[cell]) {
         return;
      }

      if (!this.laid) {
         this.lay(cell);
      }

      if (this.bomb[cell]) {
         this.open[cell] = true;
         this.state = 2;
         return;
      }

      ArrayDeque<Integer> todo = new ArrayDeque<>();
      todo.add(cell);
      while (!todo.isEmpty()) {
         int at = todo.poll();
         if (this.open[at] || this.bomb[at]) {
            continue;
         }

         this.open[at] = true;
         this.flag[at] = false;
         if (this.around(at) != 0) {
            continue;
         }

         for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
               int x = at % COLS + dx;
               int y = at / COLS + dy;
               if (x >= 0 && y >= 0 && x < COLS && y < ROWS) {
                  todo.add(y * COLS + x);
               }
            }
         }
      }

      int dug = 0;
      for (boolean one : this.open) {
         dug += one ? 1 : 0;
      }

      if (dug == COLS * ROWS - TNT) {
         this.state = 3;
         int took = Math.max(1, (int)this.seconds);
         if (this.phone.config.sweeperBest == 0 || took < this.phone.config.sweeperBest) {
            this.phone.config.sweeperBest = took;
            this.phone.config.save();
         }
      }
   }

   @Override
   public boolean key(int key, int scancode, int mods) {
      if (this.state != 1 && confirm(key)) {
         this.start();
         return true;
      } else if (this.state == 1 && key == InputConstants.KEY_F) {
         this.flagging = !this.flagging;
         return true;
      } else {
         return false;
      }
   }

   @Override
   public void render(Gfx g, float w, float h) {
      long now = System.nanoTime();
      float dt = (now - this.last) / 1.0E9F;
      this.last = now;
      if (this.state == 1 && this.laid && dt < 0.5F && PhoneScreen.isOpen()) {
         this.seconds += dt;
      }

      g.rect(0.0F, 0.0F, w, h, 0xFF14181C);
      float cell = (w - 16.0F) / COLS;
      int flags = 0;
      for (int i = 0; i < COLS * ROWS; i++) {
         float x = 8.0F + i % COLS * cell;
         float y = TOP + i / COLS * cell;
         flags += this.flag[i] ? 1 : 0;
         boolean shown = this.open[i] || this.state == 2 && this.bomb[i];
         if (!shown) {
            g.tex(STONE, x, y, cell - 0.7F, cell - 0.7F, 16, 16, -1);
            if (this.flag[i]) {
               g.tex(FLAG, x + 2.0F, y + 1.0F, cell - 4.0F, cell - 3.0F, 16, 16, -1);
            }

            if (this.state == 1) {
               int at = i;
               if (g.hover(x, y, cell, cell)) {
                  g.rect(x, y, cell - 0.7F, cell - 0.7F, 0x30FFFFFF);
               }

               g.hit(x, y, cell, cell, () -> this.press(at), () -> this.mark(at));
            }
         } else if (this.bomb[i]) {
            g.tex(CHARGE, x, y, cell - 0.7F, cell - 0.7F, 16, 16, this.open[i] ? 0xFFFF8080 : -1);
         } else {
            g.rect(x, y, cell - 0.7F, cell - 0.7F, 0xFF2A3036);
            int count = this.around(i);
            if (count > 0) {
               g.boldCentered(Integer.toString(count), x + cell / 2.0F, y + cell / 2.0F - 4.0F, NUMBERS[count], 0.9F);
            }
         }
      }

      this.top(g, w, "TNT " + (TNT - flags), (int)this.seconds + "s");
      float below = TOP + ROWS * cell;
      if (this.state == 1) {
         W.pill(g, this.flagging ? "Flag" : "Dig", w / 2.0F - 36.0F, below + 14.0F, 72.0F, 24.0F,
            this.flagging ? Theme.ACCENT : 0xFF333840, -1, () -> this.flagging = !this.flagging);
         g.textCentered("Right click flags too", w / 2.0F, below + 46.0F, 0xFF8A8F98, 0.6F);
      } else {
         String best = this.phone.config.sweeperBest == 0 ? "No best time yet" : "Best " + this.phone.config.sweeperBest + "s";
         this.card(g, w, this.state == 0 ? 140.0F : below + 8.0F,
            this.state == 0 ? "TNT Field" : this.state == 2 ? "Boom" : "All clear", "Numbers count the TNT around",
            best, this.state == 0 ? "Play" : "Play Again", this::start);
      }
   }
}
